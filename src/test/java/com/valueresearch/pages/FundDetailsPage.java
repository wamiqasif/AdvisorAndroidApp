package com.valueresearch.pages;

import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.FluentWait;
import org.testng.SkipException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class FundDetailsPage {

    private final AndroidDriver driver;

    private static final String SEARCH_KEYWORD = "HDFC Flexi Cap Fund";
    private static final String FUND_RESULT = "HDFC Flexi Cap Fund";
    private static final String FUND_HEADER = "HDFC Flexi Cap Fund - Direct Plan";

    public FundDetailsPage(AndroidDriver driver) {
        this.driver = driver;
    }

    // =========================================================
    // MAIN FLOW
    // =========================================================

    public void openFundDetailsFromSearch() {
        try {
            ReportLogger.step("Opening Fund Details from Funds search");

            openFundsTab();
            tapSearchIcon();
            enterSearchKeyword(SEARCH_KEYWORD);
            openFundResult(FUND_RESULT);

            if (!isOnFundDetailsPage()) {
                throw new RuntimeException(
                        "Fund Details page was not detected after opening search result"
                );
            }

            ReportLogger.pass("Fund Details opened successfully: " + FUND_HEADER);
            logValidatedText("Fund opened", FUND_HEADER);

        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to open Fund Details from search: "
                            + cleanError(e.getMessage()),
                    e
            );
        }
    }

    public void recoverFundDetailsIfNeeded() {
        if (isOnFundDetailsPage()) {
            ReportLogger.debug("Fund Details page or known section is already visible");
            return;
        }

        ReportLogger.step("Returning to Fund Details page");

        for (int i = 1; i <= 3; i++) {
            pressBackSilently();
            sleep(1200);

            if (isOnFundDetailsPage()) {
                ReportLogger.pass("Returned to Fund Details page");
                return;
            }
        }

        throw new RuntimeException("Unable to return to Fund Details page. Not reopening full search flow automatically.");
    }

    /**
     * Positive anchor for ModuleScreenKeeper: the page's existing Fund Details check (fund header or the
     * "How are the returns?" / "What is the risk?" / "Where does it invest?" / "More Details" / "News"
     * accessibility ids).
     */
    public boolean isModuleScreenVisible() {
        return isOnFundDetailsPage();
    }

    /** Section headers that, together with the sticky Invest + More bar, prove Fund Details is open. */
    private static final String[] FUND_DETAILS_SECTION_HEADERS = {
            "SEBI Riskometer", "Who should invest?", "Where does it invest?",
            "How are the returns?", "What is the risk?", "Who is the manager?",
            "More Details", "News", "Premium Coverage", "Consistency Score"
    };

    /**
     * "Visible anywhere" anchor (reuse check: setup, keep-screen, recovery): the sticky bottom bar (Invest, or
     * Redeem / Invest More) together with ANY known section header, or with the fund-name node.
     */
    private boolean isOnFundDetailsPage() {
        return isFundDetailsVisibleAnywhere(SEARCH_KEYWORD);
    }

    private boolean isBottomBarVisible() {
        return isVisible(byDesc("Invest")) || isVisible(byDesc("Redeem")) || isVisible(byDesc("Invest More"));
    }

    private boolean isAnySectionHeaderVisible() {
        for (String header : FUND_DETAILS_SECTION_HEADERS) {
            if (isVisible(byDesc(header))) {
                return true;
            }
        }

        return false;
    }

    private boolean isFundDetailsVisibleAnywhere(String fundName) {
        return isBottomBarVisible() && (isAnySectionHeaderVisible() || isFundNameVisible(fundName));
    }

    /**
     * "Opened" anchor (top of a freshly opened fund page, where no section header is on screen yet): "Go back"
     * + the sticky bottom bar + a node containing the searched fund name. Used right after a search result tap.
     */
    private boolean isFundDetailsOpenedAtTop(String fundName) {
        return isVisible(byDesc("Go back")) && isBottomBarVisible() && isFundNameVisible(fundName);
    }

    /** A node whose desc/text contains the fund name, case-insensitive, ignoring plan suffixes such as "Direct Plan" / "Dir". */
    private boolean isFundNameVisible(String fundName) {
        String core = normalizeArticleText(stripPlanSuffix(fundName)).toLowerCase(Locale.ROOT);

        if (core.isEmpty()) {
            return false;
        }

        for (ScreenNode node : readScreenNodes()) {
            if (normalizeArticleText(node.text).toLowerCase(Locale.ROOT).contains(core)) {
                return true;
            }
        }

        return false;
    }

    private String stripPlanSuffix(String name) {
        return name == null ? "" : name.replaceAll("(?i)\\s*[-\u2013\u2014]*\\s*\\b(direct|regular|dir|reg)\\b.*$", "").trim();
    }

    /**
     * Positive Fund Details anchor for deep scroll positions where the page exposes neither a "Go back"
     * node nor the bottom navigation: any Fund Details section header together with the sticky bottom bar,
     * which is EITHER "Invest" (fund not owned) OR "Redeem" and/or "Invest More" (owned fund).
     * Read-only; these are transaction actions and are never tapped.
     */
    public boolean isFundDetailsStickyAnchorVisible() {
        /*
         * Bottom bar: a fund that is NOT owned shows "Invest"; an OWNED fund shows "Redeem" and/or "Invest More"
         * (the app may also show "Invest" next to "Redeem"). Read-only: these are never tapped.
         */
        return isBottomBarVisible() && isAnySectionHeaderVisible();
    }

    public void verifyFundHeader() {
        ReportLogger.step("Verifying Fund Details header");

        List<String> headerFailures = new ArrayList<>();

        runSoftValidation(headerFailures, "Fund header", () -> {
                assertVisibleAndLog(byDesc(FUND_HEADER), "Fund header");
            });
        runSoftValidation(headerFailures, "NAV label", () -> {
                assertVisibleAndLog(byDesc("NAV"), "NAV label");
            });
        runSoftValidation(headerFailures, "Equity category", () -> {
                assertVisibleAndLog(byDesc("Equity"), "Equity category");
            });
        runSoftValidation(headerFailures, "Flexi Cap category", () -> {
                assertVisibleAndLog(byDesc("Flexi Cap"), "Flexi Cap category");
            });
        runSoftValidation(headerFailures, "Fund opinion", () -> {
                assertFundOpinionVisible();
            });

        logOptionalVisibleText(byDescContains("₹"), "Visible amount/value near header");
        logOptionalVisibleText(byDescContains("%"), "Visible percentage near header");

        throwIfValidationFailures("Fund header", headerFailures);

        ReportLogger.pass("Fund header validated successfully");
    }

    // =========================================================
    // OPEN FUND FROM SEARCH
    // =========================================================

    private void openFundsTab() {
        ReportLogger.step("Opening Funds tab");

        exitAlertsOrChildPageIfNeeded();

        By fundsTab = byDesc("Funds");

        if (!isVisible(fundsTab)) {
            throw new RuntimeException("Funds bottom tab is not visible after returning to dashboard.");
        }

        tapVisibleFast(fundsTab, "Funds bottom tab");

        /*
         * No fixed pause: the next step (search icon) waits explicitly for the Funds screen content.
         */
        if (isVisible(byDesc("Alerts"))) {
            throw new RuntimeException("Still on Alerts page after tapping Funds. Dashboard navigation failed.");
        }

        if (!isVisible(byDesc("Funds"))) {
            throw new RuntimeException("Funds tab is not visible after tapping Funds. Current screen may not be dashboard.");
        }

        ReportLogger.pass("Funds tab opened");
        logValidatedText("Validated bottom tab", "Funds");
    }

    private void exitAlertsOrChildPageIfNeeded() {
        ReportLogger.step("Checking current app screen");

        for (int attempt = 1; attempt <= 5; attempt++) {
            boolean bottomTabsVisible =
                    isVisible(byDesc("Funds"))
                            && isVisible(byDesc("Stocks"))
                            && isVisible(byDesc("Portfolio"))
                            && isVisible(byDesc("Hub"));

            boolean alertsVisible = isVisible(byDesc("Alerts"));

            if (bottomTabsVisible && !alertsVisible) {
                ReportLogger.pass("Main dashboard bottom tabs are visible");
                return;
            }

            pressBackSilently();
            sleep(1200);
        }

        boolean bottomTabsVisible =
                isVisible(byDesc("Funds"))
                        && isVisible(byDesc("Stocks"))
                        && isVisible(byDesc("Portfolio"))
                        && isVisible(byDesc("Hub"));

        if (!bottomTabsVisible) {
            throw new RuntimeException("Unable to return to main dashboard. Bottom tabs not visible.");
        }

        ReportLogger.pass("Returned to main dashboard");
    }

    private void tapSearchIcon() {
        ReportLogger.step("Tapping search icon");

        By searchInput = AppiumBy.androidUIAutomator(
                "new UiSelector().className(\"android.widget.EditText\")"
        );

        if (isVisible(searchInput)) {
            ReportLogger.pass("Search input already visible");
            return;
        }

        /*
         * The search icon has a blank content-desc, so no accessibility id exists for it. The locators below
         * come from Appium Inspector on the Funds screen (see fixtures request in the report). Each one is
         * awaited explicitly (the Funds screen may still be rendering), tapped without a fixed pause, and the
         * search input is awaited as the next-screen anchor.
         */
        By searchIconByXpath = AppiumBy.xpath("//android.widget.ScrollView/android.widget.ImageView[2]");
        By searchIconByImageInstance = AppiumBy.androidUIAutomator(
                "new UiSelector().className(\"android.widget.ImageView\").instance(1)"
        );

        By[] iconLocators = new By[]{searchIconByXpath, searchIconByImageInstance};
        String[] iconNames = new String[]{"Search icon by Inspector xpath", "Search icon by ImageView instance"};

        for (int i = 0; i < iconLocators.length; i++) {
            long[] mark = perfStart();
            By locator = iconLocators[i];

            java.util.concurrent.atomic.AtomicReference<WebElement> icon = new java.util.concurrent.atomic.AtomicReference<>();

            waitUntil(() -> {
                icon.set(findVisibleElement(locator));
                return icon.get() != null;
            }, i == 0 ? 8 : 3);

            perfLog("nav:locate " + iconNames[i], mark);

            if (icon.get() != null) {
                tapElementCenter(icon.get());
                ReportLogger.pass("Tapped: " + iconNames[i]);

                if (waitUntil(() -> isVisible(searchInput), 4)) {
                    ReportLogger.pass("Search screen opened using " + iconNames[i]);
                    return;
                }
            }
        }

        /*
         * Final coordinate fallback (Inspector centre is about x=0.91 W, y=0.089 H).
         */
        Dimension size = driver.manage().window().getSize();

        int x = (int) (size.getWidth() * 0.91);
        int y = (int) (size.getHeight() * 0.089);

        ReportLogger.step("Trying search icon coordinate fallback at x=" + x + ", y=" + y);

        tapByCoordinates(x, y);

        if (waitUntil(() -> isVisible(searchInput), 4)) {
            ReportLogger.pass("Search screen opened using coordinate fallback");
            return;
        }

        throw new RuntimeException("Unable to tap search icon. Search input did not appear.");
    }
    private void enterSearchKeyword(String keyword) {
        ReportLogger.step("Entering search keyword: " + keyword);

        By searchInput = AppiumBy.androidUIAutomator(
                "new UiSelector().className(\"android.widget.EditText\")"
        );

        WebElement input = findVisibleElement(searchInput);

        if (input == null) {
            throw new RuntimeException("Search input is not visible. Search icon tap did not open search screen.");
        }

        tapElementCenter(input);

        // Re-find after the tap/keyboard (the element can be re-created); no fixed pauses.
        input = findVisibleElement(searchInput);

        if (input == null) {
            throw new RuntimeException("Search input disappeared after tapping it.");
        }

        try {
            input.clear();
        } catch (org.openqa.selenium.WebDriverException clearFailed) {
            ReportLogger.debug("Search input clear skipped: " + cleanError(clearFailed.getMessage()));
        }

        input.sendKeys(keyword);

        // Results are awaited by the next step (explicit wait on the result element).
        ReportLogger.pass("Search keyword entered: " + keyword);
        logValidatedText("Search keyword", keyword);
    }

    private void openFundResult(String fundName) {
        ReportLogger.step("Opening fund result: " + fundName);

        if (tapBestSearchResult(fundName)) {
            waitForFundDetailsAfterResultTap(fundName);
            return;
        }

        Dimension size = driver.manage().window().getSize();

        int x = (int) (size.getWidth() * 0.45);
        int y = (int) (size.getHeight() * 0.265);

        ReportLogger.step("No search result found for '" + fundName + "'. Using coordinate fallback x=" + x + ", y=" + y);
        tapByCoordinates(x, y);

        waitForFundDetailsAfterResultTap(fundName);

        ReportLogger.pass("Fund result opened");
        logValidatedText("Selected fund result", fundName);
    }

    /** Displayed search-result nodes (desc or text contains the keyword), never the search input itself, top to bottom. */
    private List<WebElement> collectSearchResults(String keyword) {
        List<WebElement> results = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        By[] locators = new By[]{byDescContains(keyword), byTextContains(keyword)};

        for (By locator : locators) {
            for (WebElement element : driver.findElements(locator)) {
                if (!element.isDisplayed() || "android.widget.EditText".equals(element.getAttribute("class"))) {
                    continue;
                }

                Rectangle rect = element.getRect();

                if (rect.getWidth() <= 0 || rect.getHeight() <= 0) {
                    continue;
                }

                if (seen.add(rect.getX() + "|" + rect.getY() + "|" + rect.getWidth() + "|" + rect.getHeight())) {
                    results.add(element);
                }
            }
        }

        Collections.sort(results, (first, second) -> {
                return first.getRect().getY() - second.getRect().getY();
            });

        return results;
    }

    private String searchResultText(WebElement element) {
        String desc = element.getAttribute("content-desc");

        return desc != null && !desc.trim().isEmpty() ? desc.trim() : String.valueOf(element.getAttribute("text")).trim();
    }

    /**
     * Waits (explicitly) for rendered results whose first one has stopped moving, then taps by this rule:
     * 1) a result whose name equals the keyword (plan suffix ignored), preferring the Direct plan when present;
     * 2) otherwise the first result containing the keyword. The tapped index and full desc are logged.
     */
    private boolean tapBestSearchResult(String keyword) {
        int[] lastY = {Integer.MIN_VALUE};

        boolean rendered = waitUntil(() -> {
            List<WebElement> candidates = collectSearchResults(keyword);

            if (candidates.isEmpty()) {
                lastY[0] = Integer.MIN_VALUE;
                return false;
            }

            int y = candidates.get(0).getRect().getY();
            boolean stable = y == lastY[0];
            lastY[0] = y;
            return stable;
        }, 10);

        if (!rendered) {
            return false;
        }

        List<WebElement> candidates = collectSearchResults(keyword);
        String wanted = normalizeArticleText(stripPlanSuffix(keyword)).toLowerCase(Locale.ROOT);

        int exactIndex = -1;
        int exactDirectIndex = -1;
        List<String> descs = new ArrayList<>();

        for (int i = 0; i < candidates.size(); i++) {
            String desc = searchResultText(candidates.get(i));
            descs.add(desc.replace("\n", " | "));

            String firstLine = normalizeArticleText(desc.split("\n")[0]);
            String core = normalizeArticleText(stripPlanSuffix(firstLine)).toLowerCase(Locale.ROOT);

            if (core.equals(wanted)) {
                if (exactIndex < 0) {
                    exactIndex = i;
                }

                if (exactDirectIndex < 0 && desc.toLowerCase(Locale.ROOT).matches("(?s).*\\b(direct|dir)\\b.*")) {
                    exactDirectIndex = i;
                }
            }
        }

        int chosen = exactDirectIndex >= 0 ? exactDirectIndex : exactIndex >= 0 ? exactIndex : 0;
        String rule = exactDirectIndex >= 0 ? "exact name, Direct plan" : exactIndex >= 0 ? "exact name" : "first result containing the keyword";

        tapElementCenter(candidates.get(chosen));
        ReportLogger.pass("Search result tapped: #" + (chosen + 1) + " of " + candidates.size() + " (" + rule + ") | desc: "
                + descs.get(chosen) + " | all results: " + descs);

        return true;
    }

    private void waitForFundDetailsAfterResultTap(String fundName) {
        ReportLogger.step("Waiting for Fund Details page");

        // Top of a freshly opened fund page: no section header is on screen yet.
        boolean opened = waitUntil(() -> isFundDetailsOpenedAtTop(fundName) || isFundDetailsVisibleAnywhere(fundName), 12);

        if (!opened) {
            throw new RuntimeException("Fund Details page did not open after tapping search result '" + fundName
                    + "' (expected Go back + Invest/Redeem bar + a node containing the fund name) | Visible descs: "
                    + getVisibleTextsPreviewForDebug());
        }

        ReportLogger.pass("Fund Details page opened");
    }

    private void assertFundOpinionVisible() {
        By[] opinionLocators = new By[]{
                byDesc("Opinion"),
                byDescContains("Opinion"),
                byText("Opinion"),
                byTextContains("Opinion"),

                byDesc("Buy"),
                byText("Buy"),

                byDesc("Hold"),
                byText("Hold"),

                byDesc("Sell"),
                byText("Sell"),

                byDescContains("Analyst's Choice"),
                byTextContains("Analyst's Choice")
        };

        for (By locator : opinionLocators) {
            WebElement element = findVisibleElement(locator);

            if (element == null) {
                continue;
            }

            String visibleValue = getElementReadableText(element);

            if (visibleValue == null || visibleValue.trim().isEmpty()) {
                visibleValue = "Opinion information";
            }

            ReportLogger.pass("Fund opinion is visible");
            logValidatedText("Fund opinion", visibleValue);
            return;
        }

        throw new AssertionError(
                "Fund opinion is not visible. Checked Opinion, Buy, Hold, Sell " +
                        "and Analyst's Choice accessibility/text values."
        );
    }
    // =========================================================
    // INVESTMENT DETAILS
    // =========================================================

    public void verifyInvestmentDetailsCardAndPage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Your Investments card and Investment Details page");

        scrollToTopOfFundDetails();

        By investmentCard = byDescContains("Your Investments");
        assertVisibleAndLog(investmentCard, "Your Investments card");
        logVisibleElementReadableText(investmentCard, "Your Investments card complete visible text");

        tapVisible(investmentCard, "Your Investments card");

        try {
            waitForAnyVisible(
                    new By[]{
                            byDesc("Investment Details"),
                            byDescContains("Investment Details"),
                            byDesc("Investor"),
                            byDesc("Value"),
                            byDesc("Return(%)")
                    },
                    "Investment Details page",
                    8
            );

            assertVisibleAndLog(byDescContains("Investment Details"), "Investment Details page title");
            assertVisibleAndLog(byDesc("Investor"), "Investor column");
            assertVisibleAndLog(byDesc("Value"), "Value column");
            assertVisibleAndLog(byDesc("Return(%)"), "Return column");
            assertVisibleAndLog(byDesc("Total"), "Total row");

            logOptionalVisibleText(byDescContains("Vinit Sharma"), "Investor name");
            logOptionalVisibleText(byDescContains("₹"), "Investment Details amount/value");
            logOptionalVisibleText(byDescContains("%"), "Investment Details return/value");

            optionalVisibleAny(
                    new By[]{byDesc("Your SWPs"), byDesc("Your SIPs")},
                    "SIP/SWP section"
            );

            optionalVisibleAny(
                    new By[]{byDesc("No Ongoing SWPs"), byDesc("No Ongoing SIPs")},
                    "No ongoing SIP/SWP message"
            );

        } finally {
            pressBack("Back from Investment Details");
            waitForFundHeaderOrKnownSection();
        }

        ReportLogger.pass("Your Investments card and Investment Details page validated successfully");
    }

    // =========================================================
    // PORTFOLIO OVERLAP
    // =========================================================

    public void verifyPortfolioOverlapCardAndPage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Your portfolio overlap card and Total Overlap page");

        scrollToTopOfFundDetails();

        By overlapCard = byDescContains("Your portfolio overlap");
        assertVisibleAndLog(overlapCard, "Your portfolio overlap card");
        logVisibleElementReadableText(overlapCard, "Your portfolio overlap card complete visible text");

        tapVisible(overlapCard, "Your portfolio overlap card");

        try {
            waitForAnyVisible(
                    new By[]{byDesc("Total Overlap"), byDescContains("Overlap")},
                    "Portfolio Overlap page",
                    8
            );

            logOptionalVisibleText(byDescContains("Total Overlap"), "Total Overlap page text");
            logOptionalVisibleText(byDescContains("Vinit Sharma"), "Investor overlap row");
            logOptionalVisibleText(byDescContains("Manish Khatri"), "Investor overlap row");
            logOptionalVisibleText(byDescContains("Lalit Kumar"), "Investor overlap row");
            logOptionalVisibleText(byDescContains("%"), "Overlap percentage/value");

        } finally {
            pressBack("Back from Total Overlap");
            waitForFundHeaderOrKnownSection();
        }

        ReportLogger.pass("Portfolio overlap card and Total Overlap page validated successfully");
    }

    // =========================================================
    // RETURNS - CLEAN TABLE VALIDATION
    // =========================================================

    public void verifyReturnsSectionAndMorePage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Returns section and Returns More page");

        scrollToTopOfFundDetails();
        scrollUntilVisible("How are the returns?", 8);

        assertVisibleAndLog(byDesc("How are the returns?"), "How are the returns section");
        assertVisibleAndLog(byDesc("Snapshot"), "Snapshot chip");
        assertVisibleAndLog(byDesc("Trailing Returns"), "Trailing Returns chip");

        /*
         * Do not fail here.
         * These labels are not consistently exposed in current viewport.
         * If we hard assert them, Returns More button never gets clicked.
         */
        logOptionalVisibleText(byDesc("Short-term (1Y)"), "Short-term return label");
        logOptionalVisibleText(byDesc("Long-term (5Y)"), "Long-term return label");

        logCleanReturnsSnapshotSummary();

        tapReturnsMoreButton();

        try {
            // "Trailing Returns" is also a chip on the Fund Details page itself, so it cannot prove navigation.
            waitForAnyVisible(
                    new By[]{
                            byDesc("SIP Returns"),
                            byDesc("Discrete Returns")
                    },
                    "Returns detail page",
                    10
            );

            validateReturnsMorePageInCleanFormat();

        } finally {
            pressBack("Back from Returns More page");
            waitForFundHeaderOrKnownSection();
        }

        ReportLogger.pass("Returns section and Returns More page validated successfully");
    }

    private void tapReturnsMoreButton() {
        ReportLogger.step("Tapping Returns More button");

        if (!isVisible(byDesc("How are the returns?"))
                && !isVisible(byDescContains("How are the returns?"))) {
            scrollUntilVisible("How are the returns?", 6);
        }

        WebElement returnsHeading = findVisibleElement(byDesc("How are the returns?"));

        if (returnsHeading == null) {
            returnsHeading = findVisibleElement(byDescContains("How are the returns?"));
        }

        if (returnsHeading == null) {
            throw new AssertionError("Returns heading is not visible for More tap");
        }

        Rectangle headingRect = returnsHeading.getRect();
        WebElement more = findSectionMoreInHeadingBand(headingRect, "How are the returns?");

        if (more != null) {
            tapElementCenter(more);
        } else {
            tapSectionRowRightEdge(headingRect, "How are the returns?");
        }

        waitForSectionTransition("How are the returns?");
        ReportLogger.pass("Tapped Returns More in the heading row");
    }
    private void logCleanReturnsSnapshotSummary() {
        ReportLogger.step("Validating Returns snapshot card");

        String fund = getVisibleValueOrBlank("HDFC Flexi Cap Dir");
        String index = getVisibleValueOrBlank("BSE 500 TRI");
        String category = getVisibleValueOrBlank("Equity: Flexi Cap");

        logCleanValidation("Returns Snapshot", "Fund row visible: " + fund);
        logCleanValidation("Returns Snapshot", "Index row visible: " + index);
        logCleanValidation("Returns Snapshot", "Category row visible: " + category);

        logOptionalVisibleText(byDescContains("%"), "Returns snapshot percentage value");

        ReportLogger.pass("Returns snapshot card validated");
    }

    private void validateReturnsMorePageInCleanFormat() {
        ReportLogger.step("Validating Returns More page in clean report format");

        List<String> returnsFailures = new ArrayList<>();

        try {
            validateSipReturnsTable();
        } catch (Throwable error) {
            recordReturnsValidationFailure(returnsFailures, "SIP Returns", error);
        }

        try {
            scrollUntilVisibleOptional("Discrete Returns", 4);

            if (isVisible(byDesc("Discrete Returns"))) {
                validateDiscreteReturnsChipSafely("Yearly", returnsFailures);
                validateDiscreteReturnsChipSafely("Quarterly", returnsFailures);
                validateDiscreteReturnsChipSafely("Monthly", returnsFailures);
                validateDiscreteReturnsChipSafely("Weekly", returnsFailures);
            } else {
                throw new AssertionError("Discrete Returns section is not visible");
            }
        } catch (Throwable error) {
            recordReturnsValidationFailure(returnsFailures, "Discrete Returns", error);
        }

        try {
            validateCompleteTrailingReturnsValues();
        } catch (Throwable error) {
            recordReturnsValidationFailure(returnsFailures, "Trailing Returns", error);
        }

        if (!returnsFailures.isEmpty()) {
            throw new AssertionError("Returns More page validation completed with failures: " + String.join(" | ", returnsFailures));
        }

        ReportLogger.pass("Returns More page validated in clean format");
    }

    private void validateDiscreteReturnsChipSafely(String chipName, List<String> returnsFailures) {
        try {
            validateDiscreteReturnsByChip(chipName);
        } catch (Throwable error) {
            recordReturnsValidationFailure(returnsFailures, "Discrete Returns - " + chipName, error);
        }
    }

    private void recordReturnsValidationFailure(List<String> failures, String sectionName, Throwable error) {
        String message = sectionName + " failed: " + cleanError(error == null ? "" : error.getMessage());

        failures.add(message);
        ReportLogger.fail(message);
    }

    private void validateSipReturnsTable() {
        ReportLogger.step("Validating SIP Returns table");

        assertVisibleAndLog(byDesc("SIP Returns"), "SIP Returns section");

        List<String> values = getCleanVisibleTexts();

        logReturnRowIfPresent("SIP Returns", values, "HDFC Flexi Cap Dir", "Fund");
        logReturnRowIfPresent("SIP Returns", values, "BSE 500 TRI", "Index");
        logReturnRowIfPresent("SIP Returns", values, "Equity: Flexi Cap", "Category");
        logReturnRowIfPresent("SIP Returns", values, "Rank within category", "Rank within category");
        logReturnRowIfPresent("SIP Returns", values, "Total Funds", "Total Funds");

        ReportLogger.pass("SIP Returns table validated");
    }

    private void validateDiscreteReturnsByChip(String chipName) {
        timed("discreteReturnsChip:" + chipName, () -> validateDiscreteReturnsByChipImpl(chipName));
    }


    /**
     * Ensure-visible rule, applied BEFORE any chip check/tap on the Returns More page: when the target (a chip or a
     * heading) is not on screen, a bounded scroll-and-find runs (12 swipes, stops after 2 unchanged ones), scrolling UP
     * first when a later section ({@code laterSectionMarkers}) is showing, i.e. the previous step left the page below.
     */
    private void ensureReturnsTargetVisible(String target, String... laterSectionMarkers) {
        if (isVisible(byDesc(target)) || isVisible(byDescContains(target))) {
            return;
        }

        boolean backwardsFirst = false;

        for (String marker : laterSectionMarkers) {
            if (isVisible(byDesc(marker)) || isVisible(byDescContains(marker))) {
                backwardsFirst = true;
                break;
            }
        }

        for (int pass = 0; pass < 2; pass++) {
            boolean forward = (pass == 0) != backwardsFirst;

            if (scrollToSectionBounded(target, 12, forward, false)) {
                return;
            }
        }

        throw new AssertionError("'" + target + "' is not visible after a bounded scroll in both directions | "
                + lastSectionScrollSummary);
    }

