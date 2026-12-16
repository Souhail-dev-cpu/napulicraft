// One 1024 m tile of the 1:1 city (1 pixel = 1 block = 1 metre). Run by build_city.mjs, or alone to look at a tile.
// Usage: node build_tile.mjs <work dir> <tx> <tz> [preview.png]
// Work dir: osm/ (fetch_osm.mjs), lidar/ (fetch_lidar.mjs), sea.bin and sheets.json (build_city.mjs). Writes tiles/<tx>_<tz>.{bin,json}
// Map data (c) OpenStreetMap contributors, ODbL. Heights: Citta Metropolitana di Napoli LiDAR, CC BY-SA 4.0 (see docs/MAPPA_REALE.md).
import fs from 'node:fs';
import zlib from 'node:zlib';
import path from 'node:path';
import * as A from './area.mjs';
import { category, CATS, placeShops, useOf } from './uses.mjs';
const { LAT0, LON0, M, K, X, Z, TILE } = A;
const [work, txs, tzs, preview] = process.argv.slice(2), TX = +txs, TZ = +tzs, MARGIN = 384;
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
const x0 = TX * TILE - MARGIN, z0 = TZ * TILE - MARGIN, W = TILE + 2 * MARGIN, H = W, x1 = x0 + W, z1 = z0 + H;
const idx = (x, z) => (z - z0) * W + (x - x0);
const inside = (x, z) => x >= x0 && x < x1 && z >= z0 && z < z1;
/** the part of the raster this tile is responsible for */
const mine = (x, z) => x >= TX * TILE && x < (TX + 1) * TILE && z >= TZ * TILE && z < (TZ + 1) * TILE;
const CENTRE = TX >= -1 && TX <= 0 && TZ >= -1 && TZ <= 1;   // the hand-finished monuments live here

// ------------------------------------------------------------------ laser survey
const DSM = new Float32Array(W * H).fill(NaN), DTM = new Float32Array(W * H).fill(NaN);
{
  const sheets = JSON.parse(fs.readFileSync(path.join(work, 'sheets.json')));
  const c = [[x0, z0], [x1, z0], [x0, z1], [x1, z1]].map(([x, z]) => A.utm(A.LAT(z), A.LON(x)));
  const e0 = Math.min(...c.map(q => q[0])), e1 = Math.max(...c.map(q => q[0])), n0 = Math.min(...c.map(q => q[1])), n1 = Math.max(...c.map(q => q[1]));
  for (const [kind, to] of [['dsm', DSM], ['dtm', DTM]]) {
    const near = sheets.filter(q => q.kind === kind && q.e < e1 && q.e + q.w > e0 && q.n < n1 && q.n + q.h > n0);
    for (const q of near) { const b = zlib.gunzipSync(fs.readFileSync(path.join(work, 'lidar', q.file + '.gz'))); q.v = new Int16Array(b.buffer, b.byteOffset, b.length / 2); }
    // the UTM grid is an affine map over one tile to within centimetres
    const [oe, on] = A.utm(A.LAT(z0 + .5), A.LON(x0 + .5)), [ae, an] = A.utm(A.LAT(z0 + .5), A.LON(x1 - .5)), [be, bn] = A.utm(A.LAT(z1 - .5), A.LON(x0 + .5));
    const ue = (ae - oe) / (W - 1), un = (an - on) / (W - 1), ve = (be - oe) / (H - 1), vn = (bn - on) / (H - 1);
    let last = null;
    for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) {
      const e = oe + i * ue + j * ve, n = on + i * un + j * vn, has = q => e >= q.e && e < q.e + q.w && n >= q.n && n < q.n + q.h;
      const get = q => { const v = q.v[(q.rows - 1 - Math.floor((n - q.n) / q.cell)) * q.cols + Math.floor((e - q.e) / q.cell)]; return v === -32768 || v === undefined ? NaN : v / 10; };
      let v = NaN; if (last && has(last)) v = get(last);
      if (v !== v) for (const q of near) if (q !== last && has(q)) { const g = get(q); last = q; if (g === g) { v = g; break; } }
      to[j * W + i] = v;
    }
    for (const q of near) q.v = null;
  }
}
const colourData = JSON.parse(fs.readFileSync(path.join(here, 'facade_colours.json'), 'utf8')), photos = colourData.buildings;
const typical = colourData.streets.flatMap(q => q.colours), outskirts = [3, 3, 4, 4, 7, 0, 5, 2, 9, 3, 4];
const osmFile = path.join(work, 'osm', TX + '_' + TZ + '.json.gz');
const all = fs.existsSync(osmFile) ? JSON.parse(zlib.gunzipSync(fs.readFileSync(osmFile))) : [];
const nodes = new Map(), ways = new Map(), rels = [];
for (const e of all) {
  if (e.type === 'node') nodes.set(e.id, { x: X(e.lon), z: Z(e.lat), t: e.tags || {}, id: e.id });
  else if (e.type === 'way') ways.set(e.id, e);
  else rels.push(e);
}
const pts = w => w.nodes.map(i => nodes.get(i)).filter(Boolean);

// ------------------------------------------------------------------ layers
// surface: what the ground is made of
const S = { PLAZA: 0, SEA: 1, ROAD: 2, SIDEWALK: 3, BASOLI: 4, STEPS: 5, GRASS: 6, PARK_PATH: 7, TRAM: 8, CROSSING: 9, LINE: 10, QUAY: 11, ROCK: 12, SAND: 13, BALLAST: 14, PITCH: 15, TRACK: 16, POOL: 17 };
const surf = new Uint8Array(W * H), ground = new Int16Array(W * H), bld = new Uint16Array(W * H), wall = new Uint8Array(W * H);
// wall byte: 0 none, 1 plain pier, 2 window column, 3 corner pilaster, 4 doorway, 5 shop opening; +16*facing(0 N 1 E 2 S 3 W)

// scanline polygon fill (even-odd) over several rings
function fill(rings, f) {
  let a = Infinity, b = -Infinity;
  for (const r of rings) for (const p of r) { a = Math.min(a, p.z); b = Math.max(b, p.z); }
  for (let z = Math.max(z0, Math.floor(a)); z <= Math.min(z1 - 1, Math.ceil(b)); z++) {
    const c = z + .5, xs = [];
    for (const r of rings) for (let i = 0; i < r.length; i++) {
      const p = r[i], q = r[(i + 1) % r.length];
      if ((p.z > c) !== (q.z > c)) xs.push(p.x + (c - p.z) / (q.z - p.z) * (q.x - p.x));
    }
    xs.sort((m, n) => m - n);
    for (let i = 0; i + 1 < xs.length; i += 2)
      for (let x = Math.max(x0, Math.ceil(xs[i] - .5)); x < Math.min(x1, xs[i + 1] - .5 + 1e-9); x++) f(x, z);
  }
}
function line(ps, half, f) {
  for (let i = 0; i + 1 < ps.length; i++) {
    const p = ps[i], q = ps[i + 1], L = Math.hypot(q.x - p.x, q.z - p.z) || 1, dx = (q.x - p.x) / L, dz = (q.z - p.z) / L;
    for (let z = Math.floor(Math.min(p.z, q.z) - half); z <= Math.max(p.z, q.z) + half; z++)
      for (let x = Math.floor(Math.min(p.x, q.x) - half); x <= Math.max(p.x, q.x) + half; x++) {
        if (!inside(x, z)) continue;
        const t = Math.max(0, Math.min(L, (x + .5 - p.x) * dx + (z + .5 - p.z) * dz));
        const d = Math.hypot(x + .5 - p.x - dx * t, z + .5 - p.z - dz * t);
        if (d <= half) f(x, z, d, t, i);
      }
  }
}
// joins the open ways of a multipolygon into closed rings
function rings(members, role) {
  const left = members.filter(m => m.type === 'way' && (m.role || 'outer') === role).map(m => ways.get(m.ref)).filter(Boolean).map(w => [...w.nodes]);
  const out = [];
  while (left.length) {
    let r = left.pop();
    for (let again = true; again && r[0] !== r[r.length - 1];) {
      again = false;
      for (let i = 0; i < left.length; i++) {
        const s = left[i], e = r[r.length - 1];
        if (s[0] === e) r = r.concat(s.slice(1)); else if (s[s.length - 1] === e) r = r.concat([...s].reverse().slice(1)); else continue;
        left.splice(i, 1); again = true; break;
      }
    }
    const p = r.map(i => nodes.get(i)).filter(Boolean);
    if (p.length > 2) out.push(p);
  }
  return out;
}

// ------------------------------------------------------------------ the sea, flooded once for the whole city by build_city.mjs
const isSea = new Uint8Array(W * H);
{
  const fd = fs.openSync(path.join(work, 'sea.bin'), 'r'), GW = A.x1 - A.x0, row = Buffer.alloc(W);
  for (let z = z0; z < z1; z++) for (let k = 0, x = x0; k < 1; k++) {
    const zz = Math.max(A.z0, Math.min(A.z1 - 1, z)), a = Math.max(x, A.x0), b = Math.min(x1, A.x1);
    fs.readSync(fd, row, 0, b - a, (zz - A.z0) * GW + a - A.x0);
    for (let q = x0; q < x1; q++) isSea[idx(q, z)] = row[Math.max(a, Math.min(b - 1, q)) - a];
  }
  fs.closeSync(fd);
}

