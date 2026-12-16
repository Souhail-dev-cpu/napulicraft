// Measured heights: 1 m LiDAR surface (DSM) and terrain (DTM) models of the Citta Metropolitana di Napoli, CC BY-SA 4.0.
// Usage: node fetch_lidar.mjs <cache dir>     one compact file per sheet: Int16 decimetres, gzip; resumes where it stopped
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { x0, x1, z0, z1, LAT, LON, utm } from './area.mjs';
const [cache] = process.argv.slice(2), SIT = 'https://sit.cittametropolitana.na.it/';
fs.mkdirSync(cache, { recursive: true });
const c = [[x0, z0], [x1, z0], [x0, z1], [x1, z1]].map(([x, z]) => utm(LAT(z), LON(x)));
const box = [Math.min(...c.map(q => q[0])), Math.min(...c.map(q => q[1])), Math.max(...c.map(q => q[0])), Math.max(...c.map(q => q[1]))].map(Math.round);
async function get(url, tries = 5) {
  for (let i = 1; ; i++) try {
    const r = await fetch(url, { signal: AbortSignal.timeout(120000), headers: { 'User-Agent': 'Napulicraft-mod-mapdata/1.0' } });
    if (r.status === 404) return null;
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return await r.text();
  } catch (e) { if (i >= tries) { console.log('FAILED', url, e.message); return null; } await new Promise(s => setTimeout(s, 4000 * i)); }
}
const index = {}, jobs = [];
for (const kind of ['dsm', 'dtm']) {
  const j = JSON.parse(await get(`${SIT}geoserver/ows?service=wfs&version=1.1.0&request=GetFeature&typeName=sit:quadro_unione_lidar_${kind}&outputFormat=application/json&srsName=EPSG:32633&bbox=${box.join(',')},EPSG:32633`));
  for (const t of j.features) jobs.push({ kind, ref: t.properties.refname, url: t.properties.url.trim() });
}
console.log('sheets', jobs.length);
let done = 0, missing = 0;
async function worker() {
  for (let t; (t = jobs.shift());) {
    const file = path.join(cache, `${t.kind}_${t.ref}`);
    if (!t.url.startsWith(SIT)) throw new Error('Unexpected address ' + t.url);
    if (!fs.existsSync(file + '.gz')) {
      const s = await get(t.url);
      if (!s || !/^ncols/i.test(s)) { missing++; console.log('missing', t.kind, t.ref); continue; }
      const h = {}; let pos = 0;
      for (let i = 0; i < 6; i++) { const n = s.indexOf('\n', pos), [q, v] = s.slice(pos, n).trim().split(/\s+/); h[q.toLowerCase()] = +v; pos = n + 1; }
      const v = s.slice(pos).trim().split(/\s+/), o = new Int16Array(v.length);
      for (let i = 0; i < o.length; i++) { const q = +v[i]; o[i] = q === h.nodata_value || !(q > -50 && q < 900) ? -32768 : Math.round(q * 10); }
      fs.writeFileSync(file + '.json', JSON.stringify(h));
      fs.writeFileSync(file + '.gz', zlib.gzipSync(Buffer.from(o.buffer), { level: 4 }));
    }
    if (++done % 50 === 0) console.log('done', done, 'left', jobs.length);
  }
}
await Promise.all(Array.from({ length: 5 }, worker));
console.log('FINISHED', done, 'missing', missing);
