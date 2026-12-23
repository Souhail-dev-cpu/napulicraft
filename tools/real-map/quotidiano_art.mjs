// 16x16 pictures of the things of every day: the fish of the Gulf, the jerrycan and the scratch cards. Drawn here pixel by pixel.
import fs from 'node:fs'; import path from 'node:path'; import { write } from './png_out.mjs';
const out = process.argv[2] ?? 'src/features/daily-life/main/resources/assets/napuli';
const hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16));
const N = 16;
function save(id, px) {
  const b = new Uint8Array(N * N * 4); px.forEach((c, i) => { if (c) b.set([...hex(c), 255], i * 4); });
  for (const d of ['textures/item', 'models/item', 'items']) fs.mkdirSync(path.join(out, d), { recursive: true });
  write(path.join(out, 'textures/item', id + '.png'), N, N, b);
  fs.writeFileSync(path.join(out, 'models/item', id + '.json'), JSON.stringify({ parent: 'minecraft:item/generated', textures: { layer0: 'napuli:item/' + id } }) + '\n');
  fs.writeFileSync(path.join(out, 'items', id + '.json'), JSON.stringify({ model: { type: 'minecraft:model', model: 'napuli:item/' + id } }) + '\n');
}
const map = (rows, pal) => rows.flatMap(r => [...r.padEnd(N, '.')].map(c => pal[c]));

// a fish lying across the slot like the ones of the game: u runs from the mouth to the tail, v from the back to the belly
function fish(o) {
  const px = Array(N * N).fill(null), body = (u) => o.deep * Math.pow(Math.sin(Math.PI * Math.min(1, Math.max(0, (u + .4) / (o.long + 1.4)))), o.round) ;
  const list = o.places ?? [[1.2, 13.6]];
  for (const [mx, my] of list) for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
    const dx = x + .5 - mx, dy = my - y - .5, u = (dx + dy) / Math.SQRT2, v = (dx - dy) / Math.SQRT2 * (o.mirror ?? 1) ; // v<0 = back
    const h = body(u), i = y * N + x; let c = null;
    if (u >= -.3 && u <= o.long && Math.abs(v) <= h) {
      const t = v / Math.max(h, .5); c = t < -.45 ? o.c[0] : t < .1 ? o.c[1] : t < .6 ? o.c[2] : o.c[3];
      if (Math.abs(v) > h - .62) c = t < 0 ? o.edge[0] : o.edge[1];
      c = o.mark?.(u, v, t, c) ?? c;
    }
    const tail = u - o.long; if (tail > -.4 && tail < o.tail && Math.abs(v) < .7 + tail * .95 && Math.abs(v) > tail * .55 - .75) c = tail > o.tail - 1 ? o.edge[0] : o.fin;
    const fin = -v - h; if (!c && fin > 0 && fin < o.crest && u > o.long * .3 && u < o.long * .75) c = o.fin;
    const low = v - h; if (!c && low > 0 && low < o.crest * .7 && (Math.abs(u - o.long * .38) < 1 || Math.abs(u - o.long * .74) < .9)) c = o.fin;
    if (c) px[i] = c;
  }
  for (const [mx, my] of list) { const e = o.eye ?? 2.2, ex = Math.floor(mx + e / Math.SQRT2 - .3), ey = Math.floor(my - e / Math.SQRT2 - .5); px[ey * N + ex] = '#16191c'; }
  return px;
}
const silver = ['#5f7480', '#93a7b0', '#c4d0d3', '#e9eeea'], line = ['#36464f', '#8b999c'];
save('spigola', fish({ long: 13, deep: 2.9, round: .62, tail: 3.2, crest: 1.3, c: ['#5d6f78', '#94a5ab', '#cbd4d3', '#eff1ea'], edge: ['#34434b', '#98a4a4'], fin: '#77878d' }));
save('orata', fish({ long: 11.4, deep: 4.3, round: .66, tail: 3.2, crest: 1.2, c: ['#6a7a80', '#a3b0b0', '#d2d6cf', '#eef0e6'], edge: ['#3f4d53', '#a2a79f'], fin: '#87918f', eye: 2.6, mark: (u, v, t, c) => u > 1.4 && u < 2.6 && t < -.2 ? '#e8b93a' : u > 3.4 && u < 4.5 && t < -.1 ? '#4a5254' : null }));
save('sarago', fish({ long: 11, deep: 4.6, round: .6, tail: 3, crest: 1.2, c: ['#8b979b', '#b7c0c0', '#dadeda', '#f1f2ec'], edge: ['#4b565a', '#a7adab'], fin: '#6c7679', eye: 2.6, mark: (u, v, t, c) => u > 9.3 && u < 10.9 ? '#23282a' : u > 3.6 && u < 4.7 && t < .3 ? '#3a4245' : Math.abs((u - 6) % 1.9) < .55 && u > 5 && u < 9 && t < .4 && t > -.8 ? '#8f9a9c' : null }));
save('cefalo', fish({ long: 13, deep: 2.6, round: .5, tail: 3, crest: .9, c: ['#4d5a5d', '#7f8c8b', '#b9c0ba', '#e6e7dc'], edge: ['#2d3739', '#8d958f'], fin: '#6b7675', mark: (u, v, t, c) => Math.abs(v % 1.4) < .35 && t < .3 && u > 3 ? '#66736f' : null }));
save('triglia', fish({ long: 12, deep: 2.9, round: .58, tail: 3.2, crest: 1.3, c: ['#c23f35', '#e0685a', '#f09f8c', '#f8d9c8'], edge: ['#8a2620', '#d98d7b'], fin: '#e98b4c', mark: (u, v, t, c) => t > -.05 && t < .22 && u > 2.6 ? '#f3c35a' : null }));
save('alici', fish({ long: 8.4, deep: 1.45, round: .6, tail: 2, crest: 0, c: ['#2f6171', '#6c9aa5', '#cfdcdc', '#eef3f0'], edge: ['#244a58', '#a9bcbf'], fin: '#5b7f89', eye: 1.3, places: [[.8, 9.4], [4.1, 12.4], [7.2, 15.2]] }));
save('polpo', map([
  '................', '.....aaaaa......', '....abbbbba.....', '...abccbbbda....', '...abcbbbbda....', '...abbbbbbda....', '...abbwkbwka....', '....abbbbbda....',
  '...aabbbbbbaa...', '..abdabdbadbda..', '.abda.abda.abda.', '.abda.abd..abda.', '..abda.abda.aba.', '.a.ada.a.da..ad.', '.ad.a..ad.a..da.', '..aa....aa..aa..'], { a: '#6d2f2b', b: '#b5594b', c: '#d98a73', d: '#8f4238', w: '#f0e6d2', k: '#1c1412' }));
