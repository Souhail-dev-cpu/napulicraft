// Read the packed 1:1 map without the OSM/LiDAR work directory. Run with node tools/real-map/audit.mjs.
import { readFileSync, writeFileSync } from 'node:fs';
import { gzipSync } from 'node:zlib';
import { grades } from './grades.mjs';
import { lanes } from './lanes.mjs';
import { entrances as planEntrances } from './access.mjs';
import { dir, read, city } from './packed.mjs';
import { join } from 'node:path';
import assert from 'node:assert/strict';

const { area: [x0, z0, width, depth], buildings, tile: side, tiles } = city;
const cells = side * side, seen = new Set(tiles);
assert.equal(side, 1024);
assert.equal(seen.size, tiles.length, 'duplicate tiles');
const streets = grades([x0, z0, width, depth]);
const traffic = lanes();
const known = read('altezze');
assert.equal(known.length, 4 + 6 * known.readUInt32BE());
for (let offset = 4; offset < known.length; offset += 6)
  streets.protect(known.readInt16BE(offset), known.readInt16BE(offset + 2));
for (const stop of Object.values(JSON.parse(readFileSync(join(dir, 'fermate.json')))))
  for (const [x, , z] of Object.values(stop)) streets.protect(x, z);
const footprints = new Uint32Array(buildings.length + 1), doors = new Uint32Array(footprints.length);
const stats = { tiles: 0, buildings: buildings.length, shops: 0, furniture: 0, canopies: 0, fronts: 0, highest: 0 };
const directions = [[0, -1], [1, 0], [0, 1], [-1, 0]];
const borders = new Map(), storefronts = [];
const address = (x, z) => (z - z0) * width + x - x0;
const entrances = new Set();
const passages = JSON.parse(readFileSync(join(dir, '..', 'androni.json')));
for (const passage of passages) {
  entrances.add(passage[6][3]);
  entrances.add(passage[7][3]);
  // Both ends are fixed in the passage table, even when the courtyard
  // surface is ordinary terrain. Mirror Androni.Passage.at(-1/length).
  let [x,z,,,way] = passage;
  const [dx,dz] = directions['NESW'.indexOf(way[0])];
  streets.protect(x-dx,z-dz);
  for (const step of way.slice(1) + way.at(-1)) {
    const [a,b] = directions['NESW'.indexOf(step)];
    x+=a;
    z+=b;
  }
  streets.protect(x,z);
}

for (let tz = z0 / side; tz < (z0 + depth) / side; tz++) {
  for (let tx = x0 / side; tx < (x0 + width) / side; tx++) {
    const key = tx + '_' + tz;
    if (!seen.has(key)) continue; // open water
    const buf = read('t_' + key);
    let offset = 0;
    function int() { const n = buf.readUInt32BE(offset); offset += 4; return n; }
    assert.equal(int(), 0x4e415033, key);
    const size = int(), { shops, furniture } = JSON.parse(buf.subarray(offset, offset + size));
    offset += size;
    stats.tiles++;
    stats.shops += shops.length;
    stats.furniture += furniture.length;
    for (const [, x, z] of shops) streets.protect(x, z);
    for (const [, x, z] of [...shops, ...furniture]) assert.ok((x >> 10) === tx && (z >> 10) === tz, key + ' misplaced item ' + [x, z]);
    const palette = Array.from({ length: int() }, int);
    for (const id of palette) assert.ok(id <= buildings.length, key + ' building ' + id);
    const trees = int();
    const items = [...furniture];
    stats.canopies += trees;
    for (let i = 0; i < trees; i++, offset += 5) {
      assert.ok(buf.readUInt16BE(offset) < side && buf.readUInt16BE(offset + 2) < side && buf[offset + 4] > 0, key + ' tree ' + i);
      items.push(['chioma',tx*side+buf.readUInt16BE(offset),tz*side+buf.readUInt16BE(offset+2)]);
    }
    const [surface, low, high, idLow, idHigh, wall, inner, roof] = Array.from({ length: 8 }, () => {
      const plane = buf.subarray(offset, offset + cells);
      offset += cells;
      return plane;
    });
    const building = i => palette[idLow[i] | idHigh[i] << 8];
    const lanes = traffic.tile(key,surface,low,high,building,wall,items,shops,streets.reserved);
    // The two missing street doors already supplied by RealMap.read in the Quartieri.
    if (tx === -1 && tz === -1) for (const [x, z] of [[-279, -479], [-245, -416]])
      entrances.add(building((z & 1023) * side + (x & 1023)));
    for (const [, x, z, facing] of shops) {
      const [dx, dz] = directions[facing], fx = x - dx, fz = z - dz;
      const i = (z & 1023) * side + (x & 1023);
      // The pavement and its shop window can be in different tiles.
      const id = (fx >> 10) === tx && (fz >> 10) === tz ? building(i - dx - dz * side) : null;
      storefronts.push({ fx, fz, id, pavement: low[i] | high[i] << 8 });
    }
    for (let i = 0; i < cells; i++) {
      const x = i & 1023, z = i >> 10, id = building(i), s = surface[i];
      const ground = low[i] | high[i] << 8;
      if (s > 17 || id === undefined || (wall[i] & 15) > 5 || wall[i] >= 64 || inner[i] > 15 || ground + 62 >= 576)
        throw Error(key + ' invalid cell ' + [x, z, s, id, wall[i], inner[i], ground]);
      stats.highest = Math.max(stats.highest, ground);
      if (id) {
        footprints[id]++;
        if (!x || !z || x === 1023 || z === 1023) borders.set(address(tx * side + x, tz * side + z), id);
        if ((wall[i] & 15) === 4) {
          doors[id]++;
          const [dx, dz] = directions[wall[i] >> 4];
          // Opposite landings are 16 m apart vertically in 12 horizontal
          // cells. Both west doors here have a clear five-metre run inside.
          if (!(tx * side + x === 365 && tz * side + z === -2854 || tx * side + x === 362 && tz * side + z === -2863))
            streets.protect(tx * side + x + dx, tz * side + z + dz);
        }
        if (62 + buildings[id - 1][0] + (roof[i] || buildings[id - 1][1]) + 1 >= 576) throw Error(key + ' roof too high ' + id);
      } else streets.cell(tx * side + x, tz * side + z, s, ground, lanes.dist[i], lanes.dx[i], lanes.dz[i]);
    }
    const lines = int();
    stats.fronts += lines;
    for (let i = 0; i < lines; i++) {
      assert.ok(buf.readUInt16BE(offset) < palette.length, key + ' front ' + i);
      offset += 12 + buf[offset + 11] * 4;
    }
    assert.equal(offset, buf.length, key + ' length');
  }
}
assert.equal(stats.tiles, seen.size, 'tile outside map');
const places = JSON.parse(readFileSync(join(dir,'luoghi.json')));
const landings = [...Object.values(places.units).map(u=>u.path[0]),
  ...Object.values(places.shops).map(s=>s.street), ...Object.values(places.points)];