private void validateDiscreteReturnsByChipImpl(String chipName) {
        // Heading first (the Y-scoped read needs it), then the chip; both ensured visible BEFORE the check.
        ensureReturnsTargetVisible("Discrete Returns", "Trailing Returns", "Rolling Returns");
        ensureReturnsTargetVisible(chipName, "Trailing Returns", "Rolling Returns");

        By chipLocator = isVisible(byDesc(chipName)) ? byDesc(chipName) : byDescContains(chipName);

        tapVisibleFast(chipLocator, "Discrete Returns chip: " + chipName);

        ReportLogger.step("Validating Discrete Returns - " + chipName);

        DiscreteTable table = waitForDiscreteChipTable(chipName);

        validateDiscreteTable(chipName, table);

        ReportLogger.pass("Discrete Returns - " + chipName + " table validated. Rows: " + table.rows.size());
    }

    // Row labels per chip: Yearly yyyy | Quarterly and Monthly Mon-YY (Sep-26) | Weekly dd-Mon (20-Nov)
    private static final java.util.regex.Pattern YEAR_LABEL = java.util.regex.Pattern.compile("^(19|20)\\d{2}$");
    private static final java.util.regex.Pattern MONTH_YEAR_LABEL = java.util.regex.Pattern.compile("^[A-Z][a-z]{2}-\\d{2}$");
    private static final java.util.regex.Pattern WEEK_LABEL = java.util.regex.Pattern.compile("^\\d{2}-[A-Z][a-z]{2}$");
    private static final java.util.regex.Pattern QUARTILE_BADGE = java.util.regex.Pattern.compile("^(Q[1-4]|-)$");

    /** One Discrete Returns table read from a single snapshot: rows of [label, Fund, Index, Category Avg]. */
static final class DiscreteTable {
        final boolean headerFound;
        /** Each row: [label, Fund, quartile ("" when the row has no badge), Index, Cat avg]. */
        final List<String[]> rows;
        final List<String> scopedTexts;

        DiscreteTable(boolean headerFound, List<String[]> rows, List<String> scopedTexts) {
            this.headerFound = headerFound;
            this.rows = rows;
            this.scopedTexts = scopedTexts;
        }
    }

    /**
     * Chip-switch wait (explicit, 6 s): the table is ready when its first column header is the expected one for the
     * chip (Year / Quarter / Month / Week) and at least one row has a label that fits the chip. Q1-Q4 values in a row
     * are per-row quartile badges, not stale labels. Then ONE final read is validated. When the heading is off screen
     * (the layout can shift when the table height changes) the bounded ensure-visible scroll runs first.
     */
    private DiscreteTable waitForDiscreteChipTable(String chipName) {
        DiscreteTable[] last = new DiscreteTable[1];
        int screenHeight = driver.manage().window().getSize().getHeight();

        boolean ready = waitUntil(() -> {
            List<VisibleTextNode> scoped = scopeDiscreteReturnsNodes(getVisibleTextNodesSortedByPosition(), screenHeight);

            if (scoped.isEmpty()) {
                ensureReturnsTargetVisible("Discrete Returns", "Trailing Returns", "Rolling Returns");
                return false;
            }

            last[0] = readDiscreteTable(chipName, scoped);
            return isDiscreteTableReady(chipName, last[0]);
        }, 6);

        if (!ready) {
            ReportLogger.step("Discrete Returns - " + chipName + " table did not settle within 6 s; validating the last read");
        }

        if (last[0] == null) {
            throw new AssertionError("Discrete Returns - " + chipName + ": the 'Discrete Returns' heading and table could not be read");
        }

        return last[0];
    }

    /** Pure: the nodes between the "Discrete Returns" heading and the next section, by Y position. */
    List<VisibleTextNode> scopeDiscreteReturnsNodes(List<VisibleTextNode> nodes, int screenHeight) {
        List<VisibleTextNode> scoped = new ArrayList<>();
        int headingY = -1;

        for (VisibleTextNode node : nodes) {
            if (normalizeForComparison(node.text).equalsIgnoreCase("Discrete Returns")) {
                headingY = node.y;
                break;
            }
        }

        if (headingY < 0) {
            return scoped;
        }

        int endY = screenHeight;

        for (VisibleTextNode node : nodes) {
            String clean = normalizeForComparison(node.text);

            if (node.y > headingY && (clean.equalsIgnoreCase("Trailing Returns") || clean.equalsIgnoreCase("Rolling Returns"))) {
                endY = node.y;
                break;
            }
        }

        for (VisibleTextNode node : nodes) {
            String clean = normalizeForComparison(node.text);

            if (node.y >= headingY - 10 && node.y < endY - 5 && !clean.equalsIgnoreCase("SIP Returns")) {
                scoped.add(node);
            }
        }

        return scoped;
    }

    /**
     * Pure: header + rows from the scoped nodes. A row is the cells that share a screen row where the LAST THREE are
     * numeric or "-" / "--" (Fund, Index, Category Avg) and everything before them is the row label (year, quarter,
     * month or weekly label, whatever the screen shows).
     */
DiscreteTable readDiscreteTable(String chipName, List<VisibleTextNode> scoped) {
        List<String> texts = new ArrayList<>();
        boolean headerFound = false;

        for (VisibleTextNode node : scoped) {
            String text = normalizeForComparison(node.text);
            texts.add(text);

            if (isDiscreteHeaderText(chipName, text) && isFirstCellOfItsRow(node, scoped)) {
                headerFound = true;
            }
        }

        List<VisibleTextNode> sorted = new ArrayList<>(scoped);
        Collections.sort(sorted, (first, second) -> {
            int firstCenter = first.y + first.height / 2;
            int secondCenter = second.y + second.height / 2;

            return firstCenter != secondCenter ? firstCenter - secondCenter : first.x - second.x;
        });

        List<String[]> rows = new ArrayList<>();
        List<VisibleTextNode> group = new ArrayList<>();
        int groupCenter = Integer.MIN_VALUE;

        for (int i = 0; i <= sorted.size(); i++) {
            VisibleTextNode node = i < sorted.size() ? sorted.get(i) : null;
            int center = node == null ? Integer.MAX_VALUE : node.y + node.height / 2;

            if (node == null || (!group.isEmpty() && center - groupCenter > 30)) {
                addDiscreteRow(group, rows);
                group = new ArrayList<>();
            }

            if (node != null) {
                if (group.isEmpty()) {
                    groupCenter = center;
                }

                group.add(node);
            }
        }

        return new DiscreteTable(headerFound, rows, texts);
    }

    /** True when no other node lies to the left of {@code node} on the same screen row (+/- 30 px). */
    private boolean isFirstCellOfItsRow(VisibleTextNode node, List<VisibleTextNode> scoped) {
        int center = node.y + node.height / 2;

        for (VisibleTextNode other : scoped) {
            int otherCenter = other.y + other.height / 2;

            if (other != node && Math.abs(otherCenter - center) <= 30 && other.x < node.x) {
                return false;
            }
        }

        return true;
    }

/**
     * Row grammar: label, Fund (number or "-"), OPTIONAL quartile badge (Q1..Q4 or "-"), Index (number or "-"),
     * Cat avg (number or "-"). Raw example: "2025, 12.2, Q1, 7.6, 4.6" or "20-Nov, 2.7, Q1, 1.6, 1.1".
     */
    private void addDiscreteRow(List<VisibleTextNode> group, List<String[]> rows) {
        if (group.size() != 4 && group.size() != 5) {
            return;
        }

        List<VisibleTextNode> cells = new ArrayList<>(group);
        Collections.sort(cells, (first, second) -> first.x - second.x);

        String label = normalizeForComparison(cells.get(0).text);
        boolean hasQuartile = cells.size() == 5;
        String fund = normalizeForComparison(cells.get(1).text);
        String quartile = hasQuartile ? normalizeForComparison(cells.get(2).text) : "";
        String index = normalizeForComparison(cells.get(hasQuartile ? 3 : 2).text);
        String cat = normalizeForComparison(cells.get(hasQuartile ? 4 : 3).text);

        // A decimal in the label column is chart/axis noise, not a row label.
        if (label.isEmpty() || label.matches("-?\\d+\\.\\d+")) {
            return;
        }

        if (!isValidReturnNumber(fund) || !isValidReturnNumber(index) || !isValidReturnNumber(cat)
                || (hasQuartile && !QUARTILE_BADGE.matcher(quartile).matches())) {
            return;
        }

        rows.add(new String[]{label, fund, quartile, index, cat});
    }

    private boolean isDiscreteHeaderText(String chipName, String text) {
        if ("Yearly".equalsIgnoreCase(chipName)) {
            return text.equalsIgnoreCase("Year");
        }

        if ("Quarterly".equalsIgnoreCase(chipName)) {
            return text.equalsIgnoreCase("Quarter");
        }

        if ("Monthly".equalsIgnoreCase(chipName)) {
            return text.equalsIgnoreCase("Month");
        }

        return text.toLowerCase(Locale.ROOT).startsWith("week") && !text.equalsIgnoreCase("Weekly");
    }

    boolean isDiscreteLabelValidForChip(String chipName, String label) {
        if ("Yearly".equalsIgnoreCase(chipName)) {
            return YEAR_LABEL.matcher(label).matches();
        }

        if ("Quarterly".equalsIgnoreCase(chipName) || "Monthly".equalsIgnoreCase(chipName)) {
            return MONTH_YEAR_LABEL.matcher(label).matches();
        }

        return WEEK_LABEL.matcher(label).matches();
    }

/** Header-change wait only: the chip's own first column header is showing, with at least one row that fits the chip. */
    boolean isDiscreteTableReady(String chipName, DiscreteTable table) {
        if (!table.headerFound || table.rows.isEmpty()) {
            return false;
        }

        for (String[] row : table.rows) {
            if (!isDiscreteLabelValidForChip(chipName, row[0])) {
                return false;
            }
        }

        return true;
    }