save('seppia', map([
  '..........aaaa..', '........aabbbba.', '.......abccbdba.', '......abcbbdbba.', '.....abcbdbbbda.', '....abcbbbdbba..', '....abbdbbbbda..', '...eabbbbdbda...',
  '...eabdbbbba....', '....abbbbda.....', '...abwkbaa......', '..abbbwka.......', '.abdabda........', '.aba.abda.......', 'abda.a.ba.......', 'a..a....a.......'], { a: '#5a4634', b: '#b79a77', c: '#dcc7a4', d: '#8d6f51', e: '#cdb893', w: '#f3ecd8', k: '#16120e' }));
save('tanica', map([
  '................', '...aaa..........', '..annna.aaaaa...', '...ann.abbbba...', '...aaaabaaaaba..', '..acccccccccba..', '..acddddddddba..', '..acdebbbbedba..', '..acdbebbebdba..',
  '..acdbbeebbdba..', '..acdbbeebbdba..', '..acdbebbebdba..', '..acdebbbbedba..', '..acddddddddba..', '..abbbbbbbbbba..', '...aaaaaaaaaa...'], { a: '#4a1512', b: '#8e2420', c: '#e0584c', d: '#bb332b', e: '#7a1d1a', n: '#22262a' }));
const card = (rows, pal) => map(rows, { a: '#5d4a1e', o: '#f0cf72', g: '#b9bfc6', h: '#8f969e', ...pal });
save('gratta_cornetto', card([
  '................', '.aaaaaaaaaaaaaa.', '.aooooooooooooa.', '.aorrrrrrrryyoa.', '.aorrrrrrrywyoa.', '.aorrrrrwwwyroa.', '.aorrrrwppprroa.', '.aorrrwppprrroa.',
  '.aorrrppqrrrroa.', '.aorrpqqrrrrroa.', '.aorqqrrrrrrroa.', '.aoggghggghggoa.', '.aohgghhgghhgoa.', '.aooooooooooooa.', '.aaaaaaaaaaaaaa.', '................'], { r: '#b3202c', p: '#f04a3c', q: '#ff8a70', w: '#ffd9c8', y: '#ffe27a' }));
save('gratta_vesuvio', card([
  '................', '.aaaaaaaaaaaaaa.', '.aooooooooooooa.', '.aobbbbbbbsbboa.', '.aobbbbbssbbboa.', '.aobbbbbsbbbboa.', '.aobbbbmlmbbboa.', '.aobbbmmlmmbboa.',
  '.aobbmmmllmmboa.', '.aobmmnmmlnmmoa.', '.aommnnnmlnnmoa.', '.aoggghggghggoa.', '.aohgghhgghhgoa.', '.aooooooooooooa.', '.aaaaaaaaaaaaaa.', '................'], { b: '#2f63a8', s: '#dfe6ec', m: '#6b5a50', n: '#54463e', l: '#ff8a2a' }));
save('gratta_tesoro', card([
  '................', '.aaaaaaaaaaaaaa.', '.aooooooooooooa.', '.aovvvyvvyvvvoa.', '.aovkkkkkkkkvoa.', '.aovkwwwwwwkvoa.', '.aovkkkyykkkvoa.', '.aovyyyyyyyyvoa.',
  '.aovkwwyywwkvoa.', '.aovkwwwwwwkvoa.', '.aovkkkkkkkkvoa.', '.aoggghggghggoa.', '.aohgghhgghhgoa.', '.aooooooooooooa.', '.aaaaaaaaaaaaaa.', '................'], { v: '#1f6b46', k: '#4a2c14', w: '#8a5a2c', y: '#ffd34d' }));
