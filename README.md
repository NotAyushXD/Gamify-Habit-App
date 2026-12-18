# Habit Quest for Android

[Download the v0.18.0 Android APK](https://github.com/NotAyushXD/Gamify-Habit-App/releases/download/v0.18.0/habit-quest-v0.18.0.apk) · [Release notes](https://github.com/NotAyushXD/Gamify-Habit-App/releases/tag/v0.18.0) · [Alternate APK download from this repository](downloads/habit-quest-v0.18.0.apk?raw=true)

Open the downloaded file on your Android phone to install it. This is a debug-signed build for sideloading.

Check off a habit on **Today**, open **World** to use the steps it earned, and use **Journal** to record a happiness score, a short note, or both. Tap a previous entry to edit it. **Journal → Habit history** opens the check-in history. The desk at home and the Journal action inside World open the same daily journal.

## Save or move your progress

In **Settings → Progress backup**, choose **Save backup** and select a private folder outside the app. The JSON file includes your habit history, reflections, rewards, partners, moves and campaign position. It contains readable personal data. Keep a copy somewhere you can access after a reinstall or phone change. Backups are manual.

On the new installation choose **Restore backup**, select the file and confirm. A restore replaces the current progress with the contents of the file. Android permissions still come from the phone's settings.

## Upgrading from the earlier v0.17.0 debug APK

Android requires matching signing certificates for an in-place update. A compatible update imports the old World save automatically on first launch. The v0.17.0 APK previously shared in this project has a different certificate from the download above. If you used that APK, **export before uninstalling**.

1. Keep v0.17.0 installed. Open **World**, wait for your map to appear, and leave it open.
2. Connect the phone to a trusted computer using USB debugging. The computer needs Android platform-tools (`adb` on PATH) and Node.js 22.13 or later. Authorize the phone when prompted.
3. From this repository run `node tools/export-v017.mjs habit-quest-backup.json`. Wait for **Backup saved**, then copy the JSON to the phone's Downloads or another private folder. The tool reads the old debug app and reopens it after export.
4. Once you have the file, uninstall the old app, install v0.18.0, and restore the JSON in **Settings → Progress backup**. Open Today and World to confirm your habit and partner are back.

## Project documents

- [Habit Quest v1 specification](docs/specification.md)
- [Step 5 plan](docs/plans/step-5.md)
- [Archived status report for v0.11.2](docs/archive/status-v0.11.2.md)
