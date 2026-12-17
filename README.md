# Sobriety Neo

**A recovery companion for Android: private, offline and free.**

Sobriety Neo tracks how long you have stayed away from anything you want to quit. It shows the time
since your last relapse, a countdown to your next milestone, what you have saved in money and time,
statistics with charts, daily notes and a timeline, organized in tabs you set up yourself.
All data stays on your device. There are no ads, no trackers, no accounts and no subscriptions.

Sobriety Neo is a community fork of **[Sobriety](https://github.com/seaglade/Sobriety)** by
[seaglade](https://github.com/seaglade) and its contributors. The original app is a wonderful piece of work and the foundation of everything
here. Its last release (v10.0.0) was published in January 2023 and the repository has not been updated
since the end of 2024. This fork continues where it left off: it fixes bugs, documents the code and adds
new features step by step.

[![Android CI](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/ci.yml/badge.svg)](https://github.com/MircoDHD/Sobriety-Neo/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

---

## Contents

- [Download and install](#download-and-install)
- [Moving your data from the original app](#moving-your-data-from-the-original-app)
- [What's new and fixed](#whats-new-and-fixed)
- [Diagnostics (optional)](#diagnostics-optional)
- [Roadmap](#roadmap)
- [How this project is made](#how-this-project-is-made)
- [Disclaimer](#disclaimer)
- [Thank you](#thank-you)
- [License](#license)

---

## Download and install

1. Open the [Releases page](https://github.com/MircoDHD/Sobriety-Neo/releases) on your phone.
2. Tap the newest entry and download the `.apk` file of the variant you want:
   - **`…-neo-release.apk` – Sobriety Neo** (needs **Android 12** or newer): the new look with
     sections, progress rings and many options.
   - **`…-classic-release.apk` – Sobriety Neo Classic** (needs **Android 8.0** or newer): the look
     of the original app, with all the new features that fit into it. Choose this one if your phone
     runs Android 8 to 11.
3. Open the file. Android may ask you to allow installing apps from your browser or file manager.

Both variants can be installed side by side, but each keeps its own data. To move your entries from
one to the other, use **Settings → Data → Export / Import**.

**Coming from a preview version (v10.2.0 or v11.0.0 preview, `…-debug.apk`)?** From v11.0.0 on the
app is signed with its own private key, so Android can not install it over a preview. Export your
data first (**Settings → Data → Export**), uninstall the preview, install the new version and import
the file. Later updates install normally again.

Sobriety Neo has its own app ID (`io.github.mircodhd.sobrietyneo`). It installs **next to** the original
Sobriety app and does not replace or touch it.

## Moving your data from the original app

1. In the original Sobriety app: **Settings → Data → Export**, and save the file.
2. In Sobriety Neo: **Settings → Data → Import**, and choose that file.

Your entries are added to Sobriety Neo. If an entry with the same name already exists, the imported
one is renamed, for example "Smoking (2)", so nothing is overwritten.

---

## What's new and fixed

**New in v12.0.0: help in hard moments, daily check-in, craving log and a new main screen**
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

Earlier versions: [release history](docs/RELEASE-HISTORY.md). All details:
[CHANGELOG-FORK.md](CHANGELOG-FORK.md).

<!--
  From the next update on, this section shows only the newest version: "**vX.Y.Z: title**", what
  is new, then "**Fixed**" with the bugs of earlier versions that it fixes. Move the previous
  version's entry to docs/RELEASE-HISTORY.md (newest first) when a new version is added here.
-->

---

## Roadmap

The work is done in stages. Each stage is tested on a real device before the next one starts.
Finished stages (details in [docs/ROADMAP.md](docs/ROADMAP.md)):

- ✅ [Stage 1: Bug fixes and documentation](docs/ROADMAP.md#stage-1-bug-fixes-and-documentation) (v10.1.0)
- ✅ [Stage 2: Savings, explanations and diagnostics](docs/ROADMAP.md#stage-2-savings-explanations-and-diagnostics) (v10.2.0 preview)
- ✅ [Stage 3: Display options, statistics and a new look](docs/ROADMAP.md#stage-3-display-options-statistics-and-a-new-look) (v11.0.0)
- ✅ [Stage 4: Relapses at any time, widgets, tutorials, notifications, app lock](docs/ROADMAP.md#stage-4-relapses-at-any-time-widgets-tutorials-notifications-app-lock) (v11.1.0)
- ✅ [Stage 5: More features](docs/ROADMAP.md#stage-5-more-features) (v12.0.0)

### Stage 5.1: Even more features

**Coming next**
- ✅ Password-protected export: the backup file encrypted with your own password (AES-256-GCM, key
  derived with PBKDF2-HMAC-SHA256), so it stays private wherever you keep it
- ⏳ Automatic local backups: at night, while charging and with the screen off (all adjustable),
  encrypted with your password. Included in the v12.1.0-beta.1 pre-release, **not yet tested on a
  real phone**
- ✅ Translations: German, Spanish, Polish, Ukrainian, Russian and English (US and UK).
  Sobriety Neo uses the phone's language; on Android 13 and newer you can pick another one for the
  app alone in Android's settings (Settings → Appearance → "Language in Android settings" opens
  it). Sobriety Neo Classic has its own language list in Settings → Appearance → Language

**Coming soon**
- **Healthy habits that work for you.** Log healthy habits (for example jogging, meditation, a cold
  shower) once, for all entries. For each entry you rate how well a habit helps against cravings,
  together with your mood. Over time the app shows whether a habit was done (or skipped) before a
  relapse and whether it helped, so you can recognize the patterns that lead up to a relapse.

**Coming sometime**
- More translations

**Ideas for later**
- Personal challenges, for example "30 days"

The roadmap is a plan, not a promise. Priorities may change.

---

## Diagnostics (optional)

Sobriety Neo can keep an anonymous technical log on your phone. It is **off by default** and only
helps to find performance problems and crashes.

- Turn it on in **Settings → Diagnostics → Collect diagnostic logs**.
- Recorded: start-up and screen loading times, how long saving and loading take, the number of
  entries, whether the counter runs smoothly, and crashes (error type and code location only).
- Never recorded: names of your entries, notes, amounts, relapse dates, or anything that identifies
  you or your phone.
- The log stays on your phone (max. 256 KB). It only leaves your phone if you export it
  (**Settings → Diagnostics → Export**) and send it to someone yourself.

---

## How this project is made

This project is **vibe-coded**. Most of the code changes were written with the help of an AI coding
assistant. I describe what I want, review the result and test it on my own phone. Every change is
covered by the automatic build, and the core time calculation has its own unit tests.

Sobriety Neo is developed **mainly for my own use**. I am sharing it because it may be useful to others
as well. Bug reports and suggestions are welcome in the
[Issues](https://github.com/MircoDHD/Sobriety-Neo/issues), but I cannot promise support, fixes or a
fixed release schedule.

---

## Disclaimer

**Use this app at your own risk.**

- Sobriety Neo is provided **"as is", without warranty of any kind**, express or implied, including but
  not limited to the warranties of merchantability and fitness for a particular purpose. See sections 15
  and 16 of the [GNU General Public License v3](LICENSE).
- In no event shall the authors or contributors be liable for any claim, damages or other liability
  arising from the use of this app, including loss of data.
- **This app is not a medical device and does not provide medical, psychological or therapeutic
  advice.** It is a personal tracking tool and is no substitute for professional help.
- **If you are struggling with addiction or are in crisis, please reach out** to a doctor, a counseling
  service, a support group or your local emergency number.
- All data is stored only on your device. You are responsible for your own backups. Use
  **Settings → Data → Export** regularly.
- This is an unofficial fork. It is not affiliated with, endorsed by, or supported by the authors of the
  original Sobriety app. Please do not report problems with Sobriety Neo to the original project.

---

## Thank you

A big and heartfelt thank you to **[seaglade](https://github.com/seaglade)**, who created Sobriety, and to everyone who contributed
to the original project. Sobriety was built with a clear and kind goal: a recovery tool that is free,
respects your privacy and never profits from people's struggles. This fork exists because that work
was so good that it was worth continuing.

Thank you to everyone who contributed to the original project, including (by GitHub username):

- [seaglade](https://github.com/seaglade), creator and maintainer
- [unbiaseduser-github](https://github.com/unbiaseduser-github)
- [cubandle](https://github.com/cubandle)
- [mvnowak](https://github.com/mvnowak)
- [CastelJeremy](https://github.com/CastelJeremy)
- [Eric-Jim-Lab](https://github.com/Eric-Jim-Lab)
- [IzzySoft](https://github.com/IzzySoft), for distributing the app through the IzzyOnDroid repository
- [Poussinou](https://github.com/Poussinou)
- [Donnnno](https://github.com/Donnnno), for the Sobriety icon in the [Arcticons](https://github.com/Donnnno/Arcticons) icon pack
- and everyone else who contributed code, translations, bug reports and ideas

The original project's README, including the story of how Sobriety began, is preserved unchanged in
[docs/ORIGINAL-README.md](docs/ORIGINAL-README.md).

---

## License

Sobriety Neo is free software, licensed under the **GNU General Public License v3.0**, the same license
as the original Sobriety app. See [LICENSE](LICENSE).

You may use, study, share and modify it. If you distribute a modified version, it must also be licensed
under the GPL v3 and its source code must be available.

Copyright © the original Sobriety authors and contributors.
Modifications © 2026 MircoDHD.
