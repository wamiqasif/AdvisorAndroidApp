package com.valueresearch.tests;

import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.StockAnalystsChoiceDemergerPage;
import com.valueresearch.pages.StockAnalystsChoiceMergerPage.Tab;
import com.valueresearch.pages.components.DemergerRows.DemergedRow;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.WebDriverException;
import org.testng.ITestResult;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Stock Analyst's Choice demerged rows for an active VRSA subscriber (functional checks only).
 * Each test starts on the Analyst's Choice list of its own tab, scrolled to the top.
 */
public class StockAnalystsChoiceDemergerTest extends BaseTest {

    private StockAnalystsChoiceDemergerPage page;
    private AndroidDriver pageDriver;
    // The active account is verified once per driver session; later tests only check the session is still usable.
    private AndroidDriver verifiedDriver;
    private String verifiedSessionId;

    @BeforeClass(alwaysRun = true)
    public void resetDemergerPage() {
        page = null;
        pageDriver = null;
        clearVerifiedAccount();
    }

    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareAnalystsChoice(Method method, @Optional("PASSWORD") String selectedMethod) {
        ExtentTestManager.setTest(ExtentManager.getExtentReports().createTest(
                method.getName() + " - " + method.getAnnotation(Test.class).description()));
        AuthHelper.LoginMethod loginMethod = AuthHelper.LoginMethod.valueOf(
                selectedMethod.trim().toUpperCase(Locale.ROOT));
        if (page == null || !page.isForDriver(driver) || pageDriver != driver) {
            page = new StockAnalystsChoiceDemergerPage(driver, loginMethod);
            pageDriver = driver;
            clearVerifiedAccount();
        }
        try {
            ensureActiveSubscriber();
            page.openAnalystsChoice();
            page.selectTab(tabFor(method));
            page.scrollListToTop();
            page.ensureDefaultSort();
        } catch (RuntimeException | AssertionError setupFailure) {
            clearVerifiedAccount();
            ReportLogger.fail("Analyst's Choice preparation failed: " + ReportLogger.summary(setupFailure));
            throw setupFailure;
        }
    }

    @AfterMethod(alwaysRun = true)
    public void finishDemergerTest(ITestResult result) {
        logCompletion(result);
        if (page == null) {
            return;
        }
        try {
            page.restoreTimingSettings();
        } catch (WebDriverException unusableSession) {
            ReportLogger.console("WARN", "Timing settings not restored, driver session unusable: "
                    + ReportLogger.summary(unusableSession));
        }
    }

    // ------------------------------------------------------------------ Hold

    @Test(priority = 1, groups = {"analyst-choice-demerger", "regression", "smoke"},
            description = "Hold: every demerged row is '<Stock>' over '(De-merged from <Parent>)'")
    public void DM_01_VerifyDemergedRowFormatOnHold() {
        page.verifyRowFormat(page.requireDemergedRows());
    }

    @Test(priority = 2, groups = {"analyst-choice-demerger", "regression"},
            description = "Hold: a demerged row is a normal row (checkbox cell, View, no chevron) and tapping shows no sub-rows")
    public void DM_02_VerifyDemergedRowIsNormalRowOnHold() {
        DemergedRow row = page.requireFirstDemergedRow();
        page.verifyNormalRowStructure(row);
        page.tapAndVerifyNoSubRows(row);
    }

    @Test(priority = 3, groups = {"analyst-choice-demerger", "regression"},
            description = "Hold: tapping a demerged row opens its stock drawer; closing returns to the list")
    public void DM_03_VerifyDemergedRowDrawerOnHold() {
        page.verifyDrawerAndClose(page.requireFirstDemergedRow());
    }

    // ------------------------------------------------------------------ Sell and Buy

    @Test(priority = 4, groups = {"analyst-choice-demerger", "regression"},
            description = "Sell: demerged row format, structure and drawer (fails when none exists)")
    public void DM_04_VerifyDemergerFlowOnSell() {
        runFullFlow(page.requireDemergedRows());
    }

    @Test(priority = 5, groups = {"analyst-choice-demerger", "regression"},
            description = "Buy: demerger flow when a demerged row exists, otherwise skipped")
    public void DM_05_VerifyDemergerFlowOnBuy() {
        List<DemergedRow> rows = page.scanAllDemergedRows();
        if (rows.isEmpty()) {
            throw new SkipException("No demerger case on Buy tab");
        }
        runFullFlow(rows);
    }

    /** DM_01 to DM_03 on a tab: format of every row, then structure, tap and drawer of the first one. */
    private void runFullFlow(List<DemergedRow> rows) {
        page.verifyRowFormat(rows);
        DemergedRow first = page.requireFirstDemergedRow();
        page.verifyNormalRowStructure(first);
        page.tapAndVerifyNoSubRows(first);
        page.verifyDrawerAndClose(first);
    }

    // ------------------------------------------------------------------ setup helpers

    private static Tab tabFor(Method method) {
        String name = method.getName();
        if (name.startsWith("DM_04")) {
            return Tab.SELL;
        }
        if (name.startsWith("DM_05")) {
            return Tab.BUY;
        }
        return Tab.HOLD;
    }

    private void ensureActiveSubscriber() {
        String sessionId = driver.getSessionId() == null ? "" : driver.getSessionId().toString();
        if (sessionId.isEmpty()) {
            throw new IllegalStateException("An active Appium session is required before account preparation");
        }
        boolean sameVerifiedSession = verifiedDriver == driver && sessionId.equals(verifiedSessionId);
        if (sameVerifiedSession && page.reuseVerifiedActiveSession()) {
            return;
        }
        clearVerifiedAccount();
        page.verifyActiveSubscriber();
        verifiedDriver = driver;
        verifiedSessionId = sessionId;
    }

    private void clearVerifiedAccount() {
        verifiedDriver = null;
        verifiedSessionId = null;
    }

    /** One line, to the console and the report, with the outcome and duration of the test that just finished. */
    private void logCompletion(ITestResult result) {
        long end = result.getEndMillis() > 0 ? result.getEndMillis() : System.currentTimeMillis();
        String seconds = String.format(Locale.ROOT, "%.1f", Math.max(0, end - result.getStartMillis()) / 1000.0);
        String name = result.getMethod().getMethodName();
        Throwable error = result.getThrowable();
        switch (result.getStatus()) {
            case ITestResult.SUCCESS -> ReportLogger.pass("[TEST] " + name + " PASSED in " + seconds + " s");
            case ITestResult.FAILURE -> ReportLogger.fail("[TEST] " + name + " FAILED in " + seconds + " s: "
                    + firstChars(error == null ? "no error reported" : ReportLogger.summary(error), 100));
            case ITestResult.SKIP -> ReportLogger.info("[TEST] " + name + " SKIPPED: "
                    + (error == null ? "no reason reported" : firstChars(ReportLogger.summary(error), 100)));
            default -> ReportLogger.info("[TEST] " + name + " finished with status " + result.getStatus()
                    + " in " + seconds + " s");
        }
    }

    private static String firstChars(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
