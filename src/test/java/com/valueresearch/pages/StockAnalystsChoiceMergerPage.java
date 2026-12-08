package com.valueresearch.pages;

import com.valueresearch.pages.StockAnalystsChoiceChangebyProPage.Persona;
import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.pages.components.MergerRows;
import com.valueresearch.pages.components.StockDrawerDismissal;
import com.valueresearch.pages.components.MergerRows.MergedRow;
import com.valueresearch.pages.components.MergerRows.SubRow;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.remote.RemoteWebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import static com.valueresearch.pages.components.MergerRows.chevronArea;
import static com.valueresearch.pages.components.MergerRows.chevronDifference;
import static com.valueresearch.pages.components.MergerRows.crop;
import static com.valueresearch.pages.components.MergerRows.firstRowDates;
import static com.valueresearch.pages.components.MergerRows.followingStock;
import static com.valueresearch.pages.components.MergerRows.isDescending;
import static com.valueresearch.pages.components.MergerRows.mergedRows;
import static com.valueresearch.pages.components.MergerRows.moved;
import static com.valueresearch.pages.components.MergerRows.stockPositions;
import static com.valueresearch.pages.components.MergerRows.viewportOf;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Stock Analyst's Choice: merger rows (functional checks only, no data or company-name verification).
 *
 * <p>A merged row is an {@code android.widget.ImageView} (the chevron makes it one) whose content-desc contains
 * "[Merged]". Sub-rows are the {@code android.view.View} children of the same container; they may also contain
 * "[Merged]" but are never merged rows. Account switching and Hub navigation are delegated to
 * {@link StockAnalystsChoiceChangebyProPage}, which stays untouched.
 */
public class StockAnalystsChoiceMergerPage extends BasePage {

    /** Recommendation tabs with their accessibility ids. */
    public enum Tab {
        BUY("Buy", "Buy, tab 1 of 3", "Reco.{0,2}Date"),
        HOLD("Hold", "Hold, tab 2 of 3", "Reco.{0,2}Date"),
        SELL("Sell", "Sell, tab 3 of 3", "Exit.{0,2}Date");

        private final String label;
        private final By locator;
        private final Pattern dateHeader;

        Tab(String label, String accessibilityId, String dateHeaderRegex) {
            this.label = label;
            this.locator = AppiumBy.accessibilityId(accessibilityId);
            this.dateHeader = Pattern.compile(dateHeaderRegex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        }

        public String label() {
            return label;
        }

        /** Matches the column header of this tab's date column (Reco Date; Exit Date on Sell). */
        Pattern dateHeaderPattern() {
            return dateHeader;
        }
    }

    /** Mean per-channel difference (0..1) the chevron crop must exceed after expanding. Calibrate on the device. */
    static final double CHEVRON_FLIPPED_MIN = 0.004;
    /** Mean per-channel difference (0..1) the chevron crop may show against the original after collapsing. */
    static final double CHEVRON_RESTORED_MAX = 0.002;
    private static final double CHEVRON_SETTLED_MAX = 0.0005;

    private static final int MAX_LIST_DRAGS = 40;
    private static final int MAX_TOP_DRAGS = 30;
    private static final int MAX_BRING_DRAGS = 5;
    private static final int MAX_TAP_SCROLLS = 3;
    private static final int MAX_CLICK_ATTEMPTS = 3;
    private static final int STUCK_CONFIRMATIONS = 2;
    // List drags use fixed ratios: x at 20% of the width (the Reco Date column, never the checkbox column) and
    // 85% -> 55% of the screen height, which never touches the sticky header row. Slow move, pause before release.
    private static final double DRAG_X_RATIO = 0.20;
    private static final double DRAG_START_RATIO = 0.85;
    private static final double DRAG_END_RATIO = 0.55;
    private static final int SORT_CHECK_ROWS = 3;
    private static final Duration LIST_DRAG_MOVE = Duration.ofMillis(800);
    private static final Duration LIST_DRAG_HOLD = Duration.ofMillis(300);
    private static final Duration TAP_HOLD = Duration.ofMillis(80);
    private static final Duration SUB_ROWS_WAIT = Duration.ofSeconds(5);
    private static final Duration STABLE_WAIT = Duration.ofSeconds(3);
    private static final int TITLE_OFFSET_PX = 10;


