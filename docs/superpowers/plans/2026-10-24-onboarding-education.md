# Onboarding Education Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Teach a new Saathi user, inside setup and just after it, what Saathi does, why it needs each permission, what her contacts receive and exactly what makes Saathi text them, and measure whether she does a practice check-in within 7 days.

**Architecture:** Four wordless HyperFrames clips are bundled as raw MP4s with poster PNGs and played by one looping-clip composable. Setup gains a welcome screen, a live alert-text preview, honest "never" lines and a "When does Saathi text your people?" screen before the practice. After setup, a Home card, a Settings page and two one-time tips. Onboarding telemetry is held on the phone until she opts in to usage stats, then sent; the server allowlist, reports function and dashboard gain an Onboarding funnel.

**Tech Stack:** HyperFrames (HTML → MP4) for clips; Kotlin, Jetpack Compose, Material 3, `android.media.MediaPlayer` on a `TextureView`; JUnit 4; Deno edge function (`supabase/functions/api`); Postgres migration; static `tools/metrics/index.html` with Chart.js.

**Spec:** `docs/superpowers/specs/2026-10-24-onboarding-education-design.md` (read it with this plan).

**Execution model:** Task 1 (clips) and the deploy/migration steps in Tasks 4 and 11 are done by the orchestrator (Opus, which has the HyperFrames skill and the Supabase tools). Every other task goes to the `sonnet-implementer` agent, one at a time (they share `SetupFlow.kt`, `MainActivity.kt`, `strings.xml`). The implementer never commits; the orchestrator reviews the diff and commits at each task's last step.

## Global Constraints

- Android, Kotlin, Compose, minSdk 29; DESIGN.md governs: one reversed plate per screen, 48dp targets, the Madder Rule (madder only on help/alerts), the Alum-Before-Send Rule, Remove animations skips motion.
- Every new user-facing string goes in `res/values/strings.xml` **and** `res/values-hi/strings.xml` (natural Hindi), with a row in `tools/translation/hi-review.md`; `StringsParityTest` must pass (parity, placeholders, no "!").
- Copy voice (PRODUCT.md): plain, short, "you"; never "you're safe"; no claim the code doesn't keep.
- Clips: no words inside; H.264 MP4, muted, looping, ≤ ~600 KB each, ≤ ~3 MB total; player adds ≤ ~1 MB.
- Telemetry stays opt-in: nothing leaves the phone without `usageStats = true`. Held onboarding events are deleted after 30 days, and at once on decline or when stats are turned off.
- New event names (exact): `setup_started`, `setup_video_opened`, `setup_contacts_done`, `setup_permissions_done` (`all_required: bool`), `setup_places_done` (`skipped: bool`), `setup_learn_viewed`, `practice_started` (`from: "setup"|"home"|"settings"`), `practice_done` (`answered: bool`), `practice_skipped`, `setup_finished`, `how_it_works_opened`.
- Untouched: trip, alert, check-in and help screens; Hold for help never waits for an animation; no sound anywhere in onboarding.
- Flags that Home and setup both write (practice done, card snooze, tips shown) live in SharedPreferences (`data/Onboarding.kt`), not in `Settings`: Home and SetupFlow save whole stale `Settings` copies and would overwrite them.
- Build check for every Android task, from `android/`: `./gradlew :app:testDebugUnitTest :app:assembleDebug` → BUILD SUCCESSFUL.

## Review Focus

- **Offline setup:** all four clips play from the APK with no network; the video link is hidden when `ONBOARDING_VIDEO_URL` is empty (test in Task 5).
- **Remove animations on:** every clip shows its poster and no `MediaPlayer` is created (test in Task 2).
- **Consent:** held onboarding events are never sent while `usageStats` is false, are sent when she opts in, and are deleted when she declines (tests in Task 3).
- **Hindi locale:** the alert preview shows the real alert SMS, which stays in English, labelled as what her contact gets; strings parity holds (test in Task 6).
- **Repeats and restarts:** `setup_started` and `setup_finished` are recorded once per install even after rotation, process death or a second run of setup; a practice is not counted twice (tests in Tasks 3 and 9).

