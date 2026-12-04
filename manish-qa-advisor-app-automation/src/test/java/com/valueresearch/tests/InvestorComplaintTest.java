package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.InvestorComplaintPage;
import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.List;
import java.util.Locale;

/**
 * VRSA Investor Complaint automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * IC_001 covers Fund Advisor and IC_002 Stock Advisor, both through the shared AdvisorSheetFlow. No complaint is submitted.
 */
public class InvestorComplaintTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    // Static section labels of the complaint summary and trend table (from the previous native checks); values are not asserted.
    private static final List<String> SECTION_LABELS = List.of(
            "complaints received", "month ending", "received", "resolved", "pending", "monthly disposal of complaints");

    private AdvisorAccountSession accountSession;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
    }

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. Every case starts from Hub.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareInvestorComplaintAccount(@Optional("PASSWORD") String loginMethod) {
        AuthHelper.LoginMethod method;
        try {
            method = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD");
        }
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
        }
        try {
            try {
                accountSession.prepare(MODULE_ACCOUNT, method);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                accountSession.prepare(MODULE_ACCOUNT, method);
            }
        } catch (RuntimeException | AssertionError failure) {
            accountSession.invalidate();
            throw failure;
        } finally {
            accountSession.restoreTimingSettings();
        }
    }

    @Test(priority = 1)
    public void IC_001_VerifyInvestorComplaintFromHub() {
        createExtentTest(
                "IC_001",
                "Verify Investor Complaint - Fund Advisor",
                "Hub More tile -> advisor sheet -> Fund Advisor -> complaint page loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone; no complaint is submitted"
        );

        ReportLogger.step("Starting test case: IC_001 - Investor Complaint, Fund Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.FUND);
        markPassed("IC_001 - Fund Advisor investor complaint page opened and closed");
    }

    @Test(priority = 2)
    public void IC_002_VerifyInvestorComplaintStockAdvisorFromHub() {
        createExtentTest(
                "IC_002",
                "Verify Investor Complaint - Stock Advisor",
                "Hub More tile -> advisor sheet -> Stock Advisor -> complaint page loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone; no complaint is submitted"
        );

        ReportLogger.step("Starting test case: IC_002 - Investor Complaint, Stock Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.STOCK);
        markPassed("IC_002 - Stock Advisor investor complaint page opened and closed");
    }

    private void runAdvisorCase(AdvisorSheetFlow.Advisor advisor) {
        InvestorComplaintPage page = new InvestorComplaintPage(driver);
        // Every case starts on Hub, wherever the previous one ended (sheet or page still open after a failure).
        Assert.assertTrue(page.ensureOnHub(), "Could not get to Hub. Current screen: " + page.describeScreen());
        try {
            Assert.assertTrue(page.scrollToComplaintTile(),
                    "Investor Complaint tile (accessibilityId \"" + InvestorComplaintPage.TILE + "\") not found after "
                            + page.swipesUsed() + " swipes of the Hub ScrollView. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.openComplaintSheet(),
                    "The advisor picker sheet did not open after tapping the tile. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.selectAdvisor(advisor),
                    advisor.label() + " complaint page did not load (expected WebView and Go back shown, sheet gone). Current screen: "
                            + page.describeScreen() + " | visible content-descs=" + page.visibleContentDescs());
            verifyComplaintContent(page);
            closeAndVerifyHub(page, advisor);
        } finally {
            page.ensureOnHub();
        }
    }

    /**
     * Structure checks through the WEBVIEW context: the static section labels of the complaint summary and the trend table.
     * No count, month or other data value is asserted and nothing is submitted. Without a usable WEBVIEW context only these
     * content checks are skipped (logged as info, not a SkipException); the structural checks still decide the result.
     */
    private void verifyComplaintContent(InvestorComplaintPage page) {
        AdvisorSheetFlow.WebViewContent content = page.readWebViewContent();
        if (!content.read()) {
            ReportLogger.info("Investor complaint content checks skipped: " + content.note() + ". Context handles: " + content.handles());
            return;
        }
        ReportLogger.info("Complaint page read from the WebView: url=" + content.url() + ", headings=" + content.headings());
        String body = content.bodyText().toLowerCase(Locale.ROOT);
        for (String section : SECTION_LABELS) {
            Assert.assertTrue(body.contains(section), "The complaint page has no '" + section + "' section");
        }
    }

    /** Closes with the X; Go back only is reported as a WARNING by the flow. Hub, tile visible, is required. */
    private void closeAndVerifyHub(InvestorComplaintPage page, AdvisorSheetFlow.Advisor advisor) {
        AdvisorSheetFlow.CloseOutcome outcome = page.closeToHub(advisor);
        ReportLogger.info(advisor.label() + " complaint page close variant: "
                + (outcome.variant() == AdvisorSheetFlow.CloseVariant.WITH_X ? "with X" : "Go back only"));
        if (outcome.sheetReappeared()) {
            ReportLogger.step("The advisor sheet reappeared after closing and was closed with the Android back key");
        }
        switch (outcome.result()) {
            case HUB -> ReportLogger.info("Verified: closing landed on Hub (tile visible, sheet and WebView gone)");
            case SHEET_REAPPEARED -> Assert.fail("Closing the complaint page left the advisor picker sheet open instead of Hub");
            case STILL_ON_PAGE -> Assert.fail("Closing the complaint page left the WebView open");
            default -> Assert.fail("Closing the complaint page landed on an unknown screen, not Hub with the tile visible: "
                    + page.describeScreen() + " | visible content-descs=" + page.visibleContentDescs());
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: Investor Complaint<br>"
                + "Case ID: " + caseId + "<br>"
                + "Validation: " + validation);

        ExtentTestManager.setTest(test);
    }

    private void markPassed(String message) {
        ExtentTestManager.getTest().pass(
                "<span class='badge white-text green'>" + message + "</span>"
        );
        ReportLogger.pass("Completed test case: " + message);
    }
}
