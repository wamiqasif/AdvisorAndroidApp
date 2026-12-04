package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.UserAgreementPage;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.annotations.Test;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Locale;

/**
 * VRSA User Agreement automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 */
public class UserAgreementTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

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
    public void prepareUserAgreementAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void UA_001_VerifyUserAgreementPdfFlowFromHub() {
        createExtentTest(
                "UA_001",
                "Verify User Agreement PDF flow from Hub",
                "Open Hub tab, locate More section, tap User Agreement, validate PDF download/open dialog, open PDF viewer, and return to Advisor App"
        );

        ReportLogger.step("Starting test case: UA_001 - Verify User Agreement PDF flow from Hub");

        UserAgreementPage userAgreementPage = new UserAgreementPage(driver);
        boolean hubWasOpened = false;

        try {
            ReportLogger.step("UA STEP 01 - Capture Advisor app package");
            userAgreementPage.captureAdvisorAppPackageForUserAgreement();
            ReportLogger.pass("UA STEP 01 PASSED - Advisor app package captured");

            ReportLogger.step("UA STEP 03 - Open Hub from bottom navigation");
            userAgreementPage.openHubFromBottomNavigationForUserAgreement();
            hubWasOpened = true;
            ReportLogger.pass("UA STEP 03 PASSED - Hub page opened");

            ReportLogger.step("UA STEP 04 - Scroll Hub page to User Agreement option");
            userAgreementPage.scrollToUserAgreementInHubForUserAgreement();
            ReportLogger.pass("UA STEP 04 PASSED - User Agreement option is visible");

            ReportLogger.step("UA STEP 05 - Tap User Agreement option");
            userAgreementPage.tapUserAgreementForUserAgreement();
            ReportLogger.pass("UA STEP 05 PASSED - User Agreement option tapped");

            ReportLogger.step("UA STEP 06 - Validate PDF download/open dialog");
            userAgreementPage.validateUserAgreementDownloadDialogForUserAgreement();
            ReportLogger.pass("UA STEP 06 PASSED - User Agreement PDF download/open dialog validated");

            ReportLogger.step("UA STEP 07 - Tap Open on PDF dialog");
            userAgreementPage.tapOpenOnDownloadDialogForUserAgreement();
            ReportLogger.pass("UA STEP 07 PASSED - Open action completed");

            ReportLogger.step("UA STEP 08 - Validate User Agreement PDF viewer");
            userAgreementPage.validateUserAgreementPdfViewerForUserAgreement();
            ReportLogger.pass("UA STEP 08 PASSED - User Agreement PDF viewer validated");

            markPassed("UA_001 - User Agreement PDF flow validated successfully");

        } finally {
            if (hubWasOpened) {
                try {
                    ReportLogger.step("UA STEP 09 - Return back to Advisor App");
                    userAgreementPage.returnBackToAdvisorAppSafely();
                    ReportLogger.pass("UA STEP 09 COMPLETED - Return flow executed");
                } catch (AssertionError e) {
                    ReportLogger.debug("UA STEP 09 cleanup assertion ignored so original testcase result is preserved: "
                            + e.getMessage());
                } catch (Exception e) {
                    ReportLogger.debug("UA STEP 09 cleanup error ignored so original testcase result is preserved: "
                            + e.getMessage());
                }
            } else {
                ReportLogger.debug("UA STEP 09 SKIPPED - Hub was never opened because the test failed earlier");
            }
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: User Agreement<br>"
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