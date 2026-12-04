package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.InvestorCharterPage;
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
 * VRSA Investor Charter automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * ICH_001 covers Fund Advisor and ICH_002 Stock Advisor, both through the shared AdvisorSheetFlow.
 */
public class InvestorCharterTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    // Static section/heading text inside the WebView; no charter body text beyond these section names is asserted.
    private static final String HEADING = "investor charter";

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
    public void prepareInvestorCharterAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void ICH_001_VerifyInvestorCharterFromHub() {
        createExtentTest(
                "ICH_001",
                "Verify Investor Charter - Fund Advisor",
                "Hub More tile -> advisor sheet -> Fund Advisor -> charter WebView loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: ICH_001 - Investor Charter, Fund Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.FUND);
        markPassed("ICH_001 - Fund Advisor investor charter opened and closed");
    }

    @Test(priority = 2)
    public void ICH_002_VerifyInvestorCharterStockAdvisorFromHub() {
        createExtentTest(
                "ICH_002",
                "Verify Investor Charter - Stock Advisor",
                "Hub More tile -> advisor sheet -> Stock Advisor -> charter WebView loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: ICH_002 - Investor Charter, Stock Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.STOCK);
        markPassed("ICH_002 - Stock Advisor investor charter opened and closed");
    }

    private void runAdvisorCase(AdvisorSheetFlow.Advisor advisor) {
        InvestorCharterPage page = new InvestorCharterPage(driver);
        // Every case starts on Hub, wherever the previous one ended (sheet or WebView still open after a failure).
        Assert.assertTrue(page.ensureOnHub(), "Could not get to Hub. Current screen: " + page.describeScreen());
        try {
            Assert.assertTrue(page.scrollToCharterTile(),
                    "Investor Charter tile (accessibilityId \"" + InvestorCharterPage.TILE + "\") not found after "
                            + page.swipesUsed() + " swipes of the Hub ScrollView. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.openCharterSheet(),
                    "The advisor picker sheet did not open after tapping the tile. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.selectAdvisor(advisor),
                    advisor.label() + " charter page did not load (expected WebView and Go back shown, sheet gone). Current screen: "
                            + page.describeScreen());
            verifyCharterContent(page);
            closeAndVerifyHub(page, advisor);
        } finally {
            page.ensureOnHub();
        }
    }

    /**
     * Structure/heading checks through the WEBVIEW context: the charter heading and the Vision/Mission, Investment Adviser
     * and Investors sections. Without a usable WEBVIEW context only these content checks are skipped (logged as info, not
     * a SkipException); the structural checks still decide the result. The sheet title is never used as evidence.
     */
    private void verifyCharterContent(InvestorCharterPage page) {
        AdvisorSheetFlow.WebViewContent content = page.readWebViewContent();
        if (!content.read()) {
            ReportLogger.info("Investor charter content checks skipped: " + content.note() + ". Context handles: " + content.handles());
            return;
        }
        ReportLogger.info("Charter read from the WebView: url=" + content.url() + ", headings=" + content.headings());
        String body = content.bodyText().toLowerCase(Locale.ROOT);
        boolean headingShown = content.headings().stream().anyMatch(h -> h.toLowerCase(Locale.ROOT).contains(HEADING))
                || body.contains(HEADING);
        Assert.assertTrue(headingShown, "No heading contains '" + HEADING + "'. Headings: " + content.headings());
        Assert.assertTrue(body.contains("vision") || body.contains("mission"),
                "The charter has no Vision / Mission section");
        Assert.assertTrue(body.contains("investment adviser"), "The charter has no 'Investment Adviser' section");
        Assert.assertTrue(body.contains("investors"), "The charter has no 'Investors' section");
    }

    /** Closes with the X; Go back only is reported as a WARNING by the flow. Hub, tile visible, is required. */
    private void closeAndVerifyHub(InvestorCharterPage page, AdvisorSheetFlow.Advisor advisor) {
        AdvisorSheetFlow.CloseOutcome outcome = page.closeToHub(advisor);
        ReportLogger.info(advisor.label() + " charter page close variant: "
                + (outcome.variant() == AdvisorSheetFlow.CloseVariant.WITH_X ? "with X" : "Go back only"));
        if (outcome.sheetReappeared()) {
            ReportLogger.step("The advisor sheet reappeared after closing and was closed with the Android back key");
        }
        switch (outcome.result()) {
            case HUB -> ReportLogger.info("Verified: closing landed on Hub (tile visible, sheet and WebView gone)");
            case SHEET_REAPPEARED -> Assert.fail("Closing the charter page left the advisor picker sheet open instead of Hub");
            case STILL_ON_PAGE -> Assert.fail("Closing the charter page left the WebView open");
            default -> Assert.fail("Closing the charter page landed on an unknown screen, not Hub with the tile visible: "
                    + page.describeScreen());
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: Investor Charter<br>"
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
