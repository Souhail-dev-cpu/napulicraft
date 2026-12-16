// What a building is used for and which real shops open on its façades. Names and categories come from OpenStreetMap (ODbL).

/** 0 home 1 office 2 school 3 hospital 4 hotel 5 church 6 warehouse 7 museum/palace 8 station 9 garage 10 large store */
export const USE = { HOME: 0, OFFICE: 1, SCHOOL: 2, HOSPITAL: 3, HOTEL: 4, CHURCH: 5, WAREHOUSE: 6, MUSEUM: 7, STATION: 8, GARAGE: 9, STORE: 10 };
export function useOf(t, church, shed, area) {
  const b = t.building || '', a = t.amenity || '';
  if (church) return USE.CHURCH;
  if (/school|university|college|kindergarten/.test(b + a) || a === 'library') return USE.SCHOOL;
  if (/hospital|clinic|doctors/.test(b + a) || t.healthcare === 'hospital') return USE.HOSPITAL;
  if (/^(hotel|hostel|guest_house)$/.test(t.tourism || b)) return USE.HOTEL;
  if (/^(museum|gallery)$/.test(t.tourism || '') || /palace|castle/.test(b) || t.historic === 'castle' || a === 'theatre') return USE.MUSEUM;
  if (b === 'train_station' || t.railway === 'station' || t.public_transport === 'station') return USE.STATION;
  if (/garages?|parking|carport/.test(b) || a === 'parking') return USE.GARAGE;
  if (/supermarket/.test(b) || /^(supermarket|mall|department_store|wholesale)$/.test(t.shop || '')) return USE.STORE;
  if (/industrial|warehouse|hangar|barn|farm_auxiliary|manufacture/.test(b)) return USE.WAREHOUSE;
  if (/office|public|government|civic|commercial/.test(b) || t.office || /townhall|courthouse|police|fire_station|bank|post_office/.test(a)) return USE.OFFICE;
  return shed ? USE.WAREHOUSE : USE.HOME;
}

/** shop category, or null when the object is not something that opens on the street */
export function category(t) {
  const s = t.shop, a = t.amenity, n = (t.name || '') + ' ' + (t.cuisine || '');
  if (t.disused === 'yes' || /^(vacant|no)$/.test(s || '')) return null;
  if (/pizz/i.test(n) && (a === 'restaurant' || a === 'fast_food')) return 'pizzeria';
  if (a === 'restaurant' || a === 'food_court') return 'ristorante';
  if (a === 'fast_food') return 'friggitoria';
  if (/^(cafe|bar|pub|ice_cream|biergarten|nightclub)$/.test(a || '') || /^(pastry|confectionery|ice_cream|coffee|chocolate)$/.test(s || '')) return 'bar';
  if (a === 'pharmacy' || /^(chemist|medical_supply|herbalist|hearing_aids|optician)$/.test(s || '')) return 'farmacia';
  if (/^(bank|post_office|bureau_de_change)$/.test(a || '') || /^(estate_agent|insurance|travel_agent|lawyer|accountant|employment_agency|notary)$/.test(t.office || '') || /^(travel_agency|money_lender|pawnbroker)$/.test(s || '')) return 'ufficio';
  if (!s) return t.craft && !/^(yes)$/.test(t.craft) ? 'bottega' : null;
  if (/^(supermarket|convenience|deli|butcher|greengrocer|bakery|seafood|cheese|pasta|alcohol|wine|beverages|frozen_food|dairy|farm|grocery|spices|water|food|general|department_store|mall|pet|wholesale)$/.test(s)) return 'alimentari';
  if (/^(clothes|perfumery|cosmetics|shoes|boutique|bag|fashion_accessories|fabric|jewelry|watches|leather|tailor|wedding|baby_goods|sports|curtain|sewing|second_hand|charity|variety_store)$/.test(s)) return 'abbigliamento';
  if (/^(tobacco|newsagent|kiosk|lottery|e-cigarette|ticket|bookmaker)$/.test(s)) return 'tabacchi';
  if (/^(hairdresser|beauty|massage|tattoo|hairdresser_supply)$/.test(s)) return 'barbiere';
  if (/^(electronics|mobile_phone|computer|hifi|video_games|radiotechnics|electrical|lighting|appliance|photo|camera)$/.test(s)) return 'elettronica';
  if (/^(books|stationery|toys|art|music|musical_instrument|gift|copyshop|antiques|craft|model|games|religion|party|frame)$/.test(s)) return 'libreria';
  if (/^(car_repair|motorcycle_repair|motorcycle|car|tyres|car_parts|bicycle|scooter|motorcycle_parts)$/.test(s)) return 'officina';
  if (/^(florist|garden_centre)$/.test(s)) return 'fiori';
  return 'bottega';
}

