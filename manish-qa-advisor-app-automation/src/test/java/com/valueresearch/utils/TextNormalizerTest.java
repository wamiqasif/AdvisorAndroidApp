package com.valueresearch.utils;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.regex.Pattern;

/** Device-free checks of the exact UiSelector strings the regex builders generate. */
public class TextNormalizerTest {

    private static final String MARKER = "SEBI-REGISTERED INVESTMENT ADVISOR";
    private static final String HEADING = "What subscribers say";
    private static final String CURLY = "We don’t predict markets.";
    private static final String COMMA = "Every month, live";
    private static final String LONG = "We don’t predict markets. We study businesses.";

    private static final String OPEN = "new UiSelector().descriptionMatches(\"";
    private static final String CLOSE = "\")";

    @Test(groups = {"unit"})
    public void printsAndChecksGeneratedSelectorStrings() {
        assertSelector("contains " + MARKER, TextNormalizer.containsRegex(MARKER),
                OPEN + "(?is).*SEBI.REGISTERED.{1,3}INVESTMENT.{1,3}ADVISOR.*" + CLOSE);
        // Shorter than 6 words: the scroll target is the whole text, no cut at the hyphen.
        assertSelector("scroll   " + MARKER, TextNormalizer.prefixRegex(MARKER),
                OPEN + "(?is).*SEBI.REGISTERED.{1,3}INVESTMENT.{1,3}ADVISOR.*" + CLOSE);

        assertSelector("contains " + HEADING, TextNormalizer.containsRegex(HEADING),
                OPEN + "(?is).*What.{1,3}subscribers.{1,3}say.*" + CLOSE);
        assertSelector("scroll   " + HEADING, TextNormalizer.prefixRegex(HEADING),
                OPEN + "(?is).*What.{1,3}subscribers.{1,3}say.*" + CLOSE);

        assertSelector("contains " + CURLY, TextNormalizer.containsRegex(CURLY),
                OPEN + "(?is).*We.{1,3}don.t.{1,3}predict.{1,3}markets[.].*" + CLOSE);
        assertSelector("scroll   " + CURLY, TextNormalizer.prefixRegex(CURLY),
                OPEN + "(?is).*We.{1,3}don.t.{1,3}predict.{1,3}markets[.].*" + CLOSE);

        assertSelector("contains " + COMMA, TextNormalizer.containsRegex(COMMA),
                OPEN + "(?is).*Every.{1,3}month,.{1,3}live.*" + CLOSE);
        assertSelector("scroll   " + COMMA, TextNormalizer.prefixRegex(COMMA),
                OPEN + "(?is).*Every.{1,3}month,.{1,3}live.*" + CLOSE);
    }

    @Test(groups = {"unit"})
    public void scrollTargetUsesFirstSixWordsOfLongerTexts() {
        // 7 words: only the first 6 are in the target, and neither the apostrophe nor the period is cut.
        assertSelector("scroll   " + LONG, TextNormalizer.prefixRegex(LONG),
                OPEN + "(?is).*We.{1,3}don.t.{1,3}predict.{1,3}markets[.].{1,3}We.{1,3}study.*" + CLOSE);
        assertMatches(TextNormalizer.prefixRegex(LONG), "WE DON’T PREDICT MARKETS. WE STUDY BUSINESSES.");
        assertMatches(TextNormalizer.prefixRegex(LONG), "We don't predict markets. We study businesses.");
    }

    @Test(groups = {"unit"})
    public void generatedRegexesMatchAppVariants() {
        assertMatches(TextNormalizer.containsRegex(MARKER), "SEBI-REGISTERED INVESTMENT ADVISOR");
        assertMatches(TextNormalizer.containsRegex(MARKER), "sebi-registered   investment\nadvisor");
        assertMatches(TextNormalizer.containsRegex(MARKER), "SEBI–REGISTERED INVESTMENT ADVISOR");
        assertMatches(TextNormalizer.prefixRegex(MARKER), "SEBI–REGISTERED INVESTMENT ADVISOR");
        assertMatches(TextNormalizer.prefixRegex(HEADING), "WHAT SUBSCRIBERS SAY");
        assertMatches(TextNormalizer.prefixRegex(CURLY), "WE DON’T PREDICT MARKETS.");
        assertMatches(TextNormalizer.prefixRegex(CURLY), "We don't predict markets.");
        assertMatches(TextNormalizer.containsRegex(CURLY), "We don’t predict markets. Ever.");
        assertMatches(TextNormalizer.containsRegex(COMMA), "EVERY MONTH, LIVE");
        assertMatches(TextNormalizer.exactRegex("Subscribe"), "SUBSCRIBE");
        Assert.assertFalse(Pattern.compile(TextNormalizer.exactRegex("Subscribe"))
                .matcher("Subscribe to Stock Advisor").matches(), "exact regex must not match a longer desc");
    }

    private static void assertSelector(String label, String regex, String expectedSelector) {
        String selector = TextNormalizer.descriptionMatchesSelector(regex);
        System.out.println("[SELECTOR] " + label + "\n           " + selector);
        Assert.assertEquals(selector, expectedSelector, label);
        String inner = selector.substring(OPEN.length(), selector.length() - CLOSE.length());
        Assert.assertFalse(inner.contains("\\"), "no backslash expected inside the selector string: " + selector);
        Assert.assertFalse(inner.contains("\""), "no double quote expected inside the selector string: " + selector);
    }

    private static void assertMatches(String regex, String description) {
        Assert.assertTrue(Pattern.compile(regex).matcher(description).matches(),
                "'" + regex + "' should match '" + description + "'");
    }
}
