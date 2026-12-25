const assert = require("node:assert/strict");
const withAndroidWorld = require("./android-world.cjs");

withAndroidWorld(async ({p, origin, errors, shot, stick, button}) => {
  p.on("console", m => { if (m.type() === "error") errors.push(m.text()); });
  // Keep the same-day case deterministic even when CI starts at 23:59.
  await p.clock.setFixedTime(new Date("2026-12-25T12:00:00+05:30"));
  await p.setViewportSize({width:412,height:780});
  await p.goto(origin+"habit-quest.html#world");
  await p.waitForFunction(()=>typeof emptyDb==="function");
  // A legacy campaign with no partner notes, timer or postcard data.
  await p.evaluate(()=>{
    const day=realToday(), db=emptyDb(day-10);
    // A reproducible postcard date, with no mocks of the draw or scoring.
    while (thash(day,db.world.since)%3!==0) db.world.since--;
    Object.assign(db,{starter:"cindle",companion:"cindle",owned:[{id:"cindle",day:day-8}],
      seenWelcome:true,starterChosen:true,journeyDay:day-8});
    Object.assign(db.world,{map:"willowby",x:10,y:27,dir:"up",seen:["prologue","ch1","ch2"],
      badges:["c1"],crestDays:{c1:day-2},beaten:{"c2-s0":day,"c2-s1":day}});
    sessionStorage.nextSeed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:680},tab:"world"});
  });
  async function visit(days, tab="world") {
    await p.evaluate(days=>{localStorage.days=JSON.stringify(days)},days);
    await p.evaluate(tab=>history.replaceState(null,"","#"+tab),tab);
    await p.reload();
    await p.locator("#boot").waitFor({state:"detached"});
    if(tab==="world") await stick.waitFor({timeout:3000}).catch(async e=>{console.error((await p.locator("body").innerText()).slice(0,300));throw e});
  }
  await p.addInitScript(()=>{
    // Supply the same tracker snapshot shape as the Android bridge.
    const day=Math.floor((Date.now()-new Date().getTimezoneOffset()*60000)/86400000);
    document.addEventListener("readystatechange",()=>{
      if(document.readyState!=="interactive")return;
      window.habitQuestSnapshot.habits[0].name="Read";
      window.habitQuestSnapshot.sessions=JSON.parse(localStorage.days||"[]").map(d=>({
        day:day+d,id:100+d,habitId:1,status:"CONFIRMED",start:500,end:515,source:"MANUAL"}));
    });
  });
  await visit([]);
  const near=p.locator("[data-almost]");
  assert.equal(await near.count(),0);
  assert.equal(await p.evaluate(()=>JSON.parse(localStorage.seed).db.postcards),undefined);
  await visit([-2,0]);
  const note=p.locator("[data-partner-note]");
  assert.match(await note.innerText(),/Welcome back/);
  await shot("partner");
  assert.equal(await p.locator("[data-almost]").count(),0);
  assert.equal(await button("View today’s postcard").count(),0);
  assert.deepEqual(await p.evaluate(()=>{
    const db=JSON.parse(localStorage.seed).db, day=realToday();
    const line=()=>partnerMemory(db,deriveToday(db,{day,min:680}));
    delete db.partnerDay;
    db.habits[0].days[weekday(day-1)]=false;
    const off=line();
    db.sessions[0].day=day-1;
    return [off.includes("again"),line().includes("2 days together")];
  }),[true,true]);
  await visit([0]);
  assert.equal(await note.count(),0);
  assert.match(await near.innerText(),/1 more scheduled day.*Lio/);
  await shot("almost");
  assert.equal(await button("View today’s postcard").count(),0);
  await button("Dismiss goal").click();
  assert.equal(await near.count(),0);
  const cardState=()=>p.evaluate(()=>JSON.parse(localStorage.seed).db.postcards);
  const first=await cardState();
  assert.equal(first.length,1);
  await button("View today’s postcard").click();
  await p.getByRole("region",{name:"Postcards"}).waitFor();
  await p.locator('[aria-label="Postcards"] img[alt="Willowby Town"]').evaluate(img=>img.decode());
  await p.waitForTimeout(400);
  await shot("postcard");
  await button("Back").click();
  await stick.waitFor();
  assert.equal(await p.evaluate(()=>{
    const db=JSON.parse(localStorage.seed).db, day=realToday();
    const points=deriveToday(db,{day,min:680}).totalPoints;
    const edited={...db,sessions:db.sessions.map(s=>({...s,start:551,id:912}))};
    if (collectPostcard(edited,day)!==edited) return false;
    delete db.postcardDay;
    delete db.postcards;
    const pending={...db,sessions:db.sessions.map(s=>({...s,status:"SUGGESTED"}))};
    if (collectPostcard(pending,day)!==pending || nearestGoal(pending,deriveToday(pending,{day,min:680}))) return false;
    const win=collectPostcard(db,day);
    if (win.postcards.length!==1 || deriveToday(win,{day,min:680}).totalPoints!==points) return false;
    while(thash(day,db.world.since)%3===0)db.world.since--;
    const miss=collectPostcard(db,day);
    return !miss.postcards && collectPostcard(miss,day)===miss &&
      deriveToday(miss,{day,min:680}).totalPoints===points;
  }),true);
  assert.equal(await p.evaluate(()=>{
    const db=JSON.parse(localStorage.seed).db;
    db.world.badges=GYMS.map(g=>g.id);
    const goal=()=>nearestGoal(db,deriveToday(db,{day:realToday(),min:680}));
    if(goal()!==null)return "too early";
    db.owned.push(...MAPS.willowby.areas[0].wild.slice(0,4).map(id=>({id,day:realToday()})));
    return goal();
  }),"1 creature left in the Hilltop Meadow set.");
  await visit([0],"companion");
  await p.locator("[data-area-sets]").scrollIntoViewIfNeeded();
  await p.locator("[data-area-sets] summary").filter({hasText:"Hilltop Meadow"}).first().click();
  await shot("area-sets");
  await visit([]);
  assert.deepEqual(await cardState(),first);
  assert.equal(await near.count(),0);
  await visit([-2,0]);
  assert.equal(await note.count(),0);
  assert.deepEqual(await cardState(),first);
  console.log("Postcard preserved through edit, undo, and re-confirmation");
  console.log("Old save, nearest goal, caught set, and undo passed");
  await visit([]);
  const focus=async()=>{
    await button("Journey menu").click();
    await p.getByRole("menuitem",{name:"Focus together"}).click();
    await button("5 min").click();
    await button("Start focus").click();
    await p.getByRole("timer").waitFor();
  };
  const read=()=>p.evaluate(()=>JSON.parse(localStorage.seed).db);
  await focus();
  await p.waitForTimeout(450);
  await shot("focus");
  const active=await read();
  await button("Back").click();
  await visit([]);
  assert.deepEqual((await read()).focus,active.focus);
  await p.getByRole("button",{name:/Focus ·/}).click();
  await button("Cancel timer").click();
  await stick.waitFor();
  assert.equal((await read()).focus,null);
  assert.equal((await read()).sessions.length,0);
  await focus();
  await p.clock.setFixedTime(new Date((await read()).focus.end+1000));
  await button("Confirm on Today").waitFor();
  await shot("confirm");
  // WebView intercepts this URL before navigation and displays native Today.
  await p.route("**/native/today",r=>r.fulfill({status:204}));
  await Promise.all([p.waitForRequest("**/native/today"),button("Confirm on Today").click()]);
  assert.equal((await read()).sessions.length,0);
  await visit([0]);
  assert.equal((await read()).focus,null);
  console.log("Focus persisted, cancelled freely and waited for confirmation");
  // In the standalone game the confirmation goes through the existing manual tick.
  const web=await p.context().browser().newPage({offline:true,viewport:{width:412,height:780}});
  await web.clock.setFixedTime(new Date("2026-12-25T12:00:00+05:30"));
  web.on("pageerror",e=>errors.push(e.message));
  web.on("console",m=>{if(m.type()==="error")errors.push(m.text())});
  await web.addInitScript(db=>{
    db.focus.end=Date.now()-1;
    localStorage.setItem("habit-quest:campaign:v1",JSON.stringify({version:1,calendarDay:db.focus.day,
      db,now:{day:db.focus.day,min:510},tab:"world"}));
  },active);
  const path=require("node:path"), root=path.resolve(process.argv[2] || __dirname+"/..");
  await web.route("https://vale.test/**",route=>route.fulfill({
    path:path.join(root,new URL(route.request().url()).pathname)
  }));
  await web.goto("https://vale.test/habit-quest.html#world");
  await web.getByRole("button",{name:/Time’s up/}).click();
  const sessions=()=>web.evaluate(()=>JSON.parse(localStorage.getItem("habit-quest:campaign:v1")).db.sessions);
  assert.equal((await sessions()).length,0);
  await web.getByRole("button",{name:"Confirm habit"}).click();
  await web.waitForFunction(()=>JSON.parse(localStorage.getItem("habit-quest:campaign:v1")).db.focus===null);
  assert.deepEqual((await sessions()).map(s=>s.status),["CONFIRMED"]);
  await web.close();
  assert.deepEqual(errors,[]);
}).catch(e=>{console.error(e);process.exitCode=1});
