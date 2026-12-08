package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import io.appium.java_client.android.AndroidDriver;

/**
 * Refund Policy: Hub tile "View our refund policy" -> advisor picker sheet -> in-app policy WebView -> close.
 * The navigation, close and WEBVIEW-content logic lives in {@link AdvisorSheetFlow}; this page names the tile and
 * exposes the steps the test uses. Evidence: fixtures/refund-policy 01-03.
 */
public class RefundPolicyPage {

    public static final String TILE = "View our refund policy";

    private final AdvisorSheetFlow flow;

    public RefundPolicyPage(AndroidDriver driver) {
        this.flow = new AdvisorSheetFlow(driver, TILE);
    }

    public boolean ensureOnHub() {
        return flow.ensureOnHub();
    }

    public String describeScreen() {
        return flow.describeScreen();
    }

    /** Scrolls Hub to the refund tile (bounded swipes), taps it and waits for the advisor picker sheet. */
    public boolean openRefundSheetFromHub() {
        return flow.scrollToTile() && flow.tapTile() && flow.waitForSheet();
    }

    /** Picks the advisor and waits for the policy WebView page (WebView + Go back, sheet gone). */
    public boolean selectAdvisor(AdvisorSheetFlow.Advisor advisor) {
        return flow.pickAdvisor(advisor) && flow.waitForWebViewPage();
    }

    public AdvisorSheetFlow.CloseResult closeWithGoBack() {
        return flow.closeWithGoBack();
    }

    public AdvisorSheetFlow.CloseResult closeWithX() {
        return flow.closeWithX();
    }

    public AdvisorSheetFlow.WebViewContent readWebViewContent() {
        return flow.readPageContent();
    }
}
