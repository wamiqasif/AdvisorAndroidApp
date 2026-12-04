package com.valueresearch.pages;

import com.valueresearch.pages.components.DescSnapshot;
import com.valueresearch.pages.components.PageScroller;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AppPackageResolver;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Market Monitor, opened from the Hub "Stocks" section tile "Open Market Monitor screen" (it no longer lives on the
 * Stocks home). The page has a Quick Search card (not part of this module) and the Market Monitor section: market
 * filters (All / Indian / Global), period tabs (Trailing / Annual / Quarterly / Monthly) and a table whose first
 * column header is "Index" and whose period column headers sit in a HorizontalScrollView.
 *
 * Only structure is verified. Index names, headers and numbers are live data and are never asserted: the period
 * column headers depend on the period tab and on the horizontal scroll position, so no header list is required.
 * Evidence: src/test/resources/fixtures/market-monitor.xml/ (01 Hub tile, 02 Market Monitor page).
 */
public class MarketMonitorPage extends BasePage {

    public static final String BUILD_VERSION = "MM_HUB_ENTRY_V1_20261125";

    private static final String MARKET_MONITOR = "Market Monitor";
    private static final String INDEX = "Index";

    private static final String FILTER_ALL = "All";
    private static final String FILTER_INDIAN = "Indian";
    private static final String FILTER_GLOBAL = "Global";

    private static final String PERIOD_TRAILING = "Trailing";
    private static final String PERIOD_ANNUAL = "Annual";
    private static final String PERIOD_QUARTERLY = "Quarterly";
    private static final String PERIOD_MONTHLY = "Monthly";

    private static final List<String> NAV_TABS = List.of("portfolio", "funds", "stocks", "hub");

    private static final By HUB_TILE = AppiumBy.accessibilityId("Open Market Monitor screen");
    private static final By HEADING = AppiumBy.accessibilityId(MARKET_MONITOR);
    private static final By GO_BACK = AppiumBy.accessibilityId("Go back");
    private static final By FUNDS_TAB = AppiumBy.accessibilityId("Funds");
    private static final By SCROLL_VIEW = AppiumBy.className("android.widget.ScrollView");
    private static final By HORIZONTAL_SCROLL_VIEW = AppiumBy.className("android.widget.HorizontalScrollView");

    private static final int MAX_HUB_SWIPES = 6;
    private static final int VERTICAL_DRAGS = 3;
    private static final int RESTORE_DRAGS = 4;
    private static final int HORIZONTAL_DRAGS_PER_DIRECTION = 2;
    private static final int STALE_RETRIES = 3;
    private static final Duration SETTLE_WAIT = Duration.ofSeconds(3);
    private static final Duration DRAG_MOVE = Duration.ofMillis(800);
    private static final Duration DRAG_HOLD = Duration.ofMillis(300);
    private static final double DRAG_FROM = 0.80;
    private static final double DRAG_TO = 0.20;
    private static final Pattern NODE_BOUNDS =
            Pattern.compile("<([\\w.$]+)\\s[^>]*?bounds=\"\\[(-?\\d+),(-?\\d+)]\\[(-?\\d+),(-?\\d+)]\"");

    private enum Group {
        FILTER("market filter", FILTER_ALL, FILTER_INDIAN, FILTER_GLOBAL),
        PERIOD("period tab", PERIOD_TRAILING, PERIOD_ANNUAL, PERIOD_QUARTERLY, PERIOD_MONTHLY);

        private final String displayName;
        private final List<String> labels;

        Group(String displayName, String... labels) {
            this.displayName = displayName;
            this.labels = List.of(labels);
        }
    }

    /** One structural reading of the Market Monitor table from a single page source. */
    private record Table(DescSnapshot.Entry index, List<DescSnapshot.Entry> headers,
                         List<DescSnapshot.Entry> rows, List<DescSnapshot.Entry> all, int navTop) {
        boolean complete() {
            return index != null && !headers.isEmpty() && !rows.isEmpty();
        }
    }

    private final AdvisorAccountSession session;
    private final PageScroller scroller = new PageScroller(driver, MARKET_MONITOR);
    private final Set<Group> selectionNotExposedLogged = EnumSet.noneOf(Group.class);

    /** Without a prepared account session the page can only check its own anchor, not navigate from Hub. */
    public MarketMonitorPage(AndroidDriver driver) {
        this(driver, null);
    }

    public MarketMonitorPage(AndroidDriver driver, AdvisorAccountSession session) {
        super(driver);
        this.session = session;
    }

