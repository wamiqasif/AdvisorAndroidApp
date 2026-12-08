package com.valueresearch.tests;

import com.valueresearch.pages.FundDetailsPage;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.annotations.Test;

/**
 * VRSA Fund Details - standalone flows (part 3 of 3): FD_021 - FD_022.
 * FD_021 starts from the Portfolio tab (Redeem / Invest More buttons); FD_022 searches a different fund
 * (WhiteOak Capital Mid Cap) for Premium Coverage. Neither uses the default HDFC Fund Details screen.
 */
public class FundDetailsPortfolioCoverageTest extends FundDetailsBaseTest {

    @Test(groups = {"fund-details", "regression"}, priority = 21, alwaysRun = true)
    public void FD_021_VerifyRedeemInvestButtonsFromPortfolioFunds() {
        createExtentTest(
                "FD_021",
                "Verify Redeem and Invest More buttons from Portfolio funds",
                "Validate Redeem and Invest More buttons for funds present in different investors' Portfolio Funds list"
        );

        ReportLogger.step("Starting test case: FD_021 - Verify Redeem and Invest More buttons from Portfolio funds");

        /*
         * Required for standalone FD_021 run.
         * Do not call getFundDetailsPage() here because it opens HDFC fund from search.
         * Login/session is prepared in @BeforeMethod; start the Portfolio flow directly.
         */
        fundDetailsScreen.markClosed(); // this flow leaves the HDFC Fund Details screen
        FundDetailsPage page = new FundDetailsPage(driver);
        page.verifyRedeemInvestButtonsFromPortfolioInvestorFunds();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_021 - Redeem and Invest More buttons validated from Portfolio funds</span>");
        ReportLogger.pass("Completed test case: FD_021");
    }


    @Test(groups = {"fund-details", "regression"}, priority = 22, alwaysRun = true)
    public void FD_022_VerifyPremiumCoverageForWhiteOakMidCapFund() {
        createExtentTest(
                "FD_022",
                "Verify Premium Coverage for WhiteOak Capital Mid Cap Fund",
                "Search WhiteOak Capital Mid Cap Fund and validate Premium Coverage section for paid user"
        );

        ReportLogger.step("Starting test case: FD_022 - Verify Premium Coverage for WhiteOak Capital Mid Cap Fund");

        /*
         * Standalone Premium Coverage test.
         * Do not use getFundDetailsPage() because it opens the default HDFC fund.
         * This test must search the known eligible WhiteOak fund directly.
         */
        fundDetailsScreen.markClosed(); // opens a different fund from search
        FundDetailsPage page = new FundDetailsPage(driver);
        page.verifyPremiumCoverageForWhiteOakMidCapFund();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_022 - Premium Coverage validated for WhiteOak Capital Mid Cap Fund</span>");
        ReportLogger.pass("Completed test case: FD_022");
    }
}
