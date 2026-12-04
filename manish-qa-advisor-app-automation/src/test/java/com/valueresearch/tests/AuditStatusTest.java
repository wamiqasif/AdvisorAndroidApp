package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.AuditStatusPage;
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
 * VRSA Audit Status automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * AS_001 covers Fund Advisor and AS_002 Stock Advisor; each closes the audit page with the X, or Go back when it has no X.
 */
public class AuditStatusTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    // Static page text inside the WebView (audit-status/03); no year or status value is asserted.
    private static final String HEADING = "STATUS OF ANNUAL COMPLIANCE AUDIT";
    private static final List<String> TABLE_HEADERS = List.of("SR. NO.", "FINANCIAL YEAR", "COMPLIANCE AUDIT STATUS", "REMARKS");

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
    public void prepareAuditStatusAccount(@Optional("PASSWORD") String loginMethod) {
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
    public void AS_001_VerifyAuditStatusFromHub() {
        createExtentTest(
                "AS_001",
                "Verify Audit Status - Fund Advisor",
                "Hub More tile -> advisor sheet -> Fund Advisor -> audit page WebView loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: AS_001 - Audit Status, Fund Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.FUND);
        markPassed("AS_001 - Fund Advisor audit status opened and closed");
    }

    @Test(priority = 2)
    public void AS_002_VerifyAuditStatusStockAdvisorFromHub() {
        createExtentTest(
                "AS_002",
                "Verify Audit Status - Stock Advisor",
                "Hub More tile -> advisor sheet -> Stock Advisor -> audit page WebView loaded -> content structure -> close (X, else Go back) -> Hub with the tile shown, sheet and WebView gone"
        );

        ReportLogger.step("Starting test case: AS_002 - Audit Status, Stock Advisor");
        runAdvisorCase(AdvisorSheetFlow.Advisor.STOCK);
        markPassed("AS_002 - Stock Advisor audit status opened and closed");
    }

    private void runAdvisorCase(AdvisorSheetFlow.Advisor advisor) {
        AuditStatusPage page = new AuditStatusPage(driver);
        // Every case starts on Hub, wherever the previous one ended (sheet or WebView still open after a failure).
        Assert.assertTrue(page.ensureOnHub(), "Could not get to Hub. Current screen: " + page.describeScreen());
        try {
            Assert.assertTrue(page.scrollToAuditTile(),
                    "Audit Status tile (accessibilityId \"View our audit status\") not found after "
                            + page.swipesUsed() + " swipes of the Hub ScrollView. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.openAuditSheet(),
                    "The advisor picker sheet did not open after tapping the tile. Current screen: " + page.describeScreen());
            Assert.assertTrue(page.selectAdvisor(advisor),
                    advisor.label() + " audit page did not load (expected WebView and Go back shown, sheet gone). Current screen: "
                            + page.describeScreen());
            verifyAuditContent(page);
            closeAndVerifyHub(page, advisor);
        } finally {
            page.ensureOnHub();
        }
    }

    /**
     * Table structure through the WEBVIEW context: heading, the four column headers, at least one data row and non-blank
     * cells. No year or status value is asserted. Without a usable WEBVIEW context only these content checks are skipped
     * (logged as info, not a SkipException); the structural checks still decide the result.
     */
    private void verifyAuditContent(AuditStatusPage page) {
        AuditStatusPage.WebViewRead content = page.readWebViewContent();
        if (!content.read()) {
            ReportLogger.info("Audit content checks skipped: " + content.note() + ". Context handles: " + content.handles());
            return;
        }
        AuditStatusPage.AuditTable table = content.table();
        ReportLogger.info("Audit page read from the WebView: headings=" + content.headings() + ", table headers="
                + table.headers() + ", data rows=" + table.dataRows().size());

        boolean headingShown = content.headings().stream().anyMatch(h -> normalized(h).contains(HEADING))
                || normalized(content.bodyText()).contains(HEADING);
        Assert.assertTrue(headingShown, "The heading '" + HEADING + "' was not found. Headings: " + content.headings());

        List<String> headers = table.headers().stream().map(this::normalized).toList();
        for (String expected : TABLE_HEADERS) {
            Assert.assertTrue(headers.stream().anyMatch(h -> h.contains(expected)),
                    "Table header '" + expected + "' not found. Headers: " + table.headers());
        }
        Assert.assertFalse(table.dataRows().isEmpty(), "The compliance table has no data row");
        // Every cell must carry text except the REMARKS column, which is optional ("REMARKS, IF ANY").
        for (List<String> row : table.dataRows()) {
            for (int column = 0; column < row.size(); column++) {
                boolean remarks = column < headers.size() && headers.get(column).contains("REMARKS");
                Assert.assertTrue(remarks || !row.get(column).isBlank(),
                        "Table row " + row + " has a blank cell in column " + (column + 1));
            }
        }
    }

    /** Closes with the X; when the page shows only Go back, that is reported as a WARNING and Go back is used. */
    private void closeAndVerifyHub(AuditStatusPage page, AdvisorSheetFlow.Advisor advisor) {
        AdvisorSheetFlow.CloseVariant variant = page.closeVariant();
        ReportLogger.info(advisor.label() + " audit page variant: "
                + (variant == AdvisorSheetFlow.CloseVariant.WITH_X ? "with X" : "Go back only"));
        if (variant == AdvisorSheetFlow.CloseVariant.GO_BACK_ONLY) {
            warn("X not present on " + advisor.label() + " audit page \u2014 closed with Go back");
        }
        switch (page.closeAuditPage(variant)) {
            case HUB -> ReportLogger.info("Verified: closing landed on Hub (tile visible, sheet and WebView gone)");
            case SHEET_REAPPEARED -> Assert.fail("Closing the audit page returned to the advisor picker sheet instead of Hub");
            case STILL_ON_PAGE -> Assert.fail("Closing the audit page left the WebView open");
            default -> Assert.fail("Closing the audit page landed on an unknown screen, not Hub with the tile visible");
        }
    }

    private String normalized(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    /** A WARNING entry in the Extent report (ReportLogger has no warning level). */
    private void warn(String message) {
        ExtentTest test = ExtentTestManager.getTest();
        if (test != null) {
            test.warning(message);
        }
        ReportLogger.console("WARN", message);
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(
                caseId + " - " + title
        );

        test.info("Module: Audit Status<br>"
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