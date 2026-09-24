# SolarSync

Android app to connect to the Haylou Solar LS05 smartwatch via BLE, sync sensor data (heart rate, steps, battery), and store/analyze it locally.

## Stack

- Kotlin + Jetpack Compose
- Room database for local storage
- Hilt for dependency injection
- Material 3 dark theme with solar-inspired orange accent

## BLE Protocol

Based on the reverse-engineering work at [XorTroll/ls02-re](https://github.com/XorTroll/ls02-re). The watch advertises as "Haylou Smart Watch 2" and uses standard GATT services/characteristics for communication.

### Key GATT Characteristics

| Service | Characteristic | Purpose |
|---------|---------------|---------|
| `000055ff` | `000033f1` (write) | General commands (pairing, time, battery, steps) |
| `000055ff` | `000033f2` (notify) | General responses |
| `000060ff` | `00006001` (write) | Data commands (HR history, step history) |
| `000060ff` | `00006002` (notify) | Data responses |

### Supported Commands

| Command ID | Direction | Purpose |
|-----------|-----------|---------|
| `0x20` | W | Pairing (request pair, get pair key) |
| `0x07` | W | Reset/unpair |
| `0xA2` | W/R | Battery level |
| `0xA1` | W/R | Firmware version |
| `0x04` | W | Set date/time |
| `0x01` | W | Set display format (12/24h, metric/imperial) |
| `0x05` | W | Set user info (height, weight, step goal) |
| `0x11` | W | Set weather |
| `0xB2` | W/R | Step history (walk + run) |
| `0xE5` | R | Live heart rate |
| `0x18` | W/R | Heart rate history (hourly summaries + 10-min data) |
| `0x0A` | W/R | Step history (alternative) |

## Data Model

- **HeartRateEntity** — timestamp, bpm, source (live/history)
- **StepEntity** — timestamp, total steps, run steps, walk steps
- **BatteryEntity** — timestamp, percent
- **DailySummaryEntity** — date, total steps, avg/max/min HR, active minutes

## Building

1. Install [Android Studio](https://developer.android.com/studio) (Koala or newer)
2. Install JDK 17
3. Open the project in Android Studio
4. Connect your Haylou Solar LS05 (enable Bluetooth, make sure it's not connected to another app)
5. Run on a physical device (BLE doesn't work on emulators)

## Usage

1. Launch the app — it will request Bluetooth and location permissions
2. Tap "Connect" — the app scans for "Haylou Smart Watch 2"
3. Accept the pairing prompt on the watch
4. The app auto-syncs time, battery, step history, and heart rate history
5. Use the Dashboard for an overview, or navigate to detail screens for trends

## Disclaimer

This is an unofficial app. The BLE protocol was reverse-engineered and may not work with all firmware versions. Use at your own risk.
