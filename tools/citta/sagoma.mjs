// The outline of the city as seen from far away: for every square of 16 m the highest street or roof, in metres above the sea.
// Ships and planes behind a hill are hidden with it, without opening the detailed tiles. Run it again when the tiles change:
//   node tools/citta/sagoma.mjs
import fs from 'node:fs'; import zlib from 'node:zlib';
const dir = 'src/features/world/main/resources/data/napuli/real_map/', city = JSON.parse(zlib.gunzipSync(fs.readFileSync(dir + 'city.gz')));
const [x0, z0, width, depth] = city.area, w = width >> 4, h = depth >> 4, out = Buffer.alloc(w * h * 2);
const grades = zlib.gunzipSync(fs.readFileSync(dir + 'pendenze.gz')), changes = new Map();
for (let n = grades.readInt32BE(), i = 4; n > 0; n--) {
  const key = grades.readInt16BE(i) + '_' + grades.readInt16BE(i + 2), count = grades.readInt32BE(i + 4);
  i += 8;
  changes.set(key, grades.subarray(i, i + 4 * count));
  i += 4 * count;
}
for (const name of city.tiles) {
  const [tx, tz] = name.split('_').map(Number), b = zlib.gunzipSync(fs.readFileSync(`${dir}t_${name}.gz`)); let o = 4; o += 4 + b.readInt32BE(o);
  const n = b.readInt32BE(o); o += 4; const palette = []; for (let i = 0; i < n; i++, o += 4) palette.push(b.readInt32BE(o)); o += 4 + b.readInt32BE(o) * 5;
  const plane = k => b.subarray(o + (k << 20), o + (k + 1 << 20)), low = plane(1), high = plane(2), idLow = plane(3), idHigh = plane(4);
  const entries = changes.get(name);
  if (entries) for (let i = 0; i < entries.length; i += 4) {
    const entry = entries.readUInt32BE(i), cell = entry >> 10;
    low[cell] = entry & 255;
    high[cell] = (entry >> 8) & 3;
  }
  for (let i = 0; i < 1 << 20; i++) {
    const id = palette[idLow[i] | idHigh[i] << 8], top = id ? city.buildings[id - 1][0] + city.buildings[id - 1][1] : low[i] | high[i] << 8;
    const at = (((tz << 10) + (i >> 10) - z0 >> 4) * w + ((tx << 10) + (i & 1023) - x0 >> 4)) * 2; if (top > out.readUInt16BE(at)) out.writeUInt16BE(top, at);
  }
}
// A raised deck can be the highest point in a chunk even above a deep valley.
const works = zlib.gunzipSync(fs.readFileSync(dir + 'opere.gz'));
for (let n = works.readInt32BE(), i = 4; n > 0; n--) {
  const cx = works.readInt16BE(i), cz = works.readInt16BE(i+2), count = works.readUInt16BE(i+4);
  const at = ((cz - (z0>>4))*w + cx - (x0>>4))*2;
  i += 6;
  for (let k=0; k<count; k++, i+=4) {
    const v = works.readUInt32BE(i);
    if (v&1) continue;
    const top = (v>>14 & 1023) - 32 + (v&2 ? 1 : 0);
    if (top > out.readUInt16BE(at)) out.writeUInt16BE(top,at);
  }
}
fs.writeFileSync(dir + 'sagoma.gz', zlib.gzipSync(out, {level: 9})); console.log(w, h, fs.statSync(dir + 'sagoma.gz').size);
