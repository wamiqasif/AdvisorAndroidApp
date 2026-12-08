package com.valueresearch.tests;

import com.aventstack.extentreports.Status;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.PortfolioAnalysisPage;
import com.valueresearch.utils.ModuleScreenKeeper;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.SkipException;
import org.testng.annotations.Test;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Locale;
import java.lang.reflect.Method;

/**
 * VRSA Portfolio Analysis automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * Every case has its own precondition and none depends on another case (no dependsOnMethods). @BeforeMethod
 * prepares the account session and re-opens Portfolio Analysis from Hub whenever the screen is not kept (the open
 * screen is reused only while its positive anchor, header plus Summary tab, is visible). Each case then selects the
 * tab and investor it needs with the existing page flows: Summary cases Manish Khatri, Funds cases Lalit Kumar Khatri,
 * Stocks cases the investor from config key paStocksInvestorName (an investor without stocks skips the stock-data cases). PA_SUM_001 opens the module itself.
 */
public class PortfolioAnalysisTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private final ModuleScreenKeeper portfolioAnalysisScreen =
            new ModuleScreenKeeper(() -> new PortfolioAnalysisPage(driver).isModuleScreenVisible());

    private AdvisorAccountSession accountSession;

    /** Set when set-up could not reach the module; the case then fails with this message instead of cascading skips. */
    private String setupFailure;

    /** Set once the configured Stocks investor is found to have no stocks (Import Stocks empty state); later PA_STK cases skip at once. */
    private String noStocksSkipReason;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
        noStocksSkipReason = null;
        portfolioAnalysisScreen.markClosed();
    }

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. The current Portfolio Analysis screen is kept only when the
     * verified session is still inside the module; otherwise it is re-opened from Hub.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void preparePortfolioAnalysisAccount(Method testMethod, @Optional("PASSWORD") String loginMethod) {
        setupFailure = null;
        AuthHelper.LoginMethod method;
        try {
            method = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD");
        }
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
            portfolioAnalysisScreen.markClosed();
        }
        try {
            try {
                portfolioAnalysisScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, portfolioAnalysisScreen::shouldKeepScreen);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                portfolioAnalysisScreen.markClosed();
                portfolioAnalysisScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, portfolioAnalysisScreen::shouldKeepScreen);
            }
        } catch (RuntimeException | AssertionError failure) {
            // A set-up failure must fail this one case, not skip the rest of the class (TestNG skips after a failed
            // configuration method). The next case starts from a fresh session check.
            accountSession.invalidate();
            portfolioAnalysisScreen.markClosed();
            recordSetupFailure(testMethod, failure);
        } finally {
            accountSession.restoreTimingSettings();
        }
        if (setupFailure == null && !portfolioAnalysisScreen.wasKeptByLastPrepare()) {
            // prepare() ended on Hub: PA_SUM_001 opens the module itself; every other case re-opens it here.
            portfolioAnalysisScreen.markClosed();
            if (!testMethod.getName().startsWith("PA_SUM_001_")) {
                try {
                    new PortfolioAnalysisPage(driver).openPortfolioAnalysisFromHub();
                    portfolioAnalysisScreen.markOpened();
                } catch (RuntimeException | AssertionError failure) {
                    accountSession.invalidate();
                    portfolioAnalysisScreen.markClosed();
                    recordSetupFailure(testMethod, failure);
                }
            }
        }
    }

    private void recordSetupFailure(Method testMethod, Throwable failure) {
        setupFailure = "Set-up before " + testMethod.getName() + " could not reach Portfolio Analysis: "
                + failure.getClass().getSimpleName() + ": " + failure.getMessage();
        ReportLogger.info(setupFailure);
    }

    @Test(priority = 1)
    public void PA_SUM_001_OpenPortfolioAnalysisSummaryFromHub() {
        createExtentTest("PA_SUM_001", "Open Portfolio Analysis Summary from Hub", "Validate Portfolio Analysis Summary page opens from Hub");
        ReportLogger.step("Starting test case: PA_SUM_001 - Open Portfolio Analysis Summary from Hub");
        PortfolioAnalysisPage page = new PortfolioAnalysisPage(driver);
        page.openPortfolioAnalysisFromHub();
        portfolioAnalysisScreen.markOpened();
        page.verifySummaryHeaderAndTabs();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_001 - Portfolio Analysis Summary opened successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_001");
    }

    @Test(priority = 2)
    public void PA_SUM_002_ChangeInvestorToManishKhatri() {
        createExtentTest("PA_SUM_002", "Change Investor to Manish Khatri", "Change investor from Summary page using same dropdown logic as Funds and Stocks");
        ReportLogger.step("Starting test case: PA_SUM_002 - Change Investor to Manish Khatri");
        PortfolioAnalysisPage page = openedPage();
        page.navigateToSummaryTab();
        page.changeInvestorToManishKhatriFromSummaryPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_002 - Investor changed to Manish Khatri successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_002");
    }

    @Test(priority = 3)
    public void PA_SUM_003_VerifyOverallPortfolioPerformanceCard() {
        createExtentTest("PA_SUM_003", "Verify Overall Portfolio Performance Card", "Validate You vs Market and benchmark dropdown entry");
        ReportLogger.step("Starting test case: PA_SUM_003 - Verify Overall Portfolio Performance Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyOverallPortfolioPerformanceCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_003 - Overall Portfolio Performance validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_003");
    }

    @Test(priority = 4)
    public void PA_SUM_004_VerifyBenchmarkDropdownOptions() {
        createExtentTest("PA_SUM_004", "Verify Benchmark Dropdown Options", "Validate benchmark dropdown options on Summary page");
        ReportLogger.step("Starting test case: PA_SUM_004 - Verify Benchmark Dropdown Options");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyBenchmarkDropdownOptions();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_004 - Benchmark dropdown options validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_004");
    }

    @Test(priority = 5)
    public void PA_SUM_005_VerifyPortfolioProfileCard() {
        createExtentTest("PA_SUM_005", "Verify Portfolio Profile Card", "Validate profile suitability statement");
        ReportLogger.step("Starting test case: PA_SUM_005 - Verify Portfolio Profile Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyPortfolioProfileCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_005 - Portfolio Profile card validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_005");
    }

    @Test(priority = 6)
    public void PA_SUM_006_VerifyPortfolioProfileMoreDetailPage() {
        createExtentTest("PA_SUM_006", "Verify Portfolio Profile More Detail Page", "Validate Portfolio Profile detail page after tapping More");
        ReportLogger.step("Starting test case: PA_SUM_006 - Verify Portfolio Profile More Detail Page");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyPortfolioProfileMoreDetailPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_006 - Portfolio Profile More detail validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_006");
    }

    @Test(priority = 7)
    public void PA_SUM_007_VerifyRetirementProjectionCard() {
        createExtentTest("PA_SUM_007", "Verify Retirement Projection Card", "Validate corpus, monthly investment and retirement year controls");
        ReportLogger.step("Starting test case: PA_SUM_007 - Verify Retirement Projection Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyRetirementProjectionCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_007 - Retirement Projection card validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_007");
    }

    @Test(priority = 8)
    public void PA_SUM_008_VerifyWithdrawalIncomeCard() {
        createExtentTest("PA_SUM_008", "Verify Withdrawal Income Card", "Validate monthly income support and withdrawal rate section");
        ReportLogger.step("Starting test case: PA_SUM_008 - Verify Withdrawal Income Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyWithdrawalIncomeCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_008 - Withdrawal Income card validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_008");
    }

    @Test(priority = 9)
    public void PA_SUM_009_VerifyRiskProfileCard() {
        createExtentTest("PA_SUM_009", "Verify Risk Profile Card", "Validate risk profile details and Update Assessment CTA");
        ReportLogger.step("Starting test case: PA_SUM_009 - Verify Risk Profile Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyRiskProfileCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_009 - Risk Profile card validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_009");
    }

    @Test(priority = 10)
    public void PA_SUM_010_VerifyAssetMixCard() {
        createExtentTest("PA_SUM_010", "Verify Asset Mix Card", "Validate Asset Mix total value and asset rows");
        ReportLogger.step("Starting test case: PA_SUM_010 - Verify Asset Mix Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyAssetMixCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_010 - Asset Mix card validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_010");
    }

    @Test(priority = 11)
    public void PA_SUM_011_VerifyAssetMixCompositionSections() {
        createExtentTest("PA_SUM_011", "Verify Asset Mix Composition Sections", "Validate Equity Composition and Debt Composition sections");
        ReportLogger.step("Starting test case: PA_SUM_011 - Verify Asset Mix Composition Sections");
        PortfolioAnalysisPage page = openedPage();
        page.ensureSummaryTabForManishKhatri();
        page.verifyAssetMixCompositionSections();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_SUM_011 - Asset Mix composition sections validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_SUM_011");
    }

    @Test(priority = 12)
    public void PA_FUN_001_NavigateToFundsTab() {
        createExtentTest("PA_FUN_001", "Navigate to Funds Tab", "Navigate from Summary flow to Funds tab");
        ReportLogger.step("Starting test case: PA_FUN_001 - Navigate to Funds Tab");
        PortfolioAnalysisPage page = openedPage();
        page.navigateToFundsTab();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_001 - Funds tab opened successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_001");
    }

    @Test(priority = 13)
    public void PA_FUN_002_ChangeInvestorToLalitKumarKhatri() {
        createExtentTest("PA_FUN_002", "Change Investor to Lalit Kumar Khatri", "Change investor from Funds page using investor dropdown");
        ReportLogger.step("Starting test case: PA_FUN_002 - Change Investor to Lalit Kumar Khatri");
        PortfolioAnalysisPage page = openedPage();
        page.navigateToFundsTab();
        page.changeInvestorToLalitKumarKhatriFromFundsPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_002 - Investor changed to Lalit Kumar Khatri successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_002");
    }

    @Test(priority = 14)
    public void PA_FUN_003_VerifyFundPortfolioPerformanceCard() {
        createExtentTest("PA_FUN_003", "Verify Fund Portfolio Performance Card", "Validate You vs Market and return comparison on Funds tab");
        ReportLogger.step("Starting test case: PA_FUN_003 - Verify Fund Portfolio Performance Card");
        PortfolioAnalysisPage page = openedPage();
        page.ensureFundsTabForLalitKumarKhatri();
        page.verifyFundPortfolioPerformanceCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_003 - Fund Portfolio Performance validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_003");
    }

    @Test(priority = 15)
    public void PA_FUN_004_VerifyFundActionCards() {
        createExtentTest("PA_FUN_004", "Verify Fund Action Cards", "Validate live data-driven fund action cards without hardcoded counts or fund names");
        ReportLogger.step("Starting test case: PA_FUN_004 - Verify Fund Action Cards");
        PortfolioAnalysisPage page = openedPage();
        page.ensureFundsTabForLalitKumarKhatri();
        page.verifyFundActionCards();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_004 - Fund action cards validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_004");
    }

    @Test(priority = 16)
    public void PA_FUN_005_VerifyPortfolioInsightsSection() {
        createExtentTest("PA_FUN_005", "Verify Funds Portfolio Insights Section", "Validate applicable live fund insight types without hardcoded fund names/counts");
        ReportLogger.step("Starting test case: PA_FUN_005 - Verify Funds Portfolio Insights Section");
        PortfolioAnalysisPage page = openedPage();
        page.ensureFundsTabForLalitKumarKhatri();
        page.verifyFundsPortfolioInsightsSection();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_005 - Funds Portfolio Insights validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_005");
    }

    @Test(priority = 17)
    public void PA_FUN_006_VerifyLiquiditySection() {
        createExtentTest("PA_FUN_006", "Verify Funds Liquidity Section", "Validate liquidity, redeemable funds and loan CTA");
        ReportLogger.step("Starting test case: PA_FUN_006 - Verify Funds Liquidity Section");
        PortfolioAnalysisPage page = openedPage();
        page.ensureFundsTabForLalitKumarKhatri();
        page.verifyFundsLiquiditySection();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_006 - Funds Liquidity section validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_006");
    }

    @Test(priority = 18)
    public void PA_FUN_007_VerifyLiquidityMoreDetailPage() {
        createExtentTest("PA_FUN_007", "Verify Funds Liquidity More Detail Page", "Validate Funds Liquidity More page structure and dynamically captured live fund rows");
        ReportLogger.step("Starting test case: PA_FUN_007 - Verify Funds Liquidity More Detail Page");
        PortfolioAnalysisPage page = openedPage();
        page.ensureFundsTabForLalitKumarKhatri();
        page.verifyFundsLiquidityMoreDetailPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_FUN_007 - Funds Liquidity More detail page validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_FUN_007");
    }

