// Raised and underground streets, from the same tiled OpenStreetMap extract
// as build_city.mjs. Usage: node tools/real-map/structures.mjs lavoro/osm
// © OpenStreetMap contributors (ODbL 1.0), heights from the released survey.
import fs from 'node:fs';
import { join } from 'node:path';
import { gzipSync, gunzipSync } from 'node:zlib';
import { X, Z, x0, z0, x1, z1 } from './area.mjs';
import { city, dir, survey, index } from './packed.mjs';

const osm = process.argv[2], map = survey(), nodes = new Map(), ways = new Map();
const inside = (x,z) => x>=x0 && x<x1 && z>=z0 && z<z1;
const distance = (a,b) => Math.hypot(a.x-b.x,a.z-b.z);
const sample = p => map.cell(Math.floor(p.x),Math.floor(p.z));
const foot = t => /^(footway|steps|pedestrian|path|cycleway)$/.test(t.highway);
function width(t) {
  const metres = parseFloat(t.width), lanes = parseInt(t.lanes);
  if (metres>1 && metres<=24) return metres;
  if (lanes>=1 && lanes<=6) return lanes*3.2;
  if (foot(t)) return 2.5;
  return { motorway:11, trunk:10, primary:t.oneway==='yes'?6.5:9, secondary:7, tertiary:6, service:4, track:3 }[t.highway] ?? 5;
}
for (const name of fs.readdirSync(osm).filter(n=>n.endsWith('.json.gz')).sort()) {
  for (const e of JSON.parse(gunzipSync(fs.readFileSync(join(osm,name))))) {
    if (e.type==='node' && !nodes.has(e.id)) nodes.set(e.id,{ x:X(e.lon), z:Z(e.lat) });
    const t = e.tags;
    if (e.type!=='way' || !t?.highway || ways.has(e.id) || t.area==='yes' || t.indoor==='yes'
      || /construction|proposed|platform|corridor|elevator|razed|abandoned/.test(t.highway)) continue;
    const sign = /^(yes|viaduct|boardwalk)$/.test(t.bridge) ? 1 : /^(yes|1|covered)$/.test(t.tunnel) ? -1 : 0;
    // Leave station interiors, private garage entrances and indoor corridors to their buildings.
    if (t.tunnel==='building_passage' || sign<0 && (foot(t) || ['private','no'].includes(t.access) || t.location==='underground')) continue;
    ways.set(e.id,{ id:e.id, t, sign, ids:e.nodes, half:width(t)/2 });
  }
}
const stops = Object.values(JSON.parse(fs.readFileSync(join(dir,'fermate.json'))));
const lifts = stops.map(s=>s.ascensore).filter(Boolean);
function crossesLift(w) {
  for (let i=1;i<w.points.length;i++) {
    const a=w.points[i-1], b=w.points[i];
    const dx=b.x-a.x, dz=b.z-a.z;
    for (const [x,,z] of lifts) {
      const t=Math.max(0,Math.min(1,((x-a.x)*dx+(z-a.z)*dz)/(dx*dx+dz*dz||1)));
      if (Math.hypot(x-a.x-t*dx,z-a.z-t*dz)<w.half+3) return true;
    }
  }
  return false;
}
const axes = [], surface = [], joins = new Map(), approaches = new Map();
for (const w of ways.values()) {
  w.points = w.ids.map(i=>nodes.get(i)).filter(Boolean);
  if (w.points.length<2 || !w.points.some(p=>inside(p.x,p.z))) continue;
  if (!w.sign) { surface.push(w); continue; }
  // The station shaft at Colli Aminei occupies a service bore in the survey.
  // Keep the entire station functional instead of leaving a blocked driveway.
  if (w.sign<0 && w.t.highway==='service' && crossesLift(w)) continue;
  w.length = w.points.slice(1).reduce((s,p,i)=>s+distance(p,w.points[i]),0);
  if (w.length<1) continue;
  axes.push(w);
  for (const p of w.points) {
    if (!joins.has(p)) joins.set(p,[]);
    joins.get(p).push(w);
  }
}
// Prefer an actual continuation of the same road, not a street crossing below it.
for (const w of surface) w.points.forEach((p,i)=>{
  if (!joins.has(p)) return;
  for (const step of [-1,1]) if (w.points[i+step]) {
    if (!approaches.has(p)) approaches.set(p,[]);
    approaches.get(p).push({w,i,step});
  }
});
const graph = [], junctions = new Map();
function knot(p,sign) {
  const key = joins.has(p) ? p : null;
  if (key && junctions.get(key)?.sign===sign) return junctions.get(key);
  const u = sample(p);
  const v = { x:p.x, z:p.z, sign, links:[], h:u.h, limit:Infinity, clearance:0 };
  if (key) junctions.set(key,v);
  graph.push(v);
  return v;
}
function approach(w,p,q) {
  if (joins.get(p).some(b=>b!==w && b.sign===w.sign)) return [];
  let best = .65, road;
  for (const a of approaches.get(p) ?? []) {
    const b = a.w.points[a.i+a.step];
    const cos = ((p.x-q.x)*(b.x-p.x)+(p.z-q.z)*(b.z-p.z))/(distance(p,q)*distance(p,b));
    if (cos>best && foot(w.t)===foot(a.w.t)) { best=cos; road=a; }
  }
  if (!road) return [];
  const {w:r,i,step} = road, extra=[];
  let left = Math.min(20,w.length*.22), a=p;
  for (let k=i+step; left>0 && r.points[k]; k+=step) {
    const b=r.points[k], l=distance(a,b);
    if (!l) continue;
    const f=Math.min(1,left/l), v={x:a.x+(b.x-a.x)*f,z:a.z+(b.z-a.z)*f};
    if (sample(v).id || joins.has(b) && f===1) break;
    extra.push(v);
    left-=l;
    a=b;
  }
  return extra;
}
for (const w of axes) {
  const ps=w.points, start=approach(w,ps[0],ps[1]), end=approach(w,ps.at(-1),ps.at(-2));
  // The mapped carriageway ends partway up the southern abutment.
  // Continue to the level landing shared with the two footways.
  if (w.id===168102543) end.push({x:-16.5,z:-2548.5});
  const points=[...start.reverse(),...ps,...end];
  w.path=[knot(points[0],w.sign)];
  w.start=0;
  let length=0;
  for (let i=1;i<points.length;i++) {
    const a=points[i-1], b=points[i], l=distance(a,b), n=Math.max(1,Math.ceil(l/4));
    for (let k=1;k<=n;k++) {
      const v=knot(k===n ? b : {x:a.x+(b.x-a.x)*k/n,z:a.z+(b.z-a.z)*k/n},w.sign);
      const u=w.path.at(-1);
      if (u===v) continue;
      const d=distance(u,v);
      u.links.push([v,d]); v.links.push([u,d]);
      length+=d;
      w.path.push(v);
    }
    if (b===ps[0]) w.start=length;
  }
  w.end=w.start+w.length;
  w.total=length;
  for (const v of w.path) v.clearance=Math.max(v.clearance,foot(w.t)?4:7);
}

