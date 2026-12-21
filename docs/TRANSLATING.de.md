# Sobriety Neo übersetzen

[English](TRANSLATING.md) | **Deutsch**

Die Texte der App sind Android-String-Ressourcen. Englisch (US) ist die Quelle; jede andere Sprache hat
daneben einen eigenen Ordner mit Dateien gleichen Namens:

| Quellordner | Was darin liegt |
|---|---|
| `app/src/main/res/values/` | fast alle Texte: `strings.xml`, `strings_*.xml`, `arrays.xml` |
| `app/src/classic/res/values/` | Texte, die nur die klassische Variante hat |
| `shared/src/androidMain/res/values/` | Meldungen des gemeinsamen Datenmoduls |

Eine Übersetzung liegt in `values-<code>/` (zum Beispiel `values-de/strings.xml`). Sprachen:
`de` Deutsch, `es` Spanisch, `pl` Polnisch, `uk` Ukrainisch, `ru` Russisch, `en-rGB` britisches
Englisch (nur die Strings, die vom US-Englisch abweichen), `tr` Türkisch (unvollständig, aus der
Original-App). Android zeigt die Sprache des Smartphones an oder die für die App gewählte
(Einstellungen → Darstellung → Sprache oder die Android-eigene Einstellung pro App). Eine neue Sprache
braucht außerdem einen Eintrag in `app_language_entries` / `app_language_values` (`values/arrays.xml`).

## Prüfen vor jedem Commit

```bash
python3 scripts/check_translations.py de      # oder ohne Argument für alle Sprachen
./gradlew :app:assembleNeoDebug :app:lintNeoDebug
```

Das Skript findet fehlende oder überzählige Strings, falsche Platzhalter, HTML-Tags, Pluralformen,
Array-Größen und nicht maskierte Apostrophe. „Gleich wie Englisch“ ist nur ein Hinweis (manche Wörter
sind gleich).

## Technische Regeln

- Übersetze nur den Text zwischen den Tags. Behalte jedes `name`, die Reihenfolge und den Sinn der
  Kommentare bei. Strings mit `translatable="false"` (Namen, Links) werden nicht in eine Übersetzung
  übernommen.
- Platzhalter bleiben genau so, wie sie sind, und behalten ihre Nummer: `%s`, `%d`, `%1$s`, `%2$s`, `%%`.
  Ihre Reihenfolge im Satz darf sich ändern (`%2$s … %1$s`), ihre Nummern nicht.
- Apostrophe werden als `\'` geschrieben, doppelte Anführungszeichen als `\"`, ein Zeilenumbruch als
  `\n` (wie im englischen Text).
- HTML-Tags (`<b>`, `<u>`, `<i>`, `<br>`, `&lt;b&gt;`) und `<![CDATA[ … ]]>` bleiben an ihrer Stelle,
  um die übersetzten Wörter herum.
- Arrays (`<string-array>`) behalten dieselbe Anzahl von Einträgen in derselben Reihenfolge.
- Pluralformen (`<plurals>`) brauchen die Mengenangaben der jeweiligen Sprache: Deutsch, Englisch:
  `one`, `other`; Spanisch: `one`, `many`, `other` (`many` = Millionen, denselben Text wie bei `other`
  verwenden); Polnisch, Ukrainisch, Russisch: `one`, `few`, `many`, `other` (`other` ist die Form für
  Brüche, z. B. „1,5 дня“, „1,5 dnia“). Einheiten in den Pluralformen für Zeitdauern haben keine
  Satzzeichen; Aufzählungen von Zeitdauern werden mit `duration_list_two / _middle / _last` gebildet,
  die die Satzzeichen der jeweiligen Sprache enthalten („2 Tage und 5 Sekunden“, kein Komma vor „und“).
- Pfeile (→), das Symbol ⓘ und Emojis bleiben, wie sie sind.

## Stil

