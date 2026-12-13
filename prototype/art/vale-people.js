// Ink-and-cel townspeople. Keep the same costume and silhouette in the world, portraits and guide.
const Person = (() => {
  const h = React.createElement;
  const ink = "#37313b", shadow = "#41374f", sun = "#ffe6b3";
  const group = (props, ...parts) => h("g", props, ...parts);
  const shape = (d, fill, edge = true) => h("path", { d, fill, stroke: edge ? ink : "none", strokeWidth: .95, strokeLinejoin: "round" });
  const line = (d, color, width = 1) => h("path", { d, fill: "none", stroke: color, strokeWidth: width, strokeLinecap: "round", strokeLinejoin: "round" });
  const tone = (d, color = shadow, opacity = .24) => h("path", { d, fill: color, opacity });
  const motion = (name, origin, ...parts) => group({ className: name, style: { transformOrigin: origin } }, ...parts);

  function leg(L, far, side) {
    const x = side ? (far ? 21 : 24) : (far ? 18 : 26);
    return motion(side ? (far ? "hq-sl-b" : "hq-sl-a") : (far ? "hq-fl-a" : "hq-fl-b"), x+"px 36px",
      group({ transform: "translate("+x+" 35)" },
        shape("M-3 -2 Q0 -3 3 -1 L2.2 7.4 1.1 15.3 -2.6 15.3 -3.1 8.2Z", L.pants),
        tone("M.6 -1 3 -1 2.2 7.4 1.1 15.2 -.7 15.2 .2 7.8 -1.3 6.1Z"),
        line("M-2.1 1 -1.7 5.6", "#f6d7b2", .55),
        shape("M-2.9 13.9 1.6 14 1.8 16.5 4 17.7 Q5.4 19.2 3.4 19.5 L-3 19.4 Q-4 17.8 -2.9 13.9Z", L.shoes),
        line("M-2.6 18.6 Q.8 19 3.7 18.7", L.soles || "#b9ab96", .8),
        far && tone("M-3 -1 3 -1 1.3 14.3 1.8 16.5 4 17.8 3.8 19 -3 19Z", shadow, .24)));
  }
  function arm(L, far, side) {
    const x = side ? (far ? 22 : 20) : far ? 28.3 : 15.5;
    const outward = !side && far ? -1 : 1;
    if (L.mantle && !far) return motion(side?"hq-sa-a":"hq-fa-a",x+"px 24px",
      group({transform:"translate("+x+" 24)"},shape("M-2 0Q0-2 2 0l1 5-2 2-3-1Z",L.coat),
        line("M-1 1l3 .5",L.stripe,.85),group({className:"warden-forearm",style:{transformOrigin:"0px 5.5px"}},
          shape("M-1.7 5.2l3.4-.1.8 5.6-3.5.6Z",L.coat),line("M-.9 9.6l3-.4",L.stripe,.85),
          shape("M-.8 10.5l3.2-.5.9 2.5-.9 3.3-.9-1.5-1.3.6-1-2.1Z",L.gloves))));
    return motion(side ? (far ? "hq-sa-b" : "hq-sa-a") : (far ? "hq-fa-b" : "hq-fa-a"), x+"px 24px",
      group({transform:"translate("+x+" 24) scale("+outward+" 1)"},
        shape("M-.7 3 2.2 3 .8 8.4 1.1 11 Q1 12.8 -.6 13.6 L-2 13 -2.7 11.6 -2.1 8.1Z", L.gloves || L.skin),
        shape(L.coat ? "M-.8 -1 Q1.1 -1.9 2.8 .3 L1.3 6.4 .7 10 -2.7 9.5 -2.3 5.5Z" : "M-.8 -1 Q1.1 -1.9 2.8 .3 L1.9 5.2 -2.3 4.4Z", L.coat || L.shirt),
        line(L.coat ? "M-2.2 8.4 .4 8.9" : "M-1.9 3.5 1.6 4.1", L.stripe || "#f0d7a8", .8),
        far && tone("M0 -1 2.8 .3 1.3 6.4 .8 10.5 1 12.2 -.4 13.5 -2 13 -1.3 5Z")));
  }
  function head(L, side, back) {
    const long = L.style === "long", bald = L.style === "bald";
    const face = side ? "M15.8 11 Q16 5.8 22.7 5.6 Q28 5.8 28.6 11 L28.6 13.2 30.4 15.3 28.6 16.1 28.1 18.5 24.7 20.1 19.9 18.8 17.1 16.6Z" :
      "M15.5 11.3 Q15.6 5.2 22.3 5.1 Q28.9 5.3 29 11.5 L28.3 16.6 25.1 19.1 22.6 20.1 19.2 18.9 16.9 16.9Z";
    const crop = side ? "M15 13.4 14.8 9.2 Q15.2 4.7 20 4.1 Q26.8 2.5 29.5 8.4 L26 8.3 24.2 10.8 20.9 10 19.6 14.6 18.3 13.7 17.2 16.6Z" :
      "M14.8 13.4 14.5 9.8 Q14.8 4.6 20.8 4 Q26.6 2.3 29.9 8 L29 13.6 27.1 12.2 26.8 9.3 23 10.5 23.7 8.6 17.8 11.1 17.8 14.5Z";
    const backHair = long ? "M15 8.2 Q16 3.5 22 3.7 Q28.6 3.2 29.6 9.3 L30 18.3 32 26 26.2 24.2 25.6 26.6 17.2 25.8 13 27.1 14.6 19.3Z" :
      "M14.7 9.4 Q15 3.9 21.4 4 Q28.5 3.1 29.6 9.9 L28.7 16.5 25.9 18.3 24.2 17.7 22.8 19.2 19 17.8 17.8 18.6 15 15.3Z";
    return group(null,
      shape(face,L.skin),
      !back && tone(side ? "M16 11.5 19.8 12.6 21 16.9 24.4 18.4 28.1 17.6 27.9 18.7 24.7 20.1 19.9 18.8 17.1 16.6Z" : "M16 12 18.8 12 18.9 16.6 22.7 18.8 26.9 17.7 24.8 19.4 22.7 20.1 18.9 18.8 16.8 16.9Z","#92594e",.36),
      (back && !bald) ? shape(backHair,L.hair) : !bald && shape(crop,L.hair),
      !bald && !L.cap && !L.hat && tone("M16 8.3 Q17.7 4.9 23.8 4.6 L21.9 5.5 23 5.5 18.3 7.9Z",sun,.36),
      L.style === "spiky" && !L.cap && shape("M14.7 10.3 12 8.3 15.6 8.5 14.1 4.8 18.5 5.4 18.3 2.8 21.8 4.2 24.3 2.2 25.4 4.8 28 4.5 29.9 8 25.8 7.5 21 7.3Z",L.hair),
      L.style === "bun" && shape("M15.6 7.8 Q12.4 8.3 12.1 5.4 Q11.6 2.7 14.9 2 Q18.2 1.4 19.1 4.5Z",L.hair),
      bald && shape(back ? "M15 11 17 13.6 Q22 16.9 28.5 12 L28.5 16.4 Q22 21 16 16.9Z" : "M15.4 11 17.3 11.3 17.8 15.6 16.5 15Z",L.hair,false),
      !back && group(null,
        !side && line("M18.6 12.2 21.1 12 M18.9 13.6 21 13.3",ink,.85),
        line(side ? "M25.4 11.6 27.7 11.6 M25.9 13.1 27.6 13" : "M24 11.9 26.8 12.2 M24.1 13.3 26.5 13.6",ink,.9),
        line(side ? "M27.6 14.4 28.5 15.2" : "M22.6 14.3 22 15.8 23 16","#965f50",.65),
        L.beard ? shape("M17.2 15.2 20.4 17 22.8 16.5 25.2 17.1 28.5 15.8 28.1 18.7 23.5 21.2 19 19.4Z",L.beard) :
          line(side ? "M26.2 17.5 28 17.1" : "M21.2 17.5 Q22.9 18.2 24.5 17.2","#884d4f",.65),
        L.glasses && group({fill:"none",stroke:ink,strokeWidth:.8},
          !side && h("rect",{x:17.7,y:12.4,width:4.5,height:3.1,rx:1.15}),
          h("rect",{x:side?25:23.3,y:12.3,width:side?3.2:4.5,height:3.1,rx:1.15}),
          line(side?"M20 12.8 25 13.2":"M22.2 13.4 23.3 13.4",ink,.7))),
      L.cap && group(null,shape("M14.3 10.8 Q14.5 3.6 21.3 3.1 Q28.3 2.5 29.4 9.1 L29.1 10.4Z",L.cap),
        !back && shape(side?"M22.5 9.1 32.4 8.5 33.6 9.8 28.5 11.1 23.6 10.8Z":"M15 10.4 24.7 9 29.9 9.5 28.2 11.2 19.5 11.6Z",L.capFront||L.cap)),
      L.hat && group(null,shape("M15.9 8.8 17.7 3.8 21.8 4.3 26.1 3.1 28 8.2Z",L.hat),shape("M11.7 9.7 Q20.7 7 32.7 8.4 L33.1 10 25.1 11.2 14.9 11.4Z",L.hat)),
      L.band && group(null,shape("M15.3 9.1 Q21 8.4 28.8 8 L29 10 15.4 11Z",L.band,false),shape("M15.5 10 13.8 14 11.3 15.4 12.6 11.5Z",L.band)));
  }
  return function Person({look, dir="down", walking, size=32, cycle=.5, idle, delay=0, portrait=false, coaching, cueSeconds=.85}) {
    if(typeof ValeIso!=="undefined")return h(ValeIso.Person,{look,dir,walking,size,cycle,coaching,cueSeconds,portrait});
    const L={shirt:"#7a9e92",skin:"#d69e78",hair:"#504041",pants:"#465469",shoes:"#393644",style:"short",...look};
    const side=dir==="left"||dir==="right", back=dir==="up";
    return h("svg", {width:size,height:portrait?size:size*1.25,viewBox:portrait?"8 1 29 29":"0 0 44 55","aria-hidden":true,
      className:(L.mantle?"hq-warden ":"")+(walking?"hq-walking":coaching?"hq-coach hq-coach-"+coaching:idle?"hq-idle":""),style:{overflow:portrait?"hidden":"visible","--cyc":cycle+"s","--d":delay+"s","--cue":cueSeconds+"s"}},
      !portrait && h("ellipse",{cx:22,cy:53.6,rx:10.4,ry:2,fill:"#26373b",opacity:.22}),
      group({transform:dir==="left"?"translate(44 0) scale(-1 1)":undefined},group({className:"hq-bob"},
        leg(L,true,side),leg(L,false,side),arm(L,true,side),
        (L.style==="long"||L.style==="ponytail") && shape(L.style==="long"?"M15.6 9.4 Q22 4.4 27.6 9 L28.7 18 31 25.3 23.7 23.6 16.4 26 13.2 25.5 15.1 17Z":"M16.7 7.5 Q12 6.3 11.6 11.7 L9.7 19.5 Q14 18.1 15.8 12.6 L18 10Z",L.hair),
        L.mantle && group(null,
          shape(side?"M16.8 22.8l5.2 1.5-2.1 11.6 1 7.6-5.1-3-4.6 1.1 2.9-11.2Z":"M17 22.5l10.2.3 2.2 11.8 1.2 7.5-6.4-2.4-2.7 3.1-7.2-2.5 1.7-11.2Z",L.mantle),
          line(side?"M13.5 38.5l2.8-.8 2.4 1.7":"M16.8 37.5l4.8 2.1 2.8-3 3.6 1.7",L.stripe,.75)),
        L.pack && side && shape("M13.3 23.1 16.1 23.6 15.5 34 11.6 33.3 11.1 26Z",L.pack),
        shape(side?"M18.3 21.3 23.6 20.9 26.9 23.5 27.5 27.3 26 31.8 27 36.9 16.5 37.1 17.6 30.1 16.2 24Z":"M16.1 22.3 20 20.6 24.2 20.8 28.8 22.7 30 25.3 27.4 28.1 26.9 32 28.6 37 16.4 37.5 16.7 32.5 15.2 28.4 13.7 25.2Z",L.coat||L.shirt),
        L.coat && !back && shape(side?"M24 21.6 26.4 24.2 25.2 34.6 23.8 35.1Z":"M20.1 21.3 24.6 21.9 23.5 35.3 20.8 35.6Z",L.shirt,false),
        !back && shape("M19.6 20.7 23.9 20.4 24.7 22 22.6 24.4 19.6 22.4Z",L.skin),
        !back && line("M16.6 22.8 19.7 22.1 21.9 24.8 24.5 22.6",L.stripe||"#eee0bf",1.15),
        tone("M25.7 25.2 28.1 24.6 26.7 32.5 28.1 36.4 17.2 36.9 17.1 35.2 23.8 34.1Z"),
        !back && !side && line("M24.4 28.8 26.8 28.5",L.stripe||sun,.8),
        L.pack && back && shape("M17.3 24 Q21.4 21.8 26.4 23.4 L27.3 32.9 24.6 35.4 17.1 34.8 15.9 32.8Z",L.pack),
        L.mantle && group(null,shape("M16.4 22l5.2-1.6 6.1 1.6 2.2 4.5-5.8-1.7-2.2 2.7-6.8-2Z",L.mantle),
          line("M16.7 24.5l5.1 1.4 2-2.1 4.2 1.1",L.stripe,.8),
          !back && shape("M22 22.5l1.5 1.7-1.5 2-1.4-1.9Z","#ecd28e")),
        arm(L,false,side),head(L,side,back))));
  };
})();