---

### Task 1: Four wordless clips (orchestrator, HyperFrames)

**Files:**
- Create: `design/onboarding-clips/` (HyperFrames project: one composition per clip, kept in the repo as source)
- Create: `android/app/src/main/res/raw/onb_welcome.mp4`, `onb_contacts.mp4`, `onb_you_ask.mp4`, `onb_saathi_asks.mp4`
- Create: `android/app/src/main/res/drawable-nodpi/onb_welcome_poster.png`, `onb_contacts_poster.png`, `onb_you_ask_poster.png`, `onb_saathi_asks_poster.png`

**Interfaces:**
- Produces: `R.raw.onb_welcome|onb_contacts|onb_you_ask|onb_saathi_asks` and `R.drawable.onb_*_poster`. All 720×720, 6–12 s, seamless loop, no audio track, no words.

- [ ] **Step 1:** Load the `hyperframes` skill and build the four compositions to the spec's storyboards (spec §A table), using DESIGN.md night tokens (indigo ground, indigo brand ink, alum, madder only when a text is sent, ajrakh star). Each composition fills a square indigo frame, so it reads as a phone screen in both themes.
- [ ] **Step 2:** Render each to H.264 MP4 at 720×720, muted, and export the frame that best explains the clip as its poster PNG.
- [ ] **Step 3:** Verify: `ls -la` on `res/raw/onb_*.mp4` shows each ≤ ~600 KB and the total ≤ ~3 MB; open each MP4 and check that it loops without a jump and contains no text.
- [ ] **Step 4:** Commit: `git add design/onboarding-clips android/app/src/main/res/raw android/app/src/main/res/drawable-nodpi && git commit -m "feat(onboarding): four wordless clips for setup and help"`

### Task 2: Looping clip player

**Files:**
- Create: `android/app/src/main/java/app/saathi/ui/onboarding/LoopingClip.kt`
- Create: `android/app/src/main/java/app/saathi/core/ClipMode.kt`
- Test: `android/app/src/test/java/app/saathi/core/ClipModeTest.kt`

**Interfaces:**
- Consumes: Task 1's `R.raw.onb_*` and `R.drawable.onb_*_poster`.
- Produces: `enum class ClipMode { PLAY, POSTER }`; `fun clipMode(animatorScale: Float): ClipMode`; `@Composable fun LoopingClip(@RawRes clip: Int, @DrawableRes poster: Int, contentDescription: String, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Write the failing test** `ClipModeTest`: `assertEquals(ClipMode.POSTER, clipMode(0f))`, `assertEquals(ClipMode.PLAY, clipMode(1f))`, `assertEquals(ClipMode.PLAY, clipMode(0.5f))`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests app.saathi.core.ClipModeTest`; expected FAIL (unresolved `clipMode`).
- [ ] **Step 3:** Implement `clipMode` (POSTER only when the scale is 0) and `LoopingClip`: read `Settings.Global.ANIMATOR_DURATION_SCALE` (default 1f). POSTER shows `Image(painterResource(poster))`; PLAY uses a `TextureView` in `AndroidView`, because a SurfaceView ignores the rounded clip, with a `MediaPlayer` from `MediaPlayer.create(ctx, clip)`, `isLooping = true`, `setVolume(0f, 0f)`. Show the poster until the first frame renders. Pause on ON_PAUSE, release on dispose. Clip to `MaterialTheme.shapes.large` on the indigo container; square aspect ratio. Apply the `contentDescription` semantics to the container.
- [ ] **Step 4:** Run the test and the build check; expected PASS and BUILD SUCCESSFUL.
- [ ] **Step 5:** Orchestrator commits: `feat(onboarding): looping clip player with reduce-motion poster`.

### Task 3: Held onboarding telemetry

