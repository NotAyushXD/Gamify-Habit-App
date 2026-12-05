# Habit Quest prototype

`habit-quest.html` is an interactive design prototype of the app, made before porting the ideas to Kotlin/Compose. Open it in a browser (it loads React, Babel, Tailwind and fonts from public CDNs). It runs inside a 360×800 phone frame with sample data.

Live version: https://claude.ai/artifact/Ho11VAppVZpYZmttx7jnQB

`habit-quest-characters.html` is a companion page: every person, Keeper and creature as drawn in the game, each creature's powers, the type chart and the full story.

## What it shows

- **Today**: calm redesign of the Today screen, a reflection card, and a World card with steps.
- **Journal**: a bullet-journal tracker (habits as columns, days as rows, marker squares, happiness score, "what made me happy"), plus Insights. **Edit** mode lets you tap squares to mark done or not done (with Undo), open a habit's editor from its name, and add a new habit.
- **World**: eight chapters across the Vale, each a region with a gym, two gym trainers and a Keeper (leader). Enterable buildings (home, Rest House, Poké Mart, gyms), handheld-style D-pad/A/B/START/SELECT controls, and a smooth tile-by-tile walk cycle for people and the companion.
- **Story**: prologue, a page per chapter and an ending, told through the player, Mum, Nana Rue and the rival June. Each gym's challenge needs a harder real-habit goal (3 habits in chapter 1 up to a 14-day streak and 80% over 30 days in chapter 8).
- **Creatures**: 24 original creatures across eight types (Fire, Water, Grass, Electric, Flying, Bug, Rock, Ice) in the spirit of the first-generation games. Starters Cindle, Shellby and Sprigby evolve visibly over three stages. Each creature has a signature move, an ability, four stats (Power, Guard, Speed, Stamina) and type strengths and weaknesses that change how it battles.
- **Battles**: spar, wild, trainer, Keeper and Battle Tower battles; Keeper battles in a 2.5D stadium. Catch wild creatures with Poké Balls (one per finished habit, or buy them at the Poké Mart); losing only means a rest.
- **After the story**: daily quests, weekly Keeper's Hall rematches and the Battle Tower.

## Rules it keeps (from CLAUDE.md)

- Steps, coins and crests come only from real habits, tasks, perfect days and reflections.
- Each Keeper can be challenged only once that chapter's habit goal is met; crest gates between regions open with the previous crest.
- Original creatures only; no fainting, no shaming. Undo takes back the coins it earned.

## Porting order (suggested)

1. Journal: one new table for the daily score and note; the squares reuse "add a missed session" and "remove a session".
2. World and battles.