// ------------------------------------------------------------------ surfaces
surf.fill(S.PLAZA);
const areaOf = r => Math.abs(r.reduce((s, p, i) => { const q = r[(i + 1) % r.length]; return s + p.x * q.z - q.x * p.z; }, 0) / 2);
const area = (w, v) => fill([pts(w)], (x, z) => { surf[idx(x, z)] = v; });
const ground_of = t => /^(pitch)$/.test(t.leisure) ? (/asphalt|concrete|clay|acrylic|hard/.test(t.surface || '') || /tennis|basketball/.test(t.sport || '') ? S.TRACK : S.PITCH)
  : t.leisure === 'track' ? S.TRACK : t.leisure === 'swimming_pool' || t.natural === 'water' ? S.POOL
  : /^(park|garden|golf_course|nature_reserve)$/.test(t.leisure) || /^(grass|forest|village_green|meadow|orchard|farmland|vineyard|allotments|cemetery|plant_nursery|flowerbed|greenfield)$/.test(t.landuse) || /^(wood|scrub|grassland|heath)$/.test(t.natural) ? S.GRASS
  : t.amenity === 'parking' && !t.building || /^(apron|helipad)$/.test(t.aeroway) ? S.ROAD
  : t.landuse === 'railway' ? S.BALLAST : /^(construction|brownfield|landfill|quarry)$/.test(t.landuse) ? S.PARK_PATH
  : /^(cliff|bare_rock|scree)$/.test(t.natural) ? S.ROCK : /^(beach|sand)$/.test(t.natural) ? S.SAND
  : /^(pier|breakwater|groyne)$/.test(t.man_made) ? S.QUAY : -1;
const covers = [];
for (const w of ways.values()) { const v = ground_of(w.tags || {}); if (v < 0 || w.tags.location === 'underground') continue; const p = pts(w); if (w.nodes[0] === w.nodes[w.nodes.length - 1] && p.length > 3) covers.push({ v, r: [p], a: areaOf(p) }); else if (v === S.QUAY) line(p, 2.5, (x, z) => { surf[idx(x, z)] = v; }); }
for (const r of rels) { const v = ground_of(r.tags || {}); if (v < 0) continue; const o = rings(r.members, 'outer'); if (o.length) covers.push({ v, r: [...o, ...rings(r.members, 'inner')], a: areaOf(o[0]) }); }
covers.sort((a, b) => b.a - a.a);   // the small ones lie on top of the big ones
for (const c of covers) fill(c.r, (x, z) => { surf[idx(x, z)] = c.v; });
for (const w of ways.values()) if (/^(rail|light_rail|narrow_gauge|subway)$/.test(w.tags?.railway) && w.tags.tunnel !== 'yes' && !(parseInt(w.tags.layer) < 0)) line(pts(w), 6, (x, z) => { const i = idx(x, z); if (surf[i] === S.PLAZA) surf[i] = S.BALLAST; });
for (const w of ways.values()) if (/^(rail|light_rail|narrow_gauge|subway)$/.test(w.tags?.railway) && w.tags.tunnel !== 'yes' && !(parseInt(w.tags.layer) < 0)) line(pts(w), 1.9, (x, z) => { surf[idx(x, z)] = S.BALLAST; });
for (const w of ways.values()) if (/^(rail|light_rail|narrow_gauge|subway)$/.test(w.tags?.railway) && w.tags.tunnel !== 'yes' && !(parseInt(w.tags.layer) < 0)) line(pts(w), .6, (x, z) => { surf[idx(x, z)] = S.TRAM; });
for (const w of ways.values()) if (/^(runway|taxiway)$/.test(w.tags?.aeroway)) line(pts(w), w.tags.aeroway === 'runway' ? 22 : 9, (x, z) => { surf[idx(x, z)] = S.ROAD; });
for (const w of ways.values()) if (w.tags?.aeroway === 'runway') { let run = 0; const p = pts(w); for (let i = 0; i + 1 < p.length; i++) { line([p[i], p[i + 1]], .6, (x, z, d, t) => { if ((run + t) % 50 < 30) surf[idx(x, z)] = S.LINE; }); run += Math.hypot(p[i + 1].x - p[i].x, p[i + 1].z - p[i].z); } }
const width = t => {
  const w = parseFloat(t.width); if (w > 1 && w < 40) return w;
  const lanes = parseInt(t.lanes); if (lanes) return Math.max(3.5, lanes * 3.2);
  return { motorway: 11, trunk: 10, motorway_link: 5.5, trunk_link: 5.5, primary_link: 5, secondary_link: 5, tertiary_link: 5, track: 3, primary: 10, secondary: 8, tertiary: 7, residential: 5, service: 4, pedestrian: 6, footway: 2.5, path: 2, steps: 3, cycleway: 2, unclassified: 5, living_street: 5 }[t.highway] ?? 4;
};
const stone = t => /sett|cobble|paving|stone|unhewn/.test(t.surface || '');
const roads = [...ways.values()].filter(w => w.tags?.highway && !/^(yes|building_passage|avalanche_protector)$/.test(w.tags.tunnel || '') && w.tags.area !== 'yes' && !/corridor|construction|proposed|platform|elevator|abandoned|razed/.test(w.tags.highway) && !(parseInt(w.tags.layer) < 0));
const order = { footway: 0, path: 0, steps: 1, cycleway: 1, pedestrian: 2, service: 3, living_street: 4, residential: 4, unclassified: 4, track: 1, tertiary: 5, tertiary_link: 5, secondary_link: 5, primary_link: 6, secondary: 6, primary: 7, trunk_link: 7, motorway_link: 7, trunk: 8, motorway: 8 };
roads.sort((a, b) => (order[a.tags.highway] ?? 3) - (order[b.tags.highway] ?? 3));
// pavements first, then every carriageway on top, so crossings between streets stay open
for (const w of roads) if ((order[w.tags.highway] ?? 3) >= 4) line(pts(w), width(w.tags) / 2 + 2, (x, z) => { const i = idx(x, z); if (surf[i] !== S.GRASS) surf[i] = S.SIDEWALK; });
for (const w of roads) {
  const t = w.tags, h = t.highway, half = width(t) / 2;
  const v = h === 'steps' ? S.STEPS : /footway|path|cycleway/.test(h) ? -1 : h === 'pedestrian' ? S.BASOLI : stone(t) ? S.BASOLI : h === 'service' ? S.ROAD : S.ROAD;
  line(pts(w), half, (x, z) => {
    const i = idx(x, z);
    if (v === -1) { if (surf[i] === S.GRASS) surf[i] = S.PARK_PATH; return; }
    surf[i] = v;
  });
}
for (const w of ways.values()) if (w.tags?.highway === 'pedestrian' && w.tags.area === 'yes') area(w, S.BASOLI);
// dashed centre lines on two-way asphalt, tram rails, zebra crossings
for (const w of roads) if (/primary|secondary|tertiary/.test(w.tags.highway) && !/_link/.test(w.tags.highway) && w.tags.oneway !== 'yes' && width(w.tags) >= 7) {
  let run = 0; const p = pts(w);
  for (let i = 0; i + 1 < p.length; i++) {
    const L = Math.hypot(p[i + 1].x - p[i].x, p[i + 1].z - p[i].z);
    line([p[i], p[i + 1]], .6, (x, z, d, t) => { if ((run + t) % 6 < 3 && surf[idx(x, z)] === S.ROAD) surf[idx(x, z)] = S.LINE; });
    run += L;
  }
}
for (const w of ways.values()) if (w.tags?.railway === 'tram' && !w.tags.tunnel) line(pts(w), .55, (x, z) => { const i = idx(x, z); if (surf[i] !== S.GRASS) surf[i] = S.TRAM; });
const carriage = v => v === S.ROAD || v === S.LINE || v === S.BASOLI;
const roadAt = new Map(); // node id -> direction of the carriageway through it
for (const w of roads) if ((order[w.tags.highway] ?? 0) >= 3) for (let i = 0; i < w.nodes.length; i++) {
  const a = nodes.get(w.nodes[Math.max(0, i - 1)]), b = nodes.get(w.nodes[Math.min(w.nodes.length - 1, i + 1)]);
  if (a && b && a !== b) { const L = Math.hypot(b.x - a.x, b.z - a.z) || 1; roadAt.set(w.nodes[i], { dx: (b.x - a.x) / L, dz: (b.z - a.z) / L, half: width(w.tags) / 2, name: w.tags.name || '', oneway: w.tags.oneway === 'yes' }); }
}
let zebras = 0;
for (const n of nodes.values()) if (n.t.highway === 'crossing' && n.t.crossing !== 'unmarked' && roadAt.has(n.id)) {
  const r = roadAt.get(n.id); if (r.half < 2) continue;
  zebras++;
  for (let z = Math.floor(n.z - r.half - 3); z <= n.z + r.half + 3; z++) for (let x = Math.floor(n.x - r.half - 3); x <= n.x + r.half + 3; x++) {
    if (!inside(x, z)) continue;
    const ax = x + .5 - n.x, az = z + .5 - n.z, along = ax * r.dx + az * r.dz, across = -ax * r.dz + az * r.dx;
    if (Math.abs(along) <= 1.6 && Math.abs(across) <= r.half + .3 && carriage(surf[idx(x, z)]) && Math.floor(across + 50) % 2 === 0) surf[idx(x, z)] = S.CROSSING;
  }
}