**Files:**
- Create: `android/app/src/main/java/app/saathi/data/Onboarding.kt`
- Modify: `android/app/src/main/java/app/saathi/data/TelemetryManager.kt`
- Modify: `android/app/src/main/java/app/saathi/ui/MainActivity.kt` (the consent card around `:799`), `android/app/src/main/java/app/saathi/ui/SettingsScreen.kt` (the usage-stats switch around `:653`)
- Modify: `res/values/strings.xml`, `res/values-hi/strings.xml` (`consent_stats`), `tools/translation/hi-review.md`
- Test: `android/app/src/test/java/app/saathi/data/HeldTelemetryTest.kt`, `android/app/src/test/java/app/saathi/data/OnboardingFlagsTest.kt`

**Interfaces:**
- Produces in `TelemetryManager`:
  - `fun trackOnboarding(ctx: Context, name: String, properties: Map<String, Any> = emptyMap())`: if `usageStats`, behaves like `track`; otherwise appends to `telemetry_held.json` (cap 50).
  - `fun releaseHeld(ctx: Context)`: moves held events into the normal queue and flushes.
  - `fun dropHeld(ctx: Context)`.
  - Pure: `fun pruneHeld(events: List<TelemetryEvent>, nowMs: Long, maxAgeMs: Long = 30L * 24 * 3600 * 1000): List<TelemetryEvent>`.
- Produces `object Onboarding` (SharedPreferences `saathi_onboarding`):
  - `fun once(ctx: Context, key: String): Boolean`: true only the first time per install.
  - `fun practiceDone(ctx: Context): Boolean`, `fun markPracticeDone(ctx: Context, answered: Boolean, from: String)`: sets done once and calls `trackOnboarding("practice_done", mapOf("answered" to answered))`.
  - `var cardFirstShownAt: Long`, `var cardSnoozedUntil: Long`, `fun tipShown(ctx: Context, tip: String): Boolean`, `fun markTip(ctx: Context, tip: String)`.

- [ ] **Step 1: Write failing tests.**
  - `HeldTelemetryTest.pruneDropsOlderThan30Days`: two events, one 31 days old and one 1 day old, leave 1.
  - `.pruneKeepsAllRecent`.
  - `OnboardingFlagsTest`: a pure helper `fun firstTime(seen: Set<String>, key: String): Boolean` is true for an unseen key and false for a seen one.
- [ ] **Step 2:** Run them; expected FAIL.
- [ ] **Step 3: Implement as described.**
  - `trackOnboarding` never throws, like `track`.
  - Held time stamps use `createEventRecord`, so hour rounding is unchanged.
  - Consent card: "yes" with stats ticked → `releaseHeld`. "No thanks", or "yes" with stats unticked → `dropHeld`.
  - Settings switch: on → `releaseHeld`; off → `dropHeld`.
  - Apply `pruneHeld` on every read of the held file.
  - Update `consent_stats` to say it includes how setup went, in both languages, and update the hi-review row.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(telemetry): hold onboarding events on the phone until she opts in`.

### Task 4: Server allowlist (implementer) + deploy (orchestrator)

**Files:**
- Modify: `supabase/functions/api/app.ts` (`EVENT_NAMES`, around `:63`)
- Test: `supabase/functions/api/api_test.ts`

**Interfaces:**
- Produces: the server accepts the 11 event names in Global Constraints and keeps their boolean and string properties under the existing `cleanProps` rules.

- [ ] **Step 1: Write the failing test** `telemetryAcceptsOnboardingEvents`: POST `/telemetry` with one event per new name. Expect `json.events === 11`, and the stored row for `practice_started` has `properties.from === "home"`.
- [ ] **Step 2:** Run `deno test --allow-net=none supabase/functions/api/`; expected FAIL (events count 0). Deno lives in the session scratchpad under `denoinst` if it isn't on PATH.
- [ ] **Step 3:** Add the names to `EVENT_NAMES`.
- [ ] **Step 4:** Run the tests; expected all PASS.
- [ ] **Step 5:** The orchestrator deploys the `api` function with every file under `supabase/functions/api/` except the tests, using `verify_jwt: false`. Then it POSTs one `setup_started` with a test header, checks `{events:1}`, and deletes that row.
- [ ] **Step 6:** Orchestrator commits: `feat(api): allow onboarding funnel events`.

### Task 5: Welcome screen

**Files:**
- Create: `android/app/src/main/java/app/saathi/ui/setup/WelcomeStep.kt`
- Modify: `android/app/src/main/java/app/saathi/ui/setup/SetupFlow.kt` (the `Step` enum at `:63`, navigation `:80-:144`, step bar)
- Modify: `android/app/build.gradle.kts`: add `buildConfigField("String", "ONBOARDING_VIDEO_URL", …)` read from `local.properties` key `ONBOARDING_VIDEO_URL`, default `""`
- Modify: strings (both languages), hi-review
- Test: `android/app/src/test/java/app/saathi/core/VideoLinkTest.kt`

**Interfaces:**
- Consumes: `LoopingClip` (Task 2), `TelemetryManager.trackOnboarding` and `Onboarding.once` (Task 3).
- Produces: `fun videoLink(url: String): String?`, which returns null for blank input and anything that isn't `https://`. `Step.WELCOME` comes first; it adds no step-bar segment, so the bar still reads "Step 1 of 3" on Contacts.

