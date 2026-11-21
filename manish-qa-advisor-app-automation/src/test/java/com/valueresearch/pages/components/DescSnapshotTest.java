package com.valueresearch.pages.components;

import com.valueresearch.utils.TestDataReader;
import com.valueresearch.utils.TextNormalizer;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Device-free checks of DescSnapshot against the saved page sources in src/test/resources/fixtures/vrsa. */
public class DescSnapshotTest {

    private static final String MODULE = "vrsa-landing";

    @Test(groups = {"unit"})
    public void faqFixtureExposesAnswerPartsAndLinkButtons() {
        List<String> q5 = TestDataReader.getList(MODULE, "faq.q5");
        List<String> q6 = TestDataReader.getList(MODULE, "faq.q6");
        String sampleLink = TestDataReader.get(MODULE, "faq.sampleReportLink");
        String emailLink = TestDataReader.get(MODULE, "faq.emailLink");

        List<String> descs = normalized(DescSnapshot.descs(DescSnapshot.scrollView(fixture("faq-q5-q6-expanded.xml"))));

        assertSeen(descs, q5.get(1));
        assertSeen(descs, q6.get(1));
        assertSeen(descs, q6.get(2));
        // The link Buttons are entries of their own, not folded into the question desc.
        Assert.assertTrue(descs.contains(TextNormalizer.normalize(sampleLink)), "Button '" + sampleLink + "' missing");
        Assert.assertTrue(descs.contains(TextNormalizer.normalize(emailLink)), "Button '" + emailLink + "' missing");
    }

    @Test(groups = {"unit"})
    public void faqItemSubtreeHoldsQuestionAnswerAndButton() {
        String xml = fixture("faq-q5-q6-expanded.xml");
        List<String> q5 = TestDataReader.getList(MODULE, "faq.q5");
        List<String> q6 = TestDataReader.getList(MODULE, "faq.q6");

        List<String> q5Texts = DescSnapshot.subtreeDescs(xml, q5.get(0)).orElseThrow();
        assertSeen(normalized(q5Texts), q5.get(0));
        assertSeen(normalized(q5Texts), q5.get(1));
        assertSeen(normalized(q5Texts), TestDataReader.get(MODULE, "faq.sampleReportLink"));

        List<String> q6Texts = DescSnapshot.subtreeDescs(xml, q6.get(0)).orElseThrow();
        assertSeen(normalized(q6Texts), q6.get(1));
        assertSeen(normalized(q6Texts), TestDataReader.get(MODULE, "faq.emailLink"));
        assertSeen(normalized(q6Texts), q6.get(2));

        Assert.assertTrue(DescSnapshot.subtreeDescs(xml, "A question that is not on screen").isEmpty());
    }

    @Test(groups = {"unit"})
    public void faqItemBoundsAreFoundByQuestion() {
        String xml = fixture("faq-q5-q6-expanded.xml");
        String q5 = TestDataReader.getList(MODULE, "faq.q5").get(0);
        String q6 = TestDataReader.getList(MODULE, "faq.q6").get(0);

        Assert.assertEquals(DescSnapshot.itemBounds(xml, q5).orElseThrow(), new DescSnapshot.Bounds(74, 1040, 1207, 1360));
        Assert.assertEquals(DescSnapshot.itemBounds(xml, q6).orElseThrow(), new DescSnapshot.Bounds(74, 1400, 1207, 1640));
        Assert.assertTrue(DescSnapshot.itemBounds(xml, "A question that is not on screen").isEmpty());
    }

