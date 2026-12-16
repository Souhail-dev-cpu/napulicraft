// Hand-held 3D models of the street weapons. Same space and hand transforms as before (displays.json), new shapes and textures.
// Blades and clubs stand along Y (grip at the bottom) and are tilted -45 degrees; guns point along +X.
window.NapuliWeapons = (() => {
  const { metal, wood, flat, text, shade, rnd } = window.NapuliKit;
  const STEEL = '#aab2b8', GUN = '#34383c', BLACK = '#1d1f21';
  const brushed = c => (g, w, h) => { for (let y = 0; y < h; y++) { const l = .94 + rnd() * .1; for (let x = 0; x < w; x++) { g.fillStyle = shade(c, l + (x === 0 ? .12 : 0) + (rnd() - .5) * .04); g.fillRect(x, y, 1, 1); } } };
  const blade = (g, w, h) => { for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) { const l = x < w * .3 ? 1.22 : x < w * .42 ? .78 : .98; g.fillStyle = shade(STEEL, l + (rnd() - .5) * .06); g.fillRect(x, y, 1, 1); } };
  const grip = c => (g, w, h) => { for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) { g.fillStyle = shade(c, (x + y) % 3 === 0 ? .72 : 1 + (rnd() - .5) * .08); g.fillRect(x, y, 1, 1); } };
  const rust = c => (g, w, h) => { metal(c, .1)(g, w, h); for (let i = 0; i < w * h / 10; i++) { g.fillStyle = shade('#8a4a22', .7 + rnd() * .5); g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 1 + Math.floor(rnd() * 2), 1); } };
  const TILT = { angle: [0, 0, -45], origin: [8, 8, 8] };
  const tilt = m => { for (const b of m.boxes) b.rot = TILT; };
  // near-round bars without extra rotations: three crossed boxes
  const barY = (m, n, r, y1, y2, f, cx = 8, cz = 8) => { m.box(n, [cx - r, y1, cz - r * .42], [cx + r, y2, cz + r * .42], f); m.box(n, [cx - r * .42, y1, cz - r], [cx + r * .42, y2, cz + r], f); m.box(n, [cx - r * .76, y1 + .01, cz - r * .76], [cx + r * .76, y2 - .01, cz + r * .76], f); };
  const barX = (m, n, r, x1, x2, cy, f, cz = 8) => { m.box(n, [x1, cy - r, cz - r * .42], [x2, cy + r, cz + r * .42], f); m.box(n, [x1, cy - r * .42, cz - r], [x2, cy + r * .42, cz + r], f); m.box(n, [x1 + .01, cy - r * .76, cz - r * .76], [x2 - .01, cy + r * .76, cz + r * .76], f); };
  const handle = { angle: [0, 0, -14], origin: [4.6, 9.4, 8] };

  const list = [
    { // compact semi-automatic: serrated slide, ejection port, sights, trigger guard, checkered grip, magazine floor plate
      id: 'pistola', make(m) {
        m.mat('slide', 48, 12, (g, w, h) => { brushed(GUN)(g, w, h); g.fillStyle = shade(GUN, .55); for (let x = 2; x < 13; x += 2) g.fillRect(x, 2, 1, h - 4); g.fillStyle = '#0c0d0e'; g.fillRect(22, 1, 8, 4); }, true).mat('slide_n', 48, 12, (g, w, h) => { brushed(GUN)(g, w, h); g.fillStyle = shade(GUN, .55); for (let x = 35; x < 46; x += 2) g.fillRect(x, 2, 1, h - 4); g.fillStyle = '#0c0d0e'; g.fillRect(18, 1, 8, 4); }, true).mat('steel', 16, 16, brushed(GUN)).mat('frame', 24, 24, metal(BLACK, .07)).mat('grip', 14, 24, grip('#2a2320'), true).mat('dark', 8, 8, flat('#08090a')).mat('dot', 4, 4, flat('#f2f2ea')).mat('brass', 4, 4, metal('#c79b3f', .05));
        m.box('carrello', [3.2, 10.2, 7.05], [14.2, 12.4, 8.95], { north: 'slide_n', south: 'slide', all: 'steel' }); m.box('dorso', [3.4, 12.4, 7.35], [14, 12.75, 8.65], 'steel'); m.box('fusto', [3.6, 9.2, 7.2], [13.6, 10.2, 8.8], 'frame'); m.box('guida', [9.6, 8.7, 7.35], [13.3, 9.2, 8.65], 'frame');
        barX(m, 'canna', .55, 14.2, 14.7, 11.4, 'steel'); m.box('bocca', [14.7, 11.1, 7.7], [14.75, 11.7, 8.3], 'dark'); m.box('mirino', [13.1, 12.75, 7.85], [13.7, 13.1, 8.15], { west: 'dot', all: 'steel' }); for (const z of [7.4, 8.3]) m.box('tacca', [3.7, 12.75, z], [4.3, 13.1, z + .3], { west: 'dot', all: 'steel' });
        m.box('cane', [2.7, 11, 7.75], [3.3, 12.2, 8.25], 'steel'); m.box('impugnatura', [3.3, 4.2, 7.1], [6.3, 9.6, 8.9], { north: 'grip', south: 'grip', all: 'frame' }, handle); m.box('tallone', [3.1, 3.9, 7], [6.6, 4.4, 9], 'frame', handle); m.box('coda', [2.6, 9, 7.4], [3.9, 9.9, 8.6], 'frame');
        m.box('ponticello_a', [6.6, 6.9, 7.7], [9.3, 7.3, 8.3], 'frame'); m.box('ponticello_b', [9, 6.9, 7.7], [9.45, 9.3, 8.3], 'frame'); m.box('grilletto', [7.5, 7.5, 7.8], [8, 9.3, 8.2], 'steel', { angle: [0, 0, 12], origin: [7.8, 9.2, 8] }); m.box('sicura', [4.6, 9.6, 8.95], [5.8, 10.1, 9.1], 'steel'); m.box('vite', [4.2, 7.2, 8.9], [4.7, 7.7, 9], 'brass', handle);
      }
    },
    { // snub revolver with a fluted cylinder and walnut grip
      id: 'revolver', make(m) {
        m.mat('steel', 24, 24, brushed('#7d858b')).mat('dark', 8, 8, flat('#0a0b0c')).mat('drum', 20, 16, (g, w, h) => { brushed('#8b9399')(g, w, h); g.fillStyle = '#50575c'; for (let y = 2; y < h; y += 5) g.fillRect(3, y, w - 6, 2); }, true).mat('wood', 16, 26, wood('#5b3217'), true).mat('brass', 4, 4, metal('#c79b3f', .05));
        barX(m, 'canna', .8, 9.8, 14.6, 11.2, 'steel'); m.box('bindella', [6.2, 11.9, 7.65], [14.4, 12.35, 8.35], 'steel'); m.box('estrattore', [9.8, 9.6, 7.6], [13.6, 10.4, 8.4], 'steel'); m.box('bocca', [14.6, 10.9, 7.7], [14.65, 11.5, 8.3], 'dark'); m.box('mirino', [13.5, 12.35, 7.85], [14.3, 12.9, 8.15], 'steel');
        m.box('tamburo', [6.6, 9.5, 6.9], [9.6, 11.9, 9.1], { north: 'drum', south: 'drum', all: 'steel' }); m.box('tamburo', [6.6, 9.9, 6.5], [9.6, 11.5, 9.5], { north: 'drum', south: 'drum', all: 'steel' }); for (const [y, z] of [[11.3, 8], [10.1, 8], [10.9, 7], [10.9, 9], [10.3, 7.1], [10.3, 8.9]]) m.box('camera', [6.5, y - .2, z - .2], [6.6, y + .2, z + .2], 'brass');
        m.box('castello', [5.2, 8.8, 7.4], [10, 9.5, 8.6], 'steel'); m.box('culatta', [5.1, 9.2, 7.3], [6.4, 12.1, 8.7], 'steel'); m.box('cane', [4.1, 11.2, 7.75], [5.3, 12.9, 8.25], 'steel', { angle: [0, 0, 24], origin: [5, 11.4, 8] }); m.box('cresta', [3.5, 12.5, 7.6], [4.5, 12.9, 8.4], 'steel', { angle: [0, 0, 24], origin: [5, 11.4, 8] });
        m.box('calcio', [3.4, 4.4, 7.1], [6, 9.6, 8.9], { north: 'wood', south: 'wood', all: 'wood' }, { angle: [0, 0, -20], origin: [5, 9, 8] }); m.box('calcio_fondo', [3, 4, 7], [6, 5, 9], 'wood', { angle: [0, 0, -20], origin: [5, 9, 8] }); m.box('vite', [4.5, 7, 8.9], [5, 7.5, 9], 'brass', { angle: [0, 0, -20], origin: [5, 9, 8] });
        m.box('ponticello_a', [6.4, 6.6, 7.75], [9, 7, 8.25], 'steel'); m.box('ponticello_b', [8.8, 6.6, 7.75], [9.2, 8.9, 8.25], 'steel'); m.box('grilletto', [7.3, 7.1, 7.8], [7.7, 8.9, 8.2], 'steel', { angle: [0, 0, 10], origin: [7.5, 8.8, 8] });
      }
    },
    { // short carbine: wooden stock, receiver with bolt, curved magazine, front sight
      id: 'carabina', make(m) {
        m.mat('steel', 32, 16, brushed(GUN)).mat('wood', 44, 18, wood('#6b3f20')).mat('mag', 14, 22, (g, w, h) => { metal('#26292c', .06)(g, w, h); g.fillStyle = '#15171a'; for (let x = 3; x < w; x += 4) g.fillRect(x, 2, 1, h - 4); }, true).mat('dark', 8, 8, flat('#08090a')).mat('rubber', 8, 12, metal('#171717', .08));
        m.box('calcio', [.9, 7.6, 7.35], [4.9, 10, 8.65], 'wood', { angle: [0, 0, 5], origin: [5, 9.8, 8] }); m.box('calciolo', [.4, 7.2, 7.3], [.95, 10.1, 8.7], 'rubber', { angle: [0, 0, 5], origin: [5, 9.8, 8] }); m.box('nasello', [2.2, 9.9, 7.5], [4.9, 10.4, 8.5], 'wood', { angle: [0, 0, 5], origin: [5, 9.8, 8] });
        m.box('castello', [4.7, 9.2, 7.25], [9.6, 11.1, 8.75], 'steel'); m.box('coperchio', [4.9, 11.1, 7.5], [9.5, 11.5, 8.5], 'steel'); m.box('finestra', [6.6, 10.2, 8.75], [8.6, 10.9, 8.8], 'dark'); m.box('otturatore', [7.8, 10.35, 8.8], [8.2, 10.75, 9.9], 'steel');
        m.box('astina', [9.6, 9.1, 7.2], [13, 10.5, 8.8], 'wood'); m.box('copricanna', [9.6, 10.5, 7.4], [12.6, 11.1, 8.6], 'wood'); barX(m, 'canna', .36, 12.6, 15.6, 10.3, 'steel'); barX(m, 'presa_gas', .3, 12.6, 14, 11, 'steel'); m.box('spegnifiamma', [15.2, 9.85, 7.55], [15.9, 10.75, 8.45], 'steel'); m.box('mirino', [14.2, 10.6, 7.85], [14.6, 12, 8.15], 'steel'); m.box('tacca', [9, 11.5, 7.6], [9.8, 11.95, 8.4], 'steel');
        m.box('caricatore', [7, 5.6, 7.45], [8.9, 9.3, 8.55], { north: 'mag', south: 'mag', all: 'mag' }, { angle: [0, 0, 16], origin: [8, 9, 8] }); m.box('impugnatura', [4.9, 6.2, 7.4], [6.3, 9.4, 8.6], 'wood', { angle: [0, 0, -18], origin: [5.8, 9.2, 8] }); m.box('ponticello', [5.9, 7.6, 7.75], [7.4, 7.9, 8.25], 'steel'); m.box('grilletto', [6.4, 7.9, 7.85], [6.7, 9.2, 8.15], 'steel'); for (const x of [1.6, 12.2]) m.box('cinghia', [x, x < 5 ? 7 : 8.7, 7.7], [x + .6, x < 5 ? 7.6 : 9.1, 8.3], 'steel');
      }
    },
    { // switchblade: ground edge, bolster, horn scales with brass pins
      id: 'coltello', make(m) {
        m.mat('blade', 12, 40, blade, true).mat('steel', 12, 12, brushed(STEEL)).mat('horn', 16, 30, (g, w, h) => { metal('#4a2c1a', .16)(g, w, h); g.fillStyle = '#b98a55'; for (let i = 0; i < 14; i++) g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 1, 3); }, true).mat('brass', 6, 6, metal('#c79b3f', .05));
        m.box('lama', [7.2, 7.4, 7.86], [8.9, 13.6, 8.14], { north: 'blade', south: 'blade', all: 'steel' }); m.box('filo', [8.9, 7.8, 7.94], [9.15, 13.2, 8.06], 'steel'); m.box('punta1', [7.2, 13.6, 7.88], [8.6, 14.6, 8.12], 'steel'); m.box('punta2', [7.2, 14.6, 7.9], [8.1, 15.3, 8.1], 'steel'); m.box('punta3', [7.2, 15.3, 7.93], [7.6, 15.8, 8.07], 'steel');
        m.box('guardia', [6.6, 6.9, 7.5], [9.6, 7.5, 8.5], 'brass'); m.box('collare', [7, 6.2, 7.4], [9.1, 6.9, 8.6], 'steel'); m.box('manico', [6.9, 1.8, 7.45], [9.1, 6.2, 8.55], { north: 'horn', south: 'horn', all: 'horn' }); m.box('pancia', [6.7, 2.8, 7.55], [9.3, 5, 8.45], 'horn'); m.box('pomo', [7, 1.2, 7.4], [9, 1.9, 8.6], 'brass'); for (const y of [2.8, 5]) m.box('rivetto', [7.8, y, 7.35], [8.2, y + .4, 8.65], 'brass'); m.box('pulsante', [8.3, 5.6, 8.55], [8.7, 6, 8.8], 'steel');
        tilt(m);
      }
    },
    { // police baton: matte rubber, ribbed grip, wrist strap
      id: 'manganello', make(m) {
        m.mat('rubber', 16, 48, metal('#17181a', .1)).mat('ribs', 12, 28, (g, w, h) => { metal('#202225', .06)(g, w, h); g.fillStyle = '#0b0c0d'; for (let y = 1; y < h; y += 3) g.fillRect(0, y, w, 1); }).mat('strap', 8, 24, metal('#3a2a1c', .1)).mat('steel', 8, 8, brushed(STEEL));
        barY(m, 'asta', .85, 5.6, 15.4, 'rubber'); barY(m, 'punta', .7, 15.4, 15.9, 'rubber'); barY(m, 'anello', 1.15, 5.1, 5.7, 'steel'); barY(m, 'impugnatura', .95, .9, 5.1, 'ribs'); barY(m, 'pomo', 1.15, .3, 1, 'rubber'); m.box('laccio', [8.9, .8, 7.8], [9.2, 4, 8.2], 'strap'); m.box('laccio', [9.2, .5, 7.8], [9.9, .9, 8.2], 'strap'); m.box('laccio', [9.9, .8, 7.8], [10.2, 3.6, 8.2], 'strap'); m.box('laccio', [9.1, 3.6, 7.8], [10.2, 4, 8.2], 'strap');
        tilt(m);
      }
    },
    { // curved sabre: stepped blade, fuller, brass knuckle guard
      id: 'sciabola', make(m) {
        m.mat('blade', 10, 48, blade, true).mat('steel', 12, 12, brushed(STEEL)).mat('brass', 12, 12, metal('#c79b3f', .07)).mat('leather', 12, 24, (g, w, h) => { metal('#2b1a14', .1)(g, w, h); g.fillStyle = '#c79b3f'; for (let y = 2; y < h; y += 4) g.fillRect(0, y, w, 1); });
        [[0, 5.2, 8.2, 1.35], [.1, 8.2, 10.4, 1.3], [.3, 10.4, 12.2, 1.2], [.6, 12.2, 13.7, 1.05], [1, 13.7, 14.8, .85], [1.4, 14.8, 15.6, .55]].forEach(([dx, a, b, w]) => { m.box('lama', [7.2 + dx, a, 7.88], [7.2 + dx + w, b, 8.12], { north: 'blade', south: 'blade', all: 'steel' }); m.box('dorso', [7.15 + dx, a, 7.8], [7.4 + dx, b, 8.2], 'steel'); });
        m.box('guardia', [6.2, 4.6, 7.2], [9.9, 5.2, 8.8], 'brass'); m.box('arco', [9.5, 1.2, 7.7], [9.9, 4.8, 8.3], 'brass'); m.box('arco_basso', [8.3, .7, 7.7], [9.8, 1.2, 8.3], 'brass'); m.box('quillone', [5.7, 4.5, 7.6], [6.4, 5.4, 8.4], 'brass'); barY(m, 'impugnatura', .72, 1.2, 4.6, 'leather', 7.9); barY(m, 'pomo', .95, .5, 1.3, 'brass', 7.9);
        tilt(m);
      }
    },
    { // crowbar: hexagonal bar, hooked claw with a split, flat pry end, chipped red paint
      id: 'spranga', make(m) {
        m.mat('paint', 14, 56, (g, w, h) => { metal('#a3231c', .08)(g, w, h); for (let i = 0; i < 40; i++) { g.fillStyle = shade('#70757a', .7 + rnd() * .4); g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 1, 1 + Math.floor(rnd() * 3)); } }).mat('steel', 12, 16, rust('#7b8085'));
        barY(m, 'barra', .55, 1.8, 13.4, 'paint'); m.box('paletta', [7.3, .9, 7.5], [8.7, 1.9, 8.5], 'steel'); m.box('taglio', [7, .3, 7.7], [9, .9, 8.3], 'steel'); m.box('curva1', [7.2, 13.3, 7.5], [8.4, 14.4, 8.5], 'paint'); m.box('curva2', [6.4, 13.9, 7.5], [7.7, 14.9, 8.5], 'paint'); m.box('curva3', [5.5, 13.8, 7.5], [6.6, 14.7, 8.5], 'steel'); for (const z of [7.35, 8.15]) m.box('unghia', [4.9, 12.8, z], [5.7, 14.1, z + .5], 'steel');
        tilt(m);
      }
    },
    { // wooden street club: turned handle, tape, dents, nails
      id: 'mazza_da_strada', make(m) {
        m.mat('wood', 22, 52, (g, w, h) => { for (let x = 0; x < w; x++) { const l = .92 + rnd() * .14; for (let y = 0; y < h; y++) { g.fillStyle = shade('#b07b42', l + (rnd() - .5) * .05); g.fillRect(x, y, 1, 1); } } g.fillStyle = '#7c5126'; for (let i = 0; i < 16; i++) g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 1, 4); }).mat('tape', 14, 22, (g, w, h) => { metal('#222426', .06)(g, w, h); g.fillStyle = '#3b3f43'; for (let y = -w; y < h; y += 4) for (let x = 0; x < w; x++) g.fillRect(x, y + x, 1, 1); }).mat('nail', 6, 6, brushed('#8d9499'));
        barY(m, 'testa', 1.55, 9.6, 14.6, 'wood'); barY(m, 'cima', 1.3, 14.6, 15.3, 'wood'); barY(m, 'cima', .9, 15.3, 15.6, 'wood'); barY(m, 'corpo', 1.25, 7.4, 9.6, 'wood'); barY(m, 'collo', .95, 5.4, 7.4, 'wood'); barY(m, 'impugnatura', .75, 1.7, 5.4, 'tape'); barY(m, 'pomo', 1.1, 1, 1.8, 'wood');
        for (const [y, z, x] of [[11, 6.1, 7.8], [13, 6.1, 8.3], [12, 9.5, 7.6], [10.4, 9.5, 8.3]]) m.box('chiodo', [x, y, z], [x + .28, y + .28, z + .42], 'nail'); for (const [x, y] of [[6, 12.6], [9.5, 11.4], [9.5, 13.6]]) m.box('chiodo', [x, y, 7.9], [x + .48, y + .28, 8.2], 'nail');
        tilt(m);
      }
    },
    { // brass knuckles: four rings, palm rest
      id: 'tirapugni', make(m) {
        m.mat('brass', 28, 28, (g, w, h) => { metal('#b8892f', .08)(g, w, h); g.fillStyle = '#f0cf7a'; for (let i = 0; i < 18; i++) g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 2, 1); }).mat('edge', 12, 12, metal('#8b6420', .08));
        for (let i = 0; i < 4; i++) { const x = 2.6 + i * 2.7; m.box('anello_su', [x + .4, 9.8, 7.4], [x + 2.5, 10.7, 8.6], 'brass'); m.box('anello_giu', [x + .4, 7, 7.45], [x + 2.5, 7.8, 8.55], 'brass'); m.box('anello_sx', [x - .05, 7.5, 7.45], [x + .65, 10.1, 8.55], 'brass'); m.box('anello_dx', [x + 2.25, 7.5, 7.45], [x + 2.95, 10.1, 8.55], 'brass'); m.box('nocca', [x + .7, 10.7, 7.6], [x + 2.2, 11.2, 8.4], 'edge'); }
        m.box('ponte', [4.4, 5.6, 7.5], [5.4, 7.2, 8.5], 'brass'); m.box('ponte', [10.6, 5.6, 7.5], [11.6, 7.2, 8.5], 'brass'); m.box('palmo', [3.4, 4, 7.4], [12.6, 5.8, 8.6], 'brass'); m.box('palmo_fondo', [4.4, 3.4, 7.5], [11.6, 4, 8.5], 'edge');
      }
    },
    { // rubber slipper, mamma's favourite: shaped sole, heel, two crossed straps, worn footbed
      id: 'ciabatta', make(m) {
        m.mat('sole', 48, 18, metal('#1d3f78', .06)).mat('bed', 48, 18, (g, w, h) => { metal('#2f63ad', .05)(g, w, h); g.fillStyle = '#27528f'; for (let x = 2; x < w; x += 3) for (let y = 2; y < h; y += 3) g.fillRect(x, y, 1, 1); g.fillStyle = '#5b86c2'; g.beginPath(); g.ellipse(w * .2, h / 2, 6, 5, 0, 0, 7); g.ellipse(w * .74, h / 2, 8, 6, 0, 0, 7); g.fill(); }, true).mat('strap', 24, 12, (g, w, h) => { metal('#e8e4da', .04)(g, w, h); g.fillStyle = '#c9363e'; g.fillRect(0, h * .4, w, 2); }, true).mat('side', 12, 12, metal('#d8d3c7', .05));
        m.box('suola', [3.6, 4.8, 6.3], [12.9, 5.5, 9.6], { up: 'bed', all: 'sole' }); m.box('tallone', [3.1, 4.8, 6.7], [3.7, 5.5, 9.2], 'sole'); m.box('punta', [12.9, 4.8, 6.7], [13.5, 5.45, 9.3], 'sole'); m.box('pianta', [8.6, 4.8, 6], [12.2, 5.45, 9.9], 'sole'); m.box('rialzo', [3.3, 4.5, 6.6], [6, 4.85, 9.3], 'sole'); m.box('letto', [3.9, 5.5, 6.6], [12.7, 5.62, 9.3], { up: 'bed', all: 'sole' });
        m.box('fascia_a', [8.6, 7.2, 6.4], [11.4, 7.6, 9.5], { up: 'strap', all: 'side' }); m.box('fascia_sx', [8.6, 5.3, 6], [11.4, 7.4, 6.45], { north: 'strap', all: 'side' }); m.box('fascia_dx', [8.6, 5.3, 9.45], [11.4, 7.4, 9.9], { south: 'strap', all: 'side' }); m.box('bordo', [11.3, 7.05, 6.3], [11.6, 7.5, 9.6], 'side'); m.box('bordo', [8.4, 7.05, 6.3], [8.7, 7.5, 9.6], 'side');
      }
    },
    { // ammunition box, open, with rows of brass rounds
      id: 'munizioni', make(m) {
        m.mat('card', 34, 24, (g, w, h) => { flat('#6d4b2a')(g, w, h); for (let i = 0; i < 120; i++) { g.fillStyle = shade('#6d4b2a', .85 + rnd() * .3); g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 2, 1); } g.fillStyle = '#e9dfc3'; g.fillRect(4, 5, w - 8, 12); text(g, 'CAL. 9', w / 2, 9, 7, '#8f1d16'); text(g, '50 PZ', w / 2, 15, 4, '#333', ''); }, true).mat('plain', 32, 16, metal('#7a5633', .07)).mat('brass', 8, 12, (g, w, h) => { for (let x = 0; x < w; x++) { g.fillStyle = shade('#c99a3b', 1.2 - .5 * x / w); g.fillRect(x, 0, 1, h); } }).mat('lead', 6, 6, metal('#9a5b3b', .05)).mat('inside', 8, 8, flat('#2a1c10'));
        m.box('scatola_fronte', [3.2, 4, 10], [11.1, 9, 10.4], { south: 'card', north: 'inside', all: 'plain' }); m.box('scatola_dietro', [3.2, 4, 6], [11.1, 9.4, 6.4], { north: 'card', south: 'inside', all: 'plain' }); m.box('lato', [3.2, 4, 6.4], [3.6, 9, 10], 'plain'); m.box('lato', [10.7, 4, 6.4], [11.1, 9, 10], 'plain'); m.box('fondo', [3.6, 4, 6.4], [10.7, 4.4, 10], 'plain'); m.box('vaschetta', [3.6, 7.6, 6.4], [10.7, 7.8, 10], 'inside'); m.box('coperchio', [3.2, 9.2, 5.6], [11.1, 12.6, 6], 'plain', { angle: [-16, 0, 0], origin: [7, 9.3, 6] });
        for (let x = 0; x < 5; x++) for (let z = 0; z < 3; z++) { const a = 4 + x * 1.34, b = 6.8 + z * 1.12; m.box('bossolo', [a, 7.8, b], [a + .9, 9.7, b + .85], 'brass'); m.box('palla', [a + .12, 9.7, b + .1], [a + .78, 10.4, b + .75], 'lead'); m.box('ogiva', [a + .28, 10.4, b + .25], [a + .62, 10.75, b + .6], 'lead'); }
        m.box('colpo_fuori', [11.6, 4, 8.2], [13.6, 4.8, 9], 'brass'); m.box('palla_fuori', [13.6, 4.1, 8.3], [14.3, 4.7, 8.9], 'lead');
      }
    },
    { // the "paper bomb" of New Year's Eve: wrapped cylinder, twine, hand-written label, fuse
      id: 'bomba_carta', make(m) {
        const T = { angle: [0, 0, -22.5], origin: [8, 8, 8] };
        m.mat('paper', 26, 36, (g, w, h) => { flat('#c9a878')(g, w, h); for (let i = 0; i < 160; i++) { g.fillStyle = shade('#c9a878', .84 + rnd() * .26); g.fillRect(Math.floor(rnd() * w), Math.floor(rnd() * h), 1 + Math.floor(rnd() * 3), 1); } }).mat('label', 20, 18, (g, w, h) => { flat('#efe4c8')(g, w, h); text(g, 'BOTTO', w / 2, 6, 6, '#a51c16'); g.fillStyle = '#a51c16'; g.beginPath(); g.moveTo(10, 10); g.lineTo(15, 17); g.lineTo(5, 17); g.fill(); }, true).mat('twine', 16, 4, (g, w, h) => { for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) { g.fillStyle = (x + y) % 3 ? '#8a6a3a' : '#5d4522'; g.fillRect(x, y, 1, 1); } }).mat('cap', 12, 12, metal('#a5834f', .08)).mat('fuse', 4, 12, flat('#3a3a38')).mat('spark', 4, 4, flat('#ff9a2e'));
        barY(m, 'cilindro', 2.3, 3.6, 10.8, 'paper'); barY(m, 'tappo', 2.05, 10.8, 11.2, 'cap'); barY(m, 'fondo', 2.05, 3.2, 3.6, 'cap'); for (const y of [4.6, 9.4]) barY(m, 'spago', 2.42, y, y + .5, 'twine'); m.box('etichetta', [6.8, 5.6, 5.62], [9.2, 8.8, 5.7], { north: 'label', all: 'paper' }); m.box('nodo', [7.5, 9.2, 5.3], [8.5, 10.1, 5.7], 'twine');
        m.box('miccia', [7.85, 11.2, 7.85], [8.15, 12.4, 8.15], 'fuse'); m.box('miccia2', [8.05, 12.2, 7.85], [8.9, 12.5, 8.15], 'fuse'); m.box('miccia3', [8.7, 12.4, 7.85], [9, 13.1, 8.15], 'fuse'); m.box('scintilla', [8.6, 13.1, 7.75], [9.1, 13.5, 8.25], 'spark');
        for (const b of m.boxes) b.rot = T;
      }
    }
  ];
  return { list, async run(displays) {
    const out = [];
    for (const w of list) {
      const def = { ...w, id: w.id + '_3d', size: 64, density: 4, json: { display: displays[w.id] }, particle: `napuli:item/${w.id}` };
      out.push(await window.NapuliKit.build(def, { out: 'src/features/weapons/main/resources/assets/napuli', model: 'item', tex: 'item' }, { parent: null }));
      await Project.close(true);
    }
    return out;
  } };
})();
