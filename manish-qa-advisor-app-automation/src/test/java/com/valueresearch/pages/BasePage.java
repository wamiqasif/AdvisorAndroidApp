package com.valueresearch.pages;

import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.WaitUtils;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Shared base for page objects: strict WaitUtils-backed helpers with no broad-catch fallbacks. */
public class BasePage {

    private static final int STALE_RETRY_ATTEMPTS = 3;
    private static final double SWIPE_PERCENT = 0.75;

    protected final AndroidDriver driver;

    /** Binds the page object to the given driver. */
    public BasePage(AndroidDriver driver) {
        this.driver = driver;
    }

    /** Waits for the element to be visible and returns it; throws TimeoutException if it never is. */
    protected WebElement el(By locator) {
        return WaitUtils.waitForElement(driver, locator);
    }

    /** Waits until at least one element matches; throws TimeoutException otherwise. */
    protected List<WebElement> els(By locator) {
        return new WebDriverWait(driver, ExecutionProfile.defaultWait(), ExecutionProfile.pollingInterval())
                .ignoring(StaleElementReferenceException.class)
                .until(d -> {
                    List<WebElement> found = d.findElements(locator);
                    return found.isEmpty() ? null : found;
                });
    }

    /** Waits for the element to be clickable and clicks it, retrying up to 3 attempts on stale references only. */
    protected void tap(By locator) {
        withStaleRetry(() -> {
            WaitUtils.waitForClickable(driver, locator).click();
            return null;
        });
    }

    /** Waits for the element to be visible and returns its trimmed text, retrying up to 3 attempts on stale references only. */
    protected String textOf(By locator) {
        return withStaleRetry(() -> WaitUtils.waitForElement(driver, locator).getText().trim());
    }

    /** Returns true if the element becomes visible within the given seconds; catches only TimeoutException. */
    protected boolean isVisible(By locator, int seconds) {
        try {
            WaitUtils.waitForElement(driver, locator, seconds);
            return true;
        } catch (TimeoutException e) {
            return false;
        }
    }

    /**
     * Scrolls until an element whose text contains the given string is in view, then returns it once visible.
     * Uses the first scrollable container; for screens with several, scroll within the specific container in the page class.
     */
    protected WebElement scrollToText(String text) {
        return scrollTo("textContains", text);
    }

    /**
     * Scrolls until an element whose content-desc contains the given string is in view, then returns it once visible.
     * Uses the first scrollable container; for screens with several, scroll within the specific container in the page class.
     */
    protected WebElement scrollToDescription(String desc) {
        return scrollTo("descriptionContains", desc);
    }

    /** Swipes the finger upward (scrolls content down). Does not verify the resulting screen; the calling page must wait for its target state. */
    protected void swipeUp() {
        swipe("up");
    }

    /** Swipes the finger downward (scrolls content up). Does not verify the resulting screen; the calling page must wait for its target state. */
    protected void swipeDown() {
        swipe("down");
    }

    /** Presses the Android back button. Does not verify the resulting screen; the calling page must wait for its target state. */
    protected void back() {
        driver.navigate().back();
    }

    /** Scrolls the first scrollable container to the selector match, then waits for it to be visible via WaitUtils. */
    private WebElement scrollTo(String selectorMethod, String value) {
        String escaped = value.replace("\\", "\\\\").replace("\"", "\\\"");
        String target = "new UiSelector()." + selectorMethod + "(\"" + escaped + "\")";
        driver.findElement(AppiumBy.androidUIAutomator(
                "new UiScrollable(new UiSelector().scrollable(true)).scrollIntoView(" + target + ")"));
        return WaitUtils.waitForElement(driver, AppiumBy.androidUIAutomator(target));
    }

    /** Runs the action, retrying up to 3 attempts on stale references only; rethrows the last one. */
    private <T> T withStaleRetry(Supplier<T> action) {
        StaleElementReferenceException last = null;
        for (int attempt = 1; attempt <= STALE_RETRY_ATTEMPTS; attempt++) {
            try {
                return action.get();
            } catch (StaleElementReferenceException e) {
                last = e;
            }
        }
        throw last;
    }

    private void swipe(String direction) {
        Dimension size = driver.manage().window().getSize();
        driver.executeScript("mobile: swipeGesture", Map.of(
                "left", (int) (size.width * 0.1),
                "top", (int) (size.height * 0.2),
                "width", (int) (size.width * 0.8),
                "height", (int) (size.height * 0.6),
                "direction", direction,
                "percent", SWIPE_PERCENT));
    }
}
