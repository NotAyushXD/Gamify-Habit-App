// Rebuild Willowby's static terrain and atlas from the same campaign artwork.
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");
const path = require("node:path");
const fs = require("node:fs/promises");
const { pathToFileURL } = require("node:url");
(async () => {
  const prototype = path.join(__dirname, "../prototype");
  const out = path.join(prototype, "art/willowby");
  await fs.mkdir(out, { recursive: true });
  const browser = await chromium.launch({channel: process.env.BROWSER_CHANNEL || "chromium"});
  try {
    const page = await browser.newPage({viewport:{width:1280,height:1500}});
    await page.goto(pathToFileURL(path.join(prototype,"habit-quest.html")).href);
    await page.waitForFunction(() => typeof MapArt !== "undefined");
    const size = await page.evaluate(() => {
      const host = document.createElement("div");
      document.body.append(host);
      host.style.cssText = "position:fixed;left:0;top:0;z-index:99999";
      window.drawBake = (atlas, open, night) => {
        const map = MAPS.willowby, h = React.createElement;
        ReactDOM.flushSync(() => window.bakeRoot.render(h("div",null,
          h(MapArt,{map,gateOpen:open,badges:[],night,groundOnly:!atlas,artId:"baked-terrain"}),
          !atlas && h(IsoLandscape,{map,gateOpen:open,night}))));
        host.querySelectorAll("[data-mesh]").forEach(el=>el.style.display="none");
      };
      window.bakeRoot = ReactDOM.createRoot(host);
      const width=MAPS.willowby.rows[0].length*WCFG.tile, height=MAPS.willowby.rows.length*WCFG.tile;
      host.style.width=width+"px";host.style.height=height+"px";
      return {width,height};
    });
    await page.addStyleTag({content:"*{animation-play-state:paused!important}"});
    for (const open of [false,true]) for (const mode of ["day","night","atlas"]) {
      await page.evaluate(([mode,open])=>window.drawBake(mode==="atlas",open,mode==="night"),[mode,open]);
      await page.waitForLoadState("networkidle");
      const png = await page.screenshot({clip:{x:0,y:0,...size}});
      const webp = await page.evaluate(async data=>{
        const img=new Image();img.src="data:image/png;base64,"+data;await img.decode();
        const canvas=document.createElement("canvas");canvas.width=img.width;canvas.height=img.height;
        canvas.getContext("2d").drawImage(img,0,0);return canvas.toDataURL("image/webp",.94).split(",")[1];
      },png.toString("base64"));
      await fs.writeFile(path.join(out, mode+(open?"-open":"")+".webp"),Buffer.from(webp,"base64"));
    }
  } finally { await browser.close(); }
})().catch(e=>{console.error(e);process.exitCode=1});