for (const [x,,z] of landings) streets.keepLanding(x,z);
for (const stop of Object.values(JSON.parse(readFileSync(join(dir, 'fermate.json')))))
  for (const [x,,z] of Object.values(stop)) streets.keepLanding(x,z);
stats.lowShops = 0;
stats.loweredThresholds = 0;
for (const { fx, fz, id, pavement } of storefronts) {
  const buildingId = id ?? borders.get(address(fx, fz));
  const b = buildings[buildingId - 1];
  assert.ok(b, 'No building behind shop at ' + [fx, fz]);
  entrances.add(buildingId);
  const [base, height] = b, first = height >= 9 ? 5 : 3;
  const clearance = base + (first < height - 3 ? first : height) - pavement;
  assert.ok(clearance >= 2, 'Shop too low at ' + [fx, fz]);
  if (clearance < 4) stats.lowShops++;
  if (clearance === 2) stats.loweredThresholds++;
}
stats.emptyFootprints = footprints.slice(1).filter(n => !n).length;
const stairs = [];
stats.noMappedDoorWithStairs = 0;
for (const [i, b] of buildings.entries()) {
  if (b[4] !== 0 || b[5] || !b[10] || !footprints[i + 1] || doors[i + 1]) continue;
  stats.noMappedDoorWithStairs++;
  const [x, z] = b.slice(8, 10);
  if (!entrances.has(i + 1) && x >= x0 && x < x0 + width && z >= z0 && z < z0 + depth) stairs.push(i+1);
}
const { data, stats: roadSteps, jumps, walls } = streets.solve();
stats.lanes = traffic.stats;
assert.equal(roadSteps.after, 0, 'Unresolved road jumps');
assert.ok(roadSteps.hills.maxAfter <= 4, 'Unresolved cliff');
const paths = planEntrances(stairs, data, traffic.encode());
stats.newEntrances = paths.length;
const access = Buffer.from('[\n' + paths.map(p => JSON.stringify(p)).join(',\n') + '\n]\n');
const pathFile = join(dir,'accessi.json');
if (process.argv.includes('--write')) writeFileSync(pathFile, access);
else if (!process.argv.includes('--preview')) assert.deepEqual(JSON.parse(readFileSync(pathFile)), paths, 'Outdated passages');
const details = process.argv.includes('--details') ? { stairs: stairs.map(id=>buildings[id-1].slice(8,10)), jumps, walls } : {};
console.log(JSON.stringify({ ...stats, roadSteps, ...details }, null, 2));
if (process.argv.includes('--write')) writeFileSync(join(dir, 'pendenze.gz'), gzipSync(data, { level: 9 }));
else if (!process.argv.includes('--preview')) assert.ok(data.equals(read('pendenze')), 'Run audit.mjs --write to update pendenze.gz');
if (process.argv.includes('--write')) writeFileSync(join(dir,'corsie.gz'),gzipSync(traffic.encode(),{level:9}));
else if (!process.argv.includes('--preview')) assert.ok(traffic.encode().equals(read('corsie')), 'Outdated lane clearances');
