package com.valueresearch.pages.components;

import com.valueresearch.pages.BasePage;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Scrolls the landing page with slow W3C pointer drags that pause before release, so Flutter never flings.
 * The "after" snapshot of one drag is the "before" of the next, and drags toward a known text follow the order
 * in which the page content was captured.
 */
public class PageScroller extends BasePage {

    static final int MAX_TOP_DRAGS = 30;
    static final int MAX_TOTAL_DRAGS = 40;
    static final int MAX_DIRECTION_FLIPS = 2;

    private static final double START_RATIO = 0.75;
    private static final double END_RATIO = 0.30;
    private static final double CAROUSEL_START_RATIO = 0.75;
    private static final double CAROUSEL_END_RATIO = 0.25;
    private static final Duration MOVE_DURATION = Duration.ofMillis(800);
    private static final Duration HOLD_BEFORE_RELEASE = Duration.ofMillis(300);
    private static final Duration TAP_HOLD = Duration.ofMillis(80);
    private static final int LOG_TEXT_MAX = 60;
    private static final int MOVE_THRESHOLD_PX = 20;

    private final String normalizedMarker;
    private DescSnapshot.Page current;
    private int dragsUsed;
    private CaptureOrder captureOrder = CaptureOrder.EMPTY;
    private boolean lastDragUp = true;

    /** The marker (the landing's top-of-page content-desc) tells scrollToTop when the top has been reached. */
    public PageScroller(AndroidDriver driver, String marker) {
        super(driver);
        this.normalizedMarker = TextNormalizer.normalize(marker);
    }

    /** Page content in top-to-bottom order (normalized descs), used to choose the drag direction toward a text. */
    public void useOrder(List<String> orderedNormalizedDescs) {
        this.captureOrder = new CaptureOrder(orderedNormalizedDescs);
    }

    /** Re-reads the screen once; call after any action other than a scroller drag (taps, app switches). */
    public void refresh() {
        current = DescSnapshot.page(driver);
    }

    /** Normalized descriptions from the latest snapshot (no new page-source read). */
    public List<String> currentDescs() {
        return descsOf(currentPage());
    }

    /** Drags the content up (moving toward the bottom of the page); true when the visible content moved. */
    public boolean dragUp() {
        return drag(true);
    }

    /** Drags the content down (moving toward the top of the page); true when the visible content moved. */
    public boolean dragDown() {
        return drag(false);
    }

    /**
     * One slow horizontal drag inside the given area (a carousel's container), with the same pause before release.
     * Moves toward the next card when {@code toNext} is true. The cached page snapshot is dropped afterwards.
     */
    public void dragHorizontally(DescSnapshot.Bounds area, boolean toNext) {
        int y = (area.top() + area.bottom()) / 2;
        int from = area.left() + (int) (area.width() * (toNext ? CAROUSEL_START_RATIO : CAROUSEL_END_RATIO));
        int to = area.left() + (int) (area.width() * (toNext ? CAROUSEL_END_RATIO : CAROUSEL_START_RATIO));
        perform(from, y, to, y);
        current = null;
    }