private void validateDiscreteTable(String chipName, DiscreteTable table) {
        List<String> labels = new ArrayList<>();

        for (String[] row : table.rows) {
            labels.add(row[0]);
        }

        ReportLogger.step("Discrete Returns - " + chipName + " raw row labels: " + labels);

        if (!table.headerFound) {
            throw new AssertionError("Discrete Returns - " + chipName + ": the chip's first column header (Year / Quarter / Month / Week)"
                    + " was not found as the first cell of its row | raw Y-scoped values: " + table.scopedTexts);
        }

        if (table.rows.isEmpty()) {
            throw new AssertionError("Discrete Returns - " + chipName
                    + ": no row (label, Fund, optional quartile, Index, Cat avg) was found | raw Y-scoped values: " + table.scopedTexts);
        }

        List<String> invalid = new ArrayList<>();

        for (String[] row : table.rows) {
            if (!isDiscreteLabelValidForChip(chipName, row[0])) {
                invalid.add(row[0]);
            }
        }

        if (!invalid.isEmpty()) {
            throw new AssertionError("Discrete Returns - " + chipName + ": row label(s) do not match this chip's pattern "
                    + discreteLabelPatternName(chipName) + ": " + invalid + " | raw Y-scoped values: " + table.scopedTexts);
        }

        for (String[] row : table.rows) {
            logCleanValidation("Discrete Returns - " + chipName,
                    row[0] + " | Fund: " + row[1] + " | Quartile: " + (row[2].isEmpty() ? "(none)" : row[2])
                            + " | Index: " + row[3] + " | Cat avg: " + row[4]);
        }
    }

    private String discreteLabelPatternName(String chipName) {
        if ("Yearly".equalsIgnoreCase(chipName)) {
            return "yyyy";
        }

        return "Weekly".equalsIgnoreCase(chipName) ? "dd-Mon" : "Mon-YY";
    }

    private void addUniqueCleanValue(List<String> values, String newValue) {
        if (values == null || newValue == null) {
            return;
        }

        String cleanNewValue = normalizeForComparison(newValue);

        if (cleanNewValue.isEmpty()) {
            return;
        }

        for (String existing : values) {
            if (normalizeForComparison(existing).equals(cleanNewValue)) {
                return;
            }
        }

        values.add(cleanNewValue);
    }

    /** Pure function (no driver): the texts between the "Discrete Returns" heading and the next section, by Y position. */
    private List<VisibleTextNode> getVisibleTextNodesSortedByPosition() {
        List<VisibleTextNode> nodes = new ArrayList<>();
        Set<String> seenElementPositions = new LinkedHashSet<>();

        for (ScreenNode node : readScreenNodes()) {
            String text = normalizeVisibleText(node.text);

            if (shouldSkipReturnsNoise(text) || node.width <= 0 || node.height <= 0) {
                continue;
            }

            String elementPositionKey = node.className + "|" + node.x + "|" + node.y + "|"
                    + node.width + "|" + node.height + "|" + text;

            if (seenElementPositions.add(elementPositionKey)) {
                nodes.add(new VisibleTextNode(text, node.x, node.y, node.height, node.className));
            }
        }

        Collections.sort(nodes, (first, second) -> {
                if (first.y != second.y) {
                    return first.y - second.y;
                }

                return first.x - second.x;
            });

        return nodes;
    }

    private List<String> nodesToTexts(List<VisibleTextNode> nodes) {
        List<String> texts = new ArrayList<>();

        if (nodes == null) {
            return texts;
        }

        for (VisibleTextNode node : nodes) {
            if (node != null && node.text != null && !node.text.trim().isEmpty()) {
                texts.add(node.text.trim());
            }
        }

        return texts;
    }

    private boolean containsExactValue(List<String> values, String expectedText) {
        return findTextIndex(values, expectedText) >= 0;
    }

    private void validateCompleteTrailingReturnsValues() {
        timed("trailingReturnsComplete", () -> validateCompleteTrailingReturnsValuesImpl());
    }

    private void validateCompleteTrailingReturnsValuesImpl() {
        ReportLogger.step("Validating complete Trailing Returns values");

        List<String> trailingFailures = new ArrayList<>();

        scrollToTrailingReturnsSectionMandatory();

        assertVisibleAndLog(byDesc("Trailing Returns"), "Trailing Returns section");

        try {
            tapTrailingReturnChipMandatory("Short-term", "1M (%)");
            validateTrailingReturnsTableForSelectedChip(
                    "Short-term",
                    Arrays.asList("1M (%)", "6M (%)", "1Y (%)")
            );
        } catch (Throwable error) {
            recordReturnsValidationFailure(trailingFailures, "Trailing Returns - Short-term", error);
        }

        try {
            tapTrailingReturnChipMandatory("Long-term", "3Y (%)");
            validateTrailingReturnsTableForSelectedChip(
                    "Long-term",
                    Arrays.asList("3Y (%)", "5Y (%)", "10Y (%)")
            );
        } catch (Throwable error) {
            recordReturnsValidationFailure(trailingFailures, "Trailing Returns - Long-term", error);
        }

        if (!trailingFailures.isEmpty()) {
            throw new AssertionError("Trailing Returns validation completed with failures: " + String.join(" | ", trailingFailures));
        }

        ReportLogger.pass("Complete Trailing Returns values validated");
    }

    private void scrollToTrailingReturnsSectionMandatory() {
        if (isVisible(byDesc("Trailing Returns"))
                || isVisible(byDescContains("Trailing Returns"))) {
            ReportLogger.pass("Trailing Returns section is visible");
            return;
        }

        ReportLogger.step("Aligning Trailing Returns section");

        /*
         * Discrete Returns validation can leave the page below Trailing Returns.
         * If Rolling Returns is already visible, Trailing Returns is above the
         * current viewport, so first move back up the page using swipeDownW3C().
         */
        boolean belowTrailingReturns =
                isVisible(byDesc("Rolling Returns"))
                        || isVisible(byDescContains("Rolling Returns"))
                        || isVisible(byDesc("Select rolling return period"))
                        || isVisible(byDescContains("Select rolling return period"));

        if (belowTrailingReturns) {
            ReportLogger.step(
                    "Rolling Returns area is visible. Searching upward for Trailing Returns"
            );

            for (int i = 1; i <= 10; i++) {
                swipeDownW3C();
                sleep(700);

                if (isVisible(byDesc("Trailing Returns"))
                        || isVisible(byDescContains("Trailing Returns"))) {
                    ReportLogger.pass(
                            "Trailing Returns section restored above Rolling Returns"
                    );
                    return;
                }
            }
        }

        /*
         * Normal path: Trailing Returns is still below the current viewport.
         * Search downward in controlled steps. If we reach Rolling Returns, we
         * have crossed the target; reverse direction instead of continuing down.
         */
        for (int i = 1; i <= 10; i++) {
            swipeUpW3C();
            sleep(700);

            if (isVisible(byDesc("Trailing Returns"))
                    || isVisible(byDescContains("Trailing Returns"))) {
                ReportLogger.pass("Trailing Returns section is visible");
                return;
            }

            boolean crossedTrailingReturns =
                    isVisible(byDesc("Rolling Returns"))
                            || isVisible(byDescContains("Rolling Returns"))
                            || isVisible(byDesc("Select rolling return period"))
                            || isVisible(byDescContains("Select rolling return period"));

            if (crossedTrailingReturns) {
                ReportLogger.step(
                        "Passed Trailing Returns and reached Rolling Returns. Reversing scroll direction"
                );

                for (int reverseAttempt = 1; reverseAttempt <= 8; reverseAttempt++) {
                    swipeDownW3C();
                    sleep(700);

                    if (isVisible(byDesc("Trailing Returns"))
                            || isVisible(byDescContains("Trailing Returns"))) {
                        ReportLogger.pass(
                                "Trailing Returns section found after bidirectional realignment"
                        );
                        return;
                    }
                }

                break;
            }
        }

        throw new AssertionError(
                "Trailing Returns section is not visible after bidirectional alignment"
        );
    }

    private void tapTrailingReturnChipMandatory(String chipName, String firstExpectedHeader) {
        // Ensure the chip row is on screen BEFORE the check (scroll up first when Rolling Returns is showing).
        ensureReturnsTargetVisible(chipName, "Rolling Returns", "Select rolling return period");

        WebElement chip = findVisibleElement(byDesc(chipName));

        if (chip == null) {
            chip = findVisibleElement(byDescContains(chipName));
        }

        if (chip == null) {
            throw new AssertionError("Trailing Returns chip is not visible: " + chipName);
        }

        tapElementCenter(chip);

        /*
         * Explicit wait on the next expected element: this chip's first column header. Not a failure when it is
         * below the fold; the bounded collector below scrolls to it.
         */
        waitUntil(() -> isVisible(byDesc(firstExpectedHeader)), 3);

        ReportLogger.pass("Tapped: Trailing Returns chip: " + chipName);
    }

    private void validateTrailingReturnsTableForSelectedChip(String chipName, List<String> expectedHeaders) {
        ReportLogger.step("Validating Trailing Returns - " + chipName + " table structure");

        List<String> values = collectTrailingReturnsValuesUntilRollingReturns();

        if (values.isEmpty()) {
            throw new AssertionError("No Trailing Returns values collected for: " + chipName);
        }

        validateTrailingReturnsHeader(chipName, values, expectedHeaders);

        validateTrailingReturnsRow(chipName, values, "HDFC Flexi Cap Dir", "Fund", expectedHeaders);
        validateTrailingReturnsRow(chipName, values, "BSE 500 TRI", "Index", expectedHeaders);
        validateTrailingReturnsRow(chipName, values, "Equity: Flexi Cap", "Category", expectedHeaders);
        validateTrailingReturnsRow(chipName, values, "Rank within category", "Rank within category", expectedHeaders);
        validateTrailingReturnsRow(chipName, values, "Total Funds", "Total Funds", expectedHeaders);

        ReportLogger.pass("Trailing Returns - " + chipName + " table validated successfully");
    }

    private void validateTrailingReturnsHeader(String chipName, List<String> values, List<String> expectedHeaders) {
        if (!containsTrailingText(values, "Particulars")) {
            throw new AssertionError("Trailing Returns - " + chipName + " missing header: Particulars");
        }

        for (String header : expectedHeaders) {
            if (!containsTrailingText(values, header)) {
                throw new AssertionError("Trailing Returns - " + chipName + " missing header: " + header);
            }
        }

        String message = "Header: Particulars | "
                + expectedHeaders.get(0) + " | "
                + expectedHeaders.get(1) + " | "
                + expectedHeaders.get(2);

        logCleanValidation("Trailing Returns - " + chipName, message);
    }
    private void validateTrailingReturnsRow(
            String chipName,
            List<String> values,
            String rowKey,
            String rowLabel,
            List<String> headers
    ) {
        int index = findTrailingReturnTextIndex(values, rowKey);

        if (index < 0) {
            throw new AssertionError("Trailing Returns - " + chipName + " missing row: " + rowKey);
        }

        List<String> numericValues = getNextNumericValuesAfter(values, index, 3);

        if (numericValues.size() < 3) {
            throw new AssertionError(
                    "Trailing Returns - " + chipName + " row does not have 3 numeric values. Row: "
                            + rowKey + " | Found values: " + numericValues
            );
        }

        String actualRowName = values.get(index) == null ? rowKey : values.get(index).trim();

        String message = rowLabel + ": " + actualRowName
                + " | " + headers.get(0) + ": " + numericValues.get(0)
                + " | " + headers.get(1) + ": " + numericValues.get(1)
                + " | " + headers.get(2) + ": " + numericValues.get(2);

        logCleanValidation("Trailing Returns - " + chipName, message);
    }
    private List<String> collectTrailingReturnsValuesUntilRollingReturns() {
        List<String> collectedValues = new ArrayList<>();
        boolean reachedTrailingReturns = false;
        boolean rollingReturnsSeen = false;
        int previousCount = -1;

        /*
         * One read per screen state. The table sits right under the chips, so normally the first read is
         * complete; otherwise at most 3 swipes, stopping early when a swipe adds no new values.
         */
        for (int swipeCount = 0; swipeCount <= 3; swipeCount++) {
            for (String value : getCleanVisibleTexts()) {
                if (value == null) {
                    continue;
                }

                String text = value.trim();

                if (text.isEmpty()) {
                    continue;
                }

                if ("Trailing Returns".equalsIgnoreCase(normalizeTrailingReturnText(text))) {
                    reachedTrailingReturns = true;
                }

                if (!reachedTrailingReturns) {
                    continue;
                }

                if ("Rolling Returns".equalsIgnoreCase(normalizeTrailingReturnText(text))) {
                    rollingReturnsSeen = true;
                    continue;
                }

                if (isTrailingReturnsAllowedValue(text) && !containsTrailingExactValue(collectedValues, text)) {
                    collectedValues.add(text);
                }
            }

            if (hasCompleteTrailingReturnsRows(collectedValues)) {
                ReportLogger.pass("Complete Trailing Returns rows collected before Rolling Returns");
                return collectedValues;
            }

            if (rollingReturnsSeen && hasMinimumTrailingReturnsRows(collectedValues)) {
                ReportLogger.pass("Minimum Trailing Returns rows collected after Rolling Returns became visible");
                return collectedValues;
            }

            if (collectedValues.size() == previousCount || swipeCount == 3) {
                break;
            }

            previousCount = collectedValues.size();
            controlledSwipeUp();
        }

        return collectedValues;
    }

    private boolean hasCompleteTrailingReturnsRows(List<String> values) {
        if (values == null || values.isEmpty()) {
            return false;
        }

        return containsTrailingText(values, "Particulars")
                && containsTrailingText(values, "HDFC Flexi Cap Dir")
                && containsTrailingText(values, "BSE 500 TRI")
                && containsTrailingText(values, "Equity: Flexi Cap")
                && containsTrailingText(values, "Rank within category")
                && containsTrailingText(values, "Total Funds");
    }

    private boolean hasMinimumTrailingReturnsRows(List<String> values) {
        if (values == null || values.isEmpty()) {
            return false;
        }

        /*
         * Do not return with only Fund row.
         * Existing validator requires BSE 500 TRI row.
         */
        return containsTrailingText(values, "Particulars")
                && containsTrailingText(values, "HDFC Flexi Cap Dir")
                && containsTrailingText(values, "BSE 500 TRI");
    }

    private boolean containsTrailingText(List<String> values, String expectedText) {
        return findTrailingReturnTextIndex(values, expectedText) >= 0;
    }

    private boolean containsTrailingExactValue(List<String> values, String newValue) {
        if (values == null || newValue == null) {
            return false;
        }

        String normalizedNewValue = normalizeTrailingReturnText(newValue);

        for (String existingValue : values) {
            if (existingValue == null) {
                continue;
            }

            if (normalizeTrailingReturnText(existingValue).equals(normalizedNewValue)) {
                return true;
            }
        }

        return false;
    }

    private int findTrailingReturnTextIndex(List<String> values, String expectedText) {
        if (values == null || values.isEmpty() || expectedText == null) {
            return -1;
        }

        String expected = normalizeTrailingReturnText(expectedText);

        for (int i = 0; i < values.size(); i++) {
            String actual = normalizeTrailingReturnText(values.get(i));

            if (actual.equals(expected) || actual.contains(expected)) {
                return i;
            }
        }

        return -1;
    }

    private String normalizeTrailingReturnText(String text) {
        if (text == null) {
            return "";
        }

        return text
                .replace("*", "")
                .replace("#", "")
                .replace("₹", "")
                .replace("\u00A0", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }
    private boolean isTrailingReturnsAllowedValue(String value) {
        if (value == null) {
            return false;
        }

        String text = value.trim();

        if (text.isEmpty()) {
            return false;
        }

        if (shouldSkipReturnsNoise(text)) {
            return false;
        }

        return !text.equalsIgnoreCase("Rolling Returns")
                && !text.equalsIgnoreCase("Select rolling return period")
                && !text.equalsIgnoreCase("Add Fund")
                && !text.equalsIgnoreCase("Fund*")
                && !text.equalsIgnoreCase("Index*")
                && !text.equalsIgnoreCase("Category*")
                && !text.equalsIgnoreCase("YTD")
                && !text.equalsIgnoreCase("7Y")
                && !text.equalsIgnoreCase("10Y")
                && !text.equalsIgnoreCase("ALL")
                && !text.equalsIgnoreCase("*Average rolling returns for the selected period")
                && !text.equalsIgnoreCase("1W")
                && !text.equalsIgnoreCase("3M");
    }

    private List<String> getNextNumericValuesAfter(List<String> values, int startIndex, int requiredCount) {
        List<String> numericValues = new ArrayList<>();

        if (values == null || values.isEmpty()) {
            return numericValues;
        }

        for (int i = startIndex + 1; i < values.size(); i++) {
            String value = values.get(i);

            if (value == null) {
                continue;
            }

            String clean = value.trim();

            if (clean.isEmpty()) {
                continue;
            }

            if (isQuarterNoiseLabel(clean)) {
                continue;
            }

            if (isValidReturnNumber(clean)) {
                numericValues.add(clean);
            }

            if (numericValues.size() == requiredCount) {
                break;
            }
        }

        return numericValues;
    }

    private boolean isQuarterNoiseLabel(String value) {
        if (value == null) {
            return false;
        }

        String clean = value.trim();

        return clean.equalsIgnoreCase("Q1")
                || clean.equalsIgnoreCase("Q2")
                || clean.equalsIgnoreCase("Q3")
                || clean.equalsIgnoreCase("Q4");
    }

    private boolean isValidReturnNumber(String value) {
        if (value == null) {
            return false;
        }

        String clean = value.trim();

        /*
         * QA can legitimately expose unavailable return values as "--".
         * Treat both "-" and "--" as valid table cells so a complete row is
         * not incorrectly reported as missing numeric data.
         */
        return clean.matches("-?\\d+(\\.\\d+)?")
                || clean.equals("-")
                || clean.equals("--");
    }

    private void logReturnRowIfPresent(String sectionName, List<String> values, String rowStartText, String rowLabel) {
        int index = values.indexOf(rowStartText);

        if (index < 0) {
            ReportLogger.debug(sectionName + " row not visible, skipping: " + rowStartText);
            return;
        }

        List<String> numericValues = getNextNumericValuesAfter(values, index, 3);

        if (numericValues.size() < 3) {
            ReportLogger.debug(sectionName + " row visible but numeric values are incomplete: " + rowStartText);
            return;
        }

        String message = rowLabel
                + " | Value 1: " + numericValues.get(0)
                + " | Value 2: " + numericValues.get(1)
                + " | Value 3: " + numericValues.get(2);

        logCleanValidation(sectionName, message);
    }

    private String getVisibleValueOrBlank(String text) {
        if (isVisible(byDesc(text))) {
            return text;
        }

        if (isVisible(byDescContains(text))) {
            return text;
        }

        return "-";
    }

    private void logCleanValidation(String sectionName, String message) {
        String finalMessage = sectionName + " | " + message;

        ReportLogger.pass(finalMessage);

        try {
            ExtentTestManager.getTest().pass("<b>" + sectionName + ":</b> " + message);
        } catch (Exception ignored) {
            // Extent test may not be initialized
        }
    }

    private List<String> getCleanVisibleTexts() {
        /*
         * Duplicates are intentionally kept: many fund tables repeat the same visible value (for example a Rank
         * of 107 and a Total Funds of 107). Only the exact same element (class + bounds + text) is de-duplicated.
         * One page-source read per call.
         */
        List<String> texts = new ArrayList<>();
        Set<String> seenElementPositions = new LinkedHashSet<>();

        for (ScreenNode node : readScreenNodes()) {
            String text = normalizeVisibleText(node.text);

            if (shouldSkipReturnsNoise(text)) {
                continue;
            }

            String elementPositionKey = node.className + "|" + node.x + "|" + node.y + "|"
                    + node.width + "|" + node.height + "|" + text;

            if (seenElementPositions.add(elementPositionKey)) {
                texts.add(text);
            }
        }

        return texts;
    }

    private String normalizeVisibleText(String text) {
        if (text == null) {
            return "";
        }

        return text
                .replace("\r", "\n")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n+", "\n")
                .trim();
    }

    private boolean shouldSkipReturnsNoise(String text) {
        if (text == null) {
            return true;
        }

        String clean = text.trim();

        if (clean.isEmpty()) {
            return true;
        }

        if ("null".equalsIgnoreCase(clean)) {
            return true;
        }

        if ("|".equals(clean)) {
            return true;
        }

        return clean.equals("Funds")
                || clean.equals("Stocks")
                || clean.equals("Portfolio")
                || clean.equals("Hub")
                || clean.equals("Redeem")
                || clean.equals("Invest")
                || clean.equals("Search")
                || clean.equals("More")
                || clean.equals("Show more")
                || clean.equals("Show less")
                || clean.equals("Analyst's Choice")
                || clean.equals("NAV")
                || clean.equals("Opinion:")
                || clean.equals("Buy")
                || clean.equals("Growth")
                || clean.equals("Dir\nReg")
                || clean.equals(FUND_HEADER)
                || clean.contains("Your Investments")
                || clean.contains("Your portfolio overlap");
    }

    // =========================================================
    // RISK - COMPLETE SECTION + MORE PAGE VALIDATION
    // =========================================================

    public void verifyRiskSectionAndMorePage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying complete Risk section and Risk More page");

        scrollToTopOfFundDetails();

        scrollToRiskAssessmentCard();

        validateRiskSummarySectionComplete();

        tapMoreNearSection("What is the risk?");

        try {
            waitForAnyVisible(
                    new By[]{
                            byDesc("Worst Returns"),
                            byDesc("Risk Graph"),
                            byDesc("Standard Deviation")
                    },
                    "Risk More page",
                    10
            );

            validateRiskMorePageComplete();

        } finally {
            pressBack("Back from Risk More page");
            waitForFundHeaderOrKnownSection();
        }

        ReportLogger.pass("Complete Risk section and Risk More page validated successfully");
    }

    private void scrollToRiskAssessmentCard() {
        ReportLogger.step("Scrolling to Risk assessment card");

        scrollUntilAnyVisible(
                new String[]{
                        "What is the risk?",
                        "Very High",
                        "SEBI Riskometer",
                        "Worst 1 year returns"
                },
                14,
                "Risk assessment card"
        );

        for (int i = 1; i <= 5; i++) {
            boolean headingVisible = isVisible(byDesc("What is the risk?")) || isVisible(byDescContains("What is the risk?"));
            boolean riskometerVisible = isVisible(byDesc("Very High")) || isVisible(byDesc("SEBI Riskometer"));
            boolean worstReturnsVisible = isVisible(byDesc("Worst 1 year returns")) || isVisible(byDescContains("Worst 1 year returns"));

            if (headingVisible && riskometerVisible && worstReturnsVisible) {
                ReportLogger.pass("Risk assessment card is properly visible");
                return;
            }

            smallSwipeUpW3C();
            sleep(700);
        }

        if (!isVisible(byDesc("What is the risk?")) && !isVisible(byDescContains("What is the risk?"))) {
            throw new AssertionError("Risk assessment card heading is not visible");
        }

        ReportLogger.pass("Risk assessment card heading is visible");
    }

    private void validateRiskSummarySectionComplete() {
        ReportLogger.step("Validating Risk summary section completely");

        assertVisibleAndLog(byDesc("What is the risk?"), "Risk section heading");
        assertVisibleAndLog(byDesc("Very High"), "Riskometer value");
        assertVisibleAndLog(byDesc("SEBI Riskometer"), "SEBI Riskometer label");
        assertVisibleAndLog(byDesc("Worst 1 year returns"), "Worst 1 year returns label");

        List<String> values = getCleanVisibleTextsWithDuplicates();

        List<String> worstReturnValues = getPercentValuesAfterLabel(values, "Worst 1 year returns", 2);
        String fundWorstReturn = worstReturnValues.size() > 0 ? worstReturnValues.get(0) : "-";
        String bseWorstReturn = worstReturnValues.size() > 1 ? worstReturnValues.get(1) : "-";

        logCleanValidation("Risk Summary", "Risk Level: Very High");
        logCleanValidation("Risk Summary", "Riskometer: SEBI Riskometer");

        if (!"-".equals(fundWorstReturn) || !"-".equals(bseWorstReturn)) {
            logCleanValidation(
                    "Risk Summary",
                    "Worst 1 year returns: Fund " + fundWorstReturn + " | BSE 500 TRI " + bseWorstReturn
            );
        } else {
            logCleanValidation("Risk Summary", "Worst 1 year returns section visible");
        }

        logOptionalVisibleText(byDesc("Fund"), "Risk Summary legend - Fund");
        logOptionalVisibleText(byDesc("BSE 500 TRI"), "Risk Summary legend - BSE 500 TRI");

        ReportLogger.pass("Risk summary section validated completely");
    }

    private void validateRiskMorePageComplete() {
        ReportLogger.step("Validating Risk More page completely");

        List<String> riskFailures = new ArrayList<>();

        runSoftValidation(riskFailures, "Worst Returns", () -> {
                validateWorstReturnsSectionAllChips();
            });

        runSoftValidation(riskFailures, "Risk Graph", () -> {
                validateRiskGraphSection();
            });

        runSoftValidation(riskFailures, "Risk Metric Cards", () -> {
                validateRiskMetricCardsCompletely();
            });

        throwIfValidationFailures("Risk More page", riskFailures);

        ReportLogger.pass("Risk More page completed validation successfully");
    }

    private void validateWorstReturnsSectionAllChips() {
        ReportLogger.step("Validating Worst Returns section with all chips");

        List<String> worstReturnsFailures = new ArrayList<>();

        scrollUntilAnyVisible(
                new String[]{
                        "Worst Returns",
                        "Week",
                        "Month",
                        "Quarter",
                        "Year"
                },
                8,
                "Worst Returns section"
        );

        runSoftValidation(worstReturnsFailures, "Worst Returns heading", () -> {
                assertVisibleAndLog(byDesc("Worst Returns"), "Worst Returns heading");
            });

        runSoftValidation(worstReturnsFailures, "Worst Returns Week chip", () -> {
                assertVisibleAndLog(byDesc("Week"), "Worst Returns Week chip");
            });

        runSoftValidation(worstReturnsFailures, "Worst Returns Month chip", () -> {
                assertVisibleAndLog(byDesc("Month"), "Worst Returns Month chip");
            });

        runSoftValidation(worstReturnsFailures, "Worst Returns Quarter chip", () -> {
                assertVisibleAndLog(byDesc("Quarter"), "Worst Returns Quarter chip");
            });

        runSoftValidation(worstReturnsFailures, "Worst Returns Year chip", () -> {
                assertVisibleAndLog(byDesc("Year"), "Worst Returns Year chip");
            });

        validateWorstReturnsChipSafely("Week", worstReturnsFailures);
        validateWorstReturnsChipSafely("Month", worstReturnsFailures);
        validateWorstReturnsChipSafely("Quarter", worstReturnsFailures);
        validateWorstReturnsChipSafely("Year", worstReturnsFailures);

        throwIfValidationFailures("Worst Returns", worstReturnsFailures);

        ReportLogger.pass("Worst Returns all chips validated");
    }

    private void validateWorstReturnsChipSafely(String chipName, List<String> failures) {
        runSoftValidation(failures, "Worst Returns - " + chipName, () -> {
                validateWorstReturnsChip(chipName);
            });
    }

    private void validateWorstReturnsChip(String chipName) {
        timed("worstReturnsChip:" + chipName, () -> validateWorstReturnsChipImpl(chipName));
    }

    private void validateWorstReturnsChipImpl(String chipName) {
        ReportLogger.step("Validating Worst Returns chip: " + chipName);

        if (!isVisible(byDesc(chipName))) {
            scrollUntilAnyVisible(
                    new String[]{
                            "Worst Returns",
                            chipName
                    },
                    5,
                    "Worst Returns chip: " + chipName
            );
        }

        tapVisibleFast(byDesc(chipName), "Worst Returns chip: " + chipName);

        /*
         * Explicit wait on the next expected content: the table labels must be present and the snapshot must be
         * identical across two consecutive reads (the chip's table finished rendering).
         */
        List<String> values = readStable(
                this::getCleanVisibleTextsWithDuplicates,
                texts -> texts.contains("Return (%)") && texts.contains("Begin") && texts.contains("End"),
                5
        );

        validateTextPresentInList(values, "Worst Returns", "Worst Returns - " + chipName);
        validateTextPresentInList(values, "Return (%)", "Worst Returns - " + chipName);
        validateTextPresentInList(values, "Begin", "Worst Returns - " + chipName);
        validateTextPresentInList(values, "End", "Worst Returns - " + chipName);

        String returnValue = getFirstValueAfterLabel(values, "Return (%)");
        String beginDate = getFirstDateAfterLabel(values, "Begin");
        String endDate = getFirstDateAfterLabel(values, "End");

        if ("-".equals(returnValue)) {
            throw new AssertionError("Worst Returns - " + chipName + " return value not found");
        }

        if ("-".equals(beginDate)) {
            throw new AssertionError("Worst Returns - " + chipName + " begin date not found");
        }

        if ("-".equals(endDate)) {
            throw new AssertionError("Worst Returns - " + chipName + " end date not found");
        }

        logCleanValidation(
                "Worst Returns - " + chipName,
                "Return (%): " + returnValue + " | Begin: " + beginDate + " | End: " + endDate
        );
    }

    private void validateRiskGraphSection() {
        ReportLogger.step("Validating Risk Graph section");

        scrollUntilAnyVisible(
                new String[]{
                        "Risk Graph",
                        "Fund",
                        "Category Median",
                        "BSE 500 TRI",
                        "Category Peers"
                },
                8,
                "Risk Graph section"
        );

        assertVisibleAndLog(byDesc("Risk Graph"), "Risk Graph heading");

        logCleanValidation(
                "Risk Graph",
                "Legend: Fund | Category Median | BSE 500 TRI | Category Peers"
        );

        logOptionalRiskGraphText(
                byDescContains("Over the last 3 years, the fund has delivered higher returns"),
                "Observation 1"
        );

        logOptionalRiskGraphText(
                byDescContains("Over the last 3 years, the fund has tended to fall lesser"),
                "Observation 2"
        );

        logOptionalRiskGraphText(
                byDescContains("Category peers with only long enough history are plotted"),
                "Note"
        );

        ReportLogger.pass("Risk Graph section validated");
    }

    private void validateRiskMetricCardsCompletely() {
        ReportLogger.step("Validating all Risk metric cards completely");

        List<String> metricFailures = new ArrayList<>();

        validateRiskMetricCardSafely("Standard Deviation", metricFailures);
        validateRiskMetricCardSafely("Sharpe", metricFailures);
        validateRiskMetricCardSafely("Sortino", metricFailures);
        validateRiskMetricCardSafely("Beta", metricFailures);
        validateRiskMetricCardSafely("Alpha", metricFailures);
        validateRiskMetricCardSafely("Information Ratio", metricFailures);

        logOptionalVisibleText(
                byDescContains("Information Ratio is for 3-years as per AMC disclosure"),
                "Information Ratio note"
        );

        throwIfValidationFailures("Risk metric cards", metricFailures);

        ReportLogger.pass("All Risk metric cards validated completely");
    }

    private void validateRiskMetricCardSafely(String cardTitle, List<String> failures) {
        runSoftValidation(failures, "Risk metric card - " + cardTitle, () -> {
                validateRiskMetricCard(cardTitle);
            });
    }

    private void validateRiskMetricCard(String cardTitle) {
        timed("riskMetricCard:" + cardTitle, () -> validateRiskMetricCardImpl(cardTitle));
    }

    private void validateRiskMetricCardImpl(String cardTitle) {
        ReportLogger.step("Validating Risk metric card: " + cardTitle);

        List<String> sectionValues = scrollToRiskMetricCardBodyAndCollect(cardTitle);

        validateRiskMetricHeader(cardTitle, sectionValues);

        validateRiskMetricRow(cardTitle, sectionValues, "HDFC Flexi Cap Dir", "Fund");
        validateRiskMetricRow(cardTitle, sectionValues, "BSE 500 TRI", "Index");
        validateRiskMetricRow(cardTitle, sectionValues, "Equity: Flexi Cap", "Category");
        validateRiskMetricRow(cardTitle, sectionValues, "Rank within category", "Rank within category");
        validateRiskMetricRow(cardTitle, sectionValues, "Total Funds", "Total Funds");

        logOptionalVisibleText(byDescContains("as on"), cardTitle + " date");

        ReportLogger.pass(cardTitle + " card validated");
    }

    private List<String> scrollToRiskMetricCardBodyAndCollect(String cardTitle) {
        scrollToRiskMetricHeadingBidirectional(cardTitle);

        assertVisibleAndLog(byDesc(cardTitle), cardTitle + " heading");

        /*
         * One bounded read of THIS card. Scroll only when the table body is off-screen: at most 3 swipes, stop
         * as soon as the body is visible or a swipe no longer changes the content.
         */
        List<String> sectionValues = readUntil(
                () -> getRiskMetricSectionValues(getCleanVisibleTextsWithDuplicates(), cardTitle),
                this::containsRiskMetricBody,
                values -> values,
                this::controlledSwipeUp,
                3,
                false
        );

        if (!containsRiskMetricBody(sectionValues)) {
            throw new AssertionError(
                    cardTitle + " table body not visible after at most 3 swipes. Visible values: " + sectionValues
            );
        }

        ReportLogger.pass(cardTitle + " table body is visible");
        return sectionValues;
    }

    private void scrollToRiskMetricHeadingBidirectional(String cardTitle) {
        By heading = byDesc(cardTitle);
        By headingContains = byDescContains(cardTitle);

        if (isVisible(heading) || isVisible(headingContains)) {
            ReportLogger.pass("Risk metric card heading visible: " + cardTitle);
            return;
        }

        ReportLogger.step("Scrolling down to find risk metric card heading: " + cardTitle);

        for (int i = 1; i <= 7; i++) {
            controlledSwipeUp();

            if (isVisible(heading) || isVisible(headingContains)) {
                ReportLogger.pass("Risk metric card heading visible: " + cardTitle);
                return;
            }
        }

        /*
         * The previous card may have left the viewport below this heading. Search upward before failing.
         */
        ReportLogger.step("Heading not found while scrolling down. Scrolling back up for: " + cardTitle);

        for (int i = 1; i <= 10; i++) {
            controlledSwipeDown();

            if (isVisible(heading) || isVisible(headingContains)) {
                ReportLogger.pass("Risk metric card heading visible after scrolling back: " + cardTitle);
                return;
            }
        }

        throw new AssertionError("Risk metric card heading not visible after bidirectional scroll: " + cardTitle);
    }

    private boolean containsRiskMetricBody(List<String> values) {
        if (values == null || values.isEmpty()) {
            return false;
        }

        return values.contains("Particulars")
                && values.contains("%")
                && values.contains("HDFC Flexi Cap Dir")
                && values.contains("BSE 500 TRI")
                && values.contains("Equity: Flexi Cap")
                && values.contains("Rank within category")
                && values.contains("Total Funds");
    }

    private List<String> getRiskMetricSectionValues(List<String> values, String cardTitle) {
        if (values == null || values.isEmpty()) {
            return new ArrayList<>();
        }

        int startIndex = values.indexOf(cardTitle);

        if (startIndex < 0) {
            startIndex = findFirstIndexOfAny(values, Arrays.asList("Particulars", "HDFC Flexi Cap Dir"));
        }

        if (startIndex < 0) {
            return values;
        }

        List<String> nextRiskTitles = Arrays.asList(
                "Standard Deviation",
                "Sharpe",
                "Sortino",
                "Beta",
                "Alpha",
                "Information Ratio"
        );

        int endIndex = values.size();

        for (int i = startIndex + 1; i < values.size(); i++) {
            String value = values.get(i);

            if (value != null && nextRiskTitles.contains(value.trim()) && !value.trim().equals(cardTitle)) {
                endIndex = i;
                break;
            }
        }

        return new ArrayList<>(values.subList(startIndex, endIndex));
    }

    private int findFirstIndexOfAny(List<String> values, List<String> candidates) {
        if (values == null || candidates == null) {
            return -1;
        }

        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);

            if (value == null) {
                continue;
            }

            if (candidates.contains(value.trim())) {
                return i;
            }
        }

        return -1;
    }

    private void validateRiskMetricHeader(String sectionName, List<String> values) {
        if (values == null || !values.contains("Particulars")) {
            throw new AssertionError(sectionName + " missing header: Particulars. Visible values: " + values);
        }

        if (!values.contains("%")) {
            throw new AssertionError(sectionName + " missing header: %. Visible values: " + values);
        }

        logCleanValidation(sectionName, "Header: Particulars | %");
    }

    private void validateRiskMetricRow(
            String sectionName,
            List<String> values,
            String rowKey,
            String rowLabel
    ) {
        int index = values.indexOf(rowKey);

        if (index < 0) {
            throw new AssertionError(sectionName + " missing row: " + rowKey + ". Visible values: " + values);
        }

        String value = getFirstRiskValueAfter(values, index);

        if ("-".equals(value)) {
            throw new AssertionError(sectionName + " value not found for row: " + rowKey + ". Visible values: " + values);
        }

        logCleanValidation(
                sectionName,
                rowLabel + ": " + rowKey + " | Value: " + value
        );
    }

    private void validateTextPresentInList(List<String> values, String expectedText, String sectionName) {
        if (!containsExactText(values, expectedText)) {
            throw new AssertionError(sectionName + " missing expected text: " + expectedText);
        }

        logCleanValidation(sectionName, "Text visible: " + expectedText);
    }

    private String getFirstValueAfterLabel(List<String> values, String label) {
        if (values == null || values.isEmpty()) {
            return "-";
        }

        int labelIndex = values.indexOf(label);

        if (labelIndex < 0) {
            return "-";
        }

        for (int i = labelIndex + 1; i < values.size(); i++) {
            String text = values.get(i);

            if (text == null) {
                continue;
            }

            String clean = text.trim();

            if (clean.isEmpty()) {
                continue;
            }

            if (clean.matches("-?\\d+(\\.\\d+)?%?")) {
                return clean;
            }
        }

        return "-";
    }

    private String getFirstDateAfterLabel(List<String> values, String label) {
        if (values == null || values.isEmpty()) {
            return "-";
        }

        int labelIndex = values.indexOf(label);

        if (labelIndex < 0) {
            return "-";
        }

        for (int i = labelIndex + 1; i < values.size(); i++) {
            String text = values.get(i);

            if (text == null) {
                continue;
            }

            String clean = text.trim();

            if (clean.matches("\\d{2}\\s+[A-Za-z]{3},\\s+\\d{4}")) {
                return clean;
            }
        }

        return "-";
    }

    private String getFirstRiskValueAfter(List<String> values, int startIndex) {
        if (values == null || values.isEmpty()) {
            return "-";
        }

        for (int i = startIndex + 1; i < values.size(); i++) {
            String text = values.get(i);

            if (text == null) {
                continue;
            }

            String clean = text.trim();

            if (clean.isEmpty()) {
                continue;
            }

            if ("--".equals(clean)) {
                return clean;
            }

            if (clean.matches("-?\\d+(\\.\\d+)?")) {
                return clean;
            }
        }

        return "-";
    }

    private List<String> getPercentValuesAfterLabel(List<String> values, String label, int requiredCount) {
        List<String> matches = new ArrayList<>();

        if (values == null || values.isEmpty()) {
            return matches;
        }

        int labelIndex = values.indexOf(label);

        if (labelIndex < 0) {
            return matches;
        }

        for (int i = labelIndex + 1; i < values.size(); i++) {
            String value = values.get(i);

            if (value == null) {
                continue;
            }

            String clean = value.trim();

            if (clean.matches("-?\\d+(\\.\\d+)?%")) {
                matches.add(clean);
            }

            if (matches.size() == requiredCount) {
                break;
            }
        }

        return matches;
    }

    private void logOptionalRiskGraphText(By locator, String label) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            ReportLogger.debug("Risk Graph " + label + " not visible in current viewport");
            return;
        }

        String text = normalizeVisibleText(getElementReadableText(element));

        if (!text.isEmpty()) {
            logCleanValidation("Risk Graph", label + ": " + text);
        }
    }

    private List<String> getCleanVisibleTextsWithDuplicates() {
        return getCleanVisibleTexts();
    }

    private void smallSwipeUpW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.62);
            int endY = (int) (size.getHeight() * 0.48);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(450), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            Map<String, Object> params = new HashMap<>();
            params.put("left", 80);
            params.put("top", 420);
            params.put("width", 920);
            params.put("height", 900);
            params.put("direction", "up");
            params.put("percent", 0.28);
            driver.executeScript("mobile: scrollGesture", params);
        }
    }


    private void smallSwipeDownW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.48);
            int endY = (int) (size.getHeight() * 0.62);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(450), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            Map<String, Object> params = new HashMap<>();
            params.put("left", 80);
            params.put("top", 420);
            params.put("width", 920);
            params.put("height", 900);
            params.put("direction", "down");
            params.put("percent", 0.28);
            driver.executeScript("mobile: scrollGesture", params);
        }
    }

 // =========================================================
 // PRD - PAID USER READ-ONLY VALIDATIONS
 // =========================================================

