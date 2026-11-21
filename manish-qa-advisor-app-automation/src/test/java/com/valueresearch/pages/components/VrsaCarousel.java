package com.valueresearch.pages.components;

import com.valueresearch.pages.BasePage;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Checks an auto-advancing card carousel: scrolls the page until the carousel is fully visible, then watches it,
 * reading its cards about once a second, and only drags it by hand for cards that never showed up.
 */
public class VrsaCarousel extends BasePage {

    static final int MAX_CAROUSEL_DRAGS = 8;
    static final Duration WATCH_LIMIT = Duration.ofSeconds(45);
    private static final Duration WATCH_POLL = Duration.ofSeconds(1);
    private static final int LOG_TEXT_MAX = 60;

    private final PageScroller scroller;

    /** The scroller brings the carousel into view and performs the slow horizontal drags. */
    public VrsaCarousel(AndroidDriver driver, PageScroller scroller) {
        super(driver);
        this.scroller = scroller;
    }

    /** Verifies every card (a list of strings) against the card descriptions seen while watching and dragging. */
    public void verifyCards(String carouselName, List<List<String>> cards) {
        long started = System.nanoTime();
        List<String> anchors = cards.stream().map(card -> card.get(0)).toList();
        DescSnapshot.Bounds container = bringFullyIntoView(carouselName, anchors);
        Set<String> seen = new LinkedHashSet<>();
        AtomicInteger polls = new AtomicInteger();

        try {
            new WebDriverWait(driver, WATCH_LIMIT, WATCH_POLL).until(d -> {
                polls.incrementAndGet();
                seen.addAll(readCards(anchors));
                return unmatchedCards(cards, seen).isEmpty();
            });
        } catch (TimeoutException watchedLongEnough) {
            // Some cards never appeared while watching; drag the carousel by hand for those below.
        }

        int drags = 0;
        DescSnapshot.Bounds area = swipeArea(container);
        while (!unmatchedCards(cards, seen).isEmpty() && drags < MAX_CAROUSEL_DRAGS) {
            scroller.dragHorizontally(area, true);
            drags++;
            seen.addAll(DescSnapshot.settled(driver, () -> new ArrayList<>(readCards(anchors))));
        }
        report(carouselName, cards, seen, polls.get(), drags, (System.nanoTime() - started) / 1_000_000);
    }

    /** Scrolls the page until the carousel container lies completely inside the page scroller; returns its bounds. */
    private DescSnapshot.Bounds bringFullyIntoView(String carouselName, List<String> anchors) {
        for (int attempt = 0; attempt <= MAX_CAROUSEL_DRAGS; attempt++) {
            Optional<DescSnapshot.Carousel> found = DescSnapshot.carousel(driver, anchors);
            boolean lastAttempt = attempt == MAX_CAROUSEL_DRAGS;
            if (found.isPresent()) {
                DescSnapshot.Bounds bounds = found.get().bounds();
                DescSnapshot.Bounds scrollArea = found.get().scrollArea();
                if (bounds.top() >= scrollArea.top() && bounds.bottom() <= scrollArea.bottom()) {
                    return clampToScreen(bounds);
                }
                if (!lastAttempt) {
                    if (bounds.bottom() > scrollArea.bottom()) {
                        scroller.dragUp();
                    } else {
                        scroller.dragDown();
                    }
                }
            } else if (!lastAttempt) {
                scroller.dragUp();
            }
        }
        String message = carouselName + ": the carousel was not fully visible after " + MAX_CAROUSEL_DRAGS
                + " page drags";
        ReportLogger.fail(message);
        throw new IllegalStateException(message);
    }

    /** Normalized descriptions of every card currently under the carousel container (one page-source read). */
    private Set<String> readCards(List<String> anchors) {
        Set<String> descs = new LinkedHashSet<>();
        DescSnapshot.carousel(driver, anchors)
                .ifPresent(carousel -> carousel.descs().forEach(desc -> descs.add(TextNormalizer.normalize(desc))));
        return descs;
    }

    private DescSnapshot.Bounds clampToScreen(DescSnapshot.Bounds bounds) {
        Dimension screen = driver.manage().window().getSize();
        DescSnapshot.Bounds clamped = new DescSnapshot.Bounds(
                Math.max(0, bounds.left()), Math.max(0, bounds.top()),
                Math.min(screen.width, bounds.right()), Math.min(screen.height, bounds.bottom()));
        if (clamped.width() <= 0 || clamped.height() <= 0) {
            throw new IllegalStateException("Carousel container is outside the screen: " + bounds);
        }
        return clamped;
    }

    /** Fixed once from the container's bounds; the container itself does not move while its cards slide past. */
    private DescSnapshot.Bounds swipeArea(DescSnapshot.Bounds container) {
        int insetX = container.width() / 10;
        int insetY = container.height() / 10;
        return new DescSnapshot.Bounds(container.left() + insetX, container.top() + insetY,
                container.right() - insetX, container.bottom() - insetY);
    }

    private List<Integer> unmatchedCards(List<List<String>> cards, Set<String> seen) {
        List<Integer> unmatched = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) {
            List<String> normalized = cards.get(i).stream().map(TextNormalizer::normalize).toList();
            boolean found = seen.stream().anyMatch(desc -> normalized.stream().allMatch(desc::contains));
            if (!found) {
                unmatched.add(i);
            }
        }
        return unmatched;
    }

    private void report(String carouselName, List<List<String>> cards, Set<String> seen, int polls, int drags,
                        long millis) {
        List<Integer> unmatched = unmatchedCards(cards, seen);
        for (int i = 0; i < cards.size(); i++) {
            if (!unmatched.contains(i)) {
                ReportLogger.pass(carouselName + " card " + (i + 1) + "/" + cards.size() + ": '"
                        + TextNormalizer.clip(cards.get(i).get(0), LOG_TEXT_MAX) + "' verified");
            }
        }
        if (!unmatched.isEmpty()) {
            String never = unmatched.stream()
                    .map(i -> "card " + (i + 1) + " '" + TextNormalizer.clip(cards.get(i).get(0), LOG_TEXT_MAX) + "'")
                    .collect(Collectors.joining(", "));
            String message = carouselName + ": " + unmatched.size() + " of " + cards.size() + " cards never seen: "
                    + never + " (collected " + seen.size() + " descs; watched " + polls + " polls, " + drags
                    + " drags, " + millis + " ms)";
            ReportLogger.fail(message);
            throw new AssertionError(message);
        }
    }
}
