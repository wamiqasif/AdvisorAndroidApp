package com.valueresearch.pages.components;

import com.valueresearch.utils.ExecutionProfile;
import com.valueresearch.utils.TextNormalizer;
import io.appium.java_client.android.AndroidDriver;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads content-desc values from one page-source document instead of one Appium call per element. Every method
 * has a driver variant (reads getPageSource()) and a String variant (for saved page sources in unit tests).
 */
public final class DescSnapshot {

    /** Screen rectangle in pixels, parsed from the page-source bounds attribute. */
    public record Bounds(int left, int top, int right, int bottom) {
        public int width() {
            return right - left;
        }

        public int height() {
            return bottom - top;
        }

        public boolean containsCenterOf(Bounds other) {
            int x = (other.left + other.right) / 2;
            int y = (other.top + other.bottom) / 2;
            return x >= left && x <= right && y >= top && y <= bottom;
        }
    }

    /** One element that exposes a non-blank content-desc; the flag marks entries inside a carousel. */
    public record Entry(String desc, Bounds bounds, boolean inHorizontalScroller) {
    }

    /** One page-source read: the page scroller's bounds plus every on-screen content-desc. */
    public record Page(Bounds scrollArea, List<Entry> entries) {
    }

    /** A carousel found through its cards: its container, the page scroller's bounds, and every card desc inside. */
    public record Carousel(Bounds bounds, Bounds scrollArea, List<String> descs) {
    }

    private static final String SCROLL_VIEW_CLASS = "android.widget.ScrollView";
    private static final int OVERFLOW_TOLERANCE_PX = 20;
    private static final Pattern BOUNDS = Pattern.compile("\\[(-?\\d+),(-?\\d+)]\\[(-?\\d+),(-?\\d+)]");

    private DescSnapshot() {
    }

    /** Entries inside the first android.widget.ScrollView, including children of nodes that have their own desc. */
    public static List<Entry> scrollView(AndroidDriver driver) {
        return scrollView(driver.getPageSource());
    }

    /** Same as {@link #scrollView(AndroidDriver)} for a saved page source. */
    public static List<Entry> scrollView(String pageSource) {
        Element scroll = firstScrollView(root(pageSource));
        if (scroll == null) {
            throw new IllegalStateException("No " + SCROLL_VIEW_CLASS + " found in the page source");
        }
        List<Entry> entries = new ArrayList<>();
        for (Element child : children(scroll)) {
            collect(child, entries, false);
        }
        return entries;
    }

    /** The first ScrollView's bounds and all on-screen entries from a single page-source read. */
    public static Page page(AndroidDriver driver) {
        return page(driver.getPageSource());
    }

    /** Same as {@link #page(AndroidDriver)} for a saved page source. */
    public static Page page(String pageSource) {
        Element root = root(pageSource);
        Element scroll = firstScrollView(root);
        if (scroll == null) {
            throw new IllegalStateException("No " + SCROLL_VIEW_CLASS + " found in the page source");
        }
        List<Entry> entries = new ArrayList<>();
        collect(root, entries, false);
        return new Page(boundsOf(scroll), entries);
    }

    /** Entries across the whole screen, in document order. */
    public static List<Entry> screen(AndroidDriver driver) {
        return screen(driver.getPageSource());
    }

    /** Same as {@link #screen(AndroidDriver)} for a saved page source. */
    public static List<Entry> screen(String pageSource) {
        List<Entry> entries = new ArrayList<>();
        collect(root(pageSource), entries, false);
        return entries;
    }

    /**
     * Finds the carousel that holds any of the anchor texts (normalized comparison) and returns every description
     * under its container, including cards placed outside the screen. The container is the nearest ancestor that is
     * horizontally scrollable or whose children overflow it sideways; failing that, the parent of the first match.
     */
    public static Optional<Carousel> carousel(AndroidDriver driver, List<String> anchors) {
        return carousel(driver.getPageSource(), anchors);
    }

    /** Same as {@link #carousel(AndroidDriver, List)} for a saved page source. */
    public static Optional<Carousel> carousel(String pageSource, List<String> anchors) {
        Element root = root(pageSource);
        List<String> normalizedAnchors = anchors.stream().map(TextNormalizer::normalize).toList();
        Element container = findCarouselContainer(root, null, null, normalizedAnchors, true);
        if (container == null) {
            container = findCarouselContainer(root, null, null, normalizedAnchors, false);
        }
        if (container == null) {
            return Optional.empty();
        }
        Element scroll = firstScrollView(root);
        Bounds bounds = boundsOf(container);
        List<Entry> entries = new ArrayList<>();
        for (Element child : children(container)) {
            collect(child, entries, true);
        }
        return Optional.of(new Carousel(bounds, scroll == null ? bounds : boundsOf(scroll), descs(entries)));
    }

    /**
     * The first element whose normalized desc starts with the given text, as its own desc followed by the descs of
     * all its descendants. Expanded FAQ items keep their answer either in the same desc ("question\nanswer") or in
     * child nodes (text parts and link Buttons), so both shapes are covered.
     */
    public static Optional<List<String>> subtreeDescs(AndroidDriver driver, String leadingText) {
        return subtreeDescs(driver.getPageSource(), leadingText);
    }

