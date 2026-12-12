<p align="center">
  <img src="docs/assets/icon.svg" width="88" alt="WBW icon">
</p>

<h1 align="center">WBW · Win's Balance Widget</h1>

<p align="center">
  Your Win by inwi internet and call minutes, live on the Android home screen.<br>
  No more opening the app to check your balance.
</p>

<p align="center">
  <a href="https://github.com/Medharrad/wins-balance-widget/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Medharrad/wins-balance-widget?color=952D98&label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-00E696">
  <img alt="No root" src="https://img.shields.io/badge/root-not%20needed-952D98">
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-1D0D21"></a>
</p>

<p align="center">
  <a href="https://github.com/Medharrad/wins-balance-widget/releases/latest/download/wbw.apk"><b>⬇ Download WBW (APK)</b></a>
</p>

<p align="center">
  <img src="docs/screenshots/widget-dark.png" width="400" alt="Four WBW widgets on a home screen, dark theme: Tiles (large), Win and Glance (small), Rings (large), each showing 52.7 GB of internet and 41 minutes of calls left">
  <img src="docs/screenshots/widget-light.png" width="400" alt="The same four widgets in the light theme">
</p>

---

## What it does

|  |  |
| --- | --- |
| **Internet left** | Gigabytes left, a bar, and the share of your plan |
| **Calls left** | Minutes left, with a bar |
| **Always fresh** | Updates itself every 15 minutes; the round button refreshes instantly |
| **Last update** | The time of the last update sits under the button |
| **Your theme** | Follows light and dark mode, in Win's mint and purple |
| **Five styles** | Bars, Rings, Glance, Win and Tiles, picked per widget with live previews |
| **Two sizes** | Large 4×2, or small 2×1 with internet and a calls line |
| **Low-balance alerts** | A notification under 10 GB, again under 2 GB, and when calls drop under 10 min |
| **Low warning** | The internet bar turns pink under 10 GB (or a fifth of your plan) |
| **Update check** | A banner and one notification when a new version is out |
| **No root** | Sign in with the email and password you use in the Win app |

## Styles

Pick a style each time you add a widget, so two widgets can look different. Change it later from the app's **Widget** tile, or long-press the widget and open its settings on launchers that support it. Glance has no card and always uses white text, so it reads on any wallpaper.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/styles-light.png" width="200" alt="Style picker, light: Bars, Rings and Glance previews"><br><sub>Bars · Rings · Glance</sub></td>
    <td align="center"><img src="docs/screenshots/styles2-light.png" width="200" alt="Style picker, light: Glance, Win and Tiles previews"><br><sub>Glance · Win · Tiles</sub></td>
    <td align="center"><img src="docs/screenshots/styles-dark.png" width="200" alt="Style picker, dark: Bars, Rings and Glance previews"><br><sub>Dark</sub></td>
    <td align="center"><img src="docs/screenshots/styles2-dark.png" width="200" alt="Style picker, dark: Glance, Win and Tiles previews"><br><sub>Dark</sub></td>
  </tr>
</table>

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/signin-light.png" width="200" alt="Sign-in screen, light"><br><sub>Sign in</sub></td>
    <td align="center"><img src="docs/screenshots/home-light.png" width="200" alt="Home screen with balance, light"><br><sub>Home</sub></td>
    <td align="center"><img src="docs/screenshots/help-light.png" width="200" alt="How it works screen, light"><br><sub>How it works</sub></td>
    <td align="center"><img src="docs/screenshots/faq-light.png" width="200" alt="Questions, one opened, light"><br><sub>Questions</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/signin-dark.png" width="200" alt="Sign-in screen, dark"><br><sub>Sign in · dark</sub></td>
    <td align="center"><img src="docs/screenshots/home-dark.png" width="200" alt="Home screen with balance, dark"><br><sub>Home · dark</sub></td>
    <td align="center"><img src="docs/screenshots/help-dark.png" width="200" alt="How it works screen, dark"><br><sub>How it works · dark</sub></td>
    <td align="center"><img src="docs/screenshots/faq-dark.png" width="200" alt="Questions, one opened, dark"><br><sub>Questions · dark</sub></td>
  </tr>
