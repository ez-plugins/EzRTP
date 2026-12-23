// Usage: node burst.js <serverDir> <name> <bots> <rounds> [rtpCommand]
// Every round all bots run the command at the same moment.
// Env: TMO = per-teleport timeout (ms), GAP = idle time before each round (ms), OUT_DIR = output folder,
// XMX = server heap (default 4G).
// The server needs max-players >= bots and `connection-throttle: -1` in bukkit.yml.
const { spawn } = require('child_process');
const mineflayer = require('mineflayer');
const fs = require('fs');
const [dir, name, botsArg, roundsArg, cmdArg] = process.argv.slice(2);
const outDir = process.env.OUT_DIR || __dirname;
const botCount = +botsArg || 10;
const rounds = +roundsArg || 8;
const cmd = cmdArg || '/rtp';
const port = +fs.readFileSync(dir + '/server.properties', 'utf8').match(/^server-port=(\d+)/m)[1];
const sleep = ms => new Promise(r => setTimeout(r, ms));
const srv = spawn('java', ['-Xms1G', `-Xmx${process.env.XMX || '4G'}`, '-jar', 'paper.jar', '--nogui'], { cwd: dir });
let log = '';
srv.stdout.on('data', d => log += d);
srv.stderr.on('data', d => log += d);
const send = c => srv.stdin.write(c + '\n');
const dump = () => fs.writeFileSync(`${outDir}/log-${name}.txt`, log);
process.on('uncaughtException', e => { console.error('UNCAUGHT', e.message); dump(); srv.kill(); process.exit(1); });

const join = username => new Promise((res, rej) => {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username, version: '1.21.11' });
  bot.once('spawn', () => res(bot));
  bot.on('error', rej);
  bot.once('kicked', r => rej(new Error('kicked ' + JSON.stringify(r))));
});

const teleport = bot => new Promise(res => {
  const start = bot.entity.position.clone();
  const t = Date.now();
  const done = ms => { clearTimeout(timer); bot.removeListener('move', onMove); res(ms); };
  const onMove = () => { const p = bot.entity.position; if (Math.hypot(p.x - start.x, p.z - start.z) > 50) done(Date.now() - t); };
  const timer = setTimeout(() => done(null), +process.env.TMO || 60000);
  bot.on('move', onMove);
  bot.chat(cmd);
});

(async () => {
  while (!/Done \(/.test(log)) await sleep(500);
  const bots = [];
  for (let i = 0; i < botCount; i++) {
    bots.push(await join('Bench' + i));
    bots[i].on('messagestr', m => log += `[BOTMSG Bench${i}] ${m}\n`); // shows why a teleport failed
    send('op Bench' + i);
    await sleep(500);
  }
  await sleep(10000);
  const results = [];
  let failures = 0;
  const mspt = [];
  for (let round = 0; round < rounds; round++) {
    bots.forEach(b => send(`tp ${b.username} 0.5 49 0.5`));
    await sleep(+process.env.GAP || 15000);
    const times = await Promise.all(bots.map(teleport));
    times.forEach(ms => ms === null ? failures++ : results.push(ms));
    const from = log.length;
    send('mspt');
    await sleep(1000);
    mspt.push(log.slice(from).replace(/\x1b\[[0-9;]*m/g, '').split('\n').filter(l => /\d\/\d/.test(l)).join(' ').trim());
  }
  bots.forEach(b => b.quit());
  send('stop');
  await new Promise(r => srv.on('exit', r));
  const sorted = [...results].sort((a, b) => a - b);
  const pick = q => sorted[Math.max(0, Math.ceil(q * sorted.length) - 1)];
  const out = { name, bots: botCount, rounds, ok: results.length, failures, median: pick(0.5), p90: pick(0.9), max: sorted[sorted.length - 1], lag: (log.match(/Can't keep up/g) || []).length, mspt, results };
  fs.writeFileSync(`${outDir}/result-${name}.json`, JSON.stringify(out, null, 1));
  dump();
  console.log(JSON.stringify({ ...out, results: undefined, mspt: mspt[mspt.length - 1] }));
  process.exit(0);
})().catch(e => { console.error('ERR', e.message); srv.kill(); dump(); process.exit(1); });
