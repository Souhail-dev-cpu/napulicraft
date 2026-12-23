// Timetable and routes of the ships and aeroplanes of the city: node tools/viaggi/rotte.mjs [check picture folder]
// Reads the real map, writes src/features/viaggi/main/resources/data/napuli/viaggi.json. Everything is a function of the time of day
// (24000 ticks, 0 = 6 in the morning), so the server and every client agree without a single packet.
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const maps = root + '/src/features/world/main/resources/data/napuli/real_map/';
const tiles = {};
function tile(tx, tz) {
  const k = tx + '_' + tz; if (k in tiles) return tiles[k];
  const f = maps + 't_' + k + '.gz'; if (!fs.existsSync(f)) return tiles[k] = null;
  const b = zlib.gunzipSync(fs.readFileSync(f)); let o = 4; o += 4 + b.readInt32BE(o); const pn = b.readInt32BE(o); o += 4; const pal = []; for (let i = 0; i < pn; i++, o += 4) pal.push(b.readInt32BE(o));
  o += 4 + b.readInt32BE(o) * 5; const g = () => b.subarray(o, o += 1 << 20);
  return tiles[k] = { pal, surface: g(), low: g(), high: g(), idLow: g(), idHigh: g() };
}
const city = JSON.parse(zlib.gunzipSync(fs.readFileSync(maps + 'city.gz')));
export function cell(x, z) {
  x = Math.floor(x); z = Math.floor(z); const t = tile(x >> 10, z >> 10); if (!t) return { s: 1, g: 0, id: 0, top: 0 };
  const i = (z & 1023) << 10 | x & 1023, id = t.pal[t.idLow[i] | t.idHigh[i] << 8], g = t.low[i] | t.high[i] << 8, B = id ? city.buildings[id - 1] : null;
  return { s: t.surface[i], g, id, top: B ? B[0] + B[1] : g };
}
const DAY = 24000, rad = Math.PI / 180, SEA = 63;
const yawOf = (dx, dz) => Math.atan2(-dx, dz) / rad, dirOf = yaw => [-Math.sin(yaw * rad), Math.cos(yaw * rad)];
const near = (a, b) => { while (a - b > 180) a -= 360; while (a - b < -180) a += 360; return a; };

