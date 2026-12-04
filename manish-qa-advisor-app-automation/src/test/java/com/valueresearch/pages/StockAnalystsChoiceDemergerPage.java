package com.valueresearch.pages;

import com.valueresearch.pages.StockAnalystsChoiceMergerPage.Tab;
import com.valueresearch.pages.StockAnalystsChoiceMergerPage.DragResult;
import com.valueresearch.pages.components.DemergerRows;
import com.valueresearch.pages.components.DemergerRows.DemergedRow;
import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.pages.components.MergerRows;
import com.valueresearch.pages.components.StockDrawerDismissal;
import com.valueresearch.utils.AuthHelper;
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
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stock Analyst's Choice: demerged rows (functional checks only). A demerged row is a normal row (own checkbox cell,
 * a View, no chevron, no sub-rows) whose content-desc is {@code "<Stock>\n(De-merged from <Parent>)"}; tapping it
 * opens the stock drawer. Navigation, account handling, list drags and taps are the merger page's (composed, not
 * changed); the row parsing is {@link DemergerRows}; the drawer is closed by {@link StockDrawerDismissal}.
 */
public class StockAnalystsChoiceDemergerPage extends BasePage {

    private static final By STOCK_CHART = AppiumBy.accessibilityId("Stock Chart");
    private static final int MAX_LIST_DRAGS = 60;
    private static final int MAX_BRING_DRAGS = 5;
    private static final int STUCK_CONFIRMATIONS = 2;
    private static final int TITLE_OFFSET_PX = 10;
    private static final Duration DRAWER_WAIT = Duration.ofSeconds(5);
    private static final Duration STABLE_WAIT = Duration.ofSeconds(3);

    private final StockAnalystsChoiceMergerPage merger;
    private Tab currentTab = Tab.BUY;

    public StockAnalystsChoiceDemergerPage(AndroidDriver driver, AuthHelper.LoginMethod loginMethod) {
        super(driver);
        this.merger = new StockAnalystsChoiceMergerPage(driver, loginMethod);
    }

    // ---------------------------------------------------------------- navigation (delegated)

    public boolean isForDriver(AndroidDriver other) {
        return merger.isForDriver(other);
    }

    public boolean reuseVerifiedActiveSession() {
        return merger.reuseVerifiedActiveSession();
    }

    public void verifyActiveSubscriber() {
        merger.verifyActiveSubscriber();
    }

    public void openAnalystsChoice() {
        merger.openAnalystsChoice();
    }

    public void selectTab(Tab tab) {
        currentTab = tab;
        merger.selectTab(tab);
    }

    public void scrollListToTop() {
        merger.scrollListToTop();
    }

    public void ensureDefaultSort() {
        merger.ensureDefaultSort();
    }

    public void restoreTimingSettings() {
        merger.restoreTimingSettings();
    }

    // ---------------------------------------------------------------- finding rows

    /** Every demerged row of the current tab, scanning from the current position down to the end of the list. */
    public List<DemergedRow> scanAllDemergedRows() {
        ReportLogger.step("Scan the full " + currentTab.label() + " list for demerged rows (\"" + DemergerRows.MARK + "\")");
        List<DemergedRow> rows = scan(false);
        ReportLogger.step("Scan of the " + currentTab.label() + " list found " + rows.size() + " demerged row(s)");
        return rows;
    }

    /** DM_01 / DM_04: at least one demerged row on the tab. */
    public List<DemergedRow> requireDemergedRows() {
        List<DemergedRow> rows = scanAllDemergedRows();
        if (rows.isEmpty()) {
            throw fail("Expected at least one demerged row (\"" + DemergerRows.MARK + "\") on the " + currentTab.label()
                    + " tab; none was found after scanning to the end of the list");
        }
        return rows;
    }

    /** The first demerged row from the top of the list, brought into the upper half; empty when there is none. */
    public Optional<DemergedRow> locateFirstDemergedRow() {
        ReportLogger.step("Scroll the " + currentTab.label() + " list to its first demerged row");
        merger.scrollListToTop();
        List<DemergedRow> found = scan(true);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        DemergedRow row = bringIntoUpperHalf(found.get(0));
        ReportLogger.pass("Found demerged row '" + row.name() + "' on the " + currentTab.label() + " tab");
        return Optional.of(row);
    }

