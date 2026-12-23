// Street vehicles driven in the city: the small Italian hatchback and the scooter. Run inside Blockbench after mesh.js.
// The moving parts keep the names used by CityVehicleRenderer and MotorinoModel.
window.NapuliStreet = (() => {
  const { build, lerp, mix } = window.NapuliMesh;
  const curve = (pts, v) => { let i = 0; while (i + 2 < pts.length && v > pts[i + 1][0]) i++; const [a, b] = [pts[i], pts[i + 1]]; return lerp(a[1], b[1], Math.max(0, Math.min(1, (v - a[0]) / (b[0] - a[0])))); };
  const span = (a, b, n) => [...Array(n + 1)].map((_, i) => lerp(a, b, i / n));
  const common = m => m.mat('paint', p => p.paint, 2, 1).mat('roof', p => p.roof || p.paint, 2, 1.2).mat('plastic', '#25282c', 1, .5, { grain: .12 }).mat('dark', '#15171a', .6, .5)
    .mat('tyre', '#1d1f22', .5, .3, { grain: .1 }).mat('rim', '#aeb6bc', .4, .3).mat('chrome', '#cfd6da', .5, .3, { grain: .1 }).mat('steel', '#6d747b', .5, .4)
    .mat('tread', p => (g) => { g.fill('#212326', .08); for (let i = 0; i < 6; i++) g.rect(i / 12, 0, i / 12 + .035, .3, '#131416'); }, .5, .3)
    .mat('lamp', '#fff6d2', .3, .3, { grain: .03 }).mat('amber', '#f09a2c', .2, .2).mat('red', '#c32a26', .3, .3).mat('white', '#f1f2ee', .4, .4).mat('blue', '#2467d8', .3, .3)
    .mat('mirror', '#9fc0cf', .3, .2);

  // ------------------------------------------------------------------ car
  function car(m) {
    const F = -2.3, B = 2.25, AX = 1.45, WR = .35, arch = .435;
    common(m);
    m.mat('seat', () => g => { g.fill('#3c4652', .08); for (let i = 0; i < 4; i++) g.rect(.07 + i * .14, 0, .1 + i * .14, .7, '#323b46'); }, .6, .7).mat('trim', '#34383d', .8, .6).mat('liner', '#b9b6ab', 1.2, .8)
      .mat('glass', '#16242c8c', .5, .5, { glass: true }).mat('tint', '#0e161bd0', .5, .5, { glass: true })
      .mat('hub', () => g => { g.rect(0, 0, .7, .7, '#1b1d20'); g.oval(.35, .35, .335, .335, '#aab2b8'); g.oval(.35, .35, .30, .30, '#8c949a');
        for (let i = 0; i < 7; i++) { const a = i * 2 * Math.PI / 7, q = (r, d) => [.35 + r * Math.cos(a + d), .35 + r * Math.sin(a + d)]; g.poly([q(.14, -.32), q(.29, -.2), q(.29, .2), q(.14, .32)], '#24272a'); }
        g.oval(.35, .35, .1, .1, '#d3d9dd'); g.oval(.35, .35, .055, .055, '#7d868c'); }, .7, .7, { d: 46 })
      .mat('dials', () => g => { g.fill('#1a1c1f', .05); g.oval(.12, .1, .08, .08, '#e8e6d8'); g.oval(.3, .1, .06, .06, '#e8e6d8'); g.line([[.12, .1], [.17, .14]], '#c8322a'); g.line([[.3, .1], [.28, .14]], '#c8322a'); }, .4, .2, { d: 60 });

    // ---- drawings
    m.flanks('fianco', F, .24, B, 2.0, (g, p) => {
      g.fill(p.paint, .035, .16);
      if (p.band) for (const b of p.band) g.rect(b[0], b[1], b[2], b[3], b[4]);
      g.rect(F, .24, B, .40, '#25282c');
      g.rect(-1.0, .60, 1.05, .645, '#25282c');                                       // rubbing strip
      const seam = shadeOf(p.paint, .62), line = pts => g.line(pts, seam);
      line([[-.92, .40], [-.92, 1.08], [-.92, 1.6]]); line([[.255, .40], [.255, 1.9]]); line([[.26, .42], [.98, .42], [1.06, .72], [1.13, .86], [1.13, 1.9]]);
      line([[-2.0, .93], [-1.55, 1.02]]); line([[1.95, .5], [1.95, 1.05]]);
      g.rect(1.45, .80, 1.63, .97, shadeOf(p.paint, .8)); g.rect(1.47, .82, 1.61, .95, shadeOf(p.paint, .95));   // fuel flap
      g.rect(-1.28, .86, -1.18, .905, '#e8922c');                                      // side repeater
      g.rect(.20, 1.10, .36, 1.84, '#17191c');                                         // door pillars are black
      if (p.words) for (const w of p.words) g.text(...w);
      // tall tail lights climb the rear pillar
      g.poly([[1.92, 1.08], [2.25, 1.05], [2.25, 1.78], [1.99, 1.80]], '#b3201f'); g.poly([[1.96, 1.33], [2.25, 1.31], [2.25, 1.47], [1.98, 1.48]], '#efe9df'); g.poly([[1.955, 1.20], [2.25, 1.18], [2.25, 1.28], [1.965, 1.30]], '#ea9430');
      g.line([[1.92, 1.06], [1.98, 1.81]], '#6e1212');
      // the headlight wraps round the corner
      g.poly([[F, .72], [F, .93], [-1.80, .93], [-1.86, .78], [-2.02, .72]], '#dfe8ec'); g.poly([[F, .76], [F, .90], [-1.97, .90], [-2.02, .79]], '#9fb2bb'); g.rect(-1.93, .80, -1.87, .90, '#f0a23c'); g.line([[-2.3, .72], [-2.02, .72], [-1.86, .78], [-1.80, .93]], '#30353a');
    });
    m.proj('muso', 'z', -1.1, .24, 1.1, 1.16, (g, p) => {
      g.fill(p.paint, .035, .16); g.rect(-1.1, .24, 1.1, .37, '#25282c');
      if (p.nose) g.rect(-1.1, .60, 1.1, .70, p.nose);
      g.poly([[-.70, .40], [.70, .40], [.76, .60], [-.76, .60]], '#1b1d20'); for (const y of [.44, .49, .54]) g.line([[-.70, y], [.70, y]], '#3a3f44');
      g.poly([[-.60, .74], [.60, .74], [.66, .80], [-.66, .80]], '#1b1d20'); g.line([[-.64, .80], [.64, .80]], '#c9d0d4');
      for (const s of [-1, 1]) {
        g.poly([[s * .60, .70], [s * 1.1, .72], [s * 1.1, .95], [s * .74, .92], [s * .66, .83]], '#30353a'); g.poly([[s * .63, .72], [s * 1.1, .74], [s * 1.1, .93], [s * .75, .90], [s * .68, .82]], '#dfe8ec');
        g.oval(s * .84, .82, .085, .075, '#8ea3ad'); g.oval(s * .84, .82, .055, .05, '#f7fbff'); g.rect(s * .69, .76, s * .75, .80, '#f0a23c');
        g.poly([[s * .80, .44], [s * 1.02, .46], [s * 1.0, .56], [s * .82, .56]], '#1b1d20'); g.oval(s * .90, .505, .04, .04, '#dfe6da');
      }
    });
    m.proj('coda', 'z', -1.1, .24, 1.1, 2.0, (g, p) => {
      g.fill(p.paint, .035, .16); g.rect(-1.1, .24, 1.1, .50, '#25282c'); g.line([[-.78, .52], [-.78, 1.08], [-.70, 1.86], [.70, 1.86], [.78, 1.08], [.78, .52], [-.78, .52]], shadeOf(p.paint, .62));
      if (p.back) g.rect(-1.1, .60, 1.1, .70, p.back);
      g.rect(-.40, .92, .40, .97, '#c9d0d4'); g.rect(-.34, .70, .34, .90, '#1b1d20');
      for (const s of [-1, 1]) { g.poly([[s * .80, 1.05], [s * 1.1, 1.05], [s * 1.1, 1.82], [s * .72, 1.82]], '#b3201f'); g.poly([[s * .79, 1.31], [s * 1.1, 1.31], [s * 1.1, 1.47], [s * .77, 1.47]], '#efe9df'); g.poly([[s * .80, 1.18], [s * 1.1, 1.18], [s * 1.1, 1.28], [s * .795, 1.28]], '#ea9430'); g.rect(s * .74, .38, s * .94, .44, '#a32320'); }
      if (p.rear) for (const w of p.rear) g.text(...w);
    });
    m.mat('targa', () => g => { g.rect(0, 0, .52, .13, '#f3f4f0'); g.rect(0, 0, .05, .13, '#2251a6'); g.rect(.47, 0, .52, .13, '#2251a6'); g.text('NA 081VC', .26, .062, .058, '#22262a'); }, .52, .13, { d: 90 });

    // ---- body shape
    // plan outline of one half, nose centre to tail centre: [x, z, how much it faces the ends]
    const plan = k => {
      if (k <= 1) return [.80 * k, F + .08 * k * k, 1];
      if (k <= 2) { const a = (k - 1) * Math.PI / 2; return [.80 + .245 * Math.sin(a), -1.80 - .42 * Math.cos(a), Math.cos(a) ** 2]; }
      if (k <= 3) { const z = lerp(-1.80, 1.88, k - 2); return [1.045 + .02 * Math.cos(z * .75), z, 0]; }
      if (k <= 4) { const a = (k - 3) * Math.PI / 2; return [.86 + .188 * Math.cos(a), 1.88 + .30 * Math.sin(a), Math.sin(a) ** 2]; }
      return [.86 * (5 - k), 2.18 + .06 * (1 - (5 - k) ** 2), 1];
    };
    const kz = z => 2 + (z + 1.80) / 3.68, top = k => k <= 1 ? .93 : k <= 2 ? lerp(.93, .955, k - 1) : k <= 3 ? curve([[-1.8, .955], [-1.5, 1.035], [-.9, 1.06], [1.88, 1.10]], lerp(-1.80, 1.88, k - 2)) : 1.10;
    const inset = (k, y) => { const side = curve([[.24, .055], [.36, .02], [.5, .012], [.62, 0], [.8, .004], [.95, .03], [1.1, .055]], y), front = curve([[.24, .09], [.34, .01], [.58, 0], [.64, .045], [.80, .06], [.93, .15]], y), rear = curve([[.24, .07], [.34, 0], [.52, 0], [.56, .05], [1.1, .075]], y); return lerp(side, k < 2.5 ? front : rear, plan(k)[2]); };
    const skin = (s, k, y, out = 0) => { const [x, z, e] = plan(k), d = inset(k, y) - out, r = Math.sqrt(Math.max(0, 1 - e)); return [s * (x - d * r), y, z + d * Math.sqrt(e) * (k < 2.5 ? 1 : -1)]; };
    const low = z => { for (const c of [-AX, AX]) if (Math.abs(z - c) < arch) return WR + Math.sqrt(arch * arch - (z - c) ** 2); return .27; };
    const archZ = c => span(-1, 1, 8).map(t => c + arch * Math.sin(t * Math.PI / 2));
    const zs = [...new Set([-1.80, ...archZ(-AX).filter(z => z > -1.8), -.98, -.91, -.3, .24, .6, .98, ...archZ(AX).filter(z => z < 1.88), 1.88].map(z => +z.toFixed(4)))].sort((a, b) => a - b);
    const front = archZ(-AX).filter(z => z <= -1.8), rearz = archZ(AX).filter(z => z >= 1.88);
    const ks = [0, .35, .7, 1, 1.25, 1.5, 1.75, ...zs.map(kz), 3.25, 3.5, 3.75, 4, 4.35, 4.7, 5];
    const lowK = k => { const [x, z] = plan(k); return k > 1.4 && k < 3.6 ? low(z) : .27; };
    const rows = [0, .12, .32, .52, .72, .88, 1];
    m.both((s, side) => {
      for (let i = 0; i + 1 < ks.length; i++) {
        const [k0, k1] = [ks[i], ks[i + 1]], z0 = plan(k0)[1], z1 = plan(k1)[1], isDoor = k0 >= kz(-.915) && k1 <= kz(.245);
        const e = plan((k0 + k1) / 2)[2], pic = e > .55 ? (k0 < 2.5 ? 'muso' : 'coda') : 'fianco' + side;
        for (let r = 0; r + 1 < rows.length; r++) {
          m.part(isDoor && r > 0 ? 'door' + s : 'corpo', isDoor && r > 0 ? [s * 1.05, 0, -.91] : [0, 0, 0]);
          const y = (k, t) => lerp(lowK(k), top(k), t);
          m.quad([skin(s, k0, y(k0, rows[r + 1])), skin(s, k1, y(k1, rows[r + 1])), skin(s, k1, y(k1, rows[r])), skin(s, k0, y(k0, rows[r]))], pic, [0, .7, (z0 + z1) / 2 * .8]);
        }
        // inside of the doors and flanks
        if (k0 >= kz(-1.0) && k1 <= kz(1.5)) { m.part(isDoor ? 'door' + s : 'corpo', isDoor ? [s * 1.05, 0, -.91] : [0, 0, 0]); m.quad([skin(s, k0, top(k0), -.07), skin(s, k1, top(k1), -.07), skin(s, k1, .36, -.09), skin(s, k0, .36, -.09)], 'trim', [s * 3, .7, 0]); m.quad([skin(s, k0, top(k0), -.07), skin(s, k1, top(k1), -.07), skin(s, k1, top(k1)), skin(s, k0, top(k0))], 'plastic', [0, 0, 0]); }
      }
      m.part('corpo');
      // wheel arches: dark tunnel and a raised lip
      for (const c of [-AX, AX]) {
        const a = span(-.06, Math.PI + .06, 10), p = (r, x) => t => [s * x, WR + r * Math.sin(t), c + r * Math.cos(t)];
        m.loft([a.map(p(arch, 1.03)), a.map(p(arch, .66))], 'dark', { open: true, out: [s, 5, c] }); m.quad([[s * .66, .8, c - .45], [s * .66, .8, c + .45], [s * .66, .26, c + .45], [s * .66, .26, c - .45]], 'dark', [0, .5, c]);
        m.loft([a.map(p(arch - .012, 1.072)), a.map(p(arch + .055, 1.066))], 'plastic', { open: true, out: [0, .3, c] }); m.loft([a.map(p(arch - .012, 1.072)), a.map(p(arch - .012, 1.02))], 'plastic', { open: true, out: [s, 5, c] });
      }
      // greenhouse
      const zt = [-1.5, -1.36, -1.14, -.91, -.83, -.55, .17, .24, .33, 1.05, 1.13, 1.23, 1.70, 1.80, 1.98, 2.13], roofX = z => curve([[-.7, .80], [.1, .835], [1.2, .83], [1.98, .79]], z), roofY = z => curve([[-.70, 1.86], [.05, 1.905], [1.2, 1.90], [1.98, 1.845]], z);
      const upper = (z, q) => {
        const foot = z < 1.9 ? skin(s, kz(z), top(kz(z)), -.02) : [s * lerp(1.0, .93, (z - 1.9) / .23), 1.10, z]; let t;
        if (z < -.70) { const u = (z + 1.5) / .8; t = [s * lerp(1.0, .80, u), lerp(1.035, 1.86, u), z]; } else if (z > 1.98) { const u = (2.13 - z) / .15; t = [s * lerp(.93, .79, u), lerp(1.10, 1.845, u), z]; } else t = [s * roofX(z), roofY(z), z];
        return mix(foot, t, q).map((v, i) => i === 0 ? v + s * .03 * Math.sin(q * Math.PI) : v);
      };
      const qs = [0, .05, .45, .86, 1];
      for (let i = 0; i + 1 < zt.length; i++) for (let j = 0; j + 1 < qs.length; j++) {
        const pane = j > 0 && j < 3 && [1, 2, 4, 5, 8, 11].includes(i), door = i >= 3 && i <= 6;
        m.part((door ? 'door' + s : 'corpo') + (pane ? ':vetri' : ''), door ? [s * 1.05, 0, -.91] : [0, 0, 0]);
        const p = [upper(zt[i], qs[j + 1]), upper(zt[i + 1], qs[j + 1]), upper(zt[i + 1], qs[j]), upper(zt[i], qs[j])];
        m.quad(p, pane ? (i === 11 ? 'tint' : 'glass') : i === 0 ? 'paint' : i === 3 && j < 3 || i === 6 || i === 7 || j === 0 && i < 12 ? 'plastic' : 'fianco' + side, [0, 1.3, zt[i]]);
        if (!pane && i > 0) m.quad(p.map(c => [c[0] - s * .035, c[1], c[2]]), 'liner', [s * 4, 1.4, zt[i]]);
      }
      m.part('corpo');
      m.loft([[-.62, -.2], [-.1, .4], [.6, 1.1], [1.2, 1.75]].flatMap(([a, b], i) => i ? [b] : [a, b]).map(z => { const x = roofX(z) - .05, y = roofY(z) + .02; return [[s * (x - .035), y, z], [s * (x - .03), y + .05, z], [s * (x + .02), y + .05, z], [s * (x + .03), y - .01, z]]; }), 'plastic', { start: 'plastic', end: 'plastic' });
      // mirror, handle, wiper, lamp clusters
      m.part('door' + s, [s * 1.05, 0, -.91]);
      m.bar([s * .99, 1.12, -.80], [s * 1.10, 1.15, -.80], .06, 'plastic');
      m.loft([[-.90, .045, .05], [-.86, .07, .09], [-.76, .075, .095]].map(([z, w, h]) => [[-1, 1], [1, 1], [1, -1], [-1, -1]].map(([a, b]) => [s * (1.16 + a * w), 1.18 + b * h * .75, z])), 'plastic', { start: 'plastic', end: 'mirror' });
      m.box(s * 1.045 - .012, .885, -.02, s * 1.045 + .032, .925, .19, 'plastic'); m.part('corpo'); m.box(s * 1.045 - .012, .895, .80, s * 1.045 + .03, .935, 1.01, 'plastic');
      m.box(s * .60 - .1, .19, 2.0, s * .60 + .1, .3, 2.12, 'dark');
      // front seats and rear bench
      for (const [z, x, w] of [[-.36, .48, .25], [.85, .48, .42]]) seat(m, s * x, z, w);
      // lit lenses
      m.part('headlights'); const kk = [.90, 1.0, 1.15, 1.35], yy = [.76, .83, .90];
      for (let i = 0; i < 3; i++) for (let j = 0; j < 2; j++) m.quad([skin(s, kk[i], yy[j + 1], .012), skin(s, kk[i + 1], yy[j + 1], .012), skin(s, kk[i + 1], yy[j], .012), skin(s, kk[i], yy[j], .012)], 'lamp', [0, .8, 0]);
      const kr = [3.45, 3.7, 4], yr = [1.12, 1.17]; m.quad([[s * .82, 1.17, 2.225], [s * .95, 1.17, 2.16], [s * .95, 1.09, 2.17], [s * .82, 1.09, 2.23]], 'red', [0, 1, 0]);
    });
    m.part('corpo');
    const cowl = u => { const p = skin(Math.sign(u) || 1, kz(-1.5), top(kz(-1.5)), -.02); return [Math.abs(p[0]) * u, 1.035 + .055 * (1 - u * u), -1.5 - .09 * (1 - u * u)]; };
    const lip = u => { const k = Math.abs(u) * 2; return skin(Math.sign(u) || 1, k, top(k)); };
    const us = [-1, -.875, -.75, -.5, -.35, 0, .35, .5, .75, .875, 1], hood = (u, t) => { const p = mix(lip(u), cowl(u), t); p[1] += (.045 * Math.sin(Math.PI * Math.min(1, t * 1.15)) + (Math.abs(Math.abs(u) - .5) < .16 ? .012 : 0)) * (Math.abs(u) < 1 ? 1 : 0); return p; };
    m.grid(us, [0, .12, .4, .75, 1], (u, t) => hood(u, t), 'paint', [0, -9, -1.8]);
    m.tube('z', [0, .815, F - .012], [.062, .066], .05, 12, 'chrome', 'chrome'); m.tube('z', [0, .815, F - .016], .046, .01, 12, 'red', 'red');
    // windscreen, roof, tailgate
    const head = u => [.80 * u, 1.86 + .045 * (1 - u * u), -.70 - .07 * (1 - u * u)], screen = (u, t) => mix(cowl(u), head(u), t), wide = [-1, -.93, -.5, 0, .5, .93, 1];
    for (let i = 0; i < 6; i++) for (const [a, b] of [[0, .06], [.06, .5], [.5, .95], [.95, 1]]) { const pane = i > 0 && i < 5 && a > 0 && b < 1; m.part(pane ? 'corpo:vetri' : 'corpo'); m.quad([screen(wide[i], b), screen(wide[i + 1], b), screen(wide[i + 1], a), screen(wide[i], a)], pane ? 'glass' : a === 0 && i > 0 && i < 5 ? 'dark' : 'paint', [0, 1.2, 0]); }
    m.part('corpo');
    const roofX = z => curve([[-.7, .80], [.1, .835], [1.2, .83], [1.98, .79]], z), roofY = z => curve([[-.70, 1.86], [.05, 1.905], [1.2, 1.90], [1.98, 1.845]], z), roof = (u, z) => z <= -.69 ? head(u) : [roofX(z) * u, roofY(z) + .045 * (1 - u * u), z + (z > 1.9 ? .04 * (1 - u * u) : 0)];
    m.grid([-1, -.6, 0, .6, 1], [-.70, .05, .7, 1.3, 1.98], roof, 'roof', [0, 0, .5]); m.grid([-.97, 0, .97], [-.62, .6, 1.9], (u, z) => { const p = roof(u, z); return [p[0], p[1] - .05, p[2]]; }, 'liner', [0, 9, .5]);
    const tail = (u, t) => t > .5 ? mix([.93 * u, 1.47, 2.10 + .03 * (1 - u * u)], [.79 * u, 1.845 + .045 * (1 - u * u), 1.98 + .04 * (1 - u * u)], t * 2 - 1).map((v, i) => i === 0 ? v * (1 - .02 * Math.sin((t * 2 - 1) * Math.PI)) : v) : mix([.95 * u, 1.09, 2.15 + .02 * (1 - u * u)], [.93 * u, 1.47, 2.10 + .03 * (1 - u * u)], t * 2);
    for (const [i, a, b] of [[0, 0, .14], [1, .14, .5], [2, .5, .86], [3, .86, 1]]) for (const [j, u, v] of [[0, -1, -.80], [1, -.80, 0], [2, 0, .80], [3, .80, 1]]) { const pane = i % 3 && j % 3; m.part(pane ? 'corpo:vetri' : 'corpo'); m.quad([tail(u, b), tail(v, b), tail(v, a), tail(u, a)], pane ? 'tint' : i === 0 && j % 3 ? 'dark' : 'coda', [0, 1.4, 0]); }
    m.part('corpo');
    m.grid([-.95, 0, .95], [0, 1], (u, t) => t ? [u, 1.09, 2.15] : skin(Math.sign(u) || 1, u ? 4 - (Math.abs(u) - .86) / .19 : 5, 1.10), 'plastic', [0, 0, 2]);
    m.box(-.70, 1.86, 1.93, .70, 1.90, 2.12, 'paint'); m.box(-.28, 1.845, 2.10, .28, 1.875, 2.13, 'red');       // spoiler and third brake light
    m.bar([0, 1.93, 1.55], [0, 2.12, 1.85], .018, 'dark'); m.bar([.55, 1.12, 2.19], [.02, 1.22, 2.18], .022, 'dark');
    for (const x of [-.55, .12]) m.bar([x, 1.10, -1.55], [x + .55, 1.16, -1.44], .02, 'dark');
    m.box(-.26, .44, F - .025, .26, .57, F - .01, { all: 'dark', f: 'targa' }); m.box(-.26, .73, 2.245, .26, .86, 2.262, { all: 'dark', b: 'targa' });
    m.tube('z', [-.55, .24, 2.05], .035, .2, 8, 'steel', 'dark'); m.box(-.80, .22, -1.98, .80, .275, 2.0, 'dark'); m.box(-.93, .28, -1.0, .93, .31, 1.6, 'trim');
    // cabin
    m.loft([[-1.42, .86, 1.02], [-1.12, .92, 1.04], [-.96, .84, .98], [-.93, .60, .66]].map(([z, y0, y1], i) => [[-.95, i < 3 ? y1 : y1, z], [.95, y1, z], [.95, i < 3 ? .5 : .55, z - .05], [-.95, i < 3 ? .5 : .55, z - .05]]), 'trim', { start: 'trim', end: 'trim' });
    m.loft([-.72, -.24].map(x => [[x, 1.03, -1.12], [x, 1.13, -1.05], [x, 1.11, -.95], [x, .98, -.94]]), 'plastic', { start: 'plastic', end: 'plastic' }); m.quad([[-.68, 1.095, -.938], [-.28, 1.095, -.938], [-.28, .985, -.93], [-.68, .985, -.93]], 'dials', [0, 1, -2]);
    m.box(-.16, .70, -1.0, .16, .97, -.90, 'plastic'); m.box(-.12, .84, -.905, .12, .95, -.893, 'mirror'); m.box(-.10, .30, -.92, .10, .50, .30, 'trim'); m.bar([0, .5, -.55], [0, .68, -.50], .03, 'dark'); m.tube('y', [0, .67, -.50], .035, .05, 8, 'plastic', 'plastic'); m.bar([.03, .5, -.05], [.03, .58, -.28], .035, 'dark');
    m.quad([[-.1, 1.76, -.66], [.1, 1.76, -.66], [.1, 1.70, -.64], [-.1, 1.70, -.64]], 'mirror', [0, 1.7, -3]); m.box(-.11, 1.69, -.69, .11, 1.77, -.665, 'plastic');
    m.box(-.90, .98, 1.38, .90, 1.02, 2.08, 'trim');
    m.part('steering', [-.48, 1.0, -.80]); wheelRim(m, [-.48, 1.0, -.80], .185, .032); m.box(-.55, .96, -.83, -.41, 1.03, -.79, 'plastic'); m.bar([-.66, 1.0, -.80], [-.30, 1.0, -.80], .035, 'plastic'); m.bar([-.48, .84, -.80], [-.48, 1.0, -.80], .035, 'plastic');
    for (let i = 0; i < 4; i++) { const s = i % 2 ? 1 : -1, z = i < 2 ? -AX : AX; m.part('wheel' + i, [s * .935, WR, z]); m.wheel(WR, .215, s, { rim: .68, face: 'hub' }); }
    // roof equipment
    m.part('beacon'); m.box(-.62, 1.95, -.30, .62, 1.985, -.02, 'plastic'); m.box(-.14, 1.985, -.27, .14, 2.05, -.05, 'white');
    for (const s of [-1, 1]) { m.part('lamp' + s, [0, 0, 0], 'beacon'); m.loft([s * .15, s * .20, s * .56, s * .61].map((x, i) => { const k = i % 3 ? 1 : .75; return [[x, 1.985, -.16 - .14 * k], [x, 1.985 + .10 * k, -.16 - .10 * k], [x, 1.985 + .10 * k, -.16 + .10 * k], [x, 1.985, -.16 + .14 * k]]; }), 'blue', { start: 'blue', end: 'blue' }); }
    m.part('taxi'); m.mat('taxi', () => g => { g.fill('#f6efcf', .03); g.text('TAXI', .30, .085, .15, '#1b1d20'); }, .6, .17, { d: 64 }); m.loft([[-.33, .02], [-.30, 0], [.30, 0], [.33, .02]].map(([x, d]) => [[x, 1.945, -.24 + d], [x, 2.115 - d, -.20 + d], [x, 2.115 - d, -.12 - d], [x, 1.945, -.08 - d]]), (i, j) => i === 1 && j % 2 === 0 ? 'white' : 'white', { start: 'white', end: 'white' }); m.quad([[-.30, 2.113, -.205], [.30, 2.113, -.205], [.30, 1.947, -.245], [-.30, 1.947, -.245]], 'taxi', [0, 2, 0]); m.quad([[.30, 2.113, -.115], [-.30, 2.113, -.115], [-.30, 1.947, -.075], [.30, 1.947, -.075]], 'taxi', [0, 2, -.5]);
  }
  // ------------------------------------------------------------------ scooter
  // Seat, footboard and grips stay where riders already put their weight and hands.
  function scooter(m) {
    const FZ = -.90, RZ = .87, FR = .35, RR = .325;
    common(m);
    m.mat('sella', () => g => { g.fill('#26231f', .1); for (let i = 0; i < 6; i++) g.rect(i * .1, 0, i * .1 + .02, .4, '#1c1a17'); }, .6, .4).mat('tint', '#9fb6c266', .3, .3, { glass: true }).mat('engine', '#9aa1a6', .5, .4, { grain: .12 })
      .mat('hub', () => g => { g.rect(0, 0, .7, .7, '#17191b'); g.oval(.35, .35, .335, .335, '#b9c0c5'); g.oval(.35, .35, .29, .29, '#17191b');
        for (let i = 0; i < 6; i++) { const a = i * Math.PI / 3, q = (r, d) => [.35 + r * Math.cos(a + d), .35 + r * Math.sin(a + d)]; g.poly([q(.08, -.5), q(.31, -.11), q(.31, .11), q(.08, .5)], '#b9c0c5'); }
        g.oval(.35, .35, .12, .12, '#8b9399'); g.oval(.35, .35, .06, .06, '#4a5055'); }, .7, .7, { d: 46 })
      .mat('dials', () => g => { g.fill('#16181a', .05); g.oval(.15, .11, .09, .085, '#e9ebdf'); g.line([[.15, .11], [.20, .16]], '#c8322a'); g.rect(.09, .02, .21, .05, '#89b7a0'); }, .3, .22, { d: 64 })
      .mat('spring', () => g => { g.fill('#c23a2c', .05); for (let i = 0; i < 6; i++) g.rect(0, i * .05, .2, i * .05 + .022, '#2a2c2e'); }, .2, .3)
      .mat('targa', () => g => { g.rect(0, 0, .24, .22, '#f3f4f0'); g.rect(0, 0, .035, .22, '#2251a6'); g.text('NA', .135, .155, .07, '#22262a'); g.text('51926', .137, .065, .055, '#22262a'); }, .24, .22, { d: 90 });
    m.flanks('fianco', -.10, .40, 1.25, 1.22, (g, p) => {
      g.fill(p.paint, .035, .2); const dark = shadeOf(p.paint, .6);
      g.poly([[-.1, .4], [.30, .4], [.26, .66], [.0, .98], [-.1, .98]], '#2b2e31'); g.line([[.26, .64], [.6, .72], [1.18, .98]], dark);
      for (let i = 0; i < 4; i++) g.line([[.40 + i * .06, .76 + i * .012], [.44 + i * .06, .87 + i * .012]], '#26292c', .03);
      g.poly([[.95, .98], [1.25, .98], [1.25, 1.05], [.98, 1.05]], '#b3201f'); g.poly([[.84, .95], [.96, .96], [.98, 1.03], [.88, 1.02]], '#e8962e');
      if (p.word) g.text(p.word, .70, .905, .10, p.ink || '#e8ecea'); else g.text('125', .74, .90, .14, p.ink || '#e8ecea');
    }, { d: 40 });
    m.proj('scudo', 'z', -.36, .42, .36, 1.42, (g, p) => {
      g.fill(p.paint, .035, .18); const dark = shadeOf(p.paint, .62);
      if (p.band) g.rect(-.36, .84, .36, .90, p.band);
      g.poly([[-.055, 1.34], [.055, 1.34], [.03, .80], [0, .74], [-.03, .80]], '#1b1d1f'); g.line([[-.065, 1.36], [-.036, .80], [0, .72], [.036, .80], [.065, 1.36]], '#c8d0d4');
      for (let y = .86; y < 1.3; y += .06) g.line([[-.03, y], [.03, y]], '#4b5156');
      for (const s of [-1, 1]) { g.poly([[s * .14, 1.10], [s * .30, 1.17], [s * .31, 1.09], [s * .17, 1.05]], '#30353a'); g.poly([[s * .155, 1.095], [s * .29, 1.155], [s * .295, 1.10], [s * .175, 1.06]], '#e8962e'); g.line([[s * .07, 1.36], [s * .12, 1.0], [s * .08, .6]], dark); }
      g.oval(0, 1.30, .045, .045, '#c8d0d4'); g.oval(0, 1.30, .028, .028, '#2458a8');
    }, { d: 40 });
    m.proj('retro', 'z', -.36, .42, .36, 1.42, g => { g.fill('#2b2e31', .1); g.line([[-.17, 1.18], [.17, 1.18], [.17, .86], [-.17, .86], [-.17, 1.18]], '#1a1c1e'); g.oval(0, 1.24, .022, .022, '#c8d0d4'); g.rect(-.03, 1.06, .03, 1.09, '#101112'); }, { d: 32 });

    // front shield, two skins
    const sy = [[.44, .16, -.47], [.60, .235, -.60], [.80, .30, -.69], [1.02, .315, -.74], [1.22, .28, -.755], [1.40, .19, -.74]], us = [-1, -.72, -.38, -.12, .12, .38, .72, 1];
    const shield = (u, k, d = 0) => { const [y, w, z] = sy[k]; return [u * (w - d * .4), y, z + .19 * u * u + (Math.abs(u) < .2 ? -.025 : 0) + d]; };
    m.part('corpo'); m.grid(us, [0, 1, 2, 3, 4, 5], (u, k) => shield(u, k), 'scudo', [0, .9, 0]); m.grid(us, [0, 1, 2, 3, 4, 5], (u, k) => shield(u, k, .075), 'retro', [0, .9, -2]);
    m.both(s => m.grid([0, .075], [0, 1, 2, 3, 4, 5], (d, k) => shield(s, k, d), 'plastic', [0, .9, -.6])); m.grid(us, [0, .075], (u, d) => shield(u, 5, d), 'paint', [0, 0, -.7]);
    m.loft([[.62, .15], [.70, .19], [1.10, .20], [1.18, .16]].map(([y, w]) => [[-w, y, -.55], [w, y, -.55], [w * .9, y, -.44], [-w * .9, y, -.44]]), 'plastic', { start: 'plastic', end: 'plastic' });       // glove box
    m.bar([0, 1.0, -.46], [0, .95, -.40], .03, 'chrome');
    // footboard and belly
    m.loft([[-.56, .17, .36], [-.44, .25, .34], [.10, .25, .36], [.24, .18, .42]].map(([z, w, y]) => [[-w, .50, z], [w, .50, z], [w + .01, .45, z], [w * .72, y, z], [-w * .72, y, z], [-w - .01, .45, z]]), (i, j) => j === 0 ? 'plastic' : j === 1 || j === 5 ? 'paint' : 'plastic', { start: 'plastic', end: 'plastic' });
    for (let i = -2; i <= 2; i++) m.box(i * .088 - .026, .50, -.42, i * .088 + .026, .513, .05, 'dark');
    m.both(s => { m.box(s * .25 - .03, .43, .16, s * .25 + .06, .465, .23, 'steel'); });                     // passenger pegs
    // body under the saddle
    const ring = (z, w, lo, hi) => [[-w * .82, hi, z], [w * .82, hi, z], [w, lerp(lo, hi, .72), z], [w * .96, lerp(lo, hi, .38), z], [w * .62, lo, z], [-w * .62, lo, z], [-w * .96, lerp(lo, hi, .38), z], [-w, lerp(lo, hi, .72), z]];
    m.loft([ring(.02, .13, .47, 1.08), ring(.12, .185, .46, 1.10), ring(.34, .225, .50, 1.11), ring(.62, .235, .64, 1.12), ring(.92, .20, .80, 1.13), ring(1.10, .14, .90, 1.12), ring(1.19, .08, .96, 1.09)], (i, j) => j === 0 || j === 4 ? 'plastic' : 'fianco' + (j < 4 ? 'R' : 'L'), { start: 'plastic', end: 'red' });
    m.box(-.075, .965, 1.175, .075, 1.07, 1.215, 'red');
    // saddle, a step up for the passenger
    const pad = (z, w, lo, hi) => [[-w * .72, hi, z], [0, hi + .006, z], [w * .72, hi, z], [w, hi - .045, z], [w, lo, z], [-w, lo, z], [-w, hi - .045, z]];
    m.loft([pad(-.17, .09, 1.09, 1.12), pad(-.12, .15, 1.08, 1.18), pad(.10, .235, 1.085, 1.19), pad(.44, .255, 1.09, 1.19), pad(.52, .25, 1.10, 1.235), pad(.90, .215, 1.11, 1.235), pad(1.04, .14, 1.12, 1.20)], 'sella', { start: 'sella', end: 'sella' });
    m.both(s => m.bar([s * .245, 1.10, .1], [s * .25, 1.11, .55], .018, 'chrome'));
    const rail = [[-.20, 1.10, .80], [-.215, 1.17, 1.02], [-.13, 1.22, 1.22], [.13, 1.22, 1.22], [.215, 1.17, 1.02], [.20, 1.10, .80]]; for (let i = 0; i < 5; i++) m.bar(rail[i], rail[i + 1], .035, 'chrome', 6);
    // engine and transmission on the left, silencer on the right
    m.loft([[.16, .30, .46], [.24, .25, .50], [.70, .22, .46], [.96, .25, .41]].map(([z, y0, y1]) => [[-.30, y1 - .03, z], [-.27, y1, z], [-.12, y1, z], [-.12, y0, z], [-.27, y0, z], [-.30, y0 + .03, z]]), 'engine', { start: 'engine', end: 'engine' });
    m.tube('x', [-.325, .36, .36], .085, .03, 10, 'steel', 'steel'); m.tube('x', [-.325, .335, .82], .07, .03, 10, 'steel', 'steel'); m.box(-.11, .30, .20, .16, .58, .56, 'dark');
    m.bar([.13, .34, .30], [.24, .34, .52], .05, 'steel', 6); m.tube('z', [.245, .37, .50], [.045, .075], .08, 10, 'chrome'); m.tube('z', [.245, .37, .58], .075, .50, 10, 'steel', 'steel', { end: 'dark' }); m.box(.30, .335, .62, .325, .42, 1.0, 'chrome'); m.tube('z', [.245, .37, 1.08], .03, .05, 8, 'dark', 'dark');
    m.bar([-.20, .38, .90], [-.17, .86, .80], .03, 'chrome', 6); m.tube('y', [-.188, .50, .872], .045, .26, 8, 'spring', 'dark', { rot: { x: -12, at: [-.188, .62, .85] } }); m.bar([.20, .38, .90], [.17, .86, .80], .03, 'chrome', 6); m.tube('y', [.188, .50, .872], .045, .26, 8, 'spring', 'dark', { rot: { x: -12, at: [.188, .62, .85] } });
    // rear guard with plate
    const arc = (cz, cy, r, w, a0, a1, n, mat, k = .82) => { const at = a => [cz + r * Math.sin(a), cy + r * Math.cos(a)]; m.grid([-1, -.6, .6, 1], span(a0, a1, n), (u, a) => { const rr = at(a), d = Math.abs(u) === 1 ? .045 : 0; return [u * w, rr[1] - d * Math.cos(a), rr[0] - d * Math.sin(a)]; }, mat, [0, cy, cz]); };
    arc(RZ, RR, RR + .05, .085, -.5, 1.35, 6, 'plastic'); m.box(-.10, .62, 1.165, .10, .92, 1.185, 'dark', { x: 14, at: [0, .92, 1.17] }); m.box(-.12, .60, 1.19, .12, .80, 1.20, { all: 'dark', b: 'targa' }, { x: 14, at: [0, .92, 1.17] });
    m.both(s => m.box(s * .15 - .035, .86, 1.10, s * .15 + .035, .92, 1.17, 'amber'));
    m.bar([-.16, .33, .28], [-.22, .06, .12], .03, 'dark');
    // fork, guard, bars: all turn about the front axle
    m.part('bars', [0, 0, FZ]);
    m.both(s => { m.bar([s * .105, FR, FZ], [s * .10, .84, FZ + .13], .055, 'chrome', 6); m.bar([s * .105, FR - .05, FZ], [s * .105, .56, FZ + .05], .07, 'steel', 6); });
    m.bar([0, .80, FZ + .13], [0, 1.44, FZ + .22], .08, 'steel', 6); m.box(-.12, .79, FZ + .07, .12, .86, FZ + .18, 'steel');
    arc(FZ, FR, FR + .055, .10, -1.35, 1.25, 9, 'paint'); m.both(s => m.bar([s * .10, .60, FZ + .06], [s * .10, .73, FZ + .10], .03, 'paint'));
    m.tube('x', [-.105, FR + .0, FZ], .10, .012, 12, 'chrome', 'chrome'); m.box(-.13, FR + .02, FZ + .05, -.10, FR + .11, FZ + .12, 'red');
    m.loft([[-1.02, .10, 1.44, 1.60], [-.98, .165, 1.40, 1.655], [-.86, .20, 1.40, 1.68], [-.72, .17, 1.44, 1.66], [-.66, .11, 1.49, 1.62]].map(([z, w, y0, y1]) => [[-w * .6, y1, z], [w * .6, y1, z], [w, lerp(y0, y1, .62), z], [w * .8, y0 + .03, z], [w * .4, y0, z], [-w * .4, y0, z], [-w * .8, y0 + .03, z], [-w, lerp(y0, y1, .62), z]]), (i, j) => i > 1 && j > 2 && j < 6 ? 'plastic' : 'paint', { start: 'mirror', end: 'plastic' });
    m.tube('z', [0, 1.525, -1.035], [.10, .115], .05, 14, 'chrome', 'mirror', { flat: .74 });
    m.quad([[-.12, 1.692, -.82], [.12, 1.692, -.82], [.115, 1.665, -.70], [-.115, 1.665, -.70]], 'dials', [0, 1, -.76]);
    m.part('bars:vetri', [0, 0, FZ]); m.loft([[1.66, .15, -.93, 0], [1.80, .145, -.89, .01], [1.90, .10, -.86, .02]].map(([y, w, z]) => [[-w, y, z + .05], [-w * .5, y, z], [w * .5, y, z], [w, y, z + .05]]), 'tint', { open: true, out: [0, 1.7, 2] });
    m.part('bars');
    m.both(s => {
      m.bar([s * .14, 1.56, -.82], [s * .30, 1.585, -.80], .06, 'paint', 6); m.tube('x', [s * .29, 1.59, -.79], [.042, .038], s * .23, 8, 'plastic', 'dark'); m.tube('x', [s * .50, 1.59, -.79], .048, s * .03, 8, 'steel', 'steel');
      m.bar([s * .26, 1.585, -.86], [s * .47, 1.58, -.88], .022, 'chrome'); m.bar([s * .20, 1.62, -.80], [s * .29, 1.93, -.83], .022, 'dark', 6);
      m.loft([[-.86, .05, .03], [-.84, .10, .062], [-.80, .105, .065]].map(([z, w, h]) => [...Array(8)].map((_, i) => { const a = i * Math.PI / 4 + Math.PI / 8; return [s * .33 + w * Math.cos(a), 1.96 + h * Math.sin(a), z]; })), 'plastic', { start: 'plastic', end: 'mirror' });
    });
    m.part('headlight', [0, 0, FZ], 'bars'); m.tube('z', [0, 1.525, -1.045], .098, .012, 14, 'lamp', 'lamp', { flat: .74 });
    for (const [name, z, r, w] of [['front_wheel', FZ, FR, .115], ['rear_wheel', RZ, RR, .13]]) { m.part(name, [0, r, z]); m.wheel(r, w, 0, { rim: .74, n: 18 }); }
    // equipment
    m.part('beacon'); m.bar([0, 1.18, 1.18], [0, 1.72, 1.20], .03, 'steel', 6); m.tube('y', [0, 1.72, 1.20], [.07, .055], .11, 10, 'blue', 'blue');
    m.mat('borsa', () => g => { g.fill('#c33a2b', .05, .1); g.rect(0, .19, .78, .25, '#e9e4d6'); g.text('PIZZA', .39, .33, .13, '#f6f1e2'); g.text('A DOMICILIO', .39, .11, .062, '#f6f1e2'); }, .78, .44, { d: 64 });
    m.part('delivery_box'); m.box(-.42, 1.245, .70, .42, 1.29, 1.47, 'steel'); m.loft([[1.68, .012], [1.29, 0]].map(([y, d]) => [[-.41 - d, y, .71], [.41 + d, y, .71], [.41 + d, y, 1.46 + d], [-.41 - d, y, 1.46 + d]]), 'borsa'); m.quad([[-.40, 1.30, .72], [.40, 1.30, .72], [.40, 1.30, 1.45], [-.40, 1.30, 1.45]], 'dark', [0, 0, 1]);
    m.part('delivery_lid', [0, 1.68, .70]); m.loft([[1.68, .44, 0], [1.73, .45, 0], [1.79, .40, .05]].map(([y, w, d]) => [[-w, y, .69 + d], [w, y, .69 + d], [w, y, 1.50 - d], [-w, y, 1.50 - d]]), 'plastic', { start: 'dark', end: 'plastic' });
  }
  function wheelRim(m, c, r, t) { const n = 14, ring = (rr, z) => [...Array(n)].map((_, i) => [c[0] + rr * Math.cos(i * 2 * Math.PI / n), c[1] + rr * Math.sin(i * 2 * Math.PI / n), c[2] + z]); m.loft([ring(r, 0), ring(r + t / 2, t / 2), ring(r, t), ring(r - t / 2, t / 2), ring(r, 0)], 'plastic', { out: c }); }
  function seat(m, x, z, w) {
    // drawn at chair height, then lowered so that a tall hat still fits under the roof
    const first = m.cur.quads.length;
    m.part('corpo'); m.box(x - w * .8, .30, z - .22, x + w * .8, .55, z + .22, 'dark');
    m.loft([[-.30, .60, .66], [-.27, .56, .70], [.16, .54, .67], [.20, .56, .64]].map(([d, y0, y1]) => [[x - w, y1 - .02, z + d], [x - w * .8, y1, z + d], [x + w * .8, y1, z + d], [x + w, y1 - .02, z + d], [x + w, y0, z + d], [x - w, y0, z + d]]), 'seat', { start: 'seat', end: 'seat' });
    m.loft([[.60, .14, .27, 1], [.95, .20, .33, 1], [1.26, .26, .37, .92], [1.31, .28, .36, .8]].map(([y, d0, d1, k]) => [[x - w * k, y, z + d0 + .02], [x - w * k * .75, y, z + d0], [x + w * k * .75, y, z + d0], [x + w * k, y, z + d0 + .02], [x + w * k, y, z + d1], [x - w * k, y, z + d1]]), 'seat', { start: 'seat', end: 'seat' });
    for (const q of w > .3 ? [-.0] : [0]) { m.bar([x + q, 1.29, z + .32], [x + q, 1.40, z + .335], .04, 'steel'); m.loft([[1.37, .27, .38], [1.46, .27, .40], [1.55, .30, .39]].map(([y, d0, d1], i) => [[x - .13 + (i === 2 ? .03 : 0), y, z + d0], [x + .13 - (i === 2 ? .03 : 0), y, z + d0], [x + .13 - (i === 2 ? .03 : 0), y, z + d1], [x - .13 + (i === 2 ? .03 : 0), y, z + d1]]), 'seat', { start: 'seat', end: 'seat' }); }
    for (const q of m.cur.quads.slice(first)) q.p = q.p.map(([a, b, c]) => [a, Math.max(.28, b - .15), c]);
  }
  const shadeOf = (c, f) => window.NapuliMesh.shade(c, f);
  const V = 'entity/vehicles/';
  const carabinieri = { paint: '#16233f', roof: '#eef0ee', band: [[-2.3, .70, 2.25, .79, '#c3242a']], nose: null, words: [['CARABINIERI', .12, .885, .17, '#f4f5f2']], rear: [['CARABINIERI', 0, .62, .11, '#f4f5f2']] };
  const cars = { id: 'utilitaria', module: 'mobility', size: 256, dense: 32, make: car, liveries: {
    [V + 'car_blue']: { paint: '#2b5f94' }, [V + 'car_red']: { paint: '#b32a26' }, [V + 'car_cream']: { paint: '#e4dfcf' }, [V + 'car_green']: { paint: '#5d7c6b' },
    [V + 'police']: carabinieri, [V + 'taxi']: { paint: '#eeeeea', band: [[-.9, .74, 1.05, .79, '#1f5fae']], words: [['TAXI', -.33, .885, .16, '#1d2a3a'], ['COMUNE DI NAPOLI', .67, .70, .06, '#1d2a3a']] } } };
  const bikes = { id: 'motorino', module: 'mobility', size: 256, dense: 32, make: scooter, liveries: {
    [V + 'scooter']: { paint: '#2a8a80' }, [V + 'scooter_bianco']: { paint: '#e9e9e4', ink: '#2c3238' }, [V + 'scooter_rosso']: { paint: '#b52a24' }, [V + 'scooter_nero']: { paint: '#2c3036' },
    [V + 'scooter_cc']: { paint: '#16233f', band: '#c3242a', word: 'CARABINIERI', ink: '#f4f5f2' } } };
  return { cars, bikes, scooter: save => build(bikes, save), car: save => build(cars, save), curve, span, common, wheelRim };
})();
