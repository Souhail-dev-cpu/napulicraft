// Builds the whole 1:1 city from the downloaded data, tile by tile, and packs it for the mod.
// Usage: node build_city.mjs <work dir> <out dir> [--pack]      --pack: only merge the tiles that are already built
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import zlib from 'node:zlib';
import { spawn } from 'node:child_process';
import { x0, x1, z0, z1, X, Z, TILE, TX0, TX1, TZ0, TZ1 } from './area.mjs';
import { png } from './png.mjs';
const [work, out, flag] = process.argv.slice(2), here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
const GW = x1 - x0, GH = z1 - z0;

if (flag !== '--pack') {
  // ---- laser sheets
  const dir = path.join(work, 'lidar');
  const sheets = fs.readdirSync(dir).filter(f => f.endsWith('.json')).map(f => { const h = JSON.parse(fs.readFileSync(path.join(dir, f))); return { file: f.slice(0, -5), kind: f.slice(0, 3), e: h.xllcorner ?? h.xllcenter, n: h.yllcorner ?? h.yllcenter, w: h.ncols * h.cellsize, h: h.nrows * h.cellsize, cols: h.ncols, rows: h.nrows, cell: h.cellsize }; });
  fs.writeFileSync(path.join(work, 'sheets.json'), JSON.stringify(sheets)); console.log('sheets', sheets.length);
  // ---- the sea: flooded from the open gulf, stopped by the coastline
  const g = new Uint8Array(GW * GH), coast = JSON.parse(fs.readFileSync(path.join(work, 'osm', 'coast.json')));
  for (const l of coast) for (let i = 0; i + 1 < l.length; i++) {
    const [ax, az] = l[i], [bx, bz] = l[i + 1], n = Math.ceil(Math.hypot(bx - ax, bz - az) * 2) || 1;
    for (let k = 0; k <= n; k++) { const x = Math.floor(ax + (bx - ax) * k / n) - x0, z = Math.floor(az + (bz - az) * k / n) - z0; for (const [p, q] of [[0, 0], [1, 0], [0, 1]]) if (x + p >= 0 && z + q >= 0 && x + p < GW && z + q < GH) g[(z + q) * GW + x + p] = 2; }
  }
  const stack = [];
  for (const [la, lo] of [[40.8000, 14.2500], [40.7925, 14.1700], [40.8050, 14.1560]]) { const x = Math.floor(X(lo)) - x0, z = Math.floor(Z(la)) - z0; if (x >= 0 && z >= 0 && x < GW && z < GH) stack.push(z * GW + x); }
  while (stack.length) {
    let i = stack.pop(); if (g[i]) continue; const row = Math.floor(i / GW) * GW; let a = i, b = i;
    while (a > row && !g[a - 1]) a--; while (b < row + GW - 1 && !g[b + 1]) b++;
    g.fill(1, a, b + 1);
    for (const d of [-GW, GW]) { if (row + d < 0 || row + d >= g.length) continue; for (let k = a, open = false; k <= b; k++) { const v = !g[k + d]; if (v && !open) stack.push(k + d); open = v; } }
  }
  let sea = 0; for (let i = 0; i < g.length; i++) { if (g[i] === 2) g[i] = 0; sea += g[i]; }
  fs.writeFileSync(path.join(work, 'sea.bin'), g); console.log('sea', (100 * sea / g.length).toFixed(1) + '%');
  // ---- tiles, several at a time
  const todo = []; for (let tz = TZ0; tz < TZ1; tz++) for (let tx = TX0; tx < TX1; tx++) { let land = false; for (let z = tz * TILE - z0; z < (tz + 1) * TILE - z0 && !land; z += 8) for (let x = tx * TILE - x0; x < (tx + 1) * TILE - x0; x += 8) if (!g[z * GW + x]) { land = true; break; } if (land) todo.push([tx, tz]); }
  console.log('tiles with land', todo.length); fs.rmSync(path.join(work, 'tiles'), { recursive: true, force: true });
  let failed = 0;
  await Promise.all(Array.from({ length: Math.min(5, os.cpus().length - 2) }, async () => {
    for (let t; (t = todo.shift());) await new Promise(done => spawn(process.execPath, ['--max-old-space-size=1800', path.join(here, 'build_tile.mjs'), work, ...t.map(String)], { stdio: 'inherit' }).on('exit', c => { if (c) { failed++; console.log('FAILED', t); } done(); }));
  }));
  if (failed) process.exit(1);
}

