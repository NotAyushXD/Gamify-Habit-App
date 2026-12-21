const assert=require("node:assert/strict");
const withAndroidWorld=require("./android-world.cjs");

withAndroidWorld(async ({context,origin,p,errors,shot,button,scene,stick})=>{
    await p.goto(origin+"habit-quest.html?appearance=light&delayData#world");
    await p.waitForFunction(()=>typeof emptyDb==="function");
    const cover=p.locator("#boot");
    await cover.waitFor({state:"visible"});
    assert.equal(await p.locator("#root").innerText(),"");
    await shot("vale-entry");
    // Release the Room snapshot first, but withhold Willowby's painted ground.
    let allowPaint;
    const paint=new Promise(resolve=>{allowPaint=resolve});
    await p.route("**/willowby/*.webp",async route=>{await paint;await route.fallback()});
    await p.evaluate(()=>{history.replaceState(null,"","?appearance=light#world"); window.deliver()});
    await scene("willowby").waitFor({state:"attached"});
    await p.waitForTimeout(110);
    assert.equal(await scene("willowby").getAttribute("data-painted"),null);
    assert.equal(await cover.evaluate(el=>getComputedStyle(el).opacity),"1");
    allowPaint();
    await scene("willowby").and(p.locator("[data-painted=yes]")).waitFor({state:"attached"});
    await cover.waitFor({state:"detached"});
    await p.unroute("**/willowby/*.webp");
    console.log("World held its artwork until both the habit snapshot and Willowby paint were ready");
    async function visit(id,x,y,dir="up",map="willowby",startingSteps=0){
      await p.evaluate(([id,x,y,dir,map,startingSteps])=>{
        const day=realToday(),db=emptyDb(day);
        Object.assign(db,{owned:[{id,day}],companion:id,starter:id,starterChosen:true,journeyDay:day,seenWelcome:true});
        Object.assign(db.world,{map,x,y,dir,startingSteps,seen:["prologue","ch1","ch2","ch3","ch4"]});
        if(map==="coast")db.world.badges=["c1","c2","c3"];
        sessionStorage.nextSeed=JSON.stringify({version:1,calendarDay:day,db,now:{day,min:525},tab:"world"});
      },[id,x,y,dir,map,startingSteps]);
      await p.reload();
      await stick.waitFor();
      if(map==="willowby")await p.locator("[data-painted=yes]").waitFor({state:"attached"});
      await p.waitForTimeout(550);
    }
    const pos=()=>p.evaluate(()=>{
      const w=JSON.parse(localStorage.seed).db.world;
      return [w.map,w.x,w.y,w.spent];
    });
    const routes=await p.evaluate(()=>{
      const doors=[];
      for(const region of REGION_LIST){
        const m=MAPS[region.id];
        for(const b of m.buildings){
          const door=MAPS[b.to].back;
          const from=m.id==="willowby"?{x:9,y:22}:{x:9,y:18};
          const route=routeToTarget(m,from,b,true,false);
          if(!route || route.stand.x!==door.x || route.stand.y!==door.y)throw Error(b.to+" unreachable");
          for(let y=b.y;y<b.y+b.h;y++)for(let x=b.x;x<b.x+b.w;x++)
            if(tileIn(m,x,y)!=="B")throw Error("footprint mismatch "+b.to);
          doors.push(b.to);
        }
      }
      const m=MAPS.willowby;
      return {doors,closed:!!routeToTarget(m,{x:9,y:22},m.buildings.find(b=>b.gym==="c3"),false,false),
        slide:alongFacade(m,{x:13,y:24},"south"),pond:alongFacade(m,{x:5,y:12},"south")};
    });
    assert.equal(routes.doors.length,17);assert.equal(routes.closed,false);
    assert.equal(routes.slide,"down");assert.equal(routes.pond,"right");
    console.log("All 17 doorways reachable without grass, blocked gate and wall guidance passed");

    await visit("cindle",9,22);
    const box=await stick.boundingBox(),cx=box.x+box.width/2,cy=box.y+box.height/2;
    const cdp=await context.newCDPSession(p);
    const touch=(type,dx=0,dy=0)=>cdp.send("Input.dispatchTouchEvent",{type,
      touchPoints:type==="touchEnd"||type==="touchCancel"?[]:[{id:1,x:cx+dx,y:cy+dy}]});
    // Hold between the 30° road and the vertical. Two strides should
    // advance two tiles along x, one along y, with one stable arrow.
    await touch("touchStart");await touch("touchMove",20,35);
    await p.locator('.rider-heading[data-heading="angle-60"]').waitFor({state:"attached"});
    await p.waitForTimeout(650);
    assert.equal(await p.locator(".rider-heading").getAttribute("data-heading"),"angle-60");
    await touch("touchEnd");await p.waitForTimeout(720);
    assert.deepEqual(await pos(),["willowby",11,23,0]);
    console.log("60° touch stride and finger-up passed");
    await visit("cindle",9,22);
    await touch("touchStart",9,-65);
    await p.waitForTimeout(120);
    assert.deepEqual(await pos(),["willowby",9,22,0]);
    assert.ok((await stick.boundingBox()).y<box.y-30);
    await touch("touchMove",-21,-48);
    await p.locator('.rider-heading[data-heading="down"]').waitFor({state:"attached"});
    await touch("touchMove",40,-48);
    await touch("touchEnd");await p.waitForTimeout(700);
    assert.deepEqual(await pos(),["willowby",9,23,0]);
    assert.equal(await stick.getAttribute("data-steering"),null);
    assert.equal(await p.locator(".rider-heading[data-heading]").count(),0);
    await touch("touchStart");await touch("touchMove",-48,28);
    await p.waitForTimeout(580);
    await touch("touchMove",28,28);
    await p.waitForTimeout(545);
    await touch("touchCancel");await p.waitForTimeout(760);
    assert.deepEqual(await pos(),["willowby",10,25,0]);
    console.log("Floating grip, ground bearing, held turn and cancel passed");
    await button("Map").tap();await shot("town-map");
    // Auto-walk clears the target marker on the last step. That must not
    // drop a foreground canvas from the frozen town while the shop fades in.
    await p.evaluate(()=>{
      const layer=document.querySelector(".trail-scenery");
      const planes=()=>Array.from(layer.querySelectorAll("canvas[data-route-plane]"));
      let previous;
      const watch=()=>{
        if(!layer.isConnected)return;
        const now=planes();
        if(layer.dataset.layer==="leaving"){
          window.shopForegroundRetained=previous?.length>0 && now.length===previous.length &&
            previous.every((canvas,i)=>canvas===now[i]);
          return;
        }
        previous=now;
        requestAnimationFrame(watch);
      };
      watch();
    });
    await button("Walk to Poké Mart").tap();
    await scene("mart-willowby").waitFor({state:"attached",timeout:16000});
    await p.waitForTimeout(750);
    assert.equal(await p.evaluate(()=>window.shopForegroundRetained),true,"town foreground lost at shop door");
    await shot("mart-inside");
    assert.equal((await pos())[3],0);
    await p.keyboard.press("ArrowDown");
    await scene("willowby").waitFor({state:"attached"});
    await p.waitForTimeout(700);
    assert.deepEqual(await pos(),["willowby",16,31,0]);
    console.log("Map to Mart and back via the door passed");
    // This label used to sweep across the party's feet when passing the lamp.
    await visit("cindle",9,25,"down");
    const postClear=await p.evaluate(()=>{
      const root=document.querySelector(".trail-scenery");
      const label=Array.from(root.querySelectorAll(".iso-landmark-label")).find(el=>el.textContent==="Camp trail");
      const r=label.getBoundingClientRect();
      return [...root.querySelectorAll('[data-actor="cindle"],[data-actor="rider"]')].every(node=>{
        const b=node.getBoundingClientRect();
        return b.right<r.left || b.left>r.right || b.bottom<r.top || b.top>r.bottom;
      });
    });
    assert.ok(postClear,"Camp trail label overlapped a character");

    // Only the painted silhouette may read through an obstruction. The
    // remaining 18% of foreground detail keeps depth cues visible.
    const coverage=id=>p.evaluate(id=>{
      const root=document.querySelector(".trail-scenery");
      const foreground=Array.from(root.querySelectorAll("[data-route-plane]"));
      const centers=[];
      const alpha=["rider",id].map(actor=>{
        const el=root.querySelector('[data-actor="'+actor+'"]').closest('[style*="will-change: transform"]');
        const z=+el.parentElement.style.zIndex;
        // Canvas planes fill the viewport. The sprite parent spans the rotated map.
        const view=root.getBoundingClientRect(),r=el.getBoundingClientRect();
        const ox=actor==="rider"?16:19,oy=actor==="rider"?56.4:35.34;
        const scale=r.width/32;
        const x=r.left-view.left+ox*scale,y=r.top-view.top+(oy-(actor==="rider"?24:13))*scale;
        centers.push(x/scale);
        const alpha=foreground.filter(c=>c.width>1 && +c.style.zIndex>z).map(c=>
          c.getContext("2d").getImageData(x*c.width/view.width,y*c.height/view.height,1,1).data[3]);
        return Math.max(0,...alpha);
      });
      return {alpha, gap:centers[1]-centers[0]};
    },id);
    const assertVisible=result=>{
      assert.ok(Math.abs(result.gap)>20,"companion crossed through rider "+JSON.stringify(result));
      assert.ok(result.alpha.every(a=>a<=64),"opaque scenery over party "+JSON.stringify(result));
    };
    for(const [id,x,y,dir] of [["cindle",12,26,"left"],["sprigby",13,27,"right"],["shellby",12,27,"up"],["cindle",17,31,"right"],["sprigby",11,27,"down"]]){
      await visit(id,x,y,dir);
      await shot(id+"-"+x+"-"+y);
      const result=await coverage(id);
      assertVisible(result);
    }
    // The ground tile behind home is legal, but the eaves extend onto it.
    // Check actual sprite positions, including the approach past Nana Rue.
    for(const id of ["cindle","sprigby","shellby"]){
      for(const [x,y,dir] of [[6,28,"right"],[7,30,"up"]]){
        await visit(id,x,y,dir);
        await shot(id+"-home-"+x);
        assertVisible(await coverage(id));
        const overlap=await p.evaluate(id=>{
          const actor=document.querySelector('.trail-scenery [data-actor="'+id+'"]').closest('[style*="will-change: transform"]');
          const pos=new DOMMatrixReadOnly(getComputedStyle(actor).transform);
          return roofCoverage(MAPS.willowby,(pos.e+3)/32,(pos.f+35.34-30)/32);
        },id);
        assert.equal(overlap,0,id+" at home "+x+","+y);
      }
    }
    // Follow the moving party under the Mart label and behind the roof.
    for (const id of ["cindle","sprigby","shellby"]) {
      await visit(id,11,26,"right");
      const side=Math.sign((await coverage(id)).gap);
      let samples=0,minGap=Infinity,peak=0;
      for (const direction of [1,-1]){
        await touch("touchStart");await touch("touchMove",28*direction,16*direction);
        const start=Date.now(),target=direction>0 ? 16 : 11;
        do {
          const state=await coverage(id);
          assertVisible(state);
          assert.equal(Math.sign(state.gap),side,"crossed the trainer during a turn");
          minGap=Math.min(minGap,Math.abs(state.gap));peak=Math.max(peak,...state.alpha);
          samples++;
          if((await pos())[1]===target)break;
          await p.waitForTimeout(45);
        }while(Date.now()-start<5500);
        await touch("touchEnd");await p.waitForTimeout(635);
        assert.deepEqual(await pos(),["willowby",target,26,0]);
      }
      assert.ok(samples>12);
      console.log(id,samples,"moving samples, minimum horizontal spacing",minGap.toFixed(1),"peak foreground alpha",peak);
    }
    // Grab the southeast rim, then drag northwest. The initial contact
    // must not spend a stride or pick the direction before the drag.
    await visit("cindle",9,22);
    await touch("touchStart",31,18);await touch("touchMove",-6,-4);
    await p.waitForTimeout(80);await touch("touchEnd");await p.waitForTimeout(620);
    assert.deepEqual(await pos(),["willowby",8,22,0]);
    await touch("touchStart",31,18);await touch("touchEnd");await p.waitForTimeout(650);
    assert.deepEqual(await pos(),["willowby",9,22,0]);
    console.log("Off-center drag and precise rim tap passed");
    await cdp.detach();
    await visit("cindle",2,25);
    assert.deepEqual(await pos(),["willowby",3,26,0]);
    await shot("clinic-approach");
    await visit("shellby",16,12,"right","coast");
    assert.deepEqual(await pos(),["coast",15,13,0]);
    const tiles=await p.evaluate(()=>{
      let count=0;
      const screenX=p=>ValeIso.project(p.x,p.y).x;
      for(const {id} of REGION_LIST){
        MAPS[id].rows.forEach((row,y)=>{
          for(let x=0;x<row.length;x++){
            if(row[x]!==",")continue;
            ++count;
            for(const gateOpen of [false,true]){
              const a=routeArena({map:id,origin:{x,y},gateOpen});
              const coachGap=screenX(a.partner)-screenX(a.trainer);
              const combatGap=screenX(a.foe)-screenX(a.partner);
              if(!a.formation?.wild || coachGap*combatGap<=0 || Math.abs(coachGap)<18 || Math.abs(combatGap)<30)
                throw Error("Obstructed wild battle at "+[id,x,y,gateOpen]);
            }
          }
        });
      }
      return count;
    });
    assert(tiles>0);
    console.log(tiles,"wild encounter tiles checked with gates open and closed");
    // Enter the real encounter through a grass tile. Only the test save's
    // encounter pool and probability change, so both turns still run live.
    await visit("cindle",15,21,"up","willowby",1);
    await p.evaluate(()=>{
      const path=areaIn(MAPS.willowby,20);
      WCFG.encounter=1;
      path.wild=["zappip"];
      RARE[path.name]=[];
    });
    await p.keyboard.press("ArrowUp");
    const fight=p.locator(".focus-field");
    const ground=fight.locator('img[data-battle-map="willowby"]');
    await ground.evaluate(img=>img.decode());
    const stage=fight.locator('.battle-scene[data-ready="true"]');
    await stage.waitFor({state:"attached"});
    assert.equal(await ground.evaluate(img=>img.complete && img.naturalWidth>0),true);
    const viewportHeight=()=>stage.locator(".focus-viewport").evaluate(el=>el.clientHeight);
    const move=fight.locator(".move-grid button").filter({hasText:"Ember Nip"});
    await fight.locator(".move-grid button:enabled").first().waitFor({timeout:17000});
    const terrain=stage.locator('canvas[data-battle-ground="willowby"]');
    await terrain.waitFor({state:"visible"});
    assert(await ground.evaluate(img=>{
      const layer=img.parentElement.querySelector("canvas[data-battle-ground]");
      return layer.width===img.naturalWidth && layer.height===img.naturalHeight &&
        getComputedStyle(img).visibility==="hidden";
    }),"The ground must be painted at the atlas resolution before the first turn");
    const scenery=await stage.locator("canvas[data-battle-props]").evaluateAll(nodes=>({
      count:nodes.reduce((sum,node)=>sum+Number(node.dataset.battleProps),0),
      painted:nodes.every(node=>node.width>1 && node.height>1 && !node.getContext("2d").isContextLost())
    }));
    assert.equal(scenery.count,await p.locator(".trail-scenery [data-mesh]").count());
    assert.ok(scenery.painted && scenery.count>0,"battle lost the town scenery");
    assert.equal(await stage.locator("[data-mesh]").count(),0,"battle remounted the whole town");
    const framedHeight=await viewportHeight();
    await fight.evaluate(field=>{
      const check=window.battleCheck={hits:0,samples:0,distorted:0,bursts:0,recovery:false};
      const get=name=>field.querySelector('canvas[data-model="'+name+'"]').getBoundingClientRect();
      const center=name=>{const r=get(name);return r.x+r.width/2};
      const c=center("cindle"),trainer=center("rider"),foe=center("zappip");
      if(Math.abs(c-trainer)<28 || Math.abs(c-foe)<50 || (c-trainer)*(foe-c)<=0)
        throw Error("Fighters overlap at rest");
      function sample(){
        if(!field.isConnected || check.done)return;
        for(const id of ["cindle","zappip"]){
          const r=get(id);
          ++check.samples;
          if(!(r.width>0 && r.height>0 && Math.abs(r.width/r.height-1)<.25))++check.distorted;
        }
        if(field.querySelector('[data-phase="recover"]'))check.recovery=true;
        if(field.querySelector('[data-field-hit="FIRE"]'))++check.hits;
        if(field.querySelector('[style*="hq-burst"]'))++check.bursts;
        requestAnimationFrame(sample);
      }
      sample();
    });
    await move.click();
    await p.waitForFunction(()=>window.battleCheck.hits>0,null,{timeout:6500});
    await fight.locator(".move-grid button:enabled").first().waitFor({timeout:17000});
    const frames=await p.evaluate(()=>{window.battleCheck.done=true;return window.battleCheck});
    assert(frames.samples>12 && frames.hits>0);
    assert.equal(frames.recovery,true,"Attack must settle before commands unlock");
    assert.equal(frames.bursts,0);
    assert.equal(frames.distorted,0);
    await fight.locator(".command-leave").click();
    await fight.locator('.battle-exit [data-primary="true"]').click();
    await fight.locator(".battle-recap").waitFor();
    assert.equal(await stage.getAttribute("data-phase"),"over");
    assert.equal(await stage.locator(".battle-choices").evaluate(el=>el.inert),true);
    assert(Math.abs(await viewportHeight()-framedHeight)<=1,"Recap must preserve camera framing");
    await fight.waitFor({state:"detached"});
    await stick.waitFor();
    assert.deepEqual((await pos()).slice(0,3),["willowby",15,20]);
    console.log("Lantern Path terrain, staging, Ember Nip, recap and return passed",frames);
    assert.deepEqual(errors,[]);
    console.log("Three starters, rider, signs, rooflines, trees and relocated checkpoints passed");
}).catch(e=>{console.error(e);process.exitCode=1});
