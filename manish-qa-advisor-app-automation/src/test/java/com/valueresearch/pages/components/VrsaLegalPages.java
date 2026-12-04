package com.valueresearch.pages.components;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valueresearch.pages.BasePage;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * The legal pages linked from the VRSA landing footer. Each entry of {@code legalPages} in
 * testdata/vrsa-landing.json describes one link:
 *
 * <pre>
 * "legalPages": [
 *   { "link": "Refund policy", "heading": "...", "native": false, "keyTexts": ["...", "..."] },
 *   { "link": "Contact Us",    "heading": "...", "native": true,  "keyTexts": [] }
 * ]
 * </pre>
 *
 * A native page is checked by its heading description; every other page opens in a WebView, whose presence is checked
 * natively and whose text is read through the WEBVIEW context when the build allows it.
 */
public class VrsaLegalPages extends BasePage {

    /** One footer link and what its page must show. */
    public record LegalPage(String link, boolean nativePage, String heading, List<String> keyTexts) {
    }

    private static final String RESOURCE = "testdata/vrsa-landing.json";
    private static final String NATIVE_CONTEXT = "NATIVE_APP";
    private static final String WEB_CONTEXT_PREFIX = "WEBVIEW_";
    private static final By WEB_VIEW = By.className("android.webkit.WebView");
    private static final By GO_BACK = AppiumBy.accessibilityId("Go back");
    private static final Duration WEB_LOAD_WAIT = Duration.ofSeconds(10);
    private static final int MAX_LINK_DRAGS = 4;
    private static final int LOG_TEXT_MAX = 60;

    private final PageScroller scroller;
    private final BooleanSupplier landingShown;
    private final String appPackage;

    /**
     * @param scroller     the landing's scroller, used to bring the footer link into view
     * @param landingShown true while the VRSA landing is on screen
     * @param appPackage   the Advisor app package, used to pick its WebView context
     */
    public VrsaLegalPages(AndroidDriver driver, PageScroller scroller, BooleanSupplier landingShown,
                          String appPackage) {
        super(driver);
        this.scroller = scroller;
        this.landingShown = landingShown;
        this.appPackage = appPackage;
    }

    /** The {@code index}-th entry of {@code legalPages}; fails clearly when the test data does not have it. */
    public static LegalPage legalPage(int index) {
        List<LegalPage> pages = parse(readTestData());
        if (index < 0 || index >= pages.size()) {
            throw new IllegalStateException("vrsa-landing.json has " + pages.size() + " legalPages entries, "
                    + "but entry " + index + " was requested");
        }
        return pages.get(index);
    }

    /** Parses the {@code legalPages} array of the test data. */
    static List<LegalPage> parse(JsonNode root) {
        JsonNode array = root.get("legalPages");
        if (array == null || !array.isArray()) {
            throw new IllegalStateException("Missing 'legalPages' array in " + RESOURCE
                    + "; each entry needs link, heading, native and keyTexts");
        }
        List<LegalPage> pages = new ArrayList<>();
        for (JsonNode item : array) {
            List<String> keyTexts = new ArrayList<>();
            for (JsonNode text : item.path("keyTexts")) {
                keyTexts.add(text.asText());
            }
            String link = item.path("link").asText("");
            String heading = item.path("heading").asText("");
            if (link.isBlank() || heading.isBlank()) {
                throw new IllegalStateException("A 'legalPages' entry in " + RESOURCE + " needs a link and a heading: "
                        + item);
            }
            pages.add(new LegalPage(link, item.path("native").asBoolean(false), heading, keyTexts));
        }
        return pages;
    }

