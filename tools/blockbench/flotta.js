// Ships, fire engine and fire-fighting aircraft at real size. Run inside Blockbench after mesh.js.
// Metres. Origin at the waterline, under the tyres or at the flight datum. Bow, cab and cockpit look towards -Z.
window.NapuliFleet = (() => {
  const { build, lerp, mix, shade } = window.NapuliMesh;
  const curve = (pts, v) => { let i = 0; while (i + 2 < pts.length && v > pts[i + 1][0]) i++; const [a, b] = [pts[i], pts[i + 1]]; return lerp(a[1], b[1], Math.max(0, Math.min(1, (v - a[0]) / (b[0] - a[0])))); };
  const span = (a, b, n) => [...Array(n + 1)].map((_, i) => lerp(a, b, i / n));
  const cols = { bianco: '#eceeea', grigio: '#aab2b8', ferro: '#5a626a', scuro: '#1c2024', nero: '#141618', rosso: '#b8221f', arancio: '#e2701f', giallo: '#edb21c', blu: '#1d3f73', legno: '#a8713f', luce: '#fff3c4', cromo: '#cdd4d8', azzurro: '#2f6fd0', gomma: '#1d1f22', verde: '#2d8a4a' };
  const basics = (m, d) => { for (const [k, c] of Object.entries(cols)) m.mat(k, c, 32 / d, 24 / d, { grain: .06 }); };
  // see-through railing: posts and three rails on a transparent ground
  const railing = (m, c = '#e6e9e6') => m.mat('ringhiera', () => g => { for (const y of [.12, .5, .92]) g.rect(0, y - .03, 4, y + .03, c); for (let x = 0; x < 4; x += 1) g.rect(x, 0, x + .08, 1, c); }, 4, 1, { d: 16 });
  const rail = (m, pts, h = 1) => { for (let i = 0; i + 1 < pts.length; i++) { const [a, b] = [pts[i], pts[i + 1]], n = Math.max(1, Math.round(Math.hypot(b[0] - a[0], b[2] - a[2]) / 4)); for (let k = 0; k < n; k++) { const p = mix(a, b, k / n), q = mix(a, b, (k + 1) / n); m.quad([[p[0], p[1] + h, p[2]], [q[0], q[1] + h, q[2]], q, p], 'ringhiera'); } } };
  const propeller = (m, c, axis, n, r, w, mat, tip, o = {}) => {
    for (let i = 0; i < n; i++) {
      const a = i * 2 * Math.PI / n, at = (t, s) => { const u = t * Math.cos(a) - s * Math.sin(a), v = t * Math.sin(a) + s * Math.cos(a), k = (s > 0 ? 1 : -1) * w * (o.pitch || .12) * (1 - .5 * t / r) + (o.cone || 0) * t; return axis === 'y' ? [c[0] + u, c[1] + k, c[2] + v] : axis === 'x' ? [c[0] + k, c[1] + u, c[2] + v] : [c[0] + u, c[1] + v, c[2] + k]; };
      const ts = [.12, .3, .88, 1].map(t => t * r), ws = [.5, 1, 1, .8].map(k => k * w / 2);
      for (let k = 0; k < 3; k++) m.quad([at(ts[k], ws[k]), at(ts[k + 1], ws[k + 1]), at(ts[k + 1], -ws[k + 1]), at(ts[k], -ws[k])], k === 2 ? tip : mat);
    }
  };

  // ------------------------------------------------------------------ fire engine (APS)
  function engine(m) {
    const F = -3.75, B = 3.75, W = 1.22, FA = -2.55, RA = 1.62, R = .5, floor = .62;
    basics(m, m.dense); m.mat('tyre', '#1d1f22', .5, .4, { grain: .1 }).mat('rim', '#b8bfc4', .4, .3).mat('tread', () => g => { g.fill('#202225', .08); for (let i = 0; i < 6; i++) g.rect(i / 10, 0, i / 10 + .045, .6, '#121315'); }, .6, .6)
      .mat('hub', () => g => { g.rect(0, 0, .8, .8, '#1a1c1e'); g.oval(.4, .4, .385, .385, '#c4cace'); g.oval(.4, .4, .31, .31, '#8b9399'); for (let i = 0; i < 8; i++) g.oval(.4 + .24 * Math.cos(i * Math.PI / 4), .4 + .24 * Math.sin(i * Math.PI / 4), .05, .05, '#2a2d30'); g.oval(.4, .4, .14, .14, '#b22420'); g.oval(.4, .4, .07, .07, '#dfe3e6'); }, .8, .8, { d: 40 })
      .mat('vetro', '#1a2a33b0', .5, .5, { glass: true }).mat('mandorlato', () => g => { g.fill('#8d959b', .06); for (let x = 0; x < 1; x += .125) for (let y = 0; y < 1; y += .125) g.rect(x, y + (Math.round(x * 8) % 2) * .06, x + .04, y + .04 + (Math.round(x * 8) % 2) * .06, '#b3bbc0'); }, 1, 1);
    const shutter = (g, a, b, c, d) => { g.rect(a - .04, b - .05, c + .04, d + .05, '#e2e5e4'); g.rect(a, b, c, d, '#a9b1b6'); for (let y = b; y < d; y += .084) g.rect(a, y, c, y + .03, '#8a9399'); g.rect(a, b, c, b + .06, '#6c757c'); g.rect((a + c) / 2 - .12, b + .015, (a + c) / 2 + .12, b + .05, '#24282c'); };
    m.flanks('fianco', F, .40, B, 3.12, g => {
      g.fill('#bb211d', .04, .14); const seam = '#7c1413', w = '#eff0ec';
      // cab
      g.poly([[F, 1.18], [-3.05, 1.18], [-2.75, 1.62], [-1.2, 1.62], [-1.2, 1.44], [-2.62, 1.44], [-2.9, 1.0], [F, 1.0]], w);
      for (const [a, b] of [[-3.42, -2.42], [-2.36, -1.34]]) { g.line([[a, .75], [a, 2.62], [b, 2.62], [b, .75]], seam); g.rect(b - .26, 1.30, b - .08, 1.36, '#1c2024'); }
      g.rect(-3.5, .40, -1.2, .52, '#2a2d30');
      g.text('115', -1.86, 1.12, .30, w);
      // body
      g.line([[-1.12, .4], [-1.12, 3.1]], seam); g.rect(-1.06, 2.70, B, 3.02, '#c62a24'); g.text('VIGILI DEL FUOCO', 1.34, 2.855, .22, w);
      shutter(g, -.98, .98, .20, 2.58); shutter(g, .36, 1.32, 2.34, 2.58); shutter(g, 2.50, .98, 3.60, 2.58);
      g.rect(-1.0, .56, .72, .90, '#a81c19'); g.line([[-1.0, .9], [.72, .9]], w); g.line([[-.14, .56], [-.14, .9]], seam); g.rect(2.54, .56, 3.66, .90, '#a81c19'); g.line([[2.54, .9], [3.7, .9]], w);
      for (const z of [-.7, .3, 2.8, 3.3]) g.rect(z, .74, z + .14, .79, '#d8dcda');
      g.rect(-1.06, .42, B, .54, '#f2c23a'); for (let z = -1.0; z < B; z += .3) g.poly([[z, .42], [z + .15, .42], [z + .21, .54], [z + .06, .54]], '#b3211d');
      for (const c of [FA, RA]) { g.oval(c, R, .76, .76, '#dfe2df'); g.oval(c, R, .64, .64, '#15171a'); }
    });
    m.proj('muso', 'z', -1.3, .36, 1.3, 2.9, g => {
      g.fill('#bb211d', .04, .14); g.rect(-1.3, .36, 1.3, .98, '#dfe2e0'); g.rect(-1.0, .40, 1.0, .56, '#24282c'); for (const y of [.44, .49]) g.line([[-1, y], [1, y]], '#4b5359');
      g.rect(-.92, 1.02, .92, 1.16, '#1c2024'); g.rect(-.92, 1.075, .92, 1.10, '#8b9399');
      g.text('VIGILI DEL FUOCO', 0, 1.36, .20, '#f4f5f1'); g.oval(0, 1.085, .09, .09, '#cdd4d8');
      for (const s of [-1, 1]) { g.rect(s * .62, .64, s * 1.18, .90, '#24282c'); g.oval(s * .78, .77, .10, .10, '#f2f6f8'); g.oval(s * .99, .77, .085, .085, '#dbe5ea'); g.rect(s * 1.10, .66, s * 1.18, .88, '#e8902c'); }
    }, { flip: true });
    m.proj('coda', 'z', -1.3, .36, 1.3, 3.12, g => {
      g.fill('#bb211d', .04, .14); shutter(g, -.72, 1.05, .72, 2.58); g.text('VIGILI DEL FUOCO', 0, 2.86, .19, '#eff0ec');
      for (const s of [-1, 1]) { for (let y = .95; y < 2.6; y += .32) g.poly([[s * .84, y], [s * 1.22, y + .26], [s * 1.22, y + .42], [s * .84, y + .16]], '#f2c23a'); g.rect(s * .86, .62, s * 1.18, .88, '#24282c'); g.rect(s * .88, .64, s * .98, .86, '#c22420'); g.rect(s * .99, .64, s * 1.07, .86, '#e8902c'); g.rect(s * 1.08, .64, s * 1.16, .86, '#efeee6'); }
    });
    m.mat('targa', () => g => { g.rect(0, 0, .5, .12, '#f3f4f0'); g.text('VF 27081', .25, .057, .06, '#b3211d'); }, .5, .12, { d: 80 });
    // cab: rings from the nose backwards, bevelled corners
    const cab = (z, w, lo, hi, k = .14) => [[-w + k, hi, z], [w - k, hi, z], [w, hi - k * 1.3, z], [w, lo, z], [-w, lo, z], [-w, hi - k * 1.3, z]];
    m.part('corpo');
    const sec = [[F, 1.10, 1.54], [F + .10, W, 1.56], [-3.40, W, 2.62], [-3.16, W, 2.80], [-1.18, W, 2.80]];
    m.both((s, side) => {
      // side wall with openings for the wheels and the windows
      const arch = (z, c) => Math.abs(z - c) < .66 ? R + Math.sqrt(.66 ** 2 - (z - c) ** 2) : floor, zs = [F + .10, ...span(-1, 1, 8).map(t => FA + .66 * Math.sin(t * Math.PI / 2)), -1.5, -1.18];
      m.grid(zs, [0, .5, 1], (z, t) => [s * W, lerp(arch(z, FA), 1.56, t), z], 'fianco' + side, [0, 1, -2]);
      const front = y => lerp(F + .10, -3.40, (y - 1.56) / 1.06), wy = [1.56, 1.68, 2.44, 2.62], cz = y => [front(y), front(y) + .16, -2.44, -2.32, -1.44, -1.18];
      for (let j = 0; j < 3; j++) for (let i = 0; i < 5; i++) { const [y0, y1] = [wy[j], wy[j + 1]], a = cz(y0), b = cz(y1), pane = j === 1 && i % 2 === 1; m.part(pane ? 'corpo:vetri' : 'corpo'); m.quad([[s * (W - (y1 - 1.56) * .04), y1, b[i]], [s * (W - (y1 - 1.56) * .04), y1, b[i + 1]], [s * (W - (y0 - 1.56) * .04), y0, a[i + 1]], [s * (W - (y0 - 1.56) * .04), y0, a[i]]], pane ? 'vetro' : j === 1 && i === 2 ? 'scuro' : 'fianco' + side, [0, 2, -2.4]); }
      m.part('corpo'); m.quad([[s * (W - .13), 2.80, -3.16], [s * (W - .13), 2.80, -1.18], [s * (W - .042), 2.62, -1.18], [s * (W - .042), 2.62, -3.40]], 'rosso', [0, 2, -2]);
      m.quad([[s * W, 1.56, F + .10], [s * 1.10, 1.54, F], [s * 1.10, .60, F], [s * W, .60, F + .10]], 'muso', [0, 1, -2]);
      // corner step, mirrors, handrail
      m.box(s * .78 - .42, .36, F - .13, s * .78 + .42, .96, F + .02, { all: 'bianco', f: 'muso', u: 'mandorlato' }); m.box(s * 1.05 - .16, .42, -3.55, s * 1.05 + .16, .50, -3.15, 'mandorlato');
      m.bar([s * 1.20, 2.60, -3.52], [s * 1.52, 2.58, -3.66], .045, 'scuro', 6); m.bar([s * 1.20, 1.86, -3.64], [s * 1.50, 1.90, -3.68], .04, 'scuro', 6); m.loft([[1.86, .8], [1.95, 1], [2.48, 1], [2.56, .8]].map(([y, k]) => [[s * 1.52 - .115 * k, y, -3.76], [s * 1.52 + .115 * k, y, -3.76], [s * 1.52 + .10 * k, y, -3.64], [s * 1.52 - .10 * k, y, -3.64]]), (i, j) => j === 2 ? 'cromo' : 'scuro', { start: 'scuro', end: 'scuro' });
      for (const z of [-3.30, -2.26]) m.bar([s * 1.245, 1.0, z], [s * 1.245, 2.2, z], .035, 'cromo', 6);
      // body
      const zb = [-1.06, .72, ...span(-1, 1, 8).map(t => RA + .72 * Math.sin(t * Math.PI / 2)), 2.52, B], ab = z => Math.abs(z - RA) < .72 ? R + Math.sqrt(.72 ** 2 - (z - RA) ** 2) : .42;
      m.grid(zb, [0, .5, 1], (z, t) => [s * 1.25, lerp(ab(z), 3.02, t), z], 'fianco' + side, [0, 1, 1]); m.quad([[s * 1.14, 3.12, -1.06], [s * 1.14, 3.12, B], [s * 1.25, 3.02, B], [s * 1.25, 3.02, -1.06]], 'rosso', [0, 2, 1]);
      for (const [c, r] of [[FA, .66], [RA, .72]]) { const a = span(-.05, Math.PI + .05, 8), p = (rr, x) => t => [s * x, R + rr * Math.sin(t), c + rr * Math.cos(t)]; m.loft([a.map(p(r, 1.24)), a.map(p(r, .6))], 'nero', { open: true, out: [s, 5, c] }); m.loft([a.map(p(r - .02, 1.275)), a.map(p(r + .07, 1.265))], 'grigio', { open: true, out: [0, .3, c] }); m.quad([[s * .6, 1.3, c - .72], [s * .6, 1.3, c + .72], [s * .6, .4, c + .72], [s * .6, .4, c - .72]], 'nero', [0, 1, c]); }
      // roof edge rail, work lamps
      rail2(m, s * 1.12, 3.12, -.9, 3.6); for (const z of [-.6, 3.4]) m.box(s * 1.20 - .06, 2.72, z, s * 1.20 + .10, 2.84, z + .24, { all: 'scuro', [s < 0 ? 'l' : 'r']: 'luce' });
    });
    m.part('corpo'); m.quad([[-1.10, 1.54, F], [1.10, 1.54, F], [1.10, .60, F], [-1.10, .60, F]].map((p, i) => [[1.10, -1.10, -1.10, 1.10][i], p[1], p[2]]), 'muso', [0, 1, 0]);
    const ws = [-1.18, -1.06, 0, 1.06, 1.18], wt = [0, .12, .88, 1], screen = (x, t) => [x * lerp(1.03, .985, t), lerp(1.55, 2.62, t), lerp(F, -3.42, t) + (Math.abs(x) > 1.1 ? .08 : 0) - .05 * (1 - (x / 1.18) ** 2)];
    for (let i = 0; i < 4; i++) for (let j = 0; j < 3; j++) { const pane = j === 1 && i > 0 && i < 3; m.part(pane ? 'corpo:vetri' : 'corpo'); m.quad([screen(ws[i + 1], wt[j + 1]), screen(ws[i], wt[j + 1]), screen(ws[i], wt[j]), screen(ws[i + 1], wt[j])], pane ? 'vetro' : j === 0 ? 'scuro' : 'rosso', [0, 2, 0]); }
    m.part('corpo'); m.quad([[1.09, 2.80, -3.16], [-1.09, 2.80, -3.16], [-1.17, 2.62, -3.42], [1.17, 2.62, -3.42]], 'rosso', [0, 1, 0]); m.quad([[-1.09, 2.80, -1.18], [1.09, 2.80, -1.18], [1.09, 2.80, -3.16], [-1.09, 2.80, -3.16]], 'rosso', [0, 1, -2]);
    m.box(-1.2, .62, -1.19, 1.2, 2.72, -1.17, 'rosso'); m.box(-1.05, 2.66, -3.62, 1.05, 2.70, -3.40, 'scuro', { x: 24, at: [0, 2.68, -3.4] }); m.box(-1.2, .55, F + .1, 1.2, .70, -1.2, 'nero'); m.box(-1.18, .5, -1.1, 1.18, .62, B - .05, 'nero');
    m.box(-.25, .50, F - .145, .25, .62, F - .13, { f: 'targa' }); m.box(-.36, .36, F - .13, .36, .96, F + .02, { all: 'bianco', f: 'muso', u: 'mandorlato' });
    for (const x of [-.7, .1]) m.bar([x, 1.60, F - .06], [x + .62, 1.72, F - .03], .03, 'scuro');
    // crew
    m.box(-1.1, .95, -3.6, 1.1, 1.50, -3.3, 'scuro'); for (const [x, z] of [[-.62, -2.75], [.62, -2.75], [-.7, -1.55], [0, -1.55], [.7, -1.55]]) { m.box(x - .26, 1.10, z - .25, x + .26, 1.25, z + .25, 'ferro'); m.box(x - .26, 1.25, z + .16, x + .26, 1.98, z + .28, 'ferro'); m.box(x - .14, 2.0, z + .17, x + .14, 2.2, z + .27, 'ferro'); }
    m.tube('z', [-.62, 1.55, -3.24], .21, .03, 14, 'nero', 'nero', { rot: { x: -28, at: [-.62, 1.55, -3.24] } });
    // body ends and roof
    m.quad([[1.14, 3.12, -1.06], [-1.14, 3.12, -1.06], [-1.25, 3.02, -1.06], [1.25, 3.02, -1.06]], 'rosso', [0, 1, 1]); m.quad([[1.25, 3.02, -1.06], [-1.25, 3.02, -1.06], [-1.25, .62, -1.06], [1.25, .62, -1.06]], 'rosso', [0, 1, 1]); m.quad([[-1.25, 3.12, B], [1.25, 3.12, B], [1.25, .42, B], [-1.25, .42, B]], 'coda', [0, 1, 0]); m.quad([[-1.14, 3.12, -1.06], [1.14, 3.12, -1.06], [1.14, 3.12, B], [-1.14, 3.12, B]], 'mandorlato', [0, 0, 1]);
    // blue light bar, horns
    m.box(-.95, 2.80, -3.06, .95, 2.85, -2.70, 'scuro'); m.box(-.22, 2.85, -3.02, .22, 2.99, -2.74, 'bianco'); m.both(s => m.loft([.25, .32, .86, .93].map((x, i) => { const k = i % 3 ? 1 : .7; return [[s * x, 2.85, -2.88 - .17 * k], [s * x, 2.85 + .17 * k, -2.88 - .11 * k], [s * x, 2.85 + .17 * k, -2.88 + .11 * k], [s * x, 2.85, -2.88 + .17 * k]]; }), 'azzurro', { start: 'azzurro', end: 'azzurro' }));
    m.both(s => m.tube('z', [s * .5, 2.90, -2.5], [.07, .03], .55, 8, 'cromo', 'cromo'));
    // Italian ladder on the roof, monitor, hose box
    const ladder = (x, y, z0, z1, w) => { for (const s of [-1, 1]) m.box(x + s * w - .03, y, z0, x + s * w + .03, y + .09, z1, 'legno'); for (let z = z0 + .15; z < z1; z += .34) m.bar([x - w, y + .045, z], [x + w, y + .045, z], .035, 'legno'); };
    ladder(-.55, 3.28, -1.9, 3.6, .24); ladder(-.55, 3.40, -1.7, 3.3, .20); for (const z of [-.4, 2.9]) m.box(-.9, 3.12, z, -.2, 3.28, z + .1, 'grigio');
    m.box(.25, 3.12, -.8, 1.0, 3.42, 1.7, { all: 'grigio', u: 'mandorlato' }); m.tube('y', [.62, 3.12, 2.45], .16, .2, 10, 'rosso', 'rosso'); m.tube('z', [.62, 3.46, 1.75], [.045, .085], 1.1, 8, 'cromo', 'cromo', { rot: { x: 10, at: [.62, 3.46, 2.4] } }); m.box(.54, 3.30, 2.3, .70, 3.5, 2.62, 'rosso');
    // rear ladder, tow bar
    for (const s of [-1, 1]) m.bar([.98 + s * .17, .7, B + .10], [.98 + s * .17, 3.45, B + .06], .035, 'cromo', 6); for (let y = .85; y < 3.2; y += .32) m.bar([.81, y, B + .10], [1.15, y, B + .10], .03, 'cromo', 6); m.box(-1.2, .40, B, 1.2, .58, B + .14, { all: 'scuro', u: 'mandorlato' }); m.box(-.25, .43, B + .145, .25, .55, B + .15, { b: 'targa' });
    m.both(s => m.tube('y', [s * 1.0, 3.12, B - .16], [.09, .075], .16, 10, 'azzurro', 'azzurro'));
    for (const [i, z, w, r] of [[0, FA, .34, .5], [1, FA, .34, .5], [2, RA, .6, .5], [3, RA, .6, .5]]) { const s = i % 2 ? 1 : -1; m.part('ruota' + i, [s * (1.22 - w / 2), r, z]); m.wheel(r, w, s, { rim: .62, n: 18, boss: .16 }); }
  }
  const rail2 = (m, x, y, z0, z1) => { for (let z = z0; z <= z1; z += .9) m.bar([x, y, z], [x, y + .3, z], .03, 'cromo'); m.bar([x, y + .3, z0], [x, y + .3, z1], .035, 'cromo', 6); };

  // ------------------------------------------------------------------ hulls
  // half breadth of a displacement hull. t: 0 stem .. 1 stern; ys from rail to keel
  function hull(m, o) {
    const { L, W, D, keel, flank, deck, deckY = D, rake = .8, sheer = 1.6, full = .3, stern = .94, rise = 0 } = o, h = L / 2, rows = o.rows || [1, .72, .42, .16, 0, -.45, -1];
    const st = [0, .015, .04, .08, .13, .19, .26, .36, .55, .75, .9, 1], railAt = z => D + sheer * Math.max(0, (-z - L * .12) / (L * .38)) ** 2 + rise * Math.max(0, z / h) ** 2;
    const point = (t, r, s) => {
      const y0 = r >= 0 ? r * D : r * keel, zs = -h + (D - Math.min(D, y0)) * rake, z = lerp(zs, h, t), y = r > 0 ? r * railAt(z) : y0;
      const f = Math.min(1, t / full), fine = lerp(1.35, .80, Math.max(0, Math.min(1, y0 / D))), aft = o.double ? Math.min(1, (1 - t) / full) : 1; let b = W / 2 * Math.sin(f * Math.PI / 2) ** fine * (o.double ? Math.sin(aft * Math.PI / 2) ** fine : lerp(1, stern, Math.max(0, (t - .7) / .3)));
      if (y0 < 0) b *= lerp(1, o.flat || .55, (-y0 / keel) ** 2); return [s * Math.max(.02, b), y, z];
    };
    m.both((s, side) => {
      m.grid(st, rows.slice().reverse(), (t, r) => point(t, r, s), flank + side, [0, 0, 0]);
      const inner = (t, y) => { let k = 1; if (y === deckY) for (let i = 0; i < 4; i++) k = Math.min(1, deckY / railAt(point(t, k, s)[2])); const p = point(t, k, s); return [p[0] - s * Math.min(Math.abs(p[0]) - .01, o.wall || .15), y, p[2] + (t < .03 ? 2 * (o.wall || .15) : 0)]; };
      for (let i = 0; i + 1 < st.length; i++) { const a = point(st[i], 1, s), b = point(st[i + 1], 1, s), c = inner(st[i], a[1]), d = inner(st[i + 1], b[1]); m.quad([a, b, d, c], o.cap || 'bianco', [0, -99, 0]); m.quad([c, d, inner(st[i + 1], deckY), inner(st[i], deckY)], o.inside || 'bianco', [s * 99, 0, (a[2] + b[2]) / 2]); }
      m.grid(st, [0, 1], (t, k) => { const p = inner(t, deckY); return [p[0] * k, deckY, p[2]]; }, deck, [0, -99, 0]);
    });
    if (!o.double) { const col = s => rows.map(r => point(1, r, s)); m.grid([0, 1, 2, 3, 4], rows.map((_, i) => rows.length - 1 - i), (i, j) => { const p = col(1)[j]; return [lerp(-p[0], p[0], i / 4), p[1], p[2]]; }, o.transom || flank + 'L', [0, 0, 0]); }
    return { point, railAt };
  }
  const house = (m, x0, y0, z0, x1, y1, z1, pic, roof, c = .7) => {
    // superstructure with cut front corners; pic: flank drawing, front drawing
    m.both((s, side) => { m.quad([[s * x1, y1, z0 + c], [s * x1, y1, z1], [s * x1, y0, z1], [s * x1, y0, z0 + c]], pic[0] + side, [0, y0, (z0 + z1) / 2]); m.quad([[s * (x1 - c), y1, z0], [s * x1, y1, z0 + c], [s * x1, y0, z0 + c], [s * (x1 - c), y0, z0]], pic[0] + side, [0, y0, (z0 + z1) / 2]); });
    m.quad([[x1 - c, y1, z0], [-x1 + c, y1, z0], [-x1 + c, y0, z0], [x1 - c, y0, z0]], pic[1], [0, y0, z1]); m.quad([[-x1, y1, z1], [x1, y1, z1], [x1, y0, z1], [-x1, y0, z1]], pic[2] || pic[1], [0, y0, z0]);
    m.cap([[-x1 + c, y1, z0], [x1 - c, y1, z0], [x1, y1, z0 + c], [x1, y1, z1], [-x1, y1, z1], [-x1, y1, z0 + c]], roof, [0, y0, (z0 + z1) / 2]);
  };
  const boat = (m, x, y, z, l, w, mat) => { m.loft([[-.5, .1, .5], [-.36, .7, .1], [0, 1, 0], [.36, .8, .08], [.5, .3, .4]].map(([t, k, up]) => [[x - w / 2 * k, y + .9, z + t * l], [x + w / 2 * k, y + .9, z + t * l], [x + w / 2 * k * .7, y + .25 + up * .3, z + t * l], [x, y + up * .6, z + t * l], [x - w / 2 * k * .7, y + .25 + up * .3, z + t * l]]), mat, { start: mat, end: mat }); m.loft([[-.4, .5, .35], [-.2, .85, .75], [.3, .85, .75], [.42, .5, .35]].map(([t, k, up]) => [[x - w / 2 * k, y + .9, z + t * l], [x - w / 4 * k, y + .9 + up, z + t * l], [x + w / 4 * k, y + .9 + up, z + t * l], [x + w / 2 * k, y + .9, z + t * l]]), mat, { start: mat, end: mat }); };

  // ------------------------------------------------------------------ island ferry
  function ferry(m) {
    const L = 69.6, h = L / 2, white = '#eef0ec', blue = '#1c4384', glass = '#1f323f';
    basics(m, 8); railing(m); m.mat('ponte', () => g => { g.fill('#4f7f72', .07); for (let x = 0; x < 6; x += 1.5) g.rect(x, 0, x + .125, 4, '#456f64'); }, 6, 4).mat('panca', '#c98b45', 2, 1).mat('fumo', '#22262a', 2, 2);
    const win = (g, z, y, w, t) => { g.rect(z, y, z + w, y + t, '#8a969c'); g.rect(z + .12, y + .12, z + w - .12, y + t - .12, glass); g.rect(z + .12, y + t - .37, z + w - .12, y + t - .25, '#4c7085'); };
    m.flanks('scafo', -h, -2.6, h, 7.4, g => {
      g.fill(white, .03, .06); g.rect(-h, -2.6, h, .15, '#7d231f'); g.rect(-h, .15, h, 1.05, blue); g.rect(-h, 1.3, h, 1.5, '#3f77bd'); g.rect(-h, 5.1, h, 5.35, blue);
      for (let z = -22; z < 30; z += 3) { g.oval(z, 4.2, .35, .35, '#7d8a90'); g.oval(z, 4.2, .22, .22, glass); }
      for (let z = -h; z < h; z += 5.8) g.line([[z, 1.6], [z, 5]], '#d9ddd9'); for (let i = 0; i < 26; i++) { const z = -30 + i * 2.5; g.speckle('#c79a72', 3, z, 1.5, z + .3, 3.4); }
      g.text('GOLFO LINEE', 5, 2.95, 1.75, blue); g.text('PARTENOPE', -26, 5.95, .85, blue); g.oval(-29.5, 3.4, .5, .5, '#5a626a'); g.poly([[-29.9, 3.1], [-29.5, 2.4], [-29.1, 3.1]], '#2a2f34');
      g.rect(29.4, 1.6, 33.6, 4.9, '#dfe3df'); g.line([[29.4, 1.6], [29.4, 4.9], [33.6, 4.9]], '#aeb6b2');
    }, { d: 12 });
    m.flanks('ponti', -24, 5.3, 31, 13.9, g => {
      g.fill(white, .03, .05); g.rect(-24, 8.1, 31, 8.3, blue); g.rect(-24, 10.75, 31, 10.9, blue);
      for (let z = -16; z < 25; z += 2.1) win(g, z, 6.3, 1.6, 1.15); for (let z = -8; z < 12; z += 2.1) win(g, z, 9.05, 1.6, 1.1); for (const z of [-17.6, 13.8, 26.2]) { g.rect(z, 5.6, z + 1.0, 7.7, '#9fb0b8'); g.rect(z + .12, 5.6, z + .88, 7.6, blue); }
      for (let z = -22; z < -10; z += 1.9) win(g, z, 11.6, 1.65, 1.2);
    }, { d: 12 });
    m.proj('fronte', 'z', -7, 5.3, 7, 13.9, g => { g.fill(white, .03, .05); g.rect(-7, 8.1, 7, 8.3, blue); g.rect(-7, 10.75, 7, 10.9, blue); for (let x = -5.6; x < 5; x += 1.9) { win(g, x, 6.3, 1.5, 1.15); win(g, x, 9.05, 1.5, 1.1); } for (let x = -6; x < 5.5; x += 1.5) win(g, x, 11.6, 1.38, 1.25); }, { d: 12, flip: true });
    m.proj('poppa', 'z', -7, -2.6, 7, 7.4, g => { g.fill(white, .03, .05); g.rect(-7, -2.6, 7, .15, '#7d231f'); g.rect(-7, .15, 7, 1.05, blue); g.rect(-4.7, 1.0, 4.7, 5.6, '#2f3a44'); g.rect(-4.4, 1.2, 4.4, 5.4, '#1c4384'); for (let x = -4; x < 4.4; x += 1.1) g.rect(x, 1.2, x + .2, 5.4, '#173766'); for (let y = 1.9; y < 5.4; y += 1.1) g.rect(-4.4, y, 4.4, y + .15, '#173766'); g.text('PARTENOPE', 0, 6.75, .7, blue); g.text('NAPOLI', 0, 6.0, .5, blue); }, { d: 12 });
    m.part('corpo'); const { railAt } = hull(m, { L, W: 14, D: 5.6, keel: 2.4, flank: 'scafo', deck: 'ponte', transom: 'poppa', sheer: 1.7, rake: .95, full: .34, wall: .2 });
    house(m, -6.7, 5.6, -19, 6.7, 8.3, 28, ['ponti', 'fronte'], 'ponte', 2.2); house(m, -5.9, 8.3, -19.4, 5.9, 10.9, 13.5, ['ponti', 'fronte'], 'ponte', 1.8); house(m, -6.6, 10.9, -20.5, 6.6, 13.5, -10.5, ['ponti', 'fronte'], 'bianco', 1.4);
    m.both(s => m.box(s * 6.9 - .5, 10.9, -17.5, s * 6.9 + .5, 12.1, -14.5, 'bianco'));
    m.box(-6.9, 13.5, -20.9, 6.9, 13.72, -10.2, 'grigio');
    // funnel casing leaning aft
    m.loft([[10.9, 3.6, 4.0, 11.6], [14.6, 2.6, 5.0, 11.4], [16.8, 2.2, 5.9, 11.3]].map(([y, w, a, b]) => [[-w * .7, y, a], [w * .7, y, a], [w, y, a + 1.2], [w, y, b - .8], [w * .7, y, b], [-w * .7, y, b], [-w, y, b - .8], [-w, y, a + 1.2]]), i => i ? 'blu' : 'bianco', { end: 'fumo' }); m.loft([[15.1, 2.56, 5.1, 11.4], [15.9, 2.42, 5.5, 11.36]].map(([y, w, a, b]) => [[-w * .7, y, a - .03], [w * .7, y, a - .03], [w + .03, y, a + 1.2], [w + .03, y, b - .8], [w * .7, y, b + .03], [-w * .7, y, b + .03], [-w - .03, y, b - .8], [-w - .03, y, a + 1.2]]), 'bianco');
    m.both(s => { m.tube('y', [s * .8, 16.8, 8.6], .38, 1.3, 8, 'fumo', 'nero'); });
    // boats on davits, life rafts
    m.both(s => { for (const z of [15.6, 22.4]) { boat(m, s * 6.0, 9.0, z, 5.6, 2.1, 'arancio'); for (const d of [-1.9, 1.9]) { m.bar([s * 4.6, 8.3, z + d], [s * 5.2, 11.2, z + d], .22, 'bianco'); m.bar([s * 5.2, 11.2, z + d], [s * 6.4, 11.1, z + d], .2, 'bianco'); m.bar([s * 6.2, 11.1, z + d], [s * 6.1, 9.9, z + d], .06, 'ferro'); } } for (const z of [-6, -4.4, -2.8]) m.tube('z', [s * 5.3, 11.35, z], .42, 1.3, 8, 'bianco', 'grigio'); });
    // benches on the sun deck
    for (let z = 14.6; z < 27; z += 1.7) for (const x of [-3.2, 0, 3.2]) { m.box(x - 1.2, 8.62, z, x + 1.2, 8.74, z + .5, 'panca'); m.box(x - 1.2, 8.74, z + .42, x + 1.2, 9.25, z + .52, 'panca'); m.box(x - 1.1, 8.3, z + .1, x - .9, 8.62, z + .4, 'ferro'); m.box(x + .9, 8.3, z + .1, x + 1.1, 8.62, z + .4, 'ferro'); }
    // rails
    rail(m, [[-6.6, 8.3, 13.6], [-6.6, 8.3, 27.9], [6.6, 8.3, 27.9], [6.6, 8.3, 13.6]]); rail(m, [[-5.8, 10.9, -10.3], [-5.8, 10.9, 13.4], [5.8, 10.9, 13.4], [5.8, 10.9, -10.3]]); rail(m, [[-6.5, 5.7, 28.2], [-6.5, 5.7, 34.4], [6.5, 5.7, 34.4], [6.5, 5.7, 28.2]]); rail(m, [[-6.7, 13.7, -20.6], [6.7, 13.7, -20.6], [6.7, 13.7, -10.4], [-6.7, 13.7, -10.4], [-6.7, 13.7, -20.6]]);
    // masts and radar
    m.loft([[13.7, .55], [20.6, .22]].map(([y, w]) => [[-w, y, -14.4 - w], [w, y, -14.4 - w], [w, y, -14.4 + w], [-w, y, -14.4 + w]]), 'bianco', { end: 'bianco' }); m.box(-2.2, 18.2, -14.5, 2.2, 18.36, -14.3, 'bianco'); m.box(-1.2, 16.3, -15.4, 1.2, 16.45, -14.2, 'bianco'); m.part('radar', [0, 16.7, -14.9]); m.box(-1.7, 16.6, -15.0, 1.7, 16.95, -14.8, 'bianco'); m.spin('y', .35); m.part('corpo'); m.tube('y', [0, 20.6, -14.4], .12, 1.0, 6, 'bianco', 'rosso'); m.tube('y', [2.6, 13.7, -12.2], .75, .9, 10, 'bianco', 'bianco'); m.tube('y', [2.6, 14.6, -12.2], [.75, .3], .5, 10, 'bianco', 'bianco');
    m.bar([0, 5.6, -27.5], [0, 12.5, -27.8], .3, 'bianco', 6); m.bar([0, 12.4, -27.8], [0, 20.4, -14.6], .05, 'ferro'); for (const [x, y] of [[-2.1, 18.3], [2.1, 18.3]]) m.bar([x, y, -14.4], [x * 1.2, 16.9, 7], .05, 'ferro');
    // foredeck gear, vehicle door hinges, fenders
    m.both(s => { m.tube('x', [s * 1.7 - .6, 6.3, -25], .55, 1.2, 10, 'grigio', 'ferro'); m.box(s * 1.7 - .8, 5.6, -25.7, s * 1.7 + .8, 6.0, -24.3, 'ferro'); m.tube('y', [s * 3.4, 5.6, -26.5], .22, .7, 8, 'nero', 'nero'); m.bar([s * 4.6, 5.9, 34.6], [s * 4.6, 7.8, 33.9], .3, 'bianco'); m.bar([s * 4.6, 7.8, 33.9], [s * 4.4, 5.2, 34.95], .08, 'ferro'); for (const z of [-8, 14, 21]) { m.tube('y', [s * 7.32, .6, z], .32, 1.9, 8, 'nero', 'nero'); m.bar([s * 7.2, 2.5, z], [s * 7.0, 5.6, z], .06, 'legno'); } });
    m.box(-4.5, .95, 34.75, 4.5, 5.5, 35.0, { all: 'ferro', b: 'poppa' });
    m.bar([0, 5.6, 34.2], [0, 9.4, 34.9], .08, 'bianco'); for (const [i, c] of ['verde', 'bianco', 'rosso'].entries()) m.box(-.02, 8.0, 34.7 + i * .55, .02, 9.2, 35.25 + i * .55, c);
  }

  // ------------------------------------------------------------------ coastal container ship
  function cargo(m) {
    const L = 80, h = 40, navy = '#1b3148';
    basics(m, 8); railing(m); m.mat('ponte', '#7c3a32', 4, 4).mat('fumo', '#22262a', 2, 2);
    for (const [k, c] of [['cA', '#a9302a'], ['cB', '#23598c'], ['cC', '#d3882a'], ['cD', '#2f7a5c'], ['cE', '#c9ccc8'], ['cF', '#5b3a6e']]) { m.mat(k, () => g => { g.fill(c, .04); for (let x = 0; x < 6.1; x += .375) g.rect(x, .1, x + .14, 2.5, shade(c, .84)); g.rect(0, 0, 6.1, .125, shade(c, .7)); g.rect(0, 2.45, 6.1, 2.6, shade(c, .8)); }, 6.1, 2.6).mat(k + 'p', () => g => { g.fill(c, .04); for (const x of [.4, .95, 1.45, 2.0]) g.rect(x, .1, x + .1, 2.5, '#c3c9cb'); g.line([[1.22, 0], [1.22, 2.6]], shade(c, .6)); }, 2.44, 2.6); }
    const win = (g, x, y, w, t) => { g.rect(x, y, x + w, y + t, '#8a969c'); g.rect(x + .12, y + .12, x + w - .12, y + t - .12, '#1f323f'); };
    m.flanks('scafo', -h, -3, h, 7.5, g => { g.fill(navy, .05, .1); g.rect(-h, -3, h, .5, '#8a2b24'); g.rect(-h, .5, h, .7, '#e9ebe6'); g.text('VESUVIO', -29, 4.6, 1.2, '#eef0ec'); g.text('VESUVIO LINES', 4, 2.7, 1.9, '#eef0ec'); for (let i = 0; i < 40; i++) g.speckle('#7a4a34', 5, -h + i * 2, .8, -h + i * 2 + .4, 4); for (let z = -h; z < h; z += 8) g.line([[z, .8], [z, 5]], '#172a3e'); }, { d: 12 });
    m.flanks('casa', 24, 4.6, 38, 17, g => { g.fill('#eceeea', .03, .05); for (let y = 5.6; y < 14; y += 2.7) { for (let z = 25.4; z < 36; z += 2.2) win(g, z, y, 1.1, 1.0); g.rect(24, y + 1.75, 38, y + 1.9, '#c9cecb'); } for (let z = 25; z < 32; z += 1.6) win(g, z, 14.6, 1.45, 1.3); }, { d: 12 });
    m.proj('fronte', 'z', -6, 4.6, 6, 17, g => { g.fill('#eceeea', .03, .05); for (let y = 5.6; y < 14; y += 2.7) for (let x = -4.8; x < 4.5; x += 2.2) win(g, x, y, 1.1, 1.0); for (let x = -5.6; x < 5; x += 1.6) win(g, x, 14.6, 1.45, 1.3); }, { d: 12, flip: true });
    m.proj('poppa', 'z', -6.6, -3, 6.6, 7.5, g => { g.fill(navy, .05, .1); g.rect(-6.6, -3, 6.6, .5, '#8a2b24'); g.rect(-6.6, .5, 6.6, .7, '#e9ebe6'); g.text('VESUVIO', 0, 3.7, 1.1, '#eef0ec'); g.text('NAPOLI', 0, 2.3, .8, '#eef0ec'); }, { d: 12 });
    m.part('corpo'); hull(m, { transom: 'poppa', L, W: 13, D: 4.8, keel: 2.8, flank: 'scafo', deck: 'ponte', sheer: 2.4, rake: .7, full: .26, wall: .2, flat: .8 });
    m.box(-5.4, 4.8, -26, 5.4, 6.0, 21.5, { all: 'grigio', u: 'ferro' });
    const pal = ['cA', 'cB', 'cC', 'cD', 'cE', 'cF'];
    for (let i = 0; i < 7; i++) for (let x = 0; x < 4; x++) { const n = [1, 2, 3, 2, 3, 3, 2][i] - ((x * 7 + i * 3) % 4 === 0 ? 1 : 0); for (let y = 0; y < n; y++) { const k = pal[(i * 5 + x * 3 + y * 2) % 6], a = -25.6 + i * 6.75, b = -4.98 + x * 2.52; m.box(b, 6.05 + y * 2.62, a, b + 2.44, 8.65 + y * 2.62, a + 6.1, { all: k, f: k + 'p', b: k + 'p', d: y ? null : 'ferro' }); } }
    house(m, -5.2, 4.8, 24.5, 5.2, 14.2, 35, ['casa', 'fronte'], 'bianco', .8); house(m, -6, 14.2, 24.3, 6, 16.6, 31.5, ['casa', 'fronte'], 'bianco', .8); m.box(-6.4, 14.05, 24, 6.4, 14.2, 32, 'bianco');
    m.box(-1.8, 14.2, 32, 1.8, 18.4, 35, { all: 'rosso', u: 'fumo' }); m.box(-1.84, 16.4, 31.96, 1.84, 17.2, 35.04, 'bianco'); m.tube('y', [0, 18.4, 33.6], .4, .9, 8, 'fumo', 'nero');
    m.bar([0, 16.6, 27], [0, 22.5, 27], .3, 'bianco', 6); m.box(-1.6, 20, 26.9, 1.6, 20.15, 27.1, 'bianco'); m.part('radar', [0, 18.8, 26.5]); m.box(-1.6, 18.7, 26.4, 1.6, 19.0, 26.6, 'bianco'); m.spin('y', .4); m.part('corpo');
    m.both(s => { boat(m, s * 5.9, 10.4, 33, 5.4, 2, 'arancio'); for (const z of [31.4, 34.6]) m.bar([s * 5.1, 12.4, z], [s * 6, 12.6, z], .18, 'bianco'); m.tube('x', [s * 1.6 - .6, 5.7, -33], .5, 1.2, 10, 'ferro', 'nero'); for (const z of [-14, 16]) m.tube('y', [s * 6.85, .5, z], .35, 2.2, 8, 'nero', 'nero'); });
    m.bar([0, 4.8, -35], [0, 13, -35], .35, 'bianco', 6); for (const [z, x] of [[-5.6, 6.2], [15, 6.2]]) { m.tube('y', [x - .6, 4.8, z], .7, 9.5, 10, 'giallo', 'giallo'); m.box(x - 1.5, 14.3, z - .9, x + .3, 16.2, z + .9, 'giallo'); m.bar([x - .6, 15.4, z], [x - 3.5, 20.5, z - 13], .55, 'giallo'); m.bar([x - .6, 16.2, z], [x - 3.4, 20.6, z - 12.5], .07, 'ferro'); }
    rail(m, [[-6, 16.6, 24.5], [6, 16.6, 24.5], [6, 16.6, 31.4], [-6, 16.6, 31.4], [-6, 16.6, 24.5]]); rail(m, [[-6.3, 4.9, 35.5], [-6.1, 4.9, 39.7], [6.1, 4.9, 39.7], [6.3, 4.9, 35.5]]);
  }

  // ------------------------------------------------------------------ small boats
  function gozzo(m) {
    basics(m, m.dense); m.mat('tavole', () => g => { g.fill('#b27a44', .08); for (let y = 0; y < 1; y += .17) g.rect(0, y, 1.5, y + .04, '#7f522c'); }, 1.5, 1).mat('telo', () => g => { g.fill('#f0eee4', .03); for (let x = 0; x < 2; x += .4) g.rect(x, 0, x + .2, 1, '#2f69a8'); }, 2, 1).mat('rete', () => g => { g.fill('#3d6f62', .2); for (let i = -4; i < 8; i++) { g.line([[i * .2, 0], [i * .2 + .8, .8]], '#2a5247'); g.line([[i * .2 + .8, 0], [i * .2, .8]], '#5d9384'); } }, .8, .8);
    m.flanks('scafo', -3.3, -.45, 3.3, 1.2, g => { g.fill('#f1f0e8', .04, .1); g.rect(-3.3, -.45, 3.3, .08, '#a2352b'); g.rect(-3.3, .08, 3.3, .14, '#f1f0e8'); g.rect(-3.3, .52, 3.3, .72, '#2c65a2'); g.line([[-3.3, .30], [3.3, .30]], '#d3d1c6'); g.line([[-3.3, .42], [3.3, .42]], '#d3d1c6'); g.text('LUCIA', -1.9, .62, .15, '#f6f4ea'); g.text('NA 4081', 1.9, .62, .12, '#f6f4ea'); });
    m.part('corpo'); const { point } = hull(m, { L: 6.6, W: 2.35, D: .72, keel: .38, flank: 'scafo', deck: 'tavole', deckY: .28, rake: .35, sheer: .42, rise: .22, full: .42, double: true, wall: .07, cap: 'legno', inside: 'tavole', flat: .3 });
    for (const [w, z] of [[.78, -1.7], [1.0, -.2], [.78, 1.6]]) m.box(-w, .52, z, w, .58, z + .32, 'tavole'); m.box(-.5, .28, .35, .5, .72, 1.25, { all: 'bianco', u: 'tavole' });
    m.loft([[-2.75, .3], [-2.0, .72]].map(([z, w]) => [[-w, .84, z], [0, .95, z], [w, .84, z], [w, .75, z], [-w, .75, z]]), 'tavole', { start: 'tavole', end: 'tavole' });
    m.both(s => { for (const [x, z] of [[.95, -1.2], [.76, 2.0]]) m.bar([s * x, .7, z], [s * .92, 2.25, z], .045, 'cromo', 6); m.bar([s * .92, 2.25, -1.2], [s * .92, 2.25, 2.0], .035, 'cromo', 6); m.bar([s * 1.22, .74, .2], [s * .35, .60, -2.1], .05, 'legno', 6); m.box(s * .35 - .02, .5, -2.65, s * .35 + .02, .66, -2.05, 'legno'); for (const z of [-1.4, 1.1]) { m.tube('y', [s * 1.27, .1, z], .09, .42, 8, 'bianco', 'azzurro'); m.bar([s * 1.24, .5, z], [s * 1.12, .76, z], .02, 'legno'); } });
    m.grid([-1.0, -.5, 0, .5, 1.0], [-1.3, .4, 2.1], (x, z) => [x, 2.28 + .16 * (1 - x * x), z], 'telo', [0, 0, .4]);
    m.tube('y', [.35, .3, -1.05], [.42, .3], .22, 10, 'rete', 'rete'); m.tube('y', [-.5, .3, 2.2], .16, .3, 8, 'azzurro', 'nero'); m.bar([0, .75, 3.15], [.05, 1.0, 2.2], .05, 'legno', 6); m.box(-.03, -.35, 3.0, .03, .85, 3.3, 'legno'); m.bar([0, .9, -2.6], [0, 2.4, -2.6], .05, 'cromo', 6); m.tube('y', [0, 2.35, -2.6], .06, .12, 8, 'luce', 'luce');
  }
  function speedboat(m) {
    basics(m, m.dense); m.mat('teak', () => g => { g.fill('#b9824c', .06); for (let y = 0; y < 1; y += .125) g.rect(0, y, 1, y + .03, '#5c3d22'); }, 1, 1).mat('cuscino', () => g => { g.fill('#f0ede2', .03); for (let x = 0; x < 1.2; x += .3) g.rect(x, 0, x + .04, .8, '#cfc9b8'); }, 1.2, .8).mat('vetro', '#4b7c93a0', .5, .5, { glass: true });
    m.flanks('scafo', -3.6, -.5, 3.6, 1.35, g => { g.fill('#f3f4f1', .03, .1); g.rect(-3.6, -.5, 3.6, .1, '#1d3557'); g.poly([[-3.6, .62], [3.6, .42], [3.6, .56], [-3.6, .82]], '#c5302a'); g.poly([[-3.6, .56], [3.6, .36], [3.6, .40], [-3.6, .60]], '#1d3557'); g.text('ONDA 7', 1.7, .74, .15, '#1d3557'); });
    m.part('corpo'); hull(m, { L: 7.2, W: 2.5, D: .85, keel: .42, flank: 'scafo', deck: 'teak', deckY: .42, rake: 1.15, sheer: .28, full: .5, wall: .16, cap: 'bianco', inside: 'bianco', transom: 'bianco', flat: .2, stern: .96 });
    m.loft([[-3.0, .2, .98], [-2.4, .66, .98], [-1.5, 1.0, 1.0], [-.75, 1.08, 1.02]].map(([z, w, y]) => [[-w, y - .1, z], [-w * .6, y + .04, z], [w * .6, y + .04, z], [w, y - .1, z], [w * .8, y - .16, z], [-w * .8, y - .16, z]]), 'bianco', { start: 'bianco', end: 'bianco' }); m.loft([[-2.35, .4], [-1.0, .68]].map(([z, w]) => [[-w, 1.12, z], [w, 1.12, z], [w, 1.0, z], [-w, 1.0, z]]), 'cuscino', { start: 'cuscino', end: 'cuscino' });
    m.part('corpo:vetri'); const v = [[-1.05, .15], [-.75, -.5], [0, -.68], [.75, -.5], [1.05, .15]]; m.loft([v.map(([x, z]) => [x * .88, 1.62, z + .22]), v.map(([x, z]) => [x, 1.02, z])], 'vetro', { open: true, out: [0, 1.3, .6] }); m.part('corpo'); for (let i = 0; i < 4; i++) m.bar([v[i][0] * .88, 1.62, v[i][1] + .22], [v[i + 1][0] * .88, 1.62, v[i + 1][1] + .22], .03, 'cromo', 6);
    m.box(-.98, .42, -.70, .98, 1.02, -.42, 'bianco'); m.tube('z', [.45, 1.0, -.38], .19, .03, 12, 'nero', 'nero', { rot: { x: -30, at: [.45, 1.0, -.38] } }); m.box(.2, 1.02, -.62, .7, 1.12, -.44, 'scuro');
    m.both(s => { m.box(s * .5 - .3, .42, .35, s * .5 + .3, .78, .85, 'bianco'); m.box(s * .5 - .32, .78, .30, s * .5 + .32, .90, .85, 'cuscino'); m.box(s * .5 - .32, .86, .80, s * .5 + .32, 1.42, .95, 'cuscino', { x: 10, at: [s * .5, .86, .85] }); m.bar([s * 1.02, .98, -1.4], [s * .28, 1.22, -3.1], .03, 'cromo', 6); for (const [x, y, z] of [[1.02, .9, -1.4], [.7, .95, -2.3], [.28, .95, -3.1]]) m.bar([s * x, y, z], [s * x, y + .25, z], .025, 'cromo', 6); m.box(s * .8 - .18, .55, 3.5, s * .8 + .18, .62, 4.05, 'teak'); });
    m.box(-1.0, .42, 1.9, 1.0, .80, 2.5, 'bianco'); m.box(-1.0, .80, 1.88, 1.0, .92, 2.5, 'cuscino'); m.box(-1.0, .9, 2.42, 1.0, 1.32, 2.56, 'cuscino'); m.box(-1.02, .42, 2.6, 1.02, .98, 3.4, { all: 'bianco', u: 'teak' });
    m.both(s => { m.bar([s * 1.1, .95, 2.2], [s * 1.0, 2.0, 1.7], .05, 'cromo', 6); }); m.bar([-1.0, 2.0, 1.7], [1.0, 2.0, 1.7], .05, 'cromo', 6); m.tube('y', [0, 2.0, 1.7], .16, .1, 10, 'bianco', 'bianco');
    m.loft([[.72, .16, .30], [.95, .24, .42], [1.45, .25, .44], [1.62, .17, .32]].map(([y, w, d]) => [[-w, y, 3.85 - d], [w, y, 3.85 - d], [w * 1.05, y, 3.85], [w * .7, y, 3.85 + d], [-w * .7, y, 3.85 + d], [-w * 1.05, y, 3.85]]), 'scuro', { start: 'nero', end: 'scuro' }); m.box(-.255, 1.15, 3.6, .255, 1.25, 4.0, 'rosso'); m.box(-.09, -.75, 3.72, .09, .75, 4.0, 'scuro'); m.box(-.16, -.25, 3.7, .16, -.21, 4.25, 'scuro'); m.box(-.2, .5, 3.45, .2, .8, 3.75, 'ferro');
    m.part('elica', [0, -.55, 4.1]); m.tube('z', [0, -.55, 3.7], [.05, .08], .42, 8, 'scuro', 'cromo'); propeller(m, [0, -.55, 4.1], 'z', 3, .2, .16, 'cromo', 'cromo', { pitch: .4 });
  }

  // ------------------------------------------------------------------ medium helicopter of the fire brigade
  function helicopter(m) {
    const red = '#c0221d', white = '#f1f2ee', glass = '#16242d';
    basics(m, m.dense); m.mat('pale', '#2c3035', 7, .5).mat('punta', '#e8c22e', 1, .5).mat('disco', '#30383f1c', 1, 1, { glass: true }).mat('benna', () => g => { g.fill('#e5701c', .05, .12); for (let x = 0; x < 3; x += .5) g.rect(x, 0, x + .07, 1.5, '#a94a10'); g.rect(0, 1.2, 3, 1.32, '#f3ddb0'); }, 3, 1.5);
    const band = z => curve([[-5.4, 1.12], [-3.6, 1.30], [-1.5, 1.42], [1.6, 1.62], [3.2, 2.12], [7.5, 2.36]], z);
    m.flanks('corpo', -5.45, .30, 8.9, 5.0, g => {
      g.fill(white, .03, .1); const low = span(-5.45, 7.6, 40).map(z => [z, band(z)]); g.poly([[-5.45, 0], ...low, [7.6, 0]], red); g.line(low.map(([z, y]) => [z, y + .09]), '#e9b52a', .09);
      g.poly([[2.35, 2.9], [3.1, 1.2], [4.0, 1.4], [3.2, 2.9]], red); g.poly([[6.6, 2.2], [8.9, 2.2], [8.9, 5], [7.4, 5]], red); g.poly([[7.35, 3.0], [8.3, 3.0], [8.46, 3.35], [7.55, 3.35]], white);
      // cockpit and cabin glazing
      g.poly([[-4.35, 1.62], [-3.62, 1.55], [-3.40, 2.42], [-3.62, 2.40]], glass); g.poly([[-3.50, 1.50], [-2.55, 1.50], [-2.55, 2.46], [-3.22, 2.46]], glass); g.poly([[-3.46, 1.95], [-3.30, 2.3], [-3.12, 2.3], [-3.4, 1.7]], '#577686');
      for (const [a, b] of [[-2.35, -1.65], [-1.35, -.62], [-.50, .23], [.35, 1.02]]) { g.poly([[a, 1.62], [a + .06, 1.55], [b - .06, 1.55], [b, 1.62], [b, 2.34], [b - .06, 2.41], [a + .06, 2.41], [a, 2.34]], glass); g.poly([[a + .1, 1.9], [a + .3, 2.32], [a + .42, 2.32], [a + .1, 1.7]], '#577686'); }
      const seam = '#8d1916'; g.line([[-2.46, .5], [-2.46, 2.56]], '#90979b'); g.line([[-1.5, .5], [-1.5, 2.56], [1.15, 2.56], [1.15, .5]], '#90979b'); g.line([[-3.6, .7], [-3.6, 1.5]], seam); g.rect(-2.75, 1.22, -2.58, 1.27, '#e6e9e6'); g.rect(-1.40, 1.22, -1.2, 1.27, '#e6e9e6');
      g.text('VIGILI DEL FUOCO', -.35, 1.27, .23, '#f6f7f3'); g.text('DRAGO 81', 4.9, 2.16, .20, '#1f2b36'); g.text('115', -4.15, 1.0, .26, '#f6f7f3');
    });
    m.proj('muso', 'z', -1.2, .30, 1.2, 2.8, g => { g.fill(white, .03, .1); g.rect(-1.2, .3, 1.2, 1.12, red); g.poly([[-.78, 1.60], [.78, 1.60], [.98, 2.48], [-.98, 2.48]], glass); g.rect(-.04, 1.6, .04, 2.5, '#dfe3e0'); g.poly([[.2, 1.8], [.5, 2.4], [.7, 2.4], [.34, 1.7]], '#577686'); }, { flip: true });
    m.proj('sotto', 'y', -1.3, -8, 1.3, 5.5, g => { g.fill(red, .04, .02); g.text('VF', 0, 1.2, 1.2, '#f6f7f3'); g.rect(-.5, -.6, .5, .3, '#8d1916'); });
    // fuselage
    const st = [[-5.40, .12, .98, 1.16], [-5.15, .42, .74, 1.38], [-4.6, .76, .55, 1.58], [-4.0, .95, .46, 1.72], [-3.4, 1.06, .43, 2.38], [-2.6, 1.12, .42, 2.62], [-1.0, 1.13, .42, 2.70], [1.2, 1.13, .42, 2.70], [2.2, 1.0, .56, 2.68], [3.1, .68, 1.06, 2.62], [4.2, .43, 1.52, 2.52], [6.4, .29, 1.90, 2.46], [7.7, .20, 2.12, 2.5]];
    const ring = ([z, w, lo, hi], i) => { const k = hi - lo, q = i > 3 && i < 9 ? .84 : .66; return [[-w * .5, hi, z], [w * .5, hi, z], [w * q, hi - k * .10, z], [w, lo + k * .5, z], [w * .97, lo + k * .26, z], [w * .62, lo + .02 * k, z], [-w * .62, lo + .02 * k, z], [-w * .97, lo + k * .26, z], [-w, lo + k * .5, z], [-w * q, hi - k * .10, z]]; };
    m.part('corpo'); m.loft(st.map(ring), (i, j) => { if (j === 5) return 'sotto'; if (i === 3 && (j === 0 || j === 1 || j === 9)) return 'muso'; if (i < 3 && j === 0) return 'scuro'; if (j === 0) return 'bianco'; return 'corpo' + (j < 5 ? 'R' : 'L'); }, { start: 'nero', end: 'rosso' });
    // engine housing and intakes
    m.loft([[-2.7, .10, 2.60, 2.72], [-2.1, .42, 2.62, 3.08], [-1.2, .68, 2.62, 3.42], [.2, .84, 2.62, 3.50], [1.5, .86, 2.60, 3.42], [2.5, .72, 2.58, 3.16], [3.3, .3, 2.56, 2.74]].map(([z, w, lo, hi]) => [[-w * .55, hi, z], [w * .55, hi, z], [w * .92, lerp(lo, hi, .7), z], [w, lo, z], [-w, lo, z], [-w * .92, lerp(lo, hi, .7), z]]), (i, j) => i > 3 ? 'rosso' : 'bianco', { start: 'bianco', end: 'rosso' });
    m.both(s => {
      m.box(s * .80 - .06, 2.86, -.75, s * .80 + .08, 3.20, .05, 'nero'); m.tube('z', [s * .60, 2.98, 1.95], [.20, .25], .75, 10, 'ferro', 'nero', { rot: { y: s * 14, at: [s * .6, 2.98, 1.95] } });
      // sponsons with the wheels tucked in, steps, pitot, stabiliser
      m.loft([[-.1, .02, .1], [.4, .34, .30], [1.9, .36, .32], [2.6, .04, .12]].map(([z, w, t]) => [[s * 1.02, .62 + t, z], [s * (1.06 + w), .58 + t * .6, z], [s * (1.06 + w), .50, z], [s * 1.0, .44, z]]), 'rosso', { start: 'rosso', end: 'rosso' }); m.tube('x', [s * 1.26 - .06, .42, 1.35], .24, .14, 12, 'gomma', 'grigio');
      m.bar([s * 1.10, .52, -2.4], [s * 1.10, .52, -1.6], .07, 'nero', 6); m.bar([s * .4, .95, -5.0], [s * .44, .98, -5.6], .035, 'cromo');
      m.loft([[.15, 0, 1], [1.75, .16, .72]].map(([x, d, k]) => [[s * x, 2.36, 6.35 + d], [s * x, 2.40, 6.6 + d], [s * x, 2.36, 6.35 + d + .85 * k], [s * x, 2.32, 6.6 + d]]), 'bianco', { end: 'rosso' }); m.box(s * 1.75 - .02, 2.12, 6.5, s * 1.75 + .03, 2.72, 7.2, 'rosso');
      m.box(s * .55 - .14, 2.58, -2.66, s * .55 + .14, 2.66, -2.2, 'scuro');
    });
    // fin
    m.loft([[2.15, 6.7, 7.9, .15], [2.7, 7.0, 8.0, .12], [4.35, 7.95, 8.75, .07], [4.5, 8.15, 8.75, .04]].map(([y, a, b, w]) => [[0, y, a], [w, y, lerp(a, b, .35)], [.02, y, b], [-w, y, lerp(a, b, .35)]]), (i, j) => 'corpo' + (j < 2 ? 'R' : 'L'), { end: 'rosso' });
    m.tube('x', [.02, 4.05, 8.30], [.16, .12], .42, 8, 'rosso', 'grigio'); m.part('rotore_coda', [.46, 4.05, 8.30]); m.tube('x', [.40, 4.05, 8.30], .09, .14, 8, 'ferro', 'ferro'); propeller(m, [.46, 4.05, 8.30], 'x', 4, 1.35, .22, 'bianco', 'rosso'); m.spin('x', 3.1); m.part('rotore_coda:vetri', [.46, 4.05, 8.30]); m.disc([.47, 4.05, 8.30], 1.3, 1, 'disco', 20);
    m.part('corpo'); m.tube('y', [0, 3.46, 0], [.34, .2], .34, 10, 'grigio', 'grigio'); m.tube('y', [0, 3.7, 0], .11, .42, 8, 'cromo', 'cromo');
    m.part('rotore', [0, 4.08, 0]); m.tube('y', [0, 3.98, 0], [.46, .34], .20, 10, 'ferro', 'ferro'); m.tube('y', [0, 4.18, 0], [.26, .1], .12, 10, 'grigio', 'grigio'); propeller(m, [0, 4.08, 0], 'y', 5, 6.9, .42, 'pale', 'punta', { cone: .035, pitch: .07 }); m.spin('y', 2.3);
    m.part('rotore:vetri', [0, 4.08, 0]); for (let i = 0; i < 20; i += 2) { const p = k => [6.8 * Math.cos(k * Math.PI / 10), 4.3, 6.8 * Math.sin(k * Math.PI / 10)]; m.quad([[0, 4.12, 0], p(i), p(i + 1), p(i + 2)], 'disco'); }
    // hoist, searchlight, camera ball, water bucket
    m.part('corpo'); m.box(1.02, 2.5, -1.15, 1.6, 2.68, -.85, 'grigio'); m.tube('z', [1.52, 2.42, -1.2], .14, .4, 10, 'grigio', 'ferro'); m.bar([1.52, 2.3, -1.0], [1.52, 1.9, -1.0], .02, 'ferro'); m.tube('y', [.0, .16, -4.3], [.12, .2], .16, 10, 'nero', 'nero'); m.tube('y', [0, .32, -4.3], [.2, .16], .2, 10, 'bianco', 'bianco'); m.tube('z', [-.55, .34, -3.9], .13, .22, 10, 'nero', 'luce');
    m.bar([0, .42, .2], [0, -6.2, .2], .05, 'nero', 6); for (let i = 0; i < 6; i++) { const a = i * Math.PI / 3; m.bar([0, -6.2, .2], [.78 * Math.cos(a), -7.6, .2 + .78 * Math.sin(a)], .025, 'nero'); }
    m.tube('y', [0, -9.1, .2], [.62, .82], 1.5, 14, 'benna', 'nero', { end: 'azzurro' }); m.tube('y', [0, -7.66, .2], .85, .1, 14, 'nero', null); m.tube('y', [0, -9.32, .2], [.4, .62], .22, 12, 'nero', 'nero');
  }

  // ------------------------------------------------------------------ amphibious water bomber
  function bomber(m) {
    const sun = '#f0b51d', red = '#c4271f', glass = '#1a2a34';
    basics(m, m.dense); m.mat('pale', '#25292d', 2, .5).mat('punta', '#f1ead6', .5, .5).mat('disco', '#30383f1c', 1, 1, { glass: true });
    m.flanks('corpo', -9.5, -.1, 10.8, 9.2, g => {
      g.fill(sun, .03, .08); g.poly([[-9.5, 0], [-9.5, 1.28], [-7, 1.02], [2, 1.05], [6, 1.92], [10.8, 2.95], [10.8, 0]], red); g.poly([[-9.5, 1.45], [-7, 1.20], [2, 1.22], [6, 2.08], [10.8, 3.08], [10.8, 3.18], [6, 2.22], [2, 1.36], [-7, 1.34], [-9.5, 1.58]], '#f7f5ec');
      g.poly([[-7.95, 2.30], [-7.35, 2.30], [-7.12, 3.12], [-7.32, 3.05]], glass); g.poly([[-7.25, 2.30], [-6.35, 2.36], [-6.35, 3.24], [-7.02, 3.14]], glass); g.poly([[-7.1, 2.6], [-6.95, 3.0], [-6.8, 3.0], [-7.0, 2.45]], '#5b7c8d');
      for (const z of [-5.0, -3.6, -.6, .9, 2.6, 4.0]) { g.oval(z, 2.55, .24, .27, '#8d6a12'); g.oval(z, 2.55, .17, .20, glass); }
      g.line([[-5.75, 1.3], [-5.75, 3.0], [-5.35, 3.0], [-5.35, 1.3]], '#a97c10'); g.line([[4.8, 1.75], [4.8, 3.2], [5.9, 3.2], [5.9, 2.0]], '#a97c10'); for (const z of [-7.6, -4.2, -1.4, 1.9, 3.4, 6.8, 8.4]) g.line([[z, 1.4], [z, 3.7]], '#d99f16');
      g.text('VIGILI DEL FUOCO', -1.1, 1.80, .50, red); g.text('81', 7.35, 2.95, .62, '#1f2b36'); g.text('I-VFNA', 3.4, 3.2, .34, '#1f2b36');
      g.poly([[6, 3.9], [10.8, 3.9], [10.8, 9.2], [6, 9.2]], sun); g.poly([[7.5, 5.2], [10.8, 5.2], [10.8, 5.9], [7.75, 5.9]], red); g.poly([[8, 7.9], [10.8, 7.9], [10.8, 9.2], [8, 9.2]], red); g.poly([[7.9, 7.2], [10.8, 7.2], [10.8, 7.55], [7.95, 7.55]], red); g.line([[9.15, 4.0], [9.65, 8.8]], '#a97c10'); g.text('115', 8.7, 6.55, .55, '#1f2b36');
      g.speckle('#8a6b3a', 60, -8, 1.5, 6, 3.4);
    });
    m.proj('muso', 'z', -1.5, 0, 1.5, 4, g => { g.fill(sun, .03, .08); g.rect(-1.5, 0, 1.5, 1.1, red); g.poly([[-1.05, 2.62], [1.05, 2.62], [.95, 3.36], [-.95, 3.36]], glass); for (const x of [-.36, .36]) g.rect(x - .04, 2.6, x + .04, 3.4, '#d99f16'); g.poly([[.5, 2.7], [.7, 3.3], [.85, 3.3], [.65, 2.7]], '#5b7c8d'); }, { flip: true });
    const wingTop = g => { g.fill(sun, .03, .03); for (const s of [-1, 1]) { g.rect(s * 12.4, -1.8, s * 14.4, 3.4, red); g.rect(s * 11.9, -1.8, s * 12.15, 3.4, red); g.line([[s * 1.6, -.35], [s * 14, -.35]], '#a97c10'); for (const x of [4.6, 8.2, 11.6]) g.line([[s * x, -1.8], [s * x, 2.4]], '#d99f16'); g.rect(s * 1.7, .2, s * 2.3, 2.6, '#2a2f34'); } g.text('115', 8.4, 1.0, 1.5, red); g.text('115', -8.4, 1.0, 1.5, red); }; m.proj('ali', 'y', -14.4, -1.8, 14.4, 3.4, wingTop, { d: 24 }); m.proj('alisotto', 'y', -14.4, -1.8, 14.4, 3.4, wingTop, { d: 24, flip: true });
    const st = [[-9.35, .22, 1.35, 1.85], [-9.0, .62, .95, 2.15], [-8.2, .98, .52, 2.45], [-7.45, 1.18, .28, 2.62], [-6.85, 1.27, .18, 3.36], [-5.6, 1.31, .06, 3.70], [-2.5, 1.31, 0, 3.76], [.4, 1.31, 0, 3.76], [.42, 1.31, .34, 3.76], [3.6, 1.18, .82, 3.72], [6.2, .86, 1.55, 3.66], [8.8, .46, 2.36, 3.56], [10.3, .16, 2.86, 3.40]];
    const ring = ([z, w, lo, hi]) => { const k = hi - lo; return [[-w * .62, hi, z], [w * .62, hi, z], [w * .94, hi - k * .16, z], [w, lo + k * .52, z], [w, lo + k * .2, z], [0, lo, z], [-w, lo + k * .2, z], [-w, lo + k * .52, z], [-w * .94, hi - k * .16, z]]; };
    m.part('corpo'); m.loft(st.map(ring), (i, j) => i === 3 && (j === 0 || j === 1 || j === 8) ? 'muso' : j === 4 || j === 5 ? 'rosso' : j === 0 ? 'giallo' : 'corpo' + (j < 5 ? 'R' : 'L'), { start: 'giallo', end: 'giallo' });
    m.both(s => m.loft([[-8.3, .02], [-7.4, .10], [.4, .12]].map(([z, w]) => { const y = curve([[-8.3, 1.0], [-7.4, .72], [.4, .74]], z), x = curve([[-8.3, .95], [-7.4, 1.18], [.4, 1.31]], z); return [[s * x, y + .06, z], [s * (x + w), y - .02, z], [s * x, y - .06, z]]; }), 'rosso', { end: 'rosso' }));   // spray rails
    // wing: one piece on top of the hull
    const foil = (x, y, z0, c, t, dy = 0) => [[x, y + t * .25, z0], [x, y + t * .95, z0 + c * .14], [x, y + t, z0 + c * .36], [x, y + t * .5 + dy, z0 + c], [x, y + t * .1, z0 + c * .5], [x, y, z0 + c * .1]];
    const wing = [[-14.3, 4.02, -2.25, 2.9, .22], [-14.0, 3.98, -2.42, 3.4, .36], [-5, 3.86, -2.45, 3.55, .56], [-1.4, 3.70, -2.45, 3.60, .62], [1.4, 3.70, -2.45, 3.60, .62], [5, 3.86, -2.45, 3.55, .56], [14.0, 3.98, -2.42, 3.4, .36], [14.3, 4.02, -2.25, 2.9, .22]]; m.loft(wing.map(w => foil(...w)), (i, j) => j < 3 ? 'ali' : 'alisotto', { start: 'rosso', end: 'rosso' });
    m.loft([[-3.0, .3, 3.6], [-2.3, .95, 4.0], [.8, .9, 4.0], [1.9, .2, 3.6]].map(([z, w, y]) => [[-w, 3.55, z], [-w * .8, y, z], [w * .8, y, z], [w, 3.55, z]]), 'giallo', { start: 'giallo', end: 'giallo' });
    m.both((s, side) => {
      // turboprop nacelles
      const x = s * 3.35; m.loft([[-5.35, .30, 4.12, 4.72], [-5.0, .46, 3.92, 4.92], [-3.6, .52, 3.78, 5.02], [-1.4, .50, 3.84, 4.96], [.6, .36, 4.0, 4.70], [1.7, .10, 4.12, 4.36]].map(([z, w, lo, hi]) => { const k = hi - lo; return [[x - w * .5, hi, z], [x + w * .5, hi, z], [x + w, hi - k * .3, z], [x + w, lo + k * .3, z], [x + w * .5, lo, z], [x - w * .5, lo, z], [x - w, lo + k * .3, z], [x - w, hi - k * .3, z]]; }), i => i === 2 ? 'giallo' : i === 0 ? 'scuro' : 'giallo', { start: 'scuro', end: 'giallo' });
      m.box(x - .22, 3.72, -5.15, x + .22, 3.98, -4.6, { all: 'giallo', f: 'nero' }); m.tube('z', [x + s * .5, 4.35, -3.1], [.13, .15], .7, 8, 'ferro', 'nero', { rot: { y: s * 16, at: [x + s * .5, 4.35, -3.1] } }); m.box(x - .54, 4.32, -4.5, x + .54, 4.52, -3.8, 'rosso');
      m.part('elica' + side, [x, 4.42, -5.55]); m.tube('z', [x, 4.42, -5.95], [.07, .27], .6, 10, 'rosso', 'rosso'); propeller(m, [x, 4.42, -5.55], 'z', 4, 1.98, .30, 'pale', 'punta', { pitch: .5 }); m.spin('z', s * 3.3); m.part('elica' + side + ':vetri', [x, 4.42, -5.55]); for (let i = 0; i < 16; i += 2) { const p = k => [x + 1.95 * Math.cos(k * Math.PI / 8), 4.42 + 1.95 * Math.sin(k * Math.PI / 8), -5.56]; m.quad([[x, 4.42, -5.56], p(i), p(i + 1), p(i + 2)], 'disco'); }
      m.part('corpo');
      // wing floats
      const f = s * 11.9; m.loft([[-2.9, .05, 1.95, 2.05], [-2.4, .30, 1.62, 2.22], [-1.2, .38, 1.52, 2.26], [.2, .28, 1.72, 2.20], [1.0, .05, 1.98, 2.08]].map(([z, w, lo, hi]) => [[f - w * .6, hi, z], [f + w * .6, hi, z], [f + w, lerp(lo, hi, .5), z], [f, lo, z], [f - w, lerp(lo, hi, .5), z]]), (i, j) => j > 1 && j < 4 ? 'rosso' : 'giallo', { start: 'rosso', end: 'rosso' }); m.loft([[2.2, -1.7, -.3], [4.0, -1.8, -.1]].map(([y, a, b]) => [[f, y, a], [f + .09, y, lerp(a, b, .4)], [f, y, b], [f - .09, y, lerp(a, b, .4)]]), 'giallo');
      m.box(s * 14.3 - .05, 4.05, -1.9, s * 14.3 + .08, 4.2, -1.5, s < 0 ? 'rosso' : 'azzurro'); for (const q of [4.8, 7.4, 10.0]) m.box(s * q - .06, 3.72, .3, s * q + .06, 3.95, 1.35, 'giallo');
      // tailplane and little fins
      m.loft([[.1, 6.35, 7.6, 2.5, .24], [5.3, 6.35, 7.95, 1.75, .16], [5.45, 6.37, 8.1, 1.4, .1]].map(([q, y, a, c, t]) => [[s * q, y, a], [s * q, y + t * .6, a + c * .35], [s * q, y, a + c], [s * q, y - t * .4, a + c * .35]]), i => i ? 'rosso' : 'giallo', { end: 'rosso' }); m.loft([[5.75, 8.0, 9.5], [7.0, 8.4, 9.6]].map(([y, a, b]) => [[s * 3.6, y, a], [s * 3.6 + .05, y, lerp(a, b, .4)], [s * 3.6, y, b], [s * 3.6 - .05, y, lerp(a, b, .4)]]), 'giallo', { start: 'rosso', end: 'rosso' });
      m.tube('x', [s * 1.34 - .1, 1.05, .9], .36, .22, 12, 'gomma', 'grigio'); m.box(s * .55 - .28, .12, -1.6, s * .55 + .28, .2, -.2, 'scuro');
    });
    m.loft([[3.45, 5.9, 10.25, .20], [4.3, 7.0, 10.3, .20], [6.4, 7.7, 10.4, .17], [8.8, 8.45, 10.5, .11], [9.0, 8.75, 10.4, .05]].map(([y, a, b, w]) => [[0, y, a], [w, y, lerp(a, b, .3)], [.02, y, b], [-w, y, lerp(a, b, .3)]]), (i, j) => 'corpo' + (j < 2 ? 'R' : 'L'), { end: 'rosso' });
    m.bar([0, 3.7, -4.6], [0, 4.3, -4.4], .05, 'scuro'); m.bar([0, 4.25, -4.4], [0, 8.6, 8.8], .025, 'scuro'); m.tube('y', [0, 9.0, 9.6], [.08, .05], .14, 8, 'rosso', 'rosso'); m.bar([.5, 2.2, -8.9], [.52, 2.25, -9.7], .03, 'cromo');
  }

  window.NapuliFleetKit = { curve, span, basics, railing, rail, hull, house, boat };
  const defs = { traghetto: [ferry, 1024, 8], mercantile: [cargo, 1024, 8], gozzo: [gozzo, 512, 36], motoscafo: [speedboat, 512, 36], elicottero_vvf: [helicopter, 1024, 32], canadair: [bomber, 1024, 32], autopompa: [engine, 512, 40] };
  return async (ids = Object.keys(defs), save = true) => { const r = []; for (const id of ids) { const [make, size, dense] = defs[id]; r.push(await build({ id, module: 'world', size, dense, make, liveries: { ['entity/mezzi/' + id]: {} } }, save)); } return r; };
})();
