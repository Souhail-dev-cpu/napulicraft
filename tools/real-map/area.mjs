// The mapped area, shared by every script. Origin = centre of Piazza del Plebiscito, 1 unit = 1 metre = 1 block.
export const LAT0 = 40.8359, LON0 = 14.2486, M = 111320, K = Math.cos(LAT0 * Math.PI / 180) * M;
export const X = lon => (lon - LON0) * K, Z = lat => -(lat - LAT0) * M;
export const LAT = z => LAT0 - z / M, LON = x => LON0 + x / K;
/** tiles of 1024 m: from Nisida to Pietrarsa, from Scampia to Posillipo */
export const TILE = 1024, TX0 = -8, TX1 = 7, TZ0 = -8, TZ1 = 5;      // [first, last)
export const x0 = TX0 * TILE, x1 = TX1 * TILE, z0 = TZ0 * TILE, z1 = TZ1 * TILE;

// geographic -> UTM 33N, the grid of the laser survey
const a = 6378137, f = 1 / 298.257223563, k = .9996, e2 = f * (2 - f), ep = e2 / (1 - e2);
export function utm(la, lo) {
  const p = la * Math.PI / 180, l = (lo - 15) * Math.PI / 180, N = a / Math.sqrt(1 - e2 * Math.sin(p) ** 2), T = Math.tan(p) ** 2, C = ep * Math.cos(p) ** 2, A = l * Math.cos(p);
  const m = a * ((1 - e2 / 4 - 3 * e2 ** 2 / 64 - 5 * e2 ** 3 / 256) * p - (3 * e2 / 8 + 3 * e2 ** 2 / 32 + 45 * e2 ** 3 / 1024) * Math.sin(2 * p)
    + (15 * e2 ** 2 / 256 + 45 * e2 ** 3 / 1024) * Math.sin(4 * p) - 35 * e2 ** 3 / 3072 * Math.sin(6 * p));
  return [500000 + k * N * (A + (1 - T + C) * A ** 3 / 6), k * (m + N * Math.tan(p) * (A * A / 2 + (5 - T + 9 * C + 4 * C * C) * A ** 4 / 24))];
}
