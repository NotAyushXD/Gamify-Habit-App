// Offline Android bridge exercise. Run with Playwright and BROWSER_CHANNEL=chrome.
// The optional argument points to a staged Android assets/vale directory.
const {chromium}=require(process.env.PLAYWRIGHT_MODULE || "playwright");
const path=require("node:path");
const assert=require("node:assert/strict");

async function run() {
  const browser=await chromium.launch({channel:process.env.BROWSER_CHANNEL || "chromium"});
  const root=path.resolve(process.argv[2] || path.join(__dirname,".."));
  const origin="https://appassets.androidplatform.net/vale/";
  try {
    const context=await browser.newContext({viewport:{width:390,height:767},isMobile:true,hasTouch:true,timezoneId:"Asia/Kolkata"});
    await context.route("**/*",route=>{
      const url=route.request().url();
      if (!url.startsWith(origin)) return route.abort();
      return route.fulfill({path:path.join(root,new URL(url).pathname.slice(6))});
    });
    await context.addInitScript(()=>{
      const today=Math.floor((Date.now()-new Date().getTimezoneOffset()*60000)/86400000);
      window.habitQuestSnapshot={habits:[{id:1,name:"Walk",daysMask:127,mask:2,active:true,created:today-90,ws:480,we:540,type:"MANUAL"}],tasks:[],sessions:[],journal:{}};
      window.ValeCampaign={
        open:()=>JSON.stringify({revision:"test",payload:localStorage.seed}),
        save:(_,data)=>{localStorage.seed=data;return true}
      };
    });
    const p=await context.newPage(),errors=[];
    p.setDefaultTimeout(7500);
    p.on("pageerror",e=>{errors.push(e.message);console.error(e.message)});
    const shot=async name=>{
      if(process.env.CAMP_SHOTS)await p.screenshot({path:path.join(process.env.CAMP_SHOTS,name+".png")});
    };
    const button=name=>p.getByRole("button",{name,exact:true});
    const camp=p.locator(".camp-hint[data-stage]");
    const joystick=p.getByRole("group",{name:"Movement joystick"});
    const menuCamp=async()=>{
      await button("Journey menu").click();
      await p.getByRole("menuitem",{name:"Your campsite",exact:true}).click();
    };
    const walkTo=async(x,y)=>{
      await p.waitForFunction(([x,y])=>{
        const w=JSON.parse(localStorage.seed).db.world;
        return w.x===x && w.y===y && !document.querySelector(".route-destination");
      },[x,y]);
    };
    const tapProp=async name=>{
      const el=p.locator('[data-route-target="'+name+'"] img').first();
      const r=await el.boundingBox();
      await p.touchscreen.tap(r.x+r.width*.5,r.y+r.height*.58);
    };
    const update=async days=>p.evaluate(n=>{
      const today=realToday();
      // Space out the actual check-ins. Yesterday, the gaps and duplicate sessions
      // must never be mistaken for a streak or for extra growth.
      const logs=Array.from({length:n},(_,i)=>({habitId:1,id:i+1,day:today-2*i,
        start:500,status:"CONFIRMED",source:"MANUAL"}));
      if(n) logs.push({...logs[0],id:101});
      window.habitQuestSnapshot.sessions=logs;
      window.dispatchEvent(new Event("habitquest-data"));
    },days);
    async function verify(days,stage) {
      await p.waitForFunction(([d,i])=>{
        const el=document.querySelector(".camp-hint[data-stage]");
        return el?.dataset.stage===String(i) &&
          document.querySelector(".trail-header small").textContent.startsWith(d+" check-in");
      },[days,stage]);
      assert.equal(await joystick.isVisible(),true);
      assert.equal(await p.locator('[data-iso-world="willowby"]').count(),1);
      assert.equal(await p.locator('[data-mesh="tent"][data-route-target="8,35"]').count(),stage>=0 ? 1:0);
      assert.equal(await p.locator('[data-mesh="camp-flowers"]').count()>0,stage>=1);
      assert.equal(await p.locator('[data-mesh="camp-feature"]').count(),stage>=2 ? 1:0);
      assert.equal(await p.locator('[data-mesh="camp-den"]').count(),stage>=3 ? 1:0);
      assert.equal(await p.locator('[data-mesh="camp-lights"]').count(),stage>=4 ? 1:0);
      assert.equal(await p.locator('[data-mesh="telescope"]').count(),stage>=4 ? 1:0);
    }
    await p.goto(origin+"habit-quest.html?appearance=light#world");
    await p.waitForFunction(()=>typeof emptyDb==="function");
    const logic=await p.evaluate(()=>{
      const day=realToday();
      const habit={id:1,created:day-70,daysMask:127,mask:2,name:"Walk",ws:480,we:540,active:true,type:"MANUAL"};
      const first={id:1,day:day-4,habitId:1,status:"CONFIRMED",start:500};
      const source={habits:[habit,{...habit,id:2,daysMask:0}],sessions:[
        first,{...first,id:2,day:day-3,status:"REJECTED"},{...first,id:3,habitId:2,day:day-2},
        {...first,id:4,day:day+1},{...first,id:5,day:day-1,late:true}],tasks:[],journal:{}};
      const db=projectTracker(emptyDb(day),source,day),D=deriveToday(db,{day,min:525});
      return [WillowCamp.dayCount(db,D,source),D.steps,D.balls,D.hs.days.size];
    });
    assert.deepEqual(logic,[1,0,0,0]);
    // Exercise actual Chromium touch events, including a system-cancelled drag.
    await button("Meet the couriers").tap();
    await button("Cindle").tap();
    await button("Choose Cindle").tap();
    await button("Set out together").tap();
    await button("Walk to camp").tap();
    await walkTo(10,34);
    await button("Rue’s note").tap();
    await p.getByRole("dialog",{name:"A note from Rue"}).getByRole("button",{name:"Continue",exact:true}).tap();
    await walkTo(9,35);
    const cdp=await context.newCDPSession(p);
    const rect=await joystick.boundingBox();
    const touch=(type,dx=0,dy=0)=>cdp.send("Input.dispatchTouchEvent",{type,
      touchPoints:(type==="touchEnd" || type==="touchCancel")?[]:
        [{id:1,x:rect.x+rect.width/2+dx,y:rect.y+rect.height/2+dy}]});
    const position=()=>p.evaluate(()=>{
      const w=JSON.parse(localStorage.seed).db.world;
      return [w.x,w.y,w.spent];
    });
    await touch("touchStart",7,-3);await touch("touchMove",8,1);await touch("touchEnd");
    await p.waitForTimeout(400);
    assert.deepEqual(await position(),[9,35,0]);
    await touch("touchStart");await touch("touchMove",27,-15);
    await p.waitForTimeout(80);
    await touch("touchMove",26,15);await touch("touchEnd");
    await p.waitForTimeout(650);
    assert.deepEqual(await position(),[9,34,0]);
    await touch("touchStart");await touch("touchMove",26,15);await touch("touchCancel");
    await p.waitForTimeout(750);
    assert.deepEqual(await position(),[10,34,0]);
    await cdp.detach();
    console.log("Fresh walk to the notebook, thumb drift, quick turn, release and touch cancellation passed");
    for(const id of ["cindle","sprigby","shellby"]){
      await p.evaluate(id=>{
        const day=realToday(),db=emptyDb(day);
        Object.assign(db,{owned:[{id,day}],companion:id,starter:id,starterChosen:true,journeyDay:day,seenWelcome:true});
        Object.assign(db.world,{seen:["prologue","ch1"],x:10,y:28,dir:"right"});
        localStorage.seed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:525},tab:"world"});
      },id);
      await p.reload();
      await button("Walk to camp").waitFor();
      await p.locator("[data-route-plane]").first().waitFor({state:"attached"});
      const world=await p.locator('[data-iso-world="willowby"]').elementHandle();
      if(id==="cindle"){
        await p.waitForTimeout(450);
        await update(1);
        await p.locator(".camp-news").getByText(/Today · \+50 steps · \+1 ball/).waitFor();
        await shot("town");
        await update(0);
        await p.locator(".camp-news").waitFor({state:"detached"});
        await tapProp("11,28");
      } else if(id==="shellby"){
        await button("Map").click();
        await button("Walk to your campsite").click();
      } else await menuCamp();
      await p.locator(".route-destination").waitFor();
      await walkTo(10,34);
      await verify(0,-1);
      assert.equal(await camp.getAttribute("data-family"),id);
      for(const [days,stage] of [[1,0],[2,0],[3,1],[6,1],[7,2],[13,2],[14,3],[29,3],[30,4],[31,4],[30,4]]){
        await update(days);await verify(days,stage);
        if([1,7,14,30].includes(days)&&process.env.CAMP_SHOTS){
          await p.waitForTimeout(570);
          await shot(id+"-"+days);
        }
        if(days===3)assert.match(await camp.textContent(),new RegExp({cindle:"Campfire",sprigby:"Berry garden",shellby:"Lily pond"}[id]));
      }
      assert.ok(await world.evaluate(el=>el.isConnected),"The same world should still be mounted");
      await p.waitForTimeout(450);
      const feature=p.locator('[data-mesh="camp-feature"]');
      assert.equal(await feature.evaluate(el=>getComputedStyle(el).opacity),"1","The partner must not hide a low fire or pond");
      await p.locator(".trail-talk").click();
      await p.locator(".camp-heart").waitFor({state:"attached"});
      await button("Map").click();
      await button("Camp notes").click();
      await p.getByText("Camp milestones",{exact:true}).click();
      assert.ok((await p.getByRole("dialog").innerText()).includes("Day 14"));
      assert.equal(await p.evaluate(()=>window.habitQuestBack()),true);
      await joystick.waitFor();
      for(let i=0;i<3;i++){
        await p.keyboard.press("ArrowUp");
        await p.waitForTimeout(420);
      }
      await walkTo(10,31);
      assert.equal(await camp.count(),0);
      await button("Map").click();
      await button("Walk to your campsite").click();
      await walkTo(10,34);
      await verify(30,4);
      const state=await p.evaluate(()=>{
        const {db}=JSON.parse(localStorage.seed);
        return [db.companion,db.owned.length,db.world.map,db.world.x,db.world.y,db.world.spent,db.world.camp?.inside||false,db.world.hp];
      });
      assert.deepEqual(state,[id,1,"willowby",10,34,0,false,100]);
      console.log(id+" · continuous map, cumulative days, prop unlocks, companion, approach and return passed");
    }
    // Simulate opening the same saved campaign from Room after a gap in play.
    await context.addInitScript(()=>{
      const day=Math.floor((Date.now()-new Date().getTimezoneOffset()*60000)/86400000);
      window.restoredSessions=Array.from({length:14},(_,i)=>({id:i+1,habitId:1,
        day:day-2*i-1,start:500,status:"CONFIRMED",source:"MANUAL"}));
    });
    await p.reload();
    await p.waitForFunction(()=>typeof realToday==="function");
    await p.evaluate(()=>{
      window.habitQuestSnapshot.sessions=window.restoredSessions;
      window.dispatchEvent(new Event("habitquest-data"));
    });
    await verify(14,3);
    await walkTo(10,34);
    await p.emulateMedia({reducedMotion:"reduce"});
    await p.setViewportSize({width:320,height:610});
    await p.waitForTimeout(350);
    await shot("compact");
    await p.setViewportSize({width:844,height:390});
    await p.waitForTimeout(350);
    await shot("landscape");
    assert.equal(await camp.evaluate(el=>el.scrollHeight<=el.clientHeight+1),true);
    await p.setViewportSize({width:390,height:767});
    await p.evaluate(()=>{
      const saved=JSON.parse(localStorage.seed);
      Object.assign(saved.db.world,{x:9,y:7,dir:"up",badges:[],seen:["prologue","ch1","ch3"]});
      localStorage.seed=JSON.stringify(saved);
    });
    await p.reload();
    await menuCamp();
    await p.getByRole("dialog").getByText(/Follow the south path/).waitFor();
    assert.equal(await p.locator(".route-destination").count(),0);
    await walkTo(9,7);
    assert.deepEqual(errors,[]);
    console.log("Reload, compact and landscape layouts, and a closed crest gate passed");
  } finally {await browser.close()}
}
run().catch(e=>{console.error(e);process.exitCode=1});
