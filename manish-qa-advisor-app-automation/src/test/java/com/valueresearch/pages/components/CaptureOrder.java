package com.valueresearch.pages.components;

import com.valueresearch.utils.TextNormalizer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The landing page content in top-to-bottom order (normalized descs), used to decide which way to scroll toward a
 * text. Position is estimated only from descriptions that identify one place on the page, so repeated or short
 * texts such as step numbers and stats cannot mislead it.
 */
public final class CaptureOrder {

    /** Visible descriptions shorter than this are too ambiguous to place the screen on the page. */
    static final int MIN_POSITION_TEXT_LENGTH = 12;

    /** An order with no content: nothing can be placed, so callers fall back to searching. */
    public static final CaptureOrder EMPTY = new CaptureOrder(List.of());

    private final List<String> descs;
    private final Map<String, Integer> firstIndex = new HashMap<>();
    private final Map<String, Integer> occurrences = new HashMap<>();

    /** Builds the order from normalized descriptions in the order they were captured. */
    public CaptureOrder(List<String> normalizedDescs) {
        this.descs = List.copyOf(normalizedDescs);
        for (int i = 0; i < descs.size(); i++) {
            firstIndex.putIfAbsent(descs.get(i), i);
            occurrences.merge(descs.get(i), 1, Integer::sum);
        }
    }

    /** True when no content was captured. */
    public boolean isEmpty() {
        return descs.isEmpty();
    }

    /** Index of the capture entry equal to the text (normalized), else of the first entry that contains it. */
    public OptionalInt indexOfText(String text) {
        String normalized = TextNormalizer.normalize(text);
        Integer exact = firstIndex.get(normalized);
        if (exact != null) {
            return OptionalInt.of(exact);
        }
        for (int i = 0; i < descs.size(); i++) {
            if (descs.get(i).contains(normalized)) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * Median capture index of the visible descriptions that are at least 12 characters long and equal exactly one
     * capture entry (normalized equality, not contains); empty when none qualifies.
     */
    public OptionalInt positionOf(List<String> visibleNormalizedDescs) {
        List<Integer> indices = new ArrayList<>();
        for (String desc : visibleNormalizedDescs) {
            if (desc.length() >= MIN_POSITION_TEXT_LENGTH && occurrences.getOrDefault(desc, 0) == 1) {
                indices.add(firstIndex.get(desc));
            }
        }
        if (indices.isEmpty()) {
            return OptionalInt.empty();
        }
        Collections.sort(indices);
        return OptionalInt.of(indices.get(indices.size() / 2));
    }

    /**
     * True to drag the content up (moving toward the bottom of the page), false to drag it down (toward the top).
     * With no position estimate, or when the target is at the estimated position, the last direction is kept.
     */
    public boolean towardBottom(int targetIndex, OptionalInt position, boolean lastDraggedUp) {
        if (position.isEmpty() || targetIndex == position.getAsInt()) {
            return lastDraggedUp;
        }
        return targetIndex > position.getAsInt();
    }
}
