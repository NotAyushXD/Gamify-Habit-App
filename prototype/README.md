# Habit Quest prototype

`habit-quest.html` is an interactive design prototype of the app, made before porting the ideas to Kotlin/Compose. Open it in a browser (it loads React, Babel, Tailwind and fonts from public CDNs). It runs inside a 360×800 phone frame with sample data.

Live version: https://claude.ai/artifact/Ho11VAppVZpYZmttx7jnQB

`habit-quest-characters.html` is a companion page: every person, Keeper and creature as drawn in the game, each creature's powers, the type chart and the full story.

## What it shows

- **Today**: calm redesign of the Today screen, a reflection card, and a World card with steps.
- **Journal**: a bullet-journal tracker (habits as columns, days as rows, marker squares, happiness score, "what made me happy"), plus Insights. **Edit** mode lets you tap squares to mark done or not done (with Undo), open a habit's editor from its name, and add a new habit.
- **World**: eight chapters across the Vale, each a region with a gym, two gym trainers and a Keeper (leader). Enterable buildings (home, Rest House, Poké Mart, gyms), touch and keyboard controls, and meadow expeditions with your current party. Walk with WASD or the arrows, hold Shift to run, press E to interact and M for the map.
- **Story**: prologue, a page per chapter and an ending, told through the player, Mum, Nana Rue and the rival June. Each gym's challenge needs a harder real-habit goal (3 habits in chapter 1 up to a 14-day streak and 80% over 30 days in chapter 8).
- **Creatures**: 38 original creatures (including evolved forms and three legendaries) across eight types (Fire, Water, Grass, Electric, Flying, Bug, Rock, Ice) in the spirit of the first-generation games. Starters Cindle, Shellby and Sprigby evolve visibly over three stages. Each creature has a signature move, an ability, four stats (Power, Guard, Speed, Stamina) and type strengths and weaknesses that change how it battles.
- **Battles**: spar, wild, trainer, Keeper and Battle Tower battles. All five use field movement, Dodge and the same move controls. Spar tickets and Tower floor rewards carry over between visits. Catch wild creatures with Poké Balls (one per finished habit, or buy them at the Poké Mart); losing only means a rest.
- **After the story**: daily quests, weekly Keeper's Hall rematches and the Battle Tower.

- **Companidex and team**: the Companidex lists what you've caught; switch your companion any time from Today, the Companidex, the World menu or before a Keeper battle. Each creature trains on its own from the habits you finish while it's with you; caught creatures join a little below the local trainers, so habits close the gap.
- **Fair rewards**: the first 10 habits and 6 tasks each day earn rewards; back-filled days fix your record but don't add bond, power, steps or crests.

The browser game saves your campaign in local storage. Reloading returns you to your last route checkpoint with your party, inventory, discoveries and completed challenges. The simulator’s **Reset demo data** and **Fresh install** controls start a new save.

## Game sound

Tap or press a key in the game to start audio. The speaker button opens separate Music, Ambience and Effects sliders and a mute switch. The browser remembers the mix on reload. In the meadow, footsteps change in tall grass and birds give way to rain when the weather turns. Friendly Spar has a wooden-court rhythm. In the Tower, listen for the clock and Vela’s two-note command signal.

## Friendly Spar and Battle Tower

Friendly Spar takes place on the wooden floor of Willowby Arena. After earning eight crests, open **Journey menu → Battle Tower** to climb one floor a day in the Meridian Observatory. Warden Vela patrols the east side of the brass dial. Watch for a short cut before a quick strike, a raised arm before a release, or crossed arms for a guard. Each cleared floor and its reward are saved. [Watch the 15-second arena comparison](previews/tower-observatory.mp4)

## Wild encounters and meadow expeditions

Walk into tall grass in **World** to look for wild creatures. When one appears, the camera closes in on the patch you just entered. Paths, banks, trees, buildings and nearby trainers use the same map coordinates in both views. The two creatures circle while you choose moves, switch partners, dodge attacks or aim a Poké Ball. After a win, catch or escape, the camera returns to your route tile. The encounter uses the step you spent entering the grass.

Challenge a trainer to battle beside them on the route or on the court inside their dojo. You can move, dodge, choose attack styles, switch partners or withdraw. Trainer wins count toward the same coins, crests and weekly Keeper ribbons. Comet Rider and the opposing coach signal the move their partner is about to use. Walk up to a spectator for a courtside remark. Tap **Talk** or press **C** for another line while the battle continues.

For a meadow expedition, choose **Meadow Camp** in the World tab after the starter scene. One step takes you from the current route to Willowby Meadow Camp. The meadow supports tap-to-walk, running, sneaking, dodging, drag-to-throw catches and battles with Swift and Heavy moves. Talk to Nana Rue or June at camp for the current chapter and Keeper objective. **Return to route** resumes the chapter at the point of departure.

The story uses its party, earned Poké Balls, local species and crest gates. Completed habits affect mood and encounter weights. Completed tasks supply bait, and a perfect day earns a lure. Catches, battle wins, research and remaining supplies carry back into the campaign.

Open `habit-quest-field-demo.html` for the practice lobby and its adjustable sample day. Both entries run the field in `habit-quest.html`.

## Rules it keeps (from CLAUDE.md)

- Steps, coins and crests come only from real habits, tasks, perfect days and reflections.
- Each Keeper can be challenged only once that chapter's habit goal is met; crest gates between regions open with the previous crest.
- Original creatures only; no fainting, no shaming. Undo takes back the coins it earned.

## Porting order (suggested)

1. Journal: one new table for the daily score and note; the squares reuse "add a missed session" and "remove a session".
2. World and battles.