    private static final By TITLE = AppiumBy.accessibilityId("Analyst's Choice");
    private static final By STOCK_CHART = AppiumBy.accessibilityId("Stock Chart");


    private final StockAnalystsChoiceChangebyProPage hub;
    private Tab currentTab = Tab.BUY;
    private boolean listTouched;

    public StockAnalystsChoiceMergerPage(AndroidDriver driver, AuthHelper.LoginMethod loginMethod) {
        super(driver);
        this.hub = new StockAnalystsChoiceChangebyProPage(driver, loginMethod);
    }

    /** True when this page object was built for the given driver (a new session needs a new page object). */
    public boolean isForDriver(AndroidDriver other) {
        return driver == other;
    }

    // ---------------------------------------------------------------- account and navigation

    /** Cheap check after the active account was verified once in this session; false when a fresh login is needed. */
    public boolean reuseVerifiedActiveSession() {
        return hub.reuseVerifiedAccountSession(Persona.ACTIVE_SUBSCRIBER);
    }

    /** Verifies the configured active subscriber, switching accounts only when it differs. */
    public void verifyActiveSubscriber() {
        hub.ensureRequiredAccount(Persona.ACTIVE_SUBSCRIBER);
    }

    /**
     * Makes sure the Analyst's Choice screen is open with no drawer, and that no merged row was left expanded by an
     * earlier test (the app keeps expansion state, so a touched list is reloaded through Hub).
     */
    public void openAnalystsChoice() {
        if (present(STOCK_CHART)) {
            backOutOfStockDetails();
        }
        if (!listTouched && isAnalystsChoiceReady()) {
            return;
        }
        ReportLogger.step("Open Stock Analyst's Choice from the Hub");
        hub.returnToHub();
        hub.openFromHub();
        el(Tab.BUY.locator);
        listTouched = false;
    }

    /** Recovery after a failed test: Android Back (at most 3 times) until the stock details are closed. */
    private void backOutOfStockDetails() {
        ReportLogger.step("Stock details are still open from an earlier test; backing out of them");
        for (int press = 1; press <= 3 && present(STOCK_CHART); press++) {
            back();
            try {
                new WebDriverWait(driver, ExecutionProfile.shortWait(), ExecutionProfile.pollingInterval())
                        .until(d -> !present(STOCK_CHART));
            } catch (TimeoutException stillOpen) {
                ReportLogger.console("WARN", "Stock details still open after Back press " + press);
            }
        }
    }

    /** Restores the driver timing settings the Changeby page changes while it logs in and navigates. */
    public void restoreTimingSettings() {
        hub.restoreTimingSettings();
    }

    // ---------------------------------------------------------------- tab and list

    public void selectTab(Tab tab) {
        ReportLogger.step("Select the " + tab.label + " tab");
        currentTab = tab;
        clickGesture(tab.locator);
        awaitRows();
        boolean anySelected = false;
        for (Tab each : Tab.values()) {
            anySelected |= isSelected(each);
        }
        if (!anySelected) {
            ReportLogger.console("WARN", "The tabs do not expose a selected state; tab selection was not verified");
        } else if (!isSelected(tab)) {
            throw fail("Expected the " + tab.label + " tab to be selected after tapping it; it is not");
        }
    }

    public void scrollListToTop() {
        ReportLogger.step("Scroll the " + currentTab.label + " list to the top");
        String source = driver.getPageSource();
        int stuck = 0;
        for (int drag = 0; drag < MAX_TOP_DRAGS; drag++) {
            DragResult result = dragList(false, source);
            if (!result.moved()) {
                if (++stuck >= STUCK_CONFIRMATIONS) {
                    return;
                }
            } else {
                stuck = 0;
            }
            source = result.after();
        }
        throw fail("Expected the " + currentTab.label + " list to reach its top within " + MAX_TOP_DRAGS
                + " drags; it was still moving");
    }

