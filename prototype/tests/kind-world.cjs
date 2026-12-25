const assert = require("node:assert/strict");
const withAndroidWorld = require("./android-world.cjs");

withAndroidWorld(async ({p, origin, errors, shot, stick, button}) => {
  p.on("console", m => { if (m.type() === "error") errors.push(m.text()); });
  await p.setViewportSize({width:412,height:780});
  await p.goto(origin+"habit-quest.html#world");
  await p.waitForFunction(()=>typeof emptyDb==="function");
  // A legacy campaign with no partner notes, timer or postcard data.
  await p.evaluate(()=>{
    const day=realToday(), db=emptyDb(day-10);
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
  await visit([-2,0]);
  const note=p.locator("[data-partner-note]");
  assert.match(await note.innerText(),/Welcome back/);
  await shot("partner");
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
  assert.equal(await near.count(),0);
  await visit([-2,0]);
  assert.equal(await note.count(),0);
  console.log("Old save, nearest goal, caught set, and undo passed");
  assert.deepEqual(errors,[]);
}).catch(e=>{console.error(e);process.exitCode=1});