- [ ] **Step 1: Write the failing test** `VideoLinkTest`: `videoLink("")` is null, `videoLink("http://x")` is null, and `videoLink("https://youtu.be/abc")` returns `"https://youtu.be/abc"`.
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement `WelcomeStep(onStart: () -> Unit)`.**
  - Top to bottom: `LoopingClip(R.raw.onb_welcome, …)`, the title, three short lines (watches the trip; asks if something's off; texts her people from her own SIM, even without data), an optional text link "Watch the 3-min video (uses data)" when `videoLink(BuildConfig.ONBOARDING_VIDEO_URL) != null`, and a primary **Start** button as this screen's one reversed plate.
  - The link fires `setup_video_opened`, then opens the URL with `ACTION_VIEW`.
  - Fire `setup_started` once per install (`Onboarding.once(ctx, "setup_started")`).
  - Back from Contacts returns to Welcome.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(setup): welcome screen with clip and optional video link`.

### Task 6: Contacts step: clip and live alert preview

**Files:**
- Create: `android/app/src/main/java/app/saathi/core/AlertPreview.kt`
- Modify: `android/app/src/main/java/app/saathi/ui/setup/ContactsStep.kt`, `SetupFlow.kt` (`continueContacts`)
- Modify: strings (both languages), hi-review
- Test: `android/app/src/test/java/app/saathi/core/AlertPreviewTest.kt`

**Interfaces:**
- Consumes: `alertText(name, reason, plate, event, place, fix, fixAgeS, liveUrl, zone)` from `core/AlertText.kt:24`.
- Produces: `fun previewAlert(name: String, zone: ZoneId = ZoneId.of("Asia/Kolkata")): String`. It calls the real `alertText` with `Reason.NO_RESPONSE`, plate `"KA05AB1234"`, a fixed sample fix near Indiranagar, Bengaluru, place `"Indiranagar"`, and a sample live URL. Use the real `LIVE_PAGE` base URL if the app has one; otherwise `"https://xanthrexx.github.io/saathi-app/live/?t=…"`.

- [ ] **Step 1: Write the failing test** `AlertPreviewTest`:
  - `previewAlert("Priya")` starts with `"Saathi alert: Priya"`.
  - `previewAlert("Priya")` contains `"KA05AB1234"`.
  - `previewAlert("")` falls back to the same name `alertText`'s callers use (`"Your contact"`).
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement.**
  - `LoopingClip(R.raw.onb_contacts, …)` at the top, compact at about 160dp.
  - Under the contact list, a hairline card headed "This is what {first contact name} gets" ("your contact" when the list is empty), with `previewAlert(name)` in the body style.
  - Fire `setup_contacts_done` on a successful Continue.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(setup): show the exact alert text her contact gets`.

### Task 7: Permissions step: honest "never" lines and the stays/leaves strip

**Files:**
- Modify: `android/app/src/main/java/app/saathi/ui/setup/PermissionsStep.kt` (`enum class Perm` at `:75`, card rendering), `SetupFlow.kt` (`continuePermissions`, Places Continue/Skip)
- Modify: strings (both languages), hi-review
- Test: `android/app/src/test/java/app/saathi/ui/setup/PermissionsStepTest.kt` (extend)

**Interfaces:**
- Produces: `Perm` gains `@StringRes val never: Int`. `fun allRequiredGranted(granted: Map<Perm, Boolean>, visible: List<Perm>): Boolean`.

- [ ] **Step 1: Write the failing test** `allRequiredGrantedIgnoresOptional`: with RIDES and MICROPHONE false and every required perm true, it returns true. Add `missingRequiredMakesItFalse`.
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement.**
  - One "never" string per `Perm`, written **only after checking the code path** for that permission. For example, location is sent for route and place lookups, so its line must not say "never leaves your phone".
  - Show the line under each card's why line in fg2.
  - Add a strip above the cards with two short lines, "Stays on your phone: …" and "Leaves it: …". The second names the route/place lookups, the alert text and the live link during an alert, and anonymous stats only if she agrees.
  - Add a text link "Saathi is open source", opening `https://github.com/xANTHREXx/saathi-app`.
  - Fire `setup_permissions_done(all_required = allRequiredGranted(...))` on Continue or Set up later.
  - Fire `setup_places_done(skipped)` on the Places step's Continue or Skip.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(setup): say what each permission never does`.

### Task 8: "When does Saathi text your people?" (shared content)

**Files:**
- Create: `android/app/src/main/java/app/saathi/core/AlertRules.kt`
- Create: `android/app/src/main/java/app/saathi/ui/onboarding/AlertRulesContent.kt`
- Modify: strings (both languages), hi-review
- Test: `android/app/src/test/java/app/saathi/core/AlertRulesTest.kt`

**Interfaces:**
- Produces:
  - `enum class Trigger { HOLD, TILE, SPEAK_FOR_ME, POWER_BUTTON, EARPHONE, LONG_STOP, OFF_ROUTE, LATE, CHECK_ON_ME }`
  - `data class AlertRules(val youAsk: List<Trigger>, val saathiAsks: List<Trigger>)`
  - `fun alertRules(powerPresses: Int, earphoneOn: Boolean): AlertRules`
  - `@Composable fun AlertRulesContent(rules: AlertRules, modifier: Modifier = Modifier)`, which draws two lanes with `LoopingClip(R.raw.onb_you_ask …)` and `LoopingClip(R.raw.onb_saathi_asks …)`.

- [ ] **Step 1: Write failing tests** `AlertRulesTest`:
  - `alertRules(0, false).youAsk == listOf(HOLD, TILE, SPEAK_FOR_ME)`.
  - `alertRules(3, true).youAsk` ends with `POWER_BUTTON, EARPHONE`.
  - `saathiAsks == listOf(LONG_STOP, OFF_ROUTE, LATE, CHECK_ON_ME)` in both cases.
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement, after confirming each trigger exists in the code.**
  - Check `trip/Watcher.kt` event kinds, `AlertManager` reasons, `CheckOnMe`, the earphone and power settings, and drop any trigger the code doesn't have.
  - Headline: "When does Saathi text your people?"
  - Lane 1 "You ask · goes straight away": note the 5-second undo for the tile and Speak for me.
  - Lane 2 "Saathi asks you first · only if you don't answer": use the real check-in length from `AlertManager.CHECKIN_S`, formatted into the string.
  - The rule sentence closes the screen.
  - Lane tints follow DESIGN.md: lane 1 uses helpContainer, lane 2 uses an alum-tinted surface. No madder fill except the existing help colours.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(onboarding): one screen that says exactly what texts her people`.

### Task 9: Practice step uses the rules screen; practice tracking

**Files:**
- Modify: `android/app/src/main/java/app/saathi/ui/setup/PracticeStep.kt` (`PracticePhase` at `:45`), `SetupFlow.kt` (`finish`, skip link at `:222`)
- Modify: `android/app/src/main/java/app/saathi/alert/AlertManager.kt` (`startPractice` `:224`, the practice timeout at `:242`, `imOkay`'s practice branch)
- Test: `android/app/src/test/java/app/saathi/core/PracticeOutcomeTest.kt`

**Interfaces:**
- Consumes: `AlertRulesContent`, `alertRules` (Task 8); `Onboarding.markPracticeDone`, `Onboarding.once`, `trackOnboarding` (Task 3).
- Produces:
  - `AlertManager.startPractice(delayMs: Long, from: String = "setup")` records `from` for the outcome.
  - Pure: `fun practiceOutcome(answered: Boolean, alreadyDone: Boolean): Boolean`, which returns whether to record; it records only the first completion.

- [ ] **Step 1: Write the failing test** `PracticeOutcomeTest`: `practiceOutcome(true, false)` is true, `practiceOutcome(false, false)` is true, and `practiceOutcome(true, true)` is false.
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement.**
  - The Practice step opens on `AlertRulesContent(alertRules(settings.powerPresses, settings.earphoneHelp…))`. Read the real earphone field name in `data/Store.kt`.
  - Its primary button "Try a practice check-in" runs the existing practice. Fire `setup_learn_viewed` once when the screen shows.
  - `startPractice` fires `practice_started(from)`.
  - Answered (the practice branch of `imOkay`): `Onboarding.markPracticeDone(answered = true)`. Timed out (the `practiceOver = true` path): `markPracticeDone(answered = false)`.
  - The skip link fires `practice_skipped`. `finish()` fires `setup_finished` once per install.
  - Nothing else in `AlertManager` changes; a practice still never sends anything.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(setup): learn the alert rules, then practise; record it once`.

### Task 10: After setup: Home card, Settings "How Saathi works", one-time tips

**Files:**
- Create: `android/app/src/main/java/app/saathi/ui/onboarding/PracticeCard.kt`, `android/app/src/main/java/app/saathi/ui/onboarding/HowItWorksPage.kt`, `android/app/src/main/java/app/saathi/core/PracticeCardRule.kt`
- Modify: `android/app/src/main/java/app/saathi/ui/MainActivity.kt` (`Ready()` at `:571`, below `CheckOnMe` placement `:316`), `ui/SettingsScreen.kt` (`enum class Page` `:130`, the "Also" rows near `:298`), `trip/TripService.kt` (`startTrip` `:346`), check-in answered path (`AlertManager.imOkay` real-check-in branch)
- Modify: strings (both languages), hi-review
- Test: `android/app/src/test/java/app/saathi/core/PracticeCardRuleTest.kt`

**Interfaces:**
- Consumes: `Onboarding` (Task 3), `AlertRulesContent` / `alertRules` (Task 8), `startPractice(from = …)` (Task 9), `videoLink` (Task 5).
- Produces: `fun practiceCardVisible(practiceDone: Boolean, firstShownAt: Long, snoozedUntil: Long, nowMs: Long): Boolean`. It is true when the practice isn't done, `now < firstShownAt + 14 days` (or `firstShownAt == 0`), and `now >= snoozedUntil`.

- [ ] **Step 1: Write failing tests** `PracticeCardRuleTest`:
  - Visible on first sight (`firstShownAt = 0`).
  - Hidden once done.
  - Hidden while snoozed, and visible again after 3 days.
  - Hidden after 14 days.
- [ ] **Step 2:** Run it; expected FAIL.
- [ ] **Step 3: Implement.**
  - **Home card:** in `Ready()`, when `practiceCardVisible` is true. Primary "Try a practice check-in" calls `startPractice(5000, from = "home")`, opening the existing practice UI. "Not now" snoozes for 3 days. Set `cardFirstShownAt` on first show. The card isn't a reversed plate and isn't madder.
  - **Settings › How Saathi works:** a new `Page.HOW` and an "Also" row "How Saathi works".
    - The page holds `AlertRulesContent`, then 4–5 situations as plain rows (situation → what Saathi does → what she can do), then a practice button (`from = "settings"`), then the video link when configured.
    - Opening it fires `how_it_works_opened`.
    - Situations: auto stops on a dark stretch; auto leaves the route; walking home and something feels wrong; can't speak but need someone nearby to know; hailing an auto at night (plate photo).
  - **Tips:**
    - First real trip start (not demo, not practice): snackbar "Saathi is watching. If the ride stops for long or leaves the route, it asks you first." shown once (`tipShown`/`markTip("first_trip")`).
    - First real check-in answered: "If you hadn't answered, {names} would have been texted." shown once (`"first_checkin"`).
    - Deliver both through Home's existing `SnackbarHostState` or a TripState flag; the implementer picks.
- [ ] **Step 4:** Run the tests and the build check; expected PASS.
- [ ] **Step 5:** Orchestrator commits: `feat(onboarding): practice card, How Saathi works page, first-time tips`.

### Task 11: Onboarding funnel in reports and dashboard (implementer) + migration (orchestrator)

**Files:**
- Create: `supabase/migrations/20261024000000_onboarding_funnel.sql`
- Modify: `tools/metrics/index.html`

**Interfaces:**
- Consumes: the event names from Task 4.
- Produces: `public.saathi_reports(want_test, days)` gains:
  - A funnel `{"name":"Onboarding","steps":[setup started, contacts, permissions (all required), learn viewed, practice done in setup, setup finished]}`. Counts are distinct `install_id` per step within the window, and "permissions (all required)" means `setup_permissions_done` with `properties->>'all_required' = 'true'`.
  - `kpis.practice_within_7d`, `kpis.practice_within_7d_answered` and `kpis.onboarding_started`. These are distinct installs with `practice_done` at most 7 days after that install's first `setup_started`, over installs with `setup_started`.

- [ ] **Step 1: Write the migration.** `create or replace function public.saathi_reports` keeps every existing key and adds the new ones. Keep `security definer`, `set search_path = ''`, and the revoke/grant lines exactly as in `20261021000003_reports_api.sql`.
- [ ] **Step 2: Dashboard.**
  - Render the Onboarding funnel with the existing funnel component, plus a KPI tile "Practised within 7 days" showing the percentage and "x of y" with the answered/timed-out split.
  - Under the funnel, the one-line note "Only people who took a trip and agreed to share stats."
  - Empty data shows "No data yet".
- [ ] **Step 3:** The orchestrator applies the migration and runs:
  - `select public.saathi_reports(false, 30)->'funnels'`, expecting an Onboarding entry;
  - `select public.saathi_reports(true, 30)->'kpis'`, expecting the three new keys;
  - `has_function_privilege('anon','public.saathi_reports(boolean,int)','EXECUTE')`, expecting false.
- [ ] **Step 4:** Orchestrator commits: `feat(reports): onboarding funnel and 7-day practice rate`.

### Task 12: Phone check and release (orchestrator)

- [ ] **Step 1:** Run `./gradlew :app:testDebugUnitTest :app:assembleRelease` and install on the Moto. Then check:
  - Fresh setup: run `adb shell pm clear app.saathi`, but only with the owner's OK, because it wipes her test setup. Walk Welcome → Contacts (preview) → Permissions (never lines) → Places → the rules screen → practice.
  - The Home card and the Settings page.
  - Hindi (`cmd locale set-app-locales app.saathi --locales hi`).
  - Remove animations (`settings put global animator_duration_scale 0`, restored to 1 afterwards); posters show.
  - Font scale 1.3.
  - Test-phone events in `app_events`.
- [ ] **Step 2:** Fix what the pass finds in one batch, then recheck once.
- [ ] **Step 3:** Bump to `versionCode = 4`, `versionName = "0.4"`, build and sign, publish the GitHub release, and insert the `app_releases` row, **after the owner says to publish**.