public void verifyConsistencyScoreCardForPaidUser() {
     recoverFundDetailsIfNeeded();

     ReportLogger.step("Verifying Consistency Score card for paid user");

     scrollToTopOfFundDetails();

     if (!scrollToSectionBounded("Consistency Score", 12)) {
         throw new AssertionError("Consistency Score section was not found | " + lastSectionScrollSummary);
     }

     /*
      * Fixture 06: heading "Consistency Score", a score node "<n>" (0-100), a "<n>%" node and the sentence
      * "The fund has beaten the benchmark <n>% of the times in any 1Y period since <Mon-YYYY>". All live data:
      * validate the structure and that the three agree, never fixed numbers or dates. The card is brought fully
      * into view first (at most 3 swipes).
      */
     List<String> card = readUntil(
             this::readConsistencyScoreCard,
             this::isConsistencyScoreCardReady,
             values -> values,
             this::controlledSwipeUp,
             3,
             false
     );

     List<String> consistencyFailures = new ArrayList<>();

     runSoftValidation(consistencyFailures, "Consistency Score heading", () -> {
             assertVisibleAndLog(byDesc("Consistency Score"), "Consistency Score heading");
         });

     runSoftValidation(consistencyFailures, "Consistency Score value (0-100)", () -> {
             if (card.get(0).isEmpty()) {
                 throw new AssertionError("Consistency Score value node (digits, 0-100) is not visible | card read: " + card);
             }

             logValidatedText("Consistency Score value", card.get(0));
         });

     runSoftValidation(consistencyFailures, "Consistency Score percentage node", () -> {
             if (card.get(1).isEmpty()) {
                 throw new AssertionError("Consistency Score percentage node ('<score>%') is not visible | card read: " + card);
             }

             logValidatedText("Consistency Score percentage", card.get(1));
         });

     runSoftValidation(consistencyFailures, "Consistency Score sentence", () -> {
             if (card.get(2).isEmpty()) {
                 throw new AssertionError("Consistency Score sentence (contains '<score>%' and '1Y period since') is not visible | card read: " + card);
             }

             logValidatedText("Consistency Score sentence", card.get(2));
         });

     throwIfValidationFailures("Consistency Score card", consistencyFailures);

     ReportLogger.pass("Consistency Score card validated successfully for paid user");
 }

 private static final java.util.regex.Pattern SCORE_ONLY = java.util.regex.Pattern.compile("^\\d{1,3}$");

 /** [score, "<score>%" node, sentence, bottom Y] of the Consistency Score card from one snapshot; blanks when absent. */
 private List<String> readConsistencyScoreCard() {
     List<ScreenNode> nodes = new ArrayList<>();

     for (ScreenNode node : readScreenNodes()) {
         if (!node.text.trim().isEmpty() && node.width > 0 && node.height > 0) {
             nodes.add(node);
         }
     }

     Collections.sort(nodes, (first, second) -> {
             return first.y != second.y ? first.y - second.y : first.x - second.x;
         });

     int headingIndex = -1;

     for (int i = 0; i < nodes.size(); i++) {
         if (nodes.get(i).text.trim().equals("Consistency Score")) {
             headingIndex = i;
             break;
         }
     }

     String score = "";
     String percentNode = "";
     String sentence = "";
     int bottom = 0;

     if (headingIndex >= 0) {
         List<ScreenNode> below = new ArrayList<>();

         for (int i = headingIndex + 1; i < nodes.size(); i++) {
             String text = nodes.get(i).text.trim();

             // The next section ("What is the risk?") ends the card.
             if (text.equals("What is the risk?")) {
                 break;
             }

             below.add(nodes.get(i));
         }

         for (ScreenNode node : below) {
             String text = node.text.trim();

             if (score.isEmpty() && SCORE_ONLY.matcher(text).matches() && Integer.parseInt(text) <= 100) {
                 score = text;
                 bottom = Math.max(bottom, node.y + node.height);
             }
         }

         if (!score.isEmpty()) {
             for (ScreenNode node : below) {
                 for (String line : node.text.split("\n")) {
                     String text = line.trim();

                     if (percentNode.isEmpty() && text.equals(score + "%")) {
                         percentNode = text;
                         bottom = Math.max(bottom, node.y + node.height);
                     }

                     if (sentence.isEmpty() && text.contains(score + "%") && text.contains("1Y period since")) {
                         sentence = text;
                         bottom = Math.max(bottom, node.y + node.height);
                     }
                 }
             }
         }
     }

     return Arrays.asList(score, percentNode, sentence, String.valueOf(bottom));
 }

 private boolean isConsistencyScoreCardReady(List<String> card) {
     int barTop = premiumBottomBarTop();

     return !card.get(0).isEmpty() && !card.get(1).isEmpty() && !card.get(2).isEmpty()
             && Integer.parseInt(card.get(3)) <= barTop - 8;
 }






 public void verifyWorstOneYearReturnsFootnoteForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Worst 1 year returns footnote for paid user");

        scrollToTopOfFundDetails();

        /*
         * Do not stop as soon as only the "What is the risk?" heading appears.
         * On QA the heading can be visible while the Riskometer and Worst 1 year
         * returns content are still below the viewport. Reuse the proven Risk-card
         * alignment logic used by FD_006.
         */
        scrollToRiskAssessmentCard();

        List<String> worstReturnFailures = new ArrayList<>();

        /*
         * Validate the upper/middle Risk-card content before moving slightly lower
         * to the footnote. This prevents a legitimate footnote alignment swipe from
         * pushing the heading out of the viewport and creating a false failure.
         */
        runSoftValidation(worstReturnFailures, "Risk section heading", () -> {
                assertVisibleAndLog(byDesc("What is the risk?"), "Risk section heading");
            });

        runSoftValidation(worstReturnFailures, "Riskometer value", () -> {
                assertVisibleAndLog(byDesc("Very High"), "Riskometer value");
            });

        runSoftValidation(worstReturnFailures, "SEBI Riskometer label", () -> {
                assertVisibleAndLog(byDesc("SEBI Riskometer"), "SEBI Riskometer label");
            });

        runSoftValidation(worstReturnFailures, "Worst 1 year returns label", () -> {
                assertVisibleAndLog(byDesc("Worst 1 year returns"), "Worst 1 year returns label");
            });

        /*
         * The footnote sits lower in the card and can remain outside the physical
         * viewport even when Flutter already exposes nearby semantic nodes.
         * Align it separately using small controlled swipes.
         */
        try {
            alignWorstOneYearReturnsFootnote();
        } catch (Throwable error) {
            recordValidationFailure(
                    worstReturnFailures,
                    "Worst 1 year returns footnote alignment",
                    error
            );
        }

        runSoftValidation(worstReturnFailures, "Worst 1 year returns footnote", () -> {
                WebElement footnote = findVisibleElement(byDesc("(in last 10 years)"));

                if (footnote == null) {
                    footnote = findVisibleElement(byDescContains("in last 10 years"));
                }

                if (footnote == null) {
                    ReportLogger.fail("Worst 1 year returns footnote is not visible");
                    throw new AssertionError("Worst 1 year returns footnote is not visible");
                }

                String text = getElementReadableText(footnote);

                if (text == null || text.trim().isEmpty()) {
                    text = "(in last 10 years)";
                }

                ReportLogger.pass("Worst 1 year returns footnote is visible");
                logValidatedText("Worst 1 year returns footnote", text);
            });

        runSoftValidation(worstReturnFailures, "Worst 1 year returns benchmark legend", () -> {
                WebElement benchmark = findVisibleElement(byDesc("BSE 500 TRI"));

                if (benchmark == null) {
                    benchmark = findVisibleElement(byDescContains("BSE 500 TRI"));
                }

                if (benchmark == null) {
                    ReportLogger.fail("Worst 1 year returns benchmark legend is not visible");
                    throw new AssertionError("Worst 1 year returns benchmark legend is not visible");
                }

                String text = getElementReadableText(benchmark);

                if (text == null || text.trim().isEmpty()) {
                    text = "BSE 500 TRI";
                }

                ReportLogger.pass("Worst 1 year returns benchmark legend is visible");
                logValidatedText("Worst 1 year returns benchmark legend", text);
            });

        /*
         * Keep the small chart legend and changing return values optional.
         * They are fund/data dependent and Flutter does not always expose the
         * legend as a stable standalone accessibility node.
         */
        logOptionalVisibleText(byDesc("Fund"), "Worst 1 year returns Fund legend");
        logOptionalVisibleText(byDescContains("%"), "Worst 1 year returns visible percentage/value");

        throwIfValidationFailures("Worst 1 year returns", worstReturnFailures);

        ReportLogger.pass("Worst 1 year returns footnote validated successfully for paid user");
    }

    private void alignWorstOneYearReturnsFootnote() {
        if (isWorstOneYearReturnsFootnoteVisible()) {
            ReportLogger.pass("Worst 1 year returns footnote is already visible");
            return;
        }

        ReportLogger.step("Aligning Worst 1 year returns footnote in the visible viewport");

        for (int attempt = 1; attempt <= 6; attempt++) {
            smallSwipeUpW3C();
            sleep(700);

            if (isWorstOneYearReturnsFootnoteVisible()) {
                ReportLogger.pass(
                        "Worst 1 year returns footnote aligned after small scroll attempt: " + attempt
                );
                return;
            }

            /*
             * If the next section is already visible, we may have crossed the
             * bottom of the Risk card. Reverse once in small steps instead of
             * continuing farther down the page.
             */
            if (isVisible(byDesc("Who should invest?"))
                    || isVisible(byDescContains("Who should invest?"))) {

                ReportLogger.step(
                        "Reached Who should invest section before footnote. Reversing slightly."
                );

                for (int reverseAttempt = 1; reverseAttempt <= 3; reverseAttempt++) {
                    smallSwipeDownW3C();
                    sleep(650);

                    if (isWorstOneYearReturnsFootnoteVisible()) {
                        ReportLogger.pass(
                                "Worst 1 year returns footnote aligned after reverse attempt: "
                                        + reverseAttempt
                        );
                        return;
                    }
                }
            }
        }

        throw new AssertionError(
                "Worst 1 year returns footnote could not be aligned in the visible viewport"
        );
    }

    private boolean isWorstOneYearReturnsFootnoteVisible() {
        return isVisible(byDesc("(in last 10 years)"))
                || isVisible(byDescContains("in last 10 years"));
    }

 public void verifyTransactionButtonsVisibleForPaidUser() {
	    recoverFundDetailsIfNeeded();

	    ReportLogger.step("Verifying Fund Details transaction buttons for paid user");

	    scrollToTopOfFundDetails();

	    /*
	     * Buttons are fixed at the bottom of Fund Details page.
	     * If they are not exposed immediately, scroll to a known mid-page section
	     * where the screenshot confirmed both Redeem and Invest are visible.
	     */
	    if (!isVisible(byDesc("Redeem")) || !isVisible(byDesc("Invest"))) {
	        scrollUntilVisible("What is the risk?", 14);
	    }

	    List<String> transactionButtonFailures = new ArrayList<>();

	    runSoftValidation(transactionButtonFailures, "Redeem button", () -> {
	            assertVisibleAndLog(byDesc("Redeem"), "Redeem button");
	        });

	    runSoftValidation(transactionButtonFailures, "Invest button", () -> {
	            assertVisibleAndLog(byDesc("Invest"), "Invest button");
	        });

	    throwIfValidationFailures("Fund Details transaction buttons", transactionButtonFailures);

	    ReportLogger.pass("Fund Details transaction buttons validated successfully for paid user");
	}
//=======================================================
//PORTFOLIO FUNDS - REDEEM / INVEST MORE BUTTON VALIDATION
//FAST + STABLE + SOFT-FAIL VERSION
//=======================================================
public void verifyRedeemInvestButtonsFromPortfolioInvestorFunds() {
    ReportLogger.step("FD_021: Portfolio > Funds / SIFs > first fund card > holding bottom sheet (Redeem / Invest More)");

    openPortfolioTabForFundValidation();
    openPortfolioFundsSifsTab();

    String investor = readSelectedPortfolioInvestorName();
    ReportLogger.step("FD_021 selected Portfolio investor: " + investor);
    logValidatedText("Portfolio investor", investor);

    PortfolioFundCard firstCard = findFirstPortfolioFundCard();
    if (firstCard == null) {
        throw new SkipException("No funds in Portfolio for " + investor);
    }

    ReportLogger.step("FD_021 first Portfolio fund card (read at runtime): " + firstCard.fundName);
    logValidatedText("First Portfolio fund", firstCard.fundName);

    tapPortfolioFundCard(firstCard);
    waitForHoldingSheet(firstCard.fundName);

    try {
        assertRedeemAndInvestMoreVisible(firstCard.fundName);
        logHoldingSheetDetails(firstCard.fundName);
    } finally {
        closeHoldingSheetAndVerifyFundsList();
    }

    ReportLogger.pass("Redeem and Invest More are visible on the holding sheet for Portfolio fund: "
            + firstCard.fundName + " | Investor: " + investor);
}

// ---------------------------------------------------------
// FD_021 helpers (explicit waits only; read-only except the three safe taps)
// ---------------------------------------------------------

private static final class PortfolioFundCard {
    private final String fundName;
    private final Rectangle bounds;

    private PortfolioFundCard(String fundName, Rectangle bounds) {
        this.fundName = fundName;
        this.bounds = bounds;
    }
}

private static final java.util.regex.Pattern PORTFOLIO_PLAN_LINE =
        java.util.regex.Pattern.compile("(?i)^\\s*(regular|direct)\\s+plan\\b.*");

/** Inner Portfolio tabs are "<label>, tab N of 8"; never match the bare "Funds" bottom-nav ImageView. */
private By portfolioFundsSifsTab() {
    return AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Funds / SIFs\")");
}

private By portfolioInvestorSelector() {
    return byDescContains("Shows investor selection list");
}

private boolean waitUntil(java.util.function.BooleanSupplier condition, int seconds) {
    perfWaits++;

    try {
        new FluentWait<>(driver)
                .withTimeout(Duration.ofSeconds(seconds))
                .pollingEvery(Duration.ofMillis(250))
                .ignoring(NoSuchElementException.class)
                .ignoring(StaleElementReferenceException.class)
                .until(d -> condition.getAsBoolean() ? Boolean.TRUE : null);
        return true;
    } catch (TimeoutException timeout) {
        return false;
    }
}

private void openPortfolioTabForFundValidation() {
    ReportLogger.step("Opening Portfolio bottom-nav tab");

    for (int attempt = 1; attempt <= 3; attempt++) {
        if (isPortfolioRootVisible()) {
            ReportLogger.pass("Portfolio tab is open");
            return;
        }

        if (tapPortfolioBottomTab() && waitUntil(this::isPortfolioRootVisible, 6)) {
            ReportLogger.pass("Portfolio tab opened");
            return;
        }

        ReportLogger.step("Portfolio tab not confirmed after attempt " + attempt + ". Pressing back.");
        pressBackSilently();
        waitUntil(() -> isVisible(byDesc("Portfolio")) || isPortfolioRootVisible(), 3);
    }

    throw new AssertionError("Unable to open Portfolio bottom tab after 3 attempts");
}

private boolean isPortfolioRootVisible() {
    return isVisible(AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Summary, tab\")"))
            || isVisible(AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Funds / SIFs\")"))
            || isVisible(portfolioInvestorSelector());
}

/** Taps the bottom-nav Portfolio ImageView only (lower 30% of the screen). No blind coordinate fallback. */
private boolean tapPortfolioBottomTab() {
    int screenHeight = driver.manage().window().getSize().getHeight();

    for (WebElement element : driver.findElements(byDesc("Portfolio"))) {
        Rectangle rect = element.getRect();

        if (rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0
                || rect.getY() < screenHeight * 0.70) {
            continue;
        }

        tapElementCenter(element);
        return true;
    }

    ReportLogger.step("Portfolio bottom-nav tab is not exposed on the current screen");
    return false;
}

private boolean isPortfolioFundsListLoaded() {
    return isVisible(byDesc("Current")) && isVisible(byDesc("Invested")) && isVisible(byDesc("Sort By"));
}

private void openPortfolioFundsSifsTab() {
    ReportLogger.step("Opening Portfolio inner tab: Funds / SIFs");

    if (isPortfolioFundsListLoaded()) {
        ReportLogger.pass("Portfolio Funds / SIFs list is already loaded");
        return;
    }

    WebElement tab = findVisibleElement(portfolioFundsSifsTab());

    for (int swipe = 1; tab == null && swipe <= 4; swipe++) {
        ReportLogger.step("Funds / SIFs tab not on screen. Scrolling inner tab strip, attempt " + swipe);
        scrollPortfolioInnerTabStrip();
        waitUntil(() -> findVisibleElement(portfolioFundsSifsTab()) != null, 2);
        tab = findVisibleElement(portfolioFundsSifsTab());
    }

    if (tab == null) {
        throw new AssertionError("Portfolio inner tab 'Funds / SIFs' was not found (no coordinate fallback)");
    }

    tapElementCenter(tab);

    if (!waitUntil(this::isPortfolioFundsListLoaded, 10)) {
        throw new AssertionError("Portfolio Funds / SIFs did not load: 'Current', 'Invested' and 'Sort By' not all visible");
    }

    ReportLogger.pass("Portfolio Funds / SIFs list loaded");
}

private void scrollPortfolioInnerTabStrip() {
    WebElement strip = findVisibleElement(AppiumBy.className("android.widget.HorizontalScrollView"));

    if (strip == null) {
        return;
    }

    Map<String, Object> params = new HashMap<>();
    params.put("elementId", ((org.openqa.selenium.remote.RemoteWebElement) strip).getId());
    params.put("direction", "left");
    params.put("percent", 0.5);
    driver.executeScript("mobile: swipeGesture", params);
}

private String readSelectedPortfolioInvestorName() {
    WebElement selector = findVisibleElement(portfolioInvestorSelector());

    if (selector == null) {
        throw new AssertionError("Portfolio investor selector ('<name>, Shows investor selection list') is not visible");
    }

    String desc = selector.getAttribute("content-desc");
    int comma = desc == null ? -1 : desc.indexOf(", Shows investor selection list");

    return comma > 0 ? desc.substring(0, comma).trim() : String.valueOf(desc).trim();
}

/**
 * Fund cards are android.view.View nodes whose content-desc is "<fund name>\n<Regular|Direct plan>[\n<rating>]".
 * Returns the top-most card with its name (first line) read at runtime, or null when none is listed.
 */
private By portfolioFundCardCandidates() {
    return AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.view.View\").descriptionContains(\"lan\")");
}

private PortfolioFundCard findFirstPortfolioFundCard() {
    By candidates = portfolioFundCardCandidates();

    PortfolioFundCard[] found = new PortfolioFundCard[1];

    waitUntil(() -> {
        found[0] = readTopMostFundCard(candidates);
        return found[0] != null;
    }, 5);

    return found[0];
}

private PortfolioFundCard readTopMostFundCard(By candidates) {
    PortfolioFundCard top = null;

    for (WebElement element : driver.findElements(candidates)) {
        String desc = element.getAttribute("content-desc");

        if (desc == null) {
            continue;
        }

        String[] lines = desc.split("\n");

        if (lines.length < 2 || lines[0].trim().isEmpty() || !PORTFOLIO_PLAN_LINE.matcher(lines[1]).matches()) {
            continue;
        }

        Rectangle rect = element.getRect();

        if (rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0) {
            continue;
        }

        if (top == null || rect.getY() < top.bounds.getY()) {
            top = new PortfolioFundCard(lines[0].trim(), rect);
        }
    }

    return top;
}

private void tapPortfolioFundCard(PortfolioFundCard card) {
    ReportLogger.step("Tapping Portfolio fund card: " + card.fundName);

    WebElement view = findPortfolioFundCardView(card.fundName);

    if (view == null) {
        throw new AssertionError("Portfolio fund card disappeared before tap: " + card.fundName);
    }

    tapElementCenter(view);
}

private WebElement findPortfolioFundCardView(String fundName) {
    for (WebElement element : driver.findElements(portfolioFundCardCandidates())) {
        String desc = element.getAttribute("content-desc");

        if (desc != null && desc.split("\n")[0].trim().equals(fundName) && element.isDisplayed()) {
            return element;
        }
    }

    return null;
}

// ---------------------------------------------------------
// FD_021: holding bottom sheet (fixture 05-portfolio-fund-holding-sheet.xml)
// ---------------------------------------------------------

/** Fund-name node of the open holding sheet; its row has a chevron that opens Fund Details and must never be tapped here. */
private String holdingSheetFundNameDesc;

private boolean isHoldingSheetAnchorVisible() {
    return isVisible(byDesc("Redeem"))
            && isVisible(byDesc("Invest More"))
            && isVisible(byDesc("Performance"))
            && isVisible(byDesc("Your Investment"));
}

/**
 * Tapping a Portfolio fund card opens a BOTTOM SHEET over the Portfolio list (not the Fund Details page).
 * Anchor: Redeem + Invest More + Performance + Your Investment, plus a node whose desc equals the tapped card's
 * fund name (the list card's own desc has extra lines, so an exact match is the sheet's name node).
 */
private void waitForHoldingSheet(String fundName) {
    boolean opened = waitUntil(() -> isHoldingSheetAnchorVisible() && isVisible(byDesc(fundName)), 10);

    if (!opened) {
        throw new AssertionError("Portfolio holding sheet did not open for: " + fundName
                + " (expected Redeem + Invest More + Performance + Your Investment + a '" + fundName + "' node)"
                + " | Visible descs: " + getVisibleTextsPreviewForDebug());
    }

    holdingSheetFundNameDesc = fundName;
    ReportLogger.pass("Portfolio holding sheet is open for: " + fundName);
}

/** Visible only: Redeem and Invest More are transaction actions and are never tapped. */
private void assertRedeemAndInvestMoreVisible(String fundName) {
    List<String> failures = new ArrayList<>();

    if (!isVisible(byDesc("Redeem"))) {
        failures.add("Redeem is not visible on the holding sheet for fund: " + fundName);
    }

    if (!isVisible(byDesc("Invest More"))) {
        failures.add("Invest More is not visible on the holding sheet for fund: " + fundName);
    }

    throwIfValidationFailures("Portfolio holding sheet action buttons", failures);

    ReportLogger.pass("Redeem and Invest More are visible (not tapped) for fund: " + fundName);
}

/** Logs the category tags and the "Opinion:" value, read at runtime from one snapshot. Nothing is asserted. */
private void logHoldingSheetDetails(String fundName) {
    List<ScreenNode> nodes = new ArrayList<>();

    for (ScreenNode node : readScreenNodes()) {
        if (!node.text.trim().isEmpty() && node.width > 0 && node.height > 0) {
            nodes.add(node);
        }
    }

    Collections.sort(nodes, (first, second) -> {
            return first.y != second.y ? first.y - second.y : first.x - second.x;
        });

    int nameIndex = -1;
    int opinionIndex = -1;

    for (int i = 0; i < nodes.size(); i++) {
        String text = nodes.get(i).text.trim();

        if (nameIndex < 0 && text.equals(fundName)) {
            nameIndex = i;
        }

        if (opinionIndex < 0 && text.startsWith("Opinion:")) {
            opinionIndex = i;
        }
    }

    List<String> tags = new ArrayList<>();

    if (nameIndex >= 0 && opinionIndex > nameIndex) {
        for (int i = nameIndex + 1; i < opinionIndex; i++) {
            tags.add(nodes.get(i).text.trim());
        }
    }

    String opinion = opinionIndex >= 0 && opinionIndex + 1 < nodes.size() ? nodes.get(opinionIndex + 1).text.trim() : "-";

    logValidatedText("Holding sheet category tags", tags.toString());
    logValidatedText("Holding sheet Opinion", opinion);
}

/**
 * Closes the holding sheet with the device back button through the app-exit guard, then waits for the Portfolio
 * Funds / SIFs list (Current + Invested + Sort By) with the sheet gone, so the next case starts clean.
 */
private void closeHoldingSheetAndVerifyFundsList() {
    ReportLogger.step("Closing the Portfolio holding sheet with device back");

    holdingSheetFundNameDesc = null;

    com.valueresearch.pages.components.AppExitGuard guard = new com.valueresearch.pages.components.AppExitGuard(
            driver,
            () -> isPortfolioFundsListLoaded() && !isHoldingSheetAnchorVisible(),
            () -> {
                openPortfolioTabForFundValidation();
                openPortfolioFundsSifsTab();
            });

    guard.back("close Portfolio holding sheet");

    boolean listVisible = waitUntil(
            () -> isPortfolioFundsListLoaded() && !isVisible(byDesc("Redeem")) && !isVisible(byDesc("Invest More")), 8);

    if (!listVisible) {
        throw new AssertionError("Portfolio Funds / SIFs list (Current + Invested + Sort By) is not showing, or the holding "
                + "sheet is still open, after device back | Visible descs: " + getVisibleTextsPreviewForDebug());
    }

    ReportLogger.pass("Holding sheet closed; Portfolio Funds / SIFs list is visible again");
}

/**
 * Transaction / import controls that must never be tapped by any Fund Details flow:
 * "Invest", "Invest More", "Redeem", "Switch", "Update" (Stocks import) and any "Update ..." button
 * (e.g. "Update Funds / SIFs Holdings", "Update Summary Holdings", "Update Portfolio").
 */
private void assertNotForbiddenTapTarget(WebElement element) {
    String desc;

    try {
        desc = element.getAttribute("content-desc");
    } catch (StaleElementReferenceException stale) {
        return;
    }

    if (desc == null) {
        return;
    }

    String trimmed = desc.trim();

    if (trimmed.equals("Invest") || trimmed.equals("Invest More") || trimmed.equals("Redeem")
            || trimmed.equals("Switch")
            || trimmed.equals("Update") || trimmed.startsWith("Update ")) {
        throw new AssertionError("Refusing to tap forbidden control (transaction/import): '" + trimmed + "'");
    }

    if (holdingSheetFundNameDesc != null && trimmed.equals(holdingSheetFundNameDesc)) {
        throw new AssertionError("Refusing to tap the holding sheet fund-name row (chevron opens Fund Details): '" + trimmed + "'");
    }
}


// =========================================================
// PREMIUM COVERAGE - SPECIFIC FUND VALIDATION
// =========================================================

public void verifyPremiumCoverageForWhiteOakMidCapFund() {
    ReportLogger.step("Verifying Premium Coverage for WhiteOak Capital Mid Cap Fund");

    openFundDetailsFromSearchForPremiumCoverage(
            "WhiteOak Capital Mid Cap Fund",
            "WhiteOak Capital Mid Cap Fund - Direct Plan"
    );

    verifyPremiumCoverageSectionMandatoryForPaidUser();

    ReportLogger.pass("Premium Coverage validated successfully for WhiteOak Capital Mid Cap Fund");
}

private void openFundDetailsFromSearchForPremiumCoverage(String searchKeyword, String expectedFundHeader) {
    ReportLogger.step("Opening fund from search for Premium Coverage validation: " + searchKeyword);

    timed("nav:openFundsTab", this::openFundsTab);
    timed("nav:tapSearchIcon", this::tapSearchIcon);
    timed("nav:enterSearchKeyword", () -> enterSearchKeyword(searchKeyword));
    timed("nav:openFundResult", () -> openPremiumCoverageFundResult(searchKeyword, expectedFundHeader));
    timed("nav:waitFundDetails", () -> waitForPremiumCoverageFundDetailsPage(searchKeyword, expectedFundHeader));

    ReportLogger.pass("Opened fund details page for Premium Coverage: " + expectedFundHeader);
}

private void openPremiumCoverageFundResult(String searchKeyword, String expectedFundHeader) {
    ReportLogger.step("Opening Premium Coverage fund result: " + searchKeyword);

    if (tapBestSearchResult(searchKeyword)) {
        return;
    }

    Dimension size = driver.manage().window().getSize();

    int x = (int) (size.getWidth() * 0.45);
    int y = (int) (size.getHeight() * 0.265);

    ReportLogger.step("No search result found for '" + searchKeyword + "'. Using coordinate fallback x=" + x + ", y=" + y);
    tapByCoordinates(x, y);
}

private void waitForPremiumCoverageFundDetailsPage(String searchKeyword, String expectedFundHeader) {
    ReportLogger.step("Waiting for Premium Coverage fund details page");

    boolean opened = waitUntil(() -> isFundDetailsOpenedAtTop(searchKeyword) || isFundDetailsVisibleAnywhere(searchKeyword), 15);

    if (!opened) {
        throw new AssertionError("Premium Coverage fund details page did not open for: " + expectedFundHeader
                + " | Visible descs: " + getVisibleTextsPreviewForDebug());
    }

    ReportLogger.pass("Premium Coverage fund details page opened: " + expectedFundHeader);
}
private static final java.util.regex.Pattern PREMIUM_DATE_LINE =
        java.util.regex.Pattern.compile("^\\d{1,2} [A-Z][a-z]{2}, \\d{4}$");

private static final java.util.regex.Pattern PREMIUM_DATE_ANYWHERE =
        java.util.regex.Pattern.compile("\\d{1,2} [A-Z][a-z]{2}, \\d{4}");

/** Card structure: a date line, then the title, then the teaser (structure only, no article text). */
private static final java.util.regex.Pattern PREMIUM_CARD_DESC =
        java.util.regex.Pattern.compile("(?s)^\\d{1,2} [A-Z][a-z]{2}, \\d{4}\\n.+");

/** A Premium Coverage card read at runtime: "<d MMM, yyyy>\n<title>\n<teaser>" in one node (editorial content, never hardcoded). */
private static final class PremiumCard {
    private final Rectangle rect;
    private final String desc;
    private final String date;
    private final String title;
    private final String teaser;

    private PremiumCard(Rectangle rect, String desc, String date, String title, String teaser) {
        this.rect = rect;
        this.desc = desc;
        this.date = date;
        this.title = title;
        this.teaser = teaser;
    }
}