// An anchor at each free end. Shared nodes constrain long viaducts split
// across multiple ways. Work in signed heights so cuts and fills are symmetric.
function propagate(queue,field,sign,grade) {
  for (let k=0;k<queue.length;k++) {
    const u=queue[k];
    for (const [v,d] of u.links) {
      const next=u[field]+sign*d*grade;
      if (sign*(v[field]-next)>1e-6) { v[field]=next; queue.push(v); }
    }
  }
}
const ends=graph.filter(v=>v.links.length===1);
for (const v of graph) v.profile=-Infinity;
for (const v of ends) v.profile=v.limit=v.sign*v.h;
propagate([...ends],'limit',1,.18);
propagate([...ends],'profile',-1,.035);
// A through bore can run almost straight beneath a hill. Never bring the
// roadway up towards a hilltop or the foundation of a palace above it.
for (const w of axes) {
  const a=w.path[0], b=w.path.at(-1);
  if (a.links.length!==1 || b.links.length!==1 || w.path.some(p=>p.links.length>2)) continue;
  let l=0;
  for (let i=0;i<w.path.length;i++) {
    const p=w.path[i];
    if (i) l+=distance(w.path[i-1],p);
    p.profile=w.sign*(a.h+(b.h-a.h)*l/w.total);
  }
}
for (const v of graph) {
  v.y=Math.min(v.limit,Math.max(v.profile,v.sign*v.h+v.clearance));
  // Don't pull a carriageway into a building to clear an unconnected roof.
  v.y=Math.max(v.sign===1 ? 0 : -475, Math.min(v.y,v.sign===1 ? 475 : 21));
}
propagate([...graph],'y',-1,.13);
// Smooth vertical curves, without lowering a bridge into the traffic below.
for (let pass=0;pass<140;pass++) for (const v of graph) {
  if (v.links.length<2) continue;
  let sum=0, weight=0;
  for (const [other,d] of v.links) {
    sum+=other.y/Math.max(.5,d);
    weight+=1/Math.max(.5,d);
  }
  v.y=Math.min(v.limit,Math.max(v.y,(v.y+sum/weight)*.5));
}
for (const v of graph) v.y=Math.round(v.sign*v.y);
// Three ways on one masonry deck: a road and its two separate pavements.
const sanitaIds=new Set([168102543,1388812865,1388812866]);
for (const w of axes) if (sanitaIds.has(w.id)) for (const v of w.path)
  v.y=Math.round(72-2*Math.max(0,Math.min(1,(v.z+2698)/149)));

