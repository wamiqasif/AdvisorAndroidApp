package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.PrivacyPolicyPage;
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

import java.util.Locale;

/**
 * VRSA Privacy Policy automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * PP_001 covers Fund Advisor and PP_002 Stock Advisor; both close the policy with the X.
 */
public class PrivacyPolicyTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    // Static page text asserted inside the WebView (fixtures 03/04); no policy body text is asserted.
    private static final String FUND_HEADING = "Fund Advisor Privacy Policy";
    private static final String STOCK_HEADING = "PRIVACY POLICY";
    private static final String STOCK_HOST = "valueresearchstocks.com";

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
    public void preparePrivacyPolicyAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void PP_001_VerifyPrivacyPolicyFromHub() {
        createExtentTest(
                "PP_001",
                "Verify Privacy Policy - Fund Advisor, close with X",
                "Hub More tile -> advisor sheet -> Fund Advisor -> policy WebView loaded -> close with the X -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: PP_001 - Privacy Policy, Fund Advisor, close with X");
        runAdvisorCase(AdvisorSheetFlow.Advisor.FUND);
        markPassed("PP_001 - Fund Advisor privacy policy opened and closed with the X");
    }

    @Test(priority = 2)
    public void PP_002_VerifyPrivacyPolicyStockAdvisorFromHub() {
        createExtentTest(
                "PP_002",
                "Verify Privacy Policy - Stock Advisor, close with X",
                "Hub More tile -> advisor sheet -> Stock Advisor -> policy WebView loaded -> close with the X -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: PP_002 - Privacy Policy, Stock Advisor, close with X");
        runAdvisorCase(AdvisorSheetFlow.Advisor.STOCK);
        markPassed("PP_002 - Stock Advisor privacy policy opened and closed with the X");
    }

    private void runAdvisorCase(AdvisorSheetFlow.Advisor advisor) {
        PrivacyPolicyPage page = new PrivacyPolicyPage(driver);
        // Every case starts on Hub, wherever the previous one ended (sheet or WebView still open after a failure).
        Assert.assertTrue(page.ensureOnHub(), "Could not get to Hub. Current screen: " + page.describeScreen());
        try {
            Assert.assertTrue(page.scrollToPrivacyTile(),
                    "Privacy Policy tile (accessibilityId \"Read our privacy policy\") not found after "
                            + page.swipesUsed() + " swipes of the Hub ScrollView. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.openPrivacySheet(),
                    "The advisor picker sheet did not open after tapping the tile. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.selectAdvisor(advisor),
                    advisor.label() + " policy did not load (expected WebView and Go back shown, sheet gone). Current screen: "
                            + page.describeScreen());
            verifyPolicyContent(page, advisor);
            assertClosedToHub(page.closeWithX());
        } finally {
            page.ensureOnHub();
        }
    }

    /**
     * Content check through the WEBVIEW context. Without a usable WEBVIEW context only these content assertions are skipped
     * (logged as info, not a SkipException); the structural checks still decide the result.
     */
    private void verifyPolicyContent(PrivacyPolicyPage page, AdvisorSheetFlow.Advisor advisor) {
        AdvisorSheetFlow.WebViewContent content = page.readWebViewContent();
        if (!content.read()) {
            ReportLogger.info("Policy content assertions skipped: " + content.note() + ". Context handles: " + content.handles());
            return;
        }
        ReportLogger.info("Policy read from the WebView: url=" + content.url() + ", headings=" + content.headings());
        if (advisor == AdvisorSheetFlow.Advisor.FUND) {
            Assert.assertTrue(headingContains(content, FUND_HEADING),
                    "No page heading contains '" + FUND_HEADING + "'. Headings: " + content.headings());
        } else {
            Assert.assertTrue(headingContains(content, STOCK_HEADING),
                    "No page heading contains '" + STOCK_HEADING + "'. Headings: " + content.headings());
            Assert.assertTrue(content.url().toLowerCase(Locale.ROOT).contains(STOCK_HOST)
                            || content.bodyText().toLowerCase(Locale.ROOT).contains(STOCK_HOST),
                    "Stock Advisor policy is not on '" + STOCK_HOST + "' (url=" + content.url() + ")");
        }
    }

    private boolean headingContains(AdvisorSheetFlow.WebViewContent content, String expected) {
        return content.headings().stream().anyMatch(h -> h.toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT)));
    }

    private void assertClosedToHub(AdvisorSheetFlow.CloseResult result) {
        switch (result) {
            case HUB -> ReportLogger.info("Verified: closing with the X landed on Hub (tile visible, sheet and WebView gone)");
            case SHEET_REAPPEARED -> Assert.fail("Closing with the X returned to the advisor picker sheet instead of Hub");
            case STILL_ON_PAGE -> Assert.fail("Closing with the X left the policy WebView open");
            default -> Assert.fail("Closing with the X landed on an unknown screen, not Hub with the tile visible");
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: Privacy Policy<br>"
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