package com.valueresearch.tests;

import com.aventstack.extentreports.Status;
import com.valueresearch.base.BaseTest;
import com.valueresearch.pages.ManageSipSwpPage;
import com.valueresearch.utils.AdvisorAccountSession;
import com.valueresearch.utils.AuthHelper;
import com.valueresearch.utils.ExtentManager;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.ModuleScreenKeeper;
import com.valueresearch.utils.ReportLogger;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * VRSA Manage SIP/SWP automation.
 *
 * Account: REGRESSION (testEmailRegression / testEmailPassRegression), logged in with the suite
 * loginMethod (default PASSWORD) and the configured appPin. Credentials come only from config.properties
 * via AuthHelper.
 *
 * MSS_001 opens the module from Hub and the dependent cases continue on the screen the previous case left
 * open. Whenever the account session is re-prepared and the module is no longer open (relaunch/recovery),
 * the next case re-opens Manage SIP/SWP from Hub instead of assuming it is still open.
 */
public class ManageSipSwpTest extends BaseTest {

    private static final AuthHelper.Account MODULE_ACCOUNT = AuthHelper.Account.REGRESSION;

    private final ModuleScreenKeeper manageSipSwpScreen =
            new ModuleScreenKeeper(() -> new ManageSipSwpPage(driver).isModuleScreenVisible());

    private AdvisorAccountSession accountSession;
    private ManageSipSwpPage manageSipSwpPage;

    /** Investor for the SIP-data cases (config key sipTestInvestorName). */
    private String sipTestInvestor;

    /** Set when set-up could not reach the module; the case then fails with this message instead of cascading skips. */
    private String setupFailure;

    @BeforeClass(alwaysRun = true)
    public void resetAccountSession() {
        sipTestInvestor = ManageSipSwpPage.configuredInvestor();
        accountSession = null;
        manageSipSwpScreen.markClosed();
    }

