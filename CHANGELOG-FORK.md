# Changes in this fork

**English** | [Deutsch](CHANGELOG-FORK.de.md)

This file lists what differs from the upstream project
([seaglade/Sobriety](https://github.com/seaglade/Sobriety), last upstream commit `ad94ed6`).
Newest entries first.

## [12.3.0](https://github.com/MircoDHD/Sobriety-Neo/compare/v12.2.0...v12.3.0) (2026-12-31)

### Features

* **Check-in:** Track healthy habits daily, on set weekdays, some times a week or every few days, as a check box or with an amount (Classic: menu of the main screen) ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Healthy habits:** Show strength, days in a row, total and a calendar in which past days can be marked ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Healthy habits:** Rate for each entry whether a habit helped against a craving, or use one answer for all ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Healthy habits:** Compare mood and relapses on days with and without a habit ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Help now:** Suggest your habits, the most helpful ones first ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Notifications:** Remind of a habit at a time you set, with "Done" and "Skip" (off by default) ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Widget:** Check off today's habits on the home screen ([60a5732](https://github.com/MircoDHD/Sobriety-Neo/commit/60a573216a3e74eb33df5c18404a9c221b032d1a))
* **Settings → Entries and screens:** End the day for habits at midnight, 1, 2 or 3 o'clock ([60a5732](https://github.com/MircoDHD/Sobriety-Neo/commit/60a573216a3e74eb33df5c18404a9c221b032d1a))
* **Summary:** Show what an entry saved and, after the first relapse, its statistics with charts ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Summary:** Choose the time display: bars, slim bars, rings, only numbers or off ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Settings → Data:** Report silently when an automatic backup was made or is missing (off by default) ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))

### Improvements

* **Savings:** List the total with symbols and large numbers that count up ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Notifications:** Deliver milestones silently, unless you changed their channel in Android's settings ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Widgets:** Use slim, round progress bars in the colors of the widget ([15af5d6](https://github.com/MircoDHD/Sobriety-Neo/commit/15af5d65ef11d6a4c111790c24d490600a1a024a))
* **Export and backups:** Include the healthy habits, still in one file ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Diagnostics:** Record how punctual reminders are and whether backups worked, never the names of habits ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))

### Bug Fixes

