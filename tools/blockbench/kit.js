// Small modelling kit that runs inside Blockbench (Java Block/Item format). Front of every model = north (-Z). Units: 16 = 1 block.
window.NapuliKit = (() => {
  const BRIDGE = 'http://127.0.0.1:8971';
  const post = (path, body, base64) => fetch(`${BRIDGE}/save?path=${encodeURIComponent(path)}${base64 ? '&base64=1' : ''}`, { method: 'POST', body }).then(r => { if (!r.ok) throw new Error(path + ' ' + r.status); });

  class Sheet {
    constructor(size) { this.size = size; this.canvas = document.createElement('canvas'); this.canvas.width = this.canvas.height = size; this.g = this.canvas.getContext('2d'); this.x = this.y = this.row = 0; this.mats = {}; }
    // reserves w x h pixels and lets paint() draw there with its own origin; tile=true means "repeat by size", otherwise the whole picture is stretched on the face
    mat(name, w, h, paint, picture) {
      if (this.x + w > this.size) { this.x = 0; this.y += this.row; this.row = 0; }
      if (this.y + h > this.size) throw new Error('texture full at ' + name);
      const m = { x: this.x, y: this.y, w, h, picture: !!picture };
      this.x += w; this.row = Math.max(this.row, h);
      const g = this.g; g.save(); g.beginPath(); g.rect(m.x, m.y, w, h); g.clip(); g.translate(m.x, m.y); paint(g, w, h); g.restore();
      return this.mats[name] = m;
    }
  }
  let seed = 1; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const shade = (c, f) => '#' + [1, 3, 5].map(i => Math.max(0, Math.min(255, Math.round(parseInt(c.substr(i, 2), 16) * f))).toString(16).padStart(2, '0')).join('');
  // painted surfaces: subtle vertical light, sparse wear in patches, darker edge pixels
  const metal = (c, wear = .06, rust) => (g, w, h) => {
    for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) { const l = 1.08 - .16 * x / w + (rnd() - .5) * wear; g.fillStyle = shade(c, l); g.fillRect(x, y, 1, 1); }
    if (rust) for (let i = 0; i < w * h / 40; i++) { g.fillStyle = shade(rust, .8 + rnd() * .4); g.fillRect(Math.floor(rnd() * w), Math.floor(h * .5 + rnd() * h * .5), 1, 1 + Math.floor(rnd() * 2)); }
  };
  const wood = c => (g, w, h) => { for (let y = 0; y < h; y++) { const l = .9 + (y % 4 === 0 ? -.14 : 0) + rnd() * .08; for (let x = 0; x < w; x++) { g.fillStyle = shade(c, l + (rnd() - .5) * .07); g.fillRect(x, y, 1, 1); } } };
  const stone = c => (g, w, h) => { for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) { g.fillStyle = shade(c, .97 + (rnd() - .5) * .06); g.fillRect(x, y, 1, 1); } g.strokeStyle = shade(c, .86); g.lineWidth = 1; g.beginPath(); g.moveTo(0, h * .7); g.bezierCurveTo(w * .3, h * .4, w * .5, h, w, h * .3); g.stroke(); };
  const flat = c => (g, w, h) => { g.fillStyle = c; g.fillRect(0, 0, w, h); };
  const glass = (g, w, h) => { g.fillStyle = 'rgba(200,225,235,0.28)'; g.fillRect(0, 0, w, h); g.strokeStyle = 'rgba(255,255,255,0.55)'; g.beginPath(); g.moveTo(w * .15, h * .6); g.lineTo(w * .5, h * .12); g.moveTo(w * .3, h * .7); g.lineTo(w * .62, h * .25); g.stroke(); };
  const text = (g, t, x, y, size, c, font = 'bold') => { g.fillStyle = c; g.font = `${font} ${size}px Arial`; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(t, x, y); };

  class Model {
    constructor(id, size) { this.id = id; this.sheet = new Sheet(size); this.boxes = []; }
    mat(...a) { this.sheet.mat(...a); return this; }
    // faces: a material name for all sides, or {all, north, south, east, west, up, down}; null hides a face
    box(name, from, to, faces, rot) { this.boxes.push({ name, from, to, faces: typeof faces === 'string' ? { all: faces } : faces, rot }); return this; }
    // an octagonal column: two crossed boxes plus two turned by 45 degrees
    round(name, cx, cz, r, y1, y2, faces) {
      const a = r * Math.tan(Math.PI / 8);
      this.box(name + '_a', [cx - r, y1, cz - a], [cx + r, y2, cz + a], faces); this.box(name + '_b', [cx - a, y1, cz - r], [cx + a, y2, cz + r], faces);
      const turn = { angle: [0, 45, 0], origin: [cx, y1, cz] };
      this.box(name + '_c', [cx - r, y1, cz - a], [cx + r, y2 - .01, cz + a], faces, turn); this.box(name + '_d', [cx - a, y1, cz - r], [cx + a, y2 - .01, cz + r], faces, turn);
      return this;
    }
  }

  async function build(def, folder, extra = {}) {
    let m;
    for (let size = def.size || 64; ; size *= 2) {   // the sheet grows until everything fits
      m = new Model(def.id, size);
      seed = [...def.id].reduce((a, c) => a * 31 + c.charCodeAt(0) >>> 0, 7) % 2147483646 + 1;
      try { def.make(m); break; } catch (e) { if (size >= 512 || !/texture full/.test(e.message)) throw e; }
    }
    newProject(Formats.java_block);
    Project.name = def.id; Project.texture_width = Project.texture_height = m.sheet.size;
    const url = m.sheet.canvas.toDataURL();
    const tex = new Texture({ name: def.id + '.png', id: '0', particle: true, namespace: 'napuli', folder: folder.tex }).fromDataURL(url).add(false);
    tex.uv_width = tex.uv_height = m.sheet.size;
    for (const b of m.boxes) {
      const cube = new Cube({ name: b.name, from: b.from, to: b.to, autouv: 0, rotation: b.rot ? b.rot.angle : [0, 0, 0], origin: b.rot ? b.rot.origin : [8, 8, 8] }).addTo('root').init();
      const [w, h, d] = [0, 1, 2].map(i => Math.abs(b.to[i] - b.from[i]));
      for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) {
        const n = f in b.faces ? b.faces[f] : b.faces.all, face = cube.faces[f];
        const s = f === 'up' || f === 'down' ? [w, d] : f === 'east' || f === 'west' ? [d, h] : [w, h];
        if (!n || s[0] < .01 || s[1] < .01) { face.texture = null; continue; }
        const t = m.sheet.mats[n]; if (!t) throw new Error(def.id + ': no material ' + n);
        face.texture = tex.uuid;
        face.uv = t.picture ? [t.x, t.y, t.x + t.w, t.y + t.h] : [t.x, t.y, t.x + Math.max(.5, Math.min(t.w, s[0] * (def.density || 2))), t.y + Math.max(.5, Math.min(t.h, s[1] * (def.density || 2)))];
      }
    }
    Canvas.updateAll();
    const json = JSON.parse(Codecs.java_block.compile());
    delete json.groups; delete json.credit;
    json.textures = { 0: `napuli:${folder.tex}/${def.id}`, particle: def.particle || `napuli:${folder.tex}/${def.id}` };
    json.parent = extra.parent === undefined ? 'minecraft:block/block' : extra.parent; if (!json.parent) delete json.parent;
    Object.assign(json, def.json || {});
    await post(`${folder.out}/models/${folder.model}/${def.file || def.id}.json`, JSON.stringify(json));
    await post(`${folder.out}/textures/${folder.tex}/${def.id}.png`, url, true);
    await post(`tools/blockbench/models/${def.id}.bbmodel`, Codecs.project.compile());
    return { id: def.id, cubes: m.boxes.length };
  }
  // every model of a list side by side in one scene, to judge them together
  function gallery(list, perRow = 9, gap = 34) {
    newProject(Formats.free); Project.name = 'galleria';
    list.forEach((def, n) => {
      let m; for (let size = def.size || 64; ; size *= 2) { m = new Model(def.id, size); seed = 7; try { def.make(m); break; } catch (e) { if (size >= 512) throw e; } }
      const tex = new Texture({ name: def.id, id: String(n) }).fromDataURL(m.sheet.canvas.toDataURL()).add(false); tex.uv_width = tex.uv_height = m.sheet.size; tex.render_sides = 'double';
      const ox = (n % perRow) * gap - perRow * gap / 2, oz = Math.floor(n / perRow) * 46;
      const low = Math.min(...m.boxes.map(b => b.from[1]));
      for (const b of m.boxes) {
        const mv = v => [v[0] + ox, v[1] - low, v[2] + oz];
        const cube = new Cube({ name: b.name, from: mv(b.from), to: mv(b.to), autouv: 0, rotation: b.rot ? b.rot.angle : [0, 0, 0], origin: mv(b.rot ? b.rot.origin : [8, 8, 8]) }).addTo('root').init();
        const [w, h, d] = [0, 1, 2].map(i => Math.abs(b.to[i] - b.from[i]));
        for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) { const k = f in b.faces ? b.faces[f] : b.faces.all, face = cube.faces[f], s = f === 'up' || f === 'down' ? [w, d] : f === 'east' || f === 'west' ? [d, h] : [w, h]; if (!k) { face.texture = null; continue; } const t = m.sheet.mats[k]; face.texture = tex.uuid; face.uv = t.picture ? [t.x, t.y, t.x + t.w, t.y + t.h] : [t.x, t.y, t.x + Math.max(.5, Math.min(t.w, s[0] * (def.density || 2))), t.y + Math.max(.5, Math.min(t.h, s[1] * (def.density || 2)))]; }
      }
    });
    Canvas.updateAll(); return list.length;
  }
  return { build, gallery, post, metal, wood, stone, flat, glass, text, shade, rnd };
})();
