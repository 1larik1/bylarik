# Changelog

## 1.4.7

- **New full-screen "Alarm sound" menu** with tabs: Sounds, YouTube Music and Spotify. The current choice is on top, songs and playlists have covers, and one tap selects.
- **Your music.** Songs, albums and playlists you add stay in the list. The ⋮ menu lets you test a song, open it in its app or remove it.
- **Share to bylarik.** In Spotify or YouTube Music, tap Share and choose bylarik. If the sound menu is open, the music is selected right away; otherwise a small sheet asks which alarm to set it for.
- **Search** opens the results in Spotify or YouTube Music itself. Those apps don't give their playlists to other apps, so bylarik can't list them.

## 1.4.6

- **A ringing alarm can always be stopped.** Leaving the alarm screen (Home, the power button, another app) used to leave the alarm ringing with only a notification to stop it, and that notification could be swiped away. Now opening bylarik takes you straight to the ringing screen; on a locked phone the screen comes back by itself; on an unlocked one a notification with the buttons pops up again, and it returns if you swipe it away. Back no longer hides a ringing alarm. The timer and the wake-up check work the same way.
- With *Math* or *Shake* as the way to stop, the notification now has **Open**, which leads to the task.
- Previewing a melody stops when you leave the app or turn the screen off.
- If Spotify or YouTube Music starts playing only after you've stopped the alarm, it is paused.
- **The widget no longer breaks after an update.** Some launchers showed "Can't load widget" until the phone was restarted.

## 1.4.5

- **Snoozed alarms are visible.** After **Snooze**, the main screen shows *Snoozed* with the time it will ring and a countdown, plus a **Cancel snooze** button. A notification stays until it rings (with a countdown and **Dismiss**), and the widget shows the snoozed time. A snoozed alarm is set again after the phone restarts.
- **Widget styles.** More → Widget now offers five looks: Classic, Round, Big (no background, digits right on the wallpaper), Line (fits 4×1) and Wake-up (the next alarm in big type).
- **Music from Spotify or YouTube Music** as the alarm sound (Alarm → Sound → Music). Paste a link to a song, album or playlist, and the app shows its title. When the alarm rings, the song opens in that app at media volume, which is raised for the alarm and restored afterwards. If the music doesn't start within 20 seconds (no internet, not signed in, app not installed), the regular melody rings. **Test it** in the same window checks this on your phone.

## 1.4.4

- **New alarms ring regardless of alerts** ("Always wake me"). If you want an alarm to wait for the all-clear or skip the day, switch it in the alarm's editor. Existing alarms keep their rule.
- **Wake-up check** in More → Wake-up check. A set time after you stop the alarm (1 to 10 minutes), the phone vibrates and asks "Are you up?". If you don't tap **I'm up** within 30 seconds to 2 minutes, the alarm rings again; it asks at most 3 times in a row. It's off by default, and **Try it** shows the screen without the wait.
- **World clock.** The Timer tab is now **Clock**, with Timer, Stopwatch and World. Add cities from a list of 65 (search works in Ukrainian, Russian or English), see their time, whether it's already tomorrow there and the difference with your time. Tap Edit to remove a city.

## 1.4.3

- **Timer** on a new Timer tab. Set it with wheels (hours, minutes, seconds) or tap a quick start: 1, 3, 5, 10, 15, 30 minutes or 1 hour. Pause, resume, reset, add 1 or 5 minutes. It has its own sound (Chimes by default, any built-in sound, a phone sound or your own file).
- The timer rings through an exact Android alarm, so it works with the app closed and the screen off; nothing runs in the background while it counts down. The notification shade shows the countdown with +1 min, Pause and Reset. When time's up, a full-screen alert offers Stop and +1 min; it goes quiet by itself after 10 minutes.
- **Stopwatch** with hundredths and laps. The fastest lap is green and the slowest red. It keeps counting if you close the app, and shows in the notification shade.

## 1.4.2

