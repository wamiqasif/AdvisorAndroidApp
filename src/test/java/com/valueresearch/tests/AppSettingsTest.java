package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.AppSettingsPage;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Locale;

/**
 * VRSA App Settings automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 */
public class AppSettingsTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private AdvisorAccountSession accountSession;
    private AppSettingsPage appSettingsPage;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
    }

    // =========================================================
    // SETUP
    // =========================================================

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. Every case starts from Hub. BaseTest may recover/recreate
     * the AndroidDriver, so the page object is always created from the current driver reference.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void refreshAppSettingsPageAfterDriverHealthCheck(@Optional("PASSWORD") String loginMethod) {
        appSettingsPage = null;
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
        appSettingsPage =
                new AppSettingsPage(driver);
    }

    // =========================================================
    // AS_001
    // =========================================================

    @Test(priority = 1)
    public void AS_001_VerifyCompleteAppSettingsFlow() {

        createExtentTest(
                "AS_001",
                "Verify complete App Settings flow",
                "Open Hub, open App Settings, validate App tab, "
                        + "Check for Updates, Change PIN same-PIN validation, "
                        + "Storage Settings, and Portfolio Settings save"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_001 - Verify complete App Settings flow"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        ReportLogger.step(
                "APP SETTINGS STEP 01 - Capture Advisor app package"
        );

        page.captureAdvisorAppPackageForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 01 PASSED - "
                        + "Advisor app package captured"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 03 - "
                        + "Open Hub from dashboard/home"
        );

        page.openHubFromDashboardForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 03 PASSED - Hub opened"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 04 - "
                        + "Open App Settings from Hub"
        );

        page.openAppSettingsFromHubForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 04 PASSED - "
                        + "App Settings opened"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 05 - "
                        + "Validate App Settings screen structure"
        );

        page.validateAppSettingsScreenStructureForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 05 PASSED - "
                        + "App Settings structure validated"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 06 - "
                        + "Validate Check for Updates flow"
        );

        page.validateCheckForUpdatesFlowForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 06 PASSED - "
                        + "Check for Updates flow validated"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 07 - "
                        + "Validate Change PIN same existing PIN error"
        );

        page.validateChangePinSameExistingPinErrorForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 07 PASSED - "
                        + "Change PIN negative validation passed"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 08 - "
                        + "Validate Storage Settings screen"
        );

        page.validateStorageSettingsScreenForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 08 PASSED - "
                        + "Storage Settings validated"
        );

        ReportLogger.step(
                "APP SETTINGS STEP 09 - "
                        + "Validate Portfolio Settings and Save Changes"
        );

        page.validatePortfolioSettingsAndSaveForAppSettings();

        ReportLogger.pass(
                "APP SETTINGS STEP 09 PASSED - "
                        + "Portfolio Settings validated and saved"
        );

        markPassed(
                "AS_001 - Complete App Settings flow "
                        + "validated successfully"
        );
    }

    // =========================================================
    // AS_002
    // =========================================================

    @Test(priority = 2)
    public void AS_002_VerifyAppSettingsScreenStructure() {

        createExtentTest(
                "AS_002",
                "Verify App Settings screen structure",
                "Open/restore App Settings and validate Settings title, "
                        + "Portfolio/App tabs, App options, and version/build text"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_002 - Verify App Settings screen structure"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        prepareAppSettingsScreen(
                page,
                "AS_002"
        );

        markPassed(
                "AS_002 - App Settings screen structure "
                        + "validated successfully"
        );
    }

    // =========================================================
    // AS_003
    // =========================================================

    @Test(priority = 3)
    public void AS_003_VerifyCheckForUpdatesFlow() {

        createExtentTest(
                "AS_003",
                "Verify Check for Updates flow",
                "Open/restore App Settings, tap Check for Updates, "
                        + "validate Google Play Advisor app page, "
                        + "and return to Advisor app"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_003 - Verify Check for Updates flow"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        prepareAppSettingsScreen(
                page,
                "AS_003"
        );

        ReportLogger.step(
                "AS_003 STEP 05 - "
                        + "Validate Check for Updates flow"
        );

        page.validateCheckForUpdatesFlowForAppSettings();

        ReportLogger.pass(
                "AS_003 STEP 05 PASSED - "
                        + "Check for Updates flow validated"
        );

        markPassed(
                "AS_003 - Check for Updates flow "
                        + "validated successfully"
        );
    }

    // =========================================================
    // AS_004
    // =========================================================

    @Test(priority = 4)
    public void AS_004_VerifyChangePinSameExistingPinValidation() {

        createExtentTest(
                "AS_004",
                "Verify Change PIN same existing PIN validation",
                "Open/restore App Settings, open Change PIN, "
                        + "enter current PIN as new PIN, and validate "
                        + "the same-existing-PIN error"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_004 - Verify Change PIN "
                        + "same existing PIN validation"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        prepareAppSettingsScreen(
                page,
                "AS_004"
        );

        ReportLogger.step(
                "AS_004 STEP 05 - "
                        + "Validate Change PIN same existing PIN error"
        );

        page.validateChangePinSameExistingPinErrorForAppSettings();

        ReportLogger.pass(
                "AS_004 STEP 05 PASSED - "
                        + "Change PIN same existing PIN validation passed"
        );

        markPassed(
                "AS_004 - Change PIN negative validation "
                        + "completed successfully"
        );
    }

    // =========================================================
    // AS_005
    // =========================================================

    @Test(priority = 5)
    public void AS_005_VerifyStorageSettingsScreen() {

        createExtentTest(
                "AS_005",
                "Verify Storage Settings screen",
                "Open/restore App Settings, open Storage Settings, "
                        + "and validate Storage, Free Space, and Clear cache"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_005 - Verify Storage Settings screen"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        prepareAppSettingsScreen(
                page,
                "AS_005"
        );

        ReportLogger.step(
                "AS_005 STEP 05 - "
                        + "Validate Storage Settings screen"
        );

        page.validateStorageSettingsScreenForAppSettings();

        ReportLogger.pass(
                "AS_005 STEP 05 PASSED - "
                        + "Storage Settings screen validated"
        );

        markPassed(
                "AS_005 - Storage Settings screen "
                        + "validated successfully"
        );
    }

    // =========================================================
    // AS_006
    // =========================================================

    @Test(priority = 6)
    public void AS_006_VerifyPortfolioSettingsAndSave() {

        createExtentTest(
                "AS_006",
                "Verify Portfolio Settings and Save Changes",
                "Open/restore App Settings, switch to Portfolio tab, "
                        + "validate all portfolio settings fields, "
                        + "tap Save Changes, and validate update message"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_006 - Verify Portfolio Settings "
                        + "and Save Changes"
        );

        AppSettingsPage page =
                getAppSettingsPage();

        prepareAppSettingsScreen(
                page,
                "AS_006"
        );

        ReportLogger.step(
                "AS_006 STEP 05 - "
                        + "Validate Portfolio Settings and Save Changes"
        );

        page.validatePortfolioSettingsAndSaveForAppSettings();

        ReportLogger.pass(
                "AS_006 STEP 05 PASSED - "
                        + "Portfolio Settings and Save Changes validated"
        );

        markPassed(
                "AS_006 - Portfolio Settings and Save Changes "
                        + "validated successfully"
        );
    }

    // =========================================================
    // AS_007
    // =========================================================

    @Test(priority = 7)
    public void AS_007_VerifyChangePinSendsOtp() {

        createExtentTest(
                "AS_007",
                "Verify Change PIN sends OTP",
                "Open Change PIN, enter the configured appPin twice, "
                        + "verify the OTP screen appears, then leave it "
                        + "without changing the PIN"
        );

        ReportLogger.step(
                "Starting test case: "
                        + "AS_007 - Verify Change PIN sends OTP"
        );

        // The configured appPin is entered on both Change PIN screens (never logged). Missing appPin fails fast here.
        String pin = ConfigReader.get("changePinTestPin");

        AppSettingsPage page =
                getAppSettingsPage();

        try {

            prepareAppSettingsScreen(
                    page,
                    "AS_007"
            );

            ReportLogger.step(
                    "AS_007 STEP 05 - "
                            + "Request the Change PIN OTP"
            );

            Assert.assertTrue(
                    page.requestChangePinOtpForAppSettings(pin),
                    "The Change PIN OTP screen did not appear after "
                            + "entering and re-entering the new PIN"
            );

            ReportLogger.pass(
                    "AS_007 STEP 05 PASSED - "
                            + "OTP screen is visible"
            );

            markPassed(
                    "AS_007 - Change PIN sends OTP "
                            + "validated successfully"
            );

        } finally {

            // A failure must never leave the app on the OTP screen.
            if (!page.exitChangePinOtpScreen()) {

                ReportLogger.fail(
                        "AS_007 cleanup could not leave the OTP screen; "
                                + "the next case will try to recover"
                );
            }
        }
    }

    // =========================================================
    // AFTER METHOD
    // =========================================================

    @AfterMethod(alwaysRun = true)
    public void resetAppSettingsScreenAfterEachTest() {

        if (appSettingsPage == null) {
            return;
        }

        try {

            appSettingsPage
                    .resetAppSettingsToAppTabForNextTest();

            ReportLogger.pass(
                    "APP SETTINGS RESET COMPLETED - "
                            + "Ready for next test"
            );

        } catch (AssertionError e) {

            /*
             * AssertionError does NOT extend Exception.
             *
             * This explicit catch prevents one failed navigation from
             * producing repeated TestNG CONFIG_FAILED results.
             */
            ReportLogger.debug(
                    "APP SETTINGS RESET assertion skipped/failed: "
                            + safeMessage(e)
            );

        } catch (Exception e) {

            ReportLogger.debug(
                    "APP SETTINGS RESET skipped/failed: "
                            + safeMessage(e)
            );
        }
    }

    // =========================================================
    // AFTER CLASS
    // =========================================================

    @AfterClass(alwaysRun = true)
    public void cleanupAppSettingsSuiteOnce() {

        if (appSettingsPage == null) {
            return;
        }

        ReportLogger.step(
                "APP SETTINGS FINAL CLEANUP - "
                        + "Return back to Advisor App once after suite"
        );

        try {

            appSettingsPage
                    .returnBackToAdvisorAppSafely();

            ReportLogger.pass(
                    "APP SETTINGS FINAL CLEANUP COMPLETED - "
                            + "Return flow executed once"
            );

        } catch (AssertionError e) {

            ReportLogger.debug(
                    "APP SETTINGS FINAL CLEANUP assertion skipped/failed: "
                            + safeMessage(e)
            );

        } catch (Exception e) {

            ReportLogger.debug(
                    "APP SETTINGS FINAL CLEANUP failed: "
                            + safeMessage(e)
            );
        }
    }

    // =========================================================
    // PAGE OBJECT
    // =========================================================

    private AppSettingsPage getAppSettingsPage() {

        if (appSettingsPage == null) {

            appSettingsPage =
                    new AppSettingsPage(driver);
        }

        return appSettingsPage;
    }

    // =========================================================
    // COMMON APP SETTINGS PREPARATION
    // =========================================================

    private void prepareAppSettingsScreen(
            AppSettingsPage page,
            String caseId
    ) {

        ReportLogger.step(
                caseId
                        + " STEP 01 - Capture Advisor app package"
        );

        page.captureAdvisorAppPackageForAppSettings();

        ReportLogger.pass(
                caseId
                        + " STEP 01 PASSED - "
                        + "Advisor app package captured"
        );

        ReportLogger.step(
                caseId
                        + " STEP 03 - "
                        + "Ensure App Settings screen is ready"
        );

        page.ensureAppSettingsScreenReadyForAppSettings();

        ReportLogger.pass(
                caseId
                        + " STEP 03 PASSED - "
                        + "App Settings screen is ready"
        );

        ReportLogger.step(
                caseId
                        + " STEP 04 - "
                        + "Validate App Settings screen structure"
        );

        page.validateAppSettingsScreenStructureForAppSettings();

        ReportLogger.pass(
                caseId
                        + " STEP 04 PASSED - "
                        + "App Settings screen validated"
        );
    }

    // =========================================================
    // EXTENT REPORT HELPERS
    // =========================================================

    private void createExtentTest(
            String caseId,
            String title,
            String validation
    ) {

        ExtentTest test =
                ExtentManager
                        .getExtentReports()
                        .createTest(
                                caseId
                                        + " - "
                                        + title
                        );

        test.info(
                "Module: App Settings<br>"
                        + "Case ID: "
                        + caseId
                        + "<br>"
                        + "Validation: "
                        + validation
        );

        ExtentTestManager.setTest(test);
    }

    private void markPassed(
            String message
    ) {

        ExtentTestManager
                .getTest()
                .pass(
                        "<span class='badge white-text green'>"
                                + message
                                + "</span>"
                );

        ReportLogger.pass(
                "Completed test case: "
                        + message
        );
    }

    private String safeMessage(
            Throwable throwable
    ) {

        if (throwable == null) {
            return "";
        }

        String message =
                throwable.getMessage();

        if (message == null
                || message.trim().isEmpty()) {

            return throwable
                    .getClass()
                    .getSimpleName();
        }

        return message;
    }
}