/** a curve through the points [x, z, speed limit, height], as a list of dots every metre */
function curve(pts) {
  const out = [], P = i => pts[Math.max(0, Math.min(pts.length - 1, i))];
  for (let i = 0; i + 1 < pts.length; i++) {
    const p = [P(i - 1), P(i), P(i + 1), P(i + 2)].map(q => [...q]), n = Math.max(2, Math.ceil(Math.hypot(p[2][0] - p[1][0], p[2][1] - p[1][1])));
    if (i === 0) p[0] = p[1].map((v, k) => 2 * v - p[2][k]); if (i + 2 === pts.length) p[3] = p[2].map((v, k) => 2 * v - p[1][k]);
    const kn = [0]; for (let k = 0; k < 3; k++) kn.push(kn[k] + Math.max(.01, Math.hypot(p[k + 1][0] - p[k][0], p[k + 1][1] - p[k][1])) ** .5);
    for (let k = 0; k < n; k++) {
      const t = kn[1] + (kn[2] - kn[1]) * k / n, L = (a, b, ta, tb) => a.map((v, q) => (tb - t) / (tb - ta) * v + (t - ta) / (tb - ta) * b[q]);
      const a1 = L(p[0], p[1], kn[0], kn[1]), a2 = L(p[1], p[2], kn[1], kn[2]), a3 = L(p[2], p[3], kn[2], kn[3]), b1 = L(a1, a2, kn[0], kn[2]), b2 = L(a2, a3, kn[1], kn[3]), c = L(b1, b2, kn[1], kn[2]);
      const f = k / n; out.push([c[0], c[1], p[1][2] + (p[2][2] - p[1][2]) * f, p[1][3] === undefined ? 0 : p[1][3] + (p[2][3] - p[1][3]) * f]);
    }
  }
  out.push([...pts.at(-1).slice(0, 3), pts.at(-1)[3] || 0]); return out;
}
/** how it is travelled: tick by tick, never faster than the limits, speeding up and slowing down by so much */
function travel(pts, { up = .1, down = .1, from = 0, to = 0, astern = false, height } = {}) {
  const c = curve(pts), v = c.map(q => q[2]), ds = c.map((q, i) => i ? Math.hypot(q[0] - c[i - 1][0], q[1] - c[i - 1][1]) : 0);
  v[0] = Math.min(v[0], from || .15); v[v.length - 1] = Math.min(v.at(-1), to || .15);
  for (let i = 1; i < v.length; i++) v[i] = Math.min(v[i], Math.sqrt(v[i - 1] ** 2 + 2 * up * ds[i]));
  for (let i = v.length - 2; i >= 0; i--) v[i] = Math.min(v[i], Math.sqrt(v[i + 1] ** 2 + 2 * down * ds[i + 1]));
  const out = []; let i = 0, f = 0, s = 0;
  while (i + 1 < c.length) {
    const q = c[i].map((w, k) => w + (c[i + 1][k] - w) * f), a = c[Math.max(0, i - 3)], b = c[Math.min(c.length - 1, i + 4)];
    const [dx, dz] = [b[0] - a[0], b[1] - a[1]];
    out.push({ x: q[0], z: q[1], y: height ? height(q[0], q[1], s, q[3]) : q[3], yaw: yawOf(astern ? -dx : dx, astern ? -dz : dz), v: v[i] + (v[i + 1] - v[i]) * f, s });
    let go = Math.max(.12, v[i] + (v[i + 1] - v[i]) * f) / 20; s += go;
    while (go > 0 && i + 1 < c.length) { const left = ds[i + 1] * (1 - f); if (go < left) { f += go / ds[i + 1]; go = 0; } else { go -= left; i++; f = 0; } }
  }
  return smooth(out);
}
function smooth(list, w = 8) { for (let i = 1; i < list.length; i++) list[i].yaw = near(list[i].yaw, list[i - 1].yaw); const y = list.map(q => q.yaw); list.forEach((q, i) => { let n = 0, s = 0; for (let k = -w; k <= w; k++) { const a = y[Math.max(0, Math.min(y.length - 1, i + k))]; s += a; n++; } q.yaw = s / n; }); return list; }
/** on the spot, or drifting to another one, while the bow comes round */
function swing(a, x, z, yaw, ticks) { const to = near(yaw, a.yaw), e = t => t * t * (3 - 2 * t); return [...Array(ticks)].map((_, i) => { const t = e((i + 1) / ticks); return { ...a, x: a.x + (x - a.x) * t, z: a.z + (z - a.z) * t, yaw: a.yaw + (to - a.yaw) * t, v: 0 }; }); }
const wait = (a, ticks) => Array(ticks).fill({ ...a, v: 0 });
const join = (...legs) => { const o = legs.flat(); for (let i = 1; i < o.length; i++) { const y = near(o[i].yaw, o[i - 1].yaw); if (y !== o[i].yaw) o[i] = { ...o[i], yaw: y }; } return o; };
const r2 = v => Math.round(v * 100) / 100;
const pack = (list, step) => { const o = []; for (let i = 0; i < list.length + step - 1; i += step) { const q = list[Math.min(i, list.length - 1)]; o.push(r2(q.x), r2(q.y), r2(q.z), r2(q.yaw), r2(q.pitch || 0), r2(q.roll || 0)); } return o; };

