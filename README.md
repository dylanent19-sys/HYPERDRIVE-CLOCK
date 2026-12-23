# HYPERDRIVE CLOCK

HYPERDRIVE is a cosmic clock and focus command deck. The production web/PWA remains at https://hyperdrive-clock.vercel.app/.

## Current features
- Animated cosmic clock, live time and 12/24-hour display
- Alarms, countdown timer, stopwatch and world clocks
- Mission Control focus sessions, local mission history and achievements
- STATS dashboard with weekly focus totals, streaks and pilot records
- REACTOR customization plus STUDIO accent color and sound packs

## Android edition
The `android/` project wraps the live HYPERDRIVE interface in an Android app and adds native daily alarms using Android AlarmManager. The Android app currently needs an internet connection to load the clock interface; the installable PWA remains available separately for offline use.

### Build APK
A GitHub Actions workflow builds a debug APK when Android project files change. Open the repository's **Actions** tab, select **Build HYPERDRIVE Android APK**, and download the `hyperdrive-clock-android` artifact from a successful run.

### Alarm permissions
In the Android edition, open **SYSTEMS → ALARM → ENABLE NOTIFICATIONS**. Grant notification permission and Android's **Alarms & reminders** access when prompted. Alarms are daily and are restored after device reboot. Exact delivery depends on Android permission and device power-management settings.

Focus history and personalization settings remain on the device. The original HYPERDRIVE game repository is separate and is not modified by this project.
