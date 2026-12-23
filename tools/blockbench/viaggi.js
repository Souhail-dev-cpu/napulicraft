// Cruise ship, hydrofoil and airliner at real size. Run inside Blockbench after mesh.js and flotta.js.
// Metres, bow and nose towards -Z, origin at the waterline or under the tyres. Parts called "notte" are drawn at night only, "luci" always bright.
window.NapuliTrips = (() => {
  const { build, lerp, mix, rnd } = window.NapuliMesh, { span, basics, railing, rail, hull, boat } = window.NapuliFleetKit;

  // ------------------------------------------------------------------ cruise ship: 290 m, eight decks of balconies
  const DECK = 2.9, CAB = 11.6, B0 = 18, Z0 = -98, N = 19, Z1 = Z0 + N * CAB, H = 18, UP = 18 + 8 * DECK; // 41.2
  function liner(m) {
    basics(m, 8); railing(m, '#f2f4f2');
    m.mat('ponte', () => g => { g.fill('#b98a57', .06, 0); for (let x = 0; x < 12; x += .5) g.rect(x, 0, x + .06, 6, '#a2764a'); }, 12, 6, { d: 8 })
      .mat('campo', () => g => { g.fill('#2f6fa8', .03, 0); g.rect(.4, .4, 17.6, .55, '#f4f4f0'); g.rect(.4, 9.45, 17.6, 9.6, '#f4f4f0'); g.rect(.4, .4, .55, 9.6, '#f4f4f0'); g.rect(17.45, .4, 17.6, 9.6, '#f4f4f0'); g.rect(8.93, .4, 9.07, 9.6, '#f4f4f0'); g.oval(9, 5, 1.6, 1.6, '#e07a2a'); }, 18, 10, { d: 8 })
      .mat('piscina', () => g => { g.fill('#2aa7c9', .06, 0); for (let i = 0; i < 60; i++) g.speckle('#7fd6e6', 1, 0, 0, 12, 6); }, 12, 6, { d: 8 })
      .mat('lettini', () => g => { g.fill('#b98a57', .06, 0); for (let x = .4; x < 11.4; x += 1.5) for (let y = .3; y < 5; y += 2.6) { g.rect(x, y, x + .8, y + 2, '#f3f5f4'); g.rect(x, y + 1.5, x + .8, y + 2, Math.round(x * 2) % 3 ? '#2f79b8' : '#e8a13a'); } }, 12, 5.4, { d: 10 });
    const glass = '#22384a', frame = '#dfe4e4';
    for (let v = 0; v < 4; v++) {
      m.mat('cabine' + v, () => g => {
        g.fill('#eef1ef', .03, .02);
        for (let i = 0; i < 4; i++) {
          const x = i * 2.9 + .3, k = (i * 7 + v * 5) % 6; g.rect(x, .08, x + 2.3, 2.42, '#aeb8bd'); g.rect(x + .08, .14, x + 2.22, 2.34, glass); g.rect(x + .08, 1.9, x + 2.22, 2.34, '#35566d');
          if (k < 4) g.rect(x + .08, .14, x + (k < 2 ? .8 : .45), 2.34, ['#d8c8a4', '#c9d3d4', '#e6dcc3', '#b98f7a'][k]); if (k > 2) g.rect(x + 1.7, .14, x + 2.22, 2.34, '#ddd2b8');
          g.rect(x + 1.12, .08, x + 1.2, 2.42, frame); g.rect(x + 2.38, 1.55, x + 2.5, 1.8, '#fff0b8');
        }
      }, CAB, DECK, { d: 16 });
      m.mat('accese' + v, () => g => { for (let i = 0; i < 4; i++) { const x = i * 2.9 + .3, k = (i * 11 + v * 3) % 7; if (k > 3) continue; g.rect(x + .08, .14, x + 2.22, 2.34, ['#ffd98a', '#ffe7b0', '#ffc86a', '#cfe4ff'][k]); g.rect(x + 1.12, .08, x + 1.2, 2.42, '#a98a52'); if (k === 1) g.rect(x + .08, .14, x + .7, 2.34, '#e8b867'); } }, CAB, DECK, { d: 16 });
    }
    m.mat('salone', () => g => { g.fill('#e8ecea', .03, .02); for (let i = 0; i < 4; i++) { const x = i * 2.9 + .2; g.rect(x, .7, x + 2.5, 4.1, '#8d9aa1'); g.rect(x + .1, .8, x + 2.4, 4.0, glass); g.rect(x + .1, 3.1, x + 2.4, 4.0, '#3c627c'); g.rect(x + 1.2, .8, x + 1.28, 4, '#8d9aa1'); } }, CAB, 5, { d: 12 })
      .mat('salonenotte', () => g => { for (let i = 0; i < 4; i++) { const x = i * 2.9 + .2; g.rect(x + .1, .8, x + 2.4, 4.0, i % 3 ? '#ffd890' : '#ffe9bd'); g.rect(x + 1.2, .8, x + 1.28, 4, '#8a7347'); } }, CAB, 5, { d: 12 })
      .mat('vetrata', () => g => { g.fill('#24394a', .04, .1); for (let x = 0; x < 12; x += 1.5) g.rect(x, 0, x + .1, 3, '#dfe5e6'); g.rect(0, 0, 12, .3, '#eef1ef'); g.rect(0, 2.7, 12, 3, '#eef1ef'); g.rect(0, 1.9, 12, 2.6, '#3f6a86'); }, 12, 3, { d: 10 })
      .mat('vetratanotte', () => g => { g.rect(0, .35, 12, 2.6, '#ffdf9c'); for (let x = 0; x < 12; x += 1.5) g.rect(x, .35, x + .1, 2.6, '#8a7347'); }, 12, 3, { d: 10 })
      .mat('parapetto', '#9fc7d88c', 4, 1, { glass: true }).mat('lampade', () => g => { for (let x = .4; x < 12; x += 1.5) g.rect(x, 0, x + .24, .24, '#fff2c0'); }, 12, .24, { d: 16 })
      .mat('schermo', () => g => { g.rect(0, 0, 10, 6, '#0d2036'); g.oval(5, 3.4, 2.2, 2.2, '#f2b33d'); g.poly([[0, 0], [10, 0], [10, 1.6], [7.4, 1.2], [5.4, 3.1], [4.6, 2.7], [3.7, 3.2], [1.8, 1.2], [0, 1.5]], '#23527a'); }, 10, 6, { d: 12 });
    m.mat('tinta', p => p.c, 8, 6).mat('tintascura', p => p.d, 8, 6).mat('vivo', p => p.v, 6, 4);
    // hull: white with a sweep of colour at the bow and the name in big letters
    m.flanks('scafo', -145, -8.5, 145, 17.4, (g, p) => {
      g.fill('#f1f3f1', .02, .05); g.rect(-145, -8.5, 145, .3, '#7c2622'); g.rect(-145, .3, 145, .95, p.d);
      const wave = (a, c, w) => { const t = [], b = []; for (let z = -145; z <= -20; z += 2.5) { const k = (z + 145) / 125, y = a + 7.5 * Math.sin(k * 5.2 + a) * (1 - k); t.push([z, y + w * (1 - k)]); b.unshift([z, y]); } g.poly([...t, ...b], c); };
      wave(5.5, p.c, 5); wave(2.2, p.d, 3.4); wave(10.5, p.v, 2.2);
      for (const y of [4.2, 7.2, 10.2]) for (let z = -92; z < 136; z += 2.9) { if ((z + 92) % 40.6 < 2.9) { g.rect(z - .7, y - 1.1, z + .7, y + 1, '#d8dddb'); continue; } if (y < 7) { g.oval(z, y, .55, .55, '#93a0a5'); g.oval(z, y, .4, .4, glass); } else { g.rect(z - .75, y - .55, z + .75, y + .6, '#93a0a5'); g.rect(z - .62, y - .42, z + .62, y + .47, glass); g.rect(z - .62, y + .2, z + .62, y + .47, '#3d6078'); } }
      g.text(p.name, 34, 13.6, 2.7, p.d); g.text('PARTENOPE CROCIERE', 104, 13.4, 1.7, p.c);
      for (let z = -120; z < 140; z += 23.2) g.line([[z, 1.1], [z, 12.6]], '#e3e7e4'); g.rect(18.4, 1.6, 21.6, 4.6, '#c4ccce'); g.rect(-22, 1.6, -18.6, 4.6, '#c4ccce'); g.oval(-128, 9.5, 1, 1, '#4d565c');
    }, { d: 6 });
    m.proj('poppa', 'z', -18, -8.5, 18, 17.4, (g, p) => { g.fill('#f1f3f1', .02, .05); g.rect(-18, -8.5, 18, .3, '#7c2622'); g.rect(-18, .3, 18, .95, p.d); g.text(p.name, 0, 10.4, 2.0, p.d); g.text('NAPOLI', 0, 7.6, 1.5, p.c); for (let x = -14; x < 15; x += 4) { g.rect(x, 2.2, x + 2.4, 4.8, '#2a3740'); } }, { d: 7 });
    m.part('corpo'); const { railAt } = hull(m, { L: 290, W: 36, D: 13, keel: 8.5, flank: 'scafo', deck: 'ponte', transom: 'poppa', sheer: 4.2, rake: .9, full: .26, stern: .97, wall: .3 });
    // promenade with the saloons behind the boats
    const night = fn => { m.part('notte'); fn(); m.part('corpo'); };
    m.both(s => { for (let i = 0; i < N; i++) { const a = Z0 + i * CAB, q = (x, y0, y1) => [[s * x, y1, a], [s * x, y1, a + CAB], [s * x, y0, a + CAB], [s * x, y0, a]]; m.quad(q(14.2, 13, H), 'salone', [0, 15, a]); night(() => m.quad(q(14.26, 13, H), 'salonenotte', [0, 15, a])); } });
    m.box(-B0, H - .3, Z0 - .4, B0, H, Z1 + 2, 'bianco');
    m.both(s => { for (let i = 0; i < 9; i++) { const z = Z0 + 13 + i * 23.2; boat(m, s * 16.4, 13.5, z, 10.6, 3.4, 'arancio'); for (const d of [-3.4, 3.4]) { m.bar([s * 14.3, 17.4, z + d], [s * 17.4, 17.3, z + d], .3, 'bianco'); m.bar([s * 16.4, 17.3, z + d], [s * 16.4, 15.4, z + d], .1, 'ferro'); } } for (let z = Z0; z <= Z1; z += CAB) m.box(s * 17.7 - .2, 13, z - .2, s * 17.7 + .2, H - .3, z + .2, 'bianco'); });
    // eight decks of cabins, each with its balcony
    m.both(s => {
      for (let d = 0; d < 8; d++) {
        const y = H + d * DECK; m.box(s > 0 ? 16.4 : -B0, y + DECK - .28, Z0, s > 0 ? B0 : -16.4, y + DECK, Z1, { all: 'bianco', [s > 0 ? 'l' : 'r']: null });
        for (let i = 0; i < N; i++) {
          const a = Z0 + i * CAB, k = (i * 3 + d * 5 + (s > 0 ? 2 : 0)) % 4, q = (x, y0, y1) => [[s * x, y1, a], [s * x, y1, a + CAB], [s * x, y0, a + CAB], [s * x, y0, a]];
          m.quad(q(16.4, y, y + DECK), 'cabine' + k, [0, y, a]); night(() => m.quad(q(16.46, y, y + DECK), 'accese' + k, [0, y, a]));
          m.part('corpo:vetri'); m.quad(q(17.94, y, y + 1.08), 'parapetto', [0, y, a]); m.part('corpo');
          for (let c = 0; c < 2; c++) { const z = a + c * 5.8; for (const e of [-1, 1]) m.quad([[s * 16.4, y + DECK - .28, z + e * .05], [s * 17.9, y + DECK - .28, z + e * .05], [s * 17.9, y, z + e * .05], [s * 16.4, y, z + e * .05]], 'bianco', [s * 17, y + 1, z - e]); }
        }
      }
    });
    // stern: the same balconies looking back over the wake, one step in for every two decks
    for (let d = 0; d < 8; d++) { const y = H + d * DECK, z = Z1 + 6 - Math.floor(d / 2) * 1.1; m.box(-B0 + .3, y, Z1 - .2, B0 - .3, y + DECK, z - 1.5, { all: 'bianco', b: null }); for (let i = 0; i < 3; i++) { const x = -17.4 + i * CAB, q = o => [[x, y + DECK, z - 1.5 + o], [x + CAB, y + DECK, z - 1.5 + o], [x + CAB, y, z - 1.5 + o], [x, y, z - 1.5 + o]]; m.quad(q(0), 'cabine' + (i + d) % 4, [0, y, 0]); night(() => m.quad(q(.06), 'accese' + (i + d) % 4, [0, y, 0])); } m.box(-17.7, y - .28, z - 1.6, 17.7, y, z, 'bianco'); m.part('corpo:vetri'); m.quad([[-17.6, y + 1.05, z - .05], [17.6, y + 1.05, z - .05], [17.6, y, z - .05], [-17.6, y, z - .05]], 'parapetto', [0, y, 0]); m.part('corpo'); }
    m.box(-14.2, 13, Z1 - .2, 14.2, H - .3, Z1 + 3.5, { all: 'salone' });
    // front: rounded and leaning back, with the bridge and its wings
    const nose = (y, z, w = B0) => [[-w, y, Z0], [-w, y, z + 9], [-w * .82, y, z + 3.6], [-w * .45, y, z + .8], [0, y, z], [w * .45, y, z + .8], [w * .82, y, z + 3.6], [w, y, z + 9], [w, y, Z0]];
    for (let d = 0; d < 9; d++) { const y = d ? H + (d - 1) * DECK : 13, y1 = H + d * DECK, z = -119 + d * 1.5, r = [nose(y, z), nose(y + .55 * (y1 - y) + .5, z + .7), nose(y1, z + 1.2)]; m.loft([r[0], r[1]], d % 2 ? 'vetrata' : 'bianco', { open: true, out: [0, y + 1, Z0] }); m.loft([r[1], r[2]], 'bianco', { open: true, out: [0, y + 1, Z0] }); m.loft([nose(y1 - .25, z + .3, B0 + .3), nose(y1, z + .3, B0 + .3)], 'bianco', { open: true, out: [0, y1, Z0] }); if (d % 2) night(() => m.loft([nose(y, z - .06, B0 + .06), nose(y + .55 * (y1 - y) + .5, z + .64, B0 + .06)], 'vetratanotte', { open: true, out: [0, y + 1, Z0] })); }
    m.cap(nose(UP, -105.8), 'ponte', [0, 0, Z0]);
    m.loft([nose(35.6, -112.6, 20.6), nose(38.4, -113.6, 20.6)], 'vetrata', { open: true, out: [0, 37, Z0] }); m.cap(nose(38.4, -113.6, 20.6), 'bianco', [0, 0, Z0]); m.cap(nose(35.6, -112.6, 20.6), 'bianco', [0, 99, Z0]); m.box(-20.6, 35.6, -103.5, 20.6, 38.4, -98.4, 'bianco');
    // sun decks
    m.box(-B0, UP - .02, Z0, B0, UP + .1, Z1 - 1, { all: 'bianco', u: 'ponte' });
    const upper = (z0, z1, w, y, h, roof) => { for (let z = z0; z < z1 - .1; z += 12) { const e = Math.min(z1, z + 12); m.both(s => { m.quad([[s * w, y + h, z], [s * w, y + h, e], [s * w, y, e], [s * w, y, z]], 'vetrata', [0, y, z]); night(() => m.quad([[s * (w + .05), y + h, z], [s * (w + .05), y + h, e], [s * (w + .05), y, e], [s * (w + .05), y, z]], 'vetratanotte', [0, y, z])); }); } for (const [z, k] of [[z0, 1], [z1, -1]]) for (let x = -w; x < w; x += 12) { const e = Math.min(w, x + 12); m.quad([[x, y + h, z], [e, y + h, z], [e, y, z], [x, y, z]], 'vetrata', [0, y, z + k * 5]); } m.box(-w - .5, y + h, z0 - .5, w + .5, y + h + .3, z1 + .5, { all: 'bianco', u: roof || 'ponte' }); };
    upper(-96, -62, 15, UP + .1, 3.2); upper(-90, -68, 11, UP + 3.6, 3, 'bianco'); upper(38, 112, 14.5, UP + .1, 3.2); upper(46, 88, 11, UP + 3.6, 3, 'bianco');
    m.both(s => { for (let z = -60; z < 36; z += 12) { m.box(s > 0 ? 13.6 : -B0 + .2, UP + 3.0, z, s > 0 ? B0 - .2 : -13.6, UP + 3.3, z + 12, { all: 'bianco', u: 'ponte' }); m.box(s * 13.8 - .15, UP + .1, z - .15, s * 13.8 + .15, UP + 3, z + .15, 'bianco'); m.quad([[s * 10.2, UP + .16, z], [s * 10.2, UP + .16, z + 12], [s * 17.4, UP + .16, z + 12], [s * 17.4, UP + .16, z]], 'lettini', [0, 0, z]); } night(() => { for (let z = -96; z < 112; z += 12) m.quad([[s * (B0 + .06), UP + .05, z], [s * (B0 + .06), UP + .05, z + 12], [s * (B0 + .06), UP - .2, z + 12], [s * (B0 + .06), UP - .2, z]], 'lampade', [0, UP, z]); }); });
    for (const z of [-46, 4]) { m.box(-6.6, UP + .1, z - 9.6, 6.6, UP + .75, z + 9.6, { all: 'bianco', u: 'bianco' }); for (const d of [-9, -3, 3]) m.quad([[-6, UP + .78, z + d], [6, UP + .78, z + d], [6, UP + .78, z + d + 6], [-6, UP + .78, z + d + 6]], 'piscina', [0, 0, z]); }
    m.box(-5.4, UP + 5.8, -20.4, 5.4, UP + 12.4, -19.8, { all: 'scuro', b: 'schermo' }); m.both(s => m.box(s * 4.6 - .3, UP, -20.3, s * 4.6 + .3, UP + 6, -19.9, 'bianco'));
    // slides: two coloured tubes coming down in a spiral
    m.box(-1.2, UP, 26.6, 1.2, UP + 11, 29, 'bianco'); for (const [c, r, p, o] of [['vivo', 4.8, 0, 11], ['tinta', 6.6, 2.6, 9.6]]) { let last; for (let i = 0; i <= 26; i++) { const a = p + i * .42, q = [r * Math.cos(a), UP + o - i * (o - 1.2) / 26, 28 + r * .8 * Math.sin(a)]; if (last) m.bar(last, q, 1.1, c, 6); last = q; } }
    m.quad([[-9, UP + 6.95, 94], [9, UP + 6.95, 94], [9, UP + 6.95, 104], [-9, UP + 6.95, 104]].map(p => [p[0], UP + 3.44, p[2]]), 'campo', [0, 0, 99]);
    m.both(s => { rail(m, [[s * 14.6, UP + 3.4, 90], [s * 14.6, UP + 3.4, 112]], 3); rail(m, [[s * 17.8, UP + 3.3, -60], [s * 17.8, UP + 3.3, 36]], 1.1); rail(m, [[s * 17.9, UP + .1, -98], [s * 17.9, UP + .1, -60]], 1.1); rail(m, [[s * 17.9, UP + .1, 36], [s * 17.9, UP + .1, Z1 - 2]], 1.1); });
    // funnel with the siren's tail, leaning aft
    const fun = (y, w, a, b) => [[-w * .6, y, a], [w * .6, y, a], [w, y, a + 3], [w, y, b - 3], [w * .6, y, b], [-w * .6, y, b], [-w, y, b - 3], [-w, y, a + 3]]; const F = UP + 6.6;
    m.loft([fun(F, 7, 52, 80), fun(F + 5, 6.4, 54.5, 81), fun(F + 11, 5.4, 58, 83)], i => i ? 'tinta' : 'bianco'); m.loft([fun(F + 11, 5.6, 57.6, 83.4), fun(F + 13.2, 5.1, 59.6, 84.4)], 'tintascura', { end: 'scuro' }); m.both(s => { m.tube('y', [s * 2, F + 13.2, 68], .9, 2.2, 8, 'scuro', 'nero'); m.tube('y', [s * 2, F + 13.2, 75], .9, 2.2, 8, 'scuro', 'nero');
      const x = y => s * (lerp(6.4, 5.4, (y - F - 5) / 6) + .12), pl = pts => { for (let i = 1; i + 1 < pts.length; i++) m.quad([pts[0], pts[i], pts[i + 1], pts[i + 1]].map(([z, y]) => [x(y), y, z]), 'bianco', [0, F + 7, 70]); }; pl([[69.6, F + 5.4], [68.4, F + 7.6], [70, F + 8.6], [71.6, F + 7.6]]); pl([[70, F + 8.2], [65.4, F + 9.6], [64.6, F + 10.9], [68.6, F + 10.6]]); pl([[70, F + 8.2], [74.6, F + 9.6], [75.4, F + 10.9], [71.4, F + 10.6]]); });
    // mast, radars, domes
    m.loft([[UP + 6.9, 2.2], [UP + 14, 1.1], [UP + 20, .5]].map(([y, w]) => [[-w, y, -80 - w], [w, y, -80 - w], [w, y, -80 + w * 1.6], [-w, y, -80 + w * 1.6]]), 'bianco', { end: 'bianco' }); m.box(-6, UP + 13, -80.4, 6, UP + 13.4, -79.6, 'bianco'); m.part('radar', [0, UP + 15.2, -82]); m.box(-3, UP + 15, -82.2, 3, UP + 15.7, -81.8, 'bianco'); m.spin('y', .4); m.part('corpo');
    for (const [x, z, r] of [[-8, -76, 2.1], [8, -76, 2.1], [-9, 98, 1.8], [9, 84, 1.8]]) { const y = z < 0 ? UP + 6.9 : UP + 6.9; const zz = z > 88 ? 86 : z; m.loft([[0, .5], [.5, .9], [1, 1], [1.5, .8], [1.9, .3]].map(([t, k]) => [...Array(10)].map((_, i) => [x + r * k * Math.cos(i * Math.PI / 5), y + t * r, zz + r * k * Math.sin(i * Math.PI / 5)])), 'bianco', { end: 'bianco' }); }
    // foredeck: helipad ring, winches, anchors
    m.both(s => { m.tube('x', [s * 5 - 1, 14.6, -126], 1, 2, 10, 'grigio', 'ferro'); m.box(s * 5 - 1.4, 13, -127.2, s * 5 + 1.4, 13.7, -124.8, 'ferro'); for (const z of [-131, -121]) m.tube('y', [s * (z < -130 ? 5 : 10), 13, z], .35, 1.1, 8, 'nero', 'nero'); }); m.bar([0, 13, -138], [0, 23, -139], .35, 'bianco', 6);
    m.bar([0, 13, 143.5], [0, 20, 144.5], .2, 'bianco'); for (const [i, c] of ['verde', 'bianco', 'rosso'].entries()) m.box(-.04, 17.2, 144.2 + i * 1.1, .04, 19.6, 145.3 + i * 1.1, c);
    m.box(-8, 13.05, 128, 8, 13.6, 139, 'bianco'); for (const x of [-7, 1]) m.quad([[x, 13.64, 129], [x + 6, 13.64, 129], [x + 6, 13.64, 138], [x, 13.64, 138]], 'piscina', [0, 0, 133]);
    rail(m, [[-17, 13, 124], [-17, 13, 143.6], [17, 13, 143.6], [17, 13, 124]], 1.1);
    m.part('luci'); m.box(-20.75, 37, -106, -20.6, 37.5, -105.5, 'rosso'); m.box(20.6, 37, -106, 20.75, 37.5, -105.5, 'verde'); m.tube('y', [0, UP + 20, -80], .35, .6, 6, 'luce', 'luce');
    // gangways, one a side: only the one towards the quay is drawn, and only alongside
    m.both((s, side) => { m.part('passerella' + side); const a = [s * 17.6, 2.3, 20], b = [s * 24.6, 1.95, 20]; m.quad([[a[0], a[1], 18.8], [b[0], b[1], 18.8], [b[0], b[1], 21.2], [a[0], a[1], 21.2]], 'ferro', [0, -9, 20]); m.quad([[a[0], a[1] - .25, 18.8], [b[0], b[1] - .12, 18.8], [b[0], b[1] - .12, 21.2], [a[0], a[1] - .25, 21.2]], 'grigio', [0, 9, 20]); for (const z of [18.85, 21.15]) { for (const k of [0, .25, .5, .75, 1]) m.bar(mix([a[0], a[1], z], [b[0], b[1], z], k), mix([a[0], a[1] + 2.6, z], [b[0], b[1] + 2.6, z], k), .07, 'cromo'); m.bar([a[0], a[1] + 1.05, z], [b[0], b[1] + 1.05, z], .06, 'cromo'); } m.loft([[a[0], a[1]], [b[0] + s * .6, b[1]]].map(([x, y]) => [[x, y + 2.5, 18.5], [x, y + 3.05, 20], [x, y + 2.5, 21.5]]), 'tinta', { open: true, out: [s * 21, -9, 20] }); });
  }

  // ------------------------------------------------------------------ hydrofoil: 34 m, runs on its wings
  function foil(m) {
    basics(m, 20); railing(m); const glass = '#1d3242';
    m.flanks('fianco', -17, -1.4, 17, 5.2, g => {
      g.fill('#f0f2f0', .03, .06); g.rect(-17, -1.4, 17, .1, '#16365f'); g.poly([[-17, .1], [17, .1], [17, 1.0], [-6, 1.0], [-17, 1.6]], '#1f5aa0'); g.poly([[-17, 1.75], [-6, 1.15], [17, 1.15], [17, 1.35], [-6, 1.35], [-17, 1.95]], '#e8a13a');
      for (let z = -7.6; z < 11; z += 1.7) { if (Math.abs(z - 2.6) < .5) continue; g.rect(z, 2.55, z + 1.4, 3.55, '#9aa6ab'); g.rect(z + .08, 2.63, z + 1.32, 3.47, glass); g.rect(z + .08, 3.2, z + 1.32, 3.47, '#40657c'); }
      g.rect(11.8, 1.6, 12.8, 3.7, '#c9d0d0'); g.rect(11.9, 1.7, 12.7, 3.6, '#dfe4e2'); g.text('GOLFO JET', 5.4, 2.0, .62, '#1f5aa0'); for (let z = -15; z < 16; z += 2.6) g.oval(z, .75, .16, .16, '#d9dfe2');
    }, { d: 20 });
    m.mat('ponte', '#7f8c91', 6, 4).mat('vetro', '#1a2d3a', 3, 1.4).mat('vetronotte', '#ffdf9c', 2, 1);
    const st = [[-17, .1, 1.5, 2.6], [-15.4, .9, .7, 2.65], [-12.5, 2.0, -.2, 2.6], [-8, 2.9, -.9, 2.5], [-2, 3.3, -1.2, 2.4], [8, 3.4, -1.2, 2.4], [16.6, 3.2, -1.0, 2.4]];
    const ring = ([z, w, lo, hi]) => [[-w, hi, z], [w, hi, z], [w * .96, lerp(lo, hi, .55), z], [w * .72, lerp(lo, hi, .2), z], [0, lo, z], [-w * .72, lerp(lo, hi, .2), z], [-w * .96, lerp(lo, hi, .55), z]];
    m.part('corpo'); m.loft(st.map(ring), (i, j) => j === 0 ? 'ponte' : j < 4 ? 'fiancoR' : 'fiancoL', { end: 'bianco', start: 'bianco' });
    const cab = (z, w, hi, k = .5) => [[-w, 2.4, z], [-w, hi - k, z], [-w + k, hi, z], [w - k, hi, z], [w, hi - k, z], [w, 2.4, z]];
    m.loft([cab(-9.6, 2.1, 2.7, .1), cab(-8.2, 2.7, 3.6), cab(-7.4, 2.95, 4.1), cab(13, 2.95, 4.1), cab(13.6, 2.8, 3.8)], (i, j) => i < 2 ? (j === 2 ? 'vetro' : 'bianco') : j === 0 ? 'fiancoL' : j === 4 ? 'fiancoR' : 'bianco', { open: true, end: 'bianco' });
    // wheelhouse on top, forward
    const top = (z, w, y) => [[-w, 4.05, z], [-w * .86, y, z], [w * .86, y, z], [w, 4.05, z]]; m.loft([top(-6.6, 1.7, 4.2), top(-5.5, 1.75, 5.6), top(-1.6, 1.75, 5.7), top(-.9, 1.6, 5.2)], (i, j) => i === 0 && j === 1 || i === 1 && j !== 1 ? 'vetro' : 'bianco', { open: true, end: 'bianco' });
    m.box(-1.5, 5.68, -5.4, 1.5, 5.8, -1.4, 'azzurro'); m.bar([0, 5.7, -2.2], [0, 8.4, -1.9], .12, 'bianco', 6); m.part('radar', [0, 7.4, -2.3]); m.box(-.8, 7.3, -2.4, .8, 7.5, -2.2, 'bianco'); m.spin('y', .6); m.part('corpo');
    m.both(s => { rail(m, [[s * 2.7, 4.1, 0], [s * 2.7, 4.1, 12.6]], .9); rail(m, [[s * .5, 2.6, -16], [s * 1.8, 2.6, -13], [s * 2.5, 2.55, -10]], .9); m.tube('z', [s * 2.9, 3.0, 13.6], .28, 1.2, 8, 'grigio', 'nero'); m.tube('y', [s * 1.6, 4.1, 9], .5, .5, 8, 'bianco', 'bianco');
      // the wings that lift it, and their legs
      for (const [z, w, y] of [[-10.6, 4.2, -2.6], [9.6, 4.0, -2.7]]) { m.quad([[0, y - .5, z], [s * w, y + 1.9, z + .2], [s * w, y + 1.9, z + 1.3], [0, y - .5, z + 1.3]], 'grigio', [0, 9, z]); m.quad([[0, y - .42, z], [s * w, y + 1.98, z + .2], [s * w, y + 1.98, z + 1.3], [0, y - .42, z + 1.3]], 'grigio', [0, -9, z]); m.bar([s * 1.7, 1.3, z + .6], [s * 1.7, y + .5, z + .6], .3, 'grigio'); } });
    m.part('notte'); m.both(s => { for (let z = -7.6; z < 11; z += 1.7) if (Math.abs(z - 2.6) >= .5) m.quad([[s * 2.99, 3.47, z + .08], [s * 2.99, 3.47, z + 1.32], [s * 2.99, 2.63, z + 1.32], [s * 2.99, 2.63, z + .08]], 'vetronotte', [0, 3, z]); }); m.part('luci'); m.box(-1.9, 4.9, -5.2, -1.76, 5.1, -4.9, 'rosso'); m.box(1.76, 4.9, -5.2, 1.9, 5.1, -4.9, 'verde'); m.box(-.1, 8.4, -2.0, .1, 8.6, -1.8, 'luce');
  }

  // ------------------------------------------------------------------ airliner, single aisle: 37.6 m long, 35.8 m wide
  function jet(m) {
    basics(m, 26); const glass = '#17222b', CY = 3.75, R = 1.98;
    m.mat('bruno', '#3b4248', 2, 1).mat('gommato', '#1d1f22', .8, .5).mat('ventola', () => g => { g.rect(0, 0, 2, 2, '#23282d'); for (let i = 0; i < 18; i++) { const a = i * Math.PI / 9; g.line([[1 + .22 * Math.cos(a), 1 + .22 * Math.sin(a)], [1 + .96 * Math.cos(a + .3), 1 + .96 * Math.sin(a + .3)]], i % 2 ? '#7d878e' : '#596269', .08); } g.oval(1, 1, .24, .24, '#aab2b8'); g.poly([[1, 1], [1.2, 1.05], [1.05, 1.2]], '#f2f4f2'); }, 2, 2, { d: 32 });
    m.mat('coda', p => p.c, 2, 2).mat('codascura', p => p.d, 2, 2).mat('motore', p => p.n, 3, 1.4).mat('alasu', () => g => { g.fill('#c3cacd', .03, .03); for (const y of [.5, 3.4]) g.rect(0, y, 18, y + .05, '#a3abae'); for (let x = 2; x < 18; x += 3) g.rect(x, 0, x + .05, 4, '#aeb6b9'); }, 18, 4, { d: 14 });
    m.flanks('corpo', -18.8, 1.4, 18.8, 6.2, (g, p) => {
      g.fill('#f3f5f4', .02, .05); g.rect(-18.8, 1.4, 18.8, 2.45, p.belly);
      g.poly([[9, 1.4], [18.8, 1.4], [18.8, 6.2], [14.4, 6.2]], p.c); g.poly([[7.6, 1.4], [9, 1.4], [14.4, 6.2], [13.4, 6.2]], p.v); g.poly([[6.7, 1.4], [7.3, 1.4], [13.1, 6.2], [12.6, 6.2]], p.d);
      for (let z = -13.4; z < 12.6; z += .79) { if (Math.abs(z - 1.2) < .3) continue; g.rect(z, 3.95, z + .3, 4.4, '#8fa0a8'); g.rect(z + .04, 4.0, z + .26, 4.36, glass); }
      const door = (z, w, y0, y1) => { g.line([[z, y0], [z, y1], [z + w, y1], [z + w, y0], [z, y0]], '#a9b3b6'); g.rect(z + w * .4, y1 - .5, z + w * .6, y1 - .25, glass); }; door(-14.7, .85, 3.0, 5.0); door(12.8, .8, 3.0, 5.0); door(-1.3, .55, 3.5, 4.8); door(.35, .55, 3.5, 4.8); g.line([[-9, 2.5], [-9, 3.4], [-7.2, 3.4], [-7.2, 2.5]], '#b4bdbf');
      g.poly([[-17.55, 4.35], [-16.7, 4.42], [-16.5, 5.0], [-16.95, 5.05]], glass); g.poly([[-16.6, 4.42], [-15.95, 4.45], [-15.95, 5.0], [-16.4, 5.0]], glass); g.text(p.name, -6.2, 5.05, .95, p.d); g.text(p.reg, 10.4, 3.4, .34, '#3a444a');
      g.rect(-18.8, 2.45, 7.5, 2.52, p.c);
    }, { d: 26 });
    m.flanks('deriva', 9.5, 5, 19.6, 12, (g, p) => { g.fill(p.c, .03, .1); g.poly([[9.5, 5], [14, 5], [19.6, 10.4], [19.6, 12], [16.5, 12]], p.v); g.poly([[9.5, 5], [12.4, 5], [18.6, 12], [16.1, 12]], p.c); g.oval(16.2, 8.3, 1.25, 1.25, '#f6f7f4'); const k = p.k; if (k === 'v') { g.poly([[15.1, 7.7], [15.9, 8.9], [16.2, 8.65], [16.5, 9.0], [17.3, 7.7]], p.d); g.oval(16.3, 9.15, .22, .18, p.v); } else if (k === 'p') { g.poly([[15.2, 8.5], [16, 7.7], [17.2, 8.5], [17.2, 8.75], [16, 8.05], [15.2, 8.75]], p.d); g.poly([[15.2, 8.95], [16, 8.15], [17.2, 8.95], [17.2, 9.2], [16, 8.5], [15.2, 9.2]], p.c); } else { g.oval(16.2, 8.3, .8, .8, p.v); g.oval(16.5, 8.5, .62, .62, '#f6f7f4'); } g.line([[18.2, 5.6], [18.9, 11.8]], '#00000030'); }, { d: 22 });
    m.proj('musetto', 'z', -2, 1.6, 2, 6, (g, p) => { g.fill('#f3f5f4', .02, .05); g.rect(-2, 1.6, 2, 2.45, p.belly); for (const s of [-1, 1]) g.poly([[s * .06, 4.42], [s * .06, 5.0], [s * .78, 4.98], [s * .98, 4.40]], glass); }, { flip: true, d: 26 });
    const n = 14, st = [[-18.8, .06, 3.05], [-18.5, .52, 3.15], [-17.8, 1.02, 3.32], [-16.9, 1.42, 3.5], [-15.6, 1.78, 3.68], [-14, 1.96, 3.75], [-12, R, CY], [9, R, CY], [12, 1.78, 3.93], [15, 1.24, 4.32], [17.6, .62, 4.72], [18.8, .26, 4.9]];
    const ring = ([z, r, y]) => [...Array(n)].map((_, i) => { const a = Math.PI / 2 - (i + .5) * 2 * Math.PI / n; return [r * Math.cos(a), y + r * 1.03 * Math.sin(a), z]; });
    m.part('corpo'); m.loft(st.map(ring), (i, j, p) => { const x = (p[0][0] + p[1][0]) / 2; if (i < 4 && Math.abs(x) < .75 && p[0][1] > 3.4) return 'musetto'; return j < 1 || j > 12 ? (i > 7 ? 'coda' : 'bianco') : 'corpo' + (x > 0 ? 'R' : 'L'); }, { end: 'scuro' });
    m.loft([[-5.6, .5, 1.9, 2.3], [-3.6, 1.9, 1.62, 2.9], [3.4, 1.9, 1.62, 2.9], [6.2, .5, 1.9, 2.3]].map(([z, w, lo, hi]) => [[-w, hi, z], [w, hi, z], [w * .8, lo, z], [-w * .8, lo, z]]), 'bruno', { start: 'bruno', end: 'bruno' });
    m.both((s, side) => {
      // wing, swept and with a little sharklet
      const w = [[1.4, 2.35, -5.2, 7.4, .62], [6.2, 2.72, -2.3, 4.5, .44], [16.6, 3.5, 3.4, 1.7, .16]], f = ([x, y, z, c, t]) => [[s * x, y + t * .3, z], [s * x, y + t, z + c * .28], [s * x, y + t * .75, z + c * .65], [s * x, y + t * .3, z + c], [s * x, y, z + c * .5]];
      m.loft(w.map(f), (i, j) => j < 3 ? 'alasu' : 'bruno', { end: 'coda' }); m.loft([[16.6, 3.55, 3.4, 1.7], [17.5, 4.1, 4.3, 1.25], [17.9, 5.6, 5.3, .6]].map(([x, y, z, c]) => [[s * x, y, z], [s * (x + .05), y + .04, z + c * .5], [s * x, y, z + c], [s * (x - .05), y - .04, z + c * .5]]), 'coda', { end: 'coda' });
      for (const [x, z] of [[4.2, 3.2], [8.4, 2.9], [11.8, 3.6]]) m.loft([[z - 1.4, .02], [z - .4, .16], [z + .7, .02]].map(([q, r]) => { const y = 2.6 + (x - 6) * .075; return [[s * x - r, y, q], [s * x, y + r, q], [s * x + r, y, q], [s * x, y - r * 1.6, q]]; }), 'bianco');
      // engine
      const ex = s * 5.75, ey = 1.95, c = (z, r) => [...Array(12)].map((_, i) => [ex + r * Math.cos(i * Math.PI / 6), ey + r * Math.sin(i * Math.PI / 6), z]);
      m.loft([c(-6.4, 1.0), c(-6.1, 1.14), c(-4.6, 1.2), c(-3, 1.06), c(-2.2, .86)], i => i ? 'motore' : 'cromo'); m.loft([c(-6.4, 1.0), c(-5.7, .92)], 'scuro', { out: [ex + 0, ey, -99] }); m.loft([c(-2.3, .6), c(-1.2, .34)], 'ferro', { end: 'scuro' }); m.cap(c(-2.24, .86), 'scuro', [ex, ey, -9]);
      m.loft([[ey + 1.05, -4.9, 3.2], [2.75, -3.4, 3.4]].map(([y, z, l]) => [[ex, y, z], [ex + .16, y, z + l * .4], [ex, y, z + l], [ex - .16, y, z + l * .4]]), 'bianco');
      m.part('ventola' + side, [ex, ey, -5.8]); for (let q = 0; q < 12; q += 2) { const a = c(-5.8, .95), mt = m.mats.ventola.r, uv = p => [mt.x + mt.w / 2 * (1 + (p[0] - ex) / 1), mt.y + mt.h / 2 * (1 - (p[1] - ey) / 1)], pts = [[ex, ey, -5.8], a[(q + 2) % 12], a[q + 1], a[q]]; m.cur.quads.push({ p: pts, uv: pts.map(uv) }); } m.spin('z', 5); m.part('corpo');
      // tailplane
      m.loft([[.4, 4.75, 14, 3.4, .24], [6.2, 5.3, 17.2, 1.4, .1]].map(([x, y, z, q, t]) => [[s * x, y, z], [s * x, y + t, z + q * .35], [s * x, y, z + q], [s * x, y - t * .5, z + q * .35]]), 'alasu', { end: 'coda' });
      // wheels
      m.part('carrello'); m.bar([s * 3.8, 2.7, 1.6], [s * 3.8, .6, 1.8], .22, 'cromo', 6); m.bar([s * 3.8, .9, 1.7], [s * 2.6, 2.5, 1.7], .12, 'grigio'); m.box(s * 4.15 - .05, 1.2, .9, s * 4.15 + .05, 2.6, 2.5, 'bianco'); for (const x of [-.4, .4]) m.tube('x', [s * 3.8 + x - .19, .56, 1.8], .56, .38, 14, 'gommato', 'grigio'); m.part('corpo');
      m.part('luci'); m.box(s * 17.55 - .06, 3.9, 4.3, s * 17.55 + .1, 4.05, 4.6, s < 0 ? 'rosso' : 'verde'); m.part('fari'); m.tube('z', [s * 1.75, 2.3, -5.3], .16, .06, 8, 'luce', 'luce'); m.part('corpo');
    });
    m.part('carrello'); m.bar([0, 2.1, -13.1], [0, .5, -13.2], .16, 'cromo', 6); for (const x of [-.32, .1]) m.tube('x', [x, .38, -13.2], .38, .22, 12, 'gommato', 'grigio'); m.both(s => m.box(s * .42 - .03, 1.2, -14.4, s * .42 + .03, 2.0, -12.6, 'bianco')); m.part('corpo');
    m.loft([[5.5, 10.4, 18.0, .02], [6.0, 12.6, 18.3, .2], [11.8, 17.3, 19.5, .1]].map(([y, a, b, w]) => [[0, y, a], [w, y, lerp(a, b, .35)], [0, y, b], [-w, y, lerp(a, b, .35)]]), (i, j) => 'deriva' + (j < 2 ? 'R' : 'L'), { end: 'coda' });
    m.part('notte'); m.both(s => { for (let z = -13.4; z < 12.6; z += .79) { if (Math.abs(z - 1.2) < .3) continue; const r = z > 9 ? lerp(R, 1.78, (z - 9) / 3) : R, y = z > 9 ? lerp(CY, 3.93, (z - 9) / 3) : CY; const x = q => s * (Math.sqrt(Math.max(0, r * r - (q - y) ** 2)) + .03); m.quad([[x(4.36), 4.36, z + .04], [x(4.36), 4.36, z + .26], [x(4), 4, z + .26], [x(4), 4, z + .04]], 'luce', [0, 4, z]); } });
    m.part('strobo'); m.box(-.1, 5.8, -1.2, .1, 5.95, -.9, 'rosso'); m.box(-.1, 1.5, -.2, .1, 1.62, .1, 'rosso');
  }

  // ------------------------------------------------------------------ small things: trolley case pulled by its handle, guide's umbrella, departures board
  function trolley(m) {
    m.mat('guscio', p => g => { g.fill(p.c, .05, .05); for (let x = .05; x < .5; x += .075) g.rect(x, .03, x + .02, .67, p.d); }, .5, .7, { d: 60 }).mat('fianco', p => g => { g.fill(p.c, .05, .04); g.rect(.12, 0, .16, .7, '#23262a'); }, .28, .7, { d: 60 }).mat('nero', '#1d2023', .2, .2, { d: 50 }).mat('ferro', '#b9c0c4', .2, .5, { d: 50 }).mat('adesivo', () => g => { g.oval(.06, .06, .06, .06, '#f4f1e6'); g.oval(.06, .06, .045, .045, '#2f79b8'); g.poly([[.02, .04], [.06, .09], [.10, .04]], '#e8a13a'); }, .12, .12, { d: 90 });
    // it leans back while it is pulled: wheels at the origin, handle ahead (-z)
    m.part('corpo'); const t = .62, at = (x, y, z) => [x, .06 + y * Math.cos(t) - z * Math.sin(t) * -1, -y * Math.sin(t) + z * Math.cos(t)];
    const box = (x0, y0, z0, x1, y1, z1, mt) => { const P = (x, y, z) => at(x, y, z), c = [0, .3, 0], f = [[[x0, y1, z0], [x1, y1, z0], [x1, y0, z0], [x0, y0, z0], mt.f || mt.all], [[x1, y1, z1], [x0, y1, z1], [x0, y0, z1], [x1, y0, z1], mt.b || mt.all], [[x0, y1, z1], [x0, y1, z0], [x0, y0, z0], [x0, y0, z1], mt.s || mt.all], [[x1, y1, z0], [x1, y1, z1], [x1, y0, z1], [x1, y0, z0], mt.s || mt.all], [[x0, y1, z1], [x1, y1, z1], [x1, y1, z0], [x0, y1, z0], mt.u || mt.all], [[x0, y0, z0], [x1, y0, z0], [x1, y0, z1], [x0, y0, z1], mt.u || mt.all]]; const mid = at((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2); for (const q of f) m.quad(q.slice(0, 4).map(p => P(...p)), q[4], mid); };
    box(-.23, .04, -.13, .23, .70, .13, { all: 'guscio', s: 'fianco', u: 'fianco' }); box(-.24, .02, -.14, -.19, .09, .14, { all: 'nero' }); box(.19, .02, -.14, .24, .09, .14, { all: 'nero' }); box(.05, .42, -.134, .17, .54, -.131, { all: 'adesivo' });
    for (const s of [-1, 1]) { m.bar(at(s * .12, .7, .06), at(s * .12, 1.22, .06), .022, 'ferro'); m.tube('x', [s * .19 - .02, .05, .05], .05, .04, 10, 'nero', 'nero'); } m.bar(at(-.14, 1.22, .06), at(.14, 1.22, .06), .04, 'nero', 6); box(-.09, .70, -.03, .09, .735, .03, { all: 'nero' });
  }
  // held by the origin, straight up along the raised arm
  function brolly(m) {
    m.mat('tela', () => g => { g.fill('#d8322a', .05, .05); for (let x = .05; x < .5; x += .1) g.rect(x, 0, x + .015, .7, '#a8231d'); g.rect(0, .30, .5, .36, '#f4f1e6'); }, .5, .7, { d: 60 }).mat('legno', '#6b4426', .1, .3, { d: 60 }).mat('ferro', '#c3c9cc', .1, .2, { d: 60 });
    m.part('corpo'); const T = -1.15, at = (r, a, l) => { const x = r * Math.cos(a), y = r * Math.sin(a); return [x, y * Math.cos(T) - l * Math.sin(T) * -1 * -1, y * Math.sin(T) - l * Math.cos(T)]; }; const ring = (l, r) => [...Array(8)].map((_, i) => at(r, i * Math.PI / 4, l));
    m.loft([ring(-.12, .022), ring(.18, .022)], 'legno', { start: 'legno' }); m.loft([ring(.18, .035), ring(.26, .075), ring(.55, .06), ring(.82, .02)], 'tela', { start: 'tela', end: 'tela' }); m.loft([ring(.82, .012), ring(.92, .008)], 'ferro', { end: 'ferro' });
  }
  function panel(m) {
    m.mat('palo', '#3a4650', .3, 2.4, { d: 26 }).mat('nero', '#11161b', 2, 1, { d: 26 }).proj('fronte', 'z', -1.9, 1.0, 1.9, 3.3, g => { g.fill('#0f161c', .03, .03); g.rect(-1.9, 2.94, 1.9, 3.3, '#f2b52b'); g.text('PARTENZE  E  ARRIVI', 0, 3.12, .22, '#14202a'); for (let y = 1.06; y < 2.9; y += .235) g.rect(-1.84, y, 1.84, y + .215, '#18232c'); }, { d: 40, flip: true });
    m.box(-1.95, .95, -.07, 1.95, 3.35, .07, { all: 'nero', f: 'fronte' }); for (const s of [-1, 1]) { m.box(s * 1.6 - .05, 0, -.05, s * 1.6 + .05, .95, .05, 'palo'); m.box(s * 1.6 - .3, 0, -.3, s * 1.6 + .3, .05, .3, 'palo'); } m.box(-1.95, 3.35, -.3, 1.95, 3.41, .1, 'palo');
  }

  // foam behind a hull: one metre wide and one long, stretched to size; thins out aft
  function wake(m) {
    m.mat('schiuma', () => g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); for (let i = 0; i < 128; i++) for (let j = 0; j < 256; j++) { const u = Math.abs(i / 63.5 - 1), v = j / 256, edge = Math.exp(-(((u - (.35 + .6 * v)) / .10) ** 2)), mid = Math.exp(-((u / (.28 + .1 * v)) ** 2)) * (1 - v) ** 1.3; const k = (edge * .75 * (1 - v) + mid) * (.55 + .45 * Math.sin(j * .55 + 2 * Math.sin(i * .3))); if (rnd() < k) g.rect(i / 128, 1 - (j + 1) / 256, (i + 1) / 128, 1 - j / 256, rnd() < .6 ? '#f2f7f6' : '#cfe2e6'); } }, 1, 1, { d: 128 });
    m.part('corpo'); m.quad([[-.5, 0, 0], [.5, 0, 0], [.5, 0, 1], [-.5, 0, 1]], 'schiuma', [0, -9, 0]);
  }

  const defs = {
    scia: [wake, 256, 128, { scia: {} }],
    trolley: [trolley, 128, 60, { trolley: { c: '#2f6fa8', d: '#24557f' }, trolley_rosso: { c: '#b83a34', d: '#8c2a26' }, trolley_giallo: { c: '#e0a730', d: '#b48322' } }],
    ombrello_guida: [brolly, 128, 60, { ombrello_guida: {} }],
    tabellone_viaggi: [panel, 256, 40, { tabellone_viaggi: {} }],
    nave_crociera: [liner, 2048, 8, { nave_crociera: { c: '#1d7fb0', d: '#17395f', v: '#f0a63a', name: 'SIRENA DEL GOLFO' }, nave_crociera_rossa: { c: '#c23b34', d: '#5a1d2a', v: '#f2b84a', name: 'REGINA VESUVIA' } }],
    aliscafo: [foil, 1024, 20, { aliscafo: {} }],
    aereo: [jet, 1024, 26, { aereo: { c: '#c8362e', d: '#7a1f24', v: '#f2a53a', n: '#c8362e', belly: '#d9dee0', name: 'AirVesuvio', reg: 'I-VESV', k: 'v' }, aereo_azzurro: { c: '#1f78b8', d: '#143d6b', v: '#7fc4e8', n: '#f0f2f1', belly: '#c9d6de', name: 'PARTENOPE', reg: 'I-PART', k: 'p' }, aereo_verde: { c: '#1d8a63', d: '#12473a', v: '#e9d24a', n: '#1d8a63', belly: '#d5dcd6', name: 'MediterraJet', reg: 'EC-MJT', k: 'm' } }]
  };
  return async (ids = Object.keys(defs), save = true) => { const r = []; for (const id of ids) { const [make, size, dense, looks] = defs[id]; r.push(await build({ id, module: 'viaggi', size, dense, make, liveries: Object.fromEntries(Object.entries(looks).map(([k, p]) => ['entity/mezzi/' + k, p])) }, save)); } return r; };
})();
