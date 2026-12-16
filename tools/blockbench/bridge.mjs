// Local bridge between this repository and a running Blockbench: serves the model scripts and saves what they export.
// node tools/blockbench/bridge.mjs   then, in Blockbench:  fetch('http://127.0.0.1:8971/run.js').then(r=>r.text()).then(eval)
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const here = path.dirname(fileURLToPath(import.meta.url)), root = path.resolve(here, '../..');
const allowed = [path.join(root, 'src'), path.join(here, 'models')];
http.createServer((req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Headers', '*');
  if (req.method === 'OPTIONS') return res.end();
  const url = new URL(req.url, 'http://x');
  if (req.method === 'GET') {
    const f = path.join(here, path.basename(url.pathname));
    if (!fs.existsSync(f)) { res.statusCode = 404; return res.end(); }
    return res.end(fs.readFileSync(f));
  }
  const target = path.resolve(root, url.searchParams.get('path') || '');
  if (!allowed.some(a => target.startsWith(a + path.sep))) { res.statusCode = 403; return res.end('outside the repository'); }
  const body = [];
  req.on('data', d => body.push(d)).on('end', () => {
    let data = Buffer.concat(body);
    if (url.searchParams.get('base64')) data = Buffer.from(data.toString('latin1').replace(/^data:.*?,/, ''), 'base64');
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, data);
    console.log(path.relative(root, target), data.length);
    res.end('ok');
  });
}).listen(8971, '127.0.0.1', () => console.log('bridge ready'));
