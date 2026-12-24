// Reserve the swept width of a 2.15 m car along the surface street graph.
// Integer sample centres are block centres. Keep the two branches of a hairpin
// separate by retaining the closest projection, even across a tile boundary.
import { read } from './packed.mjs';

export function lanes() {
  const edges = new Map(), data = read('strade'), nodes = data.readUInt32BE(4);
  const x = n => data.readInt16BE(12 + n * 4), z = n => data.readInt16BE(14 + n * 4);
  for (let k = 12 + nodes * 4; k < data.length; k += 9) {
    if ((data[k + 8] & 49) !== 1) continue; // bridges and tunnels have a separate deck
    const a = data.readUInt32BE(k), b = data.readUInt32BE(k + 4);
    const line = [x(a), z(a), x(b), z(b)];
    for (let tx = Math.min(x(a),x(b))-3 >> 10; tx <= Math.max(x(a),x(b))+3 >> 10; tx++)
      for (let tz = Math.min(z(a),z(b))-3 >> 10; tz <= Math.max(z(a),z(b))+3 >> 10; tz++) {
        const key = tx + '_' + tz;
        if (!edges.has(key)) edges.set(key, []);
        edges.get(key).push(line);
      }
  }
  const edits = new Map(), stats = { paved: 0, moved: {}, omitted: {} };
  const hard = s => s===2 || s===4 || s===8 || s===9 || s===10;
  const fixed = new Set(['targa_via','statua','statua_equestre','fontana','croce_farmacia','insegna_metro']);
  const offsets = [];
  for (let a=-5; a<=5; a++) for (let b=-5; b<=5; b++)
    if (a*a+b*b<=25) offsets.push([a,b,a*a+b*b]);
  offsets.sort((a,b)=>a[2]-b[2]);
  const adj = [-1,1,-1024,1024], local = (x,z) => (z & 1023)*1024 + (x & 1023);
  function tile(key, surface, low, high, building, wall, items, shops, reserved) {
    const [tx,tz] = key.split('_').map(Number), dist = new Float32Array(1<<20).fill(100);
    const dx = new Int8Array(1<<20), dz = new Int8Array(1<<20);
    const h = i => low[i] | high[i]<<8, list = [];
    for (const [ax,az,bx,bz] of edges.get(key) ?? []) {
      const vx=bx-ax, vz=bz-az, len=vx*vx+vz*vz || 1;
      for (let z=Math.max(tz*1024,Math.min(az,bz)-3); z<=Math.min(tz*1024+1023,Math.max(az,bz)+3); z++)
        for (let x=Math.max(tx*1024,Math.min(ax,bx)-3); x<=Math.min(tx*1024+1023,Math.max(ax,bx)+3); x++) {
          const i=local(x,z), f=Math.max(0,Math.min(1,((x-ax)*vx+(z-az)*vz)/len));
          const a=ax+f*vx-x, b=az+f*vz-z, d=a*a+b*b;
          if (d>=dist[i] || d>9) continue;
          dist[i]=d;
          dx[i]=Math.round(a);
          dz[i]=Math.round(b);
        }
    }
    const used = new Set([...items,...shops].map(([,x,z])=>local(x,z)));
    const safe = i => !building(i) && !reserved(tx*1024+(i&1023),tz*1024+(i>>10))
      && !adj.some(d=>(wall[i+d]&15)===4 || (wall[i+d]&15)===5);
    // Fill only the missing inner strip at an existing paved road. Leave
    // building footprints, stairs, pedestrian paths and landings untouched.
    const extra=[];
    for (let i=0;i<dist.length;i++) if (dist[i]<=2.56 && (surface[i]===3 || surface[i]===0 || surface[i]===6)
        && safe(i) && (i&1023)>0 && (i&1023)<1023 && i>=1024 && i<dist.length-1024) {
      const beside = adj.find(d=>hard(surface[i+d]) && !building(i+d) && Math.abs(h(i+d)-h(i))<=1);
      if (beside) extra.push([i,adj.some(d=>surface[i+d]===4 && !building(i+d)) ? 4 : 2]);
    }
    for (const [i,s] of extra) { surface[i]=s; list.push(i<<8 | 128 | s); stats.paved++; }
    // A lamp between parallel lanes also blocks the front corner in a turn.
    // Rehome each object once, keeping the destination in its original tile.
    const median = i => surface[i]===3 && adj.some(d=>surface[i+d]===4)
      && adj.some(d=>surface[i+d]===2 || surface[i+d]===9 || surface[i+d]===10);
    const moved = new Set();
    for (const [kind,x,z] of items) {
      const i=local(x,z);
      if (fixed.has(kind) || moved.has(i) || !(dist[i]<=4.41 || dist[i]<=9 && median(i)
          || surface[i]===2 || surface[i]===9 || surface[i]===10)) continue;
      let code=60;
      for (const [a,b] of offsets) {
        if ((x+a>>10)!==tx || (z+b>>10)!==tz) continue;
        const j=i+a+1024*b, s=surface[j];
        if (dist[j]<=4.41 || used.has(j) || !(s===3 || s===0 || s===6 || s===11)
          || median(j) || Math.abs(h(i)-h(j))>1 || !safe(j)) continue;
        used.add(j);
        code=(a+5)*11+b+5;
        break;
      }
      if (code===60 && !['lampione','chioma','albero','panchina'].includes(kind)) continue;
      moved.add(i);
      list.push(i<<8 | code);
      const counts=code===60 ? stats.omitted : stats.moved;
      counts[kind]=(counts[kind]??0)+1;
    }
    if (list.length) edits.set(key,list);
    return {dist,dx,dz};
  }
  function encode() {
    const data=Buffer.alloc(4+edits.size*8+[...edits.values()].reduce((s,e)=>s+4*e.length,0));
    let offset=data.writeInt32BE(edits.size);
    for (const [key,list] of edits) {
      const [tx,tz]=key.split('_').map(Number);
      offset=data.writeInt16BE(tx,offset);
      offset=data.writeInt16BE(tz,offset);
      offset=data.writeInt32BE(list.length,offset);
      for (const v of list.sort((a,b)=>a-b)) offset=data.writeInt32BE(v,offset);
    }
    return data;
  }
  return {tile,encode,stats};
}
