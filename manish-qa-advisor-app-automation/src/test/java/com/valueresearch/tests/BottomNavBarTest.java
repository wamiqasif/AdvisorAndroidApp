package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.BottomNavBarPage;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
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
 * VRSA Bottom Navigation Bar automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 */
public class BottomNavBarTest extends BaseTest {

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
    public void prepareBottomNavAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void BN_001_VerifyFundsTabOpens() {
        createExtentTest(
                "BN_001",
                "Verify Funds bottom tab opens",
                "Login/session check, tap Funds bottom tab, and validate Funds screen markers"
        );

        ReportLogger.step("Starting test case: BN_001 - Verify Funds bottom tab opens");
        getBottomNavBarPage().verifyFundsTabOpens();
        markPassed("BN_001 - Funds bottom tab validated successfully");
    }

    @Test(priority = 2)
    public void BN_002_VerifyStocksTabOpens() {
        createExtentTest(
                "BN_002",
                "Verify Stocks bottom tab opens",
                "Restore login/session if required, tap Stocks, and validate Stock Advisor markers"
        );

        ReportLogger.step("Starting test case: BN_002 - Verify Stocks bottom tab opens");
        getBottomNavBarPage().verifyStocksTabOpens();
        markPassed("BN_002 - Stocks bottom tab validated successfully");
    }

    @Test(priority = 3)
    public void BN_003_VerifyPortfolioTabOpens() {
        createExtentTest(
                "BN_003",
                "Verify Portfolio bottom tab opens",
                "Restore login/session if required, tap Portfolio, and validate portfolio markers"
        );

        ReportLogger.step("Starting test case: BN_003 - Verify Portfolio bottom tab opens");
        getBottomNavBarPage().verifyPortfolioTabOpens();
        markPassed("BN_003 - Portfolio bottom tab validated successfully");
    }

    @Test(priority = 4)
    public void BN_004_VerifyHubTabOpens() {
        createExtentTest(
                "BN_004",
                "Verify Hub bottom tab opens",
                "Restore login/session if required, tap Hub, and validate Hub/Profile markers"
        );

        ReportLogger.step("Starting test case: BN_004 - Verify Hub bottom tab opens");
        getBottomNavBarPage().verifyHubTabOpens();
        markPassed("BN_004 - Hub bottom tab validated successfully");
    }

    @Test(priority = 5)
    public void BN_005_VerifyAllBottomNavLabelsVisible() {
        createExtentTest(
                "BN_005",
                "Verify all bottom nav labels are visible",
                "Restore login/session and validate Funds, Stocks, Portfolio, and Hub labels"
        );

        ReportLogger.step("Starting test case: BN_005 - Verify all bottom nav labels are visible");
        getBottomNavBarPage().verifyAllBottomNavLabelsVisible();
        markPassed("BN_005 - All bottom nav labels validated successfully");
    }

    @Test(priority = 6)
    public void BN_006_VerifyActiveTabChangesAfterEachTap() {
        createExtentTest(
                "BN_006",
                "Verify active tab/content changes after each tap",
                "Restore login/session, tap all four tabs, and validate target screen markers"
        );

        ReportLogger.step("Starting test case: BN_006 - Verify active tab/content changes after each tap");
        getBottomNavBarPage().verifyActiveTabChangesAfterEachTap();
        markPassed("BN_006 - Active tab/content change validated successfully");
    }

    @Test(priority = 7)
    public void BN_007_VerifySelectedFundsTabRetapDoesNotCrash() {
        createExtentTest(
                "BN_007",
                "Negative: verify selected Funds tab re-tap does not crash",
                "Restore login/session, re-tap Funds, and validate the app remains responsive"
        );

        ReportLogger.step("Starting test case: BN_007 - Negative selected Funds tab re-tap validation");
        getBottomNavBarPage().verifySelectedFundsTabRetapDoesNotCrashOrNavigateUnexpectedly();
        markPassed("BN_007 - Selected Funds tab re-tap validation passed");
    }

    @Test(priority = 8)
    public void BN_008_VerifyRapidBottomTabSwitchingStability() {
        createExtentTest(
                "BN_008",
                "Verify rapid bottom tab switching stability",
                "Restore login/session, rapidly switch across all four tabs, and validate stability"
        );

        ReportLogger.step("Starting test case: BN_008 - Verify rapid bottom tab switching stability");
        getBottomNavBarPage().verifyRapidBottomTabSwitchingStability();
        markPassed("BN_008 - Rapid bottom tab switching stability validated successfully");
    }

    @Test(priority = 9)
    public void BN_009_VerifyNoCrashOrAnrAfterBottomNavSwitching() {
        createExtentTest(
                "BN_009",
                "Verify no crash/ANR after bottom nav switching",
                "Restore login/session, perform controlled switching, and validate no crash/ANR"
        );

        ReportLogger.step("Starting test case: BN_009 - Verify no crash/ANR after bottom nav switching");
        getBottomNavBarPage().verifyNoCrashOrAnrAfterBottomNavSwitching();
        markPassed("BN_009 - No crash/ANR after bottom nav switching validated successfully");
    }

    @Test(priority = 10)
    public void BN_010_VerifyReturnToFundsTab() {
        createExtentTest(
                "BN_010",
                "Verify final navigation returns to Funds tab",
                "Restore login/session, tap Funds, and validate Funds screen markers"
        );

        ReportLogger.step("Starting test case: BN_010 - Verify final navigation returns to Funds tab");
        getBottomNavBarPage().verifyReturnToFundsTab();
        markPassed("BN_010 - Final navigation to Funds tab validated successfully");
    }

    /**
     * Always creates the page object from the current driver. This is important
     * after automatic recovery because the old page object would still contain
     * the dead AndroidDriver session.
     */
    private BottomNavBarPage getBottomNavBarPage() {
        return new BottomNavBarPage(driver, accountSession);
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );
        ExtentTestManager.setTest(test);

        ExtentTestManager.getTest().info(
                "Module: Bottom Nav Bar<br>"
                        + "Case ID: " + caseId + "<br>"
                        + "Validation: " + validation
        );
    }

    private void markPassed(String message) {
        ExtentTestManager.getTest().pass(
                "<span class='badge white-text green'>"
                        + message
                        + "</span>"
        );
        ReportLogger.pass("Completed test case: " + message);
    }
}