// ------------------------------------------------------------------ buildings
const buildings = [null];
const parts = [];
const usedWays = new Set();
const isB = t => t && (t.building && t.building !== 'no' || t['building:part'] && t['building:part'] !== 'no');
for (const r of rels) if (isB(r.tags)) { const o = rings(r.members, 'outer'), n = rings(r.members, 'inner'); if (o.length) { parts.push({ t: r.tags, o, n, id: r.id, uid: 'r' + r.id }); for (const m of r.members) if (m.role !== 'inner') usedWays.add(m.ref); } }
for (const w of ways.values()) if (isB(w.tags) && !usedWays.has(w.id)) { const p = pts(w); if (p.length > 3) parts.push({ t: w.tags, o: [p], n: [], id: w.id, uid: 'w' + w.id }); }
parts.sort((a, b) => areaOf(b.o[0]) - areaOf(a.o[0]));   // small volumes are drawn over big ones
const hash = n => { let h = Number(BigInt(n) & 0x7fffffffn); h = Math.imul(h ^ h >>> 15, 0x2c1b3c6d); h = Math.imul(h ^ h >>> 12, 0x297a2d39); return (h ^ h >>> 15) >>> 0; };
// plaster colours you actually meet in the centre: 0 ochre 1 pompeian red 2 rose 3 cream 4 grey-white 5 orange 6 tuff 7 white 8 piperno 9 brick
const named = { yellow: 0, ochre: 0, beige: 3, cream: 3, white: 7, red: 1, pink: 2, orange: 5, gray: 4, grey: 4, brown: 6 };
// hand-finished buildings: [style, height in metres]. Heights: basilica dome 53 m, Galleria dome 57 m (see docs/MAPPA_REALE.md)
const LANDMARK = {
  27182810: ['sfp', 20], 62237: ['reale', 30], 29403569: ['carlo', 30], 242286729: ['galleria', 57], 15009683: ['castello', 24], 338168783: ['ovo', 30],
  921479776: ['torre', 42], 921479777: ['torre', 40], 921479778: ['torre', 42], 921479779: ['torre', 40], 921479775: ['torretufo', 38],
  921479780: ['castello', 26], 921479781: ['castello', 24], 921479782: ['castello', 12], 921479783: ['castello', 24], 921479784: ['arco', 36], 921479785: ['castello', 8],
  921479786: ['castello', 24], 921479787: ['castello', 18], 921479788: ['castello', 30], 248506380: ['castello', 28],
  338171503: ['ovo', 36], 338171504: ['ovo', 30], 338171507: ['ovo', 38]
};
// the dark ashlar of the Gesu Nuovo, the white front of the cathedral, the bare tuff of Santa Chiara and San Domenico
const CHURCH = { 261249895: 8, 122982019: 7, 261250167: 6, 151347628: 6 };
// what the nearest street photograph shows, within 150 m; beyond that the mix of all photographs
function local(ring, h) {
  const x = ring.reduce((s, q) => s + q.x, 0) / ring.length, z = ring.reduce((s, q) => s + q.z, 0) / ring.length;
  let best = null, bd = 150; for (const q of colourData.streets) { const d = Math.hypot(q.x - x, q.z - z); if (d < bd) { bd = d; best = q; } }
  const l = best ? best.colours : Math.hypot(x, z) < 2600 ? typical : outskirts;
  return l[h % l.length];
}
for (const p of parts) {
  const t = p.t, a = areaOf(p.o[0]), h = hash(p.id);
  let levels = parseFloat(t['building:levels']), height = parseFloat(t.height);
  const church = /church|cathedral|chapel|basilica/.test(t.building || '') || t.amenity === 'place_of_worship';
  const shed = /roof|shed|garage|kiosk|service|hut|toilets|greenhouse/.test(t.building || '');
  if (!levels && !height) levels = shed ? 1 : a < 60 ? 2 + h % 2 : a < 200 ? 4 + h % 2 : 4 + h % 3;
  if (!height) height = church ? Math.max(14, Math.min(24, 9 + Math.sqrt(a) / 2)) : shed ? 4 : levels * 4 + 2;
  if (!levels) levels = Math.max(1, Math.round((height - 2) / 4));
  const colour = named[(t['building:colour'] || '').toLowerCase()] ?? (church ? 4 : local(p.o[0], h));
  const photo = photos[p.id];
  const b = { osm: p.id, uid: p.uid, tags: t, area: a, use: useOf(t, church, shed, a), tagged: !!parseFloat(t.height), floorsTagged: !!parseFloat(t['building:levels']), id: buildings.length, height: LANDMARK[p.id] ? LANDMARK[p.id][1] : Math.round(Math.min(height, 110)), levels: Math.round(levels), colour: CHURCH[p.id] ?? photo?.colour ?? colour, kind: LANDMARK[p.id] ? 3 : church ? 1 : shed ? 2 : 0, landmark: LANDMARK[p.id]?.[0] || '', name: t.name || '', rings: [...p.o, ...p.n], base: 0, shops: a > 80 };
  b.guess = !t.height && !t['building:levels'] && !church && a < 110;
  buildings.push(b);
  fill(b.rings, (x, z) => { bld[idx(x, z)] = b.id; });
}
{ // small volumes standing alone are kiosks and huts, not slices of a palazzo
  const touch = new Uint16Array(buildings.length);
  for (let j = 1; j < H - 1; j++) for (let i = 1; i < W - 1; i++) { const k = j * W + i, b = bld[k]; if (b) for (const n of [k - 1, k + 1, k - W, k + W]) if (bld[n] && bld[n] !== b) touch[b]++; }
  let huts = 0; for (const b of buildings) if (b && b.guess && touch[b.id] < 4) { b.levels = 1; b.height = 5; huts++; }
}
for (let i = 0; i < bld.length; i++) if (bld[i]) isSea[i] = 0;
for (let i = 0; i < isSea.length; i++) if (isSea[i]) { if (surf[i] === S.QUAY) isSea[i] = 0; else surf[i] = S.SEA; }
// open land far from every building is scrub, not paving
{
  const far = new Uint8Array(W * H).fill(255);
  for (let i = 0; i < far.length; i++) if (bld[i]) far[i] = 0;
  for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) { const k = j * W + i; far[k] = Math.min(far[k], (i ? far[k - 1] : 254) + 1, (j ? far[k - W] : 254) + 1); }
  for (let j = H - 1; j >= 0; j--) for (let i = W - 1; i >= 0; i--) { const k = j * W + i; far[k] = Math.min(far[k], (i < W - 1 ? far[k + 1] : 254) + 1, (j < H - 1 ? far[k + W] : 254) + 1); }
  // yards of the port, factories and depots are paved; the quays too, and a wild shore is rock
  const paved = new Uint8Array(W * H), works = t => /^(industrial|port|harbour|commercial|retail|railway|military)$/.test(t?.landuse || '');
  for (const w of ways.values()) if (works(w.tags)) fill([pts(w)], (x, z) => { paved[idx(x, z)] = 1; });
  for (const r of rels) if (works(r.tags)) fill([...rings(r.members, 'outer'), ...rings(r.members, 'inner')], (x, z) => { paved[idx(x, z)] = 1; });
  const shore = new Uint8Array(W * H).fill(255);
  for (let i = 0; i < shore.length; i++) if (isSea[i]) shore[i] = 0;
  for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) { const k = j * W + i; shore[k] = Math.min(shore[k], (i ? shore[k - 1] : 254) + 1, (j ? shore[k - W] : 254) + 1); }
  for (let j = H - 1; j >= 0; j--) for (let i = W - 1; i >= 0; i--) { const k = j * W + i; shore[k] = Math.min(shore[k], (i < W - 1 ? shore[k + 1] : 254) + 1, (j < H - 1 ? shore[k + W] : 254) + 1); }
  const limit = CENTRE ? 60 : 16;
  for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) { const k = j * W + i; if (surf[k] !== S.PLAZA || far[k] <= 16 || Math.hypot(x0 + i + 10, z0 + j - 15) < 140) continue;   // Piazza del Plebiscito is all stone
    const low = !(DTM[k] > 6), east = x0 + i > 100;        // the port lies east of Piazza del Plebiscito
    if (east && low && shore[k] < 130) surf[k] = S.QUAY; else if (!east && low && shore[k] < 12) surf[k] = S.ROCK; else if (!paved[k] && far[k] > limit) surf[k] = S.GRASS; }
}

