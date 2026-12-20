/* Four directions for each gait, followed by standing, resting and signature poses.
   Each sprite sheet uses the same foot anchor at every frame, including turns. */
const FieldActors = (() => {
  const directions = ["down", "right", "up", "left"];
  const actors = {
    rider: {file: "comet-rider", width: 40, height: 52, foot: 43, standingHeight: 40, stride: 26, rows: 30},
    cindle: {file: "cindle", width: 42, height: 31, foot: 24, standingHeight: 59/3, stride: 14.4},
    sprigby: {file: "sprigby", width: 42, height: 31, foot: 24, standingHeight: 58/3, stride: 12},
    shellby: {file: "shellby", width: 42, height: 31, foot: 24, standingHeight: 59/3, stride: 12},
  };
  // Heights are measured from the neutral silhouettes, including ears and leaves.
  const wildActors = {
    pebbit: [18.67, .45, "Rock Fist"], breezlet: [17.67, .38, "Sand Flurry"],
    mossle: [18, .40, "Sleepy Spores"], zappip: [18.33, .42, "Cheek Spark"],
    flarecub: [55/3, .45, "Fox Fire"], puddlin: [18, .42, "Dizzy Splash"],
    beetlebop: [18, .38, "String Shot"], kitewing: [55/3, .41, "Drill Peck"],
    cragg: [18, .40, "Spiral Spike"], frostlet: [18, .43, "Horn Chill"],
  };
  for (const [id, [standingHeight, ratio, signature]] of Object.entries(wildActors)) {
    actors[id] = {file: id, width: 44, height: 32, foot: 25, standingHeight, ratio, signature, stride: 11, rows: 12, cols: 14, walkFrames: 12, attackFrames: 16};
  }
  // These field cels retain the regular palette and share the same ground anchor as the starters.
  const otherCreatures = [
    "kilnox", "tidefin", "petalynx", "amperoo", "lumicoil", "gustfeather", "glimmet",
    "silkwing", "geodon", "snowdrowse", "glacia", "sprigbud", "sprigbloom", "cinderclaw",
    "cindragon", "rippleshell", "tidecannon", "raivolt", "gullduck", "tidewyrm", "magnetrio",
    "gravelor", "solmane", "tidalune", "stormhowl",
  ];
  for (const id of otherCreatures) {
    actors[id] = {file:id,width:44,height:32,foot:25,standingHeight:56/3,ratio:id==="glimmet"?.38:.45,
      stride:id==="glimmet"?8:12,cols:13,rows:8,walkFrames:12};
  }
  const base = new URL(".", document.currentScript.src || location.href);
  const sheetUrls = Object.fromEntries(Object.values(actors).map(a => [a.file, new URL(a.file + ".webp", base).href]));
  const sheetUrl = file => sheetUrls[file];
  const fieldSprites = new WeakMap();
  const reduced = matchMedia("(prefers-reduced-motion: reduce)");

  const casts = new WeakMap();
  // The rider's 40-unit rig measures 127 inked pixels in its 3x standing cel.
  const worldHeight = (id, riderHeight) => riderHeight * (actors[id]?.ratio ?? .45) * (actors[id] ? 127/120 : 1);
  function cast(entity, target, wind, flight, reach) {
    if (actors[entity.c?.id]?.signature || fieldSprites.get(entity)?.model) casts.set(entity, {
      id: entity.c.id, facing: Math.abs(target.x-entity.x)>Math.abs(target.y-entity.y) ? (target.x<entity.x?"left":"right") : (target.y<entity.y?"up":"down"), elapsed: 0, wind, flight, reach,
    });
  }
  function show(sprite, facing, distance, running, action = false, attackFrame = null) {
    const direction = Math.max(0, directions.indexOf(facing));
    const steps = sprite.actor.walkFrames || 40, idle = 8 * steps;
    let frame = idle + (action ? 4 : 0) + direction;
    if (attackFrame != null && sprite.actor.signature && !reduced.matches) {
      frame = idle + 8 + direction * sprite.actor.attackFrames + Math.round((sprite.actor.attackFrames - 1) * Math.min(1, Math.max(0, attackFrame)));
    } else if (!action && distance > 0.005 && !reduced.matches) {
      const stride = sprite.actor.stride * sprite.scale * (running ? 1.26 : 1);
      sprite.phase = (sprite.phase + distance / stride) % 1;
      frame = ((running ? 4 : 0) + direction) * steps + Math.round(sprite.phase * steps) % steps;
    }
    paintFrame(sprite, frame);
  }
  function paintFrame(sprite, frame) {
    const cols = sprite.actor.cols || 20;
    if (frame === sprite.frame) return;
    if (sprite.model) { sprite.frame=frame;ValeIso.paintSprite(sprite,frame);return; }
    sprite.frame = frame;
    sprite.el.style.backgroundPosition = (frame % cols) * 100 / (cols - 1) + "% " + Math.floor(frame / cols) * 100 / ((sprite.actor.rows || 17) - 1) + "%";
  }

  // The meadow already owns a simulation clock. Read post-collision positions from it.
  function move(entity, dt) {
    const sprite = fieldSprites.get(entity);
    if (!sprite) return;
    const dx=entity.x-sprite.x,dy=entity.y-sprite.y,distance=Math.hypot(dx,dy);
    if(sprite.model) {
      let heading=sprite.heading;
      if(entity.battleHeading!=null)heading=entity.battleHeading;
      else if(entity.moving && distance>.001)heading=Math.round(Math.atan2(-dx,dy)*4/Math.PI);
      else if(entity.battleReady || entity.leap || entity.cast || entity.dir!==sprite.lastDir || casts.has(entity))heading=null;
      if(sprite.heading!==heading)sprite.frame=-1;
      sprite.heading=heading;sprite.lastDir=entity.dir;
    }
    sprite.x = entity.x;
    sprite.y = entity.y;
    if (dt <= 0) return;
    const attack = casts.get(entity);
    if (attack) {
      attack.elapsed += dt;
      const strikeTime = attack.elapsed - attack.wind;
      if (attack.id === entity.c?.id && strikeTime < attack.flight + .17) {
        const frame = strikeTime < 0 ? .35 * attack.elapsed / attack.wind :
          strikeTime < attack.flight ? .35 + .36 * strikeTime / attack.flight : .71 + .29 * (strikeTime - attack.flight) / .17;
        if (attack.reach && !reduced.matches) {
          const extension = strikeTime < 0 ? -.035 * attack.elapsed / attack.wind :
            strikeTime < attack.flight ? Math.sin(strikeTime/attack.flight * Math.PI/2) : 1 - (strikeTime-attack.flight)/.17;
          const lift = attack.id === "kitewing" ? sprite.scale * (strikeTime<0 ? 4 * attack.elapsed/attack.wind : strikeTime<attack.flight ? 4*(1-strikeTime/attack.flight) + 3*Math.sin(Math.PI*strikeTime/attack.flight) : 0) : 0;
          const reach=sprite.model?ValeIso.project(attack.reach.x,attack.reach.y):attack.reach;
          sprite.el.style.transform = `translate(${reach.x * extension}px,${reach.y * extension-lift}px)`;
        }
        if(sprite.model&&!reduced.matches) {
          paintFrame(sprite,8*(sprite.actor.walkFrames||40)+8+directions.indexOf(attack.facing)*16+Math.round(frame*15));
        } else show(sprite, attack.facing, 0, false, false, frame);
        return;
      }
      casts.delete(entity);
    }
    if (sprite.el.style.transform) sprite.el.style.transform = "";
    const moving = entity.moving && !entity.jump && !entity.leap && !entity.stun;
    if (entity.battleReady && !moving && !entity.jump && !entity.stun && !(entity.throwT > 0)) {
      const cue = entity.signal, face = cue?.face || entity.dir;
      const kind = {point:1,brace:2,rally:3}[cue?.kind] || 0;
      const progress = cue ? Math.min(1,(entity.coachTime-cue.at)/cue.duration) : (entity.coachTime%2.35)/2.35;
      const cel = reduced.matches ? (cue ? 8 : 0) : Math.min(15, Math.floor(progress*16));
      paintFrame(sprite,340 + (kind*4+directions.indexOf(face))*16+cel);
      return;
    }
    const action = entity.throwT > 0 || entity.state === "nap";
    show(sprite, entity.dir || entity.face, moving ? distance : 0, !!entity.running, action);
  }

  function Sprite({id, size, height = size, artHeight, foot = height * .93, facing = "right", rest = false,
                   attack, entity, track, tileX, tileY, scene, duration = 0, running = false, shoes = false, className, style}) {
    const el = React.useRef(null), state = React.useRef(null);
    const iso=typeof ValeIso!=="undefined";
    const model=React.useRef(null);
    const actor = actors[id];
    const scale = (artHeight ?? (id === "rider" ? size * 1.12 : size * .60)) / actor.standingHeight;
    const width = actor.width * scale, frameHeight = actor.height * scale;
    React.useLayoutEffect(() => {
      const sprite = {el: el.current, id, shoes, model:model.current, actor, scale, frame: -1, phase: 0, x: entity?.x, y: entity?.y};
      state.current = sprite;
      show(sprite, entity?.dir || entity?.face || facing, 0, false, rest);
      if (entity) fieldSprites.set(entity, sprite);
      return () => { if (entity && fieldSprites.get(entity) === sprite) fieldSprites.delete(entity); };
    }, [id, scale, entity, iso, shoes]);
    React.useLayoutEffect(() => {
      if (entity) return;
      const sprite = state.current;
      if (attack && actor.signature && !reduced.matches) {
        let request;
        const begin = performance.now();
        const tick = now => {
          const recovering = attack.phase === "hit";
          const progress = Math.min(1, (now - begin) / (recovering ? 200 : 620));
          const elapsed = now-begin;
          const frame = recovering ? .71 + progress*.29 : elapsed < 200 ? .35*elapsed/200 : .35+.36*Math.min(1,(elapsed-200)/420);
          show(sprite, facing, 0, false, false, frame);
          if (progress < 1) request = requestAnimationFrame(tick);
        };
        tick(begin);
        return () => cancelAnimationFrame(request);
      }
      if (!track || !track.current || reduced.matches) {
        sprite.scene = scene;
        show(sprite, facing, 0, false, rest);
        return;
      }
      const container = track.current;
      const position = () => new DOMMatrixReadOnly(getComputedStyle(container).transform);
      // A player arriving on a new map already has an exact transform.
      // Only read the interpolated CSS position during a real stride.
      const start = !duration || scene !== sprite.scene ? {e:tileX,f:tileY} : position();
      if (sprite.x == null) { sprite.x = start.e; sprite.y = start.f; }
      const arrived = xy => Math.hypot(xy.e - tileX, xy.f - tileY) < .15;
      if (scene !== sprite.scene || !duration || arrived(start)) {
        if (sprite.scene!==scene || sprite.routeFacing!==facing || !duration) {sprite.heading=null;sprite.frame=-1;}
        sprite.scene = scene;
        sprite.routeFacing=facing;
        sprite.x = start.e;
        sprite.y = start.f;
        show(sprite, facing, 0, false);
        return;
      }
      // Sample the tile's interpolated world transform, independently of the scrolling camera.
      let request;
      const deadline = performance.now() + duration + 100;
      let nextPivot=0;
      const tick = now => {
        const xy = position(), dx = xy.e-sprite.x, dy = xy.f-sprite.y, distance = Math.hypot(dx,dy);
        // Both rigs face actual ground travel, including diagonal steps.
        // Pivot through adjacent poses instead of snapping 180 degrees.
        if (sprite.model && distance>.05 && now>=nextPivot) {
          const target=Math.round(Math.atan2(-dx,dy)*4/Math.PI);
          const old=sprite.heading ?? -2*Math.max(0,directions.indexOf(sprite.routeFacing||facing));
          const turn=((target-old+12)%8)-4;
          const heading=(old+Math.sign(turn)+8)%8;
          if(sprite.heading!==heading)sprite.frame=-1;
          sprite.heading=heading;sprite.routeFacing=facing;
          nextPivot=now+(running ? 24 : 34);
        }
        sprite.x = xy.e;
        sprite.y = xy.f;
        if (distance>.005) show(sprite, facing, distance, running);
        if (arrived(xy) || now >= deadline) {
          // A held direction schedules the next tile on the next paint. Let that
          // update cancel the rest pose so a continuous walk has no idle frames.
          request = requestAnimationFrame(() => show(sprite, facing, 0, false));
        }
        else request = requestAnimationFrame(tick);
      };
      request = requestAnimationFrame(tick);
      return () => cancelAnimationFrame(request);
    }, [attack, entity, id, facing, scale, rest, track, tileX, tileY, scene, duration, running, shoes]);
    return React.createElement("span", {
      "aria-hidden": true, "data-actor": id, "data-art-height": actor.standingHeight * scale, className,
      style: {display: "inline-block", verticalAlign: "middle", position: "relative", width: size, height, ...style},
    }, track && React.createElement("span", {style: {
      position: "absolute", left: "50%", top: foot, width: scale * (id === "rider" ? 13 : 12),
      height: Math.max(2, scale * 2.8), transform: "translate(-50%,-50%)", borderRadius: "50%",
      background: "radial-gradient(ellipse, rgba(34,55,48,.3), rgba(34,55,48,0) 75%)",
    }}), React.createElement("span", {ref: el, style: {
      position: "absolute", pointerEvents: "none", width, height: frameHeight,
      left: (size - width) / 2, top: foot - actor.foot * scale,
      backgroundImage: iso ? "none" : 'url("' + sheetUrl(actor.file) + '")', backgroundSize: (actor.cols || 20) * 100 + "% " + (actor.rows || 17) * 100 + "%", backgroundRepeat: "no-repeat",
    }},iso && React.createElement("canvas",{ref:model,width:144,height:144,"data-model":id,style:{
      position:"absolute",maxWidth:"none",width:actor.standingHeight*scale/.64,height:actor.standingHeight*scale/.64,
      left:width/2-actor.standingHeight*scale/1.28,top:actor.foot*scale-actor.standingHeight*scale*.81/.64,
    }})));
  }
  return {Sprite, move, cast, cancelCast: entity => casts.delete(entity), worldHeight,
    creature: id => !!actors[id] && id !== "rider", signature: id => actors[id]?.signature};
})();
