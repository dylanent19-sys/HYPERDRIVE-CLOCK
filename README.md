# HYPERDRIVE CLOCK

HYPERDRIVE is a cosmic clock and focus command deck. The production web/PWA remains at https://hyperdrive-clock.vercel.app/.

## Current features
- Animated cosmic clock, live time and 12/24-hour display
- Alarms, countdown timer, stopwatch and world clocks
- Mission Control focus sessions, local mission history and achievements
- STATS dashboard with weekly focus totals, streaks and pilot records
- REACTOR customization plus STUDIO accent color and sound packs

## Android edition
The Android project bundles the current HYPERDRIVE interface into an Android app and adds native daily alarms using Android AlarmManager. It also includes a true Android Live Wallpaper: an always-visible digital clock and date inside the animated cosmic reactor, with a small orbiting interceptor. The wallpaper pauses its animation when it is not visible to reduce battery use. The Android edition works offline; the installable PWA remains available separately for offline use as well.

### Build APK
A GitHub Actions workflow builds a debug APK when Android project files change. Open the repository's **Actions** tab, select **Build HYPERDRIVE Android APK**, and download the `hyperdrive-clock-android` artifact from a successful run.

### Set HYPERDRIVE as your wallpaper

1. Install the Android APK and open HYPERDRIVE CLOCK.
2. Open **SYSTEMS → STUDIO → SET LIVE WALLPAPER**.
3. Preview the animated reactor clock, then tap **Set wallpaper**.
4. Choose **Home screen** or **Home screen and lock screen** if your Android launcher offers that option.

Lock-screen live wallpaper support depends on the phone manufacturer and Android launcher. If the combined option is not offered, the wallpaper can still be set on the Home screen.

### Alarm permissions
In the Android edition, open **SYSTEMS → ALARM → ENABLE NOTIFICATIONS**. Grant notification permission and Android's **Alarms & reminders** access when prompted. Alarms are daily and are restored after device reboot. Exact delivery depends on Android permission and device power-management settings.

Focus history and personalization settings remain on the device. The original HYPERDRIVE game repository is separate and is not modified by this project.
