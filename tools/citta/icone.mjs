// 16x16 pictures of the things that came with the feasts, the sea, the animals, the weddings, the doctor and the bins. Drawn pixel by pixel.
import fs from 'node:fs'; import path from 'node:path'; import { write } from '../real-map/png_out.mjs';
const N = 16, hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16));
function save(module, id, rows, pal) {
  const out = `src/features/${module}/main/resources/assets/napuli`, b = new Uint8Array(N * N * 4);
  if (rows.length !== N || rows.some(r => r.length !== N)) throw new Error(id + ' ' + rows.length + ' ' + rows.map(r => r.length));
  rows.forEach((r, y) => [...r].forEach((c, x) => { if (c !== '.') { if (!pal[c]) throw new Error(id + ' ' + c); b.set([...hex(pal[c]), 255], (y * N + x) * 4); } }));
  for (const d of ['textures/item', 'models/item', 'items']) fs.mkdirSync(path.join(out, d), { recursive: true });
  write(path.join(out, 'textures/item', id + '.png'), N, N, b);
  fs.writeFileSync(path.join(out, 'models/item', id + '.json'), JSON.stringify({ parent: 'minecraft:item/generated', textures: { layer0: 'napuli:item/' + id } }) + '\n');
  fs.writeFileSync(path.join(out, 'items', id + '.json'), JSON.stringify({ model: { type: 'minecraft:model', model: 'napuli:item/' + id } }) + '\n');
}
save('feste', 'susamielli', [
  '................', '......aaaaaa....', '....aabccccba...', '...abcccccccba..', '...abcwbaabcba..', '...abccba.aaa...', '....abcccaa.....', '.....abccwca....', '......aabccca...', '..aaa...abccba..', '.abcbaaabcwcba..', '.abcccccccccba..', '..abccwcccbba...', '...aabbbbaa.....', '.....aaaa.......', '................'],
  { a: '#4f2a14', b: '#8a5226', c: '#bd7a3a', w: '#f0d9ab' });
save('feste', 'lenticchie_cotechino', [
  '................', '................', '.....ppp........', '....prrqp.pp....', '...prqrrqprrp...', '..lprrrqrprqrpl.', '.elprqrrqprrqpe.', '.eklppppplppplke', '.eklklkllklklkle', '.weklkllklkklkew', '..wweeeeeeeeeww.', '...wwwwwwwwwww..', '....vwwwwwwwv...', '.....vvvvvvv....', '................', '................'],
  { p: '#7a2a2a', r: '#c4675a', q: '#e6a893', l: '#6f5327', k: '#93733a', e: '#cfd6da', w: '#f2f4f4', v: '#aab4ba' });
save('feste', 'batteria', [
  '................', '.........ff.....', '........f.......', '..aaaaaaaaaaaa..', '..abkbkbkbkbka..', '..akbkbkbkbkba..', '..aaaaaaaaaaaa..', '..arrrrrrrrrra..', '..arryrrrryrra..', '..arrryrryrrra..', '..aryyyyyyyyra..', '..arrryrryrrra..', '..arryrrrryrra..', '..asssssssssa...', '..aaaaaaaaaaaa..', '................'].map(r => r.replace('asssssssssa.', 'assssssssssa')),
  { a: '#3b1210', b: '#d9b25a', k: '#1c1613', r: '#c4281f', s: '#8f1a15', y: '#ffd84d', f: '#7ec85a' });
save('mare', 'crema_solare', [
  '......bbbb......', '......bccb......', '.....bbbbbb.....', '....aooooooa....', '....aoOooooa....', '....aoOooooa....', '....awwwwwwa....', '....awwyywwa....', '....awyyyywa....', '....awyyyywa....', '....awwyywwa....', '....awwwwwwa....', '....aoOooooa....', '....aoooooqa....', '....aqqqqqqa....', '.....aaaaaa.....'],
  { a: '#8a4a10', b: '#4a6a8a', c: '#86aacb', o: '#f39a2b', O: '#ffc46a', q: '#d07816', w: '#fff6e0', y: '#ffce3a' });
save('animali', 'crocchette', [
  '................', '...aaaaaaaaaa...', '...abababbaba...', '....arrrrrra....', '...arrrrrrrra...', '..arrrwwwwrrra..', '..arrwwbbwwrra..', '..arrwbwwbwrra..', '..arrwbbbbwrra..', '..arrwwbbwwrra..', '..arrrwwwwrrra..', '..arrrrrrrrrra..', '..asrkkrrkkrsa..', '..askkkkkkkksa..', '..aaaaaaaaaaaa..', '................'],
  { a: '#5c1f16', r: '#c8452f', s: '#9a3122', b: '#5a3a22', w: '#f6e9cf', k: '#8a5a2f' });
