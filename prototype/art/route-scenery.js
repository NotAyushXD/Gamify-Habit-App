// Paint Willowby's static artwork into viewport-sized surfaces. Live actors stay
// between them in depth order and keep their original animation and input nodes.
const RouteScenery = (() => {
  const {createElement:h, useRef, useState, useLayoutEffect} = React;
  const atlasUrl = (kind, open) => 'art/willowby/'+kind+(open?'-open':'')+'.webp';
  function whenIdle(work) {
    if(window.requestIdleCallback){
      const id=requestIdleCallback(work,{timeout:700});
      return ()=>cancelIdleCallback(id);
    }
    const timer=setTimeout(work,80);
    return ()=>clearTimeout(timer);
  }
  // Keep a single prepared floor per route. The battle borrows it only after
  // the correct gate and time-of-day image has decoded. Early entries can
  // still use the ordinary image/load fallback.
  function paintFloor(canvas,image) {
    if(!image.naturalWidth)return false;
    canvas.width=image.naturalWidth;
    canvas.height=image.naturalHeight;
    const ctx=canvas.getContext("2d",{alpha:false});
    if(!ctx || ctx.isContextLost?.())return false;
    ctx.drawImage(image,0,0);
    return true;
  }
  function readProps(root) {
    return Array.from(root.querySelectorAll('[data-mesh]'), el => {
      const foot = ValeIso.project(+el.dataset.footX, +el.dataset.footY);
      const [dx,dy,w,h] = el.dataset.meshBounds.split(',').map(Number);
      return {el,img:el.firstElementChild,mapX:+el.dataset.footX,mapY:+el.dataset.footY,
        grass:el.dataset.mesh==="grass-clump",scale:w/parseFloat(el.firstElementChild.style.width),
        x:foot.x+dx,y:foot.y+dy,w,h,foot,
        depth:+el.style.zIndex, labelNode:el.querySelector('.iso-landmark-label'),label:el.querySelector('.iso-landmark-label')?.textContent};
    }).sort((a,b)=>a.depth-b.depth);
  }
  function grassScale(arena,x,y) {
    const a=arena.trainer,b=arena.rival||arena.foe,dx=b.x-a.x,dy=b.y-a.y;
    const t=Math.max(0,Math.min(1,((x-a.x)*dx+(y-a.y)*dy)/(dx*dx+dy*dy||1)));
    const distance=Math.hypot(x-a.x-dx*t,y-a.y-dy*t)/arena.unit;
    return .34+.66*Math.min(1,Math.max(0,distance-.35));
  }
  // Keep the route's decoded images. A second DOM tree for every blade of
  // grass used to force layout and paint on the first and last battle frames.
  // Fighters have their own foreground layer. Only stationary bystanders
  // split the scenery into bands, so they still stand behind nearby props.
  function battleBands(props,arena,spectators) {
    const {left,top,unit}=arena, scale=unit/32;
    const cuts=spectators.map(n=>ValeIso.depth(n.x,n.y)).sort((a,b)=>a-b);
    // Use the nearest depth after each cut. A distant cliff at the end
    // of the band must never lift the whole band above the fighters.
    // Even a band starting offscreen must sit above the ground at z=0.
    const bands=[];
    let i=0;
    for(const p of props){
      const x=left+p.mapX*scale,y=top+p.mapY*scale,z=ValeIso.depth(x,y);
      while(i<cuts.length && cuts[i]<z)i++;
      const band=bands[i] ||= {z:Math.max(1,z),x:Infinity,y:Infinity,right:-Infinity,bottom:-Infinity,items:[]};
      const k=p.grass?grassScale(arena,x,y):1;
      const px=p.foot.x+(p.x-p.foot.x)*k,py=p.foot.y+(p.y-p.foot.y)*k;
      band.x=Math.min(band.x,Math.floor(px));band.y=Math.min(band.y,Math.floor(py));
      band.right=Math.max(band.right,Math.ceil(px+p.w*k));
      band.bottom=Math.max(band.bottom,Math.ceil(py+p.h*k));
      band.items.push([p.img,px,py,p.w*k,p.h*k]);
    }
    return bands.filter(Boolean);
  }
  function BattleProps({props,arena,spectators,fallback}) {
    const [bands]=useState(()=>battleBands(props,arena,spectators));
    const [ratio]=useState(()=>Math.min(2,devicePixelRatio||1));
    const [failed,setFailed]=useState(false);
    const planes=useRef([]);
    useLayoutEffect(()=>{
      if(failed)return;
      const lose=()=>setFailed(true);
      const nodes=planes.current.slice();
      for(const [i,band] of bands.entries()){
        const canvas=nodes[i],ctx=canvas.getContext("2d");
        if(!ctx || ctx.isContextLost?.()){lose();break}
        canvas.addEventListener("contextlost",lose);
        ctx.setTransform(canvas.width/(band.right-band.x),0,0,canvas.height/(band.bottom-band.y),0,0);
        ctx.translate(-band.x,-band.y);
        for(const item of band.items)ctx.drawImage(...item);
      }
      return ()=>nodes.forEach(c=>c.removeEventListener("contextlost",lose));
    },[bands,failed]);
    if(failed)return fallback;
    const transform=ValeIso.upright(arena.left,arena.top)+" scale("+arena.unit/32+")";
    return bands.map(({x,y,right,bottom,z,items},i)=>h("canvas",{
      key:i,ref:c=>{planes.current[i]=c},"data-battle-props":items.length,"aria-hidden":true,
      width:Math.ceil((right-x)*ratio),height:Math.ceil((bottom-y)*ratio),
      style:{position:"absolute",left:0,top:0,width:right-x,height:bottom-y,maxWidth:"none",
        zIndex:z,pointerEvents:"none",transformOrigin:"0 0",transform:transform+" translate("+x+"px,"+y+"px)"}
    }));
  }
  function paintLabel(ctx, text, x, y, zoom, width) {
    const height=13.6*zoom;
    ctx.fillStyle='#32483fe8';ctx.beginPath();
    if(ctx.roundRect)ctx.roundRect(x-width/2,y-height,width,height,3*zoom);
    else ctx.rect(x-width/2,y-height,width,height);
    ctx.fill();
    ctx.fillStyle='#fff7de';ctx.textAlign='center';ctx.textBaseline='middle';
    ctx.fillText(text,x,y-height/2);
  }
  // The live model already has a transparent background. Use that exact
  // silhouette as the stencil, preserving roof tiles, branches and lamp posts
  // right up to the character. Leave a trace of the foreground for depth.
  function reveal(ctx,a) {
    if(!a.model)return;
    ctx.save();
    ctx.globalCompositeOperation="destination-out";
    ctx.globalAlpha=.82;
    ctx.drawImage(a.model,a.x-a.span/2,a.foot-.81*a.span,a.span,a.span);
    ctx.restore();
  }
  // Only the current scene and one neighbour exist. Keep the old camera and
  // actors alive during the blend, then drop them (including their canvases).
  // A waiting scene prepares static artwork and the shopkeeper, never another controller.
  function Layers({children,standby,leaving,nearby,prepared,onFinish}) {
    const last=useRef(null), cover=useRef(null);
    useLayoutEffect(()=>{ if(!leaving && !prepared)last.current=children; },[children,leaving,prepared]);
    useLayoutEffect(()=>{
      if(!leaving)return;
      // A cold WebView may need a paint to upload the new textures. Give it
      // that frame with the previous scene still covering the viewport.
      const el=cover.current;
      let frame=requestAnimationFrame(()=>{
        frame=requestAnimationFrame(()=>{el.dataset.blending="true"});
      });
      return ()=>{cancelAnimationFrame(frame);delete el.dataset.blending};
    },[leaving]);
    function layer(node,mode) {
      if(!node)return null;
      const {map,night}=node.props, live=mode==="live", departing=mode==="leaving";
      const inside=map.kind==="in";
      return h("div",{key:map.id,ref:departing?cover:null,className:live?"trail-scenery route-layer":"route-layer",
        "data-blending":departing && prepared ? "true" : undefined,
        "data-layer":mode, "data-room":inside?map.theme:undefined,
        "data-border":mode==="waiting" && nearby && !inside ? "" : undefined,
        "data-shop-door":mode==="waiting" && nearby && map.theme==="MART" ? "" : undefined,
        // Inheriting the active chapter would repaint the outgoing sky
        // halfway through a region change and invalidate its raster tiles.
        style:node.props.chapterStyle,
        "data-iso-sky":inside?"inside":night?"night":"day",
        "aria-hidden":!live||undefined,inert:live?undefined:"",
        onAnimationEnd:departing?e=>{if(e.target===e.currentTarget)onFinish()}:undefined
      }, React.cloneElement(node,{mode}));
    }
    // Keep both surfaces in DOM order until the fade finishes. Moving the
    // outgoing node discards WebView's raster tiles for a frame on Android.
    // The final auto-walk step removes a destination marker and changes
    // the canvas depth bands. Preserve the frame that still owns those bands.
    if(prepared)return [layer(last.current,"leaving"),layer(standby,"live")];
    return leaving ? [layer(last.current,"leaving"),layer(children,"live")]
      : [layer(children,"live"),layer(standby,"waiting")];
  }
  function World({map, battleFloor, sight=[], worldRef, width,height, view, matrix, glide, gateOpen, night, children, mode, onReady}) {
    const planes=useRef([]), animation=useRef(0);
    const [scene,setScene]=useState(null);
    const enabled=map.id==='willowby';
    const floor=atlasUrl(night?'night':'day',gateOpen);
    const waiting=mode==="waiting";
    const decoded=scene?.floor===floor;
    const painted=enabled && decoded && !!scene.groundImage;
    const active=painted && !waiting;
    const items=React.Children.toArray(children);
    const [ground,landscape,...sprites]=items;
    const dressing=enabled ? landscape.props.campStage+":"+landscape.props.campFamily : "";
    const style={width,height,transformOrigin:'0 0',transform:matrix,transition:glide};
    const live=sprites.map(child=>({child, depth:child.props.style?.zIndex ??
      (child.props.className==='route-destination'?1:90)}));
    const depths=[...new Set(live.map(s=>s.depth))].sort((a,b)=>a-b);
    useLayoutEffect(()=>{
      let cancelled=false;
      const root=worldRef.current;
      const props=map.kind==="out"?readProps(root):[];
      const groundImage=enabled ? new Image() : null;
      if(groundImage)groundImage.src=floor;
      // A patch of grass can repeat the same picture hundreds of times.
      // Decode each distinct source once, before exposing the destination.
      const images=new Map();
      for(const img of root.querySelectorAll('[data-mesh] > img'))images.set(img.src,img);
      const settle=value=>{if(!cancelled)setScene(value)};
      const fallback=()=>settle({floor});
      const timer=setTimeout(fallback,900);
      if(groundImage)images.set(floor,groundImage);
      Promise.all(Array.from(images.values(),img=>img.decode()))
        .then(()=>settle({floor,groundImage,props}),fallback)
        .finally(()=>clearTimeout(timer));
      return ()=>{cancelled=true;clearTimeout(timer)};
    },[enabled,floor,map,dressing]);
    useLayoutEffect(()=>{
      if(!battleFloor || mode!=="live" || !decoded || !scene.props?.length)return;
      const cache={floor,map,props:scene.props};
      battleFloor.current=cache;
      const cancel=active && whenIdle(()=>{
        const canvas=document.createElement("canvas");
        if(paintFloor(canvas,scene.groundImage))cache.canvas=canvas;
      });
      return ()=>{
        if(cancel)cancel();
        if(battleFloor.current===cache)battleFloor.current=null;
      };
    },[battleFloor,active,scene,floor,decoded,mode,map]);
    // Pre-bake the idle poses off the crossing frame. Reuse the same
    // bounded pose cache as walking and battles. Never warm a whole town at once.
    React.useEffect(()=>{
      if(!waiting || !map.npcs.length || map.theme==="MART")return;
      let i=0,frame;
      const prepare=()=>{
        const npc=map.npcs[i++];
        ValeIso.preparePerson(npc.look,npc.dir);
        if(i<map.npcs.length)frame=requestAnimationFrame(prepare);
      };
      frame=requestAnimationFrame(prepare);
      return ()=>cancelAnimationFrame(frame);
    },[map,waiting]);
    // decode() alone leaves GPU uploads until the first visible frame on
    // Android. Keep the painted room ready only at an adjacent shop door,
    // as we do for the terrain at regional crossings.
    const primed=useRef(null);
    useLayoutEffect(()=>{
      if(!waiting || !decoded)return;
      // Willowby uses the decoded atlas on canvas. Uploading the whole
      // hidden DOM town here would stall the first frame inside a shop.
      if(painted){primed.current=scene;return}
      const root=worldRef.current,layer=root.parentElement;
      const shop=map.theme==="MART";
      if(!shop && primed.current===scene)return;
      layer.dataset.prime="true";
      let frame=requestAnimationFrame(()=>{
        frame=requestAnimationFrame(()=>{
          primed.current=scene;
          if(shop)root.dataset.readyMart=map.id;
          delete layer.dataset.prime;
        });
      });
      return ()=>{
        cancelAnimationFrame(frame);
        delete layer.dataset.prime;
        if(shop)delete root.dataset.readyMart;
      };
    },[waiting,decoded,scene,map,painted]);
    React.useEffect(()=>{
      if(!onReady || !decoded)return;
      let frame;
      const enter=()=>{
        if(primed.current===scene)onReady();
        else frame=requestAnimationFrame(enter);
      };
      frame=requestAnimationFrame(enter);
      return ()=>cancelAnimationFrame(frame);
    },[onReady,decoded,scene]);
    const draw=()=>{
      if(!active || !worldRef.current)return;
      const cm=new DOMMatrixReadOnly(getComputedStyle(worldRef.current).transform);
      const zoom=Math.hypot(cm.a,cm.c), ratio=Math.min(2,devicePixelRatio||1);
      const {w,h}=view, bw=Math.round(w*ratio), bh=Math.round(h*ratio);
      const actors=sight.map(p=>{
        const tracked=p.track?.current;
        const t=tracked && new DOMMatrixReadOnly(getComputedStyle(tracked).transform);
        const x=t?t.e+p.ox:p.x, y=t?t.f+p.oy:p.y;
        const foot=ValeIso.project(x,y);
        const cx=cm.e+foot.x*zoom,cy=cm.f+foot.y*zoom;
        if(cx+32*zoom<0 || cx-32*zoom>w || cy+10*zoom<0 || cy-(p.height+8)*zoom>h)return null;
        const model=tracked ? tracked.querySelector("canvas[data-model]") :
          worldRef.current.parentElement.querySelector('[data-neighbor="'+p.neighbor+'"] canvas');
        const span=model ? parseFloat(model.style.width)*zoom : 0;
        return {x:cx,foot:cy,top:cy-p.height*zoom,half:p.half*zoom,model,span,
          depth:tracked?Number(tracked.style.zIndex):ValeIso.depth(x,y)};
      }).filter(Boolean);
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
        if(p.el.dataset.grassTile && p.img.getAnimations().length){
          const t=new DOMMatrixReadOnly(getComputedStyle(p.img).transform);
          ctx.save();ctx.translate(x+pw/2,y+ph/2);ctx.transform(t.a,t.b,t.c,t.d,0,0);
          ctx.drawImage(p.img,-pw/2,-ph/2,pw,ph);ctx.restore();
        }else ctx.drawImage(p.img,x,y,pw,ph);
        if(p.label){
          // Set the trail name beside its post, clear of the lantern below it.
          // Avoid the entire pair, not just the first actor to reach the label.
          const post=p.el.dataset.mesh==="sign";
          ctx.font='600 '+(8*zoom)+'px system-ui,sans-serif';
          const half=ctx.measureText(p.label).width/2+5*zoom;
          const origin=cm.e+p.foot.x*zoom;
          const raw=post ? origin-half-12*zoom : origin;
          if(raw+half<0 || raw-half>w)continue;
          const cx=Math.max(half+6,Math.min(w-half-6,raw));
          const shift=Math.round(cx-origin);
          // The supply row takes up the first 52px of the viewport. Keep
          // labels just below it while their roof is still in view.
          const natural=post?y+ph*.65:y-6*zoom;
          if(natural<0)continue;
          const anchor=Math.max(natural,56+13.6*zoom);
          let above=anchor,below=anchor;
          for(const a of actors){
            const distance=Math.abs(cx-a.x)-half-a.half;
            if(distance>14*zoom || anchor<a.top-6*zoom || anchor>a.foot+22*zoom)continue;
            const edge=Math.min(1,1-distance/(14*zoom));
            above=Math.min(above,anchor+(a.top-6*zoom-anchor)*edge);
            below=Math.max(below,anchor+(a.foot+22*zoom-anchor)*edge);
          }
          const bottom=post?below:above;
          const scale=p.scale||1;
          const offset=Math.round((bottom-y+6*zoom)/(zoom*scale));
          if(p.offset!==offset || p.shift!==shift){
            p.shift=shift;
            p.offset=offset;
            p.labelNode.style.translate=(offset||shift)?(shift/(zoom*scale)+"px "+offset+"px"):"";
          }
          paintLabel(ctx,p.label,cx,bottom,zoom,half*2);
        }
      }
      layers.forEach((ctx,i)=>{
        if(!i)return;
        for(const actor of actors)if(actor.depth<=depths[i-1])reveal(ctx,actor);
      });
      planes.current.forEach((canvas,i)=>{
        if(canvas && !layers[i] && canvas.width!==1){canvas.width=1;canvas.height=1;}
      });
    };
    // Use the browser's interpolated camera, including an interrupted/reversed step.
    // Stop painting when the camera and the brief foliage animation have settled.
    const latest=useRef(draw);latest.current=draw;
    useLayoutEffect(()=>{
      if(!active || mode==="leaving")return;
      const end=performance.now()+(glide==="none" ? 0 : Math.max(400,(parseFloat(glide.split(' ')[1])||0)*1000+40));
      const tick=now=>{latest.current();if(now<end)animation.current=requestAnimationFrame(tick)};
      tick(performance.now());
      return ()=>cancelAnimationFrame(animation.current);
    },[active,mode,scene,matrix,glide,view.w,view.h,depths.join(','),sight.map(p=>p.x+':'+p.y).join(',')]);
    return h(React.Fragment,null,
      h('div',{'data-iso-world':mode==='live'?map.id:undefined,'data-prepared-map':waiting&&decoded?map.id:undefined,'data-painted':active?'yes':undefined,'data-dressing':dressing,ref:worldRef,className:'absolute left-0 top-0',
        style:{...style,opacity:painted?0:undefined}},(!enabled || (decoded && !scene.groundImage)) && ground,landscape,!active && sprites),
      active && depths.concat(Infinity).map((next,i)=>h('canvas',{key:'plane'+i,
        ref:el=>{planes.current[i]=el},'aria-hidden':true,'data-route-plane':i,
        style:{position:'absolute',inset:0,width:'100%',height:'100%',pointerEvents:'none',
          zIndex:i===0?0:2*depths[i-1]+1}})),
      active && live.map(({child,depth})=>h('div',{key:child.key,className:'absolute left-0 top-0',
        style:{...style,zIndex:2*depth,pointerEvents:'none'}},child)));
  }
  return {World,Layers,atlasUrl,whenIdle,paintFloor,BattleProps,grassScale};
})();
