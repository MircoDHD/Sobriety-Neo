# Translating Sobriety Neo

**English** | [Deutsch](TRANSLATING.de.md)

The app's texts are Android string resources. English (US) is the source; every other language
has its own folder next to it with files of the same names:

| Source folder | What is in it |
|---|---|
| `app/src/main/res/values/` | almost all texts: `strings.xml`, `strings_*.xml`, `arrays.xml` |
| `app/src/classic/res/values/` | texts of the classic variant only |
| `shared/src/androidMain/res/values/` | messages of the shared data module |

A translation lives in `values-<code>/` (for example `values-de/strings.xml`). Languages:
`de` German, `es` Spanish, `pl` Polish, `uk` Ukrainian, `ru` Russian, `en-rGB` British English
(only the strings that differ from US English), `tr` Turkish (incomplete, from the original app).
Android shows the language of the phone, or the one chosen for the app (Settings → Appearance →
Language, or Android's own per-app setting). A new language also needs an entry in
`app_language_entries` / `app_language_values` (`values/arrays.xml`).

## Check before every commit

```bash
python3 scripts/check_translations.py de      # or no argument for all languages
./gradlew :app:assembleNeoDebug :app:lintNeoDebug
```

The script finds missing or extra strings, wrong placeholders, HTML tags, plural forms, array
sizes and unescaped apostrophes. "Same as English" is only a note (some words are the same).

## Technical rules

- Translate only the text between the tags. Keep every `name`, the order and the comments' meaning.
  Strings marked `translatable="false"` (names, links) are not copied into a translation.
- Placeholders stay exactly as they are and keep their number: `%s`, `%d`, `%1$s`, `%2$s`, `%%`.
  Their order may change in the sentence (`%2$s … %1$s`), their numbers may not.
- Apostrophes are written `\'`, double quotes `\"`, a line break `\n` (as in the English text).
- HTML tags (`<b>`, `<u>`, `<i>`, `<br>`, `&lt;b&gt;`) and `<![CDATA[ … ]]>` stay where they are,
  around the translated words.
- Arrays (`<string-array>`) keep the same number of items in the same order.
- Plurals (`<plurals>`) need the quantities of the language: German, English: `one`, `other`;
  Spanish: `one`, `many`, `other` (`many` = millions, use the same text as `other`); Polish,
  Ukrainian, Russian: `one`, `few`, `many`, `other` (`other` is the form for fractions, e.g.
  "1,5 дня", "1,5 dnia"). Units in the duration plurals have no punctuation;
  lists of durations are built with `duration_list_two / _middle / _last`, which hold the
  language's own punctuation ("2 Tage und 5 Sekunden", no comma before "und").
- Arrows (→), the ⓘ symbol and emoji stay as they are.

## Style

- Plain, warm, calm and respectful language. The app supports people in recovery: no blame, no
  moralising, no medical promises, no slang. Never call a person an "addict"; talk about the habit.
- Address the user informally in German (du, lower case), Spanish (tú, neutral international
  Spanish, no vosotros, no regional words) and Polish (ty, lower case "twój"); politely in
  Ukrainian (ви) and Russian (вы), both lower case.
- **Gender-neutral towards the user.** Avoid past-tense verbs and adjectives that need the user's
  gender (Polish "zapaliłeś", Ukrainian "ви зробили" is fine, Russian "вы сделали" is fine,
  Spanish "¿estás listo?"): rephrase with nouns, infinitives or impersonal forms.
- Short where the English is short: bottom bar labels (`section_*`, about 12 characters at most),
  buttons, chips, tabs, widget texts and notification titles must fit on a small phone.
- Use the words Android itself uses in that language for system things (Settings, notifications,
  screen lock, Do not disturb, screen sharing, Material You, Live Updates, widgets).
- Product names stay: Sobriety Neo, Sobriety Neo Classic, Sobriety, GitHub, Android, Material You.
- The help texts (`info_*`) explain features in full sentences; keep every fact, do not shorten.

## Glossary

One term per concept, the same in every file. The table is the agreed starting point; change a
term only everywhere at once.

| English | German | Spanish | Polish | Ukrainian | Russian |
|---|---|---|---|---|---|
| entry (one tracked addiction or habit) | Eintrag | entrada | wpis | запис | запись |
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
| reasons (for quitting) | Gründe | motivos | powody | причини | причины |
| app lock | App-Sperre | bloqueo de la app | blokada aplikacji | блокування застосунку | блокировка приложения |
| export / import | Export / Import | exportar / importar | eksport / import | експорт / імпорт | экспорт / импорт |
| backup | Sicherung | copia de seguridad | kopia zapasowa | резервна копія | резервная копия |
| widget | Widget | widget | widżet | віджет | виджет |
| timeline | Verlauf | historial | oś czasu | хронологія | хронология |
| counter (section) | Zähler | contadores | liczniki | лічильники | счётчики |
| progress (section) | Fortschritt | progreso | postępy | прогрес | прогресс |
