// Orthographic scene shared by the route, expedition and encounter simulations.
// X and Y are distances along the map. Z is height above the walkable surface.
const ValeIso = (() => {
  // Equal foreshortening of X, Y and Z: 45 degrees of yaw, atan(1/sqrt(2)) elevation.
  const angle=Math.PI/4, c=Math.cos(angle), s=Math.sin(angle);
  const pitch=1/Math.sqrt(3), up=Math.sqrt(1-pitch*pitch);
  const project = (x,y,z=0) => ({x:c*x-s*y, y:pitch*(s*x+c*y)-up*z});
  const unproject = (x,y) => ({x:c*x+s*y/pitch, y:-s*x+c*y/pitch});
  const lift = (p,h) => ({x:p.x-s*h/pitch, y:p.y-c*h/pitch});
  const depth = (x,y) => Math.round(s*x+c*y)+100;
  const inverse = 'matrix('+[c,-s,s/pitch,c/pitch,0,0].join(',')+')';
  function camera(x,y,z,w,h,dx=0,dy=0) {
    const p=project(x,y);
    return 'matrix('+[z*c,z*pitch*s,-z*s,z*pitch*c,w/2+dx-p.x*z,h/2+dy-p.y*z].join(',')+')';
  }
  function screen(cam, size, p) {
    const q=project(p.x-cam.x,p.y-cam.y);
    return {x:q.x*cam.z+size.w/2+(cam.sx||0),y:q.y*cam.z+size.h/2+(cam.sy||0)};
  }
  function ground(cam, size, x,y) {
    const p=unproject((x-size.w/2-(cam.sx||0))/cam.z,(y-size.h/2-(cam.sy||0))/cam.z);
    return {x:p.x+cam.x,y:p.y+cam.y};
  }
  const upright = (x,y) => 'translate('+x+'px,'+y+'px) '+inverse;
  const Context=React.createContext(false);
  const TAU=Math.PI*2, clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
  function tint(hex, value) {
    const n=parseInt(hex.slice(1),16);
    const channel=(v,w)=>Math.round(clamp(v*value+w*(value-1),0,255));
    return (255<<24 | channel(n&255,-7)<<16 | channel(n>>8&255,8)<<8 | channel(n>>16,16))>>>0;
  }
  // Bake immutable meshes once at the fixed camera angle. Characters reuse posed meshes.
  class Mesh {
    constructor(rotation=0,elevation=pitch) {
      this.faces=[]; this.rotation=rotation;this.cos=Math.cos(rotation);this.sin=Math.sin(rotation);
      this.pitch=elevation;this.up=elevation===pitch?up:Math.sqrt(1-elevation*elevation);
    }
    face(points,color,detail=0,shades=null) {
      const pts=points.map(([x,y,z])=>[this.cos*x-this.sin*y,this.sin*x+this.cos*y,z]);
      const [a,b,k]=pts, ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2], vx=k[0]-a[0],vy=k[1]-a[1],vz=k[2]-a[2];
      let nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
      const len=Math.hypot(nx,ny,nz)||1; nx/=len;ny/=len;nz/=len;
      if(nx*s*this.up+ny*c*this.up+nz*this.pitch<-.001) return;
      const light=.82+.28*nz-.23*nx+.08*ny+detail;
      this.faces.push({p:pts.map(([x,y,z])=>({x:c*x-s*y,y:this.pitch*(s*x+c*y)-this.up*z,depth:this.up*(s*x+c*y)+this.pitch*z})),color:tint(color,light),shades,ramp:shades && shadeRamp(color)});
    }
    // Rounded sculpted surfaces share normals around each ring.
    sculpt(rows,color,n=16) {
      const grid=rows.map(row=>Array.from({length:n},(_,i)=>row(i*TAU/n)));
      const lights=grid.map((ring,j)=>ring.map((point,i)=>{
        const a=ring[(i+n-1)%n],b=ring[(i+1)%n],lo=grid[Math.max(0,j-1)][i],hi=grid[Math.min(grid.length-1,j+1)][i];
        const dx=b[0]-a[0],dy=b[1]-a[1],dz=b[2]-a[2],vx=hi[0]-lo[0],vy=hi[1]-lo[1],vz=hi[2]-lo[2];
        const nx=dy*vz-dz*vy,ny=dz*vx-dx*vz,nz=dx*vy-dy*vx,len=Math.hypot(nx,ny,nz)||1;
        return 32+((-.21*this.cos+.10*this.sin)*nx+(.21*this.sin+.10*this.cos)*ny+.27*nz)*64/len;
      }));
      for(let j=1;j<grid.length;j++)for(let i=0;i<n;i++){
        const k=(i+1)%n;
        this.face([grid[j-1][i],grid[j-1][k],grid[j][k],grid[j][i]],color,0,
          [lights[j-1][i],lights[j-1][k],lights[j][k],lights[j][i]]);
      }
      this.face(grid[grid.length-1],color);
    }
    rings(layers,color,n=8,phase=0) {
      let prev;
      layers.forEach(([x,y,z,rx,ry],j)=>{
        const ring=Array.from({length:n},(_,i)=>[x+Math.cos(phase+i*TAU/n)*rx,y+Math.sin(phase+i*TAU/n)*ry,z]);
        if(prev) for(let i=0;i<n;i++) {
          const k=(i+1)%n;
          this.face([prev[i],prev[k],ring[k],ring[i]],typeof color==='function'?color(j,i):color);
        }
        if(j===layers.length-1 && rx*ry>.01) this.face(ring,typeof color==='function'?color(j,0):color);
        prev=ring;
      });
    }
    ball(x,y,z,rx,ry,rz,color,n=9) {
      this.rings([[-.99,.13],[-.68,.735],[-.18,.984],[.36,.934],[.76,.65],[.99,.12]].map(([h,r])=>[x,y,z+rz*h,rx*r,ry*r]),color,n,.18);
    }
    box(x,y,z,w,l,h,col) {
      const a=x-w/2,b=x+w/2,d=y-l/2,e=y+l/2,t=z+h;
      this.face([[a,d,t],[b,d,t],[b,e,t],[a,e,t]],col);
      this.face([[b,d,z],[b,e,z],[b,e,t],[b,d,t]],col);
      this.face([[b,e,z],[a,e,z],[a,e,t],[b,e,t]],col);
      this.face([[a,e,z],[a,d,z],[a,d,t],[a,e,t]],col);
      this.face([[a,d,z],[b,d,z],[b,d,t],[a,d,t]],col);
    }
    limb(a,b,r,t,col,n=7) {
      // Build a tapered cylinder perpendicular to the bone, including horizontal limbs.
      const d=b.map((v,i)=>v-a[i]),len=Math.hypot(...d)||1,dir=d.map(v=>v/len);
      const q=Math.hypot(dir[0],dir[1]),u=q?[-dir[1]/q,dir[0]/q,0]:[1,0,0];
      const v=[dir[1]*u[2]-dir[2]*u[1],dir[2]*u[0]-dir[0]*u[2],dir[0]*u[1]-dir[1]*u[0]];
      const ring=(p,r)=>Array.from({length:n},(_,k)=>p.map((val,i)=>val+r*(Math.cos(TAU*k/n)*u[i]+Math.sin(TAU*k/n)*v[i])));
      const lo=ring(a,r),hi=ring(b,t);
      for(let i=0;i<n;i++) {const k=(i+1)%n;this.face([lo[i],lo[k],hi[k],hi[i]],col);}
      this.face(hi,col); this.face(lo.reverse(),col);
    }
    sleeve(shoulder,elbow,color) {
      // Follow the upper arm with one rounded sleeve from cuff to shoulder.
      const delta=shoulder.map((x,i)=>x-elbow[i]),length=Math.hypot(...delta)||1;
      const [x,y,z]=delta.map(v=>v/length),q=Math.hypot(x,y);
      const u=q?[-y/q,x/q,0]:[1,0,0],v=[-z*u[1],z*u[0],x*u[1]-y*u[0]];
      this.sculpt([[0,1.48],[.08,1.64],[.55,1.89],[.89,1.97],[1.05,1.72],[1.19,.94],[1.23,.15]].map(
        ([f,r])=>a=>elbow.map((p,i)=>p+delta[i]*f+r*(Math.cos(a)*u[i]+Math.sin(a)*v[i]))
      ),color,10);
    }
    bake(res=1.55, ink=1) {
      let x0=0,x1=0,y0=0,y1=0;
      const groups=[{faces:this.faces,y:0,depth:0}];
      if(this.head)groups.push(this.head);
      for(const group of groups)for(const f of group.faces)for(const p of f.p){
        x0=Math.min(x0,p.x+(group.x||0));x1=Math.max(x1,p.x+(group.x||0));y0=Math.min(y0,p.y+group.y);y1=Math.max(y1,p.y+group.y);
      }
      x0=Math.floor(x0)-1;y0=Math.floor(y0)-1;
      const w=Math.ceil(x1)-x0+1,h=Math.ceil(y1)-y0+1;
      const canvas=document.createElement('canvas');canvas.width=Math.ceil(w*res);canvas.height=Math.ceil(h*res);
      // Depth-test each triangle at bake time. Eaves, vines, eyes and crossing limbs
      // intersect other faces, so sorting whole polygons by their centre loses details.
      const width=canvas.width,height=canvas.height,ctx=canvas.getContext('2d');
      const bitmap=ctx.createImageData(width,height),pixels=new Uint32Array(bitmap.data.buffer);
      const depths=new Float32Array(width*height);depths.fill(-Infinity);
      for(const group of groups)for(const f of group.faces) {
        const pts=f.p.map(p=>({x:(p.x+(group.x||0)-x0)*width/w,y:(p.y+group.y-y0)*height/h,z:p.depth+group.depth}));
        for(let i=1;i<pts.length-1;i++) {
          const a=pts[0],b=pts[i],k=pts[i+1],dx1=b.x-a.x,dy1=b.y-a.y,dx2=k.x-a.x,dy2=k.y-a.y;
          const det=dx1*dy2-dy1*dx2;if(Math.abs(det)<.00001)continue;
          const l=Math.max(0,Math.floor(Math.min(a.x,b.x,k.x))),r=Math.min(width-1,Math.ceil(Math.max(a.x,b.x,k.x)));
          const top=Math.max(0,Math.floor(Math.min(a.y,b.y,k.y))),bottom=Math.min(height-1,Math.ceil(Math.max(a.y,b.y,k.y)));
          for(let y=top;y<=bottom;y++)for(let x=l;x<=r;x++) {
            const u=((x+.5-a.x)*dy2-(y+.5-a.y)*dx2)/det,v=(dx1*(y+.5-a.y)-dy1*(x+.5-a.x))/det;
            if(u<-.00001||v<-.00001||u+v>1.00001)continue;
            const d=a.z+(b.z-a.z)*u+(k.z-a.z)*v,index=y*width+x;
            if(d>=depths[index]-.001){
              depths[index]=d;
              pixels[index]=f.shades ? f.ramp[Math.round(f.shades[0]+(f.shades[i]-f.shades[0])*u+(f.shades[i+1]-f.shades[0])*v)] : f.color;
            }
          }
        }
      }
      // A restrained ink edge separates overlapping parts at small game sizes.
      // Depth breaks create a contact shadow on the recessed side of each seam.
      const rgba=bitmap.data;
      for(let y=1;y<height-1;y++)for(let x=1;x<width-1;x++){
        const i=y*width+x,d=depths[i];
        if(d===-Infinity)continue;
        const silhouette=depths[i-1]===-Infinity || depths[i+1]===-Infinity || depths[i-width]===-Infinity || depths[i+width]===-Infinity;
        const gap=Math.max(depths[i-width],depths[i-1])-d;
        const k=1-ink*(silhouette ? .24 : gap>1.45 ? .16 : 0);
        if(k<1)for(let ch=0;ch<3;ch++)rgba[i*4+ch]*=k;
      }
      ctx.putImageData(bitmap,0,0);
      return {canvas,x:x0,y:y0,w,h};
    }
  }
  const shadeRamps=new Map();
  function shadeRamp(color) {
    if(!shadeRamps.has(color))shadeRamps.set(color,Uint32Array.from({length:65},(_,i)=>tint(color,.48+i/67)));
    return shadeRamps.get(color);
  }
  const random = i => {const v=Math.sin(i*54.321+3)*12742.39;return v-Math.floor(v);};
  // Cap, lit face, main stone, shadow and ground cover at the edge of each route.
  const geology={
    meadow:['#91a66b','#b5b9a5','#9ba99d','#849c96','#6f924f'],
    coast:['#c7b580','#dcc9a2','#b2a990','#848e86','#90965e'],
    ridge:['#af795d','#c48868','#996a58','#75594d','#84744f'],
    woods:['#68815a','#9aab91','#7a8a78','#586e66','#517452'],
    frost:['#e7eee7','#c4d5dd','#9ab1bf','#718899','#c6dce0'],
    summit:['#a6ab94','#c9c8bb','#a1a2a0','#81828b','#929b83']
  };
  const scenery=new Map();
  function makeProp(type,opt) {
    if(type==="lamplight"){
      // Bake a soft pool once so the walking and battle renderers share it.
      const canvas=document.createElement("canvas");
      canvas.width=canvas.height=192;
      const ctx=canvas.getContext("2d");
      ctx.scale(2,2);
      for(const [y,r,stretch] of [[36,30,1],[70,46,.49]]){
        ctx.save();ctx.translate(48,y);ctx.scale(1,stretch);
        const light=ctx.createRadialGradient(0,0,0,0,0,r);
        light.addColorStop(0,"#fff4b3ec");light.addColorStop(.25,"#ffca678a");light.addColorStop(1,"#ffb04a00");
        ctx.fillStyle=light;ctx.fillRect(-r,-r,r*2,r*2);ctx.restore();
      }
      return {canvas,x:-48,y:-70,w:96,h:96};
    }
    const m=new Mesh(),seed=opt.seed||0,col=opt.color||'#6c9e49';
    const box=(...a)=>m.box(...a),ball=(...a)=>m.ball(...a),bone=(...a)=>m.limb(...a);
    function foliage(x,y,z,r,h,i) {
      m.rings([[-.85,.32],[-.48,.89],[-.01,1],[.56,.82],[.91,.38],[1,.13]].map(([dy,rr],j)=>[x+Math.sin(i+j)*1.2,y,z+dy*h,r*rr,r*rr*.88]),(j,k)=>{
        const pal=opt.frost?['#9ac4b4','#c6ded4','#dfebdf','#719c91']:['#719641',col,'#9eb74f','#567e42'];
        return pal[j<2?3:j===5?2:(k+i)%4===0?0:1];
      },9,i*.7);
    }
    function ivy(x,y,z,n) {
      for(let i=0;i<n;i++) {const xx=x+Math.sin(i*.9)*2;bone([xx,y,z-i*2.4],[x+Math.sin((i+1)*.9)*2,y,z-(i+1)*2.4],.5,.45,'#68874a',4);ball(xx+(i%2?2:-2),y+.3,z-i*2.4,2.5,1.1,1.8,i%3?'#94ae4c':'#618e51',5);}
    }
    if(type==='grass-clump') {
      const shade=opt.shade||'#648656',sun=opt.sun||'#b7bd78';
      const twoSided=(pts,tone)=>{m.face(pts,tone);m.face(pts.reverse(),tone);};
      for(let i=0;i<10;i++){
        const a=random(seed*17+i)*TAU, radius=Math.sqrt(random(i+seed+42));
        const rootX=Math.cos(a)*radius*13,rootY=Math.sin(a)*radius*12;
        for(let j=0;j<6;j++){
          const k=seed*121+i*11+j,angle=random(k+7)*TAU;
          const dx=Math.cos(angle),dy=Math.sin(angle);
          const h=6+random(k+51)*13,lean=3+random(k+91)*7,w=.78+random(k+33)*.85;
          const point=(bend,width,z)=>[rootX+dx*bend-dy*width+2.5*(z/h)**2,rootY+dy*bend+dx*width,z];
          const lo=point(.15,-w,.1),hi=point(.15,w,.1),midL=point(lean*.2,-w*.82,h*.58),midR=point(lean*.2,w*.82,h*.58);
          const highL=point(lean*.56,-w*.46,h*.89),highR=point(lean*.56,w*.46,h*.89);
          const tone=j%5===0?sun:j%4===0?shade:col;
          twoSided([lo,hi,midR,midL],j%4===0?shade:col);
          twoSided([midL,midR,highR,highL],tone);
          twoSided([highL,highR,point(lean,0,h)],tone);
          if(j===2 && i%3===1){
            const head=point(lean,0,h);
            bone(head,[head[0]+1,head[1]+.3,head[2]+2.8],.52,.23,sun,4);
          }
        }
      }
    } else if(type==='water-lily') {
      // A split, scalloped pad at water level. The stem holds a cupped flower above it.
      const turn=seed*.8;
      const pad=(x,y,r,rotation)=>{
        const rim=i=>{
          const a=rotation+.23+i*(TAU-.46)/16,rr=r*(i%2?.98:1);
          return [x+Math.cos(a)*rr,y+Math.sin(a)*rr*.85,.9+.24*Math.sin(a*3)];
        };
        for(let i=0;i<16;i++){
          m.face([[x,y,.75],rim(i),rim(i+1)],i%5===0?'#8eae73':'#7fa363');
        }
      };
      pad(-2,.5,8.4,turn);
      pad(5.8,5.2,4.1,turn+2);
      bone([-.5,-.6,.5],[1.6,-1.3,7.6],.85,.64,'#69834e',5);
      const petal=(a,r,base,h,w,light,dark)=>{
        const p=(d,k,z)=>[1.6+Math.cos(a)*d-Math.sin(a)*k,-1.3+Math.sin(a)*d+Math.cos(a)*k,z];
        const low=p(.55,0,base), tip=p(r,0,base+h), mid=p(r*.68,0,base+h*.38);
        for(const side of [-1,1]){
          const wing=p(r*.55,side*w,base+h*.53);
          for(const tri of [[low,wing,mid],[mid,wing,tip]]){
            m.face(tri,side===1?light:dark);m.face(tri.reverse(),side===1?light:dark);
          }
        }
      };
      for(let i=0;i<8;i++)petal(turn+i*TAU/8,6.1,6.7,3.4,2,'#ffddda','#e7a6b4');
      for(let i=0;i<6;i++)petal(turn+.3+i*TAU/6,3.9,7.3,4.9,1.45,'#fff6dd','#facbc8');
      ball(1.6,-1.3,9.4,1.6,1.6,1.4,'#e7b653',7);
      if(seed%2===0){
        bone([-5,2,1],[-6.5,2.8,5.5],.55,.4,'#6c8452',5);
        m.rings([[-6.5,2.8,5,1,1],[-6.4,2.8,6.7,1.6,1.4],[-6,2.8,9.2,.25,.2]],'#e8a6ad',6);
      }
    } else if(type==='tent') {
      // Ridge tent with an open canvas door and guy lines at both ends.
      m.face([[-13,-11,1],[13,-11,1],[13,0,19],[-13,0,19]],'#bd8250');
      m.face([[-13,0,19],[13,0,19],[13,11,1],[-13,11,1]],'#deb06d');
      m.face([[13,-11,1],[13,11,1],[13,0,19]],'#795b3e');
      m.face([[13.2,-11,1],[13.2,-4,1],[13.2,0,18]],'#efd395');
      m.face([[13.2,0,18],[13.2,5,1],[13.2,11,1]],'#eac089');
      bone([-14,0,19],[14,0,19],.9,.9,'#73583c',5);
      for(const end of [-1,1])bone([end*13,0,19],[end*19,0,1],.5,.4,'#e6d6a4',4);
    } else if(type==='tree') {
      const h=34+seed%5,bark=seed%4===0?'#aaa085':'#806547';
      bone([1,0,0],[-1,0,h*.7],3.5,1.9,bark);
      for(const a of [-1,1]){bone([0,0,0],[a*5,2,.35],2.7,.45,bark);bone([-1,0,12],[a*10,-1,25],2,1,bark);}
      if(seed%5===4) {
        for(let i=0;i<4;i++)m.rings([[0,0,10+i*6,2,2],[0,0,11+i*6,14-i*2.3,13-i*2.3],[0,0,26+i*5,.65,.65]],(j,k)=>opt.frost&&j===2?'#abccc0':k%3?'#648e67':'#749a6b',9,.32*i);
      } else {
        const branches=[[-9,-1,h-8,11,10],[8,1,h-6,12,11],[-2,-2,h+3,14,12],[1,7,h,8,8]];
        branches.forEach(([x,y,z,r,hh],i)=>foliage(x+Math.sin(seed+i)*2,y,z,r,hh,seed+i*2));
        // Small leaf clusters break up the silhouette and catch the sun along each crown.
        for(let i=0;i<28;i++) {
          const [x,y,z,r,hh]=branches[i%4],a=random(seed*71+i+1)*TAU,lat=.2+random(37+i+seed)*1.15;
          const xx=x+Math.cos(a)*Math.cos(lat)*r,yy=y+Math.sin(a)*Math.cos(lat)*r*.88,zz=z+Math.sin(lat)*hh;
          const leafCol=opt.frost?(i%2?'#d7e6d8':'#b3cfbe'):(i%4===0?'#b1c66b':i%4===1?'#90b35c':col);
          ball(xx,yy,zz,2.5+i%3,2.1+i%2,1.3+i%2,leafCol,6);
        }
      }
    } else if(type==='berry') {
      for(const [x,y,z,r,j] of [[-8,0,6,9,1],[7,1,7,9,3],[0,-3,11,10,4],[0,4,7,7,7]])foliage(x,y,z,r,r*.78,j);
      if(opt.ripe)for(let i=0;i<12;i++){const a=i*2.4;ball(Math.cos(a)*12,Math.sin(a)*9,7+random(i)*6,1.6,1.7,1.7,i%3?'#c85749':'#e98460',7);}
    } else if(type==='guardian') {
      // A patinated long-eared guardian carved into the ruined meadow aqueduct.
      const rock='#819685',bronze='#71a99a',shade='#568f84',band='#d7ba7a';
      m.rings([[0,0,0,17,15],[0,0,3,18,16],[0,0,5,15,13],[0,0,10,14,12]],rock,8);
      box(0,0,10,28,23,3,'#bdc3a0');box(0,-2,13,20,16,7,'#9aab94');
      m.rings([[0,-2,19,12,9],[0,-2,22,14,10],[0,-2,24,11,9],[0,-2,33,7.8,7],[0,-1,37,8,7.5]],shade,10);
      for(const a of [-1,1]){bone([a*7,1,31],[a*9,6,18],3,2.5,bronze);ball(a*9,7,18,3.3,4,1.9,bronze,8);}
      m.rings([[0,0,33,8.5,7],[0,0,35,9,8.1],[0,0,36.3,8.2,7.3]],band,10);
      ball(0,0,44,10.1,8.7,10,bronze,12);ball(0,5.5,41.2,6.7,5.8,3.8,'#89afa0',10);
      for(const a of [-1,1]) {
        bone([a*5.5,-1,49],[a*10,-3,67],4.25,.35,bronze,7);
        bone([a*5.8,.3,52],[a*9,-1.3,63.5],2.45,.25,shade,6);
        ball(a*4.9,6.7,46,2.6,1.45,1.55,'#477970',9);
        ball(a*4.9,7.85,46.1,1.25,.6,1.0,'#b8c29b',8);
        bone([a*2.7,8.2,45.2],[a*7.4,6.0,46.2],.65,.45,'#426f68');
        bone([a*2.4,7.45,45.2],[a*7.6,5.3,46.4],1.1,.65,'#a3c6ad');
      }
      ball(0,10.9,42.2,2.1,1.35,1.25,'#4b7f75',8);
      for(const a of [-1,1]) {
        bone([0,8.45,33.5],[a*6,6.25,31.4],.8,.7,band);
        bone([a*6,6.25,31.4],[a*7.8,4,33.5],.7,.55,band);
      }
      ball(0,8.5,33.5,1.7,.8,1.8,'#d9c48a',8);
      bone([0,7.7,48.8],[0,6.4,51.8],.9,.5,'#c2b988');
      for(let i=0;i<8;i++) {const xx=-12+random(i+9)*22;box(xx,11.75,10.45+(i%3)*.65,1.5+random(i)*2.1,.5,.45,'#939e87');}
      for(let i=0;i<3;i++)ivy(-8+i*2,7.4,33-i,6+i);
      for(let i=0;i<6;i++)ball(-7+i*1.7,-1,51+Math.sin(i)*.6,2.3,2.1,1.3,i%2?'#95ad58':'#769754',7);
    } else if(type==='rock') {
      const rock=geology[opt.region] || geology.meadow;
      m.rings([[0,0,0,13,9],[-1,-1,4,16,10],[-2,0,11,11,7],[-3,0,15,5,3]],(j,i)=>j>=2&&i%3?rock[opt.region==='frost'?0:1]:rock[2],7,seed);
      ball(11,3,2,4,3,2.7,rock[1],6);
    } else if(type==='house') {
      const w=opt.w-7,l=opt.l-8,h=23,roof=col;
      box(0,0,0,w+3,l+3,4,'#9c9d87');box(0,0,4,w,l,h-4,'#f1d9a3');
      for(const x of [-w/2+2,w/2-2]) for(const y of [-l/2+2,l/2-2]) box(x,y,4,4,4,h-4,'#927450');
      const window=(x,y,side)=>{box(x,y,9,side?2:12,side?12:2,11,'#715d4b');box(x+.5,y+.5,10,side?2:9,side?9:2,8,'#83bfc1');box(x+1,y+1,13,side?2:9,side?9:2,1,'#f3dbac');};
      window(-w*.32,l/2,false); if(w>70)window(w*.32,l/2,false);window(w/2,0,true);
      box(0,l/2,3,15,2,16,'#76583e');box(3,l/2+1.3,10,1.5,1.5,1.5,'#f4ce7a');box(0,l/2+3,0,23,8,3,'#c4bda2');
      // A pitched roof built from two slopes, capped eaves, a ridge and a brick chimney.
      const X=w/2+4,Y=l/2+4,H=h+16;
      box(0,0,h-1,w+8,l+8,3,'#85694f');
      m.face([[X,-Y,h+2],[X,Y,h+2],[X,0,H]],'#e8cd95');
      m.face([[-X,-Y,h+2],[X,-Y,h+2],[X,0,H],[-X,0,H]],roof);
      m.face([[-X,0,H],[X,0,H],[X,Y,h+2],[-X,Y,h+2]],roof);
      for(let i=0;i<5;i++){const t=(i+.65)/5,y=Y*t,z=H-(H-h-2)*t;bone([-X,y,z],[X,y,z],.6,.6,roof,5);}
      for(let r=0;r<5;r++)for(let x=-X+5+(r%2)*5;x<X-1;x+=11) {
        const t=(r+.64)/5,u=Math.max(0,t-.16);
        const z=v=>H-(H-h-2)*v;
        bone([x,Y*t,z(t)+.35],[x,Y*u,z(u)+.35],.36,.36,'#9c866f',4);
      }
      bone([-X,0,H],[X,0,H],1.8,1.8,roof);
      box(w*.24,-l*.2,h+9,7,7,12,'#ad876a');box(w*.24,-l*.2,h+20,9,9,2,'#dec6a0');
      if(opt.gym) {box(0,l/2+2,17,22,2,7,'#535f59');ball(0,l/2+3,20.5,2.5,1,2.5,'#efcc77',6);}
      ivy(w/2-6,l/2+.9,h,5);
    } else if(type==='arch') {
      const stone='#b8bb99';
      for(const x of [-17,17]) {box(x,0,0,16,18,3,'#909c87');box(x,0,3,12,14,4,'#c3c6a0');
        for(let i=0;i<4;i++)box(x,0,7+i*6,10+(i===3?2:0),12,5.8,i%2?'#aeb398':stone);}
      for(let i=0;i<9;i++) {
        const a=i*Math.PI/9+.012,b=(i+1)*Math.PI/9-.012;
        const p=(r,t,y)=>[Math.cos(t)*r,y,30+Math.sin(t)*r];
        m.face([p(21,a,6),p(15,a,6),p(15,b,6),p(21,b,6)],i===4?'#ddd1a2':stone);
        m.face([p(21,a,-6),p(21,a,6),p(21,b,6),p(21,b,-6)],i%3?'#afbd8a':'#8ba35c');
        m.face([p(15,b,-6),p(15,b,6),p(15,a,6),p(15,a,-6)],'#96977d');
        m.face([p(15,a,-6),p(15,a,6),p(21,a,6),p(21,a,-6)],stone);
      }
      for(let i=0;i<4;i++)ivy(11+i*2,6.6,45-i,4+i%3);
    } else if(type==='standard') {
      box(0,0,0,8,8,3,'#697885');bone([0,0,2],[0,0,34],1.1,.9,'#cfb682');
      bone([-1,0,31],[13,0,31],.65,.6,'#e5c991');
      const flag=[[2,0,30],[13,1,30],[13,1.4,14],[7,0,17],[2,0,15]];
      m.face(flag.slice().reverse(),'#456f83');m.face(flag,'#456f83');
      bone([4,.6,27],[10,1.3,27],.65,.65,'#d5ba7d');ball(0,0,35,1.5,1.5,1.8,'#e8c688');
    } else if(type==='telescope') {
      m.rings([[0,0,0,10,10],[0,0,3,11,11],[0,0,5,8,8]],'#788891');
      for(const a of [0,2.1,4.2])bone([Math.cos(a)*8,Math.sin(a)*8,4],[0,0,19],1.5,1,'#bfa475');
      ball(0,0,20,3,3,3,'#dec58d');bone([3,8,17],[-5,-10,29],2.5,4.7,'#768d92');
      bone([-4,-8,27.8],[-5.6,-11.4,30.1],5.25,5.25,'#d3b479');
    } else if(type==='spire'||type==='beacon') {
      const tower=type==='beacon',stone=tower?'#627184':'#b8bca0';
      m.rings([[0,0,0,11,11],[0,0,4,11,11],[0,0,5,8,8],[0,0,26,7,7],[0,0,28,9,9]],stone);
      m.rings([[0,0,28,7,7],[0,0,38,5,5],[0,0,47,.5,.5]],tower?'#80cccc':'#a9ba86',6);
      m.rings([[0,0,25,8.6,8.6],[0,0,27,8.6,8.6]],'#d4b16f');
    } else if(type==='fence'||type==='gate') {
      box(0,0,0,4,4,15,'#947955');box(0,0,14,5,5,2,'#ceb289');
      (opt.arms||[]).forEach(([x,y])=>{for(const z of [5,10])bone([0,0,z],[x*16,y*16,z],1.4,1.4,'#b79a70',4);});
      if(type==='gate')box(0,0,4,30,4,9,'#b38a55');
    } else if(type==='clinic-sign') {
      // A brass-rimmed, green paw beside the door, visible from the path.
      box(0,0,0,2.7,2.7,41,'#65432c');
      box(0,0,39,21,3,3,'#a57445');
      for(const x of [-6,6])box(x,0,34,1.2,1.2,6,'#c9a059');
      box(0,0,15,22,3,21,'#eabc74');
      box(0,1.8,16.5,19,1,18,'#276357');
      ball(0,2.6,22.5,4.6,.9,3.1,'#fff3c6',10);
      for(const x of [-5,0,5])ball(x,2.6,x?27:29,1.85,1,2.1,'#fff3c6',8);
    } else if(type==='sign') {
      box(0,0,0,3,3,16,'#846748');box(0,0,11,18,3,9,'#caa677');box(0,1.6,14,11,.7,1,'#715e4d');
    } else if(type==='foundation') {
      box(0,0,-9,opt.w,opt.l,9,'#8c7961');
      box(0,0,-3,opt.w,opt.l,2,'#af9773');
    } else if(type==='wall'||type==='cliff') {
      const cliff=type==='cliff',h=opt.h,l=opt.l,w=opt.w;
      if(cliff) {
        const along=w>l,length=along?w:l;
        const pt=(u,v,z)=>along?[u,v,z]:[v,u,z];
        const panel=(points,color)=>m.face(along?points:points.reverse(),color);
        // Connected limestone ledges. Each visible face shares its seam with
        // the layer below, including at joins between neighbouring sections.
        const [cap,light,face,shadow,plants]=geology[opt.region] || geology.meadow;
        const cols=Array.from({length:8},(_,i)=>{
          const end=i===0||i===7,k=seed*29+i*7,offset=end?0:(random(k)-.5)*.6;
          const u=(i/7-.5)*length+offset*length/7;
          return [pt(u,0,0),pt(u,1,-2.6-(end?0:random(k+5)*2.2)),
            pt(u+offset*2,.4,-h*(.38+offset*.27)),pt(u+offset*5,-.3,-h*(.71+offset*.27)),
            pt(u+offset*2,-2,-h*(.95+offset*.16))];
        });
        cols.slice(1).forEach((next,i)=>{
          const prev=cols[i],k=seed+i;
          for(let row=0;row<4;row++)panel([prev[row],next[row],next[row+1],prev[row+1]],
            row===0?cap:row===3?shadow:(k+row)%3===0?light:face);
          const u=(i/7-.5)*length+length/15,v=pt(u,1.4,-h*.42);
          if(k%2===0)panel([pt(u-4,1.4,-h*.4),pt(u+3,1.4,-h*.41),pt(u+5,1.4,-h*.45),v],light);
          if(k%3===1){
            panel([pt(u,1.5,-2),pt(u+1.2,1.5,-3),pt(u-1.3,1.5,-h*.38),pt(u+.2,1.5,-h*.56),pt(u-2.3,1.5,-h*.4)],shadow);
            for(let n=0;n<5;n++){
              const mid=u+Math.sin(n+k)*1.4,top=-n*2.5,dir=n%2?1:-1;
              panel([pt(mid,2,top),pt(mid+dir*3.4,2,top+.4),pt(mid+dir*2.3,2,top-2),pt(mid,2,top-2.4)],
                n%2?plants:cap);
            }
          }
        });
      } else {
        box(0,0,0,w,l,h,col);box(0,0,h-3,w+.4,l+.4,3,opt.trim||'#c3b295');
        if(opt.cottage && h>10){
          // Wainscot and timber posts on both receding walls.
          const side=l>w,wood='#855339';
          const rail=(u,v,z,a,b,c,color)=>side?box(v,u,z,b,a,c,color):box(u,v,z,a,b,c,color);
          rail(0,4.2,0,32,1,9,'#aa7952');
          for(const z of [1,9,h-6])rail(0,4.9,z,32,1.6,1.6,wood);
          rail(-14,4.8,0,2.6,2.3,h-2,wood);
          if(opt.panel){
            rail(0,5.6,10,26,5,2,wood);
            for(const u of [-9,8]){
              rail(u,7.3,12,4,3,4,'#bd7147');
              ball(side?7:u,side?u:7,17,3.2,2.7,3.4,'#58864d');
              ball(side?8:u+2,side?u+2:8,18,1.9,2,2.5,'#95ac57');
            }
          }
          if(opt.lamp){
            rail(0,6,22,6,4,2,wood);
            rail(0,6,24,5,3,7,'#ffd884');
            rail(0,6,31,7,5,1.6,wood);
          }
        }
        if(opt.panel) {
          const lattice=opt.panel==='lattice',trim=lattice?'#9c825b':'#a88f71';
          box(0,4.3,13,24,1.8,18,trim);box(0,5.4,15,20,.8,14,lattice?'#efe5c8':'#b5d2cb');
          for(const x of lattice?[-5,0,5]:[0])box(x,6,15,1,.65,14,trim);
          box(0,6,21,21,.7,1,trim);
        }
      }
    } else if(type==='plant') {
      m.rings([[0,0,0,5,5],[0,0,8,7,7],[0,0,10,7.5,7.5]],'#b67d5a');
      foliage(0,0,18,9,10,seed);
    } else if(type==='lantern') {
      const iron='#43574f',glass=opt.lit?'#ffe590':'#ead6a3';
      m.rings([[0,0,0,5,5],[0,0,3,5,5],[0,0,5,2.1,2.1]],iron);
      box(0,0,4,2.8,2.8,28,iron);
      box(0,0,30,10,10,2,'#75634a');box(0,0,32,8,8,10,glass);
      for(const x of [-4,4])for(const y of [-4,4])box(x,y,32,1,1,10,iron);
      box(0,0,42,12,12,1.8,iron);
      m.rings([[0,0,43,7.9,7.9],[0,0,49,1.5,1.5]],iron,4,Math.PI/4);
    } else if(type==='stock-shelf'||type==='bookcase') {
      const stock=type==='stock-shelf',wood=stock?'#67928a':'#8c654a';
      box(0,-7,1,30,2,31,wood);
      for(const x of [-14.4,14.4])box(x,0,1,2.3,17,31,wood);
      for(const z of [2,16,31])box(0,1,z,31,19,2,stock?'#d1c3a5':'#c59a68');
      for(let row=0;row<2;row++) {
        const z=row*14+4;
        if(!stock) {
          for(let i=0;i<6;i++){
            const h=7+(i*3+row+seed)%6;
            box(-10+i*4,1,z,3.2,10,h,['#a56551','#587c7b','#bc9c55','#627455','#5e7191'][(i+row+seed)%5]);
            box(-10+i*4,6.15,z+h-3,2.5,.45,.8,'#ebd7a6');
          }
        } else for(let i=0;i<3;i++){
          const x=-9+i*9,kind=(row+seed)%3;
          if(kind===0){
            m.rings([[x,3,z,1,1],[x,3,z+2,3.5,3.5],[x,3,z+3.5,4,4],[x,3,z+4.5,4,4],[x,3,z+6,3.4,3.4],[x,3,z+8,.5,.5]],j=>j<3?'#f1ebda':j===3?'#3b4c46':'#c45d4e');
            ball(x,6.8,z+4,.95,.55,.95,'#fff5da');
          } else if(kind===1){
            m.rings([[x,3,z,2.9,2.9],[x,3,z+5,3.2,3.2],[x,3,z+7,1.8,1.8],[x,3,z+8,1.8,1.8]],i%2?'#92bac0':'#83a88b');
            box(x,3,z+8,4,4,2,'#d8bb7b');box(x,5.9,z+2,3,.6,2.5,'#f6e6bf');
          } else {box(x,3,z,6.8,8,8,i%2?'#daa76b':'#a19ab2');box(x,7.1,z+3,5,.6,2,'#f6e9cb');}
        }
      }
    } else if(type==='counter'||type==='register'||type==='healer'){
      box(0,0,0,31,21,18,type==='healer'?'#76a39a':'#937459');
      box(0,0,16,32,24,3,'#d8bc90');box(0,10.8,4,26,.8,9,'#b79770');
      if(type==='register'){
        box(-3,1,19,14,10,3,'#3c5956');box(-3,-1,22,13,4,8,'#486561');
        box(-3,1.2,25,9,.7,3.8,'#b9d7c1');
        for(const x of [-6,-3,0])box(x,3.7,22,1.8,1.5,1,'#ebdcc2');
      }
      if(type==='healer'){
        box(0,-4,19,22,9,15,'#f0ede1');box(0,.7,23,11,.8,3,'#ca655c');box(0,.7,19.7,3,.8,10,'#ca655c');
        for(const x of [-8,0,8])ball(x,5,20,2.8,2.8,1.5,'#93c8ad');
      }
    } else if(type==='bed'){
      box(0,0,1,53,25,6,'#986f52');box(0,0,7,52,25,4,'#f3ead3');
      box(-25,0,1,3,26,16,'#9b7559');box(-17,0,11,10,18,3.5,'#faf1dc');
      box(7,0,11,32,25,3,'#779e91');box(-6,0,14,5,25,1,'#bad0b6');
    } else if(type==='tea-table'||type==='journal-desk'){
      const desk=type==='journal-desk',w=opt.width||27;
      for(const x of [-w/2+3,w/2-3])for(const y of [-8,8])box(x,y,0,3,3,15,'#876347');
      box(0,0,14,w,22,3,'#c29a6c');
      if(desk){
        box(0,2,17,17,11,1,'#678987');
        for(const side of [-1,1]){
          const x=side*4;
          box(x,2,18,7.8,10,1,'#faf0d6');
          for(const y of [0,2.5,5])box(x,y,19.1,5,.45,.25,'#948f74');
        }
        box(10,-4,17,3.5,3.5,3,'#41615a');bone([10,-4,19],[12,-5,25],.55,.3,'#ecce8a');
      } else {
        ball(0,-1,20,4,3.4,3.3,'#849c8b');bone([2,-1,20],[6,-1,22],1.3,.75,'#849c8b');
        for(const x of [-9,9])m.rings([[x,4,17,2,2],[x,4,20,2.6,2.6]],'#e7dabb');
      }
    } else if(type==='bench'){
      for(const x of [-10,10])box(x,0,0,3,12,9,'#87755b');
      box(0,0,9,30,12,3,'#be9d74');box(-5,0,12,8,11,2,'#a0b5a6');
    } else if(type==='training-rack'){
      box(0,0,0,28,12,3,'#825f45');
      for(const x of [-12,12])box(x,-2,2,2.5,4,22,'#765c45');
      box(0,-2,16,26,4,2,'#b28c5e');
      for(const x of [-8,-2,5,9])bone([x,3,3],[x,-3,27-(x+10)%6],1.25,1.1,'#dac294',6);
    } else if(type==='dojo-drum'){
      for(const x of [-9,9])box(x,0,0,3,12,10,'#805e45');
      m.rings([[0,0,8,9,9],[0,0,10,12,12],[0,0,21,13,13],[0,0,25,12,12],[0,0,26,11,11]],j=>j===4?'#e5ce9f':j===1?'#b39a70':opt.color);
      for(let i=0;i<8;i++){const a=i*Math.PI/4;bone([Math.cos(a)*12,Math.sin(a)*12,11],[Math.cos(a+.25)*12,Math.sin(a+.25)*12,24],.55,.55,'#f0d9ae');}
    } else if(type==='dojo-banner'){
      box(0,0,0,18,10,3,'#8e7454');bone([0,0,2],[0,0,47],1.45,1.3,'#765d44');
      box(0,0,45,23,2.5,2.5,'#c2a473');box(0,1.8,14,17,1.2,31,opt.color);
      m.face([[0,2.6,22],[-5,2.6,30],[0,2.6,38],[5,2.6,30]],'#f3dfaf');
      box(0,2.5,17,16,.8,1.1,'#e0c994');
    }
    return type==='grass-clump' || type==='water-lily' ? m.bake(2,.25) : m.bake();
  }
  // The upright prop images include transparent margins. A tap there should
  // reach the floor (or the next visible object) behind the image.
  const pickSurfaces = new WeakMap();
  function targetAt(root, x, y) {
    for (const el of document.elementsFromPoint(x,y)) {
      const target = el.closest('[data-route-target]');
      if (!target || !root.contains(target)) continue;
      const surface = el instanceof HTMLCanvasElement ? el : pickSurfaces.get(el);
      if (surface) {
        const r = el.getBoundingClientRect();
        const u=(x-r.left)/r.width,v=(y-r.top)/r.height;
        if(typeof surface==='function'){if(!surface(u,v))continue;}
        else if(surface.getContext('2d').getImageData(Math.floor(u*surface.width),Math.floor(v*surface.height),1,1).data[3]<32)continue;
      }
      return target.dataset.routeTarget;
    }
    return null;
  }
  function Prop({type,x,y,scale=1,options={},label,routeTarget,grassTile}) {
    const key=type+JSON.stringify(options);
    if(!scenery.has(key)){
      const painting=type.startsWith('camp-') ? WillowCamp.paint(type,options.family) : typeof ValeScenery!=='undefined' && ValeScenery.get(type,options);
      scenery.set(key,painting||makeProp(type,options));
    }
    const art=scenery.get(key);
    if(!art.url)art.url=art.canvas.toDataURL();
    return React.createElement('div',{'aria-hidden':true,'data-mesh':type,'data-route-target':routeTarget,'data-grass-tile':grassTile,'data-foot-x':x,'data-foot-y':y,
      'data-mesh-bounds':[art.x*scale,art.y*scale,art.w*scale,art.h*scale].join(','),style:{position:'absolute',left:0,top:0,transformOrigin:'0 0',pointerEvents:'none',transform:upright(x,y)+' scale('+scale+')',zIndex:depth(x,y)}},
      React.createElement('img',{src:art.url,alt:'',draggable:false,ref:routeTarget || art.hit ? el=>{if(el)pickSurfaces.set(el,art.hit||art.canvas)} : undefined,style:{position:'absolute',maxWidth:'none',left:art.x,top:art.y,width:art.w,height:art.h,filter:art.filter}}),
      label && React.createElement('span',{className:'iso-landmark-label',style:{top:art.y-6}},label));
  }
  const rider={shirt:'#fff1cf',coat:'#ab4935',stripe:'#f4b452',skin:'#d59c76',hair:'#382d35',pants:'#284e5a',shoes:'#523e39',pack:'#a66a36',cap:'#22605a',capFront:'#e5b361',rider:true};
  const shodRider={...rider,shoes:'#514b60',soles:'#ead3ae',fastShoes:true};
  const humanDefaults={hair:'#503e3e',skin:'#d6a07b',shirt:'#7b9e92',pants:'#475463',shoes:'#443c40',style:'short'};
  const heads=new Map();
  function ovalRow(x,y,z,rx,ry) {
    return a=>[x+rx*Math.cos(a),y+ry*Math.sin(a),z];
  }
  function humanHead(m,L) {
    const B=(...v)=>m.ball(...v);
    const rows=(layers,color,n)=>m.sculpt(layers.map(v=>ovalRow(...v)),color,n);
    const stitch=(a,b,ra,rb,color)=>m.limb(a,b,ra,rb,color,6);
    // A narrow chin and a wider cheek plane let the features sit on the face.
    const elder=L.face==='elder',rival=L.face==='rival';
    const jaw=elder ? .42 : rival ? -.22 : L.beard ? .28 : 0;
    rows([[0,.75,31.9,.8,1.15],[0,.55,32.45,2.25+jaw,2.85],[0,.2,33.5,3.65+jaw,3.7],
      [0,.1,35.35,4.55,4.15],[0,0,37.6,4.85,4.4],[0,-.15,39.8,4.85,4.4],
      [0,-.35,41.4,4.15,3.8],[0,-.45,42.5,2.85,2.7],[0,-.45,42.95,.65,.65]],L.skin);
    for(const side of [-1,1]){
      B(side*4.65,-.02,35.95,.78,.85,1.22,L.skin);
      // The almond follows the cheek around each side, including in profile.
      const surface=(out,z,offset=0)=>[side*out,4.40*Math.sqrt(1-(out/4.88)**2)+offset,z];
      const lid=[surface(.79,37.45,.06),surface(1.50,37.94,.12),surface(2.45,38.02,.12),surface(3.08,37.8,.10),
        surface(2.48,37.18,.13),surface(1.55,37.12,.12)];
      m.face(side===1?lid:lid.reverse(),'#f1debf');
      B(side*2.05,4.17,37.54,.52,.31,.48,'#403b41',11);
      B(side*2.05-.13,4.43,37.71,.13,.09,.13,'#fff1d5',7);
      stitch([side*.93,4.47,37.56],[side*2.0,4.20,37.97],.09,.13,'#4c3835');
      stitch([side*2.0,4.20,37.97],[side*3.12,3.52,37.91],.13,.07,'#4c3835');
      const brow=elder ? .32 : rival ? .16 : 0;
      stitch([side*1.03,4.42,38.61+brow],[side*2.18,4.12,38.91+brow],.13,.20,L.hair);
      stitch([side*2.18,4.12,38.91+brow],[side*3.14,3.50,38.76],.20,.07,L.hair);
      if(elder)stitch([side*2.88,3.48,36.21],[side*3.67,2.92,36.48],.07,.04,'#b68872');
    }
    rows([[0,4.18,35.58,.40,.28],[0,4.37,35.86,.74,.64],[0,4.24,36.30,.55,.64],[0,4.20,37.48,.20,.19]],L.skin,10);
    if(L.beard){
      rows([[0,.55,31.55,1.2,1.65],[0,.4,32.25,2.8,3],[0,.28,33.55,3.85,3.78],
        [0,.18,34.40,4.27,3.98]],L.beard);
    }
    const smile=elder ? .25 : rival ? .16 : 0;
    stitch([-1.15,4.01,34.35+smile],[.05,4.19,34.22],.075,.12,'#955c53');
    stitch([.05,4.19,34.22],[1.16,4.00,34.37+smile],.12,.06,'#955c53');
    if(L.style!=='bald'){
      const tied=L.style==='bun'||L.style==='ponytail';
      const edge=a=>{
        const front=Math.max(0,Math.sin(a)),back=Math.max(0,-Math.sin(a));
        const lock=tied?0:1.15*Math.exp(-8*(Math.cos(a)+.40)**2)*front;
        return 36.35+front*(tied?3.9:3.35)-back*1.1-lock+.32*Math.cos(a);
      };
      const rim=(a,h,extra)=>[(4.96+extra)*Math.cos(a),-.25+(4.93+extra)*Math.sin(a),edge(a)+h];
      m.sculpt([a=>rim(a,0,0),a=>rim(a,.65,.22),ovalRow(-.10,-.40,40.9,5.17,4.95),
        ovalRow(-.27,-.57,42.2,4.35,4.2),ovalRow(-.53,-.64,43.18,2.89,2.65),
        ovalRow(-.58,-.66,43.58,.76,.70)],L.hair);
      if(!tied && L.style!=='long')for(const side of [-1,1]){
        rows([[side*4.54,1.54,35.92,.16,.24],[side*4.61,1.47,36.91,.43,.59],
          [side*4.70,1.06,38.17,.56,.91],[side*4.37,.69,39.75,.65,1.12]],L.hair,10);
      }
      if(L.style==='bun')B(.45,-4.12,41.8,2.73,2.65,2.65,L.hair,14);
      if(L.style==='ponytail')rows([[1.95,-6.15,30.55,.38,.56],[2.02,-7.09,32.85,1.28,1.33],
        [1.25,-6.96,35.58,1.73,1.91],[.64,-5.78,38.35,1.46,1.62],[0,-4.42,39.65,1.07,.97]],L.hair,14);
      if(L.style==='long')rows([[0,-2.75,28.95,2.95,1.55],[0,-2.95,30.5,4.55,2.34],
        [0,-2.95,34.7,4.70,2.65],[0,-2.4,38.8,4.41,2.76]],L.hair);
      if((L.rider&&!L.cap)||L.style==='spiky'){
        rows([[-2.04,4.17,37.85,.12,.12],[-1.75,4.44,38.97,.72,.43],[-.94,4.38,40.08,1.49,.76],
          [.16,3.69,41.16,2.03,1.25],[.87,2.43,42.25,2.04,1.70],[.93,1.44,43.1,1.48,1.35],
          [.71,.89,43.36,.68,.66]],L.hair,14);
        rows([[3.65,3.08,38.5,.14,.15],[3.35,3.18,39.65,.69,.55],
          [2.68,3.35,40.82,1.15,.71],[2.10,2.58,41.88,1.33,1.14],[1.51,1.72,42.58,.70,.74]],L.hair,12);
      }
    }
    if(L.glasses){
      const metal='#59515c';
      for(const side of [-1,1]){
        const rim=[[.44,4.73,37.52],[.82,4.65,38.07],[2,4.41,38.28],[3.16,3.87,38.11],[3.52,3.58,37.58],
          [3.13,3.92,36.75],[2.02,4.47,36.53],[1.0,4.73,36.72]].map(([x,y,z])=>[side*x,y,z]);
        rim.forEach((a,i)=>stitch(a,rim[(i+1)%rim.length],.14,.14,metal));
        stitch(rim[4],[side*4.87,.32,37.44],.14,.12,metal);
      }
      stitch([-.65,4.75,37.55],[.65,4.75,37.55],.14,.14,metal);
    }
    if(L.band){
      rows([[0,-.20,39.58,5.30,5.04],[0,-.25,40.43,5.40,5.17],[0,-.3,40.72,5.28,5.03]],L.band);
      stitch([-1.4,-4.8,40.1],[-2.70,-5.60,37.25],.80,.19,L.band);
    }
    if(L.cap||L.hat){
      const cloth=L.cap||L.hat;
      rows([[0,-.25,40.20,5.41,5.09],[0,-.3,40.9,5.49,5.18],[0,-.50,42.63,4.76,4.48],
        [0,-.64,43.67,L.hat?3.47:2.90,L.hat?3.13:2.70],[0,-.6,43.84,2.11,2]],cloth);
      if(L.rider){
        B(0,-.6,43.98,.58,.58,.35,L.stripe,8);
        stitch([-.97,4.81,41.68],[0,4.88,41.03],.24,.23,L.shirt);
        stitch([0,4.88,41.03],[1.28,4.51,42.48],.23,.2,L.shirt);
      }
      if(L.cap)B(0,3.55,40.16,4.95,3.25,.48,L.capFront||cloth,15);
      else {
        rows([[0,-.30,40.48,5.52,5.25],[0,-.32,41.17,5.49,5.19]],L.pack||'#a47f52');
        m.sculpt([a=>[7.03*Math.cos(a),6.75*Math.sin(a),40.15+.37*Math.cos(a*2)],
          a=>[7.13*Math.cos(a),6.82*Math.sin(a),40.40+.37*Math.cos(a*2)],
          ovalRow(0,-.2,40.65,5.22,5.06)],cloth,20);
      }
    }
  }
  function human(m,L,t,pose) {
    const B=(...v)=>m.ball(...v), bone=(...v)=>m.limb(...v);
    const walk=pose==='walk'||pose==='run', run=pose==='run';
    const stride=walk?Math.cos(t)*(run?1.18:1):0;
    const command=!walk && pose!=='idle' && pose!=='rest';
    const gesture=command?(.36+.64*Math.sin(t*.5)**2):0;
    // The body is lowest on heel strike. Each planted foot travels back at
    // constant speed, then clears the ground on its way to the next contact.
    const bob=walk?(1-Math.cos(t*2))*(run?.45:.28):command?Math.sin(t)*.18:0;
    const shift=walk?.46*Math.sin(t+.3):.26;
    const lean=run?1.45:walk?.68:L.face==='elder'?.46:.12;
    for(const side of [-1,1]) {
      const phase=(t/TAU+(side===1?0:.5))%1, stance=run?.46:.57;
      const swing=clamp((phase-stance)/(1-stance),0,1);
      const reach=run?7.65:6.25;
      const footY=walk ? reach*(phase<stance ? 1-2*phase/stance : -1+2*swing*swing*(3-2*swing)) : side*.62;
      const lift=walk ? Math.sin(Math.PI*swing)*(run?4.25:2.65) : 0;
      const roll=walk && phase<stance ? Math.max(0,phase/stance-.70)*3.3 : 0;
      const hip=[side*2.42+shift,side*stride*.65,17+bob];
      const knee=[side*2.43+shift*.4,footY*.53+1.4+lift*.66,9+.44*(bob+lift)];
      const ankle=[side*2.48,footY,2.05+lift+roll];
      bone(hip,knee,2.44,1.76,L.pants,9);bone(knee,ankle,1.77,1.20,L.pants,9);
      B(...knee,1.77,1.74,1.65,L.pants,8);
      bone(ankle,[ankle[0],ankle[1]-.16,ankle[2]+1.35],1.42,1.52,L.shoes,9);
      const toe=footY+.89;
      B(ankle[0],toe,1.52+lift+.4*roll,1.66,2.68,1.24,L.shoes,12);
      B(ankle[0],toe+.08,.68+lift+.23*roll,1.71,2.72,.43,L.soles||'#756d69',12);
      if(L.fastShoes)bone([ankle[0]+side*1.45,toe-.74,1.65+lift],[ankle[0]+side*1.48,toe+1.24,1.37+lift],.26,.18,L.stripe);
    }
    const torso=[[0,0,16+bob,4.65,3.05],[0,0,17+bob,4.90,3.35],[0,0,20.3+bob,4.32,3.02],
      [0,.10,25.5+bob,5.05,3.53],[0,0,28.55+bob,5.00,3.30],[0,0,30+bob,3.61,2.55],[0,0,30.55+bob,2.3,1.9]];
    for (const row of torso) {
      const height=(row[2]-16-bob)/15;
      row[0]+=shift*(1-.55*height);row[1]+=lean*height;
    }
    const cloth=L.coat||L.shirt;
    m.sculpt(torso.map(v=>ovalRow(...v)),cloth,16);
    // A visible hem and collar give the clothes an edge at walking scale.
    m.sculpt([[shift,0,16.3+bob,4.74,3.15],[shift,.03,17.05+bob,4.98,3.44]].map(v=>ovalRow(...v)),cloth,16);
    for(const side of [-1,1]) {
      bone([side*2.0+shift*.45,1.26+lean,30.35+bob],[side*2.85+shift*.45,2.78+lean,28.75+bob],.53,.34,cloth,8);
      bone([side*2.85+shift*.45,2.78+lean,28.75+bob],[side*1.18+shift*.45,3.34+lean,27.7+bob],.34,.20,L.stripe||cloth,8);
    }
    if(L.coat){
      // Inset shirt between the two lapels of the open jacket.
      m.sculpt(torso.slice(1,-1).map(([x,y,z,rx,ry],i)=>a=>[x+(i===4?1.48:1.15)*Math.cos(a),y+ry-.14+.37*Math.sin(a),z]),L.shirt,10);
    }
    if(L.pack){
      B(0,-3.37,23+bob,3.49,1.95,4.46,L.pack,12);
      if(L.rider){
        B(0,-4.85,24.7+bob,3.10,.78,1.95,'#d39247',10);
        bone([0,-5.6,24.6+bob],[0,-5.55,22.65+bob],.46,.42,'#51392c');
      }
      bone([-3.45,2.24,28.85+bob],[.18,3.68,23.95+bob],.47,.48,L.pack);
      bone([.18,3.68,23.95+bob],[3.6,2.38,18.95+bob],.48,.45,L.pack);
    }
    if(L.mantle){
      m.sculpt([[0,-2.75,16.3+bob,5.25,1.52],[0,-2.38,21+bob,5.15,1.90],[0,-1.43,27.25+bob,5.78,3.12],
        [0,-.48,29.70+bob,4.75,3.37],[0,-.20,30.8+bob,2.65,2.3]].map(v=>ovalRow(...v)),L.mantle);
      B(.85,2.72,29.40+bob,.68,.43,.69,L.stripe||'#dcc18d');
    }
    for(const side of [-1,1]) {
      const active=command && (side===1 || ['brace','rally','cross','release'].includes(pose));
      const reach=active?gesture*(pose==='brace'?4:8):0, raise=active?gesture*(pose==='rally'?16:pose==='aside'?11:8):0;
      const swing=side*stride;
      const sh=[side*4.55+shift*.45,lean-swing*.44,28.25+bob];
      const el=[side*(5.38+reach*.2),lean-.74-swing*(run?3:1.72)+reach*.5,23.3+bob+raise*.5];
      const hand=[side*(5.10+reach*.28),lean+.9-swing*(run?4.8:3.12)+reach,19.1+bob+(run?1.9:0)+raise];
      if(active) {
        if(pose==='cross'){hand[0]=side*(5-9*gesture);hand[1]=4;hand[2]=23+5*gesture;}
        if(pose==='salute'){hand[0]=4.8;hand[1]=1+3*gesture;hand[2]=23+14*gesture;}
        if(pose==='cut'){hand[0]=side*(8-6*gesture);hand[1]=2+8*gesture;hand[2]=30-6*gesture;}
        if(pose==='release'){hand[0]=side*(3+6*gesture);hand[1]=2+5*gesture;hand[2]=25+3*gesture;}
        if(pose==='ready'){hand[0]=side*5;hand[1]=2+gesture;hand[2]=21+gesture;}
      }
      const sleeve=L.coat||L.shirt;
      m.sleeve(sh,el,sleeve);bone(el,hand,1.49,1.03,L.coat||L.skin);
      B(...hand,1.01,1.14,1.40,L.gloves||L.skin);
      B(hand[0]-side*.70,hand[1]+.35,hand[2]+.26,.55,.61,.87,L.gloves||L.skin,8);
    }
    B(shift*.45,lean*.64,31.3+bob,1.94,1.81,2.49,L.skin);
    // A stride moves the head as a single rigid part. Reuse its projected
    // geometry across walk and coaching frames, with the same depth test as the body.
    const key=JSON.stringify(L)+'|'+m.rotation+'|'+m.pitch;
    let faces=heads.get(key);
    if(!faces){
      const head=new Mesh(m.rotation,m.pitch);
      humanHead(head,L);faces=head.faces;
      if(heads.size>=32)heads.delete(heads.keys().next().value);
      heads.set(key,faces);
    }
    const hx=shift*.45*m.cos-lean*.64*m.sin,hy=shift*.45*m.sin+lean*.64*m.cos;
    const ahead=s*hx+c*hy;
    m.head={faces,x:c*hx-s*hy,y:m.pitch*ahead-m.up*bob,depth:m.up*ahead+m.pitch*bob};
    if(L.rider) {
      m.sculpt([a=>[3.96*Math.cos(a),3.18*Math.sin(a),29.90+bob-.81*Math.sin(a+.45)],
        a=>[4.18*Math.cos(a),.12+3.43*Math.sin(a),30.84+bob-.44*Math.sin(a+.45)],
        ovalRow(0,0,32.19+bob,3.43,2.86),ovalRow(0,0,32.37+bob,2.79,2.43)],L.stripe);
      bone([-2.2,-2.6,31+bob],[-5.4,-7-stride,27.5+bob],1.9,.55,L.stripe);
    }
  }
  const families={
    shellby:'shell',rippleshell:'shell',tidecannon:'shell',sprigby:'bulb',sprigbud:'bulb',sprigbloom:'bulb',
    cindle:'drake',cinderclaw:'drake',cindragon:'drake',breezlet:'bird',kitewing:'bird',gustfeather:'bird',gullduck:'duck',
    puddlin:'duck',flarecub:'fox',lumicoil:'fox',zappip:'mouse',raivolt:'mouse',geodon:'serpent',tidewyrm:'serpent',tidalune:'serpent',
    pebbit:'stone',gravelor:'stone',glimmet:'cocoon',beetlebop:'bug',silkwing:'butterfly',mossle:'sprout',petalynx:'bell',
    frostlet:'seal',glacia:'saur',tidefin:'fish',amperoo:'magnet',magnetrio:'magnet',cragg:'fossil',snowdrowse:'clam',
    kilnox:'pony',solmane:'lion',stormhowl:'wolf'
  };
  function critter(m,id,color,accent,t,pose) {
    const f=families[id],B=(...v)=>m.ball(...v),bone=(...v)=>m.limb(...v), peaked=(a,b,r,col)=>bone(a,b,r,.18,col,6);
    const walking=pose==='walk'||pose==='run',step=walking?Math.sin(t):0,hit=pose==='cast'?Math.sin(t*.5)**2:0;
    const quad=['shell','bulb','fox','pony','wolf','lion','saur'].includes(f);
    const bob=(walking?Math.abs(step)*(quad?.32:.8):0)+(pose==='rest'?-1:0);
    const leaf=(a,b,r,col)=>{const mid=a.map((v,i)=>v+(b[i]-v)*.52);bone(a,mid,.7,r,col,5);peaked(mid,b,r,col);};
    const eye=(x,y,z,size=1.35)=>{B(x,y,z,size,size*.72,size*1.18,'#303c43',8);B(x-.18,y+.56*size,z+.42*size,size*.37,size*.27,size*.37,'#fff6d7',6);};
    const head=(y,z,w=5.4,h=5.2,col=color)=>{B(0,y,z,w,w*.84,h,col,11);for(const side of [-1,1])eye(side*w*.58,y+w*.64,z+h*.13,w*.22);};
    const feet=(y,z,rx=2.6)=>{for(const side of [-1,1]) for(const end of (quad?[-1,1]:[1])) {
      const x=side*(quad?4.2:3),p=y+(quad?end*4:0),v=step*side*end;
      bone([x,p,z+bob],[x,p+v*2,2+Math.max(0,v)],rx*.8,rx*.6,color);
      B(x,p+v*2+.7,1.5+Math.max(0,v),rx,rx*1.22,1.5,color,7);
    }};
    const ears=(y,z,h,col=color)=>{for(const a of [-1,1])peaked([a*3.4,y,z],[a*5,y-1,z+h],2.15,col);};
    const tail=(col=color)=>{bone([0,-4,6+bob],[1,-9,6+bob],2.5,1.7,col);bone([1,-9,6+bob],[step,-12,10+bob+hit*2],1.7,.7,col);};
    if(f==='shell'||f==='bulb') {
      feet(-.5,6,2.35);B(0,0,6.3+bob,6.4,7.8,4.3,color);
      head(6+hit*2,7.9+bob,5.1,4.2);if(f==='bulb'){
        ears(5,10.4+bob,3.4);B(0,-2,9.2+bob,5.4,5.9,3.5,accent);
        for(let i=0;i<5;i++){const a=i*TAU/5;leaf([Math.cos(a)*2,-2+Math.sin(a)*2,9+bob],[Math.cos(a+1)*1.5,-2+Math.sin(a+1),16+bob],2.8,i%2?accent:'#74ac59');}
        for(const a of [-1,1])B(a*3.8,5.7,10.65+bob,1.5,1.2,.53,'#429c89',6);
        if(id!=='sprigby')for(let i=0;i<6;i++)B(Math.cos(i)*2.5,-2+Math.sin(i)*2.5,15+bob,2.4,2.4,1.5,'#dc8c91');
      } else {
        B(0,-1,8+bob,6.9,7.45,4.65,'#f2d799');B(0,-1.2,9.2+bob,6.35,7.1,4.5,'#a77049',10);
        for(let i=0;i<7;i++){const a=i*TAU/6;B(i?Math.cos(a)*3.8:0,-1+(i?Math.sin(a)*4.3:0),(i?12.2:13.3)+bob,2.1,2.3,.72,'#bd8b56',6);}
        tail();if(id==='tidecannon')for(const a of [-1,1])bone([a*4,-3,11],[a*4,0,16],1.8,1.7,'#9bb0b5');
      }
    } else if(f==='drake'||f==='mouse'||f==='duck') {
      feet(0,6);B(0,0,7+bob,5,5,6,color);B(0,3.2,6+bob,3.5,2.1,4.3,f==='mouse'?color:'#f4d9a0');
      head(1.7+hit*1.4,14+bob,5.35,4.8);
      for(const a of [-1,1])bone([a*4,1,9+bob],[a*(5.5+hit),3+step*a+hit*3,7+bob+hit*4],1.5,1.2,color);
      if(f==='duck') {B(0,6,12.7+bob,3.3,2.5,1.35,accent);peaked([0,1,18],[.7,-1,21],1,'#655344');}
      else if(f==='drake') {tail();leaf([0,-12,9+bob],[1,-12,17+bob+hit*2],2.6,'#ef8846');B(.5,-12,12+bob,1.4,1.3,2.4,'#ffcc65');if(id!=='cindle')ears(1,17,3.5);}
      else {ears(1,17+bob,6,accent);for(const a of [-1,1])B(a*4,4,13+bob,1.5,1.1,1.4,'#d7684f');bone([0,-3,5],[1,-7,11],1.2,1.6,accent);peaked([1,-7,11],[0,-11,14],2.5,color);}
      if(id==='cindragon')for(const a of [-1,1])leaf([a*3,-2,12],[a*12,-6,18],3.4,'#53999b');
    } else if(['fox','wolf','lion','pony','saur'].includes(f)) {
      feet(0,7);B(0,0,8+bob,5.4,7.8,4.1,color);const h=f==='pony'||f==='saur'?15:11;
      bone([0,3,8+bob],[0,6,h+bob],3.2,3,color);head(6+hit,h+bob,4.6,4.3);ears(5,h+2+bob,4);
      if(f==='lion')for(let i=0;i<8;i++)B(Math.cos(i*TAU/8)*4.2,4,h+Math.sin(i*TAU/8)*4,2.5,2.2,2.5,accent);
      for(let i=0;i<(f==='fox'?4:1);i++)leaf([0,-5,7+bob],[(i-1.5)*(f==='fox'?2:0),-12,12+i%2+bob],2.5,accent);
      if(f==='saur')B(0,-1,11,5,6,3,accent);
    } else if(f==='bird'||f==='butterfly'||f==='fish') {
      const flap=Math.sin(t)*(walking||hit?3:1.2);B(0,0,8+bob,3.8,6.5,3.8,color);head(4.2,10+bob,3.65,3.5);
      for(const a of [-1,1]){leaf([a*2,0,9+bob],[a*(f==='butterfly'?11:12),-3.5,11+flap+hit*4],3.2,accent);
        if(f!=='fish')leaf([a*2,-1,8],[a*8,-6,7+flap],2.3,color);}
      peaked([0,6.6,9.5],[0,10.1,9.1],1.9,'#d5a454');
      for(const a of [-1,1])leaf([0,-4,7],[a*3,-11,8.5],1.6,accent);
      if(id==='kitewing'||id==='gustfeather')peaked([0,4,12],[0,0,16],2,accent);
    } else if(f==='serpent'||f==='bug') {
      for(let i=0;i<6;i++){const r=(6-i)*.64+1;B(Math.sin(i*.8+t*.2)*i*.56,2-i*2.9,3+(5-i)*(f==='serpent'?1.4:.5)+bob,r,r*1.12,r,color,f==='serpent'?7:10);}
      head(3.8,11+bob,4.5,4.1);peaked([0,3,14],[0,2,18],1.7,f==='bug'?'#cf7064':accent);
    } else if(f==='magnet') {
      head(0,8,5.4,5.3);for(const a of [-1,1]){bone([a*4,0,8],[a*8,0,8],1.7,1.7,accent);bone([a*8,0,8],[a*8,3,8],1.65,1.65,a===1?'#ca665c':'#5c83a7');}
      if(id==='magnetrio')for(const a of [-1,1])B(a*5,-1,12,3,3,3,color);
    } else if(f==='sprout'||f==='bell'||f==='cocoon'||f==='clam'||f==='fossil'||f==='stone'||f==='seal') {
      const shell=f==='clam'||f==='fossil';
      if(f==='seal'){B(0,-1,5,4.6,8.4,4.5,color);head(4,9,4.6,4.4);peaked([0,4,12],[0,5,15],1.3,accent);}
      else {B(0,0,7+bob,6.2,5.4,(f==='cocoon'?8:5.6),shell?accent:color,f==='stone'?7:10);
        for(const a of [-1,1])eye(a*2.1,4.65,8.1+bob,1.05);}
      if(f==='fossil'||f==='clam')B(0,-2,10+bob,6.3,4.4,5.5,color,8);
      for(const a of [-1,1]){if(f==='stone'){bone([a*4,0,7],[a*8,1,7+hit*4],2.2,2.3,accent);B(a*9,2,7+hit*4,3,3,3,color,6);}
        else if(f!=='cocoon') B(a*3,1+step*a,1.2,2.1,3,1.6,f==='fossil'?'#78b6c5':color);}
      if(f==='sprout'||f==='bell')for(let i=0;i<5;i++){const a=i*TAU/5;leaf([0,0,11+bob],[Math.cos(a)*6,Math.sin(a)*6,16+(i%2)*2+bob],2,accent);}
    }
  }
  const poses=new Map(), heights=new Map(), palette=new Map(),directions=['down','right','up','left'];
  function renderCharacter(id,L,dir,pose,frame,resolution=2.15) {
    const costume=L?JSON.stringify(L):id, key=[costume,dir,pose,frame,resolution].join('|');
    if(poses.has(key))return poses.get(key);
    const angle=typeof dir==='number'?dir*Math.PI/4:-Math.max(0,directions.indexOf(dir))*Math.PI/2,m=new Mesh(angle);
    if(L||id==='rider')human(m,L||rider,frame*TAU/(pose==='walk'||pose==='run'?16:10),pose);
    else {const cols=palette.get(id)||['#74b7a0','#99ab6c'];critter(m,id,...cols,frame*TAU/10,pose);}
    const art=(L||id==='rider')?m.bake(2.7,.56):m.bake(resolution);
    if(poses.size>880)poses.delete(poses.keys().next().value);
    poses.set(key,art);return art;
  }
  function drawActor(canvas,id,L,dir,pose,frame,h) {
    const key=(L?JSON.stringify(L):id)+'|'+dir;
    if(!heights.has(key)) heights.set(key,Math.max(1,renderCharacter(id,L,dir,'idle',0).h-2));
    const art=renderCharacter(id,L,dir,pose,frame);
    const ctx=canvas.getContext('2d'),w=canvas.width,H=canvas.height,k=h/heights.get(key);
    ctx.clearRect(0,0,w,H);ctx.drawImage(art.canvas,w/2+art.x*k,H*.81+art.y*k,art.w*k,art.h*k);
  }
  function paintSprite(sprite,frame) {
    const {actor,model,id}=sprite,n=actor.walkFrames||40,idle=8*n;
    let pose='idle',direction=0,index=0;
    if(id==='rider'&&frame>=340) {
      const slot=Math.floor((frame-340)/16);
      direction=slot%4;pose=['ready','point','brace','rally'][Math.floor(slot/4)]||'ready';index=Math.floor((frame-340)%16*10/16);
    } else if(frame<idle) {
      const row=Math.floor(frame/n);direction=row%4;pose=row>=4?'run':'walk';index=Math.floor((frame%n)*(id==='rider'?16:10)/n);
    } else if(frame<idle+8) {direction=(frame-idle)%4;pose=frame>=idle+4?'rest':'idle';}
    else {direction=Math.floor((frame-idle-8)/16)%4;index=Math.floor((frame-idle-8)%16*10/16);pose='cast';}
    const facing=sprite.heading??directions[direction],key=pose+facing+'-'+index;
    if(key===sprite.modelFrame)return;
    sprite.modelFrame=key;drawActor(model,id,id==="rider"&&sprite.shoes?shodRider:null,facing,pose,index,model.height*.64);
  }
  const portraits=new Map();
  function portraitFor(L) {
    const key=JSON.stringify(L);
    let art=portraits.get(key);
    if(!art){
      // Use the same dressed model at eye level for the dialogue close-up.
      const mesh=new Mesh(-.26,.18);
      human(mesh,L,0,'idle');
      const bust=mesh.bake(14,.40),span=20.5;
      art=document.createElement('canvas');art.width=art.height=160;
      const ctx=art.getContext('2d'),k=art.width/span;
      ctx.imageSmoothingQuality='high';
      ctx.drawImage(bust.canvas,(bust.x+span/2)*k,(bust.y+44.70)*k,bust.w*k,bust.h*k);
      if(portraits.size>=96)portraits.delete(portraits.keys().next().value);
      portraits.set(key,art);
    }
    return art;
  }
  function preparePortrait(look) {
    portraitFor({...humanDefaults,...look});
  }
  function preparePerson(look,dir="down") {
    renderCharacter("human",{...humanDefaults,...look},dir,"idle",0);
  }
  function Person({look,dir='down',size=32,walking,coaching,portrait=false,cycle=.62,cueSeconds=.85}) {
    const ref=React.useRef(null);
    React.useLayoutEffect(()=>{
      const el=ref.current,L={...humanDefaults,...look};
      if(portrait){
        const ctx=el.getContext('2d');
        ctx.clearRect(0,0,el.width,el.height);
        ctx.drawImage(portraitFor(L),0,0);
        return;
      }
      const pose=walking?'walk':coaching||'idle';
      const draw=i=>drawActor(el,'human',L,dir,pose,i,el.height*.64);
      draw(0);
      if(pose==='idle'||matchMedia('(prefers-reduced-motion: reduce)').matches)return;
      const frames=walking?16:10;
      let frame=0;const timer=setInterval(()=>draw(++frame%frames),1000*(walking?cycle:cueSeconds)/frames);
      return ()=>clearInterval(timer);
    },[look,dir,walking,coaching,cycle,cueSeconds,portrait]);
    if(portrait)return React.createElement('canvas',{ref,width:160,height:160,'aria-hidden':true,'data-model':'person-portrait',style:{display:'block',width:size,height:size,maxWidth:'100%',objectFit:'contain'}});
    return React.createElement('span',{'aria-hidden':true,'data-model':'person','data-command':coaching,style:{display:'inline-block',position:'relative',width:size,height:size*1.25,verticalAlign:'top'}},
      React.createElement('canvas',{ref,width:128,height:128,style:{position:'absolute',maxWidth:'none',width:size*1.8,height:size*1.8,left:-size*.4,top:size*(1.2-1.8*.81)}}));
  }
  const propLists=new WeakMap();
  const sightSamples=[-.68,0,.68].flatMap(dx=>[.10,.33,.57,.83,.97].map(dy=>[dx,dy]));
  function clearSight(root,targets,matrix,viewportWidth) {
    if(!root)return;
    let list=propLists.get(root);
    if(!list || list.map!==root.dataset.isoWorld || list.dressing!==root.dataset.dressing){
      list={map:root.dataset.isoWorld,dressing:root.dataset.dressing,items:Array.from(root.querySelectorAll('[data-mesh]:not([data-mesh="cliff"],[data-mesh="grass-clump"],[data-mesh="water-lily"])'),el=>{
        const x=+el.dataset.footX,y=+el.dataset.footY,p=project(x,y);
        const [left,top,width,height]=el.dataset.meshBounds.split(',').map(Number);
        const label=el.querySelector(".iso-landmark-label");
        return {el,img:el.firstElementChild,p,width,height,label,labelHalf:label ? label.offsetWidth/2 : 0,scale:width/parseFloat(el.firstElementChild.style.width),left:p.x+left,right:p.x+left+width,top:p.y+top,bottom:p.y+top+height};
      })};propLists.set(root,list);
    }
    // Use the target camera once per stride, without polling DOM bounds.
    const camera=matrix && new DOMMatrixReadOnly(matrix);
    const zoom=camera && Math.hypot(camera.a,camera.c);
    const points=targets.map(e=>({...project(e.x,e.y),half:e.half||17,height:e.height||52}));
    for(const item of list.items) {
      // A low counter intentionally covers the shopkeeper’s shoes.
      const service=item.el.dataset.mesh==="register" || item.el.dataset.mesh==="counter";
      // Other regions use individual DOM props. Only soften the patch
      // immediately over a body. A whole house must never blink out.
      const masks=[];
      let lift=0,shift=0;
      const half=item.labelHalf*item.scale;
      if(item.label && zoom && viewportWidth){
        const center=camera.e+item.p.x*zoom, margin=half*zoom+6;
        if(center+margin>0 && center-margin<viewportWidth)
          shift=(Math.max(margin,Math.min(viewportWidth-margin,center))-center)/zoom;
      }
      for(const p of points){
        if(item.label && Math.abs(p.x-item.p.x-shift)<half+p.half &&
            p.y>item.top-21 && p.y-p.height<item.top-5)
          lift=Math.max(lift,item.top-p.y+p.height);
        if(service || p.y>=item.p.y+1 || p.x+p.half<=item.left || p.x-p.half>=item.right ||
           p.y<=item.top || p.y-p.height>=item.bottom)continue;
        const test=pickSurfaces.get(item.img);
        if(typeof test==="function" && !sightSamples.some(([dx,dy])=>
          test((p.x+dx*p.half-item.left)/item.width,(p.y-dy*p.height-item.top)/item.height)))continue;
        const x=(p.x-item.left)*100/item.width, y=(p.y-p.height*.47-item.top)*100/item.height;
        masks.push("radial-gradient(ellipse "+(p.half*114/item.width)+"% "+(p.height*65/item.height)+
          "% at "+x+"% "+y+"%, #0005 45%, #000 100%)");
      }
      const mask=masks.join(",");
      if(item.mask!==mask){
        item.img.style.maskImage=mask;
        item.img.style.maskComposite=masks.length>1?"intersect":"";
        item.mask=mask;
      }
      if(item.label && (item.lift!==lift || item.shift!==shift)){
        item.label.style.translate=(shift || lift) ? shift/item.scale+"px "+(-lift/item.scale)+"px" : "";
        item.lift=lift;item.shift=shift;
      }
    }
  }
  function projectEffect(f) {
    const point=p=>({...p,...project(p.x,p.y)});
    const effect={...f};
    for(const k of ['at','from','to']) if(f[k])effect[k]=point(f[k]);
    if(f.kind==='stream')effect.f={...f.f,from:point(f.f.from),to:point(f.f.to)};
    return effect;
  }
  return {Context,Person,preparePerson,preparePortrait,riderLook:rider,Prop,targetAt,clearSight,projectEffect,camera,project,unproject,lift,ground,screen,depth,inverse,upright,paintSprite,
    setPalette:creatures=>creatures.forEach(c=>palette.set(c.id,[c.color,c.color2]))};
})();
