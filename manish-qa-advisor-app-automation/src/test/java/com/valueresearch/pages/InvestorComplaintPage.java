package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import io.appium.java_client.android.AndroidDriver;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Investor Complaint: Hub "More" tile "Submit or track complaint" -> advisor picker sheet -> in-app page -> close.
 * The navigation, bounded tile scroll, close and WEBVIEW switch live in {@link AdvisorSheetFlow}; this page names the tile
 * and exposes the steps the test uses. The tile content-desc comes from fixtures/privacy-policy/01-hub-more-section.xml.
 * There is no fixtures/investor-complaint capture yet, so the page is assumed to be a WebView page (WebView + Go back);
 * when it is not, the failure message lists the content-descs that were actually on screen.
 *
 * No complaint is ever submitted: the flow only opens the page, reads it and closes it.
 */
public class InvestorComplaintPage {

    public static final String TILE = "Submit or track complaint";

    private static final Pattern CONTENT_DESC = Pattern.compile("content-desc=\"([^\"]*)\"");

    private final AndroidDriver driver;
    private final AdvisorSheetFlow flow;

    public InvestorComplaintPage(AndroidDriver driver) {
        this.driver = driver;
        this.flow = new AdvisorSheetFlow(driver, TILE);
    }

    public boolean ensureOnHub() {
        return flow.ensureOnHub();
    }

    public String describeScreen() {
        return flow.describeScreen();
    }

    public boolean scrollToComplaintTile() {
        return flow.scrollToTile();
    }

    public int swipesUsed() {
        return flow.swipesUsed();
    }

    /** Taps the tile and waits (default timeout) for the advisor picker sheet. */
    public boolean openComplaintSheet() {
        flow.tapTile();
        return flow.waitForSheet();
    }

    /** Picks the advisor, then waits (default timeout) for the page: WebView + Go back present, sheet gone. */
    public boolean selectAdvisor(AdvisorSheetFlow.Advisor advisor) {
        return flow.pickAdvisor(advisor) && flow.waitForWebViewPage();
    }

    public AdvisorSheetFlow.WebViewContent readWebViewContent() {
        return flow.readPageContent();
    }

    /** Closes with the X (else Go back with a warning) and verifies Hub with the tile visible. */
    public AdvisorSheetFlow.CloseOutcome closeToHub(AdvisorSheetFlow.Advisor advisor) {
        return flow.closeToHub(advisor.label() + " investor complaint page");
    }

    /** Distinct non-blank content-desc values of the current screen (at most 40, clipped), for failure messages. */
    public String visibleContentDescs() {
        Set<String> descs = new LinkedHashSet<>();
        Matcher matcher = CONTENT_DESC.matcher(driver.getPageSource());
        while (matcher.find() && descs.size() < 40) {
            String desc = matcher.group(1).replace("&#10;", " ").replace("&amp;", "&").trim();
            if (!desc.isEmpty()) {
                descs.add(desc.length() > 60 ? desc.substring(0, 59) + "…" : desc);
            }
        }
        return descs.toString();
    }
}
