# Store Room

> our space, now on your phone ♡

A native Android app for **Our Space** — the shared room for two people
(photos, moments, songs, movies and files). Not a WebView: every screen is
native Kotlin, talking to the same PHP backend as the website with your
normal Our Space login.

**Themes match the website exactly, per person** (same rule as
`php/theme.php`): `Murphyslaw` gets the CLI terminal theme (dark brown
`#0e0a07`, amber `#c68b59`, JetBrains Mono, `$`/`//`/`> _` prefixes, sharp
6px corners); everyone else (≈Prometheusly) gets the Cute Pastel Scrapbook
theme (`#fff6fa`, pink `#c94e7a`, Nunito, pill buttons, washi tape and
polaroid frames). Log in as either person and the whole app recolours to
their website look — typing the username on the login screen even previews
it live.

**Home** · latest photo & moment covers, counts, latest song/movie/file.
**Photos** · grid, full-screen viewer (swipe), add, batch delete.
**Moments** · video grid with ▶ thumbs, native player, add, batch delete.
**Songs** · featured soundtrack card, tap to feature, Open ↗, add, batch delete.
**Movies** · watchlist, tap to toggle watched, add, batch delete.
**Files** · storage list with size/date, download to `Downloads/StoreRoom`, add, batch delete.

Delete works like the website: tap **Delete** next to Add → select mode
(pink ring + ✓) → **Delete selected** → confirm. Tabs pull to refresh.

## Server

Defaults to the live Our Space link (`https://murphysl4w.rf.gd/our-space/`).
The login screen (and the server pill in the top bar) lets you point the
app at any other copy — a LAN address, a local dev server, a tunnel URL.
Cleartext HTTP is allowed for those local servers; HTTPS is used for the
default live server.

## Build

```bash
./gradlew :app:assembleRelease
```

Requires JDK 17+ (Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21, compileSdk 35,
minSdk 26). The release APK is signed with `keystore/storeroom-release.jks`
(passwords in `keystore.properties`, both gitignored — keep them safe:
future updates must use the same key to install over the current app).

## Versions

- **2.5** — website-faithful themes: per-user CLI (Murphyslaw) and Cute
  (Prometheusly) looks across every screen — bundled JetBrains Mono +
  Nunito, washi-tape/polaroid scrapbook details, terminal `$`/`>` chrome,
  themed system bars and dialogs.
- **1.0** — first release: native login (session-cookie auth), Home hub,
  Photos + viewer, Moments + native video player, Songs, Movies, Storage,
  batch-delete select mode everywhere, configurable server URL.
