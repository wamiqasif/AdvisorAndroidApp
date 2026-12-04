package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.ODRPortalPage;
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
 * VRSA ODR Portal automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 */
public class ODRPortalTest extends BaseTest {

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
    public void prepareODRPortalAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void ODR_001_VerifyODRPortalRedirectionFromHub() {
        createExtentTest(
                "ODR_001",
                "Verify ODR Portal redirection from Hub",
                "Open Hub tab, locate More section, tap ODR Portal, verify external smartodr.in Investor Login page opens, and return to Advisor App"
        );

        ReportLogger.step("Starting test case: ODR_001 - Verify ODR Portal redirection from Hub");

        ODRPortalPage odrPortalPage = new ODRPortalPage(driver);
        boolean hubWasOpened = false;

        try {
            ReportLogger.step("ODR STEP 01 - Capture Advisor app package");
            odrPortalPage.captureAdvisorAppPackageForODR();
            ReportLogger.pass("ODR STEP 01 PASSED - Advisor app package captured");

            ReportLogger.step("ODR STEP 03 - Open Hub from bottom navigation");
            odrPortalPage.openHubFromBottomNavigationForODR();
            hubWasOpened = true;
            ReportLogger.pass("ODR STEP 03 PASSED - Hub page opened");

            ReportLogger.step("ODR STEP 04 - Scroll Hub page to ODR Portal option");
            odrPortalPage.scrollToODRPortalInHubForODR();
            ReportLogger.pass("ODR STEP 04 PASSED - ODR Portal option is visible");

            ReportLogger.step("ODR STEP 05 - Tap ODR Portal option");
            odrPortalPage.tapODRPortalForODR();
            ReportLogger.pass("ODR STEP 05 PASSED - ODR Portal option tapped");

            ReportLogger.step("ODR STEP 06 - Validate external browser/custom tab opened");
            odrPortalPage.waitForODRExternalPageForODR();
            ReportLogger.pass("ODR STEP 06 PASSED - External ODR/browser page opened");

            ReportLogger.step("ODR STEP 07 - Validate smartodr Investor Login page content");
            odrPortalPage.validateODRLoginPageContentForODR();
            ReportLogger.pass("ODR STEP 07 PASSED - ODR Investor Login page validated");

            markPassed("ODR_001 - ODR Portal redirection validated successfully");

        } finally {
            if (hubWasOpened) {
                try {
                    ReportLogger.step("ODR STEP 08 - Return back to Advisor App");
                    odrPortalPage.returnBackToAdvisorAppSafely();
                    ReportLogger.pass("ODR STEP 08 COMPLETED - Return flow executed");
                } catch (AssertionError e) {
                    ReportLogger.debug("ODR STEP 08 cleanup assertion ignored so original test result is preserved: "
                            + e.getMessage());
                } catch (Exception e) {
                    ReportLogger.debug("ODR STEP 08 cleanup error ignored so original test result is preserved: "
                            + e.getMessage());
                }
            } else {
                ReportLogger.debug("ODR STEP 08 SKIPPED - Hub was never opened because the test failed earlier");
            }
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: ODR Portal<br>"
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