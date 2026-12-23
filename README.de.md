# Sobriety Neo

[English](README.md) | **Deutsch**

**Ein Begleiter auf dem Weg aus der Sucht für Android: privat, offline und kostenlos.**

Sobriety Neo zeigt dir, wie lange du schon auf etwas verzichtest, das du aufgeben möchtest. Die App
zeigt die Zeit seit deinem letzten Rückfall, einen Countdown bis zu deinem nächsten Meilenstein, was du
an Geld und Zeit gespart hast, Statistiken mit Diagrammen, Tagesnotizen und einen Verlauf – geordnet
so, wie du es selbst einrichtest. Alle Daten bleiben auf deinem Gerät. Es gibt keine Werbung, keine
Tracker, keine Konten und keine Abos.

Sobriety Neo ist ein Community-Fork von **[Sobriety](https://github.com/seaglade/Sobriety)** von
[seaglade](https://github.com/seaglade) und den weiteren Mitwirkenden. Die Original-App ist eine
großartige Arbeit und die Grundlage für alles hier. Ihre letzte Version (v10.0.0) erschien im
Januar 2023, und das Repository wurde seit Ende 2024 nicht mehr aktualisiert. Dieser Fork macht dort
weiter, wo sie aufgehört hat: Er behebt Fehler, dokumentiert den Code und ergänzt Schritt für Schritt
neue Funktionen.

[![Neueste Version](https://img.shields.io/github/v/release/MircoDHD/Sobriety-Neo?label=Version)](https://github.com/MircoDHD/Sobriety-Neo/releases/latest)
[![Android 12+ (Neo), 8.0+ (Classic)](https://img.shields.io/badge/Android-12%2B%20%28Neo%29%20%C2%B7%208.0%2B%20%28Classic%29-3DDC84?logo=android&logoColor=white)](#download-und-installation)
[![Datenschutz: keine Tracker, offline](https://img.shields.io/badge/Datenschutz-keine%20Tracker%20%C2%B7%20offline-2ea44f)](#sobriety-neo)
[![Android CI](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/ci.yml/badge.svg)](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/ci.yml)
[![Lint](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/lint.yml/badge.svg)](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/lint.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MircoDHD/Sobriety-Neo"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Holen mit Obtainium" height="54"></a>

<table>
  <tr>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/01-counters.png" width="240" alt="Zähler: drei Einträge mit der Zeit seit dem letzten Rückfall und den Ersparnissen"><br><sub><b>Zähler</b></sub></td>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/02-check-in.png" width="240" alt="Check-in: Stimmung des Tages und Check-ins in Folge"><br><sub><b>Täglicher Check-in</b></sub></td>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/03-help-reasons.png" width="240" alt="Hilfe: ein ermutigender Fakt, deine eigenen Gründe und die Atemübung"><br><sub><b>Hilfe in schweren Momenten</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/04-cravings-log.png" width="240" alt="Cravings: Liste der notierten Cravings mit Auslösern"><br><sub><b>Craving-Protokoll</b></sub></td>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/05-log-a-craving.png" width="240" alt="Ein Craving mit Stärke und Auslöser notieren"><br><sub><b>Craving notieren</b></sub></td>
    <td align="center" width="33%"><img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/06-progress-statistics.png" width="240" alt="Fortschritt: Streaks, Rückfälle pro Monat und Abzeichen"><br><sub><b>Fortschritt und Abzeichen</b></sub></td>
  </tr>
</table>

<sub>Screenshots von Sobriety Neo (dunkles Design mit echtem Schwarz). Die App ist auf Deutsch zu sehen, mit erfundenen Beispieldaten.<br>
Die Screenshots zeigen die Neo-Variante; Sobriety Neo Classic behält das Aussehen der Original-App.</sub>

---

## Inhalt

- [Download und Installation](#download-und-installation)
- [Daten aus der Original-App mitnehmen](#daten-aus-der-original-app-mitnehmen)
- [Neuerungen und Fehlerbehebungen](#neuerungen-und-fehlerbehebungen)
- [Diagnose (optional)](#diagnose-optional)
- [Roadmap](#roadmap)
- [Wie dieses Projekt entsteht](#wie-dieses-projekt-entsteht)
- [Haftungsausschluss](#haftungsausschluss)
- [Danke](#danke)
- [Lizenz](#lizenz)

---

## Download und Installation

1. Öffne die [Releases-Seite](https://github.com/MircoDHD/Sobriety-Neo/releases) auf deinem Smartphone.
2. Tippe auf den neuesten Eintrag und lade die `.apk`-Datei der gewünschten Variante herunter:
   - **`…-neo-release.apk` – Sobriety Neo** (benötigt **Android 12** oder neuer): das neue Aussehen
     mit Bereichen, Fortschrittsringen und vielen Optionen.
   - **`…-classic-release.apk` – Sobriety Neo Classic** (benötigt **Android 8.0** oder neuer): das
     Aussehen der Original-App, mit allen neuen Funktionen, die dazu passen. Wähle diese Variante,
     wenn dein Smartphone Android 8 bis 11 nutzt.
3. Öffne die Datei. Android fragt eventuell, ob dein Browser oder Dateimanager Apps installieren darf.

Beide Varianten lassen sich nebeneinander installieren, jede hat aber ihre eigenen Daten. Um deine
Einträge von der einen in die andere zu übertragen, nutze **Einstellungen → Daten → Exportieren /
Importieren**.

**Du kommst von einer Vorschauversion (v10.2.0 oder v11.0.0 Vorschau, `…-debug.apk`)?** Ab v11.0.0
ist die App mit einem eigenen privaten Schlüssel signiert, deshalb kann Android sie nicht über eine
Vorschauversion installieren. Exportiere zuerst deine Daten (**Einstellungen → Daten → Exportieren**),
deinstalliere die Vorschau, installiere die neue Version und importiere die Datei. Spätere Updates
installieren sich wieder ganz normal.

Sobriety Neo hat eine eigene App-ID (`io.github.mircodhd.sobrietyneo`). Sie wird **neben** der
Original-App Sobriety installiert und ersetzt oder verändert diese nicht.

## Daten aus der Original-App mitnehmen

1. In der Original-App Sobriety: **Settings → Data → Export**, und die Datei speichern.
2. In Sobriety Neo: **Einstellungen → Daten → Importieren**, und diese Datei auswählen.

Deine Einträge werden zu Sobriety Neo hinzugefügt. Gibt es schon einen Eintrag mit demselben Namen,
wird der importierte umbenannt, zum Beispiel in „Rauchen (2)“, sodass nichts überschrieben wird.

---

## Neuerungen und Fehlerbehebungen

**v12.2.0: Hilfe, die zu dir passt, eine neue Atemübung und aufgeräumte Karten**
- **Gut zu wissen.** Die Soforthilfe beginnt mit kurzen, ermutigenden Fakten darüber, was nach dem
  Aufhören besser wird, jeweils mit Quelle. Wähle deine Themen (Rauchen, Alkohol, Cannabis, Kokain,
  Glücksspiel, Pornos, Gaming und mehr); viele Fakten sind konkrete Etappen, zum Beispiel
  Nikotin-Rezeptoren, die nach 6 bis 12 Wochen wieder normal sind.
- **Deine eigene Soforthilfe.** Zieh die Karten in deine eigene Reihenfolge und blende aus, was du
  nicht nutzt.
- **Neue Atemübung.** Fünf Rhythmen (Ruhig, Gleichmäßig, 4-7-8, Box, Seufzer), als Ring oder
  Quadrat, dessen Farbe mit jeder Phase wechselt; 1 bis 5 Minuten.
- **Aufgeräumte Zählerkarten.** Deine Ersparnisse in einem eigenen Band, alle Aktionen mit Namen
  unter „Mehr“ und eine Aktion deiner Wahl als Schnellzugriff auf der Karte.
- **Flüssigere Bewegungen.** Eine gleitende Leiste unten, wachsende Balken, hochzählende Zahlen und
  mehr; die Geschwindigkeit lässt sich in den Einstellungen wählen.
- **Natürlicheres Deutsch.** Alle deutschen Texte klingen jetzt nach Alltagsdeutsch.

**Behoben**
- Die Zeit auf einer Karte bricht nicht mehr zwischen Zahl und Einheit um („6 Stunden“ bleibt
  zusammen).

Frühere Versionen: [Versionsgeschichte](docs/RELEASE-HISTORY.de.md). Alle Details:
[CHANGELOG-FORK.md](CHANGELOG-FORK.de.md).

<!--
  Ab dem nächsten Update zeigt dieser Abschnitt nur die neueste Version: „**vX.Y.Z: Titel**“, was
  neu ist, dann „**Behoben**“ mit den Fehlern früherer Versionen, die sie behebt. Verschiebe den
  Eintrag der vorherigen Version nach docs/RELEASE-HISTORY.md (neueste zuerst), wenn hier eine neue
  Version hinzukommt.
-->

---

## Roadmap

Die Arbeit erfolgt in Stufen. Jede Stufe wird auf einem echten Gerät getestet, bevor die nächste beginnt.
Abgeschlossene Stufen (Details in [docs/ROADMAP.md](docs/ROADMAP.de.md)):

- ✅ [Stufe 1: Fehlerbehebungen und Dokumentation](docs/ROADMAP.de.md#stufe-1-fehlerbehebungen-und-dokumentation) (v10.1.0)
- ✅ [Stufe 2: Ersparnisse, Erklärungen und Diagnose](docs/ROADMAP.de.md#stufe-2-ersparnisse-erklärungen-und-diagnose) (v10.2.0 Vorschau)
- ✅ [Stufe 3: Anzeigeoptionen, Statistik und ein neues Aussehen](docs/ROADMAP.de.md#stufe-3-anzeigeoptionen-statistik-und-ein-neues-aussehen) (v11.0.0)
- ✅ [Stufe 4: Rückfälle zu jedem Zeitpunkt, Widgets, Anleitungen, Benachrichtigungen, App-Sperre](docs/ROADMAP.de.md#stufe-4-rückfälle-zu-jedem-zeitpunkt-widgets-anleitungen-benachrichtigungen-app-sperre) (v11.1.0)
- ✅ [Stufe 5: Weitere Funktionen](docs/ROADMAP.de.md#stufe-5-weitere-funktionen) (v12.0.0)
- ✅ [Stufe 5.1: Noch mehr Funktionen](docs/ROADMAP.de.md#stufe-51-noch-mehr-funktionen) (v12.1.0)
- ✅ [Stufe 5.2: Hilfe, die zu dir passt](docs/ROADMAP.de.md#stufe-52-hilfe-die-zu-dir-passt) (v12.2.0)

### Was als Nächstes kommt

**Bald**
- **Gesunde Gewohnheiten, die dir helfen.** Erfasse gesunde Gewohnheiten (zum Beispiel Joggen,
  Meditation, kalt duschen) einmal für alle Einträge. Für jeden Eintrag bewertest du, wie gut eine
  Gewohnheit gegen Cravings hilft, zusammen mit deiner Stimmung. Mit der Zeit zeigt die App, ob eine
  Gewohnheit vor einem Rückfall ausgeübt (oder ausgelassen) wurde und ob sie geholfen hat, sodass du
  die Muster erkennen kannst, die zu einem Rückfall führen.

**Irgendwann**
- Weitere Übersetzungen

**Ideen für später**
- Persönliche Herausforderungen, zum Beispiel „30 Tage“

Die Roadmap ist ein Plan, kein Versprechen. Prioritäten können sich ändern.

---

## Diagnose (optional)

Sobriety Neo kann auf deinem Smartphone ein anonymes technisches Protokoll führen. Es ist
**standardmäßig ausgeschaltet** und dient nur dazu, Leistungsprobleme und Abstürze zu finden.

- Einschalten unter **Einstellungen → Diagnose → Diagnoseprotokolle aufzeichnen**.
- Aufgezeichnet werden: Startzeit und Ladezeiten der Bildschirme, wie lange Speichern und Laden
  dauern, die Anzahl der Einträge, ob der Zähler flüssig läuft, Abstürze (nur Fehlertyp und
  Codestelle) und dass ein Craving eingetragen wurde („Craving 1“, „Craving 2“, ohne Uhrzeit und
  Inhalt).
- Nie aufgezeichnet werden: Namen deiner Einträge, Notizen, Beträge, Rückfalldaten oder irgendetwas,
  das dich oder dein Smartphone identifiziert.
- Das Protokoll bleibt auf deinem Smartphone (max. 256 KB). Es verlässt dein Smartphone nur, wenn du es
  exportierst (**Einstellungen → Diagnose → Diagnoseprotokolle exportieren**) und selbst an jemanden
  schickst.

---

## Wie dieses Projekt entsteht

Dieses Projekt ist **vibe-coded**. Die meisten Codeänderungen wurden mithilfe eines KI-Programmierassistenten
geschrieben. Ich beschreibe, was ich möchte, prüfe das Ergebnis und teste es auf meinem eigenen
Smartphone. Jede Änderung durchläuft den automatischen Build, und die zentrale Zeitberechnung hat
eigene Unit-Tests.

Sobriety Neo wird **hauptsächlich für meinen eigenen Gebrauch** entwickelt. Ich teile es, weil es auch
für andere nützlich sein kann. Fehlerberichte und Vorschläge sind in den
[Issues](https://github.com/MircoDHD/Sobriety-Neo/issues) willkommen, ich kann aber weder Support noch
Fehlerbehebungen oder einen festen Veröffentlichungsplan versprechen.

---

## Haftungsausschluss

**Die Nutzung dieser App erfolgt auf eigene Gefahr.**

- Sobriety Neo wird **„wie besehen“ und ohne jede Gewährleistung** bereitgestellt, weder ausdrücklich
  noch stillschweigend, einschließlich, aber nicht beschränkt auf die Gewährleistung der
  Marktgängigkeit und der Eignung für einen bestimmten Zweck. Siehe Abschnitte 15 und 16 der
  [GNU General Public License v3](LICENSE).
- Die Autoren und Mitwirkenden haften in keinem Fall für Ansprüche, Schäden oder sonstige Haftung,
  die aus der Nutzung dieser App entstehen, einschließlich Datenverlust.
- **Diese App ist kein Medizinprodukt und bietet keine medizinische, psychologische oder
  therapeutische Beratung.** Sie ist ein persönliches Werkzeug zur Aufzeichnung und kein Ersatz für
  professionelle Hilfe.
- **Wenn du mit einer Sucht kämpfst oder dich in einer Krise befindest, wende dich bitte** an eine
  Ärztin oder einen Arzt, eine Beratungsstelle, eine Selbsthilfegruppe oder an den Notruf in deinem Land.
- Alle Daten werden nur auf deinem Gerät gespeichert. Für deine Sicherungen bist du selbst
  verantwortlich. Nutze regelmäßig **Einstellungen → Daten → Exportieren**.
- Dies ist ein inoffizieller Fork. Er steht in keiner Verbindung zu den Autoren der Original-App
  Sobriety und wird von ihnen weder empfohlen noch unterstützt. Bitte melde Probleme mit Sobriety Neo
  nicht beim Originalprojekt.

> **Hinweis zur Übersetzung:** Maßgeblich für die Lizenzbedingungen ist der englische Originaltext
> der [GNU General Public License v3](LICENSE).

---

## Danke

Ein großes und herzliches Dankeschön an **[seaglade](https://github.com/seaglade)** für die Entwicklung
von Sobriety und an alle, die zum Originalprojekt beigetragen haben. Sobriety wurde mit
einem klaren und freundlichen Ziel entwickelt: ein Werkzeug für den Weg aus der Sucht, das kostenlos
ist, deine Privatsphäre respektiert und nie an den Schwierigkeiten von Menschen verdient. Diesen Fork
gibt es, weil diese Arbeit so gut war, dass es sich lohnte, sie fortzusetzen.

Danke an alle, die zum Originalprojekt beigetragen haben, darunter (nach GitHub-Benutzername):

- [seaglade](https://github.com/seaglade), Entwicklung und Pflege
- [unbiaseduser-github](https://github.com/unbiaseduser-github)
- [cubandle](https://github.com/cubandle)
- [mvnowak](https://github.com/mvnowak)
- [CastelJeremy](https://github.com/CastelJeremy)
- [Eric-Jim-Lab](https://github.com/Eric-Jim-Lab)
- [Poussinou](https://github.com/Poussinou)
- [Donnnno](https://github.com/Donnnno), für das Sobriety-Symbol im Icon-Pack [Arcticons](https://github.com/Donnnno/Arcticons)
- und alle anderen, die Code, Übersetzungen, Fehlerberichte und Ideen beigesteuert haben

Die README des Originalprojekts, einschließlich der Geschichte, wie Sobriety entstand, ist unverändert
in [docs/ORIGINAL-README.md](docs/ORIGINAL-README.md) erhalten.

---

## Lizenz

Sobriety Neo ist freie Software und steht unter der **GNU General Public License v3.0**, derselben
Lizenz wie die Original-App Sobriety. Siehe [LICENSE](LICENSE).

Du darfst die App nutzen, untersuchen, weitergeben und verändern. Wenn du eine veränderte Version
verbreitest, muss sie ebenfalls unter der GPL v3 stehen und ihr Quellcode muss verfügbar sein.

Copyright © die Autoren und Mitwirkenden der Original-App Sobriety.
Änderungen © 2026 MircoDHD.