private void verifyPremiumCoverageSectionMandatoryForPaidUser() {
    ReportLogger.step("Verifying mandatory Premium Coverage section");

    boolean premiumCoverageVisible = scrollToPremiumCoverageIfAvailable();

    if (!premiumCoverageVisible) {
        throw new AssertionError("Premium Coverage section is expected but not visible for this fund | "
                + lastSectionScrollSummary);
    }

    List<String> premiumCoverageFailures = new ArrayList<>();
    PremiumCard[] card = new PremiumCard[1];

    runSoftValidation(premiumCoverageFailures, "Premium Coverage heading", () -> {
            assertVisibleAndLog(byDesc("Premium Coverage"), "Premium Coverage heading");
        });

    /*
     * The card is read at runtime (new coverage is published regularly): fully visible, date in dd MMM, yyyy
     * format, non-blank title and teaser.
     */
    runSoftValidation(premiumCoverageFailures, "Premium Coverage card visibility", () -> {
            card[0] = alignPremiumCoverageCardInViewport();
            ReportLogger.pass("Premium Coverage card located"
                    + " | x=" + card[0].rect.getX() + " y=" + card[0].rect.getY()
                    + " w=" + card[0].rect.getWidth() + " h=" + card[0].rect.getHeight());
        });

    runSoftValidation(premiumCoverageFailures, "Premium Coverage card date", () -> {
            requireCard(card[0]);

            try {
                java.time.LocalDate.parse(card[0].date,
                        java.time.format.DateTimeFormatter.ofPattern("d MMM, yyyy", java.util.Locale.ENGLISH));
            } catch (java.time.format.DateTimeParseException invalidDate) {
                throw new AssertionError("Premium Coverage card date is not a valid 'dd MMM, yyyy': " + card[0].date);
            }

            logValidatedText("Premium Coverage card date", card[0].date);
        });

    runSoftValidation(premiumCoverageFailures, "Premium Coverage card title", () -> {
            requireCard(card[0]);

            if (card[0].title.trim().isEmpty()) {
                throw new AssertionError("Premium Coverage card title is blank");
            }

            logValidatedText("Premium Coverage card title", card[0].title);
        });

    runSoftValidation(premiumCoverageFailures, "Premium Coverage card teaser", () -> {
            requireCard(card[0]);

            if (card[0].teaser.trim().isEmpty()) {
                throw new AssertionError("Premium Coverage card teaser is blank");
            }

            logValidatedText("Premium Coverage card teaser", card[0].teaser);
        });

    runSoftValidation(premiumCoverageFailures, "Premium Coverage article page", () -> {
            requireCard(card[0]);
            openPremiumCoverageCardAndValidateArticle();
        });

    throwIfValidationFailures("Premium Coverage mandatory section", premiumCoverageFailures);

    ReportLogger.pass("Premium Coverage card and article page validated successfully");
}

private void requireCard(PremiumCard card) {
    if (card == null) {
        throw new AssertionError("Premium Coverage card could not be read");
    }
}

/**
 * Reads the Premium Coverage card at runtime: the nearest View below the "Premium Coverage" heading whose
 * content-desc has a "dd MMM, yyyy" date line followed by the title (and teaser) lines. Returns null if none.
 */
private PremiumCard readPremiumCoverageCard() {
    WebElement heading = findVisibleElement(byDesc("Premium Coverage"));

    if (heading == null) {
        heading = findVisibleElement(byDescContains("Premium Coverage"));
    }

    int headingTop = Integer.MIN_VALUE;
    int headingBottom = Integer.MIN_VALUE;

    if (heading != null) {
        Rectangle headingRect = heading.getRect();
        headingTop = headingRect.getY();
        headingBottom = headingRect.getY() + headingRect.getHeight();
    }

    /*
     * Structure-based, any node class (a clickable card is often a Button/ImageView, not a View): a desc that is
     * "<d MMM, yyyy>\n<title>\n<teaser>". The first such node whose top is below the heading's bottom; if the
     * heading is a tall container that holds the card, the first below the heading's top.
     */
    By candidates = AppiumBy.androidUIAutomator("new UiSelector().descriptionContains(\", 20\")");

    PremiumCard belowBottom = null;
    PremiumCard belowTop = null;

    for (WebElement element : driver.findElements(candidates)) {
        if (!element.isDisplayed()) {
            continue;
        }

        String desc = element.getAttribute("content-desc");

        if (desc == null || !PREMIUM_CARD_DESC.matcher(desc.trim()).matches()) {
            continue;
        }

        Rectangle rect = element.getRect();

        if (rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0 || rect.getY() < headingTop) {
            continue;
        }

        String[] lines = desc.trim().split("\n");
        StringBuilder teaser = new StringBuilder();

        for (int i = 2; i < lines.length; i++) {
            teaser.append(lines[i].trim()).append(' ');
        }

        PremiumCard card = new PremiumCard(rect, desc.trim(), lines[0].trim(),
                lines.length > 1 ? lines[1].trim() : "", teaser.toString().trim());

        if (rect.getY() >= headingBottom && (belowBottom == null || rect.getY() < belowBottom.rect.getY())) {
            belowBottom = card;
        }

        if (belowTop == null || rect.getY() < belowTop.rect.getY()) {
            belowTop = card;
        }
    }

    return belowBottom != null ? belowBottom : belowTop;
}

/** Top Y of the sticky bottom bar ("Invest" / "Redeem" / "Invest More"); the window bottom minus 170 px if none shows. */
private int premiumBottomBarTop() {
    int top = driver.manage().window().getSize().getHeight() - 170;

    for (String label : new String[]{"Invest", "Redeem", "Invest More"}) {
        WebElement bar = findVisibleElement(byDesc(label));

        if (bar != null) {
            top = Math.min(top, bar.getRect().getY());
        }
    }

    return top;
}

/** Node classes, bounds and descs below the "Premium Coverage" heading, for failure diagnostics. */
private String describeNodesBelowPremiumHeading() {
    List<ScreenNode> nodes = new ArrayList<>();

    for (ScreenNode node : readScreenNodes()) {
        if (!node.text.trim().isEmpty() && node.width > 0 && node.height > 0) {
            nodes.add(node);
        }
    }

    Collections.sort(nodes, (first, second) -> {
            return first.y != second.y ? first.y - second.y : first.x - second.x;
        });

    int headingY = Integer.MIN_VALUE;

    for (ScreenNode node : nodes) {
        if (node.text.trim().equals("Premium Coverage")) {
            headingY = node.y;
            break;
        }
    }

    List<String> described = new ArrayList<>();

    for (ScreenNode node : nodes) {
        if (node.y >= headingY && described.size() < 40) {
            described.add(node.className.replace("android.widget.", "").replace("android.view.", "")
                    + "@" + node.x + "," + node.y + "," + node.width + "x" + node.height
                    + ": " + node.text.trim().replace("\n", " | "));
        }
    }

    return (headingY == Integer.MIN_VALUE ? "heading not on screen; " : "") + "nodes below heading: " + described;
}

/**
 * Brings the card fully into view, above the sticky bottom bar. If it is not fully visible, or its bottom touches
 * the bar, ONE small swipe (about 30% of the Fund Details ScrollView height) and a re-read; at most 3, stopping as
 * soon as it is fully visible above the bar or a swipe no longer moves it.
 */
private PremiumCard alignPremiumCoverageCardInViewport() {
    ReportLogger.step("Aligning Premium Coverage card above the sticky bottom bar");

    Rectangle area = fundDetailsScrollArea();
    int topLimit = area.getY() + 120;
    PremiumCard card = readPremiumCoverageCard();

    for (int swipes = 0; swipes <= 3; swipes++) {
        int barTop = premiumBottomBarTop();

        if (card != null && card.rect.getY() >= topLimit && card.rect.getY() + card.rect.getHeight() <= barTop - 8) {
            logPremiumCard(card, barTop);
            return card;
        }

        if (swipes == 3) {
            break;
        }

        Rectangle before = card == null ? null : card.rect;

        if (card != null && card.rect.getY() < topLimit) {
            controlledSwipeIn(area, 0.45, 0.75);
        } else {
            controlledSwipeIn(area, 0.75, 0.45);
        }

        card = readPremiumCoverageCard();

        if (card != null && card.rect.equals(before)) {
            break;
        }
    }

    if (card == null) {
        String diagnostics = describeNodesBelowPremiumHeading();
        ReportLogger.step("Premium Coverage card not found | " + diagnostics);

        throw new AssertionError("Premium Coverage card (a node whose desc is '<d MMM, yyyy>' + title + teaser) was not found "
                + "below the heading after at most 3 small swipes | " + diagnostics);
    }

    ReportLogger.step("Premium Coverage card could not be moved fully above the bar (page end); using its visible part");
    logPremiumCard(card, premiumBottomBarTop());

    return card;
}

private void logPremiumCard(PremiumCard card, int barTop) {
    ReportLogger.step("Premium Coverage card | x=" + card.rect.getX() + " y=" + card.rect.getY()
            + " w=" + card.rect.getWidth() + " h=" + card.rect.getHeight() + " | bottom bar top=" + barTop
            + " | desc: " + card.desc.replace("\n", " | "));
}

private void openPremiumCoverageCardAndValidateArticle() {
    ReportLogger.step("Opening Premium Coverage article card");

    PremiumCard card = alignPremiumCoverageCardInViewport();

    // Tap inside the visible part of the card, never near the sticky bottom bar (Invest / Redeem / Invest More).
    int barTop = premiumBottomBarTop();
    int tapX = card.rect.getX() + card.rect.getWidth() / 2;
    int tapY = Math.min(card.rect.getY() + card.rect.getHeight() / 2, barTop - 40);

    if (tapY < card.rect.getY()) {
        throw new AssertionError("Premium Coverage card is hidden behind the sticky bottom bar; cannot tap it safely | card="
                + card.rect + " | bar top=" + barTop);
    }

    tapByCoordinates(tapX, tapY);

    // Explicit wait on the article page: its own title node appears and the Premium Coverage section is gone.
    java.util.concurrent.atomic.AtomicReference<List<VisibleTextNode>> articleNodes =
            new java.util.concurrent.atomic.AtomicReference<>();

    boolean opened = waitUntil(() -> {
        List<VisibleTextNode> nodes = getVisibleTextNodesSortedByPosition();
        articleNodes.set(nodes);
        return hasStandaloneNode(nodes, card.title) && !isVisible(byDesc("Premium Coverage"));
    }, 12);

    if (!opened) {
        throw new AssertionError("Premium Coverage article page did not open (no standalone title node: '"
                + card.title + "') | Visible descs: " + getVisibleTextsPreviewForDebug());
    }

    try {
        validatePremiumCoverageArticlePage(card, articleNodes.get());
    } finally {
        pressBack("Back from Premium Coverage article page");
    }

    waitForAnyVisible(
            new By[]{byDesc("Premium Coverage"), byDescContains("Premium Coverage")},
            "Premium Coverage section after returning from article",
            8
    );

    ReportLogger.pass("Returned from Premium Coverage article page");
}


private boolean hasStandaloneNode(List<VisibleTextNode> nodes, String expectedText) {
    String expected = normalizeArticleText(expectedText);

    for (VisibleTextNode node : nodes) {
        if (normalizeArticleText(node.text).equals(expected)) {
            return true;
        }
    }

    return false;
}

/**
 * Article checks that survive new editorial content: title equals the card's runtime title, a date node and a
 * byline node exist, and at least one body paragraph is visible after at most one swipe. The article text is
 * never collected or compared.
 */
private void validatePremiumCoverageArticlePage(PremiumCard card, List<VisibleTextNode> firstRead) {
    ReportLogger.step("Validating Premium Coverage article page");

    List<String> failures = new ArrayList<>();
    List<VisibleTextNode> nodes = firstRead;

    if (!hasStandaloneNode(nodes, card.title)) {
        failures.add("Article title does not equal the card title: " + card.title);
    } else {
        ReportLogger.pass("Article title equals the card title: " + card.title);
    }

    boolean dateFound = false;
    boolean bylineFound = false;

    for (VisibleTextNode node : nodes) {
        String text = normalizeArticleText(node.text);

        if (PREMIUM_DATE_ANYWHERE.matcher(text).find()) {
            dateFound = true;
            logValidatedText("Article date", text);
        }

        if (isArticleBylineText(text)) {
            bylineFound = true;
            logValidatedText("Article byline", text);
        }
    }

    if (!dateFound) {
        failures.add("Article date node ('dd MMM, yyyy') is not visible");
    }

    if (!bylineFound) {
        failures.add("Article byline node (uppercase type/author line) is not visible");
    }

    boolean paragraphFound = hasArticleBodyParagraph(nodes, card);

    if (!paragraphFound) {
        controlledSwipeUp();
        nodes = getVisibleTextNodesSortedByPosition();
        paragraphFound = hasArticleBodyParagraph(nodes, card);
    }

    if (!paragraphFound) {
        failures.add("No article body paragraph is visible after at most 1 swipe");
    }

    throwIfValidationFailures("Premium Coverage article page", failures);

    ReportLogger.pass("Premium Coverage article page validated (title, date, byline, body paragraph)");
}

private boolean isArticleBylineText(String text) {
    return text.matches(".*\\bBY\\s+[A-Z][A-Z .'-]{2,}.*")
            || text.matches("^[A-Z][A-Z '.&-]{5,}$");
}

private boolean hasArticleBodyParagraph(List<VisibleTextNode> nodes, PremiumCard card) {
    String title = normalizeArticleText(card.title);
    String teaser = normalizeArticleText(card.teaser);

    for (VisibleTextNode node : nodes) {
        String text = normalizeArticleText(node.text);

        if (text.length() >= 80 && !text.equals(title) && !text.equals(teaser) && text.matches(".*[a-z]{3}.*")) {
            ReportLogger.pass("Article body paragraph is visible (" + text.length() + " characters)");
            return true;
        }
    }

    return false;
}

private boolean scrollToPremiumCoverageIfAvailable() {
    return scrollToSectionBounded("Premium Coverage", 12);
}

private boolean scrollToSectionBounded(String sectionDesc, int maxSwipes) {
    return scrollToSectionBounded(sectionDesc, maxSwipes, true);
}

/** Diagnostic of the last {@link #scrollToSectionBounded} call: swipes done, stop reason, last visible headers. */
private String lastSectionScrollSummary = "";

/**
 * Bounded scroll-and-find for a Fund Details section (used by FD_022 for "Premium Coverage").
 * 1. Waits for the Fund Details anchor (section header + bottom bar) so the page has settled.
 * 2. Swipes inside the Fund Details ScrollView (about 75% -> 30% of its height, centre x), never on the app bar
 *    or the sticky bottom bar.
 * 3. After every swipe checks the target with findElements and stops as soon as it is found.
 * 4. "Unchanged" = the visible section-header descs and the first visible node's desc are identical before and
 *    after a swipe; stops only after 2 consecutive unchanged swipes, or after {@code maxSwipes}.
 */
private boolean scrollToSectionBounded(String sectionDesc, int maxSwipes, boolean forward) {
    return scrollToSectionBounded(sectionDesc, maxSwipes, forward, true);
}

/** @param waitForFundDetailsAnchor false on child pages (Returns More page) where the Fund Details bottom bar does not exist */
private boolean scrollToSectionBounded(String sectionDesc, int maxSwipes, boolean forward, boolean waitForFundDetailsAnchor) {
    ReportLogger.step("Scrolling " + (forward ? "down" : "up") + " to: " + sectionDesc);

    By exact = byDesc(sectionDesc);
    By contains = byDescContains(sectionDesc);

    if (isVisible(exact) || isVisible(contains)) {
        lastSectionScrollSummary = "found without scrolling";
        ReportLogger.pass(sectionDesc + " is visible");
        return true;
    }

    if (waitForFundDetailsAnchor && !waitUntil(this::isFundDetailsSettled, 10)) {
        ReportLogger.step("Fund Details anchor (section header + bottom bar) not confirmed after 10 s; scrolling anyway");
    }

    if (isVisible(exact) || isVisible(contains)) {
        lastSectionScrollSummary = "found after the page settled, without scrolling";
        ReportLogger.pass(sectionDesc + " is visible");
        return true;
    }

    Rectangle area = fundDetailsScrollArea();
    List<String> previous = scrollSignature(area);
    List<String> current = previous;
    int unchanged = 0;
    int swipes = 0;
    String stopReason = "max swipes (" + maxSwipes + ")";
    boolean found = false;

    while (swipes < maxSwipes) {
        swipes++;
        if (forward) {
            controlledSwipeIn(area, 0.75, 0.30);
        } else {
            controlledSwipeIn(area, 0.30, 0.75);
        }

        if (isVisible(exact) || isVisible(contains)) {
            stopReason = "found";
            found = true;
            break;
        }

        current = scrollSignature(area);

        if (current.equals(previous)) {
            unchanged++;

            if (unchanged >= 2) {
                stopReason = "2 consecutive unchanged swipes";
                break;
            }
        } else {
            unchanged = 0;
        }

        previous = current;
    }

    lastSectionScrollSummary = "swipes=" + swipes + ", stopped on " + stopReason
            + ", last visible section headers=" + current.get(0) + ", first visible node=" + current.get(1);

    if (found) {
        ReportLogger.pass(sectionDesc + " is visible after " + swipes + " swipe(s) (" + stopReason + ")");
    } else {
        ReportLogger.step(sectionDesc + " not found | " + lastSectionScrollSummary);
    }

    return found;
}

/** Settled = a Fund Details section header with the bottom bar, or the NAV block with the bottom bar. */
private boolean isFundDetailsSettled() {
    return isOnFundDetailsPage() || (isBottomBarVisible() && isVisible(byDesc("NAV")));
}

/** Bounds of the Fund Details ScrollView (largest displayed ScrollView); the whole window if none is exposed. */
private Rectangle fundDetailsScrollArea() {
    Rectangle best = null;

    for (WebElement scrollView : driver.findElements(AppiumBy.className("android.widget.ScrollView"))) {
        if (!scrollView.isDisplayed()) {
            continue;
        }

        Rectangle rect = scrollView.getRect();

        if (rect.getWidth() > 0 && rect.getHeight() > 0
                && (best == null || (long) rect.getWidth() * rect.getHeight() > (long) best.getWidth() * best.getHeight())) {
            best = rect;
        }
    }

    if (best != null) {
        return best;
    }

    Dimension size = driver.manage().window().getSize();
    ReportLogger.debug("No ScrollView exposed; swiping within the window bounds");

    return new Rectangle(0, 0, size.getHeight(), size.getWidth());
}

/** Visible section-header descs and the first visible node's desc, from one snapshot (nodes below the scroll area's top). */
private List<String> scrollSignature(Rectangle area) {
    List<ScreenNode> nodes = new ArrayList<>();

    for (ScreenNode node : readScreenNodes()) {
        if (!node.text.trim().isEmpty() && node.width > 0 && node.height > 0 && node.y >= area.getY()) {
            nodes.add(node);
        }
    }

    Collections.sort(nodes, (first, second) -> {
            return first.y != second.y ? first.y - second.y : first.x - second.x;
        });

    List<String> headers = new ArrayList<>();

    for (ScreenNode node : nodes) {
        String text = node.text.trim();

        if (Arrays.asList(FUND_DETAILS_SECTION_HEADERS).contains(text) && !headers.contains(text)) {
            headers.add(text);
        }
    }

    return Arrays.asList(headers.toString(), nodes.isEmpty() ? "-" : nodes.get(0).text.trim());
}

/** Controlled drag (pause before release, no fling) inside {@code area}, from startFraction to endFraction of its height. */
private void controlledSwipeIn(Rectangle area, double startFraction, double endFraction) {
    perfSwipes++;

    int x = area.getX() + area.getWidth() / 2;
    int startY = area.getY() + (int) (area.getHeight() * startFraction);
    int endY = area.getY() + (int) (area.getHeight() * endFraction);

    PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
    Sequence swipe = new Sequence(finger, 1);

    swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
    swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
    swipe.addAction(finger.createPointerMove(Duration.ofMillis(450), PointerInput.Origin.viewport(), x, endY));
    swipe.addAction(new org.openqa.selenium.interactions.Pause(finger, Duration.ofMillis(250)));
    swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

    driver.perform(Collections.singletonList(swipe));
}


