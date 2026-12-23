// Balls, the street basketball court and what hangs from a petrol pump. Metres, y up, front = -z.
window.NapuliSport = (() => {
  const { build, shade, lerp, rnd } = window.NapuliMesh;
  const TAU = Math.PI * 2, white = '#f1f0ea';
  function sphere(m, r, mat, n = 16, k = 10) {
    const t = m.mats[mat].r, at = (i, j) => { const a = i / n * TAU, b = j / k * Math.PI; return [r * Math.sin(b) * Math.sin(a), r * Math.cos(b), r * Math.sin(b) * Math.cos(a)]; };
    const uv = (i, j) => [t.x + Math.max(.02, Math.min(t.w - .02, i / n * t.w)), t.y + Math.max(.02, Math.min(t.h - .02, j / k * t.h))];
    for (let i = 0; i < n; i++) for (let j = 0; j < k; j++) m.cur.quads.push({ p: [at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)], uv: [uv(i, j), uv(i + 1, j), uv(i + 1, j + 1), uv(i, j + 1)] });
  }
  // every texel knows which way it looks, so panels stay the same size all over the ball
  const mapped = colour => g => { for (let y = 0; y < g.r.h; y++) for (let x = 0; x < g.r.w; x++) { const a = (x + .5) / g.r.w * TAU, b = (y + .5) / g.r.h * Math.PI; g.dots(x, y, x + 1, y + 1, colour([Math.sin(b) * Math.sin(a), Math.cos(b), Math.sin(b) * Math.cos(a)])); } };
  const unit = v => { const l = Math.hypot(...v); return v.map(q => q / l); }, dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const F = (1 + Math.sqrt(5)) / 2, FIVE = [], SIX = [];
  for (const s of [-1, 1]) for (const t of [-1, 1]) FIVE.push(unit([0, s, t * F]), unit([s, t * F, 0]), unit([t * F, 0, s]));
  for (let a = 0; a < 12; a++) for (let b = a + 1; b < 12; b++) for (let c = b + 1; c < 12; c++) if ([[a, b], [b, c], [a, c]].every(([p, q]) => dot(FIVE[p], FIVE[q]) > .4)) SIX.push(unit(FIVE[a].map((v, i) => v + FIVE[b][i] + FIVE[c][i])));
  function football(m) {
    m.mat('mappa', mapped(d => {
      const f = Math.max(...FIVE.map(p => dot(p, d))) - .0, s = SIX.map(p => dot(p, d)).sort((x, y) => y - x), grain = 1 + (rnd() - .5) * .05;
      const five = Math.acos(Math.min(1, f)), six = Math.acos(Math.min(1, s[0]));
      if (five < .335) return shade('#1b2431', grain); if (five < .375) return shade('#8f959b', grain);
      return shade(Math.acos(s[1]) - six < .035 ? '#a9adb0' : white, grain);
    }), 1, .5, { d: 126 });
    sphere(m, .24, 'mappa');
  }
  function basketball(m) {
    m.mat('mappa', mapped(([x, y, z]) => {
      const seam = Math.abs(x) < .035 || Math.abs(y) < .035 || Math.abs(Math.hypot(x - Math.sign(x) * 1.18, y * .9) - .82) < .035;
      return shade(seam ? '#20150e' : '#d2682a', 1 + (rnd() - .5) * .16);
    }), 1, .5, { d: 126 });
    sphere(m, .19, 'mappa');
  }
  // rim 3.05 m high, its centre 1.55 m in front of the pole
  function hoop(m) {
    const B = -1.0, RIM = [0, 3.05, -1.4], R = .29, iron = '#5f6a70';
    m.mat('palo', g => { g.fill(iron, .1, .05); g.speckle('#8a4b2a', 60, 0, 0, .4, 1); }, .4, 1, { d: 30 });
    m.mat('imbottitura', g => { g.fill('#1f62a8', .06, .1); g.rect(0, .9, 9, .95, '#e8e6de'); }, .5, 1.6, { d: 30 }); m.mat('ferro', '#d8531f', .3, .3, { d: 40 }); m.mat('bullone', '#3b4246', .3, .3, { d: 30 }); m.mat('retro', '#cfd2d0', 1.9, 1.2, { d: 20 });
    m.proj('tabella', 'z', -.92, 2.86, .92, 3.94, g => {
      g.fill('#f3f2ec', .03, .02); g.rect(-.92, 2.86, .92, 2.9, '#c5321f'); g.rect(-.92, 3.9, .92, 3.94, '#c5321f'); g.rect(-.92, 2.86, -.88, 3.94, '#c5321f'); g.rect(.88, 2.86, .92, 3.94, '#c5321f');
      g.rect(-.32, 3.1, .32, 3.15, '#c5321f'); g.rect(-.32, 3.55, .32, 3.6, '#c5321f'); g.rect(-.32, 3.1, -.27, 3.6, '#c5321f'); g.rect(.27, 3.1, .32, 3.6, '#c5321f');
      g.speckle('#b9a78a', 50, -.9, 2.88, .9, 3.92); g.text('NAPOLI', 0, 3.75, .13, '#1f62a8', 'bold');
    }, { d: 60, flip: true });
    m.proj('rete', 'z', -.4, 0, .4, .5, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); for (let i = -14; i < 15; i++) for (const s of [-1, 1]) g.line([[i * .08, .5], [i * .08 + s * .42, 0]], '#efeee6', .014); }, { d: 70 });
    m.box(-.35, 0, -.35, .35, .08, .35, 'bullone');
    m.box(-.09, .08, -.09, .09, 3.3, .09, 'palo'); m.box(-.16, .1, -.16, .16, 1.7, .16, 'imbottitura');
    for (const s of [-1, 1]) { m.bar([s * .06, 3.2, 0], [s * .3, 3.62, B + .06], .07, 'palo'); m.bar([s * .06, 2.7, 0], [s * .3, 3.08, B + .06], .07, 'palo'); }
    m.box(-.36, 3.02, B + .03, .36, 3.1, B + .08, 'palo'); m.box(-.36, 3.58, B + .03, .36, 3.66, B + .08, 'palo');
    m.box(-.92, 2.86, B - .02, .92, 3.94, B + .03, { all: 'retro', f: 'tabella' });
    m.box(-.12, 2.96, B - .06, .12, 3.12, B - .02, 'ferro'); m.bar([-.08, 3.04, B - .04], [-.1, 3.05, RIM[2] + R * .94], .04, 'ferro'); m.bar([.08, 3.04, B - .04], [.1, 3.05, RIM[2] + R * .94], .04, 'ferro');
    const n = 14, ring = (r, y) => [...Array(n)].map((_, i) => [RIM[0] + r * Math.cos(i * TAU / n), y, RIM[2] + r * Math.sin(i * TAU / n)]);
    for (const [a, b, p, q, up] of [[R - .02, R + .02, 3.065, 3.065, 9], [R - .02, R + .02, 3.035, 3.035, -9]]) { const u = ring(a, p), v = ring(b, q); for (let i = 0; i < n; i++) { const j = (i + 1) % n; m.quad([u[i], u[j], v[j], v[i]], 'ferro', [0, 3.05 - up, RIM[2]]); } }
    for (const [r, out] of [[R + .02, 1], [R - .02, -1]]) { const u = ring(r, 3.065), v = ring(r, 3.035); for (let i = 0; i < n; i++) { const j = (i + 1) % n, c = [(u[i][0] + u[j][0]) / 2, 3.05, (u[i][2] + u[j][2]) / 2]; m.quad([u[i], u[j], v[j], v[i]], 'ferro', out > 0 ? RIM : [2 * c[0] - RIM[0], 3.05, 2 * c[2] - RIM[2]]); } }
    // the netting, seen from both sides
    const t = m.mats.rete.r, u = ring(R, 3.04), v = ring(R * .62, 2.6), at = (i, y) => [t.x + 1 + (i % 7) / 7 * (t.w - 2), t.y + 1 + y * (t.h - 2)];
    for (let i = 0; i < n; i++) { const j = (i + 1) % n, k = i % 7, a = [t.x + 1 + k / 7 * (t.w - 2), t.y + 1], w = (t.w - 2) / 7, h = t.h - 2;
      m.cur.quads.push({ p: [u[i], u[j], v[j], v[i]], uv: [[a[0], a[1]], [a[0] + w, a[1]], [a[0] + w, a[1] + h], [a[0], a[1] + h]] }, { p: [u[j], u[i], v[i], v[j]], uv: [[a[0] + w, a[1]], [a[0], a[1]], [a[0], a[1] + h], [a[0] + w, a[1] + h]] }); }
  }
  // half a court, 14 x 14: the base line at z = 0, the middle at z = 14 (drawn towards +z)
  function lines(m) {
    m.proj('linee', 'y', -7, -14, 7, 0, g => {
      g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h);
      const c = '#efeee8', w = .075, L = (...p) => g.line(p.map(([x, z]) => [x, -z]), c, w), arc = (x, z, r, a, b, n = 60) => L(...[...Array(n + 1)].map((_, i) => { const q = lerp(a, b, i / n); return [x + r * Math.cos(q), z + r * Math.sin(q)]; }));
      L([-6.95, .05], [6.95, .05]); L([-6.95, .05], [-6.95, 13.98]); L([6.95, .05], [6.95, 13.98]); L([-6.95, 13.95], [6.95, 13.95]);
      L([-2.45, 0], [-2.45, 5.8]); L([2.45, 0], [2.45, 5.8]); L([-2.45, 5.8], [2.45, 5.8]); arc(0, 5.8, 1.8, 0, Math.PI);
      arc(0, 1.6, 1.25, 0, Math.PI, 30); const a = Math.acos(6.1 / 6.6); L([-6.1, 0], [-6.1, 1.6 + 6.6 * Math.sin(a)]); L([6.1, 0], [6.1, 1.6 + 6.6 * Math.sin(a)]); arc(0, 1.6, 6.6, a, Math.PI - a, 90);
      arc(0, 13.95, 1.8, Math.PI, TAU);
      for (let i = 0; i < 900; i++) { const x = Math.floor(rnd() * g.r.w), y = Math.floor(rnd() * g.r.h); g.g.clearRect(g.r.x + x, g.r.y + y, 1, 1); }
    }, { d: 36 });
    m.quad([[-7, .02, 14], [7, .02, 14], [7, .02, 0], [-7, .02, 0]], 'linee', [0, -9, 7]);
  }
  // the gun of the pump: the hand on the grip at the origin, the spout forward and down
  function nozzle(m) {
    m.mat('corpo', g => { g.fill('#1f7a43', .06, .1); g.rect(0, .1, 9, .115, '#14532d'); }, .4, .2, { d: 90 }); m.mat('gomma', '#17191b', .4, .3, { d: 90 }); m.mat('acciaio', g => { g.fill('#b4babd', .06, .3); }, .4, .1, { d: 90 }); m.mat('leva', '#c9ced0', .2, .1, { d: 90 });
    m.box(-.03, -.035, -.09, .03, .035, .12, 'gomma'); m.box(-.036, -.04, -.21, .036, .05, -.08, 'corpo'); m.box(-.028, .05, -.19, .028, .07, -.1, 'gomma');
    m.bar([0, .005, -.2], [0, 0, -.33], .042, 'acciaio', 8); m.bar([0, 0, -.33], [0, -.075, -.45], .036, 'acciaio', 8); m.bar([0, -.075, -.45], [0, -.085, -.462], .03, 'gomma', 8);
    m.bar([0, -.035, -.09], [0, -.105, -.07], .016, 'corpo'); m.bar([0, -.105, -.07], [0, -.105, .09], .016, 'corpo'); m.bar([0, -.105, .09], [0, -.03, .115], .016, 'corpo'); m.bar([0, -.035, -.07], [0, -.07, .06], .018, 'leva');
    m.bar([0, 0, .11], [0, -.03, .2], .05, 'gomma', 8);
  }
  function cap(m) {
    m.mat('nero', '#1b1d20', .3, .3, { d: 90 }); m.proj('faccia', 'z', -.1, -.1, .1, .1, g => { g.fill('#23262a', .06, .1); g.oval(0, 0, .07, .07, '#2f3338'); g.rect(-.075, -.018, .075, .018, '#4a5057'); g.rect(-.012, .05, .012, .06, '#e3b21f'); }, { d: 130 });
    m.tube('z', [0, 0, -.045], .085, .045, 12, 'nero', 'faccia'); m.box(-.075, -.02, -.07, .075, .02, -.045, 'nero');
  }
  // where the cap was: a dark mouth in a steel collar
  function filler(m) {
    m.proj('bocca', 'z', -.11, -.11, .11, .11, g => { g.fill('#8c9397', .05, .1); g.oval(0, 0, .09, .09, '#5b6165', 24); g.oval(0, 0, .072, .072, '#0a0b0c', 24); }, { d: 130 }); m.mat('bordo', '#8c9397', .2, .1, { d: 90 });
    m.tube('z', [0, 0, -.012], .1, .012, 12, 'bordo', 'bocca');
  }
  // one metre of rubber hose along -z, stretched to size where it is used
  function hose(m) { m.mat('gomma', '#141517', .3, 1, { d: 40 }); m.tube('z', [0, 0, -1], .024, 1, 6, 'gomma', 'gomma'); }
  // the real goal: 7.32 x 2.44 m inside, round white posts of 12 cm, the net on its frame. Goal line at z = 0, the net towards +z
  function goal(m) {
    const X = 3.72, Y = 2.5, T = .95, D = 2.0;
    m.mat('palo', g => { g.fill('#f4f4f0', .03, .02); }, .5, 1, { d: 20 }); m.mat('telaio', g => { g.fill('#c9ced1', .05, .05); }, .4, 1, { d: 20 });
    m.proj('rete', 'z', -3.72, 0, 3.72, 2.76, g => {
      g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); g.g.fillStyle = '#eef0f0';
      for (let x = 0; x < g.r.w; x += 7) g.g.fillRect(g.r.x + x, g.r.y, 1, g.r.h); for (let y = 0; y < g.r.h; y += 7) g.g.fillRect(g.r.x, g.r.y + y, g.r.w, 1);
    }, { d: 48 });
    for (const s of [-1, 1]) {
      m.bar([s * X, 0, 0], [s * X, Y, 0], .12, 'palo', 10);
      m.bar([s * X, Y, 0], [s * X, Y, T], .05, 'telaio', 6); m.bar([s * X, Y, T], [s * X, .03, D], .05, 'telaio', 6); m.bar([s * X, .03, 0], [s * X, .03, D], .05, 'telaio', 6);
    }
    m.bar([-X - .06, Y, 0], [X + .06, Y, 0], .12, 'palo', 10); m.bar([-X, .03, D], [X, .03, D], .05, 'telaio', 6);
    const t = m.mats.rete.r, U = x => t.x + Math.max(.02, Math.min(t.w - .02, (x + 3.72) * 48)), W = y => t.y + Math.max(.02, Math.min(t.h - .02, y * 48));
    const net = (p, uv) => { m.cur.quads.push({ p, uv }, { p: [p[1], p[0], p[3], p[2]], uv: [uv[1], uv[0], uv[3], uv[2]] }); };
    const back = Math.hypot(Y, D - T);
    net([[X, Y, T], [-X, Y, T], [-X, 0, D], [X, 0, D]], [[U(X), W(0)], [U(-X), W(0)], [U(-X), W(back)], [U(X), W(back)]]);
    net([[X, Y, 0], [-X, Y, 0], [-X, Y, T], [X, Y, T]], [[U(X), W(0)], [U(-X), W(0)], [U(-X), W(T)], [U(X), W(T)]]);
    for (const s of [-1, 1]) net([[s * X, Y, 0], [s * X, Y, T], [s * X, 0, D], [s * X, 0, 0]], [[U(-3), W(0)], [U(-3 + T), W(0)], [U(-3 + D), W(Y)], [U(-3), W(Y)]]);
  }
  // white lines 12 cm wide for a pitch of L x W, centre at the origin, long side along x
  const pitch = (L, W) => m => {
    m.mat('riga', g => { g.fill('#f2f3ee', .05, 0); }, .12, 6, { d: 12 });
    const y = .022, w = .06, H = L / 2, K = W / 2;
    const seg = (a, b) => { const d = [b[0] - a[0], b[1] - a[1]], l = Math.hypot(...d), n = Math.max(1, Math.ceil(l / 6)), q = [-d[1] / l * w, d[0] / l * w];
      for (let i = 0; i < n; i++) { const p = [lerp(a[0], b[0], i / n), lerp(a[1], b[1], i / n)], r = [lerp(a[0], b[0], (i + 1) / n), lerp(a[1], b[1], (i + 1) / n)]; m.quad([[p[0] - q[0], y, p[1] - q[1]], [p[0] + q[0], y, p[1] + q[1]], [r[0] + q[0], y, r[1] + q[1]], [r[0] - q[0], y, r[1] - q[1]]], 'riga', [p[0], -99, p[1]]); } };
    const arc = (x, z, r, a, b, n) => { for (let i = 0; i < n; i++) { const u = lerp(a, b, i / n), v = lerp(a, b, (i + 1) / n); seg([x + r * Math.cos(u), z + r * Math.sin(u)], [x + r * Math.cos(v), z + r * Math.sin(v)]); } };
    const spot = (x, z) => { for (let i = 0; i < 6; i += 2) { const p = [0, i, i + 1, i + 2].map((k, j) => j ? [x + .13 * Math.cos(k * TAU / 6), y, z + .13 * Math.sin(k * TAU / 6)] : [x, y, z]); m.quad(p, 'riga', [x, -99, z]); } };
    for (const s of [-1, 1]) {
      seg([-H - w, s * K], [H + w, s * K]); seg([s * H, -K], [s * H, K]);
      for (const [far, half] of [[16.5, 20.16], [5.5, 9.16]]) { seg([s * H, -half], [s * (H - far), -half]); seg([s * H, half], [s * (H - far), half]); seg([s * (H - far), -half - w], [s * (H - far), half + w]); }
      const a = Math.acos(5.5 / 9.15), c = s > 0 ? Math.PI : 0; arc(s * (H - 11), 0, 9.15, c - a, c + a, 14); spot(s * (H - 11), 0);
      for (const t of [-1, 1]) { const from = Math.atan2(-t, -s); arc(s * H, t * K, 1, Math.min(...[0, Math.PI / 2].map(q => q + (s > 0 ? t > 0 ? Math.PI : Math.PI / 2 : t > 0 ? -Math.PI / 2 : 0))), Math.max(...[0, Math.PI / 2].map(q => q + (s > 0 ? t > 0 ? Math.PI : Math.PI / 2 : t > 0 ? -Math.PI / 2 : 0))), 5); }
    }
    seg([0, -K], [0, K]); arc(0, 0, 9.15, 0, TAU, 48); spot(0, 0);
  };
  function flag(m) {
    m.mat('asta', '#f1d23a', .2, 1.5, { d: 24 }); m.mat('telo', g => { g.fill('#1c7fc4', .05, .1); g.rect(0, .15, .5, .2, '#f0f2f2'); }, .46, .36, { d: 40 });
    m.bar([0, 0, 0], [0, 1.55, 0], .035, 'asta', 6);
    for (const s of [-1, 1]) m.quad([[.02, 1.53, 0], [.45, 1.47, .05], [.45, 1.15, .05], [.02, 1.19, 0]], 'telo', [.2, 1.3, s]);
  }
  // the bench: eight seats under a curved shelter, open towards -z
  function dugout(m) {
    m.mat('acciaio', g => { g.fill('#d7dadb', .04, .06); }, .5, 2, { d: 20 }); m.mat('sedile', g => { g.fill('#1f6fb5', .06, .12); g.rect(0, .02, 1, .05, '#164f82'); }, .5, .55, { d: 30 });
    m.mat('pannello', g => { g.fill('#8ec4e4', .03, .05); for (let y = 0; y < 3; y += .5) g.rect(0, y, 7, y + .03, '#b9ddf0'); }, 1.4, .6, { d: 24 }); m.mat('base', g => g.fill('#8b8f8f', .08, .1), 2, 1.4, { d: 16 });
    m.box(-3, 0, -.65, 3, .1, .75, 'base');
    const prof = [[.7, .1], [.72, 1.1], [.6, 1.75], [.2, 2.1], [-.45, 2.2], [-.75, 2.12]];
    for (let x = -3; x < 2.9; x += 1.2) for (let i = 0; i + 1 < prof.length; i++) for (const s of [0, .02]) { const [az, ay] = prof[i], [bz, by] = prof[i + 1]; m.quad([[x, by, bz - s], [x + 1.2, by, bz - s], [x + 1.2, ay, az - s], [x, ay, az - s]], 'pannello', s ? [x + .6, 20, 9] : [x + .6, .9, -.1]); }
    for (let x = -3; x <= 3.01; x += 1.2) for (let i = 0; i + 1 < prof.length; i++) m.bar([x, prof[i][1], prof[i][0]], [x, prof[i + 1][1], prof[i + 1][0]], .06, 'acciaio');
    for (const s of [-1, 1]) for (let i = 0; i + 1 < prof.length; i++) for (const o of [0, 1]) { const [az, ay] = prof[i], [bz, by] = prof[i + 1], x = s * (2.99 - o * .02); m.quad([[x, by, bz], [x, by, Math.max(-.6, bz - .5)], [x, ay, Math.max(-.6, az - .5)], [x, ay, az]], 'pannello', [s * (o ? 9 : 0), 1, 0]); }
    m.box(-2.8, .38, .2, 2.8, .44, .28, 'acciaio'); for (const x of [-2.4, 0, 2.4]) m.box(x - .04, .1, .2, x + .04, .4, .28, 'acciaio');
    for (let i = 0; i < 8; i++) { const x = -2.45 + i * .7; m.box(x - .24, .44, -.05, x + .24, .5, .42, 'sedile'); m.box(x - .24, .5, .36, x + .24, .98, .43, 'sedile', { x: -8, at: [x, .5, .4] }); }
  }
  // a board along the pitch, 4 m
  const board = (text, back, ink, extra) => m => {
    m.proj('fronte', 'z', -2, 0, 2, .95, g => { g.fill(back, .02, .03); g.rect(-2, 0, 2, .05, '#2a2e31'); g.rect(-2, .91, 2, .95, '#e9eae6'); if (extra) for (const k of [-1.78, 1.52]) g.rect(k, .2, k + .26, .76, extra); g.text(text, 0, .48, text.length > 10 ? .33 : .4, ink, 'bold'); }, { d: 40, flip: true });
    m.mat('retro', '#9aa0a3', 1, .95, { d: 20 }); m.mat('gamba', '#4b5256', .1, .9, { d: 20 });
    m.box(-2, .05, -.03, 2, .98, .03, { all: 'retro', f: 'fronte' }); for (const x of [-1.7, 0, 1.7]) m.bar([x, .8, .03], [x, 0, .5], .05, 'gamba');
  };
  // sixteen metres of steel with eight lamps that look down towards -z
  function tower(m) {
    m.mat('zinco', g => { g.fill('#aab2b6', .05, .08); }, 1, 4, { d: 14 }); m.mat('cemento', g => g.fill('#8d8f8c', .08, .1), 1, 1, { d: 16 }); m.mat('cassa', '#3c4246', .6, .5, { d: 24 });
    m.mat('luce', g => { g.fill('#fdfbe8', .02, 0); g.rect(0, 0, .6, .04, '#8e9496'); g.rect(0, .44, .6, .48, '#8e9496'); g.rect(.28, 0, .32, .5, '#d9dccb'); }, .6, .48, { d: 30 });
    m.box(-.5, 0, -.5, .5, .4, .5, 'cemento'); m.tube('y', [0, .4, 0], [.26, .13], 15, 10, 'zinco', 'zinco');
    for (let y = 2.4; y < 14.6; y += .45) m.box(-.16, y, .22, .16, y + .03, .25, 'zinco'); for (const s of [-1, 1]) m.bar([s * .17, 2.3, .28], [s * .17, 14.8, .22], .035, 'zinco');
    m.box(-1.5, 14.55, -.2, 1.5, 14.62, .55, 'zinco'); for (const [a, b] of [[[-1.5, .55], [1.5, .55]], [[-1.5, -.2], [-1.5, .55]], [[1.5, -.2], [1.5, .55]]]) for (const y of [15.1, 15.55]) m.bar([a[0], y, a[1]], [b[0], y, b[1]], .035, 'zinco');
    for (const x of [-1.5, 1.5]) for (const z of [-.2, .55]) m.bar([x, 14.6, z], [x, 15.55, z], .04, 'zinco');
    for (const y of [15.0, 15.75]) { m.bar([-1.5, y, -.32], [1.5, y, -.32], .08, 'zinco'); for (let i = 0; i < 4; i++) { const x = -1.2 + i * .8; m.box(x - .32, y - .25, -.66, x + .32, y + .25, -.4, { all: 'cassa', f: 'luce' }, { x: 28, at: [x, y, -.4] }); } }
  }
  // eight metres of netting behind the goals, five high
  function catcher(m) {
    m.mat('palo', '#2f6a45', .2, 3, { d: 16 });
    m.proj('rete', 'z', -4, 0, 4, 5, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); g.g.fillStyle = '#3f7d57'; for (let x = 0; x < g.r.w; x += 8) g.g.fillRect(g.r.x + x, g.r.y, 1, g.r.h); for (let y = 0; y < g.r.h; y += 8) g.g.fillRect(g.r.x, g.r.y + y, g.r.w, 1); }, { d: 30 });
    m.bar([-4, 0, 0], [-4, 5.1, 0], .09, 'palo', 6); m.bar([4, 0, 0], [4, 5.1, 0], .09, 'palo', 6); m.bar([-4, 5.05, 0], [4, 5.05, 0], .04, 'palo'); m.bar([-4, .06, 0], [4, .06, 0], .04, 'palo');
    for (const s of [-1, 1]) m.quad([[-4, 5, 0], [4, 5, 0], [4, 0, 0], [-4, 0, 0]], 'rete', [0, 2, s]);
  }
  // a boxing ring on its platform: the canvas at y = 0, one metre above the floor
  function ring(m) {
    const R = 3.5, P = 3.28;
    m.proj('telo', 'y', -R, -R, R, R, g => {
      g.fill('#d9d4c6', .04, .03); g.rect(-R, -R, R, -R + .32, '#1f4f9a'); g.rect(-R, R - .32, R, R, '#1f4f9a'); g.rect(-R, -R, -R + .32, R, '#1f4f9a'); g.rect(R - .32, -R, R, R, '#1f4f9a');
      for (let i = 0; i < 40; i++) { const a = i / 40 * TAU, b = (i + 1) / 40 * TAU; g.line([[1.05 * Math.cos(a), 1.05 * Math.sin(a)], [1.05 * Math.cos(b), 1.05 * Math.sin(b)]], '#1f4f9a', .06); }
      g.text('NAPOLI', 0, .0, .42, '#1f4f9a', 'bold'); g.speckle('#a89f8c', 160, -3, -3, 3, 3);
    }, { d: 46 });
    m.mat('gonna', g => { g.fill('#17386d', .06, .12); g.rect(0, .82, 9, .9, '#e9e4d6'); g.rect(0, .05, 9, .1, '#e9e4d6'); }, 3.6, 1, { d: 24 });
    m.mat('ferro', '#7d868b', .4, 1.6, { d: 24 }); m.mat('corda_r', '#c42b22', .1, 3, { d: 20 }); m.mat('corda_b', '#ece8dc', .1, 3, { d: 20 }); m.mat('corda_u', '#2558b0', .1, 3, { d: 20 });
    m.mat('rosso', g => { g.fill('#c42b22', .05, .12); for (let y = .2; y < 1.3; y += .24) g.rect(0, y, 1, y + .02, '#8f1c16'); }, .4, 1.2, { d: 30 }); m.mat('blu', g => { g.fill('#2558b0', .05, .12); for (let y = .2; y < 1.3; y += .24) g.rect(0, y, 1, y + .02, '#183d7e'); }, .4, 1.2, { d: 30 }); m.mat('bianco', g => { g.fill('#ece8dc', .05, .1); for (let y = .2; y < 1.3; y += .24) g.rect(0, y, 1, y + .02, '#b9b3a2'); }, .4, 1.2, { d: 30 });
    m.box(-R - .04, -.1, -R - .04, R + .04, .02, R + .04, { all: 'gonna', u: 'telo' });
    for (const s of [-1, 1]) for (let i = 0; i < 2; i++) { const a = -R + i * R; m.box(a, -1, s > 0 ? R : -R - .04, a + R, -.1, s > 0 ? R + .04 : -R, 'gonna'); m.box(s > 0 ? R : -R - .04, -1, a, s > 0 ? R + .04 : -R, -.1, a + R, 'gonna'); }
    for (const x of [-1, 1]) for (const z of [-1, 1]) {
      const pad = x === z ? (x > 0 ? 'rosso' : 'blu') : 'bianco'; m.tube('y', [x * P, .02, z * P], [.07, .07], 1.5, 8, 'ferro', 'ferro');
      m.box(x * P - .13, .3, z * P - .13, x * P + .13, 1.48, z * P + .13, pad);
    }
    for (const [y, c] of [[.45, 'corda_u'], [.75, 'corda_b'], [1.05, 'corda_r'], [1.35, 'corda_b']]) for (const s of [-1, 1]) { m.bar([-P + .13, y, s * P], [P - .13, y, s * P], .045, c, 6); m.bar([s * P, y, -P + .13], [s * P, y, P - .13], .045, c, 6); }
    for (const t of [-1.1, 1.1]) for (const s of [-1, 1]) { m.box(t - .02, .43, s * P - .035, t + .02, 1.37, s * P + .035, 'bianco'); m.box(s * P - .035, .43, t - .02, s * P + .035, 1.37, t + .02, 'bianco'); }
    for (let i = 0; i < 3; i++) m.box(P - .9 - .5, -1, R + .04 + i * .26, P - .9 + .5, -.25 - i * .25, R + .3 + i * .26, 'ferro');
  }
  // the mat: green in the middle, red around, two marks to start from
  function tatami(m) {
    const R = 4.4;
    m.proj('sopra', 'y', -R, -R, R, R, g => {
      g.fill('#c33a2c', .03, .03); g.rect(-3.4, -3.4, 3.4, 3.4, '#5f9a56');
      for (let i = 0; i < 1600; i++) { const x = -3.4 + rnd() * 6.8, z = -3.4 + rnd() * 6.8; g.rect(x, z, x + .06, z + .02, rnd() < .5 ? '#6aa560' : '#548c4c'); }
      for (let x = -R; x <= R; x += 1.1) for (let z = -R; z < R; z += 2.2) { const o = Math.round((x + R) / 1.1) % 2 * 1.1; g.rect(x, z + o, x + 1.1, z + o + .018, '#33552f'); g.rect(x, z, x + .018, z + 2.2, '#33552f'); }
      g.rect(-1.65, -.3, -1.55, .3, '#2558b0'); g.rect(1.55, -.3, 1.65, .3, '#f1efe6');
    }, { d: 40 });
    m.mat('bordo', '#9c2b20', 4, .1, { d: 16 });
    m.box(-R, 0, -R, R, .035, R, { all: 'bordo', u: 'sopra' });
  }
  // a heavy bag on its stand
  function bag(m) {
    m.mat('ferro', '#31363a', .4, 1.4, { d: 24 }); m.mat('catena', '#a9b0b3', .1, .4, { d: 24 });
    m.mat('sacco', g => { g.fill('#1d1f22', .05, .1); g.rect(0, .84, 9, .93, '#c42b22'); g.rect(0, .1, 9, .18, '#c42b22'); g.text('NAPULI', .55, .5, .2, '#ece8dc', 'bold'); }, 1.1, 1.05, { d: 50 }); m.mat('tappo', '#15171a', .4, .4, { d: 24 });
    m.box(-.7, 0, .5, .7, .07, .62, 'ferro'); for (const s of [-1, 1]) m.box(s * .7 - .06, 0, -.6, s * .7 + .06, .07, .62, 'ferro');
    m.box(-.06, .05, .5, .06, 2.45, .62, 'ferro'); m.box(-.05, 2.36, -.12, .05, 2.45, .56, 'ferro'); m.bar([0, 1.9, .54], [0, 2.38, .14], .06, 'ferro');
    for (let i = 0; i < 4; i++) { const a = i / 4 * TAU + .78; m.bar([.15 * Math.cos(a), 1.92, .15 * Math.sin(a)], [0, 2.3, 0], .018, 'catena'); } m.bar([0, 2.28, 0], [0, 2.38, 0], .03, 'catena');
    m.tube('y', [0, .82, 0], [.19, .19], 1.1, 12, 'sacco', 'tappo');
  }
  // ---------------------------------------------------------------- nets: the court runs along z
  const mesh = (wide, high, hole, colour, band) => g => {
    g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h);
    for (let x = -wide; x <= wide; x += hole) g.line([[x, 0], [x, high]], colour, .014); for (let y = 0; y <= high; y += hole) g.line([[-wide, y], [wide, y]], colour, .014);
    g.rect(-wide, high - band, wide, high, '#f2f0e8'); g.rect(-wide, high - band, wide, high - band + .012, '#c9c5b8'); if (band > .06) g.rect(-wide, 0, wide, .04, '#e6e3d8');
  };
  function volleyNet(m) {
    m.proj('rete', 'z', -4.75, 1.43, 4.75, 2.43, g => { const y = g.g; mesh(4.75, 1, .1, '#23282b', .07)({ ...g, g: y, r: g.r, line: (p, c, w) => g.line(p.map(q => [q[0], q[1] + 1.43]), c, w), rect: (a, b, c, d, k) => g.rect(a, b + 1.43, c, d + 1.43, k) }); }, { d: 50 });
    m.mat('palo', g => { g.fill('#2b62ad', .05, .08); g.rect(0, 0, 9, 1.55, '#e8b93a'); for (let y = 0; y < 1.5; y += .3) g.rect(0, y, 9, y + .02, '#b98d22'); }, .4, 2.55, { d: 26 }); m.mat('ferro', '#565e63', .3, .5, { d: 26 });
    for (const s of [-1, 1]) m.quad([[-4.75, 2.43, 0], [4.75, 2.43, 0], [4.75, 1.43, 0], [-4.75, 1.43, 0]], 'rete', [0, 2, s]);
    m.mat('astina', g => { g.fill('#f2f0e8', .02, 0); for (let y = 0; y < 1.8; y += .2) g.rect(0, y, 1, y + .1, '#c42b22'); }, .1, 1.8, { d: 30 });
    for (const s of [-1, 1]) {
      m.tube('y', [s * 5.1, 0, 0], [.075, .075], 2.55, 10, 'palo', 'ferro'); m.box(s * 5.1 - .22, 0, -.22, s * 5.1 + .22, .05, .22, 'ferro'); m.box(s * 5.1 - .1, 1.05, -.13, s * 5.1 + .1, 1.3, -.06, 'ferro');
      for (const y of [1.46, 2.41]) m.bar([s * 4.75, y, 0], [s * 5.06, y, 0], .018, 'ferro'); m.bar([s * 4.5, 1.43, .02], [s * 4.5, 3.23, .02], .025, 'astina');
    }
  }
  function volleyFloor(m) {
    m.proj('campo', 'y', -6, -10.5, 6, 10.5, g => {
      g.fill('#2f7f86', .03, .03); g.rect(-4.5, -9, 4.5, 9, '#d98242'); g.rect(-4.5, -3, 4.5, 3, '#cd7234'); g.speckle('#b5642c', 260, -4.5, -9, 4.5, 9); g.speckle('#266a70', 120, -6, -10.5, 6, 10.5);
      const L = '#f4f1e6', w = .07; for (const x of [-4.5, 4.5 - w]) g.rect(x, -9, x + w, 9, L); for (const z of [-9, -3 - w / 2, -w / 2, 3 - w / 2, 9 - w]) g.rect(-4.5, z, 4.5, z + w, L);
    }, { d: 24 });
    m.mat('bordo', '#256a70', 4, .1, { d: 12 }); m.box(-6, 0, -10.5, 6, .02, 10.5, { all: 'bordo', u: 'campo' });
  }
  function tennisNet(m) {
    const W = 6.4, H = x => .914 + .156 * (Math.abs(x) / W) ** 1.4;
    m.proj('rete', 'z', -W, 0, W, 1.1, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); for (let x = -W; x <= W; x += .09) g.line([[x, 0], [x, 1.1]], '#1e2326', .014); for (let y = 0; y <= 1.1; y += .09) g.line([[-W, y], [W, y]], '#1e2326', .014); }, { d: 40 });
    m.mat('nastro', '#f2f0e8', 1, .1, { d: 30 }); m.mat('palo', '#1d4a34', .3, 1.1, { d: 26 }); m.mat('ferro', '#8f989c', .2, .2, { d: 26 });
    const n = 16; for (let i = 0; i < n; i++) { const a = -W + 2 * W * i / n, b = -W + 2 * W * (i + 1) / n; for (const s of [-1, 1]) { m.quad([[a, H(a), 0], [b, H(b), 0], [b, 0, 0], [a, 0, 0]], 'rete', [0, .5, s]); m.quad([[a, H(a) + .01, s * .02], [b, H(b) + .01, s * .02], [b, H(b) - .06, s * .02], [a, H(a) - .06, s * .02]], 'nastro', [0, .5, s * 9]); } m.quad([[a, H(a) + .01, -.02], [b, H(b) + .01, -.02], [b, H(b) + .01, .02], [a, H(a) + .01, .02]], 'nastro', [0, 9, 0]); }
    m.box(-.03, 0, -.025, .03, .91, .025, 'nastro'); for (const s of [-1, 1]) { m.tube('y', [s * W, 0, 0], [.06, .06], 1.1, 10, 'palo', 'ferro'); m.box(s * W - .05, .6, -.12, s * W + .05, .75, -.05, 'ferro'); }
  }
  function tennisLines(m) {
    m.mat('riga', g => { g.fill('#f1ede0', .05, .04); g.speckle('#c98b67', 30, 0, 0, 1, 1); }, 1, 1, { d: 20 });
    const r = (x0, z0, x1, z1) => m.box(x0, 0, z0, x1, .014, z1, { u: 'riga' }), w = .1, L = 11.885;
    for (const x of [-5.485, -4.115, 4.115 - w, 5.485 - w]) r(x, -L, x + w, L); for (const z of [-L, L - .14]) r(-5.485, z, 5.485, z + .14); for (const z of [-6.4, 6.4 - w]) r(-4.115, z, 4.115, z + w);
    r(-w / 2, -6.4, w / 2, 6.4); for (const z of [-L + .1, L - .2]) r(-w / 2, z, w / 2, z + .1);
  }
  function volleyBall(m) {
    m.mat('mappa', mapped(([x, y, z]) => {
      const a = [Math.abs(x), Math.abs(y), Math.abs(z)], k = a.indexOf(Math.max(...a)), t = (k === 0 ? z / a[0] : k === 1 ? x / a[1] : y / a[2]); const band = Math.abs(t) < .33 ? 0 : t < 0 ? 1 : 2, seam = Math.abs(Math.abs(t) - .33) < .05 || a.sort((p, q) => q - p)[0] - a[1] < .03;
      return shade(seam ? '#8c8a80' : band === 0 ? '#f3f0e4' : band === 1 ? '#f0c12e' : '#2b5fb0', 1 + (rnd() - .5) * .05);
    }), 1, .5, { d: 126 }); sphere(m, .19, 'mappa');
  }
  function tennisBall(m) {
    m.mat('mappa', mapped(([x, y, z]) => { const s = Math.abs(y - .62 * Math.sin(2 * Math.atan2(z, x))) < .1; return shade(s ? '#f4f4e4' : '#d6ea3a', 1 + (rnd() - .5) * .14); }), 1, .5, { d: 62 }); sphere(m, .11, 'mappa', 12, 8);
  }
  // where the ball comes down
  function spot(m) {
    m.mat('giallo', '#ffe04a', 1, .1, { d: 20 }); const n = 20;
    for (const [a, b] of [[.42, .52], [.05, .12]]) for (let i = 0; i < n; i++) { const p = i / n * TAU, q = (i + 1) / n * TAU; m.quad([[a * Math.cos(p), 0, a * Math.sin(p)], [b * Math.cos(p), 0, b * Math.sin(p)], [b * Math.cos(q), 0, b * Math.sin(q)], [a * Math.cos(q), 0, a * Math.sin(q)]], 'giallo', [0, 9, 0]); }
  }
  // held by the origin, the head goes on along the forearm (-z) and a little up; a quarter bigger than a real one
  function racket(m) {
    m.mat('manico', g => { g.fill('#1c1d20', .06, .06); for (let x = 0; x < .4; x += .035) g.rect(x, 0, x + .008, 1, '#33363b'); }, .3, .14, { d: 60 }); m.mat('telaio', '#c8322a', .2, .2, { d: 40 }); m.mat('bianco', '#ece8dc', .2, .2, { d: 40 });
    const R = [.17, .22], C = -.62, T = .3; const at = (y, z) => [0, y * Math.cos(T) - z * Math.sin(T), y * Math.sin(T) + z * Math.cos(T)];
    m.proj('corde', 'x', -.24, -.24, .24, .24, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); for (let k = -.24; k <= .24; k += .03) { g.line([[k, -.24], [k, .24]], '#f2f0e0', .006); g.line([[-.24, k], [.24, k]], '#f2f0e0', .006); } }, { d: 130 });
    m.bar(at(0, .1), at(0, -.2), .042, 'manico', 6); for (const s of [-1, 1]) m.bar(at(0, -.19), at(s * .1, C + R[1] * .84), .024, 'telaio');
    const n = 18, t = m.mats.corde.r, c = i => i / n * TAU; for (let i = 0; i < n; i++) { const p = at(R[0] * Math.sin(c(i)), C + R[1] * Math.cos(c(i))), q = at(R[0] * Math.sin(c(i + 1)), C + R[1] * Math.cos(c(i + 1))); m.bar(p, q, .028, i % 9 < 2 ? 'bianco' : 'telaio'); }
    const uv = (y, z) => [t.x + (z / .48 + .5) * t.w, t.y + (.5 - y / .48) * t.h];
    for (let i = 0; i < n; i += 1) { const e = k => [R[0] * Math.sin(c(k)), R[1] * Math.cos(c(k))], a = e(i), b = e(i + 1), f = v => at(v[0], C + v[1]); for (const s of [0, 1]) { const o = s ? [[0, 0], a, b, b] : [[0, 0], b, a, a]; m.cur.quads.push({ p: o.map(f), uv: o.map(v => uv(v[0], v[1])) }); } }
  }
  const V = 'entity/mezzi/';
  const defs = { rete_volley: [volleyNet, 512, 26], campo_volley: [volleyFloor, 512, 24], rete_tennis: [tennisNet, 512, 26], linee_tennis: [tennisLines, 64, 20], palla_volley: [volleyBall, 128, 126], palla_tennis: [tennisBall, 64, 62], segno_palla: [spot, 32, 20], racchetta: [racket, 128, 40], ring_boxe: [ring, 512, 46], tatami: [tatami, 512, 40], sacco_boxe: [bag, 128, 40], porta_calcio: [goal, 512, 48], linee_campo: [pitch(96, 48), 128, 12], linee_maradona: [pitch(100, 64), 128, 12], bandierina: [flag, 64, 40], panchina_campo: [dugout, 128, 24], torre_faro: [tower, 128, 24], rete_campo: [catcher, 256, 30], cartellone_napoli: [board('NAPULICRAFT', '#1577bd', '#ffffff'), 256, 40], cartellone_bar: [board('BAR SPORT', '#f3efe2', '#a8231c', '#a8231c'), 256, 40], cartellone_pizza: [board('PIZZA VESUVIO', '#b3261e', '#fff3d6', '#2f7a3d'), 256, 40], cartellone_partenope: [board('PARTENOPE', '#12427d', '#f2f4f4', '#49a9dc'), 256, 40], palla_calcio: [football, 128, 126], palla_basket: [basketball, 128, 126], canestro: [hoop, 256, 40], linee_basket: [lines, 512, 36], pistola_benzina: [nozzle, 128, 90], tappo_benzina: [cap, 64, 90], bocchettone: [filler, 64, 90], tubo_benzina: [hose, 64, 40] };
  return async (ids = Object.keys(defs), save = true) => { const r = []; for (const id of ids) { const [make, size, dense] = defs[id]; r.push(await build({ id, module: 'sport', size, dense, liveries: { [V + id]: {} }, make: m => { const plain = m.mat.bind(m); m.mat = (n, p, ...o) => plain(n, typeof p === 'function' ? (g, q) => p(g, q) : p, ...o); make(m); } }, save)); } return r; };
})();
