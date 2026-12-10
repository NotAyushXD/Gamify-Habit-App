/* The same ink-and-cel attack layer is used in the meadow and the battle arenas.
   Coordinates are in the caller's world or screen space, from attacker to target. */
const WildMoves = (() => {
  const moves = new Set(["Rock Fist", "Sand Flurry", "Sleepy Spores", "Cheek Spark"]);
  const clamp = n => Math.min(1, Math.max(0, n));
  function line(c, points, color, width) {
    c.beginPath();
    points.forEach(([x,y], i) => i ? c.lineTo(x,y) : c.moveTo(x,y));
    c.lineJoin = c.lineCap = "round"; c.strokeStyle = color; c.lineWidth = width; c.stroke();
  }
  function draw(c, move, length, progress) {
    if (move === "Cheek Spark") {
      const reach = clamp(progress * 1.18), points = [[0,0]];
      for (let i = 1; i <= 11; i++) points.push([length * reach * i/11, i === 11 ? 0 : (i%2 ? 1 : -1) * (3 + 4*Math.sin(i*2 + Math.floor(progress*9)))]);
      for (const [width,color] of [[4.2,"#967448"],[2.9,"#ffd365"],[1.2,"#fff9c5"]]) line(c,points,color,width);
      for (const i of [4,7]) { const [x,y] = points[i]; line(c,[[x,y],[x+4,y-7],[x+9,y-5],[x+14,y-11]],"#ffe592",1.5); }
      return;
    }
    const sand = move === "Sand Flurry", rock = move === "Rock Fist";
    const count = rock ? 15 : sand ? 43 : 31;
    const colors = rock || sand ? ["#997958","#cba673","#f2daa3","#ddc293"] : ["#c3c87b","#dfba79","#f8dfaa"];
    for (let i = 0; i < count; i++) {
      const lag = (i%8)*.024, u = (progress-lag)/(1-lag);
      if (u <= 0 || u >= 1) continue;
      const arc = Math.sin(Math.PI*u), angle = i*2.39996;
      const x = length*u + Math.cos(angle+u*4)*arc*(rock ? 3 : 8);
      const y = rock ? 7+Math.sin(angle)*6*arc : Math.sin(angle+u*5)*arc*(sand ? 9 : 14) - arc*(sand ? 7 : 16);
      const radius = .9+(i%4)*.45;
      c.fillStyle = colors[i%colors.length];
      if (sand || rock) {
        c.save(); c.translate(x,y); c.rotate(angle+u*4); c.fillRect(-radius,-radius*.5,radius*2,radius); c.restore();
      } else {
        c.beginPath(); c.arc(x,y,radius,0,2*Math.PI); c.fill(); c.strokeStyle="#728153"; c.lineWidth=.55; c.stroke();
      }
    }
    if (rock || sand) for (let i=0;i<3;i++) {
      const u=clamp(progress*1.2-i*.07), x=length*u, y=(i-1)*3;
      if (u>0 && u<1) line(c,[[x-12,y+2],[x-6,y],[x,y-1]],rock?"#f5e3ba":"#f6e9bd",1.2);
    }
  }
  // Timings are pose times in the approved meadow sequence. The live battle clock
  // maps release and contact to its own wind-up and flight duration.
  const sequences = {
    "Fox Fire":     {height:51,   ratio:.45, release:1.97, hit:2.62, draw:foxFire},
    "Dizzy Splash": {height:57.5, ratio:.42, release:2.00, hit:2.62, draw:dizzySplash},
    "String Shot":  {height:50,   ratio:.38, release:2.00, hit:2.48, draw:stringShot},
    "Drill Peck":   {height:56,   ratio:.41, release:1.95, hit:2.51, draw:drillPeck, contact:.74},
    "Spiral Spike": {height:48.5, ratio:.40, release:2.02, hit:2.56, draw:spiralSpike, contact:.38},
    "Horn Chill":   {height:49.5, ratio:.43, release:2.20, hit:2.62, draw:hornChill},
  };
  function approach(move,from,to) {
    const tip=sequences[move]?.contact;
    if (!tip && move!=="Rock Fist") return null;
    const dx=to.x-from.x, dy=to.y-from.y;
    if (!tip) return {x:dx*.84,y:dy*.84};
    return {x:dx-Math.sign(dx)*Math.min(Math.abs(dx),(from.height||28)*tip),y:dy};
  }
  const tau=2*Math.PI;
  const lerp=(a,b,t)=>a+(b-a)*t;
  const smooth=(a,b,t)=>{const k=clamp((t-a)/(b-a));return k*k*(3-2*k)};
  const envelope=(a,b,c,d,t)=>smooth(a,b,t)*(1-smooth(c,d,t));
  const travel=(t,start,duration)=>clamp((t-start)/duration);
  const paths=new Map();
  function path(c,d,fill,edge="#342f40",width=1.7){
    let p=paths.get(d);if(!p){p=new Path2D(d);paths.set(d,p)}
    if(fill){c.fillStyle=fill;c.fill(p)}
    if(edge){c.strokeStyle=edge;c.lineWidth=width;c.lineJoin='round';c.lineCap='round';c.stroke(p)}
  }
  function group(c,x,y,angle,draw,sx=1,sy=1){
    c.save();c.translate(x,y);c.rotate(angle);c.scale(sx,sy);draw();c.restore()
  }
  function el(c,x,y,rx,ry,color,angle=0){
    c.beginPath();c.ellipse(x,y,rx,ry,angle,0,tau);c.fillStyle=color;c.fill()
  }
  function tailPose(i,a){
    return {x:-12+i*.5, y:-15+2*a.prep, angle:-1.39+i*.32+(i-2)*a.prep*.085+.035*Math.sin(a.time*3+i)-a.strike*.18,
      scale:[.87,1,.98,.91,.82][i]}
  }
  function tailTip(i,a){
    const t=tailPose(i,a),x=-7*t.scale,y=-32*t.scale;
    return [t.x+x*Math.cos(t.angle)-y*Math.sin(t.angle),t.y+x*Math.sin(t.angle)+y*Math.cos(t.angle)]
  }
  function fleck(c,x,y,a,s,col){group(c,x,y,a,()=>path(c,'M-3 0 -1 -1.8 3 -1 2 1.5 -2 2Z',col,null),s,s)}
  function strokeCurve(c,x,y,mx,my,ex,ey,col,w){c.beginPath();c.moveTo(x,y);c.quadraticCurveTo(mx,my,ex,ey);c.strokeStyle=col;c.lineWidth=w;c.lineCap='round';c.stroke()}
  function anchor(p,x,y){
    const xx=-x*p.scale,yy=y*p.scale*p.flatten;
    return {x:p.x+xx*Math.cos(p.angle)-yy*Math.sin(p.angle),y:p.y+xx*Math.sin(p.angle)+yy*Math.cos(p.angle)}
  }
  function ember(c,x,y,angle,s){
    group(c,x,y,angle,()=>{
      path(c,'M-10 1 Q-6 0 -9 -6 L-2 -3 -4 -11 Q2 -8 5 -4 Q12 0 6 6 Q-1 11 -6 4Z','#ee8550','#ac5646',.95);
      path(c,'M-4 2 Q0 2 -1 -4 Q3 -3 5 1 Q7 4 3 6 Q-1 7 -4 2Z','#ffdfa0',null)
    },s,s)
  }

  // Preserve screen-up for foam, silk and ice even across a steeply angled shot.
  function meadowSequence(move,from,to) {
    const seq=sequences[move], hitTime=seq.hit, unit=(from.height||28)/(125*seq.ratio);
    const facing=to.x>from.x?-1:1, target={x:(to.x-from.x)*facing/unit,y:(to.y-from.y)/unit};
    const scale=125*seq.ratio/seq.height, ground=125*seq.ratio*.53;
    const reach=approach(move,from,to);
    function poseAt(t) {
      const prep=envelope(1.12,1.82,1.96,2.32,t), strike=envelope(1.91,2.22,hitTime+.07,3.12,t);
      const roll=travel(t,seq.release,hitTime-seq.release), recover=smooth(hitTime,3.22,t);
      const extension=Math.sin(roll*Math.PI/2)*(1-recover);
      const dive=move==="Drill Peck", air=dive?(12*prep+10*Math.sin(roll*Math.PI)):0;
      const x=reach?reach.x*facing/unit*extension:0;
      const y=ground+(reach?reach.y/unit*extension:0);
      return {x,y:y-air,ground:y,scale,angle:dive?-.18*Math.sin(roll*Math.PI):move==="Horn Chill"?-.19*strike:0,
        flatten:dive?1-.42*Math.sin(roll*tau)**2:1,a:{prep,strike,time:t}};
    }
    return (c,progress)=>{
      const t=progress<0?lerp(1.12,seq.release,clamp(1+progress)):lerp(seq.release,hitTime,progress);
      c.scale(unit*facing,unit);
      seq.draw(c,t,poseAt(t),target,hitTime,poseAt);
    };
  }
  function foxFire(c,t,p,target,hitTime,poseAt){
    for(let i=0;i<5;i++){
      const launch=1.97+i*.065,arrival=hitTime+i*.046;
      if(t<1.36+i*.054||t>arrival+.10)continue;
      if(t<launch){
        const src=anchor(p,...tailTip(i,p.a));const size=smooth(1.36+i*.054,launch,t);
        ember(c,src.x,src.y,-1.2+.15*i,.21+.38*size);continue
      }
      const originPose=poseAt(launch),src=anchor(originPose,...tailTip(i,originPose.a));
      const aim={x:target.x+(i%2?4:-2),y:target.y+(i-2)*2.2};
      const point=u=>({x:lerp(src.x,aim.x,u)+19*(1-u)*Math.sin(Math.PI*2*u+i*.47)*Math.sin(Math.PI*u),
        y:lerp(src.y,aim.y,u)-(9+i*6)*Math.sin(Math.PI*u)+Math.sin(9*u+i)*11*Math.sin(Math.PI*u)});
      const u=travel(t,launch,arrival-launch),q=point(u),prev=point(Math.max(0,u-.012));
      c.save();c.globalAlpha=1-smooth(arrival,arrival+.10,t);
      const tail=[];for(let n=0;n<=6;n++){const pt=point(Math.max(0,u-.15+n*.025));tail.push([pt.x,pt.y])}
      line(c,tail,'#eaa46b',2.1);
      el(c,q.x,q.y,8.2,6.4,'#ffd47d39');ember(c,q.x,q.y,Math.atan2(q.y-prev.y,q.x-prev.x),.67+.08*Math.sin(i+u*5));c.restore()
    }
  }
  function dizzySplash(c,t,p,target,hitTime,poseAt){
    const launch=2.0,hit=hitTime;if(t<launch||t>hit+.36)return;
    const start=anchor(poseAt(launch),18,-22),u=travel(t,launch,hit-launch),arc=Math.sin(u*Math.PI);
    const x=lerp(start.x,target.x,u),y=lerp(start.y+10,target.y+16,u)+3*Math.sin(u*12);
    const swell=.18+.86*smooth(0,.39,u),fade=1-smooth(hit,hit+.34,t);
    c.save();c.globalAlpha=fade;
    group(c,x,y,Math.sin(u*12)*.10,()=>{
      path(c,'M-10 5 Q-8 0 -13 -6 Q-20 -18 -9 -23 Q0 -27 6 -19 Q-1 -21 -3 -15 Q-4 -7 5 -8 Q14 -10 18 -3 Q23 3 31 0 Q26 11 12 10 Q1 14 -10 5Z','#79c7d4','#437e97',1.4);
      path(c,'M-12 -11 Q-16 -21 -8 -23 Q0 -26 5 -20 Q-4 -23 -6 -15 Q-10 -6 -3 -2 Q7 3 13 -4 Q18 -3 20 0 Q12 2 8 7 Q-3 9 -9 2Z','#c0edec',null);
      path(c,'M-12 -17 Q-9 -24 -4 -22 M15 6 q5 1 9 -1',null,'#f3fbeb',1.5);
    },swell*(1+.12*Math.sin(u*9)),swell);
    for(let i=0;i<10;i++){const behind=(i+1)*4.1,py=y-5-arc*(4+i%4*3)-Math.abs(Math.sin(u*8+i))*4;el(c,x+behind*swell,py,1.2+i%3*.43,1.75+i%3*.55,i%2?'#c3efed':'#5694ab',.42)}
    c.restore()
  }
  function stringShot(c,t,p,target,hitTime,poseAt){
    const launch=2.0,hit=hitTime;if(t<launch||t>3.23)return;
    const mouth=anchor(p,25+3.6*p.a.strike,-15),length=smooth(launch,hit,t),slack=1-smooth(hit,2.65,t);
    const x=lerp(mouth.x,target.x,length),y=lerp(mouth.y,target.y,length);
    c.save();c.globalAlpha=1-smooth(2.78,3.23,t);
    for(const n of [-1,1]){
      const pts=[];for(let i=0;i<=32;i++){const f=i/32;pts.push([lerp(mouth.x,x,f),lerp(mouth.y,y,f)+Math.sin(f*Math.PI)*(4+n*2+slack*6*Math.sin(f*15-t*7))*length])}
      line(c,pts,'#838778',2.55);line(c,pts,n<0?'#efe7c7':'#fff5dc',1.45)
    }
    const winding=travel(t,hit,.19);
    if(winding>0){
      const pts=[];for(let k=0;k<=36;k++){const f=k/36*winding,angle=f*2.05*tau;pts.push([target.x-6+12*Math.cos(angle),target.y-8+15*f+4.4*Math.sin(angle)])}
      line(c,pts,'#8c8b78',2.4);line(c,pts,'#fff2d6',1.3)
    }c.restore()
  }
  function drillPeck(c,t,p){
    if(t<2.03||t>2.72)return;const u=travel(t,2.03,.48);
    c.save();c.globalAlpha=envelope(2.03,2.20,2.54,2.72,t);
    for(let i=0;i<3;i++){
      const x=p.x+16+i*9,y=p.y-19-i*1.4;
      strokeCurve(c,x+27,y-5,x+13,y-4,x-3,y+2,'#f0debc',1.35)
    }
    const beak=anchor(p,38,-30),pts=[];
    for(let i=0;i<24;i++){const f=i/23;pts.push([beak.x+f*27,beak.y-2.4*f+Math.sin(f*9+u*9)*(2+f*4)])}
    line(c,pts,'#f9eac6',1.5);c.restore()
  }
  function spiralSpike(c,t,p,target,hitTime,poseAt){
    const start=2.05,hit=hitTime;if(t<start||t>hit+.47)return;
    c.save();c.globalAlpha=envelope(start,start+.12,hit+.06,hit+.47,t);
    for(let i=0;i<12;i++){
      const age=(t-start)-(i%6)*.045;if(age<0||age>.68)continue;
      const point=poseAt(Math.max(start,t-.045*(1+i%6)));
      const dx=(i+1)*2.1,dy=Math.abs(Math.sin(age*7+i))*Math.min(10,age*19);
      fleck(c,point.x+dx,point.ground-dy,age*3+i,.44+i%3*.2,['#bc986b','#ddc596','#a28566'][i%3])
    }
    const shell=anchor(p,-5,-22);
    strokeCurve(c,shell.x+10,shell.y-16,shell.x+25,shell.y-10,shell.x+21,shell.y+3,'#faedce',1.35);
    c.restore()
  }
  function hornChill(c,t,p,target,hitTime,poseAt){
    const start=2.20,hit=hitTime;if(t<start||t>3.28)return;
    const q=poseAt(2.22),dip=-q.a.prep*.28+q.a.strike*1.20;
    const source=anchor(q,12+10*Math.cos(dip)+29*Math.sin(dip),-15+8*q.a.strike+10*Math.sin(dip)-29*Math.cos(dip));
    const progress=travel(t,start,hit-start),point=f=>({x:lerp(source.x,target.x,f),y:lerp(source.y,target.y+20,f)+3.8*Math.sin(11*f)});
    c.save();c.globalAlpha=1-smooth(2.76,3.28,t);
    const pts=[];for(let i=0;i<=24;i++){const q=point(i/24*progress);pts.push([q.x,q.y])}
    line(c,pts,'#88bac3',2.6);line(c,pts,'#e8f6ef',1.2);
    for(let i=0;i<12;i++){
      const f=i/11,delay=start+(hit-start)*f,grow=smooth(delay,delay+.13,t);if(!grow)continue;
      const q=point(f),h=(8+6.4*Math.abs(Math.cos(i*2.3))+(i===11?8:0))*grow,side=i%2?1:-1;
      if(i%3===2){
        group(c,q.x+1.5,q.y,side*-.52,()=>{
          path(c,'M-1.8 0 -2.4 -4 -.7 -10 2 -6 1.5 -1Z','#aed7e2','#74a6b5',.75);
        },h/15,h/15);
      }
      group(c,q.x,q.y,side*.32,()=>{
        path(c,'M-2.2 0 -2.8 -4 -.5 -13 2.8 -5 1.9 0Z','#ceeaf0','#75a9ba',1.0);
        path(c,'M-.5 -12 .4 -3 1.9 -.5 -1 -.5Z','#f6fff7',null);
      },h/12,h/12);
      if(i%3===0)line(c,[[q.x,q.y],[q.x-3.5,q.y-4*grow],[q.x-6,q.y-3.1*grow]],'#f1fbef',1.15)
    }c.restore()
  }
  function Effect({move, from, to, flight = .48, delay = 0, miss = false}) {
    const ref = React.useRef(null);
    const tx=to.x, ty=to.y-(miss ? 17 : 0), pad=Math.ceil(Math.max(34,(from.height||0)*1.35));
    const left=Math.min(from.x,tx)-pad, top=Math.min(from.y,ty)-pad;
    const width=Math.ceil(Math.abs(tx-from.x)+2*pad), height=Math.ceil(Math.abs(ty-from.y)+2*pad);
    React.useLayoutEffect(() => {
      const canvas=ref.current, c=canvas.getContext("2d"), d=Math.min(2,devicePixelRatio || 1);
      canvas.width=Math.ceil(width*d); canvas.height=Math.ceil(height*d);
      const dx=tx-from.x, dy=ty-from.y, length=Math.hypot(dx,dy);
      const sequence=sequences[move] && meadowSequence(move,from,{x:tx,y:ty});
      const end=sequence ? 1 + .76/(sequences[move].hit-sequences[move].release) : 1.2;
      const start=performance.now()+delay*1000;
      let request;
      const still=matchMedia("(prefers-reduced-motion: reduce)").matches;
      const paint = now => {
        const p=(now-start)/(flight*1000);
        c.setTransform(d,0,0,d,0,0); c.clearRect(0,0,width,height);
        if ((p>=0 || sequence && delay>0 && !still) && p<end) {
          c.translate(from.x-left,from.y-top);
          if (sequence) {
            const progress=p<0 ? p*flight/delay : p;
            sequence(c,still ? .68 : progress);
          } else {
            c.rotate(Math.atan2(dy,dx));
            c.globalAlpha=still ? .65 : clamp((1.2-p)/.2);
            draw(c,move,length,still ? .65 : clamp(p));
          }
          c.globalAlpha=1;
        }
        if (p<end) request=requestAnimationFrame(paint);
      };
      request=requestAnimationFrame(paint);
      return () => cancelAnimationFrame(request);
    },[move,from.x,from.y,from.height,tx,ty,flight,delay,width,height]);
    return React.createElement("canvas",{ref,"aria-hidden":true,"data-signature":move,
      style:{position:"absolute",left,top,width,height,pointerEvents:"none"}});
  }
  return {has: move => moves.has(move) || !!sequences[move], approach, Effect};
})();
