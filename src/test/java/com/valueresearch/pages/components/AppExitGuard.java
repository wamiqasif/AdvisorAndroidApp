package com.valueresearch.pages.components;

import com.valueresearch.utils.AppPackageResolver;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.function.BooleanSupplier;

/**
 * App-exit guard for device back presses, the same behaviour as {@code ManageSipSwpPage#guardedBack}, shared so a page
 * does not need its own copy.
 *
 * <p>Before the press: at the module root ({@code atModuleRoot} true) nothing is pressed, because back there leaves the
 * module. After the press: when the Advisor package (resolved at runtime by {@link AppPackageResolver}, never hardcoded)
 * is not the foreground app, the app is activated again at once and {@code reopenModule} runs once (a re-entrancy flag
 * stops the reopening from starting another recovery). A reopen that fails is logged and left to the caller's own wait.
 *
 * <p>Use {@link #back(String)} for navigation inside the module and {@link #backLeavingModule(String)} for a back press
 * that is meant to leave the module (no root check, same foreground recovery).
 */
public final class AppExitGuard {

    /** What a guarded back press did. */
    public enum Outcome { SKIPPED_AT_ROOT, PRESSED, LEFT_APP_RECOVERED }

    /** How long a back press may take to change the screen or the foreground app before it counts as having no effect. */
    private static final Duration BACK_SETTLE = Duration.ofSeconds(2);

    private final AndroidDriver driver;
    private final BooleanSupplier atModuleRoot;
    private final Runnable reopenModule;
    private boolean reopening;

    /**
     * @param atModuleRoot positive anchor of the module's landing screen (the screen where back leaves the module)
     * @param reopenModule opens the module again from Hub (the page's own open-from-Hub method)
     */
    public AppExitGuard(AndroidDriver driver, BooleanSupplier atModuleRoot, Runnable reopenModule) {
        this.driver = driver;
        this.atModuleRoot = atModuleRoot;
        this.reopenModule = reopenModule;
    }

    /** Back inside the module: skipped at the module root. */
    public Outcome back(String purpose) {
        if (atModuleRoot.getAsBoolean()) {
            ReportLogger.info("Back skipped (" + purpose + "): already at the module root");
            return Outcome.SKIPPED_AT_ROOT;
        }
        return press(purpose);
    }

    /** Back that is meant to leave the module (for example module root -> Hub): no root check, same app-exit recovery. */
    public Outcome backLeavingModule(String purpose) {
        return press(purpose);
    }

    private Outcome press(String purpose) {
        String appPackage = AppPackageResolver.resolve(driver);
        String sourceBefore = driver.getPageSource();
        driver.navigate().back();
        waitUntil(() -> !appPackage.equals(driver.getCurrentPackage()) || !sourceBefore.equals(driver.getPageSource()),
                BACK_SETTLE);

        String foreground = driver.getCurrentPackage();
        if (appPackage.equals(foreground)) {
            return Outcome.PRESSED;
        }

        ReportLogger.step("App-exit guard: back (" + purpose + ") left " + appPackage + " (foreground=" + foreground
                + "); activating the app again");
        driver.activateApp(appPackage);
        if (!waitUntil(() -> appPackage.equals(driver.getCurrentPackage()), ExecutionProfile.shortWait())) {
            throw new AssertionError("App-exit guard: " + appPackage + " is not in the foreground after activateApp"
                    + " (foreground=" + driver.getCurrentPackage() + ")");
        }

        if (!reopening) {
            reopening = true;
            try {
                reopenModule.run();
                ReportLogger.pass("App-exit guard: module reopened from Hub");
            } catch (RuntimeException | AssertionError reopenFailed) {
                ReportLogger.debug("App-exit guard: reopening the module failed (a PIN screen is left to the session flow): "
                        + String.valueOf(reopenFailed.getMessage()).replace('\n', ' '));
            } finally {
                reopening = false;
            }
        }
        return Outcome.LEFT_APP_RECOVERED;
    }

    /** Explicit wait for a condition; false on timeout. */
    private boolean waitUntil(BooleanSupplier condition, Duration timeout) {
        try {
            new WebDriverWait(driver, timeout, ExecutionProfile.pollingInterval())
                    .ignoring(StaleElementReferenceException.class)
                    .until(d -> condition.getAsBoolean());
            return true;
        } catch (TimeoutException timedOut) {
            return false;
        }
    }
}
