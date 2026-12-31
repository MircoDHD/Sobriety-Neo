# Release history

**English** | [Deutsch](RELEASE-HISTORY.de.md)

What earlier versions of Sobriety Neo brought, in short. The newest version is described in the
[README](../README.md#whats-new-and-fixed); the full list with technical details is in
[CHANGELOG-FORK.md](../CHANGELOG-FORK.md).

## v12.2.0: help that fits you, a new breathing exercise and tidier cards
- **Good to know.** Help now starts with short, encouraging facts about what gets better after
  quitting, with a source for each. Pick your topics (smoking, alcohol, cannabis, cocaine,
  gambling, porn, gaming and more); many facts are concrete milestones, like nicotine receptors
  back to normal after 6 to 12 weeks.
- **Your own Help now.** Drag the cards into your own order and hide the ones you do not use.
- **New breathing exercise.** Five rhythms (Calm, Even, 4-7-8, Box, Sigh), shown as a ring or a
  square whose colour changes with each phase; 1 to 5 minutes.
- **Tidier counter cards.** Your savings in their own band, all actions with names under "More",
  and one action of your choice as quick access on the card.
- **Smoother motion.** A gliding bottom bar, growing chart bars, numbers that count up and more;
  the speed can be set in the settings.
- **More natural German.** All German texts now read like everyday German.

**Fixed in v12.2.0**
- The time on a card no longer breaks between a number and its unit ("6 hours" stays together).

## v12.1.0: your language, password-protected backups and automatic backups
- **Seven languages.** English (US and UK), German, Spanish, Polish, Ukrainian and Russian,
  including all help texts and tutorials. Sobriety Neo uses the phone's language; on Android 13
  and newer you can pick another one for the app alone (Settings → Appearance). Sobriety Neo
  Classic has its own language list in Settings → Appearance.
- **Password-protected export.** Your backup file can be encrypted with your own password, so it
  stays private wherever you keep it.
- **Automatic backups** into a folder you choose, by default at night, while charging and with the
  screen off. All of it can be changed in the settings.

**Fixed in v12.1.0**
- Sobriety Neo no longer switches sections by accident while you scroll up or down.
- Durations read naturally in every language, and some help texts were corrected.

## v12.0.0: help in hard moments, daily check-in, craving log and a new main screen
- **Help now.** For a moment of strong craving: a 15 minute timer (also in the notifications),
  a slow breathing exercise you can feel as a gentle vibration, your own reasons for quitting and
  ideas for something else to do.
- **Daily check-in** with your mood and a short note, **craving log** (when, how strong, what
  triggered it) and **badges** for what you achieved.
- **New main screen** (Sobriety Neo): sections for counters, check-in, help, cravings and progress,
  a modern Material 3 look with smooth animations, and settings in groups.
- **Turn off what you do not need** (Settings → Features).
- **Built for Android 17:** tablets and foldables, Material You widgets, language per app, the app
  hidden while you share your screen, and Android backups only when they are encrypted.
- Sobriety Neo now needs Android 12 or newer; Sobriety Neo Classic runs from Android 8.0.

## v11.1.0: relapses at any time, widgets, notifications and an app lock
- **Log a relapse at the moment it happened.** "When did it happen?" is "Now" unless you pick
  another day and time. A relapse you forgot to log is added to your history without touching your
  current streak.
- **Correct your history.** In the timeline, tap an attempt to change the time of a relapse, delete
  a relapse, or change when you started. The + button adds a past relapse.
- **Home screen widget.** Your streak in days on the home screen, with a bar towards the next
  milestone, in several sizes, including one for the outer screen of flip phones. It shows no name unless you want it to, or a label of your own.
- **App lock.** Protect the app with a PIN or your fingerprint. It is also hidden in the list of
  recent apps while the lock is on.
- **Milestone notifications.** Turn them on in the settings and get a short message when an entry
  reaches a milestone. The lock screen does not show the name.
- **Tutorials.** Short guided tours, one topic at a time. Skip them, or open them later in the settings.
- **Your streak, your way.** Show it as "45 days", "6 weeks 3 days" or "1083 hours" instead of
  years, months and weeks (display options of each entry).

## v11.0.0: the new look
- **New main screen.** Cards with a progress ring that fills up towards your next milestone, the
  number of days inside, and the money and time you saved.
- **Tabs.** Swipe between tabs you set up yourself. A tab can be filled automatically (for example
  "high priority" or "running") or by hand, or both. An "All" tab shows everything and can be
  hidden. Cards can be sorted by priority, streak or name.
- **Display options per entry.** Show the counter, a countdown to the next milestone, or both.
  Choose how exact the time is shown (for example only years, or hours and minutes without
  seconds); the time is still tracked exactly. In the new look you can also hide card buttons you do
  not need (the relapse button always stays).
- **Statistics.** Choose "All" or one entry; tiles with the key numbers in short form ("3 mo 2 w")
  and one chart at a time: relapses per month or the length of your attempts.
- **Savings in your current streak.** Cards and the Savings screen show what you saved in total and
  since your last relapse, for example the time you got back with "8 hours per week".
- **Default milestones.** New entries get 1 day, 1 week, 1, 3 and 6 months, and 1, 2 and 5 years.
  The set can be changed or turned off in the settings, and removed from any entry.
- **Savings:** time is now a category like money, and the name is optional for money and time.
- **True black (AMOLED)** dark theme.
- **Detailed explanation of every setting** behind the ⓘ button on the settings screen.
- **Two variants:** Sobriety Neo (new look) and Sobriety Neo Classic (original look).

## v10.2.0 (preview)
- **Savings that add up.** Every saving now has a category (money or other) and a period (per day,
  week or month). The app calculates what you have saved, in total and in the current month.
  Money and time saved are shown directly on the main screen next to the counter.
- **Honest totals after a relapse.** When you log a relapse you can optionally enter how much money
  and time you spent. Both are subtracted from your savings.
- **Explanations everywhere.** Every screen has an ⓘ button that explains what it does.
- **Optional diagnostics.** An anonymous log that helps to find problems, off by default
  (see [Diagnostics](../README.md#diagnostics-optional)).
- **No background activity.** The counters are calculated from the saved times. The app only
  updates the display while it is open and does nothing in the background.

## v10.1.0: what was fixed

The first version of the fork focused on reliability.

**Counter and time calculation**
- **The counter showed one day too many.** After a relapse in the evening, the counter jumped to
  "1 day" at midnight even though only a few hours had passed. Days, hours and minutes now come from
  a single calculation, which also stays correct when the clocks change for daylight saving time.
- The day progress bar could go above 100% for some start dates.
- Milestones now use the same calendar months as the counter, can no longer go above 100%, and keep
  their progress when tracking is stopped.
- Entries scheduled to start in the future now start reliably, even if the app was closed.

**Crashes and data safety**
- The app no longer crashes on every start when the setting "Number of Relapses" is left empty.
- Data is now saved atomically, so it can no longer be lost or corrupted if the app is closed while
  saving. A damaged data file no longer prevents the app from starting; it is kept as a copy and you
  are notified.
- A broken or empty import file no longer crashes the app. Exporting over an existing file no longer
  leaves old content behind.
- Detail screens (summary, timeline, notes, savings, milestones) no longer crash after Android has
  closed the app in the background.
- Entering an amount with a decimal comma ("4,50") or a very large milestone number no longer crashes
  the app.
- The summary screen no longer keeps counting for stopped entries and no longer crashes right after a
  relapse.

**Performance**
- Every card used to start its own timer that never stopped, which drained memory and battery. There
  is now a single timer per screen that only runs while the screen is visible.

**For developers**
- Detailed comments for all Kotlin files, the build files and the manifest.
- Two product flavors (`neo` and `classic`) that share the data model, the detail screens and all
  logic; see [ARCHITECTURE.md](../ARCHITECTURE.md).
- Unit tests for the time calculation and the data model.
- An architecture overview: [ARCHITECTURE.md](../ARCHITECTURE.md).
- Automatic checks: every push runs the tests and builds the app. Releases are published by hand.