// ---------------------------------------------------------------------------------------------------------------- ships
const AX = 18 * rad, along = (cx, cz, s) => [cx + Math.cos(AX) * s, cz + Math.sin(AX) * s];
function cruise(berth) {
  const [bx, bz] = berth, bow = yawOf(-Math.cos(AX), -Math.sin(AX));
  const inn = travel([[2950, 1000, 10], [2440, 440, 9], [2080, 95, 8.5], [1760, -35, 7.5], [...along(bx, bz, 520), 7], [...along(bx, bz, 330), 6], [...along(bx, bz, 150), 4.5], [bx, bz, 1]], { from: 10, up: .12, down: .08 });
  const end = inn.at(-1), berthed = { ...end, x: bx, z: bz, yaw: near(bow, end.yaw), v: 0 }; end.yaw = berthed.yaw;
  const back = travel([[bx, bz, 1], [...along(bx, bz, 60), 4], [...along(bx, bz, 330), 6.5], [...along(bx, bz, 500), 5], [1600, -70, 2]], { astern: true, up: .1, down: .1 });
  const turn = swing(back.at(-1), 1660, -45, yawOf(.95, .30), 1300);
  const out = travel([[1660, -45, 1], [1900, 25, 8], [2130, 180, 9], [2370, 460, 10], [2640, 960, 10], [2560, 1500, 10]], { to: 10, up: .12 });
  return { inn, berthed, out: join(back, turn, out) };
}
function ferry() {
  const bx = 798, bz = -449, bow = yawOf(Math.cos(30 * rad), Math.sin(30 * rad)), q = { x: bx, z: bz, y: 0, yaw: bow, v: 0 };
  const inn = travel([[600, 1620, 12], [1200, 1450, 12], [2150, 1050, 12], [2420, 560, 10], [2110, 110, 9], [1750, -80, 9], [1400, -250, 8], [1130, -355, 6], [960, -375, 1.5]], { from: 12, up: .2, down: .15 });
  const turn = swing(inn.at(-1), 960, -375, near(bow, inn.at(-1).yaw), 600);
  const back = travel([[960, -375, 1], [880, -404, 3], [bx, bz, .7]], { astern: true, up: .2, down: .2 });
  const out = travel([[bx, bz, 1], [900, -391, 5], [1150, -290, 8], [1500, -120, 9], [1850, 20, 9], [2130, 190, 9], [2390, 520, 10], [2400, 760, 11], [2080, 1040, 12], [1150, 1370, 12], [600, 1530, 12]], { to: 12, up: .2 });
  return { inn: join(inn, turn, back), berthed: { ...q, yaw: near(bow, back.at(-1).yaw) }, out };
}
function hydrofoil() {
  const b = [527, -159], bow = yawOf(.4226, -.9063);
  const inn = travel([[-900, 2350, 20], [-300, 1800, 20], [1200, 1330, 20], [2080, 980, 18], [2400, 740, 15], [2435, 450, 13], [2290, 200, 12], [2080, -20, 12], [1700, -150, 12], [1350, -80, 11], [1000, -35, 9], [700, -28, 7], [575, -36, 5], [524, -62, 4], [502, -92, 3], [508.5, -113, 2.4], [517.3, -136.5, 1.8], [...b, .8]], { from: 20, up: .5, down: .5 });
  const q = { ...inn.at(-1), x: b[0], z: b[1], yaw: near(bow, inn.at(-1).yaw), v: 0 }, off = [b[0] + 6.3, b[1] + 3];
  const out = travel([[...off, 1], [549, -190, 2.4], [580, -196, 3.2], [625, -160, 5], [700, -80, 7], [880, 20, 10], [1200, 90, 12], [1650, 155, 12], [2000, 262, 12], [2290, 465, 12], [2420, 660, 13], [2310, 850, 17], [2040, 990, 20], [1150, 1240, 20], [-300, 1700, 20], [-900, 2250, 20]], { to: 20, up: .5, down: .5 });
  return { inn, berthed: q, out: join(swing(q, ...off, bow, 160), out) };
}

