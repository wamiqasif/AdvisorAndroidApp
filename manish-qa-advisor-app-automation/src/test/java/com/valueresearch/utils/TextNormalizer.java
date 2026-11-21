package com.valueresearch.utils;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Text helpers for comparing expected copy with Flutter content-desc values and for building UiAutomator selectors. */
public final class TextNormalizer {

    private static final int PREFIX_WORDS = 6;
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0]+");

    private TextNormalizer() {
    }

    /** Replaces newlines with spaces, collapses whitespace, maps curly quotes and long dashes to ASCII, trims and lowercases. */
    public static String normalize(String raw) {
        Objects.requireNonNull(raw, "raw text");
        String mapped = raw.replace('\n', ' ')
                .replace('‘', '\'').replace('’', '\'')
                .replace('“', '"').replace('”', '"')
                .replace('–', '-').replace('—', '-');
        return WHITESPACE.matcher(mapped).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    /** Regex (case-insensitive, dot matches newline) matching any description that contains all words of the text. */
    public static String containsRegex(String text) {
        return "(?is).*" + wordsPattern(words(text)) + ".*";
    }

    /** Regex (case-insensitive) matching a description that is exactly the given text. */
    public static String exactRegex(String text) {
        return "(?is)" + wordsPattern(words(text));
    }

    /**
     * Scroll target: the "contains" regex for the first 6 words of the text (the whole text when it is shorter),
     * with no cut at quotes or dashes; quote and non-ASCII characters already become wildcards in the builder.
     */
    public static String prefixRegex(String text) {
        List<String> words = words(text);
        return "(?is).*" + wordsPattern(words.subList(0, Math.min(PREFIX_WORDS, words.size()))) + ".*";
    }

    /** Shortens text for report lines: at most {@code max} characters, ending with an ellipsis when cut. */
    public static String clip(String text, int max) {
        Objects.requireNonNull(text, "text");
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    /** Escapes backslashes and double quotes so a value can sit inside a UiSelector string literal. */
    public static String uiSelectorEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static List<String> words(String text) {
        Objects.requireNonNull(text, "text");
        String trimmed = WHITESPACE.matcher(text).replaceAll(" ").trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Cannot build a matching pattern from blank text: '" + text + "'");
        }
        return Arrays.asList(trimmed.split(" "));
    }

    /**
     * Full UiAutomator selector for a description regex. The regexes built here never contain a backslash or a
     * double quote, so nothing depends on how the UiAutomator2 server unescapes its string literals.
     */
    public static String descriptionMatchesSelector(String regex) {
        return "new UiSelector().descriptionMatches(\"" + uiSelectorEscape(regex) + "\")";
    }

    /** Words are joined by 1-3 arbitrary characters (a space or a newline), so no \s escape is needed. */
    private static String wordsPattern(List<String> words) {
        return words.stream().map(TextNormalizer::literal).collect(Collectors.joining(".{1,3}"));
    }

    /**
     * Backslash-free literal: letters, digits and plain punctuation stay as they are, regex metacharacters become
     * a one-character class such as [.], and anything else (hyphens and en/em dashes, quotes, apostrophes,
     * non-ASCII, backslash, brackets, caret) becomes the wildcard "." so hyphen/dash and curly/straight variants
     * all match.
     */
    private static String literal(String word) {
        StringBuilder out = new StringBuilder();
        for (char c : word.toCharArray()) {
            if (c < 128 && Character.isLetterOrDigit(c)) {
                out.append(c);
            } else if (".*+?(){}|$".indexOf(c) >= 0) {
                out.append('[').append(c).append(']');
            } else if (",;:!/&%#@=~<>_".indexOf(c) >= 0) {
                out.append(c);
            } else {
                out.append('.');
            }
        }
        return out.toString();
    }
}
