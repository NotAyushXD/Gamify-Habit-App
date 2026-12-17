# Habit Quest · The Vale

Open **World** in the Android app, or choose **Explore the Vale** on Today. The APK includes the campaign, arena, field guide, and artwork for offline play. Add or check off habits on the native Today screen. World reads confirmed check-ins and completed tasks from the device database; campaign progress starts on your first visit and persists on this device. The original reward collection remains available from Today.

For the standalone browser edition, open `habit-quest.html`. The game libraries are included locally. An empty save starts with no habits, tasks, check-ins, coins, meadow steps or crests. The town paths are free. Create a habit on Today and log a check-in to earn your first steps and ball. Desktop play pairs the map with the current chapter and partner. On phones, the map fills the play area. Open **Device controls** beneath the game to adjust the simulated clock, sensors and permissions.

A short [Forge Dojo battle with Sprigby](previews/sprigby-forge-dojo.mp4) shows the matchup hint, Vine Lash and Rootbound Ram.

`habit-quest-characters.html` is a companion page: every person, Keeper and creature as drawn in the game, each creature's powers, the type chart and the full story.

Nana Rue introduces Sprigby, Cindle and Shellby with illustrated partner cards. Story dialogue shows the next action immediately, with longer chapter text available to expand.

The playable browser world uses a fixed isometric camera. Routes, interiors and battles share tile coordinates, depth-tested scenery and posed character meshes. The meadow guardian stands by the pond. Tap a floor tile to walk there. Tap a person, doorway, sign or furnishing to walk up and interact. The ground ring marks your destination, and the action button shows what you are facing. During free movement in the field, keyboard and stick directions follow the screen. The route map and tracker menus use their overhead and journal views.

## What it shows

- **Today**: your scheduled habits come first, followed by the next field letter and an optional return to the world. Rest days show the next scheduled habit.
- **Journal**: a bullet-journal tracker (habits as columns, days as rows, marker squares, happiness score, "what made me happy"), plus Insights. **Edit** mode lets you tap squares to mark done or not done (with Undo), open a habit's editor from its name, and add a new habit.
- **World**: eight chapters across the Vale, each a region with a gym, two gym trainers and a Keeper (leader). Enterable buildings (home, Rest House, Poké Mart, gyms), touch and keyboard controls, and meadow expeditions with your current party. Walk with WASD or the arrows, hold Shift to run, press E to interact and M for the map.
- **Story**: prologue, a page per chapter and an ending, told through the player, Mum, Nana Rue and the rival June. Each chapter reveals a field letter per scheduled check-in day. The eight chapters ask for 1, 2, 2, 2, 3, 3, 3 and 4 new dates respectively. A gap preserves progress. Beat the two students and the Keeper to collect the crest and begin the next chapter’s count. The first field letter teaches Shell Bump, Shoulder Feint or Rootbound Ram according to your starter. These neutral attacks work against every type. At personal Power 12, signature accuracy rises from 88% to 93%. After the Grove Crest, open a compatible partner’s Companidex to teach or restore its second attack for free. Vine Snare delays the opponent, Ember Step speeds up Cindle’s next turn, and Tide Guard shields Shellby. Each effect requires a hit.
- **Creatures**: 38 original creatures (including evolved forms and three legendaries) across eight types (Fire, Water, Grass, Electric, Flying, Bug, Rock, Ice) in the spirit of the first-generation games. Starters Cindle, Shellby and Sprigby evolve visibly over three stages. Each creature has a signature move, an ability, four stats (Power, Guard, Speed, Stamina) and type strengths and weaknesses that change how it battles.
- **Battles**: spar, wild, trainer, Keeper and Battle Tower battles. All five use field movement, Dodge and the same move controls. Attack buttons show the damage range on a hit and its accuracy for the selected style. The recovery button shows how much health your partner can regain. Spar tickets and Tower floor rewards carry over between visits. Catch wild creatures with Poké Balls (one per finished habit, or buy them at the Poké Mart); losing only means a rest.
- **After the story**: weekly Keeper's Hall rematches and the Battle Tower.

