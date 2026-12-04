package com.valueresearch.tests;

import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.StockAnalystsChoiceMergerPage;
import com.valueresearch.pages.components.MergerRows.MergedRow;
import com.valueresearch.pages.StockAnalystsChoiceMergerPage.Tab;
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

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Stock Analyst's Choice merger rows for an active VRSA subscriber (functional checks only).
 * Each test starts on the Analyst's Choice list of its own tab, scrolled to the top, with no merged row expanded.
 */
public class StockAnalystsChoiceMergerTest extends BaseTest {

    private StockAnalystsChoiceMergerPage page;
    private AndroidDriver pageDriver;
    // The active account is verified once per driver session; later tests only check the session is still usable.
    private AndroidDriver verifiedDriver;
    private String verifiedSessionId;

    @BeforeClass(alwaysRun = true)
    public void resetMergerPage() {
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
            page = new StockAnalystsChoiceMergerPage(driver, loginMethod);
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
    public void finishMergerTest(ITestResult result) {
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

    // ------------------------------------------------------------------ Buy

    @Test(priority = 1, groups = {"analyst-choice-merger", "regression", "smoke"},
            description = "Buy: a merged row is collapsed by default")
    public void MD_01_VerifyMergedRowCollapsedOnBuy() {
        MergedRow row = page.requireMergedRow();
        page.verifyCollapsed(row);
    }

    @Test(priority = 2, groups = {"analyst-choice-merger", "regression", "smoke"},
            description = "Buy: tapping a merged row shows its sub-rows and opens no drawer")
    public void MD_02_VerifyMergedRowExpandsOnBuy() {
        MergedRow row = page.requireMergedRow();
        BufferedImage collapsedChevron = page.captureChevron(row);
        MergedRow expanded = page.expandAndVerify(row);
        page.verifyChevronFlipped(collapsedChevron, expanded);
    }

    @Test(priority = 3, groups = {"analyst-choice-merger", "regression"},
            description = "Buy: each sub-row opens its stock drawer and dismissing it keeps the merged row expanded")
    public void MD_03_VerifySubRowDrawersOnBuy() {
        MergedRow row = page.requireMergedRow();
        MergedRow expanded = page.expandAndVerify(row);
        page.verifySubRowDrawers(expanded);
    }

    @Test(priority = 4, groups = {"analyst-choice-merger", "regression"},
            description = "Buy: collapsing a merged row hides its sub-rows and keeps the stock order")
    public void MD_04_VerifyMergedRowCollapsesOnBuy() {
        MergedRow row = page.requireMergedRow();
        java.util.Optional<String> next = page.firstStockAfter(row);
        if (next.isEmpty()) {
            throw new SkipException("The merged row is the last row on the Buy list; no following stock to compare");
        }
        BufferedImage collapsedChevron = page.captureChevron(row);
        MergedRow expanded = page.expandAndVerify(row);
        page.verifyChevronFlipped(collapsedChevron, expanded);
        page.collapseAndVerify(expanded, collapsedChevron, next);
    }

    // ------------------------------------------------------------------ Hold and Sell

    @Test(priority = 5, groups = {"analyst-choice-merger", "regression"},
            description = "Hold: merged row collapsed, expands, sub-row drawers open, collapses again")
    public void MD_05_VerifyMergerFlowOnHold() {
        runFullFlow(page.requireMergedRow());
    }

    @Test(priority = 6, groups = {"analyst-choice-merger", "regression"},
            description = "Sell: merger flow when a merged row exists, otherwise skipped")
    public void MD_06_VerifyMergerFlowOnSell() {
        MergedRow row = page.locateMergedRow()
                .orElseThrow(() -> new SkipException("No merger case on Sell tab"));
        runFullFlow(row);
    }

    /** MD_01 to MD_04 on one merged row: collapsed, expand (chevron flips), drawers, collapse (chevron restored). */
    private void runFullFlow(MergedRow row) {
        page.verifyCollapsed(row);
        java.util.Optional<String> next = page.firstStockAfter(row);
        BufferedImage collapsedChevron = page.captureChevron(row);
        MergedRow expanded = page.expandAndVerify(row);
        page.verifyChevronFlipped(collapsedChevron, expanded);
        page.verifySubRowDrawers(expanded);
        page.collapseAndVerify(expanded, collapsedChevron, next);
    }

    // ------------------------------------------------------------------ setup helpers

    private static Tab tabFor(Method method) {
        String name = method.getName();
        if (name.startsWith("MD_05")) {
            return Tab.HOLD;
        }
        if (name.startsWith("MD_06")) {
            return Tab.SELL;
        }
        return Tab.BUY;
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
