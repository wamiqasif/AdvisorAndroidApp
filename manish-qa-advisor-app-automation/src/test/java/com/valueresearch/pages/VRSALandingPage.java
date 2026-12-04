package com.valueresearch.pages;

import com.valueresearch.pages.components.DescSnapshot;
import com.valueresearch.pages.components.PageScroller;
import com.valueresearch.pages.components.VrsaCarousel;
import com.valueresearch.pages.components.VrsaFaqSection;
import com.valueresearch.pages.components.VrsaLegalPages;
import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TestDataReader;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** VRSA (Stock Advisor) landing page for a free user; expected copy comes from testdata/vrsa-landing.json. */
public class VRSALandingPage extends BasePage {

    private static final String MODULE = "vrsa-landing";
    private static final int FAQ_ITEMS = 7;
    private static final int TESTIMONIAL_CARDS = 4;
    private static final int INCLUDES_CARDS = 6;
    private static final List<String> SECTIONS = List.of("hero", "stats", "founder", "testimonials", "live",
            "includes", "process", "fit", "pricing", "faq", "footer");
    private static final int MIN_LANDING_MATCHES = 2;
    private static final int MIN_DETECTION_TEXT_LENGTH = 8;
    private static final int MAX_CAPTURE_DRAGS = 60;
    private static final int MAX_BACK_PRESSES = 3;
    private static final int BACK_SETTLE_SECONDS = 3;
    private static final int DIAGNOSTIC_DESCS = 10;
    private static final int LOG_TEXT_MAX = 60;
    private static final int LOG_TEXT_EDGE = 40;

    private final String appPackage;
    private final PageScroller scroller;
    private final VrsaCarousel carousel;
    private final VrsaFaqSection faq;
    private final VrsaLegalPages legal;

    /**
     * Normalized descriptions of the whole landing page in top-to-bottom order, captured once and reused by the
     * static section checks and by the scroller. Static, so it survives page objects and driver restarts.
     */
    private static volatile List<String> capturedOrder;

    /** Normalized expected texts from every section, built on first use by isLandingDisplayed(). */
    private List<String> expectedTexts;

    /** Binds the page to the driver; fails fast when the required appPackage config value is missing. */
    public VRSALandingPage(AndroidDriver driver) {
        super(driver);
        this.appPackage = requiredAppPackage();
        this.scroller = new PageScroller(driver, TestDataReader.get(MODULE, "entry.marker"));
        if (capturedOrder != null) {
            scroller.useOrder(capturedOrder);
        }
        this.carousel = new VrsaCarousel(driver, scroller);
        this.faq = new VrsaFaqSection(driver, scroller);
        this.legal = new VrsaLegalPages(driver, scroller, this::isLandingDisplayed, appPackage);
    }

    /** True when this page object was built for the given driver instance. */
    public boolean isForDriver(AndroidDriver currentDriver) {
        return driver == currentDriver;
    }

    /** Re-activates the Advisor app when another app (Chrome, Gmail) is in the foreground. */
    public void bringAppToForeground() {
        if (!appPackage.equals(driver.getCurrentPackage())) {
            ReportLogger.step("Re-activate " + appPackage);
            driver.activateApp(appPackage);
        }
    }

    /**
     * True when the app is in the foreground and the screen shows the marker, or at least two distinct visible
     * descriptions that contain expected text from any section (texts, cards, FAQ items, footer).
     */
    public boolean isLandingDisplayed() {
        if (!appPackage.equals(driver.getCurrentPackage())) {
            return false;
        }
        List<String> descs = DescSnapshot.descs(DescSnapshot.screen(driver)).stream()
                .map(TextNormalizer::normalize)
                .distinct()
                .toList();
        String marker = TextNormalizer.normalize(TestDataReader.get(MODULE, "entry.marker"));
        if (descs.stream().anyMatch(desc -> desc.contains(marker))) {
            return true;
        }
        List<String> expected = expectedTexts();
        return descs.stream().filter(desc -> expected.stream().anyMatch(desc::contains)).count() >= MIN_LANDING_MATCHES;
    }

    /** Scrolls to the top of the landing page (a no-op when the marker is already visible). */
    public boolean scrollToTop() {
        return scroller.scrollToTop();
    }

