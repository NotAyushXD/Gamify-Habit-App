# Habit Quest for Android

[Download the v0.19.0 Android APK](https://github.com/NotAyushXD/Gamify-Habit-App/releases/download/v0.19.0/habit-quest-v0.19.0.apk) · [Release notes](https://github.com/NotAyushXD/Gamify-Habit-App/releases/tag/v0.19.0) · [Alternate APK download](downloads/habit-quest-v0.19.0.apk?raw=true)

Open the APK on a phone running Android 10 or later. This is a debug-signed build for sideloading. If you installed [v0.18.0](https://github.com/NotAyushXD/Gamify-Habit-App/releases/tag/v0.18.0) from this project, install v0.19.0 over it to keep your data. Both versions use the same signing certificate.

## Get started

- **Today** shows your week and highlights the next habit that fits your schedule. Tap a habit to log it, then tap **Undo** if you made a mistake. Use its menu for timers, skips and edits. Settings is in the header.
- **Tasks** live at the bottom of Today. Type a task and tap the checkmark or the keyboard’s send key. Tap a task to finish or reopen it, or hold it to edit the date and reminder.
- **Journal** opens on today’s row. Tap a habit square to toggle it, choose a happiness score, or write directly in a note cell. Notes and scores save as you go. Open **Journal → Insights** for your summary and history.
- **World** turns check-ins into trail supplies. Tap the crest on Today to enter, then tap the steps and balls to see your earnings. Try **Menu → Practice match** to learn attacks and dodges without spending supplies or changing your campaign progress.
- **Companidex** shows your partners. Tap the companion on Today to open it.

## Save or move your progress

In **Settings → Progress backup**, choose **Save backup** and select a private folder outside the app. The JSON file includes your habit history, reflections, rewards, partners, moves and campaign position. It contains readable personal data. Keep a copy somewhere you can access after a reinstall or phone change. Backups are manual.

On the new installation choose **Restore backup**, select the file and confirm. A restore replaces the current progress with the contents of the file. Android permissions still come from the phone's settings.

## Upgrading from the earlier v0.17.0 debug APK

Android requires matching signing certificates for an in-place update. A compatible update imports the old World save automatically on first launch. The v0.17.0 APK previously shared in this project has a different certificate from the download above. If you used that APK, **export before uninstalling**.

1. Keep v0.17.0 installed. Open **World**, wait for your map to appear, and leave it open.
2. Connect the phone to a trusted computer using USB debugging. The computer needs Android platform-tools (`adb` on PATH) and Node.js 22.13 or later. Authorize the phone when prompted.
3. From this repository run `node tools/export-v017.mjs habit-quest-backup.json`. Wait for **Backup saved**, then copy the JSON to the phone's Downloads or another private folder. The tool reads the old debug app and reopens it after export.
4. Once you have the file, uninstall the old app, install v0.19.0, and restore the JSON in **Settings → Progress backup**. Open Today and World to confirm your habit and partner are back.

## Project documents

- [Habit Quest v1 specification](docs/specification.md)
- [Step 5 plan](docs/plans/step-5.md)
- [Archived status report for v0.11.2](docs/archive/status-v0.11.2.md)