// ---------------------------------------------------------------------------------------------------------------- aeroplanes
const RA = [2438.4, -4887.5], RD = [.849, -.5285], onRunway = t => [RA[0] + RD[0] * t, RA[1] + RD[1] * t];
const floor = (x, z) => { let s = 0, n = 0; for (let a = -8; a <= 8; a += 4) for (let b = -8; b <= 8; b += 4) { const c = cell(x + a, z + b); s += c.g; n++; } return SEA + s / n; };
const level = list => { const y = list.map(q => q.y); return list.map((q, i) => { let s = 0, n = 0; for (let k = -30; k <= 30; k += 3) { const j = i + k; if (j >= 0 && j < y.length) { s += y[j]; n++; } } return { ...q, y: s / n }; }); };
const TOUCH = 320, SLOPE = Math.tan(3.1 * rad);
// beside the tips of the four real jet bridges, nose towards the terminal
const TIPS = [[2678, -4675], [2709, -4703], [2747, -4734], [2780, -4763]], NOSE = [.646, .763], EAST = [.763, -.646];
const from = (p, back, east) => [p[0] - NOSE[0] * back + EAST[0] * east, p[1] - NOSE[1] * back + EAST[1] * east], stand = k => from(TIPS[k], 22, -5.5);
function flight(k) {
  const st = stand(k), ty = floor(...onRunway(TOUCH));
  const app = [...onRunway(TOUCH - 9600), 70], fly = travel([app, [...onRunway(TOUCH - 4000), 70], [...onRunway(TOUCH), 66]], { from: 70, to: 66, up: 2, down: 2 });
  const far = Math.hypot(app[0] - onRunway(TOUCH)[0], app[1] - onRunway(TOUCH)[1]);
  for (const q of fly) { const left = far - q.s, h = left * SLOPE; q.y = ty + (left < 420 ? h * (.25 + .75 * left / 420) * .9 : h - 2.2); q.pitch = left < 420 ? 3 + 2.5 * (1 - left / 420) : 2.5; }
  const roll = level(travel([[...onRunway(TOUCH), 66], [...onRunway(TOUCH + 900), 34], [...onRunway(1560), 14], [...onRunway(1650), 9], [3884, -5748, 8], [3930, -5678, 9], [3968, -5618, 9], [3962, -5575, 10], [3900, -5522, 15], [3700, -5370, 16], [3419, -5157, 15], [3250, -5030, 13], [3130, -4945, 10], [3055, -4860, 8], [3000, -4808, 9], [2900, -4804, 10], [2840, -4815, 10], [2788, -4823, 9], [...from(st, k === 3 ? 38 : 54, k === 3 ? 48 : 62), 7], [...from(st, k === 3 ? 45 : 52, 40), 5], [...from(st, 36, 11), 3], [...from(st, 16, 0), 2], [...st, .8]], { from: 66, up: 1, down: 1.9, height: floor }));
  for (const [i, q] of roll.entries()) q.pitch = Math.max(0, 5.5 - i * .09);
  const seat = { ...roll.at(-1), x: st[0], z: st[1], yaw: near(yawOf(...NOSE), roll.at(-1).yaw), pitch: 0, v: 0 };
  // pushed back by the tug, tail towards the west, then out of the east end of the apron and round to the head of the runway
  const push = level(travel([[...st, 1], [...from(st, 26, 0), 4], [...from(st, 42, -8), 3], [...from(st, 46, -28), 1]], { astern: true, up: .5, down: .5, height: floor }));
  const e = push.at(-1), rest = wait(e, 80), out = level(travel([[e.x, e.z, 1], [...from([e.x, e.z], 6, k === 3 ? 22 : 40), 6], ...(k === 1 ? [[2722, -4797, 8]] : []), ...(k < 3 ? [[2753, -4823, 8]] : []), [2795, -4823, 8], [2850, -4813, 9], [2950, -4805, 9], [3020, -4822, 8], [3035, -4846, 7], [3000, -4853, 8], [2900, -4869, 10], [2790, -4878, 10], [2732, -4860, 10], [2640, -4790, 9], [2592, -4753, 7], [2562, -4766, 6], [2530, -4808, 5]], { up: .7, down: .7, height: floor }));
  const line = level(travel([[2530, -4808, 1], [2490, -4857, 6], [2463, -4884, 5], [2458, -4902, 4], [2480, -4914, 5], [...onRunway(90), 8], [...onRunway(180), 20], [...onRunway(900), 62], [...onRunway(1750), 82]], { up: 2, down: .7, to: 82, height: floor }));
  const p = onRunway, climb = travel([[...p(1750), 82], [...p(3000), 90], [...p(4000), 95], [6350, -6950, 98], [6950, -6050, 100], [6500, -5000, 102], [5400, -3700, 108], [3600, -1900, 115], [1700, 250, 120], [300, 2300, 125], [-1500, 5000, 125]], { from: 82, to: 125, up: 1.4 });
  const base = line.at(-1).y; for (const q of climb) { q.y = base + (q.s < 600 ? .075 * q.s * q.s / 1200 : .075 * (q.s - 300)); q.pitch = Math.min(13, q.s / 22) - Math.max(0, Math.min(8, (q.s - 4000) / 700)); }
  for (const [i, q] of line.entries()) q.pitch = Math.max(0, 4 * (i - line.length + 26) / 26);
  for (let i = 0; i < climb.length; i++) { const a = climb[Math.max(0, i - 20)], b = climb[Math.min(climb.length - 1, i + 20)]; climb[i].roll = Math.max(-25, Math.min(25, 3 * (near(b.yaw, a.yaw) - a.yaw))); }
  if (process.argv.includes('-v')) console.log('stand', k, 'roll', roll.length, 'push', push.length, 'rest', rest.length, 'out', out.length, 'line', line.length, 'on strip at', out.findIndex(q => q.x > 2900), 'off strip', out.findIndex(q => q.z < -4850), 'arrival strip', roll.length - roll.findIndex(q => q.x < 3060 && q.z > -4865));
  return { fly, roll, seat, push: join(push, rest, out), line, climb };
}
/** the aeroplanes: one lands and one leaves every 3400 ticks, and who leaves holds short of the runway until the other has passed */
const EVERY = 3400, STAY = 2500;
function rotation(k) {
  const a = flight(k), hold = [flight(1), flight(2), flight(3)].map(f => f.roll.length), down = -Math.min(...hold), go = down + 420;
  const stay = STAY + (k === 3 ? 190 : 0), ready = stay + a.push.length, still = ((go - ready) % EVERY + EVERY) % EVERY;
  return { inn: join(a.fly, a.roll), berthed: a.seat, out: join(a.push, wait(a.push.at(-1), still), a.line, a.climb), air: a.fly.length, off: a.push.length + still + a.line.length, stay };
}

