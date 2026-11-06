# Onboarding education for Saathi

Date: 2026-10-24. Status: builder-checked; awaiting owner approval of this document.

## Why

Saathi is being shared with friends as a WhatsApp message carrying the GitHub release link. They are not
technical, they meet a developer-looking page, a download warning and Play Protect before the app opens,
and then the app asks for SMS, location all the time and notification access. The owner saw five gaps:

1. She doesn't know which features exist or how to use them.
2. She doesn't know what triggers an alert.
3. The permission list looks suspicious.
4. She doesn't know why each permission is needed, so she may refuse one and silently disable part of the
   safety net.
5. She underestimates what contacts are for: those people get the alert.

**Success (owner's words):** within a week she has done a practice check-in and knows what triggers alerts.

**Anti-goals (owner's words):** a long tour she swipes past without reading; she still doesn't understand
what triggers an alert.

**The one idea everything teaches:** "Saathi texts your people only when you ask, or when it asks you and
you don't answer."

## What gets built

### A. Wordless animated clips (HyperFrames)

- Made with the HyperFrames skill (HTML compositions rendered to MP4). Owner's decision.
- 6–12 s silent loops in the DESIGN.md world ("Indigo Cloth, Stamped Thread"): the eight-point ajrakh star,
  the trip thread stamped one star per minute, alum for "asking first" and the draining countdown ring,
  madder only at the moment a text is sent. Follow DESIGN.md's Madder and Alum-Before-Send rules.
- **No words inside the clips.** All wording comes from the app's string resources, so one clip serves
  English and Hindi and copy can change without re-rendering. Digits and times may appear.
- **Bundled in the APK** (offline setup works), H.264 MP4, square or 4:5, about 600 KB each at most,
  about 3 MB total at most. My call: bundled because they are short and setup may be offline.
- Shown inside a rounded indigo frame (like a phone screen), so a night-palette clip reads correctly in
  both day and night themes. My call: one render per clip, not day/night pairs.
- Muted, looping, no controls. With Remove animations on (Settings.Global.ANIMATOR_DURATION_SCALE = 0 or
  the platform's reduce-motion signal), show a still poster frame (PNG exported from the same composition).
- Player: the builder chooses (Media3 ExoPlayer or a TextureView/VideoView in AndroidView); keep the APK
  growth under about 1 MB beyond the clips.

Clips:

| Clip | Shows |
|---|---|
| `welcome` | A trip thread stamping stars as a small auto moves along a calm map line; the star mark settles. |
| `contacts` | A text bubble leaving her phone over the SIM (a "no data needed" cue: signal bars, no wifi), arriving on a second phone. |
| `you_ask` | The Hold-for-help plate fills over 2 s, then a madder text goes out. Also a tile tap with a 5 s undo ring. |
| `saathi_asks` | The auto stops (thread stops stamping, newest star turns alum), the alum check-in ring drains; branch 1: a finger taps "I'm okay", ring clears, nothing sent; branch 2: ring empties, madder text goes out. |

### B. The sequence (five moments, each one screen or less)

1. **Welcome screen (new, before Contacts).** `welcome` clip, then three short lines: what Saathi does
   (watches the trip, asks if something's off, texts her people from her SIM). A text link "Watch the
   3-min video (uses data)" that opens the owner's unlisted YouTube video in the browser/YouTube app; the
   link is hidden until a URL is configured (a constant or BuildConfig field, empty by default). Primary
   button "Start". Counts as step 0 in the step bar? Builder's call; it must not make setup feel longer
   (no extra progress segment is fine).
2. **Contacts step.** `contacts` clip at the top (compact). Below the picked contacts, a **live preview of
   the exact alert text** built with the real `alertText(...)` for her name and a sample situation, headed
   "This is what {first contact} gets". When no contact is picked yet, use "your contact".
3. **Permissions step.** No clip (keeps it short; my call). Each permission card adds a **"never" line**
   under its "why" line (e.g. Location: "Never shared unless an alert goes out." SMS: "Only to the people
   you picked." Notifications access: "Reads only Uber, Ola and Rapido ride messages." Microphone:
   "Records only after help is raised, kept on your phone."). One strip at the top: "What stays on your
   phone · what leaves it" (one line each) and "Saathi is open source" linking to the GitHub repo.
   Check every "never" claim against the code before writing it (PRODUCT.md privacy section); don't add a
   claim the code doesn't keep.
4. **Practice step, first screen: "When does Saathi text your people?"** Two lanes, each with its clip:
   - **You ask** (goes straight away): Hold for help; the help tile; Speak for me; power button and earphone
     if she turned them on. Note the 5-second undo where it exists.
   - **Saathi asks you first** (only if you don't answer in 10 s): long stop, leaves the route, running late,
     Check on me runs out.
   - Then the existing practice check-in ("Try a practice check-in", nothing is sent). Skippable via the
     existing quiet text link.
   - The lists must come from what the app actually does at build time; read the code, don't copy this list
     blindly.
5. **After setup.**
   - **Home card "Try a practice check-in"** until one practice is completed (answered or timed out). Card
     dismissal: a quiet "Not now" hides it for 3 days, then it returns; it stops after a practice or after
     14 days. It replaces nothing on Home's help row.
   - **Settings › How Saathi works** (new sub-page in the "Also" list): the "When does Saathi text your
     people?" content and clips, 4–5 real situations (situation → what Saathi does → what she can do), and
     the video link when configured.
   - **One-time tips:** on her first real trip ("Saathi is watching. If the ride stops for long or leaves the
     route, it asks you first.") and after her first real check-in ("If you hadn't answered, {names} would
     have been texted."). Snackbar-sized, shown once each.

Existing users who already finished setup skip 1–4 but get the Home card and the Settings page. Nothing
records whether they practised during setup, so they all see the card, as a refresher (my call).

**"Never" lines must match the code.** The examples above are illustrative. Location already leaves the
phone outside alerts: route requests send start and end points (`Api.route`) and place search sends her
position (`Api.places`). Word each line to what the code actually keeps (e.g. "Your trip is never shared
with your contacts unless an alert goes out"), and note the route/place lookups plainly in the "What stays
on your phone · what leaves it" strip.

### C. Funnel tracking

Usage stats are opt-in and asked after her first trip (`consent_stats`), so setup events can't be sent at
setup time. Design:

- **Consent stays where it is (owner's decision).** The usage-stats question stays on the after-first-trip
  consent card (`ui/MainActivity.kt`, shown when `!onTrip && !consentAsked && feltOff != null`). The
  funnel therefore covers only women who finish setup, take a trip and opt in: it cannot show who gave up
  during setup or never took a trip, and its success rate leans high. The dashboard must say so in a
  one-line note under the Onboarding funnel ("Only people who took a trip and agreed to share stats").
  The owner will ask friends directly about drop-offs.
- **Hold, then send on consent.** Onboarding events are written to a local "held" queue even when usage stats
  are off. When she turns usage stats on (consent card or Settings), held events are sent like normal
  events. Held events older than 30 days are deleted. Held events are deleted at once when she declines
  ("No thanks", or "Yes, share" with the stats box unticked) or turns stats off in Settings (my call:
  declining must not leave her setup data waiting on the phone).
- **Success counts any completed practice (my call):** a practice that was answered or timed out both
  count as "has done a practice check-in"; the dashboard shows the answered / timed-out split.
- Update the consent text to say it includes how setup went (both languages).
- Events carry no content: name, hour-rounded time, version, test flag (as today). Existing telemetry rules
  apply (InstallId, scrub, hour rounding, test phones tagged).
- New allowlisted event names (server `EVENT_NAMES` in `supabase/functions/api/app.ts`, plus tests):
  - `setup_started` (welcome shown), `setup_video_opened`
  - `setup_contacts_done`, `setup_permissions_done` (property `all_required: bool`), `setup_places_done`
    (property `skipped: bool`)
  - `setup_learn_viewed` (the "When does Saathi text your people?" screen)
  - `practice_started` (property `from: setup|home|settings`), `practice_done` (property `answered: bool`),
    `practice_skipped`
  - `setup_finished`
  - `how_it_works_opened`
- **Reports:** add an "Onboarding" funnel to `public.saathi_reports` (migration): setup started → contacts →
  permissions (all required) → learn viewed → practice done in setup → setup finished. Add the success rate:
  installs with `practice_done` within 7 days of `setup_started`, out of installs with `setup_started`
  (distinct install_id, window-limited by raw-event retention). Show both on the dashboard
  (`tools/metrics/index.html`), real/test toggle as today. Add the new counts to `reports.daily_for` and
  `daily_history` only if cheap; not required.

## Boundaries

- Changes only: setup (`ui/setup/*`), one Home card, one Settings sub-page, two one-time tips, consent text,
  telemetry queue, server allowlist, reports function and dashboard.
- Untouched: trip, alert, check-in and help screens; Hold for help never waits for an animation; no sound;
  nothing autoplays with audio.
- Practice stays skippable (owner's decision).
- No claims beyond what the code does (PRODUCT.md "Honest about what is real").

## Constraints

- Android, Kotlin, Compose, minSdk 29. DESIGN.md governs (one reversed plate per screen, 48dp, Madder and
  Alum rules, Remove animations behaviour). All copy in strings.xml and values-hi with rows in
  `tools/translation/hi-review.md`; StringsParityTest must pass.
- APK growth: clips about 3 MB + player under about 1 MB.
- Telemetry stays opt-in; nothing leaves the phone without consent.

## Left to the builder

- Clip storyboards' exact timing and framing within the descriptions above; the composition approach in
  HyperFrames.
- Player library; poster-frame export method; how the welcome screen relates to the step bar.
- Exact wording of new copy, following PRODUCT.md voice (plain, short, "you"; never "you're safe").
