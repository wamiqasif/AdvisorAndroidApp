package com.valueresearch.tests;

import com.valueresearch.pages.FundDetailsPage;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

/**
 * VRSA Fund Details - core page (part 1 of 3): FD_001 - FD_011.
 * Opens HDFC Flexi Cap Fund from search and validates header, investment details, overlap, returns, risk,
 * who should invest, where does it invest, fund manager, more details and news.
 * See FundDetailsPaidUserTest (FD_012-FD_020) and FundDetailsPortfolioCoverageTest (FD_021-FD_022).
 */
public class FundDetailsTest extends FundDetailsBaseTest {

    /**
     * Leaves Fund Details at its top after every test (pass or fail) so the next @BeforeMethod recognises the
     * screen. A deep scroll position (for example after FD_007) exposes no "Go back" and no bottom nav, which
     * made the shared setup press Back out of Fund Details onto the search results; it then could not recover,
     * so FD_008 onwards failed before their bodies ran. When Fund Details is no longer showing, this returns to
     * the dashboard and marks the module closed so the next test reopens it from search. Never throws.
     */
    @AfterMethod(alwaysRun = true)
    public void parkFundDetails(ITestResult result) {
        if (result.getStatus() == ITestResult.FAILURE) {
            // The failure message otherwise only reaches the Extent report, which is lost when a run is interrupted.
            ReportLogger.console("FAIL", result.getName() + " -> " + ReportLogger.summary(result.getThrowable()));
        }

        if (!fundDetailsScreen.isOpened()) {
            return;
        }

        FundDetailsPage page = new FundDetailsPage(driver);

        try {
            if (page.parkFundDetailsAtTop()) {
                return;
            }

            ReportLogger.info("Fund Details is not showing after the test; returning to the dashboard");
            page.returnToDashboard();
        } catch (RuntimeException cleanupFailure) {
            ReportLogger.info("Fund Details cleanup could not finish: " + cleanupFailure.getMessage());
        }

        fundDetailsScreen.markClosed();
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 1, alwaysRun = true)
    public void FD_001_OpenFundDetailsFromSearch() {
        createExtentTest(
                "FD_001",
                "Open Fund Details from search",
                "Open Funds tab, search HDFC Flexi Cap Fund, and open Fund Details page"
        );

        ReportLogger.step(
                "Starting test case: FD_001 - Open Fund Details from search"
        );

        FundDetailsPage page = new FundDetailsPage(driver);

        page.openFundDetailsFromSearch();

        /*
         * Set this immediately after successful navigation.
         * Header validation must not control navigation state.
         */
        fundDetailsScreen.markOpened();

        ExtentTestManager.getTest().pass(
                "<span class='badge white-text green'>" +
                        "FD_001 - Fund Details opened successfully" +
                        "</span>"
        );

        ReportLogger.pass("Completed test case: FD_001");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 2, alwaysRun = true)
    public void FD_002_VerifyFundHeader() {
        createExtentTest(
                "FD_002",
                "Verify Fund Details header",
                "Validate fund name, category, NAV, opinion, and visible header values"
        );

        ReportLogger.step("Starting test case: FD_002 - Verify Fund Details header");

        FundDetailsPage page = getFundDetailsPage();
        page.recoverFundDetailsIfNeeded();
        page.verifyFundHeader();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_002 - Fund header validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_002");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 3, alwaysRun = true)
    public void FD_003_VerifyInvestmentDetails() {
        createExtentTest(
                "FD_003",
                "Verify Investment Details",
                "Validate Your Investments card and Investment Details child page"
        );

        ReportLogger.step("Starting test case: FD_003 - Verify Investment Details");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyInvestmentDetailsCardAndPage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_003 - Investment Details validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_003");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 4, alwaysRun = true)
    public void FD_004_VerifyPortfolioOverlap() {
        createExtentTest(
                "FD_004",
                "Verify Portfolio Overlap",
                "Validate portfolio overlap card and Total Overlap child page"
        );

        ReportLogger.step("Starting test case: FD_004 - Verify Portfolio Overlap");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyPortfolioOverlapCardAndPage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_004 - Portfolio Overlap validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_004");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 5, alwaysRun = true)
    public void FD_005_VerifyReturns() {
        createExtentTest(
                "FD_005",
                "Verify Returns section",
                "Validate Returns section and Returns More page"
        );

        ReportLogger.step("Starting test case: FD_005 - Verify Returns section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyReturnsSectionAndMorePage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_005 - Returns section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_005");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 6, alwaysRun = true)
    public void FD_006_VerifyRisk() {
        createExtentTest(
                "FD_006",
                "Verify Risk section",
                "Validate Risk section and Risk More page"
        );

        ReportLogger.step("Starting test case: FD_006 - Verify Risk section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyRiskSectionAndMorePage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_006 - Risk section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_006");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 7, alwaysRun = true)
    public void FD_007_VerifyWhoShouldInvest() {
        createExtentTest(
                "FD_007",
                "Verify Who should invest section",
                "Validate suitability text and SIP note"
        );

        ReportLogger.step("Starting test case: FD_007 - Verify Who should invest section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyWhoShouldInvestSection();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_007 - Who should invest section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_007");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 8, alwaysRun = true)
    public void FD_008_VerifyWhereDoesItInvest() {
        createExtentTest(
                "FD_008",
                "Verify Where does it invest section",
                "Validate Asset Class, Market Cap, Holding, and Holdings More flow"
        );

        ReportLogger.step("Starting test case: FD_008 - Verify Where does it invest section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyWhereDoesItInvestSectionAndHoldingsPage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_008 - Where does it invest section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_008");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 9, alwaysRun = true)
    public void FD_009_VerifyFundManager() {
        createExtentTest(
                "FD_009",
                "Verify Fund Manager section",
                "Validate manager section and visible manager details"
        );

        ReportLogger.step("Starting test case: FD_009 - Verify Fund Manager section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyFundManagerSection();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_009 - Fund Manager section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_009");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 10, alwaysRun = true)
    public void FD_010_VerifyMoreDetails() {
        createExtentTest(
                "FD_010",
                "Verify More Details section",
                "Validate More Details section and child page"
        );

        ReportLogger.step("Starting test case: FD_010 - Verify More Details section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyMoreDetailsSectionAndChildPage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_010 - More Details section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_010");
    }

    @Test(groups = {"fund-details", "smoke"}, priority = 11, alwaysRun = true)
    public void FD_011_VerifyNews() {
        createExtentTest(
                "FD_011",
                "Verify News section",
                "Validate News section and News listing page"
        );

        ReportLogger.step("Starting test case: FD_011 - Verify News section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyNewsSectionAndNewsPage();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_011 - News section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_011");
    }
}
