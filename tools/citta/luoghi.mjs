// Where the things of the living city go, worked out on the real map and checked cell by cell: Christmas lights across the
// streets, umbrellas on the beaches, bicycle racks.   node tools/citta/luoghi.mjs
import fs from 'fs'; import zlib from 'zlib';
const dir = 'src/features/world/main/resources/data/napuli/real_map/', cache = {}, plates = [], stops = [];
const names = fs.readdirSync(dir).filter(f => /^t_/.test(f)).map(f => f.match(/t_(-?\d+)_(-?\d+)/).slice(1).map(Number));
const raw = k => zlib.gunzipSync(fs.readFileSync(dir + 't_' + k + '.gz'));
for (const [x, z] of names) { const b = raw(x + '_' + z), j = JSON.parse(b.subarray(8, 8 + b.readInt32BE(4)).toString()); for (const f of j.furniture) { if (f[0] === 'targa_via') plates.push(f); if (['insegna_metro', 'pensilina', 'statua', 'fontana'].includes(f[0])) stops.push(f); } }
function tile(k) {
  if (k in cache) return cache[k]; if (!fs.existsSync(dir + 't_' + k + '.gz')) return cache[k] = null;
  const b = raw(k); let o = 4; o += 4 + b.readInt32BE(o); const n = b.readInt32BE(o); o += 4; const pal = []; for (let i = 0; i < n; i++) { pal.push(b.readInt32BE(o)); o += 4; } o += 4 + b.readInt32BE(o) * 5;
  const g = () => { const s = b.subarray(o, o + (1 << 20)); o += 1 << 20; return s; }; return cache[k] = { pal, surface: g(), low: g(), high: g(), idLow: g(), idHigh: g() };
}
const NONE = { s: 1, g: 0, id: 0 }, cell = (x, z) => { x = Math.floor(x); z = Math.floor(z); const t = tile((x >> 10) + '_' + (z >> 10)); if (!t) return NONE; const i = (z & 1023) << 10 | x & 1023; return { s: t.surface[i], g: t.low[i] | t.high[i] << 8, id: t.pal[t.idLow[i] | t.idHigh[i] << 8] }; };
const wall = (x, z) => cell(x, z).id !== 0, out = (module, name, v) => { fs.mkdirSync(`src/features/${module}/main/resources/data/napuli`, { recursive: true }); fs.writeFileSync(`src/features/${module}/main/resources/data/napuli/${name}.json`, JSON.stringify(v)); };

// ---- lights: the narrowest cross-section of the street, centred between the fronts
const STREETS = { 'Via San Gregorio Armeno': 9, 'Via dei Tribunali': 13, 'Via Benedetto Croce': 13, 'Via San Biagio dei Librai': 13, 'Via Toledo': 17, 'Via Chiaia': 15, 'Via Alessandro Scarlatti': 18, 'Via Luca Giordano': 18, 'Via dei Mille': 18, 'Via Gaetano Filangieri': 17, 'Via Calabritto': 16, 'Via Port\'Alba': 9, 'Via Santa Maria di Costantinopoli': 14, 'Via Verdi': 16, 'Via San Carlo': 18, 'Via Vergini': 14, 'Via Arena della Sanità': 14, 'Via Pignasecca': 11, 'Via Bernini': 18, 'Via Epomeo': 18, 'Via Marechiaro': 14, 'Corso San Giovanni a Teduccio': 18 };
const lights = [], count = {};
const near = (x, z, name) => { let best = null, d = 75 * 75; for (const p of plates) { const q = (p[1] - x) ** 2 + (p[2] - z) ** 2; if (q < d) { d = q; best = p; } } return best && best[4] === name; };
for (const [name, gap] of Object.entries(STREETS)) for (const p of plates.filter(p => p[4] === name)) for (let dx = -70; dx <= 70; dx += 2) for (let dz = -70; dz <= 70; dz += 2) {
  const x = p[1] + dx, z = p[2] + dz, c = cell(x, z); if (c.id || ![0, 2, 3, 4, 8, 9, 10].includes(c.s) || !near(x, z, name)) continue;
  let best = null; for (let a = 0; a < 180; a += 7.5) { const r = a * Math.PI / 180, ux = Math.cos(r), uz = Math.sin(r); let l = 0, m = 0; while (l < 15 && !wall(x + .5 - ux * l, z + .5 - uz * l)) l += .5; while (m < 15 && !wall(x + .5 + ux * m, z + .5 + uz * m)) m += .5; if (l < 15 && m < 15 && (!best || l + m < best.w)) best = { w: l + m, a, x: x + .5 + ux * (m - l) / 2, z: z + .5 + uz * (m - l) / 2 }; }
  if (!best || best.w < 4 || best.w > 17) continue; const ux = -Math.sin(best.a * Math.PI / 180), uz = Math.cos(best.a * Math.PI / 180); let run = 0; for (const s of [-1, 1]) for (let q = 1; q < 14 && !wall(best.x + s * ux * q, best.z + s * uz * q); q++) run++; if (run < 20) continue;
  if (lights.some(l => (l[0] - best.x) ** 2 + (l[1] - best.z) ** 2 < gap * gap)) continue; const k = count[name] = (count[name] || 0) + 1; if (k > 46) continue;
  lights.push([+best.x.toFixed(1), +best.z.toFixed(1), best.a, +best.w.toFixed(1), cell(best.x, best.z).g, name === 'Via San Gregorio Armeno' ? 0 : name === 'Via Toledo' || name === 'Via Chiaia' ? 2 : k % 3]);
}
console.log('luminarie', lights.length, count); out('feste', 'luminarie', lights);

