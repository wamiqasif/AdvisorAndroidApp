package com.valueresearch.tests;

import com.aventstack.extentreports.Status;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.RiskAssessmentPage;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.DriverManager;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ReportLogger;
import org.openqa.selenium.WebDriverException;
import org.testng.Assert;
import org.testng.ITestResult;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.util.Locale;

/**
 * VRSA Risk Assessment automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * Driver health is handled per case, never with a sticky flag: every case starts by creating its Extent node,
 * replaying any deferred setup/teardown failure, probing the driver and, when it is unhealthy, running the
 * existing recovery (DriverManager.getDriver + AdvisorAccountSession) once. Only a driver that is still
 * unhealthy after that recovery skips THAT case, with the root cause in the skip message.
 */
public class RiskAssessmentTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private AdvisorAccountSession accountSession;
    private AuthHelper.LoginMethod loginMethod = AuthHelper.LoginMethod.PASSWORD;

    /**
     * Failure captured by @BeforeMethod. Throwing from a configuration method makes TestNG skip every remaining
     * case, so it is stored here and handled by the next case right after its Extent node exists.
     */
    private Throwable deferredSetupFailure;

    /** Same for @AfterMethod: logged (and recovered from, if infrastructure) at the start of the next case. */
    private Throwable deferredTeardownFailure;

    /**
     * Last infrastructure failure, replayed into the next case's Extent node. The retry analyzer in
     * ExtentTestListener deletes the Extent entry of a failed attempt it retries, so without this replay the
     * root cause of that attempt would not appear anywhere in the report.
     */
    private String pendingInfrastructureNote;

    /** Most recent throwable already written to the report by recordInfrastructureFailure (avoids duplicates). */
    private Throwable lastRecordedFailure;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        accountSession = null;
        deferredSetupFailure = null;
        deferredTeardownFailure = null;
        pendingInfrastructureNote = null;
        lastRecordedFailure = null;
    }

    /**
     * BaseTest's hook throws (a TestNG configuration failure that skips the rest of the class) when the driver
     * cannot be created. It now runs inside {@link #prepareRiskAccount} so that failure can be deferred instead.
     * Re-declared here only so TestNG does not run the throwing version.
     */
    @Override
    @BeforeMethod(alwaysRun = true)
    public void ensureHealthyDriverBeforeEveryTest() {
        // Intentionally empty: see prepareRiskAccount.
    }

    /**
     * Revalidates/recovers the driver (BaseTest logic), verifies the regression account once per driver session,
     * completes the app PIN/biometric screen and logs in with password when required. Ends on Hub; every case
     * opens Risk Assessment from Hub. Never throws: a failure is stored and reported by the next case.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void prepareRiskAccount(@Optional("PASSWORD") String loginMethodName) {
        deferredSetupFailure = null;
        try {
            try {
                loginMethod = AuthHelper.LoginMethod.valueOf(loginMethodName.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD", invalid);
            }
            super.ensureHealthyDriverBeforeEveryTest();
            prepareAccount();
        } catch (RuntimeException | AssertionError failure) {
            deferredSetupFailure = failure;
            if (isInfrastructureFailure(failure)) {
                recordInfrastructureFailure("@BeforeMethod", failure);
            } else {
                ReportLogger.debug("Risk Assessment account setup failed; the next case reports it: "
                        + describeThrowable(failure));
            }
        }
    }

    /**
     * Notes an infrastructure failure that ended a case (including one thrown outside the case body) so that it is
     * logged with its full class and message before the next case recovers the driver. Never throws.
     */
    @AfterMethod(alwaysRun = true)
    public void checkDriverAfterCase(ITestResult result) {
        try {
            Throwable failure = result == null ? null : result.getThrowable();
            if (failure == null || failure instanceof SkipException || isAlreadyRecorded(failure)) {
                return;
            }
            if (isInfrastructureFailure(failure)) {
                recordInfrastructureFailure("@AfterMethod (" + result.getName() + ")", failure);
            }
        } catch (RuntimeException | AssertionError failure) {
            deferredTeardownFailure = failure;
            ReportLogger.debug("Risk Assessment post-case check failed; the next case reports it: "
                    + describeThrowable(failure));
        }
    }

    /** Verifies the account for the current driver session (re-using the verified one when it is still valid). */
    private void prepareAccount() {
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
        }
        try {
            try {
                accountSession.prepare(MODULE_ACCOUNT, loginMethod);
            } catch (IllegalStateException lateSecurityPrompt) {
                // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
                if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                    throw lateSecurityPrompt;
                }
                ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
                accountSession.invalidate();
                accountSession.prepare(MODULE_ACCOUNT, loginMethod);
            }
        } catch (RuntimeException | AssertionError failure) {
            accountSession.invalidate();
            throw failure;
        } finally {
            accountSession.restoreTimingSettings();
        }
    }

    @DataProvider(name = "riskAssessmentPrdCases")
    public Object[][] riskAssessmentPrdCases() {
        return new Object[][]{

                {
                        "RA_POS_001",
                        "Moderate investor complete flow",
                        "Positive",
                        "P0",
                        "22",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "75% to 90%",
                        "Retirement",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_POS_002",
                        "Conservative investor low-risk flow",
                        "Positive",
                        "P0",
                        "55",
                        "Less than ₹5 lakh",
                        "Less than ₹5 lakh",
                        "Nothing — I have no loans",
                        "Less than 75%",
                        "Retirement",
                        "Keeping my money safe, even if returns are low",
                        "Withdraw the full ₹70,000 to stop further losses",
                        1.5,
                        "Conservative"
                },

                {
                        "RA_POS_003",
                        "Aggressive investor high-risk flow",
                        "Positive",
                        "P0",
                        "28",
                        "More than ₹1 crore",
                        "More than ₹1 crore",
                        "Nothing — I have no loans",
                        "Less than 75%",
                        "Long-term wealth",
                        "High returns, even when values swing sharply",
                        "Stay invested and continue my SIPs",
                        3.0,
                        "Aggressive"
                },

                {
                        "RA_SCORE_001",
                        "Score up to 1.30 maps to Conservative",
                        "Boundary",
                        "P0",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "More than 90%",
                        "Retirement",
                        "Keeping my money safe, even if returns are low",
                        "Withdraw the full ₹70,000 to stop further losses",
                        1.0,
                        "Conservative"
                },

                {
                        "RA_SCORE_002",
                        "Score 1.375 with age 55 maps to Conservative",
                        "Boundary",
                        "P0",
                        "55",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "More than 90%",
                        "Retirement",
                        "Keeping my money safe, even if returns are low",
                        "Withdraw ₹35,000 and leave the rest invested",
                        1.375,
                        "Conservative"
                },

                {
                        "RA_SCORE_003",
                        "Score 1.375 with age 50 maps to Moderate",
                        "Boundary",
                        "P0",
                        "50",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "More than 90%",
                        "Retirement",
                        "Keeping my money safe, even if returns are low",
                        "Withdraw ₹35,000 and leave the rest invested",
                        1.375,
                        "Moderate"
                },

                {
                        "RA_SCORE_004",
                        "Score 2.0 maps to Moderate for any age",
                        "Boundary",
                        "P0",
                        "22",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "75% to 90%",
                        "Retirement",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_SCORE_005",
                        "Score 2.4375 with age 40 maps to Moderate",
                        "Boundary",
                        "P0",
                        "40",
                        "₹10 lakh to ₹25 lakh",
                        "₹25 lakh to ₹1 crore",
                        "Less than ₹5 lakh",
                        "Less than 75%",
                        "Buying a home",
                        "Steady returns, with some ups and downs",
                        "Stay invested, but stop new SIPs",
                        2.4375,
                        "Moderate"
                },

                {
                        "RA_SCORE_006",
                        "Score 2.4375 with age 39 maps to Aggressive",
                        "Boundary",
                        "P0",
                        "39",
                        "₹10 lakh to ₹25 lakh",
                        "₹25 lakh to ₹1 crore",
                        "Less than ₹5 lakh",
                        "Less than 75%",
                        "Buying a home",
                        "Steady returns, with some ups and downs",
                        "Stay invested, but stop new SIPs",
                        2.4375,
                        "Aggressive"
                },

                {
                        "RA_SCORE_007",
                        "Score above 2.70 maps to Aggressive",
                        "Boundary",
                        "P0",
                        "60",
                        "More than ₹1 crore",
                        "More than ₹1 crore",
                        "Nothing — I have no loans",
                        "Less than 75%",
                        "Long-term wealth",
                        "High returns, even when values swing sharply",
                        "Stay invested and continue my SIPs",
                        3.0,
                        "Aggressive"
                },

                {
                        "RA_SCORE_008",
                        "Income savings borrowings and goals do not affect risk score",
                        "Regression",
                        "P0",
                        "22",
                        "More than ₹1 crore",
                        "More than ₹1 crore",
                        "More than ₹1 crore",
                        "75% to 90%",
                        "Long-term wealth",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_GOAL_001",
                        "Investor Account goal Retirement selectable",
                        "Positive",
                        "P1",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "75% to 90%",
                        "Retirement",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_GOAL_002",
                        "Investor Account goal Buying a home selectable",
                        "Positive",
                        "P1",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "75% to 90%",
                        "Buying a home",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_GOAL_003",
                        "Investor Account goal Major life event selectable",
                        "Positive",
                        "P1",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "75% to 90%",
                        "Major life event",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_GOAL_004",
                        "Investor Account goal Long-term wealth selectable",
                        "Positive",
                        "P1",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "75% to 90%",
                        "Long-term wealth",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                },

                {
                        "RA_GOAL_005",
                        "Investor Account goal Children selectable",
                        "Positive",
                        "P1",
                        "30",
                        "₹5 lakh to ₹10 lakh",
                        "₹10 lakh to ₹25 lakh",
                        "Less than ₹5 lakh",
                        "75% to 90%",
                        "Children",
                        "Steady returns, with some ups and downs",
                        "Withdraw ₹35,000 and leave the rest invested",
                        2.0,
                        "Moderate"
                }
        };
    }

    @Test(dataProvider = "riskAssessmentPrdCases", groups = {"risk-assessment", "regression"})
    public void runRiskAssessmentPrdAutomationCases(
            String caseId,
            String title,
            String scenarioType,
            String priority,
            String age,
            String annualIncomeRange,
            String savingsRange,
            String loanRange,
            String essentialExpenseRange,
            String goal,
            String investmentPreference,
            String marketCrashReaction,
            double expectedScoreFromPrd,
            String expectedRiskProfile
    ) {
        runRiskAssessmentCase(
                caseId,
                title,
                scenarioType,
                priority,
                age,
                annualIncomeRange,
                savingsRange,
                loanRange,
                essentialExpenseRange,
                goal,
                investmentPreference,
                marketCrashReaction,
                expectedScoreFromPrd,
                expectedRiskProfile
        );
    }

    private void runRiskAssessmentCase(
            String caseId,
            String title,
            String scenarioType,
            String priority,
            String age,
            String annualIncomeRange,
            String savingsRange,
            String loanRange,
            String essentialExpenseRange,
            String goal,
            String investmentPreference,
            String marketCrashReaction,
            double expectedScoreFromPrd,
            String expectedRiskProfile
    ) {
        // The Extent node comes first so that every outcome below (skip, setup failure, case failure) is reported
        // under "<caseId> - <title>" and never under the TestNG method name.
        ExtentTestManager.setTest(ExtentManager.getExtentReports().createTest(caseId + " - " + title));

        boolean forceRecovery = replayDeferredState(caseId);
        ensureDriverHealthyOrSkip(caseId, forceRecovery);

        try {
            double calculatedScore = calculateExpectedScoreFromPrd(
                    essentialExpenseRange,
                    investmentPreference,
                    marketCrashReaction
            );

            String calculatedProfile = calculateExpectedProfileFromPrd(
                    calculatedScore,
                    Integer.parseInt(age)
            );

            Assert.assertEquals(
                    calculatedScore,
                    expectedScoreFromPrd,
                    0.0001,
                    "Internal test data score mismatch for " + caseId
            );

            Assert.assertEquals(
                    calculatedProfile,
                    expectedRiskProfile,
                    "Internal test data expected profile mismatch for " + caseId
            );

            ExtentTestManager.getTest().log(
                    Status.INFO,
                    "<b>Module:</b> Risk Assessment<br>"
                            + "<b>Case ID:</b> " + caseId + "<br>"
                            + "<b>Scenario Type:</b> " + scenarioType + "<br>"
                            + "<b>Priority:</b> " + priority + "<br>"
                            + "<b>Automation Candidate:</b> Yes<br>"
                            + "<b>Scenario:</b> " + title + "<br>"
                            + "<b>Age:</b> " + age + "<br>"
                            + "<b>Annual Income:</b> " + annualIncomeRange + "<br>"
                            + "<b>Savings:</b> " + savingsRange + "<br>"
                            + "<b>Borrowings:</b> " + loanRange + "<br>"
                            + "<b>Essentials:</b> " + essentialExpenseRange + "<br>"
                            + "<b>Goal:</b> " + goal + "<br>"
                            + "<b>Investment Priority:</b> " + investmentPreference + "<br>"
                            + "<b>Drawdown Reaction:</b> " + marketCrashReaction + "<br>"
                            + "<b>Expected PRD Score:</b> " + calculatedScore + "<br>"
                            + "<b>Expected Risk Profile:</b> " + expectedRiskProfile
            );

            ReportLogger.step("Starting test case: " + caseId + " - " + title);
            ReportLogger.step("Scenario Type: " + scenarioType + " | Priority: " + priority);
            ReportLogger.step("Expected PRD Score: " + calculatedScore);
            ReportLogger.step("Expected PRD Risk Profile: " + expectedRiskProfile);

            RiskAssessmentPage riskAssessmentPage = new RiskAssessmentPage(driver);

            ReportLogger.step("Opening Risk Assessment from Hub");
            riskAssessmentPage.openRiskAssessmentFromHub();

            riskAssessmentPage.completeRiskAssessmentFlow(
                    age,
                    annualIncomeRange,
                    savingsRange,
                    loanRange,
                    essentialExpenseRange,
                    goal,
                    investmentPreference,
                    marketCrashReaction,
                    expectedRiskProfile
            );

            ReportLogger.pass(caseId + " - " + title + " completed successfully");

        } catch (AssertionError e) {
            ReportLogger.fail(caseId + " failed: " + e.getMessage());
            throw e;

        } catch (SkipException e) {
            throw e;

        } catch (Exception e) {
            String cleanMessage = cleanError(e.getMessage());

            ReportLogger.fail(caseId + " failed: " + cleanMessage);

            if (isInfrastructureFailure(e)) {
                recordInfrastructureFailure(caseId, e);
                ReportLogger.fail("Infrastructure failure in " + caseId + ". The next case health-checks the driver "
                        + "and runs the existing recovery once; no case is skipped because of this failure.");
            }

            throw new RuntimeException(caseId + " failed: " + cleanMessage, e);
        }
    }

    private double calculateExpectedScoreFromPrd(
            String essentialExpenseRange,
            String investmentPreference,
            String marketCrashReaction
    ) {
        double essentialsScore = getEssentialsScore(essentialExpenseRange);
        double priorityScore = getInvestmentPriorityScore(investmentPreference);
        double drawdownScore = getDrawdownScore(marketCrashReaction);

        return (0.25 * essentialsScore)
                + (0.375 * priorityScore)
                + (0.375 * drawdownScore);
    }

    private String calculateExpectedProfileFromPrd(double score, int age) {
        if (score <= 1.30) {
            return "Conservative";
        }

        if (score > 1.30 && score <= 1.70) {
            if (age > 50) {
                return "Conservative";
            }
            return "Moderate";
        }

        if (score > 1.70 && score <= 2.30) {
            return "Moderate";
        }

        if (score > 2.30 && score <= 2.70) {
            if (age >= 40) {
                return "Moderate";
            }
            return "Aggressive";
        }

        return "Aggressive";
    }

    private double getEssentialsScore(String essentialExpenseRange) {
        if ("Less than 75%".equals(essentialExpenseRange)) {
            return 3.0;
        }

        if ("75% to 90%".equals(essentialExpenseRange)) {
            return 2.0;
        }

        if ("More than 90%".equals(essentialExpenseRange)) {
            return 1.0;
        }

        throw new IllegalArgumentException("Unsupported essentials option: " + essentialExpenseRange);
    }

    private double getInvestmentPriorityScore(String investmentPreference) {
        if ("Keeping my money safe, even if returns are low".equals(investmentPreference)) {
            return 1.0;
        }

        if ("Steady returns, with some ups and downs".equals(investmentPreference)) {
            return 2.0;
        }

        if ("High returns, even when values swing sharply".equals(investmentPreference)) {
            return 3.0;
        }

        throw new IllegalArgumentException("Unsupported investment priority option: " + investmentPreference);
    }

    private double getDrawdownScore(String marketCrashReaction) {
        if ("Withdraw the full ₹70,000 to stop further losses".equals(marketCrashReaction)) {
            return 1.0;
        }

        if ("Withdraw ₹35,000 and leave the rest invested".equals(marketCrashReaction)) {
            return 2.0;
        }

        if ("Stay invested, but stop new SIPs".equals(marketCrashReaction)) {
            return 2.5;
        }

        if ("Stay invested and continue my SIPs".equals(marketCrashReaction)) {
            return 3.0;
        }

        throw new IllegalArgumentException("Unsupported drawdown option: " + marketCrashReaction);
    }

    // ---- per-case driver health, deferred setup/teardown failures, infrastructure failure reporting ------------

    /**
     * Writes the deferred @BeforeMethod / @AfterMethod failures and the previous infrastructure failure into this
     * case's Extent node. A setup failure that is not an infrastructure failure fails this case (the next case's
     * @BeforeMethod prepares the account again). Returns true when the driver must be recovered before the case.
     */
    private boolean replayDeferredState(String caseId) {
        boolean recover = false;

        if (pendingInfrastructureNote != null) {
            ReportLogger.fail("Previous infrastructure failure: " + pendingInfrastructureNote);
            pendingInfrastructureNote = null;
        }

        Throwable teardown = deferredTeardownFailure;
        deferredTeardownFailure = null;
        if (teardown != null) {
            ReportLogger.fail("Post-case check of the previous case failed: " + describeThrowable(teardown));
            recover |= isInfrastructureFailure(teardown);
        }

        Throwable setup = deferredSetupFailure;
        deferredSetupFailure = null;
        if (setup != null) {
            ReportLogger.fail("Setup before " + caseId + " failed: " + describeThrowable(setup));
            if (!isInfrastructureFailure(setup)) {
                throw new AssertionError(caseId + " blocked by account/session setup failure: "
                        + ReportLogger.summary(setup), setup);
            }
            recover = true;
        }
        return recover;
    }

    /**
     * Lightweight health probe at the start of every case. An unhealthy driver (or a setup/teardown infrastructure
     * failure) triggers the EXISTING recovery once: DriverManager.getDriver() discards the stale session and
     * recreates it, then the account is prepared again. Only a driver that is still unhealthy afterwards skips THIS
     * case, with the root cause in the message.
     */
    private void ensureDriverHealthyOrSkip(String caseId, boolean forceRecovery) {
        String problem = driverProblem();
        if (problem == null && !forceRecovery) {
            return;
        }
        String reason = problem != null ? problem : "setup/teardown reported an infrastructure failure";
        ReportLogger.fail(caseId + ": driver needs recovery before the case: " + reason);
        ReportLogger.step("Running the existing driver recovery once (DriverManager.getDriver + account preparation)");

        try {
            driver = DriverManager.getDriver();
            accountSession = null;
            prepareAccount();
        } catch (RuntimeException | AssertionError recoveryFailure) {
            recordInfrastructureFailure(caseId + " driver recovery", recoveryFailure);
            throw new SkipException(caseId + " skipped: driver was unhealthy (" + reason
                    + ") and the one recovery failed: " + describeThrowable(recoveryFailure), recoveryFailure);
        }

        String stillBroken = driverProblem();
        if (stillBroken != null) {
            throw new SkipException(caseId + " skipped: driver still unhealthy after the one recovery: " + stillBroken);
        }
        ReportLogger.pass("Driver recovered; continuing with " + caseId);
    }

    /** Null when healthy, otherwise the root cause. Uses the Appium command timeout; no sleeps. */
    private String driverProblem() {
        if (driver == null) {
            return "AndroidDriver is null";
        }
        if (driver.getSessionId() == null) {
            return "AndroidDriver has no Appium session";
        }
        try {
            driver.getCurrentPackage();
        } catch (WebDriverException unresponsive) {
            return describeThrowable(unresponsive);
        }
        return DriverManager.isDriverHealthy() ? null
                : "DriverManager health check failed (device offline or UiAutomator2 not responding)";
    }

    /** Logs the full class and message to the report and console, and keeps it for the next case's Extent node. */
    private void recordInfrastructureFailure(String where, Throwable failure) {
        String detail = describeThrowable(failure);
        ReportLogger.fail("Infrastructure failure (" + where + "): " + detail);
        pendingInfrastructureNote = where + ": " + detail;
        lastRecordedFailure = failure;
    }

    private boolean isAlreadyRecorded(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current == lastRecordedFailure) {
                return true;
            }
        }
        return false;
    }

    private boolean isInfrastructureFailure(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null && (message.contains("socket hang up")
                    || message.contains("instrumentation process is not running")
                    || message.contains("UiAutomator2 server")
                    || message.contains("cannot be proxied")
                    || message.contains("Appium connection crashed"))) {
                return true;
            }
        }
        return DriverManager.isInfrastructureFailure(failure);
    }

    /** Fully qualified class and message of the throwable and its causes (at most 6 levels). */
    private String describeThrowable(Throwable failure) {
        StringBuilder text = new StringBuilder();
        int depth = 0;
        for (Throwable current = failure; current != null && depth < 6; current = current.getCause(), depth++) {
            if (depth > 0) {
                text.append(" <- caused by ");
            }
            text.append(current.getClass().getName()).append(": ").append(cleanError(current.getMessage()));
        }
        return text.toString();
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
}