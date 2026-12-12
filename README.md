# Inwi balance

An Android home-screen widget that shows how much **internet** and **call time** is left on a Win by inwi line, without opening the Win app.

- Internet left in GB, with a bar and the percentage of your plan
- Call minutes left, with a bar
- Updates itself every 15 minutes, plus a refresh button on the widget
- Shows when it last updated
- Follows the phone's light or dark theme, in Win's colours
- Turns pink when internet runs low (under 10 GB, or under a fifth of the plan)
- No root needed

> Unofficial. This project is not made by, affiliated with, or endorsed by inwi. "inwi" and "Win" are trademarks of their owners.

## Install

1. Download `inwi-balance.apk` from the [latest release](../../releases/latest).
2. Open it on your phone and allow installing apps from that source when Android asks.
3. Open **Inwi balance**, sign in with the email and password you use in the Win app.
4. Tap the **Widget** tile (or long-press your home screen → Widgets → Inwi balance).

Requires Android 8.0 or newer.

## How it works

The app signs in to inwi's own API (`api.win.ma`) the same way the Win app does, then reads your line's balance from it.

- **Sign-in keys:** inwi issues a 7-day access key and a refresh key. The app reuses the access key until it is about to expire, so it signs in roughly once a week. inwi rate-limits sign-ins, so this keeps the widget from being blocked.
- **Your password:** stored encrypted with a key that stays in the phone's hardware keystore. It is only used to sign in again if the keys ever run out (for example after the phone was off for more than two weeks). Signing out deletes it.
- **Updates:** a periodic background job every 15 minutes, which is the shortest interval Android allows for background work. Background jobs keep network access on recent Android versions, where normal background apps lose it.
- **Network:** the app talks only to `api.win.ma`. No analytics, no other servers.

## Widget states

| Under the refresh button | Meaning |
| --- | --- |
| `Updated 15:30` | Last successful update |
| `Updating` + spinner | Fetching now |
| `Try later` | inwi is rate-limiting sign-ins; last numbers stay on screen |
| `Offline` | No connection; last numbers stay on screen |
| `Sign in` | The session ended; open the app and sign in again |

## Build

Plain Java and the Android SDK command-line tools, no Gradle.

```sh
# needs: Android build-tools 36, platform android-37, a JDK
cd app
./build.sh          # writes app/build/inwi-balance.apk
```

`build.sh` creates a local signing key (`app/debug.keystore`) on first run. Keep it: Android only installs updates signed with the same key.

Edit the SDK paths at the top of `build.sh` if your SDK lives elsewhere.

## Project layout

```
app/
  AndroidManifest.xml
  build.sh
  src/dev/med/inwibalance/
    Api.java            inwi API: sign-in, key renewal, balance
    Creds.java          encrypted password storage (Android Keystore)
    Snapshot.java       last balance, cached for the widget
    BalanceWidget.java  the home-screen widget
    RefreshJob.java     15-minute and on-demand background refresh
    MainActivity.java   sign-in, home and how-it-works screens
  res/                  layouts, colours (values / values-night), drawables
docs/design/            HTML mock-ups of the widget and app screens
```

## License

MIT, see [LICENSE](LICENSE).
