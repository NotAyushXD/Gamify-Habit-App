// Run on an isolated Android bridge and an offline standalone campaign.
const assert = require("node:assert/strict");
const path = require("node:path");
const withAndroidWorld = require("./android-world.cjs");

withAndroidWorld(async ({p,origin,errors,button,stick,shot}) => {
  p.setDefaultTimeout(15000);
  p.on("console", m=>{ if(m.type()==="error") errors.push(m.text()); });
  const late = new Date("2026-12-24T23:58:00+05:30");
  await p.clock.setFixedTime(late);
  await p.goto(origin+"habit-quest.html#world");
  await p.waitForFunction(()=>typeof emptyDb==="function");
  const day = await p.evaluate(()=>{
    const day=realToday(),db=emptyDb(day-3);
    Object.assign(db,{starter:"shellby",companion:"shellby",owned:[{id:"shellby",day:day-3}],
      seenWelcome:true,starterChosen:true,journeyDay:day-3});
    Object.assign(db.world,{map:"willowby",x:10,y:27,seen:["prologue","ch1"]});
    sessionStorage.nextSeed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:1438},tab:"world"});
    return day;
  });
  await p.reload();
  await stick.waitFor();
  await button("Journey menu").click();
  await p.getByRole("menuitem",{name:"Focus together"}).click();
  await button("5 min").click();
  await button("Start focus").click();
  await p.getByRole("timer").waitFor();
  const read=()=>p.evaluate(()=>JSON.parse(localStorage.seed).db);
  const active=await read();
  assert.equal(active.focus.startMin,1438);
  assert.equal(active.focus.day,day);
  await p.clock.setFixedTime(new Date(+late+3*60000));
  await p.reload();
  await p.getByRole("button",{name:/Focus ·/}).click();
  assert.equal(await button("Review start time").count(),0);
  assert.equal((await read()).sessions.length,0);
  await p.clock.setFixedTime(new Date(+late+6*60000));
  await button("Review start time").waitFor();
  await shot("overnight");
  await p.route("**/native/focus-review",r=>r.fulfill({status:204}));
  await Promise.all([p.waitForRequest("**/native/focus-review"),button("Review start time").click()]);
  assert.equal((await read()).sessions.length,0);
  // Native cancellation or a separate check-in today must leave the old timer intact.
  const sync = days => p.evaluate(days=>{
    window.habitQuestSnapshot.sessions=days.map(d=>({id:d,day:d,habitId:1,status:"CONFIRMED",start:5,end:5,source:"MANUAL"}));
    window.dispatchEvent(new Event("habitquest-data"));
  },days);
  await sync([day+1]);
  await p.waitForFunction(()=>JSON.parse(localStorage.seed).db.sessions.length===1);
  assert.equal((await read()).focus.day,day);
  await button("Review start time").waitFor();
  await sync([day,day+1]);
  await p.waitForFunction(()=>JSON.parse(localStorage.seed).db.focus===null);
  assert.equal((await read()).sessions.length,2);
  console.log("Android midnight, reload, cancel, and independent check-ins passed");

  const web=await p.context().browser().newPage({offline:true,viewport:{width:412,height:780},timezoneId:"Asia/Kolkata"});
  web.on("pageerror",e=>errors.push(e.message));
  web.on("console",m=>{ if(m.type()==="error") errors.push(m.text()); });
  const root=path.resolve(process.argv[2] || __dirname+"/..");
  await web.route("https://vale.test/**",route=>route.fulfill({path:path.join(root,new URL(route.request().url()).pathname)}));
  await web.clock.setFixedTime(new Date(+late+6*60000));
  await web.addInitScript(()=>{
    const raw=sessionStorage.getItem("nextCampaign");
    if(raw) localStorage.setItem("habit-quest:campaign:v1",raw);
  });
  await web.goto("https://vale.test/habit-quest.html");
  for (const legacy of [false,true]) {
    const db=structuredClone(active);
    if (legacy) delete db.focus.startMin;
    const save={version:1,calendarDay:day,db,now:{day,min:1438},tab:"world"};
    await web.evaluate(save=>sessionStorage.setItem("nextCampaign",JSON.stringify(save)),save);
    await web.goto("https://vale.test/habit-quest.html?legacy="+legacy+"#world");
    await web.getByRole("button",{name:/Time’s up/}).click();
    const confirm=web.getByRole("button",{name:/Confirm for/});
    if (legacy) {
      assert.equal(await confirm.isDisabled(),true);
      await web.getByLabel("Start time").fill("23:56");
    }
    await confirm.click();
    await web.waitForFunction(()=>JSON.parse(localStorage.getItem("habit-quest:campaign:v1")).db.focus===null);
    const rows=await web.evaluate(()=>JSON.parse(localStorage.getItem("habit-quest:campaign:v1")).db.sessions);
    assert.deepEqual(rows.map(s=>[s.day,s.start,s.status]),[[day,legacy?1436:1438,"CONFIRMED"]]);
  }
  await web.close();
  assert.deepEqual(errors,[]);
  console.log("Standalone confirmation uses the start day, including legacy timers");
}).catch(e=>{console.error(e);process.exitCode=1;});
