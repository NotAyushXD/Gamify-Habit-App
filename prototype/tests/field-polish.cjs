// Run against either prototype/ or the unzipped assets/vale/ from the APK.
const assert=require("node:assert/strict");
const withAndroidWorld=require("./android-world.cjs");
withAndroidWorld(async({p,origin,errors,shot,scene,stick})=>{
  await p.goto(origin+"habit-quest.html#world");
  await p.waitForFunction(()=>typeof emptyDb==="function");
  async function visit(width,height,{x=10,y=27,badges=[],hp=100,map="willowby",team=["cindle"]}={}){
    await p.setViewportSize({width,height});
    await p.evaluate(args=>{
      const [x,y,badges,hp,map,team]=args,day=realToday(),db=emptyDb(day);
      Object.assign(db,{owned:team.map(id=>({id,day})),companion:team[0],starter:team[0],
        starterChosen:true,journeyDay:day,seenWelcome:true});
      Object.assign(db.world,{map,x,y,dir:"up",badges,hp,startingSteps:100,seen:["prologue","ch1","ch2","ch3","ch4"]});
      sessionStorage.nextSeed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:680},tab:"world"});
    },[x,y,badges,hp,map,team]);
    await p.reload();
    await p.locator("#boot").waitFor({state:"detached"});
    await scene(map).waitFor({state:"attached"});
    await stick.waitFor();
    await p.waitForTimeout(750);
  }
  for(const [w,h] of [[427,796],[384,720],[320,640]]){
    await visit(w,h,{hp:35});
    await shot("rue-"+w);
    const check=await p.evaluate(()=>{
      const rue=MAPS.willowby.npcs.find(n=>n.id==="rue");
      const root=document.querySelector(".trail-scenery");
      const home=[...root.querySelectorAll(".iso-landmark-label")].find(el=>el.innerText==="Your home");
      const roof=home.parentElement.querySelector("img").getBoundingClientRect();
      const actor=root.querySelector('[data-route-target="'+rue.x+','+rue.y+'"] [data-model="person"]').getBoundingClientRect();
      const chip=document.querySelector(".trail-resources [aria-label]");
      const max=lfHp(deriveToday(JSON.parse(localStorage.seed).db,{day:realToday(),min:680}).power,creature("cindle"));
      const controls=[...document.querySelectorAll(".trail-resources > [aria-label]")].map(b=>b.getBoundingClientRect());
      return {clear:actor.left>roof.right || actor.right<roof.left || actor.bottom<roof.top || actor.top>roof.bottom,
        accessible:!!routeToTarget(MAPS.willowby,{x:9,y:29},rue,false,false),
        health:chip.getAttribute("aria-label"),expected:"Cindle health "+Math.round(max*.35)+" of "+max,
        fits:controls.every((r,i)=>r.left>=0 && r.right<=innerWidth && (!i || controls[i-1].right<=r.left+.5)),
        staticCSS:!window.tailwind && !!document.querySelector('link[href$="world-utilities.css"]')};
    });
    console.log(w,check);
    assert.ok(check.clear && check.accessible && check.fits && check.staticCSS);
    assert.equal(check.health,check.expected);
  }
  await p.locator(".trail-rest").click();
  await scene("rest-willowby").waitFor({state:"attached",timeout:16000});
  assert.equal(await p.locator(".trail-rest").count(),0);
  assert.equal(await p.evaluate(()=>JSON.parse(localStorage.seed).db.world.spent),0);
  const oldSave=await p.evaluate(()=>{
    const save=JSON.parse(localStorage.seed);
    const rue=MAPS.willowby.npcs.find(n=>n.id==="rue");
    Object.assign(save.db.world,{map:"willowby",x:rue.x,y:rue.y,dir:"left",spent:3});
    const restored=readCampaign(JSON.stringify(save)).db.world;
    return {dx:restored.x-rue.x,dy:restored.y-rue.y,dir:restored.dir,spent:restored.spent,
      safe:walkable(MAPS.willowby,tileIn(MAPS.willowby,restored.x,restored.y),false)};
  });
  assert.deepEqual(oldSave,{dx:0,dy:1,dir:"up",spent:3,safe:true});
  for(const earned of [false,true]){
    await visit(390,770,{x:15,y:21,badges:earned?["c1"]:[],team:earned?["cindle","pebbit"]:["cindle"]});
    const chapter=await p.locator(".trail-header small").innerText();
    assert.match(chapter,earned?/Chapter 2/i:/Chapter 1/i);
    await p.evaluate(()=>{WCFG.encounter=1;RARE["Lantern Path"]=[];areaIn(MAPS.willowby,20).wild=["pebbit"]});
    await p.keyboard.press("ArrowUp");
    await p.locator('.battle-scene[data-ready=true] .move-grid button:enabled').first().waitFor({timeout:16000});
    assert.equal(await p.getByRole("group",{name:"Attack style"}).count(),+earned);
    assert.equal(await p.getByRole("button",{name:"Team",exact:true}).count(),+earned);
    await shot("battle-"+Number(earned));
    const move=p.locator('.move-grid button[data-kind="hit"]').first();
    const normal=await move.innerText();
    await p.keyboard.press("r");
    if(earned)await p.locator('.battle-style[aria-pressed=true]').filter({hasText:"Heavy"}).waitFor();
    else assert.equal(await move.innerText(),normal);
    await p.keyboard.press("t");
    assert.equal(await p.getByRole("dialog",{name:"Your team"}).count(),+earned);
  }
  assert.deepEqual(errors,[]);
  console.log("Rue, low health, clinic routing, story chapter, team and crest controls passed");
}).catch(e=>{console.error(e);process.exitCode=1});