// ---- stalls along San Gregorio Armeno: back to the wall, the middle of the street left free
const stalls = []; for (const [x, z, a, w] of lights.filter(l => l[5] === 0 && near(l[0], l[1], 'Via San Gregorio Armeno'))) for (const s of [-1, 1]) for (const along of [-3, 3]) {
  const ux = Math.cos(a * Math.PI / 180), uz = Math.sin(a * Math.PI / 180), px = x + s * ux * (w / 2 - 1.0) - uz * along, pz = z + s * uz * (w / 2 - 1.0) + ux * along; if (w < 5.6) continue;
  let ok = true; for (let i = -1; i <= 1; i++) for (const d of [-.1, .9, 1.9]) if (wall(px - uz * i * .9 - s * ux * d, pz + ux * i * .9 - s * uz * d)) ok = false; if (!ok || stalls.some(q => (q[0] - px) ** 2 + (q[1] - pz) ** 2 < 9)) continue; stalls.push([+px.toFixed(1), +pz.toFixed(1), +(-s * ux).toFixed(3), +(-s * uz).toFixed(3), cell(px, pz).g]);
}
console.log('bancarelle', stalls.length); out('feste', 'bancarelle', stalls);

// ---- beaches: umbrellas in rows that look at the sea
const LIDI = [['mappatella', 'Spiaggia della Rotonda Diaz', -1468, 476, 0, 4], ['sermoneta', 'Spiaggia di Largo Sermoneta', -2325, 1139, 0, 5], ['elena', 'Bagno Elena', -2827, 1617, 12, 0], ['sirena', 'Bagno Sirena', -2973, 1898, 10, 5], ['monache', 'Spiaggia delle Monache', -3253, 2331, 0, 5], ['marechiaro', 'Lido delle Rose, Marechiaro', -5134, 4822, 12, 0], ['coroglio', 'Spiaggia di Coroglio', -6351, 3866, 0, 5], ['bagnoli', 'Arenile di Bagnoli', -7076, 2500, 8, 0], ['san_giovanni', 'Spiaggia di San Giovanni a Teduccio', 5239, 847, 0, 4]];
const lidi = LIDI.map(([id, name, cx, cz, entry, brolly]) => {
  const sand = (x, z) => { const c = cell(x, z); return c.s === 13 && !c.id; }, sea = (x, z) => { const c = cell(x, z); return c.s === 1 && !c.id; }, shore = (x, z) => { let b = null, d = 30 * 30; for (let i = -30; i <= 30; i++) for (let j = -30; j <= 30; j++) { const q = i * i + j * j; if (q < d && sea(x + i, z + j) && sea(x + i * 1.2, z + j * 1.2)) { d = q; b = [i, j]; } } return b && { d: Math.sqrt(d), x: b[0], z: b[1] }; };
  // the edge of the water nearest to the middle gives the way everybody looks
  let mid = null; for (let r = 0; r < 60 && !mid; r++) for (let a = 0; a < 48 && !mid; a++) { const x = Math.round(cx + r * Math.cos(a / 48 * 6.2832)), z = Math.round(cz + r * Math.sin(a / 48 * 6.2832)); if (sand(x, z)) { const s = shore(x, z); if (s && s.d > 7) mid = { x, z, s }; } }
  if (!mid) { console.log('senza riva', id); return null; } const l = Math.hypot(mid.s.x, mid.s.z), fx = mid.s.x / l, fz = mid.s.z / l, rx = -fz, rz = fx, spots = [], free = (x, z, r) => { for (let i = -r; i <= r; i++) for (let j = -r; j <= r; j++) if (!sand(x + i, z + j)) return false; return true; };
  const at = (a, b) => [mid.x + .5 + rx * a + fx * b, mid.z + .5 + rz * a + fz * b];
  for (let row = 0; row < 6; row++) for (let k = 0; k < 15; k++) { const a = (k % 2 ? 1 : -1) * Math.ceil(k / 2) * 3.6, [x, z] = at(a, mid.s.d - 5.5 - row * 4.2); if (!free(x, z, 2)) continue; const s = shore(Math.floor(x), Math.floor(z)); if (!s || s.d < 3.4) continue; spots.push([+x.toFixed(1), +z.toFixed(1), row, cell(x, z).g]); }
  let desk = null, tower = null, cabins = []; for (let b = 0; b < 95 && !tower; b++) for (const a of [1.8, -1.8, 5.4, -5.4]) { const [x, z] = at(a, mid.s.d - 2.6 - b * .3); if (free(x, z, 1)) { tower = [Math.floor(x), Math.floor(z)]; break; } }
  for (let b = 30; b > -40 && (!desk || cabins.length < 4); b--) for (let a = -26; a <= 26; a += 2.2) { const [x, z] = at(a, -b); if (!free(x, z, 1) || spots.some(s => (s[0] - x) ** 2 + (s[1] - z) ** 2 < 9) || cabins.concat(desk ? [desk] : []).some(s => (s[0] - x) ** 2 + (s[1] - z) ** 2 < 4)) continue; if (cabins.length < 4 && b > 0) cabins.push([+x.toFixed(1), +z.toFixed(1), cell(x, z).g]); else if (!desk) desk = [Math.floor(x), Math.floor(z)]; }
  // moorings: open water, twelve metres of it all round
  let boats = []; for (let b = 6; b < 46 && boats.length < 3; b += 1) for (const a of [-7, 0, 7, -14, 14]) { const [x, z] = at(a, mid.s.d + b); let ok = true; for (let i = -4; i <= 4; i += 2) for (let j = -4; j <= 4; j += 2) if (!sea(x + i, z + j)) ok = false; if (ok && !boats.some(q => (q[0] - x) ** 2 + (q[1] - z) ** 2 < 36) && boats.length < 3) boats.push([+x.toFixed(1), +z.toFixed(1)]); }
  const v = { id, name, entry, brolly, look: [+fx.toFixed(3), +fz.toFixed(3)], at: [mid.x, mid.z, cell(mid.x, mid.z).g], spots: spots.slice(0, 26), desk: desk || tower, tower, cabins, boats }; console.log(id, 'ombrelloni', v.spots.length, 'cabine', cabins.length, 'barche', boats.length, 'riva', mid.s.d.toFixed(1), 'banco', v.desk, 'torre', tower, 'quota', v.at[2]); return v;
}).filter(Boolean); out('mare', 'lidi', lidi);

