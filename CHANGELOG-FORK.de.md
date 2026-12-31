# Änderungen in diesem Fork

[English](CHANGELOG-FORK.md) | **Deutsch**

Diese Datei listet auf, worin sich dieser Fork vom Upstream-Projekt unterscheidet
([seaglade/Sobriety](https://github.com/seaglade/Sobriety), letzter Upstream-Commit `ad94ed6`).
Neueste Einträge zuerst.

## [12.3.0](https://github.com/MircoDHD/Sobriety-Neo/compare/v12.2.0...v12.3.0) (2026-12-31)

### Neue Funktionen

* **Check-in:** Gesunde Gewohnheiten erfassen: täglich, an festen Wochentagen, mehrmals pro Woche oder alle paar Tage, als Kästchen oder mit einer Menge (Classic: Menü des Hauptbildschirms) ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Gesunde Gewohnheiten:** Stärke, Tage in Folge, Gesamtzahl und einen Kalender anzeigen, in dem sich vergangene Tage markieren lassen ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Gesunde Gewohnheiten:** Für jeden Eintrag bewerten, ob eine Gewohnheit gegen ein Craving geholfen hat, oder eine Antwort für alle nutzen ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Gesunde Gewohnheiten:** Stimmung und Rückfälle an Tagen mit und ohne Gewohnheit vergleichen ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Soforthilfe:** Deine Gewohnheiten vorschlagen, die hilfreichsten zuerst ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Benachrichtigungen:** Zu einer gewählten Uhrzeit an eine Gewohnheit erinnern, mit „Erledigt“ und „Auslassen“ (standardmäßig aus) ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Widget:** Die Gewohnheiten von heute auf dem Startbildschirm abhaken ([60a5732](https://github.com/MircoDHD/Sobriety-Neo/commit/60a573216a3e74eb33df5c18404a9c221b032d1a))
* **Einstellungen → Einträge und Ansichten:** Den Tag für Gewohnheiten um Mitternacht, 1, 2 oder 3 Uhr enden lassen ([60a5732](https://github.com/MircoDHD/Sobriety-Neo/commit/60a573216a3e74eb33df5c18404a9c221b032d1a))
* **Übersicht:** Ersparnisse eines Eintrags und nach dem ersten Rückfall seine Statistik mit Diagrammen anzeigen ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Übersicht:** Zeitanzeige wählen: Balken, schmale Balken, Ringe, nur Zahlen oder aus ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Einstellungen → Daten:** Lautlos melden, wenn ein automatisches Backup erstellt wurde oder fehlt (standardmäßig aus) ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))

### Verbesserungen

* **Ersparnisse:** Die Gesamtsumme als Liste mit Symbolen und großen, hochzählenden Zahlen anzeigen ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Benachrichtigungen:** Meilensteine lautlos melden, außer du hast ihren Kanal in den Android-Einstellungen geändert ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Widgets:** Schmale, runde Fortschrittsbalken in den Farben des Widgets nutzen ([15af5d6](https://github.com/MircoDHD/Sobriety-Neo/commit/15af5d65ef11d6a4c111790c24d490600a1a024a))
* **Export und Backups:** Gesunde Gewohnheiten mitsichern, weiterhin in einer Datei ([fdb63bc](https://github.com/MircoDHD/Sobriety-Neo/commit/fdb63bc53610b35ad586c495fa351aaf45756961))
* **Diagnose:** Aufzeichnen, wie pünktlich Erinnerungen kommen und ob Backups geklappt haben, nie die Namen der Gewohnheiten ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))

### Fehlerbehebungen

* **Check-in:** Die Erinnerung kommt nicht mehr doppelt und geht nicht mehr verloren, wenn Android sie zu früh zustellt ([7273dd9](https://github.com/MircoDHD/Sobriety-Neo/commit/7273dd9714507811ce403c73d8716133a477cdcd))
* **Diagnose:** Nicht mehr aufzeichnen, dass ein Rückfall eingetragen oder der Verlauf bearbeitet wurde, und solche Zeilen aus vorhandenen Protokollen entfernen ([d9e9b79](https://github.com/MircoDHD/Sobriety-Neo/commit/d9e9b791c9287a93ce0a38fcf2e0280411406c71))
* **Diagnose:** Eingetragene Cravings nur noch nummerieren, ohne Uhrzeit ([afc138a](https://github.com/MircoDHD/Sobriety-Neo/commit/afc138ae60f4c29ba4cde49e6af1a65928f9518f))
* **Übersicht:** Den Text in den Balken auf dem gefüllten und auf dem leeren Teil lesbar halten ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))
* **Ersparnisse:** Gesparte Zeit auf Deutsch, Spanisch und Polnisch richtig benennen ([9242eb9](https://github.com/MircoDHD/Sobriety-Neo/commit/9242eb98f5f99c89a893b08d119b433297e69c46))

### Hinweise zum Update

* Backups mit gesunden Gewohnheiten lassen sich nur mit v12.3.0 oder neuer importieren. Alle älteren Backups lassen sich weiterhin importieren.
* Diagnoseprotokolle, die mit einer früheren Version exportiert wurden, können noch Uhrzeiten von Rückfällen und Cravings enthalten. Lösche sie, wenn du sie nicht mehr brauchst.

## v12.2.0 - Gut zu wissen, anordenbare Soforthilfe, neue Atemübung, aufgeräumte Karten, Bewegung

### Neu
- **„Gut zu wissen“ in Hilfe:** eine Karte ganz oben mit kurzen, ermutigenden Fakten darüber, was
  nach dem Aufhören besser wird; sie wechselt alle 15 Sekunden (oder mit „Nächster Fakt“). Du
  wählst aus 14 Themen, wovon du loskommen möchtest (Rauchen und Dampfen, Alkohol, Cannabis, MDMA,
  Amphetamin, Crystal, Kokain, Opioide, Glücksspiel, Pornografie, Videospiele, soziale Medien,
  Zucker, Koffein); allgemeine Fakten sind auch dabei (Schalter in den Einstellungen). Viele Fakten sind
  konkrete Etappen: was sich nach welcher Zeit erholt (zum Beispiel die Nikotin-Rezeptoren nach 6
  bis 12 Wochen, die Hirnrinde innerhalb von Monaten ohne Alkohol, die Dopamin-Transporter nach
  etwa einem Jahr ohne Meth); Behauptungen aus Communities wie der „90-Tage-Reboot“ sind klar als
  solche gekennzeichnet. Jeder Fakt nennt seine Quelle (WHO, NHS, NIDA, Studien aus PubMed, …). Die Fakten wurden recherchiert und jede Quelle geprüft; die
  Formulierungen bleiben vorsichtig.
- **Natürlicheres Deutsch:** Alle deutschen Texte wurden so umformuliert, dass sie nach
  Alltagsdeutsch klingen statt Wort für Wort übersetzt (zum Beispiel „Tagebuch“, „Craving“,
  „clean“, „Backup“).
- **Aufgeräumte Zählerkarten:** Die Ersparnisse stehen jetzt in einem eigenen Band unter der Zeit
  (insgesamt gespart groß, darunter in diesem Streak), und die Reihe kleiner Symbole ist durch
  „Mehr“ ersetzt, ein Menü mit allen Aktionen und ihren Namen. Eine Aktion kann als Schnellzugriff
  neben „Mehr“ auf die Karte (Anzeigeoptionen; standardmäßig keine). Die Zeit bricht nicht mehr
  zwischen Zahl und Einheit um („6 Stunden“ bleibt zusammen).
- **Neue Atemübung:** fünf verbreitete Rhythmen zur Wahl (Ruhig 4-4-6, Gleichmäßig 5-5, 4-7-8,
  Box 4-4-4-4, Seufzer), ein Ring mit den Sekunden jeder Phase oder ein Quadrat, um das ein Punkt
  wandert (Einstellungen), Farben, die mit jeder Phase wechseln (ein, halten, aus, Pause), eine
  Sitzung von 1, 2, 3 oder 5 Minuten (Einstellungen, Standard 1 Minute), die nach dem Ausatmen mit
  einer kurzen Frage zum Craving endet. Der Bildschirm bleibt dabei an.
- **Einstellungen für Hilfe:** Auch in den Einstellungen lässt sich wählen, welche Karten Hilfe
  zeigt (und in welcher Reihenfolge), und ein Schalter für die allgemeinen Fakten in „Gut zu wissen“.
- **Karten in Hilfe anordnen:** Mit „Karten anordnen“ am Ende des Bildschirms ziehst du die Karten
  in deine eigene Reihenfolge und blendest aus, was du nicht brauchst. Neue Standard-Reihenfolge:
  Fakten, deine Gründe, „Das geht vorbei“, dann Timer, Atmen, Ideen und „Aufschreiben“.

### Geändert
- **Flüssigere Bewegungen:** Die Markierung in der unteren Leiste gleitet jetzt zum angetippten
  Bereich und folgt beim Wischen zwischen den Bereichen dem Finger. Im Fortschritt wachsen die Balken
  des Diagramms nacheinander von unten hoch, wenn du zwischen „Pro Monat“ und „Versuche“ wechselst
  oder einen anderen Eintrag wählst. Die neue Einstellung Darstellung → Animationsgeschwindigkeit
  (kurz, mittel, lang) legt fest, wie schnell beides geht. Aus, wenn die Animationen in Android
  ausgeschaltet sind.
- **Mehr Animationen:** Die Zahlen in den Kacheln im Fortschritt, das Gesparte auf einer Karte und
  die Check-in-Serie zählen hoch; die Auswahl der Eintrags-Chips und von „Pro Monat | Versuche“
  gleitet hinüber; nach einem Rückfall laufen Ring und Tageszahl ruhig zurück, statt zu springen;
  beim ersten Öffnen des Fortschritts ploppen die Abzeichen nacheinander auf, und ein neu
  erreichtes Abzeichen leuchtet kurz auf; im Check-in treten die nicht gewählten Gesichter zurück;
  ein neu notiertes Craving gleitet in die Liste; Hinweise auf leeren Seiten schweben sanft.
  Alles folgt der Einstellung Animationsgeschwindigkeit.
- **Store-Eintrag:** neue Store-Texte und Screenshots von Sobriety Neo auf Englisch und Deutsch
  (fastlane `en-US`, `de-DE`); die veralteten türkischen Texte der Original-App wurden entfernt. Die
  README zeigt die Screenshots.
- **Mehr Prüfungen auf GitHub:** Android Lint (`.github/workflows/lint.yml`) läuft bei jedem Push
  auf master. Die Sicherheitsanalyse CodeQL (`.github/workflows/codeql.yml`) ist vorbereitet, läuft
  aber nur wöchentlich, bis CodeQL Kotlin 2.5 unterstützt. Die README zeigt den Lint-Status neben
  Abzeichen für die neueste Version, die Android-Versionen, den
  Datenschutz und einem Button „Holen mit Obtainium“.

## v12.1.0 - Übersetzungen, passwortgeschützter Export, automatische Sicherungen

### Hinzugefügt
- **Vollständige Übersetzungen (beide Varianten):** Deutsch, Spanisch, Polnisch, Ukrainisch, Russisch
  und britisches Englisch neben US-Englisch, einschließlich aller Hilfetexte und Anleitungen. Jede
  Sprache wurde von einem KI-Modell übersetzt und von einem zweiten geprüft (Claude und Gemini); ein
  Glossar und `scripts/check_translations.py` halten Platzhalter, Pluralformen und Begriffe einheitlich
  (`docs/TRANSLATING.md`).
- **Sprache wählen:** Sobriety Neo folgt der Sprache des Smartphones; ab Android 13 öffnet
  Einstellungen → Darstellung die Android-eigene Spracheinstellung pro App. Sobriety Neo Classic hat
  eine eigene Sprachliste unter Einstellungen → Darstellung (auch unter Android 8 bis 12).
- **Passwortgeschützter Export (beide Varianten):** Ein Export kann mit einem Passwort aus mindestens
  8 Zeichen verschlüsselt werden: AES-256-GCM, Schlüssel aus PBKDF2-HMAC-SHA256 mit 600.000 Iterationen,
  zufälliges Salt und zufälliger IV, authentifizierter Header. Der Import erkennt verschlüsselte Dateien
  und fragt nach dem Passwort; alte unverschlüsselte Dateien werden wie bisher gelesen
  (`shared/.../BackupCrypto.kt`, getestet).
- **Automatische lokale Sicherungen (beide Varianten, standardmäßig aus):** Kopien der Daten in einem
  Ordner, den der Nutzer wählt, standardmäßig verschlüsselt. Jeden Tag / alle 2 / 3 Tage / jede Woche;
  standardmäßig nur nachts (23:00–06:00), beim Laden und bei ausgeschaltetem Bildschirm. Solange eine
  Sicherung fällig ist, prüft die App alle 15 / 30 / 60 Minuten, ob die Bedingungen erfüllt sind, sodass
  auch bei unregelmäßigen Schlafenszeiten eine Sicherung entsteht. Behält die neuesten 3 / 5 / 10 / 20
  Dateien. Der abgeleitete Schlüssel wird mit dem Android Keystore umschlossen gespeichert und von
  Android-Sicherungen ausgenommen (`backup/AutoBackup.kt`, `shared/.../AutoBackupSchedule.kt`, getestet).

### Behoben
- Zeitdauern werden so verbunden, wie die jeweilige Sprache Aufzählungen schreibt („3 Tage und
  5 Sekunden“, im britischen Englisch kein Komma vor „and“); die Einheiten selbst tragen kein Komma mehr.
- Hilfetexte: Die Widget-Erklärung behält ihre Absätze, die Widget-Anleitung nennt alle Größen, und
  „Soforthilfe“ erklärt in beiden Varianten, wo sie sich öffnen lässt.
- **Bereiche wechselten beim Scrollen (Sobriety Neo):** Beim Scrollen nach oben oder unten mit leichter
  seitlicher Abweichung wechselte die Ansicht oft zum nächsten Bereich. Eine seitliche Wischgeste muss
  jetzt eindeutig seitlich und etwas länger sein, bevor der Bereich wechselt (`views/SectionSwipeHost.kt`).

### Geändert
- README gekürzt: Abgeschlossene Roadmap-Stufen sind Links nach `docs/ROADMAP.md`, frühere
  Versionshinweise wurden nach `docs/RELEASE-HISTORY.md` verschoben, „Was ist neu“ und „Was wurde
  behoben“ wurden zu einem Abschnitt zusammengefasst.

## v12.0.0 - Soforthilfe, Check-in, Verlangen-Protokoll, Abzeichen, neuer Hauptbildschirm, Android 17

### Geändert
- **Sicherungen nur verschlüsselt:** Die Cloud-Sicherung von Android enthält die Daten der App nur,
  wenn sie auf dem Smartphone verschlüsselt wird (Ende-zu-Ende, mit der Displaysperre); andernfalls wird
  die App bei der Cloud-Sicherung ausgelassen. Der direkte Umzug auf ein neues Smartphone funktioniert
  weiterhin, und die PIN der App-Sperre wird nie gesichert. Unter Android 8.0 und 8.1 (Classic), die
  Sicherungen nicht auf diese Weise verschlüsseln können, ist die App nicht mehr Teil der
  Android-Sicherung; der Export in den Einstellungen funktioniert weiterhin.
- **Widgets in Material-You-Farben** ab Android 12, mit dem Eckenradius des Launchers und Beispieltexten
  in der Widget-Auswahl. Das Widget für das Außendisplay behält sein Aussehen.
- **Meilenstein-Benachrichtigungen** vibrieren mit einem eigenen sanften Doppelimpuls (neuer
  Benachrichtigungskanal; ein stummgeschalteter oder blockierter Kanal bleibt es).
- **Barrierefreiheit:** Zeitdauern in der Statistik werden von Screenreadern in ganzen Wörtern
  vorgelesen („3 Monate 2 Wochen“ statt „3 Mon. 2 Wo.“); die Tageszahl im Ring der Karten bleibt auch
  bei der größten Systemschrift innerhalb des Rings.
- **Gebaut für Android 17:** Sobriety Neo zielt auf Android 17 (API 37), Classic auf Android 14 (API 34).
  Das neue Aussehen läuft jetzt Edge-to-Edge (der Hintergrund reicht hinter Status- und
  Navigationsleiste), die Zurück-Geste zeigt eine Vorschau des Ziels (vorausschauende Zurück-Geste), und
  die drei Startbildschirm-Widgets werden nicht für den Sperrbildschirm angeboten, damit dort kein Name
  erscheinen kann. Classic behält sein ursprüngliches Aussehen.
- **Mindestversion von Android angehoben:** Sobriety Neo benötigt Android 12 (API 31) oder neuer,
  Sobriety Neo Classic Android 8.0 (API 26) oder neuer (vorher: Android 5.0 für beide). Das macht die App
  kleiner (kein java.time-Desugaring) und erlaubt dem neuen Aussehen, sich auf Material You zu stützen.
  Smartphones mit Android 8 bis 11 können Classic nutzen.
- **Build-Werkzeuge aktualisiert** (für Nutzer keine sichtbare Änderung): Gradle 9.6.1, Android Gradle
  Plugin 9.5.3, Kotlin 2.5.0, JDK 17, kotlinx-datetime 0.8.0, kotlinx-serialization 1.13.0. Das
  Datenformat ist unverändert; Dateien früherer Versionen werden genau wie bisher gelesen und geschrieben.
- **Neuer Hauptbildschirm (neue Oberfläche):** Bereiche statt einer langen Seite: Zähler, täglicher
  Check-in, Soforthilfe, Verlangen-Protokoll und Fortschritt (Statistik mit den Abzeichen des gewählten
  Eintrags). Gewechselt wird durch Wischen nach links / rechts oder über die Symbole am unteren Rand;
  Bereiche ausgeschalteter Funktionen werden weggelassen. Die bisherigen wischbaren Tabs wurden zu einer
  Filterauswahl über den Karten („Tabs verwalten“ heißt jetzt „Filter verwalten“). Der Check-in-Bereich
  setzt die heutige Stimmung jedes Eintrags mit einem Tippen (`activities/Main.kt` und
  `fragments/CountersFragment.kt` in `src/neo`, `fragments/` in `src/main`).
- „Soforthilfe“, das Verlangen-Protokoll und die Statistik sind jetzt Fragmente, die von eigenen
  Bildschirmen angezeigt werden (klassische Oberfläche, Menü der Übersicht) und als Bereiche des neuen
  Hauptbildschirms.
- Flüssige Animationen: Übergänge zwischen Bereichen, erscheinende Karten, Stimmungsauswahl, Atemkreis,
  Abzeichen; alle werden übersprungen, wenn Animationen in Android ausgeschaltet sind
  (`utils/Animations.kt`).
- **Modernes Aussehen (neue Oberfläche):** Material 3 mit einem lila Farbschema (Material You nutzt die
  Farben des Hintergrundbilds), abgerundete Karten und Sheets, flache obere Leiste in der
  Hintergrundfarbe, eine schwebende abgerundete untere Leiste und weiche Zoom-Übergänge zwischen
  Bildschirmen (`themes_neo.xml`). Die klassische Variante behält ihr Aussehen.
- **Bewegungen nach dem Vorbild aktueller Smartphone-Systeme:** Karten und Schaltflächen schrumpfen beim
  Drücken leicht und federn zurück, Listen dehnen sich an ihren Enden elastisch, die Tageszahl und der
  Ring zählen beim Erscheinen hoch, federnde Effekte in der unteren Leiste, leichtes haptisches Feedback
  bei Stimmungsauswahl, Atemphasen, dem Ende des 15-Minuten-Timers und gespeichertem Verlangen
  (`utils/SpringMotion.kt`, nutzt `androidx.dynamicanimation`).
- **Einstellungen in Gruppen:** Die Einstellungsseite listet sieben Gruppen (Funktionen, Darstellung,
  Einträge, Benachrichtigungen, Datenschutz und Sicherheit, Daten, Hilfe und Info), jede mit eigener
  Seite. Alle gespeicherten Einstellungen bleiben erhalten.

### Hinzugefügt
- **Warte-Timer in den Benachrichtigungen:** Während der 15-Minuten-Timer der „Soforthilfe“ läuft,
  zeigt eine stumme Benachrichtigung mit neutralem Text den Countdown, sodass du die App verlassen
  kannst. Ab Android 16 erscheint sie als Live-Update in der Statusleiste und auf dem Sperrbildschirm.
  Am Ende entfernt sie sich selbst; Schalter unter Einstellungen → Benachrichtigungen, standardmäßig an
  (`notifications/WaitTimerNotification.kt`).
- **Spürbares Atmen:** Eine sanfte Vibration schwillt beim Einatmen an und klingt beim Ausatmen ab
  (Hüllkurven-Effekte von Android 16, eine sanfte Rampe auf älteren Smartphones, nichts auf
  Smartphones, die nur brummen können). Schalter unter Einstellungen → Einträge und Ansichten,
  standardmäßig an (`utils/Haptics.kt`).
- **App beim Teilen des Bildschirms ausblenden (ab Android 15):** In Videoanrufen oder
  Bildschirmaufnahmen erscheinen die Bildschirme und Dialoge der App für andere leer; standardmäßig an,
  Einstellungen → Datenschutz und Sicherheit (`utils/ScreenShareProtection.kt`).
- **Sprache pro App (ab Android 13):** Die Sprache der App kann in den Android-Einstellungen gewählt
  werden (generierte Locale-Konfiguration).
- **Große Bildschirme:** Auf Tablets, Foldables und breiten Fenstern werden die Zähler in zwei oder drei
  Spalten angezeigt, die anderen Bereiche und Bildschirme behalten eine gut lesbare Breite, und die
  untere Leiste bleibt kompakt. Querformat funktioniert auf jedem Bildschirm; der geöffnete Bereich, die
  Diagrammauswahl, Datumsauswahlen und die Widget-Einrichtung überstehen eine Drehung.
- **Funktionsschalter (beide Varianten):** Einstellungen → Funktionen schaltet Ersparnisse,
  Meilensteine, täglichen Check-in, Soforthilfe, Verlangen-Protokoll, Statistik oder Abzeichen aus. Eine
  ausgeschaltete Gruppe verschwindet aus Karten, Menüs, Bereichen und dem Rückfall-Sheet, ihre
  Benachrichtigungen hören auf, und ihre Abzeichen werden ausgeblendet; es werden keine Daten gelöscht
  (`utils/Features.kt`).
- **Bildschirm „Soforthilfe“ (beide Varianten):** für einen Moment mit starkem Verlangen. Ein
  15-Minuten-Timer, um die Entscheidung aufzuschieben, eine langsame Atemübung (4 s ein, 4 s halten,
  6 s aus) mit einem wachsenden und schrumpfenden Kreis, die eigenen Gründe des Nutzers fürs Aufhören,
  Ideen für etwas anderes und ein schneller Weg, das Verlangen zu erfassen. Geöffnet über das Herz in
  der oberen Leiste des Hauptbildschirms (alle Einträge), aus der Übersicht eines Eintrags und aus dem
  Rückfall-Sheet („Nur ein Verlangen? Zur Soforthilfe“) (`activities/HelpNow.kt`).
- **Persönliche Gründe je Eintrag:** ein Grund pro Zeile, bearbeitet auf dem Bildschirm „Soforthilfe“
  oder über das Menü der Übersicht. Neuer JSON-Schlüssel `reasons` (angehängt; ältere Dateien werden als
  leere Liste gelesen).
- **Verlangen-Protokoll je Eintrag:** wann (jetzt oder ein gewählter Zeitpunkt), wie stark (1 bis 10),
  ein optionaler Auslöser mit Vorschlags-Chips und eine Notiz. Der Protokollbildschirm zeigt die Summen,
  die letzten 7 Tage, die durchschnittliche Stärke und die häufigsten Auslöser; Tippen auf ein Verlangen
  löscht es. Das Erfassen eines Verlangens verändert nie den Zähler. Neuer JSON-Schlüssel `cravings`
  (angehängt) (`activities/Cravings.kt`, `utils/CravingDialogs.kt`, `shared/.../Cravings.kt`).
- **Abzeichen je Eintrag:** 14 Abzeichen, jedes Mal aus den Daten ermittelt (nichts zusätzlich
  gespeichert): Zeit-Abzeichen für die bisher längste Serie (1 Tag bis 5 Jahre; ein Rückfall nimmt nie
  eines weg), persönliche Bestleistung, Neuanfang nach einem Rückfall, erstes und zehntes erfasstes
  Verlangen, aufgeschriebene Gründe und sieben Tagesnotizen. Geöffnet über das Menü der Übersicht
  (`activities/Badges.kt`, `shared/.../Badges.kt` mit Tests).
- **Täglicher Check-in je Eintrag:** Der Bildschirm „Tagesnotizen“ wird zum täglichen Check-in: wie du
  dich fühlst (fünf Stimmungen von sehr schlecht bis sehr gut) und die Notiz des Tages; eine Stimmung
  oder eine Notiz allein genügt. Eine Karte oben zeigt den heutigen Check-in, die durchschnittliche
  Stimmung der letzten 7 Tage und die Check-ins in Folge. Tage mit nur einer Stimmung werden ebenfalls
  aufgelistet. Neuer JSON-Schlüssel `moods` (angehängt; die Notizen bleiben in `daily_notes`, sodass
  ältere Versionen sie weiterhin anzeigen) (`shared/.../CheckIns.kt` mit Tests,
  `activities/DailyNotes.kt`, `NoteAdapter.kt`).
- **Erinnerung an den täglichen Check-in (optional, standardmäßig aus):** eine Benachrichtigung pro Tag
  zu einer gewählten Uhrzeit (standardmäßig 20 Uhr), wenn ein laufender Eintrag noch keinen Check-in
  hat. Keine Namen oder Inhalte in der Benachrichtigung; Tippen darauf öffnet den Check-in des Eintrags
  (sind mehrere offen, wählt der Nutzer einen aus). Einstellungen → Benachrichtigungen
  (`notifications/CheckInReminder.kt`).
- Das Abzeichen „Tagebuch“ zählt jetzt Check-in-Tage (Stimmung oder Notiz).
- Anleitungsthema „Schwere Momente“ und Erklärungen hinter dem (i) der neuen Bildschirme.

## v11.1.0 - Rückfall zu jedem Zeitpunkt, Widgets, Anleitungen, Benachrichtigungen, App-Sperre

### Hinzugefügt
- **Rückfall zu einem gewählten Zeitpunkt:** Das Rückfall-Sheet enthält „Wann ist es passiert?“
  („Jetzt“ oder ein gewähltes Datum mit Uhrzeit). Ein Zeitpunkt im laufenden Versuch startet den Zähler
  ab dort neu; ein Zeitpunkt in einem älteren Versuch teilt diesen Versuch und behält die aktuelle Serie
  bei (`relapseAt` in `shared/.../HistoryEdit.kt`). Die Notiz nach einem Rückfall wird für den Tag des
  Rückfalls gespeichert.
- **Den Verlauf im Verlauf-Bildschirm bearbeiten:** Tippe auf einen Versuch, um die Uhrzeit des
  Rückfalls zu ändern, mit dem er begann, diesen Rückfall zu löschen (die beiden Versuche werden zu
  einem; das dabei ausgegebene Geld / die aufgewendete Zeit wird ebenfalls gelöscht) oder, beim ersten
  Versuch, zu ändern, wann die Aufzeichnung begann. Die Schaltfläche + fügt einen vergessenen
  vergangenen Rückfall hinzu. Zeitpunkte in der Zukunft, vor dem ersten Start oder in einer gestoppten
  Zeit werden mit einer Erklärung abgelehnt; ein Neustart nach „Stopp“ ist kein Rückfall und kann nicht
  bearbeitet werden.
- **Startbildschirm-Widget „Serie“ (beide Varianten):** Tage des aktuellen Versuchs eines Eintrags, ein
  Balken bis zum nächsten Meilenstein und der nächste Meilenstein. Einrichtungsbildschirm zur Auswahl
  des Eintrags und der Beschriftung: standardmäßig kein Name (Datenschutz), der Name des Eintrags oder
  eine eigene Beschriftung. Wird bei jedem Speichern der App aktualisiert und sonst alle 30 Minuten
  (`widget/StreakWidget.kt`, `widget/StreakWidgetConfigure.kt`).
- **Die Serie auf verschiedene Arten anzeigen (beide):** neue Anzeigeoption „Größte angezeigte
  Einheit“: Jahre (normaler Kalenderzähler), Monate, Wochen, Tage oder Stunden. Mit „Tage“ als größter
  und kleinster Einheit zeigt die Karte „45 Tage“; „Stunden“ zeigt „1083 Stunden“. Tage richten sich wie
  beim normalen Zähler nach dem Kalender (`DisplaySettings.largestUnit`, `unitValuesUpTo()`; neuer
  optionaler Schlüssel innerhalb von `display`).
- **Anleitungen (beide):** kurze geführte Rundgänge, aufgeteilt in Themen (Erste Schritte, Verlauf,
  Ersparnisse, Meilensteine, Aussehen, Datenschutz), jedes mit ein paar Seiten, einem Symbol und einem
  Häkchen, sobald es angesehen wurde. Sie öffnen sich einmal beim ersten Start (überspringbar) und
  wieder über Einstellungen → Anleitungen (`activities/Tutorial.kt`, `utils/TutorialContent.kt`,
  `utils/TutorialPrefs.kt`).
- **App-Sperre (beide, optional):** Einstellungen → App-Sperre. PIN aus 4 bis 8 Ziffern, nur als
  gesalzener PBKDF2-Hash in einer eigenen Einstellungsdatei gespeichert; wachsende Wartezeit nach
  5 Fehlversuchen; optionale Entsperrung per Fingerabdruck / Gesicht (androidx.biometric); sperrt beim
  Start der App und nach 0, 1 oder 5 Minuten im Hintergrund; FLAG_SECURE, solange sie aktiv ist
  (verborgen in den zuletzt verwendeten Apps, keine Screenshots). Das Widget und die Benachrichtigungen
  werden nicht gesperrt (wird erklärt). Neue Abhängigkeit `androidx.biometric:biometric:1.1.0`
  (`utils/AppLock.kt`, `activities/LockScreen.kt`).
- **Meilenstein-Benachrichtigungen (beide, optional):** Einstellungen → Benachrichtigungen. Ein
  ungenauer Alarm beim nächsten Meilenstein aller laufenden Einträge (keine Berechtigung für exakte
  Alarme), neu gesetzt nach jedem Speichern, Neustart des Smartphones, App-Update und jeder Zeitänderung.
  Jeder Meilenstein wird einmal pro Versuch und nur innerhalb von 7 Tagen gemeldet; der Sperrbildschirm
  zeigt eine Version ohne den Namen des Eintrags (`notifications/MilestoneNotifier.kt`,
  `milestonesReachedBetween()` im gemeinsamen Modul). Neue Berechtigungen: POST_NOTIFICATIONS (wird beim
  Einschalten abgefragt), RECEIVE_BOOT_COMPLETED.
- **Weitere Widget-Größen:** „Serie (klein)“ 1×1, „Serie (breit)“ 4×1 und „Serie (Außendisplay)“ für
  das Außendisplay von Klapp-Smartphones (Samsung Galaxy Z Flip „Flex Window“: zusätzliche Metadaten
  `com.samsung.android.appwidget.provider` mit `display="sub_screen"`, 352×339 dp, `keyguard`; weiß auf
  schwarz, Platz für die Kamera-Aussparung). Ohne Einrichtung zeigt ein Widget den ersten Eintrag ohne
  Namen.
- Unit-Tests für die Bearbeitung des Verlaufs und viele neue Grenzfall-Tests für das gemeinsame Modul.

### Geändert
- Android-Sicherungen (allowBackup unverändert) enthalten den PIN-Hash der App-Sperre nicht mehr
  (`xml/backup_rules.xml`, `xml/data_extraction_rules.xml`).
- Anzeigeoptionen, Verlauf, Rückfall- und Notizdialoge sind vor Screenshots geschützt, solange die
  App-Sperre aktiv ist.

### Behoben
- `Addiction.relapse()` las die Uhr dreimal, sodass das Ende des alten Versuchs, der Beginn des neuen
  und die gespeicherten Rückfallkosten um einige Millisekunden voneinander abweichen konnten. Jetzt wird
  ein einziger Zeitpunkt verwendet, und nie einer vor dem laufenden Versuch (zwei Rückfälle in derselben
  Millisekunde oder eine zurückgestellte Uhr überschreiben keinen Versuch mehr).
- Klassischer Hauptbildschirm: zeichnet die Karten neu, wenn man von einem anderen Bildschirm
  zurückkehrt (z. B. nach dem Bearbeiten des Verlaufs), und meldet seinen Theme-Listener ab.

## v11.0.0 - neues Aussehen, Statistik, Ersparnisse in der aktuellen Serie

Erste reguläre Version. Signiert mit einem privaten Release-Schlüssel (frühere Vorschauversionen
nutzten einen öffentlichen Debug-Schlüssel und können deshalb nicht direkt aktualisiert werden:
exportieren, deinstallieren, installieren, importieren).

### Hinzugefügt
- **Zwei Varianten (Product Flavors):** `neo` (neues Aussehen, Haupt-App, behält die App-ID) und
  `classic` (ursprüngliches Aussehen, „Sobriety Neo Classic“, App-ID-Suffix `.classic`).
- **Neuer Hauptbildschirm (neo):** wischbare Tabs (ViewPager2) mit einem optionalen Tab „Alle“ und
  Nutzer-Tabs, die per Regel (Priorität, läuft, gestoppt) und/oder von Hand befüllt werden; Bildschirm
  „Tabs verwalten“; Einstellung für die Sortierung; neue Karten mit einem Fortschrittsring bis zum
  nächsten Meilenstein; pro Tracker ausblendbare Schaltflächen („Rückfall“ immer sichtbar);
  Design-Overlay mit echtem Schwarz (AMOLED).
- **Anzeigeoptionen pro Tracker (beide):** Zähler / Countdown bis zum nächsten Meilenstein / beides;
  maximale Anzahl der Einheiten und kleinste angezeigte Einheit (`DisplaySettings.kt`, `TimeFormat.kt`).
- **Statistikbildschirm (beide):** Auswahl („Alle“ + ein Chip pro Tracker, wird gemerkt), vier Kacheln
  mit den wichtigsten Zahlen in Kurzform mit höchstens zwei Einheiten („3 Mon. 2 Wo.“;
  `compactDurationUnits()` in `shared/.../Statistics.kt`, `compactDurationText()` in
  `utils/TimeFormat.kt`) und jeweils ein Diagramm: Rückfälle pro Monat oder (pro Tracker, über einen
  Umschalter) die Länge der Versuche mit dem Durchschnitt der abgeschlossenen Versuche. Solange es keinen
  Rückfall gibt, ersetzt ein Hinweis das Diagramm. Kleine eingebaute Balkendiagramm-View (keine
  Diagramm-Bibliothek).
- **Ersparnisse in der aktuellen Serie:** Jede Ersparnis wird auch für den laufenden Versuch berechnet
  (`SavingTotal.currentStreak`, `SavingsSummary.timeCurrentStreakMinutes`, `hasCurrentStreak`), ohne
  Rückfallkosten abzuziehen. Karten zeigen „gespart · diese Serie“; der Bildschirm „Ersparnisse“ zeigt
  gesamt, diese Serie und diesen Monat.
- **Standard-Meilensteine (beide):** 1 Tag, 1 Woche, 1/3/6 Monate, 1/2/5 Jahre für neue Tracker;
  Schalter zum Abwählen, bearbeitbare Liste, „zu vorhandenen Einträgen hinzufügen“.
- **Formatierte Erklärung jeder Einstellung** (HTML) hinter dem ⓘ auf dem Einstellungsbildschirm.

### Geändert
- Ersparnisse: neue Kategorie **Zeit** (Stunden pro Tag/Woche/Monat); die alte „Gesparte Zeit pro Tag“
  wird beim Laden der Daten in eine Zeit-Ersparnis übertragen. Der Name ist bei Geld und Zeit optional.
- Rückfalldialog und Notiz nach einem Rückfall wurden nach `utils/TrackerDialogs.kt` verschoben (von
  beiden Oberflächen gemeinsam genutzt).
- Datenformat: neuer Schlüssel `display`.
- Versionen werden mit einem privaten Schlüssel signiert und von Hand veröffentlicht; die CI führt nur
  die Tests aus und baut die Debug-APKs (Workflow-Artefakt).

## v10.2.0-neo.1-preview - Ersparnisse, Erklärungen, Diagnose

### Hinzugefügt
- **Kategorien und Summen für Ersparnisse** (`shared/.../SavingsCalculator.kt`). Jede Ersparnis hat
  eine Kategorie (Geld / Sonstiges) und einen Zeitraum (pro Tag / Woche / Monat). Summen werden als
  `Betrag pro Tag × rückfallfreie Zeit aller Versuche − Rückfallkosten` berechnet, insgesamt und für den
  aktuellen Kalendermonat. Gespartes Geld und gesparte Zeit werden auf den Karten des Hauptbildschirms
  und als Summenkarte auf dem Bildschirm „Ersparnisse“ angezeigt.
- **Rückfallkosten.** Das Erfassen eines Rückfalls öffnet ein Bottom Sheet mit optionalen Feldern für
  ausgegebenes Geld und aufgewendete Zeit. Sie werden in `Addiction.relapseCosts` gespeichert und von den
  Ersparnissen abgezogen.
- **Info-Schaltflächen (ⓘ)** in der oberen Leiste jedes Bildschirms sowie in den Rückfall- und
  Ersparnis-Dialogen (`utils/InfoUtils.kt`, Texte `info_*` in `strings.xml`).
- **Optionales Diagnoseprotokoll** (`utils/DiagnosticsLog.kt`, `SobrietyApp.kt`). Standardmäßig aus,
  anonym, nur auf dem Gerät gespeichert, aus den Einstellungen exportierbar.
- Unit-Tests für die Berechnung der Ersparnisse und für das Speichern der neuen Felder.

### Geändert
- Datenformat: zwei neue Schlüssel `savings_meta` und `relapse_costs`. Dateien älterer Versionen werden
  unverändert geladen; die Original-App ignoriert die neuen Schlüssel.
- Die Zeitauswahl für „Gesparte Zeit pro Tag“ öffnet sich beim aktuellen Wert.
- CI: veröffentlicht eine Version nur bei Pushes nach `master` oder bei von Hand gestarteten Builds;
  zeigt Compilerfehler und fehlgeschlagene Tests als Anmerkungen auf der Seite des Laufs.

## v10.1.0-neo.1 - Fehlerbehebungen und Code-Kommentare

### Behoben
- **Der Zähler zeigte einen Tag zu viel.** Die veröffentlichte v10.0.0 zählte Tage nach Kalenderdatum,
  Stunden aber nach verstrichener Zeit, sodass sie nach einem Rückfall um 22:00 Uhr um 01:00 Uhr
  „1 Tag 3 Stunden“ anzeigte. Alle Zeiteinheiten stammen jetzt aus einer Berechnung (`ElapsedTime`), die
  auch bei der Zeitumstellung (Sommerzeit) korrekt ist. Upstream hatte den Hauptteil im Februar 2023
  behoben, aber nie veröffentlicht.
- **Der Fortschrittsbalken für Tage** konnte bei manchen Startdaten über 100 % gehen; er nutzt jetzt
  die tatsächliche Länge des laufenden Monats.
- **Absturz bei jedem Start**, wenn die Einstellung „Anzahl der Rückfälle“ leer gelassen (oder auf eine
  riesige Zahl gesetzt) wurde. Die Einstellung wird jetzt geprüft, und ein ungültiger gespeicherter
  Wert fällt auf den Standardwert zurück.
- **Datenverlust / Absturzschleife, nachdem die App während des Speicherns beendet wurde.** Die
  Datendatei wird jetzt atomar geschrieben. Eine beschädigte Datei verhindert nicht mehr den Start der
  App: Sie wird als `Sobriety.cache.corrupt` aufbewahrt, und es wird eine Meldung angezeigt.
- **Import**: Eine defekte oder leere Datei bringt die App nicht mehr zum Absturz; beim Importieren
  bereits vorhandener Namen wird „Name (2)“ hinzugefügt, statt Duplikate anzulegen. **Export** kürzt
  jetzt die Zieldatei (kein übrig gebliebener Text beim Überschreiben einer längeren Datei).
- **Übersichtsbildschirm** zählte bei gestoppten Einträgen weiter und stürzte in der ersten Sekunde nach
  einem Rückfall ab (und bei einem Eintrag, der gestoppt wurde, bevor er begann).
- **Speicher-/Akku-Leck:** Jede Karte und der Übersichtsbildschirm starteten eine endlose
  Sekunden-Coroutine, die nie gestoppt wurde. Jetzt gibt es einen Timer pro Bildschirm, der nur läuft,
  solange der Bildschirm sichtbar ist.
- **Betrag der Ersparnis** akzeptiert ein Dezimalkomma („4,50“); früher führte das zum Absturz.
- **Meilensteine** nutzen dieselben Kalendermonate wie der Zähler (vorher 30,4375 Tage pro Monat),
  können 100 % nicht überschreiten, und eine riesige Zahl führt nicht mehr zum Absturz. Meilensteine
  gestoppter Einträge behalten ihren Fortschritt zum Zeitpunkt des Stopps.
- **Wartende („zukünftige“) Einträge** werden vom regulären Timer und beim Öffnen der App gestartet, und
  der neue Status wird gespeichert. Vorher wurde ein einmaliger `Handler` verwendet, der verloren ging,
  wenn der Bildschirm neu erstellt wurde.
- **Rückkehr, nachdem der App-Prozess beendet wurde:** Detailbildschirme (Übersicht, Verlauf, Notizen,
  Ersparnisse, Meilensteine) stürzten ab, weil die statische Liste leer war; jetzt laden sie die Daten
  neu.
- Tippen auf Schaltflächen während Listenänderungen (`adapterPosition == -1`) wird ignoriert, statt zum
  Absturz zu führen.
- Meilensteinliste: „5 Tage“ und „5 Wochen“ werden nicht mehr als derselbe Eintrag behandelt.

### Hinzugefügt
- Unit-Tests für die Zeitberechnung und das Datenmodell (`shared/src/commonTest`).
- „Problem melden“ in den Einstellungen öffnet die Issue-Seite dieses Forks.
- Erklärende Kommentare (KDoc) für alle Kotlin-Dateien, die Gradle-Dateien und das Manifest.
- `ARCHITECTURE.md`.
- Die CI baut bei jedem Push eine Debug-APK und veröffentlicht sie auf der Releases-Seite.

### Geändert
- App-Name „Sobriety Neo“, Application-ID `io.github.mircodhd.sobrietyneo` (wird neben dem Original
  installiert).
- Debug-Builds werden mit einem festen, öffentlichen Schlüssel signiert (`app/fork-debug.keystore`),
  damit Updates sich übereinander installieren lassen. Dieser Schlüssel darf nicht für Store-Versionen
  verwendet werden.
- Version `v10.1.0-neo.1` (versionCode 23).

### Bekannt / bewusst nicht geändert
- `allowBackup` ist weiterhin `true` (Android-Cloud-Sicherung); das ist eine Entscheidung zum
  Datenschutz, siehe den Kommentar in `AndroidManifest.xml`.
- Das Aussehen der App ist unverändert. Ein neues Design folgt in einem späteren Schritt.
