// Ships and aeroplanes, synthesised from scratch: node tools/audio/viaggi.cjs (needs ffmpeg on the path).
const fs = require('fs'), path = require('path'), cp = require('child_process'), os = require('os');
const RATE = 44100, OUT = 'src/features/viaggi/main/resources/assets/napuli/sounds/viaggi', TAU = 2 * Math.PI;
let seed = 11; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647 * 2 - 1;
const band = (n, lo, hi) => { const b = new Float64Array(n), k1 = 1 - Math.exp(-TAU * hi / RATE), k2 = 1 - Math.exp(-TAU * lo / RATE); let a = 0, a2 = 0, c = 0; for (let i = 0; i < n; i++) { a += k1 * (rnd() - a); a2 += k1 * (a - a2); c += k2 * (a2 - c); b[i] = a2 - c; } return b; };
// a loop without a seam: the tail is faded over the head
const loop = (s, make) => { const n = Math.floor(s * RATE), f = Math.floor(.6 * RATE), raw = make(n + f), b = new Float64Array(n); for (let i = 0; i < n; i++) { const k = Math.min(1, i / f); b[i] = i < f ? raw[i] * Math.sqrt(k) + raw[n + i] * Math.sqrt(1 - k) : raw[i]; } return b; };
const S = {
  jet: () => loop(5, n => { const low = band(n, 40, 260), mid = band(n, 260, 1500), air = band(n, 1500, 7000); return low.map((v, i) => { const t = i / RATE, w = 1 + .12 * Math.sin(TAU * .4 * t); return v * 4.2 * w + mid[i] * 1.7 + air[i] * .55 + .035 * Math.sin(TAU * 1240 * t) + .02 * Math.sin(TAU * 2480 * t + Math.sin(TAU * 3 * t)); }); }),
  motore: () => loop(4, n => { const low = band(n, 30, 140), water = band(n, 500, 3500); return low.map((v, i) => { const t = i / RATE; let s = 0; for (let h = 1; h < 7; h++) s += Math.sin(TAU * 27.5 * h * t + h) / (h + 1); return v * 2.6 + s * .22 * (.85 + .15 * Math.sin(TAU * 4.5 * t)) + water[i] * .5; }); }),
  corno: () => { const n = Math.floor(4.4 * RATE), b = new Float64Array(n), air = band(n, 200, 2500); for (let i = 0; i < n; i++) { const t = i / RATE, e = Math.min(1, t / .22) * (t < 3 ? 1 : Math.exp(-(t - 3) * 3.4)); let s = 0; for (const [f, a] of [[73.4, 1], [110, .8], [146.8, .55]]) for (let h = 1; h < 9; h++) s += a * Math.sin(TAU * f * h * t * (1 - .004 * Math.exp(-t * 6)) + h * .7) / Math.pow(h, 1.15); b[i] = Math.tanh(s * .55) * e * .8 + air[i] * e * .25; } return b; },
  gabbiano: () => { const n = Math.floor(2.1 * RATE), b = new Float64Array(n); let ph = 0; for (const [at, len, f] of [[0, .42, 1250], [.5, .3, 1380], [.86, .26, 1420], [1.18, .24, 1400], [1.5, .34, 1300]]) for (let i = 0; i < len * RATE; i++) { const k = i / (len * RATE), fr = f * (1 + .32 * Math.sin(Math.PI * Math.min(1, k * 1.25)) - .22 * k); ph += TAU * fr / RATE; const j = Math.floor(at * RATE) + i; if (j < n) b[j] += (Math.sin(ph) + .55 * Math.sin(2 * ph) + .4 * Math.sin(3 * ph)) * Math.sin(Math.PI * k) ** .6 * .4 * (1 + .25 * Math.sin(TAU * 38 * i / RATE)); } return b; }
};
fs.mkdirSync(OUT, { recursive: true });
for (const [name, make] of Object.entries(S)) {
  const b = make(); let peak = 0; for (const v of b) peak = Math.max(peak, Math.abs(v)); const w = Buffer.alloc(44 + b.length * 2);
  w.write('RIFF', 0); w.writeUInt32LE(36 + b.length * 2, 4); w.write('WAVEfmt ', 8); w.writeUInt32LE(16, 16); w.writeUInt16LE(1, 20); w.writeUInt16LE(1, 22); w.writeUInt32LE(RATE, 24); w.writeUInt32LE(RATE * 2, 28); w.writeUInt16LE(2, 32); w.writeUInt16LE(16, 34); w.write('data', 36); w.writeUInt32LE(b.length * 2, 40);
  b.forEach((v, i) => w.writeInt16LE(Math.round(v / peak * 29000), 44 + i * 2)); const tmp = path.join(os.tmpdir(), 'viaggi_' + name + '.wav'); fs.writeFileSync(tmp, w);
  cp.execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '4', path.join(OUT, name + '.ogg')]); fs.unlinkSync(tmp); console.log(name, (b.length / RATE).toFixed(2) + 's');
}