    /**
     * Prepares the regression account and the Manage SIP/SWP screen for each case. A failure here is recorded and
     * reported by the case itself (see startExtentCase) so one broken set-up never skips the cases after it.
     */
    @BeforeMethod(alwaysRun = true)
    @Parameters("loginMethod")
    public void setUpManageSipSwpPage(Method testMethod, @Optional("PASSWORD") String loginMethod) {
        manageSipSwpPage = null;
        setupFailure = null;
        AuthHelper.LoginMethod selectedMethod;
        try {
            selectedMethod = AuthHelper.LoginMethod.valueOf(loginMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Suite loginMethod must be OTP or PASSWORD");
        }
        if (accountSession == null || !accountSession.isForDriver(driver)) {
            accountSession = new AdvisorAccountSession(driver);
            manageSipSwpScreen.markClosed();
        }

        ManageSipSwpPage page = new ManageSipSwpPage(driver);
        manageSipSwpPage = page;
        try {
            restoreModuleScreenLeftByPreviousCase(page);
            prepareAccountSession(selectedMethod);
            if (!manageSipSwpScreen.wasKeptByLastPrepare()) {
                // prepare() ended on Hub: the module is closed. MSS_001 opens it itself; later cases re-open it here.
                manageSipSwpScreen.markClosed();
                if (!testMethod.getName().startsWith("MSS_001_")) {
                    page.openManageSipSwpFromHub();
                    manageSipSwpScreen.markOpened();
                }
            }
        } catch (RuntimeException | AssertionError failure) {
            // A set-up failure must fail this one case, not skip the rest of the class (TestNG skips after a failed
            // configuration method). The next case starts from a fresh session check.
            accountSession.invalidate();
            manageSipSwpScreen.markClosed();
            setupFailure = "Set-up before " + testMethod.getName() + " could not reach Manage SIP/SWP: "
                    + failure.getClass().getSimpleName() + ": " + failure.getMessage();
            ReportLogger.info(setupFailure);
        } finally {
            accountSession.restoreTimingSettings();
        }
    }

    /**
     * The previous case may have left the module on a deeper screen. One back with a wait, then the Hub tile, then an
     * app restart (see {@link ManageSipSwpPage#restoreListingForSetUp()}), so prepare() never has to unwind it.
     */
    private void restoreModuleScreenLeftByPreviousCase(ManageSipSwpPage page) {
        if (!manageSipSwpScreen.isOpened() || page.isModuleScreenVisible()) {
            return;
        }
        if (!page.restoreListingForSetUp()) {
            // The app was restarted: prepare() handles the PIN and ends on Hub, then the module is reopened.
            manageSipSwpScreen.markClosed();
        }
    }

    /**
     * Verifies the regression account once per driver session, completes the app PIN/biometric screen
     * and logs in with password when required. The current Manage SIP/SWP screen is kept only when the
     * verified session is still inside the module; otherwise the module is re-opened from Hub.
     */
    private void prepareAccountSession(AuthHelper.LoginMethod selectedMethod) {
        try {
            manageSipSwpScreen.beginPrepare();
            accountSession.prepare(MODULE_ACCOUNT, selectedMethod, manageSipSwpScreen::shouldKeepScreen);
        } catch (IllegalStateException lateSecurityPrompt) {
            // After a driver recovery the PIN/biometric screen can appear late; prepare once more.
            if (!String.valueOf(lateSecurityPrompt.getMessage()).contains("authentication screen")) {
                throw lateSecurityPrompt;
            }
            ReportLogger.info("Security screen appeared late after app relaunch; preparing the account once more");
            accountSession.invalidate();
            manageSipSwpScreen.markClosed();
            manageSipSwpScreen.beginPrepare();
            accountSession.prepare(MODULE_ACCOUNT, selectedMethod, manageSipSwpScreen::shouldKeepScreen);
        } finally {
            accountSession.restoreTimingSettings();
        }
    }

    @Test(priority = 1, description = "Open Manage SIP/SWP module from Hub")
    public void MSS_001_OpenManageSipSwpFromHub() {
        startExtentCase(
                "MSS_001",
                "Open Manage SIP/SWP from Hub",
                "Open Hub, tap Manage SIP/SWP, and verify Your SIPs/SWPs page opens"
        );

        ReportLogger.step("Validation: Open Hub, tap Manage SIP/SWP, and verify Your SIPs/SWPs page opens");
        ReportLogger.step("Starting test case: MSS_001 - Open Manage SIP/SWP from Hub");

        runFirstAvailablePageMethod(
                "Open Manage SIP/SWP from Hub",
                method("openManageSipSwpFromHub")
        );
        manageSipSwpScreen.markOpened();

        ReportLogger.pass("MSS_001 - Manage SIP/SWP opened successfully");
        markExtentCasePassed("MSS_001", "Open Manage SIP/SWP from Hub");
    }

    @Test(
            priority = 2,
            dependsOnMethods = "MSS_001_OpenManageSipSwpFromHub",
            description = "Verify Your SIPs/SWPs listing page"
    )
    public void MSS_002_VerifySipSwpListingPage() {
        startExtentCase(
                "MSS_002",
                "Verify SIP/SWP listing page",
                "Validate Your SIPs/SWPs title, SIP/SWP tabs, investor dropdown and listing/empty-state data"
        );

        ReportLogger.step("Validation: Validate Your SIPs/SWPs title, SIP/SWP tabs, investor dropdown and listing/empty-state data");
        ReportLogger.step("Starting test case: MSS_002 - Verify SIP/SWP listing page");

        runFirstAvailablePageMethod(
                "Verify SIP/SWP listing page",
                method("validateManageSipSwpListingPage"),
                method("verifySipSwpListingPage")
        );

        ReportLogger.pass("MSS_002 - SIP/SWP listing page validated successfully");
        markExtentCasePassed("MSS_002", "Verify SIP/SWP listing page");
    }

    @Test(
            priority = 3,
            dependsOnMethods = "MSS_002_VerifySipSwpListingPage",
            description = "Open investor dropdown and select investor"
    )
    public void MSS_003_ChangeInvestorFromDropdown() {
        startExtentCase(
                "MSS_003",
                "Change investor from dropdown",
                "Open Choose Investor bottom sheet and select " + sipTestInvestor
        );

        ReportLogger.step("Validation: Open Choose Investor bottom sheet and select " + sipTestInvestor);
        ReportLogger.step("Starting test case: MSS_003 - Change investor from dropdown");

        runFirstAvailablePageMethod(
                "Change investor from dropdown",
                method("changeInvestorFromDropdown", new Class<?>[]{String.class}, sipTestInvestor)
        );

        ReportLogger.pass("MSS_003 - Investor dropdown validated successfully");
        markExtentCasePassed("MSS_003", "Change investor from dropdown");
    }

    @Test(
            priority = 4,
            dependsOnMethods = "MSS_003_ChangeInvestorFromDropdown",
            description = "Verify SIP card data on listing"
    )
    public void MSS_004_VerifySipCardData() {
        startExtentCase(
                "MSS_004",
                "Verify SIP card data",
                "Validate visible SIP card fund name, amount pattern and tag if exposed"
        );

        ReportLogger.step("Validation: Validate visible SIP card fund name, amount pattern and tag if exposed");
        ReportLogger.step("Starting test case: MSS_004 - Verify SIP card data");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify SIP card data",
                method("verifySipCardData")
        );

        ReportLogger.pass("MSS_004 - SIP card data validated successfully");
        markExtentCasePassed("MSS_004", "Verify SIP card data");
    }

