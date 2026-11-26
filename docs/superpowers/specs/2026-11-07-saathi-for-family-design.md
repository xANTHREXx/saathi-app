# Saathi for family: an alert that rings on the contact's phone

**Status:** design, not built. Needs a Firebase project from the owner (see "What you set up").
**Date:** 2026-11-07

## Why

A tester sent an alert to her mother to see whether she'd call. Her mother never saw it. A single SMS
sits in a list of OTPs and offers, and Saathi has no way to make it louder. The reminder texts and
"I'm on it" (built 2026-11-07) help, but they are still SMS.

The only way to be hard to miss is for something on the contact's phone to ring like an alarm, even on
silent. That means an app on their phone. It stays optional, because SMS remains the alert everyone
gets, and it reaches contacts who have no app.

## What it does

- She invites a contact from Saathi. The contact installs Saathi and chooses **"I'm here for someone"**.
- When she raises an alert, every family phone:
  - rings on the alarm stream, so it sounds even on silent;
  - shows a full-screen card over the lock screen: "Priya needs you", why (for example "didn't answer a
    check-in: stopped 10 min"), her location and how old it is;
  - offers **Call Priya**, **Open live map** and **I'm on it**.
- **I'm on it** posts the same ack as the live page, so her reminders stop and she sees who answered.
- When she taps "I'm okay", family phones get a quiet "Priya is okay" and the ringing stops.

## Recommended shape

**One app, two modes.** The contact installs the same Saathi APK and picks family mode at first launch.
- One download link and one release to maintain. Updates already work through the in-app updater.
- Family mode asks for no SMS, location or ride-reading permissions, only notifications and full-screen alerts.
- Rejected: a separate "Saathi Family" app. It means two APKs and two update paths for a feature that is a
  few screens.

## How the pieces connect

```
Her phone ── alert ──▶ SMS to every contact (unchanged, works offline)
    │
    └── POST /circle/alert ──▶ Supabase function ──▶ FCM high-priority message ──▶ family phones ring
                                                                                     │
Family phone ── I'm on it ──▶ POST /live/<token>/ack (built) ──▶ her next location push sees it
```

- **Push service:** Firebase Cloud Messaging. Free on the Spark plan, with no card.
- **Circle:** a random id her phone creates. Family phones join it with a one-time invite code.
- **Server tables:**
  - `circles(id, owner_device_hash, created)`
  - `guardians(circle_id, fcm_token, name, joined)`
  - No phone numbers. Her number reaches the family phone only inside the invite, and is stored only there.
- **Invite:**
  - Settings › People gets **Invite to Saathi for family**.
  - It sends an SMS from her SIM with an install link plus a 6-character code that's valid for 24 hours.
  - The family phone enters the code, gets her name and number, and registers its FCM token.
- **On alert:** her phone POSTs `{circle, liveUrl, name, reason, cause}`. The server sends FCM data
  messages with `priority: high` to the circle's tokens.
- **On okay:** the same path with `{type: "okay"}`.
- **Ringing:** the family phone's messaging service starts a foreground service with an alarm sound and a
  full-screen intent. It plays through the same `USAGE_ALARM` stream as `Alarm.kt`, which sounds when
  the ringer is on silent.

## Limits to be honest about

- **Needs data on both phones.** If either is offline, only the SMS gets through, as today.
- **Do Not Disturb:** alarms usually sound through Do Not Disturb, but some phones block them. Setup can
  ask for "override Do Not Disturb" (notification policy access); the contact may decline.
- **Android 14+:** full-screen alerts need the contact to allow "full-screen notifications" for Saathi.
  Family setup asks for it and shows how.
- **Phone makers that kill background apps** can delay FCM. Family setup reuses Saathi's existing
  "keep running" guidance (`core/Oem.kt`).
- **iPhone contacts** can't run Saathi. They keep the SMS, the reminders and the live page.

## What you set up (Claude can't create accounts)

1. Create a Firebase project (free Spark plan).
2. Add an Android app with package `app.saathi`.
3. Download `google-services.json` and put it in `android/app/` locally. It stays out of git, like
   `local.properties`, so forks bring their own.
4. In Firebase › Project settings › Service accounts, generate a private key.
5. Set the private key as the Supabase secret `FIREBASE_SERVICE_ACCOUNT`.

## Build phases

1. Family mode skeleton: first-launch choice, family home screen, and permissions (notifications, full-screen, DND).
2. Invite and pairing: SMS invite, code, the `circles` and `guardians` tables, and FCM token registration.
3. Ring on alert: the server sends FCM; the family phone rings and shows the full-screen card with
   Call, Map and I'm on it.
4. Okay and cleanup: "Priya is okay" stops the ringing; she can remove a family phone; stale tokens are dropped.
5. Two-phone test: silent mode, DND, screen off, a Motorola and a Samsung, and an offline sender.

## Open questions

- Should family phones also get her check-ins (a quiet "Saathi asked Priya if she's okay"), or only alerts?
  Recommended: only alerts. Anything more teaches the family to ignore it.
- How many family phones per circle? Recommended cap: 5, the same as the live page's ack cap.
