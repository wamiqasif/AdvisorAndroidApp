package com.valueresearch.tests;

import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.CombinedLandingPage;
import com.valueresearch.pages.VRSALandingPage;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TestDataReader;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.WebDriverException;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.util.Locale;

/** VRSA landing page for a free (non-subscriber) user. One session is reused; every test starts on the VRSA landing. */
public class VRSALandingTest extends BaseTest {

    private CombinedLandingPage combinedPage;
    private VRSALandingPage vrsaPage;
    private AndroidDriver pagesDriver;

    @BeforeClass(alwaysRun = true)
    public void resetVrsaPages() {
        combinedPage = null;
        vrsaPage = null;
        pagesDriver = null;
    }

    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareVrsaLanding(Method method, @Optional("PASSWORD") String selectedMethod) {
        ExtentTestManager.setTest(ExtentManager.getExtentReports().createTest(
                method.getName() + " - " + method.getAnnotation(Test.class).description()));
        AuthHelper.LoginMethod loginMethod = AuthHelper.LoginMethod.valueOf(
                selectedMethod.trim().toUpperCase(Locale.ROOT));
        boolean prepared = false;
        try {
            if (vrsaPage == null || !vrsaPage.isForDriver(driver) || pagesDriver != driver) {
                vrsaPage = new VRSALandingPage(driver);
                combinedPage = new CombinedLandingPage(driver);
                pagesDriver = driver;
            }
            // A previous test may have failed inside Chrome or Gmail.
            vrsaPage.bringAppToForeground();
            // A previous legal-page test may have failed inside a WebView context or on the legal page.
            vrsaPage.recoverFromLegalPage();
            // On the landing (marker or any section anchor, possibly mid-page) there is nothing to do.
            if (!vrsaPage.isLandingDisplayed()) {
                ReportLogger.step("VRSA landing not shown; opening it from the Combined Landing");
                combinedPage.ensureNonSubscriberLanding(loginMethod);
                combinedPage.openStockAdvisor();
                vrsaPage.waitForLanding("VRSA landing opened from the Stock Advisor card");
            }
            prepared = true;
        } finally {
            if (!prepared && vrsaPage != null) {
                // Report where the app actually was; the original failure still propagates.
                ReportLogger.fail("VRSA landing preparation failed. " + vrsaPage.describeScreen());
            }
        }
    }

