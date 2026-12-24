// Run with CAMP_SHOTS set to a directory to save both phone sizes.
const assert = require("node:assert/strict");
const withAndroidWorld = require("./android-world.cjs");

withAndroidWorld(async ({p, origin, errors, shot, scene, stick}) => {
  p.on("console", message => {
    if (message.type() === "error") errors.push(message.text());
  });
  await p.goto(origin + "habit-quest.html#world");
  await p.waitForFunction(() => typeof emptyDb === "function");
  const positions = [["entrance",5,11], ["back",5,2], ["left",1,6], ["right",9,10]];
  for (const [width,height] of [[412,780], [360,700]]) {
    await p.setViewportSize({width,height});
    for (const [label,x,y] of positions) {
      await p.evaluate(({x,y}) => {
        const day = realToday(), db = emptyDb(day);
        Object.assign(db, {owned:[{id:"cindle",day}], companion:"cindle", starter:"cindle",
          starterChosen:true, journeyDay:day, seenWelcome:true});
        Object.assign(db.world, {map:"gym-c1", x, y, dir:"up", hp:100, startingSteps:100, seen:["prologue","ch1"]});
        sessionStorage.nextSeed = JSON.stringify({version:1, calendarDay:day, db, now:{day,min:680}, tab:"world"});
      }, {x,y});
      await p.reload();
      await p.locator("#boot").waitFor({state:"detached"});
      await stick.waitFor();
      const bounds = await scene("gym-c1").evaluate(el => {
        const map = MAPS["gym-c1"], tile = WCFG.tile;
        const matrix = new DOMMatrixReadOnly(getComputedStyle(el).transform);
        const base = el.parentElement.getBoundingClientRect();
        const bounds = [];
        for (const x of [0,map.rows[0].length*tile]) {
          for (const y of [0,map.rows.length*tile]) {
            const point = matrix.transformPoint({x,y});
            const lift = x && y ? 0 : -ValeIso.project(0,0,1.6*tile).y * Math.hypot(matrix.a,matrix.c);
            bounds.push({name:"floor "+x+","+y, left:base.left+point.x, right:base.left+point.x,
              top:base.top+point.y-lift, bottom:base.top+point.y});
          }
        }
        for (const npc of map.npcs) {
          const model = el.querySelector('[data-route-target="'+npc.x+','+npc.y+'"] [data-model="person"]');
          if (!model) throw Error("Missing "+npc.name);
          bounds.push({name:npc.name, ...model.getBoundingClientRect().toJSON()});
        }
        return bounds;
      });
      await shot(width+"-"+label);
      for (const b of bounds) {
        // CSS serializes the matrix with finite precision.
        assert.ok(b.left >= 9.99 && b.right <= width-9.99 && b.top >= 117.99 && b.bottom <= height-123.99,
          width+" "+label+" "+JSON.stringify(b));
      }
    }
  }
  assert.deepEqual(errors, []);
  console.log("Stone Dojo floor, raised walls and all NPCs fit at all eight phone positions");
}).catch(error => { console.error(error); process.exitCode = 1; });
