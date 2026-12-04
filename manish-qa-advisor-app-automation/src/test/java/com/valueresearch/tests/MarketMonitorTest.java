package com.valueresearch.tests;

import com.aventstack.extentreports.Status;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.MarketMonitorPage;
import com.valueresearch.utils.ModuleScreenKeeper;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Locale;

/**
 * VRSA Market Monitor automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * Market Monitor is opened from the Hub "Stocks" section tile ("Open Market Monitor screen"). Every case opens it
 * in its own precondition: the open page is reused when its anchor ('Market Monitor' + 'Go back') is visible,
 * otherwise the case goes Hub -> tile. No case depends on another one having passed.
 */
public class MarketMonitorTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private final ModuleScreenKeeper marketMonitorScreen =
            new ModuleScreenKeeper(() -> new MarketMonitorPage(driver).isModuleScreenVisible());

    private AdvisorAccountSession accountSession;
    private MarketMonitorPage marketMonitorPage;
    private Throwable setupFailure;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
        marketMonitorScreen.markClosed();
    }

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen and logs in with
     * password when required. Nothing is navigated here and nothing is thrown: a preparation failure is remembered and
     * reported by the case itself (see requireSetup), so one failing setup fails one case with a clear message instead of
     * skipping every later case as a configuration failure. Each case re-opens Market Monitor in its own precondition.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void setUpMarketMonitorPage(@Optional("PASSWORD") String loginMethod) {
        marketMonitorPage = null;
        setupFailure = null;
        AuthHelper.LoginMethod method;
        try {
            method = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD");
        }
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
            marketMonitorScreen.markClosed();
        }
        try {
            try {
                marketMonitorScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, marketMonitorScreen::shouldKeepScreen);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                marketMonitorScreen.markClosed();
                marketMonitorScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, marketMonitorScreen::shouldKeepScreen);
            }
            if (!marketMonitorScreen.wasKeptByLastPrepare()) {
                // prepare() ended on Hub: the module is closed.
                marketMonitorScreen.markClosed();
            }
            marketMonitorPage = new MarketMonitorPage(driver, accountSession);
        } catch (RuntimeException | AssertionError failure) {
            accountSession.invalidate();
            marketMonitorScreen.markClosed();
            setupFailure = failure;
        } finally {
            accountSession.restoreTimingSettings();
        }
    }

    /** Fails this case (and only this case) with a clear message when the account/app preparation failed. */
    private MarketMonitorPage requireSetup() {
        if (setupFailure != null) {
            throw new AssertionError("Account/app preparation failed before this case: "
                    + ReportLogger.summary(setupFailure), setupFailure);
        }
        return marketMonitorPage;
    }

    /**
     * Per-case precondition: reuses the open Market Monitor page, else Hub -> tile (see
     * MarketMonitorPage.openMarketMonitorFromHub). A failure fails this case only, with the page's message.
     */
    private MarketMonitorPage openMarketMonitor() {
        MarketMonitorPage page = requireSetup();
        page.openMarketMonitorFromHub();
        marketMonitorScreen.markOpened();
        return page;
    }

    @Test(priority = 1, alwaysRun = true, groups = {"market-monitor", "smoke"},
            description = "Open Market Monitor from Hub")
    public void MM_001_OpenMarketMonitorFromStocks() {
        startExtentCase(
                "MM_001",
                "Open Market Monitor from Hub",
                "From Hub open the Stocks section tile 'Open Market Monitor screen' and verify the Market Monitor page "
                        + "and its table structure load"
        );

        ReportLogger.step("Starting test case: MM_001 - Open Market Monitor from Hub");
        ReportLogger.step("Loaded Market Monitor page build: " + MarketMonitorPage.BUILD_VERSION);
        MarketMonitorPage page = openMarketMonitor();
        page.verifyMarketMonitorOpened();

        ReportLogger.pass("MM_001 - Market Monitor opened successfully");
        markExtentCasePassed("MM_001", "Open Market Monitor from Hub");
    }

    @Test(
            priority = 2,
            alwaysRun = true,
            groups = {"market-monitor", "smoke"},
            description = "Verify Market Monitor controls and table structure"
    )
    public void MM_002_VerifyMarketMonitorOverview() {
        startExtentCase(
                "MM_002",
                "Verify Market Monitor overview",
                "Validate the Market Monitor heading, market filters, period tabs, Index header, period headers and data rows"
        );

        ReportLogger.step("Starting test case: MM_002 - Verify Market Monitor overview");
        openMarketMonitor().verifyMarketMonitorOverview();

        ReportLogger.pass("MM_002 - Market Monitor overview validated successfully");
        markExtentCasePassed("MM_002", "Verify Market Monitor overview");
    }

    @Test(
            priority = 3,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify All market filter"
    )
    public void MM_003_VerifyAllMarketFilter() {
        startExtentCase(
                "MM_003",
                "Verify All market filter",
                "Tap All and validate that the dynamic Market Monitor table remains structurally valid"
        );

        ReportLogger.step("Starting test case: MM_003 - Verify All market filter");
        openMarketMonitor().verifyAllMarketFilter();

        ReportLogger.pass("MM_003 - All market filter validated successfully");
        markExtentCasePassed("MM_003", "Verify All market filter");
    }

    @Test(
            priority = 4,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Indian market filter"
    )
    public void MM_004_VerifyIndianMarketFilter() {
        startExtentCase(
                "MM_004",
                "Verify Indian market filter",
                "Tap Indian and validate live index rows and numeric return data without hardcoded values"
        );

        ReportLogger.step("Starting test case: MM_004 - Verify Indian market filter");
        openMarketMonitor().verifyIndianMarketFilter();

        ReportLogger.pass("MM_004 - Indian market filter validated successfully");
        markExtentCasePassed("MM_004", "Verify Indian market filter");
    }

    @Test(
            priority = 5,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Global market filter"
    )
    public void MM_005_VerifyGlobalMarketFilter() {
        startExtentCase(
                "MM_005",
                "Verify Global market filter",
                "Tap Global and validate live index rows and numeric return data without hardcoded values"
        );

        ReportLogger.step("Starting test case: MM_005 - Verify Global market filter");
        openMarketMonitor().verifyGlobalMarketFilter();

        ReportLogger.pass("MM_005 - Global market filter validated successfully");
        markExtentCasePassed("MM_005", "Verify Global market filter");
    }

    @Test(
            priority = 6,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Trailing period tab"
    )
    public void MM_006_VerifyTrailingPeriod() {
        startExtentCase(
                "MM_006",
                "Verify Trailing period tab",
                "Tap Trailing and validate trailing headers plus dynamic rows and return values"
        );

        ReportLogger.step("Starting test case: MM_006 - Verify Trailing period tab");
        openMarketMonitor().verifyTrailingPeriod();

        ReportLogger.pass("MM_006 - Trailing period validated successfully");
        markExtentCasePassed("MM_006", "Verify Trailing period tab");
    }

    @Test(
            priority = 7,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Annual period tab"
    )
    public void MM_007_VerifyAnnualPeriod() {
        startExtentCase(
                "MM_007",
                "Verify Annual period tab",
                "Tap Annual and validate dynamic annual table headers, index rows and return values"
        );

        ReportLogger.step("Starting test case: MM_007 - Verify Annual period tab");
        openMarketMonitor().verifyAnnualPeriod();

        ReportLogger.pass("MM_007 - Annual period validated successfully");
        markExtentCasePassed("MM_007", "Verify Annual period tab");
    }

    @Test(
            priority = 8,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Quarterly period tab"
    )
    public void MM_008_VerifyQuarterlyPeriod() {
        startExtentCase(
                "MM_008",
                "Verify Quarterly period tab",
                "Tap Quarterly and validate dynamic quarter/date headers, index rows and return values"
        );

        ReportLogger.step("Starting test case: MM_008 - Verify Quarterly period tab");
        openMarketMonitor().verifyQuarterlyPeriod();

        ReportLogger.pass("MM_008 - Quarterly period validated successfully");
        markExtentCasePassed("MM_008", "Verify Quarterly period tab");
    }

    @Test(
            priority = 9,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Monthly period tab"
    )
    public void MM_009_VerifyMonthlyPeriod() {
        startExtentCase(
                "MM_009",
                "Verify Monthly period tab",
                "Tap Monthly and validate dynamic month/date headers, index rows and return values"
        );

        ReportLogger.step("Starting test case: MM_009 - Verify Monthly period tab");
        openMarketMonitor().verifyMonthlyPeriod();

        ReportLogger.pass("MM_009 - Monthly period validated successfully");
        markExtentCasePassed("MM_009", "Verify Monthly period tab");
    }

    @Test(
            priority = 10,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Market Monitor vertical table scroll"
    )
    public void MM_010_VerifyMarketMonitorVerticalScroll() {
        startExtentCase(
                "MM_010",
                "Verify vertical table scroll",
                "Swipe vertically inside Market Monitor and verify that additional/different index rows become visible"
        );

        ReportLogger.step("Starting test case: MM_010 - Verify vertical table scroll");
        openMarketMonitor().verifyMarketMonitorVerticalScroll();

        ReportLogger.pass("MM_010 - Vertical table scrolling validated successfully");
        markExtentCasePassed("MM_010", "Verify vertical table scroll");
    }

    @Test(
            priority = 11,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify Market Monitor horizontal table scroll"
    )
    public void MM_011_VerifyMarketMonitorHorizontalScroll() {
        startExtentCase(
                "MM_011",
                "Verify horizontal table scroll",
                "Swipe horizontally inside the Market Monitor table and verify that columns or visible values change"
        );

        ReportLogger.step("Starting test case: MM_011 - Verify horizontal table scroll");
        openMarketMonitor().verifyMarketMonitorHorizontalScroll();

        ReportLogger.pass("MM_011 - Horizontal table scrolling validated successfully");
        markExtentCasePassed("MM_011", "Verify horizontal table scroll");
    }

    @Test(
            priority = 12,
            alwaysRun = true,
            groups = {"market-monitor", "regression"},
            description = "Verify all Market Monitor filter and period combinations"
    )
    public void MM_012_VerifyAllMarketAndPeriodCombinations() {
        startExtentCase(
                "MM_012",
                "Verify all filter/period combinations",
                "Validate All, Indian and Global against Trailing, Annual, Quarterly and Monthly using dynamic live data"
        );

        ReportLogger.step("Starting test case: MM_012 - Verify all filter/period combinations");
        openMarketMonitor().verifyAllMarketAndPeriodCombinations();

        ReportLogger.pass("MM_012 - All filter/period combinations validated successfully");
        markExtentCasePassed("MM_012", "Verify all filter/period combinations");
    }

    // =========================================================
    // EXTENT REPORT HELPERS
    // =========================================================

    private void startExtentCase(String caseId, String title, String validation) {
        ExtentTestManager.setTest(
                ExtentManager.getExtentReports().createTest(caseId + " - " + title)
        );

        ExtentTestManager.getTest().log(
                Status.INFO,
                "<b>Module:</b> Market Monitor<br>"
                        + "<b>Case ID:</b> " + caseId + "<br>"
                        + "<b>Scenario:</b> " + title + "<br>"
                        + "<b>Validation:</b> " + validation
        );
    }

    private void markExtentCasePassed(String caseId, String title) {
        try {
            if (ExtentTestManager.getTest() != null) {
                ExtentTestManager.getTest().pass(
                        "<span class='badge white-text green'>"
                                + caseId + " - " + title
                                + " completed successfully</span>"
                );
            }
        } catch (Exception ignored) {
            // Reporting must never affect test execution.
        }
    }
}