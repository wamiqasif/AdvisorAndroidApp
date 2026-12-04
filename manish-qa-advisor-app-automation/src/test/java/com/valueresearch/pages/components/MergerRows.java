package com.valueresearch.pages.components;

import com.valueresearch.pages.components.DescSnapshot.Bounds;
import com.valueresearch.utils.TextNormalizer;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Stock Analyst's Choice list out of a raw Appium page source with the JDK DOM (never DescSnapshot, which
 * drops the description-less wrapper Views this logic depends on). Pure functions, unit-tested without a device.
 *
 * <p>Row structure (device page source): the stock-name column is one flat container. Every normal row is two
 * siblings: a checkbox cell (a View without content-desc that has a clickable child) followed by the name View, or
 * by the chevron ImageView of a merged row ("[Merged]"). The sub-rows of an expanded merged row are the Views with a
 * content-desc that follow the ImageView up to the next checkbox cell; they have no checkbox cell of their own.
 * A View carrying "[Merged]" is a sub-row, never a merged row.
 */
public final class MergerRows {

    /** A stock row shown under an expanded merged row. */
    public record SubRow(String name, Bounds bounds) {
    }

    /** A merged row with the sub-rows currently under it (empty while collapsed). */
    public record MergedRow(String name, Bounds bounds, List<SubRow> subRows) {
        public boolean isCollapsed() {
            return subRows.isEmpty();
        }

        public List<String> subRowNames() {
            return subRows.stream().map(SubRow::name).toList();
        }
    }

    public static final int STABLE_ROW_TOLERANCE_PX = 2;
    public static final double CHEVRON_WIDTH_RATIO = 0.15;
    private static final int MOVE_THRESHOLD_PX = 20;
    /** Last-resort top of the row region when neither the "Stocks" header nor the tab bar is on screen. */
    private static final double FALLBACK_TOP_RATIO = 0.25;

    private static final String IMAGE_VIEW = "android.widget.ImageView";
    private static final String VIEW = "android.view.View";
    private static final String MERGED_MARK = "[Merged]";
    private static final Pattern BOUNDS = Pattern.compile("\\[(-?\\d+),(-?\\d+)]\\[(-?\\d+),(-?\\d+)]");
    private static final Pattern DATE_CELL = Pattern.compile("\\d{2}-[A-Za-z]{3}-\\d{2}");
    private static final Pattern HAS_LETTER = Pattern.compile(".*\\p{L}.*", Pattern.DOTALL);
    /** Column header cells (ImageViews that are clickable and re-sort the list): never stock rows. */
    private static final Pattern HEADER_DESC = Pattern.compile(
            "Stocks|Reco.{0,2}Date|Exit.{0,2}Date|Cur.{0,2}Price", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAB_BAR_DESC = Pattern.compile("(Buy|Hold|Sell), tab \\d of 3");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH);

    private MergerRows() {
    }

    // ---------------------------------------------------------------- merged rows

    /** Merged rows fully inside the row region (vertically), each with the sub-rows under it. */
    public static List<MergedRow> mergedRows(String pageSource, Bounds viewport) {
        List<MergedRow> rows = new ArrayList<>();
        for (Element node : allElements(parse(pageSource))) {
            if (!isMergedRowNode(node)) {
                continue;
            }
            Bounds bounds = boundsOf(node);
            if (bounds != null && bounds.top() >= viewport.top() && bounds.bottom() <= viewport.bottom()) {
                List<SubRow> subRows = new ArrayList<>();
                for (Element sub : groupOf(node).subRows()) {
                    Bounds subBounds = boundsOf(sub);
                    if (subBounds != null) {
                        subRows.add(new SubRow(clean(sub.getAttribute("content-desc")), subBounds));
                    }
                }
                rows.add(new MergedRow(clean(node.getAttribute("content-desc")), bounds, subRows));
            }
        }
        return rows;
    }

