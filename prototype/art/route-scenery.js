// Paint Willowby's static artwork into viewport-sized surfaces. Live actors stay
// between them in depth order and keep their original animation and input nodes.
const RouteScenery = (() => {
  const {createElement:h, useRef, useState, useLayoutEffect} = React;
  const atlasUrl = (kind, open) => 'art/willowby/'+kind+(open?'-open':'')+'.webp';
  function readProps(root) {
    return Array.from(root.querySelectorAll('[data-mesh]'), el => {
      const foot = ValeIso.project(+el.dataset.footX, +el.dataset.footY);
      const [dx,dy,w,h] = el.dataset.meshBounds.split(',').map(Number);
      return {el, img:el.firstElementChild, x:foot.x+dx, y:foot.y+dy, w,h, foot,
        depth:+el.style.zIndex, label:el.querySelector('.iso-landmark-label')?.textContent};
    }).sort((a,b)=>a.depth-b.depth);
  }
  function paintLabel(ctx, text, x, y, zoom) {
    ctx.font='600 '+(8*zoom)+'px system-ui,sans-serif';
    const width=ctx.measureText(text).width+10*zoom, height=13.6*zoom;
    ctx.fillStyle='#32483fe8';ctx.beginPath();
    if(ctx.roundRect)ctx.roundRect(x-width/2,y-height,width,height,3*zoom);
    else ctx.rect(x-width/2,y-height,width,height);
    ctx.fill();
    ctx.fillStyle='#fff7de';ctx.textAlign='center';ctx.textBaseline='middle';
    ctx.fillText(text,x,y-height/2);
  }
  function World({map, worldRef, width,height, view, matrix, glide, gateOpen, night, children}) {
    const planes=useRef([]), animation=useRef(0);
    const [scene,setScene]=useState(null);
    const enabled=map.id==='willowby';
    const floor=atlasUrl(night?'night':'day',gateOpen);
    const active=enabled && scene?.floor===floor;
    const items=React.Children.toArray(children);
    const [ground,landscape,...sprites]=items;
    const style={width,height,transformOrigin:'0 0',transform:matrix,transition:glide};
    const live=sprites.map(child=>({child, depth:child.props.style?.zIndex ??
      (child.props.className==='route-destination'?1:90)}));
    const depths=[...new Set(live.map(s=>s.depth))].sort((a,b)=>a-b);
    useLayoutEffect(()=>{
      if(!enabled)return;
      let cancelled=false;
      const groundImage=new Image();groundImage.src=floor;
      const props=readProps(worldRef.current);
      Promise.all([groundImage.decode(),...Array.from(new Set(props.map(p=>p.img)),img=>img.decode())])
        .then(()=>{if(!cancelled)setScene({floor,groundImage,props})}).catch(()=>{});
      return ()=>{cancelled=true};
    },[enabled,floor,map]);
    const draw=()=>{
      if(!active || !worldRef.current)return;
      const cm=new DOMMatrixReadOnly(getComputedStyle(worldRef.current).transform);
      const zoom=Math.hypot(cm.a,cm.c), ratio=Math.min(2,devicePixelRatio||1);
      const {w,h}=view, bw=Math.round(w*ratio), bh=Math.round(h*ratio);
      const layers=[];
      const layer=i=>{
        if(layers[i])return layers[i];
        const canvas=planes.current[i];
        if(canvas.width!==bw || canvas.height!==bh){canvas.width=bw;canvas.height=bh;}
        const ctx=canvas.getContext('2d');
        ctx.setTransform(1,0,0,1,0,0);ctx.clearRect(0,0,bw,bh);
        ctx.setTransform(ratio,0,0,ratio,0,0);
        layers[i]=ctx;return ctx;
      };
      const base=layer(0);
      base.save();base.transform(cm.a,cm.b,cm.c,cm.d,cm.e,cm.f);
      base.drawImage(scene.groundImage,0,0,width,height);base.restore();
      let band=0;
      for(const p of scene.props){
        while(band<depths.length && depths[band]<p.depth)band++;
        const x=cm.e+p.x*zoom,y=cm.f+p.y*zoom,pw=p.w*zoom,ph=p.h*zoom;
        if(x+pw<0 || x>w || y+ph<0 || y-(p.label?22*zoom:0)>h)continue;
        const ctx=layer(band);
        // clearSight eases occluding roofs and trees. Sample that transition only
        // while the painted alpha is catching up with its new target.
        const targetAlpha=Number(p.el.style.opacity||1);
        if((p.alpha??1)!==targetAlpha || p.el.style.opacity!==p.lastOpacity){
          p.alpha=Number(getComputedStyle(p.el).opacity);
          p.lastOpacity=p.el.style.opacity;
        }
        ctx.globalAlpha=p.alpha??1;
        if(p.el.dataset.grassTile && p.img.getAnimations().length){
          const t=new DOMMatrixReadOnly(getComputedStyle(p.img).transform);
          ctx.save();ctx.translate(x+pw/2,y+ph/2);ctx.transform(t.a,t.b,t.c,t.d,0,0);
          ctx.drawImage(p.img,-pw/2,-ph/2,pw,ph);ctx.restore();
        }else ctx.drawImage(p.img,x,y,pw,ph);
        if(p.label)paintLabel(ctx,p.label,cm.e+p.foot.x*zoom,y-6*zoom,zoom);
        ctx.globalAlpha=1;
      }
      planes.current.forEach((canvas,i)=>{
        if(canvas && !layers[i] && canvas.width!==1){canvas.width=1;canvas.height=1;}
      });
    };
    // Use the browser's interpolated camera, including an interrupted/reversed step.
    // Stop painting when the camera and the brief foliage animation have settled.
    const latest=useRef(draw);latest.current=draw;
    useLayoutEffect(()=>{
      if(!active)return;
      const end=performance.now()+Math.max(400,(parseFloat(glide.split(' ')[1])||0)*1000+40);
      const tick=now=>{latest.current();if(now<end)animation.current=requestAnimationFrame(tick)};
      tick(performance.now());
      return ()=>cancelAnimationFrame(animation.current);
    },[active,scene,matrix,glide,view.w,view.h,depths.join(',')]);
    return h(React.Fragment,null,
      h('div',{'data-iso-world':map.id,ref:worldRef,className:'absolute left-0 top-0',
        style:{...style,opacity:active?0:undefined}},!active && ground,landscape,!active && sprites),
      active && depths.concat(Infinity).map((next,i)=>h('canvas',{key:'plane'+i,
        ref:el=>{planes.current[i]=el},'aria-hidden':true,'data-route-plane':i,
        style:{position:'absolute',inset:0,width:'100%',height:'100%',pointerEvents:'none',
          zIndex:i===0?0:2*depths[i-1]+1}})),
      active && live.map(({child,depth})=>h('div',{key:child.key,className:'absolute left-0 top-0',
        style:{...style,zIndex:2*depth,pointerEvents:'none'}},child)));
  }
  return {World,atlasUrl};
})();
