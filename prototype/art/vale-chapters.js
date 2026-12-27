// The route, its Keeper's mat and the field guide share one chapter identity.
// Landmark coordinates are blocked scenery tiles. Movement uses the original map.
const ValeChapters = {
  1: {name:'Willowby Town', view:'art/scenery/view-c1.webp', ink:'#805642', mark:'M-13 8 -8 -8 3 -13 14 -3 9 9 -3 13Z M-8 -8 -1 1 14 -3 M-1 1 -3 13', landmark:'bench', action:"Inspect bench", place:"Trackside bench", description:"Bram has worn a groove in the seat changing his running shoes. Someone has chalked three little tally marks on the arm.", tile:[12,22]},
  2: {name:'Lantern Path', view:'art/scenery/view-c2.webp', ink:'#876424', mark:'M2 -15 -11 3 -2 3 -4 15 12 -5 2 -5Z', landmark:'lantern', action:"Inspect lantern", place:"Lantern Path", description:"A wick trimmer hangs below the glass. Lio leaves it here for whoever comes to light the path next.", tile:[7,12]},
  3: {name:'Hilltop Meadow', view:'art/scenery/view-c3.webp', ink:'#487345', mark:'M-11 11Q-15 -9 13 -13Q14 9 -6 10 M-11 13 6 -5', landmark:'herb-bed', action:"Inspect herbs", place:"Fen’s herb bed", description:"Mint and lemon balm grow in short, tidy rows. A few shoots have been clipped for Fen’s tea.", tile:[12,3]},
  4: {name:'Mistral Coast', view:'art/scenery/view-c4.webp', ink:'#356e7a', mark:'M-15 3Q-8 5 -5 -4Q1 -17 11 -10Q3 -9 7 -2Q10 3 15 2 M-15 9Q-9 12 -3 8T10 8L15 8', landmark:'ferry', action:"Inspect ferry", place:"Maris’s ferry", description:"A strip of pale timber interrupts the dark old hull. Maris carved the date into each plank she replaced.", tile:[1,12]},
  5: {name:'Ember Ridge', view:'art/scenery/view-c5.webp', ink:'#975634', mark:'M-3 13Q-16 9 -10 -4L-5 0Q0 -6 -1 -15Q13 -6 11 4Q11 11 4 13Q7 5 1 2Q1 8 -3 13Z', landmark:'forge', action:"Inspect forge", place:"Dara’s forge", description:"The coals glow under a blackened hood. Beside the anvil lies Dara’s father’s hammer, its handle polished smooth.", tile:[5,10]},
  6: {name:'Starfall Woods', view:'art/scenery/view-c6.webp', ink:'#486550', mark:'M-2 -14Q0 -6 6 -4Q3 3 -1 8Q-9 3 -11 -2Q-4 -5 -2 -14Z M-8 13 1 -6 M8 -10v6 M5 -7h6', landmark:'ranger-log', action:"Read ranger log", place:"Ilo’s field notes", description:"A fresh date tops the page. Below it Ilo has sketched a moth, a sprouting fern and the shape of last night’s moon.", tile:[3,10]},
  7: {name:'Frostpeak Pass', view:'art/scenery/view-c7.webp', ink:'#4d7186', mark:'M0 -14V14 M-12 -7 12 7 M-12 7 12 -7 M-4 -10 0 -7 4 -10 M-4 10 0 7 4 10 M-10 -2 -6 -4 -6 -8 M10 2 6 4 6 8', landmark:'cairn', action:"Inspect cairn", place:"Pass cairn", description:"The top stone is dusted with snow. A ribbon tied on its sheltered side points back toward the Rest House.", tile:[2,17]},
  8: {name:'The Summit', view:'art/scenery/view-c8.webp', ink:'#756184', mark:'M-15 9 -4 -6 0 -1 6 -12 16 9Z M1 3 5 -2 9 1', landmark:'summit-arch', action:"Read monument", place:"The Keepers’ Monument", description:"Eight crest emblems encircle the stone.", tile:[10,1]}
};

// One letter arrives for each scheduled check-in day in the current chapter.
const ValeFieldNotes = {
  1: ["Bram draws a circle with track chalk. Your partner practises a short, steady strike inside it. “That one works against any type.”"],
  2: ["June finds a lantern with a cracked pane. She leaves her scarf tied to its post so Lio can find it.", "A square of amber glass has replaced June’s scarf. When Lio lights the wick, there’s a little gold patch on the path."],
  3: ["Fen sends June home with a single sprig of mint. The rest of the herb bed can wait.", "June’s mint has rooted in the camp mug. Fen finally gets the cup of tea she was promised."],
  4: ["Maris finds the ferry bell in a basket of old rope. A gull sits on it while she works.", "A bell rings twice across the inlet. Mum texts June a picture of the first ferry home."],
  5: ["Dara lays her father’s hammer beside a bent brass hinge. June holds the lamp.", "June files one edge smooth. Dara runs her thumb along it and hands the file back with a grin.", "The forge door swings shut without a squeak. Dara stamps a tiny star on June’s first hinge."],
  6: ["Ilo draws a moth in the margin of his trail book and leaves the facing page blank for June.", "June sketches two feelers peeking out from under a leaf. Ilo brings a stool and waits beside her.", "The moth opens its wings. There are two different drawings in the book now, both signed."],
  7: ["A red mitten hangs on the first snow pole. Rhea remembers the traveller who lost it.", "June carries the mitten up the pass. From the next marker she can smell the cocoa.", "The mitten fits the visitor at the Rest House. Rhea pours one more cup for the walk back."],
  8: ["Rue takes her old walking stick out of the cupboard. Mum puts the kettle on for the early start.", "June ties a strip of blue cloth to a branch where the summit trail forks.", "Aurelia brushes the snow from a second stone seat. She can see a blue ribbon far below.", "A walking stick taps the last marker. Rue pauses to catch her breath, then takes your arm for the final stretch."]
};
const ValePracticeMoves = {shellby:"Shell Bump", cindle:"Shoulder Feint", sprigby:"Rootbound Ram"};
function valeHabitGoal(chapter) {
  const days = ValeFieldNotes[chapter].length;
  return days === 1 ? "check off one scheduled habit" : `check off a scheduled habit on ${days} different days after the previous crest (a perfect day counts twice)`;
}