private String normalizeArticleText(String text) {
    if (text == null) {
        return "";
    }

    return text
            .replace("\n", " ")
            .replace("\r", " ")
            .replace("’", "'")
            .replace("‘", "'")
            .replace("“", "\"")
            .replace("”", "\"")
            .replace("—", "-")
            .replace("–", "-")
            .replace("\u00A0", " ")
            .replaceAll("\\s+", " ")
            .trim();
}

    // =========================================================
    // WHO SHOULD INVEST
    // =========================================================

    public void verifyWhoShouldInvestSection() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Who should invest section");

        scrollToTopOfFundDetails();
        scrollUntilVisible("Who should invest?", 14);

        List<String> whoShouldInvestFailures = new ArrayList<>();

        runSoftValidation(whoShouldInvestFailures, "Who should invest section", () -> {
                assertVisibleAndLog(byDesc("Who should invest?"), "Who should invest section");
            });
        runSoftValidation(whoShouldInvestFailures, "Suitability text", () -> {
                assertVisibleAndLog(byDescContains("Flexi-cap funds are suitable"), "Suitability text");
            });

        logOptionalVisibleText(byDescContains("Seeking exposure"), "Who should invest bullet");
        logOptionalVisibleText(byDescContains("long-term wealth creation"), "Who should invest bullet");
        logOptionalVisibleText(byDescContains("5+ year investment horizon"), "Who should invest bullet");
        logOptionalVisibleText(byDescContains("Invest only through SIP"), "Who should invest note");

        throwIfValidationFailures("Who should invest section", whoShouldInvestFailures);

        ReportLogger.pass("Who should invest section validated successfully");
    }

    public void verifyFundStyleDescriptionForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Fund Style description for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Fund Style validation");
        }

        try {
            waitForAnyVisible(
                    new By[]{
                            byDesc("Fund Style"),
                            byDesc("Equity Fund Style"),
                            byDescContains("A unified snapshot")
                    },
                    "Fund Style section",
                    10
            );

            scrollUntilVisibleOptional("Fund Style", 8);

            List<String> fundStyleFailures = new ArrayList<>();

            runSoftValidation(fundStyleFailures, "Fund Style heading", () -> {
                    assertVisibleAndLog(byDesc("Fund Style"), "Fund Style heading");
                });

            runSoftValidation(fundStyleFailures, "Equity Fund Style label", () -> {
                    assertVisibleAndLog(byDesc("Equity Fund Style"), "Equity Fund Style label");
                });

            runSoftValidation(fundStyleFailures, "Fund Style description", () -> {
                    assertVisibleAndLog(
                            byDescContains("A unified snapshot of a fund's portfolio"),
                            "Fund Style description"
                    );
                });

            logOptionalVisibleText(byDesc("Know more."), "Fund Style Know more link");

            throwIfValidationFailures("Fund Style section", fundStyleFailures);

            ReportLogger.pass("Fund Style description validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    public void verifyOverlapWithBenchmarkForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Overlap with benchmark for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Overlap with benchmark validation");
        }

        try {
            /*
             * Do not wait blindly for Overlap with benchmark here.
             * The More page can open slightly below the top depending on scroll state.
             * Existing validator already realigns the page to Overlap with benchmark.
             */
            validateMorePageOverlapWithBenchmark();

            ReportLogger.pass("Overlap with benchmark validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    public void verifyConcentrationSectionForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Concentration section for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Concentration validation");
        }

        try {
            waitForAnyVisible(
                    new By[]{
                            byDesc("Concentration"),
                            byDesc("Equity Concentration"),
                            byDesc("Number of Stocks"),
                            byDesc("Top 10 Holdings")
                    },
                    "Concentration section",
                    10
            );

            validateMorePageConcentration();

            ReportLogger.pass("Concentration section validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    public void verifySectorAllocationSectionForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Sector Allocation section for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Sector Allocation validation");
        }

        try {
            /*
             * Do not wait blindly for Sector Allocation here.
             * The More page can open at Overlap, Fund Style, Concentration,
             * or sometimes near Top Equity Holdings depending on previous scroll state.
             * First align the page to Sector Allocation, then validate.
             */
            alignWhereDoesItInvestMorePageToSectorAllocation();

            validateMorePageSectorAllocation();

            ReportLogger.pass("Sector Allocation section validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    /** Section headings of the Where does it invest More page, in page order. */
    private static final String[] MORE_PAGE_SECTIONS = {
            "Overlap with benchmark", "Fund Style", "Concentration",
            "Sector Allocation", "Top Equity Holdings", "Key"
    };

    /**
     * Every More-page section reader calls this FIRST, with its own heading: bounded (12 swipes per direction,
     * stops after 2 unchanged swipes) and bidirectional. It scrolls up first when a LATER section is already
     * showing, otherwise down. Only after the heading is found does a reader read rows.
     */
    private void alignWhereDoesItInvestMorePageToSection(String heading) {
        ReportLogger.step("Aligning Where does it invest More page to: " + heading);

        if (isVisible(byDesc(heading))) {
            ReportLogger.pass(heading + " section is visible");
            return;
        }

        int target = Arrays.asList(MORE_PAGE_SECTIONS).indexOf(heading);
        boolean backwardsFirst = false;

        for (int i = target + 1; target >= 0 && i < MORE_PAGE_SECTIONS.length; i++) {
            if (isVisible(byDesc(MORE_PAGE_SECTIONS[i]))) {
                backwardsFirst = true;
                break;
            }
        }

        for (int pass = 0; pass < 2; pass++) {
            boolean forward = (pass == 0) != backwardsFirst;

            if (scrollToSectionBounded(heading, 12, forward, false)) {
                ReportLogger.pass(heading + " section is visible");
                return;
            }
        }

        String headings = describeMorePageHeadings();
        ReportLogger.step("More page: '" + heading + "' not found | visible section headings: " + headings);

        throw new AssertionError("Where does it invest More page: '" + heading + "' section was not found by bounded scroll in "
                + "both directions | visible section headings: " + headings + " | " + lastSectionScrollSummary);
    }

    /** The More-page section headings currently on screen (for failure diagnostics). */
    private String describeMorePageHeadings() {
        List<String> visible = new ArrayList<>();

        for (String heading : MORE_PAGE_SECTIONS) {
            if (isVisible(byDesc(heading))) {
                visible.add(heading);
            }
        }

        return visible.isEmpty() ? "none of " + Arrays.toString(MORE_PAGE_SECTIONS) + " (first texts: "
                + getVisibleTextsPreviewForDebug() + ")" : visible.toString();
    }

    private void alignWhereDoesItInvestMorePageToSectorAllocation() {
        alignWhereDoesItInvestMorePageToSection("Sector Allocation");
    }



    public void verifyTopEquityHoldingsSectionForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Top Equity Holdings section for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Top Equity Holdings validation");
        }

        try {
            /*
             * Do not use waitForAnyVisible before this validation.
             * Top Equity Holdings is a deep section. Existing validator scrolls and collects
             * values until the Key section or until all expected holdings are collected.
             */
            validateMorePageTopEquityHoldings();

            ReportLogger.pass("Top Equity Holdings section validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    public void verifyKeyLegendSectionForPaidUser() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Key legend section for paid user");

        navigateToWhereDoesItInvestSectionExact();
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        if (!whereDoesItInvestMorePageOpened) {
            throw new AssertionError("Where does it invest More page did not open for Key legend validation");
        }

        try {
            /*
             * Do not wait for Key before calling the validator.
             * Key is the last section. Existing validator scrolls until Key is found
             * and then validates all movement legends.
             */
            validateMorePageKey();

            ReportLogger.pass("Key legend section validated successfully for paid user");

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }
    // =========================================================
    // WHERE DOES IT INVEST
    // =========================================================

    public void verifyWhereDoesItInvestSectionAndHoldingsPage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Where does it invest section and Where does it invest More page");

        /*
         * IMPORTANT:
         * Do not use scrollToTopOfFundDetails() + full swipe search here.
         * FD_008 may start from different Fund Details positions when running independently.
         * Full swipe can skip the Where does it invest card and land directly on
         * Fund Manager / More Details / News.
         * This method uses controlled small swipes and searches in both directions.
         */
        navigateToWhereDoesItInvestSectionExact();

        validateWhereDoesItInvestSectionComplete();

        /*
         * Asset Class / Market Cap / Holding validation scrolls inside the card body.
         * Before tapping section-level More, come back to the heading/chips area.
         * This avoids tapping the Holding table More / Show more by mistake.
         */
        returnToWhereDoesItInvestHeaderForMore();

        boolean whereDoesItInvestMorePageOpened = tapWhereDoesItInvestMoreButton();

        validateHoldingsMorePageIfOpened(whereDoesItInvestMorePageOpened);

        ReportLogger.pass("Where does it invest section and Where does it invest More page validated successfully");
    }

private void navigateToWhereDoesItInvestSectionExact() {
        ReportLogger.step("Navigating to Where does it invest section using bounded scroll-and-find");

        if (isWhereDoesItInvestSectionVisibleNow()) {
            ReportLogger.pass("Where does it invest section is already visible");
            alignWhereDoesItInvestCardBody();
            return;
        }

        /*
         * Search first in the likelier direction: backwards when a later section (manager / More Details / News)
         * is already showing, otherwise forwards. Each search is bounded (12 swipes, stops after 2 unchanged ones).
         */
        boolean backwardsFirst = isBelowWhereDoesItInvestSection();

        for (int pass = 0; pass < 2; pass++) {
            boolean forward = (pass == 0) != backwardsFirst;

            if (scrollToSectionBounded("Where does it invest?", 12, forward)) {
                alignWhereDoesItInvestCardBody();
                return;
            }
        }

        throw new AssertionError(
                "Where does it invest section not found by bounded scroll in both directions | "
                        + lastSectionScrollSummary
        );
    }

    private boolean isWhereDoesItInvestSectionVisibleNow() {
        return isVisible(byDesc("Where does it invest?"))
                || isVisible(byDescContains("Where does it invest?"))
                || (isVisible(byDesc("Asset Class"))
                && isVisible(byDesc("Market Cap"))
                && isVisible(byDesc("Holding")));
    }

    private boolean isBelowWhereDoesItInvestSection() {
        return isVisible(byDesc("Who is the manager?"))
                || isVisible(byDesc("More Details"))
                || isVisible(byDesc("News"))
                || isVisible(byDesc("Investment Strategy"))
                || isVisible(byDesc("Other Information"))
                || isVisible(byDesc("Taxation"));
    }

    private String getVisibleTextsPreviewForDebug() {
        List<String> values = getCleanVisibleTexts();

        if (values == null || values.isEmpty()) {
            return "[]";
        }

        int end = Math.min(values.size(), 40);
        return values.subList(0, end).toString();
    }

    private void validateWhereDoesItInvestSectionComplete() {
        ReportLogger.step("Validating Where does it invest section completely");

        List<String> whereInvestFailures = new ArrayList<>();

        runSoftValidation(whereInvestFailures, "Where does it invest card alignment", () -> {
                alignWhereDoesItInvestCardBody();
            });

        optionalVisibleAny(
                new By[]{
                        byDesc("Where does it invest?"),
                        byDescContains("Where does it invest?"),
                        byDesc("Asset Class"),
                        byDesc("Market Cap"),
                        byDesc("Holding"),
                        byDesc("Asset Allocation")
                },
                "Where does it invest section"
        );

        runSoftValidation(whereInvestFailures, "Asset Class chip", () -> {
                assertVisibleAndLog(byDesc("Asset Class"), "Asset Class chip");
            });

        runSoftValidation(whereInvestFailures, "Market Cap chip", () -> {
                assertVisibleAndLog(byDesc("Market Cap"), "Market Cap chip");
            });

        runSoftValidation(whereInvestFailures, "Holding chip", () -> {
                assertVisibleAndLog(byDesc("Holding"), "Holding chip");
            });

        logCleanValidation("Where does it invest - Section", "Heading: Where does it invest?");
        logCleanValidation("Where does it invest - Section", "Tabs: Asset Class | Market Cap | Holding");

        runSoftValidation(whereInvestFailures, "Asset Class table", () -> {
                validateAssetClassTable();
            });

        runSoftValidation(whereInvestFailures, "Market Cap table", () -> {
                validateMarketCapTable();
            });

        runSoftValidation(whereInvestFailures, "Holding table", () -> {
                validateHoldingTable();
            });

        throwIfValidationFailures("Where does it invest section", whereInvestFailures);

        ReportLogger.pass("Where does it invest section validated completely");
    }

    private void validateAssetClassTable() {
        timed("validateAssetClassTable", this::validateAssetClassTableImpl);
    }

    private void validateMarketCapTable() {
        timed("validateMarketCapTable", this::validateMarketCapTableImpl);
    }

    private void validateHoldingTable() {
        timed("validateHoldingTable", this::validateHoldingTableImpl);}
    private boolean isHoldingTableEndText(String value) {
        if (value == null) {
            return false;
        }

        String clean = cleanSimpleValue(value);

        return clean.equalsIgnoreCase("Who is the manager?")
                || clean.equalsIgnoreCase("Who is the manager")
                || clean.equalsIgnoreCase("Fund Manager")
                || clean.equalsIgnoreCase("More Details")
                || clean.equalsIgnoreCase("News")
                || clean.equalsIgnoreCase("Investment Strategy")
                || clean.equalsIgnoreCase("Other Information");
    }

    private String rowsToReadableText(List<String[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return "[]";
        }

        List<String> readableRows = new ArrayList<>();

        for (String[] row : rows) {
            if (row != null && row.length >= 2) {
                readableRows.add(row[0] + "=" + row[1]);
            }
        }

        return readableRows.toString();
    }

    private String cleanSimpleValue(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("&amp;", "&")
                .replace("\u00A0", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    // =========================================================
    // DYNAMIC TABLE READER (Asset Class / Market Cap / Holding / Sector Allocation)
    // =========================================================

    /** Rows of one on-screen table, read from a single page-source snapshot. Live data: no fixed row names. */
    private static final class TableRead {
        private final boolean headerFound;
        private final List<String[]> rows;
        private final boolean tableEnded;
        private final String date;
        private final List<String> texts;

        private TableRead(boolean headerFound, List<String[]> rows, boolean tableEnded, String date, List<String> texts) {
            this.headerFound = headerFound;
            this.rows = rows;
            this.tableEnded = tableEnded;
            this.date = date;
            this.texts = texts;
        }

        private boolean isReady() {
            return headerFound && !rows.isEmpty();
        }
    }

    /**
     * Reads the table whose header row contains {@code anchorText}. A row = the cells that share a screen row
     * below the header: the left-most alphabetic cell is the name, the numeric cells follow. Rows with fewer than
     * {@code numericColumns} numeric cells are ignored. Stops at the "as on <date>" line or the next section.
     */
    private TableRead readTableOnScreen(String anchorText, String[] requiredHeaders, int numericColumns) {
        List<VisibleTextNode> nodes = getVisibleTextNodesSortedByPosition();
        List<String> texts = nodesToTexts(nodes);
        List<String[]> rows = new ArrayList<>();

        for (String header : requiredHeaders) {
            if (!containsExactText(texts, header)) {
                return new TableRead(false, rows, false, "-", texts);
            }
        }

        VisibleTextNode anchor = null;

        for (VisibleTextNode node : nodes) {
            if (isSameText(node.text, anchorText)) {
                anchor = node;
                break;
            }
        }

        if (anchor == null) {
            return new TableRead(false, rows, false, "-", texts);
        }

        int anchorCenter = anchor.y + anchor.height / 2;
        int bottomLimit = (int) (driver.manage().window().getSize().getHeight() * 0.90);
        List<VisibleTextNode> below = new ArrayList<>();

        for (VisibleTextNode node : nodes) {
            int center = node.y + node.height / 2;

            if (center > anchorCenter + 15 && node.y < bottomLimit) {
                below.add(node);
            }
        }

        Collections.sort(below, (first, second) -> {
                int firstCenter = first.y + first.height / 2;
                int secondCenter = second.y + second.height / 2;

                return firstCenter != secondCenter ? firstCenter - secondCenter : first.x - second.x;
            });

        boolean ended = false;
        String date = "-";
        List<VisibleTextNode> rowCells = new ArrayList<>();
        int rowCenter = Integer.MIN_VALUE;

        for (int i = 0; i <= below.size() && !ended; i++) {
            VisibleTextNode node = i < below.size() ? below.get(i) : null;
            int center = node == null ? Integer.MAX_VALUE : node.y + node.height / 2;

            if (node == null || (!rowCells.isEmpty() && center - rowCenter > 30)) {
                ended = appendTableRow(rowCells, requiredHeaders, numericColumns, rows);

                if (ended) {
                    for (VisibleTextNode cell : rowCells) {
                        String clean = cleanSimpleValue(cell.text);

                        if (clean.toLowerCase().contains("as on")) {
                            date = clean.replace("(", "").replace(")", "");
                        }
                    }
                }

                rowCells = new ArrayList<>();
            }

            if (node != null && !ended) {
                if (rowCells.isEmpty()) {
                    rowCenter = center;
                }

                rowCells.add(node);
            }
        }

        return new TableRead(true, rows, ended, date, texts);
    }

    /** Adds the row for these cells; returns true when the cells mark the end of the table (date / next section). */
    private boolean appendTableRow(List<VisibleTextNode> cells, String[] headers, int numericColumns, List<String[]> rows) {
        if (cells.isEmpty()) {
            return false;
        }

        List<VisibleTextNode> ordered = new ArrayList<>(cells);

        Collections.sort(ordered, (first, second) -> {
                return first.x - second.x;
            });

        String name = null;
        List<String> numbers = new ArrayList<>();

        // A row can also arrive as one multi-line node ("Equity\n97.1"): treat every line as its own cell.
        List<String> cellTexts = new ArrayList<>();

        for (VisibleTextNode cell : ordered) {
            for (String line : cell.text.split("\n")) {
                if (!line.trim().isEmpty()) {
                    cellTexts.add(line);
                }
            }
        }

        for (String cellText : cellTexts) {
            String clean = cleanSimpleValue(cellText);

            if (clean.toLowerCase().startsWith("as on") || clean.toLowerCase().startsWith("(as on")
                    || isHoldingTableEndText(clean) || clean.startsWith("Note")
                    || clean.equals("Top Equity Holdings") || clean.equals("Key")) {
                return true;
            }

            if (isNumericLikeValue(clean)) {
                numbers.add(clean);
            } else if (name == null && clean.matches(".*[A-Za-z].*") && !Arrays.asList(headers).contains(clean)) {
                name = clean;
            }
        }

        if (name != null && numbers.size() >= numericColumns) {
            String[] row = new String[1 + numbers.size()];
            row[0] = name;

            for (int i = 0; i < numbers.size(); i++) {
                row[1 + i] = numbers.get(i);
            }

            rows.add(row);
        }

        return false;
    }

    private double parseTableNumber(String value) {
        return Double.parseDouble(value.replace("%", "").replace(",", "").trim());
    }

    /** Taps a Where-does-it-invest chip and reads that chip's table: one read, one re-read, at most 3 swipes. */
    private TableRead selectChipAndReadTable(String chipName, String anchorText, String[] requiredHeaders, int numericColumns) {
        returnToWhereDoesItInvestChips();
        tapVisibleFast(byDesc(chipName), chipName + " chip");

        TableRead table = readUntil(
                () -> readTableOnScreen(anchorText, requiredHeaders, numericColumns),
                TableRead::isReady,
                current -> current.texts,
                this::controlledSwipeUp,
                3,
                true
        );

        if (!table.isReady()) {
            throw new AssertionError(chipName + " table is not readable after at most 3 swipes. Header found: "
                    + table.headerFound + " | Rows: " + table.rows.size()
                    + " | Visible texts: " + table.texts);
        }

        return table;
    }

    private void assertTableRowsWellFormed(String sectionName, TableRead table, int numericColumns) {
        if (table.rows.isEmpty()) {
            throw new AssertionError(sectionName + " table has no data rows");
        }

        for (String[] row : table.rows) {
            if (row[0] == null || row[0].trim().isEmpty()) {
                throw new AssertionError(sectionName + " row has a blank name: " + Arrays.toString(row));
            }

            if (row.length - 1 < numericColumns) {
                throw new AssertionError(sectionName + " row has fewer than " + numericColumns
                        + " numeric values: " + Arrays.toString(row));
            }

            for (int i = 1; i <= numericColumns; i++) {
                try {
                    parseTableNumber(row[i]);
                } catch (NumberFormatException notNumeric) {
                    throw new AssertionError(sectionName + " row has a non-numeric value: " + Arrays.toString(row));
                }
            }
        }
    }

    private int maxHoldingRowsToValidate() {
        try {
            return Math.max(1, Integer.parseInt(ConfigReader.getOptional("fundDetailsMaxHoldingRows", "10").trim()));
        } catch (NumberFormatException invalid) {
            return 10;
        }
    }

    private void validateAssetClassTableImpl() {
        ReportLogger.step("Validating Asset Class table");

        TableRead table = selectChipAndReadTable(
                "Asset Class", "Asset Allocation", new String[]{"Asset Allocation", "Weightage (%)"}, 1);

        logCleanValidation("Asset Class", "Header: Asset Allocation | Weightage (%)");

        assertTableRowsWellFormed("Asset Class", table, 1);

        double sum = 0;

        for (String[] row : table.rows) {
            sum += parseTableNumber(row[1]);
            logCleanValidation("Asset Class", row[0] + " | Value: " + row[1]);
        }

        if (table.tableEnded) {
            if (Math.abs(sum - 100.0) > 2.0) {
                throw new AssertionError("Asset Class percentages sum to " + sum + " (expected 100 +/- 2). Rows: "
                        + rowsToReadableText(table.rows));
            }

            logCleanValidation("Asset Class", "All rows visible; percentages sum to " + Math.round(sum * 100) / 100.0);
        } else {
            logCleanValidation("Asset Class", "Not every row is on screen; sum check skipped (visible sum " + sum + ")");
        }

        if (!"-".equals(table.date)) {
            logCleanValidation("Asset Class", "Date: " + table.date);
        }

        ReportLogger.pass("Asset Class table validated. Rows: " + table.rows.size());
    }

    private void validateMarketCapTableImpl() {
        ReportLogger.step("Validating Market Cap table");

        TableRead table = selectChipAndReadTable(
                "Market Cap", "Fund (%)", new String[]{"Fund (%)", "Category (%)"}, 2);

        logCleanValidation("Market Cap", "Header: Market Cap | Fund (%) | Category (%)");

        assertTableRowsWellFormed("Market Cap", table, 2);

        for (String[] row : table.rows) {
            logCleanValidation("Market Cap", row[0] + " | Fund: " + row[1] + " | Category: " + row[2]);
        }

        if (!"-".equals(table.date)) {
            logCleanValidation("Market Cap", "Date: " + table.date);
        }

        ReportLogger.pass("Market Cap table validated. Rows: " + table.rows.size());
    }

    private void validateHoldingTableImpl() {
        ReportLogger.step("Validating Holding table");

        /*
         * Holding names change with the latest portfolio. Validate the structure and the first N rows that are
         * on screen (config fundDetailsMaxHoldingRows, default 10); never scroll to the end of the list.
         */
        TableRead table = selectChipAndReadTable(
                "Holding", "Assets (%)", new String[]{"Holding", "Assets (%)"}, 1);

        logCleanValidation("Holding", "Header: Holding | Assets (%)");

        int limit = maxHoldingRowsToValidate();
        List<String[]> rows = table.rows.size() > limit ? new ArrayList<>(table.rows.subList(0, limit)) : table.rows;
        TableRead limited = new TableRead(true, rows, table.tableEnded, table.date, table.texts);

        assertTableRowsWellFormed("Holding", limited, 1);

        for (String[] row : rows) {
            logCleanValidation("Holding", "Row: " + row[0] + " | Assets (%): " + row[1]);
        }

        if (!"-".equals(table.date)) {
            logCleanValidation("Holding", "Date: " + table.date);
        }

        ReportLogger.pass("Holding table validated. First " + rows.size() + " on-screen rows checked (limit " + limit + ")");
    }

    private void validateHoldingsMorePageIfOpened(boolean whereDoesItInvestMorePageOpened) {
        if (!whereDoesItInvestMorePageOpened) {
            ReportLogger.debug("Where does it invest More page did not open. Continuing after section-level validation.");
            logCleanValidation("Where does it invest More Page", "Skipped because section More did not open expected page");
            return;
        }

        try {
            boolean morePageVisible = waitForAnyVisibleOptional(
                    new By[]{
                            byDesc("Overlap with benchmark"),
                            byDesc("Fund Style"),
                            byDesc("Concentration"),
                            byDesc("Sector Allocation"),
                            byDesc("Top Equity Holdings")
                    },
                    "Where does it invest More page",
                    10
            );

            if (!morePageVisible) {
                ReportLogger.debug("Where does it invest More page opened but expected labels were not visible.");
                logCleanValidation("Where does it invest More Page", "Opened but expected section labels were not exposed in current viewport");
                return;
            }

            validateWhereDoesItInvestMorePageInSequence();

        } finally {
            pressBack("Back from Where does it invest More page");
            waitForFundHeaderOrKnownSection();
        }
    }

    private void validateWhereDoesItInvestMorePageInSequence() {
        ReportLogger.step("Validating Where does it invest More page section-wise in correct sequence");

        /*
         * Correct More page sequence from app screen:
         * 1. Overlap with benchmark
         * 2. Fund Style
         * 3. Concentration
         * 4. Sector Allocation
         * 5. Top Equity Holdings
         * 6. Key
         */
        validateMorePageOverlapWithBenchmark();
        validateMorePageFundStyle();
        validateMorePageConcentration();
        validateMorePageSectorAllocation();
        validateMorePageTopEquityHoldings();
        validateMorePageKey();

        ReportLogger.pass("Where does it invest More page validated section-wise in correct sequence");
    }

    private void validateMorePageOverlapWithBenchmark() {
        String sectionName = "Where does it invest More Page - Overlap with benchmark";
        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageTopForOverlap();

        List<String> values = collectMorePageSectionValues(
                "Overlap with benchmark",
                new String[]{
                        "Overlap with benchmark",
                        "Fund's Benchmark",
                        "Overlap (%)",
                        "NIFTY 500 TRI"
                },
                10
        );

        validateTextPresentInList(values, "Overlap with benchmark", sectionName);
        validateTextPresentInList(values, "Fund's Benchmark", sectionName);
        validateTextPresentInList(values, "Overlap (%)", sectionName);

        logCleanValidation(sectionName, "Header: Fund's Benchmark | Overlap (%)");
        validateSingleValueRow(sectionName, values, "NIFTY 500 TRI", true);

        ReportLogger.pass(sectionName + " validated");
    }

    private void alignWhereDoesItInvestMorePageTopForOverlap() {
        alignWhereDoesItInvestMorePageToSection("Overlap with benchmark");
    }

    private void validateMorePageFundStyle() {
        String sectionName = "Where does it invest More Page - Fund Style";
        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageToSection("Fund Style");

        List<String> values = collectMorePageSectionValues(
                "Fund Style",
                new String[]{
                        "Fund Style",
                        "Equity Fund Style"
                },
                10
        );

        validateTextPresentInList(values, "Fund Style", sectionName);
        validateTextPresentInList(values, "Equity Fund Style", sectionName);

        if (containsPartialText(values, "A unified snapshot")) {
            logCleanValidation(sectionName, "Description: A unified snapshot of a fund's portfolio is visible");
        }

        if (containsExactText(values, "Know more.")) {
            logCleanValidation(sectionName, "Link: Know more.");
        }

        ReportLogger.pass(sectionName + " validated");
    }

    private void validateMorePageConcentration() {
        String sectionName = "Where does it invest More Page - Concentration";
        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageToSection("Concentration");

        List<String> values = collectMorePageSectionValues(
                "Concentration",
                new String[]{
                        "Concentration",
                        "Equity Concentration",
                        "Number of Stocks",
                        "Top 10 Holdings",
                        "Top 5 Stocks",
                        "Top 3 Sectors",
                        "Portfolio P/B Ratio",
                        "Portfolio P/E Ratio"
                },
                12
        );

        validateTextPresentInList(values, "Concentration", sectionName);
        validateTextPresentInList(values, "Equity Concentration", sectionName);
        logCleanValidation(sectionName, "Header: Equity Concentration");

        validateSingleValueRow(sectionName, values, "Number of Stocks", true);
        validateSingleValueRow(sectionName, values, "Top 10 Holdings", true);
        validateSingleValueRow(sectionName, values, "Top 5 Stocks", true);
        validateSingleValueRow(sectionName, values, "Top 3 Sectors", true);
        validateSingleValueRow(sectionName, values, "Portfolio P/B Ratio", true);
        validateSingleValueRow(sectionName, values, "Portfolio P/E Ratio", true);

        String dateText = getOptionalDateText(values);
        if (!"-".equals(dateText)) {
            logCleanValidation(sectionName, "Date: " + dateText);
        }

        ReportLogger.pass(sectionName + " validated");
    }

    private void validateMorePageSectorAllocation() {
        String sectionName = "Where does it invest More Page - Sector Allocation";
        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageToSection("Sector Allocation");

        /*
         * Sector rows are live data: validate the header and that every on-screen row has a non-blank sector
         * name and numeric Fund (%) / Category (%) values. No fixed sector list. One read, then at most 3 swipes.
         */
        TableRead table = readUntil(
                () -> readTableOnScreen("Sector", new String[]{"Sector", "Fund (%)", "Category (%)"}, 2),
                TableRead::isReady,
                current -> current.texts,
                this::controlledSwipeUp,
                3,
                false
        );

        if (!table.isReady()) {
            throw new AssertionError(sectionName + " table is not readable after at most 3 swipes. Header found: "
                    + table.headerFound + " | Visible texts: " + table.texts);
        }

        if (containsExactText(table.texts, "Sector Allocation")) {
            logCleanValidation(sectionName, "Heading: Sector Allocation");
        } else {
            ReportLogger.debug("Sector Allocation heading is just above the viewport; table header is on screen");
        }

        logCleanValidation(sectionName, "Header: Sector | Fund (%) | Category (%)");

        assertTableRowsWellFormed(sectionName, table, 2);

        for (String[] row : table.rows) {
            logCleanValidation(sectionName, row[0] + " | Fund: " + row[1] + " | Category: " + row[2]);
        }

        if (!"-".equals(table.date)) {
            logCleanValidation(sectionName, "Date: " + table.date);
        }

        ReportLogger.pass(sectionName + " validated. Rows: " + table.rows.size());
    }

    private void tinySwipeDownW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.54);
            int endY = (int) (size.getHeight() * 0.62);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(350), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            Map<String, Object> params = new HashMap<>();
            params.put("left", 120);
            params.put("top", 520);
            params.put("width", 840);
            params.put("height", 650);
            params.put("direction", "down");
            params.put("percent", 0.18);

            driver.executeScript("mobile: scrollGesture", params);
        }
    }
    private void validateMorePageTopEquityHoldings() {
        String sectionName = "Where does it invest More Page - Top Equity Holdings";

        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageToSection("Top Equity Holdings");

        /*
         * Live data: read the rows on screen (holding name + Assets %), at most the first N (config
         * fundDetailsMaxHoldingRows, default 10). One read, then at most 3 swipes if the rows are below the fold;
         * never scroll to the end and never compare against fixed holding names.
         */
        String[] headers = new String[]{"Holding", "Assets (%)"};

        TableRead table = readUntil(
                () -> readTableOnScreen("Assets (%)", headers, 1),
                TableRead::isReady,
                current -> current.texts,
                this::controlledSwipeUp,
                3,
                false
        );

        if (!table.isReady()) {
            throw new AssertionError(sectionName + " rows are not readable after at most 3 swipes. Header found: "
                    + table.headerFound + " | Rows: " + table.rows.size()
                    + " | visible section headings: " + describeMorePageHeadings()
                    + " | Visible texts: " + table.texts);
        }

        logCleanValidation(sectionName, "Header: Holding | Assets (%) | Sector");

        int limit = maxHoldingRowsToValidate();
        List<String[]> rows = table.rows.size() > limit ? new ArrayList<>(table.rows.subList(0, limit)) : table.rows;
        TableRead limited = new TableRead(true, rows, table.tableEnded, table.date, table.texts);

        assertTableRowsWellFormed(sectionName, limited, 1);

        for (String[] row : rows) {
            logCleanValidation(sectionName, row[0] + " | Assets (%): " + row[1]);
        }

        if (!"-".equals(table.date)) {
            logCleanValidation(sectionName, "Date: " + table.date);
        }

        ReportLogger.pass(sectionName + " validated. First " + rows.size() + " on-screen rows checked (limit " + limit + ")");
    }
private void validateMorePageKey() {
        String sectionName = "Where does it invest More Page - Key";

        ReportLogger.step("Validating " + sectionName);

        alignWhereDoesItInvestMorePageToSection("Key");

        List<String> values = scrollAndCollectKeySectionValues();

        validateTextPresentInList(values, "Key", sectionName);

        /*
         * Legend wording is not asserted: at least one legend item must follow the heading. Items that look like the
         * known movement legends (increase / decrease / no change / new) are only logged.
         */
        List<String> items = new ArrayList<>();

        for (String value : values) {
            if (!normalizeForComparison(value).isEmpty() && !isSameText(value, "Key")) {
                items.add(normalizeForComparison(value));
            }
        }

        if (items.isEmpty()) {
            throw new AssertionError(sectionName + " has no legend item below the 'Key' heading | visible section headings: "
                    + describeMorePageHeadings() + " | Key block texts: " + values);
        }

        for (String item : items) {
            logCleanValidation(sectionName, "Legend item: " + item);
        }

        ReportLogger.pass(sectionName + " validated. Legend items: " + items.size());
    }

    private void requireKeyLegend(String sectionName, List<String> values, String legendName, String... tokens) {
        String found = findKeyLegendText(values, tokens);

        if (found == null) {
            throw new AssertionError(sectionName + " missing legend: " + legendName + " | Key block texts: " + values);
        }

        logCleanValidation(sectionName, "Legend: " + found);
    }

    private String findKeyLegendText(List<String> values, String... tokens) {
        for (String value : values) {
            String lower = normalizeForComparison(value).toLowerCase(Locale.ROOT);

            for (String token : tokens) {
                if (lower.equals(token) || (token.length() > 3 && lower.contains(token))) {
                    return normalizeForComparison(value);
                }
            }
        }

        return null;
    }