    // =========================================================
    // ENTRY: Hub -> Stocks section tile -> Market Monitor page
    // =========================================================

    /** Positive anchor: the "Market Monitor" heading and the "Go back" button are both on screen. */
    public boolean isModuleScreenVisible() {
        return isMarketMonitorPageLoaded();
    }

    /**
     * Per-case precondition. Reuses the open page when its anchor is visible; otherwise returns to Hub (a no-op when
     * already there), finds the tile with a bounded scroll and opens it. Fails with a clear message when it cannot.
     */
    public void openMarketMonitorFromHub() {
        ReportLogger.step("Opening Market Monitor from Hub | build=" + BUILD_VERSION);
        if (isMarketMonitorPageLoaded()) {
            ReportLogger.pass("Market Monitor page is already open; reusing it");
            return;
        }
        if (session == null) {
            throw new IllegalStateException(
                    "Opening Market Monitor from Hub needs a prepared account session: use MarketMonitorPage(driver, session)");
        }
        try {
            session.returnToHub();
        } catch (TimeoutException | IllegalStateException e) {
            throw new AssertionError("Could not return to Hub before opening Market Monitor: "
                    + ReportLogger.summary(e), e);
        }
        findHubTileWithBoundedScroll();
        tapHubTile();
        ReportLogger.pass("Market Monitor page is open");
    }

    /**
     * findElements check, then one slow drag inside the Hub ScrollView, at most {@value #MAX_HUB_SWIPES} drags in
     * total. The direction follows the tile when it is in the tree but off screen; a drag that moves nothing means
     * that edge was reached, so the direction flips once and a second dead edge ends the search.
     */
    private void findHubTileWithBoundedScroll() {
        scroller.refresh();
        boolean towardBottom = true;
        boolean flipped = false;
        int swipes = 0;
        while (true) {
            Rectangle viewport = hubViewport();
            Rectangle tile = retryStale(() -> firstVisibleRect(HUB_TILE));
            if (tile != null) {
                if (tile.getY() >= viewport.getY()
                        && tile.getY() + tile.getHeight() <= viewport.getY() + viewport.getHeight()) {
                    ReportLogger.pass("Hub tile 'Open Market Monitor screen' is in view after " + swipes + " swipe(s)");
                    return;
                }
                towardBottom = tile.getY() + tile.getHeight() / 2 > viewport.getY() + viewport.getHeight() / 2;
            }
            if (swipes == MAX_HUB_SWIPES) {
                break;
            }
            boolean moved = towardBottom ? scroller.dragUp() : scroller.dragDown();
            swipes++;
            if (!moved) {
                if (flipped) {
                    break;
                }
                flipped = true;
                towardBottom = !towardBottom;
                ReportLogger.info("Hub content stopped moving after swipe " + swipes + "; trying the other direction");
            }
        }
        throw new AssertionError("Hub tile 'Open Market Monitor screen' was not found after " + swipes
                + " swipe(s) (limit " + MAX_HUB_SWIPES + ") | visible=" + firstDescs(scroller.currentDescs(), 25));
    }

    /** The tile is a Button that reports clickable=false: element.click() first, one W3C tap at its centre second. */
    private void tapHubTile() {
        retryStale(() -> {
            driver.findElement(HUB_TILE).click();
            return null;
        });
        if (waitUntil(ExecutionProfile.shortWait(), this::isMarketMonitorPageLoaded)) {
            ReportLogger.info("Hub tile opened Market Monitor with element.click()");
            return;
        }
        Rectangle tile = retryStale(() -> firstVisibleRect(HUB_TILE));
        if (tile == null) {
            throw new AssertionError("element.click() on the Hub tile left Hub, but the Market Monitor page anchor"
                    + " ('Market Monitor' + 'Go back') did not appear | visible=" + visibleDescs());
        }
        ReportLogger.info("element.click() did not open Market Monitor; tapping the tile centre with a W3C tap");
        scroller.tapAt(tile.getX() + tile.getWidth() / 2, tile.getY() + tile.getHeight() / 2);
        if (waitUntil(ExecutionProfile.defaultWait(), this::isMarketMonitorPageLoaded)) {
            ReportLogger.info("Hub tile opened Market Monitor with a W3C tap at getRect() centre");
            return;
        }
        throw new AssertionError("Market Monitor did not open after element.click() and a W3C tap on the Hub tile"
                + " | visible=" + visibleDescs());
    }

