# Habit Quest prototype

`habit-quest.html` is an interactive design prototype of the app, made before porting the ideas to Kotlin/Compose. Open it in a browser (it loads React, Babel, Tailwind and fonts from public CDNs). It runs inside a 360×800 phone frame with sample data.

Live version: https://claude.ai/artifact/Ho11VAppVZpYZmttx7jnQB

## What it shows

- **Today**: calm redesign of the Today screen, a reflection card, and a World card with steps.
- **Journal**: a bullet-journal tracker (habits as columns, days as rows, marker squares, happiness score, "what made me happy"), plus Insights. **Edit** mode lets you tap squares to mark done or not done (with Undo), open a habit's editor from its name, and add a new habit.
- **World**: a walkable map (Willowby Town, Lantern Path, Hilltop Meadow) with a Rest House, three dojos (Mind / Body / Soul), trainers and wild creatures in tall grass.
- **Battles**: spar, wild, trainer and dojo-leader battles. Befriend a creature with a snack; losing only means a rest.

## Rules it keeps (from CLAUDE.md)

- Steps, coins and crests come only from real habits, tasks, perfect days and reflections.
- Dojo doors open at 75% Mind/Body/Soul consistency over 7 days; the hilltop gate opens at Level 10.
- Original creatures only; no fainting, no shaming. Undo takes back the coins it earned.

## Porting order (suggested)

1. Journal: one new table for the daily score and note; the squares reuse "add a missed session" and "remove a session".
2. World and battles.
