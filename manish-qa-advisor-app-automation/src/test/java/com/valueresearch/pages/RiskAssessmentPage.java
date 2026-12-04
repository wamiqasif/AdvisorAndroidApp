package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.pages.components.AppExitGuard;
import com.valueresearch.pages.components.DescSnapshot;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.ScreenshotUtils;
import com.valueresearch.utils.TextNormalizer;
import com.valueresearch.utils.WaitUtils;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.android.nativekey.AndroidKey;
import io.appium.java_client.android.nativekey.KeyEvent;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public class RiskAssessmentPage {

    /** Hub tile content-desc fragment (same text as the riskAssessmentMenu locator), used as the AdvisorSheetFlow tile id. */
    private static final String RISK_TILE = "risk assessment results";

    /** Short explicit wait after a swipe / tab tap: ends as soon as the target shows. */
    private static final Duration SWIPE_SETTLE = Duration.ofMillis(700);
    private static final Duration TAB_SETTLE = Duration.ofSeconds(2);

    /**
     * Real transaction / irreversible actions this module's tests never need. Compared ignoring case and EXACTLY against
     * the element content-desc, text or tap label (never "contains"), so navigation taps are not blocked. Submitting the
     * assessment (Update Assessment, confirmation checkbox, Continue to my advice, Exit) is the purpose of the tests and is
     * deliberately not listed.
     */
    private static final List<String> NEVER_TAP = List.of(
            "Invest", "Invest now", "Invest more", "Buy", "Buy now", "Sell", "Sell now", "Cancel", "Cancel SIP",
            "Delete", "Remove", "Add to cart", "Place order", "Proceed to pay");

    private final AndroidDriver driver;
    private final AppExitGuard exitGuard;
    private AdvisorSheetFlow hubFlow;

    private final By hubTab = AppiumBy.accessibilityId("Hub");
    private final By riskAssessmentMenu = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"risk assessment results\")"
    );

    private final By beginButton = AppiumBy.accessibilityId("Begin");
    private final By continueButton = AppiumBy.accessibilityId("Continue");
    private final By seeMyProfileButton = AppiumBy.accessibilityId("See my profile");
    private final By continueToAdviceButton = AppiumBy.accessibilityId("Continue to my advice");
    private final By updateAssessmentButton = AppiumBy.accessibilityId("Update Assessment");
    private final By exitButton = AppiumBy.accessibilityId("Exit");

    private final By exitAssessmentButton = AppiumBy.accessibilityId("Exit the assessment");
    private final By changeAnswerButton = AppiumBy.accessibilityId("Change an answer");

    private final By ageInput = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.EditText\").instance(0)"
    );

    private final By confirmationCheckbox = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"I confirm the information I provided is accurate\")"
    );

    private final By viewMoreButton = AppiumBy.androidUIAutomator(
            "new UiSelector().descriptionContains(\"View more\")"
    );

    public RiskAssessmentPage(AndroidDriver driver) {
        this.driver = driver;
        this.exitGuard = new AppExitGuard(driver, this::isAtModuleRoot, this::openRiskAssessmentFromHub);
    }

    public void openRiskAssessmentFromHub() {
        try {
            ReportLogger.step("Opening Risk Assessment from Hub");

            WaitUtils.waitForElement(driver, hubTab, 60);
            tapByLocator(hubTab, "Hub tab");
            ensureHubOpen();

            scrollToRiskAssessmentTile();

            WaitUtils.waitForElement(driver, riskAssessmentMenu, 60);
            tapByLocator(riskAssessmentMenu, "Risk Assessment menu");
            if (!waitUntil(this::isLandingAnchorVisible, ExecutionProfile.defaultWait())) {
                ReportLogger.step("No Risk Assessment landing anchor (Begin / Update Assessment / View more) after opening the menu");
            }

            handleRiskAssessmentLandingScreen();

            ReportLogger.pass("Risk Assessment opened successfully");

        } catch (Exception e) {
            captureFailureScreenshot("RiskAssessment_Open_Failed");
            ReportLogger.fail("Failed to open Risk Assessment: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to open Risk Assessment: " + cleanError(e.getMessage()), e);
        }
    }

    public void continueRiskAssessmentFromCurrentScreen() {
        try {
            ReportLogger.step("Continuing Risk Assessment from current screen");

            if (isElementVisible(updateAssessmentButton)) {
                ReportLogger.pass("Risk Assessment Update Assessment button visible on current screen");
                return;
            }

            if (isElementVisible(beginButton)) {
                ReportLogger.pass("Risk Assessment Begin button visible on current screen");
                return;
            }

            By viewMore = AppiumBy.androidUIAutomator(
                    "new UiSelector().descriptionContains(\"View more\")"
            );

            if (isElementVisible(viewMore)) {
                tapByLocator(viewMore, "Risk Assessment View more");
                waitUntil(() -> isElementVisible(updateAssessmentButton), ExecutionProfile.shortWait());

                if (isElementVisible(updateAssessmentButton)) {
                    ReportLogger.pass("Risk Assessment detail opened from current screen");
                    return;
                }
            }

            if (pageContains("Risk Assessment") || pageContains("Risk Type")) {
                ReportLogger.step("Risk Assessment page detected. Trying direct Update Assessment visibility.");
                scrollToUpdateAssessmentIfNeeded();

                if (isElementVisible(updateAssessmentButton)) {
                    ReportLogger.pass("Update Assessment visible after scroll");
                    return;
                }
            }

            ReportLogger.step("Current screen is not Risk Assessment detail. Opening from Hub.");
            openRiskAssessmentFromHub();

        } catch (Exception e) {
            captureFailureScreenshot("RiskAssessment_CurrentScreen_Recovery_Failed");
            ReportLogger.fail("Failed to continue Risk Assessment from current screen: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to continue Risk Assessment from current screen: " + cleanError(e.getMessage()), e);
        }
    }

    public void completeRiskAssessmentFlow(
            String age,
            String annualIncomeRange,
            String savingsRange,
            String loanRange,
            String essentialExpenseRange,
            String goal,
            String investmentPreference,
            String marketCrashReaction,
            String expectedRiskProfile
    ) {
        try {
            ReportLogger.step("Starting Risk Assessment input flow");

            startOrUpdateAssessment();

            enterAge(age);

            selectSingleChoice("Annual income before tax", annualIncomeRange);
            selectSingleChoice("Savings worth", savingsRange);
            selectSingleChoice("Loans and credit card dues", loanRange);
            selectSingleChoice("Essential expenses share", essentialExpenseRange);

            selectGoal(goal);

            selectSingleChoice("Investment preference", investmentPreference);
            selectFinalQuestionOption("Market crash reaction", marketCrashReaction);

            validateRiskProfileResult(expectedRiskProfile);

            continueToAdviceAndExit();

            ReportLogger.pass("Risk Assessment flow completed successfully");

        } catch (AssertionError e) {
            /*
             * Functional PRD mismatch:
             * testcase must fail, but suite should continue.
             * Do not press BACK. Complete the result flow and Exit normally.
             */
            captureFailureScreenshot("RiskAssessment_PRD_Mismatch");
            cleanupResultScreenAfterValidationFailure();
            throw e;

        } catch (Exception e) {
            /*
             * Technical failure:
             * Try clean result/advice/detail cleanup without blind BACK.
             */
            captureFailureScreenshot("RiskAssessment_Flow_Failed");
            cleanupResultScreenAfterValidationFailure();

            ReportLogger.fail("Risk Assessment flow failed: " + cleanError(e.getMessage()));
            throw new RuntimeException("Risk Assessment flow failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void handleRiskAssessmentLandingScreen() {
        try {
            if (isElementVisible(beginButton)) {
                ReportLogger.pass("Risk Profile getting started screen detected");
                return;
            }

            if (isElementVisible(updateAssessmentButton)) {
                ReportLogger.pass("Existing Risk Assessment profile screen detected");
                return;
            }

            By viewMore = AppiumBy.androidUIAutomator(
                    "new UiSelector().descriptionContains(\"View more\")"
            );

            if (isElementVisible(viewMore)) {
                tapByLocator(viewMore, "Risk Assessment View more");
                waitUntil(() -> isElementVisible(updateAssessmentButton), ExecutionProfile.shortWait());
            }

            if (isElementVisible(updateAssessmentButton)) {
                ReportLogger.pass("Risk Assessment detail screen detected");
                return;
            }

            if (pageContains("Risk Type") || pageContains("Moderate") || pageContains("Risk Assessment")) {
                ReportLogger.pass("Risk Assessment summary detected");
                return;
            }

            ReportLogger.step("Risk Assessment landing screen handled");

        } catch (Exception e) {
            ReportLogger.step("Risk Assessment landing screen handling skipped safely: " + cleanError(e.getMessage()));
        }
    }

    private void startOrUpdateAssessment() {
        try {
            if (isElementVisible(updateAssessmentButton)) {
                tapByLocator(updateAssessmentButton, "Update Assessment");
                ReportLogger.pass("Risk Assessment Update Assessment clicked");

                clickBeginAfterUpdateIfNeeded();
                return;
            }

            if (isElementVisible(beginButton)) {
                tapByLocator(beginButton, "Begin");
                // The age field is awaited by enterAge (explicit wait on the age input).
                ReportLogger.pass("Risk Assessment started using Begin");
                return;
            }

            By viewMore = AppiumBy.androidUIAutomator(
                    "new UiSelector().descriptionContains(\"View more\")"
            );

            if (isElementVisible(viewMore)) {
                tapByLocator(viewMore, "Risk Assessment View more");
                waitUntil(() -> isElementVisible(updateAssessmentButton), ExecutionProfile.shortWait());

                if (isElementVisible(updateAssessmentButton)) {
                    tapByLocator(updateAssessmentButton, "Update Assessment");
                    ReportLogger.pass("Risk Assessment Update Assessment clicked after View more");

                    clickBeginAfterUpdateIfNeeded();
                    return;
                }
            }

            scrollToUpdateAssessmentIfNeeded();

            if (isElementVisible(updateAssessmentButton)) {
                tapByLocator(updateAssessmentButton, "Update Assessment");
                ReportLogger.pass("Risk Assessment Update Assessment clicked after scroll");

                clickBeginAfterUpdateIfNeeded();
                return;
            }

            if (isElementVisible(ageInput) || isElementVisible(continueButton)) {
                ReportLogger.step("Risk Assessment questionnaire already started");
                return;
            }

            throw new RuntimeException("Begin/Update Assessment button not found");

        } catch (Exception e) {
            ReportLogger.fail("Failed to start/update Risk Assessment: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to start/update Risk Assessment: " + cleanError(e.getMessage()), e);
        }
    }

    private void clickBeginAfterUpdateIfNeeded() {
        waitUntil(() -> isElementVisible(beginButton) || isElementVisible(ageInput) || isElementVisible(continueButton),
                ExecutionProfile.defaultWait());

        if (isElementVisible(beginButton)) {
            tapByLocator(beginButton, "Begin after Update Assessment");
            // The age field is awaited by enterAge (explicit wait on the age input).
            ReportLogger.pass("Risk Assessment started using Begin after Update Assessment");
            return;
        }

        if (isElementVisible(ageInput) || isElementVisible(continueButton)) {
            ReportLogger.pass("Risk Assessment questionnaire opened after Update Assessment");
            return;
        }

        throw new RuntimeException("Update Assessment clicked, but Begin/Age screen did not appear");
    }

    private void enterAge(String age) {
        try {
            ReportLogger.step("Step 1: Entering age: " + age);

            WaitUtils.waitForElement(driver, ageInput, 60);

            WebElement input = driver.findElement(ageInput);

            tapElementCenter(input);
            waitUntil(() -> "true".equalsIgnoreCase(input.getAttribute("focused")), SWIPE_SETTLE);

            clearInput(input);

            input.sendKeys(age);

            closeKeyboard();

            ReportLogger.step("Age entered: " + age);

            tapByLocator(continueButton, "Continue after Age");
            waitUntil(() -> !isPresent(ageInput), ExecutionProfile.shortWait());

            ReportLogger.pass("Step 1 completed: Age");

        } catch (Exception e) {
            ReportLogger.fail("Failed to enter age: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to enter age: " + cleanError(e.getMessage()), e);
        }
    }

    private void selectSingleChoice(String questionName, String optionText) {
        try {
            ReportLogger.step("Selecting " + questionName + ": " + optionText);

            By optionLocator = AppiumBy.accessibilityId(optionText);

            waitForPresent(optionLocator, 30);
            tapByLocator(optionLocator, optionText);

            waitUntil(this::isContinueEnabled, SWIPE_SETTLE);

            tapByLocator(continueButton, "Continue after " + questionName);

            waitUntil(() -> !isPresent(optionLocator), ExecutionProfile.shortWait());

            ReportLogger.pass("Selected " + questionName + ": " + optionText);

        } catch (Exception e) {
            ReportLogger.fail("Failed to select " + questionName + ": " + optionText);
            throw new RuntimeException(
                    "Failed to select " + questionName + ": " + optionText + " | " + cleanError(e.getMessage()),
                    e
            );
        }
    }

    private void selectGoal(String goal) {
        try {
            String appGoalText = normalizeGoalForApp(goal);

            ReportLogger.step("Selecting goal"
                    + " | PRD/Test Data: " + goal
                    + " | App Locator Text: " + appGoalText
            );

            By goalLocator = AppiumBy.accessibilityId(appGoalText);

            waitForPresent(goalLocator, 20);
            tapByLocator(goalLocator, appGoalText);

            waitUntil(this::isContinueEnabled, SWIPE_SETTLE);

            tapByLocator(continueButton, "Continue after Goal");

            waitUntil(() -> !isPresent(goalLocator), ExecutionProfile.shortWait());

            ReportLogger.pass("Goal selected: " + appGoalText);

        } catch (Exception e) {
            ReportLogger.fail("Failed to select goal: " + goal);
            throw new RuntimeException("Failed to select goal: " + goal + " | " + cleanError(e.getMessage()), e);
        }
    }

    private String normalizeGoalForApp(String goal) {
        if (goal == null) {
            return "";
        }

        String cleanGoal = goal.trim();

        if ("General long-term wealth".equalsIgnoreCase(cleanGoal)) {
            return "Long-term wealth";
        }

        if ("Children's education or marriage".equalsIgnoreCase(cleanGoal)) {
            return "Children";
        }

        if ("A major life event".equalsIgnoreCase(cleanGoal)) {
            return "Major life event";
        }

        return cleanGoal;
    }

    private void selectFinalQuestionOption(String questionName, String optionText) {
        try {
            ReportLogger.step("Selecting final question option: " + optionText);

            By optionLocator = AppiumBy.accessibilityId(optionText);

            waitForPresent(optionLocator, 30);
            tapByLocator(optionLocator, optionText);

            waitUntil(() -> isPresent(seeMyProfileButton) && "true".equalsIgnoreCase(
                    driver.findElement(seeMyProfileButton).getAttribute("enabled")), SWIPE_SETTLE);

            tapByLocator(seeMyProfileButton, "See my profile");

            // Result screen: the tapped button is gone. A tap that left us on step 8 is retried once, then fails clearly.
            boolean left = waitUntil(() -> !isPresent(seeMyProfileButton), ExecutionProfile.shortWait());
            if (!left) {
                ReportLogger.step("\"See my profile\" still on screen after the tap; tapping once more");
                tapByLocator(seeMyProfileButton, "See my profile (retry)");
                left = waitUntil(() -> !isPresent(seeMyProfileButton), ExecutionProfile.defaultWait());
            }
            if (!left) {
                throw new IllegalStateException("\"See my profile\" tap had no effect: still on the last question."
                        + " Visible: " + visibleDescs());
            }

            ReportLogger.pass("Selected " + questionName + ": " + optionText);

        } catch (Exception e) {
            ReportLogger.fail("Failed to select final option: " + optionText);
            throw new RuntimeException("Failed to select final option: " + optionText + " | " + cleanError(e.getMessage()), e);
        }
    }

    private void validateRiskProfileResult(String expectedRiskProfile) {
        try {
            String article = getRiskProfileArticle(expectedRiskProfile);
            String expectedText = "You are " + article + " " + expectedRiskProfile + " investor.";

            ReportLogger.step("Validating Risk Profile result: " + expectedText);

            By expectedResultLocator = AppiumBy.accessibilityId(expectedText);

            // Presence wait: isDisplayed / visibilityOf crash UiAutomator2 in this module (see tapByLocator).
            waitForPresent(expectedResultLocator, 25);

            ReportLogger.pass("Risk Profile result validated: " + expectedText);

        } catch (Exception firstError) {
            String actualProfile = getVisibleRiskProfileFromPageSource();

            if (actualProfile != null && !actualProfile.trim().isEmpty()) {
                ReportLogger.step("Actual Risk Profile detected from screen: " + actualProfile);

                if (actualProfile.equalsIgnoreCase(expectedRiskProfile)) {
                    ReportLogger.pass("Risk Profile result validated from page source: " + actualProfile);
                    return;
                }

                ReportLogger.fail(
                        "Risk Profile mismatch. Expected: "
                                + expectedRiskProfile
                                + " | Actual: "
                                + actualProfile
                );

                throw new AssertionError(
                        "Risk Profile mismatch. Expected: "
                                + expectedRiskProfile
                                + " | Actual: "
                                + actualProfile
                );
            }

            ReportLogger.fail("Risk Profile result validation failed: " + cleanError(firstError.getMessage()));
            throw new RuntimeException("Risk Profile result validation failed: " + cleanError(firstError.getMessage()), firstError);
        }
    }

    private String getRiskProfileArticle(String profile) {
        if (profile == null) {
            return "a";
        }

        String clean = profile.trim().toLowerCase();

        if (clean.startsWith("a") || clean.startsWith("e") || clean.startsWith("i")
                || clean.startsWith("o") || clean.startsWith("u")) {
            return "an";
        }

        return "a";
    }

    /** "You are a(n) X investor" or "Risk Type X" from the page source; a bare profile word elsewhere on screen never counts. */
    private static final Pattern PROFILE_IN_SOURCE = Pattern.compile(
            "You are an? (Conservative|Moderate|Aggressive) investor|Risk Type\\s*(Conservative|Moderate|Aggressive)",
            Pattern.CASE_INSENSITIVE);

    private String getVisibleRiskProfileFromPageSource() {
        String source = driver.getPageSource();
        if (source == null) {
            return "";
        }
        Matcher matcher = PROFILE_IN_SOURCE.matcher(source);
        if (!matcher.find()) {
            return "";
        }
        String found = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
        return found.substring(0, 1).toUpperCase(Locale.ROOT) + found.substring(1).toLowerCase(Locale.ROOT);
    }

    private void continueToAdviceAndExit() {
        try {
            ReportLogger.step("Continuing from Risk Profile result to advice/invest screen");

            scrollDownToConfirmationIfNeeded();

            if (isElementVisible(confirmationCheckbox)) {
                tapByLocator(confirmationCheckbox, "Risk Profile confirmation checkbox");
                waitUntil(() -> isElementVisible(continueToAdviceButton), SWIPE_SETTLE);
                ReportLogger.pass("Risk Profile confirmation selected");
            } else {
                ReportLogger.step("Risk Profile confirmation checkbox not visible. Skipping checkbox.");
            }

            if (isElementVisible(continueToAdviceButton)) {
                tapByLocator(continueToAdviceButton, "Continue to my advice");
                waitUntil(() -> !isElementVisible(continueToAdviceButton), ExecutionProfile.shortWait());
                ReportLogger.pass("Continue to my advice clicked");
            } else {
                ReportLogger.step("Continue to my advice button not visible. Trying to continue safely.");
            }

            exitAdviceScreenIfVisible();

        } catch (Exception e) {
            captureFailureScreenshot("RiskAssessment_Continue_Exit_Failed");
            ReportLogger.fail("Failed to continue to advice and exit: " + cleanError(e.getMessage()));
            throw new RuntimeException("Failed to continue to advice and exit: " + cleanError(e.getMessage()), e);
        }
    }

    private void cleanupResultScreenAfterValidationFailure() {
        try {
            ReportLogger.step("Cleaning up result screen after failed validation without pressing BACK");

            String visibleProfile = getVisibleRiskProfileFromPageSource();

            if (!visibleProfile.isEmpty() || isPresent(confirmationCheckbox) || isPresent(continueToAdviceButton)) {
                ReportLogger.step("Result screen detected during cleanup. Actual profile: "
                        + (visibleProfile.isEmpty() ? "not read" : visibleProfile));

                scrollDownToConfirmationIfNeeded();

                if (isElementVisible(confirmationCheckbox)) {
                    tapByLocator(confirmationCheckbox, "Risk Profile confirmation checkbox after failure");
                    waitUntil(() -> isElementVisible(continueToAdviceButton), SWIPE_SETTLE);
                    ReportLogger.step("Risk Profile confirmation selected during failure cleanup");
                } else {
                    ReportLogger.step("Confirmation checkbox not visible during failure cleanup.");
                }

                if (isElementVisible(continueToAdviceButton)) {
                    tapByLocator(continueToAdviceButton, "Continue to my advice after failure");
                    waitUntil(() -> !isElementVisible(continueToAdviceButton), ExecutionProfile.shortWait());
                    ReportLogger.step("Continue to my advice clicked during failure cleanup");
                } else {
                    ReportLogger.step("Continue to my advice not visible during failure cleanup.");
                }

                exitAdviceScreenIfVisible();
                return;
            }

            if (isElementVisible(exitButton)) {
                exitRiskAssessment(exitButton, "Exit after failure");
                waitForRiskAssessmentDetailAfterExit();
                return;
            }

            if (isElementVisible(updateAssessmentButton)) {
                ReportLogger.pass("Already on Risk Assessment detail screen after failure");
                return;
            }

            if (isElementVisible(exitAssessmentButton)) {
                exitRiskAssessment(exitAssessmentButton, "Exit the assessment after failure");
                waitForRiskAssessmentDetailAfterExit();
                return;
            }

            ReportLogger.step("Failure cleanup skipped because result/advice/detail screen was not detected.");

        } catch (Exception cleanupError) {
            ReportLogger.step(
                    "Failure cleanup could not complete, but testcase will remain failed: "
                            + cleanError(cleanupError.getMessage())
            );
        }
    }

    /**
     * Exits the advice / Portfolio Planner screen. The exit is verified by a positive destination anchor inside
     * {@link #exitRiskAssessment}; a failed exit now propagates instead of being logged as "skipped safely".
     */
    private void exitAdviceScreenIfVisible() {
        ReportLogger.step("Checking Portfolio Planner / advice screen for Exit");

        if (waitUntil(() -> isElementVisible(exitButton), ExecutionProfile.defaultWait())) {
            exitRiskAssessment(exitButton, "Exit");
            waitForRiskAssessmentDetailAfterExit();
            return;
        }

        ReportLogger.step("Exit button not visible after advice screen. Trying Android BACK once.");

        exitGuard.back("advice screen without an Exit button");
        waitUntil(() -> isElementVisible(exitAssessmentButton) || isElementVisible(updateAssessmentButton)
                || isElementVisible(viewMoreButton), ExecutionProfile.shortWait());

        if (isElementVisible(exitAssessmentButton)) {
            exitRiskAssessment(exitAssessmentButton, "Exit the assessment");
        }

        waitForRiskAssessmentDetailAfterExit();

        if (!isExitDestinationVisible(exitButton)) {
            throw new IllegalStateException("Exit not verified: no Exit button and no destination anchor after back. "
                    + "Visible: " + visibleDescs());
        }
    }

    private void waitForRiskAssessmentDetailAfterExit() {
        try {
            ReportLogger.step("Waiting for Risk Assessment detail screen after Exit");

            // Exit was just tapped: wait for the detail screen (or its View more) before any Hub tab tap.
            waitUntil(() -> isElementVisible(updateAssessmentButton) || isElementVisible(viewMoreButton),
                    ExecutionProfile.shortWait());

            for (int i = 0; i < 8; i++) {
                if (isElementVisible(updateAssessmentButton)) {
                    ReportLogger.pass("Risk Assessment detail screen ready for next test case");
                    return;
                }

                if (isElementVisible(viewMoreButton)) {
                    tapByLocator(viewMoreButton, "Risk Assessment View more after Exit");
                    waitUntil(() -> isElementVisible(updateAssessmentButton), ExecutionProfile.shortWait());

                    if (isElementVisible(updateAssessmentButton)) {
                        ReportLogger.pass("Risk Assessment detail screen ready after View more");
                        return;
                    }
                }

                if (isElementVisible(hubTab)) {
                    tapByLocator(hubTab, "Hub tab after Exit");
                    waitUntil(() -> isElementVisible(updateAssessmentButton), TAB_SETTLE);

                    if (isElementVisible(updateAssessmentButton)) {
                        ReportLogger.pass("Risk Assessment detail screen ready after Hub");
                        return;
                    }
                }

                waitUntil(() -> isElementVisible(updateAssessmentButton) || isElementVisible(viewMoreButton)
                        || isElementVisible(hubTab), ExecutionProfile.shortWait());
            }

            ReportLogger.step("Risk Assessment detail screen not confirmed after Exit. Next test will recover from current screen if needed.");

        } catch (Exception e) {
            ReportLogger.step("Post-exit Risk Assessment detail wait skipped safely: " + cleanError(e.getMessage()));
        }
    }

    // ---- Exit: settle -> re-find -> ordered tap ladder -> dialog -> positive destination anchor -----------------

    /** Ordered ways to tap the exit node; each is tried only if the previous one did not change the screen. */
    private enum ExitTap {
        ELEMENT_CLICK("element.click()"),
        W3C_CENTRE("W3C tap at getRect() centre"),
        W3C_TEXT_START("W3C tap near text start (left + 8% width)");

        private final String label;

        ExitTap(String label) {
            this.label = label;
        }
    }

    /** A tap that did not change the screen within this wait counts as having no effect. */
    private static final Duration EXIT_TAP_SETTLE = Duration.ofSeconds(3);
    private static final Duration EXIT_SETTLE_WAIT = Duration.ofSeconds(10);
    /** A node at least this share of the screen width is a wide / wrapped text block (the tap point is then the text start). */
    private static final double WIDE_NODE_SHARE = 0.5;
    private static final double TEXT_START_SHARE = 0.08;
    /** An ancestor taller than this share of the screen is a container, never the exit control. */
    private static final double MAX_ANCESTOR_HEIGHT_SHARE = 0.6;

    /** Controls that submit / save / advance the assessment: never tapped on the way out. */
    private static final List<String> NEVER_TAP_ON_EXIT = List.of(
            "Update Assessment", "Continue to my advice", "Continue", "See my profile", "Begin", "Change an answer",
            "I confirm the information I provided is accurate");

    /** A dialog is showing when one of these dismiss-style options is on screen. */
    private static final String DIALOG_DISMISS_REGEX = "(?is)(cancel|stay|no|not now|continue assessment|keep editing)";
    /** The confirm-exit option of a dialog; never one of the dismiss options above. */
    private static final String DIALOG_CONFIRM_REGEX =
            "(?is)(exit|yes|yes, exit|yes, leave|leave|exit assessment|exit the assessment|confirm exit|confirm|ok|okay)";

    /**
     * Exits the Risk Assessment through {@code exitLocator} and verifies the exit with a positive anchor of the
     * destination. Never hides a failure: throws {@link IllegalStateException} when the destination is not reached.
     */
    private void exitRiskAssessment(By exitLocator, String label) {
        ReportLogger.step("Exiting Risk Assessment via \"" + label + "\"");

        if (!waitUntilExitSettled(exitLocator)) {
            captureFailureScreenshot("RiskAssessment_Exit_NotSettled");
            throw new IllegalStateException("Exit control \"" + label + "\" never settled (present with stable bounds)."
                    + " Visible: " + visibleDescs());
        }

        String worked = tapUntilChanged(() -> topmost(exitLocator), label,
                () -> isExitDestinationVisible(exitLocator) || isExitDialogVisible() || !isPresent(exitLocator));

        if (worked == null) {
            ReportLogger.step("WARNING: Exit button tap failed; used back (all taps for \"" + label + "\" had no effect)");
            exitGuard.back("exit button tap failed");
            worked = "device back (after failed taps)";
        } else {
            ReportLogger.step("Exit tap worked via: " + worked);
        }

        resolveAfterExit(exitLocator, label, worked);
    }

    /** After the tap (or back): handle a confirmation dialog if one appears, then require the destination anchor. */
    private void resolveAfterExit(By exitLocator, String label, String via) {
        waitUntil(() -> isExitDestinationVisible(exitLocator) || isExitDialogVisible(), ExecutionProfile.shortWait());

        if (!isExitDestinationVisible(exitLocator) && isExitDialogVisible()) {
            confirmExitDialog(exitLocator);
        }

        if (!waitUntil(() -> isExitDestinationVisible(exitLocator), ExecutionProfile.shortWait())) {
            captureFailureScreenshot("RiskAssessment_Exit_NotVerified");
            throw new IllegalStateException("Exit via \"" + label + "\" (" + via + ") not verified: no destination anchor"
                    + " (Update Assessment / View more / Hub). Visible: " + visibleDescs());
        }
        ReportLogger.pass("Exit verified (" + via + "); destination anchor: " + destinationAnchor(exitLocator));
    }

    /** Taps the confirm-exit option of the dialog, never Cancel / Stay; fails clearly when it cannot be identified. */
    private void confirmExitDialog(By exitLocator) {
        String visible = visibleDescs();
        ReportLogger.step("Exit confirmation dialog detected. Visible descs: " + visible);

        By confirm = AppiumBy.androidUIAutomator(TextNormalizer.descriptionMatchesSelector(DIALOG_CONFIRM_REGEX));
        if (!isPresent(confirm)) {
            captureFailureScreenshot("RiskAssessment_Exit_DialogNoConfirm");
            throw new IllegalStateException("Exit dialog shown but no confirm-exit option found (looked for "
                    + DIALOG_CONFIRM_REGEX + "). Visible descs: " + visible);
        }

        String worked = tapUntilChanged(() -> topmost(confirm), "Confirm exit",
                () -> isExitDestinationVisible(exitLocator) || !isExitDialogVisible());
        if (worked == null) {
            captureFailureScreenshot("RiskAssessment_Exit_DialogConfirmFailed");
            throw new IllegalStateException("Exit dialog confirm option did not respond to any tap. Visible descs: "
                    + visibleDescs());
        }
        ReportLogger.step("Exit dialog confirmed via: " + worked);
    }

    /** Waits until the node is present with non-empty bounds that did not move between two polls (no animation). */
    private boolean waitUntilExitSettled(By locator) {
        AtomicReference<Rectangle> previous = new AtomicReference<>();
        return waitUntil(() -> {
            WebElement node = topmost(locator);
            if (node == null) {
                previous.set(null);
                return false;
            }
            Rectangle now;
            try {
                now = node.getRect();
            } catch (StaleElementReferenceException staleNode) {
                previous.set(null);
                return false;
            }
            if (now.getWidth() <= 0 || now.getHeight() <= 0) {
                previous.set(null);
                return false;
            }
            Rectangle before = previous.getAndSet(now);
            return before != null && before.getX() == now.getX() && before.getY() == now.getY()
                    && before.getWidth() == now.getWidth() && before.getHeight() == now.getHeight()
                    && !isPresent(continueToAdviceButton);
        }, EXIT_SETTLE_WAIT);
    }

    /**
     * Tap ladder. The node is re-found right before every tap (no stale reference). Returns the label of the first
     * method after which {@code changed} became true, or null when no method changed the screen. A node that has
     * disappeared between attempts means the screen already changed: the caller verifies it, nothing more is tapped.
     */
    private String tapUntilChanged(Supplier<WebElement> finder, String label, BooleanSupplier changed) {
        boolean described = false;

        for (ExitTap tap : ExitTap.values()) {
            for (int attempt = 1; attempt <= 2; attempt++) {
                WebElement node = finder.get();
                if (node == null) {
                    ReportLogger.step(label + ": node no longer present before " + tap.label + "; not tapping again");
                    return "screen changed before " + tap.label;
                }
                try {
                    Rectangle rect = node.getRect();
                    if (!described) {
                        described = true;
                        describeExitNode(label, node, rect);
                    }
                    if (!performExitTap(tap, node, rect, label)) {
                        break;
                    }
                } catch (StaleElementReferenceException staleNode) {
                    ReportLogger.debug(label + ": node went stale before " + tap.label + " (attempt " + attempt + "); re-finding");
                    continue;
                }

                if (waitUntil(changed, EXIT_TAP_SETTLE)) {
                    return tap.label;
                }
                ReportLogger.step(label + ": " + tap.label + " had no effect within " + EXIT_TAP_SETTLE.toSeconds() + "s");
                break;
            }
        }
        return null;
    }

    /** Performs one tap; false when the method does not apply to this node (so the next one is tried). */
    private boolean performExitTap(ExitTap tap, WebElement node, Rectangle rect, String label) {
        guardExitTap(node, label);
        switch (tap) {
            case ELEMENT_CLICK -> {
                WebElement target = clickableTarget(node);
                guardExitTap(target, label);
                target.click();
                return true;
            }
            case W3C_CENTRE -> {
                w3cTap(rect.getX() + rect.getWidth() / 2, rect.getY() + rect.getHeight() / 2);
                return true;
            }
            case W3C_TEXT_START -> {
                Dimension window = driver.manage().window().getSize();
                if (rect.getWidth() < window.getWidth() * WIDE_NODE_SHARE) {
                    ReportLogger.debug(label + ": node is not a wide text block; skipping " + tap.label);
                    return false;
                }
                w3cTap(rect.getX() + (int) Math.round(rect.getWidth() * TEXT_START_SHARE),
                        rect.getY() + rect.getHeight() / 2);
                return true;
            }
            default -> throw new IllegalStateException("Unhandled exit tap " + tap);
        }
    }

    /** The node itself when it is clickable, otherwise its nearest clickable ancestor (when it is a sensible size). */
    private WebElement clickableTarget(WebElement node) {
        if (isClickable(node)) {
            return node;
        }
        WebElement ancestor = nearestClickableAncestor(node);
        if (ancestor == null) {
            return node;
        }
        Dimension window = driver.manage().window().getSize();
        if (ancestor.getRect().getHeight() > window.getHeight() * MAX_ANCESTOR_HEIGHT_SHARE) {
            ReportLogger.step("Clickable ancestor is a screen-sized container; clicking the node itself");
            return node;
        }
        return ancestor;
    }

    private WebElement nearestClickableAncestor(WebElement node) {
        try {
            // XPath is the only way to walk up the tree through UiAutomator2; last-resort locator, ancestor axis only.
            return node.findElement(By.xpath("./ancestor::*[@clickable='true'][1]"));
        } catch (NoSuchElementException noClickableAncestor) {
            return null;
        }
    }

    private boolean isClickable(WebElement node) {
        return "true".equalsIgnoreCase(node.getAttribute("clickable"));
    }

    /** Logs class, content-desc, clickable, rect (and the nearest clickable ancestor when the node is not clickable). */
    private void describeExitNode(String label, WebElement node, Rectangle rect) {
        ReportLogger.step(label + " node: class=" + node.getAttribute("class")
                + " | content-desc=" + TextNormalizer.clip(normalizeSpaces(node.getAttribute("content-desc")), 80)
                + " | clickable=" + node.getAttribute("clickable") + " | rect=" + rectText(rect));
        if (!isClickable(node)) {
            WebElement ancestor = nearestClickableAncestor(node);
            ReportLogger.step(label + " node is not clickable; nearest clickable ancestor: "
                    + (ancestor == null ? "none"
                    : "class=" + ancestor.getAttribute("class")
                    + " | content-desc=" + TextNormalizer.clip(normalizeSpaces(ancestor.getAttribute("content-desc")), 80)
                    + " | rect=" + rectText(ancestor.getRect())));
        }
    }

    private String rectText(Rectangle r) {
        return "[x=" + r.getX() + ",y=" + r.getY() + ",w=" + r.getWidth() + ",h=" + r.getHeight() + "]";
    }

    /** Refuses to tap controls that submit / save / advance the assessment (the node or its clickable target). */
    private void guardExitTap(WebElement node, String label) {
        guardAgainstForbiddenTap(node, label);
        String desc = normalizeSpaces(node.getAttribute("content-desc"));
        for (String forbidden : NEVER_TAP_ON_EXIT) {
            if (desc.equalsIgnoreCase(forbidden) || desc.toLowerCase().contains(forbidden.toLowerCase())) {
                throw new AssertionError("SAFETY GUARD: refusing to tap \"" + TextNormalizer.clip(desc, 80)
                        + "\" while exiting - it would submit or advance the assessment");
            }
        }
    }

    private void w3cTap(int x, int y) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence tap = new Sequence(finger, 0);
        tap.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y));
        tap.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        tap.addAction(new Pause(finger, Duration.ofMillis(80)));
        tap.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        driver.perform(Collections.singletonList(tap));
    }

    /** Last match in document order = topmost in z-order (a dialog's option sits above the screen behind it). */
    private WebElement topmost(By locator) {
        List<WebElement> matches = driver.findElements(locator);
        return matches.isEmpty() ? null : matches.get(matches.size() - 1);
    }

    /** Presence only: isDisplayed is avoided here because UiAutomator2 crashed on it earlier in this module. */
    private boolean isPresent(By locator) {
        return !driver.findElements(locator).isEmpty();
    }

    private boolean isExitDialogVisible() {
        return isPresent(AppiumBy.androidUIAutomator(TextNormalizer.descriptionMatchesSelector(DIALOG_DISMISS_REGEX)));
    }

    /** Positive destination anchor with the exited control gone: module detail (Update Assessment / View more) or Hub. */
    private boolean isExitDestinationVisible(By exited) {
        return !destinationAnchor(exited).isEmpty();
    }

    private String destinationAnchor(By exited) {
        if (isPresent(exited)) {
            return "";
        }
        if (isPresent(updateAssessmentButton)) {
            return "Update Assessment";
        }
        if (isPresent(viewMoreButton)) {
            return "View more";
        }
        if (isPresent(riskAssessmentMenu) || hubFlow().isHubVisible()) {
            return "Hub";
        }
        return "";
    }

    private String visibleDescs() {
        return TextNormalizer.clip(String.valueOf(DescSnapshot.descs(DescSnapshot.screen(driver))), 600);
    }

    /**
     * Bounded scroll-and-find through the shared AdvisorSheetFlow (max 6 swipes, fails naming the locator). The tile is
     * tapped by tapByLocator on the existing descriptionContains locator, so the tap behaviour is unchanged.
     */
    private void scrollToRiskAssessmentTile() {
        if (isElementVisible(riskAssessmentMenu)) {
            ReportLogger.step("Risk Assessment menu already visible");
            return;
        }

        AdvisorSheetFlow flow = hubFlow();
        if (flow.scrollToTile()) {
            return;
        }
        if (isElementVisible(riskAssessmentMenu)) {
            ReportLogger.step("Risk Assessment menu found by descriptionContains(\"" + RISK_TILE + "\") after "
                    + flow.swipesUsed() + " swipes; the exact accessibility id did not match (full content-desc needed)");
            return;
        }
        throw new IllegalStateException("Locator descriptionContains(\"" + RISK_TILE + "\") not found after "
                + flow.swipesUsed() + " swipes of the Hub ScrollView");
    }

    private AdvisorSheetFlow hubFlow() {
        if (hubFlow == null) {
            hubFlow = new AdvisorSheetFlow(driver, RISK_TILE);
        }
        return hubFlow;
    }

    /** Hub-only anchors (More, account entry, Open tiles, app settings), never the Hub tab icon that is on every screen. */
    private void ensureHubOpen() {
        AdvisorSheetFlow flow = hubFlow();
        if (waitUntil(flow::isHubVisible, ExecutionProfile.shortWait())) {
            ReportLogger.info("Verified: Hub is showing (Hub-only anchor)");
            return;
        }
        if (!flow.ensureOnHub()) {
            throw new IllegalStateException("Hub is not open after tapping the Hub tab: " + flow.describeScreen());
        }
    }

    /** Positive anchor of the module's landing screen: Begin or Update Assessment (the screen where back leaves the module). */
    private boolean isAtModuleRoot() {
        return isElementVisible(updateAssessmentButton) || isElementVisible(beginButton);
    }

    private boolean isLandingAnchorVisible() {
        return isElementVisible(beginButton) || isElementVisible(updateAssessmentButton)
                || isElementVisible(viewMoreButton);
    }

    /** Explicit wait for a condition; false on timeout (the caller checks the state). */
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

    private void scrollToUpdateAssessmentIfNeeded() {
        if (isElementVisible(updateAssessmentButton)) {
            return;
        }

        for (int i = 0; i < 5; i++) {
            swipeUpW3C();
            waitUntil(() -> isElementVisible(updateAssessmentButton), SWIPE_SETTLE);

            if (isElementVisible(updateAssessmentButton)) {
                return;
            }
        }
    }

    private void scrollDownToConfirmationIfNeeded() {
        if (isElementVisible(confirmationCheckbox) || isElementVisible(continueToAdviceButton)) {
            return;
        }

        for (int i = 0; i < 5; i++) {
            swipeUpW3C();
            waitUntil(() -> isElementVisible(confirmationCheckbox) || isElementVisible(continueToAdviceButton), SWIPE_SETTLE);

            if (isElementVisible(confirmationCheckbox) || isElementVisible(continueToAdviceButton)) {
                return;
            }
        }
    }

    private WebElement waitForPresent(By locator, int timeoutSeconds) {
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(timeoutSeconds));
        return wait.until(ExpectedConditions.presenceOfElementLocated(locator));
    }

    private void tapByLocator(By locator, String elementName) {
        RuntimeException lastError = null;

        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                ReportLogger.debug("Trying to tap " + elementName + " | attempt: " + attempt);

                /*
                 * Important:
                 * Do NOT call element.isDisplayed() here.
                 * UiAutomator2 crashed earlier during isElementDisplayed.
                 * We use presence + rectangle coordinate tap instead.
                 */
                WebElement element = waitForPresent(locator, 15);
                guardAgainstForbiddenTap(element, elementName);

                Rectangle rect = element.getRect();

                int x = rect.getX() + (rect.getWidth() / 2);
                int y = rect.getY() + (rect.getHeight() / 2);

                tapByCoordinates(x, y);

                ReportLogger.step(elementName + " clicked");
                return;

            } catch (Exception e) {
                lastError = new RuntimeException(
                        "Failed to tap " + elementName + " on attempt " + attempt + ": " + cleanError(e.getMessage()),
                        e
                );

                ReportLogger.debug(lastError.getMessage());

                if (isUiAutomatorCrashed(e)) {
                    throw new RuntimeException(
                            "UiAutomator2/Appium connection crashed while tapping "
                                    + elementName
                                    + ". Restart Appium/emulator session before continuing. Root error: "
                                    + cleanError(e.getMessage()),
                            e
                    );
                }

            }
        }

        throw lastError;
    }

    private void tapByCoordinates(int x, int y) {
        Map<String, Object> params = new HashMap<>();
        params.put("x", x);
        params.put("y", y);

        driver.executeScript("mobile: clickGesture", params);
    }

    /** Refuses to tap invest/buy/sell/cancel/delete style actions (exact match, ignoring case) the tests never need. */
    private void guardAgainstForbiddenTap(WebElement element, String label) {
        String desc = "";
        String text = "";
        if (element != null) {
            try {
                desc = normalizeSpaces(element.getAttribute("content-desc"));
                text = normalizeSpaces(element.getText());
            } catch (StaleElementReferenceException staleNode) {
                // The tap that follows fails on the same stale node; there is nothing to guard here.
            }
        }
        String cleanLabel = normalizeSpaces(label);

        for (String forbidden : NEVER_TAP) {
            if (forbidden.equalsIgnoreCase(desc) || forbidden.equalsIgnoreCase(text) || forbidden.equalsIgnoreCase(cleanLabel)) {
                throw new AssertionError("SAFETY GUARD: refusing to tap \"" + forbidden
                        + "\" - it is a transaction/irreversible action and the Risk Assessment tests never need it");
            }
        }
    }

    private String normalizeSpaces(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    private void tapElementCenter(WebElement element) {
        guardAgainstForbiddenTap(element, null);
        try {
            Rectangle rect = element.getRect();

            int x = rect.getX() + (rect.getWidth() / 2);
            int y = rect.getY() + (rect.getHeight() / 2);

            tapByCoordinates(x, y);

        } catch (Exception e) {
            try {
                element.click();
            } catch (Exception clickError) {
                throw new RuntimeException("Failed to tap element center: " + cleanError(clickError.getMessage()), clickError);
            }
        }
    }

    private void clearInput(WebElement input) {
        try {
            input.clear();
        } catch (Exception e) {
            ReportLogger.debug("Normal clear failed. Trying DEL fallback: " + cleanError(e.getMessage()));

            try {
                input.click();

                for (int i = 0; i < 20; i++) {
                    driver.pressKey(new KeyEvent(AndroidKey.DEL));
                }
            } catch (Exception deleteError) {
                ReportLogger.debug("DEL clear fallback skipped: " + cleanError(deleteError.getMessage()));
            }
        }
    }

    private void closeKeyboard() {
        try {
            driver.pressKey(new KeyEvent(AndroidKey.ENTER));
            // The Continue button sits under the keyboard: tapping by coordinates before it is gone hits a key.
            waitUntil(() -> !driver.isKeyboardShown(), ExecutionProfile.shortWait());
        } catch (Exception e) {
            ReportLogger.debug("Keyboard close skipped: " + cleanError(e.getMessage()));
        }
    }

    /**
     * Presence check. UiAutomator2 only returns nodes that are on screen, and element.isDisplayed() crashed the session
     * earlier in this module, so this never calls it (same behaviour as {@link #isPresent}).
     */
    private boolean isElementVisible(By locator) {
        return isPresent(locator);
    }

    private boolean pageContains(String text) {
        String source = driver.getPageSource();
        return source != null && source.contains(text);
    }

    private void swipeUpW3C() {
        try {
            PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
            Sequence swipe = new Sequence(finger, 1);

            swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), 540, 1600));
            swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
            swipe.addAction(finger.createPointerMove(Duration.ofMillis(650), PointerInput.Origin.viewport(), 540, 650));
            swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

            driver.perform(Collections.singletonList(swipe));

        } catch (Exception e) {
            throw new RuntimeException("W3C swipe up failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void captureFailureScreenshot(String name) {
        try {
            if (isDriverSessionBroken()) {
                ReportLogger.step("Skipping screenshot because Appium/UiAutomator2 session is broken: " + name);
                return;
            }

            String screenshotPath = ScreenshotUtils.captureScreenshot(driver, name);

            if (screenshotPath != null && ExtentTestManager.getTest() != null) {
                ExtentTestManager.getTest().addScreenCaptureFromPath(screenshotPath);
                ReportLogger.step("Failure screenshot captured: " + name);
            }
        } catch (Exception e) {
            ReportLogger.step("Could not capture failure screenshot: " + cleanError(e.getMessage()));
        }
    }

    private boolean isDriverSessionBroken() {
        return driver == null || driver.getSessionId() == null;
    }

    private boolean isUiAutomatorCrashed(Exception e) {
        String message = e.getMessage();

        if (message == null) {
            return false;
        }

        return message.contains("socket hang up")
                || message.contains("instrumentation process is not running")
                || message.contains("UiAutomator2 server")
                || message.contains("cannot be proxied");
    }

    private String cleanError(String message) {
        if (message == null) {
            return "";
        }

        int buildInfoIndex = message.indexOf("Build info:");
        if (buildInfoIndex > 0) {
            return message.substring(0, buildInfoIndex).trim();
        }

        int driverInfoIndex = message.indexOf("Driver info:");
        if (driverInfoIndex > 0) {
            return message.substring(0, driverInfoIndex).trim();
        }

        int capabilitiesIndex = message.indexOf("Capabilities");
        if (capabilitiesIndex > 0) {
            return message.substring(0, capabilitiesIndex).trim();
        }

        return message.trim();
    }

    /** Continue is enabled once an option is selected; a node without the attribute counts as enabled. */
    private boolean isContinueEnabled() {
        List<WebElement> nodes = driver.findElements(continueButton);
        if (nodes.isEmpty()) {
            return false;
        }
        String enabled = nodes.get(0).getAttribute("enabled");
        return enabled == null || "true".equalsIgnoreCase(enabled);
    }
}
