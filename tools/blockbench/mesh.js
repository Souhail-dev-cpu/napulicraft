// Free-form modelling kit that runs inside Blockbench (generic format). Units are metres: x right, y up, front = -z.
// Every model is a list of named parts made of four-cornered faces, plus one painted sheet per livery.
// Exported to assets/napuli/meshes/<id>.json (read by client/MeshModel.java) and to tools/blockbench/models/<id>.bbmodel.
window.NapuliMesh = (() => {
  const BRIDGE = 'http://127.0.0.1:8971';
  const post = (path, body, base64) => fetch(`${BRIDGE}/save?path=${encodeURIComponent(path)}${base64 ? '&base64=1' : ''}`, { method: 'POST', body }).then(r => { if (!r.ok) throw new Error(path + ' ' + r.status); });
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]], cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2], len = a => Math.hypot(...a), dist = (a, b) => len(sub(a, b));
  const lerp = (a, b, t) => a + (b - a) * t, mix = (a, b, t) => a.map((v, i) => lerp(v, b[i], t));
  let seed = 1; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const rgb = c => [1, 3, 5].map(i => parseInt(c.substr(i, 2), 16));
  const shade = (c, f) => '#' + rgb(c).map(v => Math.max(0, Math.min(255, Math.round(v * f))).toString(16).padStart(2, '0')).join('') + c.substr(7);

  // Drawing surface in metres. "flip" mirrors the drawing but never the lettering.
  class Pen {
    constructor(g, r, a0, b1, d, flip) { Object.assign(this, { g, r, a0, b1, d, flip }); this.px = 1 / d; }
    x(a) { const v = (a - this.a0) * this.d; return this.flip ? this.r.w - v : v; }
    y(b) { return (this.b1 - b) * this.d; }
    dots(x0, y0, x1, y1, c) { this.g.fillStyle = c; this.g.fillRect(this.r.x + x0, this.r.y + y0, x1 - x0, y1 - y0); }
    rect(a0, b0, a1, b1, c) {
      let [x0, x1] = [this.x(a0), this.x(a1)].sort((p, q) => p - q), [y0, y1] = [this.y(b0), this.y(b1)].sort((p, q) => p - q);
      x0 = Math.round(x0); y0 = Math.round(y0); x1 = Math.max(x0 + 1, Math.round(x1)); y1 = Math.max(y0 + 1, Math.round(y1));
      this.dots(Math.max(0, x0), Math.max(0, y0), Math.min(this.r.w, x1), Math.min(this.r.h, y1), c); return this;
    }
    fill(c, grain = .05, light = .1) {
      for (let y = 0; y < this.r.h; y++) for (let x = 0; x < this.r.w; x++) this.dots(x, y, x + 1, y + 1, shade(c, 1 + light * (.5 - y / this.r.h) + (rnd() - .5) * grain));
      return this;
    }
    // crisp polygon, no blurred edges
    poly(pts, c, grain = 0) {
      const p = pts.map(([a, b]) => [this.x(a), this.y(b)]), ys = p.map(q => q[1]);
      for (let y = Math.max(0, Math.floor(Math.min(...ys))); y < Math.min(this.r.h, Math.max(...ys)); y++) {
        const cy = y + .5, xs = [];
        for (let i = 0; i < p.length; i++) { const a = p[i], b = p[(i + 1) % p.length]; if ((a[1] <= cy) !== (b[1] <= cy)) xs.push(a[0] + (cy - a[1]) * (b[0] - a[0]) / (b[1] - a[1])); }
        xs.sort((m, n) => m - n);
        for (let i = 0; i + 1 < xs.length; i += 2) for (let x = Math.max(0, Math.round(xs[i])); x < Math.min(this.r.w, Math.round(xs[i + 1])); x++) this.dots(x, y, x + 1, y + 1, grain ? shade(c, 1 + (rnd() - .5) * grain) : c);
      }
      return this;
    }
    oval(a, b, ra, rb, c, n = 24) { return this.poly([...Array(n)].map((_, i) => [a + ra * Math.cos(i * 2 * Math.PI / n), b + rb * Math.sin(i * 2 * Math.PI / n)]), c); }
    line(pts, c, w = this.px) {
      for (let i = 0; i + 1 < pts.length; i++) {
        const [a, b] = [pts[i], pts[i + 1]], n = Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) * this.d * 1.5) + 1, k = Math.max(1, Math.round(w * this.d));
        for (let j = 0; j <= n; j++) { const x = Math.round(this.x(lerp(a[0], b[0], j / n)) - k / 2), y = Math.round(this.y(lerp(a[1], b[1], j / n)) - k / 2); if (x >= 0 && y >= 0 && x + k <= this.r.w && y + k <= this.r.h) this.dots(x, y, x + k, y + k, c); }
      }
      return this;
    }
    text(t, a, b, size, c, font = 'bold') {
      const s = document.createElement('canvas'), h = Math.max(5, Math.round(size * this.d * 1.38)); s.width = Math.ceil(t.length * h) + 8; s.height = h * 2;
      const q = s.getContext('2d'); q.font = `${font} ${h}px Arial`; q.textAlign = 'center'; q.textBaseline = 'middle'; q.fillStyle = '#fff'; q.fillText(t, s.width / 2, s.height / 2);
      const im = q.getImageData(0, 0, s.width, s.height).data, ox = Math.round(this.x(a) - s.width / 2), oy = Math.round(this.y(b) - s.height / 2);
      for (let y = 0; y < s.height; y++) for (let x = 0; x < s.width; x++) if (im[(y * s.width + x) * 4 + 3] > 118 && ox + x >= 0 && oy + y >= 0 && ox + x < this.r.w && oy + y < this.r.h) this.dots(ox + x, oy + y, ox + x + 1, oy + y + 1, c);
      return this;
    }
    speckle(c, n, a0, b0, a1, b1) { for (let i = 0; i < n; i++) { const x = Math.floor(this.x(lerp(a0, a1, rnd()))), y = Math.floor(this.y(lerp(b0, b1, rnd()))); if (x >= 0 && y >= 0 && x < this.r.w && y < this.r.h) this.dots(x, y, x + 1, y + 1, c); } return this; }
  }

  class Model {
    constructor(id, size, dense = 24) { this.id = id; this.size = size; this.dense = dense; this.mats = {}; this.parts = new Map(); this.x = this.y = this.row = 0; }
    slot(w, h) {
      w = Math.ceil(w); h = Math.ceil(h);
      if (this.x + w > this.size) { this.x = 0; this.y += this.row + 1; this.row = 0; }
      if (this.y + h > this.size) throw new Error(`${this.id}: sheet full at ${w}x${h}`);
      const r = { x: this.x, y: this.y, w, h }; this.x += w + 1; this.row = Math.max(this.row, h); return r;
    }
    // plain surface, repeated by size: paint is a colour, a function (palette) => colour, or a painter (pen, palette)
    mat(name, paint, w = 1, h = 1, o = {}) { this.mats[name] = { r: this.slot(w * (o.d || this.dense), h * (o.d || this.dense)), d: o.d || this.dense, w, h, paint, grain: o.grain, glass: o.glass }; return this; }
    // drawing projected along an axis. x: drawn as (z,y), z: as (x,y), y: as (x,-z). flip for the side whose front is on the right
    proj(name, axis, a0, b0, a1, b1, paint, o = {}) { const d = o.d || this.dense; this.mats[name] = { r: this.slot((a1 - a0) * d, (b1 - b0) * d), d, axis, a0, b1, paint, flip: !!o.flip, glass: o.glass }; return this; }
    // the same elevation for both flanks: <name>L for x<0, <name>R for x>0
    flanks(name, z0, y0, z1, y1, paint, o = {}) { this.proj(name + 'L', 'x', z0, y0, z1, y1, paint, o); return this.proj(name + 'R', 'x', z0, y0, z1, y1, paint, { ...o, flip: true }); }
    part(name, pivot = [0, 0, 0], parent) { if (!this.parts.has(name)) this.parts.set(name, { name, pivot, parent, quads: [] }); this.cur = this.parts.get(name); return this; }
    // the current part keeps turning: axis and turns per second
    spin(axis, turns) { this.cur.spin = axis; this.cur.turns = turns; return this; }
    uv(p, mat, turn) {
      const m = this.mats[mat]; if (!m) throw new Error(`${this.id}: no material ${mat}`);
      const e = .02, clamp = (v, hi) => Math.max(e, Math.min(hi - e, v));
      if (m.axis) return p.map(([x, y, z]) => {
        const a = m.axis === 'x' ? z : x, b = m.axis === 'y' ? -z : y; let u = (a - m.a0) * m.d; if (m.flip) u = m.r.w - u;
        return [m.r.x + clamp(u, m.r.w), m.r.y + clamp((m.b1 - b) * m.d, m.r.h)];
      });
      let w = Math.max(dist(p[0], p[1]), dist(p[3], p[2])) * m.d, h = Math.max(dist(p[0], p[3]), dist(p[1], p[2])) * m.d;
      const c = turn ? [[0, h], [0, 0], [w, 0], [w, h]] : [[0, 0], [w, 0], [w, h], [0, h]];
      if (turn) [w, h] = [h, w];
      const k = [Math.min(1, m.r.w / Math.max(w, .001)), Math.min(1, m.r.h / Math.max(h, .001))];
      return (turn ? [[0, 0], [0, h], [w, h], [w, 0]] : c).map(([u, v]) => [m.r.x + clamp(u * k[0], m.r.w), m.r.y + clamp(v * k[1], m.r.h)]);
    }
    // corners as seen from outside: top left, top right, bottom right, bottom left; "out" is a point the face must look away from
    quad(p, mat, out, turn) {
      if (!mat) return this;
      const n = cross(sub(p[3], p[1]), sub(p[2], p[0])); if (len(n) < 1e-7) return this;
      if (out && dot(n, sub(mix(mix(p[0], p[1], .5), mix(p[2], p[3], .5), .5), out)) < 0) p = [p[1], p[0], p[3], p[2]];
      this.cur.quads.push({ p, uv: this.uv(p, mat, turn) }); return this;
    }
    // skin between rings of points. mat: name or (ring, side, corners) => name
    loft(rings, mat, o = {}) {
      const n = rings[0].length, last = o.open ? n - 1 : n, pick = typeof mat === 'function' ? mat : () => mat;
      for (let i = 0; i + 1 < rings.length; i++) {
        const c = mix(mean(rings[i]), mean(rings[i + 1]), .5);
        for (let j = 0; j < last; j++) { const p = [rings[i][j], rings[i][(j + 1) % n], rings[i + 1][(j + 1) % n], rings[i + 1][j]]; this.quad(p, pick(i, j, p), o.out || c, o.turn); }
      }
      if (o.start) this.cap(rings[0], o.start, mean(rings[1])); if (o.end) this.cap(rings.at(-1), o.end, mean(rings.at(-2)));
      return this;
    }
    cap(ring, mat, away) { const n = ring.length; for (let i = 1; i + 1 < n; i += 2) this.quad([ring[0], ring[i], ring[i + 1], ring[Math.min(i + 2, n - 1)]], mat, away); return this; }
    // box between two corners. mats: name or {all,l,r,f,b,u,d}; rot: {x|y|z: degrees, at:[x,y,z]}
    box(x0, y0, z0, x1, y1, z1, mats, rot) {
      const f = typeof mats === 'string' ? { all: mats } : mats, turn = rot ? this.turner(rot) : p => p, c = turn([(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2]);
      const side = { l: [[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]], r: [[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]], f: [[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]], b: [[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]], u: [[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]], d: [[x0, y0, z1], [x1, y0, z1], [x1, y0, z0], [x0, y0, z0]] };
      for (const k in side) { const m = k in f ? f[k] : f.all; if (m) this.quad(side[k].map(turn), m, c); }
      return this;
    }
    turner(rot) {
      const at = rot.at || [0, 0, 0], steps = ['x', 'y', 'z'].filter(k => rot[k]).map(k => [k, rot[k] * Math.PI / 180]);
      return p => {
        let [x, y, z] = sub(p, at);
        for (const [k, a] of steps) { const c = Math.cos(a), s = Math.sin(a); if (k === 'x') [y, z] = [y * c - z * s, y * s + z * c]; else if (k === 'y') [x, z] = [x * c + z * s, -x * s + z * c]; else [x, y] = [x * c - y * s, x * s + y * c]; }
        return [x + at[0], y + at[1], z + at[2]];
      };
    }
    // prism or cone along an axis: c = centre of the first end, r radius (number or [r at start, r at end])
    tube(axis, c, r, l, n, side, cap, o = {}) {
      const [r0, r1] = Array.isArray(r) ? r : [r, r], k = o.flat || 1, off = o.phase === undefined ? Math.PI / n : o.phase;
      const ring = (rad, t) => [...Array(n)].map((_, i) => { const a = i * 2 * Math.PI / n + off, u = rad * Math.cos(a), v = rad * k * Math.sin(a); return axis === 'x' ? [c[0] + t, c[1] + v, c[2] + u] : axis === 'y' ? [c[0] + u, c[1] + t, c[2] + v] : [c[0] + u, c[1] + v, c[2] + t]; });
      let a = ring(r0, 0), b = ring(r1, l); if (o.rot) { const t = this.turner(o.rot); a = a.map(t); b = b.map(t); }
      this.loft([a, b], side, { start: r0 > .001 ? (o.start === undefined ? cap : o.start) : null, end: r1 > .001 ? (o.end === undefined ? cap : o.end) : null }); return this;
    }
    // straight bar between two points
    bar(a, b, t, mat, n = 4) {
      const d = sub(b, a), up = Math.abs(d[1]) > .9 * len(d) ? [1, 0, 0] : [0, 1, 0]; let u = cross(d, up), v; u = u.map(q => q / len(u)); v = cross(d, u); v = v.map(q => q / len(v));
      const ring = p => [...Array(n)].map((_, i) => { const w = i * 2 * Math.PI / n + Math.PI / n; return p.map((q, k) => q + t / 2 * (u[k] * Math.cos(w) + v[k] * Math.sin(w)) * (n === 4 ? 1.414 : 1)); });
      return this.loft([ring(a), ring(b)], mat, { start: mat, end: mat });
    }
    // grid of faces on a surface: at(s,t) gives a point, s and t run over the listed values
    grid(ss, ts, at, mat, out) {
      const pick = typeof mat === 'function' ? mat : () => mat;
      for (let i = 0; i + 1 < ss.length; i++) for (let j = 0; j + 1 < ts.length; j++) { const p = [at(ss[i], ts[j + 1]), at(ss[i + 1], ts[j + 1]), at(ss[i + 1], ts[j]), at(ss[i], ts[j])]; this.quad(p, pick(i, j, p), out); }
      return this;
    }
    // wheel around its own axle (part pivot), outside = side of the hub cap (0 both)
    wheel(r, w, outside, o = {}) {
      const n = o.n || 16, c = this.cur.pivot, at = (rad, x) => [...Array(n)].map((_, i) => [c[0] + x, c[1] + rad * Math.sin(i * 2 * Math.PI / n), c[2] + rad * Math.cos(i * 2 * Math.PI / n)]), h = w / 2, rim = o.rim || .66;
      this.loft([at(r * .94, -h), at(r, -h * .62), at(r, h * .62), at(r * .94, h)], (i) => i === 1 ? 'tread' : 'tyre', { out: c });
      for (const s of [-1, 1]) {
        this.loft([at(r * .94, s * h), at(r * rim, s * h * .96)], 'tyre', { out: [c[0], c[1], c[2]] });
        if (outside && s !== outside) { this.cap(at(r * rim, s * h * .9), 'tyre', c); continue; }
        this.loft([at(r * rim, s * h * .96), at(r * rim * .9, s * h * .72)], o.edge || 'rim', { out: [c[0] + s * 9, c[1], c[2]] });
        this.disc([c[0] + s * h * .74, c[1], c[2]], r * rim * .92, s, o.face || 'hub', n);
        if (o.boss) this.tube('x', [c[0] + s * h * .7, c[1], c[2]], r * o.boss, s * h * .3, 8, o.edge || 'rim', o.edge || 'rim');
      }
      return this;
    }
    // round picture facing +x or -x, uv from a square drawing
    disc(c, r, s, mat, n = 16) {
      const m = this.mats[mat].r, pt = a => [c[0], c[1] + r * Math.sin(a), c[2] + r * Math.cos(a)], uv = a => [m.x + m.w / 2 * (1 + .98 * Math.cos(a)), m.y + m.h / 2 * (1 - .98 * Math.sin(a))];
      for (let i = 0; i < n; i += 2) { const a = [0, i, i + 1, i + 2].map(k => k * 2 * Math.PI / n); let p = [c, pt(a[1]), pt(a[2]), pt(a[3])], u = [[m.x + m.w / 2, m.y + m.h / 2], uv(a[1]), uv(a[2]), uv(a[3])]; if (s > 0) { p = [p[0], p[3], p[2], p[1]]; u = [u[0], u[3], u[2], u[1]]; } this.cur.quads.push({ p, uv: u }); }
      return this;
    }
    both(fn) { fn(-1, 'L'); fn(1, 'R'); return this; }
    paint(palette) {
      const c = document.createElement('canvas'); c.width = c.height = this.size; const g = c.getContext('2d'); seed = 77;
      for (const m of Object.values(this.mats)) {
        const pen = new Pen(g, m.r, m.axis ? m.a0 : 0, m.axis ? m.b1 : m.h, m.d, m.flip); let paint = m.paint;
        if (typeof paint === 'function' && paint.length < 2 && !m.axis) paint = paint(palette);
        if (typeof paint === 'string') { if (m.glass) { g.fillStyle = paint; g.fillRect(m.r.x, m.r.y, m.r.w, m.r.h); } else pen.fill(paint, m.grain === undefined ? .05 : m.grain, .06); } else paint(pen, palette);
      }
      return c;
    }
  }
  const mean = r => r.reduce((a, p) => a.map((v, i) => v + p[i] / r.length), [0, 0, 0]);
  const num = v => Math.round(v * 1000) / 1000;

  // def: {id, size, dense, make(m), liveries:{texture path: palette}}
  async function build(def, save = true) {
    const m = new Model(def.id, def.size || 256, def.dense); m.part('corpo'); def.make(m);
    const parts = [...m.parts.values()].filter(p => p.quads.length || [...m.parts.values()].some(q => q.parent === p.name));
    const json = { size: m.size, parts: parts.map(p => ({ name: p.name, ...(p.parent ? { parent: p.parent } : {}), pivot: p.pivot.map(num), ...(p.spin ? { spin: p.spin, turns: p.turns } : {}), q: p.quads.flatMap(q => q.p.flatMap((c, i) => [...c.map(num), num(q.uv[i][0]), num(q.uv[i][1])])) })) };
    newProject(Formats.free); Project.name = def.id; Project.texture_width = Project.texture_height = m.size;
    let first; const sheets = [];
    for (const [path, palette] of Object.entries(def.liveries)) {
      const url = m.paint(palette).toDataURL(), tex = new Texture({ name: path.split('/').pop() + '.png' }).fromDataURL(url).add(false);
      tex.uv_width = tex.uv_height = m.size; tex.render_sides = 'double'; first = first || tex; sheets.push([path, url]);
    }
    for (const p of parts) {
      const group = new Group({ name: p.name, origin: p.pivot.map(v => v * 16) }).init(), mesh = new Mesh({ name: p.name, origin: p.pivot.map(v => v * 16), vertices: {} }), keys = new Map();
      for (const q of p.quads) {
        const ks = [], uv = {};
        q.p.forEach((c, i) => { const v = sub(c, p.pivot).map(a => num(a * 16)), id = v.join(); if (!keys.has(id)) keys.set(id, mesh.addVertices(v)[0]); const k = keys.get(id); if (!ks.includes(k)) { ks.push(k); uv[k] = q.uv[i]; } });
        if (ks.length > 2) mesh.addFaces(new MeshFace(mesh, { vertices: ks, uv, texture: first.uuid }));
      }
      mesh.addTo(group).init();
    }
    Canvas.updateAll();
    if (save) {
      await post(`src/features/${def.module}/main/resources/assets/napuli/meshes/${def.id}.json`, JSON.stringify(json));
      for (const [path, url] of sheets) await post(`src/features/${def.module}/main/resources/assets/napuli/textures/${path}.png`, url, true);
      await post(`tools/blockbench/models/${def.id}.bbmodel`, Codecs.project.compile());
    }
    return { id: def.id, parts: parts.length, faces: parts.reduce((a, p) => a + p.quads.length, 0), used: `${m.y + m.row}/${m.size}` };
  }
  return { build, shade, lerp, mix, rnd };
})();
