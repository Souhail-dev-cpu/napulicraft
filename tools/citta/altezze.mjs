// The height of the street at every place the mod knows by its coordinates (petrol stations, beaches, stalls, courts, walks...),
// so that a list of places can be read without opening the detailed tiles of half the city.
// Run it again when the tiles, the lists of places or the constants in the sources change:   node tools/citta/altezze.mjs
// StreetHeightsGameTest compares every height with the real map.
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib';
const real = 'src/features/world/main/resources/data/napuli/real_map/', city = JSON.parse(zlib.gunzipSync(fs.readFileSync(real + 'city.gz')));
const [x0, z0, width, depth] = city.area, places = new Map(), present = new Set(city.tiles);
const add = (x, z) => { x = Math.floor(x); z = Math.floor(z); if (x >= x0 && z >= z0 && x < x0 + width && z < z0 + depth) places.set(x + ' ' + z, [x, z]); };
function walk(v) {
  if (Array.isArray(v)) {
    const i = v.findIndex((n, k) => typeof n === 'number' && typeof v[k + 1] === 'number');
    if (i >= 0 && i < 3) add(v[i], v[i + 1]);
    v.forEach(walk);
  } else if (v && typeof v === 'object') { if (typeof v.x === 'number' && typeof v.z === 'number') add(v.x, v.z); Object.values(v).forEach(walk); }
}
const skip = new Set(['androni.json']);
function files(dir, end) { return fs.readdirSync(dir, {withFileTypes: true}).flatMap(f => f.isDirectory() ? files(path.join(dir, f.name), end) : f.name.endsWith(end) ? [path.join(dir, f.name)] : []); }
for (const module of fs.readdirSync('src/features')) {
  const data = `src/features/${module}/main/resources/data/napuli`, java = `src/features/${module}/main/java`;
  if (fs.existsSync(data)) for (const f of fs.readdirSync(data)) if (f.endsWith('.json') && !skip.has(f)) walk(JSON.parse(fs.readFileSync(path.join(data, f))));
  if (fs.existsSync(java)) for (const f of files(java, '.java')) for (const m of fs.readFileSync(f, 'utf8').matchAll(/(?:DailyLife\.ground|CityScenes\.on|new Office|new Vec3)\((-?[\d.]+), (?:0, )?(-?[\d.]+)/g)) add(+m[1], +m[2]);
}
const by = new Map();
for (const p of places.values()) { const k = (p[0] >> 10) + '_' + (p[1] >> 10); if (present.has(k)) (by.get(k) ?? by.set(k, []).get(k)).push(p); }
const out = [];
for (const [name, list] of by) {
  const b = zlib.gunzipSync(fs.readFileSync(`${real}t_${name}.gz`)); let o = 4; o += 4 + b.readInt32BE(o); o += 4 + b.readInt32BE(o) * 4; o += 4 + b.readInt32BE(o) * 5;
  for (const [x, z] of list) { const i = (z & 1023) << 10 | x & 1023; out.push([x, z, b[o + (1 << 20) + i] | b[o + (2 << 20) + i] << 8]); }
}
out.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
const buffer = Buffer.alloc(4 + out.length * 6); buffer.writeInt32BE(out.length);
out.forEach((p, i) => { buffer.writeInt16BE(p[0], 4 + i * 6); buffer.writeInt16BE(p[1], 6 + i * 6); buffer.writeUInt16BE(p[2], 8 + i * 6); });
fs.writeFileSync(real + 'altezze.gz', zlib.gzipSync(buffer, {level: 9})); console.log(out.length, 'places', fs.statSync(real + 'altezze.gz').size, 'bytes');