    /** Same as {@link #subtreeDescs(AndroidDriver, String)} for a saved page source. */
    public static Optional<List<String>> subtreeDescs(String pageSource, String leadingText) {
        Element match = firstStartingWith(root(pageSource), TextNormalizer.normalize(leadingText));
        if (match == null) {
            return Optional.empty();
        }
        List<Entry> entries = new ArrayList<>();
        collect(match, entries, false);
        return Optional.of(descs(entries));
    }

    /** Bounds of the first element whose normalized desc starts with the given text. */
    public static Optional<Bounds> itemBounds(AndroidDriver driver, String leadingText) {
        return itemBounds(driver.getPageSource(), leadingText);
    }

    /** Same as {@link #itemBounds(AndroidDriver, String)} for a saved page source. */
    public static Optional<Bounds> itemBounds(String pageSource, String leadingText) {
        Element match = firstStartingWith(root(pageSource), TextNormalizer.normalize(leadingText));
        return match == null ? Optional.empty() : Optional.of(boundsOf(match));
    }

    /** The descriptions of the given entries, in order. */
    public static List<String> descs(List<Entry> entries) {
        return entries.stream().map(Entry::desc).toList();
    }

    /**
     * Re-reads until two consecutive reads match (the UI stopped moving) or the short wait elapses, and returns
     * the union of every description seen along the way, so an animating carousel still contributes what it showed.
     */
    public static Set<String> settled(AndroidDriver driver, Supplier<List<String>> reader) {
        Set<String> union = new LinkedHashSet<>();
        AtomicReference<List<String>> previous = new AtomicReference<>();
        try {
            new WebDriverWait(driver, ExecutionProfile.shortWait(), ExecutionProfile.pollingInterval())
                    .until(d -> {
                        List<String> current = reader.get();
                        union.addAll(current);
                        boolean stable = current.equals(previous.get());
                        previous.set(current);
                        return stable;
                    });
        } catch (TimeoutException neverSettled) {
            // The UI kept changing (for example an auto-advancing carousel); the union already holds every state seen.
        }
        return union;
    }

    private static Element findCarouselContainer(Element node, Element parent, Element nearestContainer,
                                                 List<String> anchors, boolean requireContainer) {
        Element container = isHorizontalContainer(node) ? node : nearestContainer;
        String desc = node.getAttribute("content-desc");
        if (!desc.isBlank()) {
            String normalized = TextNormalizer.normalize(desc);
            if (anchors.stream().anyMatch(normalized::contains)) {
                if (container != null) {
                    return container;
                }
                if (!requireContainer) {
                    return parent;
                }
            }
        }
        for (Element child : children(node)) {
            Element found = findCarouselContainer(child, node, container, anchors, requireContainer);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** Horizontally scrollable, or an element whose children overflow it to the left or right (a card row). */
    private static boolean isHorizontalContainer(Element node) {
        if (SCROLL_VIEW_CLASS.equals(node.getAttribute("class"))) {
            return false;
        }
        if ("true".equals(node.getAttribute("scrollable"))) {
            return true;
        }
        Bounds own = tryBounds(node);
        if (own == null) {
            return false;
        }
        List<Bounds> childBounds = new ArrayList<>();
        for (Element child : children(node)) {
            Bounds bounds = tryBounds(child);
            if (bounds != null) {
                childBounds.add(bounds);
            }
        }
        if (childBounds.size() < 2) {
            return false;
        }
        return childBounds.stream().anyMatch(child -> child.left() < own.left() - OVERFLOW_TOLERANCE_PX
                || child.right() > own.right() + OVERFLOW_TOLERANCE_PX);
    }

    private static Element firstScrollView(Element node) {
        if (SCROLL_VIEW_CLASS.equals(node.getAttribute("class"))) {
            return node;
        }
        for (Element child : children(node)) {
            Element found = firstScrollView(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Element firstStartingWith(Element node, String normalizedPrefix) {
        String desc = node.getAttribute("content-desc");
        if (!desc.isBlank() && TextNormalizer.normalize(desc).startsWith(normalizedPrefix)) {
            return node;
        }
        for (Element child : children(node)) {
            Element found = firstStartingWith(child, normalizedPrefix);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** Adds the node's own desc (when non-blank) and then every descendant's, so nested descs are never skipped. */
    private static void collect(Element node, List<Entry> out, boolean insideHorizontal) {
        boolean horizontal = insideHorizontal || isHorizontalContainer(node);
        String desc = node.getAttribute("content-desc");
        if (!desc.isBlank()) {
            out.add(new Entry(desc, boundsOf(node), horizontal));
        }
        for (Element child : children(node)) {
            collect(child, out, horizontal);
        }
    }

    private static List<Element> children(Element node) {
        NodeList nodes = node.getChildNodes();
        List<Element> elements = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node child = nodes.item(i);
            if (child instanceof Element element) {
                elements.add(element);
            }
        }
        return elements;
    }

    private static Bounds tryBounds(Element node) {
        Matcher matcher = BOUNDS.matcher(node.getAttribute("bounds"));
        if (!matcher.find()) {
            return null;
        }
        return new Bounds(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
    }

    private static Bounds boundsOf(Element node) {
        Bounds bounds = tryBounds(node);
        if (bounds == null) {
            throw new IllegalStateException(
                    "Page-source element has no parsable bounds: '" + node.getAttribute("bounds") + "'");
        }
        return bounds;
    }

    private static Element root(String pageSource) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new StringReader(pageSource))).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalStateException(
                    "Cannot parse the Appium page source while collecting content-desc values: " + e.getMessage(), e);
        }
    }
}
