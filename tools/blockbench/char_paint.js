// Aides de peinture communes aux personnages, en unites du modele. A executer apres nacht_kit.js.
// b.at(c, r) donne le point du modele (x, y, z) au centre du texel c, r de la face, vue de l'exterieur :
// nord (devant, -Z) : la colonne 0 est en +X ; sud : en -X ; est (+X) : en +Z ; ouest : en -Z ; haut : -X, -Z.
(function () {
    const K = window.NachtKit;
    const P = {};
    P.at = (b, c, r) => {
        const f = b.cube.from, t = b.cube.to, d = b.density, u = (c + .5) / d, v = (r + .5) / d;
        switch (b.face) {
            case 'north': return [t[0] - u, t[1] - v, f[2]];
            case 'south': return [f[0] + u, t[1] - v, t[2]];
            case 'east': return [t[0], t[1] - v, t[2] - u];
            case 'west': return [f[0], t[1] - v, f[2] + u];
            case 'up': return [f[0] + u, t[1], f[2] + v];
            default: return [f[0] + u, f[1], t[2] - v];
        }
    };
    /** Parcourt les texels d'une face avec leur position dans le modele. */
    P.each = (b, fn) => { for (let r = 0; r < b.h; r++) for (let c = 0; c < b.w; c++) fn(c, r, P.at(b, c, r)); };
    /** Ombrage doux : assombrit selon une fonction du point. */
    P.shade = (b, k) => P.each(b, (c, r, p) => { const v = k(p, c, r); if (v !== 1) b.set(c, r, K.mul(b.get(c, r), v)); });
    /** Haut dentele en transparence (meches dressees). */
    P.jagTop = (b, depth, seed = 5) => {
        for (let x = 0; x < b.w; x++) {
            const cut = Math.floor(K.hash(x >> 1, 3, seed) * (depth + 1));
            for (let y = 0; y < cut; y++) b.clear(x, y);
        }
    };
    /** Bas dentele en pointes (lambeaux) : largeur des dents en texels. */
    P.tatter = (b, depth, tooth, seed = 9) => {
        for (let x = 0; x < b.w; x++) {
            const i = Math.floor(x / tooth), ph = (x % tooth) / tooth;
            const amp = depth * (.45 + .55 * K.hash(i, 1, seed));
            const cut = Math.round(amp * (1 - Math.abs(ph - .5) * 2));
            for (let y = b.h - cut; y < b.h; y++) b.clear(x, y);
        }
    };
    /** Dessin a partir d'un motif texte ('X' plein, '.' vide), centre en c0, r0. */
    P.stamp = (b, rows, c0, r0, col, scale = 1) => {
        rows.forEach((row, j) => [...row].forEach((ch, i) => {
            if (ch === '.') return;
            const shade = ch === 'o' ? .72 : 1;
            for (let a = 0; a < scale; a++) for (let e = 0; e < scale; e++) b.set(c0 + i * scale + a, r0 + j * scale + e, K.mul(col, shade));
        }));
    };
    /** Meches de cheveux : bandes verticales claires et sombres, reflet. */
    P.hair = (b, col, sheen, o = {}) => {
        K.base(b, col, {grad: o.grad === undefined ? .16 : o.grad, grain: .03, ao: .9, seed: o.seed || 7});
        const step = o.step || 3;
        for (let x = 0; x < b.w; x++) {
            const k = .84 + .3 * K.hash(Math.floor(x / step), 0, o.seed || 7);
            for (let y = 0; y < b.h; y++) b.set(x, y, K.mul(b.get(x, y), k));
            if (K.hash(Math.floor(x / step), 2, o.seed || 7) > .82) for (let y = 0; y < b.h; y++) b.set(x, y, K.mul(b.get(x, y), .78));
        }
        if (sheen && b.face !== 'down') {
            const row = Math.round(b.h * (o.sheenAt === undefined ? .3 : o.sheenAt));
            for (let x = 0; x < b.w; x++) {
                if (K.hash(Math.floor(x / 2), 5, o.seed || 11) < .35) continue;
                for (let y = row - 1; y <= row + 1; y++) b.set(x, y, K.mix(b.get(x, y), sheen, y === row ? .42 : .2));
            }
        }
    };
    /** Plis horizontaux (tissu serre, bandes). */
    P.hfolds = (b, depth, period, seed = 3) => {
        for (let y = 0; y < b.h; y++) {
            const k = 1 + depth * Math.sin(y / period * Math.PI * 2 + seed);
            for (let x = 0; x < b.w; x++) b.set(x, y, K.mul(b.get(x, y), k));
        }
    };
    window.CharPaint = P;
    return 'paint';
})();