- Schlichte, warme, ruhige und respektvolle Sprache. Die App unterstützt Menschen auf dem Weg aus der
  Sucht: keine Schuldzuweisungen, kein Moralisieren, keine medizinischen Versprechen, kein Slang.
  Bezeichne eine Person nie als „Süchtigen“ (englisch „addict“); sprich über die Gewohnheit.
- Sprich den Nutzer im Deutschen informell an (du, kleingeschrieben), im Spanischen (tú, neutrales
  internationales Spanisch, kein vosotros, keine regionalen Wörter) und im Polnischen (ty,
  kleingeschriebenes „twój“); im Ukrainischen (ви) und Russischen (вы) höflich, beide kleingeschrieben.
- **Geschlechtsneutral gegenüber dem Nutzer.** Vermeide Verben in der Vergangenheit und Adjektive, die
  das Geschlecht des Nutzers verlangen (polnisch „zapaliłeś“, spanisch „¿estás listo?“; ukrainisch
  „ви зробили“ und russisch „вы сделали“ sind in Ordnung): Formuliere stattdessen mit Substantiven,
  Infinitiven oder unpersönlichen Formen.
- Kurz, wo das Englische kurz ist: Beschriftungen der unteren Leiste (`section_*`, höchstens etwa
  12 Zeichen), Schaltflächen, Chips, Tabs, Widget-Texte und Titel von Benachrichtigungen müssen auf ein
  kleines Smartphone passen.
- Verwende für Systemdinge die Wörter, die Android selbst in der jeweiligen Sprache verwendet
  (Einstellungen, Benachrichtigungen, Displaysperre, Bitte nicht stören, Bildschirmfreigabe,
  Material You, Live-Updates, Widgets).
- Produktnamen bleiben erhalten: Sobriety Neo, Sobriety Neo Classic, Sobriety, GitHub, Android,
  Material You.
- Die Hilfetexte (`info_*`) erklären Funktionen in ganzen Sätzen; behalte jede Information bei, kürze
  nicht.

## Glossar

Ein Begriff pro Konzept, in jeder Datei derselbe. Die Tabelle ist der vereinbarte Ausgangspunkt; ändere
einen Begriff nur überall gleichzeitig.

| Englisch | Deutsch | Spanisch | Polnisch | Ukrainisch | Russisch |
|---|---|---|---|---|---|
| entry (eine erfasste Sucht oder Gewohnheit) | Eintrag | entrada | wpis | запис | запись |
| relapse | Rückfall | recaída | nawrót | зрив | срыв |
| craving | Verlangen | ansia | głód | тяга | тяга |
| streak | Serie | racha | seria | серія | серия |
| attempt | Versuch | intento | próba | спроба | попытка |
| milestone | Meilenstein | hito | kamień milowy | віха | веха |
| badge | Abzeichen | insignia | odznaka | відзнака | награда |
| daily check-in | täglicher Check-in | registro diario | codzienny check-in | щоденна відмітка | ежедневная отметка |
| savings | Ersparnisse | ahorros | oszczędności | заощадження | сбережения |
| Help now | Soforthilfe | Ayuda ahora | Szybka pomoc | Допомога зараз | Помощь сейчас |
| trigger | Auslöser | desencadenante | wyzwalacz | тригер | триггер |
| reasons (fürs Aufhören) | Gründe | motivos | powody | причини | причины |
| app lock | App-Sperre | bloqueo de la app | blokada aplikacji | блокування застосунку | блокировка приложения |
| export / import | Export / Import | exportar / importar | eksport / import | експорт / імпорт | экспорт / импорт |
| backup | Sicherung | copia de seguridad | kopia zapasowa | резервна копія | резервная копия |
| widget | Widget | widget | widżet | віджет | виджет |
| timeline | Verlauf | historial | oś czasu | хронологія | хронология |
| counter (Bereich) | Zähler | contadores | liczniki | лічильники | счётчики |
| progress (Bereich) | Fortschritt | progreso | postępy | прогрес | прогресс |
