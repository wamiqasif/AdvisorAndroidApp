package com.valueresearch.tests;

import com.aventstack.extentreports.ExtentTest;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.StoriesVideosPage;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ModuleScreenKeeper;
import com.valueresearch.utils.ReportLogger;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * VRSA Stories & Videos automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * SV_001 opens the module from Hub and the dependent cases continue on the screen the previous case left
 * open. Whenever the account session is re-prepared and the module is no longer open (relaunch/recovery),
 * the next case re-opens Stories & Videos from Hub instead of assuming it is still open.
 */
public class StoriesVideosTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    // Static UI labels and limits only; no editorial text (story/video titles, dates, authors, body) is asserted.
    private static final String STORY_CATEGORY = "FUND ADVISOR'S NOTE";
    private static final DateTimeFormatter CARD_DATE = DateTimeFormatter.ofPattern("d MMM, uuuu", Locale.ENGLISH);
    private static final int MAX_LINK_STORIES = 5;
    private static final String FA_TAB_MESSAGE = "Fund Advisor's Note tab tap had no effect (the Quick Guides list is still showing)";
    private static final String QG_TAB_MESSAGE = "Quick Guides tab tap had no effect (no cards, or still the Fund Advisor's Note list)";
    private static final String NO_LINK_MESSAGE = "No inline link in first 5 stories \u2013 content-dependent";
    // TODO(a11y-bug?): fixture 01 shows no story card nodes under the Fund Advisor's Note ScrollView. Confirm on device.
    private static final String STORY_LIST_MESSAGE = "Fund Advisor's Note list shows no story cards "
            + "(likely app accessibility bug: the ScrollView exposes no child nodes; confirm on device)";
    private static final String QUICK_GUIDES_LIST_MESSAGE = "Quick Guides list shows no cards "
            + "(expected nodes: content-desc '<title>\\n<date>' inside the ScrollView)";

    private final ModuleScreenKeeper storiesVideosScreen =
            new ModuleScreenKeeper(() -> new StoriesVideosPage(driver).isModuleScreenVisible());

    private AdvisorAccountSession accountSession;
    private String advisorPackage = "";

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
        storiesVideosScreen.markClosed();
    }

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. The current Stories & Videos screen is kept only when the
     * verified session is still inside the module; otherwise the module is re-opened from Hub.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareStoriesVideosAccount(Method testMethod, @Optional("PASSWORD") String loginMethod) {
        AuthHelper.LoginMethod method;
        try {
            method = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD");
        }
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
            storiesVideosScreen.markClosed();
        }
        try {
            try {
                storiesVideosScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, storiesVideosScreen::shouldKeepScreen);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                storiesVideosScreen.markClosed();
                storiesVideosScreen.beginPrepare();
                accountSession.prepare(MODULE_ACCOUNT, method, storiesVideosScreen::shouldKeepScreen);
            }
        } catch (RuntimeException | AssertionError failure) {
            accountSession.invalidate();
            storiesVideosScreen.markClosed();
            throw failure;
        } finally {
            accountSession.restoreTimingSettings();
        }
        if (!storiesVideosScreen.wasKeptByLastPrepare()) {
            // prepare() ended on Hub: the module is closed. SV_001 opens it itself; later cases re-open it here.
            storiesVideosScreen.markClosed();
            if (!testMethod.getName().startsWith("SV_001_")) {
                new StoriesVideosPage(driver).openStoriesAndVideosFromHub();
                storiesVideosScreen.markOpened();
            }
        }
    }

    @Test(priority = 1)
    public void SV_001_OpenStoriesAndVideosFromHub() {
        createExtentTest(
                "SV_001",
                "Open Stories & Videos from Hub",
                "Open Hub tab, locate Mutual Funds section, tap Stories & Videos, and verify module opens"
        );

        ReportLogger.step("Starting test case: SV_001 - Open Stories & Videos from Hub");

        StoriesVideosPage page = new StoriesVideosPage(driver);
        page.openStoriesAndVideosFromHub();
        storiesVideosScreen.markOpened();

        markPassed("SV_001 - Stories & Videos opened successfully");
    }

    @Test(priority = 2, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_002_VerifyLandingStaticContent() {
        createExtentTest(
                "SV_002",
                "Verify Stories & Videos landing static content",
                "Validate Stories & Videos title, Fund Advisor's Note chip, and Quick Guides chip"
        );

        ReportLogger.step("Starting test case: SV_002 - Verify landing static content");
        StoriesVideosPage page = startOnList();
        Assert.assertTrue(page.isStoriesTitleVisible(), "Stories & Videos title is not visible");
        Assert.assertTrue(page.isFundAdvisorTabVisible(), "Fund Advisor's Note tab is not visible");
        Assert.assertTrue(page.isQuickGuidesTabVisible(), "Quick Guides tab is not visible");
        markPassed("SV_002 - Landing static content validated successfully");
    }

    @Test(priority = 3, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_003_VerifyFundAdvisorNotesStoryList() {
        createExtentTest(
                "SV_003",
                "Verify Fund Advisor's Note story list",
                "Read the visible story cards at runtime; validate non-empty list, non-blank titles, well-formed dates and no duplicate titles"
        );

        ReportLogger.step("Starting test case: SV_003 - Verify Fund Advisor's Note story list");
        StoriesVideosPage page = startOnList();
        Assert.assertTrue(page.selectFundAdvisorNotesTab(), FA_TAB_MESSAGE);
        Assert.assertTrue(page.waitForCards(), STORY_LIST_MESSAGE);
        assertCardsWellFormed(page.getVisibleCards(), "Fund Advisor's Note");
        markPassed("SV_003 - Fund Advisor's Note story list validated successfully");
    }

    @Test(priority = 4, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_004_VerifyOpenFirstStoryDetail() {
        createExtentTest(
                "SV_004",
                "Verify first story opens detail page",
                "Tap first Fund Advisor's Note story and verify detail screen opens"
        );

        ReportLogger.step("Starting test case: SV_004 - Verify first story opens detail page");
        StoriesVideosPage page = startOnList();
        try {
            openFirstStory(page);
            Assert.assertTrue(page.isStoryDetailVisible(), "Story detail category node is not visible after opening the first story");
            markPassed("SV_004 - First story detail opened successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }

    @Test(priority = 5, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_005_VerifyFirstStoryDetailTopContent() {
        createExtentTest(
                "SV_005",
                "Verify first story detail top content",
                "Validate story title, category, and opening body text on story detail screen"
        );

        ReportLogger.step("Starting test case: SV_005 - Verify first story detail top content");
        StoriesVideosPage page = startOnList();
        try {
            String firstTitle = openFirstStory(page);
            StoriesVideosPage.StoryTop top = page.readStoryTop();
            Assert.assertEquals(top.category(), STORY_CATEGORY, "Story category node");
            Assert.assertFalse(top.author().isBlank(), "Story author node is missing or blank");
            assertDateWellFormed(top.date(), "Story date node");
            Assert.assertEquals(top.title(), firstTitle, "Story detail title node must match the tapped card");
            Assert.assertTrue(top.bodyParagraphs() >= 1, "Story detail shows no body paragraph after the title");
            ReportLogger.info("Story detail read at runtime: title='" + top.title() + "', author='" + top.author()
                    + "', date=" + top.date() + ", body nodes=" + top.bodyParagraphs());
            markPassed("SV_005 - First story detail top content validated successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }

    @Test(priority = 6, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_006_VerifyFirstStoryDetailScrollContent() {
        createExtentTest(
                "SV_006",
                "Verify first story detail scroll content",
                "Scroll first story detail and validate lower body/bottom text markers are reachable"
        );

        ReportLogger.step("Starting test case: SV_006 - Verify first story detail scroll content");
        StoriesVideosPage page = startOnList();
        try {
            openFirstStory(page);
            StoriesVideosPage.ScrollResult scroll = page.scrollStoryDetailOnce();
            Assert.assertTrue(scroll.moved(), "Story detail did not scroll");
            Assert.assertTrue(scroll.contentChanged(), "Story detail scrolled but the visible content did not change");
            markPassed("SV_006 - First story detail scroll content validated successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }

    @Test(priority = 7, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_007_VerifyBackFromStoryDetailToList() {
        createExtentTest(
                "SV_007",
                "Verify back from story detail to list",
                "Validate back navigation from story detail returns to Stories & Videos list"
        );

        ReportLogger.step("Starting test case: SV_007 - Verify back from story detail to list");
        StoriesVideosPage page = startOnList();
        String firstTitle = openFirstStory(page);
        // Taps the "Go back" Button and verifies: story title node gone, Fund Advisor's Note tab and a card shown.
        Assert.assertTrue(page.goBackFromStory(firstTitle),
                "Go back from the story did not return to the list (story title still shown, or tab/cards not shown)");
        Assert.assertTrue(page.waitForCards(), STORY_LIST_MESSAGE);
        List<String> titles = page.getVisibleStoryTitles();
        Assert.assertFalse(titles.isEmpty(), "List shows no story cards after back");
        Assert.assertEquals(titles.get(0), firstTitle, "First story after back must be the one that was opened");
        markPassed("SV_007 - Back from story detail to list validated successfully");
    }

    @Test(priority = 8, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_008_VerifyQuickGuidesTabSwitch() {
        createExtentTest(
                "SV_008",
                "Verify Quick Guides tab switch",
                "Tap Quick Guides chip and validate videos list loads"
        );

        ReportLogger.step("Starting test case: SV_008 - Verify Quick Guides tab switch");
        StoriesVideosPage page = startOnList();
        Assert.assertTrue(page.selectFundAdvisorNotesTab(), FA_TAB_MESSAGE);
        Assert.assertTrue(page.selectQuickGuidesTab(), QG_TAB_MESSAGE);
        // TODO(selected-attribute): judge the active tab by the tab node's selected attribute once confirmed on device.
        Assert.assertTrue(page.waitForCards(), QUICK_GUIDES_LIST_MESSAGE);
        markPassed("SV_008 - Quick Guides tab switch validated successfully");
    }

    @Test(priority = 9, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_009_VerifyQuickGuidesVideoList() {
        createExtentTest(
                "SV_009",
                "Verify Quick Guides video list",
                "Read the visible video cards at runtime; validate non-empty list, non-blank titles, well-formed dates and no duplicate titles"
        );

        ReportLogger.step("Starting test case: SV_009 - Verify Quick Guides video list");
        StoriesVideosPage page = startOnList();
        Assert.assertTrue(page.selectQuickGuidesTab(), QG_TAB_MESSAGE);
        Assert.assertTrue(page.waitForCards(), QUICK_GUIDES_LIST_MESSAGE);
        assertCardsWellFormed(page.getVisibleCards(), "Quick Guides");
        markPassed("SV_009 - Quick Guides video list validated successfully");
    }

    @Test(priority = 10, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_010_VerifyOpenFirstQuickGuideVideo() {
        createExtentTest(
                "SV_010",
                "Verify first Quick Guides video opens",
                "Tap first Quick Guides video and validate video/player/loading screen response"
        );

        ReportLogger.step("Starting test case: SV_010 - Verify first Quick Guides video opens");
        StoriesVideosPage page = startOnList();
        try {
            openFirstVideo(page);
            markPassed("SV_010 - First Quick Guides video tap validated successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }

    @Test(priority = 11, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_011_VerifyBackFromVideoToQuickGuidesList() {
        createExtentTest(
                "SV_011",
                "Verify back from video to Quick Guides list",
                "Validate back navigation from video/player/loading screen returns to Quick Guides list"
        );

        ReportLogger.step("Starting test case: SV_011 - Verify back from video to Quick Guides list");
        StoriesVideosPage page = startOnList();
        String firstVideo = openFirstVideo(page);
        Assert.assertTrue(page.returnToQuickGuidesList(advisorPackage), "Back from the video did not return to the Quick Guides list");
        Assert.assertTrue(page.getVisibleVideoTitles().contains(firstVideo), "The opened video is not in the list after back: " + firstVideo);
        markPassed("SV_011 - Back from video to Quick Guides list validated successfully");
    }

    @Test(priority = 12, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_012_VerifySelectedTabRetapDoesNotNavigateAway() {
        createExtentTest(
                "SV_012",
                "Negative: verify selected tab re-tap does not navigate away",
                "Re-tap selected Fund Advisor's Note tab and validate list remains active without opening story detail"
        );

        ReportLogger.step("Starting test case: SV_012 - Negative selected tab re-tap validation");
        StoriesVideosPage page = startOnList();
        Assert.assertTrue(page.selectFundAdvisorNotesTab(), FA_TAB_MESSAGE);
        List<String> before = page.getVisibleStoryTitles();
        Assert.assertTrue(page.selectFundAdvisorNotesTab(), FA_TAB_MESSAGE);
        Assert.assertTrue(page.isModuleScreenVisible(), "Re-tapping the selected tab left the Stories & Videos list");
        Assert.assertFalse(page.isStoryDetailVisible(), "Re-tapping the selected tab opened a story");
        if (!before.isEmpty()) {
            Assert.assertTrue(page.waitForCards(), STORY_LIST_MESSAGE);
            Assert.assertEquals(page.getVisibleStoryTitles(), before, "Re-tapping the selected tab changed the list");
        }
        markPassed("SV_012 - Selected tab re-tap negative validation passed");
    }

    @Test(priority = 13, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_013_VerifyRapidTabSwitchDoesNotCrash() {
        createExtentTest(
                "SV_013",
                "Verify rapid tab switching stability",
                "Rapidly switch between Fund Advisor's Note and Quick Guides and validate no crash/ANR"
        );

        ReportLogger.step("Starting test case: SV_013 - Verify rapid tab switching stability");
        StoriesVideosPage page = startOnList();
        for (int cycle = 1; cycle <= 3; cycle++) {
            ReportLogger.step("Rapid tab switch cycle: " + cycle);
            page.tapQuickGuidesTabOnly();
            page.tapFundAdvisorNotesTabOnly();
        }
        Assert.assertTrue(page.selectQuickGuidesTab(), QG_TAB_MESSAGE);
        Assert.assertTrue(page.isModuleScreenVisible(), "Tab chips are not visible after rapid tab switching");
        page.verifyStoriesVideosScreenStability();
        markPassed("SV_013 - Rapid tab switching stability validated successfully");
    }

    @Test(priority = 14, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_014_VerifyStoriesVideosScreenStability() {
        createExtentTest(
                "SV_014",
                "Verify Stories & Videos screen stability",
                "Validate Stories & Videos screen does not show crash or ANR markers"
        );

        ReportLogger.step("Starting test case: SV_014 - Verify Stories & Videos screen stability");
        startOnList().verifyStoriesVideosScreenStability();
        markPassed("SV_014 - Stories & Videos screen stability validated successfully");
    }

    @Test(priority = 15, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_015_VerifyStoryInternalHyperlinksPresent() {
        createExtentTest(
                "SV_015",
                "Verify story internal hyperlinks present",
                "Search the first stories (cap 5) for an inline link Button; skip when none has one"
        );

        ReportLogger.step("Starting test case: SV_015 - Verify story internal hyperlinks present");
        StoriesVideosPage page = startOnList();
        try {
            java.util.Optional<StoriesVideosPage.StoryLink> link = page.findStoryWithInlineLink(MAX_LINK_STORIES);
            if (link.isEmpty()) {
                throw new SkipException(NO_LINK_MESSAGE);
            }
            ReportLogger.info("Inline link found at runtime in story " + (link.get().storyIndex() + 1) + " '"
                    + link.get().storyTitle() + "': '" + link.get().linkText() + "'");
            Assert.assertFalse(link.get().linkText().isBlank(), "Inline link Button has a blank description");
            markPassed("SV_015 - Story internal hyperlinks validated successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }


    @Test(priority = 16, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_016_VerifyStoryInternalHyperlinksOpen() {
        createExtentTest(
                "SV_016",
                "Verify story internal hyperlinks open",
                "Open an inline link found at runtime (first 5 stories) and validate it leaves the story and back returns"
        );

        ReportLogger.step("Starting test case: SV_016 - Verify story internal hyperlinks open");
        StoriesVideosPage page = startOnList();
        try {
            java.util.Optional<StoriesVideosPage.StoryLink> link = page.findStoryWithInlineLink(MAX_LINK_STORIES);
            if (link.isEmpty()) {
                throw new SkipException(NO_LINK_MESSAGE);
            }
            ReportLogger.info("Opening inline link '" + link.get().linkText() + "' from story '" + link.get().storyTitle() + "'");
            Assert.assertTrue(page.bringLinkIntoReadingZone(link.get().linkText()),
                    "Could not scroll the link into the middle 20-75% of the story screen: " + link.get().linkText());
            Set<String> storyBody = page.visibleBodyDescs();
            Assert.assertFalse(storyBody.isEmpty(), "No body paragraph is on screen next to the link");
            // TODO(destination-anchor): only "story no longer visible" is asserted; capture the link destination screen(s).
            Assert.assertTrue(page.tapInlineLinkAndVerifyLeft(link.get().linkText(), storyBody),
                    "Tapping the inline link did not leave the story (link Button or story paragraphs still shown): "
                            + link.get().linkText());
            Assert.assertTrue(page.returnFromLinkDestination(link.get().linkText()),
                    "Back from the link destination did not show the same inline link again: " + link.get().linkText());
            markPassed("SV_016 - Story internal hyperlinks opened successfully");
        } finally {
            // The next test starts clean; its own ensureOnStoriesList() remains the safety net.
            page.returnToList();
        }
    }

    @Test(priority = 17, dependsOnMethods = "SV_001_OpenStoriesAndVideosFromHub")
    public void SV_017_VerifyBackNavigationToHub() {
        createExtentTest(
                "SV_017",
                "Verify back navigation to Hub",
                "Validate back navigation from Stories & Videos page returns user to Hub Mutual Funds area"
        );

        ReportLogger.step("Starting test case: SV_017 - Verify back navigation to Hub");
        startOnList().verifyBackNavigationToHub();
        markPassed("SV_017 - Back navigation to Hub validated successfully");
    }

    /**
     * Every Stories test starts here (SV_001 opens the module from Hub itself): the test does not depend on where the
     * previous one ended, including after a failure. Nothing is tapped before the list check passes.
     */
    private StoriesVideosPage startOnList() {
        StoriesVideosPage page = new StoriesVideosPage(driver);
        Assert.assertTrue(page.ensureOnStoriesList(),
                "Could not get back to the Stories & Videos list. Current screen: " + page.describeScreen());
        return page;
    }

    /** Opens the first story shown in the list (title read at runtime); fails unless the detail title and category nodes appear. */
    private String openFirstStory(StoriesVideosPage page) {
        Assert.assertTrue(page.selectFundAdvisorNotesTab(), FA_TAB_MESSAGE);
        Assert.assertTrue(page.waitForCards(), STORY_LIST_MESSAGE);
        List<String> titles = page.getVisibleStoryTitles();
        Assert.assertFalse(titles.isEmpty(), "List shows no story cards");
        String firstTitle = titles.get(0);
        ReportLogger.info("First story at runtime: " + firstTitle);
        Assert.assertTrue(page.openStoryCard(firstTitle),
                "Story detail does not show a node whose content-desc is exactly the tapped card's title: " + firstTitle);
        Assert.assertTrue(page.waitForStoryCategory(),
                "Story detail category node not found after the title was confirmed. Locator: accessibilityId(\""
                        + STORY_CATEGORY + "\") with a straight apostrophe (U+0027), as in fixture 03");
        ReportLogger.info("Verified: story detail opened (title and category nodes shown)");
        return firstTitle;
    }

    /** Opens the first Quick Guides video (title read at runtime); remembers the package to detect an external player. */
    private String openFirstVideo(StoriesVideosPage page) {
        Assert.assertTrue(page.selectQuickGuidesTab(), QG_TAB_MESSAGE);
        Assert.assertTrue(page.waitForCards(), QUICK_GUIDES_LIST_MESSAGE);
        List<String> titles = page.getVisibleVideoTitles();
        Assert.assertFalse(titles.isEmpty(), "List shows no video cards");
        String firstVideo = titles.get(0);
        ReportLogger.info("First video at runtime: " + firstVideo);
        advisorPackage = page.currentPackage();
        Assert.assertTrue(page.openVideoCard(firstVideo, advisorPackage),
                "Tapping the first video did not leave the Quick Guides list: " + firstVideo);
        return firstVideo;
    }

    /** Structure only: non-empty, non-blank titles, well-formed dates, no duplicate titles. Titles are logged. */
    private void assertCardsWellFormed(List<StoriesVideosPage.Card> cards, String listName) {
        Assert.assertFalse(cards.isEmpty(), listName + " list shows no cards");
        Set<String> titles = new HashSet<>();
        StringBuilder log = new StringBuilder();
        for (StoriesVideosPage.Card card : cards) {
            Assert.assertFalse(card.title().isBlank(), listName + " card has a blank title");
            assertDateWellFormed(card.date(), listName + " card date for '" + card.title() + "'");
            Assert.assertTrue(titles.add(card.title()), listName + " shows a duplicate title: " + card.title());
            log.append("\n - ").append(card.title()).append(" | ").append(card.date());
        }
        ReportLogger.info(listName + " cards read at runtime (" + cards.size() + "):" + log);
    }

    private void assertDateWellFormed(String date, String what) {
        try {
            LocalDate.parse(date, CARD_DATE);
        } catch (DateTimeParseException invalid) {
            Assert.fail(what + " is not a valid 'd MMM, yyyy' date: '" + date + "'");
        }
    }

    private void createExtentTest(String caseId, String title, String validation) {
        ExtentTest test = ExtentManager.getExtentReports().createTest(caseId + " - " + title);
        ExtentTestManager.setTest(test);

        ExtentTestManager.getTest().info(
                "Module: Stories & Videos<br>"
                        + "Case ID: " + caseId + "<br>"
                        + "Validation: " + validation
        );
    }

    private void markPassed(String message) {
        ExtentTestManager.getTest().pass(
                "<span class='badge white-text green'>" + message + "</span>"
        );
        ReportLogger.pass("Completed test case: " + message);
    }
}