// ---- pack: one table of buildings for the whole city, one compressed file for each tile
const dir = path.join(work, 'tiles'), tiles = fs.readdirSync(dir).filter(f => f.endsWith('.json')).map(f => ({ k: f.slice(0, -5), j: JSON.parse(fs.readFileSync(path.join(dir, f))) }));
const index = new Map(), table = [];
for (const pass of [1, 0]) for (const t of tiles) for (const b of t.j.buildings) if (b[1] === pass && !index.has(b[0])) { index.set(b[0], table.length + 1); table.push(b.slice(2)); }
fs.rmSync(out, { recursive: true, force: true }); fs.mkdirSync(out, { recursive: true });
let bytes = 0; const write = (f, b) => { const q = zlib.gzipSync(b, { level: 9 }); bytes += q.length; fs.writeFileSync(path.join(out, f), q); };
const total = { shops: 0, trees: 0, furniture: 0 }, cats = {};
for (const { k, j } of tiles) {
  const pal = Buffer.alloc(4 + j.uids.length * 4); pal.writeInt32BE(j.uids.length, 0); j.uids.forEach((u, i) => pal.writeInt32BE(u ? index.get(u) : 0, 4 + i * 4));
  const tr = Buffer.alloc(4 + j.trees.length * 5), [tx, tz] = k.split('_').map(Number); tr.writeInt32BE(j.trees.length, 0);
  j.trees.forEach(([x, z, h], i) => { tr.writeUInt16BE(x - tx * TILE, 4 + i * 5); tr.writeUInt16BE(z - tz * TILE, 6 + i * 5); tr[8 + i * 5] = h; });
  const items = Buffer.from(JSON.stringify({ furniture: j.furniture, shops: j.shops })), len = Buffer.alloc(8); len.writeInt32BE(0x4e415033, 0); len.writeInt32BE(items.length, 4);
  write(`t_${k}.gz`, Buffer.concat([len, items, pal, tr, fs.readFileSync(path.join(dir, k + '.bin')), fs.readFileSync(path.join(dir, k + '.fronts'))]));
  total.shops += j.shops.length; total.trees += j.trees.length; total.furniture += j.furniture.length; for (const s of j.shops) cats[s[0]] = (cats[s[0]] || 0) + 1;
}
write('city.gz', Buffer.from(JSON.stringify({ attribution: '(c) OpenStreetMap contributors, ODbL 1.0; heights: Citta Metropolitana di Napoli, CC BY-SA 4.0', tile: TILE, area: [x0, z0, GW, GH], tiles: tiles.map(t => t.k), buildings: table })));
console.log('tiles', tiles.length, 'buildings', table.length, total, cats, (bytes / 1e6).toFixed(1) + ' MB');

// ---- overview, 8 m for each pixel
const col = [[178, 172, 160], [52, 104, 160], [70, 70, 74], [200, 196, 186], [112, 112, 118], [220, 140, 60], [96, 150, 70], [206, 186, 140], [30, 30, 30], [255, 255, 255], [235, 235, 235], [150, 146, 138], [140, 124, 96], [230, 214, 160], [120, 105, 90], [70, 170, 70], [190, 100, 70], [90, 170, 220]];
const raster = new Map(tiles.map(t => [t.k, fs.readFileSync(path.join(dir, t.k + '.bin'))])), n = TILE * TILE;
fs.writeFileSync(path.join(work, 'citta.png'), png(GW / 8, GH / 8, (i, j) => {
  const x = i * 8 + 4 + x0, z = j * 8 + 4 + z0, tx = Math.floor(x / TILE), tz = Math.floor(z / TILE), r = raster.get(tx + '_' + tz); if (!r) return col[1];
  const k = (z - tz * TILE) * TILE + x - tx * TILE, h = r[n + k] + 256 * r[2 * n + k], shade = .75 + Math.min(.6, h / 500);
  return (r[3 * n + k] || r[4 * n + k] ? [214, 120, 80] : col[r[k]]).map(v => Math.min(255, v * (r[k] === 1 ? 1 : shade)) | 0);
}));
