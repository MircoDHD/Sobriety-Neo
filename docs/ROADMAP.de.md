# Roadmap: abgeschlossene Stufen

[English](ROADMAP.md) | **Deutsch**

Die Arbeit erfolgt in Stufen. Jede Stufe wird auf einem echten Gerät getestet, bevor die nächste beginnt.
Diese Datei enthält die Details der abgeschlossenen Stufen; was noch kommt, steht in der
[README](../README.de.md#roadmap).

## Stufe 1: Fehlerbehebungen und Dokumentation
Abgeschlossen in v10.1.0. Alles, was unter [v10.1.0: was behoben wurde](RELEASE-HISTORY.de.md#v1010-was-behoben-wurde) aufgeführt ist.

## Stufe 2: Ersparnisse, Erklärungen und Diagnose
Abgeschlossen in v10.2.0 (Vorschau). Alles, was unter [v10.2.0](RELEASE-HISTORY.de.md#v1020-vorschau) aufgeführt ist.

## Stufe 3: Anzeigeoptionen, Statistik und ein neues Aussehen
Abgeschlossen in v11.0.0. Alles, was unter [v11.0.0](RELEASE-HISTORY.de.md#v1100-das-neue-aussehen) aufgeführt ist. Beide Varianten erhalten die
Anzeigeoptionen, den Countdown bis zum Meilenstein, die Statistik und die Standard-Meilensteine; das
neue Aussehen bringt zusätzlich Tabs, die neuen Karten, wählbare Schaltflächen und das echte Schwarz
als Design.

## Stufe 4: Rückfälle zu jedem Zeitpunkt, Widgets, Anleitungen, Benachrichtigungen, App-Sperre
Abgeschlossen in v11.1.0. Alles, was unter
[v11.1.0](RELEASE-HISTORY.de.md#v1110-rückfälle-zu-jedem-zeitpunkt-widgets-benachrichtigungen-und-eine-app-sperre) aufgeführt ist:

| | Funktion |
|:-:|---|
| ![1](https://img.shields.io/badge/1-2ea44f?style=flat-square) | ✅ Einen Rückfall zu einem gewählten Datum und einer gewählten Uhrzeit erfassen und frühere Einträge bearbeiten oder löschen |
| ![2](https://img.shields.io/badge/2-55b33c?style=flat-square) | ✅ Widget für den Startbildschirm (auch für das Außendisplay von Klapp-Smartphones) |
| ![3](https://img.shields.io/badge/3-80c22a?style=flat-square) | ✅ Die Serie auf verschiedene Arten anzeigen, zum Beispiel als Gesamtzahl der Tage („45 Tage“) |
| ![4](https://img.shields.io/badge/4-aacf1c?style=flat-square) | ✅ Anleitungen beim ersten Start, aufgeteilt in kurze Themen, überspringbar und in den Einstellungen erneut aufrufbar |
| ![5](https://img.shields.io/badge/5-d4d212?style=flat-square) | ✅ Benachrichtigung, wenn ein Meilenstein erreicht ist |
| ![6](https://img.shields.io/badge/6-f1c40f?style=flat-square) | ✅ App-Sperre mit PIN oder Fingerabdruck |

## Stufe 5: Weitere Funktionen
Abgeschlossen in v12.0.0 (siehe die [Versionsgeschichte](RELEASE-HISTORY.de.md#v1200-hilfe-in-schweren-momenten-täglicher-check-in-verlangen-protokoll-und-ein-neuer-hauptbildschirm)).

**Geplant**
- ✅ Abzeichen für Erreichtes
- ✅ Ein Bildschirm „Soforthilfe“ für schwierige Momente: deine persönlichen Gründe, Atemübung, Ideen zur Ablenkung
- ✅ Täglicher Check-in mit Stimmung und einer kurzen Notiz
- ✅ Verlangen-Protokoll: wann, wie stark, was es ausgelöst hat

**Außerdem umgesetzt**
- ✅ Die Teile der App ausschalten, die du nicht brauchst (Einstellungen → Funktionen)
- ✅ Neuer Hauptbildschirm mit Bereichen am unteren Rand: Zähler, Check-in, Hilfe, Verlangen, Fortschritt
- ✅ Modernes Material-3-Aussehen mit abgerundeten Formen, federnden Animationen und Einstellungen in Gruppen
- ✅ Gebaut für Android 17: Edge-to-Edge, vorausschauende Zurück-Geste, große Bildschirme (Tablets, Foldables)
- ✅ Warte-Timer als Live-Update, spürbares Atmen, Widgets in Material-You-Farben
- ✅ Datenschutz: die App beim Teilen des Bildschirms ausblenden, Sicherungen nur verschlüsselt

## Stufe 5.1: Noch mehr Funktionen
Abgeschlossen in v12.1.0 (siehe die [Versionsgeschichte](RELEASE-HISTORY.de.md#v1210-deine-sprache-passwortgeschützte-und-automatische-sicherungen)).

**Geplant**
- ✅ Passwortgeschützter Export: die Sicherungsdatei, verschlüsselt mit deinem eigenen Passwort
  (AES-256-GCM, Schlüssel abgeleitet mit PBKDF2-HMAC-SHA256), damit sie privat bleibt, egal wo du sie
  aufbewahrst
- ✅ Automatische lokale Sicherungen: nachts, beim Laden und bei ausgeschaltetem Bildschirm (alles
  einstellbar), verschlüsselt mit deinem Passwort
- ✅ Übersetzungen: Deutsch, Spanisch, Polnisch, Ukrainisch, Russisch und Englisch (US und UK).
  Sobriety Neo nutzt die Sprache des Smartphones; ab Android 13 kannst du in den Android-Einstellungen
  eine andere Sprache nur für die App wählen (Einstellungen → Darstellung → „Sprache in den
  Android-Einstellungen“ öffnet sie). Sobriety Neo Classic hat eine eigene Sprachliste unter
  Einstellungen → Darstellung → Sprache

**Außerdem umgesetzt**
- ✅ Die Bereiche wechseln beim Scrollen nach oben oder unten nicht mehr versehentlich (Sobriety Neo)

## Stufe 5.2: Hilfe, die zu dir passt
Abgeschlossen in v12.2.0 (siehe die [Versionsgeschichte](RELEASE-HISTORY.de.md#v1220-hilfe-die-zu-dir-passt-eine-neue-atemübung-und-aufgeräumte-karten)).

- ✅ „Gut zu wissen“: ermutigende Fakten mit Quellen in der Soforthilfe, zu den Themen deiner Wahl,
  viele davon konkrete Etappen der Erholung; ein Schalter für allgemeine Fakten
- ✅ Karten der Soforthilfe anordnen und ausblenden
- ✅ Neue Atemübung: fünf Rhythmen, Ring oder Quadrat, Farben je Phase, 1 bis 5 Minuten
- ✅ Aufgeräumte Zählerkarten: Ersparnis-Band, „Mehr“-Menü mit Namen, optionaler Schnellzugriff
- ✅ Flüssigere Bewegungen mit einstellbarer Animationsgeschwindigkeit
- ✅ Natürlichere deutsche Texte

## Stufe 5.3: Gesunde Gewohnheiten
Abgeschlossen in v12.3.0 (siehe die [README](../README.de.md#neuerungen-und-fehlerbehebungen)).

**Geplant**
- ✅ Gesunde Gewohnheiten, einmal für alle Einträge erfasst, mit Stärke, Tagen in Folge und Kalender
- ✅ Für jeden Eintrag bewerten, ob eine Gewohnheit gegen ein Craving geholfen hat
- ✅ Stimmung und Rückfälle an Tagen mit und ohne Gewohnheit vergleichen

**Außerdem umgesetzt**
- ✅ Gewohnheiten in der Soforthilfe, als Widget und mit Erinnerungen; der Tag kann bis 3 Uhr dauern
- ✅ Übersicht eines Eintrags mit Ersparnissen, Statistik und wählbarer Zeitanzeige
- ✅ Lautlose Benachrichtigungen für Meilensteine und automatische Backups
