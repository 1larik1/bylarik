# bylarik

An Android alarm clock that knows about air-raid alerts in Ukraine.

If there's an alert in your area when your alarm is due, bylarik doesn't wake you up for nothing. It waits for the all-clear and rings then, or stays silent for the day, whichever you choose for that alarm. If there's no alert, it's just a regular alarm clock.

<p align="center">
  <img src="docs/screenshots/main.png" width="230" alt="Main screen">
  <img src="docs/screenshots/waiting.png" width="230" alt="Waiting for the all-clear">
  <img src="docs/screenshots/ringing.png" width="230" alt="Alarm ringing">
</p>

<p align="center">
  <img src="docs/screenshots/sound.png" width="230" alt="Alarm sound settings">
  <img src="docs/screenshots/themes.png" width="230" alt="Themes">
  <img src="docs/screenshots/sakura.png" width="230" alt="Sakura theme">
</p>

## Features

- **Three rules per alarm** for when an alert is on:
  - *After the all-clear* waits and rings as soon as the alert ends.
  - *Don't wake me* skips the alarm for that day.
  - *Always wake me* ignores alerts. New alarms start with this rule; switch it per alarm.
- **Your exact area.** Pick an oblast, a district or a community. Since December 2025 alerts are declared per district, so this matters.
- **A safe default.** If the alert data can't be reached at all, the alarm rings anyway.
- **Backup data source.** If the main source is down, bylarik uses a second one before giving up.
- **Sounds.** Eight built-in sounds made for bylarik (Dawn, Chimes, Marimba, Morning, Drops, Beacon, Pulse, Classic), any of the phone's sounds, your own audio file or vibration only. You can preview each one, and the volume can rise gently or start at full.
- **Description and reminder.** Give an alarm a name ("Work") and a note ("Take the keys") that shows big on the ringing screen. Get a heads-up 15 minutes to 8 hours before, and skip a single alarm from that notification or from the editor.
- **Set the time your way:** wheels, or type the hours and minutes on the keyboard.
- **Voice when it rings** (optional): the time, the weather and what to wear, the alert status, and the alarm's reminder, read out by the phone's own text-to-speech. Works offline.
- **Wake-up check** (optional): a few minutes after you stop the alarm, the phone asks "Are you up?". No answer, and the alarm rings again (up to 3 times).
- **Snooze you can see:** the snoozed time is on the main screen, in a notification and in the widget, and you can cancel it.
- **Music from Spotify or YouTube Music** as the alarm sound, with the regular melody as a backup if the music doesn't start.
- **Clock tab:** a timer that rings even with the app closed, a stopwatch with laps, and a world clock with 65 cities.
- **Five ways to stop the alarm:** buttons, iPhone-style (big Snooze, slide to stop), hold, solve a sum, or shake the phone. Try each one without sound.
- **Weather and what to wear.** The forecast for your oblast's main city and a short clothing tip, both on the main screen and on the ringing screen.
- **Telegram news.** Posts from public monitoring channels, filtered down to the ones about alerts. They're for information only; the decision to wake you never depends on them.
- **Home screen widget,** rectangular or round. The clock and date, your next alarm and the alert status for your area; on the round one, the ring turns amber or red during an alert. Tap the status to check right away. Add it from **More → Widget** or from the home screen's widget list.
- **Eight dark themes** (Night, Ocean, Midnight, Emerald, Ember, Sakura, Gold, Charcoal) and three styles of large digits.
- **Your language.** Ukrainian, Russian or English, following the phone's language. On Android 13+ you can also set it under Settings → Apps → bylarik → Language.
- **Self-updating.** When a new version is out, the app offers it as soon as you open it. Your alarms and settings stay as they are.

## Install

