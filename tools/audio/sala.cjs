// The noises of the games hall, synthesised from scratch: node tools/audio/sala.cjs (needs ffmpeg on the path).
const fs = require('fs'), path = require('path'), cp = require('child_process'), os = require('os');
const RATE = 44100, OUT = 'src/features/leisure/main/resources/assets/napuli/sounds/sala';
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647 * 2 - 1;
const buf = s => new Float64Array(Math.ceil(s * RATE));
const ping = (b, at, f, amp, decay, bend = 0) => { const n = Math.floor(at * RATE); for (let i = 0; n + i < b.length; i++) { const t = i / RATE; b[n + i] += amp * Math.exp(-t / decay) * Math.sin(2 * Math.PI * (f + bend * t) * t); } };
// band-limited noise: two one-pole filters
const noise = (b, at, len, lo, hi, amp, shape) => { const n = Math.floor(at * RATE), k1 = 1 - Math.exp(-2 * Math.PI * hi / RATE), k2 = 1 - Math.exp(-2 * Math.PI * lo / RATE); let a = 0, c = 0; for (let i = 0; i < len * RATE && n + i < b.length; i++) { a += k1 * (rnd() - a); c += k2 * (a - c); b[n + i] += (a - c) * amp * shape(i / RATE, i / RATE / len); } };
const drop = d => t => Math.exp(-t / d);
const wood = (b, at, amp, k = 1) => { for (const [f, a, d] of [[920, .5, .022], [1480, .4, .014], [2310, .3, .009], [410, .35, .03]]) ping(b, at, f * k * (1 + rnd() * .04), a * amp, d); noise(b, at, .03, 800, 6000, amp * 1.2, drop(.006)); };
const S = {
  biglia: () => { const b = buf(.16); ping(b, 0, 2750, .7, .012); ping(b, 0, 4300, .45, .008); ping(b, 0, 6900, .25, .005); noise(b, 0, .02, 1500, 9000, .8, drop(.002)); return b; },
  sponda: () => { const b = buf(.22); ping(b, 0, 118, .8, .035, -120); noise(b, 0, .1, 120, 900, 2.2, drop(.018)); return b; },
  buca: () => { const b = buf(.75); ping(b, 0, 150, .5, .05); noise(b, 0, .1, 100, 1200, 1.6, drop(.03)); wood(b, .11, .35, .55); wood(b, .19, .22, .5); noise(b, .2, .5, 90, 500, 1.3, (t, k) => (1 - k) * .7); return b; },
  stecca: () => { const b = buf(.14); ping(b, 0, 1250, .6, .012); ping(b, 0, 640, .4, .018); noise(b, 0, .02, 900, 5000, .9, drop(.003)); return b; },
  palla_rotola: () => { const b = buf(2.3); ping(b, 0, 72, .9, .06); noise(b, 0, .08, 60, 700, 2, drop(.02)); noise(b, .03, 2.25, 50, 330, 2.6, (t, k) => Math.min(1, t * 8) * (.55 + .45 * k) * (.8 + .2 * Math.sin(t * 52)) * Math.min(1, (1 - k) * 12)); return b; },
  birilli: () => { const b = buf(1.7); noise(b, 0, .16, 200, 5000, 2.4, drop(.035)); for (let i = 0; i < 26; i++) { const t = Math.pow(i / 26, 1.7) * 1.05; wood(b, t + Math.abs(rnd()) * .02, (.95 - t * .62) * (.55 + .45 * Math.abs(rnd())), .8 + .35 * Math.abs(rnd())); } noise(b, .1, .9, 80, 600, 1.2, (t, k) => 1 - k); return b; },
  birillo: () => { const b = buf(.4); wood(b, 0, .9); wood(b, .09, .3, 1.1); wood(b, .17, .16, .95); return b; },
  canaletta: () => { const b = buf(1.1); ping(b, 0, 95, .8, .05); noise(b, 0, .1, 80, 900, 2, drop(.03)); noise(b, .05, 1, 120, 800, 1.6, (t, k) => (1 - k) * (.7 + .3 * Math.sin(t * 90))); return b; },
  mazza: () => { const b = buf(.7); for (const [f, a, d] of [[1720, .55, .16], [2640, .4, .11], [3890, .3, .07], [5200, .2, .04]]) ping(b, 0, f, a, d); ping(b, 0, 230, .6, .02); noise(b, 0, .03, 500, 8000, 1.6, drop(.005)); return b; },
  mazza_vuoto: () => { const b = buf(.35); noise(b, 0, .33, 300, 2200, 1.5, (t, k) => Math.sin(Math.PI * k) ** 2); return b; },
  lanciapalle: () => { const b = buf(1.25); noise(b, 0, 1.1, 90, 420, 1.2, (t, k) => .25 + .75 * k); for (let i = 0; i < 1.1 * RATE; i++) { const t = i / RATE; b[i] += .12 * Math.sin(2 * Math.PI * (70 + 60 * t) * t) * (.3 + t); } ping(b, 1.1, 160, .9, .03); noise(b, 1.1, .1, 200, 3000, 2.4, drop(.02)); return b; },
  freccetta: () => { const b = buf(.16); ping(b, 0, 210, .7, .018, -300); noise(b, 0, .05, 300, 3500, 1.8, drop(.007)); return b; },
  ferro: () => { const b = buf(.5); for (const [f, a, d] of [[640, .5, .1], [1130, .35, .07], [1890, .25, .05]]) ping(b, 0, f, a, d); noise(b, 0, .04, 150, 1500, 1.3, drop(.012)); return b; },
  retina: () => { const b = buf(.34); noise(b, 0, .32, 1800, 8500, 1.5, (t, k) => Math.sin(Math.PI * Math.min(1, k * 1.7)) ** 2 * (1 - k * .5)); return b; },
  rimbalzo: () => { const b = buf(.25); ping(b, 0, 104, .9, .05, -60); noise(b, 0, .06, 100, 900, 1.4, drop(.015)); return b; },
  biliardino_legno: () => { const b = buf(.14); wood(b, 0, .75, .8); return b; },
  biliardino_tiro: () => { const b = buf(.2); wood(b, 0, 1, .65); ping(b, 0, 190, .5, .025); return b; },
  biliardino_gol: () => { const b = buf(.8); ping(b, 0, 140, .9, .06); noise(b, 0, .1, 100, 1500, 2.2, drop(.03)); wood(b, .1, .5, .6); wood(b, .2, .3, .6); wood(b, .29, .2, .6); noise(b, .3, .45, 100, 500, 1, (t, k) => 1 - k); return b; }
};
fs.mkdirSync(OUT, { recursive: true });
for (const [id, make] of Object.entries(S)) {
  const b = make(); let top = 0; for (const v of b) top = Math.max(top, Math.abs(v));
  const pcm = Buffer.alloc(44 + b.length * 2); pcm.write('RIFF', 0); pcm.writeUInt32LE(36 + b.length * 2, 4); pcm.write('WAVEfmt ', 8); pcm.writeUInt32LE(16, 16); pcm.writeUInt16LE(1, 20); pcm.writeUInt16LE(1, 22); pcm.writeUInt32LE(RATE, 24); pcm.writeUInt32LE(RATE * 2, 28); pcm.writeUInt16LE(2, 32); pcm.writeUInt16LE(16, 34); pcm.write('data', 36); pcm.writeUInt32LE(b.length * 2, 40);
  for (let i = 0; i < b.length; i++) pcm.writeInt16LE(Math.round(b[i] / top * .82 * 32767 * Math.min(1, (b.length - i) / 200)), 44 + i * 2);
  const wav = path.join(os.tmpdir(), `sala_${id}.wav`); fs.writeFileSync(wav, pcm);
  cp.execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4', `${OUT}/${id}.ogg`]); fs.unlinkSync(wav);
}
// the entries in sounds.json
const file = 'src/features/core/main/resources/assets/napuli/sounds.json', json = JSON.parse(fs.readFileSync(file, 'utf8')); let text = fs.readFileSync(file, 'utf8');
const missing = Object.keys(S).filter(id => !json['sala.' + id]);
if (missing.length) { text = text.replace(/\}\s*$/, '').replace(/\s*$/, '') + ',\n' + missing.map(id => `    "sala.${id}": {"sounds":[{"name":"napuli:sala/${id}","attenuation_distance":18}]}`).join(',\n') + '\n}\n'; JSON.parse(text); fs.writeFileSync(file, text); }
console.log(Object.keys(S).length, 'sounds,', missing.length, 'new entries');