// ---------------------------------------------------------------------------------------------------------------- the day
const voyages = [];
/** docks at "at", leaves at "off" (ticks of the day) */
function voyage(id, kind, mesh, look, name, from, to, legs, at, off, step, extra = {}) {
  const start = at - legs.inn.length; const all = join(legs.inn, [legs.berthed]); // the stay is not written frame by frame
  voyages.push({ id, kind, mesh, look, name, from, to, arrive: at, leave: off, start, end: off + legs.out.length, step, in: legs.inn, out: legs.out, berthed: legs.berthed, ...extra });
}
const NORD = [945, -311], SUD = [930, -143];
const HULL = { nave_crociera: [290, 36], traghetto: [69.6, 14], aliscafo: [34, 8], aereo: [37.6, 35.8] };
const at = (v, t) => { t = ((t - v.start) % DAY + DAY) % DAY; const n = v.in.length, stay = v.leave - v.arrive; if (t < n) return v.in[t]; if (t < n + stay) return v.berthed; return v.out[t - n - stay] || null; };
const corners = (v, q) => { const [L, B] = HULL[v.mesh], [dx, dz] = dirOf(q.yaw), o = []; if (v.kind === 'aereo') { for (const [s, w] of [[18.8, 0], [10, 0], [0, 0], [-10, 0], [-18.8, 0], [-17, 6], [-17, -6], [2, 6], [2, -6], [-1, 12], [-1, -12], [-3, 17.9], [-3, -17.9]]) o.push([q.x + dx * s - dz * w, q.z + dz * s + dx * w]); return o; } for (let s = -L / 2; s <= L / 2 + .1; s += Math.min(L / 2, 12)) for (const w of [-B / 2, B / 2]) o.push([q.x + dx * s - dz * w, q.z + dz * s + dx * w]); return o; };
const apart = (a, b, step = 40) => { let min = 1e9, when = 0; for (let t = 0; t < DAY; t += step) { const p = at(a, t), q = at(b, t); if (!p || !q || Math.hypot(p.x - q.x, p.z - q.z) > (HULL[a.mesh][0] + HULL[b.mesh][0]) / 2 + 60 || Math.abs(p.y - q.y) > 25) continue; for (const c of corners(a, p)) for (const d of corners(b, q)) { const e = Math.hypot(c[0] - d[0], c[1] - d[1]); if (e < min) { min = e; when = t; } } } return [min, when]; };
/** the first hour after the wished one when nobody else is in the way */
function boat(id, kind, mesh, look, name, a, b, legs, wished, stay, most = 6000) {
  for (let d = 0; d <= most; d += 100) { voyage(id, kind, mesh, look, name, a, b, legs, wished + d, wished + d + stay, 20); const v = voyages.at(-1); if (v.end - v.start <= DAY && voyages.slice(0, -1).every(o => apart(v, o)[0] > 22)) return wished + d + stay; voyages.pop(); }
  console.log('no room for', id, legs.inn.length + legs.out.length + stay, voyages.map(o => { const v = { in: legs.inn, out: legs.out, berthed: legs.berthed, mesh, start: wished - legs.inn.length, arrive: wished, leave: wished + stay }; return o.id + ' ' + apart(v, o).map(Math.round); }).join(' | ')); return wished;
}
boat('sirena', 'crociera', 'nave_crociera', 'nave_crociera', 'Sirena del Golfo', 'Barcellona', 'Palermo', cruise(NORD), 1500, 6200);
boat('regina', 'crociera', 'nave_crociera', 'nave_crociera_rossa', 'Regina Vesuvia', 'Atene', 'Genova', cruise(SUD), 4300, 6000);
boat('partenope', 'traghetto', 'traghetto', 'traghetto', 'Partenope', 'Ischia', 'Procida', ferry(), 4000, 2000, 20000);
const H = hydrofoil(), isles = ['Capri', 'Ischia', 'Sorrento', 'Procida']; let after = 1000;
for (let i = 0; i < 5; i++) after = 1400 + boat('aliscafo' + i, 'aliscafo', 'aliscafo', 'aliscafo', ['Freccia del Golfo', 'Scugnizza'][i % 2], isles[i % 4], isles[(i + 1) % 4], H, after, 900);
const A = [1, 2, 3].map(rotation), lines = [['AirVesuvio', 'AV', 'aereo'], ['Partenope Airways', 'PA', 'aereo_azzurro'], ['MediterraJet', 'MJ', 'aereo_verde']];
const towns = ['Milano', 'Londra', 'Parigi', 'Barcellona', 'Berlino', 'Madrid', 'Torino', 'Amsterdam', 'Vienna', 'Atene', 'Catania'];
for (let i = 0; i < 6; i++) { const l = lines[i % 3]; voyage('volo' + i, 'aereo', 'aereo', l[2], l[1] + ' ' + (310 + i * 27), towns[i], towns[(i + 4) % 11], A[i % 3], 1200 + i * EVERY, 1200 + i * EVERY + A[i % 3].stay, 10, { line: l[0], air: A[i % 3].air, off: A[i % 3].off }); }