    private Rectangle hubViewport() {
        Rectangle scroll = retryStale(() -> firstVisibleRect(SCROLL_VIEW));
        if (scroll == null) {
            throw new AssertionError("The Hub ScrollView is not visible | visible=" + visibleDescs());
        }
        Rectangle nav = retryStale(() -> firstVisibleRect(FUNDS_TAB));
        int bottom = scroll.getY() + scroll.getHeight();
        if (nav != null && nav.getY() > scroll.getY()) {
            bottom = Math.min(bottom, nav.getY());
        }
        return new Rectangle(scroll.getX(), scroll.getY(), bottom - scroll.getY(), scroll.getWidth());
    }

    private boolean isMarketMonitorPageLoaded() {
        return retryStale(() -> firstVisibleRect(HEADING) != null && firstVisibleRect(GO_BACK) != null);
    }

    // =========================================================
    // MM_001 / MM_002 - OPEN AND OVERVIEW
    // =========================================================

    /** The page anchor is visible and the table has an Index header, at least one period header and one data row. */
    public void verifyMarketMonitorOpened() {
        requirePageOpen();
        Table table = waitForTable("Market Monitor right after opening", ExecutionProfile.defaultWait());
        assertAdvisorForeground("after opening Market Monitor");
        ReportLogger.pass("Market Monitor table is present | " + describe(table));
    }

