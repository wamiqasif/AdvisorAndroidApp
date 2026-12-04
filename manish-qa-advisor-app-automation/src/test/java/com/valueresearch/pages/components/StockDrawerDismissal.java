package com.valueresearch.pages.components;

import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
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
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Closes the half-open stock drawer. The drawer is modal: the list behind it is dimmed and missing from the page
 * source, so "closed" always means "Stock Chart" is gone and the caller's list check passes again (the merged row is
 * visible with its sub-rows). Three ways, tried in this order, each followed by the same wait:
 *
 * <ol>
 *   <li>Device Back, once. Never pressed unless "Stock Chart" is visible, because Back on the list would leave the
 *       Analyst's Choice page.
 *   <li>Tap the dimmed area at 50% width, 20% height, only when the drawer ScrollView starts below 30% of the height.
 *   <li>A controlled drag down from 15 px below the drawer's top edge to 92% of the screen height.
 * </ol>
 */
public final class StockDrawerDismissal {

    private static final By SCROLL = AppiumBy.className("android.widget.ScrollView");
    private static final By STOCK_CHART = AppiumBy.accessibilityId("Stock Chart");

    private static final Duration CLOSE_WAIT = Duration.ofSeconds(6);
    private static final Duration PRESS_PAUSE = Duration.ofMillis(95);
    private static final Duration DRAG_MOVE = Duration.ofMillis(700);
    private static final Duration RELEASE_PAUSE = Duration.ofMillis(150);
    private static final Duration TAP_HOLD = Duration.ofMillis(80);
    private static final double HORIZONTAL_RATIO = 0.50;
    private static final double OUTSIDE_TAP_Y_RATIO = 0.20;
    private static final double OUTSIDE_TAP_MIN_DRAWER_TOP_RATIO = 0.30;
    private static final double DRAG_END_RATIO = 0.92;
    private static final double DRAWER_MIN_TOP_RATIO = 0.20;
    private static final double FULL_WIDTH_RATIO = 0.80;
    private static final int DRAG_TOP_INSET_PX = 15;

    private final AndroidDriver driver;
    private final String stockName;
    private final BooleanSupplier listBack;

    /**
     * @param stockName the tapped sub-row, used in report messages
     * @param listBack  true when the merged row is visible again with its sub-rows
     */
    public StockDrawerDismissal(AndroidDriver driver, String stockName, BooleanSupplier listBack) {
        this.driver = driver;
        this.stockName = stockName;
        this.listBack = listBack;
    }

    /** Closes the drawer by back, an outside tap or a drag down; throws an AssertionError when none works. */
    public void dismiss() {
        if (!chartVisible()) {
            throw fail("Expected the stock drawer of '" + stockName + "' to be open (\"Stock Chart\" visible) before "
                    + "closing it; it is not, and Back is never pressed without it");
        }
        ReportLogger.step("Press device back to close the stock drawer of '" + stockName + "'");
        driver.navigate().back();
        if (awaitClosed()) {
            ReportLogger.step("Closed stock drawer with device back");
            return;
        }

        Optional<Rectangle> drawer = chartVisible() ? drawerScrollView() : Optional.empty();
        Dimension screen = driver.manage().window().getSize();
        if (drawer.isPresent() && drawer.get().getY() > screen.getHeight() * OUTSIDE_TAP_MIN_DRAWER_TOP_RATIO) {
            ReportLogger.step("Back did not close the drawer; tapping the dimmed area outside it");
            tapAt((int) (screen.getWidth() * HORIZONTAL_RATIO), (int) (screen.getHeight() * OUTSIDE_TAP_Y_RATIO));
            if (awaitClosed()) {
                ReportLogger.step("Closed stock drawer by tapping outside");
                return;
            }
        }

        drawer = chartVisible() ? drawerScrollView() : Optional.empty();
        if (drawer.isPresent()) {
            ReportLogger.step("Dragging the stock drawer down from its top edge");
            dragDown((int) (screen.getWidth() * HORIZONTAL_RATIO), drawer.get().getY() + DRAG_TOP_INSET_PX,
                    (int) (screen.getHeight() * DRAG_END_RATIO));
            if (awaitClosed()) {
                ReportLogger.step("Closed stock drawer by dragging down");
                return;
            }
        }
        throw fail("Stock drawer could not be closed (back, outside tap, drag down)");
    }

    /** The drawer: the lowest full-width ScrollView that starts well below the top of the screen. */
    private Optional<Rectangle> drawerScrollView() {
        Dimension screen = driver.manage().window().getSize();
        Rectangle best = null;
        for (WebElement scroll : driver.findElements(SCROLL)) {
            Rectangle r = scroll.getRect();
            if (scroll.isDisplayed() && r.getWidth() >= screen.getWidth() * FULL_WIDTH_RATIO
                    && r.getY() >= screen.getHeight() * DRAWER_MIN_TOP_RATIO && (best == null || r.getY() > best.getY())) {
                best = r;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Waits up to 6 s for "Stock Chart" to be gone and the list (merged row with its sub-rows) to be back. */
    private boolean awaitClosed() {
        try {
            new WebDriverWait(driver, CLOSE_WAIT, ExecutionProfile.pollingInterval())
                    .ignoring(StaleElementReferenceException.class)
                    .until(d -> driver.findElements(STOCK_CHART).isEmpty() && listBack.getAsBoolean());
            return true;
        } catch (TimeoutException stillOpen) {
            return false;
        }
    }

    private boolean chartVisible() {
        for (WebElement chart : driver.findElements(STOCK_CHART)) {
            if (chart.isDisplayed()) {
                return true;
            }
        }
        return false;
    }

    private void tapAt(int x, int y) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "stock-drawer-tap");
        perform(new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, TAP_HOLD))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg())));
    }

    /** Press, controlled move, pause before release (the Changeby gesture style). */
    private void dragDown(int x, int fromY, int toY) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "stock-drawer-drag");
        perform(new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, fromY))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, PRESS_PAUSE))
                .addAction(finger.createPointerMove(DRAG_MOVE, PointerInput.Origin.viewport(), x, toY))
                .addAction(new Pause(finger, RELEASE_PAUSE))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg())));
    }

    private void perform(Sequence gesture) {
        try {
            driver.perform(List.of(gesture));
        } catch (WebDriverException failure) {
            try {
                driver.resetInputState();
            } catch (WebDriverException releaseFailure) {
                failure.addSuppressed(releaseFailure);
            }
            throw failure;
        }
    }

    private static AssertionError fail(String message) {
        ReportLogger.fail(message);
        return new AssertionError(message);
    }
}
