// Usage: node bench.js <serverDir> <name> <trials> [rtpCommand]
// Env: TMO = per-trial timeout (ms), WARM = settle time before first trial (ms), OUT_DIR = output folder.
const { spawn } = require('child_process');
const mineflayer = require('mineflayer');
const fs = require('fs');
const [dir, name, trialsArg, cmdArg] = process.argv.slice(2);
const outDir = process.env.OUT_DIR || __dirname;
const trials = +trialsArg || 20;
const cmd = cmdArg || '/rtp';
const port = +fs.readFileSync(dir + '/server.properties', 'utf8').match(/^server-port=(\d+)/m)[1];
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now();
const srv = spawn('java', ['-Xms1G', '-Xmx2G', '-jar', 'paper.jar', '--nogui'], { cwd: dir });
let log = '', startupMs = null;
const waiters = [];
srv.stdout.on('data', d => { const s = d.toString(); log += s; if (startupMs === null && /Done \(/.test(s)) startupMs = Date.now() - t0; waiters.forEach(w => w(s)); });
srv.stderr.on('data', d => log += d);
const send = c => srv.stdin.write(c + '\n');
const waitFor = (re, ms) => new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout ' + re)), ms); const w = s => { if (re.test(s)) { clearTimeout(t); waiters.splice(waiters.indexOf(w), 1); res(s); } }; waiters.push(w); });
const dump = () => fs.writeFileSync(`${outDir}/log-${name}.txt`, log);
process.on('uncaughtException', e => { console.error('UNCAUGHT', e.message); dump(); srv.kill(); process.exit(1); });
(async () => {
  await waitFor(/Done \(/, 240000);
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Bench', version: '1.21.11' });
  await new Promise((res, rej) => { bot.once('spawn', res); bot.once('error', rej); bot.once('kicked', r => rej(new Error('kicked ' + JSON.stringify(r)))); });
  bot.on('messagestr', m => log += '[BOTMSG] ' + m + '\n');
  send('op Bench'); await sleep(+process.env.WARM || 1500);
  const results = [], fails = [];
  for (let i = 0; i < trials; i++) {
    send('tp Bench 0.5 49 0.5'); await sleep(2500); // ground level, so falling never counts as movement
    const start = bot.entity.position.clone();
    const t = Date.now();
    const moved = new Promise(res => { const h = () => { const p = bot.entity.position; if (Math.hypot(p.x - start.x, p.z - start.z) > 50) { bot.removeListener('move', h); res(); } }; bot.on('move', h); });
    bot.chat(cmd);
    const ok = await Promise.race([moved.then(() => true), sleep(+process.env.TMO || 60000).then(() => false)]);
    if (ok) { const p = bot.entity.position; results.push({ ms: Date.now() - t, d: Math.round(Math.hypot(p.x, p.z)) }); } else fails.push(i);
    await sleep(1500);
  }
  send('tps'); await sleep(1000);
  const tps = (log.match(/TPS from last[^\n]*\n?[^\n]*/g) || []).pop();
  bot.quit(); send('stop'); await new Promise(r => srv.on('exit', r));
  const out = { name, startupMs, trials, successes: results.length, failures: fails.length, results, tps };
  fs.writeFileSync(`${outDir}/result-${name}.json`, JSON.stringify(out, null, 1));
  dump(); console.log(JSON.stringify(out));
  process.exit(0);
})().catch(e => { console.error('ERR', e.message); srv.kill(); dump(); process.exit(1); });
