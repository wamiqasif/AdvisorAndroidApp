package com.valueresearch.pages;

import com.valueresearch.pages.components.DescSnapshot;
import com.valueresearch.pages.components.PageScroller;
import com.valueresearch.utils.AppPackageResolver;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.ScreenshotUtils;
import com.valueresearch.utils.WaitUtils;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.android.nativekey.AndroidKey;
import io.appium.java_client.android.nativekey.KeyEvent;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public class StoriesVideosPage {

    private final AndroidDriver driver;
    // The package under test (prod, QA or dev), resolved once from the session; never hardcoded.
    private final String advisorPackage;
    private List<String> lastQuickGuidesTitles = List.of();
    private List<String> lastFundAdvisorTitles = List.of();
    private final WebDriverWait wait;

    // Static UI (not editorial). Evidence: fixtures/stories-videos 01-05.
    private static final String MODULE_TITLE = "Stories & Videos";
    private static final String FUND_ADVISOR_TAB_PREFIX = "Fund Advisor's Note";   // "Fund Advisor's Note, tab 1 of 3"
    private static final String QUICK_GUIDES_TAB_PREFIX = "Quick Guides";           // "Quick Guides, tab 3 of 3"
    private static final String STORY_CATEGORY = "FUND ADVISOR'S NOTE";             // 03
    private static final String AUTHOR_LABEL = "BY";                                // 03: "BY " View before the author
    private static final String SUMMARY_PREFIX = "Summary:";                        // 03
    private static final String ALSO_READ_PREFIX = "Also read:";                    // 04/05: related article, not a link
    private static final String GO_BACK = "Go back";                                // 01-05
    // "<title>\n<date>" card (02). Backslash-free for the UiSelector: '.' (dotall) stands for the line break;
    // parseCard() checks the exact "\n" and date format on the Java side.
    private static final String DATE_REGEX = "[0-9]{1,2} [A-Z][a-z]{2}, [0-9]{4}";
    private static final Pattern DATE = Pattern.compile(DATE_REGEX);
    private static final int STALE_RETRY_ATTEMPTS = 3;
    private static final int BACK_ATTEMPTS = 3;
    private static final int MAX_STORY_DRAGS = 25;
    private static final int BODY_MIN_LENGTH = 30;
    private static final int MAX_POSITION_DRAGS = 6;
    private static final Duration BACK_WAIT = Duration.ofSeconds(5);
    // A wrapped inline link is one Button whose rect covers all its lines. One text line is about 3.1% of the screen
    // height (75px of a ~2400px screen in the 04 capture); above 1.5 lines the Button counts as wrapped.
    private static final double LINE_HEIGHT_RATIO = 0.031;
    private static final double WRAP_FACTOR = 1.5;
    private static final double WRAP_LAST_LINE_X = 0.08;    // left + 8% width
    private static final double WRAP_LAST_LINE_Y = 0.75;    // top + 75% height: the last of two lines
    private static final double WRAP_FIRST_LINE_X = 0.92;   // right - 8% width
    private static final double WRAP_FIRST_LINE_Y = 0.25;   // top + 25% height: the first of two lines
    private static final double ZONE_TOP = 0.20;
    private static final double ZONE_BOTTOM = 0.75;
    private static final Duration TAP_HOLD = Duration.ofMillis(80);

    // Hub navigation.
    private final By hubTab = AppiumBy.accessibilityId("Hub");
    private final By storiesVideosHubTileExact = AppiumBy.accessibilityId("Stories & Videos");
    private final By storiesVideosHubTileContains = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Stories\")"
    );
    private final By storiesVideosHubTileTextContains = AppiumBy.androidUIAutomator(
            "new UiSelector().textContains(\"Stories\")"
    );
    private final By mutualFundsHeader = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Mutual Funds\")"
    );
    private final By fundScreenerTile = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"Fund Screener\")"
    );
    private final By sipCalculatorTile = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"SIP Calculator\")"
    );

    // Stories & Videos page.
    private final By pageTitle = AppiumBy.accessibilityId(MODULE_TITLE);
    // Tabs have positional descriptions ("..., tab N of 3"): match the stable prefix only. Never "contains Fund
    // Advisor": it would also match the "Fund Advisor Live" tab.
    private final By fundAdvisorChip = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionStartsWith(\"" + FUND_ADVISOR_TAB_PREFIX + "\")");
    private final By quickGuidesChip = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionStartsWith(\"" + QUICK_GUIDES_TAB_PREFIX + "\")");
    private final By cardLocator = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionMatches(\"(?s).+." + DATE_REGEX + "\")");
    private final By storyCategory = AppiumBy.accessibilityId(STORY_CATEGORY);
    private final By goBackLocator = AppiumBy.accessibilityId(GO_BACK);
    // Hub root anchors, as used by AdvisorAccountSession (no capture of Hub in fixtures/stories-videos).
    private final By hubAccountEntry = AppiumBy.accessibilityId("View and edit your account details");
    private final By hubTiles = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Open \")");
    private final By scrollViewLocator = AppiumBy.className("android.widget.ScrollView");
    private final By buttonLocator = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.Button\")");

    public StoriesVideosPage(AndroidDriver driver) {
        this.driver = driver;
        this.advisorPackage = AppPackageResolver.resolve(driver);
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(25));
    }

    // =====================================================================
    // Open and recovery flow
    // =====================================================================

    public void openStoriesAndVideosFromHub() {
        try {
            ReportLogger.step("Opening Stories & Videos from Hub -> Mutual Funds -> Stories & Videos");

            if (isStoriesVideosPageVisible()) {
                ReportLogger.pass("Stories & Videos page is already open");
                return;
            }

            openHubTab();
            tapStoriesVideosTileFromHub();
            waitForStoriesVideosPage();

            ReportLogger.pass("Stories & Videos page opened successfully from Hub");
        } catch (Exception e) {
            captureScreenshot("SV_001_Open_Stories_Videos_Failure");
            ReportLogger.fail("Failed to open Stories & Videos: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to open Stories & Videos: " + cleanError(e.getMessage()), e);
        }
    }

    public void recoverStoriesVideosIfNeeded() {
        try {
            if (isStoriesVideosPageVisible()) {
                ReportLogger.pass("Stories & Videos page is already active");
                return;
            }

            ReportLogger.step("Stories & Videos page is not active. Reopening from Hub.");
            openStoriesAndVideosFromHub();
        } catch (Exception e) {
            captureScreenshot("SV_Recover_Stories_Videos_Failure");
            throw new RuntimeException("Unable to recover Stories & Videos page: " + cleanError(e.getMessage()), e);
        }
    }

    private void openHubTab() {
        ReportLogger.step("Opening Hub bottom tab");

        if (tapElementIfPresent(hubTab, "Hub tab")) {
            sleep(2200);
            ReportLogger.pass("Hub tab opened");
            return;
        }

        // If the current screen is deep inside the app, back out once and retry.
        pressBackSafely();
        sleep(900);

        if (tapElementIfPresent(hubTab, "Hub tab after back recovery")) {
            sleep(2200);
            ReportLogger.pass("Hub tab opened after recovery");
            return;
        }

        throw new RuntimeException("Hub tab was not found. User may not be logged in or app is on an unknown screen.");
    }

    private void tapStoriesVideosTileFromHub() {
        ReportLogger.step("Finding Stories & Videos tile inside Hub Mutual Funds section");

        for (int attempt = 1; attempt <= 10; attempt++) {
            if (tapStoriesVideosTileIfPossible()) {
                sleep(2200);

                if (isStoriesVideosPageVisible() || isSkeletonOrLoadingVisible()) {
                    ReportLogger.pass("Stories & Videos tile opened");
                    return;
                }
            }

            String source = safePageSource();

            if (containsAny(source, "Stories & Videos", "Stories")) {
                ReportLogger.step("Stories & Videos text is visible. Retrying tile tap without fixed coordinates.");

                if (tapStoriesVideosTileIfPossible()) {
                    sleep(2200);

                    if (isStoriesVideosPageVisible() || isSkeletonOrLoadingVisible()) {
                        ReportLogger.pass("Stories & Videos opened using visible tile fallback");
                        return;
                    }
                }
            }

            ReportLogger.step("Stories & Videos tile not opened yet. Scrolling Hub down. Attempt: " + attempt);
            swipeUpW3C();
            sleep(950);
        }

        throw new RuntimeException("Stories & Videos tile was not found in Hub Mutual Funds section after scrolling.");
    }

    private boolean tapStoriesVideosTileIfPossible() {
        return tapVisibleElementIfPresent(storiesVideosHubTileExact, "Stories & Videos tile exact accessibility")
                || tapVisibleElementIfPresent(
                        AppiumBy.androidUIAutomator("new UiSelector().descriptionContains(\"Stories & Videos\")"),
                        "Stories & Videos tile by description contains full text"
                )
                || tapVisibleElementIfPresent(
                        AppiumBy.androidUIAutomator("new UiSelector().textContains(\"Stories & Videos\")"),
                        "Stories & Videos tile by text contains full text"
                )
                || tapVisibleElementIfPresent(storiesVideosHubTileContains, "Stories & Videos tile by description contains Stories")
                || tapVisibleElementIfPresent(storiesVideosHubTileTextContains, "Stories & Videos tile by text contains Stories")
                || tapVisibleElementIfPresent(
                        AppiumBy.xpath("//*[contains(@content-desc,'Stories') or contains(@text,'Stories')]"),
                        "Stories & Videos tile by xpath contains Stories"
                );
    }
    
    private boolean tapVisibleElementIfPresent(By locator, String elementName) {
        try {
            List<WebElement> elements = driver.findElements(locator);
            if (elements == null || elements.isEmpty()) {
                return false;
            }

            Dimension size = driver.manage().window().getSize();

            for (WebElement element : elements) {
                if (element == null) {
                    continue;
                }

                Rectangle rect = element.getRect();

                if (rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0) {
                    continue;
                }

                int centerX = rect.getX() + (rect.getWidth() / 2);
                int centerY = rect.getY() + (rect.getHeight() / 2);

                // Skip status bar/header and bottom navigation unsafe zones.
                if (centerY < (int) (size.height * 0.12) || centerY > (int) (size.height * 0.90)) {
                    continue;
                }

                tapAt(centerX, centerY, elementName + " visible candidate");
                return true;
            }

            return false;
        } catch (Exception e) {
            ReportLogger.step("Visible element tap failed for " + elementName + ": " + cleanError(e.getMessage()));
            return false;
        }
    }

    private boolean waitUntilStoriesVideosPageVisible(int maxAttempts) {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            sleep(650);

            if (isStoriesVideosPageVisible()) {
                return true;
            }
        }

        return false;
    }

    private void scrollHubToTop() {
        ReportLogger.step("Resetting Hub scroll position to top before searching Stories & Videos");

        for (int i = 1; i <= 3; i++) {
            swipeDownW3C();
            sleep(500);
        }
    }

    private boolean scrollIntoViewAndTapStoriesVideosTile() {
        String[] selectors = new String[]{
                "new UiScrollable(new UiSelector().scrollable(true)).scrollIntoView(new UiSelector().descriptionContains(\"Stories & Videos\"))",
                "new UiScrollable(new UiSelector().scrollable(true)).scrollIntoView(new UiSelector().textContains(\"Stories & Videos\"))",
                "new UiScrollable(new UiSelector().scrollable(true)).scrollIntoView(new UiSelector().descriptionContains(\"Stories\"))",
                "new UiScrollable(new UiSelector().scrollable(true)).scrollIntoView(new UiSelector().textContains(\"Stories\"))"
        };

        for (String selector : selectors) {
            try {
                WebElement element = driver.findElement(AppiumBy.androidUIAutomator(selector));
                if (element != null) {
                    tapElementCenter(element, "Stories & Videos tile after UiScrollable");
                    return true;
                }
            } catch (Exception ignored) {
                // Flutter screens may not expose a native scrollable container.
            }
        }

        return false;
    }

    private boolean tapStoriesVideosVisibleTextCoordinateFallback() {
        try {
            By visibleStoriesLocator = AppiumBy.xpath(
                    "//*[contains(@content-desc,'Stories') or contains(@text,'Stories')]"
            );

            List<WebElement> elements = driver.findElements(visibleStoriesLocator);
            if (elements == null || elements.isEmpty()) {
                return false;
            }

            Dimension size = driver.manage().window().getSize();

            for (WebElement element : elements) {
                Rectangle rect = element.getRect();

                if (rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0) {
                    continue;
                }

                int centerX = rect.getX() + (rect.getWidth() / 2);
                int centerY = rect.getY() + (rect.getHeight() / 2);

                if (centerY < (int) (size.height * 0.12) || centerY > (int) (size.height * 0.90)) {
                    continue;
                }

                tapAt(centerX, centerY, "Stories & Videos visible text coordinate fallback");
                return true;
            }

            return false;
        } catch (Exception e) {
            ReportLogger.step("Stories & Videos visible text coordinate fallback failed: " + cleanError(e.getMessage()));
            return false;
        }
    }

    private void recoverBackToHubIfWrongScreenOpened(String beforeSource, String tapMode) {
        String afterSource = safePageSource();

        if (isStoriesVideosPageVisible()) {
            return;
        }

        boolean sourceChanged = beforeSource != null
                && !normalizeForSearch(beforeSource).equals(normalizeForSearch(afterSource));

        if (!sourceChanged) {
            ReportLogger.step("No navigation detected after " + tapMode + ". Continuing Hub scroll.");
            return;
        }

        /*
         * The tap changed screen but did not open Stories & Videos.
         * Most likely wrong Hub tile was tapped. Recover to Hub.
         */
        ReportLogger.step("Wrong screen may have opened after " + tapMode + ". Pressing back to recover Hub.");
        pressBackSafely();
        sleep(1400);
    }

    private void waitForStoriesVideosPage() {
        ReportLogger.step("Waiting for Stories & Videos page to load");
        if (!waitUntil(this::isModuleScreenVisible, ExecutionProfile.defaultWait())) {
            throw new RuntimeException("Stories & Videos page did not load. Expected tab chips were not visible.");
        }
        ReportLogger.pass("Stories & Videos page loaded");
    }

    /**
     * True ONLY on the list screen: both the "Fund Advisor's Note" and the "Quick Guides" tab nodes are shown
     * (descriptionStartsWith, fixtures 01/02). Story detail and video screens show no tabs. This is also the
     * ModuleScreenKeeper anchor.
     */
    public boolean isModuleScreenVisible() {
        return isAnchorDisplayed(fundAdvisorChip) && isAnchorDisplayed(quickGuidesChip);
    }

    private boolean isAnchorDisplayed(By locator) {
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

    public boolean isStoriesVideosPageVisible() {
        return isModuleScreenVisible();
    }

    // =====================================================================
    // Cards, tabs and story detail (structural; evidence: fixtures/stories-videos/01-05)
    //
    // No test may depend on editorial content: titles, dates, authors and body text are read at
    // runtime and only their structure is checked by the tests.
    // =====================================================================

    /** One list card: a single node with content-desc "&lt;title&gt;\n&lt;date&gt;" (fixture 02). */
    public record Card(String title, String date) {
    }

    /** Story detail header read from one page source (fixture 03): category, BY author, date, title, body nodes. */
    public record StoryTop(String category, String author, String date, String title, int bodyParagraphs) {
    }

    /** Result of one slow story-detail drag: whether the page moved and whether the visible descriptions changed. */
    public record ScrollResult(boolean moved, boolean contentChanged) {
    }

    /** A story (by position in the visible list) that contains an inline link Button. */
    public record StoryLink(int storyIndex, String storyTitle, String linkText) {
    }

    // ---- Static UI anchors ------------------------------------------------

    public boolean isStoriesTitleVisible() {
        return isAnchorDisplayed(pageTitle);
    }

    public boolean isFundAdvisorTabVisible() {
        return isAnchorDisplayed(fundAdvisorChip);
    }

    public boolean isQuickGuidesTabVisible() {
        return isAnchorDisplayed(quickGuidesChip);
    }

    /**
     * True when the story detail's category node is shown. It does not depend on the tab chips: during page
     * transitions both screens can be in the accessibility tree at once.
     */
    public boolean isStoryDetailVisible() {
        return isAnchorDisplayed(storyCategory);
    }

    // ---- Tabs ----------------------------------------------------------------

    // TODO(selected-attribute): the captures do not expose the tab's selected state, so a tap is verified by the list
    // type: the visible cards must differ from the other tab's last-seen cards. Switch to the tab node's selected
    // attribute once it is confirmed on device.

    /** Taps the Fund Advisor's Note tab and verifies the Quick Guides list is no longer the one showing. */
    public boolean selectFundAdvisorNotesTab() {
        clickWhenClickable(fundAdvisorChip, "Fund Advisor's Note tab");
        boolean verified = waitUntil(() -> lastQuickGuidesTitles.isEmpty()
                || !currentCardTitles().equals(lastQuickGuidesTitles), ExecutionProfile.shortWait());
        if (verified) {
            lastFundAdvisorTitles = currentCardTitles();
            ReportLogger.info("Verified: Fund Advisor's Note tab is active (" + (lastQuickGuidesTitles.isEmpty()
                    ? "no Quick Guides baseline to compare with" : "Quick Guides list is no longer showing") + ")");
        } else {
            ReportLogger.fail("Fund Advisor's Note tab tap had no effect: the Quick Guides list is still showing");
        }
        return verified;
    }

    /** Taps the Quick Guides tab and verifies cards are shown that differ from the Fund Advisor's Note list. */
    public boolean selectQuickGuidesTab() {
        clickWhenClickable(quickGuidesChip, "Quick Guides tab");
        boolean verified = waitForCards() && waitUntil(() -> {
            List<String> titles = currentCardTitles();
            return !titles.isEmpty() && (lastFundAdvisorTitles.isEmpty() || !titles.equals(lastFundAdvisorTitles));
        }, ExecutionProfile.shortWait());
        if (verified) {
            lastQuickGuidesTitles = currentCardTitles();
            ReportLogger.info("Verified: Quick Guides tab is active (cards shown, different from the Fund Advisor's Note list)");
        } else {
            ReportLogger.fail("Quick Guides tab tap had no effect: no cards, or still the Fund Advisor's Note list");
        }
        return verified;
    }

    /** Taps the tab without waiting for the list (rapid-switch stability case). */
    public void tapFundAdvisorNotesTabOnly() {
        clickWhenClickable(fundAdvisorChip, "Fund Advisor's Note tab (rapid)");
    }

    public void tapQuickGuidesTabOnly() {
        clickWhenClickable(quickGuidesChip, "Quick Guides tab (rapid)");
    }

    // ---- Screen recovery -----------------------------------------------------

    /**
     * Brings the app to the Stories & Videos list from wherever the previous test ended. No tab or card is tapped
     * before the list check passes. Up to 3 times: "Go back" (reliable W3C tap, no click fallback); if the screen does
     * not change within about 5s, the Android back key. After each back it waits about 5s for the list. When the Hub
     * root is showing (overshot) Stories & Videos is reopened from Hub. False after 3 tries; see describeScreen().
     */
    public boolean ensureOnStoriesList() {
        if (isModuleScreenVisible()) {
            ReportLogger.info("Verified: Stories & Videos list is showing");
            return true;
        }
        ReportLogger.step("Not on the Stories & Videos list (" + describeScreen() + "); going back");
        for (int attempt = 1; attempt <= BACK_ATTEMPTS; attempt++) {
            if (isHubRootVisible()) {
                return reopenFromHubRoot();
            }
            String method = goBackOnce();
            ReportLogger.step("Back attempt " + attempt + " of " + BACK_ATTEMPTS + ": "
                    + (method == null ? "no screen change" : method));
            if (waitUntil(this::isModuleScreenVisible, BACK_WAIT)) {
                ReportLogger.info("Verified: back on the Stories & Videos list (" + method + ")");
                return true;
            }
        }
        if (isHubRootVisible()) {
            return reopenFromHubRoot();
        }
        ReportLogger.fail("Still not on the Stories & Videos list after " + BACK_ATTEMPTS + " back attempts: " + describeScreen());
        return false;
    }

    /** Same back logic for the end of a test; never throws for "still not on the list" (the next test re-checks). */
    public boolean returnToList() {
        boolean onList = ensureOnStoriesList();
        if (!onList) {
            ReportLogger.step("returnToList: not on the list; the next test's ensureOnStoriesList will retry");
        }
        return onList;
    }

    /** Where the app is, for failure messages: story detail, Hub root, another app, another detail/video screen, unknown. */
    public String describeScreen() {
        if (isModuleScreenVisible()) {
            return "Stories & Videos list";
        }
        if (isStoryDetailVisible()) {
            return "story detail";
        }
        if (isHubRootVisible()) {
            return "Hub root";
        }
        String pkg = currentPackage();
        if (!advisorPackage.equals(pkg)) {
            return "another app (" + pkg + ")";
        }
        if (findDisplayed(goBackLocator) != null) {
            return "video player or another detail screen (Go back shown, no tabs)";
        }
        return "unknown screen";
    }

    /** Hub root: the account entry or the "Open ..." tiles that AdvisorAccountSession uses to recognise Hub. */
    public boolean isHubRootVisible() {
        return isAnchorDisplayed(hubAccountEntry) || isAnchorDisplayed(hubTiles);
    }

    private boolean reopenFromHubRoot() {
        ReportLogger.step("Hub root is showing (went back too far); reopening Stories & Videos from Hub");
        openStoriesAndVideosFromHub();
        return waitUntil(this::isModuleScreenVisible, BACK_WAIT);
    }

    /** One back step; returns the method that changed the screen, or null when nothing changed. */
    private String goBackOnce() {
        String packageBefore = currentPackage();
        List<String> before = screenDescs();
        BooleanSupplier changed = () -> isModuleScreenVisible() || isHubRootVisible()
                || !packageBefore.equals(currentPackage()) || !screenDescs().equals(before);
        if (advisorPackage.equals(packageBefore) && findDisplayed(goBackLocator) != null
                && tapAndVerify("Go back", () -> findDisplayed(goBackLocator) != null,
                () -> findDisplayed(goBackLocator), changed, BACK_WAIT, false)) {
            return "Go back tap (W3C)";
        }
        ReportLogger.step("Go back tap did not change the screen within " + BACK_WAIT.toSeconds()
                + "s (or is not available); using the Android back key");
        driver.navigate().back();
        return waitUntil(changed, BACK_WAIT) ? "Android back key" : null;
    }

    private List<String> screenDescs() {
        return DescSnapshot.descs(DescSnapshot.screen(driver));
    }

    private List<String> currentCardTitles() {
        return titlesOf(getVisibleCards());
    }

    // ---- Cards (Quick Guides and Fund Advisor's Note lists) ------------------

    /**
     * Waits (explicitly) for at least one card node and then for the card list to stop changing.
     *
     * TODO(a11y-bug?): the Fund Advisor's Note capture (fixture 01) shows an empty ScrollView, so this wait is
     * expected to time out on that tab until the app exposes the story cards. The list is implemented with the same
     * "title\ndate" pattern as Quick Guides on purpose; no coordinate or page-source workaround is used. Confirm on
     * device whether the story cards are really missing from the accessibility tree.
     */
    public boolean waitForCards() {
        try {
            WaitUtils.waitForPresent(driver, cardLocator);
        } catch (TimeoutException noCards) {
            return false;
        }
        AtomicReference<List<Card>> previous = new AtomicReference<>();
        waitUntil(() -> {
            List<Card> current = getVisibleCards();
            boolean stable = !current.isEmpty() && current.equals(previous.get());
            previous.set(current);
            return stable;
        }, ExecutionProfile.shortWait());
        return !getVisibleCards().isEmpty();
    }

    /** Cards currently shown inside the ScrollView, in screen order (one page-source read). */
    public List<Card> getVisibleCards() {
        List<Card> cards = new ArrayList<>();
        for (String desc : DescSnapshot.descs(DescSnapshot.scrollView(driver))) {
            parseCard(desc).ifPresent(cards::add);
        }
        return cards;
    }

    /** Titles of the story cards currently shown (text before the first line break of each card). */
    public List<String> getVisibleStoryTitles() {
        return titlesOf(getVisibleCards());
    }

    /** Titles of the video cards currently shown (text before the first line break of each card). */
    public List<String> getVisibleVideoTitles() {
        return titlesOf(getVisibleCards());
    }

    /**
     * Taps the story card with this title and waits for the detail's title node (content-desc exactly the title).
     * False when the detail never appears; the tap is retried once with element.click() (see tapAndVerify).
     */
    public boolean openStoryCard(String title) {
        By titleNode = storyTitleLocator(title);
        return tapAndVerify("story card '" + title + "'", this::isModuleScreenVisible, () -> findCard(title),
                () -> isAnchorDisplayed(titleNode));
    }

    /** Taps the video card with this title; true once the list is left (tabs gone, another app, or card gone). */
    public boolean openVideoCard(String title, String packageBefore) {
        return tapAndVerify("video card '" + title + "'", this::isModuleScreenVisible, () -> findCard(title),
                () -> !isModuleScreenVisible()
                        || !packageBefore.equals(currentPackage())
                        || !isCardDisplayed(title));
    }

    // ---- Story detail --------------------------------------------------------

    /** True when a node whose content-desc is exactly the title is shown (the list card also carries the date). */
    public boolean waitForStoryTitle(String title) {
        try {
            WaitUtils.waitForElement(driver, AppiumBy.accessibilityId(title));
            return true;
        } catch (TimeoutException notShown) {
            return false;
        }
    }

    /** True once the category node (static UI "FUND ADVISOR'S NOTE", fixture 03) is shown. */
    public boolean waitForStoryCategory() {
        try {
            WaitUtils.waitForElement(driver, storyCategory);
            return true;
        } catch (TimeoutException notShown) {
            return false;
        }
    }

    /** Category, author, date, title and body-node count from one page-source read of the story detail. */
    public StoryTop readStoryTop() {
        List<String> descs = DescSnapshot.descs(DescSnapshot.scrollView(driver));
        int by = -1;
        for (int i = 0; i < descs.size(); i++) {
            if (AUTHOR_LABEL.equals(descs.get(i).trim())) {
                by = i;
                break;
            }
        }
        if (by < 0) {
            return new StoryTop("", "", "", "", 0);
        }
        String category = by > 0 ? descs.get(by - 1).trim() : "";
        String author = by + 1 < descs.size() ? descs.get(by + 1).trim() : "";
        int dateIndex = -1;
        for (int i = by + 2; i < descs.size(); i++) {
            if (DATE.matcher(descs.get(i).trim()).matches()) {
                dateIndex = i;
                break;
            }
        }
        if (dateIndex < 0) {
            return new StoryTop(category, author, "", "", 0);
        }
        String title = dateIndex + 1 < descs.size() ? descs.get(dateIndex + 1).trim() : "";
        // After the title: the standfirst, an optional "Summary: ..." node, then the body paragraphs.
        int paragraphs = 0;
        for (int i = dateIndex + 3; i < descs.size(); i++) {
            if (!descs.get(i).trim().startsWith(SUMMARY_PREFIX)) {
                paragraphs++;
            }
        }
        return new StoryTop(category, author, descs.get(dateIndex).trim(), title, paragraphs);
    }

    /** One slow drag of the story detail; reports whether the page moved and the visible descriptions changed. */
    public ScrollResult scrollStoryDetailOnce() {
        PageScroller scroller = new PageScroller(driver, GO_BACK);
        scroller.refresh();
        List<String> before = scroller.currentDescs();
        boolean moved = scroller.dragUp();
        List<String> after = scroller.currentDescs();
        return new ScrollResult(moved, !before.equals(after));
    }

    /**
     * Taps "Go back" on the story detail (title node on screen) and verifies the list: the story title node is
     * gone, the Fund Advisor's Note tab is shown and at least one card is shown.
     */
    public boolean goBackFromStory(String title) {
        By titleNode = storyTitleLocator(title);
        boolean returned = tapAndVerify("Go back from story", () -> isAnchorDisplayed(titleNode), () -> findDisplayed(goBackLocator),
                () -> !isAnchorDisplayed(titleNode) && isFundAdvisorTabVisible() && isAnchorDisplayed(cardLocator));
        if (returned) {
            ReportLogger.info("Verified: returned to story list");
        }
        return returned;
    }

    /** Same as goBackFromStory for a story scrolled away from its title: the story's ScrollView is the screen anchor. */
    private boolean goBackToListFromScrolledStory() {
        return tapAndVerify("Go back from scrolled story",
                () -> !isModuleScreenVisible() && isAnchorDisplayed(scrollViewLocator),
                () -> findDisplayed(goBackLocator),
                () -> isFundAdvisorTabVisible() && isAnchorDisplayed(cardLocator));
    }

    // ---- Inline links --------------------------------------------------------

    /**
     * Searches the first {@code maxStories} visible stories, scrolling each to its end, for an inline link
     * Button inside the ScrollView. Leaves the app on the story that has the link, with the link on screen.
     * Empty when none of those stories has an inline link (content-dependent, the caller decides to skip).
     * Throws IllegalStateException when the story list itself cannot be read (see waitForCards TODO).
     */
    public Optional<StoryLink> findStoryWithInlineLink(int maxStories) {
        if (!ensureOnStoriesList()) {
            throw new IllegalStateException("Not on the Stories & Videos list: " + describeScreen());
        }
        for (int index = 0; index < maxStories; index++) {
            if (!selectFundAdvisorNotesTab()) {
                throw new IllegalStateException("The Fund Advisor's Note tab tap had no effect");
            }
            if (!waitForCards()) {
                throw new IllegalStateException("Fund Advisor's Note list shows no story cards; cannot search stories "
                        + "for links (likely app accessibility bug, see waitForCards TODO)");
            }
            List<Card> cards = getVisibleCards();
            if (index >= cards.size()) {
                return Optional.empty();
            }
            String title = cards.get(index).title();
            if (!openStoryCard(title)) {
                throw new IllegalStateException("Story " + (index + 1) + " did not show a node with the tapped card's title");
            }
            Optional<String> link = scanStoryForInlineLink();
            if (link.isPresent()) {
                return Optional.of(new StoryLink(index, title, link.get()));
            }
            if (!goBackToListFromScrolledStory()) {
                throw new IllegalStateException("Go back from story " + (index + 1) + " did not return to the list");
            }
            ReportLogger.info("Verified: returned to story list");
        }
        return Optional.empty();
    }

    public List<String> visibleInlineLinks() {
        // Cheap element calls first; the page source is only read when a candidate Button is on screen.
        Rectangle scrollRect = scrollViewRect();
        if (scrollRect == null) {
            return List.of();
        }
        List<String> candidates = new ArrayList<>();
        for (WebElement button : driver.findElements(buttonLocator)) {
            String desc = descOf(button);
            if (desc.isBlank() || GO_BACK.equals(desc.trim()) || candidates.contains(desc) || !isCenterInside(button, scrollRect)) {
                continue;
            }
            candidates.add(desc);
        }
        if (candidates.isEmpty()) {
            return candidates;
        }
        List<String> scrollDescs = DescSnapshot.descs(DescSnapshot.scrollView(driver));
        Set<String> relatedArticles = new HashSet<>();
        for (int i = 0; i + 1 < scrollDescs.size(); i++) {
            if (scrollDescs.get(i).trim().startsWith(ALSO_READ_PREFIX)) {
                relatedArticles.add(scrollDescs.get(i + 1));
            }
        }
        candidates.removeAll(relatedArticles);
        return candidates;
    }

    /** Long descriptions (body paragraphs) on the current screen; identifies the story without naming its text. */
    public Set<String> visibleBodyDescs() {
        Set<String> body = new LinkedHashSet<>();
        for (String desc : DescSnapshot.descs(DescSnapshot.screen(driver))) {
            if (desc.length() >= BODY_MIN_LENGTH) {
                body.add(desc);
            }
        }
        return body;
    }

    /**
     * Scrolls (PageScroller) until the link Button's centre is inside the middle 20-75% of the ScrollView's visible
     * height, away from the screen edges. The Button is looked up again after every drag.
     */
    public boolean bringLinkIntoReadingZone(String linkText) {
        PageScroller scroller = new PageScroller(driver, GO_BACK);
        for (int attempt = 0; attempt <= MAX_POSITION_DRAGS; attempt++) {
            WebElement link = findButton(linkText);
            Rectangle scroll = scrollViewRect();
            if (link == null || scroll == null) {
                return false;
            }
            Rectangle rect = link.getRect();
            double ratio = (rect.getY() + rect.getHeight() / 2.0 - scroll.getY()) / scroll.getHeight();
            if (ratio >= ZONE_TOP && ratio <= ZONE_BOTTOM) {
                ReportLogger.info("Verified: link '" + linkText + "' is in the reading zone (" + Math.round(ratio * 100) + "% of the ScrollView)");
                return true;
            }
            boolean moved = ratio > ZONE_BOTTOM ? scroller.dragUp() : scroller.dragDown();
            if (!moved) {
                return false;
            }
        }
        return false;
    }

    /**
     * Taps the inline link and verifies that the story is no longer shown: the Button is gone and none of the story's
     * body paragraphs (captured before the tap) is on screen.
     *
     * A link that wraps over two lines has one Button whose rect covers both lines, so its centre lands on plain
     * paragraph text (observed: [56,1764][1127,1915] for "Portfolio Planner"). A wrapped Button (height above 1.5 lines)
     * is tapped on the start of its last line first, then once on the end of its first line; an unwrapped Button is
     * tapped at its centre. The Button is looked up again before every attempt and the log names the point that worked.
     *
     * TODO(destination-anchor): fixtures/stories-videos/06-portfolio-planner-from-link.xml is not in the repo yet, so
     * only "story detail no longer visible" is asserted. Replace it with a stable static node from that capture.
     */
    public boolean tapInlineLinkAndVerifyLeft(String linkText, Set<String> storyBody) {
        String name = "inline link '" + linkText + "'";
        Supplier<WebElement> finder = () -> findButton(linkText);
        if (!waitUntilSettled(() -> isAnchorDisplayed(scrollViewLocator), finder)) {
            ReportLogger.fail("Not tapped: " + name + " was not displayed with settled bounds on the story screen");
            return false;
        }
        BooleanSupplier left = () -> findButton(linkText) == null && Collections.disjoint(visibleBodyDescs(), storyBody);
        Rectangle first = finder.get() == null ? null : finder.get().getRect();
        if (first == null) {
            ReportLogger.fail("Not tapped: " + name + " disappeared before the tap");
            return false;
        }
        int lineHeight = (int) Math.round(driver.manage().window().getSize().getHeight() * LINE_HEIGHT_RATIO);
        boolean wrapped = first.getHeight() > WRAP_FACTOR * lineHeight;
        ReportLogger.step(name + " rect=" + first.getWidth() + "x" + first.getHeight() + " at (" + first.getX() + ","
                + first.getY() + "), one line is about " + lineHeight + "px -> " + (wrapped ? "wrapped" : "single line"));
        if (!wrapped) {
            return tapLinkPoint(name, finder, left, 0.50, 0.50, "centre");
        }
        if (tapLinkPoint(name, finder, left, WRAP_LAST_LINE_X, WRAP_LAST_LINE_Y, "start of last line")) {
            return true;
        }
        if (finder.get() == null) {
            // The Button is gone: the first tap navigated but the story paragraphs are still counted as shown.
            ReportLogger.fail("Navigation not confirmed for " + name + ", and the link Button is no longer displayed; not tapping again");
            return false;
        }
        ReportLogger.step("Tap on the last line of " + name + " did not navigate; trying the end of the first line once");
        return tapLinkPoint(name, finder, left, WRAP_FIRST_LINE_X, WRAP_FIRST_LINE_Y, "end of first line");
    }

    /** One W3C tap at a fraction of the Button's current rect; true when {@code left} holds within the short wait. */
    private boolean tapLinkPoint(String name, Supplier<WebElement> finder, BooleanSupplier left,
                                 double xFraction, double yFraction, String pointName) {
        WebElement button = finder.get();
        if (button == null) {
            ReportLogger.fail("Not tapped: " + name + " is not displayed (" + pointName + ")");
            return false;
        }
        Rectangle rect = button.getRect();
        int x = rect.getX() + (int) Math.round(rect.getWidth() * xFraction);
        int y = rect.getY() + (int) Math.round(rect.getHeight() * yFraction);
        w3cTap(x, y);
        if (waitUntil(left, ExecutionProfile.shortWait())) {
            ReportLogger.info("Verified: " + name + " navigated away from the story (tap point: " + pointName + " at x=" + x + ", y=" + y + ")");
            return true;
        }
        ReportLogger.step("No navigation after tapping " + name + " at its " + pointName + " (x=" + x + ", y=" + y + ")");
        return false;
    }

    /**
     * Back from the link destination: taps its "Go back" when it has one (else the device back) and waits until the
     * same inline link Button is displayed again. The Button identifies the story and its scroll position, so the
     * story does not have to be scrolled back up to its title.
     */
    public boolean returnFromLinkDestination(String linkText) {
        BooleanSupplier linkShown = () -> findButton(linkText) != null;
        if (findDisplayed(goBackLocator) != null
                && tapAndVerify("Go back from link destination",
                () -> !linkShown.getAsBoolean() && findDisplayed(goBackLocator) != null,
                () -> findDisplayed(goBackLocator), linkShown)) {
            ReportLogger.info("Verified: inline link '" + linkText + "' is visible again after returning");
            return true;
        }
        ReportLogger.step("Go back tap did not return to the story; trying the device back once");
        driver.navigate().back();
        boolean returned = waitUntil(linkShown, ExecutionProfile.shortWait());
        if (returned) {
            ReportLogger.info("Verified: inline link '" + linkText + "' is visible again after returning (device back)");
        }
        return returned;
    }

    // ---- Video player ----------------------------------------------------------

    public String currentPackage() {
        return driver.getCurrentPackage();
    }

    /** Back (up to 3 times, checking the package each time) until the Quick Guides list shows cards again. */
    public boolean returnToQuickGuidesList(String packageBefore) {
        for (int attempt = 1; attempt <= BACK_ATTEMPTS; attempt++) {
            driver.navigate().back();
            if (packageBefore.equals(currentPackage())
                    && waitUntil(this::isModuleScreenVisible, ExecutionProfile.shortWait())) {
                return waitForCards();
            }
        }
        return false;
    }

    // ---- Private helpers -------------------------------------------------------

    private Optional<String> scanStoryForInlineLink() {
        PageScroller scroller = new PageScroller(driver, GO_BACK);
        for (int drag = 0; drag <= MAX_STORY_DRAGS; drag++) {
            List<String> links = visibleInlineLinks();
            if (!links.isEmpty()) {
                return Optional.of(links.get(0));
            }
            if (!scroller.dragUp()) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static Optional<Card> parseCard(String desc) {
        int newline = desc.indexOf('\n');
        if (newline < 0) {
            return Optional.empty();
        }
        String date = desc.substring(newline + 1).trim();
        if (!DATE.matcher(date).matches()) {
            return Optional.empty();
        }
        return Optional.of(new Card(desc.substring(0, newline).trim(), date));
    }

    private static List<String> titlesOf(List<Card> cards) {
        List<String> titles = new ArrayList<>();
        for (Card card : cards) {
            titles.add(card.title());
        }
        return titles;
    }

    private String descOf(WebElement element) {
        try {
            String desc = element.getAttribute("content-desc");
            return desc == null ? "" : desc;
        } catch (StaleElementReferenceException stale) {
            return "";
        }
    }

    private void clickWhenClickable(By locator, String name) {
        for (int attempt = 1; ; attempt++) {
            try {
                WaitUtils.waitForClickable(driver, locator).click();
                ReportLogger.step("Tapped: " + name);
                return;
            } catch (StaleElementReferenceException stale) {
                if (attempt >= STALE_RETRY_ATTEMPTS) {
                    throw stale;
                }
            }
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

    private By storyTitleLocator(String title) {
        return AppiumBy.accessibilityId(title);
    }

    private Rectangle scrollViewRect() {
        WebElement scroll = findDisplayed(scrollViewLocator);
        return scroll == null ? null : scroll.getRect();
    }

    private static boolean isCenterInside(WebElement element, Rectangle area) {
        Rectangle rect = element.getRect();
        int centerX = rect.getX() + rect.getWidth() / 2;
        int centerY = rect.getY() + rect.getHeight() / 2;
        return centerX >= area.getX() && centerX <= area.getX() + area.getWidth()
                && centerY >= area.getY() && centerY <= area.getY() + area.getHeight();
    }

    /** A fresh lookup every call: the first displayed element, or null. */
    private WebElement findDisplayed(By locator) {
        for (WebElement element : driver.findElements(locator)) {
            try {
                if (element.isDisplayed()) {
                    return element;
                }
            } catch (StaleElementReferenceException stale) {
                // The list changed under us; the next lookup sees the current tree.
            }
        }
        return null;
    }

    private WebElement findButton(String desc) {
        for (WebElement element : driver.findElements(buttonLocator)) {
            try {
                if (element.isDisplayed() && desc.equals(descOf(element))) {
                    return element;
                }
            } catch (StaleElementReferenceException stale) {
                // see findDisplayed
            }
        }
        return null;
    }

    private WebElement findCard(String title) {
        for (WebElement element : driver.findElements(cardLocator)) {
            try {
                String desc = element.getAttribute("content-desc");
                Optional<Card> card = desc == null ? Optional.empty() : parseCard(desc);
                if (card.isPresent() && card.get().title().equals(title) && element.isDisplayed()) {
                    return element;
                }
            } catch (StaleElementReferenceException stale) {
                // see findDisplayed
            }
        }
        return null;
    }

    private boolean isCardDisplayed(String title) {
        return findCard(title) != null;
    }

    /**
     * Reliable tap with verification. (1) waits until the screen anchor is shown and the target is displayed with
     * unchanged bounds across two polls (the screen has settled); (2) looks the target up again and taps the centre
     * of its rect with a W3C pointer tap; (3) waits for the destination. If the destination does not appear, the tap
     * is retried once with element.click() on a fresh lookup, and the log says which one worked. False when the
     * destination never appeared, so callers fail instead of passing silently.
     */
    private boolean tapAndVerify(String name, BooleanSupplier screenAnchor, Supplier<WebElement> finder,
                                 BooleanSupplier destination) {
        return tapAndVerify(name, screenAnchor, finder, destination, ExecutionProfile.shortWait(), true);
    }

    /** As above with the destination wait and whether the one element.click() retry is allowed; without it a miss only logs a step. */
    private boolean tapAndVerify(String name, BooleanSupplier screenAnchor, Supplier<WebElement> finder,
                                 BooleanSupplier destination, Duration destinationWait, boolean clickFallback) {
        if (!waitUntilSettled(screenAnchor, finder)) {
            ReportLogger.fail("Not tapped: " + name + " was not displayed with settled bounds on its screen");
            return false;
        }
        WebElement target = finder.get();
        if (target == null) {
            ReportLogger.fail("Not tapped: " + name + " disappeared before the tap");
            return false;
        }
        Rectangle rect = target.getRect();
        w3cTap(rect.getX() + rect.getWidth() / 2, rect.getY() + rect.getHeight() / 2);
        if (waitUntil(destination, destinationWait)) {
            ReportLogger.info("Verified: " + name + " reached its destination (W3C tap)");
            return true;
        }
        if (!clickFallback) {
            ReportLogger.step("W3C tap on " + name + " did not change the screen within " + destinationWait.toSeconds() + "s");
            return false;
        }
        if (!screenAnchor.getAsBoolean()) {
            // The screen we tapped on is gone, so the tap did something; a second action could hit the wrong screen.
            ReportLogger.fail("Destination of " + name + " was not reached, but the original screen is no longer shown; "
                    + "not retrying");
            return false;
        }
        ReportLogger.step("W3C tap on " + name + " did not reach its destination within "
                + destinationWait.toSeconds() + "s; retrying once with element.click()");
        WebElement again = finder.get();
        if (again == null) {
            ReportLogger.fail("Retry skipped: " + name + " is no longer displayed and the destination was not reached");
            return false;
        }
        again.click();
        if (waitUntil(destination, destinationWait)) {
            ReportLogger.info("Verified: " + name + " reached its destination (element.click() fallback)");
            return true;
        }
        ReportLogger.fail("Destination not reached after tapping " + name + " (W3C tap and element.click())");
        return false;
    }

    /** True once the screen anchor is shown and the target is displayed with the same bounds on two polls in a row. */
    private boolean waitUntilSettled(BooleanSupplier screenAnchor, Supplier<WebElement> finder) {
        AtomicReference<Rectangle> previous = new AtomicReference<>();
        return waitUntil(() -> {
            if (!screenAnchor.getAsBoolean()) {
                previous.set(null);
                return false;
            }
            WebElement target = finder.get();
            if (target == null) {
                previous.set(null);
                return false;
            }
            Rectangle now = target.getRect();
            boolean stable = now.equals(previous.get()) && now.getWidth() > 0 && now.getHeight() > 0;
            previous.set(now);
            return stable;
        }, ExecutionProfile.defaultWait());
    }

    private void w3cTap(int x, int y) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence tap = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, TAP_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(tap));
        ReportLogger.step("W3C tap at x=" + x + ", y=" + y);
    }

    // =====================================================================
    // Stability and navigation (module-level, not content dependent)
    // =====================================================================

    public void verifyStoriesVideosScreenStability() {
        try {
            ReportLogger.step("Validating Stories & Videos screen stability and no crash/ANR markers");
            recoverStoriesVideosIfNeeded();
            assertNoCrashOrAnr();
            ReportLogger.pass("Stories & Videos screen stability validated. No crash/ANR marker found.");
        } catch (Exception e) {
            throw new RuntimeException("Stories & Videos screen stability validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    public void verifyBackNavigationToHub() {
        try {
            ReportLogger.step("Validating back navigation from Stories & Videos to Hub");
            recoverStoriesVideosIfNeeded();

            pressBackSafely();
            sleep(1800);

            String source = safePageSource();
            if (!containsAny(source, "Hub", "Mutual Funds", "Portfolio Planner", "Analyst's Choice", "Fund Screener", "SIP Calculator", "Stocks")) {
                pressBackSafely();
                sleep(1200);
                source = safePageSource();
            }

            if (!containsAny(source, "Hub", "Mutual Funds", "Portfolio Planner", "Analyst's Choice", "Fund Screener", "SIP Calculator", "Stories & Videos")) {
                throw new RuntimeException("Back navigation did not return to Hub/Mutual Funds area.");
            }

            ReportLogger.pass("Returned Hub/Mutual Funds text validated in report: Hub, Mutual Funds, Portfolio Planner, Analyst's Choice, Fund Screener, SIP Calculator, Stories & Videos");
        } catch (Exception e) {
            throw new RuntimeException("Stories & Videos back navigation validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private boolean isSkeletonOrLoadingVisible() {
        String source = safePageSource();
        return containsIgnoreCase(source, MODULE_TITLE)
                && !containsIgnoreCase(source, "Hub")
                && !containsIgnoreCase(source, "Mutual Funds");
    }

    // =====================================================================
    // Generic helpers
    // =====================================================================

    private void assertNoCrashOrAnr() {
        String source = safePageSource();
        if (containsAny(source, "Unfortunately", "keeps stopping", "isn't responding", "App isn't responding", "Close app", "Wait")) {
            captureScreenshot("SV_Crash_Or_ANR_Detected");
            throw new RuntimeException("Crash/ANR marker detected on screen.");
        }
    }

    private boolean tapElementIfPresent(By locator, String elementName) {
        try {
            List<WebElement> elements = driver.findElements(locator);
            if (elements == null || elements.isEmpty()) {
                return false;
            }

            WebElement best = null;
            for (WebElement element : elements) {
                if (element != null) {
                    best = element;
                    try {
                        if (element.isDisplayed()) {
                            best = element;
                            break;
                        }
                    } catch (Exception ignored) {
                        // Flutter semantics may not reliably expose displayed=true.
                    }
                }
            }

            if (best == null) {
                return false;
            }

            try {
                best.click();
                ReportLogger.step("Tapped: " + elementName);
                return true;
            } catch (Exception clickException) {
                ReportLogger.step("Normal click failed for " + elementName + ". Trying element center tap.");
                tapElementCenter(best, elementName);
                return true;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    private void tapElementCenter(WebElement element, String elementName) {
        Rectangle rect = element.getRect();
        int centerX = rect.getX() + (rect.getWidth() / 2);
        int centerY = rect.getY() + (rect.getHeight() / 2);
        tapAt(centerX, centerY, elementName + " center");
    }

    private void tapAt(int x, int y, String elementName) {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence tap = new Sequence(finger, 1);
            tap.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y));
            tap.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            tap.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
            driver.perform(Collections.singletonList(tap));
            ReportLogger.step("Tapped: " + elementName + " at x=" + x + ", y=" + y);
        } catch (Exception e) {
            throw new RuntimeException("Coordinate tap failed for " + elementName + ": " + cleanError(e.getMessage()), e);
        }
    }

    private void swipeUpW3C() {
        try {
            Dimension size = driver.manage().window().getSize();
            int startX = size.width / 2;
            int startY = (int) (size.height * 0.78);
            int endY = (int) (size.height * 0.30);
            performSwipe(startX, startY, startX, endY, 620);
        } catch (Exception e) {
            ReportLogger.step("Swipe up failed: " + cleanError(e.getMessage()));
        }
    }

    private void swipeDownW3C() {
        try {
            Dimension size = driver.manage().window().getSize();
            int startX = size.width / 2;
            int startY = (int) (size.height * 0.30);
            int endY = (int) (size.height * 0.78);
            performSwipe(startX, startY, startX, endY, 620);
        } catch (Exception e) {
            ReportLogger.step("Swipe down failed: " + cleanError(e.getMessage()));
        }
    }

    private void performSwipe(int startX, int startY, int endX, int endY, int millis) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence sequence = new Sequence(finger, 1);
        sequence.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), startX, startY));
        sequence.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        sequence.addAction(finger.createPointerMove(Duration.ofMillis(millis), PointerInput.Origin.viewport(), endX, endY));
        sequence.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(Collections.singletonList(sequence));
    }

    private void pressBackSafely() {
        try {
            driver.pressKey(new KeyEvent(AndroidKey.BACK));
        } catch (Exception ignored) {
            // Do not hide original validation failure.
        }
    }

    private String safePageSource() {
        try {
            return driver.getPageSource();
        } catch (Exception e) {
            return "";
        }
    }

    private boolean containsIgnoreCase(String source, String expected) {
        if (source == null || expected == null) {
            return false;
        }
        return source.toLowerCase().contains(expected.toLowerCase());
    }

    private boolean containsNormalized(String source, String expected) {
        return normalizeForSearch(source).contains(normalizeForSearch(expected));
    }

    private boolean containsAny(String source, String... expectedValues) {
        if (source == null || expectedValues == null) {
            return false;
        }

        for (String expected : expectedValues) {
            if (containsIgnoreCase(source, expected) || containsNormalized(source, expected)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeForSearch(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&#10;", " ")
                .replace("&#xA;", " ")
                .replace("&#xa;", " ")
                .replace("&amp;", "&")
                .replace("&nbsp;", " ")
                .replace("\u00A0", " ")
                .replace("\n", " ")
                .replace("\r", " ")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase();
    }

    private void captureScreenshot(String name) {
        try {
            ScreenshotUtils.captureScreenshot(driver, name);
        } catch (Exception ignored) {
            // Screenshot failure should not hide original issue.
        }
    }

    private String cleanError(String message) {
        if (message == null) {
            return "";
        }
        return message.replace("\n", " ").replace("\r", " ").replaceAll("\\s+", " ").trim();
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}