    @Test(groups = {"unit"})
    public void wrappedLinkTapPointsLandOnTheLinkWords() {
        String xml = fixture("faq-q5-q6-expanded.xml");
        String link = TextNormalizer.normalize(TestDataReader.get(MODULE, "faq.sampleReportLink"));
        DescSnapshot.Bounds button = DescSnapshot.screen(xml).stream()
                .filter(entry -> TextNormalizer.normalize(entry.desc()).equals(link))
                .findFirst().orElseThrow().bounds();
        Assert.assertEquals(button, new DescSnapshot.Bounds(116, 1175, 1089, 1319));

        // Last word ("report."): 6% from the left, 25% of the height above the bottom.
        int[] last = VrsaFaqSection.endOfLinkPoint(button);
        Assert.assertEquals(last, new int[] {174, 1283});
        // First word ("sample"): 6% from the right, 25% of the height below the top.
        int[] first = VrsaFaqSection.startOfLinkPoint(button);
        Assert.assertEquals(first, new int[] {1031, 1211});

        for (int[] point : List.of(last, first)) {
            Assert.assertTrue(point[0] > button.left() && point[0] < button.right()
                    && point[1] > button.top() && point[1] < button.bottom(), "point outside the Button");
        }
        Assert.assertTrue(last[1] > first[1], "the last word is on the lower line");
        Assert.assertTrue(last[0] < first[0], "the last word starts at the left edge, the first ends at the right");
    }

    @Test(groups = {"unit"})
    public void testimonialsFixtureExposesBothVisibleCards() {
        assertCarousel("testimonials-carousel.xml", "testimonials", 4,
                new DescSnapshot.Bounds(70, 1268, 1210, 1863), "WHAT SUBSCRIBERS SAY");
    }

    @Test(groups = {"unit"})
    public void includesFixtureExposesBothVisibleCards() {
        assertCarousel("includes-carousel.xml", "includes", 6,
                new DescSnapshot.Bounds(70, 1185, 1210, 2095), "WHAT YOUR SUBSCRIPTION INCLUDES");
    }

    private static void assertCarousel(String fixtureName, String section, int cardCount,
                                       DescSnapshot.Bounds expectedBounds, String headingOutsideCarousel) {
        String xml = fixture(fixtureName);
        List<List<String>> cards = new ArrayList<>();
        for (int i = 1; i <= cardCount; i++) {
            cards.add(TestDataReader.getList(MODULE, section + ".card" + i));
        }
        List<String> anchors = cards.stream().map(card -> card.get(0)).toList();

        Optional<DescSnapshot.Carousel> carousel = DescSnapshot.carousel(xml, anchors);
        Assert.assertTrue(carousel.isPresent(), "carousel container not found in " + fixtureName);
        Assert.assertEquals(carousel.get().bounds(), expectedBounds, "container bounds in " + fixtureName);
        Assert.assertEquals(carousel.get().scrollArea(), new DescSnapshot.Bounds(0, 0, 1280, 2700),
                "page scroller bounds in " + fixtureName);

        // Cards 1 and 2 are in the tree (the second one just outside the screen); the rest are not.
        List<String> descs = normalized(carousel.get().descs());
        List<Integer> matched = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) {
            List<String> strings = cards.get(i).stream().map(TextNormalizer::normalize).toList();
            if (descs.stream().anyMatch(desc -> strings.stream().allMatch(desc::contains))) {
                matched.add(i);
            }
        }
        Assert.assertEquals(matched, List.of(0, 1), "cards found in " + fixtureName);

        // Carousel content is flagged so drag detection ignores it; the section heading is not.
        List<DescSnapshot.Entry> entries = DescSnapshot.scrollView(xml);
        String firstCard = TextNormalizer.normalize(anchors.get(0));
        String heading = TextNormalizer.normalize(headingOutsideCarousel);
        for (DescSnapshot.Entry entry : entries) {
            String desc = TextNormalizer.normalize(entry.desc());
            if (desc.contains(firstCard)) {
                Assert.assertTrue(entry.inHorizontalScroller(), "card entry should be flagged: " + desc);
            } else if (desc.equals(heading)) {
                Assert.assertFalse(entry.inHorizontalScroller(), "heading should not be flagged: " + desc);
            }
        }
    }

    private static void assertSeen(List<String> normalizedDescs, String expected) {
        String normalized = TextNormalizer.normalize(expected);
        Assert.assertTrue(normalizedDescs.stream().anyMatch(desc -> desc.contains(normalized)),
                "'" + expected + "' not found among " + normalizedDescs.size() + " descs");
    }

    private static List<String> normalized(List<String> descs) {
        return descs.stream().map(TextNormalizer::normalize).toList();
    }

    private static String fixture(String name) {
        String path = "/fixtures/vrsa/" + name;
        try (InputStream in = DescSnapshotTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Fixture not found on the test classpath: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read fixture " + path, e);
        }
    }
}
