# Publishing in the IzzyOnDroid repository

Notes and a step-by-step guide for listing Sobriety Neo in the
[IzzyOnDroid](https://izzyondroid.org) F-Droid repository. Written for humans and AI assistants.
Researched on 2026-12-17. Rules change, so check the linked pages again before acting.

**Status: dropped (2026-12-17).** Because of the AI policy below, the owner decided not to apply to
IzzyOnDroid. The notes stay for reference; the metadata and build work also applies to F-Droid.

> [!WARNING]
> **Blocker: IzzyOnDroid's AI policy.** The
> [App Inclusion Policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/) has an
> "AI policy" section. It says "Vibe-coded apps will be rejected." LLM-generated text is allowed in
> the README, changelogs and similar docs, "but the code itself should be free of it". Read-only use
> (research, debugging, look-ups) is fine only if the output does not end up in the app's code. It
> also warns that "Any lack of transparency discovered by us, can lead to the project being
> degraded to rejected state."
>
> Sobriety Neo says in its README that it is vibe-coded, and most fork changes were written with
> AI help. **An inclusion request would most likely be rejected.** Hiding the AI use is not an
> option: it would be dishonest and, by their own rules, a reason for rejection later.
>
> The steps below stay useful: the same metadata and build work is needed for F-Droid and for
> other stores (see "Alternatives").

## What IzzyOnDroid requires (besides the AI policy)

Sources: [App Inclusion Policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/),
[Fastlane docs](https://izzyondroid.org/docs/general/Fastlane/),
[New app inclusions](https://izzyondroid.org/contributing/NewAppInclusions/),
[FAQ](https://izzyondroid.org/faq/),
[Reproducible builds](https://izzyondroid.org/about/security/ReproducibleBuilds/),
[RB hints for developers](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/).

| Requirement | Sobriety Neo today |
|---|---|
| Free license approved by OSI/FSF, public source code | ✅ GPL-3.0 on GitHub |
| No proprietary components, no trackers or ads | ✅ offline, no trackers |
| End-user app, not in an excluded category | ✅ |
| Own, stable packageName and display name; forks credit the original and are clearly distinguishable | ✅ `io.github.mircodhd.sobrietyneo`, credits in README |
| APK signed with a release key, not debuggable / testOnly | ✅ |
| APK attached to a GitHub **release** (preferred hosting) | ✅ |
| APK size up to about 30 MB | ✅ about 3–4 MB |
| Tag names match versionName or versionCode | ✅ tags `vX.Y.Z` = versionName |
| Fastlane metadata: short and full description, icon, screenshots | ⚠️ exists, but outdated (see below) |
| Avoid `usesCleartextTraffic` | ✅ the app has no network access |
| Reproducible build (RB) | ❔ preferred, not required; not tested yet |
| **AI policy** | ❌ vibe-coded, see warning above |

### Two apps from one repository

Each listed app needs its own packageName. IzzyOnDroid's pages do not say whether two apps
(Neo and Classic) from one repository and release can both be listed; they only mention a second
`applicationId` as a rare exception for test builds. Ask in the inclusion request, or start with
Sobriety Neo alone.

### How updates are picked up

The update checker runs daily over the source repositories and looks for new tagged releases. A
new APK is "usually" picked up within 24 hours after it is attached to a release. The Fastlane
metadata is taken from the same tag as the APK. Whether pre-releases are picked up is not
documented; to be safe, only use full releases for the store.

## Fastlane metadata

IzzyOnDroid reads exactly one metadata location per app, configured by them. Ours is
`fastlane/metadata/android/<locale>/` in the repository root (shared by both variants).

| File | Limit | Status |
|---|---|---|
| `title.txt` | max 30 characters | ⚠️ says "Sobriety", should be "Sobriety Neo" |
| `short_description.txt` | max 80 characters | ⚠️ old text from the original app |
| `full_description.txt` | max 4000 characters, Markdown allowed at IzzyOnDroid | ⚠️ old, short text; should describe the fork's features |
| `changelogs/<versionCode>.txt` | exact versionCode, no padding; max 500 bytes, plain text | ⚠️ last one is `22.txt`; releases since then have none |
| `images/icon.png` | 48×48 to 512×512 px | ✅ check that it is the current icon |
| `images/phoneScreenshots/` | PNG or JPG; IzzyOnDroid only uses phone screenshots | ⚠️ probably screenshots of the old UI |
| `images/featureGraphic.png` | 512×250 or 1024×500 px, optional | – |

Translated folders (`de-DE`, `es-ES`, `pl-PL`, `uk`, `ru-RU`, `en-GB`) are optional; `tr-TR`
exists already. Changelogs for versionCodes that were only local test builds are not needed: only
the versionCodes of public releases matter.

## Reproducible builds (optional, recommended)

A reproducible build gets a green shield in clients like Droid-ify and Neo Store. Hints from
IzzyOnDroid:

- Build the release APK from a **clean tree at exactly the tagged commit**.
- Use OpenJDK 17 (their builders do; Temurin recommended). The JDK bundled with Android Studio can
  cause differences. We already build with OpenJDK 17.
- No timestamps or build IDs in the build, no `latest.release` dependency versions.
- Keep `META-INF/version-control-info.textproto` (AGP's VCS info) enabled.
- With R8 minification: add `-dontobfuscate`. Avoid PNG crunching differences.
- Signing must be optional so their builder can produce an unsigned APK to compare.
- Not documented by IzzyOnDroid, but common practice for F-Droid-style repos: turn off the
  encrypted dependency metadata block that AGP adds to APKs
  (`android { dependenciesInfo { includeInApk = false; includeInBundle = false } }`). Verify
  before relying on it.

## Step-by-step guide

Steps marked **(owner)** need the owner's own accounts or decisions; everything else can be done
by an AI assistant in this repository, following `CLAUDE.md`.

1. **(owner) Decide about the AI policy.** With the current code, an honest request will most
   likely be rejected. Options: skip IzzyOnDroid and use an alternative (below), or ask the
   maintainers first in a short, open question. Never describe the app as human-written.
2. Update the Fastlane metadata: title, short and full description (fork features, credit to the
   original app), current icon, new screenshots of the new UI (take them on the emulator with
   demo data, never real user data), changelogs for the public releases.
3. Prepare the build for reproducibility: `dependenciesInfo` off, `-dontobfuscate` if minified,
   check that an unsigned release build works without the private key.
4. Make a full release (not a pre-release) the usual way (`CHANGELOG-FORK.md`, tag `vX.Y.Z`,
   `gh release create`) from a clean tree at the tag.
5. Optional: check reproducibility yourself by building twice from clean checkouts and comparing
   with `apksigcopier compare` or `diffoscope`.
6. **(owner)** Create an account at [Codeberg](https://codeberg.org) and open a new app inclusion
   request in the [IzzyOnDroid repodata issue tracker](https://codeberg.org/IzzyOnDroid/repodata/issues)
   using its template. Give the repository URL, packageName, the release link, and state the AI
   use openly. The template could not be read during research (Codeberg showed a sign-in page), so
   fill it in by hand. Codeberg itself also restricts LLM-generated content in issues: write the
   request yourself.
7. **(owner)** Answer questions from the maintainers. Response time is not documented.
8. After inclusion: every full GitHub release with an attached APK is picked up within about a
   day. Keep the signing key: changing it breaks updates for users.

### How much an AI assistant can automate

| Task | Automatable? |
|---|---|
| Fastlane texts, changelogs, translations | Yes (text in docs is allowed by IzzyOnDroid) |
| Screenshots from the emulator with demo data | Yes |
| Gradle changes for reproducible builds, RB self-check | Yes |
| Release, tag, GitHub release | Yes, but only on the owner's command |
| Codeberg account, inclusion request, talking to maintainers | No, the owner does this |
| Updates after inclusion | Automatic on IzzyOnDroid's side |

## Alternatives

- **Obtainium** (works today, no review): users add
  `https://github.com/MircoDHD/Sobriety-Neo` in [Obtainium](https://obtainium.imranr.dev) and
  get updates straight from GitHub releases. A link or badge in the README is enough.
- **F-Droid**: IzzyOnDroid's own FAQ lists F-Droid's LLM rule as "unrestricted" (IzzyOnDroid:
  "restricted"). F-Droid builds the app itself from source, which is stricter on the build side
  (no prebuilt binaries, reproducible or F-Droid-signed). Not researched in detail yet; check
  F-Droid's current inclusion policy before starting.
