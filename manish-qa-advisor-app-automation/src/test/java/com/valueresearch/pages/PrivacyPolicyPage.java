package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import io.appium.java_client.android.AndroidDriver;

/**
 * Privacy Policy: Hub "More" tile "Read our privacy policy" -> advisor picker sheet -> in-app policy WebView -> X close.
 * The navigation, bounded tile scroll, close and WEBVIEW-content logic lives in {@link AdvisorSheetFlow}; this page names
 * the tile and exposes the steps the test uses. Evidence: fixtures/privacy-policy 01-04.
 */
public class PrivacyPolicyPage {

    public static final String TILE = "Read our privacy policy";

    private final AdvisorSheetFlow flow;

    public PrivacyPolicyPage(AndroidDriver driver) {
        this.flow = new AdvisorSheetFlow(driver, TILE);
    }

    public boolean ensureOnHub() {
        return flow.ensureOnHub();
    }

    public String describeScreen() {
        return flow.describeScreen();
    }

    public boolean scrollToPrivacyTile() {
        return flow.scrollToTile();
    }

    public int swipesUsed() {
        return flow.swipesUsed();
    }

    /** Taps the tile and waits for the advisor picker sheet. */
    public boolean openPrivacySheet() {
        flow.tapTile();
        return flow.waitForSheet();
    }

    /** Picks the advisor and waits for the policy WebView page (WebView + Go back, sheet gone). */
    public boolean selectAdvisor(AdvisorSheetFlow.Advisor advisor) {
        return flow.pickAdvisor(advisor) && flow.waitForWebViewPage();
    }

    /** Closes the policy with the X (the clickable ImageView after Go back; never coordinates). */
    public AdvisorSheetFlow.CloseResult closeWithX() {
        return flow.closeWithX();
    }

    public AdvisorSheetFlow.WebViewContent readWebViewContent() {
        return flow.readPageContent();
    }
}
