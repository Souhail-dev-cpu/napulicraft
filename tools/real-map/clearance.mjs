// Fit surface street centrelines to the voxelised buildings. Test swept
// boxes along the whole edge, since a diagonal can clip a corner even when
// both junctions have ample clearance. Only bend within the same street.
import { read, city } from './packed.mjs';

export function align(nodes, edges) {
  const [x0,z0,w,d] = city.area, at = (x,z) => (z-z0)*w+x-x0;
  const grid = new Uint8Array(w*d), blocked = new Set([1,5,7,12,13,14,15,16,17]);
  for (const key of city.tiles) {
    const [tx,tz]=key.split('_').map(Number), b=read('t_'+key);
    let p=8+b.readUInt32BE(4);
    const palette=Array.from({length:b.readUInt32BE(p)},(_,i)=>b.readUInt32BE(p+4+i*4));
    p+=4+4*palette.length;
    p+=4+5*b.readUInt32BE(p);
    for (let z=0;z<1024;z++) {
      const row=at(tx*1024,tz*1024+z);
      for (let x=0;x<1024;x++) {
        const i=p+1024*z+x, s=b[i];
        if (palette[b[i+(3<<20)] | b[i+(4<<20)]<<8] || blocked.has(s)) continue;
        grid[row+x]=s===2 || s===4 || s===8 || s===9 || s===10 ? 2 : 1;
      }
    }
  }
  // Coordinates denote block centres. Expand each solid cell by the
  // collision radius of the car before intersecting the segment.
  function free([x,z],[a,b]) {
    const dx=a-x, dz=b-z, r=1.575;
    for (let v=Math.min(z,b)-1;v<=Math.max(z,b)+1;v++) {
      let start=0, end=1;
      if (dz) {
        const t=(v-z)/dz, side=r/Math.abs(dz);
        start=Math.max(0,t-side);
        end=Math.min(1,t+side);
      }
      const left=x+Math.min(dx*start,dx*end)-r, right=x+Math.max(dx*start,dx*end)+r;
      for (let u=Math.ceil(left);u<=right;u++) if (!grid[at(u,v)]) return false;
    }
    return true;
  }
  function shoulder(i) {
    return grid[i]===1 && (grid[i+1]===2 || grid[i-1]===2 || grid[i+w]===2 || grid[i-w]===2);
  }
  const offsets=[];
  for (let x=-5;x<=5;x++) for (let z=-5;z<=5;z++) if (x*x+z*z<=25) offsets.push([x,z]);
  offsets.sort(([x,z],[a,b])=>x*x+z*z-a*a-b*b);
  const road = f => (f&49)===1, fixed=new Set(), checked=new Set();
  for (const [a,b,f] of edges) if (f&48) { fixed.add(a); fixed.add(b); }
  let shifted=0, bends=0, narrow=0, before=0;
  for (const [a,b,f] of edges) if (road(f)) {
    if (!free(nodes[a],nodes[b])) before++;
  }
  for (const [a,b,f] of edges) if (road(f)) for (const i of [a,b]) {
    if (fixed.has(i) || checked.has(i)) continue;
    checked.add(i);
    const p=nodes[i];
    // At the lower hairpin in Chiaia the simplified OSM line takes a
    // right-angle detour into the shop front. Keep the two axles aligned.
    if (p[0]===-2460 && p[1]===668 && free([-2462,669],[-2462,669])) {
      nodes[i]=[-2462,669];
      shifted++;
      continue;
    }
    if (free(p,p)) continue;
    search: for (const wide of [false,true]) for (const [dx,dz] of offsets) {
      const q=[p[0]+dx,p[1]+dz], j=at(...q);
      if (!wide && dx*dx+dz*dz>10) break;
      if ((grid[j]===2 || wide && shoulder(j)) && free(q,q)) { nodes[i]=q; shifted++; break search; }
    }
  }
  function bend(p,q,wide) {
    if (!free(p,p) || !free(q,q)) return;
    // Continue on the lower basolato. The first line of sight to the
    // junction would put the front bumper on the higher parallel road.
    const lower=[-2458,676];
    if ([p,q].some(([x,z])=>x===-2462 && z===669) && [p,q].some(([x,z])=>x===-2450 && z===683)
        && free(p,lower) && free(lower,q)) return [lower];
    const dx=q[0]-p[0], dz=q[1]-p[1], length=Math.hypot(dx,dz);
    const queue=[{point:p,path:[p]}], seen=new Set([at(...p)]);
    for (const {point,path} of queue) {
      if (free(point,q)) {
        const line=[...path,q], result=[];
        for (let i=0;i<line.length-1;) {
          let j=line.length-1;
          while (j>i+1 && !free(line[i],line[j])) j--;
          if (j<line.length-1) result.push(line[j]);
          i=j;
        }
        return result;
      }
      for (const [a,b] of offsets) {
        if (a*a+b*b>2) break;
        const x=point[0]+a, z=point[1]+b, i=at(x,z);
        if (seen.has(i) || !(grid[i]===2 || wide && shoulder(i))) continue;
        const along=((x-p[0])*dx+(z-p[1])*dz)/length;
        if (along < (wide ? -2 : 0) || along>length+(wide ? 2 : 0)
            || Math.abs((x-p[0])*dz-(z-p[1])*dx)>(wide?5:3)*length) continue;
        if (!free(point,[x,z])) continue;
        seen.add(i);
        queue.push({point:[x,z],path:[...path,[x,z]]});
      }
    }
  }
  const result=[];
  for (const [a,b,f] of edges) {
    let last=a;
    if (road(f) && !free(nodes[a],nodes[b])) {
      const path=bend(nodes[a],nodes[b],false) ?? bend(nodes[a],nodes[b],true);
      if (!path) {
        // Keep the walk connection. Never send a car through a solid
        // building, stair flight or water when there is no safe detour.
        narrow++;
        if (!(f&8)) result.push([a,b,f&~3]);
        continue;
      }
      else for (const point of path) {
        result.push([last,nodes.length,f]);
        last=nodes.push(point)-1;
        bends++;
      }
    }
    result.push([last,b,f]);
  }
  console.log('Car clearance',{before,shifted,bends,narrow});
  return result;
}
