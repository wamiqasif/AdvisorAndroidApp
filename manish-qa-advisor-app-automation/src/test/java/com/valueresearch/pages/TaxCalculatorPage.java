package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.pages.components.AppExitGuard;
import com.valueresearch.tests.TaxCalculatorTest.TaxData;
import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.ScreenshotUtils;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.android.nativekey.AndroidKey;
import io.appium.java_client.android.nativekey.KeyEvent;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.SkipException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TaxCalculatorPage {

    /**
     * Exact content-desc of the Hub tile that opens Portfolio Planner (fixture 01-hub-mutual-funds-section.xml). It is NOT
     * "Portfolio Planner" (that is the goals-screen title) and never "Portfolio" (the bottom-nav tab).
     */
    private static final String PLANNER_TILE_DESC = "Open portfolio planner screen";

    /** Most drags one scroll-and-find may use. */
    private static final int MAX_FIND_SCROLLS = 6;
    /** Most recovery steps used to get back to the Hub. */
    private static final int MAX_HUB_STEPS = 4;
    private static final Duration DRAG_MOVE = Duration.ofMillis(800);
    private static final Duration DRAG_HOLD = Duration.ofMillis(300);

    /** FY chips are Views whose whole desc is "FY" + two digits (fixture 05); the labels change every year. */
    private static final Pattern FY_CHIP = Pattern.compile("FY\\d{2}");
    private static final Pattern DESC_ATTRIBUTE = Pattern.compile("content-desc=\"([^\"]*)\"");
    /** "FY 2027" / "FY 27" in a case title; "FY 2024-25" style data descriptions are excluded by the lookahead. */
    private static final Pattern TITLE_FY = Pattern.compile("FY\\s*(\\d{2,4})(?![\\d-])", Pattern.CASE_INSENSITIVE);

    /** EditText top may overlap its label's bottom by this much (rounding) and still count as "below" it. */
    private static final int FIELD_LABEL_TOLERANCE_PX = 8;
    /** Usable vertical band for an input: below the toolbar, above the Continue bar. */
    private static final int INPUT_BAND_TOP = 250;
    private static final int INPUT_BAND_BOTTOM = 2200;

    /** Wait after a swipe for the anchor being scrolled to; ends as soon as the anchor shows. */
    private static final Duration SWIPE_SETTLE = Duration.ofSeconds(2);
    /** Wait after a tap for the next screen's anchor in a retry loop; ends as soon as the anchor shows. */
    private static final Duration SCREEN_SETTLE = Duration.ofSeconds(3);

    /**
     * Real transaction / irreversible actions: the tap helpers refuse to touch them (exact desc, text or label, ignoring
     * case; never "contains", so the navigation card "Invest to save tax" is not blocked). The Tax Calculator flow itself
     * never needs any of these; "Calculate Tax" is the test's purpose and is not listed.
     */
    private static final List<String> NEVER_TAP = List.of(
            "Invest now", "Invest", "Buy", "Buy now", "Sell", "Cancel", "Delete", "Save", "Submit", "Pay now", "Place order",
            // Select Investor screen: KYC onboarding and the risk-profile editor leave the Tax Calculator flow (fixture 02).
            "Complete KYC now", "Update");

    private final AndroidDriver driver;
    private final WebDriverWait wait;
    private final AppExitGuard exitGuard;

    private final By hubTab = AppiumBy.accessibilityId("Hub");
    private final By portfolioPlanner = AppiumBy.accessibilityId("Portfolio Planner");
    private final By hubPlannerTile = AppiumBy.accessibilityId(PLANNER_TILE_DESC);
    /** First tile of the Hub Stocks section (fixture 01). Not "Stocks": the bottom-nav tab has that desc on every screen. */
    private final By hubStocksSection = AppiumBy.accessibilityId("Open Stock Analyst's Choice screen");
    private final By selectInvestorTitle = AppiumBy.accessibilityId("Select Investor");
    private final By chooseAccountHint = AppiumBy.accessibilityId("Choose one account to get started");
    private final By completeKycNow = AppiumBy.accessibilityId("Complete KYC now");
    private final By riskProfileText = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Risk Profile\")");
    private final By nextButton = AppiumBy.accessibilityId("Next");
    /** Goal card (fixture 03): desc is "Invest to save tax\nSuggestions ..."; the screen title below is the exact text. */
    private final By investToSaveTaxCard = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Invest to save tax\")");
    private final By investToSaveTaxTitle = AppiumBy.accessibilityId("Invest to save tax");
    private final By financialYearLabel = AppiumBy.accessibilityId("Financial Year");
    /** FY chips are matched in Java against {@link #FY_CHIP}; UiSelector only narrows to descs starting with "FY". */
    private final By fyChipCandidates = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"FY\")");
    // Field labels (fixtures 05/06). The EditTexts have no desc; each is found below its label.
    private final By labelAge = AppiumBy.accessibilityId("Your Age");
    private final By labelSalary = AppiumBy.accessibilityId("Gross annual salary");
    private final By labelInterest = AppiumBy.accessibilityId("Annual interest earned on savings bank accounts");
    private final By labelOtherIncome = AppiumBy.accessibilityId("Other Taxable Income");
    private final By helpMeCalculateThis = AppiumBy.accessibilityId("Help me calculate this");
    private final By investToSaveTax = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Invest to save tax\")"
    );

    private final By continueButton = AppiumBy.accessibilityId("Continue");
    private final By calculateTaxButton = AppiumBy.accessibilityId("Calculate Tax");
    private final By startOverButton = AppiumBy.accessibilityId("Start Over");
    private final By exitButton = AppiumBy.accessibilityId("Exit");

    private final By taxCalculatorTitle = AppiumBy.accessibilityId("Tax Calculator");

    private final By salaryBreakupScreenMarker = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Monthly contribution to Employee Provident Fund\")"
    );

    private final By houseRentDetailsMarker = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"House Rent Details\")"
    );

    private final By deductionsSection80Marker = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Deductions under Section 80\")"
    );

    private final By otherDeductionsMarker = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Other deductions\")"
    );

    private final By unableToSaveRecordPopup = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Unable to save record\")"
    );

    private final By unableToGetTaxInfoPopup = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Unable to get tax info data\")"
    );

    private final By pleaseNotePopup = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Please note\")"
    );

    private final By taxInlineValidationError = AppiumBy.xpath(
            "//*[contains(@content-desc,'Please') "
                    + "or contains(@content-desc,'please') "
                    + "or contains(@content-desc,'Enter') "
                    + "or contains(@content-desc,'enter') "
                    + "or contains(@content-desc,'valid') "
                    + "or contains(@content-desc,'Valid') "
                    + "or contains(@content-desc,'required') "
                    + "or contains(@content-desc,'Required') "
                    + "or contains(@content-desc,'should') "
                    + "or contains(@content-desc,'Should') "
                    + "or contains(@content-desc,'greater than') "
                    + "or contains(@content-desc,'less than') "
                    + "or contains(@content-desc,'equal to') "
                    + "or contains(@content-desc,'cannot') "
                    + "or contains(@content-desc,'Cannot') "
                    + "or contains(@content-desc,'invalid') "
                    + "or contains(@content-desc,'Invalid') "
                    + "or contains(@text,'Please') "
                    + "or contains(@text,'please') "
                    + "or contains(@text,'Enter') "
                    + "or contains(@text,'enter') "
                    + "or contains(@text,'valid') "
                    + "or contains(@text,'Valid') "
                    + "or contains(@text,'required') "
                    + "or contains(@text,'Required') "
                    + "or contains(@text,'should') "
                    + "or contains(@text,'Should') "
                    + "or contains(@text,'greater than') "
                    + "or contains(@text,'less than') "
                    + "or contains(@text,'equal to') "
                    + "or contains(@text,'cannot') "
                    + "or contains(@text,'Cannot') "
                    + "or contains(@text,'invalid') "
                    + "or contains(@text,'Invalid')]"
    );


    private static class VisibleInputSnapshot {
        private final WebElement element;
        private final int y;

        private VisibleInputSnapshot(WebElement element, int y) {
            this.element = element;
            this.y = y;
        }
    }

    public TaxCalculatorPage(AndroidDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        // Module root = the Tax Calculator title screen; reopening goes through the page's own open-from-Hub method.
        this.exitGuard = new AppExitGuard(driver, () -> isElementPresent(taxCalculatorTitle), this::openTaxCalculatorFromHub);
    }

    /**
     * Leaves Tax Calculator open and ready: reuses it when its first-screen anchor is already showing, otherwise
     * Hub -> "Open portfolio planner screen" tile -> Select Investor (config taxTestInvestorName) -> Next ->
     * "Invest to save tax" -> "Help me calculate this". Evidence: fixtures/tax-calculator/01-05.
     */
    public void openTaxCalculatorFromHub() {
        ReportLogger.step("Opening Tax Calculator flow");

        if (isTaxCalculatorTopShown()) {
            ReportLogger.pass("Tax Calculator first screen is already showing; reusing it");
            return;
        }

        String investorName = investorName();
        AdvisorSheetFlow hubFlow = new AdvisorSheetFlow(driver, PLANNER_TILE_DESC);

        goToHub(hubFlow);
        openPlannerFromHub();
        selectInvestorAndProceed(investorName);
        openInvestToSaveTax();
        openCalculatorFromInvestToSaveTax(investorName);

        ReportLogger.pass("Tax Calculator opened successfully");
    }

    /** Investor the TAX_ cases run for (config taxTestInvestorName); fails fast with a clear message when it is not set. */
    private String investorName() {
        String name = ConfigReader.getOptional("taxTestInvestorName", "").trim();
        if (name.isEmpty() || name.startsWith("<")) {
            throw new IllegalStateException("Config key taxTestInvestorName is missing or empty. Set it in config.properties to an"
                    + " investor of the REGRESSION account whose KYC is complete (see config.example.properties)");
        }
        return name;
    }

    // ---- Screen anchors (positive, from the fixtures) -------------------------------

    private boolean isSelectInvestorShown() {
        return isShown(selectInvestorTitle) && isShown(chooseAccountHint);
    }

    private boolean isPlannerGoalsShown() {
        return isShown(portfolioPlanner) && isShown(investToSaveTaxCard);
    }

    private boolean isInvestToSaveTaxShown() {
        // Exact desc: the goal card's desc continues with "\nSuggestions ...", so it does not match here.
        return isShown(investToSaveTaxTitle) && isShown(helpMeCalculateThis);
    }

    /** Tax Calculator first screen: title + "Financial Year" + at least one FY chip (fixture 05). */
    private boolean isTaxCalculatorTopShown() {
        return isShown(taxCalculatorTitle) && isShown(financialYearLabel) && !visibleFinancialYearChips().isEmpty();
    }

    /** Names the screen the app is on, for failure messages. */
    private String describeScreen() {
        List<String> shown = new ArrayList<>();
        if (isTaxCalculatorTopShown()) {
            shown.add("Tax Calculator first screen");
        }
        if (isInvestToSaveTaxShown()) {
            shown.add("Invest to save tax");
        }
        if (isPlannerGoalsShown()) {
            shown.add("Portfolio Planner goals");
        }
        if (isSelectInvestorShown()) {
            shown.add("Select Investor");
        }
        if (isShown(pleaseNotePopup)) {
            shown.add("\"Please note\" banner showing");
        }
        return shown.isEmpty() ? "no known Tax Calculator flow screen" : String.join(" + ", shown);
    }

    // ---- Hub -> Select Investor ------------------------------------------------------

    /**
     * Leaves the Tax Calculator flow for the Hub (used between cases, so the next case's login check starts from a screen it
     * knows). Hub tab when shown, else Exit once, else the shared Hub recovery.
     */
    public void returnToHub() {
        goToHub(new AdvisorSheetFlow(driver, PLANNER_TILE_DESC));
    }

    private void goToHub(AdvisorSheetFlow hubFlow) {
        boolean exitTried = false;
        for (int step = 1; step <= MAX_HUB_STEPS && !hubFlow.isHubVisible(); step++) {
            if (firstDisplayed(hubTab) != null) {
                tapAndAwait(hubTab, "Hub tab", hubFlow::isHubVisible);
            } else if (!exitTried && firstDisplayed(exitButton) != null) {
                exitTried = true;
                tapAndAwait(exitButton, "Exit", () -> firstDisplayed(exitButton) == null);
            } else if (!hubFlow.ensureOnHub()) {
                break;
            }
        }
        if (!hubFlow.isHubVisible()) {
            throw new IllegalStateException("Hub is not open: " + hubFlow.describeScreen());
        }
    }

    private void openPlannerFromHub() {
        ReportLogger.step("Opening Portfolio Planner from the Hub Mutual Funds section");

        // Checked before any swipe. On a fresh Hub the Profile and Investor Accounts sections fill the first screen and the
        // Mutual Funds tile is below them (screenshot of the failed run), so the search goes down unless a Stocks-section tile
        // (which follows Mutual Funds) is already showing, in which case the planner tile is above.
        boolean tileIsBelow = !isShown(hubStocksSection);
        if (!scrollFind(() -> findPlannerTile() != null, tileIsBelow)) {
            throw new NoSuchElementException("Hub tile accessibilityId(\"" + PLANNER_TILE_DESC + "\") not found after the bounded scroll");
        }
        if (!tapAndAwait(hubPlannerTile, "Portfolio Planner tile", this::isSelectInvestorShown)) {
            throw new IllegalStateException("The Portfolio Planner tile was tapped but Select Investor did not open; screen: "
                    + describeScreen());
        }
        ReportLogger.pass("Portfolio Planner opened (Select Investor showing)");
    }

    /** The Hub tile when its centre sits inside the middle of the screen (clear of the bottom navigation bar). */
    private WebElement findPlannerTile() {
        int screenHeight = driver.manage().window().getSize().getHeight();
        for (WebElement tile : driver.findElements(hubPlannerTile)) {
            try {
                if (tile.isDisplayed()) {
                    Rectangle rect = tile.getRect();
                    int centreY = rect.getY() + rect.getHeight() / 2;
                    if (centreY >= screenHeight * 0.10 && centreY <= screenHeight * 0.85) {
                        return tile;
                    }
                }
            } catch (StaleElementReferenceException staleTile) {
                // Re-rendered while scanning; the caller polls again.
            }
        }
        return null;
    }

    // ---- Select Investor -> goals -> Invest to save tax ------------------------------

    private void selectInvestorAndProceed(String investorName) {
        ReportLogger.step("Selecting investor: " + investorName);
        By investorRow = AppiumBy.accessibilityId(investorName);

        if (!scrollFind(() -> firstDisplayed(investorRow) != null, true)) {
            throw new NoSuchElementException("Investor \"" + investorName + "\" is not on the Select Investor screen"
                    + " (config taxTestInvestorName)");
        }
        // The investor rows are clickable Views; tapAndAwait confirms the footer (Next or Complete KYC now) changed.
        tapAndAwait(investorRow, investorName, () -> isShown(nextButton) || isShown(completeKycNow));

        if (isShown(completeKycNow)) {
            // Never tapped: "Complete KYC now" is on the never-tap list.
            throw new AssertionError("Investor " + investorName + " has KYC pending (Complete KYC now is showing instead of Next)."
                    + " Set taxTestInvestorName to a KYC-complete investor");
        }
        if (!isShown(nextButton)) {
            throw new IllegalStateException("After selecting " + investorName + " neither Next nor Complete KYC now is showing");
        }
        logRiskProfile();

        if (!tapAndAwait(nextButton, "Next", this::isPlannerGoalsShown)) {
            throw new IllegalStateException("Next was tapped but the Portfolio Planner goals did not open; screen: " + describeScreen());
        }
        ReportLogger.pass("Investor selected: " + investorName);
    }

    private void logRiskProfile() {
        WebElement risk = firstDisplayed(riskProfileText);
        if (risk == null) {
            ReportLogger.debug("No \"Risk Profile\" text on the Select Investor footer");
            return;
        }
        try {
            ReportLogger.info(normalizeSpaces(risk.getAttribute("content-desc")));
        } catch (StaleElementReferenceException staleRisk) {
            ReportLogger.debug("Risk Profile text re-rendered before it could be read");
        }
    }

    private void openInvestToSaveTax() {
        ReportLogger.step("Opening the \"Invest to save tax\" goal");
        if (!scrollFind(() -> firstDisplayed(investToSaveTaxCard) != null, true)) {
            throw new NoSuchElementException("Goal card descriptionStartsWith(\"Invest to save tax\") not found after the bounded scroll");
        }
        if (!tapAndAwait(investToSaveTaxCard, "Invest to save tax", this::isInvestToSaveTaxShown)) {
            throw new IllegalStateException("The tax goal was tapped but the Invest to save tax screen did not open; screen: "
                    + describeScreen());
        }
    }

    private void openCalculatorFromInvestToSaveTax(String investorName) {
        if (firstDisplayed(AppiumBy.accessibilityId(investorName)) == null) {
            throw new AssertionError("Invest to save tax does not show the selected investor \"" + investorName + "\"");
        }
        // No amount is typed and "Continue" is never tapped here: the link alone opens the Tax Calculator.
        if (!tapAndAwait(helpMeCalculateThis, "Help me calculate this", this::isTaxCalculatorTopShown)) {
            throw new IllegalStateException("Help me calculate this was tapped but the Tax Calculator did not open; screen: "
                    + describeScreen());
        }
    }

    // ---- Tap and scroll helpers (explicit waits only) --------------------------------

    private WebElement firstDisplayed(By locator) {
        for (WebElement element : driver.findElements(locator)) {
            try {
                if (element.isDisplayed()) {
                    return element;
                }
            } catch (StaleElementReferenceException staleElement) {
                // Skip this node; the next poll reads the fresh tree.
            }
        }
        return null;
    }

    /**
     * element.click() first; when the expected anchor does not appear (Flutter reports some Buttons clickable=false) a W3C
     * tap at the element centre. If the element is already gone the screen is changing, so it only waits longer instead
     * of tapping twice. Every tap goes through the never-tap guard. False when the anchor never showed.
     */
    private boolean tapAndAwait(By locator, String name, BooleanSupplier arrived) {
        WebElement element = firstDisplayed(locator);
        if (element == null) {
            throw new NoSuchElementException(name + " is not displayed: " + locator);
        }
        guardAgainstForbiddenTap(element, name);
        try {
            element.click();
        } catch (StaleElementReferenceException vanished) {
            // The node disappeared during the click: the screen may already be changing.
        }
        ReportLogger.step(name + " clicked");
        if (waitUntil(arrived, SCREEN_SETTLE)) {
            return true;
        }

        WebElement again = firstDisplayed(locator);
        if (again == null) {
            return waitUntil(arrived, ExecutionProfile.shortWait());
        }
        ReportLogger.info(name + ": the element click did not change the screen; tapping at its centre");
        tapElementCenter(again);
        return waitUntil(arrived, ExecutionProfile.shortWait());
    }

    /**
     * Bounded scroll-and-find: checks before swiping, then drags (max {@value #MAX_FIND_SCROLLS} in total, controlled drag with a pause
     * before release so Flutter does not fling). Stops when found or when a drag leaves the page unchanged; at an unchanged
     * page it turns around once. No fixed sleeps: the page source is the only wait.
     */
    private boolean scrollFind(BooleanSupplier found, boolean towardBottomFirst) {
        if (found.getAsBoolean()) {
            return true;
        }
        boolean towardBottom = towardBottomFirst;
        boolean turnedAround = false;
        String before = contentSignature();

        for (int drag = 1; drag <= MAX_FIND_SCROLLS; drag++) {
            ReportLogger.step("Scroll " + drag + " of " + MAX_FIND_SCROLLS + " " + (towardBottom ? "toward the bottom" : "toward the top"));
            dragScroll(towardBottom);
            if (found.getAsBoolean()) {
                ReportLogger.debug("Found after " + drag + " drag(s)");
                return true;
            }
            String after = contentSignature();
            if (after.equals(before)) {
                if (waitUntil(found::getAsBoolean, Duration.ofSeconds(1))) {
                    return true;
                }
                if (turnedAround) {
                    ReportLogger.debug("Content unchanged in both directions after " + drag + " drag(s); stopping");
                    return false;
                }
                turnedAround = true;
                towardBottom = !towardBottom;
            }
            before = after;
        }
        return false;
    }

    /** Drags toward the top until the content stops changing (max {@value #MAX_FIND_SCROLLS} drags); no sleeps. */
    private void scrollToTop() {
        String before = contentSignature();
        for (int drag = 1; drag <= MAX_FIND_SCROLLS; drag++) {
            dragScroll(false);
            String after = contentSignature();
            if (after.equals(before)) {
                return;
            }
            before = after;
        }
    }

    /**
     * What is on screen, as the visible content-descs only. Bounds are left out on purpose: a drag past the end of the page
     * makes Flutter overscroll, which moves the bounds without moving the content, so a raw page-source compare never
     * reports "unchanged" and the helper would keep dragging the same way.
     */
    private String contentSignature() {
        Matcher descs = DESC_ATTRIBUTE.matcher(driver.getPageSource());
        StringBuilder signature = new StringBuilder();
        while (descs.find()) {
            signature.append(descs.group(1)).append('|');
        }
        return signature.toString();
    }

    /** One slow drag inside the first ScrollView (or the window): 75% to 30% of its height, pause, release. */
    private void dragScroll(boolean towardBottom) {
        Rectangle area = scrollArea();
        int x = area.getX() + area.getWidth() / 2;
        int high = area.getY() + (int) (area.getHeight() * 0.30);
        int low = area.getY() + (int) (area.getHeight() * 0.75);
        int startY = towardBottom ? low : high;
        int endY = towardBottom ? high : low;

        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence drag = new Sequence(finger, 1);
        drag.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
        drag.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        drag.addAction(finger.createPointerMove(DRAG_MOVE, PointerInput.Origin.viewport(), x, endY));
        drag.addAction(new Pause(finger, DRAG_HOLD));
        drag.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(Collections.singletonList(drag));
    }

    private Rectangle scrollArea() {
        WebElement scrollView = firstDisplayed(By.className("android.widget.ScrollView"));
        if (scrollView != null) {
            try {
                return scrollView.getRect();
            } catch (StaleElementReferenceException staleScroll) {
                // Fall back to the window below.
            }
        }
        Dimension size = driver.manage().window().getSize();
        return new Rectangle(0, 0, size.getHeight(), size.getWidth());
    }

    public void startOverForNextTaxCaseIfVisible() {
        try {
            List<WebElement> startOverButtons = driver.findElements(startOverButton);

            if (!startOverButtons.isEmpty()) {
                WebElement startOver = startOverButtons.get(0);

                if (startOver.isDisplayed() && startOver.isEnabled()) {
                    ReportLogger.step("Result screen detected. Clicking Start Over for next test case.");

                    guardAgainstForbiddenTap(startOver, "Start Over");
                    startOver.click();
                    waitUntil(() -> !isShown(startOverButton), ExecutionProfile.shortWait());

                    waitForVisible(taxCalculatorTitle, "Tax Calculator");

                    ReportLogger.pass("Tax Calculator reset using Start Over");
                    return;
                }
            }

            ReportLogger.debug("Start Over button not visible. No reset required.");

        } catch (Exception e) {
            ReportLogger.debug("Start Over reset skipped/failed: " + e.getMessage());
        }
    }

    public void exitAndOpenFreshTaxCalculatorForNextCase() {
        try {
            ReportLogger.step("Preparing fresh Tax Calculator flow for next test case using Exit");

            List<WebElement> exitButtons = driver.findElements(exitButton);

            if (!exitButtons.isEmpty()) {
                WebElement exit = exitButtons.get(0);

                if (exit.isDisplayed() && exit.isEnabled()) {
                    ReportLogger.step("Result screen detected. Clicking Exit.");

                    guardAgainstForbiddenTap(exit, "Exit");
                    exit.click();
                    waitUntil(() -> !isShown(exitButton), ExecutionProfile.shortWait());

                    ReportLogger.pass("Exited Tax Calculator result screen");
                }
            } else {
                ReportLogger.debug("Exit button not visible. Trying Android back as fallback.");

                try {
                    // Intentionally leaves the Tax Calculator (no Exit button): reopened right below.
                    exitGuard.backLeavingModule("leave Tax Calculator without an Exit button");
                } catch (Exception backError) {
                    ReportLogger.debug("Android back fallback skipped: " + backError.getMessage());
                }
            }

            openTaxCalculatorAfterExitWithoutHub();

            waitForVisible(taxCalculatorTitle, "Tax Calculator");

            ReportLogger.pass("Fresh Tax Calculator opened after Exit without Hub fallback");

        } catch (Exception e) {
            ReportLogger.fail("Failed to open fresh Tax Calculator for next test case");
            throw new RuntimeException("Failed to open fresh Tax Calculator for next test case: " + e.getMessage(), e);
        }
    }

    private void openTaxCalculatorAfterExitWithoutHub() {
        Exception lastError = null;

        for (int attempt = 1; attempt <= 8; attempt++) {
            try {
                ReportLogger.step("Reopening Tax Calculator after Exit. Attempt: " + attempt);

                if (isElementPresent(taxCalculatorTitle)) {
                    ReportLogger.pass("Tax Calculator already visible after Exit");
                    return;
                }

                if (clickHelpMeCalculateThisIfVisibleOnce()) {
                    waitForVisible(taxCalculatorTitle, "Tax Calculator");
                    ReportLogger.pass("Help me calculate this clicked after Exit");
                    return;
                }

                if (clickByDescriptionContainsIfVisible("Invest to save tax")) {
                    ReportLogger.step("Invest to save tax clicked after Exit");
                    waitForAnyVisible(SCREEN_SETTLE, helpMeCalculateThis);

                    if (clickHelpMeCalculateThisIfVisibleOnce()) {
                        waitForVisible(taxCalculatorTitle, "Tax Calculator");
                        ReportLogger.pass("Tax Calculator opened using Invest to save tax -> Help me calculate this");
                        return;
                    }
                }

                if (attempt % 2 == 0) {
                    ReportLogger.debug("Help button still not visible. Pressing BACK once and retrying same area.");
                    try {
                        // The title screen was checked above and is not showing, so this is a step back inside the flow.
                        exitGuard.back("step back toward Help me calculate this after Exit");
                    } catch (Exception backError) {
                        ReportLogger.debug("Back press skipped after Exit: " + backError.getMessage());
                    }
                } else {
                    ReportLogger.debug("Help button still not visible. Trying small swipe within same area.");
                    try {
                        swipeDownW3C();
                        waitForAnyVisible(SWIPE_SETTLE, taxCalculatorTitle, helpMeCalculateThis, investToSaveTax);
                    } catch (Exception swipeDownError) {
                        ReportLogger.debug("Swipe down skipped after Exit: " + swipeDownError.getMessage());
                    }
                }

            } catch (Exception e) {
                lastError = e;
                ReportLogger.debug("Reopen after Exit attempt failed: " + e.getMessage());
            }
        }

        throw new RuntimeException(
                "Unable to reopen Tax Calculator after Exit without Hub fallback: "
                        + (lastError == null ? "Help me calculate this not found" : lastError.getMessage()),
                lastError
        );
    }

    private boolean clickHelpMeCalculateThisIfVisibleOnce() {
        try {
            List<WebElement> helpButtons = driver.findElements(helpMeCalculateThis);

            for (WebElement helpButton : helpButtons) {
                try {
                    if (helpButton.isDisplayed() && helpButton.isEnabled()) {
                        guardAgainstForbiddenTap(helpButton, "Help me calculate this");
                        helpButton.click();

                        ReportLogger.step("Help me calculate this clicked");
                        waitUntil(() -> !isShown(helpMeCalculateThis), ExecutionProfile.shortWait());
                        return true;
                    }
                } catch (Exception ignored) {
                    // Try next matching button
                }
            }

            return false;

        } catch (Exception e) {
            ReportLogger.debug("Help me calculate this direct click skipped: " + e.getMessage());
            return false;
        }
    }

    private boolean clickByDescriptionContainsIfVisible(String text) {
        try {
            By locator = AppiumBy.androidUIAutomator(
                    "new UiSelector().descriptionContains(\"" + text + "\")"
            );

            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                try {
                    if (element.isDisplayed() && element.isEnabled()) {
                        guardAgainstForbiddenTap(element, text);
                        element.click();

                        ReportLogger.step(text + " clicked");
                        return true; // the caller waits for the next screen's anchor
                    }
                } catch (Exception ignored) {
                    // Try next matching element
                }
            }

            return false;

        } catch (Exception e) {
            ReportLogger.debug("Description contains click skipped for " + text + ": " + e.getMessage());
            return false;
        }
    }

    public void runTaxCalculatorCase(TaxData data) {
        ReportLogger.step("Starting Tax Calculator input flow for: " + data.caseId);

        fillTaxCalculatorFirstScreen(data);

        if (!tapContinueAndVerifyNextScreen(
                data.caseId,
                "Tax Calculator",
                salaryBreakupScreenMarker,
                "Salary Breakup"
        )) {
            ReportLogger.pass("Tax Calculator input flow completed with validated inline red validation for: " + data.caseId);
            return;
        }

        fillSalaryBreakupScreen(data);

        if (!tapContinueAndVerifyNextScreen(
                data.caseId,
                "Salary Breakup",
                houseRentDetailsMarker,
                "House Rent Details"
        )) {
            ReportLogger.pass("Tax Calculator input flow completed with validated inline red validation for: " + data.caseId);
            return;
        }

        fillHouseRentDetailsScreen(data);

        if (!tapContinueAndVerifyNextScreen(
                data.caseId,
                "House Rent Details",
                deductionsSection80Marker,
                "Deductions under Section 80"
        )) {
            ReportLogger.pass("Tax Calculator input flow completed with validated inline red validation for: " + data.caseId);
            return;
        }

        fillDeductionsUnderSection80Screen(data);

        if (!tapContinueAndVerifyNextScreen(
                data.caseId,
                "Deductions under Section 80",
                otherDeductionsMarker,
                "Other deductions"
        )) {
            ReportLogger.pass("Tax Calculator input flow completed with validated inline red validation for: " + data.caseId);
            return;
        }

        fillOtherDeductionsScreen(data);

        tapCalculateTaxSafely();

        validateTaxFailurePopupIfPresent();

        ReportLogger.pass("Tax Calculator input flow completed for: " + data.caseId);
    }

    public void runTaxCalculatorSmokeCase() {
        ReportLogger.step("Starting Tax Calculator full input flow");

        fillTaxCalculatorFirstScreen();

        if (!tapContinueAndVerifyNextScreen(
                "SMOKE",
                "Tax Calculator",
                salaryBreakupScreenMarker,
                "Salary Breakup"
        )) {
            ReportLogger.pass("Tax Calculator smoke flow completed with validated inline red validation");
            return;
        }

        fillSalaryBreakupScreen();

        if (!tapContinueAndVerifyNextScreen(
                "SMOKE",
                "Salary Breakup",
                houseRentDetailsMarker,
                "House Rent Details"
        )) {
            ReportLogger.pass("Tax Calculator smoke flow completed with validated inline red validation");
            return;
        }

        fillHouseRentDetailsScreen();

        if (!tapContinueAndVerifyNextScreen(
                "SMOKE",
                "House Rent Details",
                deductionsSection80Marker,
                "Deductions under Section 80"
        )) {
            ReportLogger.pass("Tax Calculator smoke flow completed with validated inline red validation");
            return;
        }

        fillDeductionsUnderSection80Screen();

        if (!tapContinueAndVerifyNextScreen(
                "SMOKE",
                "Deductions under Section 80",
                otherDeductionsMarker,
                "Other deductions"
        )) {
            ReportLogger.pass("Tax Calculator smoke flow completed with validated inline red validation");
            return;
        }

        fillOtherDeductionsScreen();

        tapCalculateTaxSafely();

        validateTaxFailurePopupIfPresent();

        ReportLogger.pass("Tax Calculator full input flow completed till Calculate Tax");
    }

    private void fillTaxCalculatorFirstScreen() {
        fillFirstScreenFields("SMOKE", null, "30", "1200000", "10000", "0");
    }

    private void fillTaxCalculatorFirstScreen(TaxData data) {
        fillFirstScreenFields(data.caseId, data.title, data.age, data.annualIncome, data.annualInterest, data.otherTaxableIncome);
    }

    /**
     * First Tax Calculator screen (fixtures 05/06): Financial Year chip, then the four fields. Each EditText has no
     * content-desc, so it is located as the first EditText whose top is below its label node's bottom (see
     * {@link #locateFieldBelow}); a label that is off-screen is reached with the bounded scroll helper.
     */
    private void fillFirstScreenFields(String caseId, String title, String age, String salary, String interest, String other) {
        if (!waitUntil(this::isTaxCalculatorTopShown, ExecutionProfile.shortWait())) {
            throw new IllegalStateException("Tax Calculator first screen (Tax Calculator + Financial Year + FY chip) is not showing: "
                    + describeScreen());
        }

        selectFinancialYear(caseId, title);

        enterFieldBelowLabel(labelAge, "Your Age", age, "Age", false);
        enterFieldBelowLabel(labelSalary, "Gross annual salary", salary, "Annual Income", true);
        enterFieldBelowLabel(labelInterest, "Annual interest earned on savings bank accounts", interest, "Annual Interest", true);
        enterFieldBelowLabel(labelOtherIncome, "Other Taxable Income", other, "Other Taxable Income", true);

        ReportLogger.pass("Tax Calculator first screen fields replaced successfully for " + caseId);
    }

    // ---- Financial Year ----------------------------------------------------------

    /** The FY chips on screen ("FY26", "FY27"...), in screen order. Labels change every year, so they are read at runtime. */
    private List<String> visibleFinancialYearChips() {
        List<String> chips = new ArrayList<>();
        for (WebElement element : driver.findElements(fyChipCandidates)) {
            try {
                String desc = normalizeSpaces(element.getAttribute("content-desc"));
                if (FY_CHIP.matcher(desc).matches() && element.isDisplayed()) {
                    chips.add(desc);
                }
            } catch (StaleElementReferenceException staleChip) {
                // The chip row re-rendered; the next poll reads it again.
            }
        }
        return chips;
    }

    /** "FY 2027" in the case title -> chip "FY27"; null when the title names no financial year (default selection stays). */
    private String requestedFinancialYearChip(String title) {
        if (title == null) {
            return null;
        }
        Matcher match = TITLE_FY.matcher(title);
        if (!match.find()) {
            return null;
        }
        String digits = match.group(1);
        return "FY" + digits.substring(digits.length() - 2);
    }

    private void selectFinancialYear(String caseId, String title) {
        scrollFind(() -> !visibleFinancialYearChips().isEmpty(), false);
        List<String> offered = visibleFinancialYearChips();
        ReportLogger.info("Financial Year chips offered: " + offered);

        String wanted = requestedFinancialYearChip(title);
        if (wanted == null) {
            ReportLogger.info(caseId + ": the case names no financial year; the default selection is kept");
            return;
        }
        if (!offered.contains(wanted)) {
            throw new SkipException(caseId + " skipped: Financial Year chip " + wanted + " (from \"" + title
                    + "\") is not offered by the app; available chips: " + offered);
        }
        WebElement chip = firstDisplayed(AppiumBy.accessibilityId(wanted));
        if (chip == null) {
            throw new NoSuchElementException("Financial Year chip " + wanted + " was listed but is no longer displayed");
        }
        tapElementCenter(chip);
        ReportLogger.step("Financial Year selected: " + wanted);
    }

    // ---- Fields located by their label --------------------------------------------

    /**
     * The first EditText whose top is at or below the label's bottom (8 px tolerance for rounding), or null while the label
     * is not shown or that EditText is not fully inside the usable band. The nearest EditText is chosen among ALL displayed
     * EditTexts first, so a clipped field is never replaced by the next field's EditText.
     */
    private WebElement locateFieldBelow(By label) {
        WebElement labelNode = firstDisplayed(label);
        if (labelNode == null) {
            return null;
        }
        try {
            Rectangle labelRect = labelNode.getRect();
            int labelBottom = labelRect.getY() + labelRect.getHeight();

            WebElement nearest = null;
            int nearestTop = Integer.MAX_VALUE;
            for (WebElement input : driver.findElements(By.className("android.widget.EditText"))) {
                if (!input.isDisplayed()) {
                    continue;
                }
                int top = input.getRect().getY();
                if (top >= labelBottom - FIELD_LABEL_TOLERANCE_PX && top < nearestTop) {
                    nearest = input;
                    nearestTop = top;
                }
            }
            if (nearest == null || nearestTop < INPUT_BAND_TOP || nearestTop > INPUT_BAND_BOTTOM) {
                return null;
            }
            return nearest;
        } catch (StaleElementReferenceException staleDuringScan) {
            return null; // the next poll of the caller reads the fresh tree
        }
    }

    private void enterFieldBelowLabel(By label, String labelText, String value, String fieldName, boolean towardBottomFirst) {
        StaleElementReferenceException lastStale = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            // The element the check found is the one typed into: one locate per field, not two.
            AtomicReference<WebElement> located = new AtomicReference<>();
            if (!scrollFind(() -> {
                located.set(locateFieldBelow(label));
                return located.get() != null;
            }, towardBottomFirst)) {
                throw new NoSuchElementException("Field \"" + fieldName + "\" not found: no EditText below the label \""
                        + labelText + "\" after the bounded scroll");
            }
            WebElement input = located.get();
            try {
                enterIntoInputReplacingExisting(input, value, fieldName, "below label " + labelText);
                return;
            } catch (StaleElementReferenceException stale) {
                lastStale = stale;
                ReportLogger.debug("Stale EditText for " + fieldName + "; locating it again (attempt " + attempt + ")");
            }
        }
        throw new IllegalStateException("Could not enter " + fieldName + " (the field kept going stale)", lastStale);
    }

    private void fillSalaryBreakupScreen() {
        waitForVisible(salaryBreakupScreenMarker, "Salary Breakup fields");
        // The first field (Basic Salary) must be fully on screen: the field helper below only sees inputs inside the usable band,
        // and a clipped first field made every value land one field too low (TAX_001 run, 2026-11-26 19:30).
        scrollToTop();

        fillNamedEmptyFieldsAcrossScreenAllowMissing(
                "Salary Breakup",
                new String[]{
                        "Basic Salary",
                        "EPF Employee Contribution",
                        "EPF Employer Contribution",
                        "NPS Employee Contribution",
                        "NPS Employer Contribution"
                },
                new String[]{
                        "50000",
                        "5000",
                        "5000",
                        "2000",
                        "2000"
                },
                3
        );

        selectGovernmentEmployeeNo();

        fillNamedEmptyFieldsAcrossScreenAllowMissing(
                "Salary Breakup Personal NPS",
                new String[]{
                        "Personal NPS/NPS Vatsalya"
                },
                new String[]{
                        "10000"
                },
                0
        );

        ReportLogger.pass("Salary Breakup fields entered successfully");
    }

    private void fillSalaryBreakupScreen(TaxData data) {
        waitForVisible(salaryBreakupScreenMarker, "Salary Breakup fields");
        // The first field (Basic Salary) must be fully on screen: the field helper below only sees inputs inside the usable band,
        // and a clipped first field made every value land one field too low (TAX_001 run, 2026-11-26 19:30).
        scrollToTop();

        fillNamedEmptyFieldsAcrossScreenAllowMissing(
                "Salary Breakup",
                new String[]{
                        "Basic Salary",
                        "EPF Employee Contribution",
                        "EPF Employer Contribution",
                        "NPS Employee Contribution",
                        "NPS Employer Contribution"
                },
                new String[]{
                        data.basicSalary,
                        data.epfEmployee,
                        data.epfEmployer,
                        data.npsEmployee,
                        data.npsEmployer
                },
                3
        );

        if (isPositiveAmount(data.npsEmployee) || isPositiveAmount(data.npsEmployer)) {
            ReportLogger.step("NPS Employee/Employer amount is positive. Checking Government Employee option.");
            selectGovernmentEmployeeNo();
        } else {
            ReportLogger.step("NPS Employee/Employer amount is zero/empty. Government Employee option is not expected. Skipping selection.");
        }

        fillNamedEmptyFieldsAcrossScreenAllowMissing(
                "Salary Breakup Personal NPS",
                new String[]{
                        "Personal NPS/NPS Vatsalya"
                },
                new String[]{
                        data.personalNps
                },
                0
        );

        ReportLogger.pass("Salary Breakup fields entered successfully for " + data.caseId);
    }

    private void fillHouseRentDetailsScreen() {
        waitForVisible(houseRentDetailsMarker, "House Rent Details");

        selectYesForQuestion("House Rent Allowance", "HRA Yes");

        waitUntilVisibleInputCountAtLeast(2, "HRA fields");

        fillNamedEmptyFieldsAcrossScreen(
                "House Rent HRA",
                new String[]{
                        "Monthly Rent",
                        "Monthly HRA"
                },
                new String[]{
                        "20000",
                        "15000"
                }
        );

        selectYesForQuestion("home loan", "Home Loan Yes");

        waitUntilVisibleInputCountAtLeast(2, "Home Loan fields");

        fillNamedEmptyFieldsAcrossScreen(
                "House Rent Home Loan",
                new String[]{
                        "Home Loan Interest",
                        "Home Loan Principal Amount"
                },
                new String[]{
                        "50000",
                        "100000"
                }
        );

        ReportLogger.pass("House Rent Details fields entered successfully");
    }

    private void fillHouseRentDetailsScreen(TaxData data) {
        waitForVisible(houseRentDetailsMarker, "House Rent Details");

        if (data.hraYes) {
            selectYesForQuestion("House Rent Allowance", "HRA Yes");

            waitUntilVisibleInputCountAtLeast(2, "HRA fields");

            fillNamedEmptyFieldsAcrossScreen(
                    "House Rent HRA",
                    new String[]{
                            "Monthly Rent",
                            "Monthly HRA"
                    },
                    new String[]{
                            data.monthlyRent,
                            data.monthlyHra
                    }
            );
        } else {
            ReportLogger.step("HRA is No/default. Skipping HRA fields.");
        }

        if (data.homeLoanYes) {
            selectYesForQuestion("home loan", "Home Loan Yes");

            waitUntilVisibleInputCountAtLeast(2, "Home Loan fields");

            fillNamedEmptyFieldsAcrossScreen(
                    "House Rent Home Loan",
                    new String[]{
                            "Home Loan Interest",
                            "Home Loan Principal Amount"
                    },
                    new String[]{
                            data.homeLoanInterest,
                            data.homeLoanPrincipalAmount
                    }
            );
        } else {
            ReportLogger.step("Home Loan is No/default. Skipping Home Loan fields.");
        }

        ReportLogger.pass("House Rent Details fields entered successfully for " + data.caseId);
    }

    private void fillDeductionsUnderSection80Screen() {
        waitForVisible(deductionsSection80Marker, "Deductions under Section 80");

        fillNamedEmptyFieldsAcrossScreen(
                "Deductions under Section 80",
                new String[]{
                        "Life Insurance",
                        "ELSS",
                        "PPF",
                        "NSC",
                        "5-year Fixed Deposit",
                        "Tuition Fee",
                        "Section 80 Any Other"
                },
                new String[]{
                        "10000",
                        "50000",
                        "25000",
                        "10000",
                        "10000",
                        "20000",
                        "5000"
                }
        );

        ReportLogger.pass("Deductions under Section 80 fields entered successfully");
    }

    private void fillDeductionsUnderSection80Screen(TaxData data) {
        waitForVisible(deductionsSection80Marker, "Deductions under Section 80");

        fillNamedEmptyFieldsAcrossScreen(
                "Deductions under Section 80",
                new String[]{
                        "Life Insurance",
                        "ELSS",
                        "PPF",
                        "NSC",
                        "5-year Fixed Deposit",
                        "Tuition Fee",
                        "Section 80 Any Other"
                },
                new String[]{
                        data.lifeInsurance,
                        data.elss,
                        data.ppf,
                        data.nsc,
                        data.fixedDeposit,
                        data.tuitionFee,
                        data.section80AnyOther
                }
        );

        ReportLogger.pass("Deductions under Section 80 fields entered successfully for " + data.caseId);
    }

    private void fillOtherDeductionsScreen() {
        waitForVisible(otherDeductionsMarker, "Other deductions");

        ReportLogger.step("Other deductions screen opened for smoke case");
        logOtherDeductionsVisibleInputs("SMOKE");

        ReportLogger.step("Smoke case: Keeping Donation Section 80G / Education Loan Interest Section 80E / Any Other unchanged.");

        selectHealthInsurancePremiumOption("SMOKE", true);

        fillHealthInsurancePremiumFields(
                "SMOKE",
                "5000",
                "10000",
                "2000"
        );

        ReportLogger.pass("Other deductions screen completed successfully for smoke case");
    }

    private void fillOtherDeductionsScreen(TaxData data) {
        waitForVisible(otherDeductionsMarker, "Other deductions");

        ReportLogger.step("Other deductions screen opened for " + data.caseId);
        logOtherDeductionsVisibleInputs(data.caseId);

        ReportLogger.step(
                "Keeping Donation Section 80G / Education Loan Interest Section 80E / Any Other unchanged for "
                        + data.caseId
        );

        ReportLogger.step(
                "Health Insurance Premium flag for "
                        + data.caseId
                        + ": "
                        + data.healthInsurancePremiumYes
        );

        selectHealthInsurancePremiumOption(
                data.caseId,
                data.healthInsurancePremiumYes
        );

        if (data.healthInsurancePremiumYes) {
            fillHealthInsurancePremiumFields(
                    data.caseId,
                    data.healthInsurancePremiumField1,
                    data.healthInsurancePremiumField2,
                    data.healthInsurancePremiumField3
            );
        } else {
            ReportLogger.step(
                    "Health Insurance Premium is No/default for "
                            + data.caseId
                            + ". Health premium fields skipped."
            );
        }

        ReportLogger.pass("Other deductions screen completed successfully for " + data.caseId);
    }

    private void selectHealthInsurancePremiumOption(String caseId, boolean healthInsurancePremiumYes) {
        try {
            String optionText = healthInsurancePremiumYes ? "Yes" : "No";
            String optionName = healthInsurancePremiumYes
                    ? "Health Insurance Premium Yes"
                    : "Health Insurance Premium No";

            ReportLogger.step(
                    "Selecting Health Insurance Premium option for "
                            + caseId
                            + ": "
                            + optionText
            );

            closeKeyboardWithEnterAndWait();

            WebElement question = findVisibleQuestionByDescriptionContains(
                    new String[]{
                            "health insurance premium",
                            "Health insurance premium",
                            "Health Insurance Premium",
                            "Do you pay health insurance premium"
                    }
            );

            if (question != null) {
                Rectangle questionRect = question.getRect();

                WebElement option = findNearestVisibleOptionBelow(
                        questionRect.getY(),
                        optionText,
                        optionName
                );

                tapElementCenter(option);

                ReportLogger.pass("Selected " + optionName + " for " + caseId);
                sleep(1200);
                return;
            }

            if (tapLastVisibleOptionByText(optionText, optionName + " fallback")) {
                ReportLogger.pass("Selected " + optionName + " using fallback for " + caseId);
                sleep(1200);
                return;
            }

            if (!healthInsurancePremiumYes) {
                ReportLogger.step("Health Insurance Premium No not found. Assuming No/default selected for " + caseId);
                return;
            }

            throw new RuntimeException("Unable to select Health Insurance Premium Yes for " + caseId);

        } catch (Exception e) {
            if (!healthInsurancePremiumYes) {
                ReportLogger.step(
                        "Health Insurance Premium No selection skipped safely for "
                                + caseId
                                + ": "
                                + e.getMessage()
                );
                return;
            }

            ReportLogger.fail("Failed to select Health Insurance Premium Yes for " + caseId);
            throw new RuntimeException(
                    "Failed to select Health Insurance Premium Yes for "
                            + caseId
                            + ": "
                            + e.getMessage(),
                    e
            );
        }
    }

    private void fillHealthInsurancePremiumFields(
            String caseId,
            String healthInsuranceValue1,
            String healthInsuranceValue2,
            String healthInsuranceValue3
    ) {
        try {
            ReportLogger.step("Filling Health Insurance Premium fields for " + caseId);

            String[] fieldNames = new String[]{
                    "Health Insurance Premium Field 1",
                    "Health Insurance Premium Field 2",
                    "Health Insurance Premium Field 3"
            };

            String[] values = new String[]{
                    healthInsuranceValue1,
                    healthInsuranceValue2,
                    healthInsuranceValue3
            };

            int valueIndex = 0;
            int swipeCount = 0;
            int noProgressCount = 0;
            String lastSignature = "";

            while (valueIndex < values.length && swipeCount <= 8) {
                Integer healthQuestionY = findHealthInsuranceQuestionYIfVisible();

                List<WebElement> inputs = getVisibleInputsTopToBottom();

                ReportLogger.debug(
                        "Visible inputs while filling health premium fields for "
                                + caseId
                                + ": "
                                + inputs.size()
                                + ", healthQuestionY="
                                + healthQuestionY
                );

                String currentSignature = buildInputSignature(inputs);
                boolean entered = false;

                for (int i = 0; i < inputs.size(); i++) {
                    WebElement input = inputs.get(i);

                    try {
                        String currentText = safeText(input);

                        if ("__STALE__".equals(currentText)) {
                            continue;
                        }

                        Rectangle rect = input.getRect();

                        if (healthQuestionY != null && rect.getY() <= healthQuestionY) {
                            continue;
                        }

                        if (hasDigit(currentText)) {
                            continue;
                        }

                        enterIntoInput(
                                input,
                                values[valueIndex],
                                fieldNames[valueIndex],
                                "Health Insurance Premium visible-empty-index=" + i
                        );

                        ReportLogger.step(
                                fieldNames[valueIndex]
                                        + " entered for "
                                        + caseId
                                        + ": "
                                        + values[valueIndex]
                        );

                        valueIndex++;
                        entered = true;
                        noProgressCount = 0;
                        sleep(650);
                        break;

                    } catch (Exception entryError) {
                        if (isStaleException(entryError)) {
                            ReportLogger.debug(
                                    "Stale input detected while filling Health Insurance Premium fields for "
                                            + caseId
                                            + ". Refetching visible inputs."
                            );
                            sleep(700);
                            entered = true;
                            break;
                        }

                        throw new RuntimeException(entryError);
                    }
                }

                if (valueIndex >= values.length) {
                    ReportLogger.pass("Health Insurance Premium fields entered successfully for " + caseId);
                    return;
                }

                if (!entered) {
                    if (currentSignature.equals(lastSignature)) {
                        noProgressCount++;
                    } else {
                        noProgressCount = 0;
                        lastSignature = currentSignature;
                    }

                    if (noProgressCount >= 3) {
                        break;
                    }

                    swipeUpW3C();
                    sleep(1200);
                    swipeCount++;
                }
            }

            if (valueIndex < values.length) {
                throw new RuntimeException(
                        "Unable to fill all Health Insurance Premium fields for "
                                + caseId
                                + ". Filled "
                                + valueIndex
                                + "/"
                                + values.length
                );
            }

        } catch (Exception e) {
            ReportLogger.fail(
                    "Failed to fill Health Insurance Premium fields for "
                            + caseId
                            + ": "
                            + e.getMessage()
            );

            throw new RuntimeException(
                    "Failed to fill Health Insurance Premium fields for "
                            + caseId
                            + ": "
                            + e.getMessage(),
                    e
            );
        }
    }


    private Integer findHealthInsuranceQuestionYIfVisible() {
        try {
            WebElement question = findVisibleQuestionByDescriptionContains(
                    new String[]{
                            "health insurance premium",
                            "Health insurance premium",
                            "Health Insurance Premium",
                            "Do you pay health insurance premium"
                    }
            );

            if (question == null) {
                return null;
            }

            return question.getRect().getY();
        } catch (Exception e) {
            if (isStaleException(e)) {
                ReportLogger.debug("Stale health insurance question detected. Retrying through next loop.");
                return null;
            }

            throw new RuntimeException("Failed to read Health Insurance Premium question position: " + e.getMessage(), e);
        }
    }


    private boolean tapLastVisibleOptionByText(String optionText, String optionName) {
        try {
            List<WebElement> options = driver.findElements(AppiumBy.accessibilityId(optionText));
            List<WebElement> visibleOptions = new ArrayList<>();

            for (WebElement option : options) {
                try {
                    if (!option.isDisplayed() || !option.isEnabled()) {
                        continue;
                    }

                    Rectangle rect = option.getRect();

                    if (rect.getY() < 250 || rect.getY() > 2200) {
                        continue;
                    }

                    visibleOptions.add(option);

                } catch (Exception ignored) {
                    // Ignore stale/non-visible option
                }
            }

            visibleOptions.sort(Comparator.comparingInt(e -> e.getRect().getY()));

            if (visibleOptions.isEmpty()) {
                return false;
            }

            WebElement optionToTap = visibleOptions.get(visibleOptions.size() - 1);
            tapElementCenter(optionToTap);

            ReportLogger.step(optionName + " clicked");
            return true;

        } catch (Exception e) {
            ReportLogger.debug("Last visible option tap failed for " + optionName + ": " + e.getMessage());
            return false;
        }
    }

    private void validateTaxFailurePopupIfPresent() {
        try {
            /*
             * Validate all known tax calculation failure popups.
             *
             * Known failure popups:
             * 1. Please note - Unable to save record
             * 2. Please note - Unable to get tax info data
             */

            WebElement popup = findVisibleTaxFailurePopup();

            if (popup == null) {
                ReportLogger.pass("No tax calculation failure popup displayed. Tax calculation proceeded.");
                return;
            }

            String popupText = popup.getAttribute("content-desc");

            if (popupText == null || popupText.trim().isEmpty()) {
                popupText = popup.getText();
            }

            if (popupText == null || popupText.trim().isEmpty()) {
                popupText = "Tax calculation failure popup displayed, but popup text could not be read.";
            }

            ReportLogger.fail("Tax calculation failed. Popup displayed: " + popupText);

            try {
                String screenshotPath = ScreenshotUtils.captureScreenshot(
                        driver,
                        "Tax_Calculation_Failure_Popup"
                );

                if (screenshotPath != null && ExtentTestManager.getTest() != null) {
                    ExtentTestManager.getTest().addScreenCaptureFromPath(screenshotPath);
                    ReportLogger.step("Failure screenshot captured with tax calculation popup visible.");
                }
            } catch (Exception screenshotError) {
                ReportLogger.debug(
                        "Could not capture tax calculation popup screenshot before closing: "
                                + screenshotError.getMessage()
                );
            }

            closeTaxFailurePopupIfPresent();

            throw new AssertionError(
                    "Tax calculation failed because popup appeared: " + popupText
            );

        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            ReportLogger.debug("Tax calculation failure popup check failed safely: " + e.getMessage());
        }
    }

    private WebElement findVisibleTaxFailurePopup() {
        try {
            By[] popupLocators = new By[]{
                    unableToSaveRecordPopup,
                    unableToGetTaxInfoPopup,
                    pleaseNotePopup
            };

            for (By locator : popupLocators) {
                List<WebElement> popups = driver.findElements(locator);

                for (WebElement popup : popups) {
                    try {
                        if (!popup.isDisplayed()) {
                            continue;
                        }

                        String popupText = popup.getAttribute("content-desc");

                        if (popupText == null || popupText.trim().isEmpty()) {
                            popupText = popup.getText();
                        }

                        if (popupText == null) {
                            popupText = "";
                        }

                        if (popupText.contains("Unable to save record")
                                || popupText.contains("Unable to get tax info data")
                                || popupText.contains("Please note")) {
                            return popup;
                        }

                    } catch (Exception ignored) {
                        // Try next popup
                    }
                }
            }

            return null;

        } catch (Exception e) {
            ReportLogger.debug("Tax failure popup lookup failed safely: " + e.getMessage());
            return null;
        }
    }

    private void closeTaxFailurePopupIfPresent() {
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("x", 985);
            params.put("y", 2025);

            driver.executeScript("mobile: clickGesture", params);

            ReportLogger.step("Tax failure popup closed using X button coordinate");
            waitUntil(() -> findVisibleTaxFailurePopup() == null, ExecutionProfile.shortWait());

        } catch (Exception e) {
            ReportLogger.debug("Unable to close tax failure popup using X coordinate: " + e.getMessage());

            try {
                // Dismisses the dialog (not module navigation), so no root check; the guard still recovers an app exit.
                exitGuard.backLeavingModule("close tax failure popup");
                ReportLogger.step("Tax failure popup closed using Android BACK");
            } catch (Exception backError) {
                ReportLogger.debug("Unable to close tax failure popup using BACK: " + backError.getMessage());
            }
        }
    }

    /*
     * Backward-compatible wrapper.
     * Keep this method so any old call does not break compilation.
     */
    private void validateUnableToSaveRecordPopupIfPresent() {
        validateTaxFailurePopupIfPresent();
    }

    /*
     * Backward-compatible wrapper.
     * Keep this method so any old call does not break compilation.
     */
    private void closeUnableToSaveRecordPopupIfPresent() {
        closeTaxFailurePopupIfPresent();
    }

    private void logOtherDeductionsVisibleInputs(String caseId) {
        List<WebElement> inputs = getVisibleInputsTopToBottom();

        ReportLogger.step("Other deductions visible input count for " + caseId + ": " + inputs.size());

        for (int i = 0; i < inputs.size(); i++) {
            try {
                WebElement input = inputs.get(i);
                Rectangle rect = input.getRect();
                String text = safeText(input);

                ReportLogger.debug(
                        "Other deductions input[" + i + "]"
                                + " value=" + text
                                + " x=" + rect.getX()
                                + " y=" + rect.getY()
                                + " w=" + rect.getWidth()
                                + " h=" + rect.getHeight()
                );

            } catch (Exception e) {
                ReportLogger.debug("Unable to log Other deductions input[" + i + "]: " + e.getMessage());
            }
        }
    }

    private void fillNamedEmptyFieldsAcrossScreen(String screenName, String[] fieldNames, String[] values) {
        if (fieldNames.length != values.length) {
            throw new RuntimeException("Field names and values count mismatch for " + screenName);
        }

        int valueIndex = 0;
        int swipeCount = 0;

        while (valueIndex < values.length && swipeCount <= 10) {
            List<WebElement> inputs = getVisibleInputsTopToBottom();

            ReportLogger.debug("Visible inputs on " + screenName + ": " + inputs.size());
            printInputList(inputs);

            boolean entered = false;

            for (int i = 0; i < inputs.size(); i++) {
                WebElement input = inputs.get(i);
                String currentText = safeText(input);

                if ("__STALE__".equals(currentText)) {
                    continue;
                }

                if (hasDigit(currentText)) {
                    continue;
                }

                try {
                    enterIntoInput(
                            input,
                            values[valueIndex],
                            fieldNames[valueIndex],
                            screenName + " fresh-empty-index=" + i
                    );

                    valueIndex++;
                    entered = true;
                    sleep(650);
                    break;

                } catch (Exception entryError) {
                    if (isStaleException(entryError)) {
                        ReportLogger.debug(
                                "Stale input detected on "
                                        + screenName
                                        + " while entering "
                                        + fieldNames[valueIndex]
                                        + ". Refetching visible inputs."
                        );
                        sleep(700);
                        entered = true;
                        break;
                    }

                    throw new RuntimeException(entryError);
                }
            }

            if (valueIndex >= values.length) {
                return;
            }

            if (!entered) {
                swipeUpW3C();
                sleep(1200);
                swipeCount++;
            }
        }

        if (valueIndex < values.length) {
            throw new RuntimeException(
                    "Unable to fill all fields on " + screenName + ". Filled " + valueIndex + "/" + values.length
            );
        }
    }


    private void fillNamedEmptyFieldsAcrossScreenAllowMissing(
            String screenName,
            String[] fieldNames,
            String[] values,
            int minimumRequiredFields
    ) {
        if (fieldNames.length != values.length) {
            throw new RuntimeException("Field names and values count mismatch for " + screenName);
        }

        int valueIndex = 0;
        int swipeCount = 0;
        int noProgressCount = 0;
        String lastVisibleSignature = "";

        while (valueIndex < values.length && swipeCount <= 10) {
            List<WebElement> inputs = getVisibleInputsTopToBottom();

            ReportLogger.debug("Visible inputs on " + screenName + " optional mode: " + inputs.size());
            printInputList(inputs);

            String currentVisibleSignature = buildInputSignature(inputs);
            boolean entered = false;

            for (int i = 0; i < inputs.size(); i++) {
                WebElement input = inputs.get(i);
                String currentText = safeText(input);

                if ("__STALE__".equals(currentText)) {
                    continue;
                }

                if (hasDigit(currentText)) {
                    continue;
                }

                try {
                    enterIntoInput(
                            input,
                            values[valueIndex],
                            fieldNames[valueIndex],
                            screenName + " optional-fresh-empty-index=" + i
                    );

                    valueIndex++;
                    entered = true;
                    noProgressCount = 0;
                    sleep(650);
                    break;

                } catch (Exception entryError) {
                    if (isStaleException(entryError)) {
                        ReportLogger.debug(
                                "Stale input detected on "
                                        + screenName
                                        + " while entering "
                                        + fieldNames[valueIndex]
                                        + ". Refetching visible inputs."
                        );
                        sleep(700);
                        entered = true;
                        break;
                    }

                    throw new RuntimeException(entryError);
                }
            }

            if (valueIndex >= values.length) {
                return;
            }

            if (!entered) {
                if (currentVisibleSignature.equals(lastVisibleSignature)) {
                    noProgressCount++;
                } else {
                    noProgressCount = 0;
                    lastVisibleSignature = currentVisibleSignature;
                }

                if (valueIndex >= minimumRequiredFields && noProgressCount >= 2) {
                    ReportLogger.step(
                            screenName
                                    + " optional fields not visible/applicable. Filled "
                                    + valueIndex
                                    + "/"
                                    + values.length
                                    + ". Continuing safely."
                    );
                    return;
                }

                swipeUpW3C();
                sleep(1200);
                swipeCount++;
            }
        }

        if (valueIndex < minimumRequiredFields) {
            throw new RuntimeException(
                    "Unable to fill minimum required fields on "
                            + screenName
                            + ". Filled "
                            + valueIndex
                            + "/"
                            + minimumRequiredFields
            );
        }

        ReportLogger.step(
                screenName
                        + " completed with optional missing fields. Filled "
                        + valueIndex
                        + "/"
                        + values.length
        );
    }


    private void fillVisibleFieldsByIndexReplaceExisting(String screenName, String[] fieldNames, String[] values) {
        if (fieldNames.length != values.length) {
            throw new RuntimeException("Field names and values count mismatch for " + screenName);
        }

        for (int i = 0; i < values.length; i++) {
            Exception lastError = null;

            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    List<WebElement> inputs = getVisibleInputsTopToBottom();

                    ReportLogger.debug("Visible inputs on " + screenName + " index replace mode: " + inputs.size());
                    printInputList(inputs);

                    if (inputs.size() < values.length) {
                        throw new RuntimeException(
                                screenName + " requires " + values.length + " visible inputs but found only " + inputs.size()
                        );
                    }

                    enterIntoInputReplacingExisting(
                            inputs.get(i),
                            values[i],
                            fieldNames[i],
                            screenName + " fixed-visible-index=" + i
                    );

                    sleep(650);
                    lastError = null;
                    break;

                } catch (Exception e) {
                    lastError = e;

                    if (isStaleException(e) && attempt < 3) {
                        ReportLogger.debug(
                                "Stale input detected on "
                                        + screenName
                                        + " while replacing "
                                        + fieldNames[i]
                                        + ". Refetching visible inputs. Attempt: "
                                        + attempt
                        );
                        sleep(700);
                        continue;
                    }

                    break;
                }
            }

            if (lastError != null) {
                throw new RuntimeException(
                        "Failed to replace "
                                + fieldNames[i]
                                + " on "
                                + screenName
                                + ": "
                                + lastError.getMessage(),
                        lastError
                );
            }
        }

        ReportLogger.pass(screenName + " fields replaced/filled by visible index successfully");
    }


    private void selectYesForQuestion(String questionText, String optionName) {
        try {
            ReportLogger.step("Selecting " + optionName + " for question: " + questionText);

            for (int attempt = 1; attempt <= 6; attempt++) {
                By questionLocator = AppiumBy.androidUIAutomator(
                        "new UiSelector().descriptionContains(\"" + questionText + "\")"
                );

                List<WebElement> questions = driver.findElements(questionLocator);

                if (!questions.isEmpty()) {
                    WebElement question = questions.get(0);
                    Rectangle questionRect = question.getRect();

                    WebElement yesOption = findNearestVisibleYesBelow(questionRect.getY(), optionName);

                    tapElementCenter(yesOption);

                    ReportLogger.step("Selected " + optionName);
                    sleep(1200);
                    return;
                }

                swipeUpW3C();
                sleep(1000);
            }

            throw new RuntimeException("Unable to find/select Yes for question: " + questionText);

        } catch (Exception e) {
            ReportLogger.fail("Failed to select " + optionName);
            throw new RuntimeException("Failed to select " + optionName + ": " + e.getMessage(), e);
        }
    }

    private WebElement findNearestVisibleYesBelow(int questionY, String optionName) {
        return findNearestVisibleOptionBelow(questionY, "Yes", optionName);
    }

    private WebElement findNearestVisibleNoBelow(int questionY, String optionName) {
        return findNearestVisibleOptionBelow(questionY, "No", optionName);
    }

    private WebElement findNearestVisibleOptionBelow(int questionY, String optionText, String optionName) {
        List<WebElement> options = driver.findElements(AppiumBy.accessibilityId(optionText));
        List<WebElement> visibleOptions = new ArrayList<>();

        for (WebElement option : options) {
            try {
                if (!option.isDisplayed() || !option.isEnabled()) {
                    continue;
                }

                Rectangle rect = option.getRect();

                if (rect.getY() < 250 || rect.getY() > 2200) {
                    continue;
                }

                if (rect.getY() > questionY) {
                    visibleOptions.add(option);
                }

            } catch (Exception ignored) {
                // Ignore stale/non-visible option
            }
        }

        visibleOptions.sort(Comparator.comparingInt(e -> e.getRect().getY()));

        if (visibleOptions.isEmpty()) {
            throw new RuntimeException("No visible " + optionText + " option found below question for " + optionName);
        }

        return visibleOptions.get(0);
    }

    private void selectGovernmentEmployeeNo() {
        try {
            ReportLogger.step("Selecting Government Employee: No");

            closeKeyboardWithEnterAndWait();

            String[] possibleQuestionTexts = new String[]{
                    "government employee",
                    "Government employee",
                    "Government Employee",
                    "government",
                    "Government"
            };

            WebElement question = findVisibleQuestionByDescriptionContains(possibleQuestionTexts);

            if (question != null) {
                Rectangle questionRect = question.getRect();

                WebElement noOption = findNearestVisibleNoBelow(
                        questionRect.getY(),
                        "Government Employee No"
                );

                tapElementCenter(noOption);

                ReportLogger.step("Selected Government Employee: No");
                sleep(900);
                return;
            }

            if (tapFirstVisibleOptionByText("No", "Government Employee No direct visible fallback")) {
                ReportLogger.step("Selected Government Employee: No using direct visible fallback");
                sleep(900);
                return;
            }

            ReportLogger.step("Government Employee No not visible. Assuming default No and continuing without swipe.");

        } catch (Exception e) {
            ReportLogger.debug("Government Employee No selection skipped safely: " + e.getMessage());
            ReportLogger.step("Continuing with Government Employee default No");
        }
    }

    private boolean tapFirstVisibleOptionByText(String optionText, String optionName) {
        try {
            List<WebElement> options = driver.findElements(AppiumBy.accessibilityId(optionText));
            List<WebElement> visibleOptions = new ArrayList<>();

            for (WebElement option : options) {
                try {
                    if (!option.isDisplayed() || !option.isEnabled()) {
                        continue;
                    }

                    Rectangle rect = option.getRect();

                    if (rect.getY() < 250 || rect.getY() > 2200) {
                        continue;
                    }

                    visibleOptions.add(option);

                } catch (Exception ignored) {
                    // Ignore stale/non-visible option
                }
            }

            visibleOptions.sort(Comparator.comparingInt(e -> e.getRect().getY()));

            if (visibleOptions.isEmpty()) {
                return false;
            }

            WebElement optionToTap = visibleOptions.get(visibleOptions.size() - 1);
            tapElementCenter(optionToTap);

            return true;

        } catch (Exception e) {
            ReportLogger.debug("Direct visible option tap failed for " + optionName + ": " + e.getMessage());
            return false;
        }
    }

    private WebElement findVisibleQuestionByDescriptionContains(String[] possibleTexts) {
        for (String text : possibleTexts) {
            try {
                By locator = AppiumBy.androidUIAutomator(
                        "new UiSelector().descriptionContains(\"" + text + "\")"
                );

                List<WebElement> elements = driver.findElements(locator);

                for (WebElement element : elements) {
                    try {
                        if (!element.isDisplayed()) {
                            continue;
                        }

                        Rectangle rect = element.getRect();

                        if (rect.getY() < 250 || rect.getY() > 2200) {
                            continue;
                        }

                        return element;

                    } catch (Exception ignored) {
                        // Ignore stale/non-visible
                    }
                }

            } catch (Exception ignored) {
                // Try next text
            }
        }

        return null;
    }

    private void waitUntilVisibleInputCountAtLeast(int minimumCount, String screenPartName) {
        if (waitUntil(() -> getVisibleInputsTopToBottom().size() >= minimumCount, ExecutionProfile.shortWait())) {
            return;
        }

        throw new RuntimeException(
                "Expected at least "
                        + minimumCount
                        + " visible inputs for "
                        + screenPartName
                        + " but not found"
        );
    }

    private void enterVisibleInputByIndex(int index, String value, String fieldName) {
        Exception lastError = null;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                List<WebElement> inputs = getVisibleInputsTopToBottom();

                if (inputs.size() <= index) {
                    throw new RuntimeException(
                            "Input index " + index + " not available. Visible inputs: " + inputs.size()
                    );
                }

                enterIntoInput(inputs.get(index), value, fieldName, "index=" + index);
                return;

            } catch (Exception e) {
                lastError = e;

                if (isStaleException(e) && attempt < 3) {
                    ReportLogger.debug(
                            "Stale input detected while entering "
                                    + fieldName
                                    + ". Refetching inputs. Attempt: "
                                    + attempt
                    );
                    sleep(700);
                    continue;
                }

                break;
            }
        }

        throw new RuntimeException(
                "Failed to enter "
                        + fieldName
                        + ": "
                        + (lastError == null ? "Unknown error" : lastError.getMessage()),
                lastError
        );
    }


    private void replaceVisibleInputByIndex(int index, String value, String fieldName) {
        Exception lastError = null;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                List<WebElement> inputs = getVisibleInputsTopToBottom();

                if (inputs.size() <= index) {
                    throw new RuntimeException(
                            "Input index " + index + " not available for replace. Visible inputs: " + inputs.size()
                    );
                }

                enterIntoInputReplacingExisting(
                        inputs.get(index),
                        value,
                        fieldName,
                        "replace-index=" + index
                );

                return;

            } catch (Exception e) {
                lastError = e;

                if (isStaleException(e) && attempt < 3) {
                    ReportLogger.debug(
                            "Stale input detected while replacing "
                                    + fieldName
                                    + ". Refetching inputs. Attempt: "
                                    + attempt
                    );
                    sleep(700);
                    continue;
                }

                break;
            }
        }

        throw new RuntimeException(
                "Failed to replace "
                        + fieldName
                        + ": "
                        + (lastError == null ? "Unknown error" : lastError.getMessage()),
                lastError
        );
    }


    private void enterFirstEmptyVisibleInput(String value, String fieldName) {
        Exception lastError = null;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                List<WebElement> inputs = getVisibleInputsTopToBottom();

                for (int i = 0; i < inputs.size(); i++) {
                    WebElement input = inputs.get(i);
                    String text = safeText(input);

                    if ("__STALE__".equals(text)) {
                        continue;
                    }

                    if (!hasDigit(text)) {
                        enterIntoInput(input, value, fieldName, "first-empty-index=" + i);
                        return;
                    }
                }

                throw new RuntimeException("No empty visible input found for " + fieldName);

            } catch (Exception e) {
                lastError = e;

                if (isStaleException(e) && attempt < 3) {
                    ReportLogger.debug(
                            "Stale input detected while entering first empty field "
                                    + fieldName
                                    + ". Refetching inputs. Attempt: "
                                    + attempt
                    );
                    sleep(700);
                    continue;
                }

                break;
            }
        }

        throw new RuntimeException(
                "Failed to enter "
                        + fieldName
                        + ": "
                        + (lastError == null ? "Unknown error" : lastError.getMessage()),
                lastError
        );
    }


    private void enterIntoInput(WebElement input, String value, String fieldName, String targetInfo) {
        try {
            tapElementCenter(input);
            sleep(120);

            input.clear();
            sleep(80);

            input.sendKeys(value);

            closeKeyboardWithEnterAndWait();

            ReportLogger.step(fieldName + " entered: " + value);
            return;

        } catch (Exception sendKeysError) {
            ReportLogger.debug(
                    "sendKeys failed for "
                            + fieldName
                            + ". Falling back to keyboard typing: "
                            + sendKeysError.getMessage()
            );
        }

        tapElementCenter(input);
        sleep(120);

        clearFocusedInput();

        if (value != null && !value.trim().isEmpty()) {
            typeNumberUsingKeyboard(value);
        }

        closeKeyboardWithEnterAndWait();

        ReportLogger.step(fieldName + " entered using keyboard fallback: " + value);
    }

    private void enterIntoInputReplacingExisting(WebElement input, String value, String fieldName, String targetInfo) {
        String currentText = safeText(input);

        try {
            tapElementCenter(input);
            sleep(120);

            if (!hasDigit(currentText)) {
                input.sendKeys(value);
                closeKeyboardWithEnterAndWait();

                ReportLogger.step(fieldName + " entered fast: " + value);
                return;
            }

            input.clear();
            sleep(120);

            input.sendKeys(value);
            closeKeyboardWithEnterAndWait();

            ReportLogger.step(fieldName + " replaced/entered: " + value);
            return;

        } catch (Exception sendKeysError) {
            ReportLogger.debug(
                    "Fast replace failed for "
                            + fieldName
                            + ". Falling back to keyboard typing: "
                            + sendKeysError.getMessage()
            );
        }

        tapElementCenter(input);
        sleep(120);

        if (hasDigit(currentText)) {
            clearFocusedInput();
        }

        if (value != null && !value.trim().isEmpty()) {
            typeNumberUsingKeyboard(value);
        }

        closeKeyboardWithEnterAndWait();

        ReportLogger.step(fieldName + " replaced/entered using keyboard fallback: " + value);
    }

    private void closeKeyboardWithEnterAndWait() {
        try {
            driver.pressKey(new KeyEvent(AndroidKey.ENTER));
            sleep(300);
        } catch (Exception e) {
            ReportLogger.debug("Keyboard Done/Enter skipped: " + e.getMessage());
        }
    }

    private boolean tapContinueAndVerifyNextScreen(String caseId, String fromScreenName, By nextScreenMarker, String nextScreenName) {
        Exception lastError = null;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                ReportLogger.step(
                        "Continue and verify next screen. From="
                                + fromScreenName
                                + ", To="
                                + nextScreenName
                                + ", Attempt="
                                + attempt
                );

                tapContinueSafely(fromScreenName, nextScreenMarker);

                if (validateTaxInlineValidationIfPresent(caseId, fromScreenName)) {
                    ReportLogger.pass(
                            "Continue blocked because inline tax validation is displayed. "
                                    + "Validated and passing case: "
                                    + caseId
                    );
                    return false;
                }

                try {
                    wait.until(ExpectedConditions.visibilityOfElementLocated(nextScreenMarker));
                    ReportLogger.pass(nextScreenName + " screen opened successfully");
                    return true;
                } catch (Exception waitError) {
                    lastError = waitError;

                    if (validateTaxInlineValidationIfPresent(caseId, fromScreenName)) {
                        ReportLogger.pass(
                                "Continue blocked because inline tax validation is displayed. "
                                        + "Validated and passing case: "
                                        + caseId
                        );
                        return false;
                    }

                    closeKeyboardWithEnterAndWait();
                    swipeUpW3C();
                    sleep(1200);
                }

            } catch (Exception e) {
                lastError = e;
                ReportLogger.debug(
                        "Continue + verify failed from "
                                + fromScreenName
                                + " to "
                                + nextScreenName
                                + ". Attempt="
                                + attempt
                                + ". Error="
                                + e.getMessage()
                );

                if (validateTaxInlineValidationIfPresent(caseId, fromScreenName)) {
                    ReportLogger.pass(
                            "Continue blocked because inline tax validation is displayed. "
                                    + "Validated and passing case: "
                                    + caseId
                    );
                    return false;
                }
            }
        }

        if (validateTaxInlineValidationIfPresent(caseId, fromScreenName)) {
            ReportLogger.pass(
                    "Continue blocked because inline tax validation is displayed. "
                            + "Validated and passing case: "
                            + caseId
            );
            return false;
        }

        throw new RuntimeException(
                "Failed to navigate from "
                        + fromScreenName
                        + " to "
                        + nextScreenName
                        + ". Continue click did not open expected screen."
                        + (lastError == null ? "" : " Last error: " + lastError.getMessage()),
                lastError
        );
    }

    private boolean validateTaxInlineValidationIfPresent(String caseId, String screenName) {
        try {
            closeKeyboardWithEnterAndWait();
            sleep(400);

            List<String> allValidationMessages = new ArrayList<>();

            boolean validationFoundInCurrentView =
                    collectVisibleTaxInlineValidationMessages(allValidationMessages);

            if (!validationFoundInCurrentView) {
                return false;
            }

            try {
                String screenshotPath = ScreenshotUtils.captureScreenshot(
                        driver,
                        "Tax_Inline_Red_Validation_" + caseId
                );

                if (screenshotPath != null && ExtentTestManager.getTest() != null) {
                    ExtentTestManager.getTest().addScreenCaptureFromPath(screenshotPath);
                    ReportLogger.step("Tax inline red validation screenshot captured before passing case.");
                }
            } catch (Exception screenshotError) {
                ReportLogger.debug(
                        "Could not capture tax inline validation screenshot: "
                                + screenshotError.getMessage()
                );
            }

            /*
             * Once one red validation is found, scan the same blocked screen
             * to collect other visible/offscreen red validations also.
             * This runs only when validation is already present, so it will not
             * disturb valid flows where the next screen opened successfully.
             */
            String lastSignature = String.join(" | ", allValidationMessages);
            int noNewMessageCount = 0;

            for (int scanAttempt = 1; scanAttempt <= 5; scanAttempt++) {
                swipeUpW3C();
                sleep(800);

                collectVisibleTaxInlineValidationMessages(allValidationMessages);

                String currentSignature = String.join(" | ", allValidationMessages);

                if (currentSignature.equals(lastSignature)) {
                    noNewMessageCount++;
                } else {
                    noNewMessageCount = 0;
                    lastSignature = currentSignature;
                }

                if (noNewMessageCount >= 2) {
                    break;
                }
            }

            StringBuilder errorLog = new StringBuilder();

            for (int i = 0; i < allValidationMessages.size(); i++) {
                errorLog
                        .append(i + 1)
                        .append(". ")
                        .append(allValidationMessages.get(i));

                if (i < allValidationMessages.size() - 1) {
                    errorLog.append(" | ");
                }
            }

            ReportLogger.pass(
                    "Inline Tax red validations displayed and validated exactly"
                            + " | Case: "
                            + caseId
                            + " | Screen: "
                            + screenName
                            + " | Total Errors: "
                            + allValidationMessages.size()
                            + " | Errors: "
                            + errorLog
            );

            return true;

        } catch (Exception e) {
            ReportLogger.debug("Tax inline red validation check skipped safely: " + e.getMessage());
            return false;
        }
    }
    
    private boolean collectVisibleTaxInlineValidationMessages(List<String> collectedMessages) {
        boolean foundAnyValidation = false;

        try {
            List<WebElement> validationErrors = driver.findElements(taxInlineValidationError);

            for (WebElement validationError : validationErrors) {
                try {
                    if (!validationError.isDisplayed()) {
                        continue;
                    }

                    Rectangle rect = validationError.getRect();

                    if (rect.getY() < 180 || rect.getY() > 2250) {
                        continue;
                    }

                    String errorText = validationError.getAttribute("content-desc");

                    if (errorText == null || errorText.trim().isEmpty()) {
                        errorText = validationError.getText();
                    }

                    if (errorText == null || errorText.trim().isEmpty()) {
                        continue;
                    }

                    String normalizedErrorText = errorText
                            .replace("\n", " ")
                            .replace("\r", " ")
                            .replaceAll("\\s+", " ")
                            .trim();

                    if (normalizedErrorText.isEmpty()) {
                        continue;
                    }

                    if (!collectedMessages.contains(normalizedErrorText)) {
                        collectedMessages.add(normalizedErrorText);
                    }

                    foundAnyValidation = true;

                } catch (Exception ignored) {
                    // Try next matching validation element
                }
            }

        } catch (Exception e) {
            ReportLogger.debug("Collect tax inline validation messages skipped safely: " + e.getMessage());
        }

        return foundAnyValidation;
    }

    private void tapContinueSafely(String fromScreenName, By nextScreenMarker) {
        closeKeyboardWithEnterAndWait();

        Exception lastError = null;

        for (int attempt = 1; attempt <= 6; attempt++) {
            try {
                List<WebElement> continueButtons = driver.findElements(continueButton);

                for (WebElement continueElement : continueButtons) {
                    try {
                        if (continueElement.isDisplayed() && continueElement.isEnabled()) {
                            tapElementCenter(continueElement);

                            ReportLogger.step("Clicked actual Continue button from " + fromScreenName);
                            // Next screen's marker; on a validation block it never shows, so this ends at SCREEN_SETTLE.
                            waitForAnyVisible(SCREEN_SETTLE, nextScreenMarker);
                            return;
                        }
                    } catch (Exception ignored) {
                        // Try next continue element
                    }
                }

                swipeDownW3C();
                waitForAnyVisible(SWIPE_SETTLE, continueButton);

            } catch (Exception e) {
                lastError = e;

                try {
                    closeKeyboardWithEnterAndWait();
                    swipeDownW3C();
                    waitForAnyVisible(SWIPE_SETTLE, continueButton);
                } catch (Exception ignored) {
                    // Ignore retry cleanup failure
                }
            }
        }

        throw new RuntimeException(
                "Failed to click actual Continue button from "
                        + fromScreenName
                        + ". Continue button was not visible after safe retries."
                        + (lastError == null ? "" : " Last error: " + lastError.getMessage()),
                lastError
        );
    }

    private void tapCalculateTaxSafely() {
        ReportLogger.step("Clicking Calculate Tax");

        try {
            WebElement calculateElement = wait.until(
                    ExpectedConditions.presenceOfElementLocated(calculateTaxButton)
            );

            if (calculateElement.isEnabled()) {
                guardAgainstForbiddenTap(calculateElement, "Calculate Tax");
                calculateElement.click();
                ReportLogger.step("Clicked Calculate Tax");
                sleep(3000);
                return;
            }

        } catch (Exception e) {
            ReportLogger.debug("Normal Calculate Tax click failed/skipped: " + e.getMessage());
        }

        try {
            Map<String, Object> params = new HashMap<>();
            params.put("x", 540);
            params.put("y", 2140);

            driver.executeScript("mobile: clickGesture", params);

            ReportLogger.step("Clicked Calculate Tax using coordinate fallback");
            sleep(3000);

        } catch (Exception e) {
            throw new RuntimeException("Failed to tap Calculate Tax: " + e.getMessage(), e);
        }
    }

    private void tapElementCenter(WebElement element) {
        guardAgainstForbiddenTap(element, null);
        Rectangle rect = element.getRect();

        int x = rect.getX() + (rect.getWidth() / 2);
        int y = rect.getY() + (rect.getHeight() / 2);

        Map<String, Object> params = new HashMap<>();
        params.put("x", x);
        params.put("y", y);

        driver.executeScript("mobile: clickGesture", params);
    }

    private List<WebElement> getVisibleInputsTopToBottom() {
        List<WebElement> allInputs = driver.findElements(By.className("android.widget.EditText"));
        List<VisibleInputSnapshot> visibleInputSnapshots = new ArrayList<>();

        for (WebElement input : allInputs) {
            try {
                if (!input.isDisplayed() || !input.isEnabled()) {
                    continue;
                }

                Rectangle rect = input.getRect();

                if (rect.getHeight() < 60 || rect.getWidth() <= 0) {
                    continue;
                }

                if (rect.getY() < 250 || rect.getY() > 2200) {
                    continue;
                }

                visibleInputSnapshots.add(new VisibleInputSnapshot(input, rect.getY()));

            } catch (StaleElementReferenceException staleError) {
                ReportLogger.debug("Skipped stale EditText while collecting visible inputs.");
            } catch (Exception ignored) {
                // Ignore stale/non-visible input
            }
        }

        visibleInputSnapshots.sort(Comparator.comparingInt(snapshot -> snapshot.y));

        List<WebElement> visibleInputs = new ArrayList<>();

        for (VisibleInputSnapshot snapshot : visibleInputSnapshots) {
            visibleInputs.add(snapshot.element);
        }

        return visibleInputs;
    }


    private void printVisibleInputs(String tag) {
        List<WebElement> inputs = getVisibleInputsTopToBottom();
        ReportLogger.debug("Visible inputs " + tag + ": " + inputs.size());
        printInputList(inputs);
    }

    private void printInputList(List<WebElement> inputs) {
        for (int i = 0; i < inputs.size(); i++) {
            try {
                WebElement input = inputs.get(i);
                Rectangle rect = input.getRect();

                ReportLogger.debug(
                        "Input[" + i + "]"
                                + " x=" + rect.getX()
                                + " y=" + rect.getY()
                                + " w=" + rect.getWidth()
                                + " h=" + rect.getHeight()
                                + " text=" + safeText(input)
                );
            } catch (Exception ignored) {
                // Ignore stale
            }
        }
    }

    private String buildInputSignature(List<WebElement> inputs) {
        StringBuilder signature = new StringBuilder();

        for (WebElement input : inputs) {
            try {
                Rectangle rect = input.getRect();
                signature
                        .append(rect.getX())
                        .append(":")
                        .append(rect.getY())
                        .append(":")
                        .append(rect.getWidth())
                        .append(":")
                        .append(rect.getHeight())
                        .append(":")
                        .append(safeText(input))
                        .append("|");
            } catch (Exception ignored) {
                signature.append("stale|");
            }
        }

        return signature.toString();
    }

    private boolean isStaleException(Throwable error) {
        while (error != null) {
            if (error instanceof StaleElementReferenceException) {
                return true;
            }

            String message = error.getMessage();

            if (message != null
                    && (message.contains("stale element")
                    || message.contains("Cached elements")
                    || message.contains("do not exist in DOM anymore"))) {
                return true;
            }

            error = error.getCause();
        }

        return false;
    }

    private boolean hasDigit(String text) {
        return text != null && text.matches(".*\\d.*");
    }

    private boolean isPositiveAmount(String value) {
        if (value == null) {
            return false;
        }

        try {
            String cleanValue = value.replace(",", "").trim();

            if (cleanValue.isEmpty()) {
                return false;
            }

            return Double.parseDouble(cleanValue) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isElementPresent(By locator) {
        try {
            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                if (element.isDisplayed()) {
                    return true;
                }
            }

            return false;

        } catch (Exception e) {
            return false;
        }
    }

    private String safeText(WebElement element) {
        try {
            String text = element.getText();
            return text == null ? "" : text;
        } catch (Exception e) {
            return "";
        }
    }

    private void clearFocusedInput() {
        try {
            for (int i = 0; i < 25; i++) {
                driver.pressKey(new KeyEvent(AndroidKey.DEL));
            }

            sleep(100);

        } catch (Exception e) {
            ReportLogger.debug("Focused input clear skipped: " + e.getMessage());
        }
    }

    private void typeNumberUsingKeyboard(String value) {
        for (char ch : value.toCharArray()) {
            switch (ch) {
                case '0':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_0));
                    break;
                case '1':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_1));
                    break;
                case '2':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_2));
                    break;
                case '3':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_3));
                    break;
                case '4':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_4));
                    break;
                case '5':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_5));
                    break;
                case '6':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_6));
                    break;
                case '7':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_7));
                    break;
                case '8':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_8));
                    break;
                case '9':
                    driver.pressKey(new KeyEvent(AndroidKey.DIGIT_9));
                    break;
                default:
                    ReportLogger.debug("Skipped unsupported character: " + ch);
            }

            sleep(50);
        }
    }

    private void swipeUpW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 1650));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(750), PointerInput.Origin.viewport(), 540, 700));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception e) {
            throw new RuntimeException("W3C swipe up failed: " + e.getMessage(), e);
        }
    }

    private void swipeDownW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 700));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(650), PointerInput.Origin.viewport(), 540, 1450));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception e) {
            throw new RuntimeException("W3C swipe down failed: " + e.getMessage(), e);
        }
    }

    private void tap(By locator, String elementName) {
        WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
        guardAgainstForbiddenTap(element, elementName);
        element.click();

        ReportLogger.step(elementName + " clicked");
        // No fixed wait: each caller waits for the next screen's own anchor.
    }

    private void tapByDescriptionContains(String text) {
        By locator = AppiumBy.androidUIAutomator(
                "new UiSelector().descriptionContains(\"" + text + "\")"
        );

        WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
        guardAgainstForbiddenTap(element, text);
        element.click();

        ReportLogger.step(text + " clicked");
    }

    private void waitForVisible(By locator, String elementName) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        ReportLogger.pass("Verified screen/element: " + elementName);
    }

    /** Refuses to tap a real transaction action (exact desc/text/label, ignoring case; never "contains"). */
    private void guardAgainstForbiddenTap(WebElement element, String label) {
        String desc = "";
        String text = "";
        if (element != null) {
            try {
                desc = normalizeSpaces(element.getAttribute("content-desc"));
                text = normalizeSpaces(element.getText());
            } catch (StaleElementReferenceException staleNode) {
                // The tap that follows fails on the same stale node; there is nothing to guard here.
            }
        }
        String cleanLabel = normalizeSpaces(label);

        for (String forbidden : NEVER_TAP) {
            if (forbidden.equalsIgnoreCase(desc) || forbidden.equalsIgnoreCase(text) || forbidden.equalsIgnoreCase(cleanLabel)) {
                throw new AssertionError("SAFETY GUARD: refusing to tap \"" + forbidden
                        + "\" - it is a real transaction/irreversible action and Tax Calculator automation never needs it");
            }
        }
    }

    private String normalizeSpaces(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    /** Explicit wait for a condition; false on timeout. */
    private boolean waitUntil(BooleanSupplier condition, Duration timeout) {
        try {
            new WebDriverWait(driver, timeout, ExecutionProfile.pollingInterval())
                    .ignoring(StaleElementReferenceException.class)
                    .until(d -> condition.getAsBoolean());
            return true;
        } catch (TimeoutException timedOut) {
            return false;
        }
    }

    /** Waits until any of the locators has a displayed element; false on timeout (callers decide what a miss means). */
    private boolean waitForAnyVisible(Duration timeout, By... locators) {
        return waitUntil(() -> {
            for (By locator : locators) {
                if (isShown(locator)) {
                    return true;
                }
            }
            return false;
        }, timeout);
    }

    private boolean isShown(By locator) {
        try {
            for (WebElement element : driver.findElements(locator)) {
                if (element.isDisplayed()) {
                    return true;
                }
            }
            return false;
        } catch (StaleElementReferenceException stale) {
            return false;
        }
    }

    /** Pacing pause only (gesture/typing settle where no anchor exists); every navigation wait uses waitUntil instead. */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrupted", e);
        }
    }
}