- **Voice when the alarm rings.** Four seconds in, the sound gets quieter and the phone says good morning, the time, why it's waking you (no alert, or the all-clear was at 06:40), the weather and what to wear, plus the alarm's description and reminder. Choose what to include in **More → Voice when it rings**, where **Listen** plays a sample. It can repeat every minute until you stop or snooze it.
- It uses the phone's own text-to-speech, so no internet is needed. It speaks the app's language; if the phone has no voice for it, it speaks English and says where to download the missing voice.
- The voice uses the alarm volume, so you hear it in silent mode too. Vibration-only alarms stay silent.

## 1.4.1

> **Updating from 1.4.0 or older:** 1.4.1 is signed with a new key (the old CI key was lost when GitHub expired the build cache after a month without builds), so it can't install over the old app. Uninstall bylarik once and install 1.4.1 from the release page; updates install by themselves again after that. CI now keeps the key alive every week and refuses to publish a release signed with a different key.

- **Description and reminder for each alarm.** The description ("Work", "Classes") shows in the list and on the ringing screen. The reminder ("Take the keys") shows big on the ringing screen.
- **Heads-up in advance:** 15 or 30 minutes, 1 hour, or 8 hours before ("time for bed"). The notification has **Skip this one**. You can also skip the next alarm from the editor.
- **Eight built-in sounds:** Dawn, Chimes, Marimba, Morning, Drops, Beacon, Pulse and Classic. They were synthesized for bylarik, so there are no licensing questions. New alarms start with Dawn.
- **A separate time window:** wheels, or type the hours and minutes on the keyboard.
- **Dark themes only:** Night and Ocean stay; Midnight, Emerald, Ember, Sakura, Gold and Charcoal are new. Graphite and Light are gone; if you used them, you're switched to Night.
- **Round widget.** Choose the shape in More → Widget. The ring around the clock turns amber or red during an alert.
- **Five ways to stop the alarm:** buttons, iPhone-style (big Snooze and slide to stop), hold, solve a sum, or shake the phone. Each can be tried without sound. With the sum and the shake, the notification has no Stop button.
- **More is now a menu.** Every section opens on its own screen.
- Version numbers now go 1.4.1, 1.4.2 and so on.

## 1.4.0

- A home screen widget: the clock and date, your next alarm and the alert status. Tap the status to check right away; tap anywhere else to open the app. It refreshes on its own while you use the phone and does nothing while the screen is off. Add it from **More → Widget** or from the home screen's widget list. It follows the app's theme.
- The main screen shows the current time and date at the top.
- When a new version is out, the app asks right away when you open it, instead of leaving a card on the main screen. **Later** hides it for a few hours; the update stays in **More**, and a dot on the More tab reminds you.
- Removed the line about where updates come from.

## 1.3.0

- A sound for each alarm: a phone sound, your own audio file, or vibration only. You can preview it in the alarm editor.
- Gentle wake-up (the volume rises over 30 seconds) or full volume right away, plus a vibration switch, set per alarm.
- Weather for your oblast's main city and a short "what to wear" tip, on the main screen and on the ringing screen.
- Four themes: Night, Graphite, Ocean and Light.
- The interface follows the phone's language: Ukrainian, Russian or English.
- An **Uninstall app** button in More.
- Rewrote all the interface text to be shorter and clearer.
- The add-alarm button moved next to the Alarms heading, so it no longer covers a switch.
- Updates are now published as versioned releases, and only after the emulator check passes.

## 1.2.0

- Renamed the app to bylarik.
- Checks for updates hourly when opened and in the morning after an alarm, and shows a notification when a new version is out.

## 1.1.x

- Moved to this repository. The app updates itself from its releases.
- Added an emulator check for every build, including a test that a previous version updates itself to the new one.

## 1.0.x

- A backup alert source (vadimklimenko.com), used when siren.pp.ua doesn't answer.
- Rings right after the all-clear by default (it used to wait 10 minutes). While waiting, it checks every 20 seconds.
- A battery saver option: check once a minute while waiting.
- First version: per-alarm rules for alerts, oblast/district/community picker, waiting for the all-clear in the background, and Telegram news with an alert filter.
