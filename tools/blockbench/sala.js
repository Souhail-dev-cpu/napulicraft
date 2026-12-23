// The games hall: lanes, tables, machines and everything that rolls. Metres; the player stands at +z and plays towards -z.
window.NapuliSala = (() => {
  const { build, shade, lerp, rnd } = window.NapuliMesh;
  const TAU = Math.PI * 2;
  const wood = (c, step = .09) => (g => { g.fill(c, .06, .03); for (let y = g.b1 - step; y > g.b1 - 9; y -= step) if (g.y(y) < g.r.h) g.rect(-99, y, 99, y + g.px, shade(c, .82)); });
  const steel = '#9aa2a8', black = '#17191c', white = '#eceae4';
  // ball of radius r with a map of its own, u around and v from pole to pole
  function sphere(m, c, r, mat, n = 14, k = 8, area = [0, 0, 1, 1]) {
    const t = m.mats[mat].r, at = (i, j) => { const a = i / n * TAU, b = j / k * Math.PI; return [c[0] + r * Math.sin(b) * Math.sin(a), c[1] + r * Math.cos(b), c[2] + r * Math.sin(b) * Math.cos(a)]; };
    const uv = (i, j) => [t.x + Math.max(.02, Math.min(t.w - .02, (area[0] + (area[2] - area[0]) * i / n) * t.w)), t.y + Math.max(.02, Math.min(t.h - .02, (area[1] + (area[3] - area[1]) * j / k) * t.h))];
    for (let i = 0; i < n; i++) for (let j = 0; j < k; j++) m.cur.quads.push({ p: [at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)], uv: [uv(i, j), uv(i + 1, j), uv(i + 1, j + 1), uv(i, j + 1)] });
  }
  const twoSides = (m, p, mat) => { m.quad(p, mat); m.quad([p[1], p[0], p[3], p[2]], mat); };

  function lane(m) {
    const H = .533, G = .768, E = 1.075, L = 19.4;
    m.proj('legno', 'y', -H, 0, H, L, g => {
      g.fill('#d9ab6c', .05, .02);
      for (let i = 0; i < 39; i += 2) g.rect(-H + i * .0273, 0, -H + i * .0273 + g.px, L, i % 6 ? '#cb9b5c' : '#bf8d50');
      g.rect(-H, 0, H, .05, '#16181b');
      for (const i of [-3, -2, -1, 1, 2, 3]) for (let k = 0; k < 2; k++) g.rect(i * .137 - .02, 2.0 + k * .05, i * .137 + .02, 2.04 + k * .05, '#3a2a18');
      for (const i of [-3, -2, -1, 0, 1, 2, 3]) { const d = 4.75 - Math.abs(i) * .15; g.poly([[i * .137 - .034, d - .16], [i * .137 + .034, d - .16], [i * .137, d + .02]], '#5b2f16'); }
      g.rect(-H, 17.95, H, L, '#b98a52'); for (let r = 0; r < 4; r++) for (let i = 0; i <= r; i++) g.oval((i - r / 2) * .3048, 18.29 + r * .264, .035, .035, '#8d6537');
    }, { d: 26 });
    m.proj('rincorsa', 'y', -E, -4.6, E, 0, g => {
      g.fill('#c99a5e', .05, .02); for (let i = 0; i < 40; i++) g.rect(-E + i * .0547, -4.6, -E + i * .0547 + g.px, 0, i % 3 ? '#bd8d52' : '#b08047');
      for (const d of [-.06, -3.66, -4.57]) for (let i = -3; i <= 3; i++) g.rect(i * .137 - .018, d - .02, i * .137 + .018, d + .02, '#3a2a18');
      g.rect(-E, -4.6, -E + .02, 0, '#7d5a33'); g.rect(E - .02, -4.6, E, 0, '#7d5a33');
    }, { d: 26 });
    m.mat('canale', '#575d63', 1, 1); m.mat('tappo', g => { g.fill('#23262a', .06, .03); g.rect(.12, 0, .18, 2, '#2f6fae'); }, .31, 2);
    m.mat('nero', '#0e0f11', .5, .5); m.mat('paratia', g => { g.fill('#dcd9d0', .05, .1); g.rect(0, 0, 3, .12, '#3b3f44'); }, 3, 1); m.mat('acciaio', steel, .5, .5); m.mat('blu', '#1f5fa8', .5, .5);
    m.proj('maschera', 'z', -E, .82, E, 2.06, g => {
      g.fill('#123a78', .03, .3); for (let i = 0; i < 9; i++) g.poly([[-E + i * .26, .82], [-E + i * .26 + .1, .82], [-E + i * .26 + .62, 2.06], [-E + i * .26 + .5, 2.06]], '#184b98');
      g.rect(-E, .82, E, .9, '#e8b73a'); g.rect(-E, 1.98, E, 2.06, '#e8b73a'); g.text('OLTREMARE', 0, 1.47, .25, '#ffffff', 'italic bold');
      for (const s of [-1, 1]) { g.oval(s * .92, 1.25, .1, .1, '#c8342c'); g.oval(s * .92 - .03, 1.29, .02, .02, '#5c1410'); g.oval(s * .92 + .02, 1.3, .02, .02, '#5c1410'); }
    }, { d: 60 });
    m.mat('schermo', '#0b1016', .5, .3); m.mat('cuoio', '#2b2320', .5, .5);
    m.mat('bocce', g => { [['#b3262b', '#7a1418'], ['#1f4f9e', '#12305f'], ['#2c8a4b', '#17522b'], ['#e07a1f', '#9b4f10']].forEach(([a, b], i) => { g.rect(i * .5, 0, i * .5 + .5, .5, a); for (let k = 0; k < 40; k++) g.dots(Math.floor((i * .5 + rnd() * .48) * g.d), Math.floor(rnd() * .5 * g.d), Math.floor((i * .5 + rnd() * .48) * g.d) + 1, Math.floor(rnd() * .5 * g.d) + 1, b); }); }, 2, .5);
    const strip = (x0, x1, y, z0, z1, mat, n = 6) => { for (let i = 0; i < n; i++) { const a = lerp(z0, z1, i / n), b = lerp(z0, z1, (i + 1) / n); m.quad([[x0, y, b], [x1, y, b], [x1, y, a], [x0, y, a]], mat, [0, y - 9, (a + b) / 2]); } };
    strip(-H, H, 0, 0, -L, 'legno', 5); strip(-E, E, .012, 4.6, 0, 'rincorsa', 2);
    for (const s of [-1, 1]) {
      const prof = [[H, 0], [H, -.05], [H + .05, -.085], [G - .05, -.085], [G, -.05], [G, 0]];
      for (let i = 0; i + 1 < prof.length; i++) m.quad([[s * prof[i][0], prof[i][1], -L], [s * prof[i + 1][0], prof[i + 1][1], -L], [s * prof[i + 1][0], prof[i + 1][1], 0], [s * prof[i][0], prof[i][1], 0]], 'canale', [s * (H + G) / 2, -9, -L / 2]);
      m.box(Math.min(s * H, s * G), -.4, -.02, Math.max(s * H, s * G), 0, .01, { all: 'nero', d: null });
      for (let z = 0; z > -19; z -= 2) m.box(Math.min(s * G, s * E), -.3, Math.max(z - 2, -L), Math.max(s * G, s * E), .02, z, { all: 'nero', u: 'tappo', d: null, f: null, b: z === 0 ? 'nero' : null });
      m.box(Math.min(s * .80, s * .86), 0, -20.4, Math.max(s * .80, s * .86), 1.1, -17.5, { all: 'nero', l: 'paratia', r: 'paratia', b: 'acciaio' });
    }
    m.box(-E, -.4, -20.45, E, 2.05, -20.38, { all: 'nero' }); m.box(-E, 1.05, -20.4, E, 1.1, -17.5, { all: 'nero' });
    m.box(-E, .82, -17.52, E, 2.06, -17.4, { all: 'nero', b: 'maschera' });
    m.part('barra', [0, 0, -17.62]); m.box(-.76, .03, -17.68, .76, .22, -17.6, { all: 'acciaio', b: 'blu' }); m.box(-.72, .22, -17.66, -.68, .95, -17.62, 'acciaio'); m.box(.68, .22, -17.66, .72, .95, -17.62, 'acciaio');
    m.part('corpo');
    // the ball return between two lanes and the score monitor over the foul line
    const x = -1.055; m.box(x - .17, .012, .85, x + .17, .5, 1.05, 'nero'); m.box(x - .17, .012, 1.85, x + .17, .5, 2.05, 'nero');
    m.loft([[.7, .12, .55, .62], [.8, .2, .5, .84], [1.05, .2, .5, .86], [1.12, .16, .52, .7]].map(([z, w, a, b]) => [[x - w, a, z], [x - w, lerp(a, b, .6), z], [x - w * .6, b, z], [x + w * .6, b, z], [x + w, lerp(a, b, .6), z], [x + w, a, z]]), 'blu', { start: 'blu', end: 'nero' });
    for (const s of [-1, 1]) m.box(x + s * .16 - .025, .5, 1.05, x + s * .16 + .025, .64, 2.15, 'acciaio'); m.box(x - .17, .5, 1.05, x + .17, .54, 2.15, 'nero');
    [[1.24, 0], [1.48, 1], [1.72, 2], [1.96, 3]].forEach(([z, i]) => sphere(m, [x + (i % 2 ? .012 : -.012), .655, z], .1085, 'bocce', 12, 7, [i * .25, 0, i * .25 + .25, 1]));
    m.box(-.62, 3.02, -1.12, .62, 3.72, -1.04, { all: 'nero', b: 'schermo' }); for (const s of [-1, 1]) m.box(s * .4 - .02, 3.72, -1.1, s * .4 + .02, 5, -1.06, 'nero');
  }

  function pin(m) {
    const prof = [[0, .027], [.02, .030], [.07, .050], [.114, .0605], [.165, .053], [.21, .034], [.254, .0232], [.29, .0262], [.342, .0323], [.366, .024], [.381, .006]];
    m.proj('smalto', 'z', -.062, 0, .062, .382, g => { g.fill('#f5f2ea', .02, .05); g.rect(-.07, .218, .07, .232, '#c4202a'); g.rect(-.07, .246, .07, .26, '#c4202a'); g.rect(-.07, 0, .07, .018, '#cfcac0'); g.oval(0, .115, .02, .012, '#b9232b'); }, { d: 180 });
    m.loft(prof.map(([y, r]) => [...Array(8)].map((_, i) => { const a = i * TAU / 8 + TAU / 16; return [r * Math.cos(a), y, r * Math.sin(a)]; })), 'smalto', { end: 'smalto', start: 'smalto' });
  }

  const HUES = ['#f4f0e2', '#e9b824', '#1f4fae', '#cf2b25', '#5a2d86', '#e2701c', '#1d7a46', '#7e1f27', '#141414'];
  function ball(m) {
    m.mat('mappa', (g, p) => {
      const w = 1, h = .5, c = p.colour || '#ffffff'; g.fill(p.stripe || p.kind === 'cue' ? '#f4f0e2' : c, .02, .02);
      if (p.stripe) g.rect(0, .15, w, .35, c);
      if (p.number) for (const u of [.25, .75]) { g.oval(u, .25, .068, .068, '#f8f5ea'); g.text(String(p.number), u, .249, p.number > 9 ? .055 : .066, '#111111'); }
      if (p.kind === 'cue') for (const u of [.12, .45, .78]) g.oval(u, .25, .016, .016, '#c4272a');
      if (p.kind === 'boccia') { for (let i = 0; i < 420; i++) g.speckle(i % 3 ? shade(c, .62) : shade(c, 1.45), 1, 0, 0, w, h); for (const [u, v] of [[.22, .3], [.28, .3], [.25, .22]]) g.oval(u, v, .017, .02, '#0b0b0c'); }
      if (p.kind === 'baseball') { g.fill('#f3efe6', .03, .02); const s = []; for (let i = 0; i <= 60; i++) s.push([i / 60, .25 + .13 * Math.sin(i / 60 * TAU * 2)]); g.line(s, '#c0262c', .009); for (let i = 1; i < 60; i += 2) g.line([[s[i][0] - .008, s[i][1] - .018], [s[i][0] + .008, s[i][1] + .018]], '#c0262c', .008); }
      if (p.kind === 'basket') { g.fill('#d9702a', .14, .02); for (const u of [0, .25, .5, .75]) g.rect(u, 0, u + .012, h, '#23160e'); g.rect(0, .244, w, .256, '#23160e'); const s = []; for (let i = 0; i <= 40; i++) s.push([i / 40, .25 + .15 * Math.cos(i / 40 * TAU * 2)]); g.line(s, '#23160e', .011); }
      if (p.kind === 'biliardino') { g.fill('#f2f2ee', .04, .02); for (const [u, v] of [[.1, .3], [.35, .2], [.6, .32], [.85, .2]]) g.oval(u, v, .05, .05, '#2a2a2c'); }
    }, 1, .5, { d: 126 });
    sphere(m, [0, 0, 0], 1, 'mappa', 14, 8);
  }
  const balls = Object.fromEntries([['bianca', { kind: 'cue' }], ...[...Array(15)].map((_, i) => [String(i + 1), { colour: HUES[i + 1 > 8 ? i - 7 : i + 1], number: i + 1, stripe: i + 1 > 8 }]), ['boccia_rossa', { kind: 'boccia', colour: '#a51f2b' }], ['boccia_blu', { kind: 'boccia', colour: '#1c4a9c' }], ['baseball', { kind: 'baseball' }], ['basket', { kind: 'basket' }], ['biliardino', { kind: 'biliardino' }]].map(([k, v]) => ['entity/sala/palla_' + k, v]));

  function pool(m) {
    const Y = .79, W = .56, L = 1.12, top = .832, oak = '#5a2f1a', C = .083, S = .066;
    m.proj('panno', 'y', -.66, -1.22, .66, 1.22, g => { g.fill('#2b9862', .05, 0); g.rect(-W, -.561, W, -.561 + g.px, '#3aac74'); for (const y of [.56, -.56]) g.oval(0, y, .012, .012, '#e8efe8'); }, { d: 60 });
    m.mat('sponda', '#248554', 1, .1, { d: 50 }); m.mat('gomma', '#1e7247', 1, .1, { d: 50 }); m.mat('nero', '#0b0b0c', .3, .3, { d: 50 }); m.mat('cuoio', '#2a1d16', .3, .3, { d: 50 }); m.mat('ottone', '#c39a4a', .2, .2, { d: 50 });
    m.mat('noce', wood(oak, .5), 1.2, .3, { d: 50 }); m.proj('bordo', 'y', -.72, -1.28, .72, 1.28, g => { g.fill('#6d3a20', .09, 0); for (let i = 0; i < 60; i++) { const y = lerp(-1.28, 1.28, rnd()); g.rect(-.72, y, .72, y + g.px, '#61331b'); }
      for (const s of [-1, 1]) { for (const k of [-3, -2, -1, 1, 2, 3]) g.poly([[s * .655, k * .28 - .014], [s * .655 + .009, k * .28], [s * .655, k * .28 + .014], [s * .655 - .009, k * .28]], '#f0ead8'); for (const k of [-1, 0, 1]) g.poly([[k * .28 - .014, s * 1.215], [k * .28, s * 1.215 + .009], [k * .28 + .014, s * 1.215], [k * .28, s * 1.215 - .009]], '#f0ead8'); } }, { d: 60 });
    m.proj('fianco', 'x', -1.24, .44, 1.24, .8, g => { g.fill('#4a2514', .08, .2); g.rect(-1.24, .74, 1.24, .76, '#c39a4a'); for (const c of [-.62, .62]) { g.rect(c - .5, .5, c + .5, .7, '#3d1e10'); g.rect(c - .48, .52, c + .48, .68, '#532b18'); } }, { d: 50 });
    m.proj('testata', 'z', -.68, .44, .68, .8, g => { g.fill('#4a2514', .08, .2); g.rect(-.68, .74, .68, .76, '#c39a4a'); g.rect(-.34, .52, .34, .66, '#0d0d0e'); g.rect(-.36, .66, .36, .68, '#c39a4a'); g.text('SALA OLTREMARE', 0, .712, .03, '#d9b56a'); }, { d: 90 });
    m.quad([[-.66, Y, -1.22], [.66, Y, -1.22], [.66, Y, 1.22], [-.66, Y, 1.22]], 'panno', [0, 0, 0]);
    // rubber noses, cut at the mouths of the pockets
    const rubber = (a, b) => { const [x0, z0, ix, iz] = a, [x1, z1] = b, cut = .045, tx = Math.sign(x1 - x0), tz = Math.sign(z1 - z0), o = .05; const P = (x, z, back, y) => [x - ix * back, y, z - iz * back];
      const ring = (x, z, s) => [P(x, z, 0, Y + .037), P(x + tx * s * -cut, z + tz * s * -cut, o, Y + .042), P(x + tx * s * -cut, z + tz * s * -cut, o, Y), P(x, z, .012, Y)];
      m.loft([ring(x0, z0, 1), ring(x1, z1, -1)], (i, j) => j === 0 ? 'sponda' : 'gomma', { start: 'gomma', end: 'gomma' }); };
    for (const s of [-1, 1]) { rubber([s * W, S, -s, 0], [s * W, L - C]); rubber([s * W, -(L - C), -s, 0], [s * W, -S]); rubber([-(W - C), s * L, 0, -s], [W - C, s * L]); }
    // rails of walnut
    for (const s of [-1, 1]) { for (const [a, b] of [[.085, 1.045], [-1.045, -.085]]) m.box(Math.min(s * .605, s * .72), .74, a, Math.max(s * .605, s * .72), top, b, { all: 'noce', u: 'bordo', d: null }); m.box(-.485, .74, Math.min(s * 1.165, s * 1.28), .485, top, Math.max(s * 1.165, s * 1.28), { all: 'noce', u: 'bordo', d: null }); }
    // pockets: a black mouth in a leather collar
    const pocket = (x, z, r, a0, a1) => { const n = 7, pt = (k, rad, y) => { const a = lerp(a0, a1, k / n); return [x + rad * Math.cos(a), y, z + rad * Math.sin(a)]; };
      const c = [...Array(12)].map((_, i) => [x + r * Math.cos(i * TAU / 12), Y + .0025, z + r * Math.sin(i * TAU / 12)]); m.cap(c, 'nero', [x, 0, z]);
      for (let k = 0; k < n; k++) { m.quad([pt(k, r, top + .004), pt(k + 1, r, top + .004), pt(k + 1, r + .052, top), pt(k, r + .052, top)], 'cuoio', [x, 0, z]); m.quad([pt(k, r, top + .004), pt(k + 1, r, top + .004), pt(k + 1, r, Y), pt(k, r, Y)], 'nero', [x + 9 * Math.cos((a0 + a1) / 2), Y, z + 9 * Math.sin((a0 + a1) / 2)]); m.quad([pt(k, r + .052, top), pt(k + 1, r + .052, top), pt(k + 1, r + .052, .74), pt(k, r + .052, .74)], 'ottone', [x, Y, z]); } };
    for (const s of [-1, 1]) { pocket(s * .622, 0, .062, s > 0 ? -1.5 : Math.PI - 1.5, s > 0 ? 1.5 : Math.PI + 1.5); for (const t of [-1, 1]) { const mid = Math.atan2(t, s); pocket(s * .592, t * 1.152, .070, mid - 1.62, mid + 1.62); } }
    m.box(-.66, .44, -1.22, .66, .78, 1.22, { all: 'noce', l: 'fianco', r: 'fianco', f: 'testata', b: 'testata', u: null });
    for (const s of [-1, 1]) for (const t of [-1, 1]) { const c = [s * .48, 0, t * .92]; m.tube('y', c, [.085, .06], .08, 8, 'noce', 'ottone'); m.tube('y', [c[0], .08, c[2]], [.05, .1], .2, 8, 'noce', null); m.tube('y', [c[0], .28, c[2]], [.1, .085], .17, 8, 'noce', null); }
    m.part('lampada', [0, 2, 0]); m.mat('paralume', g => { g.fill('#0f5a36', .04, .3); g.rect(0, 0, 1, .02, '#c39a4a'); }, .6, .2, { d: 50 }); m.mat('luce', '#fff3c4', .3, .3, { d: 30 });
    m.bar([0, 2.05, -.85], [0, 2.05, .85], .025, 'ottone'); for (const z of [-.7, 0, .7]) { m.tube('y', [0, 1.78, z], [.2, .05], .2, 10, 'paralume', null); m.tube('y', [0, 1.98, z], .02, .07, 6, 'ottone', null); m.cap([...Array(8)].map((_, i) => [.17 * Math.cos(i * TAU / 8), 1.80, z + .17 * Math.sin(i * TAU / 8)]), 'luce', [0, 9, z]); } for (const z of [-.6, .6]) m.bar([0, 2.05, z], [0, 5, z], .012, 'nero');
  }
  function cue(m) {
    m.proj('legno', 'y', -.02, -1.48, .02, 0, g => { g.fill('#d8b27a', .05, 0); g.rect(-.02, -.012, .02, 0, '#2f6fae'); g.rect(-.02, -.032, .02, -.012, '#f1ece0'); g.rect(-.02, -1.48, .02, -.86, '#2a1a12'); g.rect(-.02, -1.30, .02, -.98, '#3f4347'); for (const z of [-.86, -.98, -1.3]) g.rect(-.02, z - .008, .02, z, '#c39a4a'); g.rect(-.02, -1.48, .02, -1.46, '#111111'); }, { d: 120 });
    m.loft([[0, .0055], [.03, .0062], [.86, .0115], [1.44, .0155], [1.475, .012]].map(([z, r]) => [...Array(6)].map((_, i) => [r * Math.cos(i * TAU / 6), r * Math.sin(i * TAU / 6), z])), 'legno', { start: 'legno', end: 'legno' });
  }

  function cage(m) {
    const net = g => { for (let i = 0; i < 40; i++) { g.dots(i * 5, 0, i * 5 + 1, 48, '#20262b'); g.dots(0, i * 5, 48, i * 5 + 1, '#20262b'); } };
    m.mat('rete', net, 2, 2, { d: 24 }); m.mat('palo', g => { g.fill('#2c6a45', .05, .1); }, .3, 2); m.mat('gomma', '#1c1d1f', 1, 1); m.mat('metallo', steel, .5, .5); m.mat('scuro', '#26292d', .5, .5); m.mat('giallo', '#e2b11f', .5, .5); m.mat('luceverde', '#49e06a', .2, .2); m.mat('lucerossa', '#e23b2e', .2, .2); m.mat('spenta', '#2c2f31', .2, .2);
    m.proj('pedana', 'y', -1.6, -1.4, 1.6, 1.2, g => { g.fill('#8d5b3a', .1, 0); for (const s of [-1, 1]) { const a = s * .37, b = s * 1.45; g.line([[a, -.95], [a, .85], [b, .85], [b, -.95], [a, -.95]], '#efece4', .05); } g.poly([[-.215, .0], [.215, .0], [.215, -.215], [0, -.43], [-.215, -.215]], '#f6f4ee'); }, { d: 34 });
    m.proj('quadro', 'z', .9, .55, 1.4, 1.3, g => { g.fill('#1c4f93', .04, .1); g.rect(.95, .95, 1.35, 1.24, '#0c1218'); g.text('GETTONE', 1.15, .84, .055, '#f2d25a'); g.rect(1.12, .68, 1.18, .76, '#0b0b0c'); g.oval(1.02, .7, .03, .03, '#49e06a'); g.oval(1.28, .7, .03, .03, '#e23b2e'); }, { d: 130 });
    m.quad([[-1.6, .012, -1.2], [1.6, .012, -1.2], [1.6, .012, 1.4], [-1.6, .012, 1.4]], 'pedana', [0, -9, 0]);
    const X = 2, T = 3.9, B = -15.7, F = 1.9;
    for (let z = F; z > B + .1; z -= 2) { const e = Math.max(B, z - 2); for (const s of [-1, 1]) for (const y of [0, 2]) twoSides(m, [[s * X, Math.min(T, y + 2), e], [s * X, Math.min(T, y + 2), z], [s * X, y, z], [s * X, y, e]], 'rete'); for (const x of [-2, 0]) twoSides(m, [[x, T, e], [x + 2, T, e], [x + 2, T, z], [x, T, z]], 'rete'); }
    for (const x of [-2, 0]) for (const y of [0, 2]) { twoSides(m, [[x, Math.min(T, y + 2), B], [x + 2, Math.min(T, y + 2), B], [x + 2, y, B], [x, y, B]], 'rete'); }
    // the back net is a part of its own: it goes away for whoever is batting, or the camera sees only net
    m.part('retro'); for (const y of [0, 2]) twoSides(m, [[-2, Math.min(T, y + 2), F], [0, Math.min(T, y + 2), F], [0, y, F], [-2, y, F]], 'rete');
    for (const s of [-1, 1]) m.tube('y', [s * X, 0, F], .04, T + .05, 6, 'palo', 'palo'); m.bar([-X, T, F], [X, T, F], .06, 'palo'); m.part('corpo');
    for (const s of [-1, 1]) for (const z of [-2.5, -6.9, -11.3, B]) m.tube('y', [s * X, 0, z], .04, T + .05, 6, 'palo', 'palo');
    for (const s of [-1, 1]) m.bar([s * X, T, F], [s * X, T, B], .06, 'palo'); for (const z of [-2.5, -6.9, -11.3, B]) m.bar([-X, T, z], [X, T, z], .06, 'palo');
    // the machine: two wheels, a hopper and a tripod, behind a screen with a hole
    const z = -14.35; for (const a of [[-.45, .4], [.45, .4], [0, -.55]]) m.bar([0, .95, z], [a[0], 0, z + a[1]], .05, 'metallo'); m.box(-.3, .92, z - .3, .3, 1.12, z + .2, 'scuro'); m.box(-.2, 1.12, z - .42, .2, 1.75, z - .05, 'giallo');
    m.tube('y', [0, 1.6, z - .24], [.16, .3], .42, 10, 'metallo', null); for (const s of [-1, 1]) { m.part('ruota' + (s < 0 ? 'L' : 'R'), [s * .19, 1.35, z + .08]); m.tube('x', [s * .19 - .05, 1.35, z + .08], .17, .1, 14, 'gomma', 'metallo'); m.spin('x', s * 7); m.part('corpo'); }
    for (const s of [-1, 1]) { m.bar([s * .95, 0, -13.7], [s * .95, 2.2, -13.7], .05, 'palo'); twoSides(m, [[s < 0 ? -.95 : .24, 2.1, -13.7], [s < 0 ? -.24 : .95, 2.1, -13.7], [s < 0 ? -.24 : .95, .1, -13.7], [s < 0 ? -.95 : .24, .1, -13.7]], 'rete'); } m.bar([-.95, 2.2, -13.7], [.95, 2.2, -13.7], .05, 'palo'); twoSides(m, [[-.24, 1.1, -13.7], [.24, 1.1, -13.7], [.24, .1, -13.7], [-.24, .1, -13.7]], 'rete');
    m.box(-.4, 2.24, -13.78, .4, 2.5, -13.66, 'scuro'); m.box(-.3, 2.3, -13.66, -.14, 2.44, -13.64, 'spenta'); m.box(.14, 2.3, -13.66, .3, 2.44, -13.64, 'spenta');
    m.part('rosso'); m.box(-.3, 2.3, -13.65, -.14, 2.44, -13.62, 'lucerossa'); m.part('verde'); m.box(.14, 2.3, -13.65, .3, 2.44, -13.62, 'luceverde'); m.part('corpo');
    m.box(1.09, .0, .9, 1.21, .6, 1.02, 'metallo'); m.box(.93, .55, .84, 1.37, 1.28, 1.06, { all: 'scuro', b: 'quadro' });
    m.box(-1.6, 0, 1.55, -.6, .42, 1.8, { all: 'scuro', u: 'metallo' });
  }
  function bat(m) {
    m.proj('lega', 'z', -.04, 0, .04, .86, g => { g.fill('#c6cdd2', .03, .02); g.rect(-.04, 0, .04, .3, '#17181a'); for (let y = .02; y < .3; y += .022) g.rect(-.04, y, .04, y + g.px, '#33363a'); g.rect(-.04, .52, .04, .56, '#c4202a'); g.rect(-.04, .74, .04, .78, '#c4202a'); g.rect(-.04, .3, .04, .32, '#1f4fae'); }, { d: 160 });
    m.loft([[0, .022], [.015, .024], [.03, .0135], [.3, .0145], [.48, .024], [.6, .0325], [.82, .033], [.845, .024], [.852, .006]].map(([y, r]) => [...Array(8)].map((_, i) => [r * Math.cos(i * TAU / 8), y, r * Math.sin(i * TAU / 8)])), 'lega', { start: 'lega', end: 'lega' });
  }

  const ORDER = [20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5];
  function board(m) {
    const Y = 1.73;
    m.proj('bersaglio', 'z', -.232, Y - .232, .232, Y + .232, g => {
      for (let py = 0; py < g.r.h; py++) for (let px = 0; px < g.r.w; px++) {
        const x = (px + .5) / g.d - .232, y = .232 - (py + .5) / g.d, r = Math.hypot(x, y), a = Math.atan2(x, y) / TAU * 20, k = ((Math.floor(a + .5) % 20) + 20) % 20, dark = k % 2 === 0, edge = Math.abs(a + .5 - Math.round(a + .5)) * r * TAU / 20 < .0011;
        let c = '#15161a';
        if (r <= .0066) c = '#c4202a'; else if (r <= .016) c = '#1d8a4d'; else if (r <= .170) { const ring = r > .162 || r > .099 && r <= .107; c = ring ? dark ? '#c4202a' : '#1d8a4d' : dark ? '#1b1b1d' : '#ead9ae'; if (edge || [.016, .099, .107, .162, .170].some(q => Math.abs(q - r) < .0011)) c = '#b9bdc2'; }
        else if (r > .2255) c = '#0c0d0f';
        g.dots(px, py, px + 1, py + 1, c);
      }
      ORDER.forEach((n, i) => { const a = i * TAU / 20; g.text(String(n), .197 * Math.sin(a), Y + .197 * Math.cos(a), .024, '#e9e7df'); });
    }, { d: 520 });
    m.mat('feltro', '#8d1d22', .4, .4); m.mat('legno', wood('#6b3c22', .3), .5, 1); m.mat('nero', '#101113', .3, .3); m.mat('riga', '#e9e4d4', .8, .1); m.mat('tappetino', '#2a2c30', 1, 1); m.mat('luce', '#fff2c8', .3, .1);
    m.mat('lavagnetta', g => { g.fill('#24352c', .06, .05); for (let i = 0; i < 5; i++) g.line([[rnd() * .28, rnd() * .5], [rnd() * .28, rnd() * .5]], '#2b3f35', .03); }, .28, .5, { d: 100 });
    const ring = (r, z) => [...Array(24)].map((_, i) => { const a = i * TAU / 24; return [r * Math.sin(a), Y + r * Math.cos(a), z]; });
    m.loft([ring(.33, -.03), ring(.33, .0), ring(.232, .0), ring(.232, -.022)], 'feltro', { out: [0, Y, -.5] }); m.quad([[-.232, Y + .232, -.018], [.232, Y + .232, -.018], [.232, Y - .232, -.018], [-.232, Y - .232, -.018]], 'bersaglio', [0, Y, -9]);
    for (const s of [-1, 1]) { m.box(s * .56 - .2, 1.3, -.03, s * .56 + .2, 2.16, .0, 'legno'); m.box(s * .56 - .15, 1.45, .0, s * .56 + .15, 2.0, .008, { all: 'legno', b: 'lavagnetta' }); }
    m.box(-.3, 2.24, -.03, .3, 2.3, .22, { all: 'nero', d: 'luce' }); m.box(-.4, .001, -.02, .4, .012, 2.9, { all: 'nero', u: 'tappetino', d: null }); m.box(-.4, .012, 2.37, .4, .03, 2.41, { all: 'riga', d: null });
  }
  function dart(m) {
    m.mat('punta', '#b9c0c6', .05, .02, { d: 300 }); m.mat('ottone', g => { g.fill('#c39a4a', .06, .1); for (let i = 0; i < 12; i++) g.rect(i * .005, 0, i * .005 + g.px, .02, '#8a6a2c'); }, .06, .02, { d: 400 }); m.mat('asta', '#1b1c1f', .05, .02, { d: 300 }); m.mat('ala', (g, p) => { g.fill(p.ala, .03, .1); g.rect(0, .0, .05, .004, shade(p.ala, .6)); }, .045, .02, { d: 400 });
    m.tube('z', [0, 0, 0], [.0006, .0014], .035, 4, 'punta', null); m.tube('z', [0, 0, .035], [.0025, .0034], .05, 6, 'ottone', 'ottone'); m.tube('z', [0, 0, .085], .0019, .045, 4, 'asta', null);
    for (const [x, y] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) twoSides(m, [[0, 0, .118], [0, 0, .158], [x * .014, y * .014, .158], [x * .014, y * .014, .128]], 'ala');
  }

  const RODS = [.495, .355, .07, -.213], MEN = [1, 2, 5, 3], GAP = [0, .24, .118, .185];
  function foosball(m) {
    const F = .79, W = .34, L = .57, T = .93;
    m.proj('campo', 'y', -W, -L, W, L, g => { for (let i = 0; i < 10; i++) g.rect(-W, -L + i * L / 5, W, -L + (i + 1) * L / 5, i % 2 ? '#2f8f46' : '#35994d'); const w = '#e8f0e6'; g.rect(-W, -.004, W, .004, w); g.line([...Array(25)].map((_, i) => [.1 * Math.cos(i * TAU / 24), .1 * Math.sin(i * TAU / 24)]), w, .006); for (const s of [-1, 1]) g.line([[-.19, s * L], [-.19, s * (L - .15)], [.19, s * (L - .15)], [.19, s * L]], w, .006); g.oval(0, 0, .009, .009, w); }, { d: 110 });
    m.mat('legno', wood('#8a5a34', .4), 1.2, .3, { d: 50 }); m.mat('bordo', '#5b371e', 1.2, .1, { d: 50 }); m.mat('interno', '#3d6b4a', 1.2, .2, { d: 40 }); m.mat('nero', '#0d0e10', .3, .3); m.mat('acciaio', '#c2c8cc', 1.3, .05, { d: 50 }); m.mat('gomma', '#1a1b1e', .2, .1); m.mat('pallini', g => { g.fill('#2b2b2e', .03, 0); for (let i = 0; i < 10; i++) g.oval(.02 + i * .036, .02, .015, .015, i < 5 ? '#d23a30' : '#2f62c4'); }, .4, .04, { d: 110 });
    m.mat('pellerosso', '#d8a078', .1, .1); for (const [n, c, d] of [['rosso', '#c4262c', '#f2f0ea'], ['blu', '#2a5fc0', '#f2f0ea']]) m.proj(n, 'z', -.02, F - .005, .02, F + .135, g => { g.fill(c, .04, .1); g.rect(-.02, F + .1, .02, F + .135, '#d8a078'); g.rect(-.02, F + .122, .02, F + .135, '#2c1b12'); g.rect(-.02, F + .02, .02, F + .05, d); g.rect(-.02, F - .005, .02, F + .02, '#17181a'); }, { d: 260 });
    m.quad([[-W, F, -L], [W, F, -L], [W, F, L], [-W, F, L]], 'campo', [0, 0, 0]);
    for (const s of [-1, 1]) { m.box(Math.min(s * W, s * (W + .05)), .6, -L - .05, Math.max(s * W, s * (W + .05)), T, L + .05, { all: 'legno', u: 'bordo', l: s > 0 ? 'interno' : 'legno', r: s < 0 ? 'interno' : 'legno' });
      for (const [a, b] of [[-W, -.105], [.105, W]]) m.box(a, .6, Math.min(s * L, s * (L + .05)), b, T, Math.max(s * L, s * (L + .05)), { all: 'legno', u: 'bordo', f: s > 0 ? 'interno' : 'legno', b: s < 0 ? 'interno' : 'legno' }); m.box(-.105, F + .085, Math.min(s * L, s * (L + .05)), .105, T, Math.max(s * L, s * (L + .05)), { all: 'legno', u: 'bordo' }); m.box(-.105, F - .02, Math.min(s * (L + .02), s * (L + .06)), .105, F + .085, Math.max(s * (L + .02), s * (L + .06)), 'nero');
      m.box(-.2, T, Math.min(s * (L + .005), s * (L + .045)), .2, T + .022, Math.max(s * (L + .005), s * (L + .045)), { all: 'nero', u: 'pallini' }); m.quad(s > 0 ? [[-.2, .74, L + .052], [.2, .74, L + .052], [.2, .64, L + .052], [-.2, .64, L + .052]] : [[.2, .74, -L - .052], [-.2, .74, -L - .052], [-.2, .64, -L - .052], [.2, .64, -L - .052]], 'nero', [0, .7, 0]);
      for (const t of [-1, 1]) m.loft([[0, .035], [.6, .05]].map(([y, r]) => [[-r, -r], [r, -r], [r, r], [-r, r]].map(([a, b]) => [s * (.33 + (.6 - y) * .1) + a, y, t * (.54 + (.6 - y) * .08) + b])), 'bordo', { start: 'nero' }); }
    m.box(-W, .6, -L, W, .62, L, 'legno');
    for (let side = 0; side < 2; side++) for (let r = 0; r < 4; r++) { const z = side ? -RODS[r] : RODS[r], y = F + .088, h = side ? -1 : 1, shirt = side ? 'blu' : 'rosso'; m.part('asta' + side + r, [0, y, z]); m.tube('x', [-.56, y, z], .0065, 1.12, 6, 'acciaio', 'gomma'); m.tube('x', [h > 0 ? .5 : -.62, y, z], .016, .12, 8, 'gomma', 'gomma');
      for (let k = 0; k < MEN[r]; k++) { const x = (k - (MEN[r] - 1) / 2) * GAP[r], f = { all: shirt }; const at = (a, b, c, d, e, g2) => { const n = m.cur.quads.length; m.box(a - x, b, c - z, d - x, e, g2 - z, f); for (const q of m.cur.quads.slice(n)) q.p = q.p.map(p => [p[0] + x, p[1], p[2] + z]); };
        at(x - .015, F + .055, z - .010, x + .015, F + .102, z + .010); at(x - .011, F + .102, z - .009, x + .011, F + .13, z + .009); at(x - .010, F + .018, z - .008, x + .010, F + .055, z + .008); at(x - .012, F + .003, z - .011 - (side ? 0 : .004), x + .012, F + .018, z + .011 + (side ? .004 : 0)); } }
  }

  function hoops(m) {
    const D = 2.5, W = .5; m.mat('rosso', '#b3262b', 1, 1); m.mat('nero', '#131417', .5, .5); m.mat('acciaio', steel, .4, .4); m.mat('ferro', '#e2571e', .2, .2); m.mat('piano', '#2b3f6b', 1, 1); m.mat('maglia', g => { for (let i = 0; i < 16; i++) { g.dots(i * 4, 0, i * 4 + 1, 60, '#d8dcdf'); g.dots(0, i * 4, 60, i * 4 + 1, '#d8dcdf'); } }, 1, 1, { d: 60 });
    m.mat('retina', g => { for (let y = 0; y < 14; y++) for (let x = 0; x < 9; x++) if ((x + y) % 4 === 0 || (x - y + 40) % 4 === 0) g.dots(x, y, x + 1, y + 1, '#f2f2ee'); }, .09, .14, { d: 100 });
    m.proj('fronte', 'z', -.5, 0, .5, .86, g => { g.fill('#1b2f5e', .04, .2); g.text('CANESTRO', 0, .62, .11, '#ffd34d', 'italic bold'); g.rect(-.34, .2, .34, .46, '#0b0e13'); g.oval(-.22, .1, .035, .035, '#49e06a'); g.rect(.15, .06, .28, .14, '#0b0b0c'); g.rect(-.5, .8, .5, .86, '#e2571e'); }, { d: 70 });
    m.proj('tabellone', 'z', -.44, 2.0, .44, 2.74, g => { g.fill('#f4f4f0', .02, .05); g.rect(-.44, 2, .44, 2.03, '#c4202a'); g.rect(-.44, 2.71, .44, 2.74, '#c4202a'); g.rect(-.44, 2, -.41, 2.74, '#c4202a'); g.rect(.41, 2, .44, 2.74, '#c4202a'); g.line([[-.16, 2.2], [-.16, 2.46], [.16, 2.46], [.16, 2.2], [-.16, 2.2]], '#c4202a', .025); }, { d: 70 });
    m.proj('insegna', 'z', -.5, 2.76, .5, 3.1, g => { g.fill('#c4202a', .03, .2); g.text('BASKET STREET', 0, 2.93, .078, '#ffffff', 'italic bold'); g.rect(-.5, 2.76, .5, 2.79, '#ffd34d'); g.rect(-.5, 3.07, .5, 3.1, '#ffd34d'); }, { d: 90 });
    m.box(-W, 0, -.3, W, .86, -.02, { all: 'rosso', b: 'fronte' }); m.box(-W, 0, -D, W, .3, -.3, { all: 'rosso' });
    for (const s of [-1, 1]) { m.box(Math.min(s * .47, s * .5), .3, -D, Math.max(s * .47, s * .5), .98, -.02, 'rosso'); m.bar([s * .485, .98, -.05], [s * .485, 1.7, -.6], .03, 'nero'); m.bar([s * .485, 1.7, -.6], [s * .485, 2.76, -1.5], .03, 'nero'); m.bar([s * .485, .98, -D + .03], [s * .485, 3.05, -D + .03], .035, 'nero'); m.bar([s * .485, 2.76, -1.5], [s * .485, 2.9, -D], .03, 'nero');
      twoSides(m, [[s * .485, 1.7, -1.5], [s * .485, 1.7, -.6], [s * .485, .98, -.05], [s * .485, .98, -1.5]], 'maglia'); twoSides(m, [[s * .485, 2.76, -D], [s * .485, 2.76, -1.5], [s * .485, 1.7, -1.5], [s * .485, 1.7, -D]], 'maglia'); twoSides(m, [[s * .485, 1.7, -D], [s * .485, 1.7, -1.5], [s * .485, .98, -1.5], [s * .485, .98, -D]], 'maglia'); }
    m.quad([[-.47, .82 + D * .13 - .1, -D], [.47, .82 + D * .13 - .1, -D], [.47, .72, 0], [-.47, .72, 0]], 'piano', [0, 0, -1]); m.box(-.44, 2.0, -2.24, .44, 2.74, -2.2, { all: 'nero', b: 'tabellone' }); m.box(-W, .9, -D, W, 3.1, -D + .03, { all: 'nero' }); m.box(-W, 2.76, -2.0, W, 3.1, -1.94, { all: 'nero', b: 'insegna' });
    const n = 12, pt = (i, r, y) => [r * Math.cos(i * TAU / n), y, -1.95 + r * Math.sin(i * TAU / n)];
    for (let i = 0; i < n; i++) { m.bar(pt(i, .165, 2.12), pt(i + 1, .165, 2.12), .018, 'ferro'); twoSides(m, [pt(i, .16, 2.11), pt(i + 1, .16, 2.11), pt(i + 1, .10, 1.86), pt(i, .10, 1.86)], 'retina'); } m.box(-.05, 2.09, -2.2, .05, 2.14, -2.1, 'ferro');
    m.mat('palle', g => { g.fill('#d9702a', .12, .02); for (let i = 0; i < 3; i++) g.rect(i * .25 + .12, 0, i * .25 + .135, .4, '#23160e'); g.rect(0, .19, .8, .205, '#23160e'); }, .8, .4, { d: 50 }); for (const x of [-.25, 0, .25]) sphere(m, [x, .845, -.2 - Math.abs(x) * .1], .092, 'palle', 10, 6);
  }

  function sign(m) {
    m.proj('smalto', 'z', -.7, 0, .7, 3.6, g => { g.fill('#f5f2ea', .02, .05); g.rect(-.7, 2.06, .7, 2.2, '#c4202a'); g.rect(-.7, 2.33, .7, 2.47, '#c4202a'); }, { d: 24 });
    const k = 3.5 / .381, prof = [[0, .027], [.02, .030], [.07, .050], [.114, .0605], [.165, .053], [.21, .034], [.254, .0232], [.29, .0262], [.342, .0323], [.366, .024], [.381, .006]];
    m.loft(prof.map(([y, r]) => [...Array(12)].map((_, i) => { const a = i * TAU / 12; return [r * k * Math.cos(a), y * k, r * k * Math.sin(a)]; })), 'smalto', { end: 'smalto' });
    m.mat('boccia', g => { g.fill('#1c4a9c', .1, 0); for (const [u, v] of [[.42, .62], [.56, .62], [.49, .46]]) g.oval(u, v, .045, .05, '#0a0a0c'); }, 2, 1, { d: 30 }); sphere(m, [1.25, .72, .3], .72, 'boccia', 16, 10);
    m.proj('scritta', 'z', -4.4, .1, 4.4, 1.3, g => { g.fill('#101a33', .03, .1); g.rect(-4.4, .1, 4.4, .18, '#ffd34d'); g.rect(-4.4, 1.22, 4.4, 1.3, '#ffd34d'); g.text('BOWLING OLTREMARE', 0, .7, .52, '#ffffff', 'italic bold'); }, { d: 40 }); m.mat('retro', '#1b1d21', 1, 1); m.box(2.3, .1, -.12, 11.1, 1.3, .06, { all: 'retro' });
    m.quad([[2.3, 1.3, .07], [11.1, 1.3, .07], [11.1, .1, .07], [2.3, .1, .07]].map(p => p), 'retro', [6, .7, -9]);
    const t = m.mats.scritta.r; m.cur.quads.push({ p: [[2.3, 1.3, .08], [11.1, 1.3, .08], [11.1, .1, .08], [2.3, .1, .08]], uv: [[t.x + .1, t.y + .1], [t.x + t.w - .1, t.y + .1], [t.x + t.w - .1, t.y + t.h - .1], [t.x + .1, t.y + t.h - .1]] });
    for (const x of [3, 6.7, 10.4]) m.bar([x, 0, -.4], [x, 1.2, -.1], .05, 'retro');
  }

  // a rack of cues on the wall, chalk and triangle on its shelf; z 0 is the wall, the front looks to +z
  function rack(m) {
    m.mat('noce', wood('#5a3420'), 1, 1); m.mat('acero', '#d9ac6a', .3, 1.5); m.mat('scuro', '#26150f', .3, .5); m.mat('gesso', '#2f79b8', .2, .2); m.mat('nero', black, .3, .3);
    m.box(-.55, .55, 0, .55, .67, .13, { all: 'noce' }); m.box(-.55, 1.72, 0, .55, 1.82, .1, { all: 'noce' }); m.box(-.55, .5, 0, .55, 1.95, .025, { all: 'noce' });
    for (let i = 0; i < 6; i++) { if (i === 3) continue; const x = -.42 + i * .168; m.bar([x, .68, .07], [x, 1.2, .066], .032, 'scuro'); m.bar([x, 1.2, .066], [x, 2.12, .06], .018, 'acero'); }
    for (const x of [-.47, .3]) m.box(x, .67, .02, x + .04, .7, .06, { all: 'gesso' });
    m.bar([-.02, 1.9, .04], [.17, 1.9, .04], .02, 'nero'); m.bar([-.02, 1.9, .04], [.075, 1.74, .04], .02, 'nero'); m.bar([.17, 1.9, .04], [.075, 1.74, .04], .02, 'nero');
  }
  // three framed posters of the hall
  function posters(m) {
    m.mat('cornice', '#1b1512', .5, .5);
    const put = (n, x, paint) => { m.proj(n, 'z', x - .42, .9, x + .42, 2.1, paint, { d: 60 }); m.box(x - .46, .86, 0, x + .46, 2.14, .03, { all: 'cornice' }); const t = m.mats[n].r; m.cur.quads.push({ p: [[x - .42, 2.1, .035], [x + .42, 2.1, .035], [x + .42, .9, .035], [x - .42, .9, .035]], uv: [[t.x + .05, t.y + .05], [t.x + t.w - .05, t.y + .05], [t.x + t.w - .05, t.y + t.h - .05], [t.x + .05, t.y + t.h - .05]] }); };
    put('p1', -1.15, g => { g.fill('#d9b04a', .03, .1); g.oval(-1.15, 1.42, .27, .27, '#17191c'); g.oval(-1.15, 1.46, .11, .11, '#f1eddd'); g.text('8', -1.15, 1.46, .2, '#17191c', 'bold'); g.text('PALLA OTTO', -1.15, 1.92, .095, '#7c1d16', 'bold'); g.text('GIOVEDÌ', -1.15, 1.02, .1, '#3a2a18', 'bold'); });
    put('p2', 0, g => { g.fill('#b8322a', .03, .1); g.poly([[-.1, 1.2], [.1, 1.2], [.07, 1.55], [.035, 1.68], [.05, 1.78], [0, 1.83], [-.05, 1.78], [-.035, 1.68], [-.07, 1.55]], '#f4efe2'); g.rect(-.05, 1.62, .05, 1.65, '#b8322a'); g.oval(.22, 1.3, .13, .13, '#1c3f86'); g.text('STRIKE!', 0, 1.97, .14, '#ffd34d', 'italic bold'); g.text('BOWLING', 0, 1.02, .1, '#f4efe2', 'bold'); });
    put('p3', 1.15, g => { g.fill('#1d4f8a', .03, .1); for (const [r, c] of [[.3, '#101317'], [.25, '#e2d3a8'], [.2, '#b3262b'], [.15, '#e2d3a8'], [.1, '#1d7a46'], [.04, '#b3262b']]) g.oval(1.15, 1.44, r, r, c); g.text('301', 1.15, 1.95, .16, '#ffffff', 'bold'); g.text('FRECCETTE', 1.15, 1.0, .1, '#ffd34d', 'bold'); });
  }

  const one = id => ({ ['entity/sala/' + id]: {} });
  const defs = { sala_pista: [lane, 1024, 40, one('pista')], sala_birillo: [pin, 128, 180, one('birillo')], sala_palla: [ball, 128, 126, balls], sala_biliardo: [pool, 512, 50, one('biliardo')], sala_stecca: [cue, 256, 120, one('stecca')], sala_gabbia: [cage, 512, 24, one('gabbia')], sala_mazza: [bat, 256, 160, one('mazza')], sala_bersaglio: [board, 512, 40, one('bersaglio')], sala_freccia: [dart, 64, 300, { 'entity/sala/freccia_rossa': { ala: '#c4202a' }, 'entity/sala/freccia_blu': { ala: '#1f4fae' } }], sala_biliardino: [foosball, 512, 40, one('biliardino')], sala_canestro: [hoops, 512, 40, one('canestro')], sala_insegna: [sign, 512, 24, { 'entity/mezzi/sala_insegna': {} }], sala_rastrelliera: [rack, 256, 60, { 'entity/mezzi/sala_rastrelliera': {} }], sala_manifesti: [posters, 256, 60, { 'entity/mezzi/sala_manifesti': {} }] };
  return async (ids = Object.keys(defs), save = true) => { const r = []; for (const id of ids) { const [make, size, dense, liveries] = defs[id]; r.push(await build({ id, module: "leisure", size, dense, liveries, make: m => { const plain = m.mat.bind(m); m.mat = (n, p, ...o) => plain(n, typeof p === "function" && p.length === 1 ? (g, q) => p(g) : p, ...o); make(m); } }, save)); } return r; };
})();