let PIAZZA = 0, stadium = null;
// ------------------------------------------------------------------ terrain: the open-ground heights, smoothed
{
  const pass = (src, r, op, horizontal) => {
    const out = new Float32Array(src.length);
    for (let j = 0; j < (horizontal ? H : W); j++) for (let i = 0; i < (horizontal ? W : H); i++) {
      let m = op === 'min' ? Infinity : 0, c = 0;
      for (let k = -r; k <= r; k += Math.max(1, Math.floor(r / 12))) { const q = i + k; if (q < 0 || q >= (horizontal ? W : H)) continue; const v = src[horizontal ? j * W + q : q * W + j]; if (op === 'min') m = Math.min(m, v); else { m += v; c++; } }
      out[horizontal ? j * W + i : i * W + j] = op === 'min' ? m : m / c;
    }
    return out;
  };
  let t = new Float32Array(W * H); const good = new Uint8Array(t.length);
  for (let i = 0; i < t.length; i++) if (isSea[i]) good[i] = 0; else if (DTM[i] === DTM[i]) { t[i] = DTM[i]; good[i] = 1; }
  // outside the survey keep the nearest measured level
  for (let k = 0; k < 4; k++) for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) { const a = (k & 1 ? H - 1 - j : j) * W + (k & 1 ? W - 1 - i : i), d = k & 1 ? 1 : -1; if (!good[a] && !isSea[a]) { const i2 = a % W + d, m = i2 >= 0 && i2 < W && good[a + d] ? a + d : a + d * W; if (m >= 0 && m < t.length && good[m]) { t[a] = t[m]; good[a] = 1; } } }
  for (let i = 0; i < t.length; i++) if (!isSea[i] && !good[i]) t[i] = 3;
  for (let i = 0; i < t.length; i++) if (isSea[i]) t[i] = 2;
  for (let k = 0; k < 2; k++) for (const hor of [true, false]) t = pass(t, 2, 'avg', hor);
  for (let i = 0; i < t.length; i++) ground[i] = isSea[i] ? 0 : Math.max(2, Math.round(t[i]));
  // Piazza del Plebiscito is level: hemicycle (centre -28.5,28 radius 67) plus the strip up to the Palazzo Reale
  const piazza = (x, z) => { const d = Math.hypot(x + 28.5, z - 28) - 67, v = (x + 28.5) * .843 - (z - 28) * .538, u = (x + 28.5) * .538 + (z - 28) * .843; return Math.min(d, Math.max(Math.abs(u) - 70, v - 62, -v)); };
  if (CENTRE && inside(-160, -140) && inside(110, 190)) {
  let sum = 0, cells = 0;
  for (let z = -80; z < 130; z++) for (let x = -110; x < 60; x++) if (piazza(x, z) <= 0) { sum += t[idx(x, z)]; cells++; }
  PIAZZA = Math.round(sum / cells);
  for (let z = -140; z < 190; z++) for (let x = -160; x < 110; x++) { const d = piazza(x, z); if (d < 30) { const k = Math.max(0, d) / 30, i = idx(x, z); ground[i] = Math.round(PIAZZA * (1 - k) + t[i] * k); } }
  }
}
// every building stands on one level (its lowest street side), and its courtyards with it
for (const b of buildings) if (b) {
  let lo = Infinity, n = 0, sum = 0;
  fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id) { lo = Math.min(lo, ground[i]); sum += ground[i]; n++; } });
  b.base = n ? Math.round((lo + sum / n) / 2) : 0; b.cells = n;
}
// roofs measured by laser replace every height the map does not give
if (DSM) {
  let used = 0, sum = 0;
  for (const b of buildings) if (b && b.cells && !b.tagged) {
    const v = []; fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id && DSM[i] === DSM[i]) v.push(DSM[i]); });
    if (v.length < b.cells * .5) continue;
    v.sort((p, q) => p - q);
    const h = v[Math.floor(v.length * (b.landmark ? .8 : .6))] - b.base;
    b.spread = v[Math.floor(v.length * .96)] - v[Math.floor(v.length * .15)];
    if (b.landmark && !/^(castello|torre|torretufo|arco|ovo)$/.test(b.landmark)) continue;
    if (h < 2.5) { if (!b.landmark) { b.height = 4; b.levels = 1; } continue; }   // demolished, or a low canopy
    sum += Math.abs(h - b.height); used++;
    b.height = Math.max(4, Math.min(120, Math.round(h)));
    if (!b.floorsTagged) b.levels = Math.max(1, Math.round((b.height - 1.5) / 4.1));
  }
}
// a monument made of several volumes stands on one level
if (CENTRE) for (const group of [['castello', 'torre', 'torretufo', 'arco'], ['ovo']]) {
  const g = buildings.filter(b => b && b.cells && group.includes(b.landmark)); if (!g.length) continue; const n = g.reduce((s, b) => s + b.cells, 0), base = Math.round(g.reduce((s, b) => s + b.base * b.cells, 0) / n);
  for (const b of g) b.base = base;
}
const front = (name, level) => { for (const b of buildings) if (b && b.landmark === name) b.base = level; };
if (CENTRE && inside(-160, -240) && inside(110, 190)) { front('reale', PIAZZA); front('sfp', PIAZZA + 1); front('carlo', ground[idx(68, -206)]); front('galleria', ground[idx(84, -230)]);
}
// the two castles follow the laser metre by metre: bastions, courtyards and towers that the outlines do not tell apart
const roof = new Uint8Array(W * H);
if (CENTRE) for (const [style, ax, az, bx, bz] of [['castello', 326, -336, 464, -204], ['ovo', -125, 805, 30, 1005]]) {
  if (!inside(ax, az) || !inside(bx - 1, bz - 1)) continue;
  const own = buildings.filter(b => b && b.landmark === style).sort((p, q) => q.cells - p.cells)[0]; if (!own) continue;
  const w = bx - ax, d = bz - az, at = (x, z) => z * w + x;
  const castleCell = i => { const b = buildings[bld[i]]; return b && /^(castello|torre|torretufo|arco|ovo)$/.test(b.landmark); };
  let h = new Float32Array(w * d);
  for (let z = 0; z < d; z++) for (let x = 0; x < w; x++) { const i = idx(ax + x, az + z), q = DSM[i]; h[at(x, z)] = isSea[i] ? 0 : q === q ? q : castleCell(i) ? own.base + own.height : ground[i]; }
  const each = (src, r, f) => { const out = new Float32Array(src.length), v = []; for (let z = 0; z < d; z++) for (let x = 0; x < w; x++) { v.length = 0; for (let k = -r; k <= r; k++) for (let m = -r; m <= r; m++) if (x + m >= 0 && x + m < w && z + k >= 0 && z + k < d) v.push(src[at(x + m, z + k)]); out[at(x, z)] = f(v, src[at(x, z)]); } return out; };
  const median = v => v.sort((p, q) => p - q)[v.length >> 1];
  h = each(h, 1, median);
  // the survey blurs a vertical wall over 2-4 m: every sloping cell joins the level it is closest to
  for (let k = 0; k < 4; k++) h = each(h, 1, (v, c) => { const lo = Math.min(...v), hi = Math.max(...v); return hi - lo < 3 ? c : c - lo < hi - c ? lo : hi; });
  // level terraces: the most common height around, in steps of two metres
  for (let k = 0; k < 2; k++) h = each(h, 2, (v, c) => { const n = {}; let best = c, m = 0; for (const q of v) { const t = Math.round(q / 2) * 2; n[t] = (n[t] || 0) + 1; if (n[t] > m) { m = n[t]; best = t; } } return best; });
  // keep what is attached to the castle; trees and lamps in the moat are not
  const keep = new Uint8Array(w * d), todo = [];
  for (let z = 0; z < d; z++) for (let x = 0; x < w; x++) if (castleCell(idx(ax + x, az + z))) { keep[at(x, z)] = 1; todo.push([x, z]); }
  while (todo.length) { const [x, z] = todo.pop(); for (const [m, k] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { const u = x + m, v = z + k; if (u < 0 || v < 0 || u >= w || v >= d || keep[at(u, v)]) continue; const i = idx(ax + u, az + v); if (bld[i] || isSea[i] || h[at(u, v)] - ground[i] < 9) continue; keep[at(u, v)] = 1; todo.push([u, v]); } }
  for (let z = 0; z < d; z++) for (let x = 0; x < w; x++) if (keep[at(x, z)]) { const i = idx(ax + x, az + z); if (!bld[i]) bld[i] = own.id; roof[i] = Math.max(1, Math.min(120, Math.round(h[at(x, z)] - own.base))); }
}
// distance from the nearest outer wall, for pitched roofs and vaults
const depth = new Uint8Array(W * H);
{
  const same = (i, j) => bld[i] === bld[j];
  for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) { const k = j * W + i; if (!bld[k]) continue; depth[k] = 1 + Math.min(i && same(k, k - 1) ? depth[k - 1] : 0, j && same(k, k - W) ? depth[k - W] : 0, 60); }
  for (let j = H - 1; j >= 0; j--) for (let i = W - 1; i >= 0; i--) { const k = j * W + i; if (!bld[k]) continue; depth[k] = Math.min(depth[k], 1 + Math.min(i < W - 1 && same(k, k + 1) ? depth[k + 1] : 0, j < H - 1 && same(k, k + W) ? depth[k + W] : 0)); }
}

