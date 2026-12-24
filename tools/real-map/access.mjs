// Find a walkable ground floor passage from the foot of every unserved stair.
// Through adjoining buildings only where an outline has no usable public front.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { city, dir, survey, index } from './packed.mjs';

const dirs = [[0,-1],[1,0],[0,1],[-1,0]], buildings = city.buildings;
export function entrances(ids, data, lanes) {
  const { cell, shops, furniture } = survey(data, lanes);
  const reserved = new Set(), occupied = new Map(), paths = [];
  const places = JSON.parse(readFileSync(join(dir,'luoghi.json')));
  for (const { at: [x,,z], size: [w,d], storey } of Object.values(places.units)) {
    if (storey !== 0) continue;
    for (let a = -1; a < w * 7; a++) for (let b = -1; b < d * 7; b++) reserved.add(index(x+a,z+b));
  }
  for (const [, , , , , , , , x, z, way] of buildings) {
    if (!way) continue;
    if (way === 1) {
      for (let i=0; i<6; i++) reserved.add(index(x+i,z));
    } else if (way < 6) {
      const [dx,dz] = dirs[way-2];
      reserved.add(index(x,z));
      reserved.add(index(x+dx,z+dz));
    } else {
      for (let a=-2; a<=2; a++) for (let b=-2; b<=2; b++) reserved.add(index(x+a,z+b));
    }
  }
  // Reject air shafts and sealed light wells. Look for an open pedestrian
  // approach large enough for a player to arrive from outside the footprint.
  const open = new Map();
  function outside(x,z) {
    const seen = new Set(), queue = [[x,z]];
    if (open.has(index(x,z))) return open.get(index(x,z));
    for (const [a,b] of queue) {
      if (seen.has(index(a,b))) continue;
      seen.add(index(a,b));
      if (seen.size >= 100) break;
      const h = cell(a,b).h;
      for (const [dx,dz] of dirs) {
        const u = cell(a+dx,b+dz);
        if (!u.id && u.s !== 1 && u.s !== 17 && Math.abs(h-u.h) <= 1) queue.push([a+dx,b+dz]);
      }
    }
    for (const v of seen) open.set(v,seen.size>=100);
    return seen.size >= 100;
  }
  function plan(id) {
    const [base,,,,,,,,sx,sz,way] = buildings[id-1];
    const start = [sx,sz + (way===1 ? 1 : 0),base];
    const queue = [[{ p:start, prev:null }]], visited = new Set();
    function push(cost,node) { (queue[cost] ??= []).push(node); }
    for (let cost=0; cost<queue.length; cost++) for (const node of queue[cost] ?? []) {
      if (node.exit) {
        const path = [];
        for (let n=node; n; n=n.prev) path.push(n.p);
        return path.reverse();
      }
      const [x,z,h] = node.p, key = index(x,z) * 1024 + h;
      if (visited.has(key)) continue;
      visited.add(key);
      const here = cell(x,z);
      for (const [dx,dz] of dirs) {
        const a=x+dx, b=z+dz, u=cell(a,b), k=index(a,b);
        if (reserved.has(k) || shops.has(k) || furniture.has(k) || u.wall === 5 || u.s === 17 || u.s===1 && !u.id) continue;
        if (!u.id && Math.abs(u.h-h)<=1 && outside(a,b) && !occupied.has(k)) {
          push(cost + (u.h===h ? 0 : 3) + ([2,3,4,5,7,9,10].includes(u.s) ? 0 : 8),
            { p:[a,b,u.h], prev:node, exit:true });
          continue;
        }
        // Avoid making a trench through open terrain. An enclosed courtyard
        // can be crossed at grade on the way to a second, external doorway.
        const other = buildings[u.id-1];
        if (other && (other[4] === 2 || other[5])) continue;
        const floor = other ? other[0] : u.h;
        for (const y of [h,h+1,h-1]) {
          if (y<0 || visited.has(k*1024+y) || occupied.has(k) && occupied.get(k)!==y) continue;
          // A tall nave can surround an elevated central drum (San Giuseppe
          // dei Vecchi). A short stair inside the nave reaches its landing.
          const rise = other?.[4]===1 ? 9 : other?.[1]>=9 ? 1 : 0;
          if (!other ? y !== floor : y < floor-3 || y > floor+rise) continue;
          const weight = 2 + (u.id && u.id!==id ? 4 : 0) + (u.wall ? 3 : 0) +
            (h!==y ? 7 : 0) + Math.abs(y-floor)*2 + (here.id!==u.id ? 4 : 0);
          push(cost+weight,{ p:[a,b,y], prev:node });
        }
      }
    }
    throw Error('No approach to building '+id+' at '+start);
  }
  for (const id of ids) {
    const path = plan(id);
    const used = new Set();
    for (const [x,z,y] of path) {
      const k=index(x,z);
      if (used.has(k)) throw Error('Passage doubles back at '+[x,z,id]);
      occupied.set(k,y);
      used.add(k);
    }
    paths.push(path);
  }
  return paths;
}