- **Companidex and team**: the Companidex lists what you've caught; switch your companion any time from Today, the Companidex, the World menu or before a Keeper battle. Each creature trains on its own from the habits you finish while it's with you; caught creatures join a little below the local trainers, so habits close the gap.
- **Fair rewards**: the first 10 habits and 6 tasks each day earn rewards; back-filled days fix your record but don't add bond, power, steps or crests.

The browser game saves your campaign in local storage. Reloading returns you to your last route checkpoint with your party, inventory, discoveries and completed challenges. The simulator’s **Load sample campaign** and **Fresh install** controls start a new save.

## Game sound

Tap or press a key in the game to start audio. The speaker button opens separate Music, Ambience and Effects sliders and a mute switch. The browser remembers the mix on reload. In the meadow, footsteps change in tall grass and birds give way to rain when the weather turns. Friendly Spar has a wooden-court rhythm. In the Tower, listen for the clock and Vela’s two-note command signal.

## Friendly Spar and Battle Tower

Friendly Spar takes place on the wooden floor of Willowby Arena. After earning eight crests, open **Journey menu → Battle Tower** to climb one floor a day in the Meridian Observatory. Warden Vela patrols the east side of the brass dial. Watch for a short cut before a quick strike, a raised arm before a release, or crossed arms for a guard. Each cleared floor and its reward are saved. [Watch the 15-second arena comparison](previews/tower-observatory.mp4)

## Wild encounters and meadow expeditions

Walk into tall grass in **World** to look for wild creatures. When one appears, the camera closes in on the patch you just entered. Paths, banks, trees, buildings and nearby trainers use the same map coordinates in both views. The two creatures circle while you choose moves, switch partners, dodge attacks or aim a Poké Ball. After a win, catch or escape, the camera returns to your route tile. The encounter uses the step you spent entering the grass.

Challenge a trainer to battle beside them on the route or on the court inside their dojo. You can move, dodge, choose attack styles, switch partners or withdraw. Trainer wins count toward the same coins, crests and weekly Keeper ribbons. Comet Rider and the opposing coach signal the move their partner is about to use. Walk up to a spectator for a courtside remark. Tap **Talk** or press **C** for another line while the battle continues.

In a trainer battle, the two coaches take opposite ends of a walkable lane and their partners fight between them. In story dojos, the match takes place on the central mat. The other students, Keeper and guide follow room paths to the sidelines and return to their posts after a win, loss or withdrawal. Friendly Spar uses its own practice benches and wooden court. The shop shelves, healing station and open journal at home mark their corresponding interactions.

Meadow Camp sits on the north edge of **Hilltop Meadow** in Chapter 3. Earn the Spark Crest, cross the Hilltop gate and follow the trail beside the Bloom Dojo to the canvas tent. Entering costs one step. Walk to the sign on the north bank of the pond, then report to June to complete the camp survey. You can keep exploring, or use **Trail** to return to Hilltop Meadow. The campaign remembers camp visits and survey progress when you switch tabs or reload.

The story uses its party, earned Poké Balls, local species and crest gates. Completed habits affect mood and encounter weights. Completed tasks supply bait, and a perfect day earns a lure. Catches, battle wins, research and remaining supplies carry back into the campaign.

Old meadow bookmarks open the World tab of the campaign.

## Rules it keeps (from CLAUDE.md)

- Steps, coins and crests come only from real habits, tasks, perfect days and reflections.
- Each Keeper can be challenged only once that chapter's habit goal is met; crest gates between regions open with the previous crest.
- Original creatures only; no fainting, no shaming. Undo takes back the coins it earned.

## Android persistence

World opens the native Journal for daily happiness scores and notes. Android stores the campaign and tracker together in Room. Use **Settings → Progress backup** to save or restore them together. The standalone browser edition keeps its own local save.

See the [Android installation and upgrade guide](../README.md) for the APK and v0.17 migration.
