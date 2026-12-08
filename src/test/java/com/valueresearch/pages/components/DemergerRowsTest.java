package com.valueresearch.pages.components;

import com.valueresearch.pages.components.DemergerRows.DemergedRow;
import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.pages.components.MergerRows.MergedRow;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Device-free checks of the demerged-row parsing. hold-demerged.xml is a real Hold-tab capture with one demerged row
 * (Hitachi Energy, de-merged from ABB India) and one merged ImageView row (PVR Inox); the inline sources cover
 * malformed shapes the device does not currently produce.
 */
public class DemergerRowsTest {

    private static final int DEVICE_WIDTH = 1280;
    private static final int DEVICE_HEIGHT = 2800;
    private static final String PVR_DESC = "PVR Inox Ltd. (merger from INOX Leisure Ltd. [Merged])";
    private static final String VIEW = "android.view.View";
    private static final String IMAGE_VIEW = "android.widget.ImageView";

    private static String fixture(String name) {
        try (InputStream stream = DemergerRowsTest.class.getResourceAsStream("/fixtures/analyst-choice/" + name)) {
            Assert.assertNotNull(stream, "missing fixture " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new AssertionError("Cannot read fixture " + name, unreadable);
        }
    }

    private static Bounds viewportOf(String xml) {
        return MergerRows.viewportOf(xml, DEVICE_WIDTH, DEVICE_HEIGHT);
    }

    // ------------------------------------------------------------------ real fixture

    @Test(groups = {"unit"})
    public void holdFixtureHasExactlyTheHitachiEnergyDemergedRow() {
        String xml = fixture("hold-demerged.xml");
        List<DemergedRow> rows = DemergerRows.demergedRows(xml, viewportOf(xml));

        Assert.assertEquals(rows.size(), 1, "demerged rows: " + rows);
        DemergedRow row = rows.get(0);
        Assert.assertEquals(row.name(), "Hitachi Energy");
        Assert.assertEquals(row.parent(), "ABB India");
        Assert.assertEquals(row.lines(), List.of("Hitachi Energy", "(De-merged from ABB India)"));
        Assert.assertEquals(row.rawDesc(), "Hitachi Energy\n(De-merged from ABB India)");
        Assert.assertTrue(DemergerRows.PARENT_LINE.matcher(row.lines().get(1)).matches());
    }

    @Test(groups = {"unit"})
    public void demergedRowOfTheFixtureIsANormalRow() {
        String xml = fixture("hold-demerged.xml");
        DemergedRow row = DemergerRows.demergedRows(xml, viewportOf(xml)).get(0);

        Assert.assertTrue(row.isViewNotImageView(), "class " + row.className());
        Assert.assertTrue(row.precededByCheckbox(), "its own checkbox cell comes first");
        Assert.assertEquals(row.subRowCount(), 0);
        Assert.assertEquals(row.bounds(), new Bounds(154, 912, 676, 1125));
        Assert.assertEquals(row.previousStock(), "divi's lab");
        Assert.assertEquals(row.nextStock(), "divi's lab");
    }

    @Test(groups = {"unit"})
    public void mergedImageViewRowIsNotDemergedAndDemergedRowIsNotMerged() {
        String xml = fixture("hold-demerged.xml");
        Bounds viewport = viewportOf(xml);

        List<MergedRow> merged = MergerRows.mergedRows(xml, viewport);
        Assert.assertEquals(merged.size(), 1, "merged rows: " + merged);
        Assert.assertEquals(merged.get(0).name(), PVR_DESC, "the merger rule still reads the PVR Inox row");
        Assert.assertTrue(merged.get(0).isCollapsed());

        for (DemergedRow demerged : DemergerRows.demergedRows(xml, viewport)) {
            Assert.assertFalse(demerged.rawDesc().contains("[Merged]"));
            Assert.assertTrue(merged.stream().noneMatch(row -> row.name().contains(demerged.name())),
                    "a demerged row must not be reported as merged: " + demerged.name());
        }
        Assert.assertFalse(DemergerRows.isDemergedDesc(PVR_DESC));
    }

    @Test(groups = {"unit"})
    public void rowOutsideTheRowRegionIsNotReturned() {
        String xml = fixture("hold-demerged.xml");
        Bounds below = new Bounds(0, 1000, DEVICE_WIDTH, DEVICE_HEIGHT);
        Assert.assertEquals(DemergerRows.demergedRows(xml, below), List.of());
    }

    // ------------------------------------------------------------------ inline shapes

    @Test(groups = {"unit"})
    public void malformedRowsAreReturnedWithTheirShape() {
        String xml = hierarchy(
                checkbox(500), row(VIEW, "Solo (De-merged from X)", 500),
                checkbox(720), row(VIEW, "Three&#10;(De-merged from P)&#10;extra", 720),
                checkbox(940), row(IMAGE_VIEW, "Chev&#10;(De-merged from P)", 940),
                row(VIEW, "Loose&#10;(De-merged from Q)", 1160),
                checkbox(1380), row(VIEW, "Next", 1380));
        List<DemergedRow> rows = DemergerRows.demergedRows(xml, new Bounds(0, 400, DEVICE_WIDTH, DEVICE_HEIGHT));

        Assert.assertEquals(rows.size(), 4);
        DemergedRow solo = rows.get(0);
        Assert.assertEquals(solo.lines().size(), 1);
        Assert.assertNull(solo.parent(), "a one-line row has no line 2");
        Assert.assertNull(solo.previousStock());

        DemergedRow three = rows.get(1);
        Assert.assertEquals(three.lines().size(), 3);
        Assert.assertEquals(three.parent(), "P");
        Assert.assertEquals(three.previousStock(), "solo (de-merged from x)");

        DemergedRow chevron = rows.get(2);
        Assert.assertFalse(chevron.isViewNotImageView());
        Assert.assertEquals(chevron.subRowCount(), 1, "the described View after it, up to the next checkbox cell");
        Assert.assertEquals(chevron.nextStock(), "next");

        Assert.assertFalse(rows.get(3).precededByCheckbox(), "no checkbox cell before this one");
    }

    @Test(groups = {"unit"})
    public void normalizationOfLinesStripsNbspAndKeepsEmptyLines() {
        Assert.assertEquals(DemergerRows.lines("A \n (De-merged from B) \n"), List.of("A", "(De-merged from B)", ""));
    }

    // ------------------------------------------------------------------ drawer title

    @Test(groups = {"unit"})
    public void drawerTitleMustStartWithTheStockNameAfterNormalization() {
        String xml = fixture("hold-demerged.xml");
        DemergedRow row = DemergerRows.demergedRows(xml, viewportOf(xml)).get(0);

        Assert.assertEquals(DemergerRows.expectedDrawerTitle(row), "Hitachi Energy");
        Assert.assertTrue(DemergerRows.drawerTitleMatches("Hitachi Energy", row));
        Assert.assertTrue(DemergerRows.drawerTitleMatches("  HITACHI   energy Ltd.", row));
        Assert.assertTrue(DemergerRows.drawerTitleMatches("Hitachi Energy\n(De-merged from ABB India)", row));
        Assert.assertFalse(DemergerRows.drawerTitleMatches("ABB India", row));
        Assert.assertFalse(DemergerRows.drawerTitleMatches("The Hitachi Energy", row), "starts with, not contains");
        Assert.assertFalse(DemergerRows.drawerTitleMatches(null, row));
    }

    // ------------------------------------------------------------------ inline page source builders

    private static String hierarchy(String... rows) {
        return "<hierarchy width=\"" + DEVICE_WIDTH + "\" height=\"" + DEVICE_HEIGHT + "\">"
                + "<android.widget.FrameLayout class=\"android.widget.FrameLayout\" bounds=\"[0,0][1280,2800]\">"
                + String.join("", rows) + "</android.widget.FrameLayout></hierarchy>";
    }

    /** A checkbox cell: a View without content-desc that has a clickable child. */
    private static String checkbox(int top) {
        String bounds = "bounds=\"[0," + top + "][151," + (top + 200) + "]\"";
        return "<android.view.View class=\"" + VIEW + "\" content-desc=\"\" clickable=\"false\" " + bounds + ">"
                + "<android.view.View class=\"" + VIEW + "\" content-desc=\"\" clickable=\"true\" " + bounds + "/>"
                + "</android.view.View>";
    }

    private static String row(String className, String escapedDesc, int top) {
        return "<" + className + " class=\"" + className + "\" content-desc=\"" + escapedDesc
                + "\" clickable=\"true\" bounds=\"[154," + top + "][676," + (top + 200) + "]\"/>";
    }
}