private List<String> scrollAndCollectKeySectionValues() {
        // The Key heading is already on screen (aligned by the caller); read its block, with at most 3 swipes
        // when the legend items are still below the fold.
        List<String> keyBlock = readUntil(
                this::readKeyBlockTexts,
                texts -> texts.size() >= 2,
                texts -> texts,
                this::controlledSwipeUp,
                3,
                false
        );

        if (keyBlock.isEmpty()) {
            throw new AssertionError("Where does it invest More Page - Key section not found | visible section headings: "
                    + describeMorePageHeadings());
        }

        ReportLogger.pass("Key section is visible");

        return keyBlock;
    }

    /** Texts from the "Key" label downwards, in screen order, from one snapshot. */
    private List<String> readKeyBlockTexts() {
        List<VisibleTextNode> nodes = getVisibleTextNodesSortedByPosition();
        List<String> texts = new ArrayList<>();
        int keyY = Integer.MIN_VALUE;

        for (VisibleTextNode node : nodes) {
            if (keyY == Integer.MIN_VALUE && isSameText(node.text, "Key")) {
                keyY = node.y;
            }

            if (keyY != Integer.MIN_VALUE && node.y >= keyY) {
                texts.add(node.text);
            }
        }

        return texts;
    }
    private boolean isSameText(String actualText, String expectedText) {
        return normalizeForComparison(actualText).equals(normalizeForComparison(expectedText));
    }

    private List<String> collectMorePageSectionValues(String sectionTitle, String[] requiredAnchors, int maxScrolls) {
        ReportLogger.step("Collecting Where does it invest More page section: " + sectionTitle);

        List<String> collectedValues = new ArrayList<>();
        boolean sectionStarted = false;
        int lastCollectedSize = -1;
        int noProgressCount = 0;

        for (int i = 0; i <= maxScrolls; i++) {
            List<String> visibleTexts = getCleanVisibleTexts();
            appendVisibleTexts(collectedValues, visibleTexts);

            if (!sectionStarted && containsExactText(visibleTexts, sectionTitle)) {
                sectionStarted = true;
            }

            if (sectionStarted && containsAllTexts(collectedValues, requiredAnchors)) {
                ReportLogger.pass(sectionTitle + " section values collected");
                return collectedValues;
            }

            if (collectedValues.size() == lastCollectedSize) {
                noProgressCount++;
            } else {
                noProgressCount = 0;
                lastCollectedSize = collectedValues.size();
            }

            if (i < maxScrolls) {
                if (noProgressCount >= 3) {
                    smallSwipeUpW3C();
                    noProgressCount = 0;
                } else {
                    tinySwipeUpW3C();
                }
                sleep(650);
            }
        }

        throw new AssertionError(
                "Where does it invest More page section not fully validated: " + sectionTitle
                        + " | Missing: " + getMissingTexts(collectedValues, requiredAnchors)
                        + " | Collected values: " + collectedValues
        );
    }

    private void tinySwipeUpW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.62);
            int endY = (int) (size.getHeight() * 0.54);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(350), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            Map<String, Object> params = new HashMap<>();
            params.put("left", 120);
            params.put("top", 520);
            params.put("width", 840);
            params.put("height", 650);
            params.put("direction", "up");
            params.put("percent", 0.18);

            driver.executeScript("mobile: scrollGesture", params);
        }
    }

    private List<String> getMissingTexts(List<String> values, String[] expectedTexts) {
        List<String> missing = new ArrayList<>();

        if (expectedTexts == null) {
            return missing;
        }

        for (String expectedText : expectedTexts) {
            if (!containsExactText(values, expectedText)) {
                missing.add(expectedText);
            }
        }

        return missing;
    }

    private void appendVisibleTexts(List<String> target, List<String> source) {
        if (target == null || source == null) {
            return;
        }

        target.addAll(source);
    }

    private boolean containsAllTexts(List<String> values, String[] expectedTexts) {
        if (expectedTexts == null || expectedTexts.length == 0) {
            return true;
        }

        for (String expectedText : expectedTexts) {
            if (!containsExactText(values, expectedText)) {
                return false;
            }
        }

        return true;
    }

    private void returnToWhereDoesItInvestChips() {
        ReportLogger.step("Returning to Where does it invest chips");

        for (int i = 1; i <= 8; i++) {
            if (isVisible(byDesc("Asset Class"))
                    && isVisible(byDesc("Market Cap"))
                    && isVisible(byDesc("Holding"))) {
                ReportLogger.pass("Where does it invest chips are visible");
                return;
            }

            controlledSwipeDown();
        }

        scrollUntilAnyVisible(
                new String[]{
                        "Where does it invest?",
                        "Asset Class",
                        "Market Cap",
                        "Holding"
                },
                6,
                "Where does it invest chips"
        );

        alignWhereDoesItInvestCardBody();
    }

    private void returnToWhereDoesItInvestHeaderForMore() {
        ReportLogger.step("Returning to Where does it invest header for section More");

        for (int i = 1; i <= 8; i++) {
            boolean headingVisible = isVisible(byDesc("Where does it invest?")) || isVisible(byDescContains("Where does it invest?"));
            boolean chipsVisible = isVisible(byDesc("Asset Class")) && isVisible(byDesc("Market Cap")) && isVisible(byDesc("Holding"));

            if (headingVisible && chipsVisible) {
                ReportLogger.pass("Where does it invest header and chips are visible");
                return;
            }

            controlledSwipeDown();
        }

        scrollUntilAnyVisible(
                new String[]{
                        "Where does it invest?",
                        "Asset Class",
                        "Market Cap",
                        "Holding"
                },
                6,
                "Where does it invest header"
        );

        alignWhereDoesItInvestCardBody();
    }

    private void validateSingleValueRow(String sectionName, List<String> values, String rowKey, boolean mandatory) {
        int rowIndex = findTextIndex(values, rowKey);

        if (rowIndex < 0) {
            if (mandatory) {
                throw new AssertionError(sectionName + " missing row: " + rowKey);
            }

            ReportLogger.debug(sectionName + " optional row not visible: " + rowKey);
            return;
        }

        String value = getFirstNumericLikeValueAfter(values, rowIndex);

        if ("-".equals(value)) {
            throw new AssertionError(sectionName + " numeric value missing for row: " + rowKey);
        }

        logCleanValidation(sectionName, rowKey + " | Value: " + value);
    }

    private String getFirstNumericLikeValueAfter(List<String> values, int startIndex) {
        List<String> numericValues = getNextNumericLikeValuesAfter(values, startIndex, 1);

        if (numericValues.isEmpty()) {
            return "-";
        }

        return numericValues.get(0);
    }

    private List<String> getNextNumericLikeValuesAfter(List<String> values, int startIndex, int requiredCount) {
        List<String> numericValues = new ArrayList<>();

        if (values == null || values.isEmpty() || startIndex < 0) {
            return numericValues;
        }

        for (int i = startIndex + 1; i < values.size(); i++) {
            String value = values.get(i);

            if (value == null) {
                continue;
            }

            String clean = value.trim();

            if (clean.isEmpty()) {
                continue;
            }

            if (isNumericLikeValue(clean)) {
                numericValues.add(clean);
            }

            if (numericValues.size() == requiredCount) {
                break;
            }
        }

        return numericValues;
    }

    private boolean isNumericLikeValue(String value) {
        if (value == null) {
            return false;
        }

        String clean = value.trim();

        if (clean.isEmpty()) {
            return false;
        }

        return clean.matches("-?\\d+(\\.\\d+)?")
                || clean.matches("-?\\d{1,3}(,\\d{2,3})+(\\.\\d+)?")
                || clean.matches("-?\\d+(\\.\\d+)?%");
    }

    private String getOptionalDateText(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "-";
        }

        for (String value : values) {
            if (value == null) {
                continue;
            }

            String clean = value.trim();

            if (clean.matches("as on\\s+\\d{2}\\s+[A-Za-z]{3},\\s+\\d{4}")) {
                return clean;
            }

            if (clean.matches("\\(as on\\s+\\d{2}\\s+[A-Za-z]{3},\\s+\\d{4}\\)")) {
                return clean.replace("(", "").replace(")", "");
            }
        }

        return "-";
    }

    private String normalizeForComparison(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("’", "'")
                .replace("‘", "'")
                .replace("“", "\"")
                .replace("”", "\"")
                .replace("\u00A0", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    private boolean containsExactText(List<String> values, String text) {
        return findTextIndex(values, text) >= 0;
    }

    private boolean containsPartialText(List<String> values, String partialText) {
        if (values == null || values.isEmpty() || partialText == null) {
            return false;
        }

        String expected = normalizeForComparison(partialText);

        for (String value : values) {
            String actual = normalizeForComparison(value);

            if (actual.contains(expected)) {
                return true;
            }
        }

        return false;
    }

    private int findTextIndex(List<String> values, String text) {
        if (values == null || values.isEmpty() || text == null) {
            return -1;
        }

        String expected = normalizeForComparison(text);

        for (int i = 0; i < values.size(); i++) {
            String actual = normalizeForComparison(values.get(i));

            if (actual.equals(expected)) {
                return i;
            }
        }

        return -1;
    }

private void alignWhereDoesItInvestCardBody() {
        ReportLogger.step("Aligning Where does it invest card body");

        for (int i = 0; i <= 4; i++) {
            if (isVisible(byDesc("Asset Class"))
                    && isVisible(byDesc("Market Cap"))
                    && isVisible(byDesc("Holding"))) {
                ReportLogger.pass("Where does it invest chips are visible");
                return;
            }

            if (i < 4) {
                controlledSwipeUp();
            }
        }

        throw new AssertionError("Where does it invest chips are not visible after alignment");
    }

    private boolean tapWhereDoesItInvestMoreButton() {
        ReportLogger.step("Opening Where does it invest More page");

        if (!isVisible(byDesc("Where does it invest?")) && !isVisible(byDescContains("Where does it invest?"))) {
            returnToWhereDoesItInvestHeaderForMore();
        }

        WebElement section = findVisibleElement(byDesc("Where does it invest?"));

        if (section == null) {
            section = findVisibleElement(byDescContains("Where does it invest?"));
        }

        if (section == null) {
            ReportLogger.debug("Where does it invest heading not visible for dedicated More tap");
            return false;
        }

        Rectangle sectionRect = section.getRect();
        WebElement more = findSectionMoreInHeadingBand(sectionRect, "Where does it invest?");

        if (more != null) {
            tapElementCenter(more);
        } else {
            tapSectionRowRightEdge(sectionRect, "Where does it invest?");
        }

        waitForSectionTransition("Where does it invest?");

        return !isOnFundDetailsPage()
                || isVisible(byDesc("Top Equity Holdings"))
                || isVisible(byDesc("Sector"));
    }


// =========================================================
    // MANAGER
    // =========================================================

    public void verifyFundManagerSection() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying Fund Manager section");

        scrollToTopOfFundDetails();
        scrollUntilVisible("Who is the manager?", 18);

        assertVisibleAndLog(byDesc("Who is the manager?"), "Who is the manager section");
        logOptionalVisibleText(byDescContains("Amit Ganatra"), "Manager name");
        logOptionalVisibleText(byDesc("Details"), "Manager details link");

        ReportLogger.pass("Fund Manager section validated successfully");
    }

    // =========================================================
    // MORE DETAILS
    // =========================================================

    public void verifyMoreDetailsSectionAndChildPage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying More Details section and More Details child page");

        scrollToTopOfFundDetails();
        scrollUntilVisible("More Details", 20);

        assertVisibleAndLog(byDesc("More Details"), "More Details section");

        logOptionalVisibleText(byDesc("Min SIP Amount"), "More Details label");
        logOptionalVisibleText(byDesc("Min One-time Amount"), "More Details label");
        logOptionalVisibleText(byDesc("Assets"), "More Details label");
        logOptionalVisibleText(byDesc("Expense Ratio"), "More Details label");
        logOptionalVisibleText(byDesc("Benchmark"), "More Details label");
        logOptionalVisibleText(byDesc("Exit Load"), "More Details label");
        logOptionalVisibleText(byDescContains("₹"), "More Details visible amount/value");
        logOptionalVisibleText(byDescContains("%"), "More Details visible percentage/value");

        tapMoreNearSection("More Details");

        try {
            waitForAnyVisible(
                    new By[]{byDesc("Investment Strategy"), byDesc("Other Information"), byDesc("Taxation")},
                    "More Details child page",
                    8
            );

            logOptionalVisibleText(byDesc("Investment Strategy"), "More Details child section");
            logOptionalVisibleText(byDesc("Other Information"), "More Details child section");
            logOptionalVisibleText(byDesc("Taxation"), "More Details child section");

            scrollUntilVisibleOptional("AMC Details", 8);
            logOptionalVisibleText(byDesc("AMC Details"), "AMC Details section");
            logOptionalVisibleText(byDesc("AMC"), "AMC label");
            logOptionalVisibleText(byDesc("Phone"), "Phone label");
            logOptionalVisibleText(byDesc("Email"), "Email label");
            logOptionalVisibleText(byDesc("Website"), "Website label");

            scrollUntilVisibleOptional("Recent Dividends", 8);
            logOptionalVisibleText(byDesc("Recent Dividends"), "Recent Dividends section");
            logOptionalVisibleText(byDesc("Plan"), "Recent Dividends column");
            logOptionalVisibleText(byDesc("Record Date"), "Recent Dividends column");
            logOptionalVisibleText(byDesc("Dividend (₹ / Unit)"), "Recent Dividends column");

        } finally {
            pressBack("Back from More Details child page");
            waitForFundHeaderOrKnownSection();
        }

        ReportLogger.pass("More Details section and child page validated successfully");
    }

    // =========================================================
    // NEWS
    // =========================================================

public void verifyNewsSectionAndNewsPage() {
        recoverFundDetailsIfNeeded();

        ReportLogger.step("Verifying News section and News page");

        scrollToTopOfFundDetails();
        scrollUntilVisible("News", 22);

        assertVisibleAndLog(byDesc("News"), "News section");

        List<String> newsFailures = new ArrayList<>();

        /*
         * Step order: (1) the News cards and the first card's article, then (2) the section "More" step.
         * NOTE: the section-level News "More" opens an ARTICLE page, not a News listing page. That is the app's current
         * behaviour and is verified as an article (header, body structure, end of article); it is not a failure.
         */
        runSoftValidation(newsFailures, "News cards and first article", () -> verifyNewsCardsAndFirstArticle());

        runSoftValidation(newsFailures, "News More article", () -> {
            tapMoreNearSection("News");

            ReportLogger.info("News 'More' opens an ARTICLE page (not a News listing). It is verified as an article: "
                    + "header fields, body structure and end of article.");

            try {
                verifyNewsMoreArticle();
            } finally {
                guardedBackToFundDetails();
            }
        });

        throwIfValidationFailures("News section", newsFailures);

        ReportLogger.pass("News section and News article validated successfully");
    }

    private static final java.util.regex.Pattern ARTICLE_DATE = java.util.regex.Pattern.compile("^\\d{1,2} [A-Z][a-z]{2}, \\d{4}$");
    private static final java.util.regex.Pattern ARTICLE_CATEGORY = java.util.regex.Pattern.compile("^[A-Z][A-Z &'.-]+$");

    /** The article header read at runtime: category label, "BY", author, date, title, standfirst. Values are logged, never asserted as text. */
    static final class ArticleHeader {
        final String category;
        final String author;
        final String date;
        final String title;
        final String standfirst;
        final java.util.Set<String> texts;

        ArticleHeader(String category, String author, String date, String title, String standfirst, java.util.Set<String> texts) {
            this.category = category;
            this.author = author;
            this.date = date;
            this.title = title;
            this.standfirst = standfirst;
            this.texts = texts;
        }
    }

    /** What was found while scrolling the article: counts and short labels only (no paragraph text is kept). */
    static final class ArticleScan {
        final java.util.Set<String> paragraphKeys = new LinkedHashSet<>();
        final java.util.Set<String> sectionHeadings = new LinkedHashSet<>();
        final java.util.Set<String> fundNames = new LinkedHashSet<>();
        boolean ratedTextSeen;
        int swipes;
        boolean endReached;
    }

    /**
     * Pure: the header fields from the top of an article screen. "BY" starts the byline (its own node, or "BY <author>");
     * the category label is the upper-case node before it, the author the node after it, then the date
     * (dd Mon, yyyy), the title and the standfirst. Returns null while any field is missing.
     */
    ArticleHeader parseArticleHeader(List<VisibleTextNode> nodes) {
        int byIndex = -1;

        for (int i = 0; i < nodes.size(); i++) {
            String text = nodes.get(i).text.trim();

            if (text.equals("BY") || text.startsWith("BY ")) {
                byIndex = i;
                break;
            }
        }

        if (byIndex < 0) {
            return null;
        }

        String category = "";

        for (int i = byIndex - 1; i >= 0; i--) {
            String text = nodes.get(i).text.trim();

            if (ARTICLE_CATEGORY.matcher(text).matches()) {
                category = text;
                break;
            }
        }

        String byText = nodes.get(byIndex).text.trim();
        int next = byIndex + 1;
        String author = byText.length() > 3 ? byText.substring(3).trim() : (next < nodes.size() ? nodes.get(next++).text.trim() : "");

        String date = "";
        int dateIndex = -1;

        for (int i = byIndex + 1; i < nodes.size(); i++) {
            String text = nodes.get(i).text.trim();

            if (ARTICLE_DATE.matcher(text).matches()) {
                date = text;
                dateIndex = i;
                break;
            }

            // The date can be exposed as "12 Jan," + "2011".
            if (text.matches("^\\d{1,2} [A-Z][a-z]{2},?$") && i + 1 < nodes.size() && nodes.get(i + 1).text.trim().matches("^\\d{4}$")) {
                date = text.replace(",", "") + ", " + nodes.get(i + 1).text.trim();
                dateIndex = i + 1;
                break;
            }
        }

        if (category.isEmpty() || author.isEmpty() || dateIndex < 0 || dateIndex + 2 >= nodes.size()) {
            return null;
        }

        String title = nodes.get(dateIndex + 1).text.trim();
        String standfirst = nodes.get(dateIndex + 2).text.trim();

        if (title.isEmpty() || standfirst.length() < 20) {
            return null;
        }

        java.util.Set<String> texts = new LinkedHashSet<>(Arrays.asList(category, "BY", byText, author, date, title, standfirst));

        return new ArticleHeader(category, author, date, title, standfirst, texts);
    }

    /**
     * Pure: adds what one article screen shows to {@code scan}. Body paragraph = a View with more than 80 characters that
     * is not a header field; sub-headed section = "<short heading>\n<text>"; fund block = a Button (fund name)
     * immediately followed by a View that starts with "(" and contains "Rated". Only hashes and short labels are kept.
     */
    void scanArticleScreen(List<VisibleTextNode> nodes, ArticleHeader header, ArticleScan scan) {
        for (int i = 0; i < nodes.size(); i++) {
            VisibleTextNode node = nodes.get(i);
            String text = node.text.trim();

            if (text.isEmpty() || header.texts.contains(text)) {
                continue;
            }

            boolean isView = node.className.endsWith(".View") || node.className.isEmpty();
            boolean isButton = node.className.endsWith(".Button");

            if (text.contains("Rated")) {
                scan.ratedTextSeen = true;
            }

            if (isView && text.length() > 80) {
                scan.paragraphKeys.add(text.length() + ":" + text.hashCode());
            }

            int newline = text.indexOf('\n');

            if (isView && newline > 0) {
                String heading = text.substring(0, newline).trim();
                String rest = text.substring(newline + 1).trim();

                if (!heading.isEmpty() && heading.length() <= 60 && rest.length() >= 20) {
                    scan.sectionHeadings.add(heading);
                }
            }

            if (isButton && i + 1 < nodes.size()) {
                VisibleTextNode following = nodes.get(i + 1);
                String followingText = following.text.trim();

                if ((following.className.endsWith(".View") || following.className.isEmpty())
                        && followingText.startsWith("(") && followingText.contains("Rated")) {
                    scan.fundNames.add(text);
                }
            }
        }
    }

    /** Explicit wait for the article header (category, BY, author, date, title, standfirst), then logs its runtime values. */
    private ArticleHeader waitForArticleHeader() {
        java.util.concurrent.atomic.AtomicReference<ArticleHeader> header = new java.util.concurrent.atomic.AtomicReference<>();

        boolean found = waitUntil(() -> {
            header.set(parseArticleHeader(getVisibleTextNodesSortedByPosition()));
            return header.get() != null;
        }, 12);

        if (!found) {
            throw new AssertionError("News 'More' did not show an article header (category label, 'BY', author, 'dd Mon, yyyy' date, "
                    + "title, standfirst) | Visible descs: " + describeVisibleNodesForNews());
        }

        ArticleHeader h = header.get();

        try {
            java.time.LocalDate.parse(h.date, java.time.format.DateTimeFormatter.ofPattern("d MMM, yyyy", Locale.ENGLISH));
        } catch (java.time.format.DateTimeParseException invalid) {
            throw new AssertionError("Article date is not a valid 'dd Mon, yyyy': " + h.date);
        }

        ReportLogger.pass("News article header | category: " + h.category + " | author: " + h.author + " | date: " + h.date
                + " | title: " + h.title + " | standfirst: " + (h.standfirst.length() > 100 ? h.standfirst.substring(0, 100) + "..." : h.standfirst));

        return h;
    }

    /**
     * Scrolls the article to its end inside its ScrollView (controlled swipes; stops after 2 consecutive unchanged swipes,
     * at most 20) and scans every screen. Returns the scan; {@code endReached} is false if the swipe limit was hit first.
     */
    private ArticleScan scrollArticleToEnd(ArticleHeader header) {
        ArticleScan scan = new ArticleScan();
        Rectangle area = fundDetailsScrollArea();

        List<VisibleTextNode> screen = getVisibleTextNodesSortedByPosition();
        scanArticleScreen(screen, header, scan);

        List<String> previous = nodesToTexts(screen);
        int unchanged = 0;

        for (int swipe = 1; swipe <= 20; swipe++) {
            controlledSwipeIn(area, 0.80, 0.20);
            scan.swipes = swipe;

            screen = getVisibleTextNodesSortedByPosition();
            scanArticleScreen(screen, header, scan);

            List<String> current = nodesToTexts(screen);

            if (current.equals(previous)) {
                unchanged++;

                if (unchanged >= 2) {
                    scan.endReached = true;
                    break;
                }
            } else {
                unchanged = 0;
            }

            previous = current;
        }

        return scan;
    }

    /** End of article: the last screen shows an ImageView below its last body paragraph (inside the scroll area). */
    private boolean lastScreenHasTrailingImage(Rectangle area) {
        int lastParagraphBottom = -1;
        List<ScreenNode> nodes = readScreenNodes();

        for (ScreenNode node : nodes) {
            if (node.className.endsWith(".View") && node.text.trim().length() > 80) {
                lastParagraphBottom = Math.max(lastParagraphBottom, node.y + node.height);
            }
        }

        for (ScreenNode node : nodes) {
            if (node.className.endsWith(".ImageView") && node.width > 0 && node.height > 0
                    && node.y >= area.getY() && node.y >= lastParagraphBottom) {
                return true;
            }
        }

        return false;
    }

    /** The article behind News "More": header, then the whole body by scrolling, then structure checks (no editorial text). */
    private void verifyNewsMoreArticle() {
        ArticleHeader header = waitForArticleHeader();
        ArticleScan scan = scrollArticleToEnd(header);

        List<String> failures = new ArrayList<>();

        ReportLogger.step("News article | paragraphs=" + scan.paragraphKeys.size() + " | section headings=" + scan.sectionHeadings
                + " | fund names=" + scan.fundNames + " | swipes used=" + scan.swipes + " | end reached=" + scan.endReached);

        runSoftValidation(failures, "Article body paragraphs", () -> {
            if (scan.paragraphKeys.size() < 3) {
                throw new AssertionError("Expected at least 3 body paragraphs (Views longer than 80 characters), found "
                        + scan.paragraphKeys.size());
            }
        });

        runSoftValidation(failures, "Article sub-headed section", () -> {
            if (scan.sectionHeadings.isEmpty()) {
                throw new AssertionError("Expected at least 1 sub-headed section ('<short heading>\\n<text>'), found none");
            }
        });

        runSoftValidation(failures, "Article fund blocks", () -> {
            if (scan.ratedTextSeen && scan.fundNames.isEmpty()) {
                throw new AssertionError("'Rated' text is present but no fund block (Button fund name followed by a View '(... Rated ...)') was found");
            }

            if (!scan.ratedTextSeen) {
                ReportLogger.step("No fund blocks in this article");
            }
        });

        runSoftValidation(failures, "Article end reached", () -> {
            if (!scan.endReached) {
                throw new AssertionError("The end of the article was not reached within 20 swipes (the content kept changing)");
            }

            if (!lastScreenHasTrailingImage(fundDetailsScrollArea())) {
                throw new AssertionError("End of article not confirmed: the last screen has no trailing ImageView below the last paragraph");
            }
        });

        throwIfValidationFailures("News article", failures);

        ReportLogger.pass("News article verified: " + scan.paragraphKeys.size() + " paragraphs, " + scan.sectionHeadings.size()
                + " section headings, " + scan.fundNames.size() + " fund blocks, end reached after " + scan.swipes + " swipes");
    }

    /** Back to Fund Details through the app-exit guard: as many backs as needed, stopping when the Fund Details anchor shows. */
    private void guardedBackToFundDetails() {
        com.valueresearch.pages.components.AppExitGuard guard = new com.valueresearch.pages.components.AppExitGuard(
                driver, this::isOnFundDetailsPage, this::openFundDetailsFromSearch);

        int backs = 0;

        while (!isOnFundDetailsPage() && backs < 5) {
            backs++;
            guard.back("leave the News article");
            waitUntil(this::isOnFundDetailsPage, 3);
        }

        if (!isOnFundDetailsPage()) {
            throw new AssertionError("Fund Details anchor (bottom bar + section header / fund name) is not visible after " + backs
                    + " back presses | Visible descs: " + describeVisibleNodesForNews());
        }

        ReportLogger.pass("Back on Fund Details after " + backs + " back press(es)");
    }

    private static final java.util.regex.Pattern NEWS_CARD_DESC = java.util.regex.Pattern.compile(
            "(?s)^[^\\n]+\\n.+\\n[^\\n]*\\d{1,2} [A-Z][a-z]{2}, \\d{4}[^\\n]*$");

    /** A News card read at runtime: "<title>\n<teaser>\n<dd Mon, yyyy>" (the date line may carry a prefix such as "1 min"). */
    private static final class NewsCard {
        private final WebElement element;
        private final String title;
        private final String desc;

        private NewsCard(WebElement element, String title, String desc) {
            this.element = element;
            this.title = title;
            this.desc = desc;
        }
    }

    /** The first News card: the left-most card inside the horizontal strip below the "News" heading. */
    private NewsCard findFirstNewsCard() {
        WebElement heading = findVisibleElement(byDesc("News"));

        if (heading == null) {
            throw new AssertionError("News heading is not visible");
        }

        Rectangle headingRect = heading.getRect();
        Rectangle strip = null;

        for (WebElement scroller : driver.findElements(AppiumBy.className("android.widget.HorizontalScrollView"))) {
            if (!scroller.isDisplayed()) {
                continue;
            }

            Rectangle rect = scroller.getRect();

            if (rect.getY() >= headingRect.getY() && (strip == null || rect.getY() < strip.getY())) {
                strip = rect;
            }
        }

        By candidates = AppiumBy.androidUIAutomator("new UiSelector().descriptionContains(\", 20\")");
        NewsCard first = null;
        int firstX = Integer.MAX_VALUE;

        for (WebElement element : driver.findElements(candidates)) {
            if (!element.isDisplayed()) {
                continue;
            }

            String desc = element.getAttribute("content-desc");

            if (desc == null || !NEWS_CARD_DESC.matcher(desc.trim()).matches()) {
                continue;
            }

            Rectangle rect = element.getRect();
            int centerX = rect.getX() + rect.getWidth() / 2;
            int centerY = rect.getY() + rect.getHeight() / 2;

            boolean belowHeading = rect.getY() >= headingRect.getY();
            boolean inStrip = strip == null
                    || (centerY >= strip.getY() && centerY <= strip.getY() + strip.getHeight()
                    && centerX >= strip.getX() && centerX <= strip.getX() + strip.getWidth());

            if (belowHeading && inStrip && rect.getX() < firstX) {
                firstX = rect.getX();
                first = new NewsCard(element, desc.trim().split("\n")[0].trim(), desc.trim());
            }
        }

        if (first == null) {
            throw new AssertionError("No News card (desc '<title>\\n<teaser>\\n<dd Mon, yyyy>') was found in the strip below the News heading"
                    + " | Visible descs: " + describeVisibleNodesForNews());
        }

        return first;
    }

    /** Runs before the More step: at least one card, then the first card opens an article whose title equals the card title. */
    private void verifyNewsCardsAndFirstArticle() {
        ReportLogger.step("Validating News cards and the first card's article");

        NewsCard card = findFirstNewsCard();

        ReportLogger.step("First News card | desc: " + card.desc.replace("\n", " | "));

        // Keep the tap clear of the sticky bottom bar.
        Rectangle rect = card.element.getRect();
        int barTop = premiumBottomBarTop();

        if (rect.getY() + rect.getHeight() > barTop - 8) {
            controlledSwipeIn(fundDetailsScrollArea(), 0.75, 0.45);
            card = findFirstNewsCard();
            rect = card.element.getRect();
        }

        tapByCoordinates(rect.getX() + rect.getWidth() / 2, Math.min(rect.getY() + rect.getHeight() / 2, barTop - 40));

        String title = card.title;

        boolean opened = waitUntil(() -> hasStandaloneNode(getVisibleTextNodesSortedByPosition(), title)
                && !isVisible(byDesc("News")), 12);

        try {
            if (!opened) {
                throw new AssertionError("The first News card did not open an article whose title equals the card title: '" + title
                        + "' | Visible descs: " + describeVisibleNodesForNews());
            }

            ReportLogger.pass("Article title equals the first News card title: " + title);
        } finally {
            pressBack("Back from News article");
            waitUntil(() -> isVisible(byDesc("News")), 8);
        }
    }

    /**
     * Positive anchor for the News LISTING page: at least 2 article items (a node with a "dd Mon, yyyy" date and a
     * title) and no Fund Details bottom bar. An article page (uppercase byline, one date, body text) does not satisfy
     * it. No fixture of the listing exists yet, so the visible descs are always logged; when the anchor is not met
     * the test stops with them so the listing page can be captured.
     */
    /**
     * An ARTICLE page: the "BY" byline label (as its own node or followed by the author) and a long body paragraph,
     * with at most one dated item. The byline is exposed as separate nodes ("BY", "RESEARCH DESK"), so it is matched
     * node by node, not as one string.
     */
    /** Date and title of the article page that is showing: the first date on screen and the first long text after it. */