* **Check-in:** Stop the reminder from coming twice or getting lost when Android delivers it early ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Diagnostics:** Stop recording that a relapse was logged or the history was edited, and remove such lines from existing logs ([d9e9b79](https://github.com/MircoDHD/Sobriety-Neo/commit/d9e9b791c9287a93ce0a38fcf2e0280411406c71))
* **Diagnostics:** Only number logged cravings, without a time ([afc138a](https://github.com/MircoDHD/Sobriety-Neo/commit/afc138ae60f4c29ba4cde49e6af1a65928f9518f))
* **Summary:** Keep the text in the bars readable on the filled and on the empty part ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Savings:** Label saved time correctly in German, Spanish and Polish ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))

### Upgrade Notes

* Backups that contain healthy habits can only be imported by v12.3.0 or newer. All older backups can still be imported.
* Diagnostics logs exported with an earlier version can still contain times of relapses and cravings. Delete them if you no longer need them.

## v12.2.0 - good to know, arrangeable help, new breathing, tidier cards, motion

### Added
- **"Good to know" on Help now:** a card at the top with short, encouraging facts about what gets
  better after quitting, changing every 15 seconds (or with "Next fact"). Pick what you want to
  quit from 14 topics (smoking and vaping, alcohol, cannabis, MDMA, amphetamine, crystal meth,
  cocaine, opioids, gambling, pornography, video games, social media, sugar, caffeine); general
  facts are included too (switch in the settings). Many facts are concrete milestones: what
  recovers after how long (for example nicotine receptors after 6 to 12 weeks, the brain's outer
  layer within months without alcohol, dopamine transporters after about a year without meth);
  community claims such as the "90-day reboot" are clearly marked as such. Every fact names its
  source (WHO, NHS, NIDA, studies in PubMed, …).
  The facts were researched and each source was checked; the wording stays careful.
- **More natural German:** all German texts were reworded to sound like everyday German instead
  of word-for-word translations (for example "Tagebuch", "Craving", "clean", "Backup").
- **Tidier counter cards:** the savings now sit in their own band under the time (saved in total,
  large, and saved in this streak), and the row of small symbols is replaced by "More", a menu
  with all actions and their names. One action can be put on the card as quick access next to
  "More" (display options; none by default). The time no longer breaks between a number and its
  unit ("6 hours" stays together).
- **New breathing exercise:** five common rhythms to choose (Calm 4-4-6, Even 5-5, 4-7-8, Box
  4-4-4-4, Sigh), a ring with the seconds of each phase or a square with a dot travelling around
  it (Settings), colors that change with each phase (in, hold, out, pause), a session of 1, 2, 3 or
  5 minutes (Settings, 1 minute by default) that ends after breathing out with a short question
  about the craving. The screen stays on while it runs.
- **Help now settings:** choose which cards Help now shows (and their order) in the settings too,
  and a switch for the general facts in "Good to know".
- **Arrange the Help now cards:** "Arrange cards" at the end of the screen lets you drag the cards
  into your own order and hide the ones you do not need. New default order: facts, your reasons,
  "This will pass", then the timer, breathing, ideas and "Write it down".

### Changed
- **Smoother motion:** the highlight in the bottom bar now glides to the tapped section and follows
  the finger while swiping between sections. In Progress, the bars of the chart grow from the bottom
  one after another when you switch between "Per month" and "Attempts" or pick another entry. New
  setting Appearance → Animation speed (short, medium, long) sets how quickly both happen. Turned off
  together with Android's animations.
- **More animations:** the numbers in the Progress tiles, the savings on a card and the check-in
  streak count up; the selection of the entry chips and of "Per month | Attempts" slides over;
  after a relapse the ring and the day number run back calmly instead of jumping; on the first
  visit of Progress the badges pop in one after another, and a newly earned badge gets a short
  glow; in the check-in the faces you did not choose step back; a newly logged craving glides into
  the list; hints on empty pages float gently. All follow the animation speed setting.
- **Store listing:** new store texts and screenshots of Sobriety Neo in English and German
  (fastlane `en-US`, `de-DE`); the outdated Turkish texts of the original app were removed. The
  README shows the screenshots.
- **More checks on GitHub:** Android Lint (`.github/workflows/lint.yml`) runs on every push to
  master. The CodeQL security analysis (`.github/workflows/codeql.yml`) is prepared but runs only
  weekly until CodeQL supports Kotlin 2.5. The README shows the lint status next to badges for the latest version, the Android versions, privacy and a
  "Get it on Obtainium" button.

## v12.1.0 - translations, password-protected export, automatic backups

### Added
- **Full translations (both variants):** German, Spanish, Polish, Ukrainian, Russian and British
  English next to US English, including all help texts and tutorials. Each language was
  translated by one AI model and checked by a second one (Claude and Gemini); a glossary and
  `scripts/check_translations.py` keep placeholders, plurals and terms consistent
  (`docs/TRANSLATING.md`).
- **Choosing the language:** Sobriety Neo follows the phone's language; on Android 13+
  Settings → Appearance opens Android's own per-app language setting. Sobriety Neo Classic has
  its own language list in Settings → Appearance (also on Android 8 to 12).
- **Password-protected export (both variants):** an export can be encrypted with a password of
  at least 8 characters: AES-256-GCM, key from PBKDF2-HMAC-SHA256 with 600,000 iterations,
  random salt and IV, header authenticated. Import recognises encrypted files and asks for the
  password; old plain files are read as before (`shared/.../BackupCrypto.kt`, tested).
- **Automatic local backups (both variants, off by default):** copies of the data in a folder the
  user picks, by default encrypted. Every day / 2 / 3 days / week; by default only at night
  (23:00-06:00), while charging and with the screen off. While a backup is due, the app checks
  every 15 / 30 / 60 minutes whether the conditions are met, so irregular bedtimes still get a
  backup. Keeps the newest 3 / 5 / 10 / 20 files. The derived key is stored wrapped by the
  Android Keystore and excluded from Android backups (`backup/AutoBackup.kt`,
  `shared/.../AutoBackupSchedule.kt`, tested).

### Fixed
- Durations are joined the way each language writes lists ("3 Tage und 5 Sekunden", no comma
  before "and" in British English); the units no longer carry a comma themselves.
- Help texts: the widget explanation keeps its paragraphs, the widget tutorial mentions all
  sizes, and "Help now" explains where to open it in both variants.
- **Sections switched while scrolling (Sobriety Neo):** scrolling up or down with a slight
  sideways drift often moved to the next section. A sideways swipe now has to be clearly sideways
  and a bit longer before the section changes (`views/SectionSwipeHost.kt`).

### Changed
- README shorter: finished roadmap stages are links to `docs/ROADMAP.md`, earlier release notes
  moved to `docs/RELEASE-HISTORY.md`, "What's new" and "What has been fixed" became one section.

## v12.0.0 - help now, check-in, craving log, badges, new main screen, Android 17

### Changed
- **Backups only encrypted:** Android's cloud backup includes the app's data only when it is
  encrypted on the phone (end-to-end, with the screen lock); otherwise the app is left out of
  the cloud backup. Moving to a new phone directly still works, and the PIN of the app lock is
  never backed up. On Android 8.0 and 8.1 (Classic), which can not encrypt backups this way, the
  app is no longer part of Android's backup; the export in the settings still works.
- **Widgets in Material You colours** on Android 12 and newer, with the launcher's corner radius
  and sample texts in the widget picker. The cover screen widget keeps its look.
- **Milestone notifications** vibrate with their own gentle double pulse (new notification
  channel; a silent or blocked channel stays that way).
- **Accessibility:** durations in the statistics are read in full words by screen readers
  ("3 months 2 weeks" instead of "3 mo 2 w"); the day count in the cards' ring stays inside the
  ring with the largest system font.
- **Built for Android 17:** Sobriety Neo targets Android 17 (API 37), Classic Android 14 (API 34).
  The new look now runs edge-to-edge (the background reaches behind the status and navigation
  bar), the back gesture shows a preview of where it goes (predictive back), and the three home
  screen widgets are not offered on the lock screen, so a name can not show up there. Classic
  keeps its original look.
- **Minimum Android version raised:** Sobriety Neo needs Android 12 (API 31) or newer, Sobriety
  Neo Classic Android 8.0 (API 26) or newer (before: Android 5.0 for both). This makes the app
  smaller (no java.time desugaring) and lets the new look rely on Material You. Phones with
  Android 8 to 11 can use Classic.
- **Build tools updated** (no visible change for users): Gradle 9.6.1, Android Gradle Plugin
  9.5.3, Kotlin 2.5.0, JDK 17, kotlinx-datetime 0.8.0, kotlinx-serialization 1.13.0. The data
  format is unchanged; files of earlier versions are read and written exactly as before.
- **New main screen (new UI):** sections instead of one long page: counters, daily check-in,
  help now, craving log and progress (statistics with the badges of the chosen entry). Switch by
  swiping left / right or with the symbols at the bottom; sections of turned-off features are
  left out. The former swipeable tabs became a filter selector above the cards ("Manage tabs" is
  now "Manage filters"). The check-in section sets today's mood of every entry with one tap
  (`activities/Main.kt` and `fragments/CountersFragment.kt` in `src/neo`, `fragments/` in
  `src/main`).
- "Help now", the craving log and the statistics are fragments now, shown by their own screens
  (classic UI, summary menu) and as sections of the new main screen.
- Smooth animations: section transitions, cards appearing, mood choice, breathing circle,
  badges; all skipped when animations are turned off in Android (`utils/Animations.kt`).
- **Modern look (new UI):** Material 3 with a purple colour scheme (Material You uses the
  wallpaper colours), rounded cards and sheets, flat top bar in the background colour, a
  floating rounded bottom bar, and soft zoom transitions between screens (`themes_neo.xml`).
  The classic variant keeps its look.
- **Motion inspired by current phone systems:** cards and buttons shrink slightly while pressed
  and spring back, lists stretch elastically at their ends, the day number and the ring count up
  when shown, spring pops in the bottom bar, light haptic feedback for mood choice, breathing
  phases, the end of the 15 minute timer and saved cravings (`utils/SpringMotion.kt`, uses
  `androidx.dynamicanimation`).
- **Settings in groups:** the settings page lists seven groups (features, appearance, entries,
  notifications, privacy and security, data, help and about), each with its own page. All saved
  settings are kept.

### Added
- **Wait timer in the notifications:** while the 15 minute timer of "Help now" runs, a silent
  notification with neutral text shows the countdown, so you can leave the app. On Android 16 and
  newer it appears as a Live Update in the status bar and on the lock screen. It removes itself
  at the end; switch in Settings → Notifications, on by default
  (`notifications/WaitTimerNotification.kt`).
- **Breathing you can feel:** a soft vibration swells while breathing in and fades while breathing
  out (Android 16 envelope effects, a gentle ramp on older phones, nothing on phones that can only
  buzz). Switch in Settings → Entries and screens, on by default (`utils/Haptics.kt`).
- **Hide the app while sharing the screen (Android 15+):** in video calls or screen recordings the
  app's screens and dialogs appear blank to others; on by default, Settings → Privacy and
  security (`utils/ScreenShareProtection.kt`).
- **Language per app (Android 13+):** the app's language can be chosen in Android's settings
  (generated locale config).
- **Large screens:** on tablets, foldables and wide windows the counters show in two or three
  columns, the other sections and screens keep a readable width, and the bottom bar stays
  compact. Landscape works on every screen; the open section, chart choice, date pickers and
  widget set-up survive a rotation.
- **Feature switches (both variants):** Settings → Features turns off savings, milestones,
  daily check-in, help now, craving log, statistics or badges. A turned-off group disappears
  from cards, menus, sections and the relapse sheet, its notifications stop, and its badges are
  hidden; no data is deleted (`utils/Features.kt`).
- **"Help now" screen (both variants):** for a moment of strong craving. A 15 minute timer to put
  off the decision, a slow breathing exercise (in 4 s, hold 4 s, out 6 s) with a growing and
  shrinking circle, the user's own reasons for quitting, ideas to do something else and a quick way
  to log the craving. Opened from the heart in the top bar of the main screen (all entries), from
  the summary of an entry and from the relapse sheet ("Only a craving? Get help now")
  (`activities/HelpNow.kt`).
- **Personal reasons per entry:** one reason per line, edited on the "Help now" screen or from the
  summary menu. New JSON key `reasons` (appended; older files read as an empty list).
- **Craving log per entry:** when (now or a picked moment), how strong (1 to 10), an optional
  trigger with suggestion chips, and a note. The log screen shows the totals, the last 7 days, the
  average strength and the most common triggers; tap a craving to delete it. Logging a craving never
  changes the counter. New JSON key `cravings` (appended) (`activities/Cravings.kt`,
  `utils/CravingDialogs.kt`, `shared/.../Cravings.kt`).
- **Badges per entry:** 14 badges, worked out from the data each time (nothing extra stored): time
  badges for the longest run so far (1 day up to 5 years; a relapse never takes one away), personal
  best, comeback after a relapse, first and ten logged cravings, written reasons and seven daily
  notes. Opened from the summary menu (`activities/Badges.kt`, `shared/.../Badges.kt` with tests).
- **Daily check-in per entry:** the "Daily notes" screen becomes the daily check-in: how you feel
  (five moods from very bad to very good) and the note of the day; a mood or a note alone is
  enough. A card at the top shows today's check-in, the average mood of the last 7 days and the
  check-ins in a row. Days with only a mood are listed too. New JSON key `moods` (appended; the
  notes stay in `daily_notes`, so older versions still show them) (`shared/.../CheckIns.kt` with
  tests, `activities/DailyNotes.kt`, `NoteAdapter.kt`).
- **Daily check-in reminder (optional, off by default):** one notification a day at a chosen time
  (8 pm by default) if a running entry has no check-in yet. No names or contents in the
  notification; tapping it opens the check-in of the entry (the user picks it if several are
  open). Settings → Notifications (`notifications/CheckInReminder.kt`).
- The badge "Journal" now counts check-in days (mood or note).
- Tutorial topic "Hard moments" and explanations behind the (i) of the new screens.

## v11.1.0 - relapse at any time, widgets, tutorials, notifications, app lock

### Added
- **Relapse at a chosen moment:** the relapse sheet has "When did it happen?" ("Now" or a picked
  date and time). A moment in the running attempt restarts the counter from there; a moment in an
  older attempt splits that attempt and keeps the current streak (`relapseAt` in
  `shared/.../HistoryEdit.kt`). The note after a relapse is saved for the day of the relapse.
- **Edit the history in the timeline:** tap an attempt to change the time of the relapse that
  started it, delete that relapse (the two attempts become one; its money / time spent is deleted
  too) or, for the first attempt, change when tracking started. The + button adds a forgotten past
  relapse. Moments in the future, before the first start or in stopped time are refused with an
  explanation; a restart after "Stop" is not a relapse and can not be edited.
- **Home screen widget "Streak" (both variants):** days of the current attempt of one entry, a bar
  towards the next milestone and the next milestone. Set-up screen to pick the entry and the label:
  no name by default (privacy), the entry name, or an own label. Updated whenever the app saves and
  otherwise every 30 minutes (`widget/StreakWidget.kt`, `widget/StreakWidgetConfigure.kt`).
- **Show the streak in different ways (both):** new display option "Largest unit shown": years
  (normal calendar counter), months, weeks, days or hours. With largest and smallest unit "days"
  the card shows "45 days"; "hours" shows "1083 hours". Days follow the calendar like the normal
  counter (`DisplaySettings.largestUnit`, `unitValuesUpTo()`; new optional key inside `display`).
- **Tutorials (both):** short guided tours split into topics (getting started, history, savings,
  milestones, looks, privacy), each with a few pages, an icon and a check mark once viewed. They open
  once on the first start (skippable) and again from Settings → Tutorials
  (`activities/Tutorial.kt`, `utils/TutorialContent.kt`, `utils/TutorialPrefs.kt`).
- **App lock (both, opt-in):** Settings → App lock. PIN of 4 to 8 digits, stored only as a salted
  PBKDF2 hash in its own preferences file; growing wait time after 5 wrong tries; optional
  fingerprint / face unlock (androidx.biometric); locks on app start and after 0, 1 or 5 minutes in
  the background; FLAG_SECURE while on (hidden in recent apps, no screenshots). The widget and the
  notifications are not locked (explained). New dependency `androidx.biometric:biometric:1.1.0`
  (`utils/AppLock.kt`, `activities/LockScreen.kt`).
- **Milestone notifications (both, opt-in):** Settings → Notifications. One inexact alarm at the
  next milestone of all running entries (no exact-alarm permission), set again after every save,
  phone restart, app update and time change. Each milestone is announced once per attempt and only
  within 7 days; the lock screen shows a version without the entry name
  (`notifications/MilestoneNotifier.kt`, `milestonesReachedBetween()` in the shared module).
  New permissions: POST_NOTIFICATIONS (asked when turned on), RECEIVE_BOOT_COMPLETED.
- **More widget sizes:** "Streak (small)" 1×1, "Streak (wide)" 4×1 and "Streak (cover screen)" for
  the outer screen of flip phones (Samsung Galaxy Z Flip "Flex Window": extra meta-data
  `com.samsung.android.appwidget.provider` with `display="sub_screen"`, 352×339 dp, `keyguard`;
  white on black, room for the camera cut-out). Without a set-up a widget shows the first entry
  without a name.
- Unit tests for the history edits and many new edge-case tests for the shared module.

### Changed
- Android backups (allowBackup unchanged) no longer include the PIN hash of the app lock
  (`xml/backup_rules.xml`, `xml/data_extraction_rules.xml`).
- Display options, timeline, relapse and note dialogs are protected from screenshots while the app
  lock is on.

### Fixed
- `Addiction.relapse()` read the clock three times, so the end of the old attempt, the start of the
  new one and the stored relapse cost could differ by a few milliseconds. It now uses one moment,
  and never one before the running attempt (two relapses in the same millisecond, or a clock that
  was set back, no longer overwrite an attempt).
- Classic main screen: redraws the cards when coming back from another screen (e.g. after editing
  the timeline) and unregisters its theme listener.

## v11.0.0 - new look, statistics, savings in the current streak

First regular release. Signed with a private release key (earlier previews used a public debug
key, so they can not be updated in place: export, uninstall, install, import).

### Added
- **Two variants (product flavors):** `neo` (new look, main app, keeps the app id) and `classic`
  (original look, "Sobriety Neo Classic", app id suffix `.classic`).
- **New main screen (neo):** swipeable tabs (ViewPager2) with an optional "All" tab and user tabs
  filled by a rule (priority, running, stopped) and/or by hand; "Manage tabs" screen; sort order
  setting; new cards with a progress ring towards the next milestone; per-tracker hidden buttons
  (relapse always visible); true black (AMOLED) theme overlay.
- **Display options per tracker (both):** counter / countdown to the next milestone / both;
  maximum number of units and smallest unit shown (`DisplaySettings.kt`, `TimeFormat.kt`).
- **Statistics screen (both):** selector ("All" + one chip per tracker, remembered), four tiles
  with the key numbers in a short format with at most two units ("3 mo 2 w";
  `compactDurationUnits()` in `shared/.../Statistics.kt`, `compactDurationText()` in
  `utils/TimeFormat.kt`), and one chart at a time: relapses per month, or (per tracker, via a
  toggle) attempt lengths with the average of finished attempts. A hint replaces the chart while
  there is no relapse. Small built-in bar chart view (no chart library).
- **Savings in the current streak:** every saving is also calculated for the running attempt
  (`SavingTotal.currentStreak`, `SavingsSummary.timeCurrentStreakMinutes`, `hasCurrentStreak`),
  without subtracting relapse costs. Cards show "saved · this streak"; the Savings screen shows
  total, this streak and this month.
- **Default milestones (both):** 1 day, 1 week, 1/3/6 months, 1/2/5 years for new trackers;
  opt-out switch, editable list, "add to existing entries".
- **Formatted explanation of every setting** (HTML) behind the ⓘ on the settings screen.

### Changed
- Savings: new category **Time** (hours per day/week/month); the old "time saved per day" is moved
  into a Time saving when the data is loaded. The name is optional for money and time.
- Relapse dialog and note-after-relapse moved to `utils/TrackerDialogs.kt` (shared by both UIs).
- Data format: new key `display`.
- Releases are signed with a private key and published by hand; CI only runs the tests and
  builds the debug APKs (workflow artifact).

## v10.2.0-neo.1-preview - savings, explanations, diagnostics

### Added
- **Savings categories and totals** (`shared/.../SavingsCalculator.kt`). Each saving has a category
  (money / other) and a period (per day / week / month). Totals are calculated as
  `amount per day × sober time of all attempts − relapse costs`, in total and for the current
  calendar month. Money and time saved are shown on the cards of the main screen and as a totals
  card on the Savings screen.
- **Relapse costs.** Logging a relapse opens a bottom sheet with optional fields for money and time
  spent. They are stored in `Addiction.relapseCosts` and subtracted from the savings.
- **Info buttons (ⓘ)** in the top bar of every screen and in the relapse and saving dialogs
  (`utils/InfoUtils.kt`, texts `info_*` in `strings.xml`).
- **Optional diagnostics log** (`utils/DiagnosticsLog.kt`, `SobrietyApp.kt`). Off by default,
  anonymous, stored on the device only, exportable from the settings.
- Unit tests for the savings calculation and for storing the new fields.

### Changed
- Data format: two new keys `savings_meta` and `relapse_costs`. Files from older versions load
  unchanged; the original app ignores the new keys.
- The time picker for "time saved per day" opens at the current value.
- CI: publishes a release only for pushes to `master` or builds started by hand; shows compiler
  errors and failed tests as annotations on the run page.

## v10.1.0-neo.1 - bug fixes and code comments

### Fixed
- **Counter showed one day too much.** The released v10.0.0 counted days by calendar date but hours by
  elapsed time, so after a relapse at 22:00 it showed "1 day 3 hours" at 01:00. All time units now come
  from one calculation (`ElapsedTime`), which is also correct when the clocks change (daylight saving).
  Upstream had fixed the main part in February 2023 but never released it.
- **Progress bar for days** could go above 100% for some start dates; it now uses the real length of the
  running month.
- **Crash on every start** when the setting "Number of Relapses" was left empty (or set to a huge number).
  The setting is now validated and a bad stored value falls back to the default.
- **Data loss / crash loop after the app was killed while saving.** The data file is now written
  atomically. A damaged file no longer stops the app from starting: it is kept as `Sobriety.cache.corrupt`
  and a message is shown.
- **Import**: a broken or empty file no longer crashes the app; importing names that already exist adds
  "Name (2)" instead of creating duplicates. **Export** now truncates the target file (no leftover text
  when overwriting a longer file).
- **Summary screen** kept counting for stopped addictions and crashed in the first second after a relapse
  (and for an addiction that was stopped before it started).
- **Memory/battery leak:** every card and the summary screen started an endless one-second coroutine that
  was never stopped. There is now one timer per screen that only runs while the screen is visible.
- **Savings amount** accepts a decimal comma ("4,50"); it used to crash.
- **Milestones** use the same calendar months as the counter (they used 30.4375 days per month), cannot
  exceed 100%, and a huge number no longer crashes. Milestones of stopped addictions keep their
  progress at the stop time.
- **Waiting ("future") addictions** are started by the regular timer and when the app opens, and the new
  status is saved. Before, a one-off `Handler` was used that was lost when the screen was recreated.
- **Return after the app process was killed:** detail screens (summary, timeline, notes, savings,
  milestones) crashed because the static list was empty; they now reload the data.
- Button taps during list changes (`adapterPosition == -1`) are ignored instead of crashing.
- Milestone list: "5 days" and "5 weeks" are no longer treated as the same item.

### Added
- Unit tests for the time calculation and the data model (`shared/src/commonTest`).
- "Report an issue" in the settings opens the issue page of this fork.
- Explanatory comments (KDoc) for all Kotlin files, the Gradle files and the manifest.
- `ARCHITECTURE.md`.
- CI builds a debug APK on every push and publishes it on the Releases page.

### Changed
- App name "Sobriety Neo", application id `io.github.mircodhd.sobrietyneo` (installs next to the original).
- Debug builds are signed with a fixed, public key (`app/fork-debug.keystore`) so that updates install over
  each other. This key must not be used for store releases.
- Version `v10.1.0-neo.1` (versionCode 23).

### Known / not changed on purpose
- `allowBackup` is still `true` (Android cloud backup); it is a privacy decision, see the comment in
  `AndroidManifest.xml`.
- The look of the app is unchanged. A new design follows in a later step.
