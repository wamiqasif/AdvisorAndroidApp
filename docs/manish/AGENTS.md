# AGENTS.md

Project rules for `manish-qa-advisor-app-automation/`. They apply to every file in this folder.

## Scope

- Only create or edit files under `manish-qa-advisor-app-automation/`.
- Run Maven from this folder (it has its own `pom.xml`): `mvn -q test-compile`.
- For files in this folder, these rules take precedence over the parent CLAUDE.md and AGENTS.md where they conflict.

## Guardrails

### Scope and safety

- Never modify any existing file (pages, tests, utils, base, listeners, suite XMLs, config, pom.xml) unless the prompt names that file explicitly.
- Never change public method signatures used by existing tests.
- Never delete files; never rewrite git history; never commit or push.
- After any change, run `mvn -q test-compile` and report the result.

### Requirements for new code

- New page classes extend `com.valueresearch.pages.BasePage` and use its helpers where applicable; do not add broad-catch fallbacks to it.
- Do not use `WaitUtils.isVisibleQuickly` in new code (it catches broad Exception); use `BasePage.isVisible(By, int)`.
- Use `WaitUtils`: no `Thread.sleep`, no `implicitlyWait` changes.
- Locator priority: accessibility id > resource-id > UiAutomator > XPath (last resort).
- Catch only `TimeoutException` / `NoSuchElementException` (and `StaleElementReferenceException` inside a bounded retry). Never catch `Exception` and return `false`/`null`.
- Keep each test independent: no `dependsOnMethods`; set the start state in `@BeforeMethod`.
- Tag every `@Test` with `groups` (module name + `"smoke"` or `"regression"`).

### Size limits

- Keep page classes under ~800 lines; split large screens into component classes.

## App-specific patterns (learned on VRSA landing)

- No resource-ids; all text is content-desc. Long texts: use `TextNormalizer.containsRegex` selectors, never exact long strings.
- Vertical scrolling: use `PageScroller` (controlled drag with pause before release). Never `UiScrollable` or fling swipes.
- Page position: estimate from unambiguous visible texts (>= 12 chars, exact normalized match); guard against direction flips.
- Read screens with `DescSnapshot` (one page source per step, includes nested children).
- Carousels auto-advance: watch and collect first; manual horizontal drags only as fallback.
- Expandable items animate: wait for stable bounds before tapping; retry once.
- Link buttons inside wrapped text: tap the link words by coordinates, not the element centre.
- External apps (Chrome/Gmail): device back up to 3 times, checking package each time.