    @Test(
            priority = 5,
            description = "Open SIP details and validate details"
    )
    public void MSS_005_OpenSipDetailsAndValidateDetails() {
        startExtentCase(
                "MSS_005",
                "Open SIP details and validate details",
                "Open first visible SIP card and validate SIP details page with live value capture"
        );

        ReportLogger.step("Validation: Open first visible SIP card and validate SIP details page with live value capture");
        ReportLogger.step("Starting test case: MSS_005 - Open SIP details and validate details");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Open SIP details and validate details",
                method("openSipDetailsAndValidateDetails")
        );

        ReportLogger.pass("MSS_005 - SIP details validated successfully");
        markExtentCasePassed("MSS_005", "Open SIP details and validate details");
    }

    @Test(
            priority = 6,
            description = "Open View past investments and validate Transaction History"
    )
    public void MSS_006_OpenPastInvestmentsAndValidateTransactionHistory() {
        startExtentCase(
                "MSS_006",
                "Open past investments and validate Transaction History",
                "Tap View past instalments once and validate Transaction History: Your Orders (SIP header, Sort/Filters, no asset tabs) and, under All Transactions, the Funds filter showing rows or an empty state"
        );

        ReportLogger.step("Validation: Your Orders structure; All Transactions > Funds shows rows or an empty state");
        ReportLogger.step("Starting test case: MSS_006 - Open past investments and validate Transaction History");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Open past investments and validate Transaction History",
                method("openPastInvestmentsAndValidateTransactionHistory")
        );

        ReportLogger.pass("MSS_006 - Transaction History validated successfully");
        markExtentCasePassed("MSS_006", "Open past investments and validate Transaction History");
    }

    @Test(
            priority = 7,
            description = "Return from Transaction History to SIP details"
    )
    public void MSS_007_ReturnBackToSipDetails() {
        startExtentCase(
                "MSS_007",
                "Return back to SIP details",
                "Press back from Transaction History and verify SIP details page is restored"
        );

        ReportLogger.step("Validation: Press back from Transaction History and verify SIP details page is restored");
        ReportLogger.step("Starting test case: MSS_007 - Return back to SIP details");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Return back to SIP details",
                method("returnBackToSipDetails")
        );

        ReportLogger.pass("MSS_007 - Returned back to SIP details successfully");
        markExtentCasePassed("MSS_007", "Return back to SIP details");
    }

    @Test(
            priority = 8,
            description = "Return from SIP details to Your SIPs/SWPs listing"
    )
    public void MSS_008_ReturnBackToSipSwpListing() {
        startExtentCase(
                "MSS_008",
                "Return back to SIP/SWP listing",
                "Press back from SIP details and verify Your SIPs/SWPs listing page is restored"
        );

        ReportLogger.step("Validation: Press back from SIP details and verify Your SIPs/SWPs listing page is restored");
        ReportLogger.step("Starting test case: MSS_008 - Return back to SIP/SWP listing");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Return back to SIP/SWP listing",
                method("returnBackToSipSwpListing")
        );

        ReportLogger.pass("MSS_008 - Returned back to SIP/SWP listing successfully");
        markExtentCasePassed("MSS_008", "Return back to SIP/SWP listing");
    }

    // No dependsOnMethods: an empty SWP tab is a valid result, so this must not be skipped by the SIP-data chain.
    // verifySwpTabSwitch() re-opens Your SIPs/SWPs itself when the listing is not visible.
    @Test(
            priority = 9,
            description = "Verify SWP tab switch"
    )
    public void MSS_009_VerifySwpTabSwitch() {
        startExtentCase(
                "MSS_009",
                "Verify SWP tab switch",
                "Tap SWP tab and verify SWP tab/content state without hardcoded data"
        );

        ReportLogger.step("Validation: Tap SWP tab and verify SWP tab/content state without hardcoded data");
        ReportLogger.step("Starting test case: MSS_009 - Verify SWP tab switch");

        runFirstAvailablePageMethod(
                "Verify SWP tab switch",
                method("verifySwpTabSwitch")
        );

        ReportLogger.pass("MSS_009 - SWP tab switch validated successfully");
        markExtentCasePassed("MSS_009", "Verify SWP tab switch");
    }

    @Test(
            priority = 10,
            description = "Verify SIP action buttons visible only"
    )
    public void MSS_010_VerifyActionButtonsVisibleOnly() {
        startExtentCase(
                "MSS_010",
                "Verify action buttons visible only",
                "Open SIP details again and validate Invest more and Cancel SIP buttons are visible only. Cancel SIP is not tapped."
        );

        ReportLogger.step("Validation: Open SIP details again and validate Invest more and Cancel SIP buttons are visible only. Cancel SIP is not tapped.");
        ReportLogger.step("Starting test case: MSS_010 - Verify action buttons visible only");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify SIP action buttons visible only",
                method("verifyActionButtonsVisibleOnly")
        );

        ReportLogger.pass("MSS_010 - SIP action buttons visibility validated successfully");
        markExtentCasePassed("MSS_010", "Verify action buttons visible only");
    }

    @Test(
            priority = 11,
            description = "Verify strict SIP details field mapping"
    )
    public void MSS_011_VerifyStrictSipDetailsFieldMapping() {
        startExtentCase(
                "MSS_011",
                "Verify strict SIP details field mapping",
                "Validate Investor, Folio No., Amount, Frequency, No of instalments, View past instalments, Invest more and Cancel SIP with correct value mapping"
        );

        ReportLogger.step("Validation: Strictly map SIP details labels to their correct values");
        ReportLogger.step("Starting test case: MSS_011 - Verify strict SIP details field mapping");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify strict SIP details field mapping",
                method("verifyStrictSipDetailsFieldMapping")
        );

        ReportLogger.pass("MSS_011 - Strict SIP details field mapping validated successfully");
        markExtentCasePassed("MSS_011", "Verify strict SIP details field mapping");
    }

    @Test(
            priority = 12,
            description = "Verify past instalments list and applied filter"
    )
    public void MSS_012_VerifyPastInstalmentsListAndAppliedFilter() {
        startExtentCase(
                "MSS_012",
                "Verify past instalments list and applied filter",
                "Open View past instalments; Your Orders rows are all for the SIP's fund and the first row is well-formed; the Funds filter is checked under All Transactions"
        );

        ReportLogger.step("Validation: SIP-scoped rows on Your Orders; Funds filter under All Transactions");
        ReportLogger.step("Starting test case: MSS_012 - Verify past instalments list and applied filter");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify past instalments list and applied filter",
                method("verifyPastInstalmentsListAndAppliedFilter")
        );

        ReportLogger.pass("MSS_012 - Past instalments list and applied filter validated successfully");
        markExtentCasePassed("MSS_012", "Verify past instalments list and applied filter");
    }

    @Test(
            priority = 13,
            description = "Open first past instalment and validate transaction details"
    )
    public void MSS_013_OpenFirstPastInstalmentAndValidateTransactionDetails() {
        startExtentCase(
                "MSS_013",
                "Open first past instalment and validate transaction details",
                "Open the first Your Orders row and validate status, investor, amount and detail fields; Failed/Cancelled: Edit absent and Need help? present"
        );

        ReportLogger.step("Validation: Transaction detail fields and the status-dependent actions (nothing is tapped)");
        ReportLogger.step("Starting test case: MSS_013 - Open first past instalment and validate transaction details");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Open first past instalment and validate transaction details",
                method("openFirstPastInstalmentAndValidateTransactionDetails")
        );

        ReportLogger.pass("MSS_013 - First past instalment transaction details validated successfully");
        markExtentCasePassed("MSS_013", "Open first past instalment and validate transaction details");
    }

    @Test(
            priority = 14,
            description = "Verify transaction detail action buttons visible only"
    )
    public void MSS_014_VerifyTransactionDetailActionButtonsVisibleOnly() {
        startExtentCase(
                "MSS_014",
                "Verify transaction detail action buttons visible only",
                "Open the first transaction row; Failed/Cancelled: Edit absent and Need help? present; other statuses: Edit visible (TODO(prd-edit-statuses)). Nothing is tapped"
        );

        ReportLogger.step("Validation: Edit/Need help? by transaction status. Edit and Need help? are never tapped.");
        ReportLogger.step("Starting test case: MSS_014 - Verify transaction detail action buttons visible only");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify transaction detail action buttons visible only",
                method("verifyTransactionDetailActionButtonsVisibleOnly")
        );

        ReportLogger.pass("MSS_014 - Transaction detail action buttons visibility validated successfully");
        markExtentCasePassed("MSS_014", "Verify transaction detail action buttons visible only");
    }

    @Test(
            priority = 15,
            description = "Return from transaction detail to SIP details"
    )
    public void MSS_015_ReturnBackFromTransactionDetailToSipDetails() {
        startExtentCase(
                "MSS_015",
                "Return from transaction detail to SIP details",
                "Press back from transaction detail/history and verify SIP details page is restored"
        );

        ReportLogger.step("Validation: Return from transaction detail to SIP details page");
        ReportLogger.step("Starting test case: MSS_015 - Return from transaction detail to SIP details");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Return from transaction detail to SIP details",
                method("returnBackFromTransactionDetailToSipDetails")
        );

        ReportLogger.pass("MSS_015 - Returned from transaction detail to SIP details successfully");
        markExtentCasePassed("MSS_015", "Return from transaction detail to SIP details");
    }


    @Test(
            priority = 16,
            description = "Verify Transaction History Sort bottom sheet"
    )
    public void MSS_016_VerifyTransactionHistorySortBottomSheet() {
        startExtentCase(
                "MSS_016",
                "Verify Transaction History Sort bottom sheet",
                "Open Sort from Transaction History, validate sort options/actions and close it safely"
        );

        ReportLogger.step("Validation: Open Sort bottom sheet from Transaction History and close it safely");
        ReportLogger.step("Starting test case: MSS_016 - Verify Transaction History Sort bottom sheet");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify Transaction History Sort bottom sheet",
                method("verifyTransactionHistorySortBottomSheet")
        );

        ReportLogger.pass("MSS_016 - Transaction History Sort bottom sheet validated successfully");
        markExtentCasePassed("MSS_016", "Verify Transaction History Sort bottom sheet");
    }

    @Test(
            priority = 17,
            description = "Verify Transaction History Filters screen"
    )
    public void MSS_017_VerifyTransactionHistoryFiltersScreen() {
        startExtentCase(
                "MSS_017",
                "Verify Transaction History Filters screen",
                "Open Filters, check the options of Date/Fund Name/Transaction Type/Status, select one Status, Apply Filters and verify the rows all have that status (or an empty state)"
        );

        ReportLogger.step("Validation: Add Filter category options; apply one Status and check the filtered rows");
        ReportLogger.step("Starting test case: MSS_017 - Verify Transaction History Filters screen");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify Transaction History Filters screen",
                method("verifyTransactionHistoryFiltersScreen")
        );

        ReportLogger.pass("MSS_017 - Transaction History Filters screen validated successfully");
        markExtentCasePassed("MSS_017", "Verify Transaction History Filters screen");
    }

    @Test(
            priority = 18,
            description = "Verify Update Transactions page and return"
    )
    public void MSS_018_VerifyUpdateTransactionsPageAndReturn() {
        startExtentCase(
                "MSS_018",
                "Verify Update Transactions page and return",
                "All Transactions > Update Transactions: verify the import page anchors, log Imports Available and the investor shown, return by back. The import is never started"
        );

        ReportLogger.step("Validation: Update Transactions anchors, then back to Transaction History. Update Mutual Fund Holdings is never tapped.");
        ReportLogger.step("Starting test case: MSS_018 - Verify Update Transactions page and return");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify Update Transactions page and return",
                method("verifyUpdateTransactionsPageAndReturn")
        );

        ReportLogger.pass("MSS_018 - Update Transactions page validated successfully");
        markExtentCasePassed("MSS_018", "Verify Update Transactions page and return");
    }

    @Test(
            priority = 19,
            description = "Verify Transaction History Sort apply"
    )
    public void MSS_019_VerifyTransactionHistorySortApply() {
        startExtentCase(
                "MSS_019",
                "Verify Transaction History Sort apply",
                "Open Sort, select a safe visible sort option when exposed, apply/done, wait for rows to reappear and verify every row is well-formed"
        );

        ReportLogger.step("Validation: Apply a safe Sort option; rows reappear (else \"No rows after sort\") and are well-formed");
        ReportLogger.step("Starting test case: MSS_019 - Verify Transaction History Sort apply");
        prepareSipDataCase();

        runFirstAvailablePageMethod(
                "Verify Transaction History Sort apply",
                method("verifyTransactionHistorySortApply")
        );

        ReportLogger.pass("MSS_019 - Transaction History Sort apply validated successfully");
        markExtentCasePassed("MSS_019", "Verify Transaction History Sort apply");
    }

    // =========================================================
    // EXTENT REPORT HELPERS
    // Same reporting pattern as stable modules such as Tax Calculator.
    // This does not change test/app logic; it only creates the Extent node
    // before ReportLogger.step/pass starts writing details.
    // =========================================================

    private void startExtentCase(String caseId, String title, String validation) {
        ExtentTestManager.setTest(
                ExtentManager.getExtentReports().createTest(
                        caseId + " - " + title
                )
        );

        ExtentTestManager.getTest().log(
                Status.INFO,
                "<b>Module:</b> Manage SIP/SWP<br>"
                        + "<b>Case ID:</b> " + caseId + "<br>"
                        + "<b>Scenario:</b> " + title + "<br>"
                        + "<b>Validation:</b> " + validation
        );

        if (setupFailure != null) {
            throw new AssertionError(setupFailure);
        }
    }

    /**
     * Start state of every SIP-data case: the configured investor is selected, and the SIP tab has a card.
     * An empty SIP tab skips the case (no active SIP is an account-state result, not a failure).
     */
    private void prepareSipDataCase() {
        manageSipSwpPage.selectInvestor(sipTestInvestor);
        if (!manageSipSwpPage.hasActiveSips()) {
            throw new SkipException("No active SIP for " + sipTestInvestor);
        }
    }

    private void markExtentCasePassed(String caseId, String title) {
        try {
            if (ExtentTestManager.getTest() != null) {
                ExtentTestManager.getTest().pass(
                        "<span class='badge white-text green'>"
                                + caseId
                                + " - "
                                + title
                                + " completed successfully</span>"
                );
            }
        } catch (Exception ignored) {
            // Reporting should never affect test execution.
        }
    }

    // =========================================================
    // COMPATIBILITY HELPERS
    // Supports both old and new ManageSipSwpPage method names.
    // =========================================================

    private MethodCall method(String methodName) {
        return new MethodCall(methodName, new Class<?>[]{}, new Object[]{});
    }

    private MethodCall method(String methodName, Class<?>[] parameterTypes, Object... args) {
        return new MethodCall(methodName, parameterTypes, args);
    }

    private void runFirstAvailablePageMethod(String actionName, MethodCall... methodCalls) {
        Throwable lastFailure = null;

        for (MethodCall methodCall : methodCalls) {
            try {
                Method method = manageSipSwpPage
                        .getClass()
                        .getMethod(methodCall.methodName, methodCall.parameterTypes);

                ReportLogger.step("Executing page method: " + methodCall.methodName);
                method.invoke(manageSipSwpPage, methodCall.args);
                return;

            } catch (NoSuchMethodException e) {
                lastFailure = e;
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();

                if (cause instanceof RuntimeException) {
                    throw (RuntimeException) cause;
                }

                if (cause instanceof Error) {
                    throw (Error) cause;
                }

                throw new RuntimeException("Page method failed for action: " + actionName, cause);

            } catch (Exception e) {
                throw new RuntimeException("Unable to execute page method for action: " + actionName, e);
            }
        }

        throw new SkipException(
                "No compatible ManageSipSwpPage method found for action: "
                        + actionName
                        + ". Last failure: "
                        + (lastFailure == null ? "unknown" : lastFailure.getMessage())
        );
    }

    private static class MethodCall {
        private final String methodName;
        private final Class<?>[] parameterTypes;
        private final Object[] args;

        private MethodCall(String methodName, Class<?>[] parameterTypes, Object[] args) {
            this.methodName = methodName;
            this.parameterTypes = parameterTypes;
            this.args = args;
        }
    }
}