const arena = [...ways.values()].find(w => w.tags?.leisure === 'stadium' && /Maradona/.test(w.tags.name || ''));
if (arena) {
  const p = pts(arena), cx = p.reduce((q, r) => q + r.x, 0) / p.length, cz = p.reduce((q, r) => q + r.z, 0) / p.length, set = new Set();
  fill([p], (x, z) => { const b = bld[idx(x, z)]; if (b && buildings[b].kind === 0) set.add(b); });
  const main = [...set].map(i => buildings[i]).filter(b => b.tags.building === 'stadium' || b.cells > 3000).sort((q, r) => r.cells - q.cells)[0];
  if (main && Math.hypot(cx - x0 - W / 2, cz - z0 - H / 2) < W) {
    main.landmark = 'stadio'; main.name = 'Stadio Diego Armando Maradona'; const ring = new Set(main.rings ? [main.id] : []);
    for (const i of set) { const b = buildings[i], q = b.rings[0][0]; if (b.cells > 900 && Math.hypot(q.x - cx, q.z - cz) < 160) ring.add(i); }
    const own = []; for (let z = Math.floor(cz - 200); z < cz + 200; z++) for (let x = Math.floor(cx - 200); x < cx + 200; x++) if (inside(x, z) && ring.has(bld[idx(x, z)])) own.push([x, z]);
    const at = (x, z) => inside(x, z) && ring.has(bld[idx(x, z)]), seat = new Map();
    for (const [x, z] of own) { const L = Math.hypot(x - cx, z - cz) || 1, dx = (x - cx) / L, dz = (z - cz) / L; let o = 0, i = 0; while (o < 70 && at(Math.round(x + dx * (o + 1)), Math.round(z + dz * (o + 1)))) o++; while (i < 70 && at(Math.round(x - dx * (i + 1)), Math.round(z - dz * (i + 1)))) i++; seat.set(idx(x, z), [o, i]); }
    for (const [k, [o, i]] of seat) { bld[k] = main.id; wall[k] = 0; roof[k] = o === 0 ? 1 : Math.max(2, Math.min(60, 3 + Math.round(i * 24 / Math.max(1, i + o)))); }
    main.height = 34; stadium = main;
  }
}

// churches, forts and large complexes keep their measured shape: domes, bell towers, wings of different height
for (const b of buildings) if (b && b.cells > 120 && !b.landmark && b.kind !== 2 && (b.kind === 1 || b.tags.historic === 'castle' || b.cells > 350 && b.spread > 7 || b.cells > 1200 && b.spread > 4.5)) {
  if (b.tags.historic === 'castle' || /fort|castle/.test(b.tags.building || '')) b.landmark = 'rocca';
  const list = []; fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id) list.push(i); });
  let h = new Map(list.map(i => [i, DSM[i] === DSM[i] ? DSM[i] : b.base + b.height]));
  for (const i of list) if (depth[i] <= 2) {          // the survey blurs the edge of a roof into the street
    let m = -Infinity; for (let k = -3; k <= 3; k++) for (let q = -3; q <= 3; q++) { const j = i + k * W + q; if (bld[j] === b.id && depth[j] >= 3 && DSM[j] > m) m = DSM[j]; }
    if (m > -Infinity) h.set(i, Math.max(h.get(i), Math.min(m, h.get(i) + 60)));
  }
  const near = (i, f) => { const v = []; for (let k = -1; k <= 1; k++) for (let q = -1; q <= 1; q++) { const a = h.get(i + k * W + q); if (a !== undefined) v.push(a); } return f(v, h.get(i)); };
  const each = f => { h = new Map(list.map(i => [i, near(i, f)])); };
  each(v => v.sort((p, q) => p - q)[v.length >> 1]);
  for (let k = 0; k < (b.kind === 1 ? 1 : 3); k++) each((v, c) => { const lo = Math.min(...v), hi = Math.max(...v); return hi - lo < 4 ? c : c - lo < hi - c ? lo : hi; });
  if (b.kind !== 1) {                                       // whole floors with clean outlines: the most common height within four metres
    const set = b.landmark ? 2 : 4; for (const i of list) h.set(i, b.base + 2 + Math.round((h.get(i) - b.base - 2) / set) * set);
    for (let k = 0; k < (b.landmark ? 1 : 3); k++) h = new Map(list.map(i => { const n = new Map(); let best = h.get(i), m = 0; for (let z = -4; z <= 4; z += 1) for (let x = -4; x <= 4; x += 1) { const v = h.get(i + z * W + x); if (v === undefined) continue; const c = (n.get(v) || 0) + 1; n.set(v, c); if (c > m) { m = c; best = v; } } return [i, best]; }));
  }
  for (const i of list) roof[i] = Math.max(4, Math.min(150, b.kind === 1 ? Math.round(h.get(i) - b.base) : Math.round((h.get(i) - b.base) / 2) * 2));
}

// ------------------------------------------------------------------ façades: windows are spread evenly along every real wall
for (const b of buildings) if (b && b.kind !== 2) for (const r of b.rings) for (let i = 0; i < r.length; i++) {
  const p = r[i], q = r[(i + 1) % r.length], L = Math.hypot(q.x - p.x, q.z - p.z); if (L < 1) continue;
  const bays = Math.max(1, Math.round(L / 3.6)), step = L / bays, door = Math.floor(bays / 2);
  line([p, q], 1.2, (x, z, d, t) => {
    const k = idx(x, z); if (bld[k] !== b.id) return;
    let facing = -1;
    for (const [f, dx, dz] of [[0, 0, -1], [1, 1, 0], [2, 0, 1], [3, -1, 0]]) if (inside(x + dx, z + dz) && bld[idx(x + dx, z + dz)] !== b.id) { const m = Math.abs(q.x - p.x) > Math.abs(q.z - p.z) ? (f % 2 === 0) : (f % 2 === 1); if (facing < 0 || m) facing = f; }
    if (facing < 0) return;
    const bay = Math.min(bays - 1, Math.floor(t / step)), off = Math.abs(t - (bay + .5) * step);
    const v = t < 1 || t > L - 1 ? 3 : off <= .62 && L >= 3 ? (bay === door && L > 8 ? 4 : b.shops && L > 10 ? 5 : 2) : 1;
    wall[k] = v + 16 * facing;
  });
}
// cells on the outline that no edge claimed
for (let z = z0; z < z1; z++) for (let x = x0; x < x1; x++) { const i = idx(x, z), b = bld[i]; if (!b || wall[i]) continue; for (const [f, dx, dz] of [[0, 0, -1], [1, 1, 0], [2, 0, 1], [3, -1, 0]]) if (inside(x + dx, z + dz) && bld[idx(x + dx, z + dz)] !== b) { wall[i] = 1 + 16 * f; break; } }

// ------------------------------------------------------------------ what happens inside: uses, shops, entrances and stairs
for (const w of [...ways.values(), ...rels]) {           // a school or hospital is often mapped as a plot with several buildings on it
  const t = w.tags || {}, u = t.building ? 0 : useOf(t, false, false, 0); if (u < 1 || u > 4 || !(t.amenity || t.healthcare || t.tourism)) continue;
  const r = w.type === 'way' ? [pts(w)] : rings(w.members, 'outer'); if (r[0]?.length > 3) fill(r, (x, z) => { const b = buildings[bld[idx(x, z)]]; if (b && b.use === 0) b.use = u; });
}
for (const n of nodes.values()) if (n.t.amenity || n.t.tourism) { const x = Math.floor(n.x), z = Math.floor(n.z), u = useOf(n.t, false, false, 0); if (u >= 2 && u <= 7 && inside(x, z)) { const b = buildings[bld[idx(x, z)]]; if (b && b.use === 0 && (u !== 3 || n.t.amenity === 'hospital') && (u !== 4 || n.t.tourism === 'hotel')) b.use = u; } }
const busy = new Uint8Array(W * H), stats = { placed: 0, skipped: 0 };
const centre = p => [p.reduce((q, r) => q + r.x, 0) / p.length, p.reduce((q, r) => q + r.z, 0) / p.length];
const pois = [];
for (const n of nodes.values()) { const c = category(n.t); if (c) pois.push({ cat: c, name: n.t.name || n.t.brand || '', x: n.x, z: n.z, id: n.id }); }
for (const w of ways.values()) { const c = category(w.tags || {}); if (c) { const [x, z] = centre(pts(w)); pois.push({ cat: c, name: w.tags.name || w.tags.brand || '', x, z, id: w.id }); } }
pois.sort((a, b) => a.id - b.id);                         // the same order in every tile that sees them
const grid = { inside, idx, bld, wall, depth, ground, surf, SEA: S.SEA, buildings, busy };
const shops = placeShops(grid, pois.filter(p => p.x > x0 + 40 && p.x < x1 - 40 && p.z > z0 + 40 && p.z < z1 - 40), stats);
for (const s of shops) { s.mine = mine(s.x, s.z); }
// one staircase for each palazzo, six metres square, next to the entrance that lies closest to street level
for (const b of buildings) if (b && b.cells >= 64 && b.kind !== 1 && b.kind !== 2 && b.kind !== 3 && b.height >= 7) {
  const doors = [], cells = [];
  fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] !== b.id) return; if ((wall[i] & 15) === 4 && !busy[i]) { const [nx, nz] = [[0, -1], [1, 0], [0, 1], [-1, 0]][wall[i] >> 4], o = inside(x + nx, z + nz) ? idx(x + nx, z + nz) : i; if (!bld[o]) doors.push([x, z, Math.abs(ground[o] - b.base)]); } if (depth[i] >= 4) cells.push([x, z]); });
  let best = null, bd = Infinity;
  for (const [x, z] of cells) {                           // x, z is cell 3,3 of the stair well
    let d = 30; for (const q of doors) d = Math.min(d, Math.hypot(q[0] - x, q[1] - z) + q[2] * 8);
    if (!doors.length) d = Math.hypot(x - cells[0][0], z - cells[0][1]);
    if (d >= bd) continue;
    let ok = true; for (let k = -3; k <= 2 && ok; k++) for (let q = -3; q <= 2; q++) { if (!inside(x + q, z + k)) { ok = false; break; } const i = idx(x + q, z + k); if (bld[i] !== b.id || wall[i] || busy[i]) { ok = false; break; } }
    if (ok) { bd = d; best = [x - 3, z - 3]; }
  }
  if (best) b.way = [...best, 1];
}
const SIDE = [[0, -1], [1, 0], [0, 1], [-1, 0]];
// slender houses climb by a ladder on an outer wall; churches get their altar at the end opposite to the main door
for (const b of buildings) if (b && b.cells && b.kind !== 2 && b.kind !== 3 && !b.way) {
  const own = []; fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id) own.push([x, z, i]); });
  if (b.kind !== 1) {
    if (b.height < 7 || b.cells < 12) continue;
    let bd = -1; for (const [x, z, i] of own) if (!wall[i] && !busy[i] && depth[i] <= 3) for (let f = 0; f < 4; f++) {
      const px = x + SIDE[f][0], pz = z + SIDE[f][1]; if (!inside(px, pz)) continue; const k = idx(px, pz), r = wall[k] & 15;
      if (bld[k] === b.id && r && r !== 4 && r !== 5) { const d = r === 1 ? 2 : 1; if (d > bd) { bd = d; b.way = [x, z, 2 + f]; } }
    }
    continue;
  }
  if (b.cells < 110) continue;
  let best = null, bs = -1;
  for (let f = 0; f < 4; f++) {                            // f: the side of the entrance
    const [dx, dz] = SIDE[f], v = q => q[0] * dx + q[1] * dz; let lo = Infinity, hi = -Infinity; for (const q of own) { lo = Math.min(lo, v(q)); hi = Math.max(hi, v(q)); }
    const len = hi - lo, wide = own.length / Math.max(1, len);
    const doors = own.filter(q => (wall[q[2]] & 15) === 4 && wall[q[2]] >> 4 === f && v(q) > hi - len * .35); if (!doors.length) continue;
    // the main door looks at a street or a square, not at a courtyard
    let street = 0; for (const [x, z] of doors) for (let w = -6; w <= 6; w += 2) for (let k = 1; k < 45; k++) { const u = x + dx * k + dz * w, v2 = z + dz * k + dx * w; if (!inside(u, v2)) break; const i = idx(u, v2); if (bld[i] && bld[i] !== b.id) break; if (!bld[i] && [S.ROAD, S.BASOLI, S.SIDEWALK, S.LINE, S.CROSSING, S.STEPS].includes(surf[i])) street++; }
    const score = Math.min(2, len / Math.max(1, wide)) + 3 * street / (doors.length * 7 * 12); if (score <= bs) continue;
    const end = own.filter(q => v(q) >= lo + 4 && v(q) <= lo + 6 && depth[q[2]] >= 3); if (!end.length) continue;
    end.sort((p, q) => (p[0] * dz + p[1] * dx) - (q[0] * dz + q[1] * dx)); const m = end[end.length >> 1]; bs = score; best = [m[0], m[1], 6 + f];
  }
  b.way = best;
}

