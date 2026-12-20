// The south end of Willowby is part of the ordinary walking map. The story
// expedition in Hilltop Meadow still has its own gate, save and encounters.
const WillowCamp = (() => {
  const milestones = [1, 3, 7, 14, 30];
  const stageFor = days => milestones.filter(day => day <= days).length - 1;
  const tile = {x:10, y:34};
  const plots = {trail:[11,28], tent:[8,35], den:[11,32], feature:[12,35], seat:[13,34], lookout:[12,37]};
  const name = "Your campsite";

  // Existing Android adventures can have a later start than their tracker.
  // Include those earlier days for scenery only. After the start use the same
  // frozen schedule and deduplicated days as the Keepers and field notes.
  function dayCount(db, D, tracker) {
    if (!tracker) return D.hs.days.size;
    const dates = new Set(D.hs.days);
    const habits = new Map(tracker.habits.map(h => [h.id,h]));
    for (const s of tracker.sessions) {
      if (s.day >= db.world.since || s.day > D.today || s.status !== "CONFIRMED" || s.late) continue;
      const h = habits.get(s.habitId);
      if (h && s.day >= h.created && (h.daysMask & (1 << weekday(s.day)))) dates.add(s.day);
    }
    return dates.size;
  }


  function growth(days, family, partner) {
    const stage = stageFor(days);
    const feature = family==="shellby" ? "Lily pond" : family==="sprigby" ? "Berry garden" : "Campfire";
    const titles = ["Tent", "Wildflowers", feature, partner+"’s den", "Lanterns and stargazing"];
    const left = milestones[stage+1]-days;
    const hint = stage<0 ? "Check in on Today to pitch your tent." : stage===4
      ? "The lanterns are lit. Try the telescope."
      : titles[stage+1]+" in "+left+" more check-in day"+(left===1?"": "s")+".";
    const news = [partner+"’s tent is up in Willowby", "Wildflowers bloomed at camp",
      featureNews(family,partner), partner+" has a den of their own", "The lanterns are lit in Willowby"][stage];
    return {stage,hint,titles,news};
  }

  function featureNews(family,partner) {
    return family==="shellby" ? partner+" found the lily pond" : family==="sprigby"
      ? partner+" planted a berry garden" : partner+" lit the campfire";
  }

  // All landmarks use the same depth sorting, silhouettes and tap targets as
  // the rest of the town. The approach sign keeps the old tent's coordinates.
  function prop(plot,stage) {
    switch (plot) {
      case "trail": return ["sign",1.15,"Camp trail"];
      case "tent": return stage<0 ? ["ranger-log",1.2,"Rue’s note"] : ["tent",1.93];
      case "feature": return stage<2 ? ["rock",.9] : ["camp-feature",1];
      case "den": return stage<3 ? ["berry",1.15] : ["camp-den",1];
      case "seat": return stage<2 ? ["hedge",.87] : ["bench",1.15];
      case "lookout": return stage<4 ? ["fern",.84] : ["telescope",.97];
    }
  }

  // Keep the shoreline low in front of the playable ground. A full tree on
  // every blocked tile would hide the fire, the telescope and the way out.
  function border(add,x,y,h) {
    const X=(x+.5)*32+(h%13)-6,Y=(y+.5)*32+((h>>>6)%13)-6;
    const low=(y===32 && (x<=5 || x>=14)) || (x>=11 && y>=34 && x+y<=53);
    if(low || (h%5===0 && y>31)){
      const type=["hedge","rock","berry","fern","hedge"][(h>>>4)%5];
      add(type,X,Y,{ripe:h%3===0,seed:h%3},.83+(h%6)*.075,null,12);
      if(h%2)add("grass-clump",X+7,Y-5,{seed:h%3},.71);
    }else{
      const seed=h%3===0 ? 4 : h%4;
      add("tree",X,Y,{seed},.82+(h%8)*.07,null,17);
      if(h%2)add("fern",X+4,Y+5,{},1.1,null,7);
    }
  }

  function dress(add,stage,night) {
    const place=(type,x,y,k,opts={})=>add(type,(x+.5)*32,(y+.5)*32,opts,k);
    place("fern",7.4,35.4,.85);
    place("grass-clump",8.3,35.6,.65,{seed:2});
    place("grass-clump",11.4,32.1,.69,{seed:1});
    place("grass-clump",12.7,36.6,.64,{seed:0});
    if(stage>=0)place("ranger-log",8.6,36.4,.95);
    place("fern",10.1,38.2,1.2);
    place("water-lily",9,38.3,1.2,{seed:1});
    place("water-lily",9.7,39,1.5,{seed:2});
    if(stage<1)return;
    for(const [x,y,k] of [[7.8,35.6,1],[8.9,36.9,1.1],[10,37.7,1.2],[11.6,32.1,1],[12.6,32.4,.8],[13.5,34.5,1],[12.8,36.6,.9],[7.5,33.6,.87],[8.1,31.5,.86],[11.5,30.7,.86]]) {
      place("camp-flowers",x,y,k);
    }
    place("herb-bed",7.9,36.2,.8);
    if(stage<2)return;
    place("lantern",8.85,34.7,1.1,{lit:night || stage===4});
    place("berry",12.4,32.45,1.1,{ripe:true});
    if(stage<3)return;
    place(stage===4?"camp-lights":"camp-flags",9.5,33.5,1);
    if(stage===4)place("lantern",13.45,33.2,1.17,{lit:true});
  }

  // Draw each piece once in its own local coordinate system. The route renderer
  // caches these in the same sprite atlas as houses, trees and other landmarks.
  function paint(type,family,canvas=document.createElement("canvas")) {
    const ctx=canvas.getContext("2d");
    let seed=41;
    const water=family==="shellby", leaf=family==="sprigby";
    const crest=water?"#215981":leaf?"#316139":"#a13e20";
    const roof=water?["#376487","#507c9e","#447b9d","#599bb2","#72b9be"]
      :leaf?["#55802c","#709539","#53753d","#85a43f","#91b056"]
      :["#357265","#467e64","#396958","#568b6d","#599879"];
    const TAU=Math.PI*2, {cos,sin}=Math, rand=()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296);
    const pick=a=>a[Math.floor(rand()*a.length)],lerp=(a,b,t)=>a+(b-a)*t;

    function path(d,fill,stroke,w){const p=new Path2D(d);if(fill){ctx.fillStyle=fill;ctx.fill(p)}if(stroke){ctx.strokeStyle=stroke;ctx.lineWidth=w;ctx.stroke(p)}}
    function line(x,y,X,Y,col,w=1){ctx.strokeStyle=col;ctx.lineWidth=w;ctx.beginPath();ctx.moveTo(x,y);ctx.lineTo(X,Y);ctx.stroke()}
    function oval(x,y,rx,ry,col,r=0){ctx.beginPath();ctx.ellipse(x,y,rx,ry,r,0,TAU);ctx.fillStyle=col;ctx.fill()}
    function poly(pts,col,edge,w=1){let p='M'+pts.map(a=>a.join(' ')).join('L')+'Z';path(p,col,edge,w)}
    function patch(x,y,w,h,col){ctx.fillStyle=col;ctx.fillRect(x,y,w,h)}
    function glow(x,y,r,col,scale=1){ctx.save();ctx.translate(x,y);ctx.scale(1,scale);let g=ctx.createRadialGradient(0,0,0,0,0,r);g.addColorStop(0,col);g.addColorStop(1,'transparent');patch(-r,-r,r*2,r*2,g);ctx.restore()}
    function grad(x,y,X,Y,...colors){let g=ctx.createLinearGradient(x,y,X,Y);colors.forEach((c,i)=>g.addColorStop(i/(colors.length-1),c));return g}
    function loc(x,y,s,fn){ctx.save();ctx.translate(x,y);ctx.scale(s,s);fn();ctx.restore()}
    function shadow(x,y,w,k=1){glow(x+w*.055,y-5,w*.58,'rgba(32,56,25,'+(.53*k)+')',.34);oval(x,y-4,w*.39,w*.087,'rgba(51,63,22,'+(.18*k)+')')}
    function bloom(x,y,r,type) {
      const colors=[['#fcfff0','#ffc451'],['#ffc74d','#9d5330'],['#fe7863','#ffdf93'],['#b5a4f6','#ffefd8'],['#fff3cd','#da873e']];
      let p=colors[type%colors.length],h=r*(1.5+rand()*2),a=(rand()-.5)*h;
      oval(x,y,r*1.25,r*.43,'#1e5d392c');line(x,y,x+a,y-h,'#49702f',r*.32);
      oval(x-r*.45,y-h*.34,r*.92,r*.32,'#6c9838',.55);oval(x+r*.5,y-h*.56,r*.98,r*.35,'#91b448',-.46);
      for(let j=0;j<5;j++){let t=j*TAU/5+.3;oval(x+a+cos(t)*r*.68,y-h+sin(t)*r*.46,r*.62,r*.45,p[0],t)}
      oval(x+a,y-h,r*.44,r*.32,p[1])
    }
    function flowers(x,y,rx,ry,n,r,pal){for(let i=0;i<n;i++){let a=rand()*TAU,b=Math.sqrt(rand());bloom(x+b*rx*cos(a),y+b*ry*sin(a),r*(.45+rand()*.68),pick(pal))}}
    function stone(x,y,w){let h=.58*w;oval(x+3,y+3,w,h,'#3550466b');oval(x,y,w,h,'#717963');oval(x-2,y-3,w*.94,h*.94,pick(['#d2c390','#cbc298','#afbb93','#dfd19e']));oval(x-w*.32,y-h*.55,w*.53,h*.31,'#fff3c465',-.2)}
    function den(){
     // Isometric, cedar-planked shelter with the partner’s colours and crest.
     loc(820,445,1.03,()=>{
     const wood='#6b4028',lit='#ffe0a0',trim='#b9713e';
     shadow(5,-10,283,1.25);
     poly([[-122,-57],[-30,-107],[105,-39],[14,10]],'#855737',wood,4);
     poly([[11,-99],[105,-147],[105,-37],[11,6]],'#8f5534',wood,3);
     for(let i=0;i<10;i++){let x=12+9*i;line(x,-80-i*5,x,-i*4.5,pick(['#764529','#613424','#cc8353']),2.8)}
     for(let i=0;i<4;i++)line(12,-7-i*27,101,-49-i*27,'#5c391d96',4);
     let panel='M-118 -50 L-118 -128 L-56 -179 L14 -93 L14 3Z';
     path(panel,grad(-98,-103,-75,-14,'#a4522d','#e5a55b','#eeae67'),wood,5);
     ctx.save();ctx.clip(new Path2D(panel));
     for(let i=0;i<11;i++){let x=-120+i*14;
     line(x,-189,x,14,'#a4552ba8',2);line(x+2,-183,x+2,10,'#ffce8263',2);
     for(let k=0;k<3;k++)oval(x+rand()*10,-rand()*149,1,rand()*14,'#914d2644')}
     ctx.restore();
     for(let x of [-114,10]){let y=x===10?1:-50;line(x,y,x,y-92,wood,11);line(x-1,y,x-1,y-92,trim,6);line(x-4,y-4,x-4,y-89,'#feba6c',2)}
     // Arched entrance and quilt
     path('M-93 -37 V-80 C-92 -133 -24 -111 -23 -59 L-23 -11Z','#492e29','#874124',12);
     path('M-94 -37 V-81 C-93 -133 -25 -111 -24 -59 L-24 -10',null,'#ffda8f',5);
     path('M-87 -38 V-74 Q-59 -114 -31 -57 V-16Z',grad(-58,-82,-62,-20,'#301f23','#774332'));
     oval(-58,-31,33,13,'#9c422b',.34);oval(-58,-36,31,10,'#e57d49',.34);
     for(let i=0;i<3;i++)line(-73+10*i,-43+i*3,-83+11*i,-36+i*4,lit,2);
     poly([[-107,-38],[-9,2],[-30,12],[-125,-26]],'#e9ab68',wood,3);
     line(-123,-24,-31,15,'#8d4e2e',5);
     // Scalloped roof, shaded under the eaves
     poly([[-55,-192],[39,-235],[129,-117],[31,-70]],'#265347','#4b3924',9);
     for(let j=6;j>=0;j--){
       for(let i=0;i<7;i++){
          let x=-53+13.65*i+12*j,y=-193-6.24*i+16*j;
          const shade=pick(roof);
          ctx.save();ctx.translate(x,y);path('M0 0 L13.8 -6.2 L27 11 Q24 22 13 19Z',shade,'#234937',1.6);path('M13 16 Q22 18 25 10',null,'#9cb273',1.6);ctx.restore()
       }
     }
     line(-54,-194,40,-237,wood,12);line(-54,-196,40,-239,'#c98044',8);line(-52,-200,40,-242,'#f2b66b',3);
     for(const [x,y] of [[-133,-117],[32,-78]]){line(-55,-192,x,y,'#633b25',18);line(-54,-193,x,y,'#dd8a49',11);line(-54,-198,x,y-5,lit,3)}
     oval(-56,-146,20,22,'#683823');oval(-56,-147,17,19,'#f5c77d');oval(-56,-147,14,16,crest);
     if(water){
      path('M-56 -160 Q-38 -138 -56 -136 Q-74 -138 -56 -160','#b3eafb');
      path('M-63 -145 Q-62 -139 -56 -140',null,'#f2ffff',2);
     }else if(leaf){
      path('M-65 -138 Q-70 -154 -46 -157 Q-44 -134 -65 -138','#c6e667');
      line(-66,-136,-52,-150,'#fcffe0',2);
     }else{
     path('M-57 -134 Q-69 -139 -63 -150 L-59 -145 Q-53 -151 -57 -160 Q-39 -143 -57 -134','#ffcd57');path('M-56 -136 Q-62 -140 -56 -147 Q-49 -141 -56 -136','#fff6b9');
     }
     oval(63,-65,15,20,wood,.15);oval(63,-66,12,17,'#e2a354',.15);oval(63,-66,9,14,'#ffda77',.15);line(63,-80,63,-52,wood,2);line(52,-63,74,-69,wood,2);
     });
     flowers(886,449,45,15,24,5,[0,1,2]);
    }
    function fireplace(){
     loc(694,583,1,()=>{shadow(2,-3,168,1.05);oval(0,0,64,30,'#75523a');oval(0,-1,54,25,'#452e25');
     for(let i=0;i<13;i++){let a=i*TAU/13,x=cos(a)*61,y=sin(a)*29;stone(x,y,14+rand()*6)}
     for(let i=0;i<4;i++){let a=-.53+i*.38,x=cos(a)*44,y=sin(a)*39;line(-x,-y-7,x,y-7,'#673a22',17);line(-x,-y-9,x,y-10,'#92532d',9);oval(x,y-7,6,8,'#e7ae6c')}
     });
    }
    function cable(x1,y1,x2,y2,sag,n,ornaments=false){
     let point=t=>[lerp(x1,x2,t),lerp(y1,y2,t)+4*t*(1-t)*sag];
     for(let i=1;i<=40;i++)line(...point((i-1)/40),...point(i/40),'#594929',2.8);
     for(let i=0;i<n;i++){
     const t=(i+.5)/n,[x,y]=point(t);if(ornaments){
      let a=point(t-.29/n),b=point(t+.29/n);
      poly([a,b,[x-1,y+21]],['#f8c166','#d86049','#fbdd93','#529784'][i%4],'#674329',1.5);
     }else{
      line(x,y,x,y+8,'#4f462f',3);glow(x,y+13,24,'#fff389ac');oval(x,y+11,5.5,7.5,'#eaa345');oval(x-1,y+10,4,6,'#fff6b2');
     }}}
    function animatedFire(t,scale){
     if(scale<.001)return;loc(694,574,scale,()=>{
     ctx.save();ctx.globalCompositeOperation='screen';glow(0,-12,172+sin(t*6)*8,'#ff7b1c68',.65);glow(0,-33,94,'#ff971ccc');ctx.restore();
     for(let j=0;j<7;j++){
      let x=20*sin(j*11+t*.61),sz=(j>3?33:60)+sin(t*5+j)*11+cos(j*5)*10;
      ctx.save();ctx.translate(x,0);ctx.scale(.68+cos(j*7)*.15,sz/81);
      const top=sin(t*4+j)*19;
      path('M0 1 C-25 -3 -30 -31 -13 -42 Q1 -58 '+top+' -87 C'+(top+3)+' -46 24 -54 22 -21 Q18 -1 0 1',grad(0,1,0,-85,j>3?'#fffacc':'#ffb529',j>3?'#ffcd25':'#fc5c15'));
      ctx.restore();
     }
     for(let i=0;i<13;i++){let k=(t*.58+i/13)%1;oval(21*sin(i*9+k*6)+k*12,-33-k*107,2.2-k,4-k*3,'rgba(255,218,103,'+(1-k)+')')}
     });
    }
    function spring() {
      shadow(694,590,170);
      oval(694,583,74,34,"#6b866d");
      for (let j=0;j<15;j++) {
        const angle=j*TAU/15;
        stone(694+68*cos(angle),582+32*sin(angle),11+rand()*7);
      }
      oval(694,578,65,27,grad(693,551,693,604,"#277489","#55b8bf","#a8ebd1"));
      for (const [x,y] of [[648,573],[666,588],[730,569]]) {
        oval(x,y,13,6,"#377966");
        oval(x,y-2,12,5,"#99ce75");
        for(let i=-2;i<=2;i++)oval(x+i*2,y-7,2.7,6,"#ffe6e8",i*.49);
      }
    }
    function garden() {
      shadow(694,586,165);
      oval(694,582,69,28,"#765438");
      for(let i=0;i<14;i++)stone(694+64*cos(TAU*i/14),580+26*sin(TAU*i/14),12);
      for(let j=0;j<25;j++){
        const a=rand()*TAU, x=695+cos(a)*47, y=565+sin(a)*16;
        oval(x,y,12,21,pick(["#42864d","#758f32","#87a83e"]),a);
        oval(x-2,y-8,5,6,"#bb3e48");oval(x-4,y-10,2,2,"#ffd293");
      }
      flowers(687,587,55,19,36,6,[0,1,2]);
      flowers(702,559,36,12,18,6,[0,4]);
    }

    function feature(t) {
      ctx.clearRect(505,386,380,280);
      if (water) {
        for(let i=0;i<3;i++){
          const phase=(t*.65+i/3)%1;
          ctx.globalAlpha=1-phase;
          ctx.strokeStyle="#d3ffff";
          ctx.lineWidth=2;
          ctx.beginPath();
          ctx.ellipse(695,577,34*phase,12*phase,0,0,TAU);
          ctx.stroke();
          ctx.globalAlpha=1;
        }
        for(let i=0;i<12;i++){
          const p=(t*1.16+i/12)%1;
          const x=695+sin(i*7)*36*p, y=577-190*p*(1-p);
          oval(x,y,3,4,"#73e6f3");
          oval(x-1,y-1,1.6,2,"#f3fffe");
        }
      } else if (leaf) {
        for (let i=0;i<10;i++){
          const p=(t*.3+i/10)%1;
          const x=696+cos(7*i+p*5)*50, y=542+64*(p-.65);
          ctx.globalAlpha=Math.sin(p*Math.PI);
          oval(x,y,6,2.8,i%2?"#fbec93":"#ffb4aa",p*6);
        }
        ctx.globalAlpha=1;
      } else animatedFire(t,1);
    }

    if(type==="effects"){
      return feature;
    }
    function frame(w,h,anchorX,anchorY,scale,draw) {
      canvas.width=w;canvas.height=h;
      ctx.lineJoin="round";ctx.lineCap="round";
      ctx.translate(anchorX,anchorY);
      draw();
      // Clear sight and taps must ignore the transparent space over a low
      // pond or hearth, even when the follower stands right behind it.
      const pixels=ctx.getImageData(0,0,w,h).data;
      const hit=(u,v)=>u>=0 && v>=0 && u<1 && v<1 &&
        pixels[(Math.floor(v*h)*w+Math.floor(u*w))*4+3]>=64;
      return {canvas,hit,x:-anchorX*scale,y:-anchorY*scale,w:w*scale,h:h*scale};
    }
    if(type==="camp-den")return frame(340,302,170,260,.278,()=>{ctx.translate(-820,-445);den()});
    if(type==="camp-flowers")return frame(220,100,110,64,.215,()=>{
      flowers(0,0,91,27,58,8,[0,1,2,3,4]);
    });
    if(type==="camp-feature")return frame(220,202,110,151,.294,()=>{
      ctx.translate(-694,-583);
      if(water)spring();
      else if(leaf)garden();
      else fireplace();
    });
    return frame(540,134,270,284,.25,()=>{
      cable(-249,-248,240,-251,60,13,true);
      if(type==="camp-lights")cable(-249,-249,240,-254,25,14);
    });
  }

  // The only extra animation is a small effect over the fire, pond or garden.
  // No second rider, follower, camera or game loop runs behind this clearing.
  function Effects({family,style}) {
    const ref=React.useRef(null);
    React.useLayoutEffect(()=>{
      const draw=paint("effects",family,ref.current);
      const reduced=matchMedia("(prefers-reduced-motion: reduce)");
      let frame,last=0;
      function tick(now) {
        if(now-last>=48){draw(now/1000);last=now}
        frame=requestAnimationFrame(tick);
      }
      function resume(){
        ref.current.getContext("2d").setTransform(1,0,0,1,-505,-386);
        cancelAnimationFrame(frame);
        if(document.hidden)return;
        draw(.5);
        if(!reduced.matches)frame=requestAnimationFrame(tick);
      }
      document.addEventListener("visibilitychange",resume);
      reduced.addEventListener("change",resume);
      resume();
      return ()=>{
        cancelAnimationFrame(frame);
        document.removeEventListener("visibilitychange",resume);
        reduced.removeEventListener("change",resume);
      };
    },[family]);
    return React.createElement("div",{style,"aria-hidden":true},
      React.createElement("canvas",{ref,width:380,height:280,style:{position:"absolute",
        left:-189*.294,top:-197*.294,width:380*.294,height:280*.294,maxWidth:"none"}}));
  }
  return {tile,plots,name,milestones,stageFor,dayCount,growth,prop,dress,border,paint,Effects};
})();