save('matrimonio', 'anello', [
  '................', '......www.......', '.....wccdw......', '.....wcddw......', '......wdw.......', '.....aayaa......', '....ayyyyya.....', '...ayyaaayya....', '...aya...aqa....', '..aya.....aqa...', '..aya.....aqa...', '...aya...aqa....', '...ayyaaaqqa....', '....aqqqqqa.....', '.....aaaaa......', '................'],
  { a: '#7a5310', y: '#ffd84d', q: '#d09a24', w: '#ffffff', c: '#d5f4ff', d: '#7fd0ee' });
save('matrimonio', 'bouquet', [
  '................', '....ww..pp......', '...wpwwpPPp.....', '..gwwPPwpPpwg...', '..pppPyPwwwyw...', '.gpPppPPwyww.g..', '..pppwwppwwpp...', '..gwwwywpPPpg...', '...gwwwppPpg....', '....gggggg......', '.....rrrr.......', '.....gRRg.......', '......gg........', '.....g.gg.......', '.....g..g.......', '................'],
  { w: '#fff7f2', p: '#f2a3b8', P: '#d9698a', y: '#ffe08a', g: '#4f8a45', r: '#f7e3e8', R: '#d8b8c2' });
save('salute', 'sciroppo', [
  '......wwww......', '......wxxw......', '......wwww......', '......abba......', '.....abbbba.....', '....abcbbbba....', '....abcbbbba....', '....awwwwwwa....', '....awrwwwwa....', '....arrrwwwa....', '....awrwyywa....', '....awwwwwwa....', '....abcbbbba....', '....abbbbbda....', '....adddddda....', '.....aaaaaa.....'],
  { a: '#3d1a0e', b: '#8a3f1c', c: '#c8733c', d: '#64290f', w: '#f4f1ea', x: '#c9c5bb', r: '#d0312a', y: '#8fa9b8' });
save('salute', 'digestivo', [
  '................', '..aaaaaaaaaaaa..', '..awwwwwwwwwwa..', '..agggggggggga..', '..awwwwwwwwwwa..', '..awwwlllwwwwa..', '..awwlyylgwwwa..', '..awwlyyylgwwa..', '..awwwlllgwwwa..', '..awwwwwwwwwwa..', '..agggggggggga..', '..agGgGgGgGgga..', '..agggggggggga..', '..awwwwwwwwwwa..', '..aaaaaaaaaaaa..', '................'],
  { a: '#2f5a4a', w: '#f7f8f2', g: '#3fa277', G: '#c9eedd', l: '#c7a800', y: '#ffe23f' });
save('salute', 'ricetta', [
  '................', '...aaaaaaaaa....', '...awwwwwwwaa...', '...awrwwwwwwa...', '...arrrwbbbwa...', '...awrwwwwwwa...', '...awwwwwwwwa...', '...awbbbbbbwa...', '...awwwwwwwwa...', '...awbbbbbwwa...', '...awwwwwwwwa...', '...awbbbwwwwa...', '...awwwwwiiwa...', '...awwwwiwiia...', '...aaaaaaaaaa...', '................'],
  { a: '#8d8a80', w: '#fbfaf4', r: '#cf3830', b: '#a9b0b8', i: '#2f4f9a' });
save('rifiuti', 'ramazza', [
  '.............aa.', '............aba.', '...........aba..', '..........aba...', '.........aba....', '........aba.....', '.......aba......', '......aba.......', '....rrba........', '...grrra........', '..gghrrr........', '.gghghrr........', '.ghghghg........', '.hghghg.........', '..ghgh..........', '................'],
  { a: '#5a3a1a', b: '#a8773c', r: '#c23a2c', g: '#5f8a3a', h: '#93b85a' });
save('rifiuti', 'sacchetto', [
  '................', '......a..a......', '......abba......', '.......bb.......', '.....abccba.....', '....abcdccba....', '...abcdcccbba...', '...abcdccccba...', '..abccdccccbba..', '..abcccccccbba..', '..abcccccccbba..', '..abbcccccbbba..', '...abbcccbbba...', '...aabbbbbbaa...', '.....aaaaaa.....', '................'],
  { a: '#1c1f22', b: '#33383d', c: '#4b5259', d: '#8b959e' });
