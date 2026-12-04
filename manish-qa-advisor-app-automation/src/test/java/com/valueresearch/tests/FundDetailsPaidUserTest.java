package com.valueresearch.tests;

import com.valueresearch.pages.FundDetailsPage;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.annotations.Test;

/**
 * VRSA Fund Details - paid-user sections (part 2 of 3): FD_012 - FD_020.
 * Consistency score, worst 1 year footnote, transaction buttons and the paid sections on the
 * "Where does it invest" More page. Opens HDFC Flexi Cap Fund from search on the first test.
 */
public class FundDetailsPaidUserTest extends FundDetailsBaseTest {

    @Test(groups = {"fund-details", "regression"}, priority = 12, alwaysRun = true)
    public void FD_012_VerifyConsistencyScore() {
        createExtentTest(
                "FD_012",
                "Verify Consistency Score card",
                "Validate paid-user Consistency Score card after Returns section"
        );

        ReportLogger.step("Starting test case: FD_012 - Verify Consistency Score card");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyConsistencyScoreCardForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_012 - Consistency Score validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_012");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 13, alwaysRun = true)
    public void FD_013_VerifyWorstOneYearReturnsFootnote() {
        createExtentTest(
                "FD_013",
                "Verify Worst 1 year returns footnote",
                "Validate Worst 1 year returns section and last 10 years footnote for paid user"
        );

        ReportLogger.step("Starting test case: FD_013 - Verify Worst 1 year returns footnote");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyWorstOneYearReturnsFootnoteForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_013 - Worst 1 year returns footnote validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_013");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 14, alwaysRun = true)
    public void FD_014_VerifyTransactionButtonsVisible() {
        createExtentTest(
                "FD_014",
                "Verify transaction buttons",
                "Validate Redeem and Invest buttons are visible on Fund Details page for paid user"
        );

        ReportLogger.step("Starting test case: FD_014 - Verify transaction buttons");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyTransactionButtonsVisibleForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_014 - Transaction buttons validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_014");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 15, alwaysRun = true)
    public void FD_015_VerifyFundStyleDescription() {
        createExtentTest(
                "FD_015",
                "Verify Fund Style description",
                "Validate Fund Style label and description on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_015 - Verify Fund Style description");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyFundStyleDescriptionForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_015 - Fund Style description validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_015");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 16, alwaysRun = true)
    public void FD_016_VerifyOverlapWithBenchmark() {
        createExtentTest(
                "FD_016",
                "Verify Overlap with benchmark",
                "Validate Overlap with benchmark section on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_016 - Verify Overlap with benchmark");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyOverlapWithBenchmarkForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_016 - Overlap with benchmark validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_016");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 17, alwaysRun = true)
    public void FD_017_VerifyConcentrationSection() {
        createExtentTest(
                "FD_017",
                "Verify Concentration section",
                "Validate Concentration section on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_017 - Verify Concentration section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyConcentrationSectionForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_017 - Concentration section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_017");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 18, alwaysRun = true)
    public void FD_018_VerifySectorAllocationSection() {
        createExtentTest(
                "FD_018",
                "Verify Sector Allocation section",
                "Validate Sector Allocation section on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_018 - Verify Sector Allocation section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifySectorAllocationSectionForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_018 - Sector Allocation section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_018");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 19, alwaysRun = true)
    public void FD_019_VerifyTopEquityHoldingsSection() {
        createExtentTest(
                "FD_019",
                "Verify Top Equity Holdings section",
                "Validate Top Equity Holdings section on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_019 - Verify Top Equity Holdings section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyTopEquityHoldingsSectionForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_019 - Top Equity Holdings section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_019");
    }

    @Test(groups = {"fund-details", "regression"}, priority = 20, alwaysRun = true)
    public void FD_020_VerifyKeyLegendSection() {
        createExtentTest(
                "FD_020",
                "Verify Key legend section",
                "Validate holding movement Key legend on Where does it invest More page for paid user"
        );

        ReportLogger.step("Starting test case: FD_020 - Verify Key legend section");

        FundDetailsPage page = getFundDetailsPage();
        page.verifyKeyLegendSectionForPaidUser();

        ExtentTestManager.getTest().pass("<span class='badge white-text green'>FD_020 - Key legend section validated successfully</span>");
        ReportLogger.pass("Completed test case: FD_020");
    }
}
