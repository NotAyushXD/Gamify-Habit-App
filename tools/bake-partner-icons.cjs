// Export the campaign's existing CreatureArt for the native Today card.
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const path = require('node:path');
const fs = require('node:fs/promises');
const { pathToFileURL } = require('node:url');
(async () => {
  const browser = await chromium.launch({channel: process.env.BROWSER_CHANNEL || 'chromium'});
  try {
    const page = await browser.newPage({viewport:{width:900,height:1100},reducedMotion:'reduce'});
    await page.route(/^https?:/,route=>route.abort());
    await page.goto(pathToFileURL(path.resolve(__dirname,'../prototype/habit-quest.html')).href);
    await page.waitForFunction(()=>typeof CreatureArt==='function');
    const names = await page.evaluate(()=>{
      const host=document.createElement('div'); host.id='partner-icons';
      host.style.cssText='position:absolute;left:0;top:0;width:768px;display:grid;grid-template-columns:repeat(6,128px)';
      document.body.append(host); document.getElementById('root').style.visibility='hidden';
      document.documentElement.style.setProperty('background','transparent','important');
      document.body.style.setProperty('background','transparent','important');
      ReactDOM.flushSync(()=>ReactDOM.createRoot(host).render(CREATURES.map(c=>React.createElement('div',{key:c.id,style:{width:128,height:128,display:'grid',placeItems:'center'}},React.createElement(CreatureArt,{c,size:124})))));
      return CREATURES.map(c=>c.id);
    });
    await page.waitForLoadState('networkidle');
    const dest=path.resolve(__dirname,'../app/src/main/assets/partners');
    await fs.mkdir(dest,{recursive:true});
    await page.locator('#partner-icons').screenshot({path:path.join(dest,'icons.png'),omitBackground:true});
    await fs.writeFile(path.join(dest,'index.json'),JSON.stringify(names)+'\n');
  } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
