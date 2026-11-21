package com.valueresearch.pages.components;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/** Device-free checks of how CaptureOrder places the screen on the page and picks the drag direction. */
public class CaptureOrderTest {

    private static final String TARGET = "WHAT SUBSCRIBERS SAY";
    private static final String PROCESS_FIRST = "our research process";
    private static final String PROCESS_LAST = "review and report when our view changes";

    /** A fake capture: stats "3", process steps "1"-"5", and the testimonials heading before the process section. */
    private static final List<String> CAPTURE = List.of(
            "sebi-registered investment advisor",
            "no tips. no targets. no predictions. just research.",
            "subscribe",
            "3",
            "portfolios built on a clear process",
            "30+",
            "years studying businesses, not prices",
            "meet the person behind every recommendation",
            "he buys every stock we recommend",
            "what subscribers say",
            "they stay because we admit when we're wrong.",
            "every month, live",
            "stock advisor live.",
            "our research process",
            "from 4,500 companies to a handful of convictions.",
            "1",
            "screen the universe of listed companies",
            "2",
            "read every filing and annual report",
            "3",
            "meet the management and test the thesis",
            "4",
            "invest alongside our subscribers",
            "5",
            "review and report when our view changes",
            "who stock advisor is for",
            "it is a good fit if you want reasons",
            "subscribe to stock advisor",
            "subscribe to stock advisor");

    private final CaptureOrder order = new CaptureOrder(CAPTURE);

    @Test(groups = {"unit"})
    public void processScreenWithAmbiguousNumbersIsPlacedInsideTheProcessSection() {
        int processStart = CAPTURE.indexOf(PROCESS_FIRST);
        int processEnd = CAPTURE.indexOf(PROCESS_LAST);
        // Everything on a screen showing the process steps, including the ambiguous "3" (also a stat).
        List<String> visible = CAPTURE.subList(processStart, processEnd + 1);
        Assert.assertTrue(visible.contains("3"));

        OptionalInt position = order.positionOf(visible);
        OptionalInt target = order.indexOfText(TARGET);

        Assert.assertTrue(position.isPresent(), "a process screen should give a position");
        Assert.assertTrue(position.getAsInt() >= processStart && position.getAsInt() <= processEnd,
                "position " + position.getAsInt() + " should be inside the process range " + processStart + ".."
                        + processEnd);
        Assert.assertTrue(target.isPresent());
        Assert.assertTrue(target.getAsInt() < processStart, "the target comes before the process section");
        Assert.assertFalse(order.towardBottom(target.getAsInt(), position, true),
                "toward the target means dragging down (content moves toward the top of the page)");
    }

    @Test(groups = {"unit"})
    public void directionDoesNotFlipWhileScrollingTowardTheTarget() {
        int target = order.indexOfText(TARGET).orElseThrow();
        boolean lastDraggedUp = true;
        List<Boolean> directions = new ArrayList<>();

        // Screens of 8 consecutive entries sliding upward from the process section until the target is in view.
        for (int start = CAPTURE.indexOf(PROCESS_LAST) - 7; start + 7 >= target; start -= 3) {
            int from = Math.max(0, start);
            List<String> visible = new ArrayList<>(CAPTURE.subList(from, Math.min(CAPTURE.size(), from + 8)));
            visible.add("3");   // the ambiguous stat/step number is on screen in every position
            if (visible.contains(CAPTURE.get(target))) {
                break;
            }
            boolean up = order.towardBottom(target, order.positionOf(visible), lastDraggedUp);
            directions.add(up);
            lastDraggedUp = up;
        }

        Assert.assertFalse(directions.isEmpty());
        Assert.assertEquals(directions.stream().distinct().count(), 1L, "direction flipped: " + directions);
        Assert.assertFalse(directions.get(0), "every drag should go down (toward the top of the page)");
    }

    @Test(groups = {"unit"})
    public void shortOrRepeatedTextsDoNotPlaceTheScreen() {
        // Step numbers and the stat are too short, and "3" appears twice in the capture anyway.
        Assert.assertTrue(order.positionOf(List.of("3", "1", "2", "4", "5", "30+")).isEmpty());
        // A long text that occurs twice in the capture matches more than one entry, so it is ignored too.
        Assert.assertTrue(order.positionOf(List.of("subscribe to stock advisor")).isEmpty());
        // With no position the last direction is kept, in both directions.
        Assert.assertTrue(order.towardBottom(5, OptionalInt.empty(), true));
        Assert.assertFalse(order.towardBottom(5, OptionalInt.empty(), false));
        // Standing exactly on the target index also keeps the last direction.
        Assert.assertTrue(order.towardBottom(5, OptionalInt.of(5), true));
        Assert.assertFalse(order.towardBottom(5, OptionalInt.of(5), false));
    }

    @Test(groups = {"unit"})
    public void targetLookupPrefersExactMatchThenContains() {
        Assert.assertEquals(order.indexOfText(TARGET), OptionalInt.of(CAPTURE.indexOf("what subscribers say")));
        Assert.assertEquals(order.indexOfText("handful of convictions"),
                OptionalInt.of(CAPTURE.indexOf("from 4,500 companies to a handful of convictions.")));
        Assert.assertTrue(order.indexOfText("not on the page at all").isEmpty());
        Assert.assertTrue(CaptureOrder.EMPTY.isEmpty());
    }
}