const GENERIC = { pizzeria: 'Pizzeria', ristorante: 'Trattoria', friggitoria: 'Friggitoria', bar: 'Bar', farmacia: 'Farmacia', ufficio: 'Agenzia', alimentari: 'Alimentari', abbigliamento: 'Abbigliamento',
  tabacchi: 'Tabacchi', barbiere: 'Barbiere', elettronica: 'Elettronica', libreria: 'Cartoleria', officina: 'Officina', fiori: 'Fiori', bottega: 'Bottega' };
const N = [[0, -1], [1, 0], [0, 1], [-1, 0]];

/**
 * Gives every shop five metres of façade, as near as possible to its mapped point.
 * g: { inside, idx, bld, wall, depth, ground, surf, SEA, buildings }. Returns the shops; taken cells are marked in g.busy (1 façade, 2 room).
 */
export function placeShops(g, pois, stats) {
  const out = [], spot = (x, z, bid) => {
    const i = g.idx(x, z), b = g.buildings[bid]; if (g.bld[i] !== bid || !g.wall[i] || g.busy[i]) return null;
    const f = g.wall[i] >> 4, [nx, nz] = N[f], ox = x + nx, oz = z + nz, sx = -nz, sz = nx;
    if (!g.inside(ox, oz) || g.bld[g.idx(ox, oz)] || g.surf[g.idx(ox, oz)] === g.SEA) return null;
    const level = g.ground[g.idx(ox, oz)]; if (level - b.base > 1 || b.base - level > 3) return null;
    // the five front cells follow the real, possibly slanted, wall
    for (let a = -3; a <= 3; a++) {
      let hit = false;
      for (let d = -4; d <= 4 && !hit; d++) {
        const u = x + sx * a - nx * d, v = z + sz * a - nz * d; if (!g.inside(u, v)) return null;
        const k = g.idx(u, v); if (g.bld[k] !== bid) continue;
        hit = true; if (Math.abs(a) < 3 && g.busy[k] === 1) return null;
        if (Math.abs(a) < 3 && Math.abs((g.ground[g.idx(u + nx, v + nz)] ?? level) - level) > 1) return null;
        for (let e = 1; e <= (a ? 4 : 5); e++) { const q = g.idx(u - nx * e, v - nz * e); if (g.bld[q] !== bid || g.busy[q]) return null; }
      }
      if (!hit && Math.abs(a) < 3) return null;
    }
    return { f, ox, oz, sx, sz, nx, nz };
  };
  for (const p of pois) {
    const px = Math.floor(p.x), pz = Math.floor(p.z); if (!g.inside(px, pz)) continue;
    const own = g.bld[g.idx(px, pz)]; let best = null, bd = Infinity;
    for (let r = 0; r <= 26 && r < bd + 1; r++) for (let dz = -r; dz <= r; dz++) for (let dx = -r; dx <= r; dx += Math.abs(dz) === r ? 1 : Math.max(1, 2 * r)) {
      const x = px + dx, z = pz + dz; if (!g.inside(x, z)) continue;
      const k = g.idx(x, z), id = g.bld[k]; if (!id || !g.wall[k]) continue;
      const b = g.buildings[id]; if (b.kind === 1 || b.kind === 2 || b.kind === 3 || b.height < 4) continue;
      const d = Math.hypot(dx, dz) + (own && own !== id ? 12 : 0); if (d >= bd) continue;
      const s = spot(x, z, id); if (s) { best = { ...s, x, z, id }; bd = d; }
    }
    if (!best) { stats.skipped++; continue; }
    stats.placed++;
    const { x, z, sx, sz, nx, nz, id } = best;
    for (let a = -3; a <= 3; a++) for (let d = -4, start = null; d <= 11; d++) {
      const u = x + sx * a - nx * d, v = z + sz * a - nz * d; if (!g.inside(u, v)) break;
      const k = g.idx(u, v); if (g.bld[k] !== id) { if (start !== null) break; continue; }
      start ??= d; if (d - start > 7) break; g.busy[k] = d === start && Math.abs(a) < 3 ? 1 : g.busy[k] || 2;
    }
    out.push({ cat: p.cat, name: p.name || GENERIC[p.cat], x: best.ox, z: best.oz, facing: best.f });
  }
  return out;
}

/** the order is part of the tile format: RealFacades.CATS */
export const CATS = ['bar', 'pizzeria', 'ristorante', 'friggitoria', 'alimentari', 'farmacia', 'ufficio', 'abbigliamento', 'tabacchi', 'barbiere', 'elettronica', 'libreria', 'officina', 'fiori', 'bottega'];