const layers = new Map(), directions=[1,-1,32768,-32768];
const portals = [], stats={ bridge:0, viaduct:0, tunnel:0, metres:0, cells:0, protected:0 };
const protectedCells=new Set();
for (const stop of stops) for (const [x,,z] of Object.values(stop)) protectedCells.add(index(x,z));
for (const path of JSON.parse(fs.readFileSync(join(dir,'accessi.json'))))
  for (const [x,z] of path) protectedCells.add(index(x,z));
const known=gunzipSync(fs.readFileSync(join(dir,'altezze.gz')));
for(let i=4;i<known.length;i+=6) protectedCells.add(index(known.readInt16BE(i),known.readInt16BE(i+2)));

// Rasterise each short span with a round join, but leave the mouths open.
function span(a,b,r,visit) {
  const len=distance(a,b);
  if (!len) return;
  const dx=(b.x-a.x)/len, dz=(b.z-a.z)/len;
  for(let z=Math.floor(Math.min(a.z,b.z)-r);z<=Math.max(a.z,b.z)+r;z++)
    for(let x=Math.floor(Math.min(a.x,b.x)-r);x<=Math.max(a.x,b.x)+r;x++) {
      const along=(x+.5-a.x)*dx+(z+.5-a.z)*dz, t=Math.max(0,Math.min(len,along));
      const d=Math.hypot(x+.5-a.x-t*dx,z+.5-a.z-t*dz);
      if(d<=r && inside(x,z)) visit(x,z,t/len,d,along,len);
    }
}
for (const w of axes) {
  const tunnel=w.sign<0, viaduct=w.t.bridge==='viaduct' || !tunnel && /^(trunk|motorway)/.test(w.t.highway) && w.length>80;
  const sanita=sanitaIds.has(w.id), half=w.id===168102543 ? 5.5 : w.half;
  let run=0, count=0;
  for(let i=1;i<w.path.length;i++){
    const a=w.path[i-1], b=w.path[i];
    span(a,b,half+1.25,(x,z,t,d,along,len)=>{
      const s=run+t*len, mouth=Math.min(s,w.total-s);
      if (i===1 && a.links.length===1 && along<0 || i===w.path.length-1 && b.links.length===1 && along>len) return;
      const key=index(x,z), y=Math.round(a.y+(b.y-a.y)*t);
      const u=map.cell(x,z), base=u.id ? city.buildings[u.id-1][0] : u.h;
      if (u.id && (!tunnel || base<y+8) || (protectedCells.has(key) || map.shops.has(key)) && Math.abs(y-base)<8) {
        stats.protected++;
        return;
      }
      const edge=d>half, ramp=s<w.start || s>w.end;
      const score=(edge?100:0) + (foot(w.t)?20:0) + d + (ramp?3:0);
      if (!layers.has(key)) layers.set(key,[]);
      const list=layers.get(key), old=list.findIndex(v=>Math.abs(v.y-y)<7);
      if(old>=0 && list[old].score<=score) return;
      const v={ x,z,y,ground:base, edge, score, tunnel, sanita, d, half, mouth, ramp, run:s-w.start, viaduct, foot:foot(w.t), id:w.id };
      if(old<0) list.push(v); else list[old]=v;
      count++;
    });
    run+=distance(a,b);
  }
  if(count) {
    stats[tunnel?'tunnel':viaduct?'viaduct':'bridge']++;
    stats.metres+=Math.round(w.length);
    portals.push([w.id,w.t.name,w.path[0],w.path.at(-1)].map(p=>p?.links?[Math.floor(p.x),Math.floor(p.z),p.y]:p));
  }
}

