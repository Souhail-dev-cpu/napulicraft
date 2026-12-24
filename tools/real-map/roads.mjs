// The real street network as a graph, for buses, scooters, residents on foot and the navigator.
// Usage: node roads.mjs <work dir> <out dir>    Reads osm/*.json.gz, writes strade.gz
// Format: int magic, int nodes, int edges, nodes (short x, short z), edges (int a, int b,
// byte flags: 1 = cars, 2 = wide, 4 = steps, 8 = no foot traffic, 16 = bridge, 32 = tunnel)
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { X, Z, x0, x1, z0, z1 } from './area.mjs';
import { align } from './clearance.mjs';
const [work, out] = process.argv.slice(2), dir = path.join(work, 'osm');
const CARS = new Set(['primary', 'secondary', 'tertiary', 'residential', 'unclassified', 'living_street', 'primary_link', 'secondary_link', 'tertiary_link', 'service', 'motorway', 'motorway_link', 'trunk', 'trunk_link']);
const WIDE = new Set(['primary', 'secondary', 'tertiary', 'motorway', 'trunk']);
const FEET = new Set(['pedestrian', 'footway', 'path', 'steps', 'service', 'track']);
const at = new Map(), ways = new Map();
for (const f of fs.readdirSync(dir).filter(f => /^-?\d+_-?\d+\.json\.gz$/.test(f))) for (const e of JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))))) {
  if (e.type === 'node') { if (!at.has(e.id)) at.set(e.id, [X(e.lon), Z(e.lat)]); }
  else if (e.type === 'way' && e.tags?.highway && !ways.has(e.id)) {
    const t = e.tags, express = /^(motorway|trunk)/.test(t.highway);
    const bridge = /^(yes|viaduct|boardwalk)$/.test(t.bridge), tunnel = /^(yes|1|covered)$/.test(t.tunnel);
    const cars = CARS.has(t.highway) && !['no','private','agricultural','forestry'].includes(t.motorcar ?? t.motor_vehicle ?? t.vehicle)
      && t.service !== 'emergency_access' && t.tunnel !== 'building_passage';
    const walk = !express && !tunnel && t.foot !== 'no' && (FEET.has(t.highway) || CARS.has(t.highway));
    if (!cars && !walk || t.indoor === 'yes' || t.area === 'yes' || ['private', 'no'].includes(t.access)
      || t.location === 'underground' || +t.layer < 0 && !tunnel) continue;
    ways.set(e.id, { n: e.nodes, f: (cars ? 1 : 0) | (WIDE.has(t.highway) ? 2 : 0) | (t.highway === 'steps' ? 4 : 0)
      | (walk ? 0 : 8) | (bridge ? 16 : tunnel ? 32 : 0) });
  }
}
const used = new Map(); for (const w of ways.values()) w.n.forEach((id, i) => used.set(id, (used.get(id) || 0) + (i && i < w.n.length - 1 ? 1 : 2)));
const inside = p => p && p[0] >= x0 + 24 && p[0] < x1 - 24 && p[1] >= z0 + 24 && p[1] < z1 - 24;
const index = new Map(), nodes = [], edges = new Map();
const node = id => { if (!index.has(id)) { index.set(id, nodes.length); nodes.push(at.get(id)); } return index.get(id); };
const link = (a, b, f) => { if (a === b) return; const k = a < b ? a + ',' + b : b + ',' + a, o = edges.get(k); edges.set(k, o === undefined ? f : o | f & 3); };
for (const w of ways.values()) {
  let keep = null;
  w.n.forEach((id, i) => {
    const p = at.get(id); if (!inside(p)) { keep = null; return; }
    // joints between ways stay; points that only bend a line by a hand's breadth go
    if (keep !== null && used.get(id) < 2 && inside(at.get(w.n[i + 1]))) {
      const a = at.get(keep), b = at.get(w.n[i + 1]), l = Math.hypot(b[0] - a[0], b[1] - a[1]);
      if (l && l < 45 && Math.abs((b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0])) / l < .6) return;
    }
    if (keep !== null) link(node(keep), node(id), w.f);
    keep = id;
  });
}
// long stretches get points every 30 m, so that a route can be joined anywhere
let list = [];
for (const [k, f] of edges) {
  const [a, b] = k.split(',').map(Number), p = nodes[a], q = nodes[b], n = Math.ceil(Math.hypot(q[0] - p[0], q[1] - p[1]) / 30);
  let last = a; for (let i = 1; i < n; i++) { nodes.push([p[0] + (q[0] - p[0]) * i / n, p[1] + (q[1] - p[1]) * i / n]); list.push([last, nodes.length - 1, f]); last = nodes.length - 1; }
  list.push([last, b, f]);
}
for (const p of nodes) { p[0]=Math.floor(p[0]); p[1]=Math.floor(p[1]); }
list = align(nodes,list);
// The game's prison has a driveway from Via Francesco Lauria across
// the green (RealGrounds.access). Join it above the crossing underpass.
const spur = ([x,z]) => nodes.findIndex(([a,b])=>x===a && z===b);
const street=spur([2559,-2533]), gate=spur([2567,-2508]);
if (street>=0 && gate>=0) {
  const turn=nodes.push([2564,-2532])-1, forecourt=nodes.push([2564,-2511])-1;
  list.push([street,turn,1],[turn,forecourt,1],[forecourt,gate,1]);
}
// the biggest connected net; cars that end up in a separate yard become paths
const part = test => { const p = nodes.map((_, i) => i), find = i => { while (p[i] !== i) i = p[i] = p[p[i]]; return i; }; for (const [a, b, f] of list) if (test(f)) p[find(a)] = find(b); const n = new Map(); nodes.forEach((_, i) => n.set(find(i), (n.get(find(i)) || 0) + 1)); const top = [...n].sort((a, b) => b[1] - a[1])[0][0]; return i => find(i) === top; };
const main = part(() => true), cars = part(f => f & 1), map = new Map(), kept = list.filter(e => main(e[0]));
for (const e of kept) { if (e[2] & 1 && !cars(e[0])) e[2] &= ~3; for (const i of [e[0], e[1]]) if (!map.has(i)) map.set(i, map.size); }
const b = Buffer.alloc(12 + map.size * 4 + kept.length * 9); b.writeInt32BE(0x53545231, 0); b.writeInt32BE(map.size, 4); b.writeInt32BE(kept.length, 8);
for (const [i, k] of map) { b.writeInt16BE(Math.floor(nodes[i][0]), 12 + k * 4); b.writeInt16BE(Math.floor(nodes[i][1]), 14 + k * 4); }
kept.forEach(([a, c, f], i) => { const o = 12 + map.size * 4 + i * 9; b.writeInt32BE(map.get(a), o); b.writeInt32BE(map.get(c), o + 4); b[o + 8] = f; });
const gz = zlib.gzipSync(b, { level: 9 }); fs.writeFileSync(path.join(out, 'strade.gz'), gz);
console.log('street nodes', map.size, 'edges', kept.length, 'for cars', kept.filter(e => e[2] & 1).length, 'of', list.length, (gz.length / 1e3).toFixed(0) + ' kB');
