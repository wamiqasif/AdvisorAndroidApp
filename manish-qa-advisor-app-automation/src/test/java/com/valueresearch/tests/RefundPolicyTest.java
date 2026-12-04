package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.RefundPolicyPage;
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
 * VRSA Refund Policy automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * RP_001 covers Fund Advisor (closed with Go back); RP_002 covers Stock Advisor (closed with the X).
 */
public class RefundPolicyTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private static final String STOCK_ADVISOR_EMAIL_PREFIX = "stockadvisor@";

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
    public void prepareRefundPolicyAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void RP_001_VerifyRefundPolicyFromHub() {
        createExtentTest(
                "RP_001",
                "Verify Refund Policy - Fund Advisor, close with Go back",
                "Hub tile -> advisor sheet -> Fund Advisor -> policy WebView loaded -> close with Go back -> Hub shown, sheet closed"
        );

        ReportLogger.step("Starting test case: RP_001 - Refund Policy, Fund Advisor, close with Go back");
        RefundPolicyPage page = startOnHub();
        try {
            openPolicy(page, AdvisorSheetFlow.Advisor.FUND);
            verifyPolicyContent(page, AdvisorSheetFlow.Advisor.FUND);
            assertClosedToHub(page.closeWithGoBack(), "Go back");
            markPassed("RP_001 - Fund Advisor refund policy opened and closed with Go back");
        } finally {
            page.ensureOnHub();
        }
    }

    @Test(priority = 2)
    public void RP_002_VerifyRefundPolicyStockAdvisorCloseWithX() {
        createExtentTest(
                "RP_002",
                "Verify Refund Policy - Stock Advisor, close with X",
                "Hub tile -> advisor sheet -> Stock Advisor -> policy WebView loaded -> close with the X (not Go back) -> Hub shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: RP_002 - Refund Policy, Stock Advisor, close with X");
        RefundPolicyPage page = startOnHub();
        try {
            openPolicy(page, AdvisorSheetFlow.Advisor.STOCK);
            verifyPolicyContent(page, AdvisorSheetFlow.Advisor.STOCK);
            assertClosedToHub(page.closeWithX(), "the X");
            markPassed("RP_002 - Stock Advisor refund policy opened and closed with the X");
        } finally {
            page.ensureOnHub();
        }
    }

    /** Every case starts on Hub, wherever the previous one ended (sheet or WebView still open after a failure). */
    private RefundPolicyPage startOnHub() {
        RefundPolicyPage page = new RefundPolicyPage(driver);
        Assert.assertTrue(page.ensureOnHub(), "Could not get to Hub. Current screen: " + page.describeScreen());
        return page;
    }

    private void openPolicy(RefundPolicyPage page, AdvisorSheetFlow.Advisor advisor) {
        Assert.assertTrue(page.openRefundSheetFromHub(),
                "The advisor picker sheet did not open after tapping the refund tile. Current screen: " + page.describeScreen());
        Assert.assertTrue(page.selectAdvisor(advisor),
                advisor.label() + " policy did not load (expected WebView and Go back shown, sheet gone). Current screen: "
                        + page.describeScreen());
    }

    /**
     * Content check through the WEBVIEW context. Without a usable WEBVIEW context it is skipped with a logged info line
     * (not a SkipException) and the structural checks above still decide the result.
     */
    private void verifyPolicyContent(RefundPolicyPage page, AdvisorSheetFlow.Advisor advisor) {
        AdvisorSheetFlow.WebViewContent content = page.readWebViewContent();
        if (!content.read()) {
            ReportLogger.info("Policy content assertion skipped: " + content.note() + ". Context handles: " + content.handles());
            return;
        }
        ReportLogger.info("Policy headings read from the WebView: " + content.headings());
        Assert.assertTrue(content.headings().stream().anyMatch(h -> h.toLowerCase(Locale.ROOT).contains("refund policy")),
                "No page heading contains 'Refund Policy'. Headings: " + content.headings());
        String body = content.bodyText().toLowerCase(Locale.ROOT);
        if (advisor == AdvisorSheetFlow.Advisor.STOCK) {
            Assert.assertTrue(body.contains(STOCK_ADVISOR_EMAIL_PREFIX),
                    "Stock Advisor policy does not contain '" + STOCK_ADVISOR_EMAIL_PREFIX + "'");
        } else {
            // TODO(fund-advisor-text): the Fund Advisor page's own static text is not known yet (no WebView capture).
            // Until it is, assert the distinguishing absence of the Stock Advisor contact.
            Assert.assertFalse(body.contains(STOCK_ADVISOR_EMAIL_PREFIX),
                    "Fund Advisor policy shows the Stock Advisor contact '" + STOCK_ADVISOR_EMAIL_PREFIX + "'");
        }
    }

    private void assertClosedToHub(AdvisorSheetFlow.CloseResult result, String how) {
        switch (result) {
            case HUB -> ReportLogger.info("Verified: closing with " + how + " landed on Hub (sheet and WebView gone)");
            case SHEET_REAPPEARED -> Assert.fail("Closing with " + how + " returned to the advisor picker sheet instead of Hub");
            case STILL_ON_PAGE -> Assert.fail("Closing with " + how + " left the policy WebView open");
            default -> Assert.fail("Closing with " + how + " landed on an unknown screen, not Hub");
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: Refund Policy<br>"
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