// ---------------------------------------------------------------------------------------------------------------- checks
let bad = 0;
for (const v of voyages.filter(v => v.kind !== 'aereo')) {
  if (v.end - v.start > DAY) { console.log('LONGER THAN A DAY', v.id, v.end - v.start); bad++; }
  const [L, B] = HULL[v.mesh]; let land = null, n = 0;
  for (let t = v.start; t < v.end; t += 20) { const q = at(v, t), [dx, dz] = dirOf(q.yaw); for (let s = -L / 2; s <= L / 2; s += 5) for (const w of [-B / 2, 0, B / 2]) if (cell(q.x + dx * s - dz * w, q.z + dz * s + dx * w).s !== 1) { n++; land = land || [t - v.start, Math.round(q.x), Math.round(q.z), Math.round(q.yaw), Math.round(s)]; } }
  if (n) { bad++; console.log('AGROUND', v.id, n, land, 'arrives at', v.in.length); }
}
for (let i = 0; i < voyages.length; i++) for (let j = 0; j < i; j++) {
  const a = voyages[i], b = voyages[j]; if ((a.kind === 'aereo') !== (b.kind === 'aereo')) continue;
  const [min, when] = apart(a, b, 20);
  if (min < 25) { const p = at(a, when), q = at(b, when); if (min < (a.kind === 'aereo' ? 5 : 15)) bad++; console.log('close', a.id, b.id, min.toFixed(1), 'at', when, Math.round(p.x), Math.round(p.z), '|', Math.round(q.x), Math.round(q.z)); }
}
for (const v of voyages.filter(v => v.kind === 'aereo').slice(0, 3)) {
  let low = 1e9, where; for (const list of [v.in, v.out]) for (let i = 0; i < list.length; i += 5) { const q = list[i], c = cell(q.x, q.z); const h = q.y - SEA - c.top; if (q.v > 60 && h < low && Math.abs(q.y - SEA - c.g) > 25) { low = h; where = [Math.round(q.x), Math.round(q.z), Math.round(q.y)]; } }
  let hit = 0, w; for (const [list, a, b] of [[v.in, v.air, v.in.length], [v.out, 0, v.off]]) for (let i = a; i < b; i += 10) { const q = list[i], [dx, dz] = dirOf(q.yaw); for (const [s, t] of [[18, 0], [10, 0], [0, 17.5], [0, -17.5], [-3, 12], [-3, -12], [-18, 0], [-17, 6], [-17, -6]]) { const c = cell(q.x + dx * s - dz * t, q.z + dz * s + dx * t); if (c.id) { hit++; w = w || [Math.round(q.x), Math.round(q.z), s, t]; } } }
  if (hit) bad++;
  console.log(v.id, 'lowest over roofs', low.toFixed(0), where, 'wing in a building', hit, w || '', 'in', v.in.length, 'out', v.out.length, 'air', v.air, 'off', v.off, 'stand', v.berthed.x.toFixed(1), v.berthed.y.toFixed(1), v.berthed.z.toFixed(1));
}
for (const v of voyages) console.log(v.id.padEnd(11), 'docks', v.arrive, 'leaves', v.leave, 'in', v.in.length, 'out', v.out.length, 'start', v.start, 'end', v.end);
if (bad) console.log('PROBLEMS:', bad);
// the shared routes are written once
const routes = {}, name = new Map(), put = (l, step, tag) => { if (!name.has(l)) { const k = tag + name.size; name.set(l, k); routes[k] = pack(l, step); } return name.get(l); };
// aeroplanes that spend the day here: on the first stand and on the wide apron east of the terminal
const parked = [[...stand(0), yawOf(...NOSE), 'aereo_azzurro'], [3292, -4888, yawOf(-.79, -.61), 'aereo'], [3336, -4922, yawOf(-.79, -.61), 'aereo_verde']].map(([x, z, yaw, look]) => ({ mesh: 'aereo', look, at: [r2(x), r2(floor(x, z)), r2(z), r2(yaw)] }));
for (const p of parked) { const [dx, dz] = dirOf(p.at[3]); let hit = 0; for (let s = -18; s <= 18; s += 3) for (const w of [-2, 2]) { const c = cell(p.at[0] + dx * s - dz * w, p.at[2] + dz * s + dx * w); if (c.id || c.s !== 2) hit++; } for (let w = -17; w <= 17; w += 3) if (cell(p.at[0] - dz * w, p.at[2] + dx * w).id) hit++; if (hit) console.log('parked badly', p.at, hit); }
const json = { parked, routes, voyages: voyages.map(v => ({ id: v.id, kind: v.kind, mesh: v.mesh, look: v.look, name: v.name, line: v.line || '', from: v.from, to: v.to, arrive: v.arrive, leave: v.leave, step: v.step, in: put(v.in, v.step, v.kind), inTicks: v.in.length, out: put(v.out, v.step, v.kind), outTicks: v.out.length, air: v.air || 0, off: v.off || 0, berth: [r2(v.berthed.x), r2(v.berthed.y), r2(v.berthed.z), r2(v.berthed.yaw)] })) };
const file = root + '/src/features/viaggi/main/resources/data/napuli/viaggi.json';
if (!bad || process.argv.includes('--force')) { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, JSON.stringify(json)); console.log('written', fs.statSync(file).size); }
export { voyages };
