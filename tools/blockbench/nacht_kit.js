// Outils communs des modeles de Nacht, executes dans Blockbench (risky_eval ou console).
// Construit des cubes a UV par face, les range dans une texture et peint chaque face.
// Convention : chaque face est peinte telle qu'on la voit de l'exterieur, le haut vers +Y ;
// sur la face nord (le devant, -Z), la gauche de l'image est +X, le cote gauche du personnage.
(function () {
    const K = {};
    K.hex = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16), h.length > 7 ? parseInt(h.slice(7, 9), 16) : 255];
    K.mul = (c, k) => [Math.min(255, c[0] * k), Math.min(255, c[1] * k), Math.min(255, c[2] * k), c[3]];
    K.mix = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t];
    K.hash = (x, y, s) => {
        let h = (x * 374761393 + y * 668265263 + s * 1442695041) | 0;
        h = (h ^ (h >>> 13)) * 1274126177 | 0;
        return ((h ^ (h >>> 16)) >>> 0) / 4294967295;
    };
    const FACE_LIGHT = {up: 1.06, down: .82, north: 1, south: .97, east: .94, west: .94};

    /** Un modele en cours : liste de cubes, texture, densite (texels par unite). */
    K.model = function (size, uvSize) {
        const m = {size, uvSize, density: size / uvSize, cubes: [], img: new ImageData(size, size), glowImg: new ImageData(size, size), glowUsed: false};
        m.cube = (name, bone, from, to, paint, opt = {}) => {
            m.cubes.push(Object.assign({name, bone, from, to, paint}, opt));
            return m;
        };
        /** Symetrique en X : meme cube, nom et os du cote oppose. */
        m.mirror = (name, bone, from, to, paint, opt = {}) => {
            const o = Object.assign({}, opt);
            if (o.origin) o.origin = [-o.origin[0], o.origin[1], o.origin[2]];
            if (o.rotation) o.rotation = [o.rotation[0], -o.rotation[1], -o.rotation[2]];
            o.mirrored = true;
            return m.cube(name, bone, [-to[0], from[1], from[2]], [-from[0], to[1], to[2]], paint, o);
        };
        return m;
    };

    function dims(c, face) {
        const sx = c.to[0] - c.from[0], sy = c.to[1] - c.from[1], sz = c.to[2] - c.from[2];
        if (face === 'north' || face === 'south') return [sx, sy];
        if (face === 'east' || face === 'west') return [sz, sy];
        return [sx, sz];
    }

    /** Range toutes les faces en etageres ; rend faux si la texture est trop petite. */
    K.pack = function (m) {
        const rects = [];
        for (const c of m.cubes) for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) {
            if (c.faces && !c.faces.includes(f)) continue;
            const [w, h] = dims(c, f);
            rects.push({c, f, w: Math.max(1, Math.round(w * m.density)), h: Math.max(1, Math.round(h * m.density))});
        }
        rects.sort((a, b) => b.h - a.h || b.w - a.w);
        let x = 0, y = 0, row = 0;
        for (const r of rects) {
            if (x + r.w > m.size) { x = 0; y += row + 1; row = 0; }
            r.x = x; r.y = y;
            x += r.w + 1; row = Math.max(row, r.h);
        }
        m.rects = rects;
        return y + row <= m.size;
    };

    /** Pinceau d'une face : coordonnees locales, 0,0 en haut a gauche. */
    function brush(m, r) {
        const d = m.img.data, W = m.size;
        const b = {w: r.w, h: r.h, face: r.f, cube: r.c, light: FACE_LIGHT[r.f], density: m.density};
        b.get = (x, y) => { const i = ((r.y + y) * W + r.x + x) * 4; return [d[i], d[i + 1], d[i + 2], d[i + 3]]; };
        b.set = (x, y, c) => {
            x = Math.round(x); y = Math.round(y);
            if (x < 0 || y < 0 || x >= r.w || y >= r.h) return;
            const i = ((r.y + y) * W + r.x + x) * 4, a = (c[3] === undefined ? 255 : c[3]) / 255;
            if (a >= .999 || d[i + 3] === 0) { d[i] = c[0]; d[i + 1] = c[1]; d[i + 2] = c[2]; d[i + 3] = c[3] === undefined ? 255 : c[3]; return; }
            d[i] = d[i] + (c[0] - d[i]) * a; d[i + 1] = d[i + 1] + (c[1] - d[i + 1]) * a; d[i + 2] = d[i + 2] + (c[2] - d[i + 2]) * a;
        };
        /** Pixel lumineux : peint sur la texture et repris dans le masque d'emission (<nom>_glowmask.png). */
        b.glow = (x, y, c) => {
            b.set(x, y, c);
            x = Math.round(x); y = Math.round(y);
            if (x < 0 || y < 0 || x >= r.w || y >= r.h) return;
            const g = m.glowImg.data, i = ((r.y + y) * W + r.x + x) * 4;
            g[i] = d[i]; g[i + 1] = d[i + 1]; g[i + 2] = d[i + 2]; g[i + 3] = 255;
            m.glowUsed = true;
        };
        b.glowRect = (x, y, w, h, c) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) b.glow(x + i, y + j, c); };
        b.clear = (x, y) => { x = Math.round(x); y = Math.round(y); if (x < 0 || y < 0 || x >= r.w || y >= r.h) return; d[((r.y + y) * W + r.x + x) * 4 + 3] = 0; };
        b.rect = (x, y, w, h, c) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) b.set(x + i, y + j, c); };
        b.shadeRect = (x, y, w, h, k) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const px = Math.round(x + i), py = Math.round(y + j); if (px < 0 || py < 0 || px >= r.w || py >= r.h) continue; b.set(px, py, K.mul(b.get(px, py), k)); } };
        b.hline = (y, c, x0 = 0, x1 = r.w) => { for (let x = x0; x < x1; x++) b.set(x, y, c); };
        b.vline = (x, c, y0 = 0, y1 = r.h) => { for (let y = y0; y < y1; y++) b.set(x, y, c); };
        /** Position en texels d'un point du modele sur cette face (pour aligner un detail sur une hauteur). */
        b.rowOf = yModel => Math.round((r.c.to[1] - yModel) * m.density);
        b.colOfX = xModel => Math.round((r.f === 'south' ? xModel - r.c.from[0] : r.c.to[0] - xModel) * m.density);
        return b;
    }
    K.brush = brush;

    /** Matiere de base : couleur, degrade vertical, bords assombris, grain. */
    K.base = function (b, col, o = {}) {
        const grad = o.grad === undefined ? .14 : o.grad, grain = o.grain === undefined ? .05 : o.grain, ao = o.ao === undefined ? .86 : o.ao;
        const seed = o.seed || 1;
        for (let y = 0; y < b.h; y++) for (let x = 0; x < b.w; x++) {
            let k = b.light;
            if (b.face !== 'up' && b.face !== 'down') k *= 1 + grad * (.5 - (y + .5) / b.h);
            if (x === 0 || y === 0 || x === b.w - 1 || y === b.h - 1) k *= ao;
            k *= 1 + grain * (K.hash(x, y, seed) - .5) * 2;
            b.set(x, y, K.mul(col, k));
        }
    };

    /** Plis verticaux de tissu (capes, manches). */
    K.folds = function (b, depth, period, seed = 3) {
        for (let x = 0; x < b.w; x++) {
            const k = 1 + depth * Math.sin(x / period * Math.PI * 2 + seed) + depth * .5 * Math.sin(x / (period * .43) + seed * 2);
            for (let y = 0; y < b.h; y++) b.set(x, y, K.mul(b.get(x, y), k));
        }
    };

    /** Cheveux : meches verticales et reflet bleute en bande. */
    K.hair = function (b, col, sheen, o = {}) {
        K.base(b, col, {grad: .1, grain: .04, ao: .9, seed: o.seed || 7});
        for (let x = 0; x < b.w; x++) {
            const k = .9 + .2 * K.hash(x, 0, o.seed || 7);
            for (let y = 0; y < b.h; y++) b.set(x, y, K.mul(b.get(x, y), k));
        }
        if (sheen && b.face !== 'down') {
            const row = Math.round(b.h * (o.sheenAt === undefined ? .3 : o.sheenAt));
            for (let x = 0; x < b.w; x++) {
                if (K.hash(Math.floor(x / 3), 5, o.seed || 11) < .4) continue;
                b.set(x, row, K.mix(b.get(x, row), sheen, .38));
                if (K.hash(x, 6, 12) > .6) b.set(x, row + 1, K.mix(b.get(x, row + 1), sheen, .2));
            }
        }
    };

    /** Bas dentele en transparence (meches, franges). */
    K.jag = function (b, depth, seed = 5) {
        for (let x = 0; x < b.w; x++) {
            const cut = Math.floor(K.hash(x, 9, seed) * (depth + 1));
            for (let y = b.h - cut; y < b.h; y++) b.clear(x, y);
        }
    };

    /** Applique le modele au projet Blockbench ouvert : vide les cubes, garde os et clips. */
    K.apply = function (m, textureName) {
        if (!K.pack(m)) throw new Error('Texture trop petite');
        for (const r of m.rects) {
            const b = brush(m, r);
            if (typeof r.c.paint === 'function') r.c.paint(b);
            else if (r.c.paint && r.c.paint[r.f]) r.c.paint[r.f](b);
            else if (r.c.paint && r.c.paint.all) r.c.paint.all(b);
        }
        Cube.all.slice().forEach(c => c.remove());
        Texture.all.slice().forEach(t => t.remove(true));
        const canvas = document.createElement('canvas');
        canvas.width = canvas.height = m.size;
        canvas.getContext('2d').putImageData(m.img, 0, 0);
        const tex = new Texture({name: textureName}).fromDataURL(canvas.toDataURL()).add(false);
        tex.uv_width = m.uvSize; tex.uv_height = m.uvSize;
        Project.texture_width = m.uvSize; Project.texture_height = m.uvSize;
        const byCube = new Map();
        for (const r of m.rects) { if (!byCube.has(r.c)) byCube.set(r.c, []); byCube.get(r.c).push(r); }
        for (const c of m.cubes) {
            const group = Group.all.find(g => g.name === c.bone);
            if (!group) throw new Error('Os manquant : ' + c.bone);
            const cube = new Cube({name: c.name, from: c.from, to: c.to, origin: c.origin || group.origin.slice(),
                rotation: c.rotation || [0, 0, 0], inflate: c.inflate || 0, box_uv: false, autouv: 0}).addTo(group).init();
            for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) {
                const r = (byCube.get(c) || []).find(q => q.f === f);
                if (!r) { cube.faces[f].texture = null; continue; }
                const d = m.density;
                let uv = [r.x / d, r.y / d, (r.x + r.w) / d, (r.y + r.h) / d];
                cube.faces[f].uv = uv;
                cube.faces[f].texture = tex.uuid;
            }
        }
        Canvas.updateAll();
        if (m.glowUsed) {
            const g = document.createElement('canvas');
            g.width = g.height = m.size;
            g.getContext('2d').putImageData(m.glowImg, 0, 0);
            m.glowURL = g.toDataURL();
        }
        K.last = m;
        return {cubes: Cube.all.length, texture: tex.name, used: m.rects.length, glow: m.glowUsed};
    };
    /** Ecrit la geometrie, la texture et la source Blockbench du projet ouvert. */
    K.export = function (fs, root, name, textureFolder) {
        const geo = Codecs.bedrock.compile();
        fs.writeFileSync(root + '/src/main/resources/assets/blackclover/geo/' + name + '.geo.json', geo);
        const tex = Texture.all[0];
        const png = tex.getBase64 ? tex.getBase64() : tex.source.replace(/^data:image\/png;base64,/, '');
        fs.writeFileSync(root + '/src/main/resources/assets/blackclover/textures/' + textureFolder + '/' + name + '.png', Buffer.from(png, 'base64'));
        fs.writeFileSync(root + '/blockbench/' + name + '.bbmodel', Codecs.project.compile({compressed: false}));
        let glow = 0;
        if (K.last && K.last.glowURL) {
            const data = K.last.glowURL.split(',')[1];
            fs.writeFileSync(root + '/src/main/resources/assets/blackclover/textures/' + textureFolder + '/' + name + '_glowmask.png', Buffer.from(data, 'base64'));
            glow = data.length;
        }
        return {geo: geo.length, png: png.length, glow};
    };
    window.NachtKit = K;
    return 'kit';
})();
