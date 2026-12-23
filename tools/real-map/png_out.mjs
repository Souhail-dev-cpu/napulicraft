// Smallest PNG writer: 8 bit RGBA.
import fs from 'node:fs'; import zlib from 'node:zlib';
export function write(file, w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h); for (let y = 0; y < h; y++) Buffer.from(rgba.buffer, rgba.byteOffset + y * w * 4, w * 4).copy(raw, y * (w * 4 + 1) + 1);
  const chunk = (t, d) => { const b = Buffer.alloc(d.length + 12); b.writeUInt32BE(d.length); b.write(t, 4, 'latin1'); d.copy(b, 8); b.writeUInt32BE(zlib.crc32(b.subarray(4, d.length + 8)), d.length + 8); return b; };
  const head = Buffer.alloc(13); head.writeUInt32BE(w); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6;
  fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
}
/** Reads any 8 bit (or palette) PNG without interlacing into RGBA. */
export function read(file) {
  const b = fs.readFileSync(file); let o = 8, w, h, bits, type, pal, clear; const parts = [];
  while (o < b.length) { const n = b.readUInt32BE(o), t = b.toString('latin1', o + 4, o + 8), d = b.subarray(o + 8, o + 8 + n); if (t === 'IHDR') { w = d.readUInt32BE(0); h = d.readUInt32BE(4); bits = d[8]; type = d[9]; } else if (t === 'PLTE') pal = d; else if (t === 'tRNS') clear = d; else if (t === 'IDAT') parts.push(d); o += 12 + n; }
  const raw = zlib.inflateSync(Buffer.concat(parts)), ch = { 0: 1, 2: 3, 3: 1, 4: 2, 6: 4 }[type], line = Math.ceil(w * ch * bits / 8), step = Math.max(1, ch * bits / 8), data = new Uint8Array(w * h * 4); let prev = Buffer.alloc(line);
  for (let y = 0, p = 0; y < h; y++) {
    const f = raw[p++], l = Buffer.from(raw.subarray(p, p + line)); p += line;
    for (let i = 0; i < line; i++) { const a = i >= step ? l[i - step] : 0, u = prev[i], c = i >= step ? prev[i - step] : 0, q = a + u - c, pa = Math.abs(q - a), pb = Math.abs(q - u), pc = Math.abs(q - c); l[i] += f === 1 ? a : f === 2 ? u : f === 3 ? a + u >> 1 : f === 4 ? pa <= pb && pa <= pc ? a : pb <= pc ? u : c : 0; }
    for (let x = 0; x < w; x++) { let v; if (type === 3) { const k = l[x * bits >> 3] >> 8 - bits - x * bits % 8 & (1 << bits) - 1; v = [pal[k * 3], pal[k * 3 + 1], pal[k * 3 + 2], clear && k < clear.length ? clear[k] : 255]; } else { const s = l.subarray(x * ch, x * ch + ch); v = ch > 2 ? [s[0], s[1], s[2], ch === 4 ? s[3] : 255] : [s[0], s[0], s[0], ch === 2 ? s[1] : 255]; } data.set(v, (y * w + x) * 4); }
    prev = l;
  }
  return { w, h, data };
}
