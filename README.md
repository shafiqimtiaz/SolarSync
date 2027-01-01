# SolarSync

**Your Haylou Solar LS05, without the official app.** SolarSync connects straight to the watch over Bluetooth, turns its data into screens you want to look at, and keeps your history on your phone.

No account, no ads, no tracking.

<p align="center">
  <img src="docs/screenshots/today.png" width="24%" alt="Today: step goal, heart rate, sleep and streaks">
  <img src="docs/screenshots/health.png" width="24%" alt="Health: well-being score of 78 with a 7-day line">
  <img src="docs/screenshots/workout.png" width="24%" alt="Workout: route coloured by heart rate and splits per kilometre">
  <img src="docs/screenshots/sleep.png" width="24%" alt="Sleep: stages of the night and the last 7 nights">
</p>
<p align="center">
  <img src="docs/screenshots/today-white.png" width="24%" alt="Today in the white theme with the Grape accent">
  <img src="docs/screenshots/live-workout.png" width="24%" alt="A live outdoor workout with distance, heart rate and pace">
  <img src="docs/screenshots/heart-rate.png" width="24%" alt="Heart rate through the day with zones">
  <img src="docs/screenshots/automation.png" width="24%" alt="Automation rules for step goal, battery and sleep">
</p>
<p align="center"><sub>Rendered from the app with sample data.</sub></p>

## Features

**See your day, and what it means**
- **Today**: steps, heart rate, sleep, active minutes and streaks on one screen
- **Well-being score**: sleep, steps and resting heart rate in one number, with what pulled it up or down
- **Sleep**: stages, efficiency, sleep debt and a suggested bedtime
- **Heart rate**: live readings, zones, resting rate, and day, week and month views
- **Trends**: your week against the one before, unusual days, and when you usually move

**Train with the phone and watch together**
- Outdoor workouts with the phone's GPS and the watch's heart rate
- Your route on a street map in heart rate colours, live while you record, with distance, pace and splits per km
- One map of everywhere you have recorded a route
- A buzz on the watch every kilometre with your pace and heart rate
- GPX export for other apps

**Make the watch do more**
- **Automation**: act on heart rate, step goal, sitting still, low battery, new sleep or a lost connection. Alert the watch, ring the phone, switch Do Not Disturb or call a webhook
- **Macro pad**: when no music plays, the watch's music buttons can open the camera, ring the phone or call your webhook
- **Camera shutter**: with your camera app open, Play/Pause on the watch takes the photo. Optional: it uses an Android accessibility service that you turn on, looks for the shutter only when you press, and stores nothing
- **Find my watch**
- Google Maps directions on the watch when you set off and about 15 seconds before each turn: add Maps to the apps that send notifications
- Notifications from the apps you choose, weather, alarms, quiet hours and your own watch faces

**Make it yours**
- Dark and white themes with nine accents, one of them following your system colours
- A home screen widget with steps, sleep and battery

