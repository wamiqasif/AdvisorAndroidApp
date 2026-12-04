package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import io.appium.java_client.android.AndroidDriver;

/**
 * Investor Charter: Hub "More" tile -> advisor picker sheet -> in-app WebView -> close. The whole navigation and
 * close logic lives in {@link AdvisorSheetFlow}; this page only names the tile and exposes the steps the test uses.
 *
 * The tile content-desc comes from fixtures/privacy-policy/01-hub-more-section.xml. The charter text itself
 * (Vision/Mission, Investment Adviser, Investors) is inside the WebView and is read through the WEBVIEW context.
 */
public class InvestorCharterPage {

    public static final String TILE = "View the investor charter";

    private final AdvisorSheetFlow flow;

    public InvestorCharterPage(AndroidDriver driver) {
        this.flow = new AdvisorSheetFlow(driver, TILE);
    }

    public boolean ensureOnHub() {
        return flow.ensureOnHub();
    }

    public String describeScreen() {
        return flow.describeScreen();
    }

    public boolean scrollToCharterTile() {
        return flow.scrollToTile();
    }

    public int swipesUsed() {
        return flow.swipesUsed();
    }

    /** Taps the tile and waits for the advisor picker sheet. */
    public boolean openCharterSheet() {
        flow.tapTile();
        return flow.waitForSheet();
    }

    /** Picks the advisor and waits for the charter WebView page (WebView + Go back, sheet gone). */
    public boolean selectAdvisor(AdvisorSheetFlow.Advisor advisor) {
        return flow.pickAdvisor(advisor) && flow.waitForWebViewPage();
    }

    public AdvisorSheetFlow.WebViewContent readWebViewContent() {
        return flow.readPageContent();
    }

    /** Closes with the X (else Go back with a warning) and verifies Hub with the tile visible. */
    public AdvisorSheetFlow.CloseOutcome closeToHub(AdvisorSheetFlow.Advisor advisor) {
        return flow.closeToHub(advisor.label() + " investor charter page");
    }
}
