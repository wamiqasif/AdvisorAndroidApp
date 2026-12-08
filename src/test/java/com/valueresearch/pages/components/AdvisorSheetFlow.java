package com.valueresearch.pages.components;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.pages.BasePage;
import com.valueresearch.utils.AppPackageResolver;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Shared flow for the Hub "More" tiles that open an advisor picker sheet and then an in-app WebView page:
 * Hub tile -> sheet (Fund Advisor / Stock Advisor) -> WebView with "Go back" (and usually an X) -> close -> Hub.
 * Used by Refund Policy, Privacy Policy, Audit Status and Investor Charter.
 *
 * Evidence: fixtures/privacy-policy, fixtures/refund-policy, fixtures/audit-status. The tile is a Button with a stable
 * content-desc; Flutter only exposes tiles that are on screen, so the Hub ScrollView is scrolled in bounded steps. The
 * page text lives inside the WebView and is not in the native tree; content checks use the WEBVIEW context when one is
 * available. The sheet title (for example "Audit Status") is never used as a page anchor.
 */
public class AdvisorSheetFlow extends BasePage {

    /** The two sheet options, by their exact accessibility ids. */
    public enum Advisor {
        FUND("Fund Advisor"), STOCK("Stock Advisor");

        private final String label;

        Advisor(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Toolbar variant of the WebView page: "Go back" with an X close, or "Go back" only. */
    public enum CloseVariant { WITH_X, GO_BACK_ONLY }

    /** Where the app is after a close action. */
    public enum CloseResult { HUB, SHEET_REAPPEARED, STILL_ON_PAGE, UNKNOWN }

    /** Result of {@link #closeToHub(String)}: the variant used, where it landed, and whether the sheet reappeared first. */
    public record CloseOutcome(CloseVariant variant, CloseResult result, boolean sheetReappeared) {
    }

    /** Headings, URL and body text read from the WebView. */
    public record PageText(List<String> headings, String url, String bodyText) {
    }

    /** Generic WEBVIEW read: {@code read} is false when there is no WEBVIEW context or it could not be used. */
    public record WebViewResult<T>(Set<String> handles, boolean read, String note, T value) {
    }

    /** Simple WEBVIEW read (headings, URL, body) for modules that only check page text. */
    public record WebViewContent(Set<String> handles, boolean read, String note, List<String> headings, String url,
                                 String bodyText) {
    }

    private static final int MAX_SWIPES = 6;
    private static final int MAX_STEPS = 3;
    private static final double SWIPE_START = 0.75;
    private static final double SWIPE_END = 0.30;
    private static final double READY_TOP = 0.10;     // tile centre must sit in the middle of the ScrollView,
    private static final double READY_BOTTOM = 0.85;  // clear of the bottom navigation bar
    private static final Duration DRAG_MOVE = Duration.ofMillis(800);
    private static final Duration DRAG_HOLD = Duration.ofMillis(300);
    private static final Duration SETTLE_WAIT = Duration.ofSeconds(2);

    private static final By HUB_TAB = AppiumBy.accessibilityId("Hub");
    private static final By HUB_SCROLL_VIEW = AppiumBy.className("android.widget.ScrollView");
    private static final By HUB_MORE = AppiumBy.accessibilityId("More");
    // Other Hub root anchors, as AdvisorAccountSession uses them.
    private static final By HUB_ACCOUNT_ENTRY = AppiumBy.accessibilityId("View and edit your account details");
    private static final By HUB_OPEN_TILES = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Open \")");
    private static final By HUB_APP_SETTINGS_TILE = AppiumBy.accessibilityId("Manage your app settings");
    private static final By FUND_OPTION = AppiumBy.accessibilityId(Advisor.FUND.label());
    private static final By STOCK_OPTION = AppiumBy.accessibilityId(Advisor.STOCK.label());
    private static final By GO_BACK = AppiumBy.accessibilityId("Go back");
    private static final By CLOSE_X = AppiumBy.androidUIAutomator(
            "new UiSelector().description(\"Go back\").fromParent(new UiSelector().className(\"android.widget.ImageView\").clickable(true))");
    private static final By CLOSE_X_FALLBACK = AppiumBy.xpath(
            "//android.widget.Button[@content-desc='Go back']/following-sibling::android.widget.ImageView[1]");
    private static final By WEB_VIEW = AppiumBy.className("android.webkit.WebView");