// ---- racks: seven metres of free paving near a station, a bus stop or a statue
const racks = []; for (const s of stops) { if (racks.some(r => (r[0] - s[1]) ** 2 + (r[1] - s[2]) ** 2 < 330 ** 2)) continue; let done = false; for (let r = 4; r < 26 && !done; r += 2) for (let t = 0; t < 16 && !done; t++) { const x = s[1] + Math.round(r * Math.cos(t * .3927)), z = s[2] + Math.round(r * Math.sin(t * .3927)); for (const [ux, uz] of [[1, 0], [0, 1]]) { const g = cell(x, z).g; let ok = true; for (let a = -4; a <= 4; a++) for (let b = -2; b <= 2; b++) { const c = cell(x + ux * a + uz * b, z + uz * a + ux * b); if (c.id || ![0, 3].includes(c.s) || c.g !== g) ok = false; } if (ok) { racks.push([x, z, ux ? 0 : 90, g, s[4] || '']); done = true; break; } } } }
console.log('rastrelliere', racks.length); out('bici', 'rastrelliere', racks);

// ---- bins for the sorted waste, several places for each: the game takes the first without a front door behind it; back to a wall without a shop, the carriageway in front near enough for the lorry
const shops = new Map(), things = new Map(), put = (m, x, z) => { const k = (x >> 4) + '_' + (z >> 4); if (!m.has(k)) m.set(k, []); m.get(k).push([x, z]); }, close = (m, x, z, r) => { for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) for (const p of m.get(((x >> 4) + i) + '_' + ((z >> 4) + j)) || []) if ((p[0] - x) ** 2 + (p[1] - z) ** 2 < r * r) return true; return false; };
for (const [tx, tz] of names) { const b = raw(tx + '_' + tz), j = JSON.parse(b.subarray(8, 8 + b.readInt32BE(4)).toString()); for (const s of j.shops) put(shops, s[1], s[2]); for (const f of j.furniture) put(things, f[1], f[2]); }
// the lane of the lorry, two metres at a time, the same walk as Raccolta.run
const lane = (x, z, r) => { for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) { const c = cell(x + i * r, z + j * r); if (c.id || ![0, 2, 3, 4, 8].includes(c.s)) return false; } return true; };
const drive = (x, z, dx, dz) => { let a = Math.atan2(dz, dx), n = 0; for (; n < 24; n++) { let best = -1, turn = 0; for (let d = -.45; d <= .46; d += .09) { let free = 0; for (let r = .5; r < 9 && lane(x + Math.cos(a + d) * r, z + Math.sin(a + d) * r, 1.15); r += .5) free = r; free -= Math.abs(d) * 2.5; if (free > best) { best = free; turn = d; } } if (best < 2.2) break; a += turn; x += Math.cos(a) * 2; z += Math.sin(a) * 2; } return n; };
const bins = []; for (const p of plates) { if (bins.some(q => (q[0][0] - p[1]) ** 2 + (q[0][1] - p[2]) ** 2 < 150 ** 2)) continue; let done = false; const found = []; for (let r = 3; r < 62 && !done; r += 1.5) for (let t = 0; t < 32 && !done; t++) { const x = p[1] + Math.round(r * Math.cos(t * .19635)), z = p[2] + Math.round(r * Math.sin(t * .19635)), c = cell(x, z); if (c.id || ![0, 3, 4].includes(c.s)) continue;
  for (const [fx, fz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { let ok = true, road = 0; for (let i = -2; i <= 2 && ok; i++) { if (!wall(x - fx + fz * i, z - fz + fx * i)) ok = false; for (let d = 0; d < 3 && ok; d++) { const q = cell(x + fx * d + fz * i, z + fz * d + fx * i); if (q.id || d < 2 && (![0, 3, 4].includes(q.s) || q.g !== c.g)) ok = false; } } if (!ok || close(shops, x, z, 5) || close(things, x, z, 3)) continue; for (let d = 2; d < 10 && !road; d++) { const q = cell(x + fx * d, z + fz * d); if (q.id) break; if (q.s === 2 || c.s === 4 && d > 2) road = d; } const out = road + 1.9, ox = x + .5 + fx * out, oz = z + .5 + fz * out; if (!road || !lane(ox, oz, 1.15) || drive(ox, oz, fz, -fx) < 6 || drive(ox, oz, -fz, fx) < 6) continue; if (found.some(q => (q[0] - x) ** 2 + (q[1] - z) ** 2 < 6)) continue; found.push([x, z, fx ? (fx > 0 ? -90 : 90) : fz > 0 ? 0 : 180, c.g, road]); done = found.length > 25; break; } } if (found.length) bins.push(found); }
console.log('bidoni', bins.length); out('rifiuti', 'bidoni', bins);
