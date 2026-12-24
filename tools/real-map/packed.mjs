// Random access to the released survey. Used by the entrance and road structure planners.
import { readFileSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';

export const dir = fileURLToPath(new URL('../../src/features/world/main/resources/data/napuli/real_map/', import.meta.url));
export const read = name => gunzipSync(readFileSync(join(dir, name + '.gz')));
export const city = JSON.parse(read('city'));
export const index = (x, z) => x + z * 32768;

export function byTile(data) {
  const cuts = new Map();
  for (let n = data.readInt32BE(), i = 4; n > 0; n--) {
    const key = data.readInt16BE(i) + '_' + data.readInt16BE(i + 2), count = data.readInt32BE(i + 4);
    i += 8;
    cuts.set(key, data.subarray(i, i + 4 * count));
    i += 4 * count;
  }
  return cuts;
}

export function survey(grades = read('pendenze'), lanes = read('corsie')) {
  const tiles = new Set(city.tiles), cache = new Map(), cuts = byTile(grades), edits = byTile(lanes);
  const shops = new Set(), furniture = new Set();
  function load(key) {
    const buf = read('t_' + key);
    let at = 8 + buf.readUInt32BE(4);
    const info = JSON.parse(buf.subarray(8, at));
    for (const [, x, z] of info.shops) shops.add(index(x, z));
    for (const [, x, z] of info.furniture) furniture.add(index(x, z));
    const palette = Array.from({ length: buf.readUInt32BE(at) }, (_, i) => buf.readUInt32BE(at + 4 + 4 * i));
    at += 4 + 4 * palette.length;
    at += 4 + 5 * buf.readUInt32BE(at);
    const lane = edits.get(key);
    if (lane) {
      const [tx,tz] = key.split('_').map(Number);
      for (let p = 0; p < lane.length; p += 4) {
        const v=lane.readUInt32BE(p), c=v>>>8, code=v&255;
        if (code>=128) buf[at+c]=code&127;
        else {
          const x=tx*1024+(c&1023), z=tz*1024+(c>>10);
          furniture.delete(index(x,z));
          if (code!==60) furniture.add(index(x+Math.floor(code/11)-5,z+code%11-5));
        }
      }
    }
    const changes = cuts.get(key);
    if (changes) for (let p = 0; p < changes.length; p += 4) {
      const entry = changes.readUInt32BE(p), cell = entry >> 10;
      buf[at + (1 << 20) + cell] = entry & 255;
      buf[at + (2 << 20) + cell] = entry >> 8 & 3;
    }
    const tile = { buf, at, palette };
    if (cache.size >= 24) cache.delete(cache.keys().next().value);
    cache.set(key, tile);
    return tile;
  }
  function cell(x, z) {
    const key = (x >> 10) + '_' + (z >> 10);
    if (!tiles.has(key)) return { s: 1, h: 0, id: 0, wall: 0 };
    const { buf, at, palette } = cache.get(key) ?? load(key);
    const i = at + ((z & 1023) << 10) + (x & 1023), v = n => buf[i + (n << 20)];
    return { s: v(0), h: v(1) | v(2) << 8, id: palette[v(3) | v(4) << 8], wall: v(5) & 15 };
  }
  return { cell, shops, furniture };
}