    private final String tile;
    private final By tileLocator;
    private final String advisorPackage;
    private int swipesUsed;

    /** @param tileAccessibilityId content-desc of the Hub tile, for example "View our refund policy". */
    public AdvisorSheetFlow(AndroidDriver driver, String tileAccessibilityId) {
        super(driver);
        this.tile = tileAccessibilityId;
        this.tileLocator = AppiumBy.accessibilityId(tileAccessibilityId);
        this.advisorPackage = AppPackageResolver.resolve(driver);
    }

    // ---- State checks ---------------------------------------------------------

    /** The sheet is open when both exact options are shown. */
    public boolean isSheetVisible() {
        return isDisplayed(FUND_OPTION) && isDisplayed(STOCK_OPTION);
    }

    /** WebView page loaded: WebView present AND Go back present AND the sheet options are not visible. */
    public boolean isWebViewPageLoaded() {
        return isDisplayed(WEB_VIEW) && isDisplayed(GO_BACK) && !isSheetVisible();
    }

    /** Hub root: any Hub anchor is shown and neither the sheet nor the WebView is. */
    public boolean isHubVisible() {
        return !isSheetVisible() && !isDisplayed(WEB_VIEW)
                && (isDisplayed(tileLocator) || isDisplayed(HUB_MORE) || isDisplayed(HUB_ACCOUNT_ENTRY)
                || isDisplayed(HUB_OPEN_TILES) || isDisplayed(HUB_APP_SETTINGS_TILE));
    }

    /** Hub with the tile on screen, and neither the sheet nor the WebView (the state after closing the page). */
    public boolean isHubWithTileVisible() {
        return !isSheetVisible() && !isDisplayed(WEB_VIEW) && isDisplayed(tileLocator);
    }

    public int swipesUsed() {
        return swipesUsed;
    }

    /** Current screen, for failure messages. */
    public String describeScreen() {
        if (isSheetVisible()) {
            return "advisor picker sheet";
        }
        if (isDisplayed(WEB_VIEW)) {
            return "WebView page" + (isDisplayed(GO_BACK) ? "" : " (no Go back)");
        }
        if (isHubVisible()) {
            return "Hub";
        }
        return "unknown screen (package " + driver.getCurrentPackage() + ", expected " + advisorPackage + ")";
    }

    // ---- Recovery --------------------------------------------------------------

    /**
     * Brings the app to Hub: another app in front -> activateApp on the resolved package; sheet open -> Android back key;
     * WebView open -> the X close, else Go back; anything else -> the Hub tab when shown, else the back key. Waits for Hub
     * after each step; at most 3 steps. False names the screen via {@link #describeScreen()}.
     */
    public boolean ensureOnHub() {
        for (int step = 1; step <= MAX_STEPS && !isHubVisible(); step++) {
            String action;
            if (!advisorPackage.equals(driver.getCurrentPackage())) {
                driver.activateApp(advisorPackage);
                waitUntil(() -> advisorPackage.equals(driver.getCurrentPackage()), ExecutionProfile.shortWait());
                action = "another app in front: activateApp " + advisorPackage;
            } else if (isSheetVisible()) {
                driver.navigate().back();
                action = "sheet open: Android back key";
            } else if (isDisplayed(WEB_VIEW)) {
                action = tapCloseForRecovery();
            } else if (isDisplayed(HUB_TAB)) {
                tap(HUB_TAB);
                action = "other screen: Hub tab";
            } else {
                driver.navigate().back();
                action = "unknown screen: Android back key";
            }
            ReportLogger.step("Recovery step " + step + " of " + MAX_STEPS + " (" + action + ")");
            waitUntil(this::isHubVisible, ExecutionProfile.shortWait());
        }
        boolean onHub = isHubVisible();
        if (onHub) {
            ReportLogger.info("Verified: Hub is showing");
        } else {
            ReportLogger.fail("Not on Hub after " + MAX_STEPS + " recovery steps: " + describeScreen());
        }
        return onHub;
    }

    // ---- Open ---------------------------------------------------------------------

