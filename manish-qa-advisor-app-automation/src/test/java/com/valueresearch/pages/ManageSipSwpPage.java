package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.pages.components.DescSnapshot;
import com.valueresearch.pages.components.PageScroller;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import com.valueresearch.utils.AppPackageResolver;
import com.valueresearch.utils.ConfigReader;
import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.ReportLogger;
import com.valueresearch.utils.ExtentTestManager;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.BooleanSupplier;

public class ManageSipSwpPage {

    private final AndroidDriver driver;


    // MSS_FAST_V1_ACTIVE
    private static final boolean MSS_FAST_MODE = true;
    private static final long VISIBLE_STRINGS_CACHE_TTL_MS = 650L;
    private List<String> visibleStringsCache = null;
    private long visibleStringsCacheAtMs = 0L;


    private static final String PAGE_TITLE = "Your SIPs/SWPs";
    /**
     * The title as a prefix, but not the link ImageView "Your SIPs/SWPs/STPs" that Transaction History shows on its
     * Your Orders tab (fixture 06): a plain startsWith matched that link and made the module root look open.
     */
    private static final By MODULE_TITLE_PREFIX = AppiumBy.androidUIAutomator(
            TextNormalizer.descriptionMatchesSelector("(?s)^Your SIPs/SWPs(?!/STPs).*"));
    private static final String HUB_TILE = "Manage your SIPs and SWPs";
    private static final String SIP_TAB = "SIP";
    private static final String SWP_TAB = "SWP";
    private static final String INVESTOR_SELECTOR_SUFFIX = ", Shows investor selection list";

    /**
     * Real transaction, support and import actions: the tap helpers refuse to touch them (descs compared ignoring case).
     * "Update Mutual Fund Holdings" starts a real CAS import (uses import quota, sends an OTP). This page object has no
     * typing path at all (no sendKeys), so the Mobile/Email field of the Update Transactions page can never be filled.
     */
    private static final List<String> NEVER_TAP = List.of(
            "Cancel SIP", "Invest more", "Create Now", "Need help?", "Edit", "Update Mutual Fund Holdings");

    /** Investor chosen by selectInvestor(); null until a SIP-data case selects it. */
    private String sipTestInvestor;

    public ManageSipSwpPage(AndroidDriver driver) {
        this.driver = driver;
    }

    // =========================================================
    // MSS_001 - OPEN MANAGE SIP/SWP FROM HUB
    // =========================================================

    public void openManageSipSwpFromHub() {
        try {
            ReportLogger.step("Opening Manage SIP/SWP from Hub");

            if (isManageSipSwpListingPageVisible()) {
                ReportLogger.pass("Manage SIP/SWP listing page is already open");
                return;
            }

            recoverToAdvisorHomeIfNeeded();
            if (isManageSipSwpListingPageVisible()) {
                ReportLogger.pass("Manage SIP/SWP listing page reached while recovering to Hub");
                return;
            }
            openHubTab();
            tapManageSipSwpTileFromHub();
            waitForManageSipSwpListingPage();

            ReportLogger.pass("Manage SIP/SWP listing page opened successfully");
        } catch (Exception e) {
            throw new AssertionError("Failed to open Manage SIP/SWP from Hub: " + cleanError(e.getMessage()), e);
        }
    }


    private void openHubTab() {
        ReportLogger.step("Opening Hub bottom tab (MSS_FAST_V1)");

        if (tapIfVisible(byDesc("Hub"), "Hub bottom tab")) {
            sleep(550);
            ReportLogger.pass("Hub bottom tab tapped");
            return;
        }

        if (tapIfVisible(byDescContains("Hub"), "Hub bottom tab contains")) {
            sleep(550);
            ReportLogger.pass("Hub bottom tab tapped using contains locator");
            return;
        }

        Dimension size = driver.manage().window().getSize();
        int x = (int) (size.getWidth() * 0.50);
        int y = (int) (size.getHeight() * 0.955);

        ReportLogger.step("Tapping Hub bottom tab by fast coordinate fallback | x=" + x + " | y=" + y);
        tapByCoordinates(x, y);
        sleep(650);

        if (pageHasText("Hub") || pageHasText("Manage your SIPs") || pageHasText("Manage SIP")) {
            ReportLogger.pass("Hub bottom tab tapped using fast coordinate fallback");
            return;
        }

        WebElement hub = findTextElementInBottomBand("Hub");
        if (hub != null) {
            tapElementCenter(hub);
            sleep(550);
            ReportLogger.pass("Hub bottom tab tapped using bounded bottom scan");
            return;
        }

        throw new AssertionError("Hub bottom tab not found");
    }


    /**
     * Finds the Hub tile accessibilityId("Manage your SIPs and SWPs") with the shared bounded scroll-and-find (at most 6
     * swipes inside the Hub ScrollView, no sleep) and taps it.
     */
    private void tapManageSipSwpTileFromHub() {
        ReportLogger.step("Finding and opening the Manage SIP/SWP tile from Hub");

        AdvisorSheetFlow tileFlow = new AdvisorSheetFlow(driver, HUB_TILE);

        if (!tileFlow.scrollToTile()) {
            throw new AssertionError("Manage SIP/SWP tile accessibilityId(\"" + HUB_TILE + "\") not found after "
                    + tileFlow.swipesUsed() + " swipes of the Hub ScrollView"
                    + " | visibleValues=" + collectVisibleStrings());
        }

        tileFlow.tapTile();
    }

    private void waitForManageSipSwpListingPage() {
        if (!waitUntil(this::isManageSipSwpListingPageVisible, ExecutionProfile.defaultWait())) {
            throw new AssertionError("Your SIPs/SWPs listing page did not load: its title \"" + PAGE_TITLE
                    + "\" is not visible | visibleValues=" + collectVisibleStrings());
        }

        ReportLogger.pass("Your SIPs/SWPs listing page is ready");
    }

    // =========================================================
    // MSS_002 - LISTING PAGE
    // =========================================================

    public void verifySipSwpListingPage() {
        try {
            ReportLogger.step("Validating Your SIPs/SWPs listing page");

            recoverManageSipSwpListingIfNeeded();

            assertTextVisibleFlexible(PAGE_TITLE, "Manage SIP/SWP page title");
            assertTextVisibleFlexible(SIP_TAB, "SIP tab");
            assertTextVisibleFlexible(SWP_TAB, "SWP tab");

            validateInvestorDropdownVisibleOnListing();
            validateListingInfoOrDataVisible();

            ReportLogger.pass("Your SIPs/SWPs listing page validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Manage SIP/SWP listing validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void validateInvestorDropdownVisibleOnListing() {
        List<String> values = collectVisibleStrings();

        boolean investorVisible = false;

        for (String value : values) {
            String clean = normalizeSpaces(value);

            if (clean.toLowerCase().contains("investor")) {
                investorVisible = true;
                logValidatedText("Investor dropdown/value", clean);
                break;
            }
        }

        if (!investorVisible) {
            throw new AssertionError("Investor dropdown/value not visible on Your SIPs/SWPs page. Values=" + values);
        }

        ReportLogger.pass("Investor dropdown/value visible on Manage SIP/SWP page");
    }

    private void validateListingInfoOrDataVisible() {
        List<String> values = collectVisibleStrings();

        boolean hasSipText = false;
        boolean hasAmount = false;
        boolean hasFundLikeText = false;
        boolean hasEmptyState = false;

        for (String value : values) {
            String clean = normalizeSpaces(value);
            String lower = clean.toLowerCase();

            if (lower.contains("sip") || lower.contains("swp")) {
                hasSipText = true;
            }

            if (isRupeeAmountText(clean) || lower.contains("/month")) {
                hasAmount = true;
            }

            if (isFundNameLike(clean)) {
                hasFundLikeText = true;
            }

            if (lower.contains("no sip")
                    || lower.contains("no swp")
                    || lower.contains("no active")
                    || lower.contains("nothing")
                    || lower.contains("empty")) {
                hasEmptyState = true;
            }
        }

        if (!hasSipText && !hasFundLikeText && !hasEmptyState) {
            throw new AssertionError("Neither SIP/SWP data nor empty state visible. Values=" + values);
        }

        if (hasFundLikeText) {
            ReportLogger.pass("SIP/SWP fund card/list data is visible");
        }

        if (hasAmount) {
            ReportLogger.pass("SIP/SWP amount pattern is visible");
        }

        if (hasEmptyState) {
            ReportLogger.pass("SIP/SWP empty state is visible");
        }
    }

    // =========================================================
    // MSS_003 - INVESTOR DROPDOWN
    // =========================================================

    public void changeInvestorFromDropdown() {
        changeInvestorFromDropdown(configuredInvestor());
    }

    public void changeInvestorFromDropdown(String investorName) {
        try {
            ReportLogger.step("Changing investor from Manage SIP/SWP dropdown: " + investorName);

            selectInvestor(investorName);
            waitForManageSipSwpListingPage();

            ReportLogger.pass("Investor selected from Manage SIP/SWP dropdown: " + investorName);
            logValidatedText("Selected investor", investorName);
        } catch (Exception e) {
            throw new AssertionError("Investor dropdown validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void openInvestorDropdown() {
        ReportLogger.step("Opening investor dropdown on Manage SIP/SWP page");

        if (isInvestorSheetOpen()) {
            ReportLogger.pass("Choose Investor sheet already open");
            return;
        }

        ensureManageSipSwpListingPageVisible();

        /*
         * Correct stable locator from Appium/Flutter source:
         * "Manish Khatri, Shows investor selection list"
         * Do this before any generic top-right clickable scan.
         */
        if (tapCorrectInvestorDropdownAccessibilityId()) {
            return;
        }

        /*
         * Secondary stable attempt:
         * Tap the readable investor selector only when the element text/desc proves
         * it is the investor selection control.
         */
        WebElement investorElement = findInvestorDropdownElementInTopBand();

        if (investorElement != null) {
            tapElementCenter(investorElement);

            if (waitUntil(this::isInvestorSheetOpen, ExecutionProfile.shortWait())) {
                ReportLogger.pass("Investor dropdown opened using top-right investor text/element");
                return;
            }
        }

        /*
         * Last safe fallback only:
         * Use bounded top-right coordinates. Do not tap generic clickable elements
         * with null readable text because that was selecting the wrong control.
         */
        Dimension size = driver.manage().window().getSize();

        int[] yPoints = new int[]{
                (int) (size.getHeight() * 0.165),
                (int) (size.getHeight() * 0.145),
                (int) (size.getHeight() * 0.125),
                (int) (size.getHeight() * 0.105)
        };

        int[] xPoints = new int[]{
                (int) (size.getWidth() * 0.78),
                (int) (size.getWidth() * 0.86),
                (int) (size.getWidth() * 0.70),
                (int) (size.getWidth() * 0.62)
        };

        for (int y : yPoints) {
            for (int x : xPoints) {
                tapByCoordinates(x, y);

                if (waitUntil(this::isInvestorSheetOpen, ExecutionProfile.shortWait())) {
                    ReportLogger.pass("Investor dropdown opened using bounded fallback x=" + x + ", y=" + y);
                    return;
                }
            }
        }

        throw new AssertionError("Unable to open investor dropdown on Manage SIP/SWP page"
                + " | visibleValues=" + collectVisibleStrings());
    }

    
    private boolean tapCorrectInvestorDropdownAccessibilityId() {
        By[] correctLocators = new By[]{
                byDescContains("Shows investor selection list"),
                byDescContains("investor selection list")
        };

        for (By locator : correctLocators) {
            try {
                WebElement element = findVisibleElement(locator);

                if (element == null) {
                    continue;
                }

                String readable = normalizeSpaces(getElementReadableText(element));
                Rectangle rect = element.getRect();

                ReportLogger.step("Clicking investor dropdown directly using accessibility locator"
                        + " | readable=" + readable
                        + " | bounds=" + rect);

                try {
                    element.click();

                    if (waitUntil(this::isInvestorSheetOpen, ExecutionProfile.shortWait())) {
                        ReportLogger.pass("Investor dropdown opened using direct element click: " + readable);
                        return true;
                    }
                } catch (Exception clickError) {
                    ReportLogger.debug("Direct investor dropdown click did not open sheet: "
                            + cleanError(clickError.getMessage()));
                }

                /*
                 * Flutter exposes the semantic label on the investor selector, but
                 * the actual tappable hotspot is on the right/top part of the same
                 * header selector. Use the located element bounds, not fixed device
                 * coordinates, so this remains future-safe across screens.
                 */
                int dynamicX = rect.getX() + (int) (rect.getWidth() * 0.78);
                int dynamicY = rect.getY() + (int) (rect.getHeight() * 0.35);

                ReportLogger.step("Tapping investor dropdown hotspot from located accessibility bounds"
                        + " | readable=" + readable
                        + " | x=" + dynamicX
                        + " | y=" + dynamicY);

                tapByCoordinates(dynamicX, dynamicY);

                if (waitUntil(this::isInvestorSheetOpen, ExecutionProfile.shortWait())) {
                    ReportLogger.pass("Investor dropdown opened using located accessibility hotspot: " + readable);
                    return true;
                }

            } catch (Exception e) {
                ReportLogger.debug("Correct investor dropdown locator attempt skipped: " + cleanError(e.getMessage()));
            }
        }

        return false;
    }

    private void ensureManageSipSwpListingPageVisible() {
        if (isManageSipSwpListingPageVisible()) {
            return;
        }

        recoverManageSipSwpListingIfNeeded();

        if (!isManageSipSwpListingPageVisible()) {
            throw new AssertionError("Manage SIP/SWP listing page is not visible before opening investor dropdown"
                    + " | visibleValues=" + collectVisibleStrings());
        }
    }

    private WebElement findInvestorDropdownElementInTopBand() {
        Dimension size = driver.manage().window().getSize();

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    Rectangle rect = element.getRect();

                    if (!isInsideInvestorHeaderBand(rect, size)) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element));

                    if (isInvestorHeaderText(readable)) {
                        ReportLogger.pass("Investor selector element found in top-right band: " + readable);
                        return element;
                    }

                } catch (Exception ignored) {
                    // Ignore stale Flutter/Appium elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Investor dropdown top-band text scan skipped: " + cleanError(e.getMessage()));
        }

        return null;
    }

    private WebElement findTopRightHeaderClickableElement() {
        Dimension size = driver.manage().window().getSize();

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    Rectangle rect = element.getRect();

                    if (!isInsideInvestorHeaderBand(rect, size)) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element));

                    /*
                     * Avoid tapping title/back/status content. The top-right selector
                     * may have empty readable text, so do not require text here.
                     */
                    if (readable.equals(PAGE_TITLE)
                            || readable.equals(SIP_TAB)
                            || readable.equals(SWP_TAB)
                            || readable.toLowerCase().contains("your sip")) {
                        continue;
                    }

