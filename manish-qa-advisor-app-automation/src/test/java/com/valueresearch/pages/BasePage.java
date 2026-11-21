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

/** Shared base for page objects: strict WaitUtils-backed helpers with no broad-catch fallbacks. */
public class BasePage {

    private static final int TAP_ATTEMPTS = 3;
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
                .until(d -> {
                    List<WebElement> found = d.findElements(locator);
                    return found.isEmpty() ? null : found;
                });
    }

    /** Waits for the element to be clickable and clicks it, retrying up to 3 attempts on stale references only. */
    protected void tap(By locator) {
        StaleElementReferenceException last = null;
        for (int attempt = 1; attempt <= TAP_ATTEMPTS; attempt++) {
            try {
                WaitUtils.waitForClickable(driver, locator).click();
                return;
            } catch (StaleElementReferenceException e) {
                last = e;
            }
        }
        throw last;
    }

    /** Waits for the element to be visible and returns its trimmed text. */
    protected String textOf(By locator) {
        return WaitUtils.waitForElement(driver, locator).getText().trim();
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

    /** Scrolls the first scrollable container until an element whose text contains the given string is in view. */
    protected WebElement scrollToText(String text) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"");
        return driver.findElement(AppiumBy.androidUIAutomator(
                "new UiScrollable(new UiSelector().scrollable(true))"
                        + ".scrollIntoView(new UiSelector().textContains(\"" + escaped + "\"))"));
    }

    /** Swipes the finger upward across the central screen area, scrolling content down. */
    protected void swipeUp() {
        swipe("up");
    }

    /** Swipes the finger downward across the central screen area, scrolling content up. */
    protected void swipeDown() {
        swipe("down");
    }

    /** Presses the Android back button via the driver's navigation. */
    protected void back() {
        driver.navigate().back();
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
