# Stories & Videos – locator captures (2026-11-24)

Manual copies from Appium Inspector, flattened. Nesting, bounds and selected/checked/clickable
attributes were NOT captured. Live editorial content is a reference snapshot only; never assert on it.

## Findings for automation

1. **Fund Advisor's Note list (01): the ScrollView has NO children.** No story card nodes are exposed.
   Either the list hadn't loaded when captured, or the app doesn't expose story cards to accessibility.
   This alone explains "Fund Advisor's Note story list did not load". Re-check on device before coding.
2. **Tabs now have 3 entries** and positional content-desc:
   - `Fund Advisor's Note, tab 1 of 3`
   - `Fund Advisor Live, tab 2 of 3` (NEW tab, not covered by current tests)
   - `Quick Guides, tab 3 of 3`
   Exact `accessibilityId("Fund Advisor's Note")` can't match. Use `descriptionStartsWith("Fund Advisor's Note")`,
   not "contains" ("Fund Advisor" also matches "Fund Advisor Live"). Avoid "tab N of 3" in locators,
   since it changes if tabs are added.
3. **Selected tab state:** not captured. Check the `selected` attribute on the tab nodes.
4. **Quick Guides cards (02):** one node per card, `content-desc = "<title>\n<date>"`.
   No "Mins" duration on these cards. Card locator candidate:
   `descriptionMatches("(?s).+\\n\\d{1,2} [A-Z][a-z]{2}, \\d{4}")` inside the ScrollView.
   Title = text before the first `\n`; date = after.
5. **Story detail (03):** separate nodes for category `FUND ADVISOR'S NOTE`, `BY `, author, date, title,
   standfirst, `Summary: ...`, body paragraphs. Title node is the one right after the date node.
6. **Internal links (04/05):** links are separate `android.widget.Button` nodes inside the ScrollView
   (e.g. `Portfolio Planner`). The `Also read: ` related article is also a Button, preceded by the `Also read: ` View.
   Link locator candidate: Buttons inside the ScrollView, excluding `Go back`; treat the button after
   `Also read: ` as "related article", not an inline link.
   No coordinate taps needed.
7. Apostrophes: chip uses a straight `'`; body text can use a curly `’` (e.g. "Ramesh’s").

## Still needed
- 01 re-captured with the story list visibly loaded (or a note that it's empty on screen too).
- Selected/unselected attributes of the tab nodes.
- 06 (story without link) and 07 (video player): optional.