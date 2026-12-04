package com.valueresearch.pages;

import com.valueresearch.pages.components.AdvisorSheetFlow;
import com.valueresearch.utils.ExecutionProfile;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Audit Status: Hub "More" tile "View our audit status" -> advisor picker sheet -> in-app WebView -> close.
 * Navigation, bounded tile scroll, close variants (X, or Go back only) and the WEBVIEW switch live in
 * {@link AdvisorSheetFlow}. What stays here is specific to this module: reading the compliance table (headers and data
 * rows) from the WebView. Evidence: fixtures/audit-status 01-03 and fixtures/privacy-policy/01 (Hub More section).
 */
public class AuditStatusPage {

    public static final String TILE = "View our audit status";

    /** The compliance table read from the WebView: header cell texts and the data rows (header row excluded). */
    public record AuditTable(List<String> headers, List<List<String>> dataRows) {
    }

    /** WEBVIEW content read: {@code read} is false when there is no WEBVIEW context or it could not be used. */
    public record WebViewRead(Set<String> handles, boolean read, String note, List<String> headings, String bodyText,
                              AuditTable table) {
    }

    private record AuditData(AdvisorSheetFlow.PageText text, AuditTable table) {
    }

    private static final AuditTable EMPTY_TABLE = new AuditTable(List.of(), List.of());

    private final AndroidDriver driver;
    private final AdvisorSheetFlow flow;

    public AuditStatusPage(AndroidDriver driver) {
        this.driver = driver;
        this.flow = new AdvisorSheetFlow(driver, TILE);
    }

    public boolean ensureOnHub() {
        return flow.ensureOnHub();
    }

    public String describeScreen() {
        return flow.describeScreen();
    }

    public boolean scrollToAuditTile() {
        return flow.scrollToTile();
    }

    public int swipesUsed() {
        return flow.swipesUsed();
    }

    /** Taps the tile and waits for the advisor picker sheet. */
    public boolean openAuditSheet() {
        flow.tapTile();
        return flow.waitForSheet();
    }

    /** Picks the advisor and waits for the audit WebView page (WebView + Go back, sheet gone). */
    public boolean selectAdvisor(AdvisorSheetFlow.Advisor advisor) {
        return flow.pickAdvisor(advisor) && flow.waitForWebViewPage();
    }

    /** Which close controls the audit page shows: the X (clickable ImageView after Go back) or only Go back. */
    public AdvisorSheetFlow.CloseVariant closeVariant() {
        return flow.closeVariant();
    }

    /** Closes with the X when {@code variant} is WITH_X, else with Go back; reports where the app landed. */
    public AdvisorSheetFlow.CloseResult closeAuditPage(AdvisorSheetFlow.CloseVariant variant) {
        return flow.close(variant);
    }

    /**
     * Headings, body text and the first table from the WebView (WEBVIEW context only, always switched back to
     * NATIVE_APP by the flow). Without a usable WEBVIEW context {@code read} is false.
     */
    public WebViewRead readWebViewContent() {
        AdvisorSheetFlow.WebViewResult<AuditData> result = flow.readWebViewContent(this::readAuditData);
        if (!result.read()) {
            return new WebViewRead(result.handles(), false, result.note(), List.of(), "", EMPTY_TABLE);
        }
        AuditData data = result.value();
        return new WebViewRead(result.handles(), true, "", data.text().headings(), data.text().bodyText(), data.table());
    }

    /** Runs inside the WEBVIEW context. The table is loaded after the page: wait for one with at least a data row. */
    private AuditData readAuditData() {
        AtomicReference<AuditTable> table = new AtomicReference<>(EMPTY_TABLE);
        waitUntil(() -> {
            table.set(readFirstTable());
            return !table.get().dataRows().isEmpty();
        }, ExecutionProfile.defaultWait());
        return new AuditData(flow.readPageText(), table.get());
    }

    /** First table on the page: header cells (th, else the first row's cells) and the remaining rows' cell texts. */
    private AuditTable readFirstTable() {
        List<WebElement> tables = driver.findElements(By.tagName("table"));
        if (tables.isEmpty()) {
            return EMPTY_TABLE;
        }
        List<String> headers = new ArrayList<>();
        for (WebElement header : tables.get(0).findElements(By.tagName("th"))) {
            headers.add(header.getText().trim());
        }
        List<List<String>> rows = new ArrayList<>();
        for (WebElement row : tables.get(0).findElements(By.tagName("tr"))) {
            List<String> cells = new ArrayList<>();
            for (WebElement cell : row.findElements(By.tagName("td"))) {
                cells.add(cell.getText().trim());
            }
            if (!cells.isEmpty()) {
                rows.add(cells);
            }
        }
        if (headers.isEmpty() && !rows.isEmpty()) {
            headers = rows.remove(0);   // header row made of td cells
        }
        return new AuditTable(headers, rows);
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
}
