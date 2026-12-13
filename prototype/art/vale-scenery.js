// Painted scenery registered to the fixed isometric camera. Bounds are in
// projected world pixels relative to the prop's foot on the map.
const ValeScenery = (() => {
  const bounds = {
    'bench': [-21,-33.36,42,37.91],
    'lantern': [-17.71,-43.65,23,45.47],
    'herb-bed': [-20.5,-26.73,41,30.37],
    'ferry': [-36,-67.74,72,76.98],
    'forge': [-25,-44.88,50,51],
    'ranger-log': [-22,-27.81,44,31.6],
    'cairn': [-16.5,-35.41,33,40.24],
    'summit-arch': [-31,-64.05,62,72.78],
    'journal-desk': [-18.5,-35.6,37,40.46],
    'tea-table': [-16,-26.66,32,30.3],
    'bookcase': [-17,-35.45,34,40.28],
    'bed': [-23,-39.39,46,44.76],
    'stock-shelf': [-16,-36.12,32,41.04],
    'register': [-16,-30.71,32,34.9],
    'healer': [-16.5,-30.52,33,34.68],
    'plant': [-11.5,-21.47,23,24.4],
    'training-rack': [-19.5,-37.55,39,42.67],
    'dojo-drum': [-15.5,-27.79,31,31.58],
    'tent': [-23,-37.85,46,43.01],
    'telescope': [-16,-39.86,32,45.3],
    'grass-0': [-19.5,-20,39,22.5],
    'grass-1': [-20,-21.5,40,24],
    'grass-2': [-18,-16.5,36,18.5],
    'home': [-43.5, -95.5, 91, 121],
    'mart': [-60.5, -116.5, 117, 148],
    'rest': [-86.5, -120.5, 169, 164],
    'dojo': [-87.5, -121.5, 171, 166],
    'bush': [-17, -16.83, 34, 17.93],
    'berry-ripe': [-17, -16.83, 34, 17.93],
    'hedge': [-20, -19.01, 40, 20.41],
    'fern': [-10.5, -15.4, 21, 16.8],
    'pine': [-18, -48.77, 36, 50.27],
    'oak': [-22, -45, 44, 46.5],
  };
  const images = {
    'frost-rest': 'art/scenery/frost-rest.webp',
    'frost-dojo-c7': 'art/scenery/frost-dojo-c7.webp',
    'bench': 'art/scenery/bench.webp',
    'lantern': 'art/scenery/lantern.webp',
    'herb-bed': 'art/scenery/herb-bed.webp',
    'ferry': 'art/scenery/ferry.webp',
    'forge': 'art/scenery/forge.webp',
    'ranger-log': 'art/scenery/ranger-log.webp',
    'cairn': 'art/scenery/cairn.webp',
    'summit-arch': 'art/scenery/summit-arch.webp',
    'journal-desk': 'art/scenery/journal-desk.webp',
    'tea-table': 'art/scenery/tea-table.webp',
    'bookcase': 'art/scenery/bookcase.webp',
    'bed': 'art/scenery/bed.webp',
    'stock-shelf': 'art/scenery/stock-shelf.webp',
    'register': 'art/scenery/register.webp',
    'healer': 'art/scenery/healer.webp',
    'plant': 'art/scenery/plant.webp',
    'training-rack': 'art/scenery/training-rack.webp',
    'dojo-drum': 'art/scenery/dojo-drum.webp',
    'tent': 'art/scenery/tent.webp',
    'telescope': 'art/scenery/telescope.webp',
    'lantern-lit': 'art/scenery/lantern-lit.webp',
    'coast-grass-0': 'art/scenery/coast-grass-0.webp',
    'coast-grass-1': 'art/scenery/coast-grass-1.webp',
    'coast-grass-2': 'art/scenery/coast-grass-2.webp',
    'coast-hedge': 'art/scenery/coast-hedge.webp',
    'coast-fern': 'art/scenery/coast-fern.webp',
    'coast-oak': 'art/scenery/coast-oak.webp',
    'coast-pine': 'art/scenery/coast-pine.webp',
    'ridge-grass-0': 'art/scenery/ridge-grass-0.webp',
    'ridge-grass-1': 'art/scenery/ridge-grass-1.webp',
    'ridge-grass-2': 'art/scenery/ridge-grass-2.webp',
    'ridge-hedge': 'art/scenery/ridge-hedge.webp',
    'ridge-fern': 'art/scenery/ridge-fern.webp',
    'ridge-oak': 'art/scenery/ridge-oak.webp',
    'ridge-pine': 'art/scenery/ridge-pine.webp',
    'woods-grass-0': 'art/scenery/woods-grass-0.webp',
    'woods-grass-1': 'art/scenery/woods-grass-1.webp',
    'woods-grass-2': 'art/scenery/woods-grass-2.webp',
    'woods-hedge': 'art/scenery/woods-hedge.webp',
    'woods-fern': 'art/scenery/woods-fern.webp',
    'woods-oak': 'art/scenery/woods-oak.webp',
    'woods-pine': 'art/scenery/woods-pine.webp',
    'frost-grass-0': 'art/scenery/frost-grass-0.webp',
    'frost-grass-1': 'art/scenery/frost-grass-1.webp',
    'frost-grass-2': 'art/scenery/frost-grass-2.webp',
    'summit-grass-0': 'art/scenery/summit-grass-0.webp',
    'summit-grass-1': 'art/scenery/summit-grass-1.webp',
    'summit-grass-2': 'art/scenery/summit-grass-2.webp',
    'summit-hedge': 'art/scenery/summit-hedge.webp',
    'summit-fern': 'art/scenery/summit-fern.webp',
    'summit-oak': 'art/scenery/summit-oak.webp',
    'summit-pine': 'art/scenery/summit-pine.webp',
    'grass-0': 'art/scenery/grass-0.webp',
    'grass-1': 'art/scenery/grass-1.webp',
    'grass-2': 'art/scenery/grass-2.webp',
    'home': 'art/scenery/home.webp',
    'mart': 'art/scenery/mart.webp',
    'rest': 'art/scenery/rest.webp',
    'dojo-c1': 'art/scenery/dojo-c1.webp',
    'dojo-c2': 'art/scenery/dojo-c2.webp',
    'dojo-c3': 'art/scenery/dojo-c3.webp',
    'dojo-c4': 'art/scenery/dojo-c4.webp',
    'dojo-c5': 'art/scenery/dojo-c5.webp',
    'dojo-c6': 'art/scenery/dojo-c6.webp',
    'dojo-c7': 'art/scenery/dojo-c7.webp',
    'dojo-c8': 'art/scenery/dojo-c8.webp',
    'bush': 'art/scenery/bush.webp',
    'berry-ripe': 'art/scenery/berry-ripe.webp',
    'hedge': 'art/scenery/hedge.webp',
    'fern': 'art/scenery/fern.webp',
    'pine': 'art/scenery/pine.webp',
    'frost-pine': 'art/scenery/frost-pine.webp',
    'oak': 'art/scenery/oak.webp',
  };
  // Alpha occupancy at two world pixels per sample. This also works when
  // opening the source HTML straight from disk without canvas image readback.
  const silhouettes = {
    'summit-arch': [39,46,"AAABAAAAgDgAAABAHgAAAP8PAAAAEQ8AAAAIAAAAAAQAAAAADzAAYOAfGAAw+D8YADD+H3wAeP8P/gP8/w//A/n/nxwC+P9PHID+/y8cgP/9FzzgP/wPIOAf/AcA/Af+AwD+A/4BgP8A/gHAf4D/AfA/gO8A8D/AfwDwD+AfAPgH8A8A/gP4BwD+AfwDgP8A/gHgfwD/APA/gP8A/B/AfwD3/+E/AP///3/A////P+D///8/8P///x/4//P/D/7/+f0H+H/8/wMADv7/AQAA/38AAAD8HwAAAPwHAAAA8AAA"],
    'journal-desk': [24,26,"AAAMAAAWQIAHeMAvcOAvMMAv8MEn8I83+P8w/P9//v////////9//v9//v9//v9/5v9/ZvxvfuAnDgAnBAA2BAA+BAAGAAACAAACAAAC"],
    'tea-table': [20,19,"AAQA4AXgX4D/D/7/8/9//////////+////7/x/8/7P/DMiYMYMMAJghAAAAGAEAA"],
    'bookcase': [22,26,"MAAA/gDg/wP8/wf//9///+////n/f/7/n///5////f9///+f///n///5/3/+/5///+f///n/f/7/n///B/7/AfA/AMAHAIAB"],
    'bed': [29,28,"AIABAAAwDgAA/gMAwP8AAPi/AAD/PwDg/wcA/v8A8P8fwP//A/j/f8D//w/+///h//8/////5////////////7////+D//8/8P//Af7/H8D9/wAQ/g8AAP4AAAAHAADgAAAADAAA"],
    'stock-shelf': [20,26,"GADADwD+H+D/////5/9//v/n/3/+/+f/f/7/5/9//v/n/3/+/+f/f/7/5/9//v/n/3////f//8P/D8D/AIADABg="],
    'register': [20,22,"gAMA/ADADwD+A/AfAP8A+B/g/w////f///7/5/9//v/n/3/+/+f/f/7/5/9//v8H/n8A/AEADg=="],
    'healer': [21,22,"wAEA/hzwvwv+/8P/f/j/D///8//////P///5/z///+f///z/n///8/9//v/P///Z/w8A/wAAHgAAAw=="],
    'plant': [15,16,"gARwA7aHfwH/c//j//7f+W/8D/wD/QA+AB+AD4AH"],
    'training-rack': [25,27,"wAAA4AEAwAcA+P+A4/+/B/7/Dzz/n3/gP/4A/OEf+MHz5/kH/oMfwB/+hz88fh78wT/4P/z4///x///A///B///P9/+fB/4/AMA/AAAfAAAeAAAcAA=="],
    'dojo-drum': [20,20,"4AeA/wP8f8D/B/7/4P8P/v/g/w/+f+D/B/4/4P8H/H/gfgfuf+D/B/9/IB4G4AAADgA="],
    'tent': [29,27,"AAAKAACAAAAAGAAAxQMAoP4AAPwfAID/BwDw/wEA/z8A4P8PAP7/AeD/fwD8/x/A//8D+P//gP//P/j//x/////z//+f////8f//H/7//wP//w+A+P8AAPAfAAD8AwAAAAA="],
    home: [46,61,"AAAAAAAAAAAAfAAAAACAHwAAAADwHwAAAAD8BwAAAAD/AAAAAOA/AAAAAP4PAAAA4P8DAAAA/v8AAADg/z8AAAD//x8AAPD//w8AAP///wMAwP///wEA+P///wAA////vwDg////vwD8////f4D/////H/D/////A/7/////w///////8f////8//v////+f///////H///////h/////z/4/////wP+/////4P/////f+D/////H/j/////A/7/////gf////8/4P////8P+P////8D/v/////A/////z/w/////w/8/////wP//////8D/////P/D/////D/z/////A///////wP////8/8P////8P/P////8D/v///z8A/////wcA////fwAA////BwCA//9/AAAA/v8PAAAA/v8AAAAA/g8AAAAA/wEAAAAAHwAAAACAAwAAAAAAAAAA"],
    mart: [59,74,"AAAAAAAAAAAAAMADAAAAAADwPwAAAAAAwP8DAAAAAID/fwAAAAAA/v8HAAAAAPj/fwAAAADg//8HAAAA4P//fwAAAID///8HAAAA/v//fwAAAPz///8HAADw////fwAA4P////8HAMD/////fwAA//////8HAPj/////fwDg//////8HAP//////fwDw//////8HAP//////fwD4//////8HwP//////fwD+//////8D8P//////P8D///////8D////////P/z////////j////////H//////////x////////D////////3/4////////g////////x/8//////9/4P///////wP///////8P+P//////f8D///////8D/v//////H/D////////g////////h////////z/4////////4f///////w////////9/+P///////8P///////8f/P///////+D///////8H////////P/j////////B////////D/7//////3/g////////A/7//////x/A////////APz//////weA//////8/APD//////wEA/v////8fAMD//////wAA/P////8HAID/////DwAA8P///x8AAAD+//9/AAAAwP///wAAAAD4//8BAAAAgP//AwAAAADw/w8AAAAAAP4fAAAAAADAPwAAAAAAABgAAAAAAAAAAAAA"],
    rest: [85,82,"AAAAAAAAAAAAAAAAAAAAAADwAAAAAAAAAAAAAB4AAAAAAAAAAADgAwAAAAAAAAAAAP8AAAAAAAAAAAD4PwAAAAAAAADw//8PAAAAAAAAAP///wcAAAAAAAD4////AQAAAAAA8P///38AAAAAAOD/////HwAAAADg//////8HAAAAgP///////wEAAAD///////9/AAAA/v///////x8AAPz/////////BwD8//////////8BwP///////////wD4//////////8/AP7//////////w+A////////////B/D///////////8A/P//////////fwD+//////////8/wP///////////wfw////////////Af7//////////z/A////////////A/j//////////38A////////////D+D//////////38A/P//////////H4D///////////8B8P//////////PwD+//////////8HgP//////////fwDw//////////8PAP7//////////wPA//////////9/APj//////////w8A////////////AeD//////////x8A/v//////////A8D///////////8A+P//////////HwD///////////8D4P//////////PwD8//////////8HgP///////////wDw//////////8fAP7//////////wPA//////////9/APz//////////w+A////////////AfD//////////z8A/v//////////B4D///////////8AwP//////////HwDw//////////8DAPj/////////fwAA//////////8PAMD//////////wEA4P////////8/AAD4/////////wcAAPz/////////AAAA/v///////w8AAAD///////9/AAAAwP///////wEAAADg//////8PAAAAAPD/////fwAAAAAA+P////8HAAAAAAD+////PwAAAAAAAP////8BAAAAAACA////DwAAAAAAAOD//38AAAAAAAAA8P//AwAAAAAAAAD4/x8AAAAAAAAAAP7/AAAAAAAAAAAA/wcAAAAAAAAAAAB+AAAAAAAAAAAAAAcAAAAAAAAAAAAAAAAAAAA="],
    dojo: [86,83,"AAAAAAAAAEAAAAAAAAAAAAAAOAAAAAAAAAAAAAAfAAAAAAAAAAAA4AcAAAAAAAAAAAD+AQAAAAAAAAAA8H8AAAAAAAAAAAD/HwAAAAAAgAAA/P8PAAAAAADwgP///wMAAAAAAP7/////AQAAAACA/////38AAAAAAMD/////PwAAAAAA/P////8fAAAAAID//////wcAAAAA+P//////AQAAAAD///////8AAAAA8P//////PwAAAAD///////8fAAAA8P///////w8AGID/////////BwB///////////8BgP///////////wDg//////////9/APD//////////z8A+P//////////HwD8//////////8HAP7//////////wMA////////////AYD///////////8A4P///////////wfw////////////Afz//////////38A////////////H8D///////////8D8P///////////wD8//////////8fAP///////////wPA////////////APD//////////w8A/P//////////AwD///////////8AwP//////////PwDw//////////8PAPz//////////wMA////////////AMD//////////z8A8P//////////DwD8//////////8DAP///////////wDA//////////8/APD//////////w8A/P//////////AwD///////////8AwP//////////PwD4//////////8PAP7//////////wOA////////////AOD//////////z8A+P//////////DwD4//////////8DAPj//////////wAA+P////////9/AAD8/////////x8AAPz/////////BwAA/P////////8BAAD+////////fwAAAP7///////8HAAAA/v//////fwAAAAD///////8HAAAAAP//////fwAAAAAA//////8HAAAAAAD/////fwAAAAAAAP////8HAAAAAAAA////fwAAAAAAAAD///8HAAAAAAAAAP///wAAAAAAAAAA//8PAAAAAAAAAAD//wAAAAAAAAAAgP8PAAAAAAAAAACA/wAAAAAAAAAAAIAfAAAAAAAAAAAAwAMAAAAAAAAAAAAAAAAAAAA="],
  };
  const decoded = new Map();
  function hitMask(name) {
    if(!decoded.has(name)){
      const [width,height,encoded]=silhouettes[name],bytes=atob(encoded);
      decoded.set(name,(u,v)=>{
        if(u<0 || u>=1 || v<0 || v>=1)return false;
        const bit=Math.floor(v*height)*width+Math.floor(u*width);
        return !!(bytes.charCodeAt(bit>>3) & (1<<(bit%8)));
      });
    }
    return decoded.get(name);
  }
  const materials = {
    'coast': 'art/scenery/ground-coast.webp',
    'ridge': 'art/scenery/ground-ridge.webp',
    'woods': 'art/scenery/ground-woods.webp',
    'frost': 'art/scenery/ground-frost.webp',
    'summit': 'art/scenery/ground-summit.webp',
    'oak-floor': 'art/scenery/ground-oak-floor.webp',
  };
  function get(type,opt={}) {
    let name=type, shape=type;
    if(type==='house'){
      name=opt.gym?'dojo-'+opt.gym:opt.kind?.toLowerCase();
      shape=opt.gym?'dojo':name;
    } else if(type==='berry'){
      name=shape=opt.ripe?'berry-ripe':'bush';
    } else if(type==='grass-clump'){
      name=shape='grass-'+(opt.seed%3);
    } else if(type==='tree'){
      shape=opt.frost || opt.seed%5===4?'pine':'oak';
      name=opt.frost?'frost-pine':shape;
    } else if(type==='lantern' && opt.lit)name='lantern-lit';
    if(!images[name])return null;
    const url=images[opt.region+'-'+name] || images[name];
    const [x,y,w,h]=bounds[shape];
    const scale=opt.width && (type==='tea-table'||type==='bed') ? opt.width/w : 1;
    return {url,x:x*scale,y:y*scale,w:w*scale,h:h*scale,hit:silhouettes[shape]?hitMask(shape):null};
  }
  return {get,materials};
})();