    /**
     * Scrolls down from the current position until a merged row is fully visible (bounded), then brings it into
     * the upper half so the rows around and under it are on screen. Empty when the end of the list was reached.
     */
    public Optional<MergedRow> locateMergedRow() {
        ReportLogger.step("Scroll down the " + currentTab.label + " list to a merged row (chevron + [Merged])");
        Optional<MergedRow> found = scanForMergedRow();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        MergedRow row = bringIntoUpperHalf(found.get());
        ReportLogger.pass("Found merged row '" + row.name() + "' on the " + currentTab.label + " tab");
        return Optional.of(row);
    }

    public MergedRow requireMergedRow() {
        return locateMergedRow().orElseThrow(() -> fail("Expected a merged row (chevron + [Merged]) on the "
                + currentTab.label + " tab; none was found after scanning to the end of the list"));
    }

    // ---------------------------------------------------------------- checks

    /** MD_01: the merged row has no sub-rows under it. */
    public void verifyCollapsed(MergedRow row) {
        MergedRow now = requireRow(row.name());
        if (!now.isCollapsed()) {
            throw fail("Expected merged row '" + now.name() + "' to be collapsed; found " + now.subRows().size()
                    + " sub-rows: " + now.subRowNames());
        }
        ReportLogger.pass("Merged row '" + now.name() + "' is collapsed (no sub-rows under it)");
    }

    /** MD_02: tapping expands the row (2+ sub-rows within 5 s) and does not open a stock drawer. */
    public MergedRow expandAndVerify(MergedRow row) {
        MergedRow collapsed = requireRow(bringIntoUpperHalf(row).name());
        if (!collapsed.isCollapsed()) {
            throw fail("Expected merged row '" + collapsed.name() + "' to be collapsed before tapping; found "
                    + collapsed.subRows().size() + " sub-rows");
        }
        ReportLogger.step("Tap merged row '" + collapsed.name() + "' to expand it");
        listTouched = true;
        MergedRow expanded = toggle(collapsed, true);
        if (present(STOCK_CHART)) {
            throw fail("Expected no stock drawer after expanding '" + expanded.name()
                    + "' (no \"Stock Chart\"); \"Stock Chart\" is visible");
        }
        ReportLogger.pass("Merged row '" + expanded.name() + "' expanded to " + expanded.subRows().size()
                + " sub-rows " + expanded.subRowNames() + "; no stock drawer opened");
        return expanded;
    }

    /** Crop of the chevron area (right 15% of the row, full row height) from a fresh screenshot. */
    public BufferedImage captureChevron(MergedRow row) {
        AtomicReference<BufferedImage> last = new AtomicReference<>();
        try {
            new WebDriverWait(driver, STABLE_WAIT, ExecutionProfile.pollingInterval()).until(d -> {
                BufferedImage now = chevronNow(requireRow(row.name()));
                BufferedImage before = last.getAndSet(now);
                return before != null && chevronDifference(before, now) <= CHEVRON_SETTLED_MAX;
            });
        } catch (TimeoutException stillChanging) {
            ReportLogger.console("WARN", "The chevron of '" + row.name() + "' was still changing; using the last crop");
        }
        return last.get();
    }

    /** MD_02 / MD_04: the chevron crop of the expanded row differs from the collapsed crop. */
    public void verifyChevronFlipped(BufferedImage collapsedChevron, MergedRow row) {
        double difference = chevronDifference(collapsedChevron, captureChevron(row));
        if (difference <= CHEVRON_FLIPPED_MIN) {
            throw fail("Expected the chevron of '" + row.name() + "' to change on expand (difference above "
                    + format(CHEVRON_FLIPPED_MIN) + "); measured difference " + format(difference));
        }
        ReportLogger.pass("Chevron flipped on expand (difference " + format(difference) + ")");
    }

