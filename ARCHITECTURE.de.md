# Architektur

[English](ARCHITECTURE.md) | **Deutsch**

Ein kurzer Überblick über den Code für alle, die ihn lesen, korrigieren oder erweitern möchten.
Alle für Nutzer sichtbaren Texte stehen auf Englisch in `app/src/main/res/values/strings.xml`.

## Module

| Modul | Enthält | Abhängig von Android? |
|---|---|---|
| `shared/` (Kotlin Multiplatform) | Datenmodell, Zeitberechnung, JSON-Konvertierung, Unit-Tests | nur `androidMain` (`CacheHandler.kt`, `HabitFile.kt`, `BackupCrypto.kt`) |
| `app/` | alle Bildschirme (Activities), Listen-Adapter, Layouts, Einstellungen | ja |

Die iOS-Portierung im Upstream-Projekt nutzt `shared/` mit. Alles, was kein Android braucht, gehört dorthin.

## Zwei Oberflächen-Varianten (Product Flavors)

Das App-Modul hat zwei Flavors (siehe `app/build.gradle.kts`):

| Flavor | App | Eigener Code | App-ID |
|---|---|---|---|
| `neo` | Sobriety Neo (neues Aussehen, Haupt-App) | `app/src/neo` | `io.github.mircodhd.sobrietyneo` |
| `classic` | Sobriety Neo Classic (ursprüngliches Aussehen) | `app/src/classic` | `...sobrietyneo.classic` |

- Jeder Flavor hat eine eigene `activities/Main.kt` (gleicher Klassenname, sodass das Manifest und alle
  anderen Bildschirme unverändert funktionieren) und eigene Layouts für den Hauptbildschirm.
- Alles andere (Detailbildschirme, Einstellungen, Statistik, Dialoge, Daten) liegt in `app/src/main`.
- Die Liste der Tracker liegt in `utils/Trackers.kt`; beide `Main`-Klassen stellen sie als
  `Main.addictions` bereit.
- `BuildConfig.NEW_UI` ist bei `neo` true. Die Einstellungen nutzen das, um Optionen auszublenden, die
  es nur im neuen Aussehen gibt (Tabs, Sortierung, Design mit echtem Schwarz).
- Nur neue Oberfläche: Tabs werden von `src/neo/.../utils/TabStore.kt` gespeichert (JSON in den
  Einstellungen), Karten werden von `src/neo/.../TrackerCardAdapter.kt` gezeichnet
  (Ersparnis-Band aus `savingsBand()` in `utils/SavingsFormat.kt`, Popup-Menü „Mehr“,
  Schnellzugriff-Chip aus `DisplaySettings.quickAction`), Tabs werden in `activities/Tabs.kt`
  bearbeitet.

Gemeinsame Ergänzungen von Sobriety Neo im Datenmodell (gemeinsames Modul):
`SavingsCalculator.kt` (Kategorien und Summen der Ersparnisse, Rückfallkosten), `DisplaySettings.kt`
(Genauigkeit pro Tracker, Modus Zähler/Countdown, ausgeblendete Schaltflächen), `Statistics.kt`,
`HistoryEdit.kt` (Rückfall zu einem gewählten Zeitpunkt, Verschieben / Löschen vergangener Rückfälle,
Ändern des ersten Starts).

## Daten

