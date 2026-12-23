// Petrol pumps, price totem and speed camera. Metres; +z looks at the road.
window.NapuliStrada = (() => {
  const { build, shade, rnd } = window.NapuliMesh;
  const steel = '#a4abb0', black = '#1b1e21';

  function pumps(m) {
    m.mat('muro', '#8f9396', 1, .3); m.mat('acciaio', steel, .5, 1); m.mat('nero', black, .5, .5); m.mat('gomma', '#141517', .3, 1.2); m.mat('tetto', '#d9dcdd', 2, 1, { d: 12 });
    m.mat('giallo', g => { g.fill('#e2b52c', .05); for (let x = 0; x < 6; x += .3) g.poly([[x, 0], [x + .15, 0], [x + .27, .12], [x + .12, .12]], '#1c1c1c'); }, 6, .12);
    m.mat('luce', '#f4f6ee', .6, .3);
    m.mat('colonna', (g, p) => { g.fill('#e4e6e6', .04, .05); g.rect(0, 0, 9, .5, p.main); g.rect(0, .5, 9, .54, p.band); }, .3, 3.5);
    // front of a dispenser: display, three grades, brand
    m.mat('fronte', (g, p) => {
      g.fill('#e9ebea', .03, .05); g.rect(0, 1.36, .86, 1.62, p.main); g.rect(0, 1.33, .86, 1.36, p.band); g.text(p.name, .43, 1.49, Math.min(.15, .82 / p.name.length), '#ffffff', 'bold');
      g.rect(.1, .98, .76, 1.28, '#2a2f33'); g.rect(.13, 1.14, .73, 1.25, '#aebca2'); g.rect(.13, 1.01, .73, 1.11, '#aebca2'); g.text('0,00', .58, 1.195, .1, '#20261f', 'bold'); g.text('0,00', .58, 1.06, .1, '#20261f', 'bold'); g.text('€', .22, 1.195, .09, '#20261f', 'bold'); g.text('L', .22, 1.06, .09, '#20261f', 'bold');
      [['#2f8a4a', 'SP'], ['#22262a', 'D'], ['#1f5fae', 'D+']].forEach(([c, t], i) => { g.rect(.1 + i * .23, .84, .3 + i * .23, .94, c); g.text(t, .2 + i * .23, .89, .085, '#ffffff', 'bold'); });
      g.rect(.06, .1, .8, .76, '#cfd3d3'); g.rect(.06, .42, .8, .44, '#b5baba'); g.rect(0, 0, .86, .08, '#4a4f53');
    }, .86, 1.62, { d: 96 });
    m.mat('fianco', (g, p) => { g.fill('#dfe2e1', .04, .06); g.rect(0, 1.36, 9, 1.62, p.main); g.rect(0, 1.33, 9, 1.36, p.band); g.rect(.05, .1, .37, 1.25, '#d2d6d5'); g.rect(0, 0, 9, .08, '#4a4f53'); }, .42, 1.62);
    m.mat('cassa', (g, p) => { g.fill('#3a4046', .04, .05); g.rect(.04, .74, .46, 1.3, '#545c63'); g.rect(.09, 1.02, .41, 1.24, '#8fc4d8'); g.text('SELF', .25, 1.185, .1, '#12324a', 'bold'); g.text('24 H', .25, 1.075, .1, '#12324a', 'bold');
      for (let i = 0; i < 3; i++) for (let j = 0; j < 4; j++) g.rect(.1 + i * .055, .78 + j * .05, .14 + i * .055, .81 + j * .05, '#e5e7e6'); g.rect(.29, .88, .41, .91, '#101214'); g.rect(.29, .8, .41, .84, '#2f8a4a'); g.rect(0, 1.34, .5, 1.5, p.main); }, .5, 1.5, { d: 90 });
    m.proj('fascia', 'z', -4, 3.62, 4, 4.12, (g, p) => { g.fill(p.main, .02, .12); g.rect(-4, 3.62, 4, 3.68, p.band); g.rect(-4, 4.06, 4, 4.12, '#f2f3f1'); g.text(p.full, 0, 3.875, .27, '#ffffff', 'italic bold'); logo(g, p, -2.35, 3.875, .15); logo(g, p, 2.35, 3.875, .15); }, { d: 30 });
    m.mat('bordo', (g, p) => { g.fill(p.main, .02, .12); g.rect(0, 0, 9, .06, p.band); g.rect(0, .44, 9, .5, '#f2f3f1'); }, 2, .5);
    // island
    m.box(-2.55, 0, -.5, 2.55, .16, .5, { all: 'muro', u: 'muro', d: null }); m.box(-2.56, .03, .5, 2.56, .15, .505, { b: 'giallo', all: null }); m.box(-2.56, .03, -.505, 2.56, .15, -.5, { f: 'giallo', all: null });
    for (const s of [-1, 1]) {
      const x = s * 1.02;
      m.box(x - .43, .16, -.24, x + .43, 1.78, .24, { all: 'fianco', f: 'fronte', b: 'fronte', u: 'nero', d: null });
      m.box(x - .47, 1.78, -.28, x + .47, 1.84, .28, 'nero');
      // nozzles on both flanks with their hoses
      for (const e of [-1, 1]) for (const z of [-.12, .12]) {
        const hx = x + e * .43;
        m.box(Math.min(hx, hx + e * .05), .92, z - .05, Math.max(hx, hx + e * .05), 1.2, z + .05, { all: 'nero' });
        m.box(hx + e * .05 - .03, .98, z - .025, hx + e * .05 + .05, 1.16, z + .025, { all: z < 0 ? 'verde' : 'nero' }, { z: e * 14, at: [hx, 1.05, z] });
        const pts = [[hx + e * .07, .99, z], [hx + e * .13, .62, z], [hx + e * .11, .34, z], [hx + e * .05, .3, z], [hx + e * .015, .55, z], [hx + e * .012, 1.6, z]];
        for (let i = 0; i + 1 < pts.length; i++) m.bar(pts[i], pts[i + 1], .028, 'gomma', 5);
      }
      // columns of the roof
      m.box(s * 2.02 - .13, .16, -.13, s * 2.02 + .13, 3.62, .13, { all: 'colonna', u: null, d: null });
      m.box(s * 2.02 - .22, .16, -.22, s * 2.02 + .22, .24, .22, 'nero');
    }
    // the machine that takes the banknotes, a bin and the extinguisher
    m.box(-.25, .16, -.18, .25, 1.66, .18, { all: 'nero', f: 'cassa', b: 'cassa' }); m.box(-.28, 1.66, -.22, .28, 1.71, .22, 'acciaio');
    m.tube('y', [2.38, .16, .2], .1, .5, 8, 'rosso', 'nero'); m.tube('y', [2.38, .66, .2], .04, .09, 6, 'nero', 'nero');
    m.box(-2.46, .16, .02, -2.2, .72, .3, { all: 'verde', u: 'nero' });
    // roof
    m.box(-4, 3.62, -2.3, 4, 4.12, 2.3, { all: 'bordo', f: 'fascia', b: 'fascia', u: 'tetto', d: 'tetto' });
    for (const x of [-2.9, -1.02, 1.02, 2.9]) for (const z of [-1.2, 1.2]) m.box(x - .3, 3.585, z - .15, x + .3, 3.625, z + .15, { all: 'acciaio', d: 'luce' });
  }
  function logo(g, p, x, y, r) {
    g.oval(x, y, r, r, '#ffffff');
    if (p.mark === 'monte') { g.poly([[x - r * .72, y - r * .45], [x - r * .16, y + r * .4], [x + r * .16, y + r * .4], [x + r * .72, y - r * .45]], p.main); g.poly([[x - r * .16, y + r * .4], [x + r * .16, y + r * .4], [x + r * .1, y + r * .05], [x, y - r * .1], [x - r * .08, y + r * .1]], p.band); }
    else if (p.mark === 'onda') for (const k of [-.32, 0, .32]) g.poly([[x - r * .7, y + r * (k - .06)], [x - r * .35, y + r * (k + .14)], [x, y + r * (k - .06)], [x + r * .35, y + r * (k + .14)], [x + r * .7, y + r * (k - .06)], [x + r * .35, y + r * (k - .02)], [x, y + r * (k - .2)], [x - r * .35, y + r * (k - .02)]], p.main);
    else { g.poly([[x, y + r * .7], [x + r * .45, y - r * .1], [x + r * .28, y - r * .5], [x, y - r * .66], [x - r * .28, y - r * .5], [x - r * .45, y - r * .1]], p.main); g.poly([[x, y + r * .2], [x + r * .2, y - r * .2], [x, y - r * .5], [x - r * .2, y - r * .2]], p.band); }
  }
  function totem(m) {
    m.mat('grigio', '#c9cdce', .3, 3); m.mat('nero', black, .5, .5); m.mat('muro', '#8f9396', .8, .3);
    m.proj('faccia', 'z', -.62, .9, .62, 4.3, (g, p) => {
      g.fill(p.main, .02, .06); g.rect(-.62, 3.02, .62, 3.08, p.band); logo(g, p, 0, 3.72, .4); g.text(p.name, 0, 3.2, Math.min(.2, 1.25 / p.name.length), '#ffffff', 'bold');
      [['Benzina', 'verde', 2.62], ['Gasolio', 'nero', 2.06], ['Speciale', 'blu', 1.5]].forEach(([t, k, y], i) => { g.rect(-.54, y - .24, .54, y + .24, '#101316'); g.text(t, -.27, y + .16, .12, '#ffffff', 'bold'); g.text(p.prices[i], .1, y - .06, .23, i === 0 ? '#7ee08a' : '#ffd05a', 'bold'); });
      g.text('SELF 24 H', 0, 1.08, .15, '#ffffff', 'bold');
    }, { d: 72 });
    m.box(-.7, 0, -.24, .7, .14, .24, { all: 'muro', d: null }); for (const s of [-1, 1]) m.box(s * .45 - .05, .14, -.05, s * .45 + .05, .9, .05, 'grigio');
    m.box(-.62, .9, -.12, .62, 4.3, .12, { all: 'grigio', f: 'faccia', b: 'faccia' });
  }
  function velox(m) {
    m.mat('palo', '#8a9095', .2, 1); m.mat('muro', '#9a9d9f', .6, .2); m.mat('nero', black, .5, .5); m.mat('vetro', '#28333c', .3, .3);
    m.mat('arancio', g => { g.fill('#e2691f', .04, .08); g.rect(0, 0, 9, .05, '#b84f12'); g.rect(0, .78, 9, .82, '#b84f12'); }, .6, .85);
    m.mat('testa', g => { g.fill('#e2691f', .04, .08); g.rect(0, 0, .46, .05, '#b84f12'); g.oval(.23, .56, .13, .13, '#1a1d20'); g.oval(.23, .56, .095, .095, '#34424d'); g.oval(.2, .6, .03, .03, '#b9d3df'); g.rect(.07, .24, .39, .37, '#1a1d20'); g.rect(.09, .26, .37, .35, '#f2ecd2'); g.rect(.05, .1, .41, .17, '#ffffff'); g.text('POLIZIA', .23, .135, .05, '#20407a', 'bold'); }, .46, .85, { d: 60 });
    m.box(-.3, 0, -.3, .3, .1, .3, { all: 'muro', d: null }); m.box(-.09, .1, -.09, .09, 1.02, .09, 'palo');
    m.box(-.23, 1.02, -.3, .23, 1.87, .3, { all: 'arancio', f: 'testa', b: 'testa', u: 'nero' }); m.box(-.26, 1.87, -.34, .26, 1.91, .34, 'nero');
  }
  function warning(m) {
    m.mat('palo', '#9aa0a4', .1, 1); m.mat('retro', '#9aa0a4', .8, .8);
    // back to back: a sheet towards the traffic, grey behind
    m.proj('limite', 'z', -.36, 2.55, .36, 3.27, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); g.oval(0, 2.91, .35, .35, '#c22026', 40); g.oval(0, 2.91, .26, .26, '#f4f4f0', 40); g.text('50', 0, 2.9, .27, '#17191b', 'bold'); }, { d: 70 });
    m.proj('dietro', 'z', -.36, 2.55, .36, 3.27, g => { g.g.clearRect(g.r.x, g.r.y, g.r.w, g.r.h); g.oval(0, 2.91, .35, .35, '#8d9397', 40); }, { d: 30 });
    m.proj('avviso', 'z', -.6, 1.62, .6, 2.48, g => { g.fill('#f4f4f0', .01, .02); for (const [a, b, c, d] of [[-.6, 1.62, .6, 1.645], [-.6, 2.455, .6, 2.48], [-.6, 1.62, -.575, 2.48], [.575, 1.62, .6, 2.48]]) g.rect(a, b, c, d, '#1b1d1f'); g.text('CONTROLLO', 0, 2.34, .115, '#17191b', 'bold'); g.text('ELETTRONICO', 0, 2.2, .115, '#17191b', 'bold'); g.text('DELLA VELOCITA\'', 0, 2.06, .1, '#17191b', 'bold');
      g.rect(-.17, 1.7, .17, 1.94, '#17191b'); g.oval(-.03, 1.82, .08, .08, '#f4f4f0'); g.oval(-.03, 1.82, .045, .045, '#17191b'); g.rect(.08, 1.87, .14, 1.91, '#f4f4f0'); }, { d: 70 });
    m.tube('y', [0, 0, 0], .035, 3.2, 8, 'palo', 'palo');
    m.quad([[-.36, 3.27, .05], [.36, 3.27, .05], [.36, 2.55, .05], [-.36, 2.55, .05]], 'limite', [0, 2.9, -9]); m.quad([[.36, 3.27, .045], [-.36, 3.27, .045], [-.36, 2.55, .045], [.36, 2.55, .045]], 'dietro', [0, 2.9, 9]);
    m.box(-.6, 1.62, .04, .6, 2.48, .06, { all: 'retro', b: 'avviso' });
  }
  const V = 'entity/mezzi/', brands = [
    { name: 'VESUVIO', full: 'VESUVIO PETROLI', main: '#b8262c', band: '#f0b429', mark: 'monte', prices: ['1,729', '1,649', '1,839'] },
    { name: 'PARTENOPE', full: 'PARTENOPE', main: '#1c5a9e', band: '#5fc1e8', mark: 'onda', prices: ['1,719', '1,659', '1,829'] },
    { name: 'SIRENA', full: 'SIRENA GAS', main: '#1f7a4c', band: '#f2d24a', mark: 'goccia', prices: ['1,739', '1,639', '1,849'] }];
  const defs = {}; const extra = m => { m.mat('verde', '#2f8a4a', .3, .6); m.mat('rosso', '#c0282c', .7, .6); };
  brands.forEach((b, i) => { defs['distributore_' + i] = [m => { extra(m); pumps(m); }, 512, 30, { [V + 'distributore_' + i]: b }]; defs['totem_benzina_' + i] = [totem, 512, 30, { [V + 'totem_benzina_' + i]: b }]; });
  defs.autovelox = [velox, 128, 40, { [V + 'autovelox']: {} }]; defs.autovelox_cartello = [warning, 256, 40, { [V + 'autovelox_cartello']: {} }];
  return async (ids = Object.keys(defs), save = true) => { const r = []; for (const id of ids) { const [make, size, dense, liveries] = defs[id]; r.push(await build({ id, module: 'daily-life', size, dense, liveries, make: m => { const plain = m.mat.bind(m); m.mat = (n, p, ...o) => plain(n, typeof p === 'function' && p.length === 1 ? (g, q) => p(g) : p, ...o); make(m); } }, save)); } return r; };
})();