    /** ensureOnHub, bounded scroll-and-find for the tile, then tap it. The sheet is awaited with {@link #waitForSheet()}. */
    public boolean openFromHub() {
        return ensureOnHub() && scrollToTile() && tapTile();
    }

    /**
     * Bounded scroll-and-find: reads the Hub ScrollView's rect, swipes inside it (W3C drag, start 75% to end 30% of its
     * height, centre x, with a pause before release so Flutter does not fling), and looks the tile up after every swipe.
     * At most 6 swipes, no sleep. The tile counts as found when its centre is inside the middle of the ScrollView.
     */
    public boolean scrollToTile() {
        swipesUsed = 0;
        while (true) {
            Optional<Double> position = tilePosition();
            if (position.isPresent() && position.get() >= READY_TOP && position.get() <= READY_BOTTOM) {
                ReportLogger.info("Verified: tile accessibilityId(\"" + tile + "\") is on screen after " + swipesUsed + " swipe(s)");
                return true;
            }
            if (swipesUsed >= MAX_SWIPES) {
                break;
            }
            Rectangle area = hubScrollRect();
            if (area == null) {
                ReportLogger.fail("The Hub ScrollView is not displayed; cannot scroll to the tile");
                return false;
            }
            // A tile above the middle zone needs the content moved down; otherwise move toward the bottom of the page.
            swipe(area, position.isPresent() && position.get() < READY_TOP);
            swipesUsed++;
            waitUntil(() -> tilePosition().filter(p -> p >= READY_TOP && p <= READY_BOTTOM).isPresent(), SETTLE_WAIT);
        }
        ReportLogger.fail("Locator accessibilityId(\"" + tile + "\") not found after " + swipesUsed
                + " swipes of the Hub ScrollView (\"More\" anchor visible: " + isDisplayed(HUB_MORE) + ")");
        return false;
    }

    public boolean tapTile() {
        tap(tileLocator);
        return true;
    }

    /** Waits for both exact sheet options. */
    public boolean waitForSheet() {
        boolean shown = waitUntil(this::isSheetVisible, ExecutionProfile.defaultWait());
        if (shown) {
            ReportLogger.info("Verified: advisor picker sheet is showing");
        }
        return shown;
    }

    /** Taps the sheet option and waits for the sheet to be gone. */
    public boolean pickAdvisor(Advisor advisor) {
        tap(advisor == Advisor.FUND ? FUND_OPTION : STOCK_OPTION);
        boolean gone = waitUntil(() -> !isSheetVisible(), ExecutionProfile.defaultWait());
        if (gone) {
            ReportLogger.info("Verified: the sheet closed after picking " + advisor.label());
        }
        return gone;
    }

    /** Waits for the WebView page (WebView + Go back, sheet gone). */
    public boolean waitForWebViewPage() {
        boolean loaded = waitUntil(this::isWebViewPageLoaded, ExecutionProfile.defaultWait());
        if (loaded) {
            ReportLogger.info("Verified: WebView page loaded (WebView and Go back shown, sheet gone)");
        }
        return loaded;
    }

    // ---- Close --------------------------------------------------------------------

    /** Which close controls the page shows: the X (clickable ImageView after Go back) or only Go back. */
    public CloseVariant closeVariant() {
        return findXClose() != null ? CloseVariant.WITH_X : CloseVariant.GO_BACK_ONLY;
    }

    /** Closes with the X when {@code variant} is WITH_X, else with Go back; reports where the app landed. */
    public CloseResult close(CloseVariant variant) {
        if (variant == CloseVariant.WITH_X) {
            tapElement(findXClose(), "X close");
        } else {
            tap(GO_BACK);
        }
        return waitForCloseResult(variant == CloseVariant.WITH_X ? "the X" : "Go back");
    }

    public CloseResult closeWithGoBack() {
        return close(CloseVariant.GO_BACK_ONLY);
    }

    public CloseResult closeWithX() {
        return close(CloseVariant.WITH_X);
    }

