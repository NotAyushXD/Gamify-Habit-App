// Offline Android bridge exercise. Run with Playwright and BROWSER_CHANNEL=chrome.
// The optional argument points to a staged Android assets/vale directory.
const {chromium}=require(process.env.PLAYWRIGHT_MODULE || "playwright");
const path=require("node:path");

module.exports=async function withAndroidWorld(run) {
  const browser=await chromium.launch({channel:process.env.BROWSER_CHANNEL || "chromium"});
  const root=path.resolve(process.argv[2] || path.join(__dirname,".."));
  const origin="https://appassets.androidplatform.net/vale/";
  try {
    const context=await browser.newContext({viewport:{width:390,height:767},isMobile:true,hasTouch:true,timezoneId:"Asia/Kolkata"});
    await context.route("**/*",route=>{
      const url=route.request().url();
      if (!url.startsWith(origin)) return route.abort();
      return route.fulfill({path:path.join(root,new URL(url).pathname.slice(6))});
    });
    await context.addInitScript(()=>{
      const today=Math.floor((Date.now()-new Date().getTimezoneOffset()*60000)/86400000);
      window.habitQuestSnapshot={habits:[{id:1,name:"Walk",daysMask:127,mask:2,active:true,created:today-90,ws:480,we:540,type:"MANUAL"}],tasks:[],sessions:[],journal:{}};
      if(location.search.includes("delayData")){
        window.deliver=()=>{
          window.habitQuestSnapshot=snapshot;
          window.dispatchEvent(new Event("habitquest-data"));
        };
        const snapshot=window.habitQuestSnapshot;
        delete window.habitQuestSnapshot;
      }
      window.ValeCampaign={
        open:()=>{
          // Keep the next fixture separate from any final save by the outgoing page.
          const payload=sessionStorage.nextSeed || localStorage.seed;
          delete sessionStorage.nextSeed;
          return JSON.stringify({revision:"test",payload});
        },
        save:(_,data)=>{localStorage.seed=data;return true}
      };
    });
    const p=await context.newPage(),errors=[];
    p.setDefaultTimeout(7500);
    p.on("pageerror",e=>{errors.push(e.message);console.error(e.message)});
    const shot=async name=>{
      if(process.env.CAMP_SHOTS)await p.screenshot({path:path.join(process.env.CAMP_SHOTS,name+".png")});
    };
    const button=name=>p.getByRole("button",{name,exact:true});
    const scene=map=>p.locator('[data-iso-world="'+map+'"]');
    const stick=p.locator(".trail-controls .field-joystick");
    await run({context,origin,p,errors,shot,button,scene,stick});
  }finally{await browser.close()}
};
