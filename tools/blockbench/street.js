// Street furniture of Naples. Sizes follow the real objects: road signs 60 cm, poles 6 cm, bus shelter 2.6 m wide, bench 1.5 m.
window.NapuliStreet = (() => {
  const { metal, wood, stone, flat, glass, text } = window.NapuliKit;
  const GREY = '#8d9296', IRON = '#26332f', BLUE = '#0b4ea2', RED = '#c8102e', WHITE = '#f4f4f0';
  const clear = (g, w, h) => g.clearRect(0, 0, w, h);
  // a sign face is a picture; its back is the same outline in bare grey aluminium
  const sign = (id, shape, paint, box = [2, 2, 14, 14]) => ({
    id, size: 128, make(m) {
      m.mat('face', 60, 60, (g, w, h) => { clear(g, w, h); shape(g, w, h); g.clip(); paint(g, w, h); }, true);
      m.mat('back', 60, 60, (g, w, h) => { clear(g, w, h); shape(g, w, h); g.clip(); metal('#a3a8ab', .05)(g, w, h); g.strokeStyle = '#7e8386'; g.lineWidth = 3; g.strokeRect(w * .2, h * .28, w * .6, 1); g.strokeRect(w * .2, h * .68, w * .6, 1); }, true);
      m.mat('pole', 8, 32, metal(GREY, .05)).mat('clamp', 8, 8, metal('#6d7276', .06));
      const [a, b, c, d] = box;
      m.box('lastra', [a, b, 6.1], [c, d, 6.4], { north: 'face', south: 'back', all: null });
      m.round('palo', 8, 8, .75, 0, 15.5, 'pole');
      m.box('tappo', [7.2, 15.5, 7.2], [8.8, 15.9, 8.8], 'clamp');
      for (const y of [b + 2.6, d - 3.8]) m.box('staffa', [6.6, y, 6.4], [9.4, y + 1.1, 9], 'clamp');
    }
  });
  const circle = (g, w, h) => { g.beginPath(); g.arc(w / 2, h / 2, w / 2 - .5, 0, 7); };
  const square = (g, w, h) => { g.beginPath(); g.roundRect(1, 1, w - 2, h - 2, 5); };
  const octagon = (g, w, h) => { g.beginPath(); for (let i = 0; i < 8; i++) g.lineTo(w / 2 + Math.cos((i + .5) * Math.PI / 4) * w / 2 * 1.06, h / 2 + Math.sin((i + .5) * Math.PI / 4) * h / 2 * 1.06); g.closePath(); };
  const down = (g, w, h) => { g.beginPath(); g.moveTo(1, 5); g.lineTo(w - 1, 5); g.lineTo(w / 2, h - 2); g.closePath(); };

  const trafficLight = (id, on) => ({
    id, size: 64, make(m) {
      const lens = (c, lit) => (g, w, h) => { g.fillStyle = '#151917'; g.fillRect(0, 0, w, h); const r = g.createRadialGradient(w * .42, h * .38, 1, w / 2, h / 2, w / 2); const k = window.NapuliKit.shade; r.addColorStop(0, lit ? '#ffffff' : k(c, .5)); r.addColorStop(.35, lit ? c : k(c, .34)); r.addColorStop(1, k(c, lit ? .75 : .2)); g.fillStyle = r; g.beginPath(); g.arc(w / 2, h / 2, w / 2 - .5, 0, 7); g.fill(); };
      m.mat('body', 16, 34, metal('#1e2a25', .06)).mat('red', 12, 12, lens('#ff2a1c', on === 'red'), true).mat('amber', 12, 12, lens('#ffb300', false), true).mat('green', 12, 12, lens('#21e06a', on === 'green'), true);
      m.mat('white', 8, 8, flat('#dfe3e0')).mat('pole', 8, 32, metal(GREY, .05)).mat('back', 24, 36, (g, w, h) => { flat('#151a18')(g, w, h); g.strokeStyle = '#e8ebe9'; g.lineWidth = 2; g.strokeRect(1, 1, w - 2, h - 2); }, true);
      m.round('palo', 8, 8, .9, 0, 16, 'pole');
      m.box('pannello', [3, -.5, 5.6], [13, 16, 6], { north: 'back', all: 'body' });
      m.box('cassa', [5, .5, 3.6], [11, 15, 5.6], 'body');
      [['green', 1], ['amber', 5.7], ['red', 10.4]].forEach(([c, y]) => {
        m.box('lente_' + c, [5.8, y, 3.3], [10.2, y + 4.2, 3.6], { north: c, all: 'body' });
        m.box('visiera_' + c, [5.5, y + 4, 1.2], [10.5, y + 4.4, 3.6], 'body');
        m.box('visiera_sx_' + c, [5.5, y + 2, 2], [5.8, y + 4, 3.6], 'body'); m.box('visiera_dx_' + c, [10.2, y + 2, 2], [10.5, y + 4, 3.6], 'body');
      });
      for (const y of [2, 12.5]) m.box('staffa', [7, y, 6], [9, y + 1, 7.3], 'pole');
    }
  });

  const list = [
    { id: 'palo_segnale', size: 32, make(m) { m.mat('pole', 8, 32, metal(GREY, .05)); m.round('palo', 8, 8, .75, 0, 16, 'pole'); } },
    { id: 'palo_lampione', size: 64, make(m) { m.mat('iron', 16, 32, metal(IRON, .08)); m.round('fusto', 8, 8, 1.25, 0, 16, 'iron'); m.round('anello_basso', 8, 8, 1.7, 0, .9, 'iron'); m.round('anello', 8, 8, 1.55, 7.4, 8.3, 'iron'); } },
    sign('segnale_stop', octagon, (g, w, h) => { flat(WHITE)(g, w, h); g.save(); g.translate(w / 2, h / 2); g.scale(.9, .9); g.translate(-w / 2, -h / 2); octagon(g, w, h); g.fillStyle = RED; g.fill(); g.restore(); text(g, 'STOP', w / 2, h / 2 + 1, 19, WHITE); }, [1, 1.5, 15, 15.5]),
    sign('segnale_precedenza', down, (g, w, h) => { flat(RED)(g, w, h); g.fillStyle = WHITE; g.beginPath(); g.moveTo(13, 12); g.lineTo(w - 13, 12); g.lineTo(w / 2, h - 16); g.fill(); }, [1, 2, 15, 15.5]),
    sign('segnale_divieto_accesso', circle, (g, w, h) => { flat(RED)(g, w, h); g.strokeStyle = WHITE; g.lineWidth = 2; g.beginPath(); g.arc(w / 2, h / 2, w / 2 - 2, 0, 7); g.stroke(); g.fillStyle = WHITE; g.fillRect(9, h / 2 - 6, w - 18, 12); }),
    sign('segnale_divieto_sosta', circle, (g, w, h) => { flat(BLUE)(g, w, h); g.strokeStyle = RED; g.lineWidth = 8; g.beginPath(); g.arc(w / 2, h / 2, w / 2 - 4.5, 0, 7); g.stroke(); g.beginPath(); g.moveTo(11, 11); g.lineTo(w - 11, h - 11); g.stroke(); }),
    sign('segnale_senso_unico', square, (g, w, h) => { flat(BLUE)(g, w, h); g.strokeStyle = WHITE; g.lineWidth = 2; g.strokeRect(2, 2, w - 4, h - 4); g.fillStyle = WHITE; g.fillRect(w / 2 - 6, 22, 12, 30); g.beginPath(); g.moveTo(w / 2, 6); g.lineTo(w / 2 + 16, 25); g.lineTo(w / 2 - 16, 25); g.fill(); }),
    sign('segnale_pedonale', square, (g, w, h) => {
      flat(BLUE)(g, w, h); g.fillStyle = WHITE; g.beginPath(); g.moveTo(w / 2, 5); g.lineTo(w - 5, h - 7); g.lineTo(5, h - 7); g.fill();
      g.strokeStyle = g.fillStyle = '#111'; g.lineWidth = 3.4; g.lineCap = 'round'; g.beginPath(); g.arc(w / 2 + 1, 19, 3.2, 0, 7); g.fill();
      g.beginPath(); g.moveTo(w / 2, 24); g.lineTo(w / 2 - 1, 35); g.lineTo(w / 2 - 7, 45); g.moveTo(w / 2 - 1, 35); g.lineTo(w / 2 + 6, 45); g.moveTo(w / 2, 26); g.lineTo(w / 2 - 6, 32); g.moveTo(w / 2, 26); g.lineTo(w / 2 + 6, 31); g.stroke();
      g.fillRect(12, 48, 8, 3); g.fillRect(26, 48, 8, 3); g.fillRect(40, 48, 8, 3);
    }),
    sign('segnale_parcheggio', square, (g, w, h) => { flat(BLUE)(g, w, h); g.strokeStyle = WHITE; g.lineWidth = 2; g.strokeRect(3, 3, w - 6, h - 6); text(g, 'P', w / 2 + 1, h / 2 + 3, 46, WHITE); }),
    sign('segnale_taxi', square, (g, w, h) => { flat(BLUE)(g, w, h); g.fillStyle = '#f7f7f2'; g.fillRect(5, 8, w - 10, h - 16); text(g, 'TAXI', w / 2, 22, 18, '#111'); g.fillStyle = '#111'; g.fillRect(12, 38, 36, 8); g.beginPath(); g.moveTo(18, 38); g.lineTo(23, 31); g.lineTo(38, 31); g.lineTo(43, 38); g.fill(); g.beginPath(); g.arc(20, 47, 3.4, 0, 7); g.arc(40, 47, 3.4, 0, 7); g.fill(); }),
    trafficLight('semaforo', 'red'), trafficLight('semaforo_verde', 'green'),
    { // bus and tram stop: 3 m pole, blue header with the name, the lines and the timetable case
      id: 'palina', size: 128, make(m) {
        m.mat('pole', 8, 48, metal('#5b6166', .05)).mat('blue', 16, 16, metal('#0d4f9e', .04));
        m.mat('bus', 32, 24, (g, w, h) => { flat('#f7b500')(g, w, h); g.fillStyle = '#10233f'; g.beginPath(); g.roundRect(7, 3, 18, 16, 2); g.fill(); g.fillStyle = '#dff1ff'; g.fillRect(9, 5, 14, 7); g.fillStyle = '#f7b500'; g.fillRect(9, 14, 3, 2); g.fillRect(20, 14, 3, 2); g.fillStyle = '#10233f'; g.fillRect(9, 19, 3, 2); g.fillRect(20, 19, 3, 2); }, true);
        m.mat('orari', 40, 72, (g, w, h) => {
          flat('#f3f5f4')(g, w, h); g.fillStyle = '#0d4f9e'; g.fillRect(0, 0, w, 9); text(g, 'ORARI', w / 2, 5, 7, '#fff');
          for (let y = 13; y < 48; y += 3) { g.fillStyle = y % 2 ? '#8a949c' : '#5c666e'; g.fillRect(3, y, 5, 1); for (let x = 10; x < w - 4; x += 5) if ((x * 7 + y * 3) % 11 > 2) g.fillRect(x, y, 3, 1); }
          g.strokeStyle = '#d33'; g.lineWidth = 1.4; g.beginPath(); g.moveTo(4, 66); g.lineTo(12, 55); g.lineTo(24, 61); g.lineTo(36, 53); g.stroke(); g.fillStyle = '#0d4f9e'; for (const [x, y] of [[4, 66], [12, 55], [24, 61], [36, 53]]) g.fillRect(x - 1, y - 1, 3, 3);
        }, true);
        m.round('palo', 11.6, 8, .7, -16, 24, 'pole'); m.round('piede', 11.6, 8, 1.7, -16, -15.2, 'pole');
        m.box('insegna', [4, 16.8, 7], [11.2, 20, 9], 'blue'); m.box('simbolo', [4, 20, 7], [11.2, 24, 9], { north: 'bus', south: 'bus', all: 'blue' });
        m.box('bacheca', [4, 3, 7.2], [11.2, 16, 8.8], { north: 'orari', south: 'orari', all: 'pole' });
        for (const y of [4, 14, 18, 22]) m.box('fascetta', [10.8, y, 7.2], [12.6, y + .8, 8.8], 'pole');
      }
    },
    { // shelter: the block sits in the middle of a 2.6 m wide, 2.2 m high structure
      id: 'pensilina', size: 128, make(m) {
        m.mat('steel', 16, 48, metal('#4c5358', .05)).mat('roof', 48, 24, metal('#2f3f4c', .04)).mat('blue', 48, 8, metal('#0d4f9e', .03)).mat('glass', 32, 48, glass, true).mat('seat', 40, 8, metal('#b9c0c4', .05));
        m.mat('ad', 40, 60, (g, w, h) => { const c = g.createLinearGradient(0, 0, 0, h); c.addColorStop(0, '#49a5dd'); c.addColorStop(.62, '#f7d9a0'); c.addColorStop(.63, '#1f6f9f'); c.addColorStop(1, '#124a70'); g.fillStyle = c; g.fillRect(0, 0, w, h); g.fillStyle = '#54616b'; g.beginPath(); g.moveTo(2, 38); g.lineTo(12, 24); g.lineTo(16, 27); g.lineTo(23, 17); g.lineTo(27, 17); g.lineTo(39, 38); g.fill(); text(g, 'NAPOLI', w / 2, 8, 9, '#fff'); text(g, 'te aspetta', w / 2, 51, 7, '#fff'); }, true);
        for (const x of [-11, 26]) for (const z of [3.5, 14]) m.box('montante', [x, -16, z], [x + 1, 15, z + 1], 'steel');
        m.box('tetto', [-12, 16.6, 2.2], [28, 17.6, 16], { up: 'roof', down: 'roof', all: 'steel' }); m.box('veletta', [-12, 14.4, 2], [28, 16.8, 2.8], { north: 'blue', all: 'steel' }); m.box('trave', [-11, 14.6, 14], [27, 16.6, 15], 'steel');
        for (let i = 0; i < 3; i++) m.box('vetro', [-10 + i * 8.6, -13, 14.4], [-1.8 + i * 8.6, 14, 14.6], { north: 'glass', south: 'glass', all: 'steel' });
        for (const x of [-1.8, 6.8, 15.4]) m.box('telaio', [x, -14, 14.2], [x + .5, 14.6, 14.8], 'steel');
        m.box('pubblicita', [16.6, -14, 13.6], [26, 13.6, 15], { north: 'ad', south: 'ad', all: 'steel' });
        m.box('vetro_lato', [-10.7, -13, 4.5], [-10.4, 14, 14], { east: 'glass', west: 'glass', all: null });
        m.box('seduta', [-9, -8.6, 8.8], [15, -8, 13], 'seat'); m.box('mensola', [-8, -10, 10], [-7, -8.6, 14.4], 'steel'); m.box('mensola', [13, -10, 10], [14, -8.6, 14.4], 'steel');
      }
    },
    {
      id: 'insegna_metro', size: 128, make(m) {
        m.mat('steel', 8, 48, metal('#5b6166', .05)).mat('red', 16, 16, metal(RED, .03)).mat('blue', 16, 8, metal('#12305c', .03));
        m.mat('m', 56, 56, (g, w, h) => { flat(RED)(g, w, h); g.strokeStyle = '#fff'; g.lineWidth = 2; g.strokeRect(3, 3, w - 6, h - 6); g.fillStyle = '#fff'; g.beginPath(); for (const [x, y] of [[11, 45], [11, 12], [20, 12], [28, 29], [36, 12], [45, 12], [45, 45], [37, 45], [37, 26], [30, 41], [26, 41], [19, 26], [19, 45]]) g.lineTo(x, y); g.fill(); }, true);
        m.round('palo', 8, 8, .9, -16, 11, 'steel'); m.round('base', 8, 8, 2, -16, -15, 'steel');
        m.box('cubo', [2, 11, 6.6], [14, 23, 9.4], { north: 'm', south: 'm', all: 'red' }); m.box('nome', [2, 6.6, 7], [14, 10, 9], 'blue');
      }
    },
    { // the cast-iron lantern of the old centre, hanging nothing: it crowns the column
      id: 'lampione', size: 64, make(m) {
        m.mat('iron', 16, 32, metal(IRON, .08)).mat('gold', 8, 8, metal('#b08d3c', .08)).mat('bulb', 8, 8, flat('#fff3c4')).mat('pane', 20, 24, (g, w, h) => { const c = g.createRadialGradient(w / 2, h / 2, 1, w / 2, h / 2, h * .7); c.addColorStop(0, 'rgba(255,246,208,0.95)'); c.addColorStop(1, 'rgba(255,214,130,0.6)'); g.fillStyle = c; g.fillRect(0, 0, w, h); g.fillStyle = IRON; g.fillRect(0, 0, w, 2); g.fillRect(0, h - 2, w, 2); g.fillRect(0, 0, 2, h); g.fillRect(w - 2, 0, 2, h); }, true);
        m.round('fusto', 8, 8, 1.25, 0, 2, 'iron'); m.round('collare', 8, 8, 2, 2, 2.8, 'iron'); m.box('piatto', [4.8, 2.8, 4.8], [11.2, 3.5, 11.2], 'iron');
        const t = 9; for (const [f, a, b, r, o] of [['north', [4.6, 3.5, 4.6], [11.4, 11, 4.9], [t, 0, 0], [8, 3.5, 4.8]], ['south', [4.6, 3.5, 11.1], [11.4, 11, 11.4], [-t, 0, 0], [8, 3.5, 11.2]], ['west', [4.6, 3.5, 4.6], [4.9, 11, 11.4], [0, 0, -t], [4.8, 3.5, 8]], ['east', [11.1, 3.5, 4.6], [11.4, 11, 11.4], [0, 0, t], [11.2, 3.5, 8]]]) m.box('vetro_' + f, a, b, { [f]: 'pane', [{ north: 'south', south: 'north', west: 'east', east: 'west' }[f]]: 'pane', all: 'iron' }, { angle: r.map((v, i) => i === 0 ? -v : v), origin: o });
        m.box('luce', [7, 4, 7], [9, 9, 9], 'bulb');
        m.box('cornice', [3.2, 10.8, 3.2], [12.8, 11.7, 12.8], 'iron'); m.box('tetto1', [4.2, 11.7, 4.2], [11.8, 13, 11.8], 'iron'); m.box('tetto2', [5.6, 13, 5.6], [10.4, 14.2, 10.4], 'iron'); m.box('camino', [6.9, 14.2, 6.9], [9.1, 15.2, 9.1], 'iron'); m.box('pomo', [7.4, 15.2, 7.4], [8.6, 16.4, 8.6], 'gold');
      }
    },
    {
      id: 'panchina', size: 64, make(m) {
        m.mat('iron', 16, 32, metal(IRON, .08)).mat('wood', 48, 16, wood('#7a4f2c'));
        for (const x of [-2.6, 7.4, 17.4]) { m.box('gamba_ant', [x, 0, 4.2], [x + 1.2, 6.6, 5.4], 'iron'); m.box('gamba_post', [x, 0, 11.4], [x + 1.2, 6.6, 12.6], 'iron'); m.box('traversa', [x, 5.8, 4.2], [x + 1.2, 6.8, 12.8], 'iron'); m.box('schienale_ferro', [x, 6.6, 11.6], [x + 1.2, 14.6, 12.6], 'iron', { angle: [-12, 0, 0], origin: [8, 6.6, 12] }); m.box('piede', [x - .4, 0, 3.6], [x + 1.6, .6, 13.2], 'iron'); }
        for (let i = 0; i < 4; i++) m.box('doga', [-4, 6.8, 4 + i * 2], [20, 7.5, 5.6 + i * 2], 'wood');
        for (let i = 0; i < 3; i++) m.box('doga_schiena', [-4, 8.4 + i * 2.1, 11], [20, 10 + i * 2.1, 11.6], 'wood', { angle: [-12, 0, 0], origin: [8, 6.6, 12] });
        for (const x of [-2.7, 17.5]) { m.box('bracciolo', [x, 9.6, 4.4], [x + 1.2, 10.4, 11.6], 'iron'); m.box('bracciolo_gamba', [x, 6.8, 4.4], [x + 1.2, 9.6, 5.4], 'iron'); }
      }
    },
    {
      id: 'cestino', size: 64, make(m) {
        m.mat('iron', 24, 32, (g, w, h) => { metal('#2f4a3f', .07)(g, w, h); g.fillStyle = '#1b2b25'; for (let x = 2; x < w; x += 4) g.fillRect(x, 4, 1, h - 8); }).mat('dark', 16, 16, metal('#1c2925', .06)).mat('hole', 8, 8, flat('#0b0f0e'));
        m.round('corpo', 8, 8, 3.7, 1, 11, 'iron'); m.round('base', 8, 8, 4, 0, 1, 'dark'); m.round('orlo', 8, 8, 4.1, 10.6, 11.6, 'dark'); for (const [a, b] of [[4.6, 8], [11.4, 8], [8, 11.4]]) m.box('colonnina', [a - .4, 11.4, b - .4], [a + .4, 13, b + .4], 'dark'); m.round('coperchio', 8, 8, 4.1, 12.8, 13.6, 'dark'); m.round('cupola', 8, 8, 2.6, 13.6, 14.2, 'dark'); m.box('vuoto', [5.2, 11.4, 5.2], [10.8, 11.5, 10.8], 'hole');
      }
    },
    {
      id: 'campana', size: 64, make(m) {
        m.mat('green', 32, 32, metal('#1f8a4c', .06)).mat('dark', 8, 8, flat('#0d1712')).mat('label', 24, 18, (g, w, h) => { flat('#fff')(g, w, h); text(g, 'VETRO', w / 2, 6, 7, '#146c39'); g.strokeStyle = '#146c39'; g.lineWidth = 2; g.beginPath(); g.arc(w / 2, 13, 3, .4, 5.6); g.stroke(); }, true).mat('steel', 8, 16, metal(GREY, .05));
        m.round('base', 8, 8, 7.6, .6, 12, 'green'); m.round('spalla', 8, 8, 6.7, 12, 16, 'green'); m.round('cima', 8, 8, 5, 16, 18.6, 'green'); m.round('cappello', 8, 8, 2.8, 18.6, 20, 'green'); m.round('suolo', 8, 8, 6.8, 0, .6, 'dark');
        for (const s of [['north', [6.2, 13, 1.1], [9.8, 15.6, 1.4]], ['south', [6.2, 13, 14.6], [9.8, 15.6, 14.9]]]) m.box('bocca_' + s[0], s[1], s[2], 'dark');
        m.box('etichetta', [4.4, 5, .25], [11.6, 10.4, .4], { north: 'label', all: 'green' }); m.box('gancio', [7.5, 20, 7.5], [8.5, 23, 8.5], 'steel'); m.box('anello', [6.4, 22.4, 7.6], [9.6, 23.4, 8.4], 'steel');
      }
    },
    {
      id: 'cassonetto', size: 64, make(m) {
        m.mat('body', 44, 30, (g, w, h) => { metal('#5f6b66', .05)(g, w, h); g.fillStyle = '#4b5651'; for (let x = 5; x < w; x += 8) g.fillRect(x, 3, 2, h - 6); }).mat('lid', 44, 16, metal('#3d4843', .05)).mat('wheel', 8, 8, metal('#151515', .1)).mat('label', 18, 12, (g, w, h) => { flat('#f2f2ec')(g, w, h); text(g, 'RIFIUTI', w / 2, 6, 4.5, '#333'); }, true);
        m.box('vasca', [-2, 2.4, 2], [18, 14.4, 14], 'body'); m.box('bordo', [-3, 14.4, 1.2], [19, 15.8, 15], 'lid'); m.box('coperchio', [-2.6, 15.8, 1.6], [18.6, 17.4, 14.8], 'lid', { angle: [4, 0, 0], origin: [8, 15.8, 14.8] }); m.box('maniglia', [4, 15.2, .2], [12, 15.8, 1.2], 'wheel'); m.box('adesivo', [5, 7, 1.8], [11, 11, 2], { north: 'label', all: 'body' });
        for (const x of [-1, 15.6]) for (const z of [2.6, 11.6]) m.round('ruota', x + .8, z + .8, 1, 0, 2.4, 'wheel'); for (const x of [-3, 18]) m.box('attacco', [x, 11, 6.5], [x + 1, 13, 9.5], 'wheel');
      }
    },
    {
      id: 'cabina', size: 128, make(m) {
        m.mat('red', 24, 64, metal('#b3261e', .05)).mat('glass', 28, 56, glass, true).mat('steel', 16, 24, metal('#9aa1a5', .05)).mat('phone', 20, 30, (g, w, h) => { metal('#c9ced1', .04)(g, w, h); g.fillStyle = '#16222b'; g.fillRect(4, 3, 12, 5); g.fillStyle = '#6fe39a'; g.fillRect(5, 4, 8, 2); g.fillStyle = '#2b3136'; for (let y = 0; y < 4; y++) for (let x = 0; x < 3; x++) g.fillRect(6 + x * 3, 11 + y * 3, 2, 2); g.fillStyle = '#111'; g.fillRect(4, 25, 12, 2); }, true).mat('black', 8, 16, flat('#171717')).mat('label', 48, 8, (g, w, h) => { flat('#b3261e')(g, w, h); text(g, 'TELEFONO', w / 2, 4.5, 7, '#fff'); }, true);
        for (const x of [1, 14]) for (const z of [1, 14]) m.box('montante', [x, 0, z], [x + 1, 29, z + 1], 'red');
        m.box('pavimento', [1, 0, 1], [15, .6, 15], 'steel'); m.box('tetto', [.4, 28, .4], [15.6, 31, 15.6], { north: 'label', south: 'label', east: 'label', west: 'label', all: 'red' }); m.box('colmo', [2, 31, 2], [14, 31.8, 14], 'red');
        m.box('vetro_ovest', [1.4, 4, 2], [1.6, 28, 14], { east: 'glass', west: 'glass', all: null }); m.box('vetro_est', [14.4, 4, 2], [14.6, 28, 14], { east: 'glass', west: 'glass', all: null }); m.box('vetro_dietro', [2, 4, 14.4], [14, 28, 14.6], { north: 'glass', south: 'glass', all: null });
        m.box('zoccolo', [1.2, .6, 2], [1.8, 4, 14], 'red'); m.box('zoccolo', [14.2, .6, 2], [14.8, 4, 14], 'red'); m.box('zoccolo', [2, .6, 14.2], [14, 4, 14.8], 'red');
        m.box('apparecchio', [5, 12, 12], [11, 21, 14.2], { north: 'phone', all: 'steel' }); m.box('cornetta', [3.6, 14, 12.4], [4.7, 20, 13.4], 'black'); m.box('cornetta_su', [3.5, 19, 11.6], [4.8, 20.4, 13.4], 'black'); m.box('cornetta_giu', [3.5, 13.6, 11.6], [4.8, 15, 13.4], 'black'); m.box('mensola', [3, 11, 10.4], [13, 11.6, 14.2], 'steel');
      }
    },
    {
      id: 'buca_lettere', size: 64, make(m) {
        m.mat('red', 24, 32, metal('#c4161c', .04)).mat('front', 36, 44, (g, w, h) => { flat('#c4161c')(g, w, h); g.strokeStyle = '#8f0f14'; g.strokeRect(1, 1, w - 2, h - 2); g.fillStyle = '#160506'; g.fillRect(4, 8, 12, 3); g.fillRect(20, 8, 12, 3); g.fillStyle = '#fff'; g.fillRect(4, 13, 12, 5); g.fillRect(20, 13, 12, 5); text(g, 'CITTÀ', 10, 16, 4, '#333'); text(g, 'ALTRE', 26, 16, 4, '#333'); text(g, 'LETTERE', w / 2, 28, 8, '#fff'); g.fillStyle = '#e9c34a'; g.fillRect(w / 2 - 1, 35, 2, 3); }, true).mat('pole', 8, 24, metal('#3a3f42', .06));
        m.round('palo', 8, 9, 1, 0, 9, 'pole'); m.round('base', 8, 9, 2.4, 0, .8, 'pole'); m.box('cassetta', [3, 8, 5], [13, 20.4, 11.4], { north: 'front', all: 'red' }); m.box('tettuccio', [2.6, 20.4, 4], [13.4, 21.4, 11.8], 'red'); m.box('visiera', [3.4, 18.2, 4], [12.6, 18.7, 5], 'red');
      }
    },
    {
      id: 'fontanella', size: 64, make(m) {
        m.mat('iron', 24, 40, metal('#33443d', .08, '#6a4a2c')).mat('stone', 24, 16, stone('#8d8f8b')).mat('brass', 8, 8, metal('#b4893a', .08)).mat('water', 8, 16, (g, w, h) => { g.fillStyle = 'rgba(120,190,230,0.75)'; g.fillRect(0, 0, w, h); g.fillStyle = 'rgba(255,255,255,0.8)'; for (let y = 0; y < h; y += 3) g.fillRect(2 + y % 4, y, 1, 2); }).mat('drain', 10, 10, (g, w, h) => { flat('#2a2d2c')(g, w, h); g.fillStyle = '#0c0d0d'; for (let x = 1; x < w; x += 2) g.fillRect(x, 1, 1, h - 2); }, true);
        m.box('platea', [2, 0, 1], [14, .8, 14], 'stone'); m.box('griglia', [5.4, .8, 2.4], [10.6, .9, 7], { up: 'drain', all: null }); m.box('basamento', [5, .8, 8], [11, 3, 13.4], 'iron'); m.box('corpo', [5.6, 3, 8.6], [10.4, 15, 12.8], 'iron'); m.box('specchio', [6.2, 4.4, 8.3], [9.8, 13.4, 8.6], 'iron'); m.box('cornice', [5, 15, 8], [11, 16, 13.4], 'iron'); m.box('cappello', [5.8, 16, 8.8], [10.2, 17.2, 12.6], 'iron'); m.box('pigna', [7.2, 17.2, 9.9], [8.8, 18.8, 11.5], 'iron');
        m.box('cannella', [7.5, 10.6, 5.6], [8.5, 11.6, 8.4], 'brass'); m.box('becco', [7.5, 10, 5.4], [8.5, 11.2, 6.2], 'brass'); m.box('acqua', [7.8, .9, 5.6], [8.2, 10, 6], 'water');
      }
    },
    {
      id: 'idrante', size: 64, make(m) {
        m.mat('red', 24, 32, metal('#c41a1a', .06)).mat('cap', 16, 16, metal('#8e959a', .06)).mat('dark', 8, 8, metal('#7a0f10', .05));
        m.round('flangia', 8, 8, 2.8, 0, 1, 'dark'); m.round('colonna', 8, 8, 1.9, 1, 9.4, 'red'); m.round('anello', 8, 8, 2.3, 5.2, 6, 'dark'); m.round('testa', 8, 8, 2.3, 9.4, 11, 'red'); m.round('cupola', 8, 8, 1.5, 11, 12, 'red'); m.box('dado', [7.4, 12, 7.4], [8.6, 12.9, 8.6], 'cap');
        m.box('bocca_ovest', [4.8, 6.6, 7], [6.4, 8.6, 9], 'cap'); m.box('bocca_est', [9.6, 6.6, 7], [11.2, 8.6, 9], 'cap'); m.box('bocca_fronte', [6.7, 6.3, 4.8], [9.3, 8.9, 6.4], 'cap');
      }
    },
    { id: 'dissuasore', size: 64, make(m) { m.mat('iron', 16, 32, metal(IRON, .08)).mat('white', 16, 8, flat('#e6e6df')); m.round('base', 8, 8, 2.4, 0, 1.4, 'iron'); m.round('fusto', 8, 8, 1.7, 1.4, 10, 'iron'); m.round('fascia', 8, 8, 1.8, 7, 8.6, 'white'); m.round('collo', 8, 8, 2, 10, 10.8, 'iron'); m.round('sfera1', 8, 8, 1.6, 10.8, 13.6, 'iron'); m.round('sfera2', 8, 8, 2.1, 11.5, 12.9, 'iron'); } },
    {
      id: 'croce_farmacia', size: 64, make(m) {
        m.mat('case', 16, 32, metal('#dfe5e1', .03)).mat('pole', 8, 32, metal(GREY, .05)).mat('led', 48, 48, (g, w, h) => { flat('#0a2a16')(g, w, h); for (let x = 1; x < w; x += 3) for (let y = 1; y < h; y += 3) { const d = Math.max(Math.abs(x - w / 2), Math.abs(y - h / 2)); g.fillStyle = d > 20 || d < 9 ? '#7dffa8' : '#18b552'; g.fillRect(x, y, 2, 2); } }, true);
        m.round('palo', 8, 8, .8, 0, 2, 'pole'); m.box('verticale', [5.2, 1.6, 6.8], [10.8, 15.6, 9.2], { north: 'led', south: 'led', all: 'case' }); m.box('braccio_sx', [1, 5.8, 6.8], [5.2, 11.4, 9.2], { north: 'led', south: 'led', all: 'case' }); m.box('braccio_dx', [10.8, 5.8, 6.8], [15, 11.4, 9.2], { north: 'led', south: 'led', all: 'case' });
      }
    },
    { // a king in a mantle, weight on one leg, hand on the sword (2.5 m)
      id: 'statua', size: 64, make(m) {
        m.mat('marble', 32, 40, stone('#e9e7e0')).mat('fold', 16, 40, (g, w, h) => { stone('#dedbd2')(g, w, h); g.fillStyle = '#bdb9ae'; for (let x = 2; x < w; x += 4) g.fillRect(x, 0, 1, h); }).mat('dark', 8, 8, flat('#aaa69b'));
        m.box('base', [3, -16, 3.6], [13, -14.6, 12.4], 'marble'); m.box('gamba_dx', [5.2, -14.6, 6.8], [7.6, -4, 9.6], 'marble'); m.box('gamba_sx', [8.4, -14.6, 5.6], [10.8, -4, 8.4], 'marble', { angle: [-7, 0, 0], origin: [9.6, -4, 7] }); m.box('piede_dx', [5, -14.6, 5.2], [7.8, -13.4, 9.6], 'marble'); m.box('piede_sx', [8.2, -14.6, 3.8], [11, -13.4, 8.2], 'marble');
        m.box('tunica', [4.8, -6.4, 5.8], [11.2, -.6, 10.2], 'fold'); m.box('busto', [4.6, -.8, 5.6], [11.4, 8.2, 10.4], 'marble'); m.box('cintura', [4.4, -.8, 5.4], [11.6, .4, 10.6], 'dark'); m.box('spalle', [3.4, 6.4, 5.8], [12.6, 8.8, 10.2], 'marble');
        m.box('mantello', [3.6, -14.6, 10.2], [12.4, 8.6, 11.6], 'fold'); m.box('mantello_lato', [11.6, -9, 6.4], [13, 8, 11.4], 'fold', { angle: [0, 0, 5], origin: [12, 8, 9] });
        m.box('braccio_dx', [2.4, .2, 6.6], [4.6, 7.8, 9.2], 'marble', { angle: [0, 0, -10], origin: [4, 7.6, 8] }); m.box('avambraccio_dx', [1.8, -1.6, 3.2], [4, .6, 8.6], 'marble'); m.box('braccio_sx', [11.4, 1.4, 6], [13.4, 7.8, 8.6], 'marble'); m.box('avambraccio_sx', [10.4, 1, 3.6], [13, 3, 7.4], 'marble');
        m.box('spada', [2.4, -14.4, 3.2], [3.2, 1, 4], 'dark'); m.box('elsa', [1.2, -.4, 3.2], [4.4, .3, 4], 'dark'); m.box('collo', [6.9, 8.4, 6.8], [9.1, 10.4, 9.2], 'marble'); m.box('testa', [6, 10, 5.9], [10, 15, 10.1], 'marble'); m.box('barba', [6.4, 9.2, 5.3], [9.6, 11.4, 6.2], 'fold'); m.box('naso', [7.6, 11.8, 5.4], [8.4, 13, 6], 'marble'); m.box('capelli', [5.6, 12.6, 6.8], [10.4, 15.4, 10.6], 'fold'); m.box('corona', [5.7, 14.9, 5.6], [10.3, 16.2, 10.4], 'marble'); for (const x of [5.7, 7.5, 9.3]) m.box('punta', [x, 16.2, 5.6], [x + 1, 17.2, 6.6], 'marble');
      }
    },
    { // bronze horse at a walk, one foreleg raised, rider with arm outstretched; looks north
      id: 'statua_equestre', size: 64, make(m) {
        const bronze = (c, w2) => (g, w, h) => { metal(c, w2)(g, w, h); g.fillStyle = '#6fa58d'; for (let i = 0; i < w * h / 26; i++) g.fillRect(Math.floor(window.NapuliKit.rnd() * w), Math.floor(window.NapuliKit.rnd() * h), 1, 2); };
        m.mat('horse', 40, 32, bronze('#4d6f60', .1)).mat('dark', 24, 24, bronze('#375246', .08)).mat('man', 24, 32, bronze('#5a7d6b', .09));
        m.box('corpo', [4, 0, -6], [12, 9, 16], 'horse'); m.box('petto', [4.6, 1, -8.4], [11.4, 9.4, -6], 'horse'); m.box('groppa', [3.6, 1.4, 8], [12.4, 9.8, 17.4], 'horse');
        m.box('collo', [5.8, 5.6, -13], [10.2, 18, -6.4], 'horse', { angle: [-26, 0, 0], origin: [8, 7, -7] }); m.box('testa', [6, 13.4, -21], [10, 18, -13.4], 'horse', { angle: [-38, 0, 0], origin: [8, 17, -14.6] }); m.box('muso', [6.4, 13.2, -23.4], [9.6, 16.6, -20.8], 'horse', { angle: [-38, 0, 0], origin: [8, 17, -14.6] }); for (const x of [6, 9]) m.box('orecchio', [x, 18, -14.6], [x + 1, 20.4, -13.4], 'dark'); m.box('criniera', [7.2, 7, -6.8], [8.8, 20, -5], 'dark', { angle: [-26, 0, 0], origin: [8, 7, -7] });
        const leg = (n, x, z, a, lift) => { m.box(n, [x, -8, z], [x + 2.8, 2, z + 3.4], 'horse', { angle: [a, 0, 0], origin: [x + 1.4, 1, z + 1.7] }); if (lift) { m.box(n + '_stinco', [x + .3, -10.6, z - 7.4], [x + 2.5, -1.6, z - 5], 'horse', { angle: [14, 0, 0], origin: [x + 1.4, -2, z - 6.2] }); m.box(n + '_zoccolo', [x + .1, -12, z - 7.7], [x + 2.7, -10.4, z - 4.7], 'dark', { angle: [14, 0, 0], origin: [x + 1.4, -2, z - 6.2] }); } else { m.box(n + '_stinco', [x + .4, -15, z + .6 - a * .12], [x + 2.4, -7.4, z + 2.8 - a * .12], 'horse'); m.box(n + '_zoccolo', [x, -16, z - .2 - a * .12], [x + 2.8, -14.6, z + 3.2 - a * .12], 'dark'); } };
        leg('ant_sx', 9, -7.4, 0, false); leg('ant_dx', 4.2, -7, 58, true); leg('post_sx', 9.2, 12.4, 10, false); leg('post_dx', 4, 11.6, -12, false);
        m.box('coda', [7, -9, 17.2], [9, 8.6, 19.6], 'dark', { angle: [12, 0, 0], origin: [8, 8, 17.4] }); m.box('gualdrappa', [3.4, 2.6, 0], [12.6, 10, 8.4], 'dark');
        m.box('busto', [5, 10, 1.4], [11, 20, 6.2], 'man'); m.box('testa_re', [6.2, 21, 1.6], [9.8, 25.4, 5.6], 'man'); m.box('collo_re', [7.1, 19.8, 2.6], [8.9, 21.2, 4.8], 'man'); m.box('alloro', [5.9, 23.6, 1.3], [10.1, 24.5, 5.9], 'dark'); for (const x of [2.6, 11.2]) { m.box('coscia', [x, 6.6, -2], [x + 2.2, 10, 5.4], 'man', { angle: [14, 0, 0], origin: [x + 1, 9, 4] }); m.box('stivale', [x, -1.6, -2.4], [x + 2.2, 7, .2], 'man'); m.box('punta', [x, -2.4, -4.2], [x + 2.2, -1, .2], 'man'); }
        m.box('mantello', [4.2, 6, 6], [11.8, 19.4, 8], 'dark', { angle: [-14, 0, 0], origin: [8, 19, 6.6] }); m.box('braccio_teso', [2.6, 17, -7.6], [5, 19.2, 3.6], 'man', { angle: [-12, 0, 0], origin: [4, 18, 3] }); m.box('braccio_redini', [11, 13, 1], [13, 19.4, 4], 'man'); m.box('mano_redini', [9.4, 12, -2.2], [12.6, 14, 1.8], 'man');
        for (const b of m.boxes) { b.from = [b.from[0], b.from[1], b.from[2] + 8]; b.to = [b.to[0], b.to[1], b.to[2] + 8]; if (b.rot) b.rot = { angle: b.rot.angle, origin: [b.rot.origin[0], b.rot.origin[1], b.rot.origin[2] + 8] }; }
      }
    },
    { // the white marble plates of Neapolitan street corners; the game writes the name on it
      id: 'targa_via', size: 64, make(m) {
        m.mat('marble', 60, 26, (g, w, h) => { stone('#eeece6')(g, w, h); g.strokeStyle = '#3b3b3b'; g.lineWidth = 1; g.strokeRect(2.5, 2.5, w - 5, h - 5); }, true).mat('edge', 24, 8, stone('#dcd9d1')).mat('bolt', 4, 4, metal('#5c5a55', .08));
        m.box('lastra', [-4, 3, 14.5], [20, 13, 16], { north: 'marble', all: 'edge' }); for (const x of [-3.2, 18.4]) for (const y of [3.8, 11.4]) m.box('borchia', [x, y, 14.2], [x + .8, y + .8, 14.5], 'bolt');
      }
    }
  ];
  const folder = { out: 'src/features/world/main/resources/assets/napuli', model: 'block', tex: 'block' };
  return { list, async run() { const r = []; for (const d of list) { r.push(await window.NapuliKit.build(d, folder)); if (d !== list[list.length - 1]) await Project.close(true); } return r; } };
})();
