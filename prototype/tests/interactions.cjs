// Run in offline Chromium with test saves, never against the player's database.
const assert=require("node:assert/strict");
const withAndroidWorld=require("./android-world.cjs");

withAndroidWorld(async ({origin,p,errors,shot,button,scene,stick})=>{
  const talk=p.locator(".trail-talk");
  const dialog=name=>p.getByRole("dialog",{name,exact:true});
  const shop=dialog("Poké Mart");
  const save=()=>p.evaluate(()=>JSON.parse(localStorage.seed).db);
  const ready=async()=>{
    await p.locator("#boot").waitFor({state:"detached"});
    await stick.waitFor();
    await p.locator(".trail-controls:not([inert])").waitFor();
    assert.equal(await p.getByRole("dialog").count(),0);
    assert.deepEqual(errors,[]);
  };
  const back=async()=>{
    assert.equal(await p.evaluate(()=>window.habitQuestBack()),true);
    await ready();
  };
  async function visit(map,options={}){
    await p.evaluate(([map,options])=>{
      const day=realToday(),db=emptyDb(day),room=MAPS[map];
      Object.assign(db,{owned:["beetlebop","cindle","zappip"].map(id=>({id,day})),companion:"cindle",
        starter:"cindle",starterChosen:true,journeyDay:day,seenWelcome:true,bonusCoins:options.coins??0});
      Object.assign(db.world,{map,...room.entry,dir:"up",seen:["prologue",...GYMS.map(g=>g.id.replace("c","ch"))],
        badges:GYMS.slice(0,options.crests??0).map(g=>g.id)},options.world);
      sessionStorage.nextSeed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:525},tab:"world"});
    },[map,options]);
    await p.reload();
    await scene(map).waitFor({state:"attached"});
    await ready();
  }
  async function openShop(){
    await talk.tap();
    await dialog("Clerk Pip").waitFor();
    await button("Shop").tap();
    await shop.waitFor();
    assert.equal(await shop.locator(".route-option").count(),4);
    assert.deepEqual(errors,[]);
  }
  async function menu(name){
    await button("Journey menu").tap();
    await p.getByRole("menuitem",{name,exact:true}).tap();
  }
  await p.goto(origin+"habit-quest.html?appearance=light#world");
  await p.waitForFunction(()=>typeof emptyDb==="function");

  await visit("mart-willowby",{coins:300});
  assert.equal(await talk.innerText(),"See Pip");
  await openShop();
  await shop.evaluate(el=>Promise.all(el.getAnimations().map(a=>a.finished)));
  await shot("mart-shop");
  assert.equal(await shop.locator("header span").innerText(),"300 coins");
  const stock=shop.locator(".route-option");
  for(const [index,count,spent] of [[0,1,20],[1,6,120],[2,16,300]]){
    await stock.nth(index).tap();
    await p.waitForFunction(n=>JSON.parse(localStorage.seed).db.world.ballsBought===n,count);
    const {world}=await save();
    assert.equal(world.martSpent,spent);
    assert.equal(await shop.locator("header span").innerText(),(300-spent)+" coins");
    assert.match(await shop.locator("p").first().innerText(),new RegExp("^"+count+" Poké Ball"));
  }
  await stock.first().tap();
  assert.match(await shop.getByRole("status").innerText(),/20 more coins/);
  await shot("mart-empty");
  await back();
  await p.reload();await ready();
  assert.deepEqual(await save().then(({world:w})=>[w.map,w.x,w.y,w.ballsBought,w.martSpent]),["mart-willowby",1,4,16,300]);
  await openShop();
  await button("Leave").tap();await ready();
  await talk.tap();await button("Leave").tap();await ready();
  await p.keyboard.press("ArrowDown");
  await p.waitForFunction(()=>JSON.parse(localStorage.seed).db.world.y===5);
  console.log("Willowby Mart passed all three packs, low balance, Back, Leave, reload and movement");

  await visit("mart-coast",{crests:3,coins:19,world:{x:1,y:4}});
  await openShop();
  await p.keyboard.press("ArrowUp");await p.keyboard.press("z");await ready();
  await openShop();
  await stock.first().tap();
  assert.match(await shop.getByRole("status").innerText(),/1 more coin\b/);
  await p.touchscreen.tap(12,106);await ready();
  assert.equal((await save()).world.ballsBought,0);
  console.log("Coast Mart passed keyboard, one coin short and tap outside");

  await visit("mart-willowby");
  // Let the sprite handle hit testing rather than calling the dialogue handler.
  const pip=p.locator('[data-route-target="1,2"] canvas').first();
  await pip.tap();
  await dialog("Clerk Pip").waitFor();
  await button("Shop").tap();await shop.waitFor();
  await p.setViewportSize({width:720,height:320});
  await shop.getByRole("button",{name:"Leave"}).tap();
  await ready();
  await p.setViewportSize({width:384,height:719});
  console.log("Tapping the clerk across the room and leaving in landscape passed");

  await visit("rest-willowby",{world:{hp:26,fieldHealth:{cindle:26,beetlebop:42,zappip:67}}});
  await button("See Ivy").tap();await dialog("Nurse Ivy").waitFor();
  await back();
  const healed=(await save()).world;
  assert.equal(healed.hp,100);
  for(const id of ["beetlebop","zappip"])assert.equal(healed.fieldHealth[id]??100,100);
  await talk.tap();await dialog("Nurse Ivy").waitFor();
  assert.match(await dialog("Nurse Ivy").innerText(),/already full/);
  await back();
  console.log("Clinic approach, whole-party healing and repeat conversation passed");

  await p.route("**/native/*",route=>route.fulfill({status:204}));
  await visit("home-willowby");
  await Promise.all([p.waitForResponse("**/native/journal"),button("Journal").tap()]);
  await ready();
  console.log("The home desk reached Android's Journal destination");

  await visit("willowby",{world:{x:9,y:22}});
  for(const item of ["Story","Bag","Practice match","Battle Tower","How it works","Save"]){
    await menu(item);
    await p.locator(".route-dialog .speaker-name").waitFor();
    assert.ok((await p.locator(".dialog-line").innerText()).trim(),item);
    await back();
  }
  await menu("Party");await dialog("Travel party").waitFor();
  await p.keyboard.press("m");
  assert.equal(await p.locator(".route-atlas").count(),0);
  await dialog("Travel party").getByRole("button",{name:/Zappip/}).tap();
  await dialog("Zappip").waitFor();await back();
  assert.equal((await save()).companion,"zappip");
  await menu("Field post");
  await p.getByRole("heading",{name:"Field post",exact:true}).waitFor();
  await button("Back").tap();await ready();
  assert.equal((await save()).companion,"zappip");
  await menu("Town map");await p.locator(".route-atlas").waitFor();await back();
  await p.locator(".trail-supplies").tap();await dialog("Today’s trail supplies").waitFor();await back();
  await menu("Close");await ready();
  console.log("Menu, party change, Field post, indoor navigation, map and supplies passed");

  // The scene dissolve also runs in older WebViews. Reduced motion skips it.
  for(const reducedMotion of ["no-preference","reduce"]){
    await p.emulateMedia({reducedMotion});
    await visit("mart-willowby",{world:{dir:"down"}});
    await p.evaluate(()=>{
      Object.defineProperty(document,"startViewTransition",{configurable:true,value:undefined});
      window.doorEffects=[];
      document.addEventListener("animationstart",e=>{
        if(e.target.matches("[data-layer=leaving]"))window.doorEffects.push(e.animationName);
      });
    });
    await button("Go outside").tap();
    await scene("willowby").waitFor({state:"attached"});
    await ready();
    assert.equal((await save()).world.map,"willowby");
    assert.equal(await p.locator("[data-layer=leaving]").count(),0);
    assert.equal(await p.evaluate(()=>window.doorEffects.includes("route-depart")),reducedMotion==="no-preference");
  }
  await p.emulateMedia({reducedMotion:"no-preference"});
  console.log("Older WebView doorway and reduced motion passed");

  // A failed panel render must not clear the React root or overwrite the save.
  await visit("mart-willowby",{coins:20,world:{x:1,y:4}});
  await talk.tap();await dialog("Clerk Pip").waitFor();
  await p.evaluate(()=>{SHOP.map=()=>{throw Error("Test render fault")}});
  await button("Shop").tap();
  await p.getByRole("alert").filter({hasText:"Journey paused"}).waitFor();
  await p.evaluate(()=>{delete SHOP.map});
  await button("Return to World").tap();
  await ready();
  await openShop();
  assert.equal(await shop.locator("header span").innerText(),"20 coins");
  await back();
  const world=(await save()).world;
  assert.deepEqual([world.map,world.x,world.y,world.ballsBought],["mart-willowby",1,4,0]);
  console.log("A forced panel failure recovered in place without spending coins");
  assert.deepEqual(errors,[]);
}).catch(e=>{console.error(e);process.exitCode=1});