    public void verifyMarketMonitorOverview() {
        ReportLogger.step("Validating Market Monitor section controls and table structure");
        requirePageOpen();
        Table table = waitForTable("Market Monitor overview", ExecutionProfile.defaultWait());

        List<String> missing = new ArrayList<>();
        for (Group group : Group.values()) {
            for (String label : group.labels) {
                if (controlRectOrNull(label) == null) {
                    missing.add(group.displayName + " '" + label + "'");
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new AssertionError("Market Monitor controls not found below the heading: " + missing
                    + " | visible=" + visibleDescs());
        }
        assertAdvisorForeground("on the Market Monitor overview");
        ReportLogger.pass("Heading, 3 market filters, 4 period tabs and the table are present | " + describe(table));
    }

    // =========================================================
    // MM_003..MM_009 - FILTERS AND PERIOD TABS
    // =========================================================

    public void verifyAllMarketFilter() {
        verifyControl(FILTER_ALL, Group.FILTER);
    }

    public void verifyIndianMarketFilter() {
        verifyControl(FILTER_INDIAN, Group.FILTER);
    }

    public void verifyGlobalMarketFilter() {
        verifyControl(FILTER_GLOBAL, Group.FILTER);
    }

    public void verifyTrailingPeriod() {
        verifyControl(PERIOD_TRAILING, Group.PERIOD);
    }

    public void verifyAnnualPeriod() {
        verifyControl(PERIOD_ANNUAL, Group.PERIOD);
    }

    public void verifyQuarterlyPeriod() {
        verifyControl(PERIOD_QUARTERLY, Group.PERIOD);
    }

    public void verifyMonthlyPeriod() {
        verifyControl(PERIOD_MONTHLY, Group.PERIOD);
    }

    private void verifyControl(String label, Group group) {
        ReportLogger.step("Validating Market Monitor " + group.displayName + ": " + label);
        requirePageOpen();
        Table table = selectControl(label, group);
        ReportLogger.pass(group.displayName + " '" + label + "' validated | " + describe(table));
    }

    /**
     * Tap, explicit wait for the table to be structurally present again, then the selection state: asserted when the
     * group exposes selected/checked (some member reports true before or after the tap), otherwise logged once as not
     * exposed. Returns the table read after the tap.
     */
    private Table selectControl(String label, Group group) {
        ReportLogger.step("Tapping " + group.displayName + ": " + label);
        Table before = waitForTable("Before tapping " + label, ExecutionProfile.shortWait());
        Set<String> activeBefore = activeLabels(group);
        Rectangle rect = controlRectOrNull(label);
        if (rect == null) {
            throw new AssertionError(group.displayName + " '" + label + "' not found below the Market Monitor heading"
                    + " | visible=" + visibleDescs());
        }
        scroller.tapAt(rect.getX() + rect.getWidth() / 2, rect.getY() + rect.getHeight() / 2);

        Table after = waitForTable("After tapping " + group.displayName + " '" + label + "'",
                ExecutionProfile.shortWait());
        verifySelection(group, label, activeBefore);
        assertAdvisorForeground("after tapping " + group.displayName + " '" + label + "'");

        ReportLogger.info(signature(before).equals(signature(after))
                ? "Table structure/headers unchanged after '" + label + "' (valid when it was already active)"
                : "Table re-rendered after '" + label + "' (headers or first rows differ)");
        return after;
    }

    private void verifySelection(Group group, String label, Set<String> activeBefore) {
        Set<String> expected = Set.of(label);
        if (activeBefore.isEmpty() && activeLabels(group).isEmpty()) {
            if (selectionNotExposedLogged.add(group)) {
                ReportLogger.info("Selection state of the " + group.displayName + " group is not exposed (no member"
                        + " reports selected/checked=true); only the table re-render is verified");
            }
            return;
        }
        if (!waitUntil(ExecutionProfile.shortWait(), () -> activeLabels(group).equals(expected))) {
            throw new AssertionError("After tapping " + group.displayName + " '" + label + "' the selected "
                    + group.displayName + " set is " + activeLabels(group) + ", expected [" + label + "]");
        }
        ReportLogger.pass(group.displayName + " '" + label + "' reports selected/checked state");
    }

    /** Members of the group reporting selected=true or checked=true, one UiAutomator query per attribute. */
    private Set<String> activeLabels(Group group) {
        int headingTop = headingTop();
        return retryStale(() -> {
            Set<String> active = new LinkedHashSet<>();
            for (String attribute : new String[]{"selected", "checked"}) {
                By locator = AppiumBy.androidUIAutomator("new UiSelector().descriptionMatches(\""
                        + String.join("|", group.labels) + "\")." + attribute + "(true)");
                for (WebElement element : driver.findElements(locator)) {
                    if (element.getRect().getY() >= headingTop) {
                        active.add(element.getAttribute("content-desc"));
                    }
                }
            }
            return active;
        });
    }

    // =========================================================
    // MM_010 - VERTICAL SCROLL
    // =========================================================

    /**
     * Up to 3 slow drags inside the table area (from the Index header's bottom edge to the bottom navigation, at the
     * Index column's x, so never on the filters or tabs). Asserts the visible row set changed. Reaching the bottom
     * (a drag after which nothing changed) is only logged. Afterwards the page is scrolled back up, best effort.
     */
    public void verifyMarketMonitorVerticalScroll() {
        ReportLogger.step("Validating vertical scrolling of the Market Monitor table");
        requirePageOpen();
        selectControl(FILTER_ALL, Group.FILTER);
        Table start = waitForTable("Vertical scroll start", ExecutionProfile.shortWait());

        DescSnapshot.Bounds column = start.index().bounds();
        int x = centerX(column);
        int top = column.bottom();
        int bottom = start.navTop();
        if (bottom - top < 200) {
            throw new AssertionError("The table area is too small to drag in (y " + top + ".." + bottom + ")");
        }
        Set<String> chrome = chromeAbove(start);
        List<String> rowsBefore = rowLabels(start.all(), column, chrome, bottom);
        if (rowsBefore.isEmpty()) {
            throw new AssertionError("No visible data rows before the vertical scroll | " + describe(start));
        }
        ReportLogger.info("Vertical drags inside the table area: x=" + x + ", y " + yAt(top, bottom, DRAG_FROM)
                + " -> " + yAt(top, bottom, DRAG_TO) + " (table area y " + top + ".." + bottom + ")");

        List<String> current = rowsBefore;
        boolean bottomReached = false;
        int drags = 0;
        for (int i = 1; i <= VERTICAL_DRAGS; i++) {
            drag(x, yAt(top, bottom, DRAG_FROM), x, yAt(top, bottom, DRAG_TO));
            drags++;
            List<String> previous = current;
            AtomicReference<List<String>> latest = new AtomicReference<>(previous);
            boolean moved = waitUntil(SETTLE_WAIT, () -> {
                List<DescSnapshot.Entry> entries = DescSnapshot.screen(driver);
                List<String> rows = rowLabels(entries, column, chrome, navTop(entries));
                latest.set(rows);
                return !rows.isEmpty() && !rows.equals(previous);
            });
            if (!moved) {
                bottomReached = true;
                ReportLogger.info("Content did not change after vertical drag " + i + ": bottom of the table reached");
                break;
            }
            current = latest.get();
        }

        boolean changed = !current.equals(rowsBefore);
        scrollBackToControls(x, top, bottom);
        if (!changed) {
            throw new AssertionError("The visible row set did not change after " + drags + " vertical drag(s)"
                    + " | rowsBefore=" + firstDescs(rowsBefore, 8) + " | rowsAfter=" + firstDescs(current, 8));
        }
        assertAdvisorForeground("after the vertical scroll");
        ReportLogger.pass("Vertical scroll changed the visible rows (first row '" + rowsBefore.get(0) + "' -> '"
                + current.get(0) + "') after " + drags + " drag(s)"
                + (bottomReached ? "; bottom reached" : "; bottom not reached (not required)"));
    }

    /** Best effort, bounded: drags back down until the heading is visible again. Never fails the case. */
    private void scrollBackToControls(int x, int top, int bottom) {
        for (int i = 0; i < RESTORE_DRAGS; i++) {
            if (isMarketMonitorPageLoaded()) {
                ReportLogger.info("Market Monitor heading and filters are visible again after scrolling back up");
                return;
            }
            drag(x, yAt(top, bottom, DRAG_TO), x, yAt(top, bottom, DRAG_FROM));
            if (waitUntil(SETTLE_WAIT, this::isMarketMonitorPageLoaded)) {
                ReportLogger.info("Scrolled back up: Market Monitor heading and filters are visible again");
                return;
            }
        }
        ReportLogger.info("Could not scroll back up within " + RESTORE_DRAGS
                + " drags; the next case's precondition reopens Market Monitor through Hub");
    }

    /** Rows are the first-column entries (they start left of the Index column's right edge) that are not page chrome. */
    private List<String> rowLabels(List<DescSnapshot.Entry> entries, DescSnapshot.Bounds column,
                                   Set<String> chrome, int navTop) {
        return entries.stream()
                .filter(e -> e.bounds().left() < column.right())
                .filter(e -> centerY(e.bounds()) > 0 && centerY(e.bounds()) < navTop)
                .filter(e -> !chrome.contains(rowLabel(e)))
                .sorted(Comparator.comparingInt((DescSnapshot.Entry e) -> e.bounds().top())
                        .thenComparingInt(e -> e.bounds().left()))
                .map(MarketMonitorPage::rowLabel)
                .distinct()
                .toList();
    }

    /** Everything on or above the Index header row (app bar, Quick Search card, heading, filters, tabs) plus the nav. */
    private Set<String> chromeAbove(Table table) {
        Set<String> chrome = new LinkedHashSet<>();
        for (DescSnapshot.Entry entry : table.all()) {
            if (centerY(entry.bounds()) <= table.index().bounds().bottom() || isNavLabel(entry.desc())) {
                chrome.add(rowLabel(entry));
            }
        }
        return chrome;
    }

    // =========================================================
    // MM_011 - HORIZONTAL SCROLL
    // =========================================================

    /**
     * Swipes inside the HorizontalScrollView found by class (the table body wraps it; the period headers are ImageViews
     * outside it): at the vertical middle of its rect, from 80% to 20% of its width (and back for the previous
     * columns). Passes when a period header that was not visible before is visible; if no header changed, when the
     * first visible row's cell values changed.
     */
    public void verifyMarketMonitorHorizontalScroll() {
        ReportLogger.step("Validating horizontal scrolling of the Market Monitor table");
        requirePageOpen();
        Table start = selectControl(PERIOD_TRAILING, Group.PERIOD);
        Set<String> headersBefore = headerDescs(start);
        Set<String> firstRowBefore = firstRowCells(start);
        Rectangle area = tableScrollArea(start);
        int y = area.getY() + area.getHeight() / 2;
        int x80 = area.getX() + (int) (area.getWidth() * DRAG_FROM);
        int x20 = area.getX() + (int) (area.getWidth() * DRAG_TO);
        ReportLogger.info("Horizontal swipe area (HorizontalScrollView, clipped to the table body): x " + area.getX()
                + ".." + (area.getX() + area.getWidth()) + ", y=" + y + ", " + x80 + " -> " + x20);

        // Toward the next columns first; when the table already sits at its right end, toward the previous ones.
        for (boolean toNext : new boolean[]{true, false}) {
            for (int attempt = 1; attempt <= HORIZONTAL_DRAGS_PER_DIRECTION; attempt++) {
                drag(toNext ? x80 : x20, y, toNext ? x20 : x80, y);
                AtomicReference<Table> latest = new AtomicReference<>();
                AtomicReference<Set<String>> revealed = new AtomicReference<>(Set.of());
                boolean headersChanged = waitUntil(SETTLE_WAIT, () -> {
                    Table now = readTable(DescSnapshot.screen(driver));
                    latest.set(now);
                    Set<String> fresh = new LinkedHashSet<>(headerDescs(now));
                    fresh.removeAll(headersBefore);
                    revealed.set(fresh);
                    return now.complete() && !fresh.isEmpty();
                });
                String direction = toNext ? "next" : "previous";
                if (headersChanged) {
                    assertAdvisorForeground("after the horizontal scroll");
                    ReportLogger.pass("Horizontal scroll (" + direction + " columns, swipe " + attempt
                            + ") revealed period headers that were not visible before: " + revealed.get());
                    return;
                }
                Table now = latest.get();
                Set<String> firstRowNow = now == null ? Set.of() : firstRowCells(now);
                if (!firstRowBefore.isEmpty() && !firstRowNow.isEmpty() && !firstRowNow.equals(firstRowBefore)) {
                    assertAdvisorForeground("after the horizontal scroll");
                    ReportLogger.pass("Horizontal scroll (" + direction + " columns, swipe " + attempt
                            + ") left the period headers unchanged but changed the first visible row's cell values");
                    return;
                }
            }
        }
        Table end = readTable(DescSnapshot.screen(driver));
        throw new AssertionError("Horizontal swipes inside the HorizontalScrollView changed neither the period headers"
                + " nor the first visible row's cells | area=" + area.getX() + "," + area.getY() + " "
                + area.getWidth() + "x" + area.getHeight() + " | headersBefore=" + headersBefore
                + " | headersNow=" + headerDescs(end));
    }

    /**
     * The widest HorizontalScrollView (by class) that intersects the table area, clipped vertically to the table body
     * (below the Index header, above the bottom navigation). Fails listing the visible classes when there is none.
     */
    private Rectangle tableScrollArea(Table table) {
        DescSnapshot.Bounds index = table.index().bounds();
        int areaTop = index.top();
        int areaBottom = table.navTop();
        Rectangle scrollView = retryStale(() -> {
            Rectangle widest = null;
            for (WebElement candidate : driver.findElements(HORIZONTAL_SCROLL_VIEW)) {
                Rectangle r = candidate.getRect();
                if (r.getWidth() <= 0 || r.getHeight() <= 0
                        || r.getY() + r.getHeight() <= areaTop || r.getY() >= areaBottom) {
                    continue;
                }
                if (widest == null || r.getWidth() > widest.getWidth()) {
                    widest = r;
                }
            }
            return widest;
        });
        if (scrollView == null) {
            throw new AssertionError("No android.widget.HorizontalScrollView in the table area (y " + areaTop + ".."
                    + areaBottom + ") | classes in the table area=" + classesBetween(areaTop, areaBottom));
        }
        int top = Math.max(scrollView.getY(), index.bottom());
        int bottom = Math.min(scrollView.getY() + scrollView.getHeight(), areaBottom);
        if (bottom - top < 40) {
            throw new AssertionError("The HorizontalScrollView has no usable swipe area (y " + top + ".." + bottom
                    + ") | rect=" + scrollView.getX() + "," + scrollView.getY() + " " + scrollView.getWidth() + "x"
                    + scrollView.getHeight());
        }
        return new Rectangle(scrollView.getX(), top, bottom - top, scrollView.getWidth());
    }

    /** Classes of all on-screen nodes that overlap the given vertical band, from one page source. */
    private List<String> classesBetween(int top, int bottom) {
        Set<String> classes = new LinkedHashSet<>();
        Matcher node = NODE_BOUNDS.matcher(driver.getPageSource());
        while (node.find()) {
            int nodeTop = Integer.parseInt(node.group(3));
            int nodeBottom = Integer.parseInt(node.group(5));
            if (nodeBottom > nodeTop && nodeBottom > top && nodeTop < bottom) {
                classes.add(node.group(1));
            }
        }
        return new ArrayList<>(classes);
    }

    /** Descs of everything on the first visible data row's line (label and cells), normalized. */
    private static Set<String> firstRowCells(Table table) {
        List<DescSnapshot.Entry> rows = table.rows().stream()
                .sorted(Comparator.comparingInt((DescSnapshot.Entry e) -> e.bounds().top())
                        .thenComparingInt(e -> e.bounds().left()))
                .toList();
        if (rows.isEmpty()) {
            return Set.of();
        }
        int rowY = centerY(rows.get(0).bounds());
        Set<String> cells = new LinkedHashSet<>();
        for (DescSnapshot.Entry entry : table.all()) {
            if (entry.bounds().top() <= rowY && entry.bounds().bottom() >= rowY && !isNavLabel(entry.desc())) {
                cells.add(TextNormalizer.normalize(entry.desc()));
            }
        }
        return cells;
    }

    private static int yAt(int top, int bottom, double fraction) {
        return top + (int) ((bottom - top) * fraction);
    }

    /** One slow W3C drag with a pause before release, so Flutter does not fling. */
    private void drag(int fromX, int fromY, int toX, int toY) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence drag = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), fromX, fromY))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(finger.createPointerMove(DRAG_MOVE, PointerInput.Origin.viewport(), toX, toY))
                .addAction(new Pause(finger, DRAG_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(List.of(drag));
    }

    // =========================================================
    // MM_012 - FILTER x PERIOD MATRIX
    // =========================================================

    public void verifyAllMarketAndPeriodCombinations() {
        ReportLogger.step("Validating every Market Monitor filter x period combination");
        requirePageOpen();
        int checked = 0;
        for (String filter : Group.FILTER.labels) {
            for (String period : Group.PERIOD.labels) {
                try {
                    if (period.equals(Group.PERIOD.labels.get(0))) {
                        selectControl(filter, Group.FILTER);
                    }
                    selectControl(period, Group.PERIOD);
                } catch (AssertionError | TimeoutException | StaleElementReferenceException e) {
                    throw new AssertionError("Combination filter='" + filter + "' + period='" + period + "' failed: "
                            + ReportLogger.summary(e), e);
                }
                checked++;
            }
        }
        ReportLogger.pass("All " + checked + " filter x period combinations kept a valid table");
    }

    // =========================================================
    // TABLE READING
    // =========================================================

    private void requirePageOpen() {
        if (!isMarketMonitorPageLoaded()) {
            throw new AssertionError("Market Monitor page anchor ('Market Monitor' + 'Go back') is not visible"
                    + " | visible=" + visibleDescs());
        }
    }

    private Table waitForTable(String context, Duration timeout) {
        AtomicReference<Table> last = new AtomicReference<>();
        boolean ready = waitUntil(timeout, () -> {
            Table table = readTable(DescSnapshot.screen(driver));
            last.set(table);
            return table.complete();
        });
        if (!ready) {
            throw new AssertionError(context + ": the Market Monitor table is not present within " + timeout.toSeconds()
                    + "s | " + describe(last.get()));
        }
        return last.get();
    }

    /**
     * Index header: first "Index" desc below the Market Monitor heading. Period headers: entries on the Index header's
     * row to its right. Data rows: entries below that row, above the bottom navigation, starting in the first column.
     * Rows are not in the fixture (02 has the headers only), so this is the part to confirm on a device.
     */
    private Table readTable(List<DescSnapshot.Entry> entries) {
        DescSnapshot.Entry heading = first(entries, e -> same(e.desc(), MARKET_MONITOR));
        int minTop = heading == null ? Integer.MIN_VALUE : heading.bounds().top();
        DescSnapshot.Entry index = first(entries, e -> same(e.desc(), INDEX) && e.bounds().top() >= minTop);
        int navTop = navTop(entries);
        if (index == null) {
            return new Table(null, List.of(), List.of(), entries, navTop);
        }
        DescSnapshot.Bounds ib = index.bounds();
        int headerY = centerY(ib);
        List<DescSnapshot.Entry> headers = new ArrayList<>();
        List<DescSnapshot.Entry> rows = new ArrayList<>();
        for (DescSnapshot.Entry entry : entries) {
            DescSnapshot.Bounds b = entry.bounds();
            if (entry == index) {
                continue;
            }
            if (b.top() <= headerY && b.bottom() >= headerY && centerX(b) > ib.right()) {
                headers.add(entry);
            } else if (centerY(b) > ib.bottom() && centerY(b) < navTop && b.left() < ib.right()) {
                rows.add(entry);
            }
        }
        return new Table(index, headers, rows, entries, navTop);
    }

    private int navTop(List<DescSnapshot.Entry> entries) {
        int screenHeight = driver.manage().window().getSize().getHeight();
        int top = screenHeight;
        for (DescSnapshot.Entry entry : entries) {
            if (isNavLabel(entry.desc()) && entry.bounds().top() > screenHeight / 2) {
                top = Math.min(top, entry.bounds().top());
            }
        }
        return top;
    }

    private static boolean isNavLabel(String desc) {
        return NAV_TABS.contains(TextNormalizer.normalize(desc));
    }

    private static Set<String> headerDescs(Table table) {
        Set<String> descs = new LinkedHashSet<>();
        for (DescSnapshot.Entry header : table.headers()) {
            descs.add(TextNormalizer.normalize(header.desc()));
        }
        return descs;
    }

    private static String signature(Table table) {
        List<String> firstRows = table.rows().stream().map(MarketMonitorPage::rowLabel).limit(5).toList();
        return headerDescs(table) + "::" + firstRows;
    }

    private static String describe(Table table) {
        if (table == null) {
            return "table not read";
        }
        return "index=" + (table.index() != null) + ", periodHeaders=" + headerDescs(table)
                + ", dataRows=" + table.rows().size();
    }

    /** First line of the desc, normalized: a row cell can carry label and values in one desc. */
    private static String rowLabel(DescSnapshot.Entry entry) {
        return TextNormalizer.normalize(entry.desc().split("\\R|\\\\n", 2)[0]);
    }

    private static boolean same(String actual, String expected) {
        return TextNormalizer.normalize(actual).equals(TextNormalizer.normalize(expected));
    }

    private static DescSnapshot.Entry first(List<DescSnapshot.Entry> entries, Predicate<DescSnapshot.Entry> match) {
        return entries.stream().filter(match).findFirst().orElse(null);
    }

    private static int centerX(DescSnapshot.Bounds b) {
        return (b.left() + b.right()) / 2;
    }

    private static int centerY(DescSnapshot.Bounds b) {
        return (b.top() + b.bottom()) / 2;
    }

    // =========================================================
    // CONTROLS (scoped to the Market Monitor area)
    // =========================================================

    private int headingTop() {
        Rectangle heading = retryStale(() -> firstVisibleRect(HEADING));
        if (heading == null) {
            throw new AssertionError("The 'Market Monitor' heading is not visible, so filters and tabs cannot be scoped"
                    + " to the Market Monitor area | visible=" + visibleDescs());
        }
        return heading.getY();
    }

    /**
     * Rect of the control with this accessibility id that lies at or below the "Market Monitor" heading, so a short
     * generic desc such as "All" cannot resolve to something above it. Logs when scoping actually dropped a match.
     */
    private Rectangle controlRectOrNull(String label) {
        int headingTop = headingTop();
        return retryStale(() -> {
            Rectangle found = null;
            int dropped = 0;
            for (WebElement candidate : driver.findElements(AppiumBy.accessibilityId(label))) {
                Rectangle r = candidate.getRect();
                if (r.getWidth() <= 0 || r.getHeight() <= 0) {
                    continue;
                }
                if (r.getY() >= headingTop && found == null) {
                    found = r;
                } else if (r.getY() < headingTop) {
                    dropped++;
                }
            }
            if (dropped > 0) {
                ReportLogger.info("Scoping to the Market Monitor area dropped " + dropped + " match(es) of '" + label + "'");
            }
            return found;
        });
    }

    // =========================================================
    // SHARED HELPERS
    // =========================================================

    private void assertAdvisorForeground(String when) {
        String expected = AppPackageResolver.resolve(driver);
        String actual = driver.getCurrentPackage();
        if (!expected.equals(actual)) {
            throw new AssertionError("The Advisor app (" + expected + ") is not in the foreground " + when
                    + "; current package is " + actual);
        }
    }

    private boolean waitUntil(Duration timeout, BooleanSupplier condition) {
        try {
            new WebDriverWait(driver, timeout, ExecutionProfile.pollingInterval())
                    .until(d -> condition.getAsBoolean());
            return true;
        } catch (TimeoutException e) {
            return false;
        }
    }

    /** Rect of the first matching element that has a non-empty size, or null when none is on screen. */
    private Rectangle firstVisibleRect(By locator) {
        for (WebElement element : driver.findElements(locator)) {
            Rectangle r = element.getRect();
            if (r.getWidth() > 0 && r.getHeight() > 0) {
                return r;
            }
        }
        return null;
    }

    /** Runs the action, retrying only on stale element references (at most 3 attempts) and rethrowing the last. */
    private <T> T retryStale(Supplier<T> action) {
        StaleElementReferenceException last = null;
        for (int attempt = 1; attempt <= STALE_RETRIES; attempt++) {
            try {
                return action.get();
            } catch (StaleElementReferenceException e) {
                last = e;
            }
        }
        throw last;
    }

    private List<String> visibleDescs() {
        return firstDescs(DescSnapshot.descs(DescSnapshot.screen(driver)), 25);
    }

    private static List<String> firstDescs(List<String> descs, int max) {
        return descs.size() <= max ? descs : descs.subList(0, max);
    }
}
