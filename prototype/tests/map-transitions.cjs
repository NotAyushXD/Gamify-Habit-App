// Run with the same Android bridge fixture as interactions.cjs. Mount the real
// World at each entrance without changing the player's saved position.
const assert=require("node:assert/strict");
const withAndroidWorld=require("./android-world.cjs");

withAndroidWorld(async ({p,origin,errors})=>{
  await p.goto(origin+"habit-quest.html#world");
  await p.locator("#boot").waitFor({state:"detached"});
  const result=await p.evaluate(async()=>{
    const host=document.createElement("div");
    host.className="vale-screen vale-shell";
    host.style.cssText="position:fixed;inset:0;display:flex;flex-direction:column;z-index:2000";
    document.body.appendChild(host);
    const root=ReactDOM.createRoot(host),day=realToday(),now={day,min:700};
    const db=emptyDb(day);
    Object.assign(db,{owned:[{id:"cindle",day}],companion:"cindle",starter:"cindle",
      starterChosen:true,seenWelcome:true,journeyDay:day});
    Object.assign(db.world,{badges:GYMS.map(g=>g.id),seen:["prologue","end",...GYMS.map(g=>"ch"+g.n)]});
    const get=s=>host.querySelector(s);
    const frame=()=>new Promise(resolve=>requestAnimationFrame(resolve));
    let n=0,position,tag,doors=0,crossings=0,blends=0,marts=0;
    const check=(ok,text)=>{if(!ok)throw Error(tag+" "+text)};
    const arrivals=[];
    const act={saveWorld(change){if(change.map)arrivals.push(change.map)},registerBack(){},markSeen(){},trackPosition:p=>position=p};
    const live=()=>get(".trail-scenery [data-iso-world]");
    const ready=()=>get(".trail-controls:not([inert]) .trail-talk");
    async function visit(map,x,y,dir,target,prepare){
      tag=map+" → "+target;
      const state={...db,world:{...db.world,map,x,y,dir}};
      ReactDOM.flushSync(()=>root.render(React.createElement(WorldScreen,
        {key:++n,db:state,D:deriveToday(state,now),now,act,nav:{}})));
      // Alternate direct use with a pause that allows idle preparation.
      if(prepare ?? (n%2===0)){
        const start=performance.now();
        while(!get('[data-prepared-map="'+target+'"]') && performance.now()-start<2000)await frame();
        const waiting=get('[data-prepared-map="'+target+'"]')?.closest('[data-layer="waiting"]');
        check(waiting && waiting.inert && waiting.getAttribute("aria-hidden")==="true","standby layer missing or interactive");
        check(waiting.hasAttribute("data-border")===(MAPS[target].kind==="out"),"unexpected border preparation");
      }
      check(position.map===map && ready(),"starting point");
    }
    async function go(target,x,y,exit=false){
      tag=position.map+" → "+target;
      const start=performance.now(),before=position.map;
      const saves=arrivals.length;
      const outgoing=live().closest(".route-layer");
      const cover=getComputedStyle(outgoing).getPropertyValue("--vale-cover");
      let faded=false,detached=false;
      const observer=new MutationObserver(records=>{
        if(records.some(r=>Array.from(r.removedNodes).includes(outgoing)))detached=true;
      });
      observer.observe(outgoing.parentElement,{childList:true});
      if(exit){
        const el=live(),pt=new DOMPoint((position.x+.5)*32,(position.y+1.5)*32)
          .matrixTransform(new DOMMatrixReadOnly(getComputedStyle(el).transform));
        const map=get(".journey-map"),r=map.getBoundingClientRect();
        map.dispatchEvent(new MouseEvent("click",{bubbles:true,clientX:r.left+pt.x,clientY:r.top+pt.y}));
      }else ready().click();
      do{
        await frame();
        check(performance.now()-start<4000,"stuck in "+position.map+" "+ready()?.textContent);
        check(host.querySelectorAll("[data-iso-world]").length===1,"invalid number of active maps");
        check(host.querySelectorAll(".route-layer").length<=2,"unbounded scene count");
        check(get(".trail-scenery canvas[data-model=rider]"),"missing rider");
        const old=get("[data-layer=leaving]");
        if(old){
          check(old===outgoing && !detached,"outgoing scenery detached during fade");
          check(cover && getComputedStyle(old).getPropertyValue("--vale-cover")===cover,"outgoing backdrop changed");
          check(+getComputedStyle(old).zIndex > +getComputedStyle(live().closest(".route-layer")).zIndex,"departing scene covered");
          faded=true;
          check(old.inert && !ready(),"inputs unlocked during transition");
          check(old.querySelector("canvas[data-model=rider]"),"lost the previous scene");
          if(target==="willowby")check(live().dataset.painted==="yes","unpainted floor");
        }
      }while(position.map===before || !ready());
      observer.disconnect();
      check(position.map===target && position.x===x && position.y===y,"wrong position");
      check(!get("[data-layer=leaving]"),"lingering layer");
      check(arrivals.length===saves+1 && arrivals[saves]===target,"expected one saved arrival");
      if(faded)blends++;
    }
    try{
      for(const region of REGION_LIST){
        const m=MAPS[region.id];
        for(const {to} of m.buildings){
          const {entry,back}=MAPS[to];
          const mart=MAPS[to].theme==="MART";
          if(mart){
            // Stress the cold path before image decoding can finish.
            await visit(m.id,back.x,back.y,"up",to,false);
            await go(to,entry.x,entry.y);
            check(ready().textContent.includes("See Pip"),"clerk missing on early tap");
            marts++;
          }
          await visit(m.id,back.x,back.y,"up",to,mart ? true : undefined);
          let clerk,rider,partner;
          if(mart){
            const end=performance.now()+2000;
            const shop=()=>get('[data-shop-door] [data-ready-mart="'+to+'"]');
            while(!shop() && performance.now()<end)await frame();
            clerk=shop()?.querySelector('[data-model="person"] canvas');
            rider=shop()?.querySelector("canvas[data-model=rider]");
            partner=shop()?.querySelector("canvas[data-model=cindle]");
            check(rider && partner,"missing prepared party");
            check(clerk && getComputedStyle(clerk).visibility==="visible","clerk not painted before entry");
            check(!shop().querySelector("[data-neighbor]"),"standby clerk exposed to interactions");
          }
          await go(to,entry.x,entry.y);
          if(mart){
            check(live().querySelector('[data-neighbor] canvas')===clerk,"clerk redrawn on entry");
            check(live().querySelector("canvas[data-model=rider]")===rider,"rider canvas replaced");
            check(live().querySelector("canvas[data-model=cindle]")===partner,"partner canvas replaced");
            check(!live().hasAttribute("data-ready-mart"),"stale readiness after entry");
          }
          await go(m.id,back.x,back.y,true);
          doors++;
        }
        const seen=new Set();
        for(const [key,dest] of Object.entries(m.exits)){
          if(!dest.to || seen.has(dest.to))continue;
          seen.add(dest.to);
          const [x,y]=key.split(",").map(Number);
          const dir=m.id==="willowby"?"right":y===0?"up":"down";
          const [dx,dy]=DIRS[dir];
          await visit(m.id,x-dx,y-dy,dir,dest.to);
          await go(dest.to,dest.x,dest.y);
          crossings++;
        }
      }
      return {doors,crossings,blends,marts};
    }finally{root.unmount();host.remove()}
  });
  console.log(result);
  assert.deepEqual(errors,[]);
  assert.deepEqual(result,{doors:17,crossings:10,blends:46,marts:2});
}).catch(e=>{console.error(e);process.exitCode=1});