// Keep the lower roads open under the piers, including roads overwritten
// by the old flat bridge raster. Only visit spans near an actual structure.
const near = new Set(), below = new Set();
const square = (x,z) => index(x>>5,z>>5);
for (const list of layers.values()) for (const v of list) if (!v.tunnel) near.add(square(v.x,v.z));
for (const w of surface) for (let i=1;i<w.points.length;i++) {
  const a=w.points[i-1],b=w.points[i],len=distance(a,b),n=Math.ceil(len/10);
  for (let k=0;k<n;k++) {
    const point=f=>({x:a.x+(b.x-a.x)*f/n,z:a.z+(b.z-a.z)*f/n});
    const p=point(k),q=point(k+1);
    if (!directions.some(d=>near.has(square(p.x,p.z)+d)) && !near.has(square(p.x,p.z)) && !near.has(square(q.x,q.z))) continue;
    span(p,q,w.half+1.5,(x,z)=>{
      const key=index(x,z);
      if (layers.has(key)) below.add(key);
    });
  }
}
const chunks=new Map();
const TUNNEL=1, EDGE=2, LINE=4, LIGHT=8, PIER=16, STEP=32, STONE=64, RESTORE=128,
  MASONRY=256, PORTAL=512, KERB=1024;
function neighbours(v) {
  const adj=[];
  for (const d of directions) {
    const list=layers.get(index(v.x,v.z)+d);
    if (list) for (const u of list) if (!u.edge && Math.abs(u.y-v.y)<=5 && u.tunnel===v.tunnel) adj.push(u);
  }
  return adj;
}
// At bends and merges, the nearest centreline can switch by several
// metres in a single cell. Level the common running surface there.
for (let pass=0;pass<64;pass++) {
  let changed=0;
  for (const list of layers.values()) for (const v of list) if (!v.edge) {
    for (const u of neighbours(v)) if (u.y>v.y+1) {
      if (u.tunnel) u.y=v.y+1;
      else v.y=u.y-1;
      changed++;
    }
  }
  if (!changed) break;
}
// Reconcile coincident lanes after levelling. No parapet or support may
// occupy the running clearance of a second road in the same column.
for (const list of layers.values()) if (list.length>1) {
  list.sort((a,b)=>a.score-b.score);
  for (let i=list.length-1;i>0;i--)
    if (list.slice(0,i).some(u=>Math.abs(u.y-list[i].y)<7)) list.splice(i,1);
}
const profiles={};
// Check the full axes of representative spans and bores, including both
// carriageways under Pizzofalcone. Sample every half metre across chunk seams.
for (const w of axes.filter(w=>[168102543,29403816,108225249,188865537,19062329,76652079].includes(w.id))) {
  let prev;
  for (let i=1;i<w.points.length;i++) {
    const a=w.points[i-1], b=w.points[i], n=Math.ceil(distance(a,b)*2);
    for (let j=0;j<=n;j++) {
      const x=Math.floor(a.x+(b.x-a.x)*j/n), z=Math.floor(a.z+(b.z-a.z)*j/n);
      const v=layers.get(index(x,z))?.find(v=>!v.edge && v.tunnel===(w.sign<0));
      if (!v || prev && Math.abs(prev.y-v.y)>1) throw Error('Interrupted '+w.t.name+' at '+[x,z]);
      prev=v;
    }
  }
}
for (const [k,list] of layers) for (const v of list.sort((a,b)=>a.y-b.y)) {
  const {x,z,y,tunnel,edge,d,half,mouth,run,ground}=v;
  const adj=neighbours(v);
  if (edge && !adj.length) continue;
  const paving=y-ground, elevated=paving>=4, covered=tunnel && ground>=y+7;
  const historic=v.sanita, spanLength=historic?12:v.viaduct?27:19;
  const centre=Math.abs(((historic ? z+2700 : run+spanLength*4)%spanLength)-spanLength/2);
  const pier=!tunnel && elevated && !below.has(k) && list.length===1 && !protectedCells.has(k) && !map.furniture.has(k)
    && centre<1.3 && d<(historic?half:1.55);
  const arch=historic && !below.has(k) ? Math.min(7,Math.max(1,Math.floor(7-Math.sqrt(Math.max(0,36-(6-centre)**2))))) : 1;
  const curb=d>half-1.1 && half>=3;
  const line=!v.foot && !historic && (d<.48 && half>=3 && Math.floor(run+1000)%10<5 || d>half-.85 && half>2.2);
  const portal=tunnel && !v.ramp && (run<2 || run>ways.get(v.id).length-2);
  const light=covered && (Math.floor(run+1000)%10===0 || portal) && d<.75;
  const slab=!edge && adj.some(u=>u.y===y+1);
  const restore=!tunnel && elevated && !below.has(k) && !protectedCells.has(k);
  const flags=(tunnel?TUNNEL:0)|(edge?EDGE:0)|(line?LINE:0)|(light?LIGHT:0)|(pier?PIER:0)
    |(slab?STEP:0)|(historic||v.foot?STONE:0)|(restore?RESTORE:0)|(historic?MASONRY:0)
    |(portal?PORTAL:0)|(curb?KERB:0);
  if (!edge && adj.some(u=>Math.abs(u.y-y)>1)) throw Error('Deck discontinuity '+[x,z]);
  // An edge should never close a ramp where it meets the surface.
  if (edge && (mouth<3 || v.ramp && Math.abs(paving)<2)) continue;
  const key=index(x>>4,z>>4);
  if (!chunks.has(key)) chunks.set(key,{cx:x>>4,cz:z>>4, entries:[]});
  chunks.get(key).entries.push(((x&15)<<28)|((z&15)<<24)|((y+32)<<14)|((arch-1)<<11)|(flags&2047));
  stats.cells++;
  if (!edge && d<.6 && [168102543,29403816,188865537,19062329,76652079].includes(v.id))
    (profiles[v.id]??=[]).push([x,z,y,ground]);
}
const out=Buffer.alloc(4+chunks.size*6+4*stats.cells);
let offset=out.writeInt32BE(chunks.size);
for (const {cx,cz,entries} of chunks.values()) {
  offset=out.writeInt16BE(cx,offset);
  offset=out.writeInt16BE(cz,offset);
  offset=out.writeUInt16BE(entries.length,offset);
  for (const v of entries) offset=out.writeInt32BE(v,offset);
}
fs.writeFileSync(join(dir,'opere.gz'),gzipSync(out,{level:9}));
console.log(stats);
if (process.argv.includes('--details')) fs.writeFileSync(join(osm,'..','opere.json'),JSON.stringify({portals,profiles}));
