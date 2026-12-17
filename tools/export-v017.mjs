// Export an installed 0.17 debug build before a change of Android signing key.
// Node 22.13+ and Android platform-tools (adb). Open World on the phone first.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';

const output = process.argv[2];
if (!output) throw new Error('Usage: node tools/export-v017.mjs /path/to/habit-quest-backup.json');
const pkg = 'com.ayushpant.habitquest';
const adb = (...args) => execFileSync(process.env.ADB || 'adb', args, { maxBuffer: 128 * 1024 * 1024 });
async function readCampaign() {
  const pid = adb('shell', 'pidof', pkg).toString().trim();
  if (!/^\d+$/.test(pid)) throw new Error('Open World in Habit Quest and try again.');
  const port = adb('forward', 'tcp:0', 'localabstract:webview_devtools_remote_' + pid).toString().trim();
  try {
    const response = await fetch('http://127.0.0.1:' + port + '/json/list');
    const target = (await response.json()).find(t => t.url.split('#')[0] === 'https://appassets.androidplatform.net/vale/habit-quest.html');
    if (!target) throw new Error('Open World on the phone and wait for Willowby or your current map to appear.');
    const socket = new WebSocket(target.webSocketDebuggerUrl);
    try {
      return await new Promise((resolve, reject) => {
        const timer = setTimeout(() => reject(new Error('World did not respond. Open World and retry.')), 10000);
        socket.onerror = () => { clearTimeout(timer); reject(new Error('Could not read the installed debug World.')); };
        socket.onopen = () => socket.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate',
          params: { expression: "localStorage.getItem('habit-quest:campaign:v1')", returnByValue: true } }));
        socket.onmessage = event => {
          const msg = JSON.parse(event.data);
          if (msg.id !== 1) return;
          clearTimeout(timer);
          if (msg.error || msg.result?.exceptionDetails) reject(new Error('Could not read the campaign.'));
          else resolve(msg.result.result.value);
        };
      });
    } finally { socket.close(); }
  } finally { adb('forward', '--remove', 'tcp:' + port); }
}
const campaign = await readCampaign();
if (campaign && JSON.parse(campaign).version !== 1) throw new Error('Unknown campaign version.');
const dir = mkdtempSync(join(tmpdir(), 'habit-quest-export-'));
try {
  adb('shell', 'am', 'force-stop', pkg);
  const files = adb('shell', 'run-as', pkg, 'ls', 'databases').toString().trim().split(/\s+/);
  for (const name of ['habit_quest.db', 'habit_quest.db-wal', 'habit_quest.db-journal']) {
    if (files.includes(name)) writeFileSync(join(dir,name), adb('exec-out','run-as',pkg,'cat','databases/' + name), {mode:0o600});
  }
  const db = new DatabaseSync(join(dir,'habit_quest.db'));
  try {
    if (db.prepare('PRAGMA user_version').get().user_version !== 10) throw new Error('This exporter is for the v0.17 database. Use Settings → Progress backup on newer versions.');
    if (db.prepare('PRAGMA integrity_check').get().integrity_check !== 'ok') throw new Error('Could not read a consistent database.');
    const tables = {};
    for (const {name} of db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT GLOB 'sqlite_*' AND name NOT IN ('room_master_table','android_metadata','room_table_modification_log')").all()) {
      const quoted = '"' + name.replaceAll('"', '""') + '"';
      const columns = db.prepare('PRAGMA table_info(' + quoted + ')').all().map(c => c.name);
      const rows = db.prepare('SELECT * FROM ' + quoted).all().map(row => columns.map(c => row[c]));
      tables[name] = {columns, rows};
    }
    const data = JSON.stringify({schema:10, tables, legacyCampaign:campaign});
    const sha256 = createHash('sha256').update(data).digest('hex');
    writeFileSync(output, JSON.stringify({format:'habit-quest-backup', version:1, sha256, data}), {flag:'wx',mode:0o600});
    console.log('Backup saved to ' + output);
  } finally { db.close(); }
} finally {
  rmSync(dir, {recursive:true, force:true});
  adb('shell', 'am', 'start', '-n', pkg + '/.MainActivity');
}