// the entrance hall: one door on ground that can be reached from a street, and a clear way from it to the stairs.
// Cells of the hall carry wall = 0 with facing 1, which no other inner cell has.
const gates = { open: 0, none: 0 };
{
  const street = new Uint8Array(W * H), todo = [];
  for (let i = 0; i < surf.length; i++) if (!bld[i] && !isSea[i] && [S.ROAD, S.BASOLI, S.SIDEWALK, S.STEPS, S.LINE, S.CROSSING].includes(surf[i])) { street[i] = 1; todo.push(i); }
  while (todo.length) { const i = todo.pop(), x = i % W; for (const d of [x ? -1 : 0, x < W - 1 ? 1 : 0, -W, W]) { const k = i + d; if (d && k >= 0 && k < street.length && !street[k] && !bld[k] && !isSea[k] && Math.abs(ground[k] - ground[i]) <= 1) { street[k] = 1; todo.push(k); } } }
  const seen = new Int32Array(W * H), from = new Int32Array(W * H);
  for (const b of buildings) if (b && b.cells >= 12 && b.kind !== 2 && b.kind !== 3 && b.kind !== 1 && b.landmark !== 'rocca' && b.landmark !== 'stadio') {
    const own = []; fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id) own.push(i); });
    const free = i => bld[i] === b.id && !wall[i] && !busy[i] && !(b.way?.[2] === 1 && i % W + x0 >= b.way[0] && i % W + x0 < b.way[0] + 6 && Math.floor(i / W) + z0 >= b.way[1] && Math.floor(i / W) + z0 < b.way[1] + 2);
    let goal = b.way ? b.way[2] === 1 ? [idx(b.way[0] + 1, b.way[1] + 3), idx(b.way[0] + 4, b.way[1] + 3)] : [idx(b.way[0], b.way[1])] : [own.reduce((q, r) => free(r) && depth[r] > depth[q] ? r : q, own[0])];
    goal = goal.filter(free); const queue = [...goal]; for (const i of goal) { seen[i] = b.id; from[i] = -1; }
    const dist = new Map(goal.map(i => [i, 0]));
    for (let k = 0; k < queue.length; k++) for (const d of [-1, 1, -W, W]) { const j = queue[k] + d; if (j >= 0 && j < seen.length && seen[j] !== b.id && free(j)) { seen[j] = b.id; from[j] = queue[k]; dist.set(j, dist.get(queue[k]) + 1); queue.push(j); } }
    let best = null, bd = Infinity;
    for (const i of own) if (wall[i] && !busy[i]) for (let f = 0; f < 4; f++) {
      const st = SIDE[f][0] + SIDE[f][1] * W, o = i + st; if (o < 0 || o >= street.length || !street[o]) continue;
      const rise = b.base - ground[o]; if (rise > 5 || rise < -2) continue;
      let ok = true; const n = Math.abs(rise); for (let e = 1; e <= n + 1 && ok; e++) ok = free(i - st * e); const inner = i - st * (n + 1); if (!ok || seen[inner] !== b.id) continue;
      const d = dist.get(inner) + n * 3 + ((wall[i] & 15) === 4 ? 0 : 6); if (d < bd) { bd = d; best = { i, f, st, n, inner }; }
    }
    if (!best) { gates.none++; continue; }
    // secondary doors stay only where no steps are needed behind them
    for (const i of own) if ((wall[i] & 15) === 4) { const [dx, dz] = SIDE[wall[i] >> 4], o = i + dx + dz * W; if (bld[o] || ground[o] !== b.base) wall[i] -= 2; }
    gates.open++; wall[best.i] = 4 + 16 * best.f;
    for (let e = 1; e <= best.n; e++) wall[best.i - best.st * e] = 16;
    for (let i = best.inner; i >= 0; i = from[i]) wall[i] = 16;
  }
}