    /** A W3C pointer tap at screen coordinates (for link words inside a larger element). Drops the cached snapshot. */
    public void tapAt(int x, int y) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence tap = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, TAP_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(tap));
        current = null;
    }

    /** Drags down until the marker is visible or the content stops moving; true when the marker is visible. */
    public boolean scrollToTop() {
        refresh();
        if (markerShown()) {
            return true;
        }
        ReportLogger.step("Scroll to the top of the landing page");
        dragsUsed = 0;
        return rewind();
    }

    /**
     * Drags toward a description matching containsRegex(text). When the captured page order is known and the text is
     * in it, the direction comes from comparing the text's position with what is on screen; otherwise it drags up,
     * rewinds to the top at the bottom and searches once more. Gives up after 40 drags in total.
     */
    public void scrollUntilVisible(String text) {
        long started = System.nanoTime();
        refresh();
        Pattern target = Pattern.compile(TextNormalizer.containsRegex(text));
        if (shown(target)) {
            return;
        }
        ReportLogger.step("Scroll to '" + TextNormalizer.clip(text, LOG_TEXT_MAX) + "'");
        dragsUsed = 0;
        DirectedOutcome outcome = directedSearch(target, text, started);
        if (outcome == DirectedOutcome.FOUND) {
            return;
        }
        if (outcome == DirectedOutcome.OSCILLATED) {
            ReportLogger.console("WARN", "Scroll to '" + TextNormalizer.clip(text, LOG_TEXT_MAX)
                    + "': the drag direction flipped more than " + MAX_DIRECTION_FLIPS + " times after " + dragsUsed
                    + " drags; scrolling to the top and searching downward only");
            rewind();
            dragsUsed = 0;
            if (shown(target) || searchDown(target, text, started)) {
                return;
            }
            throw failure("Could not bring '" + TextNormalizer.clip(text, LOG_TEXT_MAX) + "' into view: the direction "
                    + "kept flipping, so it rewound to the top and searched downward only", started);
        }
        if (searchDown(target, text, started)) {
            return;
        }
        rewind();
        if (shown(target) || searchDown(target, text, started)) {
            return;
        }
        throw failure("Could not bring '" + TextNormalizer.clip(text, LOG_TEXT_MAX) + "' into view: searched to the "
                + "bottom, rewound to the top and searched again", started);
    }

    private enum DirectedOutcome { FOUND, UNAVAILABLE, OSCILLATED }

    /**
     * Drags toward the text's captured position. UNAVAILABLE when the position cannot be worked out or the page edge
     * was hit; OSCILLATED when the direction flipped more than twice.
     */
    private DirectedOutcome directedSearch(Pattern target, String text, long started) {
        OptionalInt targetIndex = captureOrder.indexOfText(text);
        if (targetIndex.isEmpty()) {
            return DirectedOutcome.UNAVAILABLE;
        }
        int flips = 0;
        Boolean previous = null;
        while (dragsUsed < MAX_TOTAL_DRAGS) {
            OptionalInt position = captureOrder.positionOf(visibleDescs());
            boolean up = captureOrder.towardBottom(targetIndex.getAsInt(), position, lastDragUp);
            if (previous != null && previous != up && ++flips > MAX_DIRECTION_FLIPS) {
                return DirectedOutcome.OSCILLATED;
            }
            previous = up;
            boolean moved = drag(up);
            dragsUsed++;
            if (shown(target)) {
                return DirectedOutcome.FOUND;
            }
            if (!moved) {
                return DirectedOutcome.UNAVAILABLE;
            }
        }
        throw failure("Could not bring '" + TextNormalizer.clip(text, LOG_TEXT_MAX)
                + "' into view: stopped at the drag limit", started);
    }

    /** Normalized descriptions on screen outside carousels (their cards change by themselves). */
    private List<String> visibleDescs() {
        return currentPage().entries().stream()
                .filter(entry -> !entry.inHorizontalScroller())
                .map(entry -> TextNormalizer.normalize(entry.desc()))
                .toList();
    }

    private boolean searchDown(Pattern target, String text, long started) {
        while (true) {
            if (dragsUsed >= MAX_TOTAL_DRAGS) {
                throw failure("Could not bring '" + TextNormalizer.clip(text, LOG_TEXT_MAX)
                        + "' into view: stopped at the drag limit", started);
            }
            boolean moved = drag(true);
            dragsUsed++;
            if (shown(target)) {
                return true;
            }
            if (!moved) {
                return false;
            }
        }
    }

    private boolean rewind() {
        for (int i = 0; i < MAX_TOP_DRAGS; i++) {
            if (markerShown()) {
                return true;
            }
            boolean moved = drag(false);
            dragsUsed++;
            if (!moved) {
                break;
            }
        }
        return markerShown();
    }

    private IllegalStateException failure(String what, long started) {
        long millis = (System.nanoTime() - started) / 1_000_000;
        String message = what + " (" + dragsUsed + " drags, " + millis + " ms; last visible desc: '"
                + TextNormalizer.clip(lastVisibleDesc(), LOG_TEXT_MAX) + "')";
        ReportLogger.fail(message);
        return new IllegalStateException(message);
    }

    private boolean drag(boolean up) {
        lastDragUp = up;
        DescSnapshot.Page before = currentPage();
        DescSnapshot.Bounds area = before.scrollArea();
        Dimension screen = driver.manage().window().getSize();
        int top = Math.max(0, area.top());
        int height = Math.min(screen.height, area.bottom()) - top;
        int x = Math.max(1, Math.min(screen.width - 1, (area.left() + area.right()) / 2));
        int from = top + (int) (height * (up ? START_RATIO : END_RATIO));
        int to = top + (int) (height * (up ? END_RATIO : START_RATIO));
        perform(x, from, x, to);
        DescSnapshot.Page after = readAfter(before);
        current = after;
        return contentMoved(before, after);
    }

    private void perform(int fromX, int fromY, int toX, int toY) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence drag = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), fromX, fromY))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(finger.createPointerMove(MOVE_DURATION, PointerInput.Origin.viewport(), toX, toY))
                .addAction(new Pause(finger, HOLD_BEFORE_RELEASE))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(drag));
    }

    /**
     * One read after a drag. When nothing differs from the "before" snapshot the page did not move and the read is
     * final; otherwise re-read until two consecutive snapshots match (the scroll has stopped).
     */
    private DescSnapshot.Page readAfter(DescSnapshot.Page before) {
        DescSnapshot.Page first = DescSnapshot.page(driver);
        if (fingerprint(first).equals(fingerprint(before))) {
            return first;
        }
        AtomicReference<DescSnapshot.Page> previous = new AtomicReference<>(first);
        AtomicReference<DescSnapshot.Page> latest = new AtomicReference<>(first);
        try {
            new WebDriverWait(driver, ExecutionProfile.shortWait(), ExecutionProfile.pollingInterval())
                    .until(d -> {
                        DescSnapshot.Page page = DescSnapshot.page(driver);
                        DescSnapshot.Page prior = previous.getAndSet(page);
                        latest.set(page);
                        return fingerprint(prior).equals(fingerprint(page));
                    });
        } catch (TimeoutException neverSettled) {
            // Something outside the carousels keeps animating; the latest snapshot is still a valid reading.
        }
        return latest.get();
    }

    /**
     * True when the drag moved the page: any description present once in both snapshots (outside carousels, which
     * animate on their own) shifted vertically by more than 20 px. With no description in common the page is
     * assumed to have moved.
     */
    private static boolean contentMoved(DescSnapshot.Page before, DescSnapshot.Page after) {
        Map<String, Integer> beforeTops = uniqueTops(before);
        Map<String, Integer> afterTops = uniqueTops(after);
        boolean anyCommon = false;
        for (Map.Entry<String, Integer> entry : beforeTops.entrySet()) {
            Integer afterTop = afterTops.get(entry.getKey());
            if (afterTop == null) {
                continue;
            }
            anyCommon = true;
            if (Math.abs(afterTop - entry.getValue()) > MOVE_THRESHOLD_PX) {
                return true;
            }
        }
        return !anyCommon;
    }

    /** Top Y of each description that occurs exactly once outside carousels. */
    private static Map<String, Integer> uniqueTops(DescSnapshot.Page page) {
        Map<String, Integer> tops = new HashMap<>();
        Set<String> repeated = new HashSet<>();
        for (DescSnapshot.Entry entry : page.entries()) {
            if (entry.inHorizontalScroller()) {
                continue;
            }
            if (tops.putIfAbsent(entry.desc(), entry.bounds().top()) != null) {
                repeated.add(entry.desc());
            }
        }
        tops.keySet().removeAll(repeated);
        return tops;
    }

    private DescSnapshot.Page currentPage() {
        if (current == null) {
            refresh();
        }
        return current;
    }

    /** Descriptions with positions, leaving out carousel content that changes by itself. */
    private static List<String> fingerprint(DescSnapshot.Page page) {
        return page.entries().stream()
                .filter(entry -> !entry.inHorizontalScroller())
                .map(entry -> entry.desc() + "@" + entry.bounds().left() + "," + entry.bounds().top())
                .toList();
    }

    private static List<String> descsOf(DescSnapshot.Page page) {
        return page.entries().stream().map(entry -> TextNormalizer.normalize(entry.desc())).toList();
    }

    private boolean markerShown() {
        return descsOf(currentPage()).stream().anyMatch(desc -> desc.contains(normalizedMarker));
    }

    private boolean shown(Pattern target) {
        return currentPage().entries().stream().anyMatch(entry -> target.matcher(entry.desc()).matches());
    }

    private String lastVisibleDesc() {
        List<String> descs = descsOf(currentPage());
        return descs.isEmpty() ? "<none>" : descs.get(descs.size() - 1);
    }
}
