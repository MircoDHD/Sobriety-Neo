# Architecture

**English** | [Deutsch](ARCHITECTURE.de.md)

A short map of the code for people who want to read, fix or extend it.
All user-visible texts are in English in `app/src/main/res/values/strings.xml`.

## Modules

| Module | Contains | Depends on Android? |
|---|---|---|
| `shared/` (Kotlin Multiplatform) | data model, time calculation, JSON conversion, unit tests | only `androidMain` (`CacheHandler.kt`, `HabitFile.kt`, `BackupCrypto.kt`) |
| `app/` | all screens (activities), list adapters, layouts, settings | yes |

The iOS port in the upstream project reuses `shared/`. Keep everything that does not need Android there.

## Two UI variants (product flavors)

The app module has two flavors (see `app/build.gradle.kts`):

| Flavor | App | Own code | App id |
|---|---|---|---|
| `neo` | Sobriety Neo (new look, main app) | `app/src/neo` | `io.github.mircodhd.sobrietyneo` |
| `classic` | Sobriety Neo Classic (original look) | `app/src/classic` | `...sobrietyneo.classic` |

- Each flavor has its own `activities/Main.kt` (same class name, so the manifest and all other
  screens work unchanged) and its own main-screen layouts.
- Everything else (detail screens, settings, statistics, dialogs, data) is in `app/src/main`.
- The list of trackers lives in `utils/Trackers.kt`; both `Main` classes expose it as
  `Main.addictions`.
- `BuildConfig.NEW_UI` is true for `neo`. Settings uses it to hide options that only exist in
  the new look (tabs, sorting, true black theme).
- New UI only: tabs are stored by `src/neo/.../utils/TabStore.kt` (JSON in the preferences),
  cards are drawn by `src/neo/.../TrackerCardAdapter.kt` (savings band from `savingsBand()` in
  `utils/SavingsFormat.kt`, "More" popup menu, quick-access chip from
  `DisplaySettings.quickAction`), tabs are edited in `activities/Tabs.kt`.

Shared Sobriety Neo additions in the data model (shared module):
`SavingsCalculator.kt` (savings categories and totals, relapse costs), `DisplaySettings.kt`
(per-tracker precision, counter/countdown mode, hidden buttons), `Statistics.kt`,
`HistoryEdit.kt` (relapse at a chosen moment, moving / deleting past relapses, changing the first start).

## Data

