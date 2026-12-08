package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.pages.components.AppExitGuard;
import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.ElementNotInteractableException;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.SkipException;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PortfolioAnalysisPage {

    /**
     * Exact content-desc of the Hub tile, used only as the AdvisorSheetFlow tile id for its bounded Hub scroll (the same
     * tile PortfolioAnalysisFaPage taps). The tap itself still goes through this page's own {@link #portfolioAnalysisMenu}
     * locator, which is unchanged.
     */
    private static final String HUB_TILE_ID = "Open portfolio analysis screen";

    /** Bound for settling after a back press: the guard has already waited for the screen to change. */
    private static final Duration BACK_SETTLE = Duration.ofSeconds(2);

    /** Bound for the soft wait after a tab tap (target content or Import screen); the 30 s marker wait follows. */
    private static final Duration TAB_SWITCH_SETTLE = Duration.ofSeconds(3);

    /** Bound for the wait after a swipe for the text that the next check looks for (returns as soon as it shows). */
    private static final Duration SWIPE_SETTLE = Duration.ofMillis(900);

    /** Bounds for probing whether a probe tap opened the investor sheet (early exit when it opens). */
    private static final Duration TAP_PROBE_SETTLE = Duration.ofMillis(900);
    private static final Duration COORDINATE_PROBE_SETTLE = Duration.ofMillis(650);

    /**
     * Real transaction, account-change and external-flow actions that this module only verifies as visible: the tap
     * helpers refuse to touch them (exact content-desc/text/label, ignoring case). Navigation taps (Hub, tabs, investor
     * rows, benchmark rows, "More", the toolbar back) never equal one of these.
     */
    /** Config key (config.properties; placeholder in config.example.properties): the investor every PA_STK case runs against. */
    private static final String STOCKS_INVESTOR_KEY = "paStocksInvestorName";
    private static final String STOCKS_TAB_NAME = "Stocks";
    /** Letters, spaces, hyphen and apostrophe only: the name is turned into a UiSelector regex, so nothing else is accepted. */
    private static final Pattern INVESTOR_NAME_ALLOWED = Pattern.compile("[\\p{L}][\\p{L} '-]*");
    private static final Pattern PAN_IN_LABEL = Pattern.compile("\\(?[A-Z]{5}[0-9]{4}[A-Z]\\)?");

    /** Suffix of the closed benchmark dropdown's content-desc: "<benchmark>, Select". */
    private static final String BENCHMARK_SELECT_SUFFIX = ", Select";

    /**
     * The benchmarks the dropdown offers, in order. A static product list (fixture 02-summary-benchmark-open.xml);
     * the currently selected one is live and is read at runtime.
     */
    private static final List<String> BENCHMARK_OPTIONS = List.of(
            "BSE Sensex TRI", "BSE 500 TRI", "BSE 100 TRI", "BSE Midcap 150 TRI",
            "BSE Small Cap 250 TRI", "Fixed Deposit", "Inflation");

    /**
     * Chevron position inside the retirement header node, as fractions of that node's own bounds. Fixture 03 gives the
     * collapsed header bounds [74,1337][1207,1648] (height/width = 0.2745); the chevron sits at the right end of the
     * first row. The expanded header node can be taller, so the height is capped at the collapsed ratio.
     */
    private static final double RETIREMENT_COLLAPSED_HEIGHT_TO_WIDTH = 0.2745;
    private static final double RETIREMENT_CHEVRON_X_FRACTION = 0.90;
    private static final double RETIREMENT_CHEVRON_Y_FRACTION = 0.30;

    private static final List<String> NEVER_TAP = List.of(
            "Sell", "Buy", "Invest", "Invest more", "Cancel", "Delete", "Submit",
            "Add Investor", "Update Assessment", "Plan it here", "Loan Against Mutual Fund",
            "Need Cash? Know which stocks to sell",
            // Import Stocks empty state (an investor without stocks): only ever detected, never operated.
            "Update", "Import", "Import Stocks", "Import your stocks",
            // Sell Planner (opened by "Need Cash? Know which stocks to sell"): never select holdings or start a sale.
            "Sell Now", "Sell Stocks", "Sell Selected", "Sell All", "Select All", "Proceed", "Continue", "Confirm", "Place Order");

    private final AndroidDriver driver;
    private final WebDriverWait wait;
    private final AppExitGuard backGuard;

    public PortfolioAnalysisPage(AndroidDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        // Back at the module root would leave the module; an app exit is recovered and the module reopened from Hub.
        this.backGuard = new AppExitGuard(driver, this::isModuleScreenVisible, this::openPortfolioAnalysisFromHub);
    }

    private final By hubTab = AppiumBy.accessibilityId("Hub");
    private final By goBackButton = AppiumBy.accessibilityId("Go back");
    private final By portfolioAnalysisMenu = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"portfolio analysis\")"
    );
    private final By portfolioAnalysisHeader = byDesc("Portfolio Analysis");

    private final By summaryTab = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Summary\")"
    );

    private final By fundsTab = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Funds\")"
    );

    private final By stocksTab = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Stocks\")"
    );
    private final By chooseInvestorSheet = byDesc("Choose Investor");
    private final By manishInvestorPan = byDesc("MKLPK2070D");
    private final By manishInvestorByName = byDesc("Manish Khatri");
    private final By lalitInvestorByName = byDesc("Lalit Kumar Khatri");
    private final By lalitInvestorByPan = byDesc("ANAPK3082D");

    // Summary
    private final By overallPortfolioPerformance = byDesc("Overall Portfolio Performance");
    private final By youVsMarket = byDesc("You vs Market");
    private final By yourPortfolioReturn = byDesc("Your Portfolio Return");
    private final By yourPortfolioProfile = byDesc("Your Portfolio Profile");
    private final By portfolioProfileDetailTitle = AppiumBy.accessibilityId("Portfolio Profile");
    /** Retirement card header: the age is live data, so it is matched by pattern (fixture 03-retirement-projection-collapsed.xml). */
    private final By retirementHeader = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.ImageView\").descriptionMatches(\"At [0-9]+, you will have\")");
    // Expanded content (fixture 04-retirement-projection-expanded.xml); values in it are live/user data and are never asserted.
    private final By retirementAssumingLabel = byDesc("Assuming monthly investment till retirement");
    private final By retirementYearLabel = byDesc("Year of retirement");
    private final By retirementAmountField = AppiumBy.className("android.widget.EditText");
    private final By retirementAmountStep = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"₹[0-9]+([.][0-9]+)?[kKLl]?\")");
    private final By retirementYearStep = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"[0-9]+Y\")");
    private final By retirementReturnNote = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"Assumes [0-9.]+% annual return based on your current asset mix\")");

    /** Closed benchmark dropdown = Button whose desc is "<current benchmark>, Select" (fixture 01-benchmark-closed.xml). */
    private final By benchmarkClosedDropdown = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.Button\").descriptionMatches(\".*, Select\")");
    private final By supportIncome = byDesc("which can support income of");
    private final By yourRiskProfile = byDesc("Your Risk Profile");
    private final By assetMix = byDesc("Asset Mix");

    // Funds
    private final By fundPortfolioPerformance = byDesc("Fund Portfolio Performance");
    private final By fundToGetRidOf = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"(?i).*\\d+\\s+Funds? to get rid of.*\")"
    );
    private final By fundsMayConsiderSellingOff = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"(?i).*\\d+\\s+Funds? you may consider selling off.*\")"
    );
    private final By portfolioInsights = byDesc("Portfolio Insights");
    private final By liquidity = byDesc("Liquidity");

    // Stocks
    private final By stockPortfolioPerformance = byDesc("Stock Portfolio Performance");

    private final By moreButton = AppiumBy.accessibilityId("More");

    public void openPortfolioAnalysisFromHub() {
        try {
            ReportLogger.step("Opening Portfolio Analysis from Hub");
            openTileFromHubTab();

            waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header");
            waitForVisible(summaryTab, "Summary tab");
            waitForVisible(fundsTab, "Funds tab");
            waitForVisible(stocksTab, "Stocks tab");
            ReportLogger.pass("Portfolio Analysis opened successfully");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_Open_Failure");
            throw new RuntimeException("Failed to open Portfolio Analysis: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * Positive anchor for ModuleScreenKeeper: the "Portfolio Analysis" header (accessibility id) together
     * with the Summary tab, so the Hub tile of the same name is not mistaken for the module screen.
     */
    public boolean isModuleScreenVisible() {
        return isElementVisible(portfolioAnalysisHeader) && isElementVisible(summaryTab);
    }

    public void recoverPortfolioAnalysisIfNeeded() {
        try {
            if (isElementVisible(portfolioAnalysisHeader) && (isElementVisible(summaryTab) || isElementVisible(fundsTab) || isElementVisible(stocksTab))) {
                ReportLogger.step("Portfolio Analysis screen already active");
                return;
            }
            ReportLogger.step("Portfolio Analysis not active. Attempting safe recovery.");
            for (int i = 1; i <= 2; i++) {
                pressBackSafely("recover Portfolio Analysis " + i + "/2");
                waitUntil(() -> isElementVisible(portfolioAnalysisHeader), BACK_SETTLE);
                if (isElementVisible(portfolioAnalysisHeader)) return;
            }
            // The Hub bottom-nav icon exists on every screen: it is only used to tap the tab, never as proof that Hub is open.
            if (isElementVisible(hubTab)) {
                openTileFromHubTab();
                waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header after recovery");
                return;
            }
            throw new RuntimeException("Unable to recover Portfolio Analysis screen");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_Recover_Failure");
            throw new RuntimeException("Portfolio Analysis recovery failed: " + cleanError(e.getMessage()), e);
        }
    }

    // ================= SUMMARY =================

    public void verifySummaryHeaderAndTabs() {
        try {
            ReportLogger.step("Validating Portfolio Analysis header and tabs");
            ensureOnPortfolioAnalysisSummaryPage();
            waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header");
            waitForVisible(summaryTab, "Summary tab");
            waitForVisible(fundsTab, "Funds tab");
            waitForVisible(stocksTab, "Stocks tab");
            ReportLogger.pass("Portfolio Analysis header and tabs validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_001_Header_Tabs_Failure");
            throw new AssertionError("Header/tabs validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyInvestorDropdown() {
        changeInvestorToManishKhatriFromSummaryPage();
    }

public void changeInvestorToManishKhatriFromSummaryPage() {
        try {
            ReportLogger.step("Changing investor to Manish Khatri from Summary page");

            ensureOnPortfolioAnalysisSummaryPage();

            if (!openInvestorDropdownIfPossible()) {
                throw new RuntimeException("Investor dropdown did not open from Summary page");
            }

            waitForInvestorSheetOpen();
            /*
             * In combined flow this sheet can show different investor lists depending on
             * current account/import state. Do not fail only because optional footer/action
             * items like Add Investor are not visible.
             */
            if (isTextPresentOnCurrentScreen("Multiple")) {
                ReportLogger.pass("Verified optional text: Multiple investor badge");
            } else {
                ReportLogger.debug("Optional Multiple investor badge not visible");
            }

            if (isTextPresentOnCurrentScreen("Add Investor")) {
                ReportLogger.pass("Verified optional text: Add Investor option");
            } else {
                ReportLogger.debug("Optional Add Investor option not visible");
            }

            if (!tapIfVisible(manishInvestorPan, "Manish Khatri investor by PAN")) {
                tap(manishInvestorByName, "Manish Khatri investor by name");
            }

            waitForInvestorSwitched("Manish");

            waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header after investor selection");
            verifyTextPresentOnCurrentScreen("Manish", "Selected investor Manish in header");

            ReportLogger.pass("Investor changed to Manish Khatri on Summary page");

        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_002_Investor_Dropdown_Failure");
            throw new AssertionError("Summary investor selection failed: " + cleanError(e.getMessage()), e);
        }
    }


    public void verifyOverallPortfolioPerformanceCard() {
        try {
            ReportLogger.step("Validating Overall Portfolio Performance card");
            ensureOnPortfolioAnalysisSummaryPage();
            // Placeholders (labels) only. The benchmark name, returns and the "Your Portfolio Return" label (not shown while data loads) are not asserted.
            verifyPlaceholderVisible(overallPortfolioPerformance, "Overall Portfolio Performance");
            verifyPlaceholderVisible(youVsMarket, "You vs Market");
            ReportLogger.pass("Overall Portfolio Performance card placeholders validated (data not asserted, it is live)");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_003_Overall_Performance_Failure");
            throw new AssertionError("Overall Portfolio Performance validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyBenchmarkDropdownOptions() {
        String originalBenchmark = null;
        try {
            ReportLogger.step("Validating benchmark dropdown options");
            ensureOnPortfolioAnalysisSummaryPage();
            if (!isElementVisible(youVsMarket)) {
                scrollToVisible(overallPortfolioPerformance, "Overall Portfolio Performance");
            }

            originalBenchmark = readCurrentBenchmark();
            if (!BENCHMARK_OPTIONS.contains(originalBenchmark)) {
                throw new RuntimeException("Current benchmark '" + originalBenchmark
                        + "' is not one of the offered options " + BENCHMARK_OPTIONS);
            }

            openBenchmarkSheet();
            verifyBenchmarkOptionsInOrder();

            String different = BENCHMARK_OPTIONS.get(0).equals(originalBenchmark)
                    ? BENCHMARK_OPTIONS.get(1) : BENCHMARK_OPTIONS.get(0);
            selectBenchmarkOption(different);
            ReportLogger.pass("Dropdown now shows the selected benchmark: " + different);

            openBenchmarkSheet();
            selectBenchmarkOption(originalBenchmark);
            ReportLogger.pass("Original benchmark restored: " + originalBenchmark);
            ReportLogger.pass("Benchmark dropdown options validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_004_Benchmark_Dropdown_Failure");
            restoreBenchmarkAfterFailure(originalBenchmark);
            throw new AssertionError("Benchmark dropdown validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * The closed dropdown: the Button whose desc ends with ", Select" on the same row as "You vs Market". Located by
     * structure, never by a benchmark name. Null while it is not on screen.
     */
    private WebElement findBenchmarkDropdown() {
        try {
            WebElement label = null;
            for (WebElement candidate : driver.findElements(youVsMarket)) {
                if (candidate.isDisplayed()) {
                    label = candidate;
                    break;
                }
            }
            if (label == null) {
                return null;
            }
            Rectangle labelRect = label.getRect();
            int labelCentreY = labelRect.getY() + labelRect.getHeight() / 2;
            WebElement best = null;
            int bestDistance = Integer.MAX_VALUE;
            int bestHeight = 0;
            for (WebElement button : driver.findElements(benchmarkClosedDropdown)) {
                if (!button.isDisplayed()) {
                    continue;
                }
                Rectangle rect = button.getRect();
                int distance = Math.abs(rect.getY() + rect.getHeight() / 2 - labelCentreY);
                if (distance < bestDistance) {
                    best = button;
                    bestDistance = distance;
                    bestHeight = rect.getHeight();
                }
            }
            return best != null && bestDistance <= Math.max(labelRect.getHeight(), bestHeight) ? best : null;
        } catch (StaleElementReferenceException staleNode) {
            return null; // the caller polls again
        }
    }

    /** The selected benchmark read from the closed dropdown ("<benchmark>, Select" minus the suffix); null if not shown. */
    private String currentBenchmarkOrNull() {
        WebElement dropdown = findBenchmarkDropdown();
        if (dropdown == null) {
            return null;
        }
        try {
            String desc = normalizeSpaces(dropdown.getAttribute("content-desc"));
            return desc.endsWith(BENCHMARK_SELECT_SUFFIX)
                    ? desc.substring(0, desc.length() - BENCHMARK_SELECT_SUFFIX.length()).trim() : null;
        } catch (StaleElementReferenceException staleNode) {
            return null;
        }
    }

    private String readCurrentBenchmark() {
        if (!waitUntil(() -> currentBenchmarkOrNull() != null, ExecutionProfile.shortWait())) {
            throw new RuntimeException("Benchmark dropdown (Button '<benchmark>, Select' next to 'You vs Market') not visible");
        }
        String current = currentBenchmarkOrNull();
        if (current == null || current.isBlank()) {
            throw new RuntimeException("Benchmark dropdown is visible but its current value could not be read");
        }
        ReportLogger.pass("Benchmark dropdown found; current value read at runtime: " + current);
        return current;
    }

    private By benchmarkOption(String name) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().className(\"android.widget.Button\").description(\"" + name + "\")");
    }

    private boolean isBenchmarkSheetOpen() {
        return isElementVisible(benchmarkOption(BENCHMARK_OPTIONS.get(0)))
                && isElementVisible(benchmarkOption(BENCHMARK_OPTIONS.get(BENCHMARK_OPTIONS.size() - 1)));
    }

    private void openBenchmarkSheet() {
        if (isBenchmarkSheetOpen()) {
            return;
        }
        WebElement dropdown = findBenchmarkDropdown();
        if (dropdown == null) {
            throw new RuntimeException("Benchmark dropdown not visible; cannot open the option sheet");
        }
        guardAgainstForbiddenTap(dropdown, "Benchmark dropdown");
        clickWithCentreFallback(dropdown, "Benchmark dropdown");
        if (!waitUntil(this::isBenchmarkSheetOpen, ExecutionProfile.shortWait())) {
            throw new RuntimeException("Benchmark option sheet did not open after tapping the dropdown");
        }
        ReportLogger.pass("Benchmark option sheet opened");
    }

    /** The offered options are present with non-blank names and appear top to bottom in the expected order. */
    private void verifyBenchmarkOptionsInOrder() {
        int previousY = Integer.MIN_VALUE;
        for (String name : BENCHMARK_OPTIONS) {
            if (name.isBlank()) {
                throw new RuntimeException("Benchmark option name is blank");
            }
            List<WebElement> found = driver.findElements(benchmarkOption(name));
            if (found.isEmpty()) {
                throw new RuntimeException("Benchmark option missing from the sheet: " + name);
            }
            int y = found.get(0).getRect().getY();
            if (y <= previousY) {
                throw new RuntimeException("Benchmark option out of order: " + name + " (expected order " + BENCHMARK_OPTIONS + ")");
            }
            previousY = y;
            ReportLogger.pass("Verified benchmark option: " + name);
        }
    }

    /** Taps an option in the open sheet and waits until the closed dropdown shows it ("<option>, Select"). */
    private void selectBenchmarkOption(String name) {
        tap(benchmarkOption(name), "Benchmark option " + name);
        if (!waitUntil(() -> name.equals(currentBenchmarkOrNull()), ExecutionProfile.shortWait())) {
            throw new RuntimeException("Closed dropdown did not show '" + name + BENCHMARK_SELECT_SUFFIX
                    + "' after selecting it (it shows: " + currentBenchmarkOrNull() + ")");
        }
    }

    /** Best effort after a failed case: close the sheet and put the original benchmark back. Logs, never throws. */
    private void restoreBenchmarkAfterFailure(String originalBenchmark) {
        if (originalBenchmark == null) {
            return;
        }
        try {
            if (!isBenchmarkSheetOpen() && originalBenchmark.equals(currentBenchmarkOrNull())) {
                return;
            }
            openBenchmarkSheet();
            selectBenchmarkOption(originalBenchmark);
            ReportLogger.step("Benchmark restored to " + originalBenchmark + " after the failure");
        } catch (RuntimeException | AssertionError cleanupFailure) {
            ReportLogger.debug("Could not restore benchmark " + originalBenchmark + ": " + cleanError(cleanupFailure.getMessage()));
        }
    }

    public void verifyPortfolioProfileCard() {
        try {
            ReportLogger.step("Validating Your Portfolio Profile card");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(yourPortfolioProfile, "Your Portfolio Profile");
            // The profile recommendation sentence is live data; only the card title placeholder is asserted.
            verifyPlaceholderVisible(yourPortfolioProfile, "Your Portfolio Profile");
            ReportLogger.pass("Your Portfolio Profile card placeholder validated (recommendation text not asserted, it is live)");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_005_Portfolio_Profile_Card_Failure");
            throw new AssertionError("Portfolio Profile card validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyPortfolioProfileMoreDetailPage() {
        try {
            ReportLogger.step("Validating Portfolio Profile More detail page");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(yourPortfolioProfile, "Your Portfolio Profile");
            tapNearestMoreBelow(yourPortfolioProfile, "Portfolio Profile More");
            waitForVisible(portfolioProfileDetailTitle, "Portfolio Profile detail title");
            verifyTextPresentOnCurrentScreen("Suitable for", "Suitable for");
            verifyTextPresentOnCurrentScreen("For fund-specific views", "For fund-specific views");
            verifyTextPresentOnCurrentScreen("For stock-specific views", "For stock-specific views");
            verifyTextPresentOnCurrentScreen("Plan it here", "Plan it here button");
            tapTopLeftBackButton("Back from Portfolio Profile detail");
            waitForModuleRoot();
            waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header after back");
            ReportLogger.pass("Portfolio Profile More detail page validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_006_Portfolio_Profile_More_Failure");
            throw new AssertionError("Portfolio Profile More detail validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyRetirementProjectionCard() {
        try {
            ReportLogger.step("Validating retirement projection card");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(retirementHeader, "Retirement projection header");

            expandRetirementCard();

            // Expanded structure, top to bottom. Amounts, year and return are live/user data: only their presence is checked.
            verifyVisibleWithSmallScroll(retirementAssumingLabel, "Assuming monthly investment till retirement");
            verifyVisibleWithSmallScroll(retirementAmountField, "Monthly amount field (EditText)");
            verifyVisibleWithSmallScroll(retirementAmountStep, "Monthly amount step label (e.g. \u20B95k)");
            verifyVisibleWithSmallScroll(retirementYearLabel, "Year of retirement");
            verifyVisibleWithSmallScroll(retirementYearStep, "Year step label (e.g. 5Y)");
            verifyVisibleWithSmallScroll(retirementReturnNote, "Assumed annual return note");

            collapseRetirementCard();
            ReportLogger.pass("Retirement projection card validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_007_Retirement_Projection_Failure");
            throw new AssertionError("Retirement projection card validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private boolean isRetirementExpanded() {
        return isElementVisible(retirementAssumingLabel);
    }

    private WebElement findDisplayedRetirementHeader() {
        try {
            for (WebElement header : driver.findElements(retirementHeader)) {
                if (header.isDisplayed()) {
                    return header;
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            return null; // callers re-read on their next attempt
        }
        return null;
    }

    /** Bottom edge of the sticky Summary/Funds/Stocks tab row (tab nodes in the upper part of the screen); -1 if not found. */
    private int stickyTabBarBottom(int windowHeight) {
        int bottom = -1;
        for (By tab : List.of(summaryTab, fundsTab, stocksTab)) {
            try {
                for (WebElement node : driver.findElements(tab)) {
                    if (!node.isDisplayed()) {
                        continue;
                    }
                    Rectangle rect = node.getRect();
                    if (rect.getY() + rect.getHeight() / 2 <= windowHeight * 0.35) {
                        bottom = Math.max(bottom, rect.getY() + rect.getHeight());
                    }
                }
            } catch (StaleElementReferenceException staleNode) {
                // the tab row is re-read on the next positioning attempt
            }
        }
        return bottom;
    }

    /** Top of the Android navigation bar (screen height minus the bar); a ratio only when the bar node is not in the tree. */
    private int usableScreenBottom(int windowHeight) {
        try {
            for (WebElement bar : driver.findElements(AppiumBy.id("android:id/navigationBarBackground"))) {
                if (bar.isDisplayed()) {
                    return Math.min(windowHeight, bar.getRect().getY());
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            // fall through to the ratio
        }
        return (int) (windowHeight * 0.94);
    }

    /**
     * Controlled vertical drag of the page content (pause before release, so no fling). deltaY &gt; 0 moves the content UP
     * (finger drags up), deltaY &lt; 0 moves it DOWN. The finger stays between the tab bar and the navigation bar.
     */
    private void dragContentBy(int deltaY, int tabBottom, int usableBottom) {
        int band = usableBottom - tabBottom;
        int distance = Math.min(Math.abs(deltaY), (int) (band * 0.6));
        int x = driver.manage().window().getSize().getWidth() / 2;
        int startY = deltaY > 0 ? tabBottom + (int) (band * 0.85) : tabBottom + (int) (band * 0.15);
        int endY = deltaY > 0 ? startY - distance : startY + distance;
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence drag = new Sequence(finger, 1);
            drag.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            drag.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            drag.addAction(finger.createPointerMove(Duration.ofMillis(600), PointerInput.Origin.viewport(), x, endY));
            drag.addAction(new Pause(finger, Duration.ofMillis(250)));
            drag.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(drag));
        } catch (WebDriverException e) {
            throw new RuntimeException("Content drag failed: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * Brings the retirement header's tap point (right part of the header, from its own bounds) between the sticky tab bar
     * and the navigation bar, and returns that point. Re-reads and logs the header rect on every attempt; header under the
     * tab bar -> drag the content down, too low -> drag it up; at most 3 corrections.
     */
    private int[] positionRetirementHeaderForTap(String actionName) {
        Dimension window = driver.manage().window().getSize();
        int windowHeight = window.getHeight();
        int tabBottom = stickyTabBarBottom(windowHeight);
        boolean tabFallback = tabBottom < 0;
        if (tabFallback) {
            tabBottom = (int) (windowHeight * 0.28);
        }
        int usableBottom = usableScreenBottom(windowHeight);
        int margin = (int) (windowHeight * 0.03);
        int minY = tabBottom + margin;
        int maxY = usableBottom - margin;
        ReportLogger.step("Retirement header positioning (" + actionName + "): sticky tab bar bottom=" + tabBottom
                + (tabFallback ? " (tab nodes not found, ratio fallback)" : "") + ", usable bottom (above nav bar)="
                + usableBottom + ", screen height=" + windowHeight + " -> tap point must be within y=[" + minY + "," + maxY + "]");

        String lastState = "header not displayed";
        for (int attempt = 0; attempt <= 3; attempt++) {
            WebElement header = findDisplayedRetirementHeader();
            if (header == null) {
                ReportLogger.step("Retirement header not displayed (attempt " + attempt + "); dragging the content down to find it");
                if (attempt == 3) {
                    break;
                }
                dragContentBy(-(int) (windowHeight * 0.3), tabBottom, usableBottom);
                waitUntil(() -> findDisplayedRetirementHeader() != null, SWIPE_SETTLE);
                continue;
            }
            Rectangle rect = header.getRect();
            int collapsedHeight = Math.min(rect.getHeight(), (int) (rect.getWidth() * RETIREMENT_COLLAPSED_HEIGHT_TO_WIDTH));
            int x = rect.getX() + (int) (rect.getWidth() * RETIREMENT_CHEVRON_X_FRACTION);
            int y = rect.getY() + (int) (collapsedHeight * RETIREMENT_CHEVRON_Y_FRACTION);
            lastState = "header rect x=" + rect.getX() + " y=" + rect.getY() + " w=" + rect.getWidth() + " h=" + rect.getHeight()
                    + ", tap point=(" + x + "," + y + ")";
            ReportLogger.step("Retirement header (attempt " + attempt + "): " + lastState + ", tappable y=[" + minY + "," + maxY + "]");
            if (y >= minY && y <= maxY) {
                return new int[] {x, y};
            }
            if (attempt == 3) {
                break;
            }
            int targetY = minY + (int) ((maxY - minY) * 0.35);
            int delta = y - targetY;
            ReportLogger.step(y < minY
                    ? "Header is under the tab bar: small swipe DOWN by " + Math.abs(delta) + " px"
                    : "Header is too low: small swipe UP by " + delta + " px");
            final int topBefore = rect.getY();
            dragContentBy(delta, tabBottom, usableBottom);
            waitUntil(() -> {
                WebElement current = findDisplayedRetirementHeader();
                return current != null && current.getRect().getY() != topBefore;
            }, SWIPE_SETTLE);
        }
        throw new RuntimeException("Retirement projection header could not be brought into a tappable position ("
                + lastState + "; tab bar bottom=" + tabBottom + ", usable bottom=" + usableBottom + ")");
    }

    /** W3C pointer tap at a screen point (the point comes from the header's own bounds). */
    private void tapPointW3C(int x, int y, String actionName) {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence tap = new Sequence(finger, 1);
            tap.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y));
            tap.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            tap.addAction(new Pause(finger, Duration.ofMillis(80)));
            tap.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(tap));
        } catch (WebDriverException e) {
            throw new RuntimeException(actionName + " W3C tap failed: " + cleanError(e.getMessage()), e);
        }
        ReportLogger.step(actionName + " W3C tap at x=" + x + ", y=" + y);
        sleep(250);
    }

    /** Positions the header, then taps the chevron point inside its own bounds. */
    private void tapRetirementChevron(String actionName) {
        int[] point = positionRetirementHeaderForTap(actionName);
        WebElement header = findDisplayedRetirementHeader();
        if (header != null) {
            guardAgainstForbiddenTap(header, actionName);
        }
        tapPointW3C(point[0], point[1], actionName);
    }

    private void expandRetirementCard() {
        if (isRetirementExpanded()) {
            ReportLogger.pass("Retirement projection card already expanded");
            return;
        }
        tapRetirementChevron("Retirement projection header (expand)");
        if (waitUntil(this::isRetirementExpanded, ExecutionProfile.shortWait())) {
            ReportLogger.pass("Retirement projection card expanded");
            return;
        }
        for (int attempt = 1; attempt <= 3; attempt++) {
            smallSwipeUpW3C();
            if (waitUntil(this::isRetirementExpanded, SWIPE_SETTLE)) {
                ReportLogger.pass("Retirement projection card expanded");
                return;
            }
        }
        throw new RuntimeException("Retirement projection did not expand: 'Assuming monthly investment till retirement' not visible after tapping the header");
    }

    private void collapseRetirementCard() {
        for (int attempt = 1; attempt <= 4 && !isElementVisible(retirementHeader); attempt++) {
            swipeDownInsideContentArea();
            waitUntil(() -> isElementVisible(retirementHeader), SWIPE_SETTLE);
        }
        tapRetirementChevron("Retirement projection header (collapse)");
        if (!waitUntil(() -> !isRetirementExpanded(), ExecutionProfile.shortWait())) {
            throw new RuntimeException("Retirement projection did not collapse after tapping the header again");
        }
        ReportLogger.pass("Retirement projection card collapsed again");
    }

    /** The node is visible now or after at most three small scrolls (explicit wait after each). */
    private void verifyVisibleWithSmallScroll(By locator, String elementName) {
        if (!isElementVisible(locator)) {
            boolean found = false;
            for (int attempt = 1; attempt <= 3 && !found; attempt++) {
                ReportLogger.step("Small scroll down to find: " + elementName + " | Attempt: " + attempt);
                smallSwipeUpW3C();
                found = waitUntil(() -> isElementVisible(locator), SWIPE_SETTLE);
            }
            if (!found) {
                throw new RuntimeException(elementName + " not visible in the expanded retirement card");
            }
        }
        ReportLogger.pass("Verified: " + elementName);
    }

    public void verifyWithdrawalIncomeCard() {
        try {
            ReportLogger.step("Validating withdrawal income card");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(supportIncome, "which can support income of");
            ensureExpandableSectionContentVisible(supportIncome, "Withdrawal rate per annum", "Withdrawal Income");
            verifyTextPresentOnCurrentScreen("Withdrawal rate per annum", "Withdrawal rate per annum");
            verifyTextPresentWithSmallScrollDown("1%", "1% withdrawal step control");
            ReportLogger.pass("Withdrawal income card validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_008_Withdrawal_Income_Failure");
            throw new AssertionError("Withdrawal income card validation failed: " + cleanError(e.getMessage()), e);
        }
    }

public void verifyRiskProfileCard() {
        try {
            ReportLogger.step("Validating Your Risk Profile card");
            ensureOnPortfolioAnalysisSummaryPage();

            scrollToVisible(yourRiskProfile, "Your Risk Profile");

            verifyTextPresentOnCurrentScreen("Manish Khatri", "Investor name in risk profile");

            /*
             * The risk level itself (Moderate, Aggressive, ...) is live data. Assert only the sentence pattern
             * "You are a <level> investor". The card may be partially visible, so bring it into view first.
             */
            String investorSentence = "(?i)You are an?\\s+.+\\s+investor";
            if (!isRegexPresentOnCurrentScreen(investorSentence)) {
                smallSwipeUpW3C();
                waitUntil(() -> isRegexPresentOnCurrentScreen(investorSentence), SWIPE_SETTLE);
            }
            if (!isRegexPresentOnCurrentScreen(investorSentence)) {
                throw new RuntimeException("Risk profile sentence 'You are a <level> investor' not present");
            }
            ReportLogger.pass("Verified: risk profile sentence pattern 'You are a <level> investor'");

            verifyTextPresentWithSmallScrollDown("Update Assessment", "Update Assessment button");

            ReportLogger.pass("Your Risk Profile card validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_009_Risk_Profile_Failure");
            throw new AssertionError("Risk Profile card validation failed: " + cleanError(e.getMessage()), e);
        }
    }


    public void verifyAssetMixCard() {
        try {
            ReportLogger.step("Validating Asset Mix card");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(assetMix, "Asset Mix");
            verifyTextPresentWithSmallScrollDown("Total Assets Value", "Total Assets Value");
            verifyTextPresentWithSmallScrollDown("Asset Type", "Asset Type");
            verifyTextPresentWithSmallScrollDown("Amount (%)", "Amount (%)");
            verifyTextPresentWithSmallScrollDown("Equity", "Equity row");
            verifyTextPresentWithSmallScrollDown("Debt", "Debt row");
            verifyTextPresentWithSmallScrollDown("Others", "Others row");
            ReportLogger.pass("Asset Mix card validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_010_Asset_Mix_Failure");
            throw new AssertionError("Asset Mix card validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyAssetMixCompositionSections() {
        try {
            ReportLogger.step("Validating Asset Mix composition detail sections");
            ensureOnPortfolioAnalysisSummaryPage();
            scrollToVisible(assetMix, "Asset Mix");
            tapMoreBesideSection(assetMix, "Asset Mix More");
            waitForNestedPageOpened();
            verifyTextPresentWithScroll("Equity Composition", "Equity Composition");
            verifyTextPresentWithScroll("Debt Composition", "Debt Composition");
            tapTopLeftBackButton("Back from Asset Mix detail");
            waitForModuleRoot();
            waitForVisible(portfolioAnalysisHeader, "Portfolio Analysis header after back from Asset Mix detail");
            ReportLogger.pass("Asset Mix composition detail sections validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_SUM_011_Asset_Mix_Composition_Failure");
            throw new AssertionError("Asset Mix composition validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    // ================= FUNDS =================

public void navigateToFundsTab() {
        try {
            ReportLogger.step("Navigating to Funds tab");
            moveBackToPortfolioTabsIfNeeded();
            ensureOnPortfolioAnalysisScreen();

            /*
             * Option A: reset scroll only when changing tab Summary -> Funds.
             */
            tapTabAndWaitForExactTop(
                    fundsTab,
                    fundPortfolioPerformance,
                    "Funds",
                    "Fund Portfolio Performance"
            );

            ReportLogger.pass("Funds tab opened at top successfully");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_001_Navigate_To_Funds_Tab_Failure");
            throw new AssertionError("Failed to navigate to Funds tab: " + cleanError(e.getMessage()), e);
        }
    }


public void changeInvestorToLalitKumarKhatriFromFundsPage() {
        try {
            ReportLogger.step("Changing investor to Lalit Kumar Khatri from Funds page");

            /*
             * Do not reset/scroll here. PA_FUN_001 already moved Funds to top once.
             */
            ensureOnFundsTabStrictTop();

            if (!openInvestorDropdownIfPossible()) {
                throw new RuntimeException("Investor dropdown did not open from Funds page");
            }

            waitForInvestorSheetOpen();
            if (!tapIfVisible(lalitInvestorByPan, "Lalit Kumar Khatri investor by PAN")) {
                tap(lalitInvestorByName, "Lalit Kumar Khatri investor by name");
            }

            waitForInvestorSwitched("Lalit");

            waitForVisible(fundPortfolioPerformance, "Fund Portfolio Performance after investor switch");
            verifyTextPresentOnCurrentScreen("Lalit", "Selected investor Lalit in header");

            ReportLogger.pass("Investor changed to Lalit Kumar Khatri on Funds page");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_002_Change_Investor_Lalit_Failure");
            throw new AssertionError("Failed to change investor to Lalit Kumar Khatri: " + cleanError(e.getMessage()), e);
        }
    }


    public void verifyFundPortfolioPerformanceCard() {
        try {
            ReportLogger.step("Validating Fund Portfolio Performance card");
            ensureOnFundsTab();
            // Placeholders (labels) only. The benchmark name, returns and the beat/failed-to-beat message are live data.
            if (!isElementVisible(fundPortfolioPerformance)) {
                scrollToVisible(fundPortfolioPerformance, "Fund Portfolio Performance");
            }
            verifyPlaceholderVisible(fundPortfolioPerformance, "Fund Portfolio Performance");
            verifyPlaceholderVisible(youVsMarket, "You vs Market");
            ReportLogger.pass("Fund Portfolio Performance card placeholders validated (data not asserted, it is live)");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_003_Performance_Card_Failure");
            throw new AssertionError("Fund Portfolio Performance validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyFundActionCards() {
        try {
            ReportLogger.step("Validating live Funds action / attention cards without hardcoded counts or fund names");
            ensureOnFundsTab();

            boolean getRidOfVisible = tryScrollToVisible(
                    fundToGetRidOf,
                    "dynamic Fund(s) to get rid of card"
            );

            if (getRidOfVisible) {
                validateAndLogLiveFundActionHeading(
                        getFirstVisibleLabel(fundToGetRidOf),
                        "get-rid-of"
                );
            }

            boolean sellingOffVisible = tryScrollToVisible(
                    fundsMayConsiderSellingOff,
                    "dynamic Fund(s) you may consider selling off card"
            );

            if (sellingOffVisible) {
                validateAndLogLiveFundActionHeading(
                        getFirstVisibleLabel(fundsMayConsiderSellingOff),
                        "sell-off"
                );
            }

            /*
             * Accessibility can occasionally expose a card heading as text instead
             * of content-desc. Only when a primary locator misses, do one bounded
             * fallback scan and recover the live heading from the UI tree.
             */
            if (!getRidOfVisible || !sellingOffVisible) {
                Set<String> fallbackLabels = collectLabelsAcrossCurrentScrollablePage(
                        "Funds action-card fallback",
                        10
                );

                if (!getRidOfVisible) {
                    List<String> headings = findLabelsMatching(
                            fallbackLabels,
                            "^\\d+\\s+Funds?\\s+to\\s+get\\s+rid\\s+of$"
                    );
                    if (!headings.isEmpty()) {
                        validateAndLogLiveFundActionHeading(headings.get(0), "get-rid-of");
                        getRidOfVisible = true;
                    }
                }

                if (!sellingOffVisible) {
                    List<String> headings = findLabelsMatching(
                            fallbackLabels,
                            "^\\d+\\s+Funds?\\s+you\\s+may\\s+consider\\s+selling\\s+off$"
                    );
                    if (!headings.isEmpty()) {
                        validateAndLogLiveFundActionHeading(headings.get(0), "sell-off");
                        sellingOffVisible = true;
                    }
                }

                if (!getRidOfVisible && !sellingOffVisible) {
                    boolean fundsPageHealthy = containsLabel(fallbackLabels, "Portfolio Insights")
                            || containsLabel(fallbackLabels, "Liquidity")
                            || containsLabel(fallbackLabels, "Fund Portfolio Performance");

                    if (!fundsPageHealthy) {
                        throw new RuntimeException(
                                "Neither dynamic fund action cards nor stable Funds sections were reachable"
                        );
                    }

                    ReportLogger.pass(
                            "No fund action card is applicable for the current live portfolio; valid data-driven state"
                    );
                }
            }

            ReportLogger.pass("Funds action / attention cards validated using live portfolio data");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_004_Action_Cards_Failure");
            throw new AssertionError("Funds action cards validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyFundsPortfolioInsightsSection() {
        try {
            ReportLogger.step("Validating Funds Portfolio Insights section using live applicable insights");
            ensureOnFundsTab();
            scrollToVisible(portfolioInsights, "Portfolio Insights");

            Set<String> insightLabels = collectLabelsFromCurrentPositionDown(
                    "Funds Portfolio Insights",
                    8
            );

            boolean directPlanInsightVisible = containsLabel(insightLabels, "Direct plans earn you more");
            boolean idcwInsightVisible = containsLabel(insightLabels, "IDCW");

            if (!directPlanInsightVisible && !idcwInsightVisible) {
                throw new RuntimeException(
                        "Portfolio Insights section is visible, but no supported live insight card was found"
                );
            }

            if (directPlanInsightVisible) {
                ReportLogger.pass("Live Direct-plan insight is available for the selected investor");
            }
            if (idcwInsightVisible) {
                ReportLogger.pass("Live IDCW insight is available for the selected investor");
            }

            List<String> moreCounts = findLabelsMatching(insightLabels, "^\\+\\d+\\s+more$");
            if (!moreCounts.isEmpty()) {
                ReportLogger.step("Captured live collapsed insight counts: " + String.join(" | ", moreCounts));
            }

            ReportLogger.pass("Funds Portfolio Insights section validated without hardcoded fund names/counts");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_005_Portfolio_Insights_Failure");
            throw new AssertionError("Funds Portfolio Insights validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyFundsLiquiditySection() {
        try {
            ReportLogger.step("Validating Funds Liquidity section");
            ensureOnFundsTab();
            scrollToVisible(liquidity, "Liquidity");
            verifyTextPresentWithSmallScrollDown("Total Redeemable Funds", "Total Redeemable Funds");
            verifyTextPresentWithSmallScrollDown("Redeemable free of exit load", "Redeemable free of exit load");
            verifyTextPresentWithSmallScrollDown("Redeemable with exit load", "Redeemable with exit load");
            verifyTextPresentWithSmallScrollDown("Locked in", "Locked in");
            verifyTextPresentWithSmallScrollDown("Need quick cash for a short time", "Need quick cash for a short time");
            verifyTextPresentWithSmallScrollDown("Loan Against Mutual Fund", "Loan Against Mutual Fund");
            ReportLogger.pass("Funds Liquidity section validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_006_Liquidity_Failure");
            throw new AssertionError("Funds Liquidity section validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyFundsLiquidityMoreDetailPage() {
        try {
            ReportLogger.step("Validating Funds Liquidity More detail page with live fund rows");
            ensureOnFundsTab();
            scrollToVisible(liquidity, "Liquidity");
            tapMoreBesideSection(liquidity, "Funds Liquidity More");
            waitForNestedPageOpened();
            waitForVisible(liquidity, "Liquidity detail page title");

            Set<String> liveLabels = collectLabelsAcrossCurrentScrollablePage(
                    "Funds Liquidity detail",
                    14
            );

            requireLabelContains(liveLabels, "Lalit", "Selected investor on Funds Liquidity detail");
            requireLabelContains(liveLabels, "Need quick cash for a short time", "Need quick cash text");
            requireLabelContains(liveLabels, "Loan Against Mutual Fund", "Loan Against Mutual Fund CTA");

            boolean freeOfExitLoad = containsLabel(liveLabels, "Redeemable free of exit load");
            boolean withExitLoad = containsLabel(liveLabels, "Redeemable with exit load");
            boolean lockedIn = containsLabel(liveLabels, "Locked in");

            if (!freeOfExitLoad && !withExitLoad && !lockedIn) {
                throw new RuntimeException("No Funds liquidity bucket was found on the detail page");
            }

            if (freeOfExitLoad) {
                ReportLogger.pass("Verified live liquidity bucket: Redeemable free of exit load");
            }
            if (withExitLoad) {
                ReportLogger.pass("Verified live liquidity bucket: Redeemable with exit load");
                requireLabelContains(liveLabels, "Estimated exit load", "Estimated exit load for applicable funds");
            }
            if (lockedIn) {
                ReportLogger.pass("Verified live liquidity bucket: Locked in");
            }

            if ((freeOfExitLoad || withExitLoad) && !containsExactOrTokenLabel(liveLabels, "Sell")) {
                throw new RuntimeException("Redeemable fund rows are present but Sell CTA was not found");
            }

            List<String> liveFundRows = extractLikelyFundLabels(liveLabels);
            if (liveFundRows.isEmpty() && (freeOfExitLoad || withExitLoad || lockedIn)) {
                ReportLogger.debug("No fund-name label matched the generic detector; static liquidity structure is still valid");
            } else {
                logCapturedRows("Live fund rows", liveFundRows);
            }

            tapTopLeftBackButton("Back from Funds Liquidity detail page");
            waitForModuleRoot();
            waitForVisible(fundsTab, "Funds tab after back from Liquidity detail");
            ReportLogger.pass("Funds Liquidity More detail page validated using live data");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_FUN_007_Liquidity_More_Detail_Failure");
            try { tapTopLeftBackButton("Cleanup back from Funds Liquidity detail after failure"); waitForModuleRoot(); } catch (Exception ignored) {}
            throw new AssertionError("Funds Liquidity More detail validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    // ================= STOCKS =================


/**
 * The investor the Stocks cases run against (config key paStocksInvestorName). Fails fast, before any UI work, when the
 * key is missing/empty or the value is not a plain name.
 */
public static String configuredStocksInvestor() {
    String name = ConfigReader.getOptional(STOCKS_INVESTOR_KEY, "").trim().replaceAll("\\s+", " ");
    if (name.isEmpty()) {
        throw new IllegalStateException("Config key " + STOCKS_INVESTOR_KEY + " is missing or empty. Set it in config.properties"
                + " (see config.example.properties) to an investor of the REGRESSION account that has stocks");
    }
    if (!INVESTOR_NAME_ALLOWED.matcher(name).matches()) {
        throw new IllegalStateException("Config key " + STOCKS_INVESTOR_KEY + " must be a plain investor name (letters, spaces,"
                + " hyphen, apostrophe), but is: '" + name + "'");
    }
    return name;
}

/** First word of the investor name: what the (truncated) header shows, e.g. "Sahil". */
private static String firstName(String investorName) {
    return investorName.split(" ")[0];
}

/** First name of the configured Stocks investor, or "" when the key is not set (for generic helpers that must not fail). */
private static String optionalStocksInvestorFirstName() {
    String name = ConfigReader.getOptional(STOCKS_INVESTOR_KEY, "").trim();
    return name.isEmpty() || !INVESTOR_NAME_ALLOWED.matcher(name).matches() ? "" : name.split("\\s+")[0];
}

/** Row of the investor sheet by name; tolerant of repeated spaces ("Sahil  Verma") and of a trailing "(PAN)". */
private By investorRowByName(String investorName) {
    String regex = "(?i).*" + String.join("[ ]+", investorName.split(" ")) + ".*";
    return AppiumBy.androidUIAutomator("new UiSelector().descriptionMatches(\"" + regex + "\")");
}

    public void verifyConfiguredInvestorOnStocksPage() {
        String investor = configuredStocksInvestor();
        try {
            ReportLogger.step("Verifying " + investor + " is selected on Stocks page");

            ensureOnStocksTab();

            verifyTextPresentOnCurrentScreen(firstName(investor), "Selected investor " + investor + " in Stocks header");
            waitForVisible(stockPortfolioPerformance, "Stock Portfolio Performance");

            ReportLogger.pass(investor + " investor verified on Stocks page");

        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_002_Verify_Investor_Failure");
            throw new AssertionError(investor + " investor verification failed on Stocks page: " + cleanError(e.getMessage()), e);
        }
    }


    public void verifyStockPortfolioPerformanceCard() {
        try {
            ReportLogger.step("Validating Stock Portfolio Performance card");

            ensureOnStocksTab();

            // Placeholders (labels) only. The benchmark name, returns and the comparison message are live data.
            if (!isElementVisible(stockPortfolioPerformance)) {
                scrollToVisible(stockPortfolioPerformance, "Stock Portfolio Performance");
            }
            verifyPlaceholderVisible(stockPortfolioPerformance, "Stock Portfolio Performance");
            verifyPlaceholderVisible(youVsMarket, "You vs Market");

            ReportLogger.pass("Stock Portfolio Performance card placeholders validated (data not asserted, it is live)");

        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_003_Performance_Card_Failure");
            throw new AssertionError(
                    "Stock Portfolio Performance validation failed: " + cleanError(e.getMessage()),
                    e
            );
        }
    }
    public void verifyStocksPortfolioInsightsSection() {
        try {
            ReportLogger.step("Validating Stocks Portfolio Insights section placeholder");
            ensureOnStocksTab();
            // Which insights appear (dividend, re-invest, FY rows) depends on the live portfolio; only the section title is asserted.
            if (!isElementVisible(portfolioInsights)) {
                scrollToVisible(portfolioInsights, "Portfolio Insights");
            }
            verifyPlaceholderVisible(portfolioInsights, "Portfolio Insights");
            ReportLogger.pass("Stocks Portfolio Insights placeholder validated (insight data not asserted, it is live)");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_004_Portfolio_Insights_Failure");
            throw new AssertionError("Stocks Portfolio Insights validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyStocksLiquiditySection() {
        try {
            ReportLogger.step("Validating Stocks Liquidity section");
            ensureOnStocksTab();
            scrollToVisible(liquidity, "Liquidity");
            verifyTextPresentWithSmallScrollDown("Sellable in 1 day", "Sellable in 1 day");
            verifyTextPresentWithSmallScrollDown("Need Cash? Know which stocks to sell", "Need Cash CTA");
            ReportLogger.pass("Stocks Liquidity section validated");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_005_Liquidity_Failure");
            throw new AssertionError("Stocks Liquidity validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyStocksLiquidityMoreDetailPage() {
        String investor = configuredStocksInvestor();
        try {
            ReportLogger.step("Validating Stocks Liquidity More detail page with live stock rows");
            ensureOnPortfolioAnalysisScreen();
            scrollToVisible(liquidity, "Liquidity");
            tapMoreInHeadingRow(liquidity, "Stocks Liquidity More");

            if (!waitUntil(() -> !isModuleScreenVisible(), ExecutionProfile.shortWait())) {
                throw new RuntimeException("Liquidity More did not open a detail page (the Portfolio Analysis tabs are still shown)");
            }

            // Anchors: title "Liquidity", the investor selector "<investor>, Shows investor selection list", "Sellable in 1 day".
            verifyPlaceholderVisible(liquidity, "Liquidity detail title");
            By investorSelector = AppiumBy.androidUIAutomator("new UiSelector().className(\"android.widget.Button\")"
                    + ".descriptionMatches(\".*" + String.join("[ ]+", investor.split(" ")) + ".*Shows investor selection list.*\")");
            verifyPlaceholderVisible(investorSelector, "Investor selector for " + investor);
            verifyVisibleWithSmallScroll(byDesc("Sellable in 1 day"), "Sellable in 1 day");

            // At least one stock row: name, "₹<amount>" and "<n> shares" (values read at runtime, never asserted).
            List<String> rows = readStockRows();
            for (int attempt = 1; attempt <= 4 && rows.isEmpty(); attempt++) {
                ReportLogger.step("No stock row yet; small scroll down. Attempt: " + attempt);
                smallSwipeUpW3C();
                waitUntil(() -> !readStockRows().isEmpty(), SWIPE_SETTLE);
                rows = readStockRows();
            }
            if (rows.isEmpty()) {
                throw new RuntimeException("Liquidity detail has no stock row (name + \u20B9 amount + shares). Visible: "
                        + describeVisibleDescs());
            }
            logCapturedRows("Live stock rows (name | amount | shares)", rows);

            tapTopLeftBackButton("Back from Stocks Liquidity detail page");
            waitForModuleRoot();
            if (!waitUntil(() -> findInnerTab("Stocks") != null, ExecutionProfile.shortWait())) {
                throw new RuntimeException("Stocks tab not visible again after back from Liquidity detail. Visible: "
                        + describeVisibleDescs());
            }
            ReportLogger.pass("Stocks Liquidity More detail page validated using live stock data");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_006_Liquidity_More_Detail_Failure");
            try { tapTopLeftBackButton("Cleanup back from Stocks Liquidity detail after failure"); waitForModuleRoot(); } catch (Exception ignored) {}
            throw new AssertionError("Stocks Liquidity More detail validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * The section-level "More" in the heading's ROW BAND (same rule as Fund Details sections): its centre lies within the
     * heading's top..bottom +/- 20 px (heading height capped at 140), right of the heading's centre and in the right half of
     * the screen. A "More" below the heading belongs to a card and is never chosen. No coordinate fallback: fails when absent.
     */
    private void tapMoreInHeadingRow(By headingLocator, String actionName) {
        WebElement heading = null;
        for (WebElement candidate : driver.findElements(headingLocator)) {
            if (candidate.isDisplayed()) {
                heading = candidate;
                break;
            }
        }
        if (heading == null) {
            throw new RuntimeException("Heading for " + actionName + " not visible");
        }
        Rectangle headingRect = heading.getRect();
        int bandTop = headingRect.getY() - 20;
        int bandBottom = headingRect.getY() + Math.min(headingRect.getHeight(), 140) + 20;
        int headingCentreX = headingRect.getX() + headingRect.getWidth() / 2;
        int headingCentreY = headingRect.getY() + headingRect.getHeight() / 2;
        int screenWidth = driver.manage().window().getSize().getWidth();

        WebElement best = null;
        int bestDistance = Integer.MAX_VALUE;
        List<String> ignored = new ArrayList<>();
        for (WebElement more : driver.findElements(moreButton)) {
            if (!more.isDisplayed() || !more.isEnabled()) {
                continue;
            }
            Rectangle rect = more.getRect();
            int centreX = rect.getX() + rect.getWidth() / 2;
            int centreY = rect.getY() + rect.getHeight() / 2;
            if (centreY >= bandTop && centreY <= bandBottom && centreX > headingCentreX && centreX > screenWidth / 2) {
                int distance = Math.abs(centreY - headingCentreY);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = more;
                }
            } else {
                ignored.add("More@" + centreX + "," + centreY);
            }
        }
        ReportLogger.step(actionName + ": heading band y=" + bandTop + ".." + bandBottom + " | "
                + (best == null ? "no More in the band" : "More chosen") + " | ignored: " + ignored);
        if (best == null) {
            throw new RuntimeException("No 'More' in the heading row of " + actionName + ". Visible: " + describeVisibleDescs());
        }
        tapElementCenter(best);
        ReportLogger.step(actionName + " clicked using the More node in the heading row");
    }

    private static final Pattern STOCK_AMOUNT = Pattern.compile("\u20B9\\s?[0-9][0-9,.]*\\s?[A-Za-z]{0,3}");
    private static final Pattern STOCK_SHARES = Pattern.compile("(?i)[0-9][0-9,]*\\s+shares?");
    private static final Pattern STOCK_ROW_MERGED = Pattern.compile("(?is).+\u20B9\\s?[0-9].*[0-9][0-9,]*\\s+shares?.*");
    private static final Pattern DESC_NODE_CLASS_BOUNDS = Pattern.compile(
            "class=\"([^\"]*)\"[^>]*?content-desc=\"([^\"]*)\"[^>]*?bounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"");

    /**
     * Stock rows on the Liquidity detail page, read from one page source: a "<n> shares" node with a "\u20B9<amount>" node
     * and a name node (View/ImageView desc) in the same row band, or one merged node holding name, amount and shares.
     * Returns "name | amount | shares" per row; the values are live data.
     */
    private List<String> readStockRows() {
        List<String> rows = new ArrayList<>();
        List<Object[]> nodes = new ArrayList<>(); // {class, desc, top, bottom}
        Matcher matcher = DESC_NODE_CLASS_BOUNDS.matcher(safePageSource());
        while (matcher.find()) {
            String desc = normalizeSpaces(decodeXmlText(matcher.group(2)));
            if (!desc.isEmpty()) {
                nodes.add(new Object[] {matcher.group(1), desc, Integer.parseInt(matcher.group(4)), Integer.parseInt(matcher.group(6))});
            }
        }
        for (Object[] node : nodes) {
            String desc = (String) node[1];
            if (STOCK_ROW_MERGED.matcher(desc).matches()) {
                rows.add(desc);
            }
        }
        for (Object[] shares : nodes) {
            if (!STOCK_SHARES.matcher((String) shares[1]).matches()) {
                continue;
            }
            int bandTop = (int) shares[2] - 150;
            int bandBottom = (int) shares[3] + 150;
            String amount = null;
            String name = null;
            for (Object[] other : nodes) {
                String desc = (String) other[1];
                int top = (int) other[2];
                int bottom = (int) other[3];
                if (top < bandTop || bottom > bandBottom) {
                    continue;
                }
                if (amount == null && STOCK_AMOUNT.matcher(desc).matches()) {
                    amount = desc;
                } else if (name == null && isStockNameNode((String) other[0], desc)) {
                    name = desc;
                }
            }
            if (amount != null && name != null) {
                rows.add(name + " | " + amount + " | " + shares[1]);
            }
        }
        return rows;
    }

    private boolean isStockNameNode(String nodeClass, String desc) {
        String lower = desc.toLowerCase(java.util.Locale.ROOT);
        return (nodeClass.endsWith("ImageView") || nodeClass.endsWith("View"))
                && desc.length() >= 2 && desc.length() <= 80 && desc.matches(".*[A-Za-z].*")
                && !STOCK_AMOUNT.matcher(desc).matches() && !STOCK_SHARES.matcher(desc).matches()
                && !lower.contains("liquidity") && !lower.contains("sellable") && !lower.contains("need cash")
                && !lower.contains("shows investor selection list") && !lower.equals("more") && !lower.equals("go back")
                && !lower.contains("locked in") && !lower.contains("portfolio analysis");
    }

    // ================= PER-CASE PRECONDITIONS =================
    // Each case sets its own tab and investor with the existing flows, so no case depends on what an earlier case left.

    /** Selects the Summary tab (tapped only when Summary content is not already showing; no scroll reset). */
    public void navigateToSummaryTab() {
        try {
            ReportLogger.step("Navigating to Summary tab");
            moveBackToPortfolioTabsIfNeeded();
            ensureOnPortfolioAnalysisScreen();
            if (isSummaryContentVisible()) {
                ReportLogger.pass("Summary tab is already showing");
                return;
            }
            tapTabAndWaitForExactTop(summaryTab, overallPortfolioPerformance, "Summary", "Overall Portfolio Performance");
            ReportLogger.pass("Summary tab opened at top successfully");
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_Navigate_To_Summary_Tab_Failure");
            throw new AssertionError("Failed to navigate to Summary tab: " + cleanError(e.getMessage()), e);
        }
    }

    /** Summary tab with investor Manish Khatri (the investor is changed only when the header does not show it). */
    public void ensureSummaryTabForManishKhatri() {
        navigateToSummaryTab();
        if (isInvestorShownInHeader("Manish")) {
            ReportLogger.pass("Investor Manish Khatri is already selected");
            return;
        }
        changeInvestorToManishKhatriFromSummaryPage();
    }

    /** Funds tab (at top) with investor Lalit Kumar Khatri (the investor is changed only when the header does not show it). */
    public void ensureFundsTabForLalitKumarKhatri() {
        navigateToFundsTab();
        if (isInvestorShownInHeader("Lalit")) {
            ReportLogger.pass("Investor Lalit Kumar Khatri is already selected");
            return;
        }
        changeInvestorToLalitKumarKhatriFromFundsPage();
    }

    /**
     * Precondition of every PA_STK case, from whatever Portfolio Analysis tab is showing (no detour through Funds):
     * 1. Portfolio Analysis is visible (bounded recovery otherwise);
     * 2. the configured investor (config key paStocksInvestorName) is selected through the header investor dropdown and
     *    verified in the header;
     * 3. the inner Stocks tab is opened and proved by its Stocks-only anchor. An investor without stocks shows the Import
     *    Stocks empty state: SkipException (nothing on it is tapped or typed into).
     * The whole set-up is capped at 60 s; every phase is bounded and the budget is checked between phases.
     */
    public void ensureStocksTabForConfiguredInvestor() {
        String investor = configuredStocksInvestor(); // fails fast before any UI work
        final long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(60);
        try {
            ReportLogger.step("Stocks set-up for investor " + investor);
            if (!isModuleScreenVisible()) {
                recoverPortfolioAnalysisIfNeeded();
            }
            moveBackToPortfolioTabsIfNeeded();
            ensureOnPortfolioAnalysisScreen();
            checkSetupBudget(deadline, "select investor");

            selectInvestorViaHeader(investor);
            checkSetupBudget(deadline, "open Stocks tab");

            openStocksInnerTab("Stock Portfolio Performance");
        } catch (SkipException noStocks) {
            throw noStocks;
        } catch (Exception e) {
            captureScreenshotAndAttach("PA_STK_Setup_Failure");
            throw new AssertionError("Stocks set-up failed for investor " + investor + ": " + cleanError(e.getMessage()), e);
        }
    }

    private void checkSetupBudget(long deadlineNanos, String nextPhase) {
        if (System.nanoTime() > deadlineNanos) {
            throw new RuntimeException("Stocks set-up exceeded 60 s before '" + nextPhase + "'. Visible: " + describeVisibleDescs());
        }
    }

    /** The investor's name is shown on the header row (right of the "Portfolio Analysis" title). */
    private boolean isInvestorShownInHeaderRow(String nameHint) {
        int[] row = headerRowBounds();
        if (row == null) {
            return false;
        }
        int slack = Math.max(40, row[1] - row[0]);
        int centreY = (row[0] + row[1]) / 2;
        int screenWidth = driver.manage().window().getSize().getWidth();
        try {
            for (WebElement node : driver.findElements(byDesc(nameHint))) {
                if (!node.isDisplayed()) {
                    continue;
                }
                Rectangle rect = node.getRect();
                if (Math.abs(rect.getY() + rect.getHeight() / 2 - centreY) <= slack
                        && rect.getX() + rect.getWidth() / 2 >= screenWidth / 2) {
                    return true;
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            return false;
        }
        return false;
    }

    /** Selects the investor through the header dropdown (no-op when the header already shows it) and verifies the header. */
    private void selectInvestorViaHeader(String investor) {
        String hint = firstName(investor);
        if (isInvestorShownInHeaderRow(hint)) {
            ReportLogger.pass("Investor " + investor + " is already selected in the header");
            return;
        }
        if (!openInvestorDropdownIfPossible()) {
            throw new RuntimeException("Investor dropdown did not open. Visible: " + describeVisibleDescs());
        }
        waitForInvestorSheetOpen();
        selectInvestorInSheet(investor);
        waitForInvestorSwitched(hint);
        if (!waitUntil(() -> isInvestorShownInHeaderRow(hint), ExecutionProfile.shortWait())) {
            throw new RuntimeException("Investor " + investor + " is not shown in the header after selecting it. Visible: "
                    + describeVisibleDescs());
        }
        ReportLogger.pass("Selected investor verified in the header: " + investor);
    }

    private boolean isSummaryContentVisible() {
        return isElementVisible(overallPortfolioPerformance)
                || isElementVisible(yourPortfolioProfile)
                || isElementVisible(retirementHeader)
                || isElementVisible(yourRiskProfile)
                || isElementVisible(assetMix);
    }

    /** The selected investor's name is shown in the sticky header band (the band the investor dropdown is tapped in). */
    private boolean isInvestorShownInHeader(String nameHint) {
        try {
            for (WebElement element : driver.findElements(byDesc(nameHint))) {
                if (element.isDisplayed()) {
                    int y = element.getRect().getY();
                    if (y >= 120 && y <= 430) {
                        return true;
                    }
                }
            }
        } catch (StaleElementReferenceException stale) {
            return false;
        }
        return false;
    }

    // ================= COMMON HELPERS =================

    private void ensureOnPortfolioAnalysisScreen() {
        if (!isElementVisible(portfolioAnalysisHeader)) throw new RuntimeException("Portfolio Analysis header not visible");
        if (!isElementVisible(summaryTab) || !isElementVisible(fundsTab) || !isElementVisible(stocksTab)) {
            throw new RuntimeException("Portfolio Analysis tabs not visible");
        }
        ReportLogger.pass("Portfolio Analysis screen is active");
    }

    private void ensureOnPortfolioAnalysisSummaryPage() {
        ensureOnPortfolioAnalysisScreen();
        if (!isElementVisible(summaryTab)) throw new RuntimeException("Summary tab not visible");
        ReportLogger.pass("Portfolio Analysis Summary page is active");
    }

    private void ensureOnFundsTab() {
        ensureOnFundsTabStrictTop();
    }

private void ensureOnFundsTabStrictTop() {
        ensureOnPortfolioAnalysisScreen();

        boolean fundsContentVisible =
                isTextPresentOnCurrentScreen("Fund Portfolio Performance")
                        || isTextPresentOnCurrentScreen("Fund to get rid of")
                        || isTextPresentOnCurrentScreen("Funds you may consider selling off")
                        || isTextPresentOnCurrentScreen("Portfolio Insights")
                        || isTextPresentOnCurrentScreen("Total Redeemable Funds")
                        || isTextPresentOnCurrentScreen("Redeemable free of exit load")
                        || isTextPresentOnCurrentScreen("Redeemable with exit load")
                        || isTextPresentOnCurrentScreen("Locked in");

        if (!fundsContentVisible) {
            throw new RuntimeException("Funds tab content not visible.");
        }

        if (isTextPresentOnCurrentScreen("Import your stocks")
                || isTextPresentOnCurrentScreen("Account Aggregator")
                || isTextPresentOnCurrentScreen("Enter PAN")
                || isTextPresentOnCurrentScreen("Stock Portfolio Performance")) {
            throw new RuntimeException("Wrong tab/screen detected while expecting Funds tab.");
        }

        ReportLogger.pass("Funds tab is active");
    }





    private void ensureOnStocksTab() {
        ensureOnStocksTabStrictTop();
    }

private void ensureOnStocksTabStrictTop() {
        ensureOnPortfolioAnalysisScreen();

        boolean stocksContentVisible =
                isTextPresentOnCurrentScreen("Stock Portfolio Performance")
                        || isTextPresentOnCurrentScreen("Dividend received")
                        || isTextPresentOnCurrentScreen("Best stocks to re-invest in")
                        || isTextPresentOnCurrentScreen("Sellable in 1 day")
                        || isTextPresentOnCurrentScreen("Need Cash? Know which stocks to sell")
                        || isTextPresentOnCurrentScreen("Liquidity");

        if (!stocksContentVisible) {
            throw new RuntimeException("Stocks tab content not visible.");
        }

        if (isTextPresentOnCurrentScreen("Fund Portfolio Performance")
                || isTextPresentOnCurrentScreen("Fund to get rid of")
                || isTextPresentOnCurrentScreen("Funds you may consider selling off")) {
            throw new RuntimeException("Wrong tab/screen detected while expecting Stocks tab.");
        }

        ReportLogger.pass("Stocks tab is active");
    }





private boolean openInvestorDropdownIfPossible() {
    try {
        ReportLogger.step("Trying to open investor dropdown");

        if (isInvestorDropdownOpen()) {
            ReportLogger.pass("Investor dropdown already open");
            return true;
        }

        /*
         * Works for Summary, Funds and Stocks.
         * Always bring the sticky Portfolio Analysis header into view first.
         */
        ensurePortfolioHeaderVisibleForInvestorDropdown();
        sleep(500);

        /*
         * First try selected investor text in the header area.
         * This avoids blind coordinate tapping when investor name is visible.
         */
        // Name-independent first: the node to the right of the "Portfolio Analysis" title on the same row.
        if (tapInvestorDropdownInHeaderRow()) {
            return true;
        }

        List<String> investorHeaderHints = new ArrayList<>(List.of("Manish", "Lalit", "Khatri"));
        String stocksInvestorHint = optionalStocksInvestorFirstName();
        if (!stocksInvestorHint.isEmpty() && !investorHeaderHints.contains(stocksInvestorHint)) {
            investorHeaderHints.add(stocksInvestorHint);
        }

        for (String hint : investorHeaderHints) {
            if (tryTapInvestorTextInHeaderBand(hint)) {
                return true;
            }
        }

        /*
         * Final stable fallback:
         * Scan top-right header band dynamically.
         * This replaces old hardcoded x=875/y=330 and x=980/y=330.
         */
        if (tapTopRightHeaderBandForInvestorDropdown()) {
            return true;
        }

        return false;

    } catch (Exception e) {
        ReportLogger.debug("Investor dropdown open failed safely: " + cleanError(e.getMessage()));
        return false;
    }
}

private boolean isInvestorDropdownOpen() {
    if (isElementVisible(chooseInvestorSheet)) {
        return true;
    }

    String pageSource = safePageSource();

    if (pageSource == null || pageSource.trim().isEmpty()) {
        return false;
    }

    return pageSource.contains("Choose Investor")
            || (pageSource.contains("Add Investor") && pageSource.contains("Multiple"))
            || (pageSource.contains("Add Investor") && pageSource.contains("Investor"));
}

private void waitForInvestorSheetOpen() {
    try {
        new WebDriverWait(driver, Duration.ofSeconds(8)).until(driver -> isInvestorDropdownOpen());
        ReportLogger.pass("Verified: Choose Investor bottom sheet");
    } catch (Exception e) {
        throw new RuntimeException("Choose Investor bottom sheet not visible: " + cleanError(e.getMessage()), e);
    }
}

private boolean tryTapInvestorTextInHeaderBand(String textHint) {
    try {
        List<WebElement> elements = driver.findElements(byDesc(textHint));

        for (WebElement element : elements) {
            try {
                if (!element.isDisplayed() || !element.isEnabled()) {
                    continue;
                }

                Rectangle rect = element.getRect();

                /*
                 * Investor dropdown is only in the top sticky header.
                 * Ignore matching text inside cards/lists.
                 */
                if (rect.getY() < 120 || rect.getY() > 430) {
                    continue;
                }

                tapElementCenter(element);
                waitUntil(this::isInvestorDropdownOpen, TAP_PROBE_SETTLE);

                if (isInvestorDropdownOpen()) {
                    ReportLogger.pass("Investor dropdown opened by tapping header text: " + textHint);
                    return true;
                }

                tapElementByPercent(element, 0.90, 0.50);
                waitUntil(this::isInvestorDropdownOpen, TAP_PROBE_SETTLE);

                if (isInvestorDropdownOpen()) {
                    ReportLogger.pass("Investor dropdown opened by tapping right side of header text: " + textHint);
                    return true;
                }

            } catch (Exception ignored) {
                // Try next matching element
            }
        }

        return false;

    } catch (Exception e) {
        ReportLogger.debug("Investor header text tap skipped for " + textHint + ": " + cleanError(e.getMessage()));
        return false;
    }
}

private boolean tapTopRightHeaderBandForInvestorDropdown() {
    /*
     * Last resort. Points are taken on the "Portfolio Analysis" title row only (its y is read at runtime). The old grid
     * tapped fixed y=155..335, which is the toolbar (back / search) on a 2800 px screen, and spent ~80 s doing it.
     */
    int[] row = headerRowBounds();
    if (row == null) {
        ReportLogger.debug("Investor dropdown fallback skipped: Portfolio Analysis title row not found");
        return false;
    }
    int screenWidth = driver.manage().window().getSize().getWidth();
    int y = (row[0] + row[1]) / 2;
    for (double fraction : new double[] {0.72, 0.80, 0.88, 0.94}) {
        int x = (int) (screenWidth * fraction);
        tapByCoordinate(x, y, "Investor dropdown header-row fallback");
        if (waitUntil(this::isInvestorDropdownOpen, Duration.ofSeconds(2))) {
            ReportLogger.pass("Investor dropdown opened at x=" + x + ", y=" + y);
            return true;
        }
    }
    return false;
}

/** The "Portfolio Analysis" title row: {top, bottom, right edge}; null when the title is not displayed. */
private int[] headerRowBounds() {
    try {
        for (WebElement title : driver.findElements(portfolioAnalysisHeader)) {
            if (title.isDisplayed()) {
                Rectangle rect = title.getRect();
                return new int[] {rect.getY(), rect.getY() + rect.getHeight(), rect.getX() + rect.getWidth()};
            }
        }
    } catch (StaleElementReferenceException staleNode) {
        return null; // the caller re-reads on its next attempt
    }
    return null;
}

private static final Pattern DESC_NODE_BOUNDS =
        Pattern.compile("content-desc=\"([^\"]*)\"[^>]*?bounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"");

/**
 * Opens the investor sheet without knowing who is selected: the dropdown is the described node to the right of the
 * "Portfolio Analysis" title on the same row (its y is read at runtime). Taps that node's centre, then its right end
 * (chevron), then fixed fractions of the screen width on that row.
 */
private boolean tapInvestorDropdownInHeaderRow() {
    int[] row = headerRowBounds();
    if (row == null) {
        ReportLogger.debug("Investor dropdown: Portfolio Analysis title row not found");
        return false;
    }
    int screenWidth = driver.manage().window().getSize().getWidth();
    int rowCentreY = (row[0] + row[1]) / 2;
    int slack = Math.max(40, row[1] - row[0]);

    int[] best = null;
    Matcher matcher = DESC_NODE_BOUNDS.matcher(safePageSource());
    while (matcher.find()) {
        String desc = matcher.group(1).trim();
        if (desc.isEmpty() || desc.contains("Portfolio Analysis")) {
            continue;
        }
        int left = Integer.parseInt(matcher.group(2));
        int top = Integer.parseInt(matcher.group(3));
        int right = Integer.parseInt(matcher.group(4));
        int bottom = Integer.parseInt(matcher.group(5));
        int centreX = (left + right) / 2;
        int centreY = (top + bottom) / 2;
        boolean sameRow = Math.abs(centreY - rowCentreY) <= slack;
        if (sameRow && centreX >= screenWidth / 2 && (best == null || right - left > best[2] - best[0])) {
            best = new int[] {left, top, right, bottom};
        }
    }

    List<int[]> points = new ArrayList<>();
    if (best != null) {
        int bestY = (best[1] + best[3]) / 2;
        points.add(new int[] {(best[0] + best[2]) / 2, bestY});
        points.add(new int[] {best[0] + (int) ((best[2] - best[0]) * 0.9), bestY});
    }
    points.add(new int[] {(int) (screenWidth * 0.80), rowCentreY});
    points.add(new int[] {(int) (screenWidth * 0.92), rowCentreY});
    ReportLogger.step("Investor dropdown: title row y=[" + row[0] + "," + row[1] + "], node right of the title: "
            + (best == null ? "none found" : "x=[" + best[0] + "," + best[2] + "] y=[" + best[1] + "," + best[3] + "]"));

    for (int[] point : points) {
        tapByCoordinate(point[0], point[1], "Investor dropdown (header row)");
        if (waitUntil(this::isInvestorDropdownOpen, Duration.ofSeconds(2))) {
            ReportLogger.pass("Investor dropdown opened from the header row at x=" + point[0] + ", y=" + point[1]);
            return true;
        }
    }
    return false;
}

    /**
     * Taps the Hub tab, waits for a Hub-only anchor (AdvisorSheetFlow.isHubVisible: More, account entry, "Open ..." tiles,
     * app-settings tile; the Hub bottom-nav icon proves nothing), then taps the Portfolio Analysis tile, scrolling the Hub
     * with the shared bounded scroll-and-find when the tile is not on screen.
     */
    private void openTileFromHubTab() {
        tap(hubTab, "Hub tab");
        AdvisorSheetFlow hubFlow = new AdvisorSheetFlow(driver, HUB_TILE_ID);
        if (!waitUntil(hubFlow::isHubVisible, ExecutionProfile.defaultWait())) {
            throw new RuntimeException("Hub did not open after tapping the Hub tab (no Hub-only anchor shown); current screen: "
                    + hubFlow.describeScreen());
        }
        ReportLogger.pass("Verified: Hub is showing");
        if (!tapIfVisible(portfolioAnalysisMenu, "Portfolio Analysis")) {
            scrollToAndTapPortfolioAnalysis(hubFlow);
        }
    }

    /** Bounded Hub scroll (at most 6 swipes, shared AdvisorSheetFlow logic), then the module's own tile tap. */
    private void scrollToAndTapPortfolioAnalysis(AdvisorSheetFlow hubFlow) {
        ReportLogger.step("Portfolio Analysis tile not on screen; scrolling the Hub");
        boolean tileInView = hubFlow.scrollToTile();
        if (!tapIfVisible(portfolioAnalysisMenu, "Portfolio Analysis")) {
            throw new RuntimeException("Portfolio Analysis menu not found in Hub after " + hubFlow.swipesUsed()
                    + " swipes (tile accessibilityId \"" + HUB_TILE_ID + "\" in view: " + tileInView + ")");
        }
    }

    private void scrollToVisible(By locator, String elementName) {
        if (searchDownForElement(locator, elementName, 7, true)) {
            return;
        }

        /*
         * The previous test may have left this tab below the requested section.
         * Reset the existing scroll container only; do not refresh/relaunch the app.
         */
        ReportLogger.step(
                elementName + " not found below current position. Resetting current scroll view to top and retrying once."
        );
        resetAnyScrollableToBeginning("Current Portfolio Analysis content");
        sleep(700);

        if (searchDownForElement(locator, elementName, 10, true)) {
            return;
        }

        throw new RuntimeException(elementName + " not visible after bounded top-to-bottom search");
    }

    private boolean tryScrollToVisible(By locator, String elementName) {
        try {
            scrollToVisible(locator, elementName);
            return true;
        } catch (Exception e) {
            ReportLogger.debug(elementName + " not found in bounded search: " + cleanError(e.getMessage()));
            return false;
        }
    }

    private boolean searchDownForElement(By locator, String elementName, int maxSwipes, boolean reportSuccess) {
        String previousPageSource = safePageSource();
        int unchangedAfterSwipe = 0;

        for (int attempt = 0; attempt <= maxSwipes; attempt++) {
            if (isElementVisible(locator)) {
                if (reportSuccess) {
                    ReportLogger.pass("Verified: " + elementName);
                }
                return true;
            }

            if (attempt == maxSwipes) {
                break;
            }

            ReportLogger.step("Scrolling down to find: " + elementName + " | Attempt: " + (attempt + 1));
            swipeUpW3C();
            sleep(700);

            String currentPageSource = safePageSource();
            if (!currentPageSource.isEmpty() && currentPageSource.equals(previousPageSource)) {
                unchangedAfterSwipe++;
                if (unchangedAfterSwipe >= 2) {
                    return false;
                }
            } else {
                unchangedAfterSwipe = 0;
            }
            previousPageSource = currentPageSource;
        }

        return false;
    }


    
private void tapTabAndWaitForExactTop(By tabLocator, By expectedTopMarker, String tabName, String expectedTopName) {
        Exception lastError = null;
        // Hard caps: 3 attempts, at most 2 recoveries from the Import screen, 60 s in total.
        final long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(60);
        int importRecoveries = 0;

        for (int attempt = 1; attempt <= 3 && System.nanoTime() < deadline; attempt++) {
            try {
                ReportLogger.step("Opening " + tabName + " tab and resetting scroll. Attempt: " + attempt);

                moveBackToPortfolioTabsIfNeeded();
                ensureOnPortfolioAnalysisScreen();

                tap(tabLocator, tabName + " tab");
                waitForTabContentOrImportScreen(expectedTopMarker);

                failIfStocksImportScreen(tabName);
                if (isImportStocksScreenVisible()) {
                    if (++importRecoveries > 2) {
                        throw new RuntimeException("Import Stocks screen still showing while opening " + tabName
                                + " after 2 recoveries. Visible: " + describeVisibleDescs());
                    }
                    ReportLogger.step("Import Stocks screen detected while opening " + tabName + ". Going back (recovery "
                            + importRecoveries + "/2).");
                    tapTopLeftBackButton("Back from Import Stocks screen");
                    waitForModuleRoot();
                    continue;
                }

                scrollCurrentScrollViewToBeginning(tabName);
                waitForTabContentOrImportScreen(expectedTopMarker);

                failIfStocksImportScreen(tabName);
                if (isImportStocksScreenVisible()) {
                    if (++importRecoveries > 2) {
                        throw new RuntimeException("Import Stocks screen still showing while opening " + tabName
                                + " after 2 recoveries. Visible: " + describeVisibleDescs());
                    }
                    ReportLogger.step("Import Stocks screen detected after scroll reset. Going back (recovery "
                            + importRecoveries + "/2).");
                    tapTopLeftBackButton("Back from Import Stocks screen after reset");
                    waitForModuleRoot();
                    continue;
                }

                // Short wait, then one swipe-down, instead of a 30 s wait that ended in a full retry of the tab open.
                if (!waitUntil(() -> isElementVisible(expectedTopMarker), Duration.ofSeconds(3))) {
                    ReportLogger.step(expectedTopName + " not visible after top reset. One swipe-down, then re-check.");
                    swipeDownInsideContentArea();
                    waitUntil(() -> isElementVisible(expectedTopMarker), Duration.ofSeconds(3));
                }
                waitForVisible(expectedTopMarker, expectedTopName);
                ReportLogger.pass(tabName + " tab opened at top: " + expectedTopName);
                return;
            } catch (SkipException noStocks) {
                throw noStocks;
            } catch (Exception e) {
                lastError = e;
                ReportLogger.debug(tabName + " open/reset attempt failed: " + cleanError(e.getMessage()));
            }
        }

        throw new RuntimeException(
                "Unable to open " + tabName + " tab at top. Expected marker: " + expectedTopName
                        + (lastError == null ? "" : ". Last error: " + cleanError(lastError.getMessage()))
                        + ". Visible: " + describeVisibleDescs(),
                lastError
        );
    }




private void bringCurrentTabToRealTop(By expectedTopMarker, String expectedTopName) {
        scrollCurrentScrollViewToBeginning(expectedTopName);
        waitForVisible(expectedTopMarker, expectedTopName);
        ReportLogger.pass("ScrollView beginning confirmed for " + expectedTopName);
    }




    private boolean isRealPortfolioTabTop(By expectedTopMarker, String expectedTopName) {
        return isPortfolioHeaderVisibleForDropdown()
                && (isElementVisible(expectedTopMarker) || isTextPresentOnCurrentScreen(expectedTopName))
                && isTopMarkerSafelyVisible(expectedTopMarker);
    }

    private boolean isTopMarkerSafelyVisible(By locator) {
        try {
            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                try {
                    if (!element.isDisplayed()) {
                        continue;
                    }

                    Rectangle rect = element.getRect();

                    /*
                     * On this device, sticky tabs/header area ends around y=360.
                     * If the marker is above this, it is half hidden under the tabs.
                     */
                    return rect.getY() >= 360 && rect.getY() <= 850;

                } catch (Exception ignored) {
                }
            }

            return false;

        } catch (Exception e) {
            return false;
        }
    }

    /** Cap on back recoveries to the tab row: 2 attempts, each bounded by shortWait; then it fails with the visible descs. */
    private static final int MAX_TAB_ROW_RECOVERIES = 2;

    private void moveBackToPortfolioTabsIfNeeded() {
        for (int attempt = 1; attempt <= MAX_TAB_ROW_RECOVERIES + 1; attempt++) {
            if (isElementVisible(summaryTab) && isElementVisible(fundsTab) && isElementVisible(stocksTab)) {
                return;
            }
            if (attempt > MAX_TAB_ROW_RECOVERIES) {
                break;
            }

            ReportLogger.step("Portfolio tabs not visible. Going back (recovery " + attempt + "/" + MAX_TAB_ROW_RECOVERIES + ")");
            tapTopLeftBackButton("Recover to Portfolio Analysis tabs");
            waitUntil(() -> isElementVisible(summaryTab) && isElementVisible(fundsTab) && isElementVisible(stocksTab),
                    ExecutionProfile.shortWait());
        }
        if (!(isElementVisible(summaryTab) && isElementVisible(fundsTab) && isElementVisible(stocksTab))) {
            throw new RuntimeException("Portfolio Analysis tabs not visible after " + MAX_TAB_ROW_RECOVERIES
                    + " back recoveries. Visible: " + describeVisibleDescs());
        }
    }

    // ================= STOCKS INNER TAB =================

    private static final String STOCKS_TAB_LOCATOR_DESCRIPTION =
            "UiSelector.descriptionStartsWith(\"Stocks\"), class != android.widget.ImageView, node centre below the Portfolio"
                    + " Analysis header and on the same row as the Summary tab (the bottom-nav Stocks is never accepted)";

    /**
     * An inner tab of the Summary / Funds / Stocks row: a node whose desc starts with {@code prefix} (a ", tab N of M"
     * suffix is fine), is not an ImageView (the bottom-nav icon is one), and whose centre lies below the "Portfolio
     * Analysis" header, in the upper part of the screen and, when the Summary tab is found, on its row. Null if none.
     */
    private WebElement findInnerTab(String prefix) {
        try {
            int[] header = headerRowBounds();
            int windowHeight = driver.manage().window().getSize().getHeight();
            int minCentreY = header == null ? 0 : header[1];
            int maxCentreY = (int) (windowHeight * 0.35);
            int[] summaryRow = "Summary".equals(prefix) ? null : innerTabRow(minCentreY, maxCentreY);
            for (WebElement node : innerTabCandidates(prefix)) {
                if (!node.isDisplayed() || "android.widget.ImageView".equals(node.getAttribute("class"))) {
                    continue;
                }
                Rectangle rect = node.getRect();
                int centreY = rect.getY() + rect.getHeight() / 2;
                if (centreY <= minCentreY || centreY > maxCentreY) {
                    continue;
                }
                if (summaryRow != null && (centreY < summaryRow[0] - rect.getHeight() || centreY > summaryRow[1] + rect.getHeight())) {
                    continue;
                }
                return node;
            }
        } catch (StaleElementReferenceException staleNode) {
            return null; // the caller polls or re-reads
        }
        return null;
    }

    /** {top, bottom} of the Summary tab (the tab row), or null when it is not found. */
    private int[] innerTabRow(int minCentreY, int maxCentreY) {
        for (WebElement node : innerTabCandidates("Summary")) {
            if (!node.isDisplayed() || "android.widget.ImageView".equals(node.getAttribute("class"))) {
                continue;
            }
            Rectangle rect = node.getRect();
            int centreY = rect.getY() + rect.getHeight() / 2;
            if (centreY > minCentreY && centreY <= maxCentreY) {
                return new int[] {rect.getY(), rect.getY() + rect.getHeight()};
            }
        }
        return null;
    }

    private List<WebElement> innerTabCandidates(String prefix) {
        return driver.findElements(AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"" + prefix + "\")"));
    }

    /** One log line per Summary / Funds / Stocks desc match: class, desc, rect and whether it is displayed. */
    private String describeTabRow() {
        StringBuilder out = new StringBuilder();
        try {
            for (String prefix : new String[] {"Summary", "Funds", "Stocks"}) {
                for (WebElement node : innerTabCandidates(prefix)) {
                    Rectangle rect = node.getRect();
                    out.append("[").append(prefix).append(": class=").append(node.getAttribute("class"))
                            .append(", desc='").append(normalizeSpaces(node.getAttribute("content-desc")))
                            .append("', rect=").append(rect.getX()).append(",").append(rect.getY()).append(",")
                            .append(rect.getWidth()).append("x").append(rect.getHeight())
                            .append(", displayed=").append(node.isDisplayed()).append("] ");
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            out.append("(tab row changed while reading)");
        }
        return out.length() == 0 ? "(no Summary/Funds/Stocks desc nodes)" : out.toString().trim();
    }

    /** The first visible descs on screen (tab row and content) for a failure message. */
    private String describeVisibleDescs() {
        List<String> labels = new ArrayList<>(extractLabelsFromPageSource(safePageSource()));
        return labels.subList(0, Math.min(40, labels.size())).toString();
    }

    /**
     * ANY Stocks-only section on screen, wherever the page is scrolled: the performance card heading, the stocks insights
     * (dividends, re-invest) or the stocks liquidity buckets. "Portfolio Insights" and "Liquidity" headings alone are NOT
     * Stocks-only (the Funds tab has them too).
     */
    private final By stocksOnlyAnchor = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\".*(Stock Portfolio Performance|Dividend received|Best stocks to re-invest in"
                    + "|Sellable in 1 day|Need Cash[?] Know which stocks to sell).*\")");

    private boolean isStocksOnlyAnchorVisible() {
        return isElementVisible(stocksOnlyAnchor);
    }

    /** The Summary, Funds and Stocks tab nodes are all on the tab row ("<tab>, tab N of 3" suffix is fine; no bottom-nav icon). */
    private boolean areInnerTabsVisible() {
        return findInnerTab("Summary") != null && findInnerTab("Funds") != null && findInnerTab("Stocks") != null;
    }

    /** The selected inner tab by its `selected` state ("Summary" / "Funds" / "Stocks"), or null when the state is not exposed. */
    private String readSelectedInnerTab() {
        for (String prefix : new String[] {"Summary", "Funds", "Stocks"}) {
            try {
                WebElement tab = findInnerTab(prefix);
                if (tab != null && "true".equals(tab.getAttribute("selected"))) {
                    return prefix;
                }
            } catch (StaleElementReferenceException staleNode) {
                return null;
            }
        }
        return null;
    }

    /** Stocks is the active tab: its selected state when exposed, otherwise a Stocks-only section on screen. */
    private boolean isStocksTabActive() {
        String selected = readSelectedInnerTab();
        return selected != null ? "Stocks".equals(selected) : isStocksOnlyAnchorVisible();
    }

    /** The Stocks tab of an investor without stocks: the Import screen, with no Funds or Stocks content showing. */
    private boolean isNoStocksState() {
        return !isElementVisible(fundPortfolioPerformance) && !isStocksOnlyAnchorVisible() && isImportStocksScreenVisible();
    }

    /** Some Portfolio Analysis content is rendered, at any scroll position (any tab), or the Import empty state. */
    private boolean isTabContentRendered() {
        return isStocksOnlyAnchorVisible()
                || isElementVisible(overallPortfolioPerformance) || isElementVisible(fundPortfolioPerformance)
                || isElementVisible(portfolioInsights) || isElementVisible(liquidity)
                || isImportStocksScreenVisible();
    }

    /**
     * Opens the Stocks inner tab and proves it by a Stocks-only anchor (the "Stock Portfolio Performance" heading), never
     * by the tab label. The tab is the Summary/Funds/Stocks row node, not the bottom-nav "Stocks". An investor without
     * stocks shows the Import screen: the case is skipped and nothing on that screen is tapped.
     */
    private void openStocksInnerTab(String expectedTopName) {
        moveBackToPortfolioTabsIfNeeded();
        ensureOnPortfolioAnalysisScreen();
        ReportLogger.step("Stocks inner tab locator: " + STOCKS_TAB_LOCATOR_DESCRIPTION);
        ReportLogger.step("Tab row before tapping: " + describeTabRow());

        // Settled = sheet closed + the three inner tabs on the tab row + some content rendered. No top-of-page anchor.
        if (!waitUntil(() -> !isElementVisible(chooseInvestorSheet), ExecutionProfile.shortWait())) {
            throw new RuntimeException("The Choose Investor sheet is still open; cannot switch to the Stocks tab");
        }
        if (!waitUntil(this::areInnerTabsVisible, ExecutionProfile.shortWait())) {
            throw new RuntimeException("Portfolio Analysis tabs not settled (Summary/Funds/Stocks tab nodes not all on the tab row). "
                    + "Tab row: " + describeTabRow() + " Visible: " + describeVisibleDescs());
        }
        if (!waitUntil(this::isTabContentRendered, ExecutionProfile.shortWait())) {
            throw new RuntimeException("Portfolio Analysis content not settled (no tab content visible at the current scroll "
                    + "position). Visible: " + describeVisibleDescs());
        }

        if (!isStocksTabActive() && !isNoStocksState()) {
            WebElement tab = findInnerTab("Stocks");
            if (tab == null) {
                throw new RuntimeException("Stocks inner tab not found in the tab row. Tab row: " + describeTabRow()
                        + " Visible: " + describeVisibleDescs());
            }
            Rectangle rect = tab.getRect();
            ReportLogger.step("Stocks tab matched: class=" + tab.getAttribute("class") + ", desc='"
                    + normalizeSpaces(tab.getAttribute("content-desc")) + "', selected=" + tab.getAttribute("selected")
                    + ", rect=" + rect.getX() + "," + rect.getY() + "," + rect.getWidth() + "x" + rect.getHeight());
            guardAgainstForbiddenTap(tab, "Stocks tab");
            tapElementCenter(tab);
            ReportLogger.step("Stocks tab tapped (gesture at its centre)");

            if (!waitUntil(() -> isStocksTabActive() || isNoStocksState(), TAB_SWITCH_SETTLE)) {
                if (readSelectedInnerTab() != null) {
                    // The selected state is readable and still says another tab: one W3C tap at the tab's centre.
                    WebElement again = findInnerTab("Stocks");
                    if (again == null) {
                        throw new RuntimeException("Stocks inner tab disappeared after the first tap. Tab row: "
                                + describeTabRow() + " Visible: " + describeVisibleDescs());
                    }
                    Rectangle retry = again.getRect();
                    tapPointW3C(retry.getX() + retry.getWidth() / 2, retry.getY() + retry.getHeight() / 2, "Stocks tab (W3C retry)");
                    if (!waitUntil(() -> isStocksTabActive() || isNoStocksState(), ExecutionProfile.shortWait())) {
                        throw new RuntimeException("Stocks tab did not open after two taps (selected tab: "
                                + readSelectedInnerTab() + "). Tab row: " + describeTabRow() + " Visible: " + describeVisibleDescs());
                    }
                } else {
                    // The selected state is not exposed and the page is scrolled to a section both tabs share: prove Stocks by
                    // finding a Stocks-only section (bounded search down, then from the top).
                    ReportLogger.step("Tab selected state not exposed; looking for a Stocks-only section");
                    try {
                        scrollToVisible(stocksOnlyAnchor, "a Stocks-only section");
                    } catch (RuntimeException notFound) {
                        throw new RuntimeException("Stocks tab did not open: no Stocks-only section found after tapping the tab. "
                                + "Tab row: " + describeTabRow() + " Visible: " + describeVisibleDescs(), notFound);
                    }
                }
            }
        }

        if (isNoStocksState()) {
            throw new SkipException("No stocks for investor "
                    + ConfigReader.getOptional(STOCKS_INVESTOR_KEY, "(paStocksInvestorName not set)"));
        }
        ReportLogger.pass("Stocks tab verified (" + (readSelectedInnerTab() != null ? "tab selected state" : "Stocks-only section")
                + "); " + expectedTopName);
    }

    /**
     * The Stocks tab of an investor without stocks shows the Import screen. That is a data state, not a failure of the
     * tab: skip the case. Nothing on the Import screen is ever tapped (no Import, no Update).
     */
    private void failIfStocksImportScreen(String tabName) {
        if (STOCKS_TAB_NAME.equals(tabName) && isImportStocksScreenVisible()
                && !waitUntil(() -> !isImportStocksScreenVisible(), Duration.ofSeconds(2))) {
            throw new SkipException("No stocks for investor " + ConfigReader.getOptional(STOCKS_INVESTOR_KEY, "(paStocksInvestorName not set)"));
        }
    }

    /** Labels of the Import Stocks empty state ("Import your stocks", Account Aggregator import form). */
    private static final List<String> IMPORT_STOCKS_LABELS =
            List.of("Import your stocks", "Account Aggregator", "Enter PAN", "Enter Mobile", "View other methods");

    /**
     * The Import Stocks empty state is on screen. Only DISPLAYED nodes count: the page source can also hold
     * pre-built, off-screen pages, which made the old text-in-page-source check report an import screen on the Funds tab.
     */
    private boolean isImportStocksScreenVisible() {
        for (String label : IMPORT_STOCKS_LABELS) {
            if (isElementVisible(byDesc(label))
                    || isElementVisible(AppiumBy.androidUIAutomator("new UiSelector().textContains(\"" + label + "\")"))) {
                return true;
            }
        }
        return false;
    }

private void normalizeTabToTopStrict(By topMarkerLocator, String topMarkerName) {
        bringCurrentTabToRealTop(topMarkerLocator, topMarkerName);
    }

private void ensurePortfolioHeaderVisibleForInvestorDropdown() {
    for (int attempt = 1; attempt <= 4; attempt++) {
        if (isPortfolioHeaderVisibleForDropdown()) {
            ReportLogger.pass("Portfolio Analysis header is visible for investor dropdown");
            return;
        }

        ReportLogger.step("Portfolio Analysis header not detected. Soft swipe-down attempt: " + attempt);
        swipeDownInsideContentArea();
        sleep(600);
    }

    /*
     * Do not fail here.
     * Header locator can be hidden/merged on Summary/Funds/Stocks,
     * but investor dropdown can still be opened from the top-right area.
     */
    ReportLogger.debug("Portfolio Analysis header not detected. Continuing with investor dropdown tap fallback.");
}
private boolean isPortfolioHeaderVisibleForDropdown() {
    try {
        List<WebElement> headers = driver.findElements(portfolioAnalysisHeader);

        for (WebElement header : headers) {
            try {
                if (!header.isDisplayed()) {
                    continue;
                }

                Rectangle rect = header.getRect();

                /*
                 * Relaxed range.
                 * Header can appear higher/lower depending on Summary/Funds/Stocks
                 * and emulator status bar.
                 */
                if (rect.getY() >= 80 && rect.getY() <= 520 && rect.getHeight() >= 30) {
                    return true;
                }

            } catch (Exception ignored) {
            }
        }

        /*
         * Fallback: if tabs are visible, Portfolio Analysis top area is usable.
         */
        return isElementVisible(summaryTab)
                || isElementVisible(fundsTab)
                || isElementVisible(stocksTab);

    } catch (Exception e) {
        return false;
    }
}

    private void recoverFromNestedPageIfTabsMissing() {
        if (isElementVisible(summaryTab) && isElementVisible(fundsTab) && isElementVisible(stocksTab)) {
            return;
        }

        ReportLogger.step("Tabs not visible. Trying top-left back to recover from nested page.");
        try {
            tapTopLeftBackButton("Recover from nested Portfolio Analysis page");
            waitUntil(() -> isElementVisible(summaryTab) && isElementVisible(fundsTab) && isElementVisible(stocksTab),
                    ExecutionProfile.shortWait());
        } catch (Exception ignored) {
        }
    }

    private void ensureExpandableSectionContentVisible(By sectionHeaderLocator, String expandedText, String sectionName) {
        if (isTextPresentOnCurrentScreen(expandedText)) {
            ReportLogger.pass(sectionName + " section content already visible");
            return;
        }
        for (int attempt = 1; attempt <= 2; attempt++) {
            ReportLogger.step(sectionName + " content not visible. Small scroll. Attempt: " + attempt);
            smallSwipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(expandedText), SWIPE_SETTLE);
            if (isTextPresentOnCurrentScreen(expandedText)) return;
        }
        tapRightSideOfSection(sectionHeaderLocator, sectionName + " right-side chevron tap");
        waitUntil(() -> isTextPresentOnCurrentScreen(expandedText), ExecutionProfile.shortWait());
        if (isTextPresentOnCurrentScreen(expandedText)) return;
        for (int attempt = 1; attempt <= 3; attempt++) {
            smallSwipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(expandedText), SWIPE_SETTLE);
            if (isTextPresentOnCurrentScreen(expandedText)) return;
        }
        throw new RuntimeException(sectionName + " expanded content not visible. Expected text: " + expandedText);
    }

    private void tapRightSideOfSection(By sectionLocator, String actionName) {
        WebElement section = wait.until(ExpectedConditions.visibilityOfElementLocated(sectionLocator));
        Rectangle rect = section.getRect();
        int x = 960;
        int y = rect.getY() + 45;
        if (y > 1550) {
            smallSwipeUpW3C(); sleep(700);
            section = wait.until(ExpectedConditions.visibilityOfElementLocated(sectionLocator));
            rect = section.getRect();
            y = rect.getY() + 45;
        }
        if (y > 1550) y = 1500;
        tapByCoordinate(x, y, actionName);
    }

    private void verifyTextPresentWithScroll(String text, String elementName) {
        String lastPageSource = "";

        for (int attempt = 1; attempt <= 7; attempt++) {
            if (isTextPresentOnCurrentScreen(text)) {
                reportVerifiedText("Verified text", elementName, text);
                return;
            }

            String currentPageSource = safePageSource();

            if (!currentPageSource.isEmpty() && currentPageSource.equals(lastPageSource)) {
                throw new RuntimeException(
                        elementName
                                + " not visible. Reached end. Expected text contains: "
                                + text
                );
            }

            lastPageSource = currentPageSource;

            ReportLogger.step(
                    "Scrolling down to find text"
                            + " | Label: "
                            + elementName
                            + " | Expected: "
                            + cleanTextForReport(text)
                            + " | Attempt: "
                            + attempt
            );

            swipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(text), SWIPE_SETTLE);
        }

        throw new RuntimeException(
                elementName
                        + " not visible after scrolling. Expected text contains: "
                        + text
        );
    }

    private void verifyTextPresentWithSmallScrollDown(String text, String elementName) {
        if (isTextPresentOnCurrentScreen(text)) {
            reportVerifiedText("Verified text", elementName, text);
            return;
        }

        for (int attempt = 1; attempt <= 4; attempt++) {
            ReportLogger.step(
                    "Small scroll down to find text"
                            + " | Label: "
                            + elementName
                            + " | Expected: "
                            + cleanTextForReport(text)
                            + " | Attempt: "
                            + attempt
            );

            smallSwipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(text), SWIPE_SETTLE);

            if (isTextPresentOnCurrentScreen(text)) {
                reportVerifiedText("Verified text after small scroll", elementName, text);
                return;
            }
        }

        throw new RuntimeException(
                elementName
                        + " text not present after small scroll. Expected text contains: "
                        + text
        );
    }

    private void verifyTextPresentWithDeepScrollDown(String text, String elementName) {
        if (isTextPresentOnCurrentScreen(text)) {
            reportVerifiedText("Verified text", elementName, text);
            return;
        }

        for (int attempt = 1; attempt <= 12; attempt++) {
            ReportLogger.step(
                    "Deep scroll down to find text"
                            + " | Label: "
                            + elementName
                            + " | Expected: "
                            + cleanTextForReport(text)
                            + " | Attempt: "
                            + attempt
            );

            smallSwipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(text), SWIPE_SETTLE);

            if (isTextPresentOnCurrentScreen(text)) {
                reportVerifiedText("Verified text after deep scroll", elementName, text);
                return;
            }
        }

        throw new RuntimeException(
                elementName
                        + " text not present after deep scroll. Expected text contains: "
                        + text
        );
    }
    private void verifyTextPresentOnCurrentScreen(String text, String elementName) {
        if (isTextPresentOnCurrentScreen(text)) {
            reportVerifiedText("Verified text on current screen", elementName, text);
            return;
        }

        throw new RuntimeException(
                elementName
                        + " text not present on current screen. Expected text contains: "
                        + text
        );
    }
    
    private void reportVerifiedText(String logPrefix, String elementName, String expectedText) {
        ReportLogger.pass(
                logPrefix
                        + " | Label: "
                        + elementName
                        + " | Expected/Matched Text: "
                        + cleanTextForReport(expectedText)
        );
    }

    private String cleanTextForReport(String text) {
        if (text == null) {
            return "";
        }

        return text
                .replace("\n", " ")
                .replace("\r", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
    private boolean isTextPresentOnCurrentScreen(String text) {
        if (isElementVisible(byDesc(text))) return true;
        String pageSource = safePageSource();
        return pageSource != null && pageSource.contains(text);
    }

    private String safePageSource() {
        try {
            String source = driver.getPageSource();
            return source == null ? "" : source;
        } catch (Exception e) {
            return "";
        }
    }

    private void verifyDynamicBenchmarkComparisonMessage(String label) {
        String regex = "(?i).*(beat|beaten|failed\\s+to\\s+beat).*BSE\\s+Sensex\\s+TRI.*";

        if (isRegexPresentOnCurrentScreen(regex)) {
            ReportLogger.pass("Verified: " + label);
            return;
        }

        for (int attempt = 1; attempt <= 3; attempt++) {
            smallSwipeUpW3C();
            waitUntil(() -> isRegexPresentOnCurrentScreen(regex), SWIPE_SETTLE);
            if (isRegexPresentOnCurrentScreen(regex)) {
                ReportLogger.pass("Verified after small scroll: " + label);
                return;
            }
        }

        throw new RuntimeException(label + " not found for the selected investor");
    }

    private boolean tryFindTextWithSmallScrollDown(String text, String elementName, int maxAttempts) {
        if (isTextPresentOnCurrentScreen(text)) {
            reportVerifiedText("Verified text", elementName, text);
            return true;
        }

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            ReportLogger.step(
                    "Small scroll down to find optional live text"
                            + " | Label: " + elementName
                            + " | Expected: " + cleanTextForReport(text)
                            + " | Attempt: " + attempt
            );
            smallSwipeUpW3C();
            waitUntil(() -> isTextPresentOnCurrentScreen(text), SWIPE_SETTLE);
            if (isTextPresentOnCurrentScreen(text)) {
                reportVerifiedText("Verified live text after small scroll", elementName, text);
                return true;
            }
        }
        return false;
    }

    private int extractFundCount(String heading) {
        if (heading == null) {
            return -1;
        }
        Matcher matcher = Pattern.compile("(?i)\\b(\\d+)\\s+Funds?\\b").matcher(heading);
        if (!matcher.find()) {
            return -1;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void validateAndLogLiveFundActionHeading(String heading, String cardType) {
        int liveCount = extractFundCount(heading);
        if (liveCount < 1) {
            throw new RuntimeException(
                    "Dynamic " + cardType + " action card was found, but its live fund count was invalid. Heading: " + heading
            );
        }
        ReportLogger.pass(
                "Captured live " + cardType + " fund count: " + liveCount + " | Heading: " + heading
        );
    }

    private String getFirstVisibleLabel(By locator) {
        try {
            for (WebElement element : driver.findElements(locator)) {
                try {
                    if (!element.isDisplayed()) {
                        continue;
                    }
                    String description = element.getAttribute("content-desc");
                    if (description != null && !description.trim().isEmpty()) {
                        return cleanTextForReport(description);
                    }
                    String text = element.getText();
                    if (text != null && !text.trim().isEmpty()) {
                        return cleanTextForReport(text);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private void logLiveMoreCountsOnCurrentScreen(String sectionName) {
        List<String> matches = findLabelsMatching(
                getCurrentScreenLabels(),
                "^\\+\\d+\\s+more$"
        );
        if (!matches.isEmpty()) {
            ReportLogger.step(sectionName + " live collapsed counts: " + String.join(" | ", matches));
        }
    }

    private List<String> findRegexLabelsWithBoundedScroll(String regex, int maxSmallSwipes) {
        LinkedHashSet<String> matches = new LinkedHashSet<>();
        Pattern pattern = Pattern.compile(regex);

        for (int attempt = 0; attempt <= maxSmallSwipes; attempt++) {
            for (String label : getCurrentScreenLabels()) {
                if (pattern.matcher(label).find()) {
                    matches.add(cleanTextForReport(label));
                }
            }

            if (attempt == maxSmallSwipes) {
                break;
            }
            smallSwipeUpW3C();
            sleep(550);
        }

        return new ArrayList<>(matches);
    }

    private Set<String> collectLabelsFromCurrentPositionDown(String sectionName, int maxSwipes) {
        LinkedHashSet<String> labels = new LinkedHashSet<>();
        int unchangedAfterSwipe = 0;

        for (int pageIndex = 0; pageIndex <= maxSwipes; pageIndex++) {
            String currentPageSource = safePageSource();
            labels.addAll(extractLabelsFromPageSource(currentPageSource));

            if (pageIndex == maxSwipes) {
                break;
            }

            swipeUpW3C();
            sleep(600);

            String afterSwipeSource = safePageSource();
            labels.addAll(extractLabelsFromPageSource(afterSwipeSource));

            if (!afterSwipeSource.isEmpty() && afterSwipeSource.equals(currentPageSource)) {
                unchangedAfterSwipe++;
                if (unchangedAfterSwipe >= 2) {
                    break;
                }
            } else {
                unchangedAfterSwipe = 0;
            }
        }

        ReportLogger.step(sectionName + " scan captured " + labels.size() + " unique live labels");
        return labels;
    }

    private Set<String> collectLabelsAcrossCurrentScrollablePage(String pageName, int maxSwipes) {
        resetAnyScrollableToBeginning(pageName);
        sleep(600);

        LinkedHashSet<String> labels = new LinkedHashSet<>();
        String previousPageSource = "";
        int unchangedAfterSwipe = 0;

        for (int pageIndex = 0; pageIndex <= maxSwipes; pageIndex++) {
            String currentPageSource = safePageSource();
            labels.addAll(extractLabelsFromPageSource(currentPageSource));

            if (pageIndex == maxSwipes) {
                break;
            }

            swipeUpW3C();
            sleep(600);

            String afterSwipeSource = safePageSource();
            labels.addAll(extractLabelsFromPageSource(afterSwipeSource));

            if (!afterSwipeSource.isEmpty() && afterSwipeSource.equals(currentPageSource)) {
                unchangedAfterSwipe++;
                if (unchangedAfterSwipe >= 2) {
                    break;
                }
            } else {
                unchangedAfterSwipe = 0;
            }

            previousPageSource = afterSwipeSource;
        }

        ReportLogger.step(pageName + " live scan captured " + labels.size() + " unique accessibility/text labels");
        return labels;
    }

    private void resetAnyScrollableToBeginning(String pageName) {
        Exception lastError = null;

        String[] selectors = {
                "new UiScrollable(new UiSelector().className(\"android.widget.ScrollView\")).scrollToBeginning(30)",
                "new UiScrollable(new UiSelector().scrollable(true)).scrollToBeginning(30)"
        };

        for (String selector : selectors) {
            try {
                driver.findElement(AppiumBy.androidUIAutomator(selector));
                ReportLogger.step(pageName + " reset to beginning using UiScrollable");
                return;
            } catch (Exception e) {
                lastError = e;
            }
        }

        /*
         * Bounded gesture fallback for RecyclerView/custom scroll containers.
         * It never refreshes/restarts the app and stops once two swipes no longer
         * change the accessibility tree.
         */
        String previousPageSource = safePageSource();
        int unchangedAfterSwipe = 0;
        for (int attempt = 1; attempt <= 6; attempt++) {
            swipeDownInsideContentArea();
            sleep(500);
            String currentPageSource = safePageSource();
            if (!currentPageSource.isEmpty() && currentPageSource.equals(previousPageSource)) {
                unchangedAfterSwipe++;
                if (unchangedAfterSwipe >= 2) {
                    ReportLogger.step(pageName + " reset to beginning using bounded swipe fallback");
                    return;
                }
            } else {
                unchangedAfterSwipe = 0;
            }
            previousPageSource = currentPageSource;
        }

        ReportLogger.debug(
                pageName + " top reset fallback completed without exact end confirmation"
                        + (lastError == null ? "" : ": " + cleanError(lastError.getMessage()))
        );
    }

    private Set<String> getCurrentScreenLabels() {
        return extractLabelsFromPageSource(safePageSource());
    }

    private Set<String> extractLabelsFromPageSource(String pageSource) {
        LinkedHashSet<String> labels = new LinkedHashSet<>();
        if (pageSource == null || pageSource.isEmpty()) {
            return labels;
        }

        Matcher matcher = Pattern.compile("(?:content-desc|text)=\\\"([^\\\"]+)\\\"").matcher(pageSource);
        while (matcher.find()) {
            String label = decodeXmlText(matcher.group(1));
            label = cleanTextForReport(label);
            if (!label.isEmpty()) {
                labels.add(label);
            }
        }
        return labels;
    }

    private String decodeXmlText(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("&#10;", " ")
                .replace("&#xA;", " ");
    }

    private boolean isRegexPresentOnCurrentScreen(String regex) {
        Pattern pattern = Pattern.compile(regex);
        for (String label : getCurrentScreenLabels()) {
            if (pattern.matcher(label).find()) {
                return true;
            }
        }
        return false;
    }

    private List<String> findLabelsMatching(Set<String> labels, String regex) {
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        LinkedHashSet<String> matches = new LinkedHashSet<>();
        for (String label : labels) {
            if (label != null && pattern.matcher(label.trim()).find()) {
                matches.add(cleanTextForReport(label));
            }
        }
        return new ArrayList<>(matches);
    }

    private boolean containsLabel(Set<String> labels, String expectedToken) {
        String normalizedToken = expectedToken == null ? "" : expectedToken.trim().toLowerCase();
        for (String label : labels) {
            if (label != null && label.toLowerCase().contains(normalizedToken)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsExactOrTokenLabel(Set<String> labels, String expected) {
        String normalizedExpected = expected == null ? "" : expected.trim().toLowerCase();
        for (String label : labels) {
            if (label == null) {
                continue;
            }
            String normalized = label.trim().toLowerCase();
            if (normalized.equals(normalizedExpected)
                    || normalized.startsWith(normalizedExpected + " ")
                    || normalized.endsWith(" " + normalizedExpected)) {
                return true;
            }
        }
        return false;
    }

    private void requireLabelContains(Set<String> labels, String expectedToken, String elementName) {
        if (containsLabel(labels, expectedToken)) {
            ReportLogger.pass("Verified live label: " + elementName + " | Matched: " + expectedToken);
            return;
        }
        throw new RuntimeException(elementName + " not found in bounded live page scan. Expected token: " + expectedToken);
    }

    private List<String> extractLikelyFundLabels(Set<String> labels) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String label : labels) {
            if (label == null) {
                continue;
            }
            String cleaned = cleanTextForReport(label);
            String lower = cleaned.toLowerCase();

            if (cleaned.length() < 4 || cleaned.length() > 100) {
                continue;
            }
            if (lower.contains("loan against mutual fund")
                    || lower.contains("redeemable")
                    || lower.contains("estimated exit load")
                    || lower.equals("funds")
                    || lower.contains("portfolio analysis")
                    || lower.contains("need quick cash")
                    || lower.equals("sell")
                    || lower.equals("locked in")) {
                continue;
            }

            boolean looksLikeFund = lower.contains(" fund")
                    || lower.contains("reg-g")
                    || lower.contains("dir-g")
                    || lower.contains("direct-g")
                    || lower.contains("idcw")
                    || lower.contains("elss")
                    || lower.contains("flexicap")
                    || lower.contains("midcap")
                    || lower.contains("large cap")
                    || lower.contains("small cap");

            if (looksLikeFund) {
                result.add(cleaned);
            }
        }
        return new ArrayList<>(result);
    }

    private List<String> extractLikelyStockLabels(Set<String> labels) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        String investorFirstName = optionalStocksInvestorFirstName().toLowerCase(java.util.Locale.ROOT);
        for (String label : labels) {
            if (label == null) {
                continue;
            }

            String cleaned = cleanTextForReport(label);
            String lower = cleaned.toLowerCase();

            if (cleaned.length() < 2 || cleaned.length() > 90) {
                continue;
            }
            if (!cleaned.matches(".*[A-Za-z].*")) {
                continue;
            }
            if (cleaned.matches(".*\\d.*")) {
                continue;
            }
            if (lower.contains("portfolio analysis")
                    || lower.equals("summary")
                    || lower.equals("funds")
                    || lower.equals("stocks")
                    || lower.equals("liquidity")
                    || lower.contains("need cash")
                    || lower.contains("sellable in")
                    || lower.equals("more")
                    || lower.equals("sell")
                    || (!investorFirstName.isEmpty() && lower.contains(investorFirstName))
                    || lower.contains("investor")
                    || lower.contains("market")
                    || lower.contains("return")
                    || lower.equals("back")
                    || lower.equals("close")
                    || lower.equals("done")
                    || lower.equals("total")
                    || lower.equals("amount")
                    || lower.equals("price")
                    || lower.equals("quantity")
                    || lower.equals("shares")
                    || lower.equals("share")
                    || lower.equals("current value")) {
                continue;
            }

            boolean titleLike = Character.isUpperCase(cleaned.charAt(0))
                    && (cleaned.contains(" ") || cleaned.matches("[A-Z][A-Za-z.&-]{2,30}"));

            if (titleLike) {
                result.add(cleaned);
            }
        }
        return new ArrayList<>(result);
    }

    private void logCapturedRows(String label, List<String> rows) {
        if (rows == null || rows.isEmpty()) {
            ReportLogger.debug(label + ": none captured");
            return;
        }

        int limit = Math.min(rows.size(), 12);
        List<String> sample = rows.subList(0, limit);
        ReportLogger.pass(
                label + " captured dynamically | Count=" + rows.size()
                        + " | Sample=" + String.join(" | ", sample)
        );
    }

    private void tapNearestMoreBelow(By sectionLocator, String actionName) {
        WebElement section = wait.until(ExpectedConditions.visibilityOfElementLocated(sectionLocator));
        Rectangle sectionRect = section.getRect();
        List<WebElement> moreButtons = driver.findElements(moreButton);
        List<WebElement> candidates = new ArrayList<>();
        for (WebElement more : moreButtons) {
            try {
                if (!more.isDisplayed() || !more.isEnabled()) continue;
                Rectangle rect = more.getRect();
                if (rect.getY() >= sectionRect.getY() - 120 && rect.getY() <= sectionRect.getY() + 300) candidates.add(more);
            } catch (Exception ignored) {}
        }
        candidates.sort(Comparator.comparingInt(e -> Math.abs(e.getRect().getY() - sectionRect.getY())));
        if (!candidates.isEmpty()) {
            tapElementCenter(candidates.get(0));
            ReportLogger.step(actionName + " clicked");
            return;
        }
        tapByCoordinate(960, sectionRect.getY() + Math.max(35, sectionRect.getHeight() / 2), actionName + " coordinate fallback");
    }

    private void tapMoreBesideSection(By sectionLocator, String actionName) {
        WebElement section = wait.until(ExpectedConditions.visibilityOfElementLocated(sectionLocator));
        Rectangle sectionRect = section.getRect();
        List<WebElement> moreButtons = driver.findElements(moreButton);
        List<WebElement> candidates = new ArrayList<>();
        for (WebElement more : moreButtons) {
            try {
                if (!more.isDisplayed() || !more.isEnabled()) continue;
                Rectangle moreRect = more.getRect();
                boolean sameHeadingRow = moreRect.getY() >= sectionRect.getY() - 90 && moreRect.getY() <= sectionRect.getY() + 120;
                if (sameHeadingRow) candidates.add(more);
            } catch (Exception ignored) {}
        }
        candidates.sort(Comparator.comparingInt(e -> Math.abs(e.getRect().getY() - sectionRect.getY())));
        if (!candidates.isEmpty()) {
            tapElementCenter(candidates.get(0));
            ReportLogger.step(actionName + " clicked using More locator");
            return;
        }
        tapByCoordinate(960, sectionRect.getY() + Math.max(30, sectionRect.getHeight() / 2), actionName + " coordinate fallback");
    }

    /**
     * Taps the named investor's row in the open Choose Investor sheet. The list scrolls, so a row below the fold is not
     * displayed: scroll the sheet (bounded) until the row shows. Only rows below the sheet title count (the header may
     * show the same name). Fails with the investor names that were seen when the name is not in the sheet.
     */
    private void selectInvestorInSheet(String investorName) {
        final int maxScrolls = 4;
        By rowLocator = investorRowByName(investorName);
        Set<String> seen = new LinkedHashSet<>();
        for (int scrolls = 0; scrolls <= maxScrolls; scrolls++) {
            collectInvestorNamesInSheet(seen);
            WebElement row = findInvestorSheetRow(rowLocator);
            if (row != null) {
                guardAgainstForbiddenTap(row, investorName + " investor row");
                tapElementCenter(row);
                ReportLogger.step(investorName + " investor row clicked");
                return;
            }
            if (scrolls == maxScrolls) {
                break;
            }
            ReportLogger.step(investorName + " not visible in the investor sheet. Scrolling the sheet. Attempt: " + (scrolls + 1));
            swipeInvestorSheetUp();
            waitUntil(() -> findInvestorSheetRow(rowLocator) != null, SWIPE_SETTLE);
        }
        ReportLogger.step("Investors seen in the Choose Investor sheet: " + (seen.isEmpty() ? "(none recognised)" : seen));
        throw new RuntimeException("Investor '" + investorName + "' (config key " + STOCKS_INVESTOR_KEY
                + ") is not in the Choose Investor sheet after scrolling it. Investors seen: "
                + (seen.isEmpty() ? "(none recognised)" : seen));
    }

    /** The displayed investor row for the locator that lies below the "Choose Investor" title; null if there is none. */
    private WebElement findInvestorSheetRow(By rowLocator) {
        try {
            int minY = 0;
            for (WebElement title : driver.findElements(chooseInvestorSheet)) {
                if (title.isDisplayed()) {
                    Rectangle rect = title.getRect();
                    minY = rect.getY() + rect.getHeight();
                    break;
                }
            }
            for (WebElement row : driver.findElements(rowLocator)) {
                if (row.isDisplayed() && row.getRect().getY() >= minY) {
                    return row;
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            return null; // the caller polls again
        }
        return null;
    }

    /** Adds the investor names currently in the sheet ("<name> (<PAN>)" labels, PAN stripped) to {@code seen}. */
    private void collectInvestorNamesInSheet(Set<String> seen) {
        for (String label : extractLabelsFromPageSource(safePageSource())) {
            if (label == null || !PAN_IN_LABEL.matcher(label).find()) {
                continue;
            }
            String name = normalizeSpaces(PAN_IN_LABEL.matcher(label).replaceAll(" "));
            if (!name.isEmpty()) {
                seen.add(name);
            }
        }
    }

    /** Drags inside the investor list (lower part of the sheet) upwards so rows below the fold scroll into view. */
    private void swipeInvestorSheetUp() {
        try {
            Dimension window = driver.manage().window().getSize();
            int x = window.getWidth() / 2;
            int startY = (int) (window.getHeight() * 0.80);
            int endY = (int) (window.getHeight() * 0.62);
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);
            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(500), PointerInput.Origin.viewport(), x, endY));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(swipe));
        } catch (WebDriverException e) {
            throw new RuntimeException("Investor sheet swipe failed: " + cleanError(e.getMessage()), e);
        }
    }

    private boolean tapIfVisible(By locator, String elementName) {
        try {
            List<WebElement> elements = driver.findElements(locator);
            for (WebElement element : elements) {
                try {
                    if (element.isDisplayed() && element.isEnabled()) {
                        guardAgainstForbiddenTap(element, elementName);
                        tapElementCenter(element);
                        ReportLogger.step(elementName + " clicked");
                        return true;
                    }
                } catch (Exception ignored) {}
            }
            return false;
        } catch (Exception e) {
            ReportLogger.debug(elementName + " tap skipped: " + cleanError(e.getMessage()));
            return false;
        }
    }

    private void tap(By locator, String elementName) {
        try {
            // Flutter nodes often report clickable=false, so elementToBeClickable would always wait the full timeout.
            // Wait for the node to be visible, then click it (W3C tap at its centre as the fallback).
            WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
            guardAgainstForbiddenTap(element, elementName);
            clickWithCentreFallback(element, elementName);
            ReportLogger.step(elementName + " clicked");
        } catch (Exception e) {
            throw new RuntimeException("Failed to tap " + elementName + ": " + cleanError(e.getMessage()), e);
        }
    }

    /** element.click(); when the node refuses it, tap at the node's own centre by gesture. */
    private void clickWithCentreFallback(WebElement element, String elementName) {
        try {
            element.click();
            sleep(250);
        } catch (ElementNotInteractableException refused) {
            ReportLogger.debug(elementName + " click refused (" + cleanError(refused.getMessage()) + "); tapping its centre");
            tapElementCenter(element);
        }
    }

    /** Short, bounded check that a static label is on screen (the 30 s waitForVisible is for slow navigation). */
    private void verifyPlaceholderVisible(By locator, String elementName) {
        if (!waitUntil(() -> isElementVisible(locator), Duration.ofSeconds(5))) {
            throw new RuntimeException(elementName + " placeholder not visible");
        }
        ReportLogger.pass("Verified: " + elementName);
    }

    private void waitForVisible(By locator, String elementName) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        ReportLogger.pass("Verified: " + elementName);
    }

    private boolean isElementVisible(By locator) {
        try {
            List<WebElement> elements = driver.findElements(locator);
            for (WebElement element : elements) {
                try {
                    if (element.isDisplayed()) return true;
                } catch (Exception ignored) {}
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private void tapByCoordinate(int x, int y, String stepName) {
        guardAgainstForbiddenTap(null, stepName);
        Map<String, Object> params = new HashMap<>();
        params.put("x", x);
        params.put("y", y);
        driver.executeScript("mobile: clickGesture", params);
        ReportLogger.step(stepName + " tapped at x=" + x + ", y=" + y);
        sleep(250);
    }

    private void tapElementCenter(WebElement element) {
        guardAgainstForbiddenTap(element, null);
        Rectangle rect = element.getRect();
        Map<String, Object> params = new HashMap<>();
        params.put("x", rect.getX() + rect.getWidth() / 2);
        params.put("y", rect.getY() + rect.getHeight() / 2);
        driver.executeScript("mobile: clickGesture", params);
        sleep(250);
    }

    private void tapElementByPercent(WebElement element, double xPercent, double yPercent) {
        guardAgainstForbiddenTap(element, null);
        Rectangle rect = element.getRect();
        Map<String, Object> params = new HashMap<>();
        params.put("x", rect.getX() + (int) (rect.getWidth() * xPercent));
        params.put("y", rect.getY() + (int) (rect.getHeight() * yPercent));
        driver.executeScript("mobile: clickGesture", params);
        sleep(250);
    }

    private void swipeUpW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);
            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 1650));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(650), PointerInput.Origin.viewport(), 540, 700));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(swipe));
        } catch (Exception e) {
            throw new RuntimeException("W3C swipe up failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void strongSwipeDownW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            /*
             * Strong swipe-down inside app content area.
             * This is used only after tapping a tab to bring its scroll view to TOP.
             */
            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 780));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(750), PointerInput.Origin.viewport(), 540, 1820));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(swipe));
        } catch (Exception e) {
            throw new RuntimeException("Strong W3C swipe down failed: " + cleanError(e.getMessage()), e);
        }
    }

    
private void scrollCurrentScrollViewToBeginning(String pageName) {
        resetAnyScrollableToBeginning(pageName);

        if (!isPortfolioHeaderVisibleForDropdown()) {
            ReportLogger.step(pageName + " header not visible after top reset. One safe content swipe-down fallback.");
            swipeDownInsideContentArea();
            sleep(600);
        }
    }


private void swipeDownInsideContentArea() {
        /*
         * Finger moves down; content moves down, revealing content above/current top.
         * Start below sticky tabs and end above Android navigation bar.
         */
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 820));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(650), PointerInput.Origin.viewport(), 540, 1680));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception firstError) {
            try {
                Map<String, Object> params = new HashMap<>();
                params.put("left", 40);
                params.put("top", 360);
                params.put("width", 1000);
                params.put("height", 1450);
                params.put("direction", "down");
                params.put("percent", 0.85);
                driver.executeScript("mobile: scrollGesture", params);
            } catch (Exception secondError) {
                throw new RuntimeException("Swipe down to real top failed: " + cleanError(secondError.getMessage()), secondError);
            }
        }
    }

    private void scrollDownToTopGesture() {
        swipeDownInsideContentArea();
    }


private void swipeDownW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            /*
             * Finger moves down; content moves back toward the top.
             * Start below tabs to avoid notification shade and avoid strong pull-to-refresh.
             */
            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 760));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(550), PointerInput.Origin.viewport(), 540, 1500));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception e) {
            throw new RuntimeException("W3C swipe down failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void smallSwipeUpW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);
            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 1380));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(400), PointerInput.Origin.viewport(), 540, 1120));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(swipe));
        } catch (Exception e) {
            throw new RuntimeException("Small W3C swipe up failed: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * Android back through the app-exit guard: never pressed at the module root, waits for the screen to change, and an
     * app exit is recovered (app activated again, module reopened from Hub). Inside this module back is a
     * navigation step, so {@code back} (not {@code backLeavingModule}) is the right call.
     */
    private void pressBackSafely(String purpose) {
        try {
            backGuard.back(purpose);
        } catch (WebDriverException e) {
            ReportLogger.debug("Android BACK skipped: " + cleanError(e.getMessage()));
        }
    }

    /**
     * Back from a nested page: the "Go back" Button when it is on screen, otherwise the device back through the app-exit
     * guard. No coordinates and no positional selectors.
     */
    private void tapTopLeftBackButton(String actionName) {
        try {
            for (WebElement back : driver.findElements(goBackButton)) {
                if (back.isDisplayed()) {
                    guardAgainstForbiddenTap(back, actionName);
                    tapElementCenter(back);
                    ReportLogger.step(actionName + " clicked using the 'Go back' button");
                    return;
                }
            }
        } catch (StaleElementReferenceException staleNode) {
            ReportLogger.debug(actionName + ": 'Go back' node went stale; using the device back");
        }
        ReportLogger.step(actionName + ": no 'Go back' button on screen; device back through the app-exit guard");
        pressBackSafely(actionName);
    }

    /** Guard: refuses to tap a real transaction/account-change action (exact desc, text or label, ignoring case). */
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
                        + "\" - it is a real transaction/account action and automation must only check that it is visible");
            }
        }
    }

    private String normalizeSpaces(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    /** Explicit wait for a condition; false on timeout (the caller or the checks that follow decide). */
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

    /** Module root (header and tabs) is showing again, for example after a toolbar back from a detail page. */
    private void waitForModuleRoot() {
        waitUntil(this::isModuleScreenVisible, ExecutionProfile.shortWait());
    }

    /** A detail page opened from the module root: the Summary/Funds/Stocks tabs are no longer shown. */
    private void waitForNestedPageOpened() {
        if (!waitUntil(() -> !isModuleScreenVisible(), ExecutionProfile.shortWait())) {
            ReportLogger.debug("Portfolio Analysis tabs are still shown after opening the detail page; the checks that follow decide");
        }
    }

    /** After a tab tap or a scroll reset: the tab's top marker or the Import screen (the two outcomes the caller handles). */
    private void waitForTabContentOrImportScreen(By expectedTopMarker) {
        waitUntil(() -> isElementVisible(expectedTopMarker) || isImportStocksScreenVisible(), TAB_SWITCH_SETTLE);
    }

    /** After picking an investor: the sheet is closed and the investor's name is shown. The checks that follow decide. */
    private void waitForInvestorSwitched(String nameHint) {
        if (!waitUntil(() -> !isInvestorDropdownOpen() && isTextPresentOnCurrentScreen(nameHint), ExecutionProfile.shortWait())) {
            ReportLogger.debug("Investor sheet still open or '" + nameHint + "' not shown yet; the checks that follow decide");
        }
    }

    private void captureScreenshotAndAttach(String screenshotName) {
        try {
            if (driver == null || driver.getSessionId() == null) return;
            String safeName = screenshotName.replaceAll("[^a-zA-Z0-9._-]", "_") + "_" + System.currentTimeMillis() + ".png";
            Path screenshotDir = Paths.get(System.getProperty("user.dir"), "test-output", "ExtentReports", "screenshots");
            Files.createDirectories(screenshotDir);
            File sourceFile = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            Path destinationPath = screenshotDir.resolve(safeName);
            Files.copy(sourceFile.toPath(), destinationPath, StandardCopyOption.REPLACE_EXISTING);
            String absolutePath = destinationPath.toFile().getAbsolutePath();
            if (ExtentTestManager.getTest() != null) {
                ExtentTestManager.getTest().addScreenCaptureFromPath(absolutePath, screenshotName);
                ReportLogger.step("Failure screenshot attached: " + absolutePath);
            }
        } catch (Exception e) {
            ReportLogger.debug("Screenshot capture failed: " + cleanError(e.getMessage()));
        }
    }

    private By byDesc(String text) {
        return AppiumBy.androidUIAutomator("new UiSelector().descriptionContains(\"" + text + "\")");
    }

    private String cleanError(String message) {
        if (message == null) return "";
        int buildInfoIndex = message.indexOf("Build info:");
        if (buildInfoIndex > 0) return message.substring(0, buildInfoIndex).trim();
        int driverInfoIndex = message.indexOf("Driver info:");
        if (driverInfoIndex > 0) return message.substring(0, driverInfoIndex).trim();
        return message.trim();
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrupted", e);
        }
    }
}