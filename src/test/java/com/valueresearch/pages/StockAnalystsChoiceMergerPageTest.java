package com.valueresearch.pages;

import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.pages.components.MergerRows;
import com.valueresearch.pages.components.MergerRows.MergedRow;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Device-free checks of the merged-row parsing, list geometry, default-sort reading and chevron comparison.
 * Page sources in src/test/resources/fixtures/analyst-choice are real device captures (Buy tab, HDFC merger).
 */
public class StockAnalystsChoiceMergerPageTest {

    private static final int DEVICE_WIDTH = 1280;
    private static final int DEVICE_HEIGHT = 2800;
    private static final Bounds VIEWPORT = new Bounds(0, 420, DEVICE_WIDTH, DEVICE_HEIGHT);
    private static final String HDFC_DESC =
            "HDFC [Merged] (merger from Housing Development Finance Corporation Ltd. [Merged])";
    private static final List<String> HDFC_SUB_ROWS =
            List.of("HDFC Bank Ltd.", "Housing Development Finance Corporation Ltd. [Merged]");

    private static String fixture(String name) {
        try (InputStream stream = StockAnalystsChoiceMergerPageTest.class
                .getResourceAsStream("/fixtures/analyst-choice/" + name)) {
            Assert.assertNotNull(stream, "missing fixture " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new AssertionError("Cannot read fixture " + name, unreadable);
        }
    }

    private static MergedRow onlyMergedRow(String xml) {
        List<MergedRow> rows = MergerRows.mergedRows(xml, MergerRows.viewportOf(xml, DEVICE_WIDTH, DEVICE_HEIGHT));
        Assert.assertEquals(rows.size(), 1, "merged rows");
        return rows.get(0);
    }

    // ------------------------------------------------------------------ real fixtures

    @Test(groups = {"unit"})
    public void collapsedFixtureHasNoSubRowsAndVardhmanSpecialFollows() {
        String xml = fixture("buy-merged-collapsed.xml");
        MergedRow row = onlyMergedRow(xml);

        Assert.assertEquals(row.name(), HDFC_DESC);
        Assert.assertEquals(row.subRowNames(), List.of(), "neighbouring stocks must not count as sub-rows");
        Assert.assertTrue(row.isCollapsed());
        Assert.assertEquals(MergerRows.followingStock(xml, row), Optional.of("Vardhman Special"));
    }

    @Test(groups = {"unit"})
    public void expandedFixtureHasExactlyTheTwoHdfcSubRowsAndVardhmanSpecialFollows() {
        String xml = fixture("buy-merged-expanded.xml");
        MergedRow row = onlyMergedRow(xml);

        Assert.assertEquals(row.subRowNames(), HDFC_SUB_ROWS);
        Assert.assertFalse(row.isCollapsed());
        Assert.assertEquals(MergerRows.followingStock(xml, row), Optional.of("Vardhman Special"));
    }

    @Test(groups = {"unit"})
    public void rowRegionAndStockPositionsOfTheRealSource() {
        String xml = fixture("buy-merged-collapsed.xml");
        Bounds area = MergerRows.viewportOf(xml, DEVICE_WIDTH, DEVICE_HEIGHT);

        Assert.assertEquals(area.top(), 655, "the row region starts at the bottom of the Stocks header cell");
        Map<String, Integer> positions = MergerRows.stockPositions(xml, area);
        Assert.assertEquals(positions.get("Vardhman Special"), Integer.valueOf(1563));
        Assert.assertEquals(positions.get("CAMS"), Integer.valueOf(695));
        Assert.assertFalse(positions.containsKey("VRL Logistics"), "that row is under the sticky header");
        for (String header : List.of("Stocks", "Reco\nDate", "Reco Date")) {
            Assert.assertFalse(positions.containsKey(header), header + " is a header, not a row");
        }
        Assert.assertTrue(positions.keySet().stream().noneMatch(name -> name.matches("\\d{2}-[A-Za-z]{3}-\\d{2}")),
                "date cells are not stock names");
    }

    @Test(groups = {"unit"})
    public void mergedRowOutsideTheRowRegionIsIgnored() {
        String xml = fixture("buy-merged-collapsed.xml");

        Assert.assertTrue(MergerRows.mergedRows(xml, new Bounds(0, 1500, DEVICE_WIDTH, DEVICE_HEIGHT)).isEmpty(),
                "row starts above the region");
        Assert.assertTrue(MergerRows.mergedRows(xml, new Bounds(0, 655, DEVICE_WIDTH, 1450)).isEmpty(),
                "row ends below the region");
    }

    // ------------------------------------------------------------------ the checkbox-cell rule

    private static String checkbox() {
        return "<android.view.View class=\"android.view.View\" bounds=\"[0,0][151,213]\">"
                + "<android.view.View class=\"android.view.View\" clickable=\"true\" bounds=\"[0,0][151,213]\"/>"
                + "</android.view.View>";
    }

    private static String view(String desc) {
        return "<android.view.View class=\"android.view.View\" content-desc=\"" + desc
                + "\" clickable=\"true\" bounds=\"[154,1563][676,1776]\"/>";
    }

    private static String mergedImage() {
        return "<android.widget.ImageView class=\"android.widget.ImageView\" content-desc=\"" + HDFC_DESC
                + "\" clickable=\"true\" bounds=\"[189,1400][641,1505]\"/>";
    }

    /** Sticky header cell, then one flat container of row siblings. */
    private static String listPage(String rows) {
        return """
                <hierarchy>
                  <android.widget.ScrollView class="android.widget.ScrollView" bounds="[0,350][1280,2646]">
                    <android.widget.ImageView class="android.widget.ImageView" content-desc="Stocks"
                        clickable="true" bounds="[189,497][641,655]"/>
                    <android.view.View class="android.view.View" bounds="[0,480][679,2646]">
                    %s
                    </android.view.View>
                  </android.widget.ScrollView>
                </hierarchy>
                """.formatted(rows);
    }

    @Test(groups = {"unit"})
    public void subRowsAreTheDescSiblingsUpToTheNextCheckboxCell() {
        String xml = listPage(checkbox() + view("Saregama India") + checkbox() + mergedImage()
                + view("Sub A") + view("Sub B") + view("Sub C") + checkbox() + view("ABB India"));
        MergedRow row = onlyMergedRow(xml);

        Assert.assertEquals(row.subRowNames(), List.of("Sub A", "Sub B", "Sub C"));
        Assert.assertEquals(MergerRows.followingStock(xml, row), Optional.of("ABB India"));
    }

    @Test(groups = {"unit"})
    public void viewWithMergedTextAloneIsNotAMergedRow() {
        String xml = listPage(checkbox() + view("Housing Development Finance Corporation Ltd. [Merged]"));

        Assert.assertTrue(MergerRows.mergedRows(xml, VIEWPORT).isEmpty(),
                "a View with [Merged] must not count as a merged row");
    }

    @Test(groups = {"unit"})
    public void imageViewWithoutMergedMarkIsNotAMergedRow() {
        String xml = listPage(checkbox() + "<android.widget.ImageView class=\"android.widget.ImageView\""
                + " content-desc=\"HDFC (merger from Housing Development Finance Corporation Ltd.)\""
                + " bounds=\"[189,1400][641,1505]\"/>");

        Assert.assertTrue(MergerRows.mergedRows(xml, VIEWPORT).isEmpty());
    }

    @Test(groups = {"unit"})
    public void noFollowingStockWhenTheMergedRowIsTheLastRow() {
        String xml = listPage(checkbox() + view("Saregama India") + checkbox() + mergedImage());
        MergedRow row = onlyMergedRow(xml);

        Assert.assertTrue(row.isCollapsed());
        Assert.assertTrue(MergerRows.followingStock(xml, row).isEmpty());
    }

    @Test(groups = {"unit"})
    public void aSiblingWithoutDescEndsTheGroupWhenItIsNotACheckboxCell() {
        String blank = "<android.view.View class=\"android.view.View\" bounds=\"[0,0][10,10]\"/>";
        String xml = listPage(checkbox() + mergedImage() + view("Sub A") + blank + view("Not a sub-row"));

        Assert.assertEquals(onlyMergedRow(xml).subRowNames(), List.of("Sub A"));
    }

    // ------------------------------------------------------------------ list geometry

    @Test(groups = {"unit"})
    public void rowRegionFallsBackToTheTabBarBottomWithoutTheHeaderAndNeverFails() {
        String withTabs = "<hierarchy>"
                + "<android.view.View class=\"android.view.View\" content-desc=\"Buy, tab 1 of 3\" bounds=\"[0,200][360,290]\"/>"
                + "<android.view.View class=\"android.view.View\" content-desc=\"Hold, tab 2 of 3\" bounds=\"[360,200][720,290]\"/>"
                + "</hierarchy>";
        String nothing = "<hierarchy><android.view.View class=\"android.view.View\" bounds=\"[0,0][10,10]\"/></hierarchy>";

        Assert.assertEquals(MergerRows.viewportOf(withTabs, DEVICE_WIDTH, DEVICE_HEIGHT),
                new Bounds(0, 290, DEVICE_WIDTH, DEVICE_HEIGHT));
        Assert.assertEquals(MergerRows.viewportOf(nothing, DEVICE_WIDTH, DEVICE_HEIGHT),
                new Bounds(0, DEVICE_HEIGHT / 4, DEVICE_WIDTH, DEVICE_HEIGHT));
    }

    @Test(groups = {"unit"})
    public void headerCellsAreNeverRowCandidatesEvenInsideTheRowRegion() {
        String xml = fixture("buy-merged-collapsed.xml");
        Map<String, Integer> positions = MergerRows.stockPositions(xml, new Bounds(0, 0, DEVICE_WIDTH, DEVICE_HEIGHT));

        Assert.assertFalse(positions.containsKey("Stocks"), "the Stocks header is not a stock row");
        for (String header : List.of("Stocks", "Reco\nDate", "Reco Date", "Exit\nDate", "Cur\nPrice", "Cur Price")) {
            Assert.assertTrue(MergerRows.isHeaderDesc(header), header);
        }
        Assert.assertFalse(MergerRows.isHeaderDesc("Stocks Ltd."));
        Assert.assertFalse(MergerRows.isHeaderDesc("ABB India"));
    }

    @Test(groups = {"unit"})
    public void listMovementIsDetectedFromStockNamePositions() {
        Assert.assertTrue(MergerRows.moved(Map.of("A", 500), Map.of("B", 500)), "no stock name in common");
        Assert.assertTrue(MergerRows.moved(Map.of("A", 500), Map.of("A", 900)), "shifted by 400 px");
        Assert.assertFalse(MergerRows.moved(Map.of("A", 500), Map.of("A", 510)), "10 px is below the threshold");
        Assert.assertFalse(MergerRows.moved(Map.of(), Map.of()), "nothing to compare");
    }

    // ------------------------------------------------------------------ default sort

    /** Three rows with a Reco Date and an Exit Date column; the second row is newer than the first. */
    private static String sortPage(String first, String second, String third) {
        return """
                <hierarchy>
                  <android.widget.ImageView class="android.widget.ImageView" content-desc="Stocks" bounds="[0,300][540,420]"/>
                  <android.widget.ImageView class="android.widget.ImageView" content-desc="Reco&#10;Date" bounds="[540,300][780,420]"/>
                  <android.widget.ImageView class="android.widget.ImageView" content-desc="Exit&#10;Date" bounds="[780,300][1000,420]"/>
                  <android.view.View class="android.view.View" bounds="[0,420][1080,540]">
                    <android.view.View class="android.view.View" content-desc="Saregama India" bounds="[0,420][540,540]"/>
                    <android.view.View class="android.view.View" content-desc="%s" bounds="[540,420][780,540]"/>
                    <android.view.View class="android.view.View" content-desc="01-Jan-20" bounds="[780,420][1000,540]"/>
                  </android.view.View>
                  <android.view.View class="android.view.View" bounds="[0,540][1080,660]">
                    <android.view.View class="android.view.View" content-desc="ABB India" bounds="[0,540][540,660]"/>
                    <android.view.View class="android.view.View" content-desc="%s" bounds="[540,540][780,660]"/>
                  </android.view.View>
                  <android.view.View class="android.view.View" bounds="[0,660][1080,780]">
                    <android.view.View class="android.view.View" content-desc="Divi's Laboratories" bounds="[0,660][540,780]"/>
                    <android.view.View class="android.view.View" content-desc="%s" bounds="[540,660][780,780]"/>
                  </android.view.View>
                </hierarchy>
                """.formatted(first, second, third);
    }

    @Test(groups = {"unit"})
    public void firstThreeRowDatesComeFromTheDateColumnOfTheTab() {
        String xml = sortPage("14-May-26", "12-May-26", "03-Apr-26");

        List<LocalDate> reco = MergerRows.firstRowDates(xml, VIEWPORT,
                StockAnalystsChoiceMergerPage.Tab.BUY.dateHeaderPattern(), 3);
        List<LocalDate> exit = MergerRows.firstRowDates(xml, VIEWPORT,
                StockAnalystsChoiceMergerPage.Tab.SELL.dateHeaderPattern(), 3);

        Assert.assertEquals(reco, List.of(LocalDate.of(2026, 5, 14), LocalDate.of(2026, 5, 12), LocalDate.of(2026, 4, 3)));
        Assert.assertEquals(exit, List.of(LocalDate.of(2020, 1, 1)), "only the first row has an Exit Date");
        Assert.assertTrue(MergerRows.isDescending(reco));
    }

    @Test(groups = {"unit"})
    public void realSourceYieldsTheFirstThreeRowDatesInDescendingOrder() {
        String xml = fixture("buy-merged-collapsed.xml");
        Bounds area = MergerRows.viewportOf(xml, DEVICE_WIDTH, DEVICE_HEIGHT);

        List<LocalDate> dates = MergerRows.firstRowDates(xml, area,
                StockAnalystsChoiceMergerPage.Tab.BUY.dateHeaderPattern(), 3);

        Assert.assertEquals(dates, List.of(LocalDate.of(2022, 10, 11), LocalDate.of(2022, 9, 23),
                LocalDate.of(2022, 9, 9)), "rows under the sticky header are skipped; CAMS, Glaxosmithkline, HDFC AMC");
        Assert.assertTrue(MergerRows.isDescending(dates));
    }

    @Test(groups = {"unit"})
    public void defaultSortCheckDetectsAnAscendingList() {
        String ascending = sortPage("03-Apr-26", "12-May-26", "14-May-26");

        List<LocalDate> dates = MergerRows.firstRowDates(ascending, VIEWPORT,
                StockAnalystsChoiceMergerPage.Tab.HOLD.dateHeaderPattern(), 3);

        Assert.assertFalse(MergerRows.isDescending(dates), dates.toString());
        Assert.assertTrue(MergerRows.isDescending(List.of(LocalDate.of(2026, 5, 12),
                LocalDate.of(2026, 5, 12))), "equal dates keep descending order");
    }

    @Test(groups = {"unit"})
    public void chevronAreaIsTheRightFifteenPercentWithFullRowHeight() {
        Bounds area = MergerRows.chevronArea(new Bounds(0, 500, 1000, 620));

        Assert.assertEquals(area, new Bounds(850, 500, 1000, 620));
    }

    @Test(groups = {"unit"})
    public void chevronDifferenceIsZeroForEqualCropsAndAboveThresholdWhenTheChevronFlips() {
        BufferedImage down = chevron(true);
        BufferedImage up = chevron(false);

        Assert.assertEquals(MergerRows.chevronDifference(down, chevron(true)), 0.0, 1e-12);
        double flipped = MergerRows.chevronDifference(down, up);
        Assert.assertTrue(flipped > StockAnalystsChoiceMergerPage.CHEVRON_FLIPPED_MIN,
                "flipped chevron difference " + flipped);
        Assert.assertTrue(MergerRows.chevronDifference(down, chevron(true))
                <= StockAnalystsChoiceMergerPage.CHEVRON_RESTORED_MAX);
    }

    /** A 150 x 120 white crop with a thick chevron pointing down (collapsed) or up (expanded). */
    private static BufferedImage chevron(boolean pointingDown) {
        BufferedImage image = new BufferedImage(150, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 150, 120);
            g.setColor(Color.BLACK);
            int tip = pointingDown ? 75 : 45;
            int arms = pointingDown ? 45 : 75;
            for (int offset = -1; offset <= 1; offset++) {
                g.drawLine(55, arms + offset, 75, tip + offset);
                g.drawLine(75, tip + offset, 95, arms + offset);
            }
        } finally {
            g.dispose();
        }
        return image;
    }
}
