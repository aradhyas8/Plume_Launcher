# T2b.2 HomeBuilder Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Replace fixed XML home subtree with `HomeBuilder` rendering `assets/themes/classic/theme.json` natively; Classic appearance/behaviour/nav unchanged.

**Architecture:** `theme/ThemeFile.parse` (T2b.1, done) → `home/HomeBuilder.buildHome(context, pack)` walks `Node` tree: row/column→`LinearLayout`, stack→`FrameLayout`, spacer→weighted `View`, component→existing block built to XML parity with exact `R.id.*` assigned. `HomeLayout` unchanged (findViewById). `MainActivity` parses classic, builds, inserts content at root index 3 before glass insert.

**Tech Stack:** Kotlin, Android Views (no deps), JUnit4 unit, framework instrumented checks (CI ui-integration).

**Spec:** `design/theme-engine-v2-plan.md` §4.2–4.4, §7.1, §8 T2b (lines 798–817), §9 theme gates. Testing: `docs/TESTING-POLICY.md` (tier 1+2, no exhaustive TV/pixel runs).

## Global Constraints

- No new dependency/interface/base class/reflection (pr-rules).
- Parse ≤10 ms, build ≤30 ms per cold start (report measured).
- Classic pixel/geometry/trace parity: targeted checks only per testing policy (12-id geometry + nav trace spot-check via existing checks; no pixel sweep).
- Theme component props beyond classic layout (`items=column/grid`, `show=down` rendering, locks/defaults precedence) = T3/T5a. Prefs remain source of truth until T3. Renderer must not silently misrender: non-row apps items use existing row block (only path existing components support) — flagged in PR body.
- `lock`/`style` not in parser yet (T3) — not T2b.2.

## Review Focus

- `AppRow` casts: appScroll LP must be `LinearLayout.LayoutParams`; alignRow wrapper LP must be `FrameLayout.LayoutParams` (SnapScrollView parent chain).
- `WatchRow` ctor captures title alpha (XML 0.7) — set before construction; title LP cast to LinearLayout.
- Glass inserted at root index 3 (MainActivity:263) — built content inserted at 3 first, glass pushes it to 4 (today's order).
- Cue must be direct child of FrameLayout (stack) — `reshapeCue` casts.
- Deleted XML ids must compile: move all home ids to `res/values/ids.xml`, builder sets them.

---

### Task 1: ids + top-icons layout extraction

**Files:**
- Modify: `app/src/main/res/values/ids.xml` — add: root, content, clock, date, weather, featured, wifi, sourcesButton, allAppsButton, systemSettings, launcherSettings, timerButton, powerButton, recentsButton, screensaverButton, cue, appsTitle, appScroll, appRow, rowLabel, nameRow, watchTitle, watchScroll, watchRow
- Create: `app/src/main/res/layout/home_top_icons.xml` — verbatim 9-icon block from activity_main.xml:119-213 (merge root)

- [ ] Extract, verify ids compile (stubs duplicate @+id definitions fine).

### Task 2: HomeBuilder

**Files:**
- Create: `app/src/main/java/dev/plume/home/HomeBuilder.kt`

**Interfaces:**
- Produces: `fun buildHome(ctx: Context, pack: Pack): ViewGroup` — root from `pack.layout`, `id=R.id.content`, `clipChildren/clipToPadding=false`, padding from node.
- Internal: `nodeView(parent: NodeType?, node): View` minting parent-typed LayoutParams: WRAP/FILL/dp, weight→main-axis 0, margins (top,start,bottom,end)→setMargins relative, gravity bits (LinearLayout: cross-axis bits in LP.gravity; FrameLayout: full).
- Component blocks (XML parity, exact ids): `clockBlock` (column: clock/date-row{date,weather}/featured), `topBarBlock` (inflate home_top_icons), `appsBlock` (appsTitle + SnapScrollView>vertical wrapper>appRow,rowLabel,nameRow; scroller margins -16,-24 / padding 16,24), `cardsBlock` (watchTitle alpha0.7 + watchScroll>watchRow; margins -16,-8 / padding 16,24, initially GONE), `cueBlock` (LinearLayout vertical, id cue, GONE, inflate cue_body).
- Spacer: plain `View`, LP per rules.

- [ ] Implement; dp via `TypedValue.applyDimension(COMPLEX_UNIT_DIP)`.

### Task 3: Wire MainActivity + trim XML

**Files:**
- Modify: `app/src/main/java/dev/plume/home/HomeBuilder.kt` (vocab factory or in MainActivity)
- Modify: `app/src/main/java/dev/plume/MainActivity.kt` — after setContentView: parse classic asset bytes with production Vocab (TopRow.TOP_KEYS.values, ROW_SIZES.keys, ROW_ALIGN.keys, CLOCK_SIZES.keys, CLOCK_STYLES.keys, CARDS_ROWS.keys, names {focus,always,never}); `buildHome`; root.addView(content, 3, MATCH_PARENT×2) before glass insert. No try/catch fallback (crash guard = T4, §4.8 classic rule).
- Modify: `app/src/main/res/layout/activity_main.xml` — remove content subtree (lines 30–338), keep root/wallpapers/allApps/settings.

- [ ] Wire; `grep` no remaining `R.id.content` XML def.

### Task 4: Instrumented LP/gravity test

**Files:**
- Modify: `app/src/androidTest/java/dev/plume/EmulatorUiCheck.kt` — add builder checks (CI already runs this class):
  - classic build: all ids present; appScroll parent LP is LinearLayout.LayoutParams w/ margins; cue parent FrameLayout, LP gravity = TOP|CENTER_HORIZONTAL; clock weight=1 in row; content padding = 48dp start/27dp top.
  - LP table: row child gravity=end (horizontal token refused by parser, use vertical in row / horizontal in column) positioned cross-axis; LinearLayout main-axis gravity ignored: row child with LP gravity END stays at left after measure/layout.
  - build timing: 5× buildHome, log ms (assert <1000ms sanity; report).

- [ ] Run via gate + emulator if available; else CI tier 2 proves.

### Task 5: Verification + PR

- [ ] `sh tools/gate.sh` (mandatory local gate: unit+lint+release+rules).
- [ ] Independent review subagent + Codex review if available.
- [ ] Push branch, open PR (separate), report: perf numbers, tier1/2 CI, size delta. No merge, no T1c start — wait approval.

## Required before T5a (column/grid apps support)

T2b.2 renders `apps` with `items=column|grid` through the existing row block (the only layout `AppRow` supports). Before T5a ships `rail`/`wall`, this gap **must** close:

- `AppRow` must render tiles in a column/grid host (`items`, `columns` from §4.4) and `stop()`/`step()`/`entry()` must move by that geometry (`appStep` already handles row/column/grid moves pure-function style).
- `HomeBuilder` must mint the matching scroller/host per `items` mode instead of the horizontal block, keeping the casts `AppRow` relies on (or updating them together).
- Instrumented checks must cover a column and a grid pack build (LP types, scroll bounds per §4.4 size rules) before `rail`/`wall` assets land.
- T5a exit gate stays: a Kotlin change needed for a pack means an engine gap — fix it in its own PR, not inside the pack PR.

Until then, no bundled or user pack may use `items=column|grid` expecting real column/grid rendering; the parser accepts the values, the renderer approximation is a known limitation, not silent correctness.