Die Einträge sind eine `List<Addiction>`, die als eine einzige JSON-Datei `Sobriety.cache` im privaten
App-Speicher abgelegt wird. Gesunde Gewohnheiten sind ein eigenes Modul mit eigener Datei, siehe
[Gesunde Gewohnheiten](#gesunde-gewohnheiten).

- `Addiction` (`shared/.../Addiction.kt`): Name, Status (Ongoing / Stopped / Future), `history`,
  Priorität, Notizen, Ersparnisse, Meilensteine.
- `history` ist eine `LinkedHashMap<Long, Long>`: Beginn des Versuchs (Epoch-ms) -> Ende des Versuchs
  (Epoch-ms, `0`, solange der Versuch läuft). Der **letzte Eintrag ist der aktuelle Versuch**; sein
  Schlüssel ist der „letzte Rückfall“.
- Ein **Rückfall** ist die Grenze zwischen zwei aneinanderstoßenden Versuchen (Ende von Versuch i =
  Beginn von Versuch i + 1). Eine Lücke zwischen zwei Versuchen bedeutet „gestoppt“ und „später wieder
  gestartet“; dieser Neustart ist kein Rückfall.
- **Das Bearbeiten des Verlaufs** läuft nur über `HistoryEdit.kt` (`relapseAt`, `moveRelapse`,
  `deleteRelapse`, `moveFirstStart`). Diese Funktionen erhalten `nowMillis` als Parameter, prüfen zuerst
  alles, geben ein `HistoryEditResult` zurück und ändern nichts, solange es nicht `OK` ist. Sie bauen die
  Map in zeitlicher Reihenfolge neu auf und verschieben oder löschen die `relapseCosts`, die zu einem
  Rückfall gehören (Zuordnung innerhalb von 2 Sekunden, weil ältere Versionen die Kosten einige
  Millisekunden versetzt gespeichert haben). Die Seite der Oberfläche ist `utils/HistoryEditUi.kt`
  (Datums- + Zeitauswahl, Fehlertexte), das Rückfall-Sheet in `utils/TrackerDialogs.kt` und
  `activities/Timeline.kt`.
- **Gründe und Verlangen** (Sobriety Neo): `Addiction.reasons` (Liste von Strings) und
  `Addiction.cravings` (`Craving(timeMillis, intensity 1-10, trigger, note)`, nach Zeit sortiert
  gehalten; Hilfsfunktionen `logCraving`, `deleteCraving`, `cravingSummary` in `Cravings.kt`). Verlangen
  berühren den Verlauf nicht.
- **Täglicher Check-in** (`CheckIns.kt`): `Addiction.moods` (`LocalDate` -> Stimmung 1-5) zusammen mit
  den vorhandenen `dailyNotes`; `checkInSummary(today)` liefert den 7-Tage-Durchschnitt und die Serie.
  Die optionale Erinnerung ist `app/.../notifications/CheckInReminder.kt` (ein Alarm mit einem
  15-Minuten-Fenster, neu geplant durch `SystemEventsReceiver`). Android kann ihn zu früh oder zu spät
  zustellen: `reminderSearchStart` (`ReminderTiming.kt`) sorgt dafür, dass sie weder doppelt noch gar
  nicht kommt.
- **Abzeichen** (`Badges.kt`): `Addiction.badges(now, timeZone)` ermittelt jedes Mal alle `BadgeId`s
  aus dem Verlauf, den Verlangen, den Gründen und den Notizen; nichts wird gespeichert. Zeit-Abzeichen
  nutzen dieselbe Kalenderarithmetik wie der Zähler und zählen den bisher längsten Versuch.
- `AddictionSerializer`: handgeschriebenes JSON-Format. Er liest auch die Schlüssel älterer
  App-Versionen (`last_relapse`, `is_stopped`). **Vorhandene Schlüssel nicht ändern**, bestehende
  Nutzerdateien hängen davon ab.
- `CacheHandler` (`shared/androidMain`): Laden / Speichern (atomar) und Export / Import über die
  Dateiauswahl.

## Gesunde Gewohnheiten

Eigenes Datenmodul; `Sobriety.cache` und `AddictionSerializer` wissen nichts davon.

- **Datei:** `Habits.json` (`shared/androidMain/HabitFile.kt`, atomar wie `CacheHandler`; eine beschädigte
  Datei bleibt als `Habits.json.corrupt` erhalten). `utils/HabitStore.kt` hält die Daten für alle
  Bildschirme; `update { }` ändert, speichert und plant die nächste Erinnerung. Alle Datenklassen sind
  unveränderlich.
- **Modell** (`shared/commonMain/Habit.kt`): `HabitData` -> `Habit` (Zeitplan, Ziel, `days`, `ratings`).
  Schlüssel nur anhängen, immer mit Standardwert; unbekannte Schlüssel und Enum-Werte werden toleriert.
- **Verweise über IDs:** Einträge haben in der Hauptdatei keine ID, nur einen eindeutigen Namen.
  `HabitData.entries` (`EntryRef`) ordnet einer ID den Namen zu; Gewohnheiten und Bewertungen speichern nur
  die ID. Code, der einen Eintrag löscht, muss `HabitStore.forgetEntry(name)` aufrufen; Code, der einen
  umbenennt, muss den Namen in dessen `EntryRef` ändern.
- `HabitEdit.kt`: alle Änderungen, Reparatur (`normalized`) und Import (`withImported`: gleiche ID =
  ergänzen, nie überschreiben; IDs werden über die Namen übersetzt, die die Einträge beim Import bekommen).
- `HabitStats.kt`: fällige Tage, Stärke (exponentielle Glättung), Streak, nächste Erinnerung.
- **Bewertungen:** Eine Gewohnheit ist nicht mit Einträgen verknüpft. `showRateHabitDialog`
  (`utils/HabitUi.kt`) fragt für jeden laufenden Eintrag und speichert mit `HabitData.withRatings`: eine
  Antwort pro Eintrag und Tag, oder aus der Soforthilfe jedes Mal eine neue (`inCraving`). `NO_CRAVING`
  zählt nie für oder gegen eine Gewohnheit.
- `HabitInsights.kt`: Bewertungen, Stimmung, Rückfälle. Reine Zählwerte mit Mindestmengen (`MIN_*`); ein Tag
  ganz ohne Markierung ist unbekannt, nicht „nicht erledigt“.
- **Oberfläche:** `fragments/HabitsCard.kt` (Bereich „Check-in“), die Activities `Habits`, `HabitDetail`,
  `HabitEdit`, die Karte im `HelpNowFragment`, gemeinsame Teile in `utils/HabitUi.kt`.
- **„Heute“:** immer `Context.currentHabitDay()` (`HabitStore.kt`), nie der Kalendertag: Der Tag kann auf Wunsch
  bis zu 3 Stunden nach Mitternacht enden (`habitDay` in `HabitStats.kt`, Einstellung `habit_day_end`).
- **Zeichen:** `drawable/habit_toggle.xml` (animiertes Kreuz / Haken) ist der Button des Kästchens in der App
  (`item_habit_row.xml`) und ab Android 12 im Widget (`layout-v31/widget_habit_row.xml`); ältere Versionen
  bekommen Bilder (`habit_mark_*`). `showHabitRows()` aktualisiert Zeilen an Ort und Stelle, damit sie sich
  animieren lassen.
- **Erinnerungen:** `notifications/HabitReminder.kt`, ein Alarm für die nächste Erinnerung aller Gewohnheiten
  (Zeitplanung wie bei der Check-in-Erinnerung).
- **Widget:** `widget/HabitsWidget.kt`: eine Liste. Ab Android 12 werden die Zeilen zusammen mit dem Rest
  geschickt (`RemoteCollectionItems`; dort kein `notifyAppWidgetViewDataChanged` aufrufen, das brachte den
  alten Titel und Stand zurück), davor kommen sie aus `HabitsWidgetService`. Tipps gehen an `HabitsWidgetReceiver` und enthalten den gewünschten Zustand und den angezeigten Tag. Neu gezeichnet von
  `HabitStore.update` und von einem Alarm zu Beginn eines neuen Tages.
- **Backup:** `shared/.../BackupBundle.kt` fügt die Dateien zu einem Export zusammen
  (`{"sobrietyNeoBackup":1,"entries":[...],"habits":{...}}`); ohne Gewohnheiten bleibt es die einfache Liste.
  Ein neues Modul mit eigener Datei ergänzt dort und in `AutoBackup.backupContent` einen Abschnitt.
- Tests: `HabitsTest.kt`.

## Zeit

- `ElapsedTime.between(start, end)` ist die **einzige** Stelle, die zwei Zeitstempel in
  Jahre / Monate / Wochen / Tage / Stunden / Minuten / Sekunden umrechnet. Nutze sie für alles, was der
  Nutzer als laufenden Zähler sieht. Sie verwendet Kalenderarithmetik in der Zeitzone des Geräts.
- `unitValuesUpTo(start, end, largestUnit)` (`DisplaySettings.kt`) teilt eine Zeit mit einer gewählten
  größten Einheit auf („45 Tage“, „1083 Stunden“); mit YEARS ist sie genau `ElapsedTime.unitValues()`.
- `convertRangeToString` / `convertRangeToPercentList` (`app/.../utils/Utils.kt`) formatieren ihr
  Ergebnis als Text und als Fortschrittsbalken.
- `convertSecondsToString` ist nur für *Zeitdauern ohne Datum* (Durchschnittswerte) gedacht und nutzt
  ungefähre Monatslängen.
- `Addiction.milestoneGoalMillis` berechnet die Daten der Meilensteine mit derselben Kalenderarithmetik.

## Bildschirme (`app/.../activities`)

| Activity | Zweck |
|---|---|
| `Main` | Liste der Einträge; besitzt die statische Liste `Main.addictions` und den Sekunden-Timer |
| `Create` | neuer Eintrag (Name, Start, Priorität) |
| `Summary` | die Zeit pro Einheit (`utils/SummaryStyle.kt`: Balken, schmale Balken, Ringe, Zahlen, aus), Ersparnisse (`utils/SavingsOverview.kt`) und nach dem ersten Rückfall `StatisticsFragment.forEntry` |
| `Timeline` | Liste aller Versuche; Tippen auf einen Versuch verschiebt / löscht seinen Rückfall, + fügt einen vergangenen Rückfall hinzu |
| `DailyNotes`, `Savings`, `Milestones` | das „Mehr“-Menü einer Karte |
| `Settings` | Einstellungen, Export / Import, öffnet die Anleitungen |
| `Main` (neo) | Bereiche in einem ViewPager2 mit einer BottomNavigationView (`Main.Section`): `CountersFragment` (neo, Karten + Filterauswahl + Sekunden-Timer), `CheckInFragment`, `HelpNowFragment`, `CravingsFragment`, `StatisticsFragment` (mit Abzeichen); Bereiche ausgeschalteter Funktionen (`utils/Features.kt`) werden weggelassen |
| `HelpNow` | „Soforthilfe“ bei starkem Verlangen: 15-Minuten-Timer, Atmen, Gründe, Ideen, Verlangen erfassen; für einen Eintrag oder alle |
| `Cravings` | Verlangen-Protokoll eines Eintrags mit Zusammenfassung; Sheet und Gründe-Dialog in `utils/CravingDialogs.kt` |
| `Badges` | Abzeichen eines Eintrags; geöffnet über das Menü der Übersicht (`menu_summary.xml`) zusammen mit dem Verlangen-Protokoll und den Gründen |
| `Tutorial` | modulare Anleitungen (Themenliste + Seiten); Inhalt in `utils/TutorialContent.kt`, Flags in `utils/TutorialPrefs.kt`; wird von beiden `Main` einmal beim ersten Start geöffnet |

Detailbildschirme erhalten nur die **Position** des Eintrags in `Main.addictions`
(`EXTRA_ADDICTION_POSITION`) und holen sich das Objekt mit `loadAddictionFromIntent()`, das die Daten
auch neu von der Festplatte lädt, falls Android den Prozess beendet hat.

## Funktionsschalter und Fragmente

- `utils/Features.kt`: `Feature`-Gruppen (Ersparnisse, Meilensteine, Check-in, Soforthilfe, Verlangen,
  Statistik, Abzeichen) mit `Context.isFeatureOn()`. Standardmäßig an; das Ausschalten blendet nur die
  Oberfläche aus und stoppt die zugehörigen Benachrichtigungen (`MilestoneNotifier.isEnabled`,
  `CheckInReminder.isEnabled` prüfen das). Schaltflächen der Karten werden in
  `TrackerCardAdapter.featureOf` den Funktionen zugeordnet; Abzeichen in `visibleBadges()`.
- `fragments/` (src/main): `HelpNowFragment`, `CravingsFragment` (mit einer Eintragsauswahl, wenn es als
  Bereich genutzt wird, siehe `utils/EntrySelection.kt`), `StatisticsFragment` (`showBadges` für den
  Bereich „Fortschritt“), `CheckInFragment`. Die Activities `HelpNow`, `Cravings`, `Statistics` dienen
  nur als Hülle dafür.
- Aussehen der neuen Oberfläche: `Theme.Sobriety.Neo` (Material 3, `res/values*/themes_neo.xml`,
  `colors_neo.xml`), gewählt in `applyThemes()`; Classic behält `Theme.Sobriety`. Gemeinsame Layouts
  nutzen Theme-Attribute für Schaltflächenstile (`?attr/materialButtonOutlinedStyle`,
  `?attr/borderlessButtonStyle`).
- Bewegung: `utils/Animations.kt` (Übergänge, Einblendungen, Überblendungen) und `utils/SpringMotion.kt`
  (Feedback beim Drücken, elastisches Overscroll, federnde Effekte, Haptik). Alles prüft
  `animationsEnabled()`. Einblendungen von Listeneinträgen nutzen eigene Animatoren, weil RecyclerView
  `view.animate()` bei Änderungen an Einträgen abbricht (die Zähler ändern sich jede Sekunde).
- Einstellungen: `root_preferences.xml` hat einen verschachtelten `PreferenceScreen` pro Gruppe;
  `Settings` öffnet eine Gruppe als eigene `SettingsFragment`-Seite (`onPreferenceStartScreen`).
  Einrichtungscode muss damit rechnen, dass jede Einstellung fehlt (sie ist nur auf ihrer eigenen Seite
  vorhanden).
- `views/NestedScrollableHost.kt` lässt horizontale Reihen (Statistik-Chips) innerhalb des
  Bereichs-Pagers scrollen.
- `views/SectionSwipeHost.kt` (src/neo) umschließt den Bereichs-Pager: Totzone und Winkelprüfung, bevor
  eine seitliche Wischgeste den Bereich wechselt, sodass vertikales Scrollen mit leichter Abweichung im
  Bereich bleibt.
- `views/SlidingNavIndicator.kt` (src/neo) zeichnet die Markierung der unteren Leiste selbst (Materials
  eigene Markierung wird durchsichtig): Sie gleitet zum angetippten Eintrag und folgt beim Wischen
  zwischen den Seiten dem Finger (`Main` gibt ihr die Position des Pagers).
- `views/BarChartView.kt` zeichnet das Statistik-Diagramm; `setData(..., animate = true)` lässt die
  Balken nacheinander von unten hochwachsen (beim Wechsel des Diagramms oder des Eintrags). Beide
  Dauern folgen der Einstellung Darstellung → Animationsgeschwindigkeit
  (`Context.animationSpeedFactor()` in `utils/Animations.kt`).
- Hilfe: `utils/HelpFacts.kt` (Themen, gewählte Themen, Fakten-Pool; Fakten und Quellennamen in
  `res/values*/strings_help_facts.xml`, Recherche-Notizen außerhalb des Repositorys) und
  `utils/HelpCards.kt` (Reihenfolge und ausgeblendete Karten, Dialog „Karten anordnen“ mit
  Ziehgriffen). Atmen: `utils/Breathing.kt` (Rhythmen, Zeitmodell `stateAt`, Einstellungen) und
  `views/BreathingView.kt` (Ring oder Quadrat, Phasenfarben); das Fragment treibt sie mit einer
  `Choreographer`-Bildschleife an, solange die Übung läuft.
- `views/SlidingSelection.kt` lässt die Auswahl einer Chip-Reihe oder einer
  `MaterialButtonToggleGroup` gleiten: Die Einträge werden durchsichtig, und die Reihe zeichnet
  deren Formen und die wandernde Markierung als ihren Hintergrund (Statistik-Chips: Stil
  `Widget.Sobriety.StatisticsChip` ohne Surface-Ebene).
- Weitere Bewegungs-Helfer in `utils/Animations.kt`: `animateCountUp()` (hochzählende Zahlen), `slideInFrom()` (nächste / vorige Seite, z. B. ein Monat),
  `setGentleFloat()` (Hinweise auf leeren Seiten, nur zwischen onResume und onPause). Neu erreichte
  Abzeichen: `celebrateNewBadges()` in `utils/BadgeViews.kt` merkt sich gesehene Abzeichen in der
  Einstellung `badges_seen`.
- Große Bildschirme: `CountersFragment` wechselt zu einem `GridLayoutManager` mit
  `R.integer.counter_columns` (1 / 2 ab `w600dp` / 3 ab `w1240dp`, `src/neo/res`); andere Bereiche und
  Bildschirme begrenzen ihren Inhalt auf `@dimen/max_content_width` (keine Begrenzung unter `w840dp`,
  720 dp darüber), die untere Leiste auf `bottom_nav_max_width`. `runStaggeredEnter()` und das
  elastische Overscroll funktionieren mit jedem Layout-Manager.
- Haptik über einfaches Feedback hinaus: `utils/Haptics.kt` (Atem-Vibration; Hüllkurven-Effekte ab
  API 36, Amplitudenrampe darunter, Einstellung `breath_vibration`).
- Datenschutz-Hilfen: `utils/ScreenShareProtection.kt` markiert ab API 35 jeden Bildschirm (und über
  `AppLock.secureDialog` jeden Dialog mit Eintragsdaten) als sensiblen Inhalt (Einstellung
  `hide_on_screen_share`). Sicherungen: `res/xml/data_extraction_rules.xml` (Cloud-Sicherung nur mit
  clientseitiger Verschlüsselung) und `xml-v28/backup_rules.xml` (Android 9–11, Includes mit
  `requireFlags` `clientSideEncryption` oder `deviceToDeviceTransfer`); `xml/backup_rules.xml` schließt
  unter Android 8.x alles aus, da es solche Flags nicht kennt (ein drittes Attribut würde die Datei dort
  ungültig machen). Die PIN der App-Sperre ist immer ausgeschlossen.

## Startbildschirm-Widget

`widget/StreakWidget.kt` (AppWidgetProvider) zeichnet einen Eintrag pro Widget, in mehreren Größen
(`StreakWidget`, `StreakWidgetSmall`, `StreakWidgetWide`, `StreakWidgetCover` für das Außendisplay von
Klapp-Smartphones mit Samsungs zusätzlichen Metadaten, jeweils ein eigener Provider im Manifest;
`StreakWidget.Variant` legt fest, was jedes Layout zeigt); welcher Eintrag und welche Beschriftung
angezeigt werden, wird pro Widget-ID in den Einstellungen gespeichert (`WidgetSettings`, Schlüssel
`widget_<id>_…`). `widget/StreakWidgetConfigure.kt` ist der Einrichtungsbildschirm, den der Launcher
öffnet. `CacheHandler.write()` (`utils/Utils.kt`) ruft nach jedem Speichern `StreakWidget.updateAll()`
auf; Android aktualisiert es zusätzlich alle 30 Minuten. Tage und Fortschritt stammen aus
`currentAttemptElapsed()` / `streakProgressPerMille()` in `utils/TimeFormat.kt`, denselben Hilfsfunktionen,
die auch die Neo-Karten nutzen.

## Sprachen

Die Quelltexte sind US-Englisch (`res/resources.properties`: `unqualifiedResLocale=en-US`);
Übersetzungen liegen in `values-de`, `-es`, `-pl`, `-uk`, `-ru` und `values-en-rGB` (nur Abweichungen).
`generateLocaleConfig` erstellt aus den Ordnern die Sprachliste pro App für Android.
`Settings.setUpLanguage`: Neo blendet die Liste aus und zeigt `app_language_system` (öffnet ab API 33
`ACTION_APP_LOCALE_SETTINGS`, unter API 31–32 einen Hinweis); Classic zeigt die Liste (`app_language_*`
in `arrays.xml`) über `AppCompatDelegate.setApplicationLocales`, auf alten Versionen von AppCompat
gespeichert (`AppLocalesMetadataHolderService`, autoStoreLocales). Zeitdauern werden mit
`joinDurationParts()` verbunden (Strings `duration_list_*`). Regeln, Glossar und Prüfskript:
`docs/TRANSLATING.md`, `scripts/check_translations.py`.

## Sicherungen: passwortgeschützter Export und automatische lokale Sicherungen

- `shared/.../BackupCrypto.kt` (androidMain): verschlüsseltes Dateiformat, eine JSON-Hülle
  `{"sobrietyNeoEncrypted":1, cipher, kdf, iterations, salt, iv, data}` mit AES-256-GCM,
  PBKDF2-HMAC-SHA256 (600.000 Iterationen für neue Dateien, 100.000 bis 10.000.000 werden akzeptiert),
  Header als AAD. Tests in `shared/src/androidHostTest`. `CacheHandler.writeExport / readImportText /
  parseImport` nutzen es.
- `utils/BackupDialogs.kt`: Passwortdialoge (CharArray, Autofill aus, geschützt) und `runWithProgress`
  (Hintergrund-Thread für die langsame Schlüsselableitung).
- `backup/AutoBackup.kt`: Einstellungsschlüssel, ungenauer `setAndAllowWhileIdle`-Alarm
  (`AutoBackupReceiver`, goAsync), Bedingungen (Laden, Bildschirm aus), die Sicherung selbst (Tree-URI
  des Storage Access Framework, Dateinamen `sobriety-neo[-classic]-backup-<time>.json`, Aufbewahrung),
  der abgeleitete Schlüssel, umschlossen von einem AES-Schlüssel im AndroidKeyStore (ohne
  Nutzer-Authentifizierung, damit es nachts funktioniert). Zustand und Geheimnis liegen in den
  Einstellungsdateien `auto_backup_state` / `auto_backup_secret`, beide von Android-Sicherungen
  ausgenommen. Die Zeitplanung ist die reine Logik in `shared/.../AutoBackupSchedule.kt` (fällig mit
  3 Stunden Toleranz, Nachtfenster über Mitternacht), getestet in commonTest. `SystemEventsReceiver`
  setzt den Alarm nach einem Neustart oder einer Uhrzeitänderung erneut.
- `notifications/BackupNotification.kt`: zwei optionale lautlose Benachrichtigungen (erstellt / fehlt).
  `AutoBackup.checkMissed` hat einen eigenen Alarm bei `AutoBackupSchedule.missedAt` (Ende des
  Nachtfensters); nach einer Änderung der Einstellungen `AutoBackup.onSettingsChanged` aufrufen, damit
  nichts Älteres gemeldet wird.

## Benachrichtigung des Warte-Timers

`notifications/WaitTimerNotification.kt`: Während der 15-Minuten-Timer von `HelpNowFragment` läuft, eine
laufende Benachrichtigung (Kanal `wait_timer`, stumm) mit einem rückwärts zählenden Chronometer und
neutralem Text. Sie nutzt den `Notification.Builder` der Plattform (das mitgelieferte androidx.core ist
zu alt) und beantragt ab API 36 die Hochstufung zum Live-Update (`setRequestPromotedOngoing`,
Berechtigung `POST_PROMOTED_NOTIFICATIONS`; kein kurzer kritischer Text, damit der Chip in der
Statusleiste den Countdown zeigt). Der Timer selbst wird über `utils/WaitTimerStore.kt` geteilt, sodass
der Hilfe-Bereich und der eigene Bildschirm „Soforthilfe“ (den die Benachrichtigung öffnet) denselben
Timer anzeigen und stoppen. `setTimeoutAfter` entfernt sie am Ende; das Fragment bricht sie ab, wenn der
Timer gestoppt oder als abgelaufen erkannt wird. Einstellung `wait_timer_notification`; fragt nie selbst
nach der Benachrichtigungsberechtigung.

## Meilenstein-Benachrichtigungen

`notifications/MilestoneNotifier.kt` (optional, Einstellung `milestone_notifications`): ein ungenauer
`AlarmManager`-Alarm beim frühesten nächsten Meilenstein aller laufenden Einträge.
`MilestoneAlarmReceiver` führt `check()` aus (meldet Meilensteine, die seit der letzten Prüfung erreicht
wurden, max. 7 Tage zurück, einmal pro Versuch über gehashte Schlüssel in den Einstellungen) und setzt
den nächsten Alarm. `SystemEventsReceiver` (Neustart, App-Update, Änderung von Uhrzeit / Zeitzone),
`SobrietyApp.onCreate` und `CacheHandler.write()` rufen ihn erneut auf. Die reine Logik ist
`Addiction.milestonesReachedBetween()` im gemeinsamen Modul (getestet). Der Kanal ist lautlos
(`IMPORTANCE_LOW`).

## App-Sperre

`utils/AppLock.kt` (optional, Einstellung `app_lock_enabled`): PIN-Hash (PBKDF2, Salt, Algorithmus,
Fehlversuche) in der privaten Einstellungsdatei `app_lock`. `SobrietyApp` reicht die Ereignisse
created / started / stopped / resumed jeder Activity an sie weiter: FLAG_SECURE, solange die Sperre aktiv
ist, und die Activity `LockScreen` wird darüber gestartet, wenn die App gesperrt ist (neuer Prozess oder
länger im Hintergrund als `app_lock_timeout`). Drehungen zählen nicht als „Hintergrund“.

## Der Sekunden-Timer

Zähler müssen sich jede Sekunde aktualisieren, aber nur, solange sie sichtbar sind. `Main` und `Summary`
besitzen jeweils einen `Handler`, der in `onResume` startet und in `onPause` stoppt. `Main` startet in
diesem Timer auch wartende (`Future`) Einträge (`Addiction.activateIfDue`). Der Karten-Adapter zeichnet
nur den Zählertext neu (Payload `PAYLOAD_TICK`).

## Tests und Builds

- Unit-Tests: `./gradlew :shared:testAndroidHostTest`
- Debug-APK: `./gradlew :app:assembleDebug` (benötigt das Android SDK)
- GitHub Actions (`.github/workflows/ci.yml`) erledigt beides bei jedem Push; Versionen werden von Hand
  veröffentlicht.

## Ausgangspunkte für häufige Änderungen

- Ein neues Feld für einen Eintrag: zu `Addiction` hinzufügen, in `AddictionSerializer` ein Element
  anhängen (vorhandene nicht neu nummerieren) und ihm in `deserialize` einen Standardwert geben, damit
  alte Dateien weiterhin laden.
- Eine neue Einstellung: `res/xml/root_preferences.xml` + ein Getter in `utils/PreferenceUtils.kt`.
- Ein neuer Bildschirm: neue Activity + Layout, in `AndroidManifest.xml` registrieren, mit
  `EXTRA_ADDICTION_POSITION` öffnen und in `onCreate` `loadAddictionFromIntent()` verwenden.