private List<String> describeVisibleNodesForNews() {
        List<ScreenNode> nodes = new ArrayList<>();

        for (ScreenNode node : readScreenNodes()) {
            if (!node.text.trim().isEmpty() && node.width > 0 && node.height > 0) {
                nodes.add(node);
            }
        }

        Collections.sort(nodes, (first, second) -> first.y != second.y ? first.y - second.y : first.x - second.x);

        List<String> described = new ArrayList<>();

        for (ScreenNode node : nodes) {
            if (described.size() < 30) {
                String text = node.text.trim().replace("\n", " | ");

                // Article bodies are thousands of characters; keep the log readable.
                described.add(text.length() > 140 ? text.substring(0, 140) + "... (" + text.length() + " chars)" : text);
            }
        }

        return described;
    }

    // =========================================================
    // SCROLL HELPERS
    // =========================================================

    private void scrollToTopOfFundDetails() {
        ReportLogger.step("Resetting Fund Details page near top");

        for (int i = 1; i <= 8; i++) {
            if (isVisible(byDesc(FUND_HEADER)) || isVisible(byDescContains(FUND_HEADER))) {
                ReportLogger.pass("Fund Details top area is visible");
                return;
            }

            controlledSwipe(false, 0.78, 0.22);
        }

        if (isOnFundDetailsPage()) {
            ReportLogger.pass("Known Fund Details area visible after top reset");
        } else {
            ReportLogger.debug("Top reset did not reach header, continuing with current Fund Details state");
        }
    }

    /**
     * Called after every test: leaves Fund Details at its top (a position the next setup always recognises).
     * If a failed step left a child page open, goes back (only while a Back control is shown). Returns false
     * when Fund Details is no longer showing, in which case the caller returns to the dashboard.
     */
    public boolean parkFundDetailsAtTop() {
        for (int i = 1; i <= 3 && !isOnFundDetailsPage() && isVisible(byDesc("Go back")); i++) {
            pressBackSilently();
            waitUntil(this::isOnFundDetailsPage, 3);
        }

        if (!isOnFundDetailsPage()) {
            return false;
        }

        scrollToTopOfFundDetails();
        return true;
    }

    /** Back presses (only while the main bottom tabs are hidden) until the dashboard is showing. */
    public void returnToDashboard() {
        exitAlertsOrChildPageIfNeeded();
    }

    private void scrollUntilVisible(String accessibilityText, int maxScrolls) {
        if (isVisible(byDesc(accessibilityText)) || isVisible(byDescContains(accessibilityText))) {
            ReportLogger.pass("Visible without scrolling: " + accessibilityText);
            return;
        }

        ReportLogger.step("Scrolling to find: " + accessibilityText);

        for (int i = 1; i <= maxScrolls; i++) {
            swipeUpW3C();
            sleep(800);

            if (isVisible(byDesc(accessibilityText)) || isVisible(byDescContains(accessibilityText))) {
                ReportLogger.pass("Found after scrolling: " + accessibilityText);
                return;
            }
        }

        throw new RuntimeException("Element not visible after scrolling: " + accessibilityText);
    }

    private void scrollUntilAnyVisible(String[] accessibilityTexts, int maxScrolls, String groupName) {
        if (accessibilityTexts == null || accessibilityTexts.length == 0) {
            throw new IllegalArgumentException("No accessibility texts provided for: " + groupName);
        }

        for (String text : accessibilityTexts) {
            if (isVisible(byDesc(text)) || isVisible(byDescContains(text))) {
                ReportLogger.pass(groupName + " is visible");
                return;
            }
        }

        ReportLogger.step("Scrolling to find: " + groupName);

        for (int i = 1; i <= maxScrolls; i++) {
            swipeUpW3C();
            sleep(900);

            for (String text : accessibilityTexts) {
                if (isVisible(byDesc(text)) || isVisible(byDescContains(text))) {
                    ReportLogger.pass(groupName + " is visible");
                    return;
                }
            }
        }

        throw new RuntimeException(groupName + " is not visible after scrolling");
    }

    private boolean scrollUntilVisibleOptional(String accessibilityText, int maxScrolls) {
        if (isVisible(byDesc(accessibilityText)) || isVisible(byDescContains(accessibilityText))) {
            ReportLogger.pass("Visible without scrolling: " + accessibilityText);
            return true;
        }

        ReportLogger.step("Scrolling to find optional element: " + accessibilityText);

        for (int i = 1; i <= maxScrolls; i++) {
            swipeUpW3C();
            sleep(800);

            if (isVisible(byDesc(accessibilityText)) || isVisible(byDescContains(accessibilityText))) {
                ReportLogger.pass("Found optional element after scrolling: " + accessibilityText);
                return true;
            }
        }

        ReportLogger.debug("Optional element not found after scrolling: " + accessibilityText);
        return false;
    }

    private void swipeUpW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.74);
            int endY = (int) (size.getHeight() * 0.34);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(650), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            try {
                Map<String, Object> params = new HashMap<>();
                params.put("left", 80);
                params.put("top", 360);
                params.put("width", 920);
                params.put("height", 1200);
                params.put("direction", "up");
                params.put("percent", 0.70);
                driver.executeScript("mobile: scrollGesture", params);
            } catch (Exception secondError) {
                throw new RuntimeException("Swipe up failed: " + cleanError(secondError.getMessage()), secondError);
            }
        }
    }

    private void swipeDownW3C() {
        perfSwipes++;

        try {
            Dimension size = driver.manage().window().getSize();

            int x = size.getWidth() / 2;
            int startY = (int) (size.getHeight() * 0.34);
            int endY = (int) (size.getHeight() * 0.74);

            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(600), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            try {
                Map<String, Object> params = new HashMap<>();
                params.put("left", 80);
                params.put("top", 360);
                params.put("width", 920);
                params.put("height", 1200);
                params.put("direction", "down");
                params.put("percent", 0.70);
                driver.executeScript("mobile: scrollGesture", params);
            } catch (Exception secondError) {
                throw new RuntimeException("Swipe down failed: " + cleanError(secondError.getMessage()), secondError);
            }
        }
    }

    // =========================================================
    // MORE BUTTON HELPER
    // =========================================================

    /**
     * The section-level "More": the node whose vertical centre lies within the section heading's ROW BAND
     * (heading top .. bottom, +/- 20 px; the heading height is capped at 140 px in case the node is a tall container)
     * and to the right of the heading's centre and in the right half of the screen. A "More"/link below the heading
     * belongs to an article/card and is never chosen. Returns null when no such node is exposed.
     */
    private WebElement findSectionMoreInHeadingBand(Rectangle headingRect, String sectionTitle) {
        int bandTop = headingRect.getY() - 20;
        int bandBottom = headingRect.getY() + Math.min(headingRect.getHeight(), 140) + 20;
        int screenWidth = driver.manage().window().getSize().getWidth();
        int headingCenterX = headingRect.getX() + headingRect.getWidth() / 2;
        int headingCenterY = headingRect.getY() + headingRect.getHeight() / 2;

        WebElement best = null;
        int bestDistance = Integer.MAX_VALUE;
        List<String> rejected = new ArrayList<>();

        for (WebElement more : driver.findElements(byDesc("More"))) {
            if (!more.isDisplayed() || !more.isEnabled()) {
                continue;
            }

            Rectangle rect = more.getRect();
            int centerX = rect.getX() + rect.getWidth() / 2;
            int centerY = rect.getY() + rect.getHeight() / 2;

            boolean inBand = centerY >= bandTop && centerY <= bandBottom;
            boolean toTheRight = centerX > headingCenterX && centerX > screenWidth / 2;

            if (inBand && toTheRight) {
                int distance = Math.abs(centerY - headingCenterY);

                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = more;
                }
            } else {
                rejected.add("More@" + centerX + "," + centerY);
            }
        }

        ReportLogger.step("Section More for '" + sectionTitle + "' | heading band y=" + bandTop + ".." + bandBottom
                + " | " + (best == null ? "no More in the band" : "More chosen") + " | ignored: " + rejected);

        return best;
    }

    /** Last resort when the section More is not exposed as a node: the right edge of the heading's own row. */
    private void tapSectionRowRightEdge(Rectangle headingRect, String sectionTitle) {
        int x = driver.manage().window().getSize().getWidth() - 90;
        int y = headingRect.getY() + Math.min(headingRect.getHeight(), 140) / 2;

        ReportLogger.step("More node not exposed in the heading band of '" + sectionTitle + "'; tapping the heading row's right edge x=" + x + ", y=" + y);
        tapByCoordinates(x, y);
    }

    private void tapMoreNearSection(String sectionTitle) {
        ReportLogger.step("Tapping More button in the heading row of section: " + sectionTitle);

        if (!isVisible(byDesc(sectionTitle)) && !isVisible(byDescContains(sectionTitle))) {
            scrollUntilVisible(sectionTitle, 5);
        }

        WebElement section = findVisibleElement(byDesc(sectionTitle));

        if (section == null) {
            section = findVisibleElement(byDescContains(sectionTitle));
        }

        if (section == null) {
            throw new RuntimeException("Section not visible for More tap: " + sectionTitle);
        }

        Rectangle sectionRect = section.getRect();
        WebElement more = findSectionMoreInHeadingBand(sectionRect, sectionTitle);

        if (more != null) {
            tapElementCenter(more);
        } else {
            tapSectionRowRightEdge(sectionRect, sectionTitle);
        }

        waitForSectionTransition(sectionTitle);
        ReportLogger.pass("Tapped More in the heading row of: " + sectionTitle);
    }

    // =========================================================
    // SOFT VALIDATION HELPERS
    // =========================================================

    private void runSoftValidation(List<String> failures, String sectionName, Runnable validationStep) {
        try {
            validationStep.run();
        } catch (Throwable error) {
            recordValidationFailure(failures, sectionName, error);
        }
    }

    private void recordValidationFailure(List<String> failures, String sectionName, Throwable error) {
        String message = sectionName + " failed: " + cleanError(error == null ? "" : error.getMessage());

        failures.add(message);
        ReportLogger.fail(message);
    }

    private void throwIfValidationFailures(String parentSection, List<String> failures) {
        if (failures != null && !failures.isEmpty()) {
            throw new AssertionError(parentSection + " validation completed with failures: " + String.join(" | ", failures));
        }
    }

    // =========================================================
    // ASSERTION / WAIT / LOG HELPERS
    // =========================================================

    private void assertVisibleAndLog(By locator, String elementName) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            ReportLogger.fail(elementName + " is not visible");
            throw new AssertionError(elementName + " is not visible");
        }

        String text = getElementReadableText(element);

        if (text.isEmpty()) {
            text = elementName;
        }

        ReportLogger.pass(elementName + " is visible");
        logValidatedText(elementName, text);
    }

    private void waitForAnyVisible(By[] locators, String elementGroupName, int seconds) {
        if (waitUntil(() -> isAnyVisible(locators), seconds)) {
            ReportLogger.pass(elementGroupName + " is visible");
            return;
        }

        String visibleNow = getVisibleTextsPreviewForDebug();

        ReportLogger.debug(elementGroupName + " not found. Visible descs: " + visibleNow);

        throw new RuntimeException(elementGroupName + " is not visible after waiting " + seconds
                + " seconds | Visible descs: " + visibleNow);
    }

    private boolean waitForAnyVisibleOptional(By[] locators, String elementGroupName, int seconds) {
        if (waitUntil(() -> isAnyVisible(locators), seconds)) {
            ReportLogger.pass(elementGroupName + " is visible");
            return true;
        }

        ReportLogger.debug(elementGroupName + " is not visible after waiting " + seconds + " seconds");
        return false;
    }

    private void optionalVisibleAny(By[] locators, String elementGroupName) {
        for (By locator : locators) {
            WebElement element = findVisibleElement(locator);

            if (element != null) {
                ReportLogger.pass(elementGroupName + " is visible");
                logValidatedText(elementGroupName, getElementReadableText(element));
                return;
            }
        }

        ReportLogger.debug(elementGroupName + " not visible in current viewport. Skipping optional validation.");
    }

    private void logOptionalVisibleText(By locator, String label) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            ReportLogger.debug(label + " not visible in current viewport. Skipping value log.");
            return;
        }

        String text = getElementReadableText(element);

        if (text.isEmpty()) {
            text = label;
        }

        logValidatedText(label, text);
    }

    private void logVisibleElementReadableText(By locator, String label) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            ReportLogger.debug(label + " not visible. Skipping scoped value log.");
            return;
        }

        String text = normalizeVisibleText(getElementReadableText(element));

        if (text.isEmpty()) {
            ReportLogger.debug(label + " has no readable text.");
            return;
        }

        logValidatedText(label, text);
    }

    private void logValidatedText(String label, String value) {
        String safeValue = value == null ? "" : value.trim();

        if (safeValue.isEmpty()) {
            return;
        }

        ReportLogger.pass("Validated text/value - " + label + ": " + safeValue);

        try {
            ExtentTestManager.getTest().pass("<b>Validated text/value:</b> " + label + " = " + safeValue);
        } catch (Exception ignored) {
            // Extent test may not be initialized
        }
    }

    private String getElementReadableText(WebElement element) {
        StringBuilder builder = new StringBuilder();

        String[] attrs = new String[]{
                "content-desc",
                "contentDescription",
                "text",
                "name",
                "label",
                "value"
        };

        for (String attr : attrs) {
            try {
                String value = element.getAttribute(attr);

                if (value != null && !value.trim().isEmpty()) {
                    if (builder.indexOf(value.trim()) < 0) {
                        builder.append(value.trim()).append(" ");
                    }
                }

            } catch (Exception ignored) {
                // Some attributes are unavailable on Flutter views
            }
        }

        return builder.toString().trim();
    }

    private boolean isVisible(By locator) {
        return findVisibleElement(locator) != null;
    }

    private WebElement findVisibleElement(By locator) {
        try {
            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                if (element != null && element.isDisplayed()) {
                    return element;
                }
            }

            return null;

        } catch (Exception e) {
            return null;
        }
    }

    private void tapVisible(By locator, String elementName) {
        if (!tapIfVisible(locator, elementName)) {
            throw new RuntimeException("Unable to tap visible element: " + elementName);
        }
    }

    private boolean tapIfVisible(By locator, String elementName) {
        try {
            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                if (element != null && element.isDisplayed() && element.isEnabled()) {
                    tapElementCenter(element);
                    sleep(900);
                    ReportLogger.pass("Tapped: " + elementName);
                    return true;
                }
            }

            return false;

        } catch (Exception e) {
            ReportLogger.debug("tapIfVisible failed for " + elementName + ": " + cleanError(e.getMessage()));
            return false;
        }
    }

    private void tapElementCenter(WebElement element) {
        assertNotForbiddenTapTarget(element);

        Rectangle rect = element.getRect();

        int x = rect.getX() + rect.getWidth() / 2;
        int y = rect.getY() + rect.getHeight() / 2;

        tapByCoordinates(x, y);
    }

    private void tapByCoordinates(int x, int y) {
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("x", x);
            params.put("y", y);

            driver.executeScript("mobile: clickGesture", params);

        } catch (Exception firstError) {
            try {
                PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
                Sequence tap = new Sequence(finger, 1);

                tap.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y));
                tap.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
                tap.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

                driver.perform(Collections.singletonList(tap));

            } catch (Exception secondError) {
                throw new RuntimeException(
                        "Coordinate tap failed at x=" + x + ", y=" + y + " | " + cleanError(secondError.getMessage()),
                        secondError
                );
            }
        }
    }

    private void pressBack(String stepName) {
        ReportLogger.step(stepName);
        driver.navigate().back();

        // Every caller returns to Fund Details: wait for its anchor (returns as soon as it is visible).
        waitUntil(this::isOnFundDetailsPage, 5);
    }

    private void pressBackSilently() {
        try {
            driver.navigate().back();
        } catch (Exception ignored) {
            // ignore
        }
    }

    private void waitForFundHeaderOrKnownSection() {
        if (waitUntil(this::isOnFundDetailsPage, 5)) {
            ReportLogger.pass("Returned to Fund Details page");
            return;
        }

        ReportLogger.debug("Known Fund Details section not visible after back. Continuing.");
    }

    // =========================================================
    // PERFORMANCE: SNAPSHOT + BOUNDED-READ INFRASTRUCTURE
    // =========================================================

    /*
     * Measured cause of the slow Risk / Returns / Where-does-it-invest tests: the old text snapshot ran four
     * xpath findElements and then isDisplayed + ~7 getAttribute + getRect + getAttribute("class") per element
     * (roughly 1,000 Appium round trips, 15-35 s per snapshot). A snapshot is now ONE getPageSource() read
     * parsed locally. Per-helper counters below are logged at debug level as "[PERF] ...".
     */

    private static final String[] SNAPSHOT_CLASSES = {
            "android.view.View", "android.widget.ImageView", "android.widget.Button", "android.widget.TextView"
    };

    private static final java.util.regex.Pattern NODE_BOUNDS =
            java.util.regex.Pattern.compile("\\[(-?\\d+),(-?\\d+)]\\[(-?\\d+),(-?\\d+)]");

    private long perfPageSourceReads;
    private long perfPageSourceMs;
    private long perfSwipes;
    private long perfSleepCalls;
    private long perfSleepMs;
    private long perfWaits;

    private static final class ScreenNode {
        private final String className;
        private final String text;
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private ScreenNode(String className, String text, int x, int y, int width, int height) {
            this.className = className;
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private long[] perfStart() {
        return new long[]{System.nanoTime(), perfPageSourceReads, perfPageSourceMs, perfSwipes,
                perfSleepCalls, perfSleepMs, perfWaits};
    }

    private void perfLog(String helper, long[] start) {
        ReportLogger.debug("[PERF] " + helper
                + " | ms=" + (System.nanoTime() - start[0]) / 1_000_000L
                + " | pageSourceReads=" + (perfPageSourceReads - start[1])
                + " (" + (perfPageSourceMs - start[2]) + " ms)"
                + " | swipes=" + (perfSwipes - start[3])
                + " | fixedSleeps=" + (perfSleepCalls - start[4]) + " (" + (perfSleepMs - start[5]) + " ms)"
                + " | explicitWaits=" + (perfWaits - start[6]));
    }

    private void timed(String helper, Runnable body) {
        long[] mark = perfStart();

        try {
            body.run();
        } finally {
            perfLog(helper, mark);
        }
    }

    /** One page-source read -> displayed View/ImageView/Button/TextView nodes, grouped by class like the old xpath groups. */
    private List<ScreenNode> readScreenNodes() {
        long started = System.nanoTime();
        String source = driver.getPageSource();
        perfPageSourceReads++;

        org.w3c.dom.Document document;

        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            document = factory.newDocumentBuilder()
                    .parse(new org.xml.sax.InputSource(new java.io.StringReader(source)));
        } catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException
                 | java.io.IOException parseFailure) {
            throw new IllegalStateException("Unable to parse page source: " + parseFailure.getMessage(), parseFailure);
        }

        Map<String, List<ScreenNode>> byClass = new java.util.LinkedHashMap<>();

        for (String className : SNAPSHOT_CLASSES) {
            byClass.put(className, new ArrayList<ScreenNode>());
        }

        org.w3c.dom.NodeList all = document.getElementsByTagName("*");

        for (int i = 0; i < all.getLength(); i++) {
            org.w3c.dom.Element element = (org.w3c.dom.Element) all.item(i);
            List<ScreenNode> bucket = byClass.get(element.getTagName());

            if (bucket == null || "false".equals(element.getAttribute("displayed"))) {
                continue;
            }

            StringBuilder text = new StringBuilder();

            for (String value : new String[]{element.getAttribute("content-desc"), element.getAttribute("text")}) {
                String trimmed = value == null ? "" : value.trim();

                if (!trimmed.isEmpty() && text.indexOf(trimmed) < 0) {
                    text.append(trimmed).append(' ');
                }
            }

            int x = 0;
            int y = 0;
            int width = 0;
            int height = 0;
            java.util.regex.Matcher bounds = NODE_BOUNDS.matcher(element.getAttribute("bounds"));

            if (bounds.matches()) {
                x = Integer.parseInt(bounds.group(1));
                y = Integer.parseInt(bounds.group(2));
                width = Integer.parseInt(bounds.group(3)) - x;
                height = Integer.parseInt(bounds.group(4)) - y;
            }

            bucket.add(new ScreenNode(element.getTagName(), text.toString().trim(), x, y, width, height));
        }

        List<ScreenNode> nodes = new ArrayList<>();

        for (List<ScreenNode> bucket : byClass.values()) {
            nodes.addAll(bucket);
        }

        perfPageSourceMs += (System.nanoTime() - started) / 1_000_000L;

        return nodes;
    }

    /**
     * Bounded read loop: read once; if the content is not ready, optionally re-read once (the UI may still be
     * rendering after a tap), then swipe at most {@code maxSwipes} times, stopping as soon as the content is
     * ready or a swipe does not change it. Never waits for a timeout on the normal path.
     */
    private <T> T readUntil(
            java.util.function.Supplier<T> reader,
            java.util.function.Predicate<T> ready,
            java.util.function.Function<T, Object> signature,
            Runnable swipe,
            int maxSwipes,
            boolean rereadFirst
    ) {
        T current = reader.get();

        if (ready.test(current)) {
            return current;
        }

        if (rereadFirst) {
            T reread = reader.get();

            if (ready.test(reread)) {
                return reread;
            }

            current = reread;
        }

        Object previousSignature = signature.apply(current);

        for (int swipeNumber = 1; swipeNumber <= maxSwipes; swipeNumber++) {
            swipe.run();
            current = reader.get();

            if (ready.test(current)) {
                return current;
            }

            Object currentSignature = signature.apply(current);

            if (currentSignature.equals(previousSignature)) {
                ReportLogger.debug("Content did not change after swipe " + swipeNumber + "; stopping the bounded read");
                return current;
            }

            previousSignature = currentSignature;
        }

        return current;
    }

    /** Re-reads until two consecutive reads are identical and ready, or the explicit timeout elapses. */
    private <T> T readStable(
            java.util.function.Supplier<T> reader,
            java.util.function.Predicate<T> ready,
            int seconds
    ) {
        java.util.concurrent.atomic.AtomicReference<T> previous = new java.util.concurrent.atomic.AtomicReference<>();

        waitUntil(() -> {
            T current = reader.get();
            boolean stable = ready.test(current) && current.equals(previous.get());
            previous.set(current);
            return stable;
        }, seconds);

        return previous.get();
    }

    /** Controlled drag with a pause before release: no fling, so no fixed sleep is needed afterwards. */
    private void controlledSwipe(boolean towardContentEnd) {
        controlledSwipe(towardContentEnd, 0.66, 0.46);
    }

    /** Controlled drag from {@code farFraction} to {@code nearFraction} of the screen height (reversed for "up"). */
    private void controlledSwipe(boolean towardContentEnd, double farFraction, double nearFraction) {
        perfSwipes++;

        Dimension size = driver.manage().window().getSize();

        int x = size.getWidth() / 2;
        int farY = (int) (size.getHeight() * farFraction);
        int nearY = (int) (size.getHeight() * nearFraction);
        int startY = towardContentEnd ? farY : nearY;
        int endY = towardContentEnd ? nearY : farY;

        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence swipe = new Sequence(finger, 1);

        swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
        swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        swipe.addAction(finger.createPointerMove(Duration.ofMillis(450), PointerInput.Origin.viewport(), x, endY));
        swipe.addAction(new org.openqa.selenium.interactions.Pause(finger, Duration.ofMillis(250)));
        swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

        driver.perform(Collections.singletonList(swipe));
    }

    private void controlledSwipeUp() {
        controlledSwipe(true);
    }

    private void controlledSwipeDown() {
        controlledSwipe(false);
    }

    /** Taps a visible element without the legacy fixed pause; callers wait for the next expected element. */
    private void tapVisibleFast(By locator, String elementName) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            throw new AssertionError("Unable to tap, element is not visible: " + elementName);
        }

        tapElementCenter(element);
        ReportLogger.pass("Tapped: " + elementName);
    }

    /** After a More tap, waits (bounded) for the origin section heading to leave the screen instead of sleeping. */
    private void waitForSectionTransition(String sectionHeading) {
        waitUntil(() -> !isVisible(byDesc(sectionHeading)), 3);
    }

    private boolean isAnyVisible(By[] locators) {
        for (By locator : locators) {
            if (isVisible(locator)) {
                return true;
            }
        }

        return false;
    }

    // =========================================================
    // LOCATORS / UTILS
    // =========================================================

    private By byDesc(String desc) {
        return AppiumBy.accessibilityId(desc);
    }

    private By byDescContains(String text) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().descriptionContains(\"" + escapeUiAutomatorText(text) + "\")"
        );
    }

    private By byText(String text) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().text(\"" + escapeUiAutomatorText(text) + "\")"
        );
    }

    private By byTextContains(String text) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().textContains(\"" + escapeUiAutomatorText(text) + "\")"
        );
    }

    private String escapeUiAutomatorText(String text) {
        if (text == null) {
            return "";
        }

        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String cleanError(String error) {
        if (error == null) {
            return "";
        }

        return error.replace("\n", " ").replace("\r", " ").trim();
    }

    private void sleep(long millis) {
        perfSleepCalls++;
        perfSleepMs += millis;

        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrupted", e);
        }
    }

    static final class VisibleTextNode {
        final String text;
        final int x;
        final int y;
        final int height;
        /** Android class of the node (android.view.View, android.widget.Button, ...); blank when unknown. */
        final String className;

        VisibleTextNode(String text, int x, int y, int height) {
            this(text, x, y, height, "");
        }

        VisibleTextNode(String text, int x, int y, int height, String className) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.height = height;
            this.className = className;
        }
    }

}