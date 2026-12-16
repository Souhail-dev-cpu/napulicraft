import zlib from 'node:zlib';
const T = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ n >>> 1 : n >>> 1; return n >>> 0; });
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t, 'latin1'), d]); let c = 0xffffffff; for (const v of b) c = T[(c ^ v) & 255] ^ c >>> 8; const l = Buffer.alloc(4), e = Buffer.alloc(4); l.writeUInt32BE(d.length); e.writeUInt32BE((c ^ 0xffffffff) >>> 0); return Buffer.concat([l, b, e]); };
export function png(w, h, at) {
  const raw = Buffer.alloc(h * (w * 3 + 1)); for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) raw.set(at(i, j).map(v => v & 255), j * (w * 3 + 1) + 1 + i * 3);
  const ih = Buffer.alloc(13); ih.writeUInt32BE(w, 0); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 2;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