// ------------------------------------------------------------------ street furniture at its real position
const F = [];
const open = (x, z) => inside(x, z) && !bld[idx(x, z)] && surf[idx(x, z)] !== S.SEA;
const taken = new Set();
const dir = (dx, dz) => Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? 1 : 3) : (dz > 0 ? 2 : 0);
function put(kind, x, z, facing = 0, text = '') {
  x = Math.floor(x); z = Math.floor(z);
  for (let r = 0; r <= 4; r++) for (let dz = -r; dz <= r; dz++) for (let dx = -r; dx <= r; dx++) {
    if (Math.max(Math.abs(dx), Math.abs(dz)) !== r) continue;
    const a = x + dx, b = z + dz, key = a + ',' + b;
    if (!open(a, b) || taken.has(key)) continue;
    const s = surf[idx(a, b)];
    if (kind !== 'tombino' && (s === S.ROAD || s === S.LINE || s === S.CROSSING || s === S.TRAM)) continue;
    taken.add(key); F.push({ kind, x: a, z: b, facing, text }); return true;
  }
  return false;
}
// the closest carriageway, to turn things towards the street
const segs = []; for (const w of roads) if ((order[w.tags.highway] ?? 0) >= 2) { const p = pts(w); for (let i = 0; i + 1 < p.length; i++) segs.push({ a: p[i], b: p[i + 1], w }); }
const bins = new Map(); for (const s of segs) for (let a = Math.floor((Math.min(s.a.x, s.b.x) - 40) / 64); a <= Math.floor((Math.max(s.a.x, s.b.x) + 40) / 64); a++) for (let b = Math.floor((Math.min(s.a.z, s.b.z) - 40) / 64); b <= Math.floor((Math.max(s.a.z, s.b.z) + 40) / 64); b++) { const k = a * 4096 + b; if (!bins.has(k)) bins.set(k, []); bins.get(k).push(s); }
function nearest(x, z) {
  let best = null, bd = 40;
  for (const s of bins.get(Math.floor(x / 64) * 4096 + Math.floor(z / 64)) || []) { const L2 = (s.b.x - s.a.x) ** 2 + (s.b.z - s.a.z) ** 2 || 1, t = Math.max(0, Math.min(1, ((x - s.a.x) * (s.b.x - s.a.x) + (z - s.a.z) * (s.b.z - s.a.z)) / L2)), px = s.a.x + t * (s.b.x - s.a.x), pz = s.a.z + t * (s.b.z - s.a.z), d = Math.hypot(px - x, pz - z); if (d < bd) { bd = d; best = { px, pz, d, dx: s.b.x - s.a.x, dz: s.b.z - s.a.z, w: s.w }; } }
  return best;
}
const seenStops = new Map();
for (const n of nodes.values()) {
  const t = n.t; if (!inside(Math.floor(n.x), Math.floor(n.z))) continue;
  const r = () => nearest(n.x, n.z), face = () => { const q = r(); return q ? dir(q.px - n.x || -q.dz, q.pz - n.z || q.dx) : 2; };
  if (t.highway === 'bus_stop' || t.railway === 'tram_stop') {
    const nm = t.name || 'Fermata', near = (seenStops.get(nm) || []).some(o => Math.hypot(o.x - n.x, o.z - n.z) < 12); if (near) continue;
    seenStops.set(nm, [...(seenStops.get(nm) || []), n]);
    put(t.shelter === 'yes' ? 'pensilina' : 'palina', n.x, n.z, face(), nm + (t.route_ref ? '|' + t.route_ref : ''));
  } else if (t.highway === 'traffic_signals') { const q = r(); if (q) for (const s of [1, -1]) { const L = Math.hypot(q.dx, q.dz) || 1, half = width(q.w.tags) / 2 + 1.2; put('semaforo', n.x - q.dz / L * half * s, n.z + q.dx / L * half * s, dir(-q.dx * s, -q.dz * s)); } }
  else if (t.highway === 'stop' || t.highway === 'give_way') { const q = r(); if (q) { const L = Math.hypot(q.dx, q.dz) || 1; put(t.highway === 'stop' ? 'segnale_stop' : 'segnale_precedenza', n.x - q.dz / L * 3, n.z + q.dx / L * 3, dir(-q.dx, -q.dz)); } }
  else if (t.highway === 'street_lamp') put('lampione', n.x, n.z, face());
  else if (t.amenity === 'bench') put('panchina', n.x, n.z, face());
  else if (t.amenity === 'waste_basket') put('cestino', n.x, n.z, face());
  else if (t.amenity === 'recycling') put('campana', n.x, n.z, face());
  else if (t.amenity === 'telephone') put('cabina', n.x, n.z, face());
  else if (t.amenity === 'post_box') put('buca_lettere', n.x, n.z, face());
  else if (t.amenity === 'drinking_water') put('fontanella', n.x, n.z, face());
  else if (t.amenity === 'taxi') put('segnale_taxi', n.x, n.z, face());
  else if (t.amenity === 'parking') put('segnale_parcheggio', n.x, n.z, face());
  else if (t.amenity === 'pharmacy') put('croce_farmacia', n.x, n.z, face());
  else if (t.emergency === 'fire_hydrant') put('idrante', n.x, n.z, face());
  else if (t.railway === 'subway_entrance') put('insegna_metro', n.x, n.z, face(), t.name || 'Metro');
  else if (t.barrier === 'bollard') put('dissuasore', n.x, n.z, 0);
  else if (/Statua equestre|Ferdinando I$/.test(t.name || '') && t.artwork_type === 'statue') put('statua_equestre', n.x, n.z, 1, t.name);
  else if (/^Fontana/.test(t.name || '') && t.historic === 'monument') put('fontana', n.x, n.z, 0, t.name);
  else if (t.artwork_type === 'statue' || t.memorial === 'statue') put('statua', n.x, n.z, face(), t.name || t.subject || '');
  else if (t.natural === 'tree') put('albero', n.x, n.z, 0, t.genus || t.species || '');
}
const lit = new Set(F.filter(f => f.kind === 'lampione').map(f => Math.floor(f.x / 14) + ',' + Math.floor(f.z / 14)));
// pedestrian crossings get their blue sign, one-way streets theirs at the entrance, lamps every 24 m where the map has none
for (const n of nodes.values()) if (n.t.highway === 'crossing' && roadAt.has(n.id) && roadAt.get(n.id).half >= 3) { const q = roadAt.get(n.id); put('segnale_pedonale', n.x - q.dz * (q.half + 1), n.z + q.dx * (q.half + 1), dir(-q.dx, -q.dz)); }
for (const w of roads) if ((order[w.tags.highway] ?? 0) >= 4) {
  const p = pts(w); if (p.length < 2) continue;
  let len = 0; for (let i = 0; i + 1 < p.length; i++) len += Math.hypot(p[i + 1].x - p[i].x, p[i + 1].z - p[i].z);
  const half = width(w.tags) / 2 + 1;
  if (w.tags.oneway === 'yes' && len > 30) {
    const a = p[0], b = p[1], L = Math.hypot(b.x - a.x, b.z - a.z) || 1, e = p[p.length - 1], f = p[p.length - 2], L2 = Math.hypot(e.x - f.x, e.z - f.z) || 1;
    put('segnale_senso_unico', a.x + (b.x - a.x) / L * 4 - (b.z - a.z) / L * half, a.z + (b.z - a.z) / L * 4 + (b.x - a.x) / L * half, dir(-(b.x - a.x), -(b.z - a.z)));
    put('segnale_divieto_accesso', e.x - (e.x - f.x) / L2 * 4 - (e.z - f.z) / L2 * half, e.z - (e.z - f.z) / L2 * 4 + (e.x - f.x) / L2 * half, dir(e.x - f.x, e.z - f.z));
  }
  let run = 12, side = 1;
  for (let i = 0; i + 1 < p.length; i++) {
    const a = p[i], b = p[i + 1], L = Math.hypot(b.x - a.x, b.z - a.z) || 1;
    for (; run < L; run += 24, side = -side) {
      const x = a.x + (b.x - a.x) * run / L - (b.z - a.z) / L * half * side, z = a.z + (b.z - a.z) * run / L + (b.x - a.x) / L * half * side;
      const cell = (Math.floor(x / 14)) + ',' + (Math.floor(z / 14)); if (!lit.has(cell) && put('lampione', x, z, dir((b.z - a.z) * side, -(b.x - a.x) * side))) lit.add(cell);
    }
    run -= L;
  }
}
// marble street-name plates on the first façade at each end of a street
const plates = [], plateKey = new Set();
for (const w of roads) {
  const nm = w.tags.name; if (!nm) continue; const p = pts(w); if (p.length < 2) continue;
  for (const [a, b] of [[p[0], p[1]], [p[p.length - 1], p[p.length - 2]]]) {
    const L = Math.hypot(b.x - a.x, b.z - a.z) || 1, dx = (b.x - a.x) / L, dz = (b.z - a.z) / L; let done = false;
    for (let t = 2; t < Math.min(L + 10, 22) && !done; t += 1) for (const s of [1, -1]) for (let o = 1; o < 14 && !done; o += .5) {
      const x = Math.floor(a.x + dx * t - dz * o * s), z = Math.floor(a.z + dz * t + dx * o * s);
      if (!inside(x, z) || !bld[idx(x, z)]) continue;
      const k = wall[idx(x, z)]; if ((k & 15) !== 1 && (k & 15) !== 3) break;
      const f = k >> 4, ox = x + [0, 1, 0, -1][f], oz = z + [-1, 0, 1, 0][f];
      if (!open(ox, oz)) break;
      const near = plates.some(q => q.text === nm && Math.hypot(q.x - ox, q.z - oz) < 45) || plateKey.has(ox + ',' + oz); if (near) { done = true; break; }
      plateKey.add(ox + ',' + oz); plates.push({ kind: 'targa_via', x: ox, z: oz, facing: f, text: nm }); done = true;
    }
  }
}
const furniture = [...F, ...plates];
// real trees: the tops of the crowns the laser saw on open ground (height in metres above the ground)
const trees = [];
for (let z = TZ * TILE; z < (TZ + 1) * TILE; z++) for (let x = TX * TILE; x < (TX + 1) * TILE; x++) {
  const i = idx(x, z); if (bld[i] || isSea[i]) continue;
  const v = surf[i]; if (v !== S.GRASS && v !== S.PLAZA && v !== S.SIDEWALK && v !== S.PARK_PATH && v !== S.ROCK) continue;
  const h = DSM[i] - DTM[i]; if (!(h >= 3.5 && h <= 30)) continue;
  let top = true, near = false;
  for (let k = -4; k <= 4 && top; k++) for (let q = -4; q <= 4; q++) { const j = i + k * W + q, e = DSM[j] - DTM[j]; if (e > h || e === h && j < i) { top = false; break; } if (Math.abs(k) <= 2 && Math.abs(q) <= 2 && bld[j]) near = true; }
  if (top && !near && !taken.has(x + ',' + z)) trees.push([x, z, Math.round(h)]);
}