**Keep your data**
- Stored on your phone, with a full backup file, restore and CSV export
- Optional sync to Health Connect, which SolarSync only writes to
- Three features go online. Weather, on by default, sends your city or approximate location to [Open-Meteo](https://open-meteo.com); turn it off in Settings. Street maps load from [OpenFreeMap](https://openfreemap.org) when you view a route, which tells it the area you look at; the route itself stays on your phone. Webhooks go only to the address you set. Android's own backup may also copy app data if you use it

## What you need

- A **Haylou Solar LS05-1** watch (Bluetooth name "Haylou Solar", firmware `RH192…`)
- An Android phone with Android 8.0 or newer

The watch has no GPS or blood oxygen sensor, so routes come from the phone and SpO2 isn't available. Distance and calories are estimates. This is not a medical device.

## Get it

Build it from source ([Building](#building)), or take an APK from [Releases](https://github.com/shafiqimtiaz/SolarSync/releases), which can be behind the source. Then follow [Usage](#usage).

---

# Technical details

## Stack

- Kotlin + Jetpack Compose
- Room database for local storage
- Hilt for dependency injection
- Material 3 Expressive, with the app's own Spotlight design in dark and white

## BLE Protocol

**LS05-1 first, LS02 gated.** The watch this app targets is the Haylou Solar LS05-1
(advertised name "Haylou Solar", firmware `RH192…`). Its protocol is the plain-byte
protocol in [eralpozcan/haylou-ls05 PROTOCOL.md](https://github.com/eralpozcan/haylou-ls05/blob/main/PROTOCOL.md)
— NOT the LS02 protocol in [XorTroll/ls02-re](https://github.com/XorTroll/ls02-re), which
describes the "Haylou Smart Watch 2" (LS02). Same GATT UUID family, different command
channel and command IDs. The app identifies the watch by advertised name / firmware
before sending anything model-specific, and LS02 code runs only for an LS02 watch.

### Key GATT Characteristics

| Service | Characteristic | Purpose |
|---------|---------------|---------|
| `000060ff` | `00006001` (write-without-response) | **LS05-1 command channel (all commands)**; writes with response fail |
| `000060ff` | `00006002` (notify) | LS05-1 responses (echo the command byte first) |
| `000055ff` | `000033f1` (write) | LS05-1: watch config blob only. LS02: general command channel |
| `000055ff` | `000033f2` (notify) | LS05-1: config blob notify. LS02: general responses |
| `000061ff` | `00006101` / `00006102` | Secondary channel (MTU sync / watch-face data) |
| `0000180f` | `00002a19` | Standard Battery Service |

### LS05-1 commands (to 6001, replies on 6002)

| Command ID | Direction | Purpose |
|-----------|-----------|---------|
| `0x20` | W/R | Bind (required first, every connection): `20 02 <userId u32 BE>`; replies `20 04 <code>` (1 already bound, 2 confirmed, 3 wait, 4 prompt ~35 s, 5 cancelled). The userId is generated once and never changed — a different userId can factory-reset the watch. |
| `0x02` | W/R | Firmware version |
| `0x03` | W/R | Battery level |
| `0x04` | W | Set date/time (`04 YY YY MM DD hh mm ss <offset>`; the app sends the zone's whole-hour UTC offset as a signed byte, truncated toward zero in half-hour zones) |
| `0x09` | W/R | Live steps today (walk u16 BE + run u16 BE, total = sum) |
| `0x16` | W/R | Live heart rate (`16 11 00 <bpm>`, ~1/s while measuring) |
| `0x18` | R (pushed) | HR summary (`18 04 … <max> <min> <avg>`) and per-minute samples (`18 03 … <bpm>`). No history-pull command exists. |
| `0x0A` | W/R | Step history request (`0a YY YY MM DD 00 00`); reply is one 18-byte frame per hour in the live-steps layout (`YY YY MM DD hh`, total u16 at 6, run u16 at 11, walk u16 at 16), then `0a fd`. The last 7 days are fetched one day at a time on connect and on pull to refresh; periodic syncs fetch today. Frames whose total isn't run + walk stay raw. |
| `0x1D` / `0x1E` | W `1d 01` / R | Sleep history. Reply: `1d 01 YY YY MM DD <count>`, `1e` records `hh mm stage 01 <minutes u16>` (seen once 6102 was read), `1d 02`. Requested on every sync; a reply identical to the last one stored is skipped; stored raw and decoded by `SleepDecoder`. |
| `0x0F` | W | Notification (UTF-16BE, first frame <= 16 B, next <= 18 B, end `0F FD`), up to 160 B. The watch confirms each frame by its first two bytes and the app waits for that before the next: sent all at once, alerts were stored without lighting the screen. It never buzzes for one, so the app then sends find-my-watch for 1 s |
| `0x11` | W | Weather, 7 days in 3 frames (temps are sign-magnitude) |
| `0x06` | W | Alarm (3 slots, set / disable) and find-my-watch (ring / stop) |
| `0x0E` | R | Camera shutter key from the watch (`0e 02`); presses the shutter of the camera app in front, as Play/Pause does |
| `0x1A` | W/R | Watch-face query (240x240, 1 MiB max) and upload (packets on 6101, `HSWT` face files) |
| `0x05` | W | User profile (19 bytes): height, weight, screen-on time, step goal, raise to wake, heart-rate alerts, age, sex, disconnect alert, language (byte 16), units. The watch's language is set here; the separate `25 ab <id>` command had no effect and is not sent. |
| `0x12` | R | Music keys from the watch (play/pause, next, previous, volume up/down, find phone) |
| `0x14` | W | Sit-too-long reminder (`14 <on> <intervalMin> … <start> <end> <skipLunch>`) |
| `0x15` | W | Do Not Disturb window (`15 00 <startH> <startM> <endH> <endM> <on>`), sent from the app's quiet hours |

Settings with no tested source (`0x01`, `0x05`, `18 01`/`18 02`, `0x14`, `0x15`) are checked on each send: the
watch echoes the command byte on 6002, the app waits 2 s for it, sends once more without one, and Settings shows
"Set on watch" or "didn't confirm" for them. Alarms always repeat every day (`0x7f`), the only repeat confirmed.

Dangerous commands `0x07 0x00` (factory reset) and `0x17 0x11` (power off) are never
sent. The Debug screen's "Send raw" refuses them too, along with any bind (`0x20`) that
doesn't use this phone's stored user id, since binding with another id can reset the watch. MTU: `requestMtu(517)` after discovery, writes sized from `onMtuChanged`;
the 20-byte default payload already fits every LS05-1 frame. The LS02 48-byte
write note does not apply.

### Sensors

Only two hardware sensors: optical PPG heart rate and accelerometer. **No SpO2,
GPS, gyroscope, barometer, or compass.** Steps, distance, calories, sleep, and
workouts are software-derived. SpO2 and stress are not supported on LS05-1
(LS04 is the SpO2 model) and the app does not build them. DND is supported
(0x15, driven by the app's quiet hours); event reminders and call-reject have no
published LS05-1 command and are not sent.

## Data Model

- **HeartRateEntity** — timestamp, bpm, source (live/history)
- **StepEntity** — timestamp, total steps, run steps, walk steps (hourly)
- **MinuteStepEntity** — timestamp, steps (per minute)
- **LiveStepsEntity** — LS05-1 cumulative steps for a date (walk/run/total, from 0x09)
- **SleepFrameEntity** — raw LS05-1 sleep frames (0x1D/0x1E hex), decoded on read
- **BatteryEntity** — timestamp, percent
- **DailySummaryEntity** — date, total steps, avg/max/min HR, active minutes
- **WorkoutEntity** — start, end, sport
- **TrackPointEntity** — GPS fixes of a phone-recorded workout
- **RuleEntity** — automation rules (condition, threshold, duration, action, cooldown, last run)
- **RawPacketEntity** — every received BLE packet as hex, kept 14 days

The CSV export (one zip) holds hourly steps, per-minute steps, heart rate, battery,
daily summaries, decoded sleep nights and workouts.

## Building

The build uses AGP 9.1.1, Gradle 9.4.1 (wrapper), Kotlin 2.2.21 and compileSdk 37 (minSdk 26).

1. Install JDK 17 and a current [Android Studio](https://developer.android.com/studio) that supports AGP 9.1
2. Open the project in Android Studio
3. Connect your Haylou Solar LS05 (enable Bluetooth, make sure it's not connected to another app)
4. Run on a physical device (BLE doesn't work on emulators)

Tests run on the JVM (Robolectric for Android and Compose code):

```
./gradlew testDebugUnitTest
```

Screenshot tests compare screens with the golden PNGs in `app/src/test/screenshots`:

```
./gradlew verifyRoborazziDebug   # fails when a screen changed
./gradlew recordRoborazziDebug   # rewrites the goldens after an intended UI change; commit them
```

## Releasing

Release builds are signed only with the release key and never with the committed debug
key; without the key, `assembleRelease` stops with an error. Locally, set these before
building:

```
export SOLARSYNC_KEYSTORE=/path/to/release.keystore
export SOLARSYNC_KEYSTORE_PASSWORD=...
export SOLARSYNC_KEY_ALIAS=...
export SOLARSYNC_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

The **Release APK** workflow (Actions > Release APK > Run workflow) reads the same key from
four repository secrets: `KEYSTORE_BASE64` (the keystore file, base64-encoded),
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. It publishes the APK and the R8
`mapping.txt` that decodes crash traces from that build.

To create a key once (keep the keystore and passwords somewhere safe; losing them means
users have to reinstall to get updates):

```
keytool -genkeypair -v -keystore release.keystore -alias solarsync \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.keystore   # paste the output into the KEYSTORE_BASE64 secret
```

Releases built without the release-key secrets were signed with the committed debug key.
The first APK signed with the release key can't update those installs: export your data,
then uninstall the old app before installing the new one.

## Usage

1. Launch the app — it will request Bluetooth and location permissions
2. Tap "Connect" — the app scans and shows nearby BLE devices (likely watches such as names containing "Haylou", "LS05", "Solar" are highlighted at the top; use "Show unnamed" to see devices without a name)
3. Tap your watch in the list. It is remembered, so next time "Connect" goes straight to it without scanning (use "Forget watch" to pick a different one)
4. Accept the pairing prompt on the watch
5. The app auto-syncs time, battery, step history, and heart rate history, and automatically reconnects (with backoff) if the connection drops
6. Use Today for an overview, and Health and Trends for the details
7. Back up from Settings → Advanced → Data: one zip of everything, restorable on any phone (restore merges, so running it twice adds nothing). The watch can't be read back, so this is the only copy of older history

## Capturing the protocol

The protocol was reverse engineered from the LS05-1 (eralpozcan/haylou-ls05) with
LS02 kept behind a model gate. If the app says the watch is connected with an unknown protocol (or sync does nothing):

1. Connect to the watch, then open **Settings → Advanced → Bluetooth log**. It lists every GATT service/characteristic and logs all TX/RX bytes.
2. Use the watch features in the official Haylou app, then do the same here (or use "Send raw" to write hex bytes to any writable characteristic) and watch the log.
3. Tap **Share** to export the log (with device info and the GATT services dump) as a text file.

Alternative: enable Developer options > "Enable Bluetooth HCI snoop log" on Android, use the official app with the watch, then pull the generated `btsnoop_hci.log` (e.g. via a bug report) and open it in Wireshark.

## Disclaimer

This is an unofficial app. The BLE protocol was reverse-engineered and may not work with all firmware versions. Use at your own risk.