    private static JsonNode readTestData() {
        try (InputStream in = VrsaLegalPages.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Test data file not found on classpath: " + RESOURCE);
            }
            return new ObjectMapper().readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read or parse test data file: " + RESOURCE, e);
        }
    }

    // ---------------------------------------------------------------- flow

    /** Scrolls to the footer (anchored on one of its own texts), brings the link into view and taps it. */
    public void openFromFooter(LegalPage page, String footerAnchor) {
        By link = AppiumBy.accessibilityId(page.link());
        ReportLogger.step("Scroll to the footer link '" + page.link() + "'");
        scroller.scrollUntilVisible(footerAnchor);
        for (int drag = 0; drag < MAX_LINK_DRAGS && !isVisible(link, 1); drag++) {
            scroller.dragUp();
        }
        if (!isVisible(link, 1)) {
            throw fail("Footer link '" + page.link() + "' is not visible after scrolling to the footer");
        }
        ReportLogger.step("Tap footer link '" + page.link() + "'");
        tap(link);
    }

    /** Native page: its heading is visible. Web page: WebView and Go back are visible, then its text is checked. */
    public void verifyOpened(LegalPage page) {
        if (page.nativePage()) {
            By heading = AppiumBy.androidUIAutomator(
                    TextNormalizer.descriptionMatchesSelector(TextNormalizer.containsRegex(page.heading())));
            if (!isVisible(heading, waitSeconds())) {
                throw fail("'" + page.link() + "' (native page): heading '" + clip(page.heading())
                        + "' not visible within " + waitSeconds() + " s");
            }
            ReportLogger.pass("Opened '" + page.link() + "' (native page): heading '" + clip(page.heading())
                    + "' visible");
            return;
        }
        if (!isVisible(WEB_VIEW, waitSeconds())) {
            throw fail("'" + page.link() + "': no android.webkit.WebView visible within " + waitSeconds() + " s");
        }
        if (!isVisible(GO_BACK, waitSeconds())) {
            throw fail("'" + page.link() + "': \"Go back\" not visible within " + waitSeconds() + " s");
        }
        ReportLogger.pass("Opened '" + page.link() + "': WebView and Go back are visible");
        verifyWebContent(page);
    }

    /** Taps Go back and waits for the VRSA landing. */
    public void goBack(LegalPage page) {
        ReportLogger.step("Tap 'Go back' on '" + page.link() + "'");
        tap(GO_BACK);
        try {
            new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval())
                    .until(d -> landingShown.getAsBoolean());
        } catch (TimeoutException notBack) {
            throw fail("VRSA landing not displayed within " + waitSeconds() + " s after Go back from '"
                    + page.link() + "'");
        }
        ReportLogger.pass("Back on VRSA landing from '" + page.link() + "'");
    }

    /** Before a test: back to the native context, and out of a legal page left open by an earlier failure. */
    public void recover() {
        if (!NATIVE_CONTEXT.equals(driver.getContext())) {
            ReportLogger.step("Switch back to " + NATIVE_CONTEXT);
            driver.context(NATIVE_CONTEXT);
        }
        if (!driver.findElements(GO_BACK).isEmpty() && !driver.findElements(WEB_VIEW).isEmpty()) {
            ReportLogger.step("A legal page is still open; tapping 'Go back'");
            tap(GO_BACK);
        }
    }

    // ---------------------------------------------------------------- web content

    private void verifyWebContent(LegalPage page) {
        Optional<String> webContext = webContext();
        if (webContext.isEmpty()) {
            ReportLogger.info("WebView content not inspectable (WebView debugging disabled in this build)");
            ReportLogger.pass("'" + page.link() + "': WebView presence verified (content not inspected)");
            return;
        }
        ReportLogger.step("Switch to " + webContext.get() + " to read the text of '" + page.link() + "'");
        try {
            driver.context(webContext.get());
            String body = TextNormalizer.normalize(awaitBodyText(page));
            List<String> expected = new ArrayList<>();
            expected.add(page.heading());
            expected.addAll(page.keyTexts());
            List<String> missing = expected.stream()
                    .filter(text -> !body.contains(TextNormalizer.normalize(text))).toList();
            if (!missing.isEmpty()) {
                throw fail("'" + page.link() + "': " + missing.size() + " of " + expected.size()
                        + " texts missing from the web page: " + quoted(missing));
            }
            ReportLogger.pass("'" + page.link() + "': heading '" + clip(page.heading()) + "' and "
                    + page.keyTexts().size() + "/" + page.keyTexts().size() + " key texts found in the web page");
        } finally {
            driver.context(NATIVE_CONTEXT);
        }
    }

    /** The WEBVIEW context of the Advisor app when there is one, otherwise the first WEBVIEW context. */
    private Optional<String> webContext() {
        List<String> webViews = driver.getContextHandles().stream()
                .filter(handle -> handle.startsWith(WEB_CONTEXT_PREFIX)).toList();
        return webViews.stream().filter(handle -> handle.contains(appPackage)).findFirst()
                .or(() -> webViews.stream().findFirst());
    }

    /** document.body.innerText once the document is complete and has text; fails after 10 s. */
    private String awaitBodyText(LegalPage page) {
        try {
            return new WebDriverWait(driver, WEB_LOAD_WAIT, ExecutionProfile.pollingInterval())
                    .ignoring(JavascriptException.class)
                    .until(d -> {
                        Object text = driver.executeScript(
                                "return document.readyState === 'complete' ? document.body.innerText : null;");
                        return text instanceof String body && !body.isBlank() ? body : null;
                    });
        } catch (TimeoutException notLoaded) {
            throw fail("'" + page.link() + "': the web page did not load any text within "
                    + WEB_LOAD_WAIT.toSeconds() + " s");
        }
    }

    // ---------------------------------------------------------------- small helpers

    private static int waitSeconds() {
        return (int) ExecutionProfile.defaultWait().getSeconds();
    }

    private static String clip(String text) {
        return TextNormalizer.clip(text, LOG_TEXT_MAX);
    }

    private static String quoted(List<String> texts) {
        return texts.stream().map(text -> "'" + clip(text) + "'").toList().toString();
    }

    private static AssertionError fail(String message) {
        ReportLogger.fail(message);
        return new AssertionError(message);
    }
}