                    ReportLogger.pass("Top-right header clickable candidate found for investor dropdown"
                            + " | readable=" + readable
                            + " | bounds=" + rect);
                    return element;

                } catch (Exception ignored) {
                    // Ignore stale Flutter/Appium elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Top-right clickable header scan skipped: " + cleanError(e.getMessage()));
        }

        return null;
    }

    private boolean isInsideInvestorHeaderBand(Rectangle rect, Dimension size) {
        if (rect == null || size == null) {
            return false;
        }

        int centerX = rect.getX() + rect.getWidth() / 2;
        int centerY = rect.getY() + rect.getHeight() / 2;

        int minX = (int) (size.getWidth() * 0.58);
        int maxX = (int) (size.getWidth() * 0.98);
        int minY = (int) (size.getHeight() * 0.08);
        int maxY = (int) (size.getHeight() * 0.30);

        return centerX >= minX
                && centerX <= maxX
                && centerY >= minY
                && centerY <= maxY
                && rect.getWidth() > 0
                && rect.getHeight() > 0;
    }

    private boolean isInvestorHeaderText(String value) {
        if (value == null) {
            return false;
        }

        String clean = normalizeSpaces(value);
        String lower = clean.toLowerCase();

        if (clean.isEmpty()) {
            return false;
        }

        return lower.contains("manish")
                || lower.contains("lalit")
                || lower.contains("vinit")
                || lower.contains("khatri")
                || lower.contains("sharma")
                || lower.contains("investor")
                || lower.matches(".*[a-z]{3,}.*\\s*▼.*")
                || lower.matches(".*[a-z]{3,}.*\\s*⌄.*")
                || lower.matches(".*[a-z]{3,}.*\\s*v.*");
    }

    private boolean isInvestorSheetOpen() {
        return isVisible(byDesc("Choose Investor"))
                || isVisible(byDescContains("Choose Investor"))
                || pageHasText("Choose Investor");
    }

    private void selectInvestorFromSheet(String investorName) {
        ReportLogger.step("Selecting investor from sheet: " + investorName);

        if (!isInvestorSheetOpen()) {
            throw new AssertionError("Choose Investor sheet is not open");
        }

        By row = byDesc(investorName);
        for (int attempt = 0; attempt <= 6; attempt++) {
            WebElement investor = findVisibleElement(row);
            if (investor == null) {
                investor = findVisibleTextElement(investorName);
            }

            if (investor != null) {
                tapElementCenter(investor);
                waitUntil(() -> !isInvestorSheetOpen(), ExecutionProfile.shortWait());
                ReportLogger.pass("Investor tapped from sheet: " + investorName);
                return;
            }

            smallSwipeUpW3C();
        }

        throw new AssertionError("Investor not found in Choose Investor sheet: " + investorName
                + " | values=" + collectVisibleStrings());
    }

    // =========================================================
    // SIP LISTING: investor, empty state, cards
    // Evidence: fixtures/manage-sip-swp 01 (empty), 03 (3 cards), 04/05 (details top/bottom).
    // =========================================================

    private static final String NO_ACTIVE_SIPS_PREFIX = "You do not have any active SIPs";
    private static final String NO_ACTIVE_SWPS_PREFIX = "You do not have any active SWPs";

    /** "<amount>/month <day> of every month", one match per card, in card order (the listing's combined content-desc). */
    private static final Pattern CARD_PAIR = Pattern.compile(
            "(₹\\s?[0-9,]+(?:\\.[0-9]+)?)\\s*/\\s*month\\s+([0-9]{1,2}(?:st|nd|rd|th)\\s+of\\s+every\\s+month)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT_VALUE = Pattern.compile("₹\\s?[0-9,]+(\\.[0-9]+)?");
    private static final Pattern SIP_DATE_VALUE = Pattern.compile(
            ".*\\b([0-9]{1,2}(st|nd|rd|th)|every)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern FULL_DATE_VALUE = Pattern.compile("[0-9]{1,2}\\s+[A-Za-z]{3,9}\\.?\\s+[0-9]{4}");
    private static final Pattern INSTALMENT_PROGRESS = Pattern.compile("[0-9]+\\s*/\\s*[0-9]+.*");

    /** Static labels on the SIP details page (fixture 04/05): safe anchors, never live data. */
    private static final List<String> DETAIL_ANCHOR_LABELS = List.of("Investor", "Amount", "Frequency", "SIP Date");
    private static final List<String> DETAIL_LABELS = List.of(
            "Go back", "Investor", "Folio No.", "Amount", "Frequency", "SIP Date", "Next instalment due on",
            "Other Details", "SIP Registration Date", "SIP End Date", "No of instalments", "Autopay ID", "SIP ID",
            "View past instalments", "Invest more", "Cancel SIP", "Create Now", "Autopay mandate is pending",
            "for future SIP payments");

    /** One listing card. Fund names can repeat, so a card is identified by its index; amount/date may be null. */
    private record SipCard(int index, String name, String amount, String date, WebElement node) {
        String summary() {
            return "#" + index + " \"" + name + "\" amount=" + amount + " date=" + date;
        }
    }

    /** The card whose details page was last opened by this page object (null when details were reached otherwise). */
    private SipCard openedCard;

    /** The investor SIP-data cases run against (config key sipTestInvestorName); fails fast when it is missing. */
    public static String configuredInvestor() {
        String name = ConfigReader.getOptional("sipTestInvestorName", "");
        if (name.isBlank()) {
            throw new IllegalStateException("Config key sipTestInvestorName is missing or empty. Set it in config.properties"
                    + " (see config.example.properties) to an investor of the REGRESSION account that has an active SIP");
        }
        return name.trim();
    }

    /**
     * Makes {@code investorName} the selected investor of "Your SIPs/SWPs": nothing happens when the header Button
     * "&lt;name&gt;, Shows investor selection list" already shows it, otherwise the dropdown is opened and the name chosen.
     */
    public void selectInvestor(String investorName) {
        sipTestInvestor = investorName;
        recoverManageSipSwpListingIfNeeded();

        By anySelector = byDescContains("Shows investor selection list");
        waitUntil(() -> isVisible(anySelector), ExecutionProfile.shortWait());

        By selected = byDesc(investorName + INVESTOR_SELECTOR_SUFFIX);
        if (isVisible(selected)) {
            ReportLogger.pass("Investor already selected: " + investorName);
            return;
        }

        openInvestorDropdown();
        selectInvestorFromSheet(investorName);

        if (!waitUntil(() -> isVisible(selected), ExecutionProfile.defaultWait())) {
            throw new AssertionError("The investor selector does not show \"" + investorName + "\" after selecting it"
                    + " | visibleValues=" + collectVisibleStrings());
        }
        ReportLogger.pass("Investor selected: " + investorName);
    }

    /**
     * True when the SIP tab lists at least one card, false when it shows the empty state
     * ("You do not have any active SIPs..."). When neither appears within the wait the result is true, so the case
     * runs and fails with its own message instead of being hidden behind a skip.
     */
    public boolean hasActiveSips() {
        recoverManageSipSwpListingIfNeeded();
        openSipTabIfNeeded();

        By emptyState = byDescStartsWith(NO_ACTIVE_SIPS_PREFIX);
        waitUntil(() -> isVisible(emptyState) || !readSipCards().isEmpty(), ExecutionProfile.defaultWait());

        if (isVisible(emptyState)) {
            ReportLogger.info("SIP tab shows the empty state: no active SIPs for the selected investor");
            return false;
        }
        return true;
    }

    private void openSipTabIfNeeded() {
        if (tapIfVisible(byDesc(SIP_TAB), "SIP tab")) {
            return;
        }

        WebElement sipTab = findVisibleTextElement(SIP_TAB);
        if (sipTab != null) {
            tapElementCenter(sipTab);
            return;
        }

        throw new AssertionError("SIP tab not found on Manage SIP/SWP listing page");
    }

    /**
     * Cards of the SIP tab in on-screen order. A card is a clickable View whose content-desc is its fund name (the
     * node spans the card title row). Amount and date are only in the parent View's combined content-desc, so pair N
     * belongs to card N; when the counts differ the amount/date are left null and callers compare the name only.
     */
    private List<SipCard> readSipCards() {
        int minTop = 0;
        WebElement selector = findVisibleElement(byDescContains("Shows investor selection list"));
        if (selector != null) {
            Rectangle selectorRect = selector.getRect();
            minTop = selectorRect.getY() + selectorRect.getHeight();
        }

        List<WebElement> titleNodes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (WebElement node : driver.findElements(AppiumBy.androidUIAutomator(
                "new UiSelector().className(\"android.view.View\").clickable(true)"))) {
            try {
                if (!node.isDisplayed()) {
                    continue;
                }
                String desc = normalizeSpaces(node.getAttribute("content-desc"));
                if (!isSipCardTitle(desc) || node.getRect().getY() < minTop) {
                    continue;
                }
                titleNodes.add(node);
                names.add(desc);
            } catch (StaleElementReferenceException staleNode) {
                // The list re-rendered while reading; the next poll sees the fresh nodes.
            }
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < titleNodes.size(); i++) {
            order.add(i);
        }
        order.sort((a, b) -> {
            try {
                return Integer.compare(titleNodes.get(a).getRect().getY(), titleNodes.get(b).getRect().getY());
            } catch (StaleElementReferenceException staleNode) {
                return 0;
            }
        });

        List<String[]> pairs = readSipCardPairs();
        boolean pairsMatch = pairs.size() == titleNodes.size();
        List<SipCard> cards = new ArrayList<>();
        for (int position = 0; position < order.size(); position++) {
            int i = order.get(position);
            cards.add(new SipCard(position, names.get(i),
                    pairsMatch ? pairs.get(position)[0] : null,
                    pairsMatch ? pairs.get(position)[1] : null,
                    titleNodes.get(i)));
        }
        return cards;
    }

    private List<String[]> readSipCardPairs() {
        List<String[]> pairs = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (WebElement node : driver.findElements(byDescContains("of every month"))) {
            try {
                String desc = normalizeSpaces(node.getAttribute("content-desc"));
                if (!seen.add(desc)) {
                    continue;
                }
                Matcher matcher = CARD_PAIR.matcher(desc);
                while (matcher.find()) {
                    pairs.add(new String[]{normalizeSpaces(matcher.group(1)), normalizeSpaces(matcher.group(2))});
                }
            } catch (StaleElementReferenceException staleNode) {
                // Re-read on the next poll.
            }
        }
        return pairs;
    }

    private boolean isSipCardTitle(String desc) {
        return desc.length() >= 8
                && !desc.equals(SIP_TAB)
                && !desc.equals(SWP_TAB)
                && !desc.equals(PAGE_TITLE)
                && !desc.equals("Go back")
                && !desc.equals("Start Now")
                && !desc.startsWith("You do not have any active")
                && !desc.contains("Shows investor selection list")
                && !isRupeeAmountText(desc)
                && !isSipScheduleText(desc);
    }

    /** Waits for at least one card and returns the list; the failure message says what the tab showed instead. */
    private List<SipCard> waitForSipCards() {
        List<SipCard> cards = new ArrayList<>();
        waitUntil(() -> {
            List<SipCard> read = readSipCards();
            if (read.isEmpty()) {
                return false;
            }
            cards.clear();
            cards.addAll(read);
            return true;
        }, ExecutionProfile.defaultWait());

        if (cards.isEmpty()) {
            throw new AssertionError("No SIP card found on the SIP tab"
                    + (isVisible(byDescStartsWith(NO_ACTIVE_SIPS_PREFIX)) ? " (it shows the no-active-SIPs empty state)" : "")
                    + " | visibleValues=" + collectVisibleStrings());
        }

        boolean exposed = cards.get(0).amount() != null;
        ReportLogger.step("SIP cards on listing: " + cards.size() + (exposed ? "" : " (amount/date pair count differs; comparing names only)"));
        for (SipCard card : cards) {
            ReportLogger.debug("SIP card " + card.summary());
        }
        return cards;
    }

    // =========================================================
    // MSS_004 - SIP CARD DATA
    // =========================================================

    public void verifySipCardData() {
        try {
            ReportLogger.step("Validating SIP card data on listing page");

            if (sipTestInvestor != null) {
                selectInvestor(sipTestInvestor);
            } else {
                recoverManageSipSwpListingIfNeeded();
            }
            openSipTabIfNeeded();

            List<SipCard> cards = waitForSipCards();
            SipCard first = cards.get(0);

            logValidatedText("SIP card fund", first.name());
            if (first.amount() != null) {
                logValidatedText("SIP card amount", first.amount() + "/month");
                logValidatedText("SIP card schedule", first.date());
            } else {
                ReportLogger.debug("Amount/date are not paired to cards on this listing; validated the fund name only");
            }
            logOptionalText("External", "SIP card tag External");
            logOptionalText("Internal", "SIP card tag Internal");

            ReportLogger.pass("SIP card data validated successfully: " + first.summary());
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("SIP card validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    // =========================================================
    // MSS_005 - SIP DETAILS
    // =========================================================

    public void openSipDetailsAndValidateDetails() {
        try {
            ReportLogger.step("Opening SIP details and validating details");

            openFirstSipCardDetails();
            validateSipDetailsFields(openedCard);

            ReportLogger.pass("SIP details page opened and validated successfully");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("SIP details validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    /**
     * Investor selected -> listing -> SIP tab -> first card -> details. The first card's fund-name node is clicked
     * (element.click()); when the details do not load, a W3C tap at the node's centre is tried once. The result is
     * logged. The details must match the tapped card (fund name, and amount and date when the card exposes them).
     */
    private void openFirstSipCardDetails() {
        if (sipTestInvestor != null) {
            selectInvestor(sipTestInvestor);
        } else {
            recoverManageSipSwpListingIfNeeded();
        }
        openSipTabIfNeeded();

        SipCard card = waitForSipCards().get(0);
        guardAgainstForbiddenTap(card.node(), card.name());
        ReportLogger.step("Opening SIP card " + card.summary());

        String tapUsed = "element.click() on the fund-name node";
        clickCardNode(card);

        if (!waitUntil(() -> isSipDetailsLoadedFor(card), ExecutionProfile.shortWait())) {
            if (isManageSipSwpListingPageVisible()) {
                // Still on the listing: the click was not delivered. Tap the centre of the same card with a W3C pointer.
                Rectangle rect = readSipCards().stream()
                        .filter(candidate -> candidate.index() == card.index())
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("SIP card " + card.summary() + " is no longer on the listing"))
                        .node()
                        .getRect();
                tapUsed = "W3C tap at the node centre after element.click() did not open details";
                new PageScroller(driver, PAGE_TITLE).tapAt(rect.getX() + rect.getWidth() / 2, rect.getY() + rect.getHeight() / 2);
                invalidateVisibleStringsCache();
            }

            if (!waitUntil(() -> isSipDetailsLoadedFor(card), ExecutionProfile.defaultWait())) {
                throw new AssertionError("SIP details page did not load for card " + card.summary()
                        + " (element.click() and a W3C tap at the centre were both tried)"
                        + " | expected Go back + labels " + DETAIL_ANCHOR_LABELS + " + fund name"
                        + " | screenDescs=" + screenDescs());
            }
        }

        openedCard = card;
        ReportLogger.pass("SIP details opened for card " + card.summary() + " using " + tapUsed);
    }

    private void clickCardNode(SipCard card) {
        invalidateVisibleStringsCache();
        try {
            card.node().click();
        } catch (StaleElementReferenceException staleNode) {
            readSipCards().stream()
                    .filter(candidate -> candidate.index() == card.index())
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("SIP card " + card.summary() + " disappeared before it was tapped"))
                    .node()
                    .click();
        }
    }

    /** Descriptions of the whole screen from one page-source read, whitespace-normalised. */
    private List<String> screenDescs() {
        return DescSnapshot.screen(driver).stream().map(entry -> normalizeSpaces(entry.desc())).toList();
    }

    private boolean detailsAnchorsPresent(List<String> descs) {
        return descs.contains("Go back") && descs.containsAll(DETAIL_ANCHOR_LABELS);
    }

    /** Details page of any SIP: "Go back" + the static labels, and not the Transaction History screens. */
    private boolean isSipDetailsPageVisible() {
        List<String> descs = screenDescs();
        return detailsAnchorsPresent(descs)
                && descs.stream().noneMatch(desc -> desc.toLowerCase().contains("transaction history"));
    }

    /** Details page of the tapped card: anchors, the fund name node, and amount and date when the card exposed them. */
    private boolean isSipDetailsLoadedFor(SipCard card) {
        List<String> descs = screenDescs();
        if (!detailsAnchorsPresent(descs) || !descs.contains(card.name())) {
            return false;
        }
        boolean amountMatches = card.amount() == null
                || descs.stream().anyMatch(desc -> compact(desc).equals(compact(card.amount())));
        boolean dateMatches = card.date() == null
                || descs.stream().anyMatch(desc -> desc.equalsIgnoreCase(card.date()));
        return amountMatches && dateMatches;
    }

    private static String compact(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "");
    }

    public void validateSipDetailsPage() {
        validateSipDetailsFields(openedCard);
    }

    /**
     * Field checks on the SIP details page, live data only (no fixed values). Top of page: Investor, Folio No.,
     * Frequency non-blank; Amount matches the rupee pattern; SIP Date, registration/end/next-instalment dates
     * well-formed; card values match when the card exposed them. After a bounded scroll: No of instalments,
     * Autopay ID and SIP ID, "View past instalments", and Invest more / Cancel SIP visible (never tapped).
     * The autopay banner depends on account state: logged when present, never required, never tapped.
     */
    private void validateSipDetailsFields(SipCard card) {
        List<DescSnapshot.Entry> top = DescSnapshot.screen(driver);
        List<String> topDescs = top.stream().map(entry -> normalizeSpaces(entry.desc())).toList();

        if (!detailsAnchorsPresent(topDescs)) {
            throw new AssertionError("SIP details anchors missing: expected Go back + " + DETAIL_ANCHOR_LABELS
                    + " | screenDescs=" + topDescs);
        }
        if (card != null && !topDescs.contains(card.name())) {
            throw new AssertionError("SIP details fund name does not match the tapped card " + card.summary()
                    + " | screenDescs=" + topDescs);
        }
        if (card != null) {
            logValidatedText("SIP details fund", card.name());
        }

        logValidatedText("SIP details Investor", requireDetailValue(top, "Investor", null, "a non-blank investor name"));
        logValidatedText("SIP details Folio No.", requireDetailValue(top, "Folio No.", null, "a non-blank folio value"));

        String amount = requireDetailValue(top, "Amount", AMOUNT_VALUE, "a rupee amount such as ₹ 100");
        if (card != null && card.amount() != null && !compact(amount).equals(compact(card.amount()))) {
            throw new AssertionError("SIP details Amount \"" + amount + "\" does not match the tapped card amount \""
                    + card.amount() + "\"");
        }
        logValidatedText("SIP details Amount", amount);

        logValidatedText("SIP details Frequency", requireDetailValue(top, "Frequency", null, "a non-blank frequency"));

        String sipDate = requireDetailValue(top, "SIP Date", SIP_DATE_VALUE, "a SIP date such as 22nd of every month");
        if (card != null && card.date() != null && !sipDate.equalsIgnoreCase(card.date())) {
            throw new AssertionError("SIP details SIP Date \"" + sipDate + "\" does not match the tapped card date \""
                    + card.date() + "\"");
        }
        logValidatedText("SIP details SIP Date", sipDate);

        if (topDescs.contains("Next instalment due on")) {
            logValidatedText("SIP details Next instalment due on",
                    requireDetailValue(top, "Next instalment due on", FULL_DATE_VALUE, "a date such as 22 Nov 2026"));
        } else {
            ReportLogger.debug("Next instalment due on is not shown for this SIP");
        }
        logValidatedText("SIP details SIP Registration Date",
                requireDetailValue(top, "SIP Registration Date", FULL_DATE_VALUE, "a date such as 12 Nov 2025"));
        logValidatedText("SIP details SIP End Date",
                requireDetailValue(top, "SIP End Date", FULL_DATE_VALUE, "a date such as 22 Oct 2055"));

        if (topDescs.contains("Autopay mandate is pending") || topDescs.contains("Create Now")) {
            ReportLogger.info("Autopay banner is shown (Autopay mandate is pending / Create Now); not required, not tapped");
        } else {
            ReportLogger.info("Autopay banner is not shown for this SIP");
        }

        scrollSipDetailsTo("View past");
        List<DescSnapshot.Entry> bottom = DescSnapshot.screen(driver);
        List<String> bottomDescs = bottom.stream().map(entry -> normalizeSpaces(entry.desc())).toList();

        logValidatedText("SIP details No of instalments",
                requireDetailValue(bottom, "No of instalments", INSTALMENT_PROGRESS, "progress such as 3/359 Completed"));
        logValidatedText("SIP details Autopay ID", requireDetailValue(bottom, "Autopay ID", null, "a non-blank autopay value"));
        logValidatedText("SIP details SIP ID", requireDetailValue(bottom, "SIP ID", null, "a non-blank SIP ID"));

        if (bottomDescs.stream().noneMatch(desc -> desc.toLowerCase().startsWith("view past"))) {
            throw new AssertionError("View past instalments is not shown on SIP details | screenDescs=" + bottomDescs);
        }
        logValidatedText("SIP details link", "View past instalments visible");
        assertActionButtonsInDescs(bottomDescs);
    }

    /** Bounded scroll (PageScroller: slow drags, no fling, at most 40) until a description containing the text shows. */
    private void scrollSipDetailsTo(String text) {
        try {
            new PageScroller(driver, "Go back").scrollUntilVisible(text);
        } catch (IllegalStateException notFound) {
            throw new AssertionError("\"" + text + "\" was not found after a bounded scroll of the SIP details page: "
                    + cleanError(notFound.getMessage()), notFound);
        } finally {
            invalidateVisibleStringsCache();
        }
    }

    /**
     * The value shown for a detail label: the nearest non-label description at or below/right of the label that matches
     * the format (when given). Fails with the label and expectation when there is none.
     */
    private String requireDetailValue(List<DescSnapshot.Entry> entries, String label, Pattern format, String expectation) {
        DescSnapshot.Entry labelEntry = entries.stream()
                .filter(entry -> normalizeSpaces(entry.desc()).equals(label))
                .findFirst()
                .orElseThrow(() -> new AssertionError("SIP details label \"" + label + "\" not found"
                        + " | screenDescs=" + entries.stream().map(entry -> normalizeSpaces(entry.desc())).toList()));

        String best = "";
        long bestDistance = Long.MAX_VALUE;
        for (DescSnapshot.Entry entry : entries) {
            String desc = normalizeSpaces(entry.desc());
            boolean belowOrRight = entry.bounds().top() >= labelEntry.bounds().top() - 10
                    && entry.bounds().left() >= labelEntry.bounds().left() - 40;
            if (desc.isEmpty() || DETAIL_LABELS.contains(desc) || !belowOrRight
                    || (format != null && !format.matcher(desc).matches())) {
                continue;
            }
            long dx = entry.bounds().left() - labelEntry.bounds().left();
            long dy = entry.bounds().top() - labelEntry.bounds().top();
            long distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = desc;
            }
        }

        if (best.isEmpty()) {
            throw new AssertionError("SIP details \"" + label + "\" has no value; expected " + expectation
                    + " | screenDescs=" + entries.stream().map(entry -> normalizeSpaces(entry.desc())).toList());
        }
        return best;
    }

    private void validateDetailsSignal(List<String> values, String[] labels, String logLabel) {
        for (String label : labels) {
            for (int i = 0; i < values.size(); i++) {
                String clean = normalizeSpaces(values.get(i));

                if (clean.equalsIgnoreCase(label) || clean.toLowerCase().contains(label.toLowerCase())) {
                    String value = findNearbyDetailsValue(values, i);
                    logValidatedText(logLabel, clean + (value.isEmpty() ? "" : " = " + value));
                    return;
                }
            }
        }

        throw new AssertionError(logLabel + " not found. Expected labels=" + java.util.Arrays.toString(labels)
                + " | values=" + values);
    }

    private String findNearbyDetailsValue(List<String> values, int labelIndex) {
        int end = Math.min(values.size() - 1, labelIndex + 5);

        for (int i = labelIndex + 1; i <= end; i++) {
            String clean = normalizeSpaces(values.get(i));

            if (clean.isEmpty()) {
                continue;
            }

            if (isKnownSipDetailLabel(clean)) {
                continue;
            }

            return clean;
        }

        return "";
    }

    private boolean isKnownSipDetailLabel(String value) {
        String lower = normalizeSpaces(value).toLowerCase();

        return lower.equals("folio")
                || lower.equals("folio no.")
                || lower.equals("amount")
                || lower.equals("frequency")
                || lower.contains("instalment")
                || lower.contains("installment")
                || lower.equals("view past investments")
                || lower.equals("view past instalments")
                || lower.equals("view past installments")
                || lower.equals("invest more")
                || lower.equals("cancel sip");
    }

    private void validateViewPastInstalmentsLinkVisible() {
        String matched = findViewPastInstalmentsTextOnCurrentScreen();

        if (!matched.isEmpty()) {
            logValidatedText("View past instalments link", matched);
            return;
        }

        throw new AssertionError("View past instalments/investments link not visible"
                + " | expectedAny=[View past instalments, View past installments, View past investments]"
                + " | values=" + collectVisibleStrings());
    }

    private boolean tapViewPastInstalmentsLink() {
        if (findViewPastInstalmentsTextOnCurrentScreen().isEmpty()) {
            scrollSipDetailsTo("View past");
        }

        String[] labels = new String[]{
                "View past instalments",
                "View past installments",
                "View past investments"
        };

        for (String label : labels) {
            // tapIfVisible taps once and logs "Tapped: <label>" itself; the caller then waits for Transaction History.
            if (tapIfVisible(byDesc(label), label)) {
                return true;
            }
        }

        for (String label : labels) {
            WebElement viewPast = findVisibleTextElement(label);
            if (viewPast != null) {
                tapElementCenter(viewPast);
                ReportLogger.pass("Tapped visible link: " + label);
                return true;
            }
        }

        /*
         * Future-safe fallback: App copy may change between
         * instalments/installments/investments. Only tap an element that contains
         * both "View past" and one of the valid SIP history keywords.
         */
        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element));
                    String lower = readable.toLowerCase();

                    if (lower.contains("view past")
                            && (lower.contains("instalment")
                            || lower.contains("installment")
                            || lower.contains("investment"))) {
                        tapElementCenter(element);
                        ReportLogger.pass("Tapped visible View past SIP history link: " + readable);
                        return true;
                    }

                } catch (Exception ignored) {
                    // Continue scanning fresh visible elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("View past SIP history scan skipped: " + cleanError(e.getMessage()));
        }

        return false;
    }

    private String findViewPastInstalmentsTextOnCurrentScreen() {
        String[] labels = new String[]{
                "View past instalments",
                "View past installments",
                "View past investments"
        };

        List<String> values = collectVisibleStrings();

        for (String label : labels) {
            String expected = normalizeSpaces(label).toLowerCase();

            for (String value : values) {
                String clean = normalizeSpaces(value);
                String lower = clean.toLowerCase();

                if (lower.equals(expected) || lower.contains(expected)) {
                    return clean;
                }
            }
        }

        for (String value : values) {
            String clean = normalizeSpaces(value);
            String lower = clean.toLowerCase();

            if (lower.contains("view past")
                    && (lower.contains("instalment")
                    || lower.contains("installment")
                    || lower.contains("investment"))) {
                return clean;
            }
        }

        return "";
    }

    // =========================================================
    // MSS_006 - VIEW PAST INVESTMENTS
    // =========================================================

    public void openPastInvestmentsAndValidateTransactionHistory() {
        try {
            ReportLogger.step("Opening View past investments and validating Transaction History");

            recoverSipDetailsPageIfNeeded();

            if (!tapViewPastInstalmentsLink()) {
                throw new AssertionError("View past instalments/investments link not found on SIP details page"
                        + " | values=" + collectVisibleStrings());
            }

            waitForTransactionHistoryPage();
            validateTransactionHistoryPage();

            ReportLogger.pass("Transaction History page opened and validated successfully");
        } catch (Exception e) {
            throw new AssertionError("View past instalments validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void waitForTransactionHistoryPage() {
        if (!waitUntil(this::isTransactionHistoryPageVisible, ExecutionProfile.defaultWait())) {
            throw new AssertionError("Transaction History page did not load | values=" + collectVisibleStrings());
        }

        ReportLogger.pass("Transaction History page is ready");
    }

    private boolean isTransactionHistoryPageVisible() {
        // The Funds/Stocks/NPS asset tabs alone do not prove it: the Update Transactions page shows them too (fixture 10).
        return pageHasText("Transaction History")
                || (pageHasText("Your Orders") && pageHasText("All Transactions"));
    }

    /**
     * Structure of Transaction History (fixtures 06 and 07).
     * Your Orders (default tab, scoped to this SIP): title, both tabs, Sort and Filters, the "fund + SIP ID" header, and
     * NO asset tabs and NO Update Transactions. All Transactions: the asset tabs, Update Transactions and the Funds filter,
     * which moved here from Your Orders: tapping Funds shows at least one row or an empty state.
     * The default tab is restored at the end so later cases start from Your Orders.
     */
    private void validateTransactionHistoryPage() {
        assertTextVisibleFlexible("Transaction History", "Transaction History title");
        selectHistoryTab(HistoryTab.YOUR_ORDERS);

        requireVisible(TAB_YOUR_ORDERS, "Your Orders tab");
        requireVisible(TAB_ALL_TRANSACTIONS, "All Transactions tab");
        requireVisible(byDesc("Sort"), "Sort control");
        requireVisible(byDesc("Filters"), "Filters control");

        String scopeFund = readSipScopeFund();
        logValidatedText("Your Orders SIP scope (fund)", scopeFund);
        if (openedCard != null && !scopeFund.equalsIgnoreCase(openedCard.name())) {
            throw new AssertionError("Your Orders is scoped to \"" + scopeFund + "\" but the SIP opened from the listing is \""
                    + openedCard.name() + "\"");
        }

        if (isVisible(ASSET_TAB_FUNDS)) {
            throw new AssertionError("The Funds asset tab is shown on Your Orders; asset tabs belong only to All Transactions"
                    + " | screenDescs=" + screenDescs());
        }
        if (isVisible(UPDATE_TRANSACTIONS)) {
            throw new AssertionError("Update Transactions is shown on Your Orders; it belongs only to All Transactions"
                    + " | screenDescs=" + screenDescs());
        }

        validateFundsFilterUnderAllTransactions();
        selectHistoryTab(HistoryTab.YOUR_ORDERS);
    }

    /** All Transactions: asset tabs, Update Transactions, then the Funds tab shows rows or an empty state. */
    private void validateFundsFilterUnderAllTransactions() {
        selectHistoryTab(HistoryTab.ALL_TRANSACTIONS);

        requireVisible(ASSET_TAB_FUNDS, "Funds asset tab (All Transactions)");
        requireVisible(UPDATE_TRANSACTIONS, "Update Transactions (All Transactions)");
        for (String tab : new String[]{"Stocks & ETFs,", "NPS,", "Bonds & FDs,"}) {
            logOptionalAsset(tab);
        }

        if (!tapIfVisible(ASSET_TAB_FUNDS, "Funds asset tab")) {
            throw new AssertionError("Funds asset tab disappeared before it was tapped | screenDescs=" + screenDescs());
        }
        List<HistoryRow> rows = waitForRowsOrEmptyState("after tapping the Funds asset tab under All Transactions");
        logValidatedText("All Transactions > Funds",
                rows.isEmpty() ? "empty state (a valid result)" : rows.size() + " visible row(s)");
    }

    private void logOptionalAsset(String descPrefix) {
        if (isVisible(byDescStartsWith(descPrefix))) {
            logValidatedText("All Transactions asset tab", descPrefix.replace(",", ""));
        } else {
            ReportLogger.debug("Asset tab \"" + descPrefix + "\" is not on screen (the tab strip scrolls); skipped");
        }
    }

    // =========================================================
    // MSS_007 - RETURN TO SIP DETAILS
    // =========================================================

    public void returnBackToSipDetails() {
        try {
            ReportLogger.step("Returning back to SIP details page");

            // Own precondition: Transaction History opened from this SIP's details page.
            recoverTransactionHistoryPageIfNeeded();

            pressBackSilently();

            if (!waitUntil(this::isSipDetailsPageVisible, ExecutionProfile.defaultWait())) {
                throw new AssertionError("Did not return to SIP details page after back. Values=" + collectVisibleStrings());
            }

            ReportLogger.pass("Returned back to SIP details page");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("Back to SIP details failed: " + cleanError(e.getMessage()), e);
        }
    }

    // =========================================================
    // MSS_008 - RETURN TO LISTING
    // =========================================================

    public void returnBackToSipSwpListing() {
        try {
            ReportLogger.step("Returning back to Your SIPs/SWPs listing page");

            // Own precondition: the SIP details page is open.
            recoverSipDetailsPageIfNeeded();

            pressBackSilently();

            if (!waitUntil(this::isManageSipSwpListingPageVisible, ExecutionProfile.defaultWait())) {
                throw new AssertionError("Unable to return to Your SIPs/SWPs listing page. Values=" + collectVisibleStrings());
            }

            ReportLogger.pass("Returned back to Your SIPs/SWPs listing page");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("Back to Manage SIP/SWP listing failed: " + cleanError(e.getMessage()), e);
        }
    }

    // =========================================================
    // MSS_009 - SWP TAB
    // =========================================================

    public void verifySwpTabSwitch() {
        try {
            ReportLogger.step("Validating SWP tab switch");

            recoverManageSipSwpListingIfNeeded();

            if (!tapIfVisible(byDesc(SWP_TAB), "SWP tab")) {
                WebElement swpTab = findVisibleTextElement(SWP_TAB);
                if (swpTab == null) {
                    throw new AssertionError("SWP tab not found on listing page");
                }
                tapElementCenter(swpTab);
            }

            By swpEmptyState = byDescStartsWith(NO_ACTIVE_SWPS_PREFIX);
            if (waitUntil(() -> isVisible(swpEmptyState), ExecutionProfile.shortWait())) {
                logValidatedText("SWP tab content", "empty state (no active SWPs) - a valid result");
            }

            assertTextVisibleFlexible(SWP_TAB, "SWP selected/visible tab");

            List<String> values = collectVisibleStrings();
            boolean hasSwpEvidence = false;

            for (String value : values) {
                String lower = normalizeSpaces(value).toLowerCase();

                if (lower.contains("swp")
                        || lower.contains("withdraw")
                        || lower.contains("no swp")
                        || lower.contains("no active")) {
                    hasSwpEvidence = true;
                    logValidatedText("SWP tab visible content", normalizeSpaces(value));
                    break;
                }
            }

            if (!hasSwpEvidence) {
                ReportLogger.debug("SWP-specific content not exposed, but SWP tab is visible. Values=" + values);
            }

            ReportLogger.pass("SWP tab switch validated successfully");
        } catch (Exception e) {
            throw new AssertionError("SWP tab validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    // =========================================================
    // MSS_010 - ACTION BUTTONS VISIBLE ONLY
    // =========================================================

    public void verifyActionButtonsVisibleOnly() {
        try {
            ReportLogger.step("Validating SIP action buttons visibility only");

            recoverSipDetailsPageIfNeeded();
            validateActionButtonsVisibleOnly();

            ReportLogger.pass("SIP action buttons are visible. No destructive action tapped.");
        } catch (Exception e) {
            throw new AssertionError("SIP action buttons visibility validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void validateActionButtonsVisibleOnly() {
        assertActionButtonsInDescs(screenDescs());
    }

    /** Invest more and Cancel SIP must be present in the screen descriptions; they are never tapped. */
    private void assertActionButtonsInDescs(List<String> descs) {
        ReportLogger.step("Validating action buttons visible only. Cancel SIP and Invest more will not be tapped.");

        if (descs.stream().noneMatch(desc -> desc.equalsIgnoreCase("Invest more"))) {
            throw new AssertionError("Invest more button not visible on SIP details page. Values=" + descs);
        }

        if (descs.stream().noneMatch(desc -> desc.equalsIgnoreCase("Cancel SIP"))) {
            throw new AssertionError("Cancel SIP button not visible on SIP details page. Values=" + descs);
        }

        logValidatedText("SIP action button", "Invest more visible - not tapped");
        logValidatedText("SIP action button", "Cancel SIP visible - not tapped");
    }


    // =========================================================
    // MSS_011 - STRICT SIP DETAILS FIELD MAPPING
    // =========================================================

    public void verifyStrictSipDetailsFieldMapping() {
        try {
            ReportLogger.step("Validating strict SIP details field mapping");

            recoverSipDetailsPageIfNeeded();
            validateStrictSipDetailsFieldMappingOnCurrentScreen();

            ReportLogger.pass("Strict SIP details field mapping validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Strict SIP details field mapping failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void validateStrictSipDetailsFieldMappingOnCurrentScreen() {
        validateSipDetailsFields(openedCard);
    }

    // =========================================================
    // MSS_012 - PAST INSTALMENTS LIST AND APPLIED FILTER
    // =========================================================

    public void verifyPastInstalmentsListAndAppliedFilter() {
        try {
            ReportLogger.step("Validating past instalments list, applied filter and transaction row");

            recoverSipDetailsPageIfNeeded();

            if (!isTransactionHistoryPageVisible()) {
                if (!tapViewPastInstalmentsLink()) {
                    throw new AssertionError("View past instalments/investments link not found before list validation"
                            + " | values=" + collectVisibleStrings());
                }
                waitForTransactionHistoryPage();
            }

            // Structure, and the Funds filter under All Transactions (moved there from Your Orders).
            validateTransactionHistoryPage();
            // SIP-scoped checks stay on Your Orders.
            validateSipScopedRows();

            ReportLogger.pass("Past instalments list and applied filter validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Past instalments list/filter validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    /** Your Orders is scoped to the SIP: at least one row, and every row is for the SIP's fund (the header fund). */
    private void validateSipScopedRows() {
        selectHistoryTab(HistoryTab.YOUR_ORDERS);

        String scopeFund = readSipScopeFund();
        List<HistoryRow> rows = waitForRows("Your Orders shows no transaction row for this SIP");
        for (HistoryRow row : rows) {
            if (!row.fund().equalsIgnoreCase(scopeFund)) {
                throw new AssertionError("Your Orders row is not for the SIP's fund \"" + scopeFund + "\": " + row.summary());
            }
        }
        logValidatedText("Your Orders rows", rows.size() + " visible, all for " + scopeFund);
        validateHistoryRowFields(rows.get(0), "first row");
    }

    // =========================================================
    // MSS_013 - OPEN FIRST PAST INSTALMENT TRANSACTION DETAILS
    // =========================================================

    public void openFirstPastInstalmentAndValidateTransactionDetails() {
        try {
            ReportLogger.step("Opening first past instalment and validating transaction details");

            recoverTransactionHistoryPageIfNeeded();

            HistoryRow row = openFirstHistoryRow();
            validateTransactionDetailPage(row.status());

            ReportLogger.pass("First past instalment transaction details validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Past instalment transaction detail validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void waitForTransactionDetailPage() {
        if (!waitUntil(this::isTransactionDetailPageVisible, ExecutionProfile.defaultWait())) {
            throw new AssertionError("Transaction detail page did not load. Values=" + collectVisibleStrings());
        }

        ReportLogger.pass("Transaction detail page is ready");
    }

    /**
     * Transaction detail (fixture 09), live data only: header status (the description just above "Investor : <name>"),
     * the investor, the header amount, the "Label\nvalue" fields, then the status-dependent actions. Timeline and failure
     * reason are logged when shown. The row's status from the list is logged next to the detail status, not asserted.
     */
    private void validateTransactionDetailPage(String listRowStatus) {
        TxnDetail detail = readTransactionDetail();

        logValidatedText("Transaction detail status", detail.status());
        if (listRowStatus != null && !listRowStatus.equalsIgnoreCase(detail.status())) {
            ReportLogger.info("Status differs: list row \"" + listRowStatus + "\" / detail header \"" + detail.status() + "\"");
        }
        logValidatedText("Transaction detail investor", detail.investor());
        if (sipTestInvestor != null && !sipTestInvestor.equalsIgnoreCase(detail.investor())) {
            ReportLogger.info("Detail investor \"" + detail.investor() + "\" differs from the selected investor \"" + sipTestInvestor + "\"");
        }

        String amount = detail.descs().stream().filter(desc -> ROW_AMOUNT.matcher(desc).matches()).findFirst().orElse("");
        if (amount.isEmpty()) {
            throw new AssertionError("Transaction detail header amount not found | screenDescs=" + detail.descs());
        }
        logValidatedText("Transaction detail amount", amount);

        for (String label : new String[]{"Order Type", "Folio", "Price per unit", "No. of units", "TXN ID"}) {
            logValidatedText("Transaction detail " + label, requireDetailField(detail, label));
        }
        String orderVia = detailField(detail, "ORDER via");
        if (orderVia.isEmpty()) {
            ReportLogger.debug("ORDER via is not shown on this transaction detail");
        } else {
            logValidatedText("Transaction detail ORDER via", orderVia);
        }

        for (String milestone : detail.descs()) {
            if (milestone.equals("SIP Registered") || (milestone.startsWith("Order ") && !milestone.startsWith("Order Type"))
                    || milestone.startsWith("Failure reason")) {
                logValidatedText("Transaction detail timeline", milestone);
            }
        }

        validateTransactionDetailActions(detail);
    }

    // =========================================================
    // MSS_014 - TRANSACTION DETAIL ACTION BUTTONS VISIBLE ONLY
    // =========================================================

    public void verifyTransactionDetailActionButtonsVisibleOnly() {
        try {
            ReportLogger.step("Validating transaction detail actions for the transaction status (visible only)");

            recoverTransactionDetailPageIfNeeded();
            validateTransactionDetailActionButtonsVisibleOnly();

            ReportLogger.pass("Transaction detail actions match the status. Nothing was tapped.");
        } catch (Exception e) {
            throw new AssertionError("Transaction detail action button validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void validateTransactionDetailActionButtonsVisibleOnly() {
        validateTransactionDetailActions(readTransactionDetail());
    }

    /**
     * Edit depends on the transaction status. Failed (fixture 09) or Cancelled: Edit must be ABSENT and "Need help?" present
     * (it sits below the fold, so a bounded scroll finds it). Other statuses: see the TODO below. Nothing is tapped.
     */
    private void validateTransactionDetailActions(TxnDetail detail) {
        String status = detail.status();
        boolean editNotOffered = status.equalsIgnoreCase("Failed") || status.equalsIgnoreCase("Cancelled")
                || status.equalsIgnoreCase("Canceled");

        if (!editNotOffered) {
            // TODO(prd-edit-statuses): the PRD does not say which statuses offer Edit; only a Failed order is captured
            //  (fixture 09). Until it does, a non-Failed/Cancelled order keeps the old expectation (Edit visible).
            ReportLogger.info("Transaction status \"" + status + "\": expecting Edit to be visible (TODO(prd-edit-statuses))");
            if (!detail.descs().contains("Edit")) {
                throw new AssertionError("Edit button not visible on a \"" + status + "\" transaction detail (TODO(prd-edit-statuses))"
                        + " | screenDescs=" + detail.descs());
            }
            logValidatedText("Transaction detail action (status " + status + ")", "Edit visible only - not tapped");
            return;
        }

        List<String> descs = detail.descs();
        if (descs.contains("Edit")) {
            throw new AssertionError("Edit is shown on a " + status + " transaction; it must be absent | screenDescs=" + descs);
        }
        if (!descs.contains("Need help?")) {
            scrollDetailPageTo("Need help?");
            descs = screenDescs();
            if (descs.contains("Edit")) {
                throw new AssertionError("Edit is shown on a " + status + " transaction; it must be absent | screenDescs=" + descs);
            }
        }
        if (!descs.contains("Need help?")) {
            throw new AssertionError("Need help? is not shown on a " + status + " transaction | screenDescs=" + descs);
        }
        logValidatedText("Transaction detail action (status " + status + ")", "Edit absent, Need help? visible - not tapped");
    }

    // =========================================================
    // MSS_015 - RETURN FROM TRANSACTION DETAIL TO SIP DETAILS
    // =========================================================

    
    public void returnBackFromTransactionDetailToSipDetails() {
        try {
            ReportLogger.step("Returning from transaction detail/history to real SIP details page");

            // Own precondition: a transaction detail page opened from this SIP's past instalments.
            recoverTransactionDetailPageIfNeeded();

            for (int attempt = 1; attempt <= 4; attempt++) {
                if (isSipDetailsPageVisible()) {
                    ReportLogger.pass("Real SIP details page is visible after returning from transaction detail/history");
                    return;
                }

                ReportLogger.step("Pressing back towards SIP details | attempt=" + attempt);
                pressBackSilently();
                waitUntil(() -> isSipDetailsPageVisible() || isTransactionHistoryPageVisible(), ExecutionProfile.shortWait());
            }

            if (isSipDetailsPageVisible()) {
                ReportLogger.pass("Returned to real SIP details page from transaction detail/history");
                return;
            }

            throw new AssertionError("Unable to return from transaction detail/history to real SIP details. Values="
                    + collectVisibleStrings());
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("Return from transaction detail/history to SIP details failed: "
                    + cleanError(e.getMessage()), e);
        }
    }


    // =========================================================
    // MSS_016 - TRANSACTION HISTORY SORT BOTTOM SHEET
    // =========================================================

    public void verifyTransactionHistorySortBottomSheet() {
        try {
            ReportLogger.step("Validating Transaction History Sort bottom sheet");

            recoverTransactionHistoryPageIfNeeded();
            openTransactionHistorySortUi();
            validateTransactionHistorySortUi();
            closeTransactionHistoryOverlayAndVerifyHistory("Sort bottom sheet");

            ReportLogger.pass("Transaction History Sort bottom sheet validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Transaction History Sort bottom sheet validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void openTransactionHistorySortUi() {
        ReportLogger.step("Opening Sort control from Transaction History");

        recoverTransactionHistoryPageIfNeeded();

        if (!tapTransactionHistoryControl(new String[]{"Sort", "Sort By", "Sort by"}, "Sort")) {
            throw new AssertionError("Sort control not found on Transaction History page. Values=" + collectVisibleStrings());
        }

        waitForSortUi();
    }

    private void waitForSortUi() {
        for (int attempt = 1; attempt <= 8; attempt++) {
            if (isTransactionHistorySortUiVisible()) {
                ReportLogger.pass("Transaction History Sort UI is visible");
                return;
            }

            sleep(600);
        }

        throw new AssertionError("Sort UI did not open. Values=" + collectVisibleStrings());
    }

    
    private boolean isTransactionHistorySortUiVisible() {
        List<String> values = collectVisibleStrings();

        boolean hasSortHeader = containsAnyValue(values, new String[]{
                "Sort by",
                "Sort By",
                "Sort transactions",
                "Sort Transactions"
        });

        boolean hasSortOption = containsAnyValue(values, new String[]{
                "Date",
                "Amount",
                "Newest",
                "Oldest",
                "Latest",
                "Date - Newest",
                "Date - Oldest",
                "Amount - High",
                "Amount - Low",
                "High to Low",
                "Low to High"
        });

        boolean hasAction = containsAnyValue(values, new String[]{
                "Done",
                "Apply",
                "Cancel",
                "Reset"
        });

        return hasSortHeader || (hasSortOption && hasAction);
    }
    
    private void validateTransactionHistorySortUi() {
        List<String> values = collectVisibleStrings();

        String sortHeader = findFirstContainsValue(values, new String[]{
                "Sort by",
                "Sort By",
                "Sort transactions",
                "Sort Transactions"
        });

        if (!sortHeader.isEmpty()) {
            logValidatedText("Transaction History Sort header", sortHeader);
        } else {
            throw new AssertionError("Sort header is not visible. Values=" + values);
        }

        String sortOption = findFirstExactOrContainsValue(values, new String[]{
                "Date",
                "Amount",
                "Newest",
                "Oldest",
                "Latest",
                "Date - Newest",
                "Date - Oldest",
                "Amount - High",
                "Amount - Low",
                "High to Low",
                "Low to High"
        });

        if (!sortOption.isEmpty()) {
            logValidatedText("Transaction History Sort option", sortOption);
        } else {
            throw new AssertionError("No real Sort option is visible/exposed. Expected Date/Amount/Newest/Oldest option. Values=" + values);
        }

        String action = findFirstContainsValue(values, new String[]{
                "Done",
                "Apply",
                "Cancel",
                "Reset"
        });

        if (!action.isEmpty()) {
            logValidatedText("Transaction History Sort action", action);
        } else {
            throw new AssertionError("Sort action button is not visible. Values=" + values);
        }
    }
    // =========================================================
    // MSS_017 - TRANSACTION HISTORY FILTERS SCREEN
    // =========================================================

    private static final List<String> FILTER_CATEGORIES = List.of("Date", "Fund Name", "Transaction Type", "Status");
    private static final List<String> FILTER_DATE_PRESETS = List.of(
            "Last one month", "Last three month", "Last six month", "Last one year");
    private static final List<String> FILTER_TRANSACTION_TYPES = List.of(
            "Buy Investment", "SIP/Systematic Investment", "Redemption", "SWP Redemption", "SIP Cancellation",
            "SIP Registration", "Switch", "SWP Cancellation", "SWP Registration");
    private static final List<String> FILTER_STATUSES = List.of("Completed", "Pending", "Failed", "Cancelled");
    /** Descriptions of the Add Filter screen that are not fund options (fixture 08). */
    private static final Set<String> FILTER_NON_FUND_DESCS = Set.of(
            "Date", "Fund Name", "Transaction Type", "Status", "All", "OR", "From", "To", "Enter Date", "Apply Filters",
            "Add Filter", "Go back",
            "Last one month", "Last three month", "Last six month", "Last one year",
            "Buy Investment", "SIP/Systematic Investment", "Redemption", "SWP Redemption", "SIP Cancellation",
            "SIP Registration", "Switch", "SWP Cancellation", "SWP Registration",
            "Completed", "Pending", "Failed", "Cancelled");

    /**
     * Filters (fixture 08): open Filters, wait for "Add Filter", check the options of each category, select one Status
     * option, Apply Filters, then Transaction History shows rows that all have that status, or an empty state.
     * Fund names are live data and are not asserted. The status picked is the first row's status when it is one of the
     * four, so the filtered list is expected to keep that row.
     */
    public void verifyTransactionHistoryFiltersScreen() {
        try {
            ReportLogger.step("Validating Transaction History Filters/Add Filter screen");

            recoverTransactionHistoryPageIfNeeded();
            selectHistoryTab(HistoryTab.YOUR_ORDERS);

            List<HistoryRow> before = waitForRowsOrEmptyState("before opening Filters");
            String chosenStatus = before.isEmpty() || !FILTER_STATUSES.contains(before.get(0).status())
                    ? "Completed" : before.get(0).status();

            openAddFilterScreen();
            for (String category : FILTER_CATEGORIES) {
                assertFilterCategoryOptions(category);
            }

            // TODO(filter-checked-state): fixture 08 did not capture the checked state of an option or the applied-filter
            //  UI, so the toggle semantics (option replaces "All") are assumed; the rows assertion below shows it if wrong.
            if (!tapIfVisible(byDesc(chosenStatus), "Status option " + chosenStatus)) {
                throw new AssertionError("Status option \"" + chosenStatus + "\" not found | screenDescs=" + screenDescs());
            }
            if (!tapIfVisible(byDesc("Apply Filters"), "Apply Filters")) {
                throw new AssertionError("Apply Filters not found | screenDescs=" + screenDescs());
            }

            if (!waitUntil(() -> isTransactionHistoryPageVisible() && !isVisible(byDesc("Add Filter")),
                    ExecutionProfile.defaultWait())) {
                throw new AssertionError("Transaction History was not shown after Apply Filters | screenDescs=" + screenDescs());
            }
            List<HistoryRow> filtered = waitForRowsOrEmptyState("after applying the Status filter " + chosenStatus);
            for (HistoryRow row : filtered) {
                if (!row.status().equalsIgnoreCase(chosenStatus)) {
                    throw new AssertionError("Status filter \"" + chosenStatus + "\" applied but a row has another status: "
                            + row.summary());
                }
            }
            logValidatedText("Status filter " + chosenStatus,
                    filtered.isEmpty() ? "empty state (a valid result)" : filtered.size() + " visible row(s), all " + chosenStatus);

            ReportLogger.pass("Transaction History Filters screen validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Transaction History Filters screen validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void openAddFilterScreen() {
        ReportLogger.step("Opening Filters control from Transaction History");

        if (!tapIfVisible(byDesc("Filters"), "Filters control")) {
            throw new AssertionError("Filters control not found on Transaction History | screenDescs=" + screenDescs());
        }
        if (!waitUntil(() -> isVisible(byDesc("Add Filter")), ExecutionProfile.defaultWait())) {
            throw new AssertionError("Add Filter screen did not open | screenDescs=" + screenDescs());
        }
        ReportLogger.pass("Add Filter screen is visible");
    }

    /** The "All" row of a category pane (fixture 08): one ImageView holding the checkbox (left) and the expand chevron (right). */
    private static final By FILTER_ALL_ROW = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.ImageView\").description(\"All\")");
    /** Chevron tap points as a fraction of the "All" row's width, measured from its right edge (first try, then the retry). */
    private static final double CHEVRON_FROM_RIGHT_FIRST = 0.06;
    private static final double CHEVRON_FROM_RIGHT_RETRY = 0.03;

    /**
     * Taps one category of Add Filter, expands its option list when it is collapsed, and checks the options (fixture 08).
     * Never taps an option, Enter Date, or the checkbox side of "All".
     */
    private void assertFilterCategoryOptions(String category) {
        if (!tapIfVisible(byDesc(category), "Add Filter category " + category)) {
            throw new AssertionError("Add Filter category \"" + category + "\" not found | screenDescs=" + screenDescs());
        }

        List<String> expected = switch (category) {
            case "Date" -> {
                List<String> date = new ArrayList<>(FILTER_DATE_PRESETS);
                date.add("From");
                date.add("To");
                yield date;
            }
            case "Transaction Type" -> FILTER_TRANSACTION_TYPES;
            case "Status" -> FILTER_STATUSES;
            default -> List.of();
        };

        // The right pane is ready when its options or its "All" row are shown.
        if (!waitUntil(() -> filterOptionsShown(category, expected) || isVisible(FILTER_ALL_ROW), ExecutionProfile.shortWait())) {
            throw new AssertionError("Add Filter > " + category + " pane did not show its options or its \"All\" row"
                    + " | screenDescs=" + screenDescs());
        }
        expandFilterCategoryIfCollapsed(category, expected);

        if (category.equals("Fund Name")) {
            List<String> funds = new ArrayList<>();
            boolean shown = waitUntil(() -> {
                funds.clear();
                funds.addAll(fundOptions(screenDescs()));
                return !funds.isEmpty();
            }, ExecutionProfile.shortWait());
            if (!shown) {
                throw new AssertionError("Fund Name shows no fund option | screenDescs=" + screenDescs());
            }
            logValidatedText("Add Filter > Fund Name", funds.size() + " fund option(s)");
            return;
        }

        List<String> missing = new ArrayList<>();
        boolean shown = waitUntil(() -> {
            List<String> descs = screenDescs();
            missing.clear();
            expected.stream().filter(option -> !descs.contains(option)).forEach(missing::add);
            if (category.equals("Date") && descs.stream().filter("Enter Date"::equals).count() < 2) {
                missing.add("Enter Date (x2, From/To)");
            }
            return missing.isEmpty();
        }, ExecutionProfile.shortWait());
        if (!shown) {
            throw new AssertionError("Add Filter > " + category + " is missing " + missing + " | screenDescs=" + screenDescs());
        }
        logValidatedText("Add Filter > " + category, expected.size() + " expected option(s) visible");
    }

    /** True when the category's option nodes are on screen (Fund Name: any node that is not a known label). */
    private boolean filterOptionsShown(String category, List<String> expected) {
        List<String> descs = screenDescs();
        return category.equals("Fund Name")
                ? !fundOptions(descs).isEmpty()
                : expected.stream().anyMatch(descs::contains);
    }

    /**
     * Expands the category only when it is collapsed (only "All" showing). The chevron is at the right edge of the "All"
     * row, so the row's rect is read and a W3C tap lands 6% of the width in from the right edge, at the vertical centre; if
     * no option appears, once more at 3%. The left half (the checkbox) is never tapped. When the row exposes a checked
     * state it must be unchanged afterwards; when it does not, that is logged.
     */
    private void expandFilterCategoryIfCollapsed(String category, List<String> expected) {
        if (filterOptionsShown(category, expected)) {
            ReportLogger.pass("Add Filter > " + category + ": options are already shown (not collapsed)");
            return;
        }

        WebElement allRow = findVisibleElement(FILTER_ALL_ROW);
        if (allRow == null) {
            throw new AssertionError("Add Filter > " + category + " is collapsed but its \"All\" row was not found"
                    + " | screenDescs=" + screenDescs());
        }
        Rectangle row = allRow.getRect();
        String stateBefore = allRowState(allRow);

        for (double fromRight : new double[]{CHEVRON_FROM_RIGHT_FIRST, CHEVRON_FROM_RIGHT_RETRY}) {
            int x = row.getX() + row.getWidth() - (int) Math.round(row.getWidth() * fromRight);
            int y = row.getY() + row.getHeight() / 2;
            if (x <= row.getX() + row.getWidth() / 2) {
                throw new AssertionError("Refusing to tap the left half of the \"All\" row (checkbox side): x=" + x + " row=" + row);
            }
            ReportLogger.step("Add Filter > " + category + " is collapsed: tapping the chevron of \"All\" at x=" + x + " y=" + y
                    + " (" + Math.round(fromRight * 100) + "% in from the right edge of " + row + ")");
            tapByCoordinates(x, y);

            boolean expanded = waitUntil(() -> filterOptionsShown(category, expected),
                    fromRight == CHEVRON_FROM_RIGHT_FIRST ? ExecutionProfile.defaultWait() : ExecutionProfile.shortWait());
            if (expanded) {
                verifyAllRowNotToggled(category, stateBefore);
                return;
            }
        }
        // Still collapsed: the caller's own wait fails with the category's message.
        ReportLogger.info("Add Filter > " + category + " is still collapsed after tapping the chevron at 6% and 3%");
    }

    /** "checked=..;selected=.." when the row is checkable (the state can be compared), "" when the row does not expose a state. */
    private String allRowState(WebElement allRow) {
        if (allRow == null) {
            return "";
        }
        try {
            if (!"true".equals(allRow.getAttribute("checkable"))) {
                return "";
            }
            return "checked=" + allRow.getAttribute("checked") + ";selected=" + allRow.getAttribute("selected");
        } catch (StaleElementReferenceException staleNode) {
            return "";
        }
    }

    private void verifyAllRowNotToggled(String category, String stateBefore) {
        String stateAfter = allRowState(findVisibleElement(FILTER_ALL_ROW));
        if (stateBefore.isEmpty() || stateAfter.isEmpty()) {
            ReportLogger.info("Add Filter > " + category + ": the \"All\" row does not expose a checked state (checkable is not true);"
                    + " \"not toggled\" cannot be verified, only that the left/checkbox half was never tapped");
            return;
        }
        if (!stateBefore.equals(stateAfter)) {
            throw new AssertionError("Add Filter > " + category + ": expanding toggled the \"All\" checkbox (before "
                    + stateBefore + ", after " + stateAfter + ")");
        }
        logValidatedText("Add Filter > " + category + " \"All\" checkbox", "unchanged after expanding (" + stateAfter + ")");
    }

    private List<String> fundOptions(List<String> descs) {
        return descs.stream()
                .filter(desc -> !desc.isBlank()
                        && !FILTER_NON_FUND_DESCS.contains(desc)
                        && !desc.contains("Shows investor selection list"))
                .toList();
    }

    // =========================================================
    // MSS_018 - UPDATE TRANSACTIONS PAGE AND RETURN
    // Evidence: fixtures/manage-sip-swp 07 (All Transactions, "Update Transactions"), 10 (the page).
    // =========================================================

    /** Update Transactions page anchor (fixture 10): this Button starts a real CAS import, so it is only ever looked at. */
    private static final By UPDATE_HOLDINGS_BUTTON = AppiumBy.androidUIAutomator(
            "new UiSelector().className(\"android.widget.Button\").description(\"Update Mutual Fund Holdings\")");

    public void verifyUpdateTransactionsPageAndReturn() {
        try {
            ReportLogger.step("Validating Update Transactions page and safe return");

            recoverTransactionHistoryPageIfNeeded();
            selectHistoryTab(HistoryTab.ALL_TRANSACTIONS);

            if (!waitUntil(() -> isVisible(UPDATE_TRANSACTIONS), ExecutionProfile.shortWait())) {
                throw new AssertionError("Update Transactions is not shown under All Transactions | screenDescs=" + screenDescs());
            }
            if (!tapIfVisible(UPDATE_TRANSACTIONS, "Update Transactions")) {
                throw new AssertionError("Update Transactions disappeared before it was tapped | screenDescs=" + screenDescs());
            }

            if (!waitUntil(this::isUpdateTransactionsPageVisible, ExecutionProfile.defaultWait())) {
                throw new AssertionError("Update Transactions page did not open: expected \"Import your funds\","
                        + " \"Directly import CAS from MF Central\" and the Update Mutual Fund Holdings button"
                        + " | screenDescs=" + screenDescs());
            }
            logValidatedText("Update Transactions page", "Import your funds, Directly import CAS from MF Central,"
                    + " Update Mutual Fund Holdings button (not tapped)");
            logUpdateTransactionsLiveValues();

            backWithinApp("Update Transactions -> Transaction History");
            if (!waitUntil(() -> isTransactionHistoryPageVisible() && !isUpdateTransactionsPageVisible(),
                    ExecutionProfile.defaultWait())) {
                throw new AssertionError("Transaction History is not shown after back from Update Transactions"
                        + " | screenDescs=" + screenDescs());
            }

            ReportLogger.pass("Update Transactions page validated successfully without starting import/update action");
        } catch (Exception e) {
            throw new AssertionError("Update Transactions page validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    /** Positive anchor of fixture 10. Transaction History has an "Update Transactions" action but none of these. */
    private boolean isUpdateTransactionsPageVisible() {
        List<String> descs = screenDescs();
        return descs.contains("Import your funds")
                && descs.contains("Directly import CAS from MF Central")
                && isVisible(UPDATE_HOLDINGS_BUTTON);
    }

    /** "Imports Available" and the investor shown are live values (fixture 10 saw -744 and another investor): logged only. */
    private void logUpdateTransactionsLiveValues() {
        List<DescSnapshot.Entry> entries = DescSnapshot.screen(driver);

        String imports = "not shown";
        for (int i = 0; i < entries.size(); i++) {
            if (normalizeSpaces(entries.get(i).desc()).startsWith("Imports Available")) {
                imports = i + 1 < entries.size() ? normalizeSpaces(entries.get(i + 1).desc()) : "(no value)";
                break;
            }
        }
        ReportLogger.info("Update Transactions: Imports Available = " + imports + " (logged, not asserted)");

        String investor = entries.stream()
                .map(entry -> normalizeSpaces(entry.desc()))
                .filter(desc -> desc.contains(", Select Investor, Shows investor selection list"))
                .map(desc -> desc.substring(0, desc.indexOf(", Select Investor")))
                .findFirst().orElse("not shown");
        ReportLogger.info("Update Transactions: investor shown = " + investor + " (logged, not asserted)");
    }

    // =========================================================
    // MSS_019 - TRANSACTION HISTORY SORT APPLY
    // =========================================================

    public void verifyTransactionHistorySortApply() {
        try {
            ReportLogger.step("Validating Transaction History Sort apply flow");

            recoverTransactionHistoryPageIfNeeded();
            selectHistoryTab(HistoryTab.YOUR_ORDERS);
            waitForRows("No rows before sort: Your Orders must list at least one transaction to apply a sort to");

            openTransactionHistorySortUi();
            selectSafeSortOptionIfVisible();
            tapSortDoneOrApplyIfVisible();
            waitForTransactionHistoryPage();

            // The list reloads after Apply: wait for rows to reappear before reading any date.
            List<HistoryRow> rows = waitForRows("No rows after sort");
            for (HistoryRow row : rows) {
                validateHistoryRowFields(row, "row after sort");
            }
            logValidatedText("Rows after sort", rows.size() + " visible, every date/status/type/amount well-formed");

            ReportLogger.pass("Transaction History Sort apply flow validated successfully");
        } catch (Exception e) {
            throw new AssertionError("Transaction History Sort apply validation failed: " + cleanError(e.getMessage()), e);
        }
    }

    private void selectSafeSortOptionIfVisible() {
        ReportLogger.step("Selecting first safe Sort option if exposed");

        String[] safeOptions = new String[]{
                "Date",
                "Amount",
                "Newest first",
                "Latest first",
                "Date - Newest",
                "Date Newest",
                "Oldest first",
                "Date - Oldest",
                "Date Oldest",
                "Amount - High to Low",
                "Amount High to Low",
                "Amount - Low to High",
                "Amount Low to High",
                "High to Low",
                "Low to High"
        };

        for (String option : safeOptions) {
            WebElement optionElement = findExactVisibleTextElement(option);

            if (optionElement != null) {
                tapElementCenter(optionElement);
                sleep(700);
                logValidatedText("Selected Sort option", option);
                return;
            }
        }

        ReportLogger.debug("No explicit Sort option text was exposed. Continuing to Done/Apply if available. Values="
                + collectVisibleStrings());
    }
    
    private String findFirstExactOrContainsValue(List<String> values, String[] tokens) {
        for (String token : tokens) {
            String expected = normalizeSpaces(token).toLowerCase();

            for (String value : values) {
                String clean = normalizeSpaces(value);
                String lower = clean.toLowerCase();

                if (lower.equals(expected)) {
                    return clean;
                }
            }
        }

        return findFirstContainsValue(values, tokens);
    }
    
    private WebElement findExactVisibleTextElement(String expectedText) {
        String expected = normalizeSpaces(expectedText).toLowerCase();

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element)).toLowerCase();

                    if (readable.equals(expected)) {
                        return element;
                    }

                } catch (Exception ignored) {
                    // Ignore stale elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Exact visible text element scan skipped: " + cleanError(e.getMessage()));
        }

        return null;
    }
    private void tapSortDoneOrApplyIfVisible() {
        if (tapAnyVisibleTextOrDescription(new String[]{"Done", "Apply", "OK", "Ok"}, "Sort Done/Apply action")) {
            return;
        }

        ReportLogger.debug("Sort Done/Apply action not exposed. Pressing back to close Sort UI safely.");
        backWithinApp("closing the Sort UI");
    }

    // =========================================================
    // TRANSACTION HISTORY: tabs, rows, detail (fixtures 06, 07, 09)
    // Rows are matched by their description pattern, not by class: the class differs per tab (View on Your Orders,
    // ImageView on All Transactions). Never use the ", tab N of M" suffix of a tab.
    // =========================================================

    private static final By TAB_YOUR_ORDERS = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Your Orders\")");
    private static final By TAB_ALL_TRANSACTIONS = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"All Transactions\")");
    /** "Funds, tab 1 of 7" on Transaction History but "Funds / SIFs, tab 1 of 7" on Update Transactions (fixture 10). */
    private static final By ASSET_TAB_FUNDS = AppiumBy.androidUIAutomator("new UiSelector().descriptionStartsWith(\"Funds\")");
    /** View "Update Transactions": exists only under All Transactions (fixture 07). */
    private static final By UPDATE_TRANSACTIONS = AppiumBy.accessibilityId("Update Transactions");

    /**
     * "<d MMMM, yyyy>\n<status>\n<fund>\n<type>\n<amount>" (fixtures 06, 07). Matched client-side on one page-source read:
     * a server-side descriptionMatches selector with backslashes found no rows on the device (MSS_006, All Transactions).
     */
    private static final String ROW_DESC_REGEX = "(?s)^\\d{1,2} [A-Z][a-z]+, \\d{4}\\n.+";
    private static final Pattern ROW_DESC = Pattern.compile(ROW_DESC_REGEX);
    private static final Pattern ROW_AMOUNT = Pattern.compile("₹\\s?[0-9,]+(\\.[0-9]+)?");
    private static final DateTimeFormatter ROW_DATE = DateTimeFormatter.ofPattern("d MMMM, uuuu", Locale.ENGLISH);
    /**
     * TODO(th-empty-state-fixture): an empty Transaction History has not been captured; this "No transactions/records/..."
     * pattern is an assumption. A list that is empty without this text fails with the screen's descriptions.
     */
    private static final By TH_EMPTY_STATE = AppiumBy.androidUIAutomator(
            TextNormalizer.descriptionMatchesSelector("(?is)^no (transactions?|records?|data|orders?).*"));

    private enum HistoryTab { YOUR_ORDERS, ALL_TRANSACTIONS }

    /** One transaction row of the list; the parts come from splitting its description on line breaks. */
    private record HistoryRow(String date, String status, String fund, String type, String amount, DescSnapshot.Bounds bounds) {
        String summary() {
            return date + " | " + status + " | " + fund + " | " + type + " | " + amount;
        }
    }

    /** The transaction detail page: header status, investor, and every description with its bounds. */
    private record TxnDetail(String status, String investor, List<DescSnapshot.Entry> entries) {
        List<String> descs() {
            return entries.stream().map(entry -> entry.desc().replace("\r", "").replace("\n", " ").trim()).toList();
        }
    }

    /** Fails with the screen's descriptions unless the locator is visible within the short wait. */
    private void requireVisible(By locator, String label) {
        if (!waitUntil(() -> isVisible(locator), ExecutionProfile.shortWait())) {
            throw new AssertionError(label + " not visible | screenDescs=" + screenDescs());
        }
        logValidatedText(label, "visible");
    }

    /** Asset tabs exist only under All Transactions, so a visible Funds tab means that tab is the active one. */
    private boolean isAllTransactionsTabActive() {
        return isVisible(ASSET_TAB_FUNDS);
    }

    private void selectHistoryTab(HistoryTab tab) {
        boolean wantAll = tab == HistoryTab.ALL_TRANSACTIONS;
        String name = wantAll ? "All Transactions" : "Your Orders";
        if (isAllTransactionsTabActive() == wantAll) {
            ReportLogger.pass(name + " tab is already active");
            return;
        }

        if (!tapIfVisible(wantAll ? TAB_ALL_TRANSACTIONS : TAB_YOUR_ORDERS, name + " tab")) {
            throw new AssertionError(name + " tab not found | screenDescs=" + screenDescs());
        }
        if (!waitUntil(() -> isAllTransactionsTabActive() == wantAll, ExecutionProfile.defaultWait())) {
            throw new AssertionError(name + " tab did not become active (asset tabs "
                    + (wantAll ? "should" : "should not") + " be shown) | screenDescs=" + screenDescs());
        }
    }

    /** Rows currently on screen, in list order, parsed from their descriptions in one page-source read. */
    private List<HistoryRow> readHistoryRows() {
        List<HistoryRow> rows = new ArrayList<>();
        for (DescSnapshot.Entry entry : DescSnapshot.screen(driver)) {
            if (entry.bounds().width() <= 0 || entry.bounds().height() <= 0) {
                continue;
            }
            HistoryRow row = parseHistoryRow(entry.desc(), entry.bounds());
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    private HistoryRow parseHistoryRow(String desc, DescSnapshot.Bounds bounds) {
        if (desc == null || !ROW_DESC.matcher(desc).matches()) {
            return null;
        }
        String[] parts = desc.replace("\r", "").split("\n");
        if (parts.length < 4) {
            return null;
        }
        return new HistoryRow(parts[0].trim(), parts[1].trim(), parts[2].trim(), parts[3].trim(),
                parts.length > 4 ? parts[4].trim() : "", bounds);
    }

    /** Waits for at least one row; the failure message is the given text plus what the screen shows. */
    private List<HistoryRow> waitForRows(String failureMessage) {
        List<HistoryRow> rows = new ArrayList<>();
        boolean found = waitUntil(() -> {
            List<HistoryRow> read = readHistoryRows();
            if (read.isEmpty()) {
                return false;
            }
            rows.clear();
            rows.addAll(read);
            return true;
        }, ExecutionProfile.defaultWait());
        if (!found) {
            throw new AssertionError(failureMessage + " | screenDescs=" + screenDescs());
        }
        return rows;
    }

    /** Waits for at least one row or the empty state; returns the rows (empty list = the empty state is showing). */
    private List<HistoryRow> waitForRowsOrEmptyState(String when) {
        List<HistoryRow> rows = new ArrayList<>();
        boolean settled = waitUntil(() -> {
            List<HistoryRow> read = readHistoryRows();
            if (!read.isEmpty()) {
                rows.clear();
                rows.addAll(read);
                return true;
            }
            return isVisible(TH_EMPTY_STATE);
        }, ExecutionProfile.defaultWait());
        if (!settled) {
            throw new AssertionError("Neither a transaction row nor an empty state appeared " + when
                    + " | screenDescs=" + screenDescs());
        }
        if (rows.isEmpty()) {
            ReportLogger.info("Transaction list shows its empty state " + when);
        }
        return rows;
    }

    private void validateHistoryRowFields(HistoryRow row, String which) {
        try {
            LocalDate.parse(row.date(), ROW_DATE);
        } catch (DateTimeParseException badDate) {
            throw new AssertionError("Transaction " + which + " has a malformed date \"" + row.date() + "\": " + row.summary(), badDate);
        }
        if (row.status().isBlank() || row.type().isBlank()) {
            throw new AssertionError("Transaction " + which + " has a blank status or type: " + row.summary());
        }
        if (!ROW_AMOUNT.matcher(row.amount()).matches()) {
            throw new AssertionError("Transaction " + which + " has no rupee amount: " + row.summary());
        }
        logValidatedText("Transaction " + which, row.summary());
    }

    /** Your Orders header (fixture 06): the fund description sits directly above "SIP ID <id>"; that fund scopes the rows. */
    private String readSipScopeFund() {
        List<DescSnapshot.Entry> entries = DescSnapshot.screen(driver);
        for (int i = 1; i < entries.size(); i++) {
            if (normalizeSpaces(entries.get(i).desc()).startsWith("SIP ID ")) {
                String fund = normalizeSpaces(entries.get(i - 1).desc());
                if (fund.isEmpty() || fund.startsWith("All Transactions") || fund.startsWith("Your Orders")) {
                    break;
                }
                return fund;
            }
        }
        throw new AssertionError("Your Orders is not scoped to a SIP: the fund + \"SIP ID ...\" header is not shown | screenDescs="
                + entries.stream().map(entry -> normalizeSpaces(entry.desc())).toList());
    }

    /** Taps the centre of the first row of Your Orders (top of the list), read just before from the page source. */
    private HistoryRow openFirstHistoryRow() {
        selectHistoryTab(HistoryTab.YOUR_ORDERS);
        List<HistoryRow> rows = waitForRows("No visible past instalment transaction row on Your Orders");

        HistoryRow first = rows.get(0);
        ReportLogger.step("Opening transaction row: " + first.summary());
        tapByCoordinates((first.bounds().left() + first.bounds().right()) / 2,
                (first.bounds().top() + first.bounds().bottom()) / 2);
        waitForTransactionDetailPage();
        return first;
    }

    /** Reads the transaction detail from one page-source read (fixture 09). */
    private TxnDetail readTransactionDetail() {
        List<DescSnapshot.Entry> entries = DescSnapshot.screen(driver);

        DescSnapshot.Entry investorEntry = entries.stream()
                .filter(entry -> normalizeSpaces(entry.desc()).startsWith("Investor : "))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Transaction detail: \"Investor : <name>\" not found | screenDescs="
                        + entries.stream().map(entry -> normalizeSpaces(entry.desc())).toList()));
        String investor = normalizeSpaces(investorEntry.desc()).substring("Investor : ".length()).trim();

        DescSnapshot.Entry statusEntry = entries.stream()
                .filter(entry -> entry.bounds().top() < investorEntry.bounds().top()
                        && !normalizeSpaces(entry.desc()).equals("Go back"))
                .max(Comparator.comparingInt(entry -> entry.bounds().top()))
                .orElseThrow(() -> new AssertionError("Transaction detail: no status above \"Investor : " + investor + "\""));
        return new TxnDetail(normalizeSpaces(statusEntry.desc()), investor, entries);
    }

    /** Value of a "<label>\n<value>" field of the detail page, or "" when the field is not shown. */
    private String detailField(TxnDetail detail, String label) {
        for (DescSnapshot.Entry entry : detail.entries()) {
            String desc = entry.desc().replace("\r", "");
            if (desc.startsWith(label + "\n")) {
                return normalizeSpaces(desc.substring(label.length() + 1));
            }
        }
        return "";
    }

    private String requireDetailField(TxnDetail detail, String label) {
        String value = detailField(detail, label);
        if (value.isEmpty()) {
            throw new AssertionError("Transaction detail field \"" + label + "\" is missing or blank | screenDescs=" + detail.descs());
        }
        return value;
    }

    /** Bounded scroll (PageScroller: slow drags, never a fling) on the transaction detail page until the text shows. */
    private void scrollDetailPageTo(String text) {
        try {
            new PageScroller(driver, "Go back").scrollUntilVisible(text);
        } catch (IllegalStateException notFound) {
            throw new AssertionError("\"" + text + "\" was not found after a bounded scroll of the transaction detail page: "
                    + cleanError(notFound.getMessage()), notFound);
        } finally {
            invalidateVisibleStringsCache();
        }
    }

    // =========================================================
    // TRANSACTION HISTORY ADD-ON HELPERS
    // =========================================================

    private boolean tapTransactionHistoryControl(String[] labels, String controlName) {
        if (!isTransactionHistoryPageVisible()) {
            throw new AssertionError("Transaction History is not visible before tapping control: " + controlName
                    + " | values=" + collectVisibleStrings());
        }

        return tapAnyVisibleTextOrDescription(labels, "Transaction History " + controlName + " control");
    }

    private boolean tapAnyVisibleTextOrDescription(String[] labels, String labelForReport) {
        for (String label : labels) {
            if (tapIfVisible(byDesc(label), labelForReport + " | accessibilityId=" + label)) {
                sleep(900);
                return true;
            }
        }

        for (String label : labels) {
            if (tapIfVisible(byDescContains(label), labelForReport + " | descContains=" + label)) {
                sleep(900);
                return true;
            }
        }

        for (String label : labels) {
            WebElement element = findVisibleTextElement(label);
            if (element != null) {
                tapElementCenter(element);
                sleep(900);
                ReportLogger.pass("Tapped " + labelForReport + " using visible text: " + label);
                return true;
            }
        }

        return false;
    }

    private void closeTransactionHistoryOverlayAndVerifyHistory(String overlayName) {
        ReportLogger.step("Closing " + overlayName + " safely and verifying Transaction History is restored");

        if (tapAnyVisibleTextOrDescription(new String[]{"Done", "Apply", "Cancel", "Close"}, overlayName + " close/apply action")) {
            sleep(1200);
        } else {
            pressBackSilently();
            sleep(1400);
        }

        if (!isTransactionHistoryPageVisible()) {
            pressBackSilently();
            sleep(1200);
        }

        if (!isTransactionHistoryPageVisible()) {
            throw new AssertionError("Transaction History was not restored after closing " + overlayName
                    + " | values=" + collectVisibleStrings());
        }

        ReportLogger.pass("Transaction History restored after closing " + overlayName);
    }

    
    private void recoverTransactionHistoryPageIfNeeded() {
        if (isTransactionHistoryPageVisible() && !isTransactionDetailPageVisible()) {
            ReportLogger.pass("Transaction History page is already visible");
            return;
        }

        if (isTransactionDetailPageVisible()) {
            pressBackSilently();

            if (waitUntil(this::isTransactionHistoryPageVisible, ExecutionProfile.shortWait())) {
                ReportLogger.pass("Recovered to Transaction History from transaction detail");
                return;
            }
        }

        recoverSipDetailsPageIfNeeded();

        if (!tapViewPastInstalmentsLink()) {
            throw new AssertionError("Unable to open View past instalments while recovering Transaction History"
                    + " | values=" + collectVisibleStrings());
        }

        waitForTransactionHistoryPage();
    }

    private void recoverTransactionDetailPageIfNeeded() {
        if (isTransactionDetailPageVisible()) {
            ReportLogger.pass("Transaction detail page is already visible");
            return;
        }

        recoverTransactionHistoryPageIfNeeded();
        openFirstHistoryRow();
    }

    /** Detail page (fixture 09): "Investor : <name>" and "Order Type\n<value>"; neither is on Transaction History. */
    private boolean isTransactionDetailPageVisible() {
        List<String> descs = screenDescs();
        return descs.stream().anyMatch(desc -> desc.startsWith("Investor : "))
                && descs.stream().anyMatch(desc -> desc.startsWith("Order Type"));
    }

    private String findDetailValueAfterLabels(List<String> values, String[] labels, TextMatcher matcher, String fieldName) {
        for (String label : labels) {
            for (int i = 0; i < values.size(); i++) {
                String clean = normalizeSpaces(values.get(i));

                if (clean.equalsIgnoreCase(label) || clean.toLowerCase().contains(label.toLowerCase())) {
                    int end = Math.min(values.size() - 1, i + 10);

                    for (int j = i + 1; j <= end; j++) {
                        String candidate = normalizeSpaces(values.get(j));

                        if (candidate.isEmpty() || isKnownSipDetailLabel(candidate)) {
                            continue;
                        }

                        if (matcher.matches(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }

        throw new AssertionError(fieldName + " value not found with strict mapping. Labels="
                + java.util.Arrays.toString(labels)
                + " | values=" + values);
    }

    private String findFirstMatchingValue(List<String> values, TextMatcher matcher) {
        for (String value : values) {
            String clean = normalizeSpaces(value);

            if (!clean.isEmpty() && matcher.matches(clean)) {
                return clean;
            }
        }

        return "";
    }

    private String findFirstContainsValue(List<String> values, String[] tokens) {
        for (String value : values) {
            String clean = normalizeSpaces(value);
            String lower = clean.toLowerCase();

            for (String token : tokens) {
                if (lower.contains(token.toLowerCase())) {
                    return clean;
                }
            }
        }

        return "";
    }

    private boolean containsAnyValue(List<String> values, String[] tokens) {
        return !findFirstContainsValue(values, tokens).isEmpty();
    }

    private String findFirstVisibleFolioNumber(List<String> values) {
        return findFirstMatchingValue(values, this::isFolioNumber);
    }

    private boolean isInvestorValue(String value) {
        String clean = normalizeSpaces(value);
        String lower = clean.toLowerCase();

        return clean.matches("[A-Za-z][A-Za-z .'-]{2,}")
                && (lower.contains("manish")
                || lower.contains("khatri")
                || lower.contains("lalit")
                || lower.contains("vinit")
                || lower.contains("sharma"));
    }

    private boolean isFolioNumber(String value) {
        String clean = normalizeSpaces(value);
        return clean.matches("[0-9]{4,}");
    }

    private boolean isFrequencyValue(String value) {
        String lower = normalizeSpaces(value).toLowerCase();

        return lower.equals("daily")
                || lower.equals("weekly")
                || lower.equals("monthly")
                || lower.equals("quarterly")
                || lower.equals("half yearly")
                || lower.equals("half-yearly")
                || lower.equals("yearly")
                || lower.equals("annually");
    }

    private boolean isInstalmentProgress(String value) {
        String clean = normalizeSpaces(value).toLowerCase();

        return clean.matches(".*[0-9]+\\s*/\\s*[0-9]+.*")
                || clean.contains("completed")
                || clean.contains("instalment")
                || clean.contains("installment");
    }

    private boolean isDateLikeText(String value) {
        String clean = normalizeSpaces(value);
        String lower = clean.toLowerCase();

        return clean.matches(".*[0-9]{1,2}\\s+[A-Za-z]{3,9},?\\s+[0-9]{4}.*")
                || clean.matches(".*[0-9]{1,2}[-/][0-9]{1,2}[-/][0-9]{2,4}.*")
                || lower.contains("january")
                || lower.contains("february")
                || lower.contains("march")
                || lower.contains("april")
                || lower.contains("may")
                || lower.contains("june")
                || lower.contains("july")
                || lower.contains("august")
                || lower.contains("september")
                || lower.contains("october")
                || lower.contains("november")
                || lower.contains("december");
    }

    private String findUnitsValueAfterUnitsLabel(List<String> values) {
        String[] labels = new String[]{
                "No. of Units",
                "No of Units",
                "Units",
                "Balance Units"
        };

        for (String label : labels) {
            for (int i = 0; i < values.size(); i++) {
                String clean = normalizeSpaces(values.get(i));

                if (clean.equalsIgnoreCase(label) || clean.toLowerCase().contains(label.toLowerCase())) {
                    int end = Math.min(values.size() - 1, i + 6);

                    for (int j = i + 1; j <= end; j++) {
                        String candidate = normalizeSpaces(values.get(j));

                        if (candidate.isEmpty() || candidate.toLowerCase().contains("unit")) {
                            continue;
                        }

                        if (isUnitsValue(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }

        return "";
    }


    private String extractFirstRupeeAmountFromText(String value) {
        String clean = normalizeSpaces(value);
        java.util.regex.Matcher matcher = Pattern
                .compile("₹\\s?[0-9,]+(?:\\.[0-9]+)?(?:\\s*/\\s*(?:month|Month|MONTH))?")
                .matcher(clean);

        if (matcher.find()) {
            return normalizeSpaces(matcher.group());
        }

        java.util.regex.Matcher amountPerMonthMatcher = Pattern
                .compile("[0-9,]+(?:\\.[0-9]+)?\\s*/\\s*(?:month|Month|MONTH)")
                .matcher(clean);

        if (amountPerMonthMatcher.find()) {
            return normalizeSpaces(amountPerMonthMatcher.group());
        }

        return "";
    }

    private String extractFirstDateFromText(String value) {
        String clean = normalizeSpaces(value);
        java.util.regex.Matcher wordDateMatcher = Pattern
                .compile("[0-9]{1,2}\\s+[A-Za-z]{3,9},?\\s+[0-9]{4}")
                .matcher(clean);

        if (wordDateMatcher.find()) {
            return normalizeSpaces(wordDateMatcher.group());
        }

        java.util.regex.Matcher numericDateMatcher = Pattern
                .compile("[0-9]{1,2}[-/][0-9]{1,2}[-/][0-9]{2,4}")
                .matcher(clean);

        if (numericDateMatcher.find()) {
            return normalizeSpaces(numericDateMatcher.group());
        }

        return "";
    }

    private String findFirstPastInstalmentFundName(List<String> values) {
        for (String value : values) {
            String clean = normalizeSpaces(value);

            if (clean.isEmpty() || isNavigationOrFilterControlText(clean)) {
                continue;
            }

            if (isFundNameLike(clean)) {
                String extracted = extractFundNameFromCompositeTransactionText(clean);
                return extracted.isEmpty() ? clean : extracted;
            }
        }

        return "";
    }

    private String extractFundNameFromCompositeTransactionText(String value) {
        String clean = normalizeSpaces(value);

        if (clean.contains("SIP Investment")) {
            String withoutDate = clean.replaceFirst("^[0-9]{1,2}\\s+[A-Za-z]{3,9},?\\s+[0-9]{4}\\s*", "");
            withoutDate = withoutDate.replaceFirst("(?i)^Imported\\s+", "");
            String fundPart = withoutDate.replaceFirst("(?i)\\s+SIP Investment.*$", "").trim();
            if (!fundPart.isEmpty() && !isNavigationOrFilterControlText(fundPart)) {
                return fundPart;
            }
        }

        return "";
    }

    private boolean isNavigationOrFilterControlText(String value) {
        String clean = normalizeSpaces(value);
        String lower = clean.toLowerCase();

        return lower.equals("funds")
                || lower.equals("all transactions")
                || lower.equals("your orders")
                || lower.equals("stocks & etfs")
                || lower.equals("nps")
                || lower.equals("bonds & fds")
                || lower.equals("sort")
                || lower.equals("filters")
                || lower.equals("update transactions")
                || lower.contains("tab 1 of")
                || lower.contains("tab 2 of")
                || lower.contains("tab 3 of")
                || lower.contains("tab 4 of")
                || lower.contains("tab 5 of")
                || lower.contains("tab 6 of")
                || lower.contains("tab 7 of")
                || lower.matches(".*\\btab\\s+[0-9]+\\s+of\\s+[0-9]+.*");
    }

    private boolean isUnitsValue(String value) {
        String clean = normalizeSpaces(value);

        if (clean.isEmpty()) {
            return false;
        }

        if (isFolioNumber(clean) || isRupeeAmountText(clean) || isDateLikeText(clean)) {
            return false;
        }

        return clean.matches("[0-9]{1,3}(\\.[0-9]+)?")
                || clean.matches("0\\.[0-9]+");
    }


    private String findFirstSortOptionText(List<String> values) {
        String[] optionTokens = new String[]{
                "Newest first",
                "Latest first",
                "Newest to oldest",
                "Oldest to newest",
                "Oldest first",
                "Date - Newest",
                "Date Newest",
                "Date - Oldest",
                "Date Oldest",
                "Transaction date",
                "Order date",
                "Amount - High to Low",
                "Amount High to Low",
                "Amount - Low to High",
                "Amount Low to High",
                "High to Low",
                "Low to High"
        };

        for (String value : values) {
            String clean = normalizeSpaces(value);
            String lower = clean.toLowerCase();

            if (clean.isEmpty() || isSortControlText(clean)) {
                continue;
            }

            if (isDateLikeText(clean) || isRupeeAmountText(clean) || isFundNameLike(clean)) {
                continue;
            }

            for (String token : optionTokens) {
                if (lower.contains(token.toLowerCase())) {
                    return clean;
                }
            }

            if ((lower.contains("date") || lower.contains("amount"))
                    && (lower.contains("new")
                    || lower.contains("old")
                    || lower.contains("high")
                    || lower.contains("low")
                    || lower.contains("asc")
                    || lower.contains("desc"))) {
                return clean;
            }
        }

        return "";
    }

    private boolean isSortControlText(String value) {
        String lower = normalizeSpaces(value).toLowerCase();

        return lower.equals("sort")
                || lower.equals("sort by")
                || lower.equals("apply")
                || lower.equals("done")
                || lower.equals("cancel")
                || lower.equals("reset")
                || lower.contains("transaction history")
                || lower.equals("your orders")
                || lower.equals("all transactions")
                || lower.equals("funds")
                || lower.equals("stocks & etfs")
                || lower.equals("nps")
                || lower.equals("bonds & fds")
                || lower.equals("filters")
                || lower.equals("update transactions");
    }

    private interface TextMatcher {
        boolean matches(String value);
    }

    // =========================================================
    // RECOVERY HELPERS
    // =========================================================

    private void recoverManageSipSwpListingIfNeeded() {
        if (isManageSipSwpListingPageVisible()) {
            ReportLogger.pass("Your SIPs/SWPs listing page is already visible");
            return;
        }

        if (isTransactionHistoryPageVisible()) {
            pressBackSilently();
            waitUntil(() -> !isTransactionHistoryPageVisible(), ExecutionProfile.shortWait());
        }

        if (isSipDetailsPageVisible()) {
            pressBackSilently();
            waitUntil(this::isManageSipSwpListingPageVisible, ExecutionProfile.shortWait());
        }

        if (isManageSipSwpListingPageVisible()) {
            ReportLogger.pass("Recovered to Your SIPs/SWPs listing page");
            return;
        }

        openManageSipSwpFromHub();
    }

    /**
     * Own precondition for every case that needs the SIP details page: details already open, or one back from
     * Transaction History, or investor selected -> listing -> SIP tab -> first card -> details.
     */
    private void recoverSipDetailsPageIfNeeded() {
        if (isSipDetailsPageVisible()) {
            ReportLogger.pass("SIP details page is already visible");
            return;
        }

        if (isTransactionHistoryPageVisible()) {
            pressBackSilently();

            if (waitUntil(this::isSipDetailsPageVisible, ExecutionProfile.shortWait())) {
                ReportLogger.pass("Recovered from Transaction History to SIP details page");
                return;
            }
        }

        openFirstSipCardDetails();
    }

    /**
     * Set-up recovery for a module that was open before the previous case (listing no longer visible): one Android
     * back with an explicit wait; if "Your SIPs/SWPs" is still not visible, reopen it from the Hub tile; last resort
     * terminate and activate the app (runtime package) and leave the PIN to the existing session flow.
     * Returns true when the listing is visible, false after the relaunch (the caller re-prepares the session).
     */
    public boolean restoreListingForSetUp() {
        if (isManageSipSwpListingPageVisible()) {
            return true;
        }

        // A deep screen (Add Filter / Update Transactions -> Transaction History -> SIP details -> listing) needs up to three
        // backs. Each goes through the app-exit guard, which never presses at the module root and recovers an app exit.
        ReportLogger.step("Recovery: back presses (at most 3), waiting for the Your SIPs/SWPs listing or the Hub");
        for (int press = 1; press <= 3 && !isManageSipSwpListingPageVisible() && !isVisible(byDesc("Hub")); press++) {
            if (guardedBack("set-up recovery " + press + "/3") == BackOutcome.LEFT_APP_RECOVERED) {
                break;
            }
            waitUntil(() -> isManageSipSwpListingPageVisible() || isVisible(byDesc("Hub"))
                    || isSipDetailsPageVisible() || isTransactionHistoryPageVisible(), ExecutionProfile.shortWait());
        }

        if (isManageSipSwpListingPageVisible()) {
            ReportLogger.pass("Recovery: back restored the Your SIPs/SWPs listing");
            return true;
        }

        if (isVisible(byDesc("Hub"))) {
            try {
                openManageSipSwpFromHub();
                ReportLogger.pass("Recovery: reopened Your SIPs/SWPs from the Hub tile");
                return true;
            } catch (AssertionError reopenFailed) {
                ReportLogger.debug("Recovery: reopening from the Hub tile failed: " + cleanError(reopenFailed.getMessage()));
            }
        }

        String appPackage = AppPackageResolver.resolve(driver);
        ReportLogger.step("Recovery: restarting the app (" + appPackage + "); the PIN is handled by the session flow");
        driver.terminateApp(appPackage);
        driver.activateApp(appPackage);
        invalidateVisibleStringsCache();
        return false;
    }

    private void recoverToAdvisorHomeIfNeeded() {
        if (isDashboardOrHomeVisible()) {
            return;
        }

        if (isManageSipSwpListingPageVisible()) {
            return;
        }

        for (int attempt = 1; attempt <= 4; attempt++) {
            if (isDashboardOrHomeVisible() || isManageSipSwpListingPageVisible()) {
                return;
            }

            pressBackSilently();
            sleep(1000);
        }
    }

    private boolean isDashboardOrHomeVisible() {
        return pageHasText("Hub")
                && (pageHasText("Funds") || pageHasText("Stocks") || pageHasText("Portfolio"));
    }

    /**
     * Positive anchor for ModuleScreenKeeper and the listing check: the "Your SIPs/SWPs" title (accessibility id, exact or
     * as a prefix). SIP details, transaction screens and the Hub do not show this title.
     */
    public boolean isModuleScreenVisible() {
        return isVisible(byDesc(PAGE_TITLE))
                || isVisible(MODULE_TITLE_PREFIX);
    }

    /**
     * The listing page is shown only when its title "Your SIPs/SWPs" is on screen. The old check also accepted any screen
     * whose text contained "SIP", "SWP" and "SIPs", which matched the Hub tile "Manage your SIPs and SWPs".
     */
    private boolean isManageSipSwpListingPageVisible() {
        return isModuleScreenVisible();
    }

    // =========================================================
    // GENERIC HELPERS
    // =========================================================

    private By byDesc(String text) {
        return AppiumBy.accessibilityId(text);
    }

    private By byDescStartsWith(String text) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().descriptionStartsWith(\"" + escapeUiAutomatorText(text) + "\")"
        );
    }

    /** Explicit wait for a condition; false on timeout (the caller asserts). */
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

    private By byDescContains(String text) {
        return AppiumBy.androidUIAutomator(
                "new UiSelector().descriptionContains(\"" + escapeUiAutomatorText(text) + "\")"
        );
    }

    private String escapeUiAutomatorText(String text) {
        if (text == null) {
            return "";
        }

        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void assertTextVisibleFlexible(String text, String label) {
        if (pageHasText(text)) {
            logValidatedText(label, text);
            return;
        }

        throw new AssertionError(label + " not visible. Expected text contains: " + text
                + " | values=" + collectVisibleStrings());
    }

    private void logOptionalText(String text, String label) {
        if (pageHasText(text)) {
            logValidatedText(label, text);
        } else {
            ReportLogger.debug(label + " not visible. Skipping optional validation.");
        }
    }


    private boolean pageHasText(String expectedText) {
        String expected = normalizeSpaces(expectedText).toLowerCase();

        if (expected.isEmpty()) {
            return false;
        }

        if (isTextVisibleFast(expectedText)) {
            return true;
        }

        for (String value : collectVisibleStrings()) {
            String clean = normalizeSpaces(value).toLowerCase();

            if (clean.equals(expected) || clean.contains(expected)) {
                return true;
            }
        }

        return false;
    }


    private WebElement findVisibleTextElement(String expectedText) {
        String expected = normalizeSpaces(expectedText).toLowerCase();

        if (expected.isEmpty()) {
            return null;
        }

        By[] fastLocators = new By[]{
                byDesc(expectedText),
                byDescContains(expectedText),
                AppiumBy.androidUIAutomator("new UiSelector().text(\"" + escapeUiAutomatorText(expectedText) + "\")"),
                AppiumBy.androidUIAutomator("new UiSelector().textContains(\"" + escapeUiAutomatorText(expectedText) + "\")")
        };

        for (By locator : fastLocators) {
            WebElement element = findVisibleElement(locator);

            if (element != null) {
                return element;
            }
        }

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element)).toLowerCase();

                    if (readable.equals(expected) || readable.contains(expected)) {
                        return element;
                    }

                } catch (Exception ignored) {
                    // Ignore stale elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Visible text element fallback scan skipped: " + cleanError(e.getMessage()));
        }

        return null;
    }

    private WebElement findTextElementInBottomBand(String expectedText) {
        String expected = normalizeSpaces(expectedText).toLowerCase();
        Dimension size = driver.manage().window().getSize();
        int minY = (int) (size.getHeight() * 0.78);

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    Rectangle rect = element.getRect();
                    int centerY = rect.getY() + rect.getHeight() / 2;

                    if (centerY < minY) {
                        continue;
                    }

                    String readable = normalizeSpaces(getElementReadableText(element)).toLowerCase();

                    if (readable.equals(expected) || readable.contains(expected)) {
                        return element;
                    }

                } catch (Exception ignored) {
                    // Ignore stale elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Bottom band text scan skipped: " + cleanError(e.getMessage()));
        }

        return null;
    }

    private WebElement findVisibleElement(By locator) {
        try {
            List<WebElement> elements = driver.findElements(locator);

            for (WebElement element : elements) {
                try {
                    if (element != null && element.isDisplayed()) {
                        return element;
                    }
                } catch (Exception ignored) {
                    // Ignore stale elements.
                }
            }
        } catch (Exception ignored) {
            // Ignore locator errors.
        }

        return null;
    }

    private boolean isVisible(By locator) {
        return findVisibleElement(locator) != null;
    }

    private boolean tapIfVisible(By locator, String label) {
        WebElement element = findVisibleElement(locator);

        if (element == null) {
            return false;
        }

        guardAgainstForbiddenTap(element, label);
        tapElementCenter(element);
        ReportLogger.pass("Tapped: " + label);
        return true;
    }

    /** Refuses to tap Cancel SIP, Invest more or Create Now (real transaction actions), by element desc/text or label. */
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
                        + "\" - it is a real transaction/support/import action and automation must only check that it is visible");
            }
        }
    }

    private void tapElementCenter(WebElement element) {
        guardAgainstForbiddenTap(element, null);
        Rectangle rect = element.getRect();
        int x = rect.getX() + rect.getWidth() / 2;
        int y = rect.getY() + rect.getHeight() / 2;
        tapByCoordinates(x, y);
    }


    private void tapByCoordinates(int x, int y) {
        invalidateVisibleStringsCache();

        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence tap = new Sequence(finger, 1);

        tap.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y));
        tap.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        tap.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

        driver.perform(Collections.singletonList(tap));
    }

    private void pageSwipeUpW3C() {
        performVerticalSwipe(0.88, 0.78, 0.36, 650);
    }

    private void smallSwipeUpW3C() {
        performVerticalSwipe(0.88, 0.70, 0.52, 430);
    }


    private void performVerticalSwipe(double xRatio, double startYRatio, double endYRatio, int durationMillis) {
        invalidateVisibleStringsCache();

        Dimension size = driver.manage().window().getSize();

        int x = (int) (size.getWidth() * xRatio);
        int startY = (int) (size.getHeight() * startYRatio);
        int endY = (int) (size.getHeight() * endYRatio);

        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence swipe = new Sequence(finger, 1);

        swipe.addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, startY));
        swipe.addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        swipe.addAction(finger.createPointerMove(Duration.ofMillis(durationMillis), PointerInput.Origin.viewport(), x, endY));
        swipe.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

        driver.perform(Collections.singletonList(swipe));
    }


    /** What {@link #guardedBack(String)} did. */
    private enum BackOutcome { SKIPPED_AT_ROOT, PRESSED, LEFT_APP_RECOVERED }

    /** How long a back press may take to change the screen or the foreground app before it counts as having no effect. */
    private static final Duration BACK_SETTLE = Duration.ofSeconds(2);

    /** Set while the module is being reopened after an app exit, so that reopening cannot recurse into another recovery. */
    private boolean reopeningModuleAfterAppExit;

    /** Every back press of this page goes through {@link #guardedBack(String)}; callers wait for the screen they expect. */
    private void pressBackSilently() {
        guardedBack("back press");
    }

    /**
     * App-exit guard for a device back press. Before: at the module root (Your SIPs/SWPs listing) nothing is pressed,
     * because back there leaves the module. After: when the Advisor package (resolved at runtime, never hardcoded) is not
     * the foreground app, it is activated again at once and the module is reopened from Hub, so the next step does not
     * run against the phone home screen.
     */
    private BackOutcome guardedBack(String purpose) {
        if (isManageSipSwpListingPageVisible()) {
            ReportLogger.info("Back skipped (" + purpose + "): already at the Manage SIP/SWP root");
            return BackOutcome.SKIPPED_AT_ROOT;
        }

        String appPackage = AppPackageResolver.resolve(driver);
        String sourceBefore = driver.getPageSource();
        invalidateVisibleStringsCache();
        driver.navigate().back();
        waitUntil(() -> !appPackage.equals(driver.getCurrentPackage()) || !sourceBefore.equals(driver.getPageSource()),
                BACK_SETTLE);
        invalidateVisibleStringsCache();

        String foreground = driver.getCurrentPackage();
        if (appPackage.equals(foreground)) {
            return BackOutcome.PRESSED;
        }

        ReportLogger.step("App-exit guard: back (" + purpose + ") left " + appPackage + " (foreground=" + foreground
                + "); activating the app again");
        driver.activateApp(appPackage);
        if (!waitUntil(() -> appPackage.equals(driver.getCurrentPackage()), ExecutionProfile.shortWait())) {
            throw new AssertionError("App-exit guard: " + appPackage + " is not in the foreground after activateApp"
                    + " (foreground=" + driver.getCurrentPackage() + ")");
        }
        invalidateVisibleStringsCache();

        if (!reopeningModuleAfterAppExit) {
            reopeningModuleAfterAppExit = true;
            try {
                openManageSipSwpFromHub();
                ReportLogger.pass("App-exit guard: Manage SIP/SWP reopened from Hub");
            } catch (AssertionError reopenFailed) {
                ReportLogger.debug("App-exit guard: reopening Manage SIP/SWP failed (a PIN screen is left to the session flow): "
                        + cleanError(reopenFailed.getMessage()));
            } finally {
                reopeningModuleAfterAppExit = false;
            }
        }
        return BackOutcome.LEFT_APP_RECOVERED;
    }

    /** Back press for steps that must stay inside the app: an app exit is recovered (see guardedBack) and then fails the case. */
    private void backWithinApp(String purpose) {
        BackOutcome outcome = guardedBack(purpose);
        if (outcome == BackOutcome.LEFT_APP_RECOVERED) {
            throw new AssertionError("Back (" + purpose + ") left the Advisor app; it was brought back and the module reopened,"
                    + " but the screen this step expected was lost");
        }
        if (outcome == BackOutcome.SKIPPED_AT_ROOT) {
            throw new AssertionError("Back (" + purpose + ") was not pressed: the Manage SIP/SWP root is already showing");
        }
    }


    private List<String> collectVisibleStrings() {
        long now = System.currentTimeMillis();

        if (visibleStringsCache != null && (now - visibleStringsCacheAtMs) <= VISIBLE_STRINGS_CACHE_TTL_MS) {
            return new ArrayList<>(visibleStringsCache);
        }

        LinkedHashSet<String> values = new LinkedHashSet<>();

        try {
            List<WebElement> elements = driver.findElements(By.xpath("//*"));

            for (WebElement element : elements) {
                try {
                    if (element == null || !element.isDisplayed()) {
                        continue;
                    }

                    addCleanString(values, element.getText());
                    addCleanString(values, element.getAttribute("content-desc"));
                    addCleanString(values, element.getAttribute("text"));
                    addCleanString(values, element.getAttribute("name"));

                } catch (Exception ignored) {
                    // Ignore stale elements.
                }
            }
        } catch (Exception e) {
            ReportLogger.debug("Visible string collection skipped: " + cleanError(e.getMessage()));
        }

        List<String> result = new ArrayList<>(values);
        visibleStringsCache = new ArrayList<>(result);
        visibleStringsCacheAtMs = System.currentTimeMillis();

        return result;
    }



    private void invalidateVisibleStringsCache() {
        visibleStringsCache = null;
        visibleStringsCacheAtMs = 0L;
    }

    private boolean isTextVisibleFast(String expectedText) {
        String clean = normalizeSpaces(expectedText);

        if (clean.isEmpty()) {
            return false;
        }

        By[] locators = new By[]{
                byDesc(clean),
                byDescContains(clean),
                AppiumBy.androidUIAutomator("new UiSelector().text(\"" + escapeUiAutomatorText(clean) + "\")"),
                AppiumBy.androidUIAutomator("new UiSelector().textContains(\"" + escapeUiAutomatorText(clean) + "\")")
        };

        for (By locator : locators) {
            if (isVisible(locator)) {
                return true;
            }
        }

        return false;
    }

    private void addCleanString(LinkedHashSet<String> values, String rawValue) {
        if (rawValue == null) {
            return;
        }

        String clean = normalizeSpaces(rawValue);

        if (!clean.isEmpty()) {
            values.add(clean);
        }

        String prepared = rawValue.replace("\\n", "\n").replace("\r", "\n");
        String[] parts = prepared.split("\\n+|\\|");

        for (String part : parts) {
            String cleanPart = normalizeSpaces(part);

            if (!cleanPart.isEmpty()) {
                values.add(cleanPart);
            }
        }
    }

    private String getElementReadableText(WebElement element) {
        List<String> values = new ArrayList<>();

        try {
            values.add(element.getText());
        } catch (Exception ignored) {
            // Ignore.
        }

        try {
            values.add(element.getAttribute("content-desc"));
        } catch (Exception ignored) {
            // Ignore.
        }

        try {
            values.add(element.getAttribute("text"));
        } catch (Exception ignored) {
            // Ignore.
        }

        try {
            values.add(element.getAttribute("name"));
        } catch (Exception ignored) {
            // Ignore.
        }

        for (String value : values) {
            String clean = normalizeSpaces(value);
            if (!clean.isEmpty()) {
                return clean;
            }
        }

        return "";
    }

    private String normalizeSpaces(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("\\n", " ")
                .replace("\n", " ")
                .replace("\r", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean isFundNameLike(String value) {
        String clean = normalizeSpaces(value);
        String lower = clean.toLowerCase();

        if (clean.length() < 5
                || isNavigationOrFilterControlText(clean)
                || isRupeeAmountText(clean)
                || isSipScheduleText(clean)) {
            return false;
        }

        if (lower.contains("your sips")
                || lower.contains("transaction history")
                || lower.contains("choose investor")
                || lower.contains("shows investor selection list")
                || lower.contains("this list includes")
                || lower.contains("external sips may not")
                || lower.equals("go back")) {
            return false;
        }

        /*
         * Do not maintain a tiny AMC whitelist. The page is dynamic and can show
         * schemes from any AMC. Recognise common scheme/plan/category signals.
         */
        return lower.contains("direct")
                || lower.contains("growth")
                || lower.contains("regular")
                || lower.contains("dividend")
                || lower.contains("idcw")
                || lower.contains("dir-g")
                || lower.contains("dir g")
                || lower.contains("fund")
                || lower.contains("scheme")
                || lower.contains("equity")
                || lower.contains("debt")
                || lower.contains("hybrid")
                || lower.contains("liquid")
                || lower.contains("index")
                || lower.contains("elss")
                || lower.contains("arbitrage")
                || lower.contains("small cap")
                || lower.contains("mid cap")
                || lower.contains("large cap")
                || lower.contains("flexi cap")
                || lower.contains("multi cap")
                || lower.contains("multicap")
                || lower.contains("balanced advantage")
                || lower.contains("prudential")
                || lower.contains("icici")
                || lower.contains("hdfc")
                || lower.contains("nippon")
                || lower.contains("quant")
                || lower.contains("motilal")
                || lower.contains("axis")
                || lower.contains("sbi")
                || lower.contains("kotak")
                || lower.contains("mirae")
                || lower.contains("parag parikh")
                || lower.contains("bandhan")
                || lower.contains("aditya birla")
                || lower.contains("canara")
                || lower.contains("dsp")
                || lower.contains("franklin")
                || lower.contains("tata")
                || lower.contains("uti");
    }


    private String findFirstFundName(List<String> values) {
        for (String value : values) {
            String clean = normalizeSpaces(value);

            if (clean.isEmpty() || isNavigationOrFilterControlText(clean)) {
                continue;
            }

            if (isFundNameLike(clean)) {
                String extracted = extractFundNameFromCompositeTransactionText(clean);
                return extracted.isEmpty() ? clean : extracted;
            }
        }

        return "";
    }

    private boolean isRupeeAmountText(String value) {
        String clean = normalizeSpaces(value);

        return Pattern.matches(".*₹\\s?[0-9,]+(\\.\\d+)?(\\s*/\\s*(month|Month|MONTH))?.*", clean)
                || Pattern.matches(".*[0-9,]+(\\.\\d+)?\\s*/\\s*(month|Month|MONTH).*", clean);
    }


    private boolean isSipScheduleText(String value) {
        String clean = normalizeSpaces(value);

        return Pattern.matches(
                ".*\\b[0-9]{1,2}(st|nd|rd|th)\\s+of\\s+every\\s+month\\b.*",
                clean.toLowerCase()
        );
    }

    private String extractFirstSipScheduleFromText(String value) {
        String clean = normalizeSpaces(value);
        java.util.regex.Matcher matcher = Pattern
                .compile(
                        "\\b[0-9]{1,2}(?:st|nd|rd|th)\\s+of\\s+every\\s+month\\b",
                        Pattern.CASE_INSENSITIVE
                )
                .matcher(clean);

        if (matcher.find()) {
            return normalizeSpaces(matcher.group());
        }

        return "";
    }

    private void logValidatedText(String label, String value) {
        String safeLabel = label == null ? "" : normalizeSpaces(label);
        String safeValue = value == null ? "" : normalizeSpaces(value);

        if (safeValue.isEmpty()) {
            return;
        }

        ReportLogger.pass("Validated text/value - " + safeLabel + ": " + safeValue);

        /*
         * Important:
         * ReportLogger prints to terminal in this framework, but Extent report
         * does not always receive those logs. Write important validation evidence
         * directly to Extent also, same pattern used in stable modules.
         */
        try {
            if (ExtentTestManager.getTest() != null) {
                ExtentTestManager.getTest().pass(
                        "<b>Validated text/value:</b> " + safeLabel + " = " + safeValue
                );
            }
        } catch (Exception ignored) {
            // Extent test may not be initialized on some listener paths.
        }
    }


    private void sleep(long millis) {
        long adjustedMillis = millis;

        if (MSS_FAST_MODE) {
            if (millis >= 5000) {
                adjustedMillis = 1800;
            } else if (millis >= 3000) {
                adjustedMillis = 1200;
            } else if (millis >= 2200) {
                adjustedMillis = 950;
            } else if (millis >= 1800) {
                adjustedMillis = 850;
            } else if (millis >= 1400) {
                adjustedMillis = 700;
            } else if (millis >= 1000) {
                adjustedMillis = 550;
            } else if (millis >= 700) {
                adjustedMillis = 420;
            }
        }

        try {
            Thread.sleep(adjustedMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String cleanError(String message) {
        if (message == null) {
            return "";
        }

        return message.replace("\n", " ").replace("\r", " ").replaceAll("\\s+", " ").trim();
    }
}
