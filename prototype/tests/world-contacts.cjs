// Exercise the real World interaction button from a reachable tile for each
// NPC, sign, landmark and type of room furnishing. No live saves are used.
const assert=require("node:assert/strict");
const withAndroidWorld=require("./android-world.cjs");
withAndroidWorld(async ({p,origin,errors})=>{
  await p.goto(origin+"habit-quest.html#world");
  await p.locator("#boot").waitFor({state:"detached"});
  const result=await p.evaluate(async()=>{
    const host=document.createElement("div");
    host.className="vale-screen vale-shell";
    host.style.cssText="position:fixed;inset:0;z-index:2000;display:flex;flex-direction:column";
    document.body.appendChild(host);
    const root=ReactDOM.createRoot(host);
    const day=realToday(),now={day,min:720},db=emptyDb(day);
    Object.assign(db,{owned:[{id:"cindle",day},{id:"beetlebop",day}],starter:"cindle",companion:"cindle",starterChosen:true,seenWelcome:true,journeyDay:day});
    Object.assign(db.world,{seen:["prologue",...GYMS.map(g=>"ch"+g.n)],badges:GYMS.map(g=>g.id)});
    let back,tab;
    const act={trackPosition(){},saveWorld(){},heal(){},registerBack(fn){back=fn},markSeen(){}};
    const nav={tab:name=>{tab=name}};
    const counts={},followups={},problems=[],untested=[];
    let n=0;
    const click=button=>ReactDOM.flushSync(()=>button.click());
    try{
      for(const m of Object.values(MAPS)){
        const from=m.entry || (m.id==="willowby"?WCFG.spawn:{x:9,y:18});
        const targets=[...m.npcs.map(a=>({kind:"person",x:a.x,y:a.y,who:a.name}))];
        for(const [k,v] of Object.entries({...m.signs,...m.landmarks})){
          const [x,y]=k.split(",").map(Number);
          targets.push({plot:v.living,kind:v.living?"camp":v.place?"landmark":"sign",x,y});
        }
        if(m.kind==="in"){
          const seen=new Set();
          m.rows.forEach((row,y)=>[...row].forEach((t,x)=>{
            if(!"cbdhkmopt".includes(t))return;
            const type=t==="o"&&y<m.rows.length/2?"standard":t;
            if(!seen.has(type)&&routeToTarget(m,from,{x,y},true)){
              targets.push({kind:"furniture",type,x,y});
              seen.add(type);
            }
          }));
        }
        for(const target of targets){
          const tag=[m.id,target.who||target.type||target.kind,target.x,target.y].join("/");
          const route=routeToTarget(m,from,target,true);
          if(!route){untested.push(tag);continue}
          const state={...db,world:{...db.world,map:m.id,...route.stand}};
          tab=null;
          ReactDOM.flushSync(()=>root.render(React.createElement(WorldScreen,{key:++n,db:state,D:deriveToday(state,now),act,nav,now})));
          const action=host.querySelector(".trail-talk");
          if(!action){problems.push([tag,"No action"]);continue}
          const label=action.textContent;
          click(action);
          const speaker=host.querySelector(".speaker-name")?.textContent;
          if(target.plot==="trail"){
            if(!host.querySelector(".route-destination"))problems.push([tag,"No route to camp"]);
            counts.campTrail=(counts.campTrail||0)+1;
          }else if(tab==="journal" && target.type==="d"){
            counts.journal=(counts.journal||0)+1;
          }else if(!speaker || (target.who && target.who!==speaker) || !host.querySelector(".dialog-line")?.textContent.trim()){
            problems.push([tag,label,speaker,tab]);
          }else{
            ReactDOM.flushSync(()=>back());
            if(!host.querySelector(".trail-talk") || host.querySelector(".route-dialog"))problems.push([tag,"Back stuck"]);
            // Some panels (including the shop) only open on the second tap.
            if(target.kind==="person"){
              click(host.querySelector(".trail-talk"));
              const choices=[...host.querySelectorAll(".dialog-choice")];
              const next=choices.find(b=>["The story","Shop","Open Companidex","Switch"].includes(b.textContent))
                || choices.find(b=>b.textContent==="Not now");
              if(next){
                const name=next.textContent;
                click(next);
                const ok={
                  "The story":host.querySelector(".speaker-name")?.textContent==="Keeper of the Vale",
                  "Shop":host.querySelector('[aria-label="Poké Mart"] .route-option'),
                  "Switch":host.querySelector('[aria-label="Travel party"] .route-option'),
                  "Open Companidex":tab==="companion",
                  "Not now":host.querySelector(".trail-talk") && !host.querySelector(".route-dialog")
                };
                if(!ok[name])problems.push([tag,"Failed follow-up",name]);
                followups[name]=(followups[name]||0)+1;
              }
              if(host.querySelector('[role="dialog"]'))ReactDOM.flushSync(()=>back());
              if(!host.querySelector(".trail-talk"))problems.push([tag,"Controls did not return"]);
            }
            counts[target.kind]=(counts[target.kind]||0)+1;
          }
        }
        await new Promise(r=>requestAnimationFrame(r));
      }
    }finally{root.unmount();host.remove()}
    return {maps:Object.keys(MAPS).length,counts,followups,problems,untested};
  });
  console.log(JSON.stringify(result));
  assert.deepEqual(errors,[]);
  assert.deepEqual(result.problems,[]);
  assert.deepEqual(result.untested,[]);
  assert.equal(result.followups.Shop,2);
  assert.equal(result.followups.Switch,8);
  assert.equal(result.counts.person,await p.evaluate(()=>ALL_NPCS.length));
}).catch(e=>{console.error(e);process.exitCode=1});
