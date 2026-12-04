package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.FundDetailsPage;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ModuleScreenKeeper;
import com.valueresearch.utils.ReportLogger;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Locale;

/**
 * Shared setup for the VRSA Fund Details test classes (FundDetailsTest, FundDetailsPaidUserTest,
 * FundDetailsPortfolioCoverageTest). The Fund Details suite was split into several classes so that one
 * failing/long run no longer takes the whole module down; each class prepares its own account session
 * and re-opens Fund Details from search when needed.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * Whenever the account session is re-prepared and Fund Details is no longer open (relaunch/recovery),
 * getFundDetailsPage() re-opens it from search instead of assuming it is still open.
 */
public abstract class FundDetailsBaseTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    protected final ModuleScreenKeeper fundDetailsScreen =
            new ModuleScreenKeeper(() -> new FundDetailsPage(driver).isModuleScreenVisible());

    private AdvisorAccountSession accountSession;

    /**
     * Setup failure captured by the @BeforeMethod below. It is rethrown from the test body (right after the
     * Extent node exists) so that it is reported as that test's own failure. Throwing from @BeforeMethod
     * would make TestNG mark every remaining test as SKIPPED (configuration failure) and leave no Extent node.
     */
    private Throwable setupFailure;

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. The current Fund Details screen is kept only when the
     * verified session is still inside the module; otherwise getFundDetailsPage() re-opens it from search.
     *
     * Fund Details is recognised by its positive anchor (sticky "Invest" + "More" with a section header)
     * BEFORE any back-based recovery, because deep scroll positions expose neither "Go back" nor the
     * bottom navigation. This method never throws: failures are stored and reported by the test itself.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareFundDetailsAccount(@Optional("PASSWORD") String loginMethod) {
        setupFailure = null;

        AuthHelper.LoginMethod method;
        try {
            method = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            setupFailure = new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD", invalid);
            return;
        }

        try {
            prepareAccountSession(method);
        } catch (RuntimeException | AssertionError failure) {
            setupFailure = failure;
            ReportLogger.debug("Fund Details account setup failed; it will be reported by the test: "
                    + failure.getMessage());
        }
    }

    private void prepareAccountSession(AuthHelper.LoginMethod method) {
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
            fundDetailsScreen.markClosed();
        }
        try {
            try {
                beginPrepareWithAnchorCheck();
                accountSession.prepare(MODULE_ACCOUNT, method, fundDetailsScreen::shouldKeepScreen);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                fundDetailsScreen.markClosed();
                beginPrepareWithAnchorCheck();
                accountSession.prepare(MODULE_ACCOUNT, method, fundDetailsScreen::shouldKeepScreen);
            }
        } catch (RuntimeException | AssertionError failure) {
            accountSession.invalidate();
            fundDetailsScreen.markClosed();
            throw failure;
        } finally {
            accountSession.restoreTimingSettings();
        }
        if (!fundDetailsScreen.wasKeptByLastPrepare()) {
            fundDetailsScreen.markClosed();
        }
    }

    /**
     * Positive Fund Details check before prepare() can attempt any back-based recovery. prepare() then keeps
     * the screen through the same anchor (FundDetailsPage.isModuleScreenVisible includes it).
     */
    private void beginPrepareWithAnchorCheck() {
        fundDetailsScreen.beginPrepare();
        if (fundDetailsScreen.isOpened() && new FundDetailsPage(driver).isFundDetailsStickyAnchorVisible()) {
            ReportLogger.step("Fund Details anchor (Invest + More + section header) is visible; keeping the screen, no back recovery");
        }
    }

    @BeforeClass(alwaysRun = true)
    public void resetFundDetailsState() {
        accountSession = null;
        fundDetailsScreen.markClosed();
    }

    protected FundDetailsPage getFundDetailsPage() {
        FundDetailsPage page = new FundDetailsPage(driver);

        if (!fundDetailsScreen.isOpened()) {
            ReportLogger.step("Fund Details page was not opened by FD_001. Opening it now.");
            page.openFundDetailsFromSearch();
            fundDetailsScreen.markOpened();
            return page;
        }

        try {
            page.recoverFundDetailsIfNeeded();
        } catch (Exception recoveryError) {
            ReportLogger.debug("Fund Details recovery failed. Reopening from search. Reason: " + recoveryError.getMessage());
            page.openFundDetailsFromSearch();
            fundDetailsScreen.markOpened();
        }

        return page;
    }

    protected void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("<b>Validation:</b> " + validation);
        ExtentTestManager.setTest(test);

        if (setupFailure != null) {
            Throwable cause = setupFailure;
            setupFailure = null;
            throw new AssertionError(caseId + " blocked by account/session setup failure: " + cause.getMessage(), cause);
        }
    }
}