    public DemergedRow requireFirstDemergedRow() {
        return locateFirstDemergedRow().orElseThrow(() -> fail("Expected a demerged row (\"" + DemergerRows.MARK
                + "\") on the " + currentTab.label() + " tab; none was found after scanning to the end of the list"));
    }

    // ---------------------------------------------------------------- DM_01

    /** Each row has exactly 2 lines, a non-empty name and line 2 "(De-merged from <Parent>)"; PASS-logs each good row. */
    public void verifyRowFormat(List<DemergedRow> rows) {
        List<String> problems = new ArrayList<>();
        for (DemergedRow row : rows) {
            List<String> faults = new ArrayList<>();
            if (row.lines().size() != 2) {
                faults.add("expected exactly 2 lines, found " + row.lines().size());
            }
            if (row.name().isEmpty()) {
                faults.add("the stock name (line 1) is empty");
            }
            if (row.parent() == null) {
                faults.add("line 2 does not match " + DemergerRows.PARENT_LINE.pattern());
            }
            if (faults.isEmpty()) {
                ReportLogger.pass("Demerged row '" + row.name() + "' (de-merged from '" + row.parent() + "')");
            } else {
                problems.add("row " + row.lines() + ": " + String.join("; ", faults));
            }
        }
        if (!problems.isEmpty()) {
            throw fail("Expected every demerged row to be \"<Stock>\\n(De-merged from <Parent>)\"; " + problems);
        }
    }

    // ---------------------------------------------------------------- DM_02

    /** A normal row: preceded by its own checkbox cell, class View (not ImageView), no sub-rows under it. */
    public void verifyNormalRowStructure(DemergedRow row) {
        DemergedRow now = requireRow(row.key());
        List<String> faults = new ArrayList<>();
        if (!now.precededByCheckbox()) {
            faults.add("the element before it is not a checkbox cell");
        }
        if (!now.isViewNotImageView()) {
            faults.add("its class is " + now.className() + " (expected android.view.View, not a chevron ImageView)");
        }
        if (now.subRowCount() != 0) {
            faults.add("it has " + now.subRowCount() + " sub-row(s) under it");
        }
        if (!faults.isEmpty()) {
            throw fail("Expected demerged row '" + now.name() + "' to be a normal row; " + String.join("; ", faults));
        }
        ReportLogger.pass("Demerged row '" + now.name() + "' is a normal row: checkbox cell before it, class View, no chevron");
    }

    /**
     * Tapping shows no sub-rows. The list behind the modal drawer is not in the page source, so the rows around the
     * demerged row are compared before the tap and after the drawer has closed.
     */
    public void tapAndVerifyNoSubRows(DemergedRow row) {
        DemergedRow before = requireRow(bringIntoUpperHalf(row).key());
        openDrawer(before);
        ReportLogger.pass("Tapping demerged row '" + before.name() + "' showed no sub-rows; the stock drawer opened");
        closeDrawer(before);

        DemergedRow after = requireRow(before.key());
        List<String> faults = new ArrayList<>();
        if (after.subRowCount() != 0) {
            faults.add(after.subRowCount() + " sub-row(s) appeared under it");
        }
        if (!Objects.equals(before.previousStock(), after.previousStock())) {
            faults.add("the stock before it changed from '" + before.previousStock() + "' to '" + after.previousStock() + "'");
        }
        if (!Objects.equals(before.nextStock(), after.nextStock())) {
            faults.add("the stock after it changed from '" + before.nextStock() + "' to '" + after.nextStock() + "'");
        }
        if (Math.abs(before.bounds().height() - after.bounds().height()) > MergerRows.STABLE_ROW_TOLERANCE_PX) {
            faults.add("its height changed from " + before.bounds().height() + " to " + after.bounds().height() + " px");
        }
        if (!faults.isEmpty()) {
            throw fail("Expected the list around demerged row '" + before.name() + "' to be unchanged after tapping it; "
                    + String.join("; ", faults));
        }
        ReportLogger.pass("The list around demerged row '" + before.name() + "' is unchanged after the tap");
    }

