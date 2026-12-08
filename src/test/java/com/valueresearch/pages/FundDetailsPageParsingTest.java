package com.valueresearch.pages;

import com.valueresearch.pages.FundDetailsPage.ArticleHeader;
import com.valueresearch.pages.FundDetailsPage.ArticleScan;
import com.valueresearch.pages.FundDetailsPage.DiscreteTable;
import com.valueresearch.pages.FundDetailsPage.VisibleTextNode;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Device-free self-check of the Discrete Returns reader. It builds {@link VisibleTextNode}s and runs the same
 * scoping, row parsing and chip-readiness code the device test uses, so a type mix-up between VisibleTextNode and
 * WebElement or a broken row grammar fails here in milliseconds instead of on the device.
 *
 * Row grammar (confirmed on device): label, Fund, OPTIONAL quartile badge (Q1..Q4), Index, Cat avg, for example
 * "2025, 12.2, Q1, 7.6, 4.6" and "20-Nov, 2.7, Q1, 1.6, 1.1".
 *
 * Run: mvn test -Dtest=FundDetailsPageParsingTest
 */
public class FundDetailsPageParsingTest {

    private static final int SCREEN_HEIGHT = 2800;
    private static final int[] COLUMN_X = {70, 330, 520, 730, 1000};

    private final FundDetailsPage page = new FundDetailsPage(null);

    private static VisibleTextNode node(String text, int x, int y) {
        return new VisibleTextNode(text, x, y, 60);
    }

    /** Heading, chips, header row, then one screen row per String[] (any number of cells), Trailing Returns ends the scope. */
    private static List<VisibleTextNode> screen(String header, String[]... rows) {
        List<VisibleTextNode> nodes = new ArrayList<>(Arrays.asList(
                node("SIP Returns", 70, 50),
                node("Discrete Returns", 70, 200),
                node("Yearly", 70, 300),
                node("Quarterly", 300, 300),
                node("Monthly", 550, 300),
                node("Weekly", 800, 300),
                node(header, 70, 450),
                node("Fund", 330, 450),
                node("Index", 730, 450),
                node("Cat avg", 1000, 450)
        ));

        int y = 540;

        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                nodes.add(node(row[i], COLUMN_X[i], y));
            }