1. On your phone, open the [latest release](https://github.com/1larik1/bylarik/releases/latest) and download `bylarik.apk`.
2. Open the file and allow your browser or file manager to install apps when Android asks.
3. Android or Google Play Protect may warn that the app is from an unknown developer. That's because it doesn't come from Google Play. Tap **Install anyway**, or **More details → Install anyway**. All of the code is in this repository.
4. Open bylarik, pick your area and go to **More → Ready check** to grant the permissions.
5. Tap **Test alarm in one minute** to check that everything works on your phone.

On Xiaomi, Samsung, Huawei and Honor phones, also turn on **Autostart** and remove background limits for bylarik in the app's system settings. These phones are known for putting background apps to sleep.

Requires Android 8.0 or newer.

## Permissions

| Permission | Why |
|---|---|
| Notifications | Shows the ringing alarm with Stop and Snooze, the "waiting for the all-clear" status, and heads-ups before an alarm |
| Alarms & reminders | Rings at the exact minute, even in deep sleep |
| Full-screen alarm | Shows the alarm screen over the lock screen |
| No battery restrictions | Lets the app keep checking while it waits for the all-clear at night |
| Install apps | Installs updates from this repository (Android asks you to confirm each one) |
| Uninstall apps | Lets the **Uninstall app** button in More remove bylarik |
| Internet | Fetches alert data, weather, Telegram posts and updates |

bylarik doesn't ask for your location, contacts, files (other than the sound file you pick), camera or microphone.

## How it decides

When an alarm is due, bylarik checks the official air-raid alert status for your area:

1. **Main source:** [siren.pp.ua](https://siren.pp.ua), a public mirror of the official `api.ukrainealarm.com` data, down to districts and communities.
2. **Backup source:** [vadimklimenko.com](https://vadimklimenko.com/map/statuses.json), at oblast and district level.
3. **If neither answers**, it rings just in case.

While it waits for the all-clear, it checks every 20 seconds (or once a minute with **Battery saver** on). It rings when the alert ends, after an optional delay of 5 to 30 minutes. It also rings once the maximum wait you set has passed (4 hours by default).

Weather comes from [Open-Meteo](https://open-meteo.com) for the main city of your oblast. No account or key is needed, and your location isn't used.

## Battery

- When no alarm is ringing or waiting, bylarik does nothing in the background. The alarm time is kept by Android itself.
- Alert data, news and weather refresh only while the app is open on screen.
- The widget's clock is drawn by Android itself. Its alert status refreshes every 15 minutes (30 with **Battery saver**), and only while the phone is awake anyway: with the screen off it never wakes the phone.
- The only noticeable use is while an alarm waits for the all-clear: a request every 20 seconds and a partial wake lock, for at most the wait time you set. **Battery saver** cuts the number of requests to a third.

## Privacy

There are no accounts, no analytics and no ads. The app talks only to the services listed above and to GitHub for updates. Your settings stay on your phone.

## Updates

Every push to `android/` goes through this pipeline in GitHub Actions:

1. Build the app and run the unit tests.
2. Install it on an Android 14 emulator and test it like a person would. The test picks an area, walks through the screens in all three languages and switches all four themes. It adds the home screen widget, checks the "new version" window with a copy that has an older build number, and sets a test alarm with the screen locked and checks that it rings, or waits for the all-clear if an alert is on.
3. Only if that passes, publish a new [release](https://github.com/1larik1/bylarik/releases).
4. Install the previous version on an emulator and check that it updates itself to the new one.

The app checks for updates when you open it (at most once an hour) and in the morning after an alarm. When there's a new version, it asks right away when you open the app; **Later** hides the question for a few hours, and the update waits in **More**. After an alarm it shows a notification instead.

## Building

```bash
cd android
gradle assembleRelease          # needs JDK 17 and the Android SDK (compileSdk 35)
gradle testReleaseUnitTest      # unit tests; LiveApiTest also pings the real data sources
```

The app is written in Kotlin with Jetpack Compose. It has no third-party dependencies apart from AndroidX and jsoup.

```
android/app/src/main/java/ua/otboi/app/
  alarm/    scheduling, the foreground service that checks alerts and waits, ringing
  data/     settings and storage, places, weather and clothing advice
  net/      alert sources, Telegram reader, HTTP
  i18n/     all UI text in Ukrainian, Russian and English
  ui/       screens, themes, components
  update/   self-update from GitHub releases
  widget/   the home screen widget
android/ci/smoke.py   the emulator test
```

The package name is `ua.otboi.app` for historical reasons: the app was called "Otboi" before it became bylarik. Changing the package would break updates for existing installs.

## Changelog

See [CHANGELOG.md](CHANGELOG.md).
