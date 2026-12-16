// Blockstates, item definitions and names for the street furniture exported by tools/blockbench/street.js
import fs from 'node:fs';
const R = new URL('../../', import.meta.url), A = new URL('src/features/world/main/resources/assets/napuli/', R);
const names = { // Italian, Neapolitan, English
  palo_segnale: ['Palo per segnali', "Palo p' 'e signale", 'Sign pole'], palo_lampione: ['Colonna del lampione', "Culonna d' 'o lampione", 'Street lamp column'],
  segnale_stop: ['Segnale di stop', "Signale 'e stop", 'Stop sign'], segnale_precedenza: ['Segnale dare precedenza', "Signale 'e precedenza", 'Give way sign'],
  segnale_divieto_accesso: ["Segnale senso vietato", "Signale ca nun se po' trasì", 'No entry sign'], segnale_divieto_sosta: ['Segnale divieto di sosta', "Signale 'e divieto 'e sosta", 'No parking sign'],
  segnale_senso_unico: ['Segnale senso unico', "Signale 'e senso unico", 'One way sign'], segnale_pedonale: ['Segnale attraversamento pedonale', "Signale d' 'e strisce", 'Pedestrian crossing sign'],
  segnale_parcheggio: ['Segnale parcheggio', "Signale d' 'o parcheggio", 'Parking sign'], segnale_taxi: ['Segnale taxi', "Signale d' 'e tassì", 'Taxi sign'],
  semaforo: ['Semaforo', "Semaforo", 'Traffic light'], palina: ['Palina della fermata', "Palina d' 'a fermata", 'Bus stop pole'], pensilina: ['Pensilina della fermata', "Pensilina d' 'a fermata", 'Bus shelter'],
  insegna_metro: ['Insegna della metro', "'Nzegna d' 'a metro", 'Metro sign'], lampione: ['Lanterna del lampione', "Lanterna d' 'o lampione", 'Street lantern'], panchina: ['Panchina', 'Panchina', 'Bench'],
  cestino: ['Cestino', "Cestino d' 'a munnezza", 'Waste bin'], campana: ['Campana del vetro', "Campana d' 'o vetro", 'Glass recycling bell'], cassonetto: ['Cassonetto', "Cassunetto d' 'a munnezza", 'Dumpster'],
  cabina: ['Cabina telefonica', "Cabina d' 'o telefono", 'Phone box'], buca_lettere: ['Cassetta delle lettere', "Cascetta d' 'e llettere", 'Post box'], fontanella: ['Fontanella', 'Funtanella', 'Drinking fountain'],
  idrante: ['Idrante', 'Idrante', 'Fire hydrant'], dissuasore: ['Paletto dissuasore', "Paletto 'e fierro", 'Bollard'], statua: ['Statua di marmo', "Statua 'e marmo", 'Marble statue'], statua_equestre: ['Statua equestre di bronzo', "Cavallo 'e bronzo", 'Bronze horseman'],
  croce_farmacia: ['Croce della farmacia', "Croce d' 'a farmacia", 'Pharmacy cross'], insegna_negozio: ['Insegna del negozio', "'Nzegna d' 'a puteca", 'Shop sign'], targa_via: ['Targa stradale in marmo', "Targa d' 'a via", 'Marble street plate']
};
const write = (p, o) => { const u = new URL(p, A); fs.mkdirSync(new URL('.', u), { recursive: true }); fs.writeFileSync(u, JSON.stringify(o, null, 2) + '\n'); };
for (const id of Object.keys(names)) {
  const v = {}; ['north', 'east', 'south', 'west'].forEach((f, i) => { const model = id === 'semaforo' && i % 2 ? 'napuli:block/semaforo_verde' : `napuli:block/${id}`; v[`facing=${f}`] = i ? { model, y: i * 90 } : { model }; });
  // the horseman is larger than a block model may be: only its particles come from the blockstate
  write(`blockstates/${id}.json`, { variants: id === 'statua_equestre' ? { '': { model: 'napuli:block/statua_equestre_base' } } : v });
  write(`items/${id}.json`, { model: { type: 'minecraft:model', model: `napuli:block/${id}` } });
}
const places = { plebiscito: 'Piazza del Plebiscito', palazzo_reale: 'Palazzo Reale', san_carlo: 'Teatro di San Carlo', galleria: 'Galleria Umberto I', maschio_angioino: 'Maschio Angioino', castel_dell_ovo: "Castel dell'Ovo", toledo: 'Via Toledo', quartieri_spagnoli: 'Quartieri Spagnoli', municipio: 'Piazza Municipio', lungomare: 'Lungomare', duomo: "Duomo", san_gregorio_armeno: "San Gregorio Armeno", piazza_del_gesu: "Piazza del Gesù Nuovo", piazza_dante: "Piazza Dante", garibaldi: "Piazza Garibaldi", centro_direzionale: "Centro Direzionale", piazza_mercato: "Piazza Mercato", sanita: "Rione Sanità", capodimonte: "Capodimonte", sant_elmo: "Castel Sant'Elmo", vomero: "Piazza Vanvitelli", piazza_amedeo: "Piazza Amedeo", mergellina: "Mergellina", posillipo: "Parco Virgiliano", nisida: "Nisida", maradona: "Stadio Maradona", bagnoli: "Bagnoli", camaldoli: "Camaldoli", scampia: "Scampia", secondigliano: "Secondigliano", poggioreale: "Poggioreale", ponticelli: "Ponticelli", san_giovanni: "San Giovanni a Teduccio", pietrarsa: "Pietrarsa" };
const welcome = ['%s, Napoli in scala reale: un blocco è un metro.', "%s, Napule 'ngrandezza overa: nu blocco è nu metro.", '%s, real-size Naples: one block is one metre.'];
['it_it', 'nap_it', 'en_us'].forEach((lang, i) => {
  const f = new URL(`src/features/core/main/resources/assets/napuli/lang/${lang}.json`, R), raw = fs.readFileSync(f, 'utf8'), j = JSON.parse(raw);
  // adds only the missing lines, the rest of the file keeps its order and formatting
  const add = { ...Object.fromEntries(Object.entries(names).map(([id, n]) => ['block.napuli.' + id, n[i]])), ...Object.fromEntries(Object.entries(places).map(([id, n]) => ['napuli.real.place.' + id, n])), 'napuli.real.welcome': welcome[i] };
  const lines = Object.entries(add).filter(([k]) => !(k in j)).map(([k, v]) => '  ' + JSON.stringify(k) + ': ' + JSON.stringify(v));
  if (lines.length) fs.writeFileSync(f, raw.replace(/\s*\}\s*$/, m => ',\n' + lines.join(',\n') + m));
});
// displays: pieces taller than a block must fit the inventory slot
for (const id of ['statua', 'statua_equestre', 'palina', 'pensilina', 'insegna_metro', 'cabina', 'panchina', 'campana', 'cassonetto', 'buca_lettere']) {
  const u = new URL(`models/block/${id}.json`, A), m = JSON.parse(fs.readFileSync(u, 'utf8')), s = /pensilina|equestre/.test(id) ? .3 : /palina|metro|cabina/.test(id) ? .38 : .48;
  m.display = { gui: { rotation: [25, 215, 0], translation: [0, id === 'cabina' ? -3 : /campana|buca|cassonetto/.test(id) ? -1.5 : 0, 0], scale: [s, s, s] }, ground: { translation: [0, 2, 0], scale: [.22, .22, .22] }, fixed: { scale: [.35, .35, .35] }, thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [.25, .25, .25] }, firstperson_righthand: { rotation: [0, 215, 0], scale: [.28, .28, .28] } };
  fs.writeFileSync(u, JSON.stringify(m));
}
write('models/block/statua_equestre_base.json', { textures: { particle: 'napuli:block/statua_equestre' } });
console.log('ok', Object.keys(names).length);