    /** MD_03: each sub-row opens a drawer titled with its name and "Stock Chart"; dismissing keeps the row expanded. */
    public void verifySubRowDrawers(MergedRow row) {
        MergedRow current = requireRow(row.name());
        List<String> names = current.subRowNames();
        if (names.size() < 2) {
            throw fail("Expected merged row '" + current.name() + "' to be expanded with 2+ sub-rows; found "
                    + names.size());
        }
        ReportLogger.step("Open the stock drawer of each sub-row of '" + current.name() + "': " + names);
        for (String subName : names) {
            checkSubRowDrawer(current.name(), subName);
        }
    }

    /** MD_04: the first stock row under the merged group (collapsed state); empty when the row is last in the list. */
    public Optional<String> firstStockAfter(MergedRow row) {
        MergedRow now = requireRow(row.name());
        if (!now.isCollapsed()) {
            throw fail("Expected merged row '" + now.name() + "' to be collapsed while recording the stock after it");
        }
        Optional<String> next = followingStock(driver.getPageSource(), now);
        ReportLogger.step(next.map(name -> "Recorded the first stock after '" + now.name() + "': '" + name + "'")
                .orElse("No stock row follows '" + now.name() + "' on screen"));
        return next;
    }

    /** MD_04: collapsing removes the sub-rows, restores the chevron, and the same stock follows the merged row. */
    public void collapseAndVerify(MergedRow expanded, BufferedImage collapsedChevron, Optional<String> nextBefore) {
        MergedRow now = requireRow(expanded.name());
        ReportLogger.step("Tap merged row '" + now.name() + "' again to collapse it");
        MergedRow collapsed = toggle(now, false);
        listTouched = false;
        ReportLogger.pass("Merged row '" + collapsed.name() + "' collapsed; its sub-rows "
                + now.subRowNames() + " are gone");

        double difference = chevronDifference(collapsedChevron, captureChevron(collapsed));
        if (difference > CHEVRON_RESTORED_MAX) {
            throw fail("Expected the chevron of '" + collapsed.name() + "' to return to its collapsed look "
                    + "(difference at most " + format(CHEVRON_RESTORED_MAX) + "); measured difference "
                    + format(difference));
        }
        ReportLogger.pass("Chevron restored on collapse (difference " + format(difference) + ")");

        if (nextBefore.isEmpty()) {
            ReportLogger.info("No stock followed '" + collapsed.name() + "' before expanding; order check skipped");
            return;
        }
        Optional<String> nextAfter = followingStock(driver.getPageSource(), collapsed);
        String expected = nextBefore.get();
        if (nextAfter.isEmpty() || !same(expected, nextAfter.get())) {
            throw fail("Expected '" + expected + "' to follow merged row '" + collapsed.name()
                    + "' after collapsing; found " + nextAfter.map(name -> "'" + name + "'").orElse("no stock row"));
        }
        ReportLogger.pass("'" + expected + "' follows merged row '" + collapsed.name() + "' again after collapsing");
    }

    // ---------------------------------------------------------------- scanning

    private Optional<MergedRow> scanForMergedRow() {
        String source = driver.getPageSource();
        int stuck = 0;
        for (int drag = 0; ; drag++) {
            Bounds viewport = viewport(source);
            List<MergedRow> rows = mergedRows(source, viewport);
            if (!rows.isEmpty()) {
                return Optional.of(rows.get(0));
            }
            if (drag == MAX_LIST_DRAGS) {
                throw fail("Expected to reach the end of the " + currentTab.label + " list within " + MAX_LIST_DRAGS
                        + " drags without finding a merged row; it was still scrolling");
            }
            DragResult result = dragList(true, source);
            if (!result.moved()) {
                if (++stuck >= STUCK_CONFIRMATIONS) {
                    return Optional.empty(); // the stock rows did not move in consecutive drags: end of the list
                }
            } else {
                stuck = 0;
            }
            source = result.after();
        }
    }