// ------------------------------------------------------------------ write
const dirOut = path.join(work, 'tiles'); fs.mkdirSync(dirOut, { recursive: true });
const n = TILE * TILE, used = new Map([[0, 0]]), planes = Array.from({ length: 8 }, () => Buffer.alloc(n));   // surface, ground lo/hi, building lo/hi, wall, depth, roof
let land = 0;
for (let z = 0, k = 0; z < TILE; z++) for (let x = 0; x < TILE; x++, k++) {
  const i = idx(TX * TILE + x, TZ * TILE + z), b = bld[i]; if (!used.has(b)) used.set(b, used.size); const l = used.get(b), g = Math.max(0, ground[i]);
  if (surf[i] !== S.SEA || b) land++;
  planes[0][k] = b ? 0 : surf[i]; planes[1][k] = g & 255; planes[2][k] = g >> 8; planes[3][k] = l & 255; planes[4][k] = l >> 8; planes[5][k] = wall[i]; planes[6][k] = Math.min(depth[i], 15); planes[7][k] = roof[i];
}
const name = path.join(dirOut, TX + '_' + TZ);
// the façades as the straight lines they really are: the game draws every wall along these, not along the cells
const fronts = [];
{
  const ox = TX * TILE, oz = TZ * TILE, shopAt = new Map();
  for (const q of shops) { const [nx, nz] = SIDE[q.facing], k = idx(q.x - nx, q.z - nz), id = bld[k]; if (id) { if (!shopAt.has(id)) shopAt.set(id, []); shopAt.get(id).push({ x: q.x - nx * .5 + .5, z: q.z - nz * .5 + .5, nx, nz, cat: CATS.indexOf(q.cat) }); } }
  for (const b of buildings) if (b && b.cells && b.kind !== 2 && used.has(b.id)) {
    const rs = b.rings.map(r0 => {                        // repeated points and vertices on a straight wall go away
      let r = r0.filter((p, i) => Math.hypot(p.x - r0[(i + 1) % r0.length].x, p.z - r0[(i + 1) % r0.length].z) > .05);
      for (let again = true; again && r.length > 3;) { again = false; for (let i = 0; i < r.length; i++) { const p = r[(i + r.length - 1) % r.length], q = r[i], t = r[(i + 1) % r.length], L = Math.hypot(t.x - p.x, t.z - p.z) || 1, d = Math.abs((t.x - p.x) * (q.z - p.z) - (t.z - p.z) * (q.x - p.x)) / L; if (d < .22) { r.splice(i, 1); again = true; break; } } }
      return r;
    });
    const within = (x, z) => { let c = false; for (const r of rs) for (let i = 0; i < r.length; i++) { const p = r[i], q = r[(i + 1) % r.length]; if ((p.z > z) !== (q.z > z) && x < p.x + (z - p.z) / (q.z - p.z) * (q.x - p.x)) c = !c; } return c; };
    const own = [], doors = []; for (const r of rs) for (let i = 0; i < r.length; i++) {
      let p = r[i], q = r[(i + 1) % r.length], a = r[(i + r.length - 1) % r.length], e = r[(i + 2) % r.length], L = Math.hypot(q.x - p.x, q.z - p.z), dx = (q.x - p.x) / L, dz = (q.z - p.z) / L;
      // walking from 1 to 2 the street is on the left-hand normal (dz, -dx)
      if (within((p.x + q.x) / 2 + dz * .12, (p.z + q.z) / 2 - dx * .12)) { [p, q, a, e] = [q, p, e, a]; dx = -dx; dz = -dz; }
      const bend = (u, v, w) => ((v.x - u.x) * (w.z - v.z) - (v.z - u.z) * (w.x - v.x)) / (Math.hypot(v.x - u.x, v.z - u.z) * Math.hypot(w.x - v.x, w.z - v.z) || 1);
      own.push({ p, q, L, dx, dz, c1: bend(a, p, q), c2: bend(p, q, e), holes: [] });
    }
    const near = (x, z, nx, nz, max) => { let best = null, bd = max; for (const e of own) { if (e.dz * nx - e.dx * nz < .45 || e.L < 1.2) continue; const t = Math.max(.6, Math.min(e.L - .6, (x - e.p.x) * e.dx + (z - e.p.z) * e.dz)), d = Math.hypot(e.p.x + e.dx * t - x, e.p.z + e.dz * t - z); if (d < bd) { bd = d; best = [e, t]; } } return best; };
    fill(b.rings, (x, z) => { const i = idx(x, z); if (bld[i] === b.id && (wall[i] & 15) === 4) doors.push([x + .5, z + .5, ...SIDE[wall[i] >> 4]]); });
    for (const s of shopAt.get(b.id) || []) { const n = near(s.x, s.z, s.nx, s.nz, 5); if (n) n[0].holes.push([16 + Math.max(0, s.cat), n[1], Math.min(2.4, n[1] - .2, n[0].L - n[1] - .2)]); }
    for (const d of doors) { const n = near(...d, 2.2); if (n && !n[0].holes.some(h => Math.abs(h[1] - n[1]) < h[2] + .8)) n[0].holes.push([1, n[1], 1]); }
    for (const e of own) {
      if (e.L < .3 || Math.max(e.p.x, e.q.x) < ox - 2 || Math.min(e.p.x, e.q.x) > ox + TILE + 2 || Math.max(e.p.z, e.q.z) < oz - 2 || Math.min(e.p.z, e.q.z) > oz + TILE + 2) continue;
      const v = k => Math.max(-32768, Math.min(32767, Math.round(k * 16))), o = Buffer.alloc(12 + e.holes.length * 4);
      o.writeUInt16BE(used.get(b.id), 0); o.writeInt16BE(v(e.p.x - ox), 2); o.writeInt16BE(v(e.p.z - oz), 4); o.writeInt16BE(v(e.q.x - ox), 6); o.writeInt16BE(v(e.q.z - oz), 8);
      o[10] = (e.c1 > .25 ? 1 : e.c1 < -.25 ? 4 : 0) | (e.c2 > .25 ? 2 : e.c2 < -.25 ? 8 : 0); o[11] = e.holes.length;   // 1, 2 outer corner at the start, end; 4, 8 inner corner
      e.holes.forEach(([k, t, w], i) => { o[12 + i * 4] = k; o.writeUInt16BE(Math.round(t * 16), 13 + i * 4); o[15 + i * 4] = Math.max(8, Math.round(w * 16)); });
      fronts.push(o);
    }
  }
  const n = Buffer.alloc(4); n.writeInt32BE(fronts.length, 0); fs.writeFileSync(name + '.fronts', Buffer.concat([n, ...fronts]));
}
fs.writeFileSync(name + '.bin', Buffer.concat(planes));
const owned = [];
for (const b of buildings) if (b && b.cells) {
  const p = b.rings[0]; let a = Infinity, c = -Infinity, d = Infinity, e = -Infinity; for (const q of p) { a = Math.min(a, q.x); c = Math.max(c, q.x); d = Math.min(d, q.z); e = Math.max(e, q.z); }
  if (mine(Math.floor((a + c) / 2), Math.floor((d + e) / 2)) || used.has(b.id)) owned.push([b.uid, mine(Math.floor((a + c) / 2), Math.floor((d + e) / 2)) ? 1 : 0, b.base, b.height, b.levels, b.colour, b.kind, b.landmark, b.name, b.use, ...(b.way || [0, 0, 0])]);
}
fs.writeFileSync(name + '.json', JSON.stringify({ land, uids: [...used.keys()].map(i => i ? buildings[i].uid : ''), buildings: owned,
  furniture: furniture.filter(f => mine(f.x, f.z)).map(f => [f.kind, f.x, f.z, f.facing, f.text]), shops: shops.filter(q => q.mine).map(q => [q.cat, q.x, q.z, q.facing, q.name]), trees }));
console.log(TX, TZ, 'land', (100 * land / n).toFixed(0) + '%', 'buildings', used.size - 1, 'shops', shops.filter(q => q.mine).length, 'skipped', stats.skipped, 'trees', trees.length, 'gates', gates.open, 'closed', gates.none, 'furniture', furniture.length);

if (preview) {
  const { png } = await import('./png.mjs');
  const col = { 0: [178, 172, 160], 1: [52, 104, 160], 2: [70, 70, 74], 3: [200, 196, 186], 4: [112, 112, 118], 5: [220, 140, 60], 6: [96, 150, 70], 7: [206, 186, 140], 8: [30, 30, 30], 9: [255, 255, 255], 10: [235, 235, 235], 11: [150, 146, 138], 12: [140, 124, 96], 13: [230, 214, 160], 14: [120, 105, 90], 15: [70, 170, 70], 16: [190, 100, 70], 17: [90, 170, 220] };
  const bc = [[222, 178, 90], [176, 74, 56], [222, 150, 136], [232, 214, 170], [206, 204, 196], [224, 136, 70], [196, 164, 110], [240, 238, 230], [110, 110, 112], [160, 90, 70]];
  const marks = new Map(); for (const q of trees) marks.set(idx(q[0], q[1]), [20, 90, 20]); for (const q of shops) marks.set(idx(q.x, q.z), [255, 0, 255]);
  fs.writeFileSync(preview, png(TILE, TILE, (x, z) => {
    const k = idx(TX * TILE + x, TZ * TILE + z), b = buildings[bld[k]]; if (marks.has(k)) return marks.get(k); if (!b) return col[surf[k]];
    if (busy[k]) return [255, 120, 255]; if (b.way && x + TX * TILE >= b.way[0] && x + TX * TILE < b.way[0] + (b.way[2] === 1 ? 6 : 1) && z + TZ * TILE >= b.way[1] && z + TZ * TILE < b.way[1] + (b.way[2] === 1 ? 6 : 1)) return [0, 0, 0];
    let c = bc[b.colour]; if (roof[k]) c = c.map(v => Math.min(255, v * (.4 + roof[k] / 50))); return wall[k] === 16 ? [0, 220, 220] : wall[k] ? c.map(v => v * .55) : c;
  }));
}
