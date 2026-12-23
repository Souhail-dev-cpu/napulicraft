// The offices that the map only knows as "Agenzia" become driving schools, family doctors and vets, spread over the city.
import fs from 'node:fs';
const [, , items] = process.argv, all = JSON.parse(fs.readFileSync(items)).filter(i => i[0] === 's' && i[1] === 'ufficio' && i[5] === 'Agenzia').sort((a, b) => Math.hypot(a[2], a[3]) - Math.hypot(b[2], b[3]));
const names = { guida: ['Autoscuola Vesuvio', 'Autoscuola Partenope', 'Autoscuola Santa Lucia', 'Autoscuola Tirreno', 'Autoscuola Capodimonte', 'Autoscuola Il Volante', 'Autoscuola Golfo', 'Autoscuola Sebeto', 'Autoscuola Frizione', 'Autoscuola Sprint'],
  medico: ['Studio medico Esposito', 'Studio medico Russo', 'Studio medico De Falco', 'Studio medico Cuomo', 'Studio medico Iovine', 'Studio medico Amitrano', 'Studio medico Scala', 'Studio medico Vitale', 'Studio medico Panico', 'Studio medico Borrelli'],
  veterinario: ['Ambulatorio veterinario San Rocco', 'Ambulatorio veterinario Zampa Felice', 'Ambulatorio veterinario Miciò', 'Ambulatorio veterinario Pulcinella', 'Ambulatorio veterinario Sirena', 'Ambulatorio veterinario Fuffi', 'Ambulatorio veterinario del Golfo', 'Ambulatorio veterinario Vulcano', 'Ambulatorio veterinario Baffi', 'Ambulatorio veterinario Cuccioli'] };
const out = [], left = [...all], kinds = Object.keys(names), placed = { guida: [], medico: [], veterinario: [] };
for (let n = 0; left.length; n++) { const k = kinds[n % 3]; if (placed[k].length >= 10) break; // the farthest from the others of its kind, the first three near the centre
  const d = i => Math.min(n < 3 ? 1e9 : 1e8, ...placed[k].map(p => Math.hypot(p[2] - i[2], p[3] - i[3]))) - (n < 6 ? Math.hypot(i[2], i[3]) * 2 : 0); left.sort((a, b) => d(b) - d(a)); const i = left.shift(); placed[k].push(i); out.push([i[2], i[3], k, names[k][placed[k].length - 1]]); }
fs.writeFileSync('src/features/salute/main/resources/data/napuli/uffici.json', JSON.stringify(out) + '\n'); console.log(out.map(o => o.join(' ')).join('\n'));