</table>

<sub>Screenshots taken from the app running on Android 15 with a real balance.</sub>

## Install

1. Download [`wbw.apk`](https://github.com/Medharrad/wins-balance-widget/releases/latest/download/wbw.apk) on your phone.
2. Open it and allow installing apps from that source when Android asks.
3. Open **WBW** and sign in with your Win email and password.
4. Tap the **Widget** tile, pick **Large** or **Small** and a style. Or long-press your home screen → **Widgets** → **Win's Balance Widget**, and pick the style when it asks.
5. Allow notifications if you want low-balance alerts (you can switch them off on the home screen).

Updating: WBW tells you when a new version is out. Install the new APK over the old one; you stay signed in.

## Widget states

| Under the refresh button | Meaning |
| --- | --- |
| `Updated 16:49` | Last successful update |
| spinner + `Updating` | Fetching right now |
| `Try later` | inwi is rate-limiting sign-ins; your last numbers stay on screen |
| `Offline` | No connection; your last numbers stay on screen |
| `Sign in` | The session ended; open WBW and sign in again |

## Privacy and how it works

- **Two servers only.** Your balance comes from inwi's own API (`api.win.ma`), the same one the Win app uses. Once a day WBW asks GitHub's public API for the latest release number; that request carries nothing about you. No analytics, no tracking.
- **Your password** is encrypted with a key that never leaves your phone's hardware keystore. It is only used to sign in again if inwi's keys run out, for example after the phone was off for two weeks. **Sign out** deletes it.
- **Sign-in keys.** inwi issues 7-day access keys. WBW reuses the key until it is about to expire, so it signs in about once a week. inwi limits how often you can sign in; this keeps the widget from being blocked.
- **Updates every 15 minutes** run as a background job. 15 minutes is the shortest interval Android allows, and background jobs keep network access on recent Android versions where ordinary background apps lose it.

## Build from source

Plain Java and the Android SDK command-line tools. No Gradle, no libraries.

```sh
# needs: a JDK, Android build-tools 36 and platform android-37
cd app
./build.sh        # → app/build/wbw.apk
```

`VERSION=1.5.0 ./build.sh` sets the version (the version code is derived from it). The SDK is taken from `ANDROID_HOME`, or Homebrew's location on a Mac.

The first build creates a signing key at `app/debug.keystore`. Keep it: Android only installs updates signed with the same key.

### Automatic builds

[GitHub Actions](.github/workflows/build.yml) builds the APK on every push and pull request (download it from the run's artifacts). Pushing a tag publishes a signed release:

```sh
git tag v1.5.0 && git push origin v1.5.0
```

Releases are signed with the key stored in the repository secret `KEYSTORE_B64` (the keystore, base64-encoded). Without it, tag builds stop instead of publishing an APK that can't update existing installs.

<details>
<summary><b>Project layout</b></summary>

```
app/
  AndroidManifest.xml
  build.sh
  src/dev/med/inwibalance/
    Api.java            inwi API: sign-in, key renewal, balance
    Creds.java          encrypted password storage (Android Keystore)
    Snapshot.java       last balance, cached for the widget
    BalanceWidget.java  the large widget; draws every widget in its own style
    SmallWidget.java    the 2×1 widget
    StyleActivity.java  style picker with live previews (also the launcher's configure screen)
    Alerts.java         low-balance notifications
    Updates.java        new-version check against GitHub releases
    RefreshJob.java     15-minute and on-demand background refresh
    MainActivity.java   sign-in, home and how-it-works screens (animated)
  res/                  layouts, colours (values / values-night), drawables
.github/workflows/
  build.yml             build on push, signed release on tags
docs/
  screenshots/          README images
  design/               HTML mock-ups of the widget and app screens
```
</details>

## Disclaimer

WBW is an independent, unofficial project. It is not made by, affiliated with, or endorsed by inwi. "inwi" and "Win" are trademarks of their respective owners.

## License

[MIT](LICENSE) © 2026 Mohamed Harrad