    /**
     * Closes with the X when present, otherwise with Go back and an Extent WARNING. A sheet that is still open is closed
     * with the system back key; a page that is still open is closed again. Verifies Hub (tile visible, sheet and WebView
     * gone), at most 3 tries; the result names the screen when Hub was not reached.
     *
     * @param pageLabel used in the warning, for example "Fund Advisor investor charter page"
     */
    public CloseOutcome closeToHub(String pageLabel) {
        CloseVariant variant = closeVariant();
        ReportLogger.info(pageLabel + " variant: " + (variant == CloseVariant.WITH_X ? "with X" : "Go back only"));
        if (variant == CloseVariant.GO_BACK_ONLY) {
            warn("X not present on " + pageLabel + " — closed with Go back");
        }
        boolean sheetReappeared = false;
        CloseResult result = close(variant);
        for (int attempt = 2; attempt <= MAX_STEPS && result != CloseResult.HUB; attempt++) {
            if (result == CloseResult.SHEET_REAPPEARED) {
                sheetReappeared = true;
                ReportLogger.step("The advisor sheet reappeared after closing; closing it with the Android back key");
                driver.navigate().back();
                waitUntil(this::isHubWithTileVisible, ExecutionProfile.shortWait());
            } else if (result == CloseResult.STILL_ON_PAGE) {
                ReportLogger.step("The page is still open; closing it again (try " + attempt + ")");
                close(closeVariant());
            }
            result = classifyAfterClose();
        }
        if (result != CloseResult.HUB) {
            ReportLogger.fail("Not on Hub after closing " + pageLabel + ": " + describeScreen());
        }
        return new CloseOutcome(variant, result, sheetReappeared);
    }

    private CloseResult waitForCloseResult(String how) {
        waitUntil(() -> isHubWithTileVisible() || isSheetVisible(), ExecutionProfile.defaultWait());
        CloseResult result = classifyAfterClose();
        ReportLogger.info("After closing with " + how + ": " + result);
        return result;
    }

    private CloseResult classifyAfterClose() {
        return isSheetVisible() ? CloseResult.SHEET_REAPPEARED
                : isHubWithTileVisible() ? CloseResult.HUB
                : isWebViewPageLoaded() ? CloseResult.STILL_ON_PAGE
                : CloseResult.UNKNOWN;
    }

    // ---- WebView content ----------------------------------------------------------

    /**
     * Logs the context handles and, when a WEBVIEW context exists, runs {@code reader} inside it. The driver is ALWAYS
     * switched back to NATIVE_APP. Without a usable WEBVIEW context the result has {@code read == false} and a note, and an
     * info line is logged (no chromedriver setup is done here: a failed switch says a matching chromedriver may be needed).
     */
    public <T> WebViewResult<T> readWebViewContent(Supplier<T> reader) {
        Set<String> handles = driver.getContextHandles();
        ReportLogger.info("Context handles: " + handles);
        Optional<String> webView = handles.stream().filter(handle -> handle.startsWith("WEBVIEW")).findFirst();
        if (webView.isEmpty()) {
            ReportLogger.info("No WEBVIEW context is exposed; WebView content checks cannot run");
            return new WebViewResult<>(handles, false, "No WEBVIEW context is exposed", null);
        }
        try {
            driver.context(webView.get());
        } catch (WebDriverException switchFailed) {
            String reason = String.valueOf(switchFailed.getMessage()).split("\n")[0];
            String note = "Could not switch to " + webView.get()
                    + " (a matching chromedriver may be needed on the Appium host): " + reason;
            ReportLogger.info(note);
            return new WebViewResult<>(handles, false, note, null);
        }
        try {
            return new WebViewResult<>(handles, true, "", reader.get());
        } finally {
            driver.context("NATIVE_APP");
        }
    }

    /** Headings (h1-h3 plus the title), URL and body text; waits explicitly for a non-blank body. WEBVIEW context only. */
    public PageText readPageText() {
        AtomicReference<String> body = new AtomicReference<>("");
        waitUntil(() -> {
            body.set(driver.findElement(By.tagName("body")).getText());
            return !body.get().isBlank();
        }, ExecutionProfile.defaultWait());
        List<String> headings = new ArrayList<>();
        for (WebElement heading : driver.findElements(By.cssSelector("h1, h2, h3"))) {
            headings.add(heading.getText().trim());
        }
        headings.add(driver.getTitle());
        return new PageText(headings, driver.getCurrentUrl(), body.get());
    }

