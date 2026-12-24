// Correct sudden jumps in the road surface where the survey follows a hillside.
// One grid for the whole city, including roads that run across tile boundaries.
export function grades([x0, z0, width, depth]) {
  const stride = width + 2, at = (x, z) => (z - z0 + 1) * stride + x - x0 + 1;
  const steps = [-stride, 1, stride, -1];
  const grid = new Uint16Array((depth + 2) * stride);
  const ROAD = 1024, LOCK = 2048, LAND = 4096, STEP = 8192, raw = i => (grid[i] & 1023) - 1;
  const height = i => grid[i] & LAND ? -1 : raw(i);
  // Keep the edge of stairs, paths, quays, beaches, pitches and tracks at its original level.
  const fixed = new Set([5, 7, 11, 13, 15, 16]);
  const protect = (x, z) => { grid[at(x, z)] = (grid[at(x, z)] & ~STEP) | LOCK; };
  const axis = new Int8Array(grid.length), reserved = (x,z) => (grid[at(x,z)] & LOCK)!==0;
  function cell(x, z, s, h, dist, dx, dz) {
    const road = s === 2 || s === 9 || s === 10 || dist<=4.41 && (s===4 || s===8);
    if (road && dist<=6.25) axis[at(x,z)]=(dz+3)*7+dx+4;
    if (road || s === 3 || s === 4 || s === 8) grid[at(x, z)] |= (h + 1) | (road ? ROAD : 0);
    else if (s === 5 && !(grid[at(x,z)] & LOCK)) grid[at(x,z)] |= (h + 1) | LOCK | STEP;
    else if (fixed.has(s)) grid[at(x, z)] |= (h + 1) | LOCK;
    else if (s === 6 || s === 0) grid[at(x, z)] |= (h + 1) | LAND;
  }

  // Spread a lower and an upper bound from each abrupt step along the pavement.
  // Heights here are in half blocks. The bounds meet halfway to balance cut and fill.
  function envelope(seeds, sign) {
    const bound = new Map(), queue = [...seeds];
    for (let k = 0; k < queue.length; k++) {
      const i = queue[k], h = bound.get(i) ?? sign * 2 * height(i);
      for (const step of steps) {
        const j = i + step;
        if (height(j) < 0) continue;
        const next = h - ((grid[i] & grid[j] & ROAD) ? 1 : 2);
        if (next > (bound.get(j) ?? sign * 2 * height(j))) {
          bound.set(j, next);
          queue.push(j);
        }
      }
    }
    return bound;
  }

  function solve() {
    const seeds = new Set();
    for (let i = stride; i < grid.length - stride; i++) {
      if (height(i) < 0) continue;
      for (const j of [i - 1, i - stride]) if (height(j) >= 0 && !(grid[i] & grid[j] & LOCK) && Math.abs(height(i) - height(j)) > 1) {
        seeds.add(i);
        seeds.add(j);
      }
    }
    const lower = envelope(seeds, 1), upper = envelope(seeds, -1);
    const changes = new Map();
    for (const i of new Set([...lower.keys(), ...upper.keys()])) {
      if (grid[i] & LOCK) continue;
      const h = height(i), y = Math.round(((lower.get(i) ?? 2 * h) - (upper.get(i) ?? -2 * h)) / 4);
      if (y !== h) changes.set(i, y);
    }
    // On a bend the laser survey can slope across both branches. Bring the
    // wheels towards the height at the centre of their own road, before
    // applying the doorway and step constraints. Keep gentle cambers.
    const camber = new Map();
    for (let i=stride;i<grid.length-stride;i++) {
      if (!axis[i] || grid[i]&LOCK) continue;
      const code=axis[i]-1, j=i+(code%7-3)+(Math.floor(code/7)-3)*stride;
      if (!(grid[j]&ROAD) || j===i) continue;
      const h=height(i), centre=height(j);
      if (centre===h) continue;
      let high=Math.max(h,centre), low=Math.min(h,centre);
      for (const d of steps) for (const k of [i+d,j+d]) if (grid[k]&ROAD) {
        high=Math.max(high,height(k));
        low=Math.min(low,height(k));
      }
      if (high-low>=2 && !changes.has(i)) camber.set(i,h+Math.sign(centre-h));
    }
    for (const [i,h] of camber) changes.set(i,h);
    // At fixed entrances, shorten a ramp towards its original elevation until
    // every previously passable edge remains passable. Never increase a jump.
    const pending = [...changes.keys()], value = i => changes.get(i) ?? height(i);
    for (let k = 0; k < pending.length; k++) {
      const i = pending[k];
      for (const d of steps) {
        const j = i + d;
        if (height(j) < 0) continue;
        const limit = Math.max(1, Math.abs(height(i) - height(j)));
        const high = value(i) > value(j) ? i : j, low = high === i ? j : i;
        if (value(high) - value(low) <= limit) continue;
        if (value(high) > height(high)) {
          changes.set(high, Math.max(height(high), value(low) + limit));
          pending.push(high);
        }
        if (value(high) - value(low) > limit) {
          changes.set(low, value(high) - limit);
          pending.push(low);
        }
      }
    }
    // A fixed threshold may have stopped a whole ramp in the first pass.
    // Try moving each side one block, carrying along all cells that would
    // otherwise acquire a new step. Commit only the cheaper feasible move.
    function shift(root, sign, allowRetainingWall = false) {
      const move = new Set([root]);
      for (const i of move) {
        if (grid[i] & LOCK && (!(grid[i] & STEP) || Math.abs(value(i) + sign - height(i)) > 1)) return null;
        for (const d of steps) {
          const j = i + d;
          if (height(j) < 0 || move.has(j)) continue;
          const limit = grid[i] & grid[j] & ROAD ? 1 : Math.max(1, Math.abs(height(i) - height(j)));
          if (allowRetainingWall && limit > 1) continue;
          if (sign * (value(i) - value(j)) >= limit) move.add(j);
        }
      }
      return move;
    }
    for (let i = stride; i < grid.length - stride; i++) {
      if (!(grid[i] & ROAD)) continue;
      for (const j of [i + 1, i + stride]) {
        if (!(grid[j] & ROAD) || Math.abs(height(i) - height(j)) <= 1) continue;
        while (Math.abs(value(i) - value(j)) > 1) {
          const high = value(i) > value(j) ? i : j, low = high === i ? j : i;
          let up = shift(low, 1), down = shift(high, -1);
          // Opposite pavements can serve doors on two different levels.
          // Keep the landings, finish the carriageway between them.
          if (!up && !down) {
            up = shift(low, 1, true);
            down = shift(high, -1, true);
          }
          if (!up && !down) throw Error('Incompatible road constraints at '+[i % stride - 1 + x0,Math.floor(i / stride)-1+z0]);
          const lift = up && (!down || up.size < down.size);
          for (const p of lift ? up : down) changes.set(p, value(p) + (lift ? 1 : -1));
        }
      }
    }
    // Blend shoulders back into the approach, stopping at protected doors.
    for (const i of [...changes.keys()]) {
      if (!(grid[i] & ROAD)) continue;
      for (const d of steps) {
        const j = i + d;
        if (height(j) < 0 || grid[j] & ROAD) continue;
        while (Math.abs(value(i) - value(j)) > Math.max(1, Math.abs(height(i) - height(j)))) {
          const sign = Math.sign(value(i) - value(j)), move = shift(j, sign);
          if (!move || [...move].some(k => grid[k] & ROAD)) break;
          for (const p of move) changes.set(p, value(p) + sign);
        }
      }
    }
    // The survey interpolates across both arms of the Sant'Antonio hairpin.
    // Follow the lower street's landings and taper into the bank between
    // the two roads, keeping each shop and the upper carriageway in place.
    for (let z=656;z<=685;z++) {
      const centre=z<=676 ? -2458+(z-676)*.57 : -2458+(z-676)*1.15;
      const target=z<666 ? 6 : z<677 ? 5 : z<682 ? 4 : 3;
      for (let x=Math.ceil(centre-2.4);x<=centre+2.4;x++) {
        const i=at(x,z);
        if (height(i)<0 || grid[i]&LOCK) continue;
        const sign=Math.sign(target-value(i));
        if (!sign) continue;
        while (value(i)!==target) {
          const move=shift(i,sign);
          if (!move || [...move].some(k=>grid[k]&LOCK || Math.abs(value(k)+sign-height(k))>2)) break;
          for (const k of move) changes.set(k,value(k)+sign);
        }
      }
    }
    const byTile = new Map(), walls = [];
    let maxChange = 0, changed = 0, shoulders = 0;
    for (const [i, h] of changes) {
      if (h === height(i)) continue;
      if (grid[i] & LOCK && !(grid[i] & STEP) || h < 0 || h + 62 >= 576) throw Error('Invalid street elevation at ' + i);
      for (const d of steps) {
        const j = i + d;
        if (height(j) >= 0 && Math.abs(h - value(j)) > Math.max(1, Math.abs(height(i) - height(j)))) {
          if (Math.abs(height(i)-height(j)) <= 1 || grid[i] & grid[j] & ROAD) throw Error('New jump between ' + i + ' and ' + j);
          if (i < j || !changes.has(j) || value(j) === height(j)) {
            shoulders++;
            walls.push([i % stride - 1 + x0,Math.floor(i / stride)-1+z0,d,value(i),value(j)]);
          }
        }
      }
      const x = i % stride - 1 + x0, z = Math.floor(i / stride) - 1 + z0;
      const key = (x >> 10) + '_' + (z >> 10);
      if (!byTile.has(key)) byTile.set(key, []);
      byTile.get(key).push(((z & 1023) << 20) | ((x & 1023) << 10) | h);
      maxChange = Math.max(maxChange, Math.abs(height(i) - h));
      changed++;
    }
    const jumps = [];
    const stats = { changed, maxChange, shoulders, before: 0, after: 0, maxBefore: 0, maxAfter: 0, seamsBefore: 0, seamsAfter: 0 };
    for (let i = stride; i < grid.length - stride; i++) {
      if (!(grid[i] & ROAD)) continue;
      for (const d of [1, stride]) {
        const j = i + d, raw = Math.abs(height(i) - height(j));
        if (!(grid[j] & ROAD) || raw <= 1) continue;
        const delta = Math.abs(value(i) - value(j));
        const seam = ((d === 1 ? j % stride - 1 : Math.floor(j / stride) - 1) & 1023) === 0;
        stats.before++;
        if (seam) stats.seamsBefore++;
        if (delta > 1) {
          stats.after++;
          jumps.push([i % stride - 1 + x0, Math.floor(i / stride) - 1 + z0, d === 1 ? 'E' : 'S', delta]);
          if (seam) stats.seamsAfter++;
        }
        stats.maxBefore = Math.max(stats.maxBefore, raw);
        stats.maxAfter = Math.max(stats.maxAfter, delta);
      }
    }
    stats.camber = [...camber].filter(([i,h])=>value(i)===h).length;
    stats.hills = smoothHills();
    function smoothHills() {
      const lower = new Map(), upper = new Map(), seeds = new Set();
      const ground = i => changes.get(i) ?? raw(i);
      const free = i => (grid[i] & (LAND | LOCK)) === LAND;
      const report = { changed: 0, before: 0, after: 0, maxBefore: 0, maxAfter: 0 };
      for (let i = stride; i < grid.length - stride; i++) {
        if (!free(i)) continue;
        const h = raw(i);
        for (const d of steps) {
          const j = i + d;
          if (raw(j) < 0 || free(j) && d < 0) continue;
          const diff = Math.abs(h - (free(j) ? raw(j) : ground(j)));
          if (diff <= 1) continue;
          seeds.add(i);
          seeds.add(j);
          if (free(j)) {
            report.before++;
            report.maxBefore = Math.max(report.maxBefore, diff);
          }
        }
      }
      // Spread cuts and fills over the slope, leaving the built city, cliffs
      // on the coast, water and reserved locations at their surveyed levels.
      function spread(bound, sign, sources, rise=1) {
        const queue = [...sources];
        for (let k = 0; k < queue.length; k++) {
          const i = queue[k], h = bound.get(i) ?? sign * ground(i);
          for (const d of steps) {
            const j = i + d;
            if (!free(j) || h - rise <= (bound.get(j) ?? sign * ground(j))) continue;
            bound.set(j, h - rise);
            queue.push(j);
          }
        }
      }
      spread(lower, 1, seeds);
      spread(upper, -1, seeds);
      const shoulders = new Set();
      for (const i of seeds) if (!free(i)) shoulders.add(i);
      for (const i of new Set([...lower.keys(), ...upper.keys()])) {
        const h = raw(i), y = Math.round(((lower.get(i) ?? h) - (upper.get(i) ?? -h)) / 2);
        if (h !== y) changes.set(i, y);
        for (const d of steps) if (!free(i+d) && raw(i+d)>=0) shoulders.add(i+d);
      }
      // The pavement itself is fixed. Continue its grade onto both banks
      // instead of leaving half the original cliff at the kerb.
      lower.clear();
      upper.clear();
      spread(upper, -1, shoulders);
      for (const [i,h] of upper) changes.set(i,-h);
      // When two roads on different levels are closer than their rise,
      // propagate the uphill fill last, leaving a retaining wall on the low side.
      spread(lower, 1, shoulders);
      for (const [i,h] of lower) changes.set(i,h);
      // Above the coast a footpath can be 116 m higher than a road only
      // 75 m away. A strict 1:1 ramp would shift a 41 m cliff to the kerb.
      // Distribute that unavoidable rise over the bank in two-block terraces.
      upper.clear();
      spread(upper, -1, shoulders, 2);
      for (const [i,h] of upper) changes.set(i,-h);
      // On coastal escarpments a protected landing can be 30 m above a
      // street ten metres away. Keep a shelf at the doorway, and taper its
      // retaining face into the hillside instead of leaving a lone pillar.
      const landings = [...shoulders].filter(i => grid[i] & LAND);
      for (const sign of [-1,1]) {
        lower.clear();
        spread(lower, sign, landings, 2);
        for (const [i,h] of lower) changes.set(i,sign*h);
      }
      for (const sign of [-1,1]) {
        lower.clear();
        spread(lower, sign, shoulders, 4);
        for (const [i,h] of lower) changes.set(i,sign*h);
      }
      for (const [i,y] of changes) {
        if (!free(i) || raw(i) === y) continue;
        const x = i % stride - 1 + x0, z = Math.floor(i / stride) - 1 + z0;
        const key = (x >> 10) + '_' + (z >> 10);
        if (!byTile.has(key)) byTile.set(key, []);
        byTile.get(key).push(((z & 1023) << 20) | ((x & 1023) << 10) | y);
        report.changed++;
        changed++;
      }
      for (const i of new Set([...seeds, ...changes.keys()])) if (free(i)) for (const d of steps) {
        const j = i + d;
        if (raw(j)<0) continue;
        const diff = Math.abs(ground(i) - ground(j));
        if (!free(j)) {
          if (diff > (report.maxBank ?? 0)) {
            report.maxBank = diff;
            report.bankAt = [i % stride - 1 + x0, Math.floor(i / stride) - 1 + z0];
          }
          continue;
        }
        if (diff > 1 && (i < j || !changes.has(j) && !seeds.has(j))) report.after++;
        report.maxAfter = Math.max(report.maxAfter, diff);
      }
      return report;
    }
    const out = Buffer.alloc(4 + byTile.size * 8 + changed * 4);
    let offset = out.writeInt32BE(byTile.size);
    for (const [key, entries] of byTile) {
      const [tx, tz] = key.split('_').map(Number);
      offset = out.writeInt16BE(tx, offset);
      offset = out.writeInt16BE(tz, offset);
      offset = out.writeInt32BE(entries.length, offset);
      for (const item of entries.sort((a, b) => a - b)) offset = out.writeInt32BE(item, offset);
    }
    return { data: out, stats, jumps, walls };
  }
  // An extra half slab at a registered arrival would put feet inside a
  // block. Keep the four neighbours that determine the slab unchanged.
  function keepLanding(x,z) {
    for (const d of [0,...steps]) {
      const i = at(x,z)+d;
      if (grid[i] & LAND) grid[i] |= LOCK;
    }
  }
  return { cell, protect, reserved, keepLanding, solve };
}