    /** Waits for the landing; logs the given success message, or fails with the screen description. */
    public void waitForLanding(String successMessage) {
        if (!landingShownWithin(defaultSeconds())) {
            String message = "VRSA landing not displayed within " + defaultSeconds() + " s; " + describeScreen();
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        ReportLogger.pass(successMessage);
    }

    /** Package and the first 10 visible content-descs from one page-source read, for failure reports. */
    public String describeScreen() {
        try {
            List<String> descs = DescSnapshot.descs(DescSnapshot.screen(driver)).stream()
                    .limit(DIAGNOSTIC_DESCS)
                    .map(desc -> TextNormalizer.clip(desc, 80))
                    .toList();
            return "current package=" + driver.getCurrentPackage() + "; first " + DIAGNOSTIC_DESCS
                    + " visible content-descs=" + descs;
        } catch (WebDriverException | IllegalStateException unavailable) {
            // Diagnostics must never hide the original failure (the session may be dead).
            return "screen description unavailable: " + unavailable.getClass().getSimpleName();
        }
    }

    /**
     * Footer legal link {@code index} (the index-th entry of "legalPages" in the test data): scrolls to the footer,
     * taps the link, checks the page it opens, taps Go back and waits for the landing.
     */
    public void verifyLegalPage(int index) {
        VrsaLegalPages.LegalPage page = VrsaLegalPages.legalPage(index);
        legal.openFromFooter(page, TestDataReader.getList(MODULE, "footer.texts").get(0));
        legal.verifyOpened(page);
        legal.goBack(page);
    }

    /** Before a test: leaves a WebView context and a legal page that an earlier failed test left open. */
    public void recoverFromLegalPage() {
        legal.recover();
    }

    /** Best-effort return to the landing from the payment page; never throws when the landing is not reached. */
    public void recoverToLanding() {
        bringAppToForeground();
        if (isLandingDisplayed()) {
            return;
        }
        By back = AppiumBy.accessibilityId(TestDataReader.get(MODULE, "flows.paymentBack"));
        if (isVisible(back, shortSeconds())) {
            ReportLogger.step("Tap '" + TestDataReader.get(MODULE, "flows.paymentBack") + "' to recover");
            tap(back);
            landingShownWithin(defaultSeconds());
        }
    }

    /** Checks the hero copy. */
    public void verifyHero() {
        verifySection("hero");
    }

    /** Checks the stats copy. */
    public void verifyStats() {
        verifySection("stats");
    }

    /** Checks the founder copy. */
    public void verifyFounder() {
        verifySection("founder");
    }

    /** Checks the live section copy. */
    public void verifyLive() {
        verifySection("live");
    }

    /** Checks the process section copy. */
    public void verifyProcess() {
        verifySection("process");
    }

    /** Checks the fit section copy. */
    public void verifyFit() {
        verifySection("fit");
    }

    /** Checks the pricing section copy. */
    public void verifyPricing() {
        verifySection("pricing");
    }

    /** Checks the footer copy. */
    public void verifyFooter() {
        verifySection("footer");
    }

    /** Checks the testimonials copy and cards 1-4. */
    public void verifyTestimonials() {
        verifySection("testimonials");
        scroller.scrollUntilVisible(TestDataReader.getList(MODULE, "testimonials.texts").get(0));
        carousel.verifyCards(displayName("testimonials"), cards("testimonials", TESTIMONIAL_CARDS));
    }

    /** Checks the "what's included" copy and cards 1-6. */
    public void verifyIncludes() {
        verifySection("includes");
        scroller.scrollUntilVisible(TestDataReader.getList(MODULE, "includes.texts").get(0));
        carousel.verifyCards(displayName("includes"), cards("includes", INCLUDES_CARDS));
    }

    /** Checks the FAQ heading, all seven questions and their answers. */
    public void verifyFaq() {
        verifySection("faq");
        faq.verifyAll(faqItems());
    }

    /** Taps the hero Subscribe button; the caller scrolls to the top first. */
    public void tapHeroSubscribe() {
        String cta = TestDataReader.get(MODULE, "entry.heroCta");
        ReportLogger.step("Tap '" + cta + "' (hero)");
        tap(descBy(TextNormalizer.exactRegex(cta), true));
    }

    /** Waits for the pricing CTA to be visible. */
    public void verifyPricingCtaVisible() {
        String cta = TestDataReader.get(MODULE, "pricing.cta");
        if (!isVisible(pricingCtaBy(), defaultSeconds())) {
            String message = "Pricing CTA '" + cta + "' not visible within " + defaultSeconds()
                    + " s after tapping the hero Subscribe button";
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        ReportLogger.pass("Pricing CTA '" + cta + "' visible");
    }

    /** Scrolls to the pricing CTA and taps it. */
    public void openPaymentPage() {
        String cta = TestDataReader.get(MODULE, "pricing.cta");
        scroller.scrollUntilVisible(cta);
        ReportLogger.step("Tap '" + cta + "'");
        tap(pricingCtaBy());
    }

    /** Checks every payment page marker is visible and reports all that are not. */
    public void verifyPaymentPage() {
        List<String> failures = new ArrayList<>();
        for (String marker : TestDataReader.getList(MODULE, "flows.paymentPageMarkers")) {
            String shown = "'" + TextNormalizer.clip(marker, LOG_TEXT_MAX) + "'";
            if (descOrTextVisible(marker, defaultSeconds())) {
                ReportLogger.pass("Payment page opened: " + shown + " visible");
            } else {
                String message = "Payment page: expected " + shown + " visible within " + defaultSeconds()
                        + " s, not found";
                ReportLogger.fail(message);
                failures.add(message);
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join("\n", failures));
        }
    }

    /** Taps Go back on the payment page and waits for the landing. */
    public void returnFromPaymentPage() {
        String back = TestDataReader.get(MODULE, "flows.paymentBack");
        ReportLogger.step("Tap '" + back + "'");
        tap(AppiumBy.accessibilityId(back));
        waitForLanding("Back on VRSA landing");
    }

    /** Expands the given FAQ question (the one holding the sample report link) and taps the link. */
    public void openSampleReport(String question) {
        faq.openWrappedLink(question, TestDataReader.get(MODULE, "faq.sampleReportLink"),
                TestDataReader.get(MODULE, "flows.sampleReportPackage"));
    }

    /** Checks Chrome is in the foreground and the PDF view marker is present. */
    public void verifySampleReport() {
        verifyExternalApp(TestDataReader.get(MODULE, "flows.sampleReportPackage"),
                TestDataReader.get(MODULE, "flows.sampleReportMarker"), "PDF marker");
    }

    /** Expands the given FAQ question (the one holding the email link) and taps the link. */
    public void openEmail(String question) {
        faq.openLink(question, TestDataReader.get(MODULE, "faq.emailLink"));
    }

    /** Checks Gmail is in the foreground and a recipient chip contains the expected address. */
    public void verifyEmailCompose() {
        verifyExternalApp(TestDataReader.get(MODULE, "flows.emailPackage"),
                TestDataReader.get(MODULE, "flows.emailRecipient"), "recipient");
    }

    /** Device back from an external app; re-activates the Advisor app and fails clearly if the landing is not back. */
    public void backFromExternalApp() {
        int presses = 0;
        while (presses < MAX_BACK_PRESSES) {
            presses++;
            ReportLogger.step("Press device back (" + presses + "/" + MAX_BACK_PRESSES + ")");
            back();
            if (appInForegroundWithin(BACK_SETTLE_SECONDS)) {
                if (landingShownWithin(defaultSeconds())) {
                    ReportLogger.pass("Back on VRSA landing");
                    return;
                }
                break;   // The app is back but not on the landing; pressing back again would leave it.
            }
        }
        String message = "VRSA landing was not shown after " + presses + " device back press(es) from the external "
                + "app; re-activated " + appPackage + " so the next test can start cleanly; " + describeScreen();
        driver.activateApp(appPackage);
        ReportLogger.fail(message);
        throw new AssertionError(message);
    }

    private boolean appInForegroundWithin(int seconds) {
        try {
            new WebDriverWait(driver, java.time.Duration.ofSeconds(seconds), ExecutionProfile.pollingInterval())
                    .until(d -> appPackage.equals(driver.getCurrentPackage()));
            return true;
        } catch (TimeoutException notBack) {
            return false;
        }
    }

    private void verifyExternalApp(String expectedPackage, String marker, String what) {
        waitForPackage(expectedPackage);
        if (!descOrTextVisible(marker, defaultSeconds())) {
            String message = "Opened " + expectedPackage + " but the " + what + " '"
                    + TextNormalizer.clip(marker, LOG_TEXT_MAX) + "' was not found within " + defaultSeconds() + " s";
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        ReportLogger.pass("Opened " + expectedPackage + ": '" + TextNormalizer.clip(marker, LOG_TEXT_MAX) + "' found");
    }

    /** Checks the section's expected texts against the page content captured once per page object. */
    private void verifySection(String key) {
        List<String> expected = TestDataReader.getList(MODULE, key + ".texts");
        List<String> content = capturedContent();
        String name = displayName(key);
        List<String> missing = expected.stream()
                .filter(text -> content.stream().noneMatch(desc -> desc.contains(TextNormalizer.normalize(text))))
                .toList();
        if (!missing.isEmpty()) {
            String message = name + ": " + missing.size() + " of " + expected.size() + " texts missing: "
                    + quoted(missing) + " (captured " + content.size() + " texts)";
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        ReportLogger.pass(name + ": " + expected.size() + "/" + expected.size() + " texts verified — '"
                + TextNormalizer.clip(expected.get(0), LOG_TEXT_EDGE) + "' … '"
                + TextNormalizer.clip(expected.get(expected.size() - 1), LOG_TEXT_EDGE) + "'");
    }

    private List<String> capturedContent() {
        List<String> content = capturedOrder;
        if (content == null) {
            content = captureLanding();
            capturedOrder = content;
            scroller.useOrder(content);
        }
        return content;
    }

    /** Scrolls to the top, then drags up until the content stops changing, collecting every description in order. */
    private List<String> captureLanding() {
        ReportLogger.step("Capture landing page content");
        if (!scroller.scrollToTop()) {
            String message = "Page capture failed: could not reach the top of the landing page (marker '"
                    + TextNormalizer.clip(TestDataReader.get(MODULE, "entry.marker"), LOG_TEXT_MAX)
                    + "' not found); " + describeScreen();
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        Set<String> content = new LinkedHashSet<>(scroller.currentDescs());
        int drags = 0;
        boolean moved = true;
        while (moved && drags < MAX_CAPTURE_DRAGS) {
            moved = scroller.dragUp();
            drags++;
            content.addAll(scroller.currentDescs());
        }
        if (moved) {
            String message = "Page capture failed: the content was still changing after " + MAX_CAPTURE_DRAGS
                    + " drags (captured " + content.size() + " texts)";
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
        ReportLogger.pass("Captured landing page content: " + content.size() + " texts in " + drags + " drags");
        return List.copyOf(content);
    }

    /**
     * Every expected text from vrsa-landing.json (all section texts, carousel cards, FAQ items), normalized and built
     * once. Strings shorter than 8 characters (for example "30+") are skipped so other screens cannot match by chance.
     */
    private List<String> expectedTexts() {
        if (expectedTexts == null) {
            Set<String> all = new LinkedHashSet<>();
            for (String section : SECTIONS) {
                all.addAll(TestDataReader.getList(MODULE, section + ".texts"));
            }
            cards("testimonials", TESTIMONIAL_CARDS).forEach(all::addAll);
            cards("includes", INCLUDES_CARDS).forEach(all::addAll);
            faqItems().forEach(all::addAll);
            expectedTexts = all.stream()
                    .map(TextNormalizer::normalize)
                    .filter(text -> text.length() >= MIN_DETECTION_TEXT_LENGTH)
                    .distinct()
                    .toList();
        }
        return expectedTexts;
    }

    private List<List<String>> faqItems() {
        List<List<String>> items = new ArrayList<>();
        for (int i = 1; i <= FAQ_ITEMS; i++) {
            items.add(TestDataReader.getList(MODULE, "faq.q" + i));
        }
        return items;
    }

    private List<List<String>> cards(String section, int count) {
        List<List<String>> cards = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            cards.add(TestDataReader.getList(MODULE, section + ".card" + i));
        }
        return cards;
    }

    private boolean landingShownWithin(int seconds) {
        try {
            new WebDriverWait(driver, java.time.Duration.ofSeconds(seconds), ExecutionProfile.pollingInterval())
                    .until(d -> isLandingDisplayed());
            return true;
        } catch (TimeoutException notShown) {
            return false;
        }
    }

    private void waitForPackage(String expectedPackage) {
        new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval())
                .withMessage("Expected foreground package " + expectedPackage)
                .until(d -> expectedPackage.equals(driver.getCurrentPackage()));
    }

    private boolean descOrTextVisible(String text, int seconds) {
        String regex = TextNormalizer.containsRegex(text);
        return isVisible(descBy(regex, false), seconds) || isVisible(textBy(regex), seconds);
    }

    private By pricingCtaBy() {
        return descBy(TextNormalizer.containsRegex(TestDataReader.get(MODULE, "pricing.cta")), true);
    }

    /** Regex UiAutomator selector: the app may differ from the JSON in letter case, so exact accessibility ids are not used. */
    private static By descBy(String regex, boolean clickable) {
        return AppiumBy.androidUIAutomator(
                TextNormalizer.descriptionMatchesSelector(regex) + (clickable ? ".clickable(true)" : ""));
    }

    private static By textBy(String regex) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().textMatches(\"" + TextNormalizer.uiSelectorEscape(regex) + "\")");
    }

    private static String displayName(String key) {
        return "faq".equals(key) ? "FAQ" : Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }

    private static String quoted(List<String> texts) {
        return texts.stream().map(text -> "'" + TextNormalizer.clip(text, LOG_TEXT_MAX) + "'")
                .collect(Collectors.joining(", "));
    }

    private static int shortSeconds() {
        return (int) ExecutionProfile.shortWait().getSeconds();
    }

    private static int defaultSeconds() {
        return (int) ExecutionProfile.defaultWait().getSeconds();
    }

    private static String requiredAppPackage() {
        String value = ConfigReader.getOptional("appPackage", "");
        if (value.isBlank()) {
            throw new IllegalStateException(
                    "Required config value 'appPackage' is missing or empty; set it in config.properties");
        }
        return value;
    }
}