    /** {@link #readWebViewContent(Supplier)} with {@link #readPageText()} for modules that only check page text. */
    public WebViewContent readPageContent() {
        WebViewResult<PageText> result = readWebViewContent(this::readPageText);
        if (!result.read()) {
            return new WebViewContent(result.handles(), false, result.note(), List.of(), "", "");
        }
        PageText text = result.value();
        return new WebViewContent(result.handles(), true, "", text.headings(), text.url(), text.bodyText());
    }

    // ---- Helpers ----------------------------------------------------------------------

    /** The tile's centre as a fraction of the Hub ScrollView's height (0 = top, 1 = bottom); empty when not on screen. */
    private Optional<Double> tilePosition() {
        Rectangle area = hubScrollRect();
        if (area == null || area.getHeight() <= 0) {
            return Optional.empty();
        }
        try {
            for (WebElement element : driver.findElements(tileLocator)) {
                if (element.isDisplayed()) {
                    Rectangle rect = element.getRect();
                    return Optional.of((rect.getY() + rect.getHeight() / 2.0 - area.getY()) / area.getHeight());
                }
            }
        } catch (StaleElementReferenceException stale) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private Rectangle hubScrollRect() {
        try {
            for (WebElement scroll : driver.findElements(HUB_SCROLL_VIEW)) {
                if (scroll.isDisplayed()) {
                    return scroll.getRect();
                }
            }
        } catch (StaleElementReferenceException stale) {
            return null;
        }
        return null;
    }

    private void swipe(Rectangle area, boolean towardTop) {
        int x = area.getX() + area.getWidth() / 2;
        int from = area.getY() + (int) Math.round(area.getHeight() * (towardTop ? SWIPE_END : SWIPE_START));
        int to = area.getY() + (int) Math.round(area.getHeight() * (towardTop ? SWIPE_START : SWIPE_END));
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence drag = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, from))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(finger.createPointerMove(DRAG_MOVE, PointerInput.Origin.viewport(), x, to))
                .addAction(new Pause(finger, DRAG_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(drag));
        ReportLogger.step("Hub swipe " + (swipesUsed + 1) + " of " + MAX_SWIPES + ": y " + from + " -> " + to + " at x=" + x);
    }

    /**
     * The X: the clickable ImageView next to Go back with no content-desc (the bottom navigation icons have one, so they
     * can never be mistaken for it). Null when the page has only Go back.
     */
    private WebElement findXClose() {
        for (By locator : new By[]{CLOSE_X, CLOSE_X_FALLBACK}) {
            try {
                for (WebElement candidate : driver.findElements(locator)) {
                    String desc = candidate.getAttribute("content-desc");
                    if (candidate.isDisplayed() && (desc == null || desc.isBlank())) {
                        return candidate;
                    }
                }
            } catch (StaleElementReferenceException stale) {
                return null;
            }
        }
        return null;
    }

    private void tapElement(WebElement element, String name) {
        if (element == null) {
            throw new IllegalStateException(name + " is not displayed");
        }
        element.click();
        ReportLogger.step("Tapped: " + name);
    }

    /** Recovery close: the X when present, else Go back. */
    private String tapCloseForRecovery() {
        WebElement x = findXClose();
        if (x != null) {
            tapElement(x, "X close");
            return "page open: X close";
        }
        tap(GO_BACK);
        return "page open: Go back (X not present)";
    }

    /** A WARNING entry in the Extent report (ReportLogger has no warning level). */
    private void warn(String message) {
        ExtentTest test = ExtentTestManager.getTest();
        if (test != null) {
            test.warning(message);
        }
        ReportLogger.console("WARN", message);
    }

    private boolean isDisplayed(By locator) {
        try {
            for (WebElement element : driver.findElements(locator)) {
                if (element.isDisplayed()) {
                    return true;
                }
            }
            return false;
        } catch (StaleElementReferenceException stale) {
            return false;
        }
    }

    /** Explicit wait for a condition; false on timeout (the caller asserts). */
    private boolean waitUntil(BooleanSupplier condition, Duration timeout) {
        try {
            new WebDriverWait(driver, timeout, ExecutionProfile.pollingInterval())
                    .ignoring(StaleElementReferenceException.class)
                    .until(d -> condition.getAsBoolean());
            return true;
        } catch (TimeoutException timedOut) {
            return false;
        }
    }
}
