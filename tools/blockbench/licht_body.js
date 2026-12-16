// Licht, l'elfe a l'epee (licht_player). A executer dans Blockbench apres nacht_kit.js et char_paint.js,
// sur le projet blockbench/licht.bbmodel ouvert : les os, leurs pivots et les clips sont gardes,
// ainsi que la geometrie de l'epee portee dans le dos (os sword).
// Reperes : le personnage regarde vers -Z, sa droite est en +X (arm_right, leg_right).
// Reference : corps ressuscite de l'arc des elfes (tunique blanche a manches evasees, ceinture-echarpe
// violette a boucle doree, pantalon blanc, jambieres bleu marine, pieds nus, marques rouges au visage).
(function () {
    const K = window.NachtKit, P = window.CharPaint, H = K.hex;
    const C = {
        skin: H('#f0e2d6'), skinShade: H('#cdb5a5'), skinDeep: H('#a88d7d'), blush: H('#e9c3b6'), lip: H('#b98579'),
        hair: H('#f0e8d4'), hairShade: H('#c7b99c'), hairDeep: H('#9e8f74'), hairSheen: H('#ffffff'),
        brow: H('#c9c0b0'), lash: H('#5a4a44'), eyeWhite: H('#fbf8f2'), iris: H('#d9a23a'), irisDark: H('#a8701c'), pupil: H('#4a2e10'),
        mark: H('#c42f3a'), markDark: H('#8e1e28'),
        tunic: H('#f5f4f0'), tunicShade: H('#d8d6cf'), tunicDeep: H('#b4b2ab'),
        navy: H('#2b3358'), navyLight: H('#414b7a'), navyDark: H('#1a2040'),
        sash: H('#6c5c8e'), sashLight: H('#8877a8'), sashDark: H('#483d66'),
        gold: H('#d9b44a'), goldLight: H('#f2d77e'), goldDark: H('#9a772a'),
        blade: H('#1c1b24'), bladeSheen: H('#3d3a52'), bladeEdge: H('#8a8d9a'), grip: H('#2b2130'),
    };
    const m = K.model(512, 128);
    const outer = b => (b.face === 'east') !== !!b.cube.mirrored;

    const skin = (o = {}) => b => {
        K.base(b, C.skin, {grad: o.grad === undefined ? .12 : o.grad, grain: .025, ao: .92, seed: o.seed || 2});
        if (b.face === 'down') K.base(b, C.skinShade, {grad: 0});
    };

    // ------------------------------------------------------------------ tete
    const face = b => {
        const U = v => Math.round(v * b.density), row = y => Math.round((30.5 - y) * b.density);
        // cheveux tires en arriere : bord fin en haut du front
        for (let c = 0; c < b.w; c++) {
            const d = Math.abs(c - b.w / 2 + .5) / (b.w / 2);
            const line = row(30.05) + Math.round(1.2 * d * d);
            for (let r = 0; r <= line; r++) b.set(c, r, K.mul(C.hair, .96 - .06 * K.hash(c >> 1, r, 3)));
            b.set(c, line + 1, K.mix(b.get(c, line + 1), C.hairShade, .5));
        }
        // marque du front : quatre points rouges en losange, deux arcs autour
        const cx = b.w / 2 - .5, cy = row(29.0);
        for (const [dx, dy] of [[0, -2], [-2, 0], [2, 0], [0, 2]]) {
            b.rect(Math.round(cx + dx - .5), cy + dy - 1, 2, 2, C.mark);
        }
        for (let i = -4; i <= 4; i++) {
            const y = cy + 4 - Math.round(Math.abs(i) * .6);
            if (Math.abs(i) > 1) b.set(Math.round(cx + i), y, C.markDark);
        }
        for (const s of [-1, 1]) { b.set(Math.round(cx + s * 4), cy - 2, C.markDark); b.set(Math.round(cx + s * 5), cy - 1, C.markDark); }
        // sourcils fins et clairs
        for (const x0 of [U(.85), b.w - U(.85) - U(1.6)]) b.hline(row(28.05), C.brow, x0, x0 + U(1.6));
        // yeux en amande, iris dores
        for (const [ex, flip] of [[U(1.65), 1], [b.w - U(1.65), -1]]) {
            const x0 = ex - U(.8), x1 = ex + U(.8);
            b.hline(row(27.55), C.lash, x0, x1);
            b.set(flip > 0 ? x0 - 1 : x1, row(27.4), C.lash);
            for (let c = x0; c < x1; c++) { b.set(c, row(27.3), C.eyeWhite); b.set(c, row(27.05), C.eyeWhite); }
            b.rect(ex - 1, row(27.3), 3, 2, C.iris);
            b.set(ex, row(27.05), C.pupil); b.set(ex - 1, row(27.3), K.mix(C.iris, C.goldLight, .6));
            b.set(ex + 1, row(27.05), C.irisDark);
            b.hline(row(26.8), K.mul(C.skin, .9), x0, x1);
            // trait rouge sous l'oeil
            for (let r = row(26.75); r <= row(25.55); r++) { b.set(ex, r, C.mark); b.set(ex - 1, r, K.mix(C.mark, C.skin, .45)); }
        }
        // nez fin, sourire calme
        b.set(b.w / 2, row(26.4), K.mul(C.skin, .9)); b.set(b.w / 2 - 1, row(26.0), C.skinShade); b.set(b.w / 2, row(26.0), K.mul(C.skinShade, .9));
        for (let c = b.w / 2 - U(.7); c < b.w / 2 + U(.7); c++) b.set(c, row(25.1), C.lip);
        b.set(b.w / 2 - U(.7) - 1, row(25.25), K.mul(C.lip, .9)); b.set(b.w / 2 + U(.7), row(25.25), K.mul(C.lip, .9));
        for (const c of [U(1.4), b.w - U(1.4)]) b.set(c, row(25.9), K.mix(C.skin, C.blush, .5));
        b.shadeRect(0, row(24.5), b.w, b.h, .93);
    };
    m.cube('neck', 'head', [-1.4, 22.6, -1.3], [1.4, 24.2, 1.5], b => { skin()(b); if (b.face === 'north') b.shadeRect(0, 0, b.w, 3, .82); });
    m.cube('skull', 'head', [-3.25, 24, -3.25], [3.25, 30.5, 3.25], b => {
        skin({grad: .08})(b);
        if (b.face === 'up') { P.hair(b, C.hair, null, {seed: 3}); return; }
        if (b.face === 'down') return;
        if (b.face === 'north') { face(b); return; }
        // cotes : cheveux tires vers l'arriere au-dessus des oreilles
        P.each(b, (c, r, p) => {
            const [x, y, z] = p;
            const lim = b.face === 'south' ? 23 : z > -0.9 ? 24.4 : 28.6;
            if (y > lim) b.set(c, r, K.mul(C.hair, .9 + .12 * K.hash(c >> 1, r >> 2, 5)));
            else if (y > lim - .3) b.set(c, r, K.mix(b.get(c, r), C.hairShade, .5));
        });
    });
    // oreilles d'elfe longues et pointues, vers l'arriere et le haut
    const ear = b => {
        skin({grad: .2})(b);
        if (b.face === 'north' || b.face === 'south' || b.face === 'up') P.shade(b, (p, c) => (Math.abs((c + .5) / b.w - .5) < .3 ? .88 : 1));
    };
    m.cube('ear', 'head', [3.0, 26.2, -0.8], [5.6, 27.9, 0.0], ear, {origin: [3.1, 27.0, -0.25], rotation: [0, -24, 20]});
    m.cube('ear_tip', 'head', [5.4, 26.6, -0.65], [7.6, 27.4, -0.15], ear, {origin: [3.1, 27.0, -0.25], rotation: [0, -24, 20]});
    m.mirror('ear_l', 'head', [3.0, 26.2, -0.8], [5.6, 27.9, 0.0], ear, {origin: [3.1, 27.0, -0.25], rotation: [0, -24, 20]});
    m.mirror('ear_tip_l', 'head', [5.4, 26.6, -0.65], [7.6, 27.4, -0.15], ear, {origin: [3.1, 27.0, -0.25], rotation: [0, -24, 20]});

    // ------------------------------------------------------------------ chevelure blanche, rejetee en arriere, volumineuse
    const hairPaint = (o = {}) => b => {
        K.base(b, C.hair, {grad: .22, grain: .025, ao: .93, seed: o.seed || 7});
        if (b.face !== 'up' && b.face !== 'down') {
            // meches souples : bandes larges a peine marquees, quelques sillons ombres
            for (let c = 0; c < b.w; c++) {
                const k = .95 + .08 * Math.sin(c / 3.1 + (o.seed || 1)) + .04 * K.hash(c >> 2, 1, o.seed || 4);
                const groove = K.hash(c >> 1, 8, o.seed || 4) > .86;
                for (let r = 0; r < b.h; r++) b.set(c, r, K.mul(b.get(c, r), groove ? k * .8 : k));
            }
            for (let c = 0; c < b.w; c++) { const e = Math.min(c, b.w - 1 - c); if (e < 2) for (let r = 0; r < b.h; r++) b.set(c, r, K.mul(b.get(c, r), e === 0 ? .8 : .9)); }
            // volume : haut eclaire, bas dans l'ombre
            P.shade(b, (p, c, r) => 1.04 - .16 * Math.pow(r / b.h, 1.5));
            const row = Math.round(b.h * (o.sheenAt === undefined ? .25 : o.sheenAt));
            for (let c = 0; c < b.w; c++) if (K.hash(c >> 1, 5, o.seed || 11) > .3) b.set(c, row, K.mix(b.get(c, row), C.hairSheen, .5));
        } else if (b.face === 'down') K.base(b, C.hairShade, {grad: 0});
        if (o.jag && b.face !== 'up' && b.face !== 'down') P.tatter(b, o.jag, o.tooth || 4, o.seed || 4);
        if (o.jagTop && b.face !== 'up' && b.face !== 'down') P.jagTop(b, o.jagTop, o.seed || 4);
    };
    m.cube('hair_top', 'head', [-3.5, 30.1, -2.8], [3.5, 31.5, 3.6], hairPaint({seed: 2}));
    m.cube('hair_crown', 'head', [-4.0, 30.0, -2.2], [4.0, 33.0, 4.8], hairPaint({seed: 5, jagTop: 3}), {origin: [0, 30.5, 1], rotation: [16, 0, 0]});
    m.cube('hair_back', 'head', [-4.3, 23.4, 3.0], [4.3, 31.8, 5.1], hairPaint({seed: 6, jag: 4}));
    // volumes sur les cotes du crane, au-dessus des oreilles : ils encadrent le visage
    m.cube('puff', 'head', [3.0, 28.7, -1.4], [5.3, 32.4, 4.4], hairPaint({seed: 7, jagTop: 4}), {origin: [3.2, 28, 1.5], rotation: [0, 0, -14]});
    m.mirror('puff_l', 'head', [3.0, 28.7, -1.4], [5.3, 32.4, 4.4], hairPaint({seed: 8, jagTop: 4}), {origin: [3.2, 28, 1.5], rotation: [0, 0, -14]});
    // meches derriere les oreilles, qui tombent vers les epaules
    m.cube('lock_ear', 'head', [3.3, 21.8, 1.0], [5.2, 28.6, 3.0], hairPaint({seed: 9, jag: 5, tooth: 3}), {origin: [3.6, 28.6, 2], rotation: [-4, 0, 12]});
    m.mirror('lock_ear_l', 'head', [3.3, 21.8, 1.0], [5.2, 28.6, 3.0], hairPaint({seed: 10, jag: 5, tooth: 3}), {origin: [3.6, 28.6, 2], rotation: [-4, 0, 12]});
    m.cube('lock_nape', 'head', [2.6, 20.6, 2.8], [4.8, 29.0, 4.9], hairPaint({seed: 11, jag: 6, tooth: 3}), {origin: [3.2, 29, 3.8], rotation: [-8, 0, 8]});
    m.mirror('lock_nape_l', 'head', [2.6, 20.6, 2.8], [4.8, 29.0, 4.9], hairPaint({seed: 12, jag: 6, tooth: 3}), {origin: [3.2, 29, 3.8], rotation: [-8, 0, 8]});
    // touffes dressees sur l'arriere du crane
    m.cube('flare_top', 'head', [0.8, 30.6, 1.2], [3.8, 33.6, 5.0], hairPaint({seed: 13, jagTop: 4}), {origin: [2.2, 30.8, 2.8], rotation: [38, 0, -20]});
    m.mirror('flare_top_l', 'head', [0.8, 30.6, 1.2], [3.8, 33.6, 5.0], hairPaint({seed: 14, jagTop: 4}), {origin: [2.2, 30.8, 2.8], rotation: [38, 0, -20]});
    // longue criniere en meches etagees, en eventail dans le dos (os braid, non anime)
    const locks = [
        // x0, x1, bas, z0, z1, inclinaison arriere, ecart lateral
        [-1.7, 1.7, 12.0, 4.9, 6.8, -5, 0],
        [1.1, 3.9, 13.6, 4.6, 6.5, -4, 6],
        [3.2, 5.4, 16.2, 4.3, 6.0, -3, 13],
    ];
    locks.forEach(([x0, x1, y0, z0, z1, rx, rz], i) => {
        const o = {origin: [(x0 + x1) / 2, 30, (z0 + z1) / 2], rotation: [rx, 0, rz]};
        const paint = hairPaint({sheenAt: .1, seed: 20 + i, jag: 7, tooth: 4});
        m.cube('mane_' + (i + 1), 'braid', [x0, y0, z0], [x1, 30.2, z1], paint, o);
        if (x0 > 0) m.mirror('mane_' + (i + 1) + '_l', 'braid', [x0, y0, z0], [x1, 30.2, z1], hairPaint({sheenAt: .1, seed: 30 + i, jag: 7, tooth: 4}), o);
    });

    // ------------------------------------------------------------------ tunique blanche ample, col en V sur un dessous bleu marine
    const vNeck = (x, y) => Math.abs(x) < 1.6 * Math.max(0, (y - 20.4) / 3.6);
    const tunic = (o = {}) => b => {
        K.base(b, C.tunic, {grad: .12, grain: .025, seed: o.seed || 3});
        if (b.face === 'down') { K.base(b, C.tunicShade); return; }
        if (b.face !== 'up') K.folds(b, o.fold || .03, o.period || 7, o.seed || 3);
        if (o.vneck && b.face === 'north') P.each(b, (c, r, p) => {
            const [x, y] = p;
            if (vNeck(x, y)) b.set(c, r, K.mul(C.navy, 1 + .1 * K.hash(c, r, 5)));
            else if (vNeck(x * .82, y)) b.set(c, r, C.tunicDeep);
        });
        if (o.diag) P.each(b, (c, r, p) => { if (Math.abs((p[1] - 13) * .7 - Math.abs(p[0]) + .5) < .12) b.set(c, r, K.mul(b.get(c, r), .9)); });
    };
    m.cube('chest', 'body', [-4.0, 17.4, -2.1], [4.0, 24, 2.1], tunic({vneck: true, fold: .04}));
    m.cube('collar', 'body', [-3.2, 23.3, -2.3], [3.2, 24.3, 2.3], tunic({vneck: true, seed: 4}), {faces: ['north', 'south', 'east', 'west', 'up']});
    m.cube('shoulders', 'body', [-4.3, 22.4, -2.25], [4.3, 24.1, 2.25], tunic({vneck: true, seed: 5}), {faces: ['north', 'south', 'east', 'west', 'up']});
    m.cube('waist', 'body', [-3.8, 13.6, -2.0], [3.8, 17.6, 2.0], tunic({diag: true, seed: 6}));
    m.cube('hips', 'body', [-3.95, 10.6, -2.1], [3.95, 13.6, 2.1], tunic({seed: 7}));
    // pans de la tunique sous la ceinture, fendus sur les cotes
    const hem = b => { tunic({fold: .05, period: 5, seed: 8})(b); if (b.face !== 'up' && b.face !== 'down') { b.hline(b.h - 1, C.tunicDeep); b.hline(b.h - 2, C.tunicShade); } };
    m.cube('skirt_front', 'body', [-4.1, 9.4, -2.5], [4.1, 12.4, -2.1], hem);
    m.cube('skirt_back', 'body', [-4.1, 9.4, 2.1], [4.1, 12.4, 2.5], hem);
    // ceinture-echarpe violet-gris, boucle doree a trois medaillons, pan noue sur la hanche gauche
    const sash = b => {
        K.base(b, C.sash, {grad: .3, grain: .03});
        if (b.face === 'up' || b.face === 'down') return;
        P.hfolds(b, .09, 3, 1);
        b.hline(0, C.sashLight); b.hline(b.h - 1, C.sashDark);
    };
    m.cube('sash', 'body', [-4.25, 12.3, -2.45], [4.25, 14.4, 2.45], sash);
    const medal = b => {
        K.base(b, C.gold, {grad: .35, grain: .02});
        if (b.face !== 'north') return;
        const cx = (b.w - 1) / 2, cy = (b.h - 1) / 2;
        P.each(b, (c, r) => {
            const d = Math.hypot(c - cx, r - cy), a = Math.atan2(r - cy, c - cx);
            if (d > Math.min(cx, cy) + .3) b.set(c, r, C.goldDark);
            else if (Math.abs(((d * .9 + a * 1.2) % 2.2)) < .6) b.set(c, r, C.goldDark);
            else if (d < 1.2) b.set(c, r, C.goldLight);
        });
    };
    m.cube('buckle', 'body', [-0.95, 12.45, -2.85], [0.95, 14.25, -2.4], medal);
    m.cube('buckle_r', 'body', [0.85, 12.7, -2.75], [2.25, 14.0, -2.4], medal);
    m.mirror('buckle_l', 'body', [0.85, 12.7, -2.75], [2.25, 14.0, -2.4], medal);
    m.cube('sash_knot', 'body', [-3.6, 11.8, -2.8], [-2.1, 13.5, -2.35], sash);
    m.cube('sash_tail', 'body', [-3.7, 6.8, -2.75], [-2.2, 12.2, -2.45], b => { sash(b); if (b.face !== 'up' && b.face !== 'down') P.tatter(b, 3, 6, 3); }, {origin: [-2.9, 12.2, -2.6], rotation: [-4, 0, -9]});
    m.cube('sash_tail_b', 'body', [-2.4, 8.2, -2.7], [-1.2, 12.0, -2.45], b => { sash(b); if (b.face !== 'up' && b.face !== 'down') P.tatter(b, 2, 5, 4); }, {origin: [-1.8, 12.0, -2.6], rotation: [-3, 0, -3]});

    // ------------------------------------------------------------------ bras : manche evasee au coude, avant-bras gaines de bleu marine
    const sleeve = b => { tunic({fold: .03, period: 6, seed: 9})(b); if (b.face !== 'up' && b.face !== 'down') P.shade(b, p => (p[1] < 18.8 ? .93 : 1)); };
    const bell = b => {
        if (b.face === 'down') {
            // ouverture de la manche : bord blanc, interieur dans l'ombre
            K.base(b, K.mul(C.tunicDeep, .55), {grad: 0, grain: .02});
            for (let c = 0; c < b.w; c++) { b.set(c, 0, C.tunicShade); b.set(c, b.h - 1, C.tunicShade); }
            for (let r = 0; r < b.h; r++) { b.set(0, r, C.tunicShade); b.set(b.w - 1, r, C.tunicShade); }
            return;
        }
        tunic({fold: .06, period: 5, seed: 10})(b);
        if (b.face === 'up') return;
        b.hline(b.h - 1, C.tunicDeep); b.hline(b.h - 2, C.tunicShade);
        P.shade(b, (p, c, r) => (r < 3 ? .9 : 1));
    };
    const wrap = b => {
        K.base(b, C.navy, {grad: .2, grain: .03});
        if (b.face === 'up' || b.face === 'down') return;
        P.each(b, (c, r) => { const k = (r + Math.floor(c / 3)) % 5; if (k === 0) b.set(c, r, C.navyDark); else if (k === 1) b.set(c, r, C.navyLight); });
    };
    const hand = b => {
        skin({grad: .18})(b);
        if (b.face === 'down') return;
        // mitaine bleu marine sur le dos de la main, doigts nus
        P.each(b, (c, r, p) => { if (p[1] > 11.3) b.set(c, r, K.mul(C.navy, b.light)); });
        if (b.face === 'north' || b.face === 'south') for (let c = 2; c < b.w - 1; c += 3) b.vline(c, K.mul(C.skin, .88), Math.round(b.h * .6), b.h);
    };
    for (const [arm, side] of [['arm_right', ''], ['arm_left', '_l']]) {
        const add = side ? m.mirror : m.cube;
        add('sleeve' + side, arm, [4.1, 17.8, -2.15], [7.9, 24.1, 2.15], sleeve);
        add('bell' + side, arm, [3.5, 13.3, -3.0], [8.7, 18.4, 3.0], bell);
        add('wrap' + side, arm, [4.55, 11.6, -1.7], [7.65, 15.0, 1.7], wrap);
        add('hand' + side, arm, [4.7, 10.2, -1.55], [7.5, 12.0, 1.55], hand);
    }

    // ------------------------------------------------------------------ jambes : pantalon blanc a mi-mollet, jambieres, pieds nus
    const pants = b => {
        tunic({fold: .035, period: 6, seed: 11})(b);
        if (b.face === 'north') P.shade(b, (p, c) => (Math.abs((c + .5) / b.w - .5) < .06 && p[1] < 10 ? .9 : 1));
    };
    const cuff = b => { tunic({fold: .05, period: 4, seed: 12})(b); if (b.face !== 'up' && b.face !== 'down') { P.hfolds(b, .06, 2); b.hline(b.h - 1, C.tunicDeep); } };
    const legWrap = b => {
        K.base(b, C.navy, {grad: .16, grain: .03, seed: 13});
        if (b.face === 'up' || b.face === 'down') return;
        P.each(b, (c, r) => { const k = (r + Math.floor(c / 3)) % 6; if (k === 0) b.set(c, r, C.navyDark); else if (k === 1) b.set(c, r, C.navyLight); });
    };
    const foot = b => {
        skin({grad: .25})(b);
        if (b.face === 'north') { for (let c = 1; c < b.w - 1; c += 3) b.vline(c, K.mul(C.skin, .86), 1, b.h); b.hline(b.h - 1, C.skinShade); }
        if (b.face === 'up') P.shade(b, p => (p[2] > -1.4 ? .92 : 1));
    };
    const stirrup = b => { K.base(b, C.navy, {grad: .2}); };
    for (const [leg, side] of [['leg_right', ''], ['leg_left', '_l']]) {
        const add = side ? m.mirror : m.cube;
        add('pants' + side, leg, [-0.05, 5.8, -2.25], [3.9, 13, 2.25], pants);
        add('pants_cuff' + side, leg, [-0.1, 5.0, -2.35], [3.95, 6.1, 2.35], cuff);
        add('leg_wrap' + side, leg, [0.25, 0.9, -1.85], [3.6, 5.3, 1.85], legWrap);
        add('foot' + side, leg, [0.3, 0, -3.0], [3.55, 1.0, 1.6], foot);
        add('stirrup' + side, leg, [0.25, 0.3, -1.4], [3.6, 1.15, 0.9], stirrup);
    }

    // ------------------------------------------------------------------ epee dans le dos (os sword) : geometrie d'origine, repeinte
    const bladePaint = edge => b => {
        K.base(b, edge ? C.bladeEdge : C.blade, {grad: .3, grain: .02});
        if (!edge && (b.face === 'north' || b.face === 'south')) { b.vline(Math.floor(b.w / 2), C.bladeSheen); b.vline(Math.floor(b.w / 2) + 1, K.mul(C.bladeSheen, .8)); }
    };
    const S = (name, from, to, paint) => m.cube(name, 'sword', from, to, paint);
    S('blade', [-1.25, 17, 2.55], [1.25, 33, 3.15], bladePaint(false));
    S('blade_edge_r', [1.25, 17, 2.6], [1.5, 32.6, 3.1], bladePaint(true));
    S('blade_edge_l', [-1.5, 17, 2.6], [-1.25, 32.6, 3.1], bladePaint(true));
    S('blade_point', [-0.85, 33, 2.6], [0.85, 34.4, 3.1], bladePaint(false));
    S('guard', [-2.5, 15.7, 2.35], [2.5, 17, 3.35], b => { K.base(b, C.blade, {grad: .3}); if (b.face !== 'up' && b.face !== 'down') { b.hline(0, C.gold); b.hline(b.h - 1, C.goldDark); } });
    S('grip', [-0.55, 12, 2.55], [0.55, 15.7, 3.15], b => { K.base(b, C.grip, {grad: .2}); if (b.face !== 'up' && b.face !== 'down') for (let r = 1; r < b.h; r += 3) b.hline(r, K.mul(C.grip, 1.4)); });
    S('pommel', [-0.85, 11, 2.45], [0.85, 12, 3.25], b => K.base(b, C.gold, {grad: .4}));

    window.LichtBody = m;
    return K.apply(m, 'licht_player.png');
})();
