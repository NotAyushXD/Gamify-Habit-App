# Habit Quest prototype

`habit-quest.html` is an interactive design prototype of the app, made before porting the ideas to Kotlin/Compose. Open it in a browser (it loads React, Babel, Tailwind and fonts from public CDNs). It runs inside a 360×800 phone frame with sample data.

Live version: https://claude.ai/artifact/Ho11VAppVZpYZmttx7jnQB

`habit-quest-characters.html` is a companion page: every person, Keeper and creature as drawn in the game, each creature's powers, the type chart and the full story.

## What it shows

- **Today**: calm redesign of the Today screen, a reflection card, and a World card with steps.
- **Journal**: a bullet-journal tracker (habits as columns, days as rows, marker squares, happiness score, "what made me happy"), plus Insights. **Edit** mode lets you tap squares to mark done or not done (with Undo), open a habit's editor from its name, and add a new habit.
- **World**: eight chapters across the Vale, each a region with a gym, two gym trainers and a Keeper (leader). Enterable buildings (home, Rest House, Poké Mart, gyms), handheld-style D-pad/A/B/START/SELECT controls, and a smooth tile-by-tile walk cycle for people and the companion.
- **Story**: prologue, a page per chapter and an ending, told through the player, Mum, Nana Rue and the rival June. Each gym's challenge needs a harder real-habit goal (3 habits in chapter 1 up to a 14-day streak and 80% over 30 days in chapter 8).
- **Creatures**: 38 original creatures (including evolved forms and three legendaries) across eight types (Fire, Water, Grass, Electric, Flying, Bug, Rock, Ice) in the spirit of the first-generation games. Starters Cindle, Shellby and Sprigby evolve visibly over three stages. Each creature has a signature move, an ability, four stats (Power, Guard, Speed, Stamina) and type strengths and weaknesses that change how it battles.
- **Battles**: spar, wild, trainer, Keeper and Battle Tower battles; Keeper battles in a 2.5D stadium. Catch wild creatures with Poké Balls (one per finished habit, or buy them at the Poké Mart); losing only means a rest.
- **After the story**: daily quests, weekly Keeper's Hall rematches and the Battle Tower.

- **Companidex and team**: the Companidex lists what you've caught; switch your companion any time from Today, the Companidex, the World menu or before a Keeper battle. Each creature trains on its own from the habits you finish while it's with you; caught creatures join a little below the local trainers, so habits close the gap.
- **Fair rewards**: the first 10 habits and 6 tasks each day earn rewards; back-filled days fix your record but don't add bond, power, steps or crests.

## Field demo (separate, not wired into the app yet)

`habit-quest-field-demo.html` is a standalone experiment for a different battle style: explore a meadow, sneak through tall grass, drag a Poké Ball onto a creature to catch it, or throw your partner to battle on the spot with turn order, Swift/Heavy styles, dodges and type stream attacks. It also tries three ideas meant to tie play to habits:

1. **Habit-powered expedition**: a "Today" panel (in the app this would come from real habits) sets your Poké Balls and bait, which types appear (Mind: Water/Electric/Ice, Body: Fire/Rock/Flying, Soul: Grass/Bug), streak unlocks (3 days: misty meadow, 7: the Elder, 14: a legendary), a rare lure for a perfect day, morning or evening, and a short daylight timer with a summary.
2. **Research**: six small tasks per species (catch one, catch three, catch one asleep or eating, catch one unseen, win a battle, see its signature move) fill a field notebook page.
3. **Partner walks with you**: in a mood set by today's habits, and sniffs out hidden creatures and berries.

It reuses the game's art but runs on its own. Some app rules (for example the no-fainting wording) aren't applied to it yet.

## Rules it keeps (from CLAUDE.md)

- Steps, coins and crests come only from real habits, tasks, perfect days and reflections.
- Each Keeper can be challenged only once that chapter's habit goal is met; crest gates between regions open with the previous crest.
- Original creatures only; no fainting, no shaming. Undo takes back the coins it earned.

## Porting order (suggested)

1. Journal: one new table for the daily score and note; the squares reuse "add a missed session" and "remove a session".
2. World and battles.
