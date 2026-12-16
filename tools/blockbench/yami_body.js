// Yami Sukehiro (joueur et PNJ). A executer dans Blockbench apres nacht_kit.js et char_paint.js,
// sur le projet blockbench/yami_sukehiro.bbmodel ouvert : les os, leurs pivots et les clips sont gardes,
// ainsi que la geometrie du katana tenu (os weapon) et du fourreau (os katana).
// Reperes : le personnage regarde vers -Z, sa droite est en +X (arm_right, bras de l'epee) ;
// les jambes sont nommees a l'envers (leg_left est en +X).
// Reference : manga apres l'ellipse et fiche couleur de l'anime (voir docs/gameplay/YAMI_PNJ.md, Rendu).
(function () {
    const K = window.NachtKit, P = window.CharPaint, H = K.hex;
    const C = {
        skin: H('#d6a47c'), skinLight: H('#e9bf98'), skinShade: H('#a97753'), skinDeep: H('#7f553a'), lip: H('#9a6450'),
        stubble: H('#4c4038'), hair: H('#16161a'), hairSheen: H('#4a4f60'),
        brow: H('#1b1715'), eyeWhite: H('#ece6de'), iris: H('#3d3a3a'),
        tank: H('#eeede8'), tankShade: H('#cfcdc6'), tankDeep: H('#aeaca5'),
        navy: H('#1e2333'), navyLight: H('#323a52'), silver: H('#c9cdd4'),
        belt: H('#7a4a27'), beltLight: H('#a06838'), beltDark: H('#51301a'),
        pants: H('#6e4b32'), pantsLight: H('#8b6343'), pantsDark: H('#4a3122'), panel: H('#1c1c21'),
        boot: H('#1c1c21'), bootLight: H('#3a3a44'), bandage: H('#dcd8cf'), gold: H('#cfa548'),
        cape: H('#17171c'), capeLight: H('#30303a'), capeInside: H('#0e0e12'),
        steel: H('#c6ccd5'), steelLight: H('#eef1f5'), steelDark: H('#8d95a2'), lacquer: H('#121215'), wrap: H('#3b3b44'),
        cig: H('#f1efe9'), ember: H('#ff7a2a'), ash: H('#8d8a86'),
    };
    const m = K.model(512, 128);
    const mirrorSide = b => !!b.cube.mirrored;
    const outer = b => (b.face === 'east') !== mirrorSide(b);

    // ------------------------------------------------------------------ peau et muscles
    const skin = (o = {}) => b => {
        K.base(b, C.skin, {grad: o.grad === undefined ? .16 : o.grad, grain: .035, ao: .9, seed: o.seed || 2});
        if (b.face === 'up' || b.face === 'down') return;
        // modele arrondi : bords de la face plus sombres, centre eclaire
        P.each(b, (c, r) => {
            const e = Math.abs((c + .5) / b.w - .5) * 2;
            const k = e > .78 ? .86 : e < .3 ? 1.05 : 1;
            if (k !== 1) b.set(c, r, K.mul(b.get(c, r), k));
        });
    };

    // ------------------------------------------------------------------ tete
    const faceRows = b => {
        // visage : 28 x 28 texels, ligne 0 = sommet du crane (y = 31)
        const U = v => Math.round(v * b.density);
        const row = y => Math.round((31 - y) * b.density);
        // cheveux sur le front, pointe au milieu
        for (let c = 0; c < b.w; c++) {
            const d = Math.abs(c - b.w / 2 + .5) / (b.w / 2);
            const line = row(29.7) + Math.round(-1.5 * (1 - d) + 1.2 * d * d);
            for (let r = 0; r <= line; r++) b.set(c, r, K.mul(C.hair, .95 + .1 * K.hash(c >> 1, r, 3)));
        }
        // ride du front
        b.hline(row(29.0), K.mul(C.skin, .92), U(2.2), b.w - U(2.2));
        // yeux mi-clos, paupieres lourdes
        for (const cx of [U(1.95), b.w - U(1.95)]) {
            const x0 = cx - U(.95), x1 = cx + U(.95);
            for (let c = x0; c < x1; c++) {
                b.set(c, row(27.45), K.mul(C.skinShade, .9));
                b.set(c, row(27.2), C.brow);
                b.set(c, row(26.95), C.eyeWhite);
                b.set(c, row(26.7), K.mul(C.skinShade, .95));
            }
            b.set(cx, row(26.95), C.iris); b.set(cx - 1, row(26.95), C.iris);
            b.set(cx, row(27.2), K.mul(C.brow, .7));
            b.set(x0 - 1, row(27.2), K.mul(C.skinShade, .8));
        }
        // ombre sous les pommettes et rides du nez
        for (const cx of [U(2.0), b.w - U(2.0)]) for (let r = row(26.3); r < row(25.6); r++) b.set(cx, r, K.mul(b.get(cx, r), .9));
        // barbe de trois jours : moustache, joues, menton
        P.each(b, (c, r, p) => {
            const [x, y] = p;
            const ax = Math.abs(x);
            let s = 0;
            if (y < 26.0 && y > 25.6 && ax < 1.4) s = .55;          // moustache
            else if (y < 26.4 && ax > 2.3) s = .45 * Math.min(1, (26.4 - y) / .8); // joues
            else if (y < 25.0) s = .5;                               // menton
            if (s && K.hash(c, r, 21) < .55) b.set(c, r, K.mix(b.get(c, r), C.stubble, s * (.45 + .3 * K.hash(c, r, 22))));
        });
        // bouche : levre fine, coin abaisse
        for (let c = b.w / 2 - U(1.1); c < b.w / 2 + U(1.1); c++) b.set(c, row(25.35), C.lip);
        b.set(b.w / 2 - U(1.1) - 1, row(25.2), K.mul(C.lip, .85));
        b.shadeRect(0, row(24.6), b.w, b.h, .9);
    };
    m.cube('neck', 'head', [-2.3, 22.3, -2.0], [2.3, 24.3, 2.1], b => {
        skin()(b);
        if (b.face === 'north') { b.shadeRect(0, 0, b.w, 3, .8); P.each(b, (c, r) => { if (K.hash(c, r, 5) < .3) b.set(c, r, K.mix(b.get(c, r), C.stubble, .3)); }); }
    });
    m.cube('skull', 'head', [-3.5, 24, -3.5], [3.5, 31, 3.5], b => {
        K.base(b, C.skin, {grad: .1, grain: .03});
        if (b.face === 'up') { P.hair(b, C.hair, null); return; }
        if (b.face === 'down') { K.base(b, C.skinShade); return; }
        if (b.face === 'north') { faceRows(b); return; }
        // cotes et nuque : cheveux courts au-dessus des oreilles, degrade vers la peau
        P.each(b, (c, r, p) => {
            const [x, y, z] = p;
            const back = b.face === 'south';
            const limit = back ? 26.4 : (z > 1.2 ? 27.0 : 28.3);
            if (y > limit) b.set(c, r, K.mul(C.hair, .9 + .2 * K.hash(c >> 1, r, 4)));
            else if (y > limit - .6) b.set(c, r, K.mix(b.get(c, r), C.hair, .55 * K.hash(c, r, 6) + .25));
            else if (!back && z < -1.4 && y < 26.6) { if (K.hash(c, r, 7) < .7) b.set(c, r, K.mix(b.get(c, r), C.stubble, .45)); }
        });
        if (b.face !== 'south') {
            // machoire : ombre portee sous l'oreille
            P.shade(b, p => (p[1] < 25.2 && p[2] > -1.6 && p[2] < 1.2) ? .85 : 1);
        }
    });
    // arcade et sourcils epais, nez, machoire carree : trois reliefs sur le visage
    m.cube('brow', 'head', [-3.3, 27.55, -3.8], [3.3, 28.45, -3.5], b => {
        K.base(b, C.skin, {grad: .3, grain: .03});
        if (b.face !== 'north') return;
        P.each(b, (c, r, p) => {
            const ax = Math.abs(p[0]);
            if (ax > .55 && ax < 3.0) {
                const yb = 27.95 + .3 * (ax - .55) / 2.45;   // sourcils releves vers l'exterieur
                if (Math.abs(p[1] - yb) < .3) b.set(c, r, K.mul(C.brow, 1 + .3 * K.hash(c, r, 9)));
            }
        });
        b.hline(b.h - 1, K.mul(C.skinShade, .85));
    });
    m.cube('nose', 'head', [-0.55, 25.9, -3.95], [0.55, 27.6, -3.5], b => {
        K.base(b, C.skin, {grad: .25, grain: .02});
        if (b.face === 'north') { b.vline(Math.floor(b.w / 2), C.skinLight, 0, b.h - 2); b.hline(b.h - 1, C.skinShade); b.set(0, b.h - 1, C.skinDeep); b.set(b.w - 1, b.h - 1, C.skinDeep); }
        if (b.face === 'down') K.base(b, C.skinDeep);
        if (b.face === 'east' || b.face === 'west') b.shadeRect(0, 0, b.w, b.h, .85);
    });
    m.cube('jaw', 'head', [-2.9, 23.9, -3.75], [2.9, 25.25, -3.45], b => {
        K.base(b, C.skin, {grad: .2, grain: .03});
        if (b.face === 'down') { K.base(b, C.skinDeep); return; }
        P.each(b, (c, r) => { if (K.hash(c, r, 23) < .6) b.set(c, r, K.mix(b.get(c, r), C.stubble, .3 + .2 * K.hash(c, r, 24))); });
        if (b.face === 'north') b.hline(0, K.mul(C.skin, .85));
    });
    m.cube('jaw_side', 'head', [3.45, 24.0, -3.2], [3.75, 25.8, 0.6], b => {
        K.base(b, C.skin, {grad: .2});
        P.each(b, (c, r) => { if (K.hash(c, r, 25) < .55) b.set(c, r, K.mix(b.get(c, r), C.stubble, .3)); });
    });
    m.mirror('jaw_side_l', 'head', [3.45, 24.0, -3.2], [3.75, 25.8, 0.6], b => {
        K.base(b, C.skin, {grad: .2});
        P.each(b, (c, r) => { if (K.hash(c, r, 26) < .55) b.set(c, r, K.mix(b.get(c, r), C.stubble, .3)); });
    });
    const ear = b => { K.base(b, C.skin, {grad: .2}); if (outer(b)) { b.rect(1, 2, b.w - 2, b.h - 4, C.skinShade); b.rect(2, 3, b.w - 4, b.h - 6, K.mul(C.skinShade, .85)); } };
    m.cube('ear', 'head', [3.5, 26.0, -0.2], [3.95, 27.9, 1.1], ear);
    m.mirror('ear_l', 'head', [3.5, 26.0, -0.2], [3.95, 27.9, 1.1], ear);
    // cigarette au coin gauche de la bouche, un peu tombante
    m.cube('cigarette', 'head', [-1.75, 25.2, -5.45], [-1.3, 25.65, -3.6], b => {
        K.base(b, C.cig, {grad: .3, grain: .02});
        if (b.face === 'north') { K.base(b, C.ember, {grad: 0}); b.set(0, 0, H('#ffd27a')); return; }
        if (b.face === 'up' || b.face === 'east' || b.face === 'west' || b.face === 'down') {
            // le bout est vers -Z : premier ou dernier texel selon la face
            const tip = b.face === 'east' ? b.w - 1 : 0;
            for (let r = 0; r < b.h; r++) {
                if (b.face === 'up' || b.face === 'down') { b.set(r, 0, C.ash); continue; }
                b.set(tip, r, C.ember); b.set(b.face === 'east' ? tip - 1 : tip + 1, r, C.ash);
            }
            if (b.face === 'up' || b.face === 'down') for (let c = 0; c < b.w; c++) { b.set(c, 0, C.ember); b.set(c, 1, C.ash); }
        }
    }, {origin: [-1.5, 25.4, -3.6], rotation: [-10, 18, 0]});

    // ------------------------------------------------------------------ cheveux en epis, rejetes en arriere
    const hairPaint = (o = {}) => b => {
        P.hair(b, C.hair, b.face === 'up' || b.face === 'down' ? null : C.hairSheen, Object.assign({sheenAt: .35, step: 2}, o));
        if (o.jag && b.face !== 'up' && b.face !== 'down') K.jag(b, o.jag, o.seed || 4);
    };
    m.cube('hair_cap', 'head', [-3.75, 30.3, -3.4], [3.75, 31.7, 3.8], hairPaint({sheenAt: .5}));
    m.cube('hair_front', 'head', [-3.65, 29.5, -3.8], [3.65, 30.6, -3.3], b => {
        hairPaint({sheenAt: .2})(b);
        if (b.face === 'north') for (let c = 0; c < b.w; c++) {
            const d = Math.abs(c - b.w / 2 + .5) / (b.w / 2);
            const cut = Math.round((1 - d) * 1 + d * d * 3 + (K.hash(c >> 1, 1, 8) > .6 ? 1 : 0));
            for (let r = b.h - cut; r < b.h; r++) b.clear(c, r);
        }
    });
    m.cube('hair_back', 'head', [-3.8, 26.2, 3.2], [3.8, 31.2, 3.85], hairPaint({jag: 3, seed: 8}), {faces: ['south', 'east', 'west', 'down', 'up']});
    m.cube('hair_side', 'head', [3.35, 28.2, -2.6], [3.8, 31.2, 3.6], hairPaint({jag: 2, seed: 9}), {faces: ['east', 'north', 'down', 'south']});
    m.mirror('hair_side_l', 'head', [3.35, 28.2, -2.6], [3.8, 31.2, 3.6], hairPaint({jag: 2, seed: 10}), {faces: ['west', 'north', 'down', 'south']});
    // epis : base large et pointe fine, sur le meme pivot
    const spikes = [
        // x, y, z, longueur, largeur, inclinaison arriere, inclinaison laterale
        [-2.3, 30.9, -2.6, 4.2, 1.3, 30, 26], [-0.7, 31.1, -2.7, 4.8, 1.4, 24, 8], [1.0, 31.1, -2.7, 4.6, 1.4, 27, -10], [2.5, 30.9, -2.5, 4.0, 1.3, 33, -28],
        [-1.7, 31.2, 0.1, 4.6, 1.4, 52, 18], [0.6, 31.3, 0.0, 5.0, 1.5, 50, -4], [2.6, 31.1, 0.4, 4.2, 1.3, 55, -30],
        [-2.6, 30.9, 2.2, 3.8, 1.3, 78, 24], [0.2, 31.0, 2.4, 4.2, 1.4, 80, -2], [2.6, 30.9, 2.2, 3.6, 1.3, 80, -24],
        [-3.4, 29.8, 0.8, 2.8, 1.1, 44, 62], [3.4, 29.8, 0.8, 2.8, 1.1, 44, -62],
        [-1.6, 28.4, 3.5, 2.6, 1.2, 108, 16], [0.3, 28.0, 3.6, 2.8, 1.2, 112, 0], [1.9, 28.4, 3.5, 2.6, 1.2, 108, -16],
    ];
    spikes.forEach(([x, y, z, len, w, rx, rz], i) => {
        const o = {origin: [x, y, z], rotation: [rx, 0, rz]};
        const s = 'spike_' + (i + 1);
        m.cube(s, 'head', [x - w / 2, y - .5, z - w / 2], [x + w / 2, y + len * .5, z + w / 2], hairPaint({sheenAt: .5, seed: 30 + i}), o);
        const t = w * .32;
        m.cube(s + '_mid', 'head', [x - t * 1.25, y + len * .48, z - t * 1.25], [x + t * 1.25, y + len * .8, z + t * 1.25], hairPaint({sheenAt: .5, seed: 50 + i}), o);
        m.cube(s + '_tip', 'head', [x - t * .6, y + len * .78, z - t * .6], [x + t * .6, y + len, z + t * .6], hairPaint({sheenAt: .5, seed: 70 + i}), o);
    });

    // ------------------------------------------------------------------ torse : debardeur blanc ajuste
    // decollete arrondi entre les bretelles, emmanchures profondes sur les epaules
    const tankSkin = (x, y) => {
        const ax = Math.abs(x);
        if (ax < 1.8 && y > 22.0 + 1.7 * Math.pow(ax / 1.8, 2)) return true;
        if (ax > 3.4 && y > 24 - 3.3 * Math.pow(Math.min(1, (ax - 3.4) / 1.6), .55)) return true;
        return false;
    };
    const tank = (o = {}) => b => {
        K.base(b, C.tank, {grad: .14, grain: .03, seed: 12});
        if (b.face === 'down') { K.base(b, C.tankShade); return; }
        // plis du tissu tendu sur la poitrine et vers la taille
        if (b.face !== 'up') K.folds(b, .035, 6, o.seed || 3);
        P.each(b, (c, r, p) => {
            const [x, y, z] = p;
            if (tankSkin(x, y)) {
                const edge = !tankSkin(x, y - .3) || !tankSkin(x + .3, y) || !tankSkin(x - .3, y);
                b.set(c, r, edge ? C.tankShade : K.mul(C.skin, b.light * (1 - .06 * K.hash(c, r, 2))));
            }
        });
        if (o.front) {
            P.shade(b, p => {
                const [x, y] = p, ax = Math.abs(x);
                if (y < 19.9 && y > 19.3 && ax < 4.2) return .86;            // sous les pectoraux
                if (ax < .25 && y > 19.5 && y < 22) return .9;               // sillon
                if (y < 17.2 && ax > 2.5) return .92;                        // flancs
                return 1;
            });
        }
    };
    m.cube('chest', 'body', [-5, 17.2, -2.7], [5, 24, 2.7], tank({front: true}));
    m.cube('pecs', 'body', [-4.5, 19.4, -3.0], [4.5, 23.4, -2.7], tank({front: true, seed: 5}), {faces: ['north', 'up', 'down', 'east', 'west']});
    m.cube('traps', 'body', [-3.6, 23.7, -1.9], [3.6, 24.7, 2.0], b => { skin({grad: .3})(b); if (b.face === 'up') b.shadeRect(0, 0, b.w, b.h, 1.04); });
    m.cube('waist', 'body', [-4.5, 13.3, -2.45], [4.5, 17.4, 2.45], b => {
        tank()(b);
        if (b.face === 'north' || b.face === 'south') {
            for (const x of [Math.round(b.w * .3), Math.round(b.w * .7)]) b.vline(x, K.mul(C.tank, .88), Math.round(b.h * .4), b.h);
            b.hline(b.h - 1, C.tankDeep); b.hline(b.h - 2, C.tankShade);
        }
    });
    // large ceinture bleu nuit a boucle argent
    m.cube('sash', 'body', [-4.75, 12.0, -2.7], [4.75, 13.9, 2.7], b => {
        K.base(b, C.navy, {grad: .3, grain: .03});
        if (b.face === 'up' || b.face === 'down') return;
        P.hfolds(b, .08, 3.5);
        b.hline(0, C.navyLight);
    });
    m.cube('buckle', 'body', [-1.15, 12.15, -3.0], [1.15, 13.75, -2.65], b => {
        K.base(b, C.silver, {grad: .35, grain: .02});
        if (b.face === 'north') { b.rect(2, 2, b.w - 4, b.h - 4, K.mul(C.navy, .9)); b.rect(b.w / 2 - 1, 2, 2, b.h - 4, K.mul(C.silver, .8)); b.hline(0, K.mul(C.silver, 1.15)); }
    });
    // hanches : haut du pantalon brun, pan noir devant
    m.cube('hips', 'body', [-4.45, 10.0, -2.5], [4.45, 12.2, 2.5], b => {
        K.base(b, C.pants, {grad: .2});
        if (b.face === 'north') P.each(b, (c, r, p) => { if (Math.abs(p[0]) < 1.7) b.set(c, r, K.mul(C.panel, 1 + .1 * K.hash(c, r, 3))); });
    });
    // ceinture de cuir lachee en biais, bout qui pend sur la hanche gauche
    const leather = b => {
        K.base(b, C.belt, {grad: .4, grain: .04});
        if (b.face === 'up' || b.face === 'down') return;
        b.hline(0, C.beltLight); b.hline(b.h - 1, C.beltDark);
        for (let c = 2; c < b.w; c += 6) b.set(c, Math.floor(b.h / 2), C.beltDark);
    };
    m.cube('hip_belt', 'body', [-4.95, 10.9, -2.85], [4.95, 11.75, 2.85], leather, {origin: [0, 11.3, 0], rotation: [0, 0, 9]});
    m.cube('belt_ring', 'body', [2.4, 11.3, -3.05], [3.4, 12.4, -2.8], b => { K.base(b, C.silver, {grad: .3}); if (b.face === 'north') b.rect(1, 1, b.w - 2, b.h - 2, C.belt); }, {origin: [0, 11.3, 0], rotation: [0, 0, 9]});
    m.cube('belt_end', 'body', [-4.6, 6.4, -3.0], [-3.85, 11.4, -2.75], leather, {origin: [-4.2, 11.2, -2.9], rotation: [0, 0, -7]});

    // ------------------------------------------------------------------ bras massifs, nus
    const deltoid = b => {
        skin({grad: .2, seed: 3})(b);
        if (b.face === 'up') { b.shadeRect(1, 1, b.w - 2, b.h - 2, 1.05); return; }
        if (b.face === 'down') return;
        P.shade(b, p => (p[1] < 20.9 ? .84 : p[1] < 21.4 ? .93 : p[1] > 23.4 ? 1.06 : 1));
        if (outer(b)) P.shade(b, (p, c) => (Math.abs((c + .5) / b.w - .5) < .12 && p[1] < 22.2 ? .9 : 1));
    };
    const bicep = b => {
        skin({seed: 4})(b);
        if (b.face === 'north') P.shade(b, (p, c) => (Math.abs((c + .5) / b.w - .5) < .25 && p[1] > 18.2 ? 1.06 : 1));
        if (b.face !== 'up' && b.face !== 'down') { b.hline(b.h - 1, K.mul(C.skin, .82)); b.hline(b.h - 2, K.mul(C.skin, .9)); }
        if (b.face === 'south') P.shade(b, (p, c) => (Math.abs((c + .5) / b.w - .5) < .08 ? .88 : 1));
    };
    const forearm = b => {
        skin({seed: 5})(b);
        if (b.face !== 'up' && b.face !== 'down') {
            // veine et tendons de l'avant-bras
            const c0 = Math.round(b.w * .4);
            for (let r = 2; r < b.h - 2; r++) if (K.hash(r >> 1, 1, 7) > .3) b.set(c0 + (r % 5 === 0 ? 1 : 0), r, K.mul(C.skin, .9));
        }
    };
    const fist = b => {
        K.base(b, C.skin, {grad: .22, grain: .03});
        if (b.face === 'down') { K.base(b, C.skinShade); return; }
        if (b.face === 'north' || b.face === 'south') {
            for (let c = 2; c < b.w - 1; c += 4) b.vline(c, K.mul(C.skin, .84), Math.round(b.h * .45), b.h);
            b.hline(Math.round(b.h * .42), K.mul(C.skin, .86), 1, b.w - 1);
        }
    };
    const band = b => { K.base(b, C.panel, {grad: .3}); if (b.face !== 'up' && b.face !== 'down') P.hfolds(b, .1, 2); };
    for (const [arm, fore, side] of [['arm_right', 'forearm_right', ''], ['arm_left', 'forearm_left', '_l']]) {
        const add = side ? m.mirror : m.cube;
        add('deltoid' + side, arm, [4.6, 20.2, -2.6], [9.5, 24.35, 2.6], deltoid);
        add('bicep' + side, arm, [5.0, 17.3, -2.2], [9.0, 20.6, 2.2], bicep);
        add('forearm' + side, fore, [5.15, 12.6, -1.95], [8.85, 17.5, 1.95], forearm);
        add('forearm_top' + side, fore, [4.95, 15.1, -2.2], [9.05, 17.6, 2.2], forearm);
        add('fist' + side, fore, [5.0, 10.3, -2.05], [9.0, 12.6, 2.05], fist);
    }
    m.cube('wrist_wrap', 'forearm_right', [5.05, 12.4, -2.05], [8.95, 13.7, 2.05], band);

    // ------------------------------------------------------------------ jambes : pantalon brun ample, bottes noires
    const thigh = b => {
        K.base(b, C.pants, {grad: .14, grain: .04, seed: 14});
        if (b.face === 'up' || b.face === 'down') return;
        K.folds(b, .05, 5, 2);
        if (b.face === 'north') {
            // pan noir du devant, cote interieur, jusqu'a mi-cuisse
            P.each(b, (c, r, p) => { if (Math.abs(p[0]) < 1.7 && p[1] > 8.6) b.set(c, r, K.mul(C.panel, 1 + .12 * K.hash(c, r, 2))); });
            b.vline(Math.round(b.w / 2), K.mul(C.pants, 1.12), Math.round(b.h * .55), b.h);
        }
        P.shade(b, p => (p[1] < 8.2 ? .9 : 1));
    };
    const calf = b => {
        K.base(b, C.pants, {grad: .1, grain: .04, seed: 15});
        if (b.face === 'up' || b.face === 'down') return;
        P.hfolds(b, .06, 2.5, 1);
        b.hline(b.h - 1, C.pantsDark); b.hline(0, K.mul(C.pants, .9));
    };
    const bootTop = b => {
        K.base(b, C.boot, {grad: .2});
        if (b.face === 'up') { b.rect(2, 2, b.w - 4, b.h - 4, C.pantsDark); return; }
        if (b.face === 'down') return;
        b.hline(0, C.gold); b.hline(1, K.mul(C.gold, .75)); b.hline(b.h - 1, C.gold);
    };
    const bootShaft = b => {
        K.base(b, C.boot, {grad: .18, grain: .03, seed: 16});
        if (b.face === 'up' || b.face === 'down') return;
        // bande blanche enroulee en haut de la botte, deux lanieres croisees
        P.each(b, (c, r, p) => {
            const y = p[1];
            if (y < 4.2) return;
            const u = (c + .5) / b.density, wrapLine = Math.abs(((y - 4.2) * 2.2) % 1 - .5) > .4;
            let col = K.mul(C.bandage, b.light * (wrapLine ? .82 : 1) * (.95 + .05 * K.hash(c, r, 4)));
            const x1 = Math.abs(u - b.w / b.density / 2 - (y - 5) * 1.2) < .2, x2 = Math.abs(u - b.w / b.density / 2 + (y - 5) * 1.2) < .2;
            if (x1 || x2) col = K.mul(C.boot, 1.3);
            b.set(c, r, col);
        });
        b.vline(Math.round(b.w / 2), C.bootLight, Math.round(b.h * .6), b.h);
    };
    const foot = b => {
        K.base(b, C.boot, {grad: .3});
        if (b.face === 'up') { b.shadeRect(1, 1, b.w - 2, b.h - 2, 1.2); return; }
        if (b.face !== 'down') b.hline(0, C.bootLight);
    };
    const sole = b => K.base(b, K.mul(C.boot, .7), {grad: 0});
    for (const [leg, side] of [['leg_left', ''], ['leg_right', '_r']]) {
        const add = side ? m.mirror : m.cube;
        add('thigh' + side, leg, [0.0, 7.4, -2.45], [4.45, 13, 2.45], thigh);
        add('calf' + side, leg, [0.1, 6.2, -2.35], [4.35, 7.6, 2.35], calf);
        add('boot_top' + side, leg, [0.05, 5.7, -2.3], [4.4, 6.5, 2.3], bootTop);
        add('boot' + side, leg, [0.2, 1.6, -2.15], [4.25, 5.8, 2.15], bootShaft);
        add('foot' + side, leg, [0.1, 0.45, -3.35], [4.35, 2.2, 2.25], foot);
        add('sole' + side, leg, [0.0, 0, -3.45], [4.45, 0.5, 2.35], sole);
    }

    // ------------------------------------------------------------------ demi-cape du Taureau noir, sur l'epaule droite
    const BULL = [
        'X.............X',
        'XX...........XX',
        '.XX.........XX.',
        '..XXX.....XXX..',
        '...XXXXXXXXX...',
        '..XXXXXXXXXXX..',
        '.XX.XXXXXXX.XX.',
        '...XX.XXX.XX...',
        '...XXXXXXXXX...',
        '....XXXXXXX....',
        '....XX.X.XX....',
        '.....XXXXX.....',
    ];
    const capePaint = (o = {}) => b => {
        if (o.inside && b.face === o.inside) { K.base(b, C.capeInside, {grad: .1}); K.folds(b, .08, 5); if (o.tatter) P.tatter(b, o.tatter, 5, o.seed || 3); return; }
        K.base(b, C.cape, {grad: o.grad || .2, grain: .04, seed: o.seed || 2});
        if (b.face !== 'up' && b.face !== 'down') K.folds(b, o.fold || .12, o.period || 6, o.seed || 2);
        if (o.tatter && b.face !== 'up' && b.face !== 'down') P.tatter(b, o.tatter, 5, o.seed || 3);
        if (o.bull && b.face === o.bull) {
            const s = 1, w = 15 * s, h = 12 * s;
            const c0 = Math.round(b.w * (o.bullX || .5) - w / 2), r0 = Math.round(b.h * (o.bullY || .4) - h / 2);
            P.stamp(b, BULL, c0 + 1, r0 + 1, K.mul(C.gold, .45), s);
            P.stamp(b, BULL, c0, r0, C.gold, s);
        }
    };
    m.cube('cape_shoulder', 'cape', [1.0, 24.2, -3.05], [10.0, 25.15, 3.35], capePaint({seed: 4}));
    m.cube('cape_front', 'cape', [3.4, 21.2, -3.35], [10.0, 25.15, -2.95], capePaint({tatter: 5, bull: 'north', bullX: .5, bullY: .38, seed: 5, inside: 'south'}));
    m.cube('cape_outer', 'cape', [9.65, 19.2, -3.05], [10.05, 25.15, 3.35], capePaint({tatter: 8, seed: 6, inside: 'west'}));
    m.cube('cape_back', 'cape', [-1.2, 9.0, 2.95], [10.05, 25.15, 3.55], capePaint({tatter: 14, seed: 7, fold: .16, inside: 'north'}), {origin: [4.5, 25, 3.2], rotation: [7, 0, -5]});
    m.cube('cape_tail', 'cape', [5.5, 6.0, 3.3], [10.4, 11.0, 3.7], capePaint({tatter: 9, seed: 8, inside: 'north'}), {origin: [4.5, 25, 3.2], rotation: [9, 0, -7]});
    // sangle en travers du torse, de l'epaule droite au flanc gauche
    const strap = b => { K.base(b, K.mul(C.cape, 1.1), {grad: .4}); if (b.face !== 'up' && b.face !== 'down') b.hline(0, C.capeLight); };
    m.cube('cape_strap', 'cape', [-6.2, 20.7, -3.3], [4.3, 21.3, -3.0], strap, {origin: [-1, 21, -3.15], rotation: [0, 0, 37]});
    m.cube('cape_strap_back', 'cape', [-6.2, 20.7, 2.7], [4.3, 21.3, 3.0], strap, {origin: [-1, 21, 2.85], rotation: [0, 0, 37]});

    // ------------------------------------------------------------------ katana tenu (os weapon) : geometrie d'origine, repeinte
    const grip = b => {
        K.base(b, C.lacquer, {grad: .2});
        if (b.face === 'north' || b.face === 'south') return;
        P.each(b, (c, r) => { if (((c + r) % 6 === 0) || ((c - r + 600) % 6 === 0)) b.set(c, r, C.wrap); });
    };
    const steel = edge => b => {
        K.base(b, edge ? C.steelLight : C.steel, {grad: .3, grain: .02});
        if (b.face === 'down' || b.face === 'up') return;
        if (!edge) b.hline(b.h - 1, H('#e5e9ee'));
        if (!edge && (b.face === 'east' || b.face === 'west')) b.hline(Math.floor(b.h / 2), C.steelDark);
    };
    const metal = col => b => { K.base(b, col, {grad: .4, grain: .02}); if (b.face === 'north' || b.face === 'south') b.rect(1, 1, b.w - 2, b.h - 2, K.mul(col, .7)); };
    const W = (name, from, to, origin, rotation, paint) => m.cube(name, 'weapon', from, to, paint, {origin, rotation});
    W('weapon_grip', [6.5, 11.1, -4], [7.5, 12.3, 4], [7, 11.7, -0.6], [0, 0, 0], grip);
    W('weapon_pommel', [6.4, 10.98, 3.8], [7.6, 12.42, 4.6], [7, 11.7, -0.6], [0, 0, 0], metal(H('#2a2a30')));
    W('weapon_collar', [6.45, 11.05, -5.2], [7.55, 12.35, -4.7], [7, 11.7, -0.6], [0, 0, 0], metal(C.gold));
    W('weapon_guard', [5.8, 10.2, -4.75], [8.2, 13.2, -4], [7, 11.7, -0.6], [0, 0, 0], b => { K.base(b, H('#26262c'), {grad: .3}); if (b.face === 'north' || b.face === 'south') { b.hline(0, C.gold); b.hline(b.h - 1, C.gold); b.vline(0, C.gold); b.vline(b.w - 1, C.gold); } });
    const blade = [
        [[6.76, 11.5, -9.92], [7.24, 12.3, -5.1], [7, 11.7, -5.1], 0],
        [[6.76, 11.5, -14.62], [7.24, 12.3, -9.8], [7, 11.7, -9.8], 3.2],
        [[6.76, 11.76236, -19.31267], [7.24, 12.56236, -14.49267], [7, 11.96236, -14.49267], 6.4],
        [[6.76, 12.28627, -23.98338], [7.24, 13.08627, -19.16338], [7, 12.48627, -19.16338], 9.6],
    ];
    blade.forEach(([f, t, o, rx], i) => {
        W('weapon_spine_' + (i + 1), f, t, o, [rx, 0, 0], steel(false));
        W('weapon_edge_' + (i + 1), [6.88, f[1] - .52, f[2]], [7.12, f[1], t[2]], o, [rx, 0, 0], steel(true));
    });
    W('weapon_point', [6.82, 12.97008, -25.29756], [7.18, 13.85008, -23.69756], [7, 13.27008, -23.79756], [12, 0, 0], steel(false));
    W('weapon_point_tip', [6.88, 13.37008, -26.29756], [7.12, 13.81008, -25.19756], [7, 13.27008, -23.79756], [12, 0, 0], steel(true));

    // ------------------------------------------------------------------ fourreau a la hanche gauche (os katana et katana_hilt)
    const sheath = b => { K.base(b, C.lacquer, {grad: .3, grain: .02}); if (b.face !== 'north' && b.face !== 'south') b.hline(1, H('#34343c')); };
    m.cube('sheath', 'katana', [-5.3, 11.2, 1.6], [-4.1, 12.6, 11.4], sheath);
    m.cube('sheath_mouth', 'katana', [-5.4, 11.1, 0.8], [-4, 12.7, 1.6], metal(C.gold));
    m.cube('sheath_tip', 'katana', [-5.38, 11.12, 11.4], [-4.02, 12.68, 12.2], metal(H('#2a2a30')));
    m.cube('hilt', 'katana_hilt', [-5.3, 11.2, -4.2], [-4.1, 12.6, 0.2], grip);
    m.cube('hilt_cap', 'katana_hilt', [-5.38, 11.12, -4.6], [-4.02, 12.68, -4.1], metal(H('#2a2a30')));
    m.cube('guard', 'katana_hilt', [-5.85, 10.75, 0.2], [-3.55, 13.05, 0.8], b => { K.base(b, H('#26262c'), {grad: .3}); if (b.face === 'north' || b.face === 'south') { b.hline(0, C.gold); b.hline(b.h - 1, C.gold); } });

    window.YamiBody = m;
    return K.apply(m, 'yami_sukehiro.png');
})();