    @AfterMethod(alwaysRun = true)
    public void recoverVrsaLanding(ITestResult result) {
        logCompletion(result);
        try {
            try {
                if (vrsaPage != null) {
                    vrsaPage.recoverToLanding();
                }
            } finally {
                if (combinedPage != null) {
                    combinedPage.restoreTimingSettings();
                }
            }
        } catch (WebDriverException unusableSession) {
            // UiAutomator2 crashed or the session died: nothing can be recovered, and the report stays untouched.
            ReportLogger.console("WARN", "VRSA recovery skipped, driver session unusable: "
                    + ReportLogger.summary(unusableSession));
        }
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

    @Test(priority = 1, groups = {"vrsa-landing", "regression", "smoke"},
            description = "Non-subscriber: Combined Landing -> Stock Advisor opens VRSA landing")
    public void VL_001_VerifyNonSubscriberOpensVrsaLanding() {
        vrsaPage.scrollToTop();
        ReportLogger.step("Go back from Stock Advisor to the Combined Landing");
        combinedPage.returnFromStockAdvisor();
        combinedPage.verifyCombinedLandingDisplayed();
        ReportLogger.step("Open Stock Advisor from the Combined Landing");
        combinedPage.openStockAdvisor();
        vrsaPage.waitForLanding("Stock Advisor opened the VRSA landing");
    }

    @Test(priority = 2, groups = {"vrsa-landing", "regression"}, description = "Verify hero copy")
    public void VL_002_VerifyHero() {
        vrsaPage.verifyHero();
    }

    @Test(priority = 3, groups = {"vrsa-landing", "regression"}, description = "Verify stats copy")
    public void VL_003_VerifyStats() {
        vrsaPage.verifyStats();
    }

    @Test(priority = 4, groups = {"vrsa-landing", "regression"}, description = "Verify founder copy")
    public void VL_004_VerifyFounder() {
        vrsaPage.verifyFounder();
    }

    @Test(priority = 5, groups = {"vrsa-landing", "regression"}, description = "Verify testimonials copy and cards 1-4")
    public void VL_005_VerifyTestimonials() {
        vrsaPage.verifyTestimonials();
    }

    @Test(priority = 6, groups = {"vrsa-landing", "regression"}, description = "Verify live section copy")
    public void VL_006_VerifyLive() {
        vrsaPage.verifyLive();
    }

    @Test(priority = 7, groups = {"vrsa-landing", "regression"}, description = "Verify includes copy and cards 1-6")
    public void VL_007_VerifyIncludes() {
        vrsaPage.verifyIncludes();
    }

    @Test(priority = 8, groups = {"vrsa-landing", "regression"}, description = "Verify process copy")
    public void VL_008_VerifyProcess() {
        vrsaPage.verifyProcess();
    }

    @Test(priority = 9, groups = {"vrsa-landing", "regression"}, description = "Verify fit copy")
    public void VL_009_VerifyFit() {
        vrsaPage.verifyFit();
    }

    @Test(priority = 10, groups = {"vrsa-landing", "regression"}, description = "Verify pricing copy")
    public void VL_010_VerifyPricing() {
        vrsaPage.verifyPricing();
    }

    @Test(priority = 11, groups = {"vrsa-landing", "regression"},
            description = "Hero Subscribe scrolls to the pricing CTA")
    public void VL_011_VerifyHeroSubscribeScrollsToPricingCta() {
        vrsaPage.scrollToTop();
        vrsaPage.tapHeroSubscribe();
        vrsaPage.verifyPricingCtaVisible();
    }

    @Test(priority = 12, groups = {"vrsa-landing", "regression", "smoke"},
            description = "Pricing CTA opens the payment page; Go back returns to the landing")
    public void VL_012_VerifyPricingCtaPaymentPageAndGoBack() {
        vrsaPage.openPaymentPage();
        vrsaPage.verifyPaymentPage();
        vrsaPage.returnFromPaymentPage();
    }

    @Test(priority = 13, groups = {"vrsa-landing", "regression"}, description = "Verify FAQ questions q1-q7 and answers")
    public void VL_013_VerifyFaqQuestionsAndAnswers() {
        vrsaPage.verifyFaq();
    }

    @Test(priority = 14, groups = {"vrsa-landing", "regression", "external-apps"},
            description = "FAQ sample report opens the Chrome PDF; device back returns to the landing")
    public void VL_014_VerifyFaqSampleReportOpensPdfAndBack() {
        vrsaPage.openSampleReport(TestDataReader.getList("vrsa-landing", "faq.q5").get(0));
        vrsaPage.verifySampleReport();
        vrsaPage.backFromExternalApp();
    }

    @Test(priority = 15, groups = {"vrsa-landing", "regression", "external-apps"},
            description = "FAQ email opens Gmail compose with the recipient; device back returns to the landing")
    public void VL_015_VerifyFaqEmailOpensGmailComposeAndBack() {
        vrsaPage.openEmail(TestDataReader.getList("vrsa-landing", "faq.q6").get(0));
        vrsaPage.verifyEmailCompose();
        vrsaPage.backFromExternalApp();
    }

    @Test(priority = 16, groups = {"vrsa-landing", "regression"}, description = "Verify footer copy")
    public void VL_016_VerifyFooter() {
        vrsaPage.verifyFooter();
    }

    @Test(priority = 17, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 1 (legalPages[0]): opens its page, content matches, Go back returns to the landing")
    public void VL_017_VerifyFooterLegalPage1() {
        vrsaPage.verifyLegalPage(0);
    }

    @Test(priority = 18, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 2 (legalPages[1]): opens its page, content matches, Go back returns to the landing")
    public void VL_018_VerifyFooterLegalPage2() {
        vrsaPage.verifyLegalPage(1);
    }

    @Test(priority = 19, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 3 (legalPages[2]): opens its page, content matches, Go back returns to the landing")
    public void VL_019_VerifyFooterLegalPage3() {
        vrsaPage.verifyLegalPage(2);
    }

    @Test(priority = 20, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 4 (legalPages[3]): opens its page, content matches, Go back returns to the landing")
    public void VL_020_VerifyFooterLegalPage4() {
        vrsaPage.verifyLegalPage(3);
    }

    @Test(priority = 21, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 5 (legalPages[4]): opens its page, content matches, Go back returns to the landing")
    public void VL_021_VerifyFooterLegalPage5() {
        vrsaPage.verifyLegalPage(4);
    }

    @Test(priority = 22, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 6 (legalPages[5]): opens its page, content matches, Go back returns to the landing")
    public void VL_022_VerifyFooterLegalPage6() {
        vrsaPage.verifyLegalPage(5);
    }

    @Test(priority = 23, groups = {"vrsa-landing", "regression"},
            description = "Footer legal link 7 (legalPages[6]): opens its page, content matches, Go back returns to the landing")
    public void VL_023_VerifyFooterLegalPage7() {
        vrsaPage.verifyLegalPage(6);
    }
}