    private MergedRow bringIntoUpperHalf(MergedRow row) {
        MergedRow current = requireRow(row.name());
        for (int i = 0; i < MAX_BRING_DRAGS; i++) {
            String source = driver.getPageSource();
            Bounds viewport = viewport(source);
            if (current.bounds().top() <= viewport.top() + viewport.height() / 2) {
                break;
            }
            if (!dragList(true, source).moved()) {
                break;
            }
            current = requireRow(current.name());
        }
        return current;
    }

    /**
     * One slow drag of the list at 20% of the screen width, from 85% to 55% of the screen height (never over the
     * header row). "Moved" means a stock name seen before and after shifted vertically, or the visible names
     * changed completely; the page after the drag is read once it has stopped moving.
     */
    DragResult dragList(boolean up, String before) {
        Bounds viewport = viewport(before);
        Dimension screen = driver.manage().window().getSize();
        int x = Math.max(1, Math.min(screen.getWidth() - 2, (int) (screen.getWidth() * DRAG_X_RATIO)));
        int from = (int) (screen.getHeight() * (up ? DRAG_START_RATIO : DRAG_END_RATIO));
        int to = (int) (screen.getHeight() * (up ? DRAG_END_RATIO : DRAG_START_RATIO));
        gesture(x, from, to, Duration.ZERO, LIST_DRAG_MOVE, LIST_DRAG_HOLD);
        String after = settledSource();
        return new DragResult(moved(stockPositions(before, viewport), stockPositions(after, viewport(after))), after);
    }

    record DragResult(boolean moved, String after) {
    }

    /** Re-reads until two consecutive reads show the same stock positions (the scroll has stopped). */
    private String settledSource() {
        AtomicReference<String> latest = new AtomicReference<>();
        AtomicReference<Map<String, Integer>> previous = new AtomicReference<>();
        try {
            new WebDriverWait(driver, ExecutionProfile.shortWait(), ExecutionProfile.pollingInterval()).until(d -> {
                String source = driver.getPageSource();
                latest.set(source);
                Map<String, Integer> positions = stockPositions(source, viewport(source));
                return positions.equals(previous.getAndSet(positions));
            });
        } catch (TimeoutException stillMoving) {
            ReportLogger.console("WARN", "The list kept moving after the drag; using the latest read");
        }
        return latest.get();
    }

