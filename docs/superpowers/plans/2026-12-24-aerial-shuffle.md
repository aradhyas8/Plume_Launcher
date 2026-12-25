# Aerial Wallpaper Shuffle (#305) Implementation Plan

> **For agentic workers:** Execute inline (superpowers:executing-plans), task by task. Steps use checkbox syntax.

**Goal:** Play all downloaded catalog video scenes in shuffled order on Home with one player/decoder, stable theme, cached posters/colour metadata, poster coverage across switches, and safe cleanup/lifecycle.

**Architecture:** Extend `VideoWallpaper` with a single-player shuffle mode and a prepare-before-play callback. Pure shuffle deck and colour-metadata helpers stay testable on the JVM. `WallpaperLoad` owns poster/colour cache and scene preparation. Picker adds `video:shuffle`, disables Keep-one while shuffle is active, and preserves single-video/preview/screensaver paths.

**Tech Stack:** Kotlin, Android framework `MediaPlayer`/`MediaMetadataRetriever`, existing Gradle/JUnit setup. No new dependencies.

**Spec:** Approved #305 architecture from conversation, 2026-12-24.

## Global Constraints

- No new dependencies or unrelated refactoring.
- Shuffle only downloaded catalog scenes (`videoScenes()` entries whose MP4 exists); never uploads or `.part`.
- At most one active player/decoder: release before switching, no preloading.
- Advance on playback completion, not polling.
- Keep poster visible until next video renders; no cross-fades for shuffle switches.
- Cache posters on disk with a bound; cache bounded colour metadata and keep theme polarity/hue stable for shuffle.
- Disable Keep-one while shuffle is active; cleanup must not delete shuffle playlist files.
- Preserve single-video behavior, picker previews, and Aerial screensaver.
- Verify unit tests, lifecycle cleanup, and 20 scene changes against single-video playback before reporting.

## Review Focus

- Missing/deleted/corrupt scene mid-round: skip it, bounded attempts, stop without a loop when none remain.
- Empty playlist at launch/selection: no player, poster/plain fallback, non-repeating error, picker explains.
- Pause/destroy/preview while preparing or playing: release/cancel callbacks; never start stale scene.
- Keep-one + shuffle + removal/screensaver: cleanup never deletes active shuffle scenes; screensaver/upload files preserved.
- Theme stability: shuffle must not update `glass_hue`/recreate Home per scene; single-video keeps current behavior.

---

### Task 1: Pure shuffle deck and colour metadata cache format

**Files:**
- Create: `app/src/main/java/dev/plume/wallpaper/VideoShuffle.kt`
- Create: `app/src/main/java/dev/plume/wallpaper/VideoColorMeta.kt`
- Test: `app/src/test/java/dev/plume/wallpaper/VideoShuffleTest.kt`
- Test: `app/src/test/java/dev/plume/wallpaper/VideoColorMetaTest.kt`

**Interfaces:**
- Produces: `internal const val VIDEO_SHUFFLE = "video:shuffle"`
- Produces: `internal fun shuffleCatalogFiles(scenes: List<VideoScene>, dir: File): List<File>` (deduped existing files)
- Produces: `internal class ShuffleDeck<T>(private val random: Random = Random.Default)` with `reset(items)`, `next(exclude: T? = null): T?`, `remove(item)`
- Produces: `internal class VideoColorMeta(val width: Int, val height: Int, val frames: List<ByteArray>)` with `luminance(frame,x,y)` and `writeTo(OutputStream)` / `readFrom(InputStream)`.

- [ ] Write failing tests: shuffle round covers all files once, avoids immediate repeat across rounds when >1, single file repeats, removed/missing entries skipped, empty returns null; metadata round-trips and rejects truncated/corrupt data.
- [ ] Run `gradlew testDebugUnitTest --tests "dev.plume.wallpaper.VideoShuffleTest" --tests "dev.plume.wallpaper.VideoColorMetaTest"`; verify RED.
- [ ] Implement minimal helpers.
- [ ] Run tests; verify GREEN.

### Task 2: Single-player shuffle mode in `VideoWallpaper`

**Files:**
- Modify: `app/src/main/java/dev/plume/wallpaper/VideoWallpaper.kt`

**Interfaces:**
- Consumes: `ShuffleDeck`, `VIDEO_SHUFFLE`.
- Produces: `VideoWallpaper(surface, onFrame, onError, onScene: (File, (Boolean) -> Unit) -> Unit = { _, done -> done(true) })`
- Produces: `showShuffle(files: List<File>, play: Boolean, initial: File? = null)`
- Preserves: `show(file, play)`, `pause()`, `resume()`, `clear()`.

- [ ] Keep single mode unchanged (`isLooping=true`, existing error callback).
- [ ] Shuffle mode: completion advances; error/missing/onScene(false) skips bounded by playlist size; all-failed/empty calls `onError` once and stops; no polling.
- [ ] Release player and invalidate callbacks before every switch/pause/surface loss/clear; at most one MediaPlayer.
- [ ] On scene selection call `onScene(file) { ok -> ... }` while no player exists; start player only after `ok`, active, ready, token current. Poster remains visible until rendering-start callback hides it.
- [ ] Compile/build; device check later.

