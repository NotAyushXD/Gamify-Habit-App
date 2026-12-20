// Run with Playwright installed: node tests/campaign-regression.cjs [path/to/habit-quest.html]
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const file = process.argv[2] || path.join(__dirname, "../habit-quest.html");
const url = pathToFileURL(path.resolve(file)).href;
const key = "habit-quest:campaign:v1";
const crests = Array.from({length:8}, (_, i) => "c"+(i+1));
const chapters = ["prologue", ...crests.map(c => "ch"+c.slice(1))];

async function run() {
  const browser = await chromium.launch({channel:process.env.BROWSER_CHANNEL || "chromium"});
  const context = await browser.newContext({offline:true, reducedMotion:"reduce", viewport:{width:1050,height:900}});
  const page = await context.newPage();
  page.setDefaultTimeout(9000);
  page.setDefaultNavigationTimeout(45000);
  const errors = [];
  page.on("pageerror", e => errors.push(e.message));
  const button = name => page.getByRole("button",{name,exact:true});
  const dialog = page.locator(".route-dialog");
  const read = () => page.evaluate(k => JSON.parse(localStorage.getItem(k)), key);
  const interact = () => page.locator(".trail-talk").click();
  const close = () => dialog.locator("footer button").last().click();
  const map = id => page.locator('.trail-scenery [data-iso-world="'+id+'"]');
  const nextTile = (x,y) => page.waitForFunction(([x,y])=>{
    const actor = document.querySelector('.trail-scenery [data-actor="rider"]');
    if (!actor) return false;
    const matrix = new DOMMatrixReadOnly(actor.parentElement.parentElement.style.transform);
    return Math.round(matrix.e/32) === x && Math.round((matrix.f+26.4)/32) === y;
  },[x,y]);
  async function walk(direction,x,y) {
    await page.keyboard.down(direction);
    try { await nextTile(x,y); } finally { await page.keyboard.up(direction); }
    await page.waitForTimeout(430);
  }
  try {
    await page.goto(url);
    await page.getByRole("heading",{name:"Welcome to Habit Quest"}).waitFor();
    const lessons = await page.evaluate(() => STARTERS.flatMap(starter => lineOf(starter).map(id => {
      const c = creature(id), attacker = {c,power:12};
      const taught = lfMoves(c,true), strike = taught.find(m => m.neutral), signature = taught[2];
      const resisted = Object.keys(LF_TYPEMOVE).find(dim => matchup(c.dim,dim) < 0);
      const damage = (move,dim,weather="sun") => lfDmg(move,"normal",attacker,{c:{...c,dim},power:12},false,weather,1);
      return {starter, move:strike.name, locked:lfMoves(c,false).every(m => !m.neutral),
        even:damage(signature,c.dim)*signature.acc > damage(strike,c.dim)*strike.acc,
        fallback:damage(strike,resisted)*strike.acc > damage(signature,resisted)*signature.acc,
        neutral:damage(strike,resisted,"rain") === damage(strike,c.dim)};
    })));
    assert.equal(lessons.length,9);
    for (const entry of lessons) {
      assert.equal(entry.move,{cindle:"Shoulder Feint",shellby:"Shell Bump",sprigby:"Rootbound Ram"}[entry.starter]);
      assert.ok(entry.locked && entry.even && entry.fallback && entry.neutral,JSON.stringify(entry));
    }
    console.log("Every starter and evolution has a neutral fallback and a stronger signature in an even matchup");

    const training = await page.evaluate(() => STARTERS.flatMap(starter => lineOf(starter).map(id => {
      const c = creature(id), before = lfMoves(c,true,11), after = lfMoves(c,true,12), equipped = lfMoves(c,true,12,true);
      return [starter, before[2].acc, after[2].acc, equipped[1].effect, equipped.length === after.length,
        equipped[1].power < after[1].power && before[1].name === after[1].name && equipped[5].neutral];
    })));
    for (const [starter, ...values] of training) {
      assert.deepEqual(values,[88,93,{sprigby:"snare",cindle:"haste",shellby:"guard"}[starter],true,true]);
    }
    console.log("Power 12 mastery and the three Grove techniques passed for every starter evolution");

    const room = await page.evaluate(() => {
      const d = realToday(), db = emptyDb(d);
      const h = {id:1,name:"Walk",daysMask:127,mask:2,active:true,created:d-200,ws:480,we:540,type:"MANUAL"};
      const session = {id:2,habitId:1,day:d,start:500,status:"CONFIRMED",source:"MANUAL"};
      const source = {habits:[h],sessions:[session,{...session,id:7,day:d-1}],tasks:[]};
      db.companion = "sprigby"; db.journeyDay = d;
      const first = projectTracker(db,source,d);
      const refreshed = projectTracker({...first,companion:"shellby"},{...source,habits:[{...h,daysMask:0}]},d);
      const undone = projectTracker(refreshed,{...source,sessions:[]},d);
      return [first.sessions.length, refreshed.sessions[0].comp, refreshed.sessions[0].scheduled,
        refreshed.habits[0].days.some(Boolean), undone.sessions.length, first.habits[0].created === d];
    });
    assert.deepEqual(room,[1,"sprigby",true,false,0,true]);
    console.log("Native check-ins respect the journey start, companion assignment, schedule edits, and undo");

    const welcome = await page.evaluate(() => {
      const today = realToday(), day = today - 1, now = {day:today, min:510};
      const habit = {id:1,name:"Walk",daysMask:127,mask:2,active:true,created:day,ws:480,we:540,type:"MANUAL"};
      const session = {id:2,habitId:1,day,start:500,status:"CONFIRMED",source:"MANUAL"};
      const tracker = {habits:[habit],sessions:[session],tasks:[],journal:{}};
      const reward = (db, clock=now) => {
        const D = deriveToday(db,clock);
        return [D.steps,D.balls,chapterProgress(db,D,GYMS[0]).earned,D.coins,D.growth,D.bond];
      };
      const first = newTrackerCampaign(tracker,day,day);
      const delayed = newTrackerCampaign(tracker,today,day);
      const reloaded = readCampaign(JSON.stringify({version:1,now,db:delayed}),tracker).db;
      const undone = projectTracker(reloaded,{...tracker,sessions:[]},today);
      return {first:reward(first,{...now,day}), delayed:reward(delayed), restored:reward(reloaded),
        later:reward(newTrackerCampaign(tracker,day+7,day),{...now,day:day+7}),
        refreshed:reward(projectTracker(delayed,tracker,today)), undone:reward(undone),
        noCredit:reward(newTrackerCampaign(tracker,today,null)),
        future:reward(newTrackerCampaign(tracker,today,today+1)),
        existing:reward(readCampaign(JSON.stringify({version:1,now,db:emptyDb(today)}),tracker).db)};
    });
    assert.deepEqual(welcome.first,[50,1,1,20,20,0]);
    for (const key of ["delayed","later","restored","refreshed"]) assert.deepEqual(welcome[key],welcome.first,key);
    for (const key of ["undone","noCredit","future","existing"]) assert.deepEqual(welcome[key],[0,0,0,0,0,0],key);
    console.log("First-day rewards survived a delayed first visit, refresh and reload without changing existing saves or undo");

    const lateDojos = await page.evaluate(() => GYMS.slice(4).map(gym => {
      const students = MAPS["gym-"+gym.id].npcs.filter(n => n.kind === "TRAINER");
      return {
        students:students.map(n => [n.name,n.cid]),
        local:students.every(n => MAPS[gym.region].wild.includes(n.cid)),
        grassOpening:students.some(n => matchup("GRASS",creature(n.cid).dim) > 0)
      };
    }));
    for (const dojo of lateDojos) {
      assert.equal(dojo.students.length,2);
      assert.ok(dojo.local && dojo.grassOpening,JSON.stringify(dojo));
    }
    assert.deepEqual(await page.evaluate(() => GYMS.map(g => ValeFieldNotes[g.n].length)),[1,2,2,2,3,3,3,4]);

    for(let i=0;i<4;i++) await button("Next").click();
    await button("Look around first").click();
    assert.equal(await page.getByText("Daily quests",{exact:true}).count(),0);
    await button("World").click();
    await button("Meet the couriers").waitFor();
    assert.equal(await page.locator(".summit-postcard").count(),1);
    assert.equal(await page.locator("[data-courier]").count(),3);
    const initial = await read();
    for (const field of ["habits","tasks","sessions","spars","owned"]) assert.deepEqual(initial.db[field],[]);
    assert.equal(initial.db.firstEggStart,0);
    assert.equal(initial.db.world.hp,100);
    assert.deepEqual(initial.db.world.badges,[]);
    assert.equal(initial.db.world.startingSteps,0);
    await button("Meet the couriers").click();
    await button("Shellby").click();
    assert.match(await page.locator(".starter-decision").innerText(),/pond/);
    await button("Choose Shellby").click();
    await button("Set out together").click();
    await button("Walk to camp").waitFor();
    await page.reload();
    await button("Walk to camp").click();
    await nextTile(10,34);
    await page.locator(".route-destination").waitFor({state:"detached"});
    assert.equal((await read()).db.world.spent,0);
    assert.equal((await read()).db.owned.length,1);
    await button("Rue’s note").click();
    await dialog.waitFor();
    assert.match(await dialog.innerText(),/My first walk/);
    await button("Add my first habit").click();
    await page.getByRole("button",{name:/Drink water$/}).click();
    await button("Add habit").click();
    await button("World").click();
    async function bramGoal() {
      await button("Journey menu").click();
      await page.getByRole("menuitem",{name:"Story",exact:true}).click();
      const line = await dialog.innerText();
      await close();
      return line;
    }
    const supplies = page.getByRole("button",{name:/^Trail supplies,/});
    await supplies.click();
    assert.match(await dialog.innerText(),/first habit check-in today earns 20 steps/);
    await close();
    assert.match(await bramGoal(),/0 of 1 check-in day/);
    await button("Today").click();
    await page.locator(".device-tools summary").click();
    for (let i=0;i<3;i++) {
      if (i) await button("Next day").evaluate(el=>el.click());
      await button("Mark Drink water done").click();
      if (i === 0) {
        await page.getByText(/Bram’s lesson · Shell Bump/).waitFor();
        await page.getByText("Finish Drink water",{exact:true}).waitFor();
        assert.equal(await page.getByText(/do 2 habits before noon/i).count(),0);
        await page.getByText("All checked in for today.",{exact:true}).waitFor();
      }
    }
    await page.locator(".device-tools summary").click();
    await button("World").click();
    assert.match(await bramGoal(),/1 of 1 check-in day/);
    await supplies.focus();
    await page.keyboard.press("Enter");
    assert.match(await dialog.innerText(),/You earned (20|50) steps and 1 Poké Ball today/);
    await close();
    console.log("One habit qualified for Stone, with additional pre-crest days held out of Spark");
    await page.waitForTimeout(350);
    const baseline = await read();
    async function checkpoint(id,x,y,dir,badges,options={},expected=id,seed=baseline) {
      const save = structuredClone(seed);
      save.db.owned.push({id:"sprigby",day:save.now.day});
      Object.assign(save.db.world,{map:id,x,y,dir,badges,seen:chapters},options);
      save.tab = "world";
      await page.evaluate(([k,v])=>localStorage.setItem(k,JSON.stringify(v)),[key,save]);
      await page.reload();
      await map(expected).waitFor();
      await page.waitForTimeout(540);
    }

    async function loadToday(save) {
      await page.evaluate(([k,v])=>localStorage.setItem(k,JSON.stringify(v)),[key,save]);
      await page.reload();
      await button("Today").waitFor();
    }
    const stick=page.getByRole("group",{name:"Movement joystick"});
    async function stickPoint(dx,dy) {
      const r=await stick.boundingBox();
      return [r.x+r.width/2+dx,r.y+r.height/2+dy];
    }
    await checkpoint("willowby",8,17,"right",[]);
    await page.locator('.trail-controls[data-shoes="locked"]').waitFor();
    await page.mouse.move(...await stickPoint(0,0)); await page.mouse.down();
    await page.mouse.move(...await stickPoint(40,23));
    await nextTile(9,17);
    assert.equal(await page.locator(".route-run-hint").count(),0);
    await page.mouse.up();
    assert.deepEqual(await page.evaluate(()=>[routeStrideMs(false,true),routeStrideMs(false,false)]),[500,500]);
    await page.waitForTimeout(700);
    // A quick drag that turns and releases inside the first stride used to
    // spend an extra step after finger-up. Two separate taps still move twice.
    await page.mouse.move(...await stickPoint(0,0)); await page.mouse.down();
    await page.mouse.move(...await stickPoint(27,15));
    await page.waitForTimeout(80);
    await page.mouse.move(...await stickPoint(-26,15)); await page.mouse.up();
    await page.waitForTimeout(840);
    await nextTile(10,17);
    await page.mouse.click(...await stickPoint(9,4));
    await page.waitForTimeout(550);
    await nextTile(10,17);
    assert.equal(await page.evaluate(()=>stickHeading(1,.16,"east")),"east");
    assert.equal(await page.evaluate(()=>stickHeading(1,-.16,"east")),"east");
    assert.equal(await page.evaluate(()=>stickHeading(1,.49,"east")),"right");
    assert.equal(await page.evaluate(()=>stickHeading(1,.9,"east")),"angle-45");
    const courses=await page.evaluate(()=>Array.from({length:24},(_,i)=>{
      const rad=i*Math.PI/12, dir=stickHeading(Math.cos(rad),Math.sin(rad),null);
      let x=0,y=0,error=0,rest=0;
      for(let tick=1;tick<=48;tick++){
        const stride=stickStride(dir,rest), diag=STICK_DIAGONALS[stride.step];
        const [dx,dy]=diag ? [diag.dx,diag.dy] : DIRS[stride.step];
        x+=dx; y+=dy; rest=stride.rest;
        const p=ValeIso.project(x+(stride.offset?.x||0),y+(stride.offset?.y||0));
        error=Math.max(error,Math.abs(p.x*Math.sin(rad)-p.y*Math.cos(rad)));
      }
      return {angle:headingAngle(dir),error};
    }));
    for(const [i,{angle,error}] of courses.entries()){
      assert.equal(angle,i*15);
      assert.ok(error<1e-6,"drift while holding "+angle+"°");
    }
    console.log("All 24 steering angles track the thumb, quick turns release cleanly and jitter is filtered");
    await checkpoint("willowby",8,17,"right",["c1","c2"]);
    await page.locator('.trail-controls[data-shoes="equipped"]').waitFor();
    // Dead zone, buffered short gestures, straight screen travel, run, and release.
    await page.mouse.click(...await stickPoint(1,2));
    await nextTile(8,17);
    await page.mouse.dblclick(...await stickPoint(15,9),{delay:20});
    await nextTile(10,17);
    await page.waitForTimeout(450);
    await nextTile(10,17);
    await page.mouse.move(...await stickPoint(0,0)); await page.mouse.down();
    await page.mouse.move(...await stickPoint(-44,0));
    await page.locator(".route-run-hint").waitFor();
    await page.mouse.up();
    await nextTile(9,18);
    await page.waitForTimeout(500);
    await nextTile(9,18);
    await page.mouse.move(...await stickPoint(0,0)); await page.mouse.down();
    await page.mouse.move(...await stickPoint(14,8));
    await nextTile(10,18);
    await page.mouse.move(...await stickPoint(-14,8));
    await nextTile(10,19); // Turn without lifting the same pointer.
    await stick.dispatchEvent("pointercancel",{pointerId:1});
    await page.mouse.up();
    await page.waitForTimeout(650);
    await nextTile(10,19);
    await checkpoint("willowby",5,12,"down",["c1","c2"]);
    await page.mouse.click(...await stickPoint(0,32));
    await page.waitForTimeout(650);
    // The diagonal would cut the pond's corner, so the player slides one straight tile instead of stopping.
    await nextTile(6,12);
    for (const [screenX,screenY,heading] of [[0,-1,"north"],[1,-.57,"up"],[1,0,"east"],[1,.57,"right"],[0,1,"south"],[-1,.57,"down"],[-1,0,"west"],[-1,-.57,"left"]]) {
      assert.equal(await page.evaluate(([x,y])=>stickHeading(x,y,null),[screenX,screenY]),heading);
    }
    const route = page.locator(".journey-map");
    for (const minutes of [720,1260]) {
      const seed = structuredClone(baseline);
      seed.now.min = minutes;
      await checkpoint("willowby",10,17,"right",["c1","c2"],{},"willowby",seed);
      await page.locator("canvas[data-route-plane]").first().waitFor();
      const sky = await route.getAttribute("data-iso-sky");
      assert.equal(sky,minutes===720 ? "day" : "night");
      await page.locator(".trail-actions").getByRole("button",{name:"Map",exact:true}).click();
      await page.locator(".route-atlas").waitFor();
      await page.keyboard.press("Escape");
      await page.locator(".route-atlas").waitFor({state:"detached"});
      await nextTile(10,17);
      await interact();
      await button("Battle!").click();
      const encounter = page.locator('.focus-field[aria-label="Trainer battle"]');
      const ground = encounter.locator('img[data-battle-map="willowby"]').first();
      await ground.waitFor({state:"attached"});
      await ground.evaluate(img=>img.decode());
      assert.equal(await ground.getAttribute("src"),"art/willowby/"+sky+"-open.webp");
      assert.equal(await encounter.locator(".focus-viewport").getAttribute("data-iso-sky"),sky);
      const atmosphere = overlay => overlay.evaluate(el=>getComputedStyle(el).backgroundImage);
      assert.equal(await atmosphere(encounter.locator(".route-atmosphere")),await atmosphere(route.locator(".route-atmosphere")));
      const attacks = encounter.locator(".move-grid button");
      const attack = attacks.first();
      await encounter.locator(".move-grid button:enabled").first().waitFor({timeout:20000});
      await page.keyboard.press("Escape");
      const leave = encounter.getByRole("dialog",{name:"Leave battle"});
      await leave.waitFor();
      assert.equal(await attack.isDisabled(),true);
      await leave.getByRole("button",{name:"Stay"}).click();
      await attack.evaluate(el=>{ el.click(); el.click(); });
      await encounter.locator(".battle-commands.acting").waitFor();
      assert.equal(await encounter.locator(".move-grid button:enabled").count(),0);
    }
    console.log("Joystick dead zone, steering, sprint, stop and corner collision passed, along with Map, battle Back, repeat attacks and both lighting states");

    // Training must protect the player’s real resources even when a turn is interrupted.
    await checkpoint("willowby",8,17,"right",[],{hp:65});
    const practiceSave = (await read()).db;
    await button("Journey menu").click();
    await page.getByRole("menuitem",{name:"Practice match",exact:true}).click();
    await button("Practice").click();
    const practice = page.locator(".focus-field");
    const firstMove = practice.locator('.move-grid button[data-kind="hit"]:enabled').first();
    // Shellby can move second. Check initial HP before the opponent has a chance to hit.
    const heal = practice.locator('[data-kind="heal"]');
    await heal.getByText("Full health").waitFor();
    await firstMove.waitFor({timeout:30000}).catch(async err => {
      console.error("Practice did not reach a turn", await practice.locator(".battle-commands").innerText(), errors);
      throw err;
    });
    assert.equal(await heal.isDisabled(),(await heal.innerText()).includes("Full health"));
    await firstMove.click();
    await practice.locator(".move-grid [data-playing]").waitFor();
    await page.keyboard.press("Escape");
    await practice.getByRole("dialog",{name:"Leave battle"}).getByRole("button",{name:"Withdraw"}).click();
    await practice.waitFor({state:"detached"});
    assert.deepEqual((await read()).db,practiceSave);
    console.log("Practice withdrawal protected the campaign, party health and supplies");

    // Start at a meadow grass edge with the real single-starter party and earned balls.
    assert.deepEqual(baseline.db.owned.map(o => o.id), ["shellby"]);
    const catchTrip = structuredClone(baseline);
    Object.assign(catchTrip.db.world, { map:"willowby", x:5, y:9, dir:"up", badges:crests.slice(0,2), seen:chapters });
    catchTrip.tab = "world";
    await page.evaluate(([k,v])=>localStorage.setItem(k,JSON.stringify(v)),[key,catchTrip]);
    await page.reload();
    await map("willowby").waitFor();
    assert.deepEqual(await page.evaluate(() => STARTERS.map(id => whereToFind(id).some(h => /tall grass/.test(h)))),[true,true,true]);
    await page.waitForTimeout(650);
    // Fix only the grass encounter, dodge and catch rolls. Movement, inventory, battle and storage are live.
    await page.evaluate(() => {
      const rng = Math.random;
      Math.random = () => {
        const caller = new Error().stack.split("\n")[2] || "";
        if (/\b(tryStep|land)\b/.test(caller)) return .01;
        if (/\bthrowAt\b/.test(caller)) return .9;
        return rng();
      };
    });
    await page.keyboard.press("ArrowUp");
    await page.locator('.focus-field [data-model="sprigby"]').first().waitFor();
    await page.locator('[aria-label="Aim ball"]:enabled').click({timeout:20000});
    await page.locator('[aria-label="Release ball"]:enabled').click();
    await page.waitForFunction(k=>JSON.parse(localStorage.getItem(k)).db.owned.some(o=>o.id==="sprigby"),key,{timeout:20000});
    assert.equal((await read()).db.companion,"shellby");
    await page.locator(".battle-return").click();
    await page.locator(".focus-field").waitFor({state:"detached"});
    await page.reload();
    await button("Companidex").click();
    await button("Switch").click();
    await page.getByRole("button",{name:/Sprigby.*power/i}).click();
    await page.locator(".vale-partner-name").filter({hasText:"Sprigby"}).waitFor();
    assert.ok(await page.locator('.vale-feature img[src$="sprigby.webp"]').isVisible());
    await page.waitForFunction(k=>JSON.parse(localStorage.getItem(k)).db.companion==="sprigby",key);
    await page.reload();
    await button("World").click();
    await page.locator('.trail-scenery [data-model="sprigby"]').waitFor();
    assert.deepEqual((await read()).db.owned.map(o=>o.id).sort(),["shellby","sprigby"]);
    console.log("One chosen starter, a meadow capture, and a switched main partner persisted across reload");

    const pupil = structuredClone(baseline);
    pupil.tab = "companion";
    pupil.db.companion = "sprigby";
    pupil.db.owned.push({id:"sprigby",day:pupil.now.day});
    await loadToday(pupil);
    assert.equal(await button("Teach Vine Snare").count(),0);
    pupil.db.world.badges = crests.slice(0,6);
    await loadToday(pupil);
    await button("Teach Vine Snare").click();
    await button("Restore Leaf Blades").waitFor();
    await page.reload();
    await button("Restore Leaf Blades").waitFor();
    assert.ok(!(await read()).db.owned.find(o => o.id === "shellby").keeperMove);
    await button("Restore Leaf Blades").click();
    await button("Teach Vine Snare").waitFor();
    console.log("Grove teaching unlocks by crest, survives reload, and restores only the selected partner’s slot");

    const legacy = structuredClone(baseline);
    const d = legacy.now.day;
    delete legacy.db.world.crestDays;
    legacy.db.world.badges = ["c1"];
    legacy.db.world.beaten = {"dojo:c1":d};
    legacy.db.spars = [{kind:"LEADER",result:"WON",day:d-2,coins:20},{kind:"LEADER",result:"WON",day:d,coins:0}];
    for (const session of legacy.db.sessions) delete session.scheduled;
    legacy.tab = "today";
    await loadToday(legacy);
    await page.getByText(/Meet both students at the Spark Dojo/).waitFor();
    assert.equal((await read()).db.world.crestDays.c1,d-2);
    assert.ok((await read()).db.sessions.every(s => s.scheduled === true));
    const partial = structuredClone(legacy);
    partial.db.sessions[1].scheduled=false;
    partial.db.habits.push({...partial.db.habits[0],id:202,name:"Read a page",created:d,deleted:d+1});
    partial.db.sessions.push({...partial.db.sessions[2],id:7109,habitId:202});
    await loadToday(partial);
    await page.getByText(/Spark Dojo · 1 of 2 check-in days/).waitFor();
    await page.getByText(/Field post · Lantern Path/).waitFor();
    await page.getByText(/Earlier letters \(1\)/).click();
    await page.getByText(/Bram draws a circle/).waitFor();
    const returning = structuredClone(partial);
    returning.tab = "world";
    returning.calendarDay--;
    await loadToday(returning);
    await button("Mark Drink water done").waitFor();
    const rest = structuredClone(returning);
    rest.db.habits[0].days.fill(false);
    rest.db.habits[0].days[(new Date((d+2)*86400000).getUTCDay()+6)%7] = true;
    await loadToday(rest);
    await map("willowby").waitFor();
    await button("Today").click();
    await page.getByText(/^Rest day.*Drink water/).waitFor();
    await page.getByText(/Next scheduled habit/).waitFor();
    assert.equal(await page.getByText("Daily quests",{exact:true}).count(),0);
    console.log("First-win dates migrated, duplicate and unscheduled days excluded, letters retained and returning tab matched schedule");

    const emptyHistory = structuredClone(baseline);
    emptyHistory.db.habits = [];
    emptyHistory.db.sessions = [];
    for (const [i,crest] of crests.entries()) {
      const room = "gym-"+crest;
      const beaten = {[crest+"-s0"]:baseline.now.day,[crest+"-s1"]:baseline.now.day};
      await checkpoint(room,5,2,"up",crests.slice(0,i),{beaten},room,emptyHistory);
      await interact();
      assert.match(await dialog.innerText(),/Come back when/);
      assert.equal(await button("Challenge").count(),0);
    }
    const weekly = structuredClone(baseline), habit = weekly.db.habits[0], last = weekly.now.day-1;
    const weekday = (new Date(last*86400000).getUTCDay()+6)%7;
    habit.days = habit.days.map((_,day)=>day === weekday);
    habit.created = last-14;
    weekly.db.sessions = weekly.db.sessions.map((session,i)=>({...session,day:last-14+i*7}));
    const beaten = {"c2-s0":last,"c2-s1":last};
    weekly.db.world.crestDays={c1:last-14};
    await checkpoint("gym-c2",7,10,"down",["c1"],{beaten},"gym-c2",weekly);
    await interact();
    assert.match(await dialog.innerText(),/2 of 2 check-in days/);
    await checkpoint("gym-c2",5,2,"up",["c1"],{beaten},"gym-c2",weekly);
    await interact();
    await button("Challenge").waitFor();
    console.log("Eight Keepers required habit history; two new weekly check-ins qualified for the Spark challenge");

    const grassParty = structuredClone(baseline);
    grassParty.db.companion = "sprigby";
    for (const [x,y,dir,expected] of [[4,8,"left","Rock partner · Grass moves are strong here"],[6,5,"right","Flying partner · Grass moves are resisted"]]) {
      await checkpoint("gym-c8",x,y,dir,crests.slice(0,7),{},"gym-c8",grassParty);
      await interact();
      assert.ok((await dialog.innerText()).includes(expected));
    }
    console.log("The Summit students previewed both Grass matchups for the active partner");

    const regions = ["coast","ridge","woods","frost","summit"];
    for (const [i,id] of regions.entries()) {
      const previous = crests.slice(0,3+i), earned=crests.slice(0,4+i);
      await checkpoint(id,9,4,"up",previous);
      await interact();
      assert.match(await dialog.innerText(),/Crest gate/);
      await close();
      await walk("ArrowLeft",7,4);
      await page.keyboard.press("ArrowUp");
      await page.waitForTimeout(440);
      await nextTile(7,4);
      await checkpoint(id,12,4,"up",previous);
      await page.keyboard.press("ArrowUp");
      await page.waitForTimeout(440);
      await nextTile(12,4);
      // Old versions allowed a save behind this fence.
      await checkpoint(id,9,1,"up",previous);
      await nextTile(9,4);

      await checkpoint(id,9,4,"up",earned,{seen:[...chapters,"end"]});
      await walk("ArrowUp",9,3);
      if (id==="summit") {
        await interact();
        assert.match(await dialog.innerText(),/ninth Keeper/);
      } else {
        await walk("ArrowUp",9,1);
        await page.keyboard.press("ArrowUp");
        await map(regions[i+1]).waitFor();
      }
    }
    await checkpoint("summit",8,2,"right",crests.slice(0,3),{},"coast");
    assert.deepEqual((await read()).db.world.badges,crests.slice(0,3));
    console.log("Five fences, legal crossings, monument and stranded legacy saves passed");

    const four=crests.slice(0,4), throughHarbor=chapters.slice(0,5);
    await checkpoint("gym-c4",5,11,"down",four,{seen:throughHarbor});
    assert.equal(await dialog.count(),0);
    await page.keyboard.press("ArrowDown");
    await map("coast").waitFor();
    await page.waitForTimeout(640);
    assert.equal(await dialog.count(),0);
    await walk("ArrowRight",9,8);
    await walk("ArrowUp",9,1);
    await page.keyboard.press("ArrowUp");
    await page.getByRole("dialog",{name:/Chapter 5/}).waitFor();
    assert.ok(!(await read()).db.world.seen.includes("ch5"));
    await page.reload();
    await page.getByRole("dialog",{name:/Chapter 5/}).waitFor();
    await close();
    await page.reload();
    await map("ridge").waitFor();
    await page.waitForTimeout(600);
    assert.equal(await dialog.count(),0);
    assert.ok((await read()).db.world.seen.includes("ch5"));
    console.log("Chapter introduced on arrival, restored until read, then dismissed across reload");

    await checkpoint("rest-willowby",4,6,"up",[],{hp:34,fieldHealth:{sprigby:18}});
    await button("See Ivy").click();
    await dialog.waitFor();
    assert.match(await dialog.innerText(),/whole party/);
    assert.equal((await read()).db.world.hp,100);
    await close();
    for (const [room,x,y] of [["rest-willowby",5,3],["home-willowby",1,2]]) {
      await checkpoint(room,x,y,"up",[],{hp:100,fieldHealth:{sprigby:18}});
      await interact();
      assert.match(await dialog.innerText(),/whole party|Everyone wakes/);
      await close();
      await button("Journey menu").click();
      await page.getByRole("menuitem",{name:"Party",exact:true}).click();
      await page.getByRole("button",{name:/Sprigby/}).click();
      await page.locator('.trail-resources').getByLabel(/^Sprigby health (\d+) of \1$/).waitFor();
    }
    await checkpoint("gym-c8",4,8,"left",crests.slice(0,7),{hp:18,fieldHealth:{sprigby:0}});
    await interact();
    await button("Battle!").click();
    await page.locator(".focus-field .move-grid button").first().waitFor();
    const playTurns = await page.evaluate(() => setInterval(() => {
      const moves = [...document.querySelectorAll(".focus-field .move-grid button:enabled")];
      (moves.find(b=>b.textContent.includes("Guard Up")) || moves[0])?.click();
    }, 250));
    try {
      const recap = page.locator(".battle-return");
      await recap.waitFor({timeout:90000});
      // Give the clinic time to render under the recap. It must stay inert until Continue.
      await map("rest-summit").waitFor({state:"attached"});
      assert.ok(await map("rest-summit").evaluate(el=>!!el.closest("[inert]")));
      await recap.click();
      await map("rest-summit").waitFor();
    }
    finally { await page.evaluate(timer => clearInterval(timer),playTurns); }
    await dialog.waitFor();
    assert.match(await dialog.innerText(),/whole party/);
    await page.reload();
    await map("rest-summit").waitFor();
    assert.equal((await read()).db.world.hp,100);
    await button("Journey menu").click();
    await page.getByRole("menuitem",{name:"Party",exact:true}).click();
    await page.getByRole("button",{name:/Sprigby/}).click();
    await page.locator('.trail-resources').getByLabel(/^Sprigby health (\d+) of \1$/).waitFor();
    for (const [id,x,y,n,mesh,label] of [
      ["coast",2,12,3,"ferry","Inspect ferry"],["ridge",6,10,4,"forge","Inspect forge"],
      ["woods",4,10,5,"ranger-log","Read ranger log"],["frost",3,17,6,"cairn","Inspect cairn"]
    ]) {
      await checkpoint(id,x,y,"left",crests.slice(0,n));
      assert.equal(await page.locator(".trail-talk").innerText(),label);
      assert.ok(await map(id).locator('[data-mesh="'+mesh+'"][data-route-target]').count());
      await interact();
      assert.doesNotMatch(await dialog.innerText(),/Boulder|Old tree|frog hops/);
    }
    await checkpoint("rest-frost",6,5,"right",crests.slice(0,6));
    await interact(); assert.match(await dialog.innerText(),/Rhea.*cocoa/);
    const rue = await page.evaluate(() => MAPS.willowby.npcs.find(n => n.id === "rue"));
    await checkpoint("willowby",rue.x,rue.y+1,"up",crests,{seen:[...chapters,"end"]});
    await page.waitForFunction(()=>document.querySelector('[data-route-plane="0"]')?.width>1);
    await button("Map").click();
    const atlas = page.locator(".route-atlas img");
    await atlas.evaluate(img=>img.decode());
    assert.ok((await atlas.getAttribute("src")).endsWith("atlas-open.webp"));
    assert.equal(await page.locator(".route-atlas .atlas-crest").count(),3);
    await page.locator(".map-close").click();
    await nextTile(rue.x,rue.y+1);
    await interact(); assert.match(await dialog.innerText(),/seat of your own/);
    await checkpoint("ridge",10,4,"right",crests,{seen:[...chapters,"end"]});
    await interact(); assert.match(await dialog.innerText(),/taught me, Keeper/);
    await page.goto(new URL("habit-quest-characters.html",url).href);
    await page.locator(".beat.ending").waitFor({state:"attached"});
    assert.deepEqual(await page.evaluate(() => GYMS.slice(4).map(g => g.students)),lateDojos.map(g => g.students));
    assert.match(await page.locator(".beat.ending").innerText(),/After the eighth crest/);
    assert.doesNotMatch(await page.locator(".beat.ending").innerText(),/ninth Keeper|Day 100/);
    console.log("Party healing, defeat recovery, landmarks, regional dialogue, postgame and offline guide passed");

    const fresh = await browser.newContext({offline:true});
    const tracker = await fresh.newPage();
    tracker.on("pageerror",e=>errors.push(e.message));
    await tracker.goto(url);
    await tracker.getByRole("button",{name:"Page 5"}).click();
    await tracker.getByRole("button",{name:"Add my first habit",exact:true}).click();
    await tracker.getByRole("button",{name:/Drink water$/}).click();
    await tracker.getByRole("button",{name:"Add habit",exact:true}).click();
    await tracker.locator(".device-tools summary").click();
    for (let i=0;i<10;i++) {
      if (i) await tracker.getByRole("button",{name:"Next day",exact:true}).evaluate(el=>el.click());
      await tracker.getByRole("button",{name:"Mark Drink water done"}).evaluate(el=>el.click());
      if (i === 0) {
        await tracker.getByText("All checked in for today.",{exact:true}).waitFor();
        await tracker.getByText(/Next scheduled habit/).waitFor();
      }
    }
    await tracker.locator(".device-tools summary").click();
    await tracker.getByRole("button",{name:"Companidex",exact:true}).click();
    await tracker.getByText(/An egg is ready/).waitFor();
    await tracker.getByRole("button",{name:"Go to World",exact:true}).click();
    for (const name of ["Meet the couriers","Shellby","Choose Shellby","Set out together"])
      await tracker.getByRole("button",{name,exact:true}).click();
    await tracker.waitForFunction(k=>JSON.parse(localStorage.getItem(k)).db.owned.length>1,key);
    await tracker.reload();
    const party = (await tracker.evaluate(k=>JSON.parse(localStorage.getItem(k)),key)).db;
    assert.equal(party.companion,"shellby");
    assert.equal(party.owned.length,party.eggsResolved+1);
    await fresh.close();
    assert.deepEqual(errors,[]);
    console.log("Habits logged before choosing a starter still hatched an earned egg and survived reload");
  } finally { await browser.close(); }
}
run().catch(error => { console.error(error); process.exitCode=1; });