@Test(priority = 19)
    public void PA_STK_001_NavigateToStocksTab() {
        createExtentTest("PA_STK_001", "Prepare Stocks Flow", "Select the configured Stocks investor (paStocksInvestorName) in the header, then open the inner Stocks tab (an investor without stocks skips the case)");
        ReportLogger.step("Starting test case: PA_STK_001 - Prepare Stocks Flow");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_001 - Configured Stocks investor selected and Stocks tab opened successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_001");
    }





@Test(priority = 20)
    public void PA_STK_002_ChangeInvestorToVinitSharma() {
        createExtentTest("PA_STK_002", "Verify Configured Stocks Investor", "Verify the configured Stocks investor (paStocksInvestorName) is selected on Stocks page");
        ReportLogger.step("Starting test case: PA_STK_002 - Verify Configured Stocks Investor");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        page.verifyConfiguredInvestorOnStocksPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_002 - Configured Stocks investor verified successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_002");
    }





    @Test(priority = 21)
    public void PA_STK_003_VerifyStockPortfolioPerformanceCard() {
        createExtentTest("PA_STK_003", "Verify Stock Portfolio Performance Card", "Validate You vs Market and return comparison on Stocks tab");
        ReportLogger.step("Starting test case: PA_STK_003 - Verify Stock Portfolio Performance Card");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        page.verifyStockPortfolioPerformanceCard();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_003 - Stock Portfolio Performance validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_003");
    }

    @Test(priority = 22)
    public void PA_STK_004_VerifyPortfolioInsightsSection() {
        createExtentTest("PA_STK_004", "Verify Stocks Portfolio Insights Section", "Validate dividend received with dynamic FY rows and reinvest insight on Stocks tab");
        ReportLogger.step("Starting test case: PA_STK_004 - Verify Stocks Portfolio Insights Section");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        page.verifyStocksPortfolioInsightsSection();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_004 - Stocks Portfolio Insights validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_004");
    }

    @Test(priority = 23)
    public void PA_STK_005_VerifyLiquiditySection() {
        createExtentTest("PA_STK_005", "Verify Stocks Liquidity Section", "Validate sellable stocks and Need Cash CTA");
        ReportLogger.step("Starting test case: PA_STK_005 - Verify Stocks Liquidity Section");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        page.verifyStocksLiquiditySection();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_005 - Stocks Liquidity section validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_005");
    }

    @Test(priority = 24)
    public void PA_STK_006_VerifyLiquidityMoreDetailPage() {
        createExtentTest("PA_STK_006", "Verify Stocks Liquidity More Detail Page", "Validate Stocks Liquidity More page and dynamically captured live stock rows");
        ReportLogger.step("Starting test case: PA_STK_006 - Verify Stocks Liquidity More Detail Page");
        PortfolioAnalysisPage page = openedPage();
        openStocksForInvestor(page);
        page.verifyStocksLiquidityMoreDetailPage();
        ExtentTestManager.getTest().pass("<span class='badge white-text green'>PA_STK_006 - Stocks Liquidity More detail page validated successfully</span>");
        ReportLogger.pass("Completed test case: PA_STK_006");
    }

    /**
     * Own precondition of every case except PA_SUM_001: Portfolio Analysis is open. The open screen is reused only
     * when its positive anchor (header plus Summary tab) is visible; a nested screen is recovered with the page's
     * guarded recovery, and a closed module is opened from Hub.
     */
    private PortfolioAnalysisPage openedPage() {
        PortfolioAnalysisPage page = new PortfolioAnalysisPage(driver);
        if (!portfolioAnalysisScreen.isOpened()) {
            page.openPortfolioAnalysisFromHub();
        } else if (!page.isModuleScreenVisible()) {
            page.recoverPortfolioAnalysisIfNeeded();
        }
        portfolioAnalysisScreen.markOpened();
        return page;
    }

    /**
     * Precondition of every PA_STK case: configured investor selected, inner Stocks tab open. The Import Stocks empty
     * state of an investor without stocks is a valid result: the case is skipped, and so are the later PA_STK cases of
     * this run (they would only repeat the same navigation).
     */
    private void openStocksForInvestor(PortfolioAnalysisPage page) {
        if (noStocksSkipReason != null) {
            throw new SkipException(noStocksSkipReason);
        }
        try {
            page.ensureStocksTabForConfiguredInvestor();
        } catch (SkipException noStocks) {
            noStocksSkipReason = noStocks.getMessage();
            throw noStocks;
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTestManager.setTest(ExtentManager.getExtentReports().createTest(caseId + " - " + title));
        ExtentTestManager.getTest().log(
                Status.INFO,
                "<b>Module:</b> Portfolio Analysis<br>"
                        + "<b>Case ID:</b> " + caseId + "<br>"
                        + "<b>Scenario:</b> " + title + "<br>"
                        + "<b>Validation:</b> " + validation
        );
        if (setupFailure != null) {
            throw new AssertionError(setupFailure);
        }
    }
}