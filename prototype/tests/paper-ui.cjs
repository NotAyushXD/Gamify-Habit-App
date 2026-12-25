// Offline phone-width parity with the Android Paper tabs.
const assert = require("node:assert/strict");
const path = require("node:path");
const {pathToFileURL} = require("node:url");
const {chromium} = require(process.env.PLAYWRIGHT_MODULE || "playwright");

async function run() {
  const browser = await chromium.launch({channel:process.env.BROWSER_CHANNEL || "chromium"});
  try {
    const page = await browser.newPage({offline:true, reducedMotion:"reduce", viewport:{width:412,height:780}});
    const errors = [];
    page.on("pageerror",e=>errors.push(e.message));
    page.on("console",m=>{if(m.type()==="error") errors.push(m.text())});
    page.setDefaultTimeout(15000);
    const nav = page.getByRole("navigation",{name:"Main"});
    const tab = name=>nav.getByRole("button",{name,exact:true}).click();
    const button = name=>page.getByRole("button",{name,exact:true});
    const shot = async name=>{
      assert.ok(await nav.evaluate(el=>el.scrollWidth<=el.clientWidth));
      if (process.env.CAMP_SHOTS) await page.screenshot({path:path.join(process.env.CAMP_SHOTS,name+".png")});
    };
    await page.goto(pathToFileURL(path.resolve(__dirname,"../habit-quest.html")).href);
    await button("Page 5").click();
    await button("Add my first habit").click();
    await page.getByRole("button",{name:/Drink water$/}).click();
    await button("Add habit").click();
    await nav.waitFor();
    assert.deepEqual(await nav.getByRole("button").allTextContents(),["Today","Journal","Insights","World","Team"]);
    await tab("Journal");
    await button("Edit").waitFor();
    assert.equal(await button("Insights").count(),1);
    await shot("journal");
    await tab("Insights");
    await button("3 days").click();
    const challenge = page.locator(".paper-challenge");
    await challenge.getByText(/0 of 3 days/).waitFor();
    await tab("Today");
    await button("Mark Drink water done").click();
    await tab("Insights");
    await challenge.getByText(/1 of 3 days/).waitFor();
    await page.reload();
    await tab("Insights");
    await challenge.getByText(/1 of 3 days/).waitFor();
    await shot("insights");
    await page.setViewportSize({width:360,height:700});
    await page.evaluate(()=>document.documentElement.dataset.theme="dark");
    await button("Change goal").click();
    await button("Keep current challenge").click();
    await challenge.getByText(/1 of 3 days/).waitFor();
    await shot("insights-dark");
    // Serve the same local files from a single origin, as the WebView does.
    await page.route("https://vale.test/**",r=>r.fulfill({
      path:path.join(__dirname,"..",new URL(r.request().url()).pathname)
    }));
    await page.goto("https://vale.test/habit-quest.html");
    await button("Page 5").waitFor();
    assert.ok(await page.evaluate(async()=>{
      const loaded = await Promise.all(["Baskervville","Figtree"].map(name=>document.fonts.load("16px "+name)));
      return loaded.every(faces=>faces.length>0);
    }));
    assert.deepEqual(errors,[]);
    console.log("Paper navigation, Journal, seven-day challenge and reload passed");
  } finally { await browser.close() }
}
run().catch(e=>{console.error(e);process.exitCode=1});
