package com.valueresearch.pages.components;

import com.valueresearch.pages.BasePage;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * FAQ accordion. A collapsed item's desc is the question. An expanded item keeps its answer either in the same desc
 * ("question\nanswer") or in child nodes (text parts and link Buttons), so an item's text is read as its own desc
 * plus the descs of everything under it.
 */
public class VrsaFaqSection extends BasePage {

    private static final Duration STABLE_WAIT = Duration.ofSeconds(3);
    private static final Duration STABLE_POLL = Duration.ofMillis(250);
    private static final Duration ANSWER_WAIT = Duration.ofSeconds(5);
    private static final int LINK_OPEN_SECONDS = 8;
    private static final int LOG_TEXT_MAX = 60;

    private final PageScroller scroller;

    /** The scroller brings questions and links into view without flinging and performs pointer taps. */
    public VrsaFaqSection(AndroidDriver driver, PageScroller scroller) {
        super(driver);
        this.scroller = scroller;
    }

    /** Expands each item if needed and checks every answer string; fails once listing all problems. */
    public void verifyAll(List<List<String>> items) {
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            List<String> item = items.get(i);
            String question = item.get(0);
            String label = "FAQ q" + (i + 1) + " '" + TextNormalizer.clip(question, LOG_TEXT_MAX) + "'";
            try {
                List<String> texts = expand(question, item.get(1));
                List<String> missing = item.subList(1, item.size()).stream()
                        .filter(answer -> !contains(texts, answer))
                        .toList();
                if (missing.isEmpty()) {
                    ReportLogger.pass(label + ": answer verified");
                } else {
                    String message = label + ": " + missing.size() + " of " + (item.size() - 1)
                            + " answer texts missing: " + quoted(missing) + " (item has "
                            + itemTexts(question).size() + " descs; first: '"
                            + TextNormalizer.clip(texts.get(0), LOG_TEXT_MAX) + "')";
                    ReportLogger.fail(message);
                    failures.add(message);
                }
            } catch (NoSuchElementException | TimeoutException notFound) {
                String message = label + ": question not found on screen";
                ReportLogger.fail(message);
                failures.add(message);
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join("\n", failures));
        }
    }

    /**
     * Expands only the given question, scrolls to the link inside its answer and clicks the Button whose desc
     * contains the link text. For links whose Button bounds match the link exactly.
     */
    public void openLink(String question, String linkText) {
        expand(question, null);
        scroller.scrollUntilVisible(linkText);
        ReportLogger.step("Tap '" + TextNormalizer.clip(linkText, LOG_TEXT_MAX) + "'");
        tap(linkButton(linkText));
    }

    /**
     * Same as {@link #openLink}, but taps with a pointer at the link's words, for a link that wraps over two lines
     * (its Button bounds then include plain text, so a click at the centre misses the link). Taps near the last
     * word first; if the expected app is not in the foreground within 8 s, taps near the first word.
     */
    public void openWrappedLink(String question, String linkText, String expectedPackage) {
        expand(question, null);
        scroller.scrollUntilVisible(linkText);
        Rectangle rect = el(linkButton(linkText)).getRect();
        DescSnapshot.Bounds bounds = new DescSnapshot.Bounds(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height);
        String[] words = linkText.trim().split("\\s+");
        int[] last = endOfLinkPoint(bounds);
        int[] first = startOfLinkPoint(bounds);

        ReportLogger.step("Tap '" + TextNormalizer.clip(linkText, LOG_TEXT_MAX) + "' at the '"
                + TextNormalizer.clip(words[words.length - 1], LOG_TEXT_MAX) + "' word (" + last[0] + ", " + last[1] + ")");
        scroller.tapAt(last[0], last[1]);
        if (inForegroundWithin(expectedPackage)) {
            return;
        }
        ReportLogger.step("Retry tapping '" + TextNormalizer.clip(linkText, LOG_TEXT_MAX) + "' at the '"
                + TextNormalizer.clip(words[0], LOG_TEXT_MAX) + "' word (" + first[0] + ", " + first[1] + ")");
        scroller.tapAt(first[0], first[1]);
        if (inForegroundWithin(expectedPackage)) {
            return;
        }
        String message = "Tapped '" + TextNormalizer.clip(linkText, LOG_TEXT_MAX) + "' at both link words but "
                + expectedPackage + " did not come to the foreground within " + LINK_OPEN_SECONDS + " s each";
        ReportLogger.fail(message);
        throw new AssertionError(message);
    }

    /** Point on the last line of the link: 6% of the width from the left, 25% of the height above the bottom. */
    static int[] endOfLinkPoint(DescSnapshot.Bounds bounds) {
        return new int[] {bounds.left() + bounds.width() * 6 / 100, bounds.bottom() - bounds.height() * 25 / 100};
    }

    /** Point on the first line of the link: 6% of the width from the right, 25% of the height below the top. */
    static int[] startOfLinkPoint(DescSnapshot.Bounds bounds) {
        return new int[] {bounds.right() - bounds.width() * 6 / 100, bounds.top() + bounds.height() * 25 / 100};
    }

    private boolean inForegroundWithin(String expectedPackage) {
        try {
            new WebDriverWait(driver, Duration.ofSeconds(LINK_OPEN_SECONDS), ExecutionProfile.pollingInterval())
                    .until(d -> expectedPackage.equals(driver.getCurrentPackage()));
            return true;
        } catch (TimeoutException notOpened) {
            return false;
        }
    }

    /**
     * Scrolls to the question and taps it open unless it already is. With {@code firstAnswer}, "open" means that text
     * is in the item or any visible desc; without it, the item must have more than the bare question. The tap waits
     * for the item to stop moving (an earlier item's expand animation pushes it down). If the item is still collapsed
     * 5 s after the tap, it waits for stable bounds again and taps one more time. Returns the item's texts followed
     * by every visible desc.
     */
    private List<String> expand(String question, String firstAnswer) {
        scroller.scrollUntilVisible(question);
        if (isOpen(question, firstAnswer)) {
            return itemAndVisibleTexts(question);
        }
        awaitStableBounds(question);
        ReportLogger.step("Expand FAQ '" + TextNormalizer.clip(question, LOG_TEXT_MAX) + "'");
        tap(itemBy(question));
        awaitOpen(question, firstAnswer);
        if (!isOpen(question, firstAnswer) && stillCollapsed(question)) {
            awaitStableBounds(question);
            ReportLogger.step("Retry expanding FAQ '" + TextNormalizer.clip(question, LOG_TEXT_MAX)
                    + "' (still collapsed 5 s after the first tap)");
            tap(itemBy(question));
            awaitOpen(question, firstAnswer);
        }
        return itemAndVisibleTexts(question);
    }

    /** Waits (250 ms polling, max 3 s) until the question's bounds are identical in two consecutive reads. */
    private void awaitStableBounds(String question) {
        AtomicReference<Optional<DescSnapshot.Bounds>> previous = new AtomicReference<>(Optional.empty());
        try {
            new WebDriverWait(driver, STABLE_WAIT, STABLE_POLL).until(d -> {
                Optional<DescSnapshot.Bounds> now = DescSnapshot.itemBounds(driver, question);
                Optional<DescSnapshot.Bounds> prior = previous.getAndSet(now);
                return now.isPresent() && now.equals(prior);
            });
        } catch (TimeoutException stillMoving) {
            // The item kept moving for 3 s; tap anyway and let the retry logic handle a miss.
        }
    }

    private void awaitOpen(String question, String firstAnswer) {
        try {
            new WebDriverWait(driver, ANSWER_WAIT, ExecutionProfile.pollingInterval())
                    .until(d -> isOpen(question, firstAnswer));
        } catch (TimeoutException notOpen) {
            // The caller checks once more and decides whether to retry or report what is missing.
        }
    }

    private boolean isOpen(String question, String firstAnswer) {
        List<String> texts = itemTexts(question);
        if (firstAnswer != null) {
            return contains(texts, firstAnswer) || contains(visibleTexts(), firstAnswer);
        }
        return texts.size() > 1
                || (!texts.isEmpty() && TextNormalizer.normalize(texts.get(0)).length()
                > TextNormalizer.normalize(question).length());
    }

    /** True when the item exists, has no child descs and its own desc is just the question. */
    private boolean stillCollapsed(String question) {
        List<String> texts = itemTexts(question);
        return texts.size() == 1
                && TextNormalizer.normalize(texts.get(0)).equals(TextNormalizer.normalize(question));
    }

    /** The item's own desc followed by every descendant desc; empty when the question is not on screen. */
    private List<String> itemTexts(String question) {
        return DescSnapshot.subtreeDescs(driver, question).orElse(List.of());
    }

    private List<String> visibleTexts() {
        return DescSnapshot.descs(DescSnapshot.screen(driver));
    }

    private List<String> itemAndVisibleTexts(String question) {
        List<String> item = itemTexts(question);
        if (item.isEmpty()) {
            throw new NoSuchElementException("FAQ question not on screen: '"
                    + TextNormalizer.clip(question, LOG_TEXT_MAX) + "'");
        }
        List<String> all = new ArrayList<>(item);
        all.addAll(visibleTexts());
        return all;
    }

    private static boolean contains(List<String> texts, String expected) {
        String normalized = TextNormalizer.normalize(expected);
        return texts.stream().anyMatch(text -> TextNormalizer.normalize(text).contains(normalized));
    }

    private static String quoted(List<String> texts) {
        return texts.stream().map(text -> "'" + TextNormalizer.clip(text, LOG_TEXT_MAX) + "'")
                .collect(Collectors.joining(", "));
    }

    private static By linkButton(String linkText) {
        return AppiumBy.androidUIAutomator("new UiSelector().className(\"android.widget.Button\")"
                + ".descriptionMatches(\"" + TextNormalizer.uiSelectorEscape(TextNormalizer.containsRegex(linkText)) + "\")");
    }

    /** The clickable accordion row whose desc contains the question (not the answer parts nested inside it). */
    private static By itemBy(String question) {
        return AppiumBy.androidUIAutomator(
                TextNormalizer.descriptionMatchesSelector(TextNormalizer.containsRegex(question)) + ".clickable(true)");
    }
}
