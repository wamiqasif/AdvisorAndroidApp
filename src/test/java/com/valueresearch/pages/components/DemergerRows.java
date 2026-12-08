package com.valueresearch.pages.components;

import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.utils.TextNormalizer;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the demerged rows of the Stock Analyst's Choice list out of a raw Appium page source. Pure functions,
 * unit-tested without a device; the DOM helpers are shared with {@link MergerRows}.
 *
 * <p>A demerged row is an {@code android.view.View} whose content-desc has two lines,
 * {@code "<Stock>\n(De-merged from <Parent>)"}. It is a normal row: its own checkbox cell comes first, there is no
 * chevron and no sub-row. Rows are found by the "(De-merged from" mark only (never by stock name) and are returned
 * even when malformed, with their class and lines, so the caller can assert on exactly what the device shows.
 */
public final class DemergerRows {

    /** The text every demerged row carries on its second line. */
    public static final String MARK = "(De-merged from";
    /** Line 2 of a well-formed demerged row. */
    public static final Pattern PARENT_LINE = Pattern.compile("^\\(De-merged from (.+)\\)$");

    private static final String VIEW = "android.view.View";

    /**
     * A demerged row as read from one page source.
     *
     * @param rawDesc            the content-desc exactly as the device reports it (newlines kept)
     * @param lines              rawDesc split on newlines, each line stripped, empty lines kept
     * @param name               line 1 (empty when there is none)
     * @param parent             the parent named on line 2, or null when line 2 does not match {@link #PARENT_LINE}
     * @param className          the Android class of the row element
     * @param precededByCheckbox true when the element before the row is a checkbox cell (the normal-row structure)
     * @param subRowCount        Views with a content-desc between the row and the next checkbox cell (0 for a normal row)
     * @param previousStock      the stock before this row (null at the top), normalized for comparison
     * @param nextStock          the stock after this row (null at the end), normalized for comparison
     */
    public record DemergedRow(String rawDesc, List<String> lines, String name, String parent, String className,
                              Bounds bounds, boolean precededByCheckbox, int subRowCount,
                              String previousStock, String nextStock) {
        /** Stable identity of the row across scrolls: name and parent, normalized. */
        public String key() {
            return TextNormalizer.normalize(rawDesc);
        }

        public boolean isViewNotImageView() {
            return VIEW.equals(className);
        }
    }

    private DemergerRows() {
    }

    /** True when the content-desc carries the demerger mark. */
    public static boolean isDemergedDesc(String contentDesc) {
        return contentDesc != null && contentDesc.contains(MARK);
    }

    /** Demerged rows fully inside the row region (vertically), in list order. */
    public static List<DemergedRow> demergedRows(String pageSource, Bounds viewport) {
        Element root = MergerRows.parse(pageSource);
        List<DemergedRow> rows = new ArrayList<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element node = (Element) all.item(i);
            String desc = node.getAttribute("content-desc");
            Bounds bounds = MergerRows.boundsOf(node);
            if (!isDemergedDesc(desc) || bounds == null
                    || bounds.top() < viewport.top() || bounds.bottom() > viewport.bottom()) {
                continue;
            }
            rows.add(rowOf(node, desc, bounds));
        }
        return rows;
    }

    /** What the stock drawer's title must start with: the stock name (line 1 of the row). Tighten here and below. */
    public static String expectedDrawerTitle(DemergedRow row) {
        return row.name();
    }

    /**
     * The single drawer-title matcher: after normalization the title desc starts with the expected title. To require
     * an exact title later, change this to {@code equals} (and, if needed, {@link #expectedDrawerTitle}).
     */
    public static boolean drawerTitleMatches(String titleDesc, DemergedRow row) {
        String expected = TextNormalizer.normalize(expectedDrawerTitle(row));
        return !expected.isEmpty() && titleDesc != null && TextNormalizer.normalize(titleDesc).startsWith(expected);
    }

    /** The row's desc split into stripped lines; empty lines are kept so "exactly 2 lines" can be checked. */
    static List<String> lines(String rawDesc) {
        return Arrays.stream(rawDesc.split("\n", -1)).map(line -> line.replace(' ', ' ').strip()).toList();
    }

    private static DemergedRow rowOf(Element node, String desc, Bounds bounds) {
        List<String> lines = lines(desc);
        String name = lines.get(0);
        String parent = null;
        if (lines.size() > 1) {
            Matcher matcher = PARENT_LINE.matcher(lines.get(1));
            parent = matcher.matches() ? matcher.group(1).strip() : null;
        }
        Element checkbox = previousElement(node);
        boolean precededByCheckbox = checkbox != null && MergerRows.isCheckboxCell(checkbox);
        return new DemergedRow(desc, lines, name, parent, node.getAttribute("class"), bounds, precededByCheckbox,
                subRowCount(node), precededByCheckbox ? stockBefore(checkbox) : null, stockAfter(node));
    }

    /** Views with a content-desc that follow the row up to the next checkbox cell. */
    private static int subRowCount(Element row) {
        int count = 0;
        for (Element sibling = MergerRows.nextElement(row); sibling != null; sibling = MergerRows.nextElement(sibling)) {
            if (MergerRows.isCheckboxCell(sibling)) {
                break;
            }
            if (!VIEW.equals(sibling.getAttribute("class")) || sibling.getAttribute("content-desc").isBlank()) {
                break;
            }
            count++;
        }
        return count;
    }

    /** The stock before the row: the described sibling right before the row's own checkbox cell. */
    private static String stockBefore(Element checkbox) {
        Element before = previousElement(checkbox);
        return before == null || before.getAttribute("content-desc").isBlank() ? null
                : TextNormalizer.normalize(before.getAttribute("content-desc"));
    }

    /** The first described sibling after the checkbox cell that starts the next row. */
    private static String stockAfter(Element row) {
        for (Element sibling = MergerRows.nextElement(row); sibling != null; sibling = MergerRows.nextElement(sibling)) {
            if (MergerRows.isCheckboxCell(sibling)) {
                Element next = MergerRows.nextElement(sibling);
                return next == null || next.getAttribute("content-desc").isBlank() ? null
                        : TextNormalizer.normalize(next.getAttribute("content-desc"));
            }
        }
        return null;
    }

    private static Element previousElement(Element node) {
        Node sibling = node.getPreviousSibling();
        while (sibling != null && !(sibling instanceof Element)) {
            sibling = sibling.getPreviousSibling();
        }
        return (Element) sibling;
    }
}