### Task 3: Poster/colour cache and scene preparation

**Files:**
- Modify: `app/src/main/java/dev/plume/wallpaper/WallpaperLoad.kt`
- Modify: `app/src/main/java/dev/plume/home/Ink.kt`
- Modify: `app/src/main/java/dev/plume/MainActivity.kt` (state fields)

**Interfaces:**
- Consumes: `VideoColorMeta`, `VIDEO_SHUFFLE`, `shuffleCatalogFiles`.
- Produces: `Context.videoColorMeta(video): VideoColorMeta?`
- Produces: `MainActivity.prepareVideoScene(file, done)` (IO loads/extracts poster+meta, updates poster/thumb/meta on UI, then `done`).
- Produces: `MainActivity.wpMeta: VideoColorMeta?`; `Ink.kt` uses it before `wpFrames`.

- [ ] Write failing pure test for metadata cache file key/trim? Keep cache key/trim functions testable if practical; otherwise test metadata encoding already covers format.
- [ ] Replace poster cache delete-all with bounded poster/meta cache (e.g. 64 posters, 128 meta) and atomic-ish writes; keep same `poster-<name>-<len>-<mtime>.jpg` key shape.
- [ ] Extract poster + up to 8 small luminance samples (32px wide, aspect-correct) in one `MediaMetadataRetriever` pass; no `videoFrames` extraction for shuffle.
- [ ] `loadWallpaper` handles `video:shuffle`: pick downloaded catalog files, decode first scene poster+meta, set `wpMeta`, skip `glass_hue` write and `wantDark` recreate for shuffle, call `showShuffle(..., initial)`; single-video path retains current `videoFrames` and hue behavior.
- [ ] `prepareVideoScene` keeps existing poster visible immediately, updates to cached/extracted next poster+meta, never overlaps player because player is released during callback.
- [ ] `Ink.inkBehind` consumes `VideoColorMeta` luminance samples with same centre-crop mapping; falls back to `wpFrames`/theme when absent.
- [ ] Build + unit tests.

### Task 4: Picker, cleanup, labels, thumbnails, preview lifecycle

**Files:**
- Modify: `app/src/main/java/dev/plume/wallpaper/Pickers.kt`
- Modify: `app/src/main/java/dev/plume/settings/Rows.kt`
- Modify: `app/src/main/java/dev/plume/settings/SettingsPanel.kt` (RowStyle enabled support if needed)
- Modify: `app/src/main/java/dev/plume/MainActivity.kt` (preview lifecycle/onPause/onResume/onDestroy)
- Modify: `app/src/main/res/values/strings.xml` (and other locale files only if required by existing conventions; missing translations are disabled in lint)

**Interfaces:**
- Consumes: `VIDEO_SHUFFLE`, `shuffleCatalogFiles`, `prepareVideoScene`.
- Produces: picker row "Shuffled scenes" using `VIDEO_SHUFFLE`; disabled/explained when no downloaded catalog scenes.
- Produces: `cleanUnusedVideoWallpapers` returns early when either theme choice is shuffle; disables Keep-one row while shuffle active.
- Produces: `videoPreview` lifecycle fields; stop preview on Home pause, resume preview instead of Home player if preview page remains.

- [ ] Add shuffle picker row, count/empty explanation, `wallpaperName` label, settings thumbnail from first downloaded shuffle scene.
- [ ] Disable Keep-one row when shuffle active (no action/toggle change) with explanation; cleanup preserves all shuffle playlist files; normal cleanup preserved when not shuffling.
- [ ] Remove/delete scene while shuffle active still clears/reloads safely; empty playlist falls back without crash.
- [ ] Preview uses `videoWallpaper.pause()` before `VideoView`; onPause stops preview; onResume restarts preview only if preview page still open, otherwise resumes Home player; onDestroy releases both; preserve existing preview flow.
- [ ] `VideoWallpaper` constructed with `prepareVideoScene` callback; onPause invalidates pending scene preparation.
- [ ] Build + unit tests.

### Task 5: Verification, performance comparison, PR

- [ ] Run full `gradlew testDebugUnitTest` and `gradlew assembleDebug`.
- [ ] Install debug APK on emulator; download/copy 10+ catalog scenes (or use existing test files) and compare single-video vs shuffle: 20 scene changes, poster visible until render, no black frames/cross-fades, focus/navigation responsiveness, PSS via `dumpsys meminfo`, CPU via `top`, player/decoder count via `dumpsys media.player`/process, Activity recreate count via event log, pause/resume/destroy release, empty/corrupt/removed scene, Keep-one disabled, preview lifecycle, screensaver unaffected.
- [ ] Record results (device/emulator details, measurements, limitations) for PR body; report before merge.
- [ ] Commit on `feat/305-aerial-shuffle`, push, open separate PR against `main`; do not merge.