            y += 100;
        }

        nodes.add(node("Trailing Returns", 70, 1500));
        nodes.add(node("Short-term", 70, 1600));

        return nodes;
    }

    private DiscreteTable read(String chip, String header, String[]... rows) {
        return page.readDiscreteTable(chip, page.scopeDiscreteReturnsNodes(screen(header, rows), SCREEN_HEIGHT));
    }

    @Test(groups = {"unit"})
    public void scopeKeepsOnlyTheDiscreteTable() {
        List<VisibleTextNode> scoped = page.scopeDiscreteReturnsNodes(
                screen("Year", new String[]{"2025", "12.2", "Q1", "7.6", "4.6"}), SCREEN_HEIGHT);

        List<String> texts = new ArrayList<>();

        for (VisibleTextNode scopedNode : scoped) {
            texts.add(scopedNode.text);
        }

        Assert.assertTrue(texts.contains("Discrete Returns") && texts.contains("2025"), "table in scope: " + texts);
        Assert.assertFalse(texts.contains("SIP Returns") || texts.contains("Trailing Returns") || texts.contains("Short-term"),
                "neighbouring sections excluded: " + texts);
    }

    @Test(groups = {"unit"})
    public void yearlyRowWithQuartileBadgeIsParsed() {
        DiscreteTable table = read("Yearly", "Year",
                new String[]{"2025", "12.2", "Q1", "7.6", "4.6"},
                new String[]{"2024", "21.4", "Q3", "--", "-"});

        Assert.assertTrue(table.headerFound, "header Year is the first cell of its row");
        Assert.assertEquals(table.rows.size(), 2);
        Assert.assertEquals(Arrays.asList(table.rows.get(0)), Arrays.asList("2025", "12.2", "Q1", "7.6", "4.6"));
        Assert.assertEquals(table.rows.get(1)[3], "--");
        Assert.assertTrue(page.isDiscreteTableReady("Yearly", table));
    }

    @Test(groups = {"unit"})
    public void rowWithoutQuartileBadgeIsAlsoParsed() {
        DiscreteTable table = read("Yearly", "Year", new String[]{"2023", "10.0", "7.6", "4.6"});

        Assert.assertEquals(Arrays.asList(table.rows.get(0)), Arrays.asList("2023", "10.0", "", "7.6", "4.6"));
    }

    @Test(groups = {"unit"})
    public void weeklyLabelsAreDdMon() {
        DiscreteTable table = read("Weekly", "Week", new String[]{"20-Nov", "2.7", "Q1", "1.6", "1.1"});

        Assert.assertEquals(table.rows.get(0)[0], "20-Nov");
        Assert.assertEquals(table.rows.get(0)[2], "Q1");
        Assert.assertTrue(page.isDiscreteTableReady("Weekly", table));
        Assert.assertFalse(page.isDiscreteLabelValidForChip("Weekly", "Sep-26"));
    }

    @Test(groups = {"unit"})
    public void monthlyAndQuarterlyLabelsAreMonYy() {
        Assert.assertTrue(page.isDiscreteTableReady("Monthly", read("Monthly", "Month", new String[]{"Oct-26", "1.0", "Q2", "2.0", "3.0"})));
        Assert.assertTrue(page.isDiscreteTableReady("Quarterly", read("Quarterly", "Quarter", new String[]{"Sep-26", "1.0", "Q4", "2.0", "3.0"})));
        Assert.assertFalse(page.isDiscreteLabelValidForChip("Monthly", "2025"));
        Assert.assertFalse(page.isDiscreteLabelValidForChip("Yearly", "Sep-26"));
    }

    @Test(groups = {"unit"})
    public void headerChangeIsTheOnlyChipSwitchWait() {
        // Previous chip's header still showing: not ready, even though the row label already fits.
        DiscreteTable oldHeader = read("Monthly", "Quarter", new String[]{"Oct-26", "1.0", "Q2", "2.0", "3.0"});

        Assert.assertFalse(page.isDiscreteTableReady("Monthly", oldHeader), "expected header 'Month'");
    }

    @Test(groups = {"unit"})
    public void scopingWithoutAHeadingReturnsNothingInsteadOfThrowing() {
        List<VisibleTextNode> scoped = page.scopeDiscreteReturnsNodes(
                Arrays.asList(node("Trailing Returns", 70, 100), node("Short-term", 70, 200)), SCREEN_HEIGHT);

        Assert.assertTrue(scoped.isEmpty(), "no heading, no scope");
    }

    // ---- News "More" article (structure only) ----

    private static VisibleTextNode view(String text, int y) {
        return new VisibleTextNode(text, 70, y, 60, "android.view.View");
    }

    private static List<VisibleTextNode> articleTop() {
        return Arrays.asList(
                view("Go back", 100),
                view("SPECIAL REPORT", 300),
                view("BY", 380),
                view("RESEARCH DESK", 380),
                view("12 Jan, 2011", 460),
                view("A headline of the article?", 540),
                view("A standfirst sentence that summarises the article for the reader.", 640)
        );
    }

    @Test(groups = {"unit"})
    public void articleHeaderIsReadFromSeparateNodes() {
        ArticleHeader header = page.parseArticleHeader(articleTop());

        Assert.assertNotNull(header, "header parsed");
        Assert.assertEquals(header.category, "SPECIAL REPORT");
        Assert.assertEquals(header.author, "RESEARCH DESK");
        Assert.assertEquals(header.date, "12 Jan, 2011");
        Assert.assertEquals(header.title, "A headline of the article?");
        Assert.assertTrue(header.standfirst.startsWith("A standfirst"));
    }

    @Test(groups = {"unit"})
    public void articleHeaderIsNullWhileTheByLineIsMissing() {
        Assert.assertNull(page.parseArticleHeader(Arrays.asList(view("Go back", 100), view("Loading", 200))));
    }

    @Test(groups = {"unit"})
    public void articleScanCountsParagraphsSectionsAndFundBlocks() {
        ArticleHeader header = page.parseArticleHeader(articleTop());
        String longText = "word ".repeat(30);
        ArticleScan scan = new ArticleScan();

        List<VisibleTextNode> screen = new ArrayList<>(articleTop());
        screen.add(view(longText + "one", 800));
        screen.add(view(longText + "two", 900));
        screen.add(view("Why it matters\n" + longText, 1000));
        screen.add(new VisibleTextNode("Some Equity Fund", 70, 1100, 60, "android.widget.Button"));
        screen.add(view(" (Rated 4 stars)", 1100));

        page.scanArticleScreen(screen, header, scan);
        // The same screen read again after a swipe adds nothing (dedupe).
        page.scanArticleScreen(screen, header, scan);

        Assert.assertEquals(scan.paragraphKeys.size(), 3, "paragraphs, header texts excluded");
        Assert.assertTrue(scan.sectionHeadings.contains("Why it matters"), "sub-headed section: " + scan.sectionHeadings);
        Assert.assertTrue(scan.fundNames.contains("Some Equity Fund"), "fund block: " + scan.fundNames);
        Assert.assertTrue(scan.ratedTextSeen);
    }

    @Test(groups = {"unit"})
    public void buttonNotFollowedByARatedViewIsNotAFundBlock() {
        ArticleHeader header = page.parseArticleHeader(articleTop());
        ArticleScan scan = new ArticleScan();

        page.scanArticleScreen(Arrays.asList(
                new VisibleTextNode("Just a button", 70, 900, 60, "android.widget.Button"),
                view("(not a rating)", 900)), header, scan);

        Assert.assertTrue(scan.fundNames.isEmpty());
    }
}