    /** Chevron + "[Merged]": an ImageView carrying the mark. A View with the mark is a sub-row, never a merged row. */
    private static boolean isMergedRowNode(Element node) {
        return IMAGE_VIEW.equals(node.getAttribute("class")) && node.getAttribute("content-desc").contains(MERGED_MARK);
    }

    /** The siblings after a merged ImageView: its sub-rows, and the checkbox cell that starts the next row (or null). */
    private record Group(List<Element> subRows, Element nextCheckbox) {
    }

    private static Group groupOf(Element merged) {
        List<Element> subRows = new ArrayList<>();
        for (Element sibling = nextElement(merged); sibling != null; sibling = nextElement(sibling)) {
            if (isCheckboxCell(sibling)) {
                return new Group(subRows, sibling);
            }
            if (!VIEW.equals(sibling.getAttribute("class")) || sibling.getAttribute("content-desc").isBlank()) {
                break; // not a sub-row and not the next row's checkbox: the group ends here
            }
            subRows.add(sibling);
        }
        return new Group(subRows, null);
    }

    /** A checkbox cell: a View without content-desc that has a clickable child. */
    static boolean isCheckboxCell(Element node) {
        if (!VIEW.equals(node.getAttribute("class")) || !node.getAttribute("content-desc").isBlank()) {
            return false;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child && "true".equals(child.getAttribute("clickable"))) {
                return true;
            }
        }
        return false;
    }

    static Element nextElement(Element node) {
        Node sibling = node.getNextSibling();
        while (sibling != null && !(sibling instanceof Element)) {
            sibling = sibling.getNextSibling();
        }
        return (Element) sibling;
    }

    // ---------------------------------------------------------------- list geometry

    /**
     * Where the stock rows are: below the bottom edge of the "Stocks" header cell when it is on screen, otherwise
     * below the tab bar, otherwise below a fixed share of the screen. Down to the bottom of the screen. Never fails.
     */
    public static Bounds viewportOf(String pageSource, int screenWidth, int screenHeight) {
        Element root = parse(pageSource);
        int top = stocksHeader(root).map(Bounds::bottom).or(() -> tabBarBottom(root))
                .orElse((int) (screenHeight * FALLBACK_TOP_RATIO));
        return new Bounds(0, top, screenWidth, screenHeight);
    }

    private static Optional<Bounds> stocksHeader(Element root) {
        return allElements(root).stream()
                .filter(node -> IMAGE_VIEW.equals(node.getAttribute("class"))
                        && "Stocks".equals(clean(node.getAttribute("content-desc"))))
                .map(MergerRows::boundsOf).filter(b -> b != null).findFirst();
    }

    private static Optional<Integer> tabBarBottom(Element root) {
        return allElements(root).stream()
                .filter(node -> TAB_BAR_DESC.matcher(clean(node.getAttribute("content-desc"))).matches())
                .map(MergerRows::boundsOf).filter(b -> b != null)
                .map(Bounds::bottom).max(Integer::compare);
    }

    /** x-range of the stock-name column: the "Stocks" header's when shown, otherwise the left 55% of the screen. */
    private static Bounds stockColumn(Element root, Bounds viewport) {
        return stocksHeader(root).orElseGet(() -> new Bounds(0, viewport.top(), (int) (viewport.right() * 0.55),
                viewport.bottom()));
    }

    /** True for a column header cell ("Stocks", "Reco Date", "Exit Date", "Cur Price"), which is never a row. */
    public static boolean isHeaderDesc(String desc) {
        return HEADER_DESC.matcher(clean(desc)).matches();
    }

    /** A stock-name cell: a row element with letters, not a date, not a column header, below the row region's top. */
    private static boolean isStockNameCell(Element node, Bounds viewport) {
        String cls = node.getAttribute("class");
        String desc = clean(node.getAttribute("content-desc"));
        Bounds b = boundsOf(node);
        return b != null && !desc.isEmpty() && (IMAGE_VIEW.equals(cls) || VIEW.equals(cls))
                && HAS_LETTER.matcher(desc).matches() && !DATE_CELL.matcher(desc).matches() && !isHeaderDesc(desc)
                && b.top() >= viewport.top();
    }

    /**
     * The first stock after the merged group: the first sibling with a content-desc after the checkbox cell that
     * ends the group. Empty when the merged row is the last row on screen.
     */
    public static Optional<String> followingStock(String pageSource, MergedRow row) {
        for (Element node : allElements(parse(pageSource))) {
            if (isMergedRowNode(node) && clean(node.getAttribute("content-desc")).equals(row.name())) {
                Element checkbox = groupOf(node).nextCheckbox();
                for (Element sibling = checkbox == null ? null : nextElement(checkbox); sibling != null;
                     sibling = nextElement(sibling)) {
                    if (!sibling.getAttribute("content-desc").isBlank()) {
                        return Optional.of(clean(sibling.getAttribute("content-desc")));
                    }
                    if (isCheckboxCell(sibling)) {
                        break;
                    }
                }
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /**
     * Top Y of every stock-name desc in the stock column below the row region's top, keyed by desc (first
     * occurrence). Comparing two of these before and after a drag tells whether the list moved.
     */
    public static Map<String, Integer> stockPositions(String pageSource, Bounds viewport) {
        Element root = parse(pageSource);
        Bounds column = stockColumn(root, viewport);
        Map<String, Integer> positions = new LinkedHashMap<>();
        for (Element node : allElements(root)) {
            if (!isStockNameCell(node, viewport)) {
                continue;
            }
            Bounds b = boundsOf(node);
            int centerX = (b.left() + b.right()) / 2;
            if (centerX >= column.left() && centerX <= column.right()) {
                positions.putIfAbsent(clean(node.getAttribute("content-desc")), b.top());
            }
        }
        return positions;
    }

    /** True when a stock name present in both reads shifted by more than 20 px, or the two reads share no name. */
    public static boolean moved(Map<String, Integer> before, Map<String, Integer> after) {
        boolean anyCommon = false;
        for (Map.Entry<String, Integer> entry : before.entrySet()) {
            Integer afterTop = after.get(entry.getKey());
            if (afterTop == null) {
                continue;
            }
            anyCommon = true;
            if (Math.abs(afterTop - entry.getValue()) > MOVE_THRESHOLD_PX) {
                return true;
            }
        }
        return !anyCommon && !(before.isEmpty() && after.isEmpty());
    }

    // ---------------------------------------------------------------- default sort

    /**
     * The date of each of the first {@code count} rows (top to bottom) taken from the column under the date header
     * matching {@code dateHeader}; rows without a readable date are left out.
     */
    public static List<LocalDate> firstRowDates(String pageSource, Bounds viewport, Pattern dateHeader, int count) {
        Element root = parse(pageSource);
        Bounds column = stockColumn(root, viewport);
        List<Bounds> rows = new ArrayList<>();
        List<Element> dateCells = new ArrayList<>();
        Bounds header = null;
        for (Element node : allElements(root)) {
            String desc = clean(node.getAttribute("content-desc"));
            Bounds b = boundsOf(node);
            if (b == null || desc.isEmpty()) {
                continue;
            }
            int centerX = (b.left() + b.right()) / 2;
            if (dateHeader.matcher(desc).matches()) {
                header = b;
            } else if (DATE_CELL.matcher(desc).matches() && b.top() >= viewport.top()) {
                dateCells.add(node);
            } else if (isStockNameCell(node, viewport) && centerX >= column.left() && centerX <= column.right()) {
                rows.add(b);
            }
        }
        rows.sort(Comparator.comparingInt(Bounds::top));
        List<LocalDate> dates = new ArrayList<>();
        for (Bounds row : rows.subList(0, Math.min(count, rows.size()))) {
            int rowCenter = (row.top() + row.bottom()) / 2;
            final Bounds dateColumn = header;
            // Only a cell under the date header counts; without a header the leftmost date of the row is taken.
            dateCells.stream()
                    .filter(cell -> {
                        Bounds b = boundsOf(cell);
                        int centerX = (b.left() + b.right()) / 2;
                        return b.top() <= rowCenter && b.bottom() >= rowCenter
                                && (dateColumn == null
                                || (centerX >= dateColumn.left() && centerX <= dateColumn.right()));
                    })
                    .min(Comparator.comparingInt(cell -> boundsOf(cell).left()))
                    .ifPresent(cell -> parseDate(clean(cell.getAttribute("content-desc"))).ifPresent(dates::add));
        }
        return dates;
    }

    private static Optional<LocalDate> parseDate(String text) {
        try {
            return Optional.of(LocalDate.parse(text, DATE_FORMAT));
        } catch (DateTimeParseException unreadable) {
            return Optional.empty();
        }
    }

    /** Newest first: every date is on or before the one above it. */
    public static boolean isDescending(List<LocalDate> dates) {
        for (int i = 1; i < dates.size(); i++) {
            if (dates.get(i).isAfter(dates.get(i - 1))) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- chevron

    /** The right 15% of the row's bounds, full row height. */
    public static Bounds chevronArea(Bounds row) {
        int width = Math.max(1, (int) Math.round(row.width() * CHEVRON_WIDTH_RATIO));
        return new Bounds(row.right() - width, row.top(), row.right(), row.bottom());
    }

    /** Mean per-channel pixel difference from 0 (identical) to 1; compares the overlapping area of both crops. */
    public static double chevronDifference(BufferedImage first, BufferedImage second) {
        int width = Math.min(first.getWidth(), second.getWidth());
        int height = Math.min(first.getHeight(), second.getHeight());
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Cannot compare empty chevron crops");
        }
        long total = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int a = first.getRGB(x, y);
                int b = second.getRGB(x, y);
                total += Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF))
                        + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF))
                        + Math.abs((a & 0xFF) - (b & 0xFF));
            }
        }
        return total / (3.0 * 255 * width * height);
    }

    /** A copy of the screenshot area given in screen coordinates (scaled to the screenshot's pixel size). */
    public static BufferedImage crop(BufferedImage shot, Bounds area, double scaleX, double scaleY) {
        int x = Math.max(0, Math.min(shot.getWidth() - 1, (int) Math.round(area.left() * scaleX)));
        int y = Math.max(0, Math.min(shot.getHeight() - 1, (int) Math.round(area.top() * scaleY)));
        int width = Math.max(1, Math.min(shot.getWidth() - x, (int) Math.round(area.width() * scaleX)));
        int height = Math.max(1, Math.min(shot.getHeight() - y, (int) Math.round(area.height() * scaleY)));
        BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = copy.createGraphics();
        try {
            graphics.drawImage(shot.getSubimage(x, y, width, height), 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return copy;
    }

    // ---------------------------------------------------------------- DOM helpers

    static Element parse(String pageSource) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(pageSource))).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalStateException("Cannot parse the Appium page source: " + e.getMessage(), e);
        }
    }

    /** The element and all its descendants in document order. */
    private static List<Element> allElements(Element root) {
        List<Element> all = new ArrayList<>();
        collect(root, all);
        return all;
    }

    private static void collect(Element node, List<Element> out) {
        out.add(node);
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element element) {
                collect(element, out);
            }
        }
    }

    static Bounds boundsOf(Element node) {
        Matcher matcher = BOUNDS.matcher(node.getAttribute("bounds"));
        if (!matcher.find()) {
            return null;
        }
        return new Bounds(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
    }

    private static String clean(String desc) {
        return desc.replaceAll("\\s+", " ").trim();
    }
}