    void tapAt(int x, int y) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "merger-tap");
        Sequence tap = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, TAP_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(tap));
    }

    // ---------------------------------------------------------------- expand / collapse

    /** Taps the row once (twice at most) until it reaches the wanted state within 5 s. */
    private MergedRow toggle(MergedRow row, boolean expand) {
        AtomicReference<MergedRow> lastSeen = new AtomicReference<>(row);
        MergedRow target = row;
        for (int attempt = 1; attempt <= 2; attempt++) {
            MergedRow stable = awaitStableBounds(target);
            Bounds b = stable.bounds();
            tapAt((b.left() + b.right()) / 2, (b.top() + b.bottom()) / 2);
            Optional<MergedRow> reached = awaitState(stable.name(), expand, lastSeen);
            if (reached.isPresent()) {
                return reached.get();
            }
            target = stable;
            if (attempt == 1) {
                ReportLogger.step("Merged row '" + stable.name() + "' did not " + (expand ? "expand" : "collapse")
                        + " within " + SUB_ROWS_WAIT.toSeconds() + " s; tapping once more");
            }
        }
        MergedRow seen = lastSeen.get();
        savePageSource(expand ? "expand-failed" : "collapse-failed");
        throw fail("Expected merged row '" + row.name() + "' to " + (expand ? "show 2+ sub-rows" : "lose its sub-rows")
                + " within " + SUB_ROWS_WAIT.toSeconds() + " s; found " + seen.subRows().size() + " sub-rows "
                + seen.subRowNames());
    }

    private Optional<MergedRow> awaitState(String name, boolean expanded, AtomicReference<MergedRow> lastSeen) {
        try {
            MergedRow reached = new WebDriverWait(driver, SUB_ROWS_WAIT, ExecutionProfile.pollingInterval())
                    .until(d -> {
                        Optional<MergedRow> now = findByName(name);
                        now.ifPresent(lastSeen::set);
                        boolean done = now.isPresent()
                                && (expanded ? now.get().subRows().size() >= 2 : now.get().isCollapsed());
                        return done ? now.get() : null;
                    });
            return Optional.of(reached);
        } catch (TimeoutException notReached) {
            return Optional.empty();
        }
    }

    /** Saves the live page source under test-output/page-sources for diagnosing a failed expand or collapse. */
    private void savePageSource(String label) {
        try {
            Path directory = Path.of("test-output", "page-sources");
            Files.createDirectories(directory);
            Path file = directory.resolve("analyst-choice-merger-" + currentTab.label.toLowerCase(Locale.ROOT)
                    + "-" + label + ".xml");
            Files.writeString(file, driver.getPageSource());
            ReportLogger.info("Page source saved to " + file);
        } catch (IOException unwritable) {
            ReportLogger.console("WARN", "Could not save the page source: " + unwritable.getMessage());
        }
    }

    /** Expandable items animate: waits until two consecutive reads give the same row bounds. */
    private MergedRow awaitStableBounds(MergedRow row) {
        AtomicReference<MergedRow> previous = new AtomicReference<>();
        AtomicReference<MergedRow> latest = new AtomicReference<>(row);
        try {
            return new WebDriverWait(driver, STABLE_WAIT, ExecutionProfile.pollingInterval()).until(d -> {
                Optional<MergedRow> now = findByName(row.name());
                if (now.isEmpty()) {
                    return null;
                }
                latest.set(now.get());
                MergedRow before = previous.getAndSet(now.get());
                return before != null && sameBounds(before.bounds(), now.get().bounds()) ? now.get() : null;
            });
        } catch (TimeoutException animating) {
            ReportLogger.console("WARN", "Merged row '" + row.name() + "' kept moving; tapping its latest position");
            return requireRow(latest.get().name());
        }
    }

    // ---------------------------------------------------------------- drawers

    private void checkSubRowDrawer(String mergedName, String subName) {
        SubRow sub = tappableSubRow(mergedName, subName);
        Bounds b = sub.bounds();
        ReportLogger.step("Tap sub-row '" + subName + "' of '" + mergedName + "'");
        tapAt((b.left() + b.right()) / 2, (b.top() + b.bottom()) / 2);
        awaitDrawer(subName, sub);
        ReportLogger.pass("Drawer opened for sub-row '" + subName + "': its title matches and \"Stock Chart\" is visible");

        ReportLogger.step("Dismiss the drawer of '" + subName + "'");
        new StockDrawerDismissal(driver, subName,
                () -> findByName(mergedName).map(row -> row.subRows().size() >= 2).orElse(false)).dismiss();
        MergedRow after = requireRow(mergedName);
        if (after.isCollapsed()) {
            throw fail("Expected merged row '" + mergedName + "' to stay expanded after dismissing the drawer of '"
                    + subName + "'; it is collapsed");
        }
        ReportLogger.pass("Drawer of '" + subName + "' dismissed; '" + mergedName + "' is still expanded with "
                + after.subRows().size() + " sub-rows");
    }

    /** The sub-row fully inside the list; drags the list up a little when it sits below the visible area. */
    private SubRow tappableSubRow(String mergedName, String subName) {
        for (int scrolls = 0; ; scrolls++) {
            MergedRow group = requireRow(mergedName);
            SubRow sub = group.subRows().stream().filter(candidate -> same(candidate.name(), subName)).findFirst()
                    .orElseThrow(() -> fail("Expected sub-row '" + subName + "' under '" + mergedName
                            + "'; found " + group.subRowNames()));
            String source = driver.getPageSource();
            Bounds viewport = viewport(source);
            if (sub.bounds().top() >= viewport.top() && sub.bounds().bottom() <= viewport.bottom()) {
                return sub;
            }
            if (scrolls == MAX_TAP_SCROLLS) {
                throw fail("Expected sub-row '" + subName + "' to be fully visible after " + MAX_TAP_SCROLLS
                        + " drags; it is outside the list area");
            }
            dragList(true, source);
        }
    }

    /** Waits for "Stock Chart" and a title whose desc equals the sub-row name at a position other than the row's. */
    private Rectangle awaitDrawer(String subName, SubRow row) {
        AtomicReference<String> seen = new AtomicReference<>("no drawer");
        try {
            return new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval())
                    .until(d -> {
                        boolean chart = present(STOCK_CHART);
                        Optional<Rectangle> title = drawerTitle(subName, row);
                        seen.set("\"Stock Chart\" " + (chart ? "visible" : "missing") + ", title "
                                + (title.isPresent() ? "matches" : "missing"));
                        return chart && title.isPresent() ? title.get() : null;
                    });
        } catch (TimeoutException noDrawer) {
            throw fail("Expected a drawer titled '" + subName + "' with \"Stock Chart\" after tapping the sub-row; found "
                    + seen.get());
        }
    }

    /** The element whose content-desc equals the sub-row name exactly and that is not the tapped list row itself. */
    private Optional<Rectangle> drawerTitle(String subName, SubRow row) {
        By byName = AppiumBy.androidUIAutomator(
                TextNormalizer.descriptionMatchesSelector(TextNormalizer.exactRegex(subName)));
        for (WebElement candidate : driver.findElements(byName)) {
            String desc = candidate.getAttribute("content-desc");
            Rectangle rect = candidate.getRect();
            boolean isListRow = Math.abs(rect.getY() - row.bounds().top()) <= TITLE_OFFSET_PX
                    && Math.abs(rect.getX() - row.bounds().left()) <= TITLE_OFFSET_PX;
            if (desc != null && same(desc, subName) && !isListRow) {
                return Optional.of(rect);
            }
        }
        return Optional.empty();
    }

    /** One touch drag: press, optional pause, slow move, pause before release (so Flutter never flings). */
    private void gesture(int x, int fromY, int toY, Duration press, Duration move, Duration hold) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "merger-drag");
        Sequence drag = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, fromY))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, press))
                .addAction(finger.createPointerMove(move, PointerInput.Origin.viewport(), x, toY))
                .addAction(new Pause(finger, hold))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        try {
            driver.perform(List.of(drag));
        } catch (WebDriverException failure) {
            try {
                driver.resetInputState();
            } catch (WebDriverException releaseFailure) {
                failure.addSuppressed(releaseFailure);
            }
            throw failure;
        }
    }

    // ---------------------------------------------------------------- screen reads

    private Optional<MergedRow> findByName(String name) {
        String source = driver.getPageSource();
        Bounds viewport = viewport(source);
        return mergedRows(source, viewport).stream().filter(row -> same(row.name(), name)).findFirst();
    }

    private MergedRow requireRow(String name) {
        return findByName(name).orElseThrow(() -> fail("Expected merged row '" + name
                + "' to be fully visible in the " + currentTab.label + " list (below the column header); it is not"));
    }

    /** The row region of the current screen; never fails when the "Stocks" header is not on screen. */
    Bounds viewport(String source) {
        Dimension screen = driver.manage().window().getSize();
        return viewportOf(source, screen.getWidth(), screen.getHeight());
    }

    /** Waits for stock rows to be listed after a tab change; a slow tab only logs a warning. */
    private void awaitRows() {
        try {
            new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval()).until(d -> {
                String source = driver.getPageSource();
                return !stockPositions(source, viewport(source)).isEmpty();
            });
        } catch (TimeoutException noRows) {
            ReportLogger.console("WARN", "No stock rows were listed after selecting the " + currentTab.label + " tab");
        }
    }

    // ---------------------------------------------------------------- default sort safety check

    /**
     * Safety check: the default sort must be unchanged (tapping a column header re-sorts the list). The date column
     * of the first three rows (Reco Date, Exit Date on Sell) must be in descending order; otherwise logs a WARN and
     * reopens the page from the Hub. Rows that cannot be read are not treated as a failure.
     */
    public void ensureDefaultSort() {
        if (defaultSortHolds()) {
            return;
        }
        ReportLogger.info("[WARN] The " + currentTab.label + " list is not in its default date-descending order; "
                + "reopening Analyst's Choice from the Hub");
        ReportLogger.console("WARN", "Default sort check failed on the " + currentTab.label + " tab; reopening from Hub");
        hub.returnToHub();
        hub.openFromHub();
        listTouched = false;
        selectTab(currentTab);
        scrollListToTop();
        if (!defaultSortHolds()) {
            ReportLogger.info("[WARN] The " + currentTab.label + " list is still not date-descending after reopening");
            ReportLogger.console("WARN", "Default sort still unverified after reopening");
        }
    }

    private boolean defaultSortHolds() {
        String source = driver.getPageSource();
        List<LocalDate> dates = firstRowDates(source, viewport(source), currentTab.dateHeaderPattern(), SORT_CHECK_ROWS);
        if (dates.size() < 2) {
            ReportLogger.console("WARN", "Fewer than two row dates could be read; default sort not verified");
            return true;
        }
        boolean descending = isDescending(dates);
        if (descending) {
            ReportLogger.step("Default sort verified: first " + dates.size() + " " + currentTab.label
                    + " rows are date-descending " + dates);
        }
        return descending;
    }

    private boolean isAnalystsChoiceReady() {
        return present(TITLE) && present(Tab.BUY.locator) && !present(STOCK_CHART);
    }

    private boolean isSelected(Tab tab) {
        return "true".equals(el(tab.locator).getAttribute("selected"));
    }

    private boolean present(By locator) {
        return !driver.findElements(locator).isEmpty();
    }

    private void clickGesture(By locator) {
        StaleElementReferenceException last = null;
        for (int attempt = 1; attempt <= MAX_CLICK_ATTEMPTS; attempt++) {
            try {
                driver.executeScript("mobile: clickGesture",
                        Map.of("elementId", ((RemoteWebElement) el(locator)).getId()));
                return;
            } catch (StaleElementReferenceException stale) {
                last = stale;
            }
        }
        throw last;
    }

    private BufferedImage chevronNow(MergedRow row) {
        byte[] png = driver.getScreenshotAs(OutputType.BYTES);
        try {
            BufferedImage shot = ImageIO.read(new ByteArrayInputStream(png));
            if (shot == null) {
                throw new IllegalStateException("The screenshot could not be decoded as an image");
            }
            Dimension window = driver.manage().window().getSize();
            return crop(shot, chevronArea(row.bounds()), shot.getWidth() / (double) window.getWidth(),
                    shot.getHeight() / (double) window.getHeight());
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read the screenshot for the chevron check", unreadable);
        }
    }

    private static boolean sameBounds(Bounds a, Bounds b) {
        return Math.abs(a.top() - b.top()) <= MergerRows.STABLE_ROW_TOLERANCE_PX
                && Math.abs(a.bottom() - b.bottom()) <= MergerRows.STABLE_ROW_TOLERANCE_PX
                && Math.abs(a.left() - b.left()) <= MergerRows.STABLE_ROW_TOLERANCE_PX
                && Math.abs(a.right() - b.right()) <= MergerRows.STABLE_ROW_TOLERANCE_PX;
    }

    private static boolean same(String first, String second) {
        return TextNormalizer.normalize(first).equals(TextNormalizer.normalize(second));
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static AssertionError fail(String message) {
        ReportLogger.fail(message);
        return new AssertionError(message);
    }
}