The entries are one `List<Addiction>` that is stored as a single JSON file `Sobriety.cache` in the private
app storage. Healthy habits are a module of their own with their own file, see
[Healthy habits](#healthy-habits).

- `Addiction` (`shared/.../Addiction.kt`): name, status (Ongoing / Stopped / Future), `history`,
  priority, notes, savings, milestones.
- `history` is a `LinkedHashMap<Long, Long>`: attempt start (epoch ms) -> attempt end (epoch ms, `0` while the
  attempt is running). The **last entry is the current attempt**; its key is the "last relapse".
- A **relapse** is the boundary between two attempts that touch (end of attempt i = start of attempt i + 1).
  A gap between two attempts means "stopped" and "started again later"; that restart is not a relapse.
- **Editing the history** only goes through `HistoryEdit.kt` (`relapseAt`, `moveRelapse`, `deleteRelapse`,
  `moveFirstStart`). These functions take `nowMillis` as a parameter, check everything first, return a
  `HistoryEditResult` and change nothing unless it is `OK`. They rebuild the map in time order and move or
  delete the `relapseCosts` that belong to a relapse (matched within 2 seconds, because older versions
  stored the cost a few milliseconds off). The UI side is `utils/HistoryEditUi.kt` (date + time picker,
  error texts), the relapse sheet in `utils/TrackerDialogs.kt` and `activities/Timeline.kt`.
- **Reasons and cravings** (Sobriety Neo): `Addiction.reasons` (list of strings) and `Addiction.cravings`
  (`Craving(timeMillis, intensity 1-10, trigger, note)`, kept sorted by time; helpers `logCraving`,
  `deleteCraving`, `cravingSummary` in `Cravings.kt`). Cravings do not touch the history.
- **Daily check-in** (`CheckIns.kt`): `Addiction.moods` (`LocalDate` -> mood 1-5) together with the existing
  `dailyNotes`; `checkInSummary(today)` gives the 7-day average and the streak. The optional reminder is
  `app/.../notifications/CheckInReminder.kt` (one alarm with a 15 minute window, rescheduled by
  `SystemEventsReceiver`). Android may deliver it early or late: `reminderSearchStart` (`ReminderTiming.kt`)
  makes sure it comes neither twice nor never.
- **Badges** (`Badges.kt`): `Addiction.badges(now, timeZone)` works out all `BadgeId`s from the history,
  cravings, reasons and notes each time; nothing is stored. Time badges use the same calendar arithmetic
  as the counter and count the longest attempt so far.
- `AddictionSerializer`: hand written JSON format. It also reads the keys of older app versions
  (`last_relapse`, `is_stopped`). **Do not change existing keys**, existing user files depend on them.
- `CacheHandler` (`shared/androidMain`): load / save (atomic) and export / import through the file picker.

## Healthy habits

Own data module; `Sobriety.cache` and `AddictionSerializer` know nothing about it.

- **File:** `Habits.json` (`shared/androidMain/HabitFile.kt`, atomic like `CacheHandler`; a damaged file is
  kept as `Habits.json.corrupt`). `utils/HabitStore.kt` holds the data for all screens; `update { }` changes,
  saves and sets the next reminder. All data classes are immutable.
- **Model** (`shared/commonMain/Habit.kt`): `HabitData` -> `Habit` (schedule, target, `days`, `ratings`). Only
  append keys, always with a default; unknown keys and enum values are tolerated.
- **References by id:** entries have no id in the main file, only a unique name. `HabitData.entries`
  (`EntryRef`) maps an id to the name; habits and ratings store only the id. Code that deletes an entry must
  call `HabitStore.forgetEntry(name)`; code that renames one must change the name in its `EntryRef`.
- `HabitEdit.kt`: all changes, repair (`normalized`) and import (`withImported`: same id = complete, never
  overwrite; ids are translated through the names the entries got during the import).
- `HabitStats.kt`: due days, strength (exponential smoothing), streak, next reminder.
- **Ratings:** a habit is not linked to entries. `showRateHabitDialog` (`utils/HabitUi.kt`) asks for every
  running entry and saves with `HabitData.withRatings`: one answer per entry and day, or a new one each time
  from Help now (`inCraving`). `NO_CRAVING` never counts for or against a habit.
- `HabitInsights.kt`: ratings, mood, relapses. Raw counts with minimum amounts (`MIN_*`); a day without any mark
  is unknown, not "not done".
- **UI:** `fragments/HabitsCard.kt` (check-in section), activities `Habits`, `HabitDetail`, `HabitEdit`, the card
  in `HelpNowFragment`, shared parts in `utils/HabitUi.kt`.
- **"Today":** always `Context.currentHabitDay()` (`HabitStore.kt`), never the calendar day: the user can let
  the day end up to 3 hours after midnight (`habitDay` in `HabitStats.kt`, setting `habit_day_end`).
- **Mark:** `drawable/habit_toggle.xml` (animated cross / check) is the button of the check box in the app
  (`item_habit_row.xml`) and, from Android 12 on, in the widget (`layout-v31/widget_habit_row.xml`); older
  versions get pictures (`habit_mark_*`). `showHabitRows()` updates rows in place so that it can animate.
- **Reminders:** `notifications/HabitReminder.kt`, one alarm for the next reminder of all habits (timing as for
  the check-in reminder).
- **Widget:** `widget/HabitsWidget.kt`: a list. From Android 12 on the rows are sent together with the rest
  (`RemoteCollectionItems`; do not call `notifyAppWidgetViewDataChanged` there, it brought back the old title
  and count), before that they come from `HabitsWidgetService`. Taps arrive at `HabitsWidgetReceiver` and carry the wanted state and the shown day. Redrawn by `HabitStore.update` and by
  an alarm at the start of a new day.
- **Backup:** `shared/.../BackupBundle.kt` puts the files together into one export
  (`{"sobrietyNeoBackup":1,"entries":[...],"habits":{...}}`); without habits it stays the plain list. A new
  module with its own file adds a section there and in `AutoBackup.backupContent`.
- Tests: `HabitsTest.kt`.

## Time

- `ElapsedTime.between(start, end)` is the **only** place that turns two timestamps into
  years / months / weeks / days / hours / minutes / seconds. Use it for everything the user sees as a
  running counter. It uses calendar arithmetic in the device time zone.
- `unitValuesUpTo(start, end, largestUnit)` (`DisplaySettings.kt`) splits a time with a chosen largest
  unit ("45 days", "1083 hours"); with YEARS it is exactly `ElapsedTime.unitValues()`.
- `convertRangeToString` / `convertRangeToPercentList` (`app/.../utils/Utils.kt`) format its result as text
  and progress bars.
- `convertSecondsToString` is only for *durations without a date* (averages) and uses approximate month
  lengths.
- `Addiction.milestoneGoalMillis` calculates milestone dates with the same calendar arithmetic.

## Screens (`app/.../activities`)

| Activity | Purpose |
|---|---|
| `Main` | list of addictions; owns the static list `Main.addictions` and the one-second timer |
| `Create` | new addiction (name, start, priority) |
| `Summary` | the time per unit (`utils/SummaryStyle.kt`: bars, slim bars, rings, numbers, off), savings (`utils/SavingsOverview.kt`) and `StatisticsFragment.forEntry` after the first relapse |
| `Timeline` | list of all attempts; tap an attempt to move / delete its relapse, + adds a past relapse |
| `DailyNotes`, `Savings`, `Milestones` | the "more" menu of a card |
| `Settings` | preferences, export / import, opens the tutorials |
| `Main` (neo) | sections in a ViewPager2 with a BottomNavigationView (`Main.Section`): `CountersFragment` (neo, cards + filter selector + one-second timer), `CheckInFragment`, `HelpNowFragment`, `CravingsFragment`, `StatisticsFragment` (with badges); sections of turned-off features (`utils/Features.kt`) are left out |
| `HelpNow` | "Help now" for a strong craving: 15 minute timer, breathing, reasons, ideas, log a craving; for one entry or all |
| `Cravings` | craving log of one entry with summary; sheet and reasons dialog in `utils/CravingDialogs.kt` |
| `Badges` | badges of one entry; opened from the summary menu (`menu_summary.xml`) together with the craving log and reasons |
| `Tutorial` | modular tutorials (topic list + pages); content in `utils/TutorialContent.kt`, flags in `utils/TutorialPrefs.kt`; opened once by both `Main` on the first start |

Detail screens receive only the **position** of the addiction in `Main.addictions` (`EXTRA_ADDICTION_POSITION`)
and get the object with `loadAddictionFromIntent()`, which also reloads the data from disk if Android has
killed the process.

## Feature switches and fragments

- `utils/Features.kt`: `Feature` groups (savings, milestones, check-in, help now, cravings, statistics,
  badges) with `Context.isFeatureOn()`. Default on; turning one off only hides UI and stops its
  notifications (`MilestoneNotifier.isEnabled`, `CheckInReminder.isEnabled` check it). Card buttons map to
  features in `TrackerCardAdapter.featureOf`; badges in `visibleBadges()`.
- `fragments/` (src/main): `HelpNowFragment`, `CravingsFragment` (with an entry selector when used as a
  section, see `utils/EntrySelection.kt`), `StatisticsFragment` (`showBadges` for the progress section),
  `CheckInFragment`. The activities `HelpNow`, `Cravings`, `Statistics` only host them.
- Look of the new UI: `Theme.Sobriety.Neo` (Material 3, `res/values*/themes_neo.xml`, `colors_neo.xml`),
  chosen in `applyThemes()`; classic keeps `Theme.Sobriety`. Shared layouts use theme attributes for
  button styles (`?attr/materialButtonOutlinedStyle`, `?attr/borderlessButtonStyle`).
- Motion: `utils/Animations.kt` (transitions, entrances, cross-fades) and `utils/SpringMotion.kt`
  (press feedback, elastic overscroll, spring pops, haptics). Everything checks `animationsEnabled()`.
  Entrances of list items use their own animators, because RecyclerView cancels `view.animate()` on
  item changes (the counters change every second).
- Settings: `root_preferences.xml` has one nested `PreferenceScreen` per group; `Settings` opens a group
  as its own `SettingsFragment` page (`onPreferenceStartScreen`). Setup code must expect every
  preference to be missing (it is only on its own page).
- `views/NestedScrollableHost.kt` lets horizontal rows (statistics chips) scroll inside the section pager.
- `views/SectionSwipeHost.kt` (src/neo) wraps the section pager: dead zone and angle check before a
  sideways swipe switches the section, so vertical scrolling with a slight drift stays in the section.
- `views/SlidingNavIndicator.kt` (src/neo) draws the highlight of the bottom bar itself (Material's own
  indicator is made transparent): it glides to a tapped item and follows the finger while the pages are
  swiped (`Main` feeds it the pager position).
- `views/BarChartView.kt` draws the statistics chart; `setData(..., animate = true)` lets the bars grow
  from the bottom one after another (used when the chart or the entry is switched). Both durations
  follow the setting Appearance → Animation speed (`Context.animationSpeedFactor()` in `utils/Animations.kt`).
- Help now: `utils/HelpFacts.kt` (topics, picked topics, fact pool; facts and source names in
  `res/values*/strings_help_facts.xml`, research notes outside the repository) and
  `utils/HelpCards.kt` (order and hidden cards, "Arrange cards" dialog with drag handles).
  Breathing: `utils/Breathing.kt` (rhythms, timing model `stateAt`, settings) and
  `views/BreathingView.kt` (ring or square, phase colors); the fragment drives it with a
  `Choreographer` frame loop while the exercise runs.
- `views/SlidingSelection.kt` lets the selection of a chip row or a `MaterialButtonToggleGroup` slide:
  the items become transparent and the row draws their shapes and the moving highlight as its
  background (statistics chips: style `Widget.Sobriety.StatisticsChip` without the surface layer).
- More motion helpers in `utils/Animations.kt`: `animateCountUp()` (numbers counting up),
  `slideInFrom()` (next / previous page, e.g. a month),
  `setGentleFloat()` (empty-state hints, only between onResume and onPause). Newly earned badges:
  `celebrateNewBadges()` in `utils/BadgeViews.kt` remembers seen badges in the setting `badges_seen`.
- Large screens: `CountersFragment` switches to a `GridLayoutManager` with `R.integer.counter_columns`
  (1 / 2 from `w600dp` / 3 from `w1240dp`, `src/neo/res`); other sections and screens cap their content at
  `@dimen/max_content_width` (no cap below `w840dp`, 720 dp above), the bottom bar at
  `bottom_nav_max_width`. `runStaggeredEnter()` and the elastic overscroll work with any layout manager.
- Haptics beyond simple feedback: `utils/Haptics.kt` (breathing vibration; envelope effects on API 36+,
  amplitude ramp below, preference `breath_vibration`).
- Privacy helpers: `utils/ScreenShareProtection.kt` marks every screen (and, via `AppLock.secureDialog`,
  every dialog with entry data) as sensitive content on API 35+ (preference `hide_on_screen_share`).
  Backups: `res/xml/data_extraction_rules.xml` (cloud backup only with client-side encryption) and
  `xml-v28/backup_rules.xml` (Android 9-11, includes with `requireFlags` `clientSideEncryption` or
  `deviceToDeviceTransfer`); `xml/backup_rules.xml` excludes everything on Android 8.x, which knows no
  such flags (a third attribute there would invalidate the file). The app lock PIN is always excluded.

## Home screen widget

`widget/StreakWidget.kt` (AppWidgetProvider) draws one entry per widget, in three sizes (`StreakWidget`, `StreakWidgetSmall`, `StreakWidgetWide`, `StreakWidgetCover` for flip phone cover screens with Samsung's extra meta-data, each its own provider in the manifest; `StreakWidget.Variant` says what each layout shows); which entry and which label
is stored per widget id in the preferences (`WidgetSettings`, keys `widget_<id>_…`).
`widget/StreakWidgetConfigure.kt` is the set-up screen the launcher opens. `CacheHandler.write()`
(`utils/Utils.kt`) calls `StreakWidget.updateAll()` after every save; Android also updates it every
30 minutes. Days and progress come from `currentAttemptElapsed()` / `streakProgressPerMille()` in
`utils/TimeFormat.kt`, the same helpers the neo cards use.

## Languages

Source strings are US English (`res/resources.properties`: `unqualifiedResLocale=en-US`); translations in
`values-de`, `-es`, `-pl`, `-uk`, `-ru` and `values-en-rGB` (only what differs). `generateLocaleConfig` builds
Android's per-app language list from the folders. `Settings.setUpLanguage`: Neo hides the
list and shows `app_language_system` (opens `ACTION_APP_LOCALE_SETTINGS` on API 33+, a hint on API 31-32); Classic shows
the list (`app_language_*` in `arrays.xml`) via `AppCompatDelegate.setApplicationLocales`, stored by AppCompat on old
versions (`AppLocalesMetadataHolderService`, autoStoreLocales). Durations are joined with
`joinDurationParts()` (`duration_list_*` strings). Rules, glossary and checker: `docs/TRANSLATING.md`,
`scripts/check_translations.py`.

## Backups: password-protected export and automatic local backups

- `shared/.../BackupCrypto.kt` (androidMain): encrypted file format, a JSON envelope
  `{"sobrietyNeoEncrypted":1, cipher, kdf, iterations, salt, iv, data}` with AES-256-GCM, PBKDF2-HMAC-SHA256
  (600,000 iterations for new files, 100,000 to 10,000,000 accepted), header as AAD. Tests in
  `shared/src/androidHostTest`. `CacheHandler.writeExport / readImportText / parseImport` use it.
- `utils/BackupDialogs.kt`: password dialogs (CharArray, autofill off, secured) and `runWithProgress`
  (background thread for the slow key derivation).
- `backup/AutoBackup.kt`: settings keys, inexact `setAndAllowWhileIdle` alarm (`AutoBackupReceiver`, goAsync),
  conditions (charging, screen off), the backup itself (Storage Access Framework tree URI, file names
  `sobriety-neo[-classic]-backup-<time>.json`, retention), the derived key wrapped by an AndroidKeyStore AES key
  (no user authentication, so it works at night). State and secret live in the preference files
  `auto_backup_state` / `auto_backup_secret`, both excluded from Android backups. Timing is the pure
  `shared/.../AutoBackupSchedule.kt` (due with a 3 hour tolerance, night window over midnight), tested in
  commonTest. `SystemEventsReceiver` sets the alarm again after a reboot or clock change.
- `notifications/BackupNotification.kt`: two optional silent notifications (made / missing).
  `AutoBackup.checkMissed` has its own alarm at `AutoBackupSchedule.missedAt` (end of the night window);
  call `AutoBackup.onSettingsChanged` after a change of the settings, so nothing older is reported.

## Wait timer notification

`notifications/WaitTimerNotification.kt`: while the 15 minute timer of `HelpNowFragment` runs, an ongoing
notification (channel `wait_timer`, silent) with a count-down chronometer and neutral text. It uses the
platform `Notification.Builder` (the bundled androidx.core is too old) and asks for promotion to a Live
Update on API 36+ (`setRequestPromotedOngoing`, permission `POST_PROMOTED_NOTIFICATIONS`; no short
critical text, so the status bar chip shows the countdown). The timer itself is shared through
`utils/WaitTimerStore.kt`, so the help section and the own "Help now" screen (which the notification opens)
show and stop the same timer. `setTimeoutAfter` removes it at the end; the fragment cancels it when the
timer is stopped or found finished. Preference `wait_timer_notification`; never asks for the
notification permission itself.

## Milestone notifications

`notifications/MilestoneNotifier.kt` (opt-in, preference `milestone_notifications`): one inexact
`AlarmManager` alarm at the earliest next milestone of all running entries. `MilestoneAlarmReceiver`
runs `check()` (announces milestones reached since the last check, max. 7 days back, once per
attempt via hashed keys in the preferences) and sets the next alarm. `SystemEventsReceiver` (boot,
app update, time / time zone change), `SobrietyApp.onCreate` and `CacheHandler.write()` call it
again. The pure logic is `Addiction.milestonesReachedBetween()` in the shared module (tested).
The channel is silent (`IMPORTANCE_LOW`).

## App lock

`utils/AppLock.kt` (opt-in, preference `app_lock_enabled`): PIN hash (PBKDF2, salt, algorithm,
failed tries) in the private preferences file `app_lock`. `SobrietyApp` passes every activity's
created / started / stopped / resumed events to it: FLAG_SECURE while the lock is on, and the
`LockScreen` activity is started on top when the app is locked (new process, or longer in the
background than `app_lock_timeout`). Rotations are not counted as "background".

## The one-second timer

Counters must update every second but only while visible. `Main` and `Summary` each own a `Handler` that
runs in `onResume` and stops in `onPause`. `Main` also starts waiting (`Future`) addictions in that timer
(`Addiction.activateIfDue`). The card adapter redraws only the counter text (payload `PAYLOAD_TICK`).

## Tests and builds

- Unit tests: `./gradlew :shared:testAndroidHostTest`
- Debug APK: `./gradlew :app:assembleDebug` (needs the Android SDK)
- GitHub Actions (`.github/workflows/ci.yml`) does both on every push; releases are published by hand.

## Where to start for common changes

- A new field on an addiction: add it to `Addiction`, append an element in `AddictionSerializer` (do not renumber
  existing ones), give it a default in `deserialize` so old files still load.
- A new setting: `res/xml/root_preferences.xml` + a getter in `utils/PreferenceUtils.kt`.
- A new screen: new activity + layout, register it in `AndroidManifest.xml`, open it with
  `EXTRA_ADDICTION_POSITION`, and use `loadAddictionFromIntent()` in `onCreate`.