    // ---------------------------------------------------------------- DM_03

    /** Tap -> drawer title starts with the stock name and "Stock Chart" is visible -> device-back flow -> row visible. */
    public void verifyDrawerAndClose(DemergedRow row) {
        DemergedRow current = requireRow(bringIntoUpperHalf(row).key());
        openDrawer(current);
        awaitDrawerTitle(current);
        ReportLogger.pass("Drawer opened for '" + current.name() + "': its title starts with '"
                + DemergerRows.expectedDrawerTitle(current) + "' and \"Stock Chart\" is visible");
        closeDrawer(current);
        requireRow(current.key());
        ReportLogger.pass("Drawer of '" + current.name() + "' closed; the demerged row is visible in the list again");
    }

    // ---------------------------------------------------------------- drawer

    /** Taps the row (twice at most) until the drawer shows "Stock Chart"; fails when sub-rows appear instead. */
    private void openDrawer(DemergedRow row) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            DemergedRow stable = awaitStable(row.key());
            ReportLogger.step("Tap demerged row '" + stable.name() + "'");
            Bounds b = stable.bounds();
            merger.tapAt((b.left() + b.right()) / 2, (b.top() + b.bottom()) / 2);
            AtomicReference<DemergedRow> expanded = new AtomicReference<>();
            try {
                new WebDriverWait(driver, DRAWER_WAIT, ExecutionProfile.pollingInterval()).until(d -> {
                    if (chartPresent()) {
                        return true;
                    }
                    findByKey(row.key()).filter(now -> now.subRowCount() > 0).ifPresent(expanded::set);
                    return expanded.get() != null;
                });
            } catch (TimeoutException noReaction) {
                if (attempt == 1) {
                    ReportLogger.step("No drawer within " + DRAWER_WAIT.toSeconds() + " s; tapping once more");
                    continue;
                }
                throw fail("Expected the stock drawer (\"Stock Chart\") after tapping demerged row '" + row.name()
                        + "'; nothing opened within " + DRAWER_WAIT.toSeconds() + " s");
            }
            if (expanded.get() != null) {
                throw fail("Expected no sub-rows after tapping demerged row '" + row.name() + "'; found "
                        + expanded.get().subRowCount());
            }
            return;
        }
    }

    /** Waits for a title desc that matches (see {@link DemergerRows#drawerTitleMatches}) next to "Stock Chart". */
    private void awaitDrawerTitle(DemergedRow row) {
        AtomicReference<String> seen = new AtomicReference<>("no drawer");
        try {
            new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval())
                    .ignoring(StaleElementReferenceException.class).until(d -> {
                        boolean chart = chartPresent();
                        boolean title = drawerTitlePresent(row);
                        seen.set("\"Stock Chart\" " + (chart ? "visible" : "missing") + ", title "
                                + (title ? "matches" : "missing"));
                        return chart && title;
                    });
        } catch (TimeoutException noDrawer) {
            throw fail("Expected a drawer whose title starts with '" + DemergerRows.expectedDrawerTitle(row)
                    + "' and \"Stock Chart\" after tapping '" + row.name() + "'; found " + seen.get());
        }
    }

    /** An element (not the list row itself) whose content-desc passes the single title matcher. */
    private boolean drawerTitlePresent(DemergedRow row) {
        By containing = AppiumBy.androidUIAutomator(TextNormalizer.descriptionMatchesSelector(
                TextNormalizer.containsRegex(DemergerRows.expectedDrawerTitle(row))));
        for (WebElement candidate : driver.findElements(containing)) {
            Rectangle rect = candidate.getRect();
            boolean isListRow = Math.abs(rect.getY() - row.bounds().top()) <= TITLE_OFFSET_PX
                    && Math.abs(rect.getX() - row.bounds().left()) <= TITLE_OFFSET_PX;
            if (!isListRow && DemergerRows.drawerTitleMatches(candidate.getAttribute("content-desc"), row)) {
                return true;
            }
        }
        return false;
    }

    /** The existing device-back flow of {@link StockDrawerDismissal}; closed means the demerged row is listed again. */
    private void closeDrawer(DemergedRow row) {
        ReportLogger.step("Close the stock drawer of '" + row.name() + "'");
        new StockDrawerDismissal(driver, row.name(), () -> findByKey(row.key()).isPresent()).dismiss();
    }

    private boolean chartPresent() {
        return !driver.findElements(STOCK_CHART).isEmpty();
    }

    // ---------------------------------------------------------------- scanning

    /**
     * Reads demerged rows page by page from the current position, dragging the list until its rows stop moving in
     * {@value #STUCK_CONFIRMATIONS} consecutive drags (the end). Rows are de-duplicated across pages; with
     * {@code stopAtFirst} the scan ends at the first page that shows one.
     */
    private List<DemergedRow> scan(boolean stopAtFirst) {
        Map<String, DemergedRow> found = new LinkedHashMap<>();
        String source = driver.getPageSource();
        int stuck = 0;
        for (int drag = 0; ; drag++) {
            for (DemergedRow row : DemergerRows.demergedRows(source, merger.viewport(source))) {
                found.putIfAbsent(row.key(), row);
            }
            if (stopAtFirst && !found.isEmpty()) {
                break;
            }
            if (drag == MAX_LIST_DRAGS) {
                throw fail("Expected to reach the end of the " + currentTab.label() + " list within " + MAX_LIST_DRAGS
                        + " drags; it was still scrolling");
            }
            DragResult result = merger.dragList(true, source);
            if (!result.moved()) {
                if (++stuck >= STUCK_CONFIRMATIONS) {
                    break;
                }
            } else {
                stuck = 0;
            }
            source = result.after();
        }
        return List.copyOf(found.values());
    }

    /** Scrolls down a little so the row sits in the upper half and the rows around it are on screen. */
    private DemergedRow bringIntoUpperHalf(DemergedRow row) {
        DemergedRow current = requireRow(row.key());
        for (int i = 0; i < MAX_BRING_DRAGS; i++) {
            String source = driver.getPageSource();
            Bounds viewport = merger.viewport(source);
            if (current.bounds().top() <= viewport.top() + viewport.height() / 2) {
                break;
            }
            if (!merger.dragList(true, source).moved()) {
                break;
            }
            current = requireRow(current.key());
        }
        return current;
    }

    /** The row animates into place after a scroll: waits until two consecutive reads give the same bounds. */
    private DemergedRow awaitStable(String key) {
        AtomicReference<DemergedRow> previous = new AtomicReference<>();
        try {
            return new WebDriverWait(driver, STABLE_WAIT, ExecutionProfile.pollingInterval()).until(d -> {
                Optional<DemergedRow> now = findByKey(key);
                if (now.isEmpty()) {
                    return null;
                }
                DemergedRow before = previous.getAndSet(now.get());
                return before != null && sameBounds(before.bounds(), now.get().bounds()) ? now.get() : null;
            });
        } catch (TimeoutException stillMoving) {
            ReportLogger.console("WARN", "A demerged row kept moving; tapping its latest position");
            return requireRow(key);
        }
    }

    // ---------------------------------------------------------------- screen reads

    private Optional<DemergedRow> findByKey(String key) {
        String source = driver.getPageSource();
        return DemergerRows.demergedRows(source, merger.viewport(source)).stream()
                .filter(row -> row.key().equals(key)).findFirst();
    }

    private DemergedRow requireRow(String key) {
        return findByKey(key).orElseThrow(() -> fail("Expected the demerged row to be fully visible in the "
                + currentTab.label() + " list (below the column header); it is not"));
    }

    private static boolean sameBounds(Bounds a, Bounds b) {
        int tolerance = MergerRows.STABLE_ROW_TOLERANCE_PX;
        return Math.abs(a.top() - b.top()) <= tolerance && Math.abs(a.bottom() - b.bottom()) <= tolerance
                && Math.abs(a.left() - b.left()) <= tolerance && Math.abs(a.right() - b.right()) <= tolerance;
    }

    private static AssertionError fail(String message) {
        ReportLogger.fail(message);
        return new AssertionError(message);
    }
}
