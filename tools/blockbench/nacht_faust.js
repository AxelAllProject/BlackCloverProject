// Nacht Faust, corps de base (joueur et PNJ). A executer dans Blockbench apres nacht_kit.js,
// sur le projet blockbench/nacht_faust.bbmodel ouvert : les os, leurs pivots et les clips sont gardes.
// Apparence : docs/lore/LORE_nacht_sorts.md, section Apparence.
// Definit aussi window.NachtBody(options), repris par les Unions (nacht_unions.js) :
//   colors : couleurs remplacees, skip : prefixes de noms de cubes a ne pas poser, size/uv : texture.
(function () {
    const K = window.NachtKit, H = K.hex;
    window.NachtColors = () => ({
        skin: H('#ecc6a6'), skinShade: H('#c99b80'), blush: H('#e0a690'), lip: H('#b98275'),
        hair: H('#17181f'), hairSheen: H('#46506a'), hairDeep: H('#0b0b10'),
        jacket: H('#20253a'), jacketLight: H('#323a55'), jacketDark: H('#121524'), seam: H('#0c0e18'),
        trousers: H('#2a2e3c'), button: H('#c9ced8'),
        blue: H('#2f66c0'), blueLight: H('#6aa0ee'), blueDark: H('#1b3d7c'), silver: H('#d2d7e0'),
        cape: H('#8c8f99'), capeLight: H('#b1b4bd'), capeDark: H('#5c5f69'), capeHem: H('#474a54'), capeInside: H('#55586a'),
        boot: H('#d6c6a5'), bootLight: H('#ece1c9'), bootDark: H('#a8967a'), strap: H('#4b3627'), sole: H('#2f241c'),
        leather: H('#5b3e2a'), leatherLight: H('#7b583d'), leatherDark: H('#3c281b'), gold: H('#d4ad4c'),
        eyeWhite: H('#f6f4f2'), iris: H('#9fdcf7'), irisDark: H('#4f9fd6'), pupil: H('#1e3550'), lash: H('#1b1416'),
        brow: H('#2b2224'), cord: H('#3a2a22'),
    });
    window.NachtBody = function (opts = {}) {
    const C = Object.assign(window.NachtColors(), opts.colors || {});
    const m = K.model(opts.size || 256, opts.uv || 128);
    m.C = C;
    const CAPE_TILT = window.NACHT_CAPE_TILT || -1;
    const TAIL_TILT = window.NACHT_TAIL_TILT || -1;
    const outer = b => (b.face === 'east') !== !!b.cube.mirrored;
    const fx = (b, x) => b.cube.mirrored ? b.w - 1 - x : x;

    // ------------------------------------------------------------------ tete
    m.cube('head', 'head', [-3.5, 24, -3.5], [3.5, 31, 3.5], b => {
        K.base(b, C.skin, {grad: .1, grain: .03});
        if (b.face === 'up') { K.hair(b, C.hair, null); return; }
        if (b.face === 'south') { K.hair(b, C.hair, C.hairSheen, {sheenAt: .25}); return; }
        if (b.face === 'east' || b.face === 'west') {
            K.hair(b, C.hair, C.hairSheen, {sheenAt: .25});
            // oreille et machoire visibles sous les cheveux, vers l'avant
            const front = b.face === 'east' ? b.w - 1 : 0, dir = b.face === 'east' ? -1 : 1;
            for (let y = 9; y < b.h; y++) for (let i = 0; i < 4 - (y > 12 ? 1 : 0); i++) b.set(front + dir * i, y, K.mul(C.skin, .95 - .02 * i));
            for (let y = 9; y < 12; y++) { b.set(front + dir * 4, y, K.mul(C.skin, .9)); b.set(front + dir * 5, y, K.mul(C.skin, .84)); }
            b.set(front + dir * 4, 10, C.skinShade);
            return;
        }
        if (b.face !== 'north') return;
        // visage : 14 x 14 texels, ligne 0 = sommet du crane
        for (let y = 0; y < 4; y++) for (let x = 0; x < b.w; x++) b.set(x, y, K.mul(C.hair, 1 - .03 * y));
        b.shadeRect(0, 4, b.w, 1, .9);
        // sourcils fins, un peu releves vers l'exterieur
        for (const [x0, s] of [[1, 1], [9, -1]]) {
            for (let i = 0; i < 4; i++) b.set(x0 + i, 5 + (s > 0 ? (i === 0 ? 1 : 0) : (i === 3 ? 1 : 0)), C.brow);
        }
        // yeux bleu clair
        for (const [x0, inner] of [[1, 4], [9, 9]]) {
            b.hline(6, C.lash, x0, x0 + 4);
            b.rect(x0, 7, 4, 2, C.eyeWhite);
            const ix = inner === 4 ? x0 + 1 : x0 + 1;
            b.set(ix, 7, C.iris); b.set(ix + 1, 7, C.iris);
            b.set(ix, 8, C.irisDark); b.set(ix + 1, 8, C.pupil);
            if (inner === 9) { b.set(ix, 8, C.pupil); b.set(ix + 1, 8, C.irisDark); }
            b.set(ix, 7, K.mix(C.iris, C.eyeWhite, .5));
            b.hline(9, K.mul(C.skin, .9), x0, x0 + 4);
            // forme a quatre demons : iris et pupilles lumineux, repris dans le masque d'emission
            if (opts.eyeGlow) { b.glow(ix, 7, opts.eyeGlow); b.glow(ix + 1, 7, opts.eyeGlow); b.glow(ix, 8, K.mul(opts.eyeGlow, .8)); b.glow(ix + 1, 8, K.mul(opts.eyeGlow, .8)); }
        }
        // nez, joues, bouche
        b.set(7, 9, K.mul(C.skin, .93)); b.set(7, 10, C.skinShade); b.set(6, 10, K.mul(C.skin, .95));
        b.set(2, 10, K.mix(C.skin, C.blush, .45)); b.set(11, 10, K.mix(C.skin, C.blush, .45));
        b.hline(11, C.lip, 6, 8);
        b.shadeRect(0, 12, b.w, 2, .92);
    });
    // chevelure : calotte, nuque, cotes, frange et deux meches qui encadrent le visage
    const hairPaint = (o = {}) => b => {
        K.hair(b, C.hair, b.face === 'up' ? null : C.hairSheen, Object.assign({sheenAt: .3}, o));
        if (o.jag && b.face !== 'up' && b.face !== 'down') K.jag(b, o.jag, o.seed || 4);
    };
    m.cube('hair_top', 'head', [-3.75, 30.5, -3.75], [3.75, 31.6, 3.75], hairPaint({sheenAt: .4}));
    // cheveux tires vers le haut de la nuque : un leger dome qui monte jusqu'a la queue
    m.cube('crown', 'head', [-2.7, 31.5, -2.2], [2.7, 32.1, 3.4], hairPaint({sheenAt: .5}), {faces: ['up', 'north', 'east', 'west', 'south']});
    m.cube('hair_back', 'head', [-3.75, 24.6, 3.0], [3.75, 30.5, 3.75], hairPaint({jag: 2, seed: 8}), {faces: ['south', 'east', 'west', 'down']});
    m.cube('hair_side', 'head', [3.0, 26.8, -3.3], [3.75, 30.5, 3.0], hairPaint({jag: 2, seed: 9}), {faces: ['east', 'north', 'down']});
    m.mirror('hair_side_r', 'head', [3.0, 26.8, -3.3], [3.75, 30.5, 3.0], hairPaint({jag: 2, seed: 10}), {faces: ['west', 'north', 'down']});
    m.cube('fringe', 'head', [-3.75, 29.3, -3.95], [3.75, 30.9, -3.45], b => {
        K.hair(b, C.hair, C.hairSheen, {sheenAt: .2});
        if (b.face === 'north') {
            // frange separee au milieu, pointes vers les tempes
            for (let x = 0; x < b.w; x++) {
                const d = Math.abs(x - b.w / 2 + .5), cut = d < 1.2 ? 3 : d < 2.5 ? 1 : (x % 3 === 1 ? 0 : 1);
                for (let y = b.h - cut; y < b.h; y++) b.clear(x, y);
            }
        }
    });
    m.cube('lock', 'head', [2.6, 25.2, -3.95], [3.75, 29.6, -3.4], hairPaint({jag: 1, seed: 12, sheenAt: .15}));
    m.mirror('lock_r', 'head', [2.6, 25.2, -3.95], [3.75, 29.6, -3.4], hairPaint({jag: 1, seed: 13, sheenAt: .15}));

    // ------------------------------------------------------------------ queue de cheval haute
    m.cube('tie', 'ponytail', [-1.1, 30.2, 3.4], [1.1, 32.3, 5.0], b => {
        K.hair(b, C.hair, C.hairSheen, {sheenAt: .4});
        if (b.face !== 'up') b.hline(b.h - 2, C.blueDark), b.hline(b.h - 3, C.blue);
    });
    m.cube('tail_1', 'ponytail', [-1.45, 27.6, 4.4], [1.45, 32.0, 6.4], hairPaint({sheenAt: .25}), {origin: [0, 31.6, 5], rotation: [TAIL_TILT * 30, 0, 0]});
    m.cube('tail_2', 'ponytail', [-1.2, 23.4, 6.4], [1.2, 28.6, 8.2], hairPaint({sheenAt: .4}), {origin: [0, 28.4, 7.3], rotation: [TAIL_TILT * 14, 0, 0]});
    m.cube('tail_3', 'ponytail', [-0.85, 19.8, 7.4], [0.85, 24.0, 8.8], b => { hairPaint({sheenAt: .45})(b); if (b.face !== 'up') for (let y = b.h - 3; y < b.h; y++) b.shadeRect(0, y, b.w, 1, .8); }, {origin: [0, 23.8, 8.1], rotation: [TAIL_TILT * 5, 0, 0]});

    // ------------------------------------------------------------------ veste a col haut
    m.cube('torso', 'body', [-4, 13, -2], [4, 24, 2], b => {
        K.base(b, C.jacket, {grad: .16});
        if (b.face === 'north') {
            const cx = Math.floor(b.w / 2);
            b.vline(cx, C.seam, 0, b.h); b.vline(cx - 1, K.mul(C.jacket, .82), 0, b.h);
            for (const row of [2, 5, 8, 11]) { b.set(cx + 1, row, C.button); b.set(cx + 1, row + 1, K.mul(C.button, .7)); }
            // cordon des reliques, en V depuis les epaules
            for (let i = 0; i <= 6; i++) { b.set(2 + i, 1 + i, C.cord); b.set(b.w - 3 - i, 1 + i, C.cord); }
            // plis vers la taille
            for (const x of [3, b.w - 4]) b.vline(x, K.mul(C.jacket, .85), 12, b.h - 4);
            b.hline(b.h - 1, K.mul(C.jacket, .7));
        }
        if (b.face === 'south') { b.vline(Math.floor(b.w / 2), K.mul(C.jacket, .8), 4, b.h); }
        if (b.face === 'east' || b.face === 'west') b.vline(Math.floor(b.w / 2), K.mul(C.jacket, .82), 2, b.h);
    });
    m.cube('collar', 'body', [-3.7, 23.0, -3.7], [3.7, 24.8, 3.1], b => {
        K.base(b, C.jacket, {grad: .2});
        if (b.face === 'up') { b.rect(2, 2, b.w - 4, b.h - 4, C.jacketDark); return; }
        b.hline(0, C.jacketLight);
        if (b.face === 'north') {
            const cx = Math.floor(b.w / 2);
            b.vline(cx, C.seam);
            b.set(cx + 1, 1, C.button); b.set(cx + 1, 3, C.button);
        }
    });
    // quatre reliques au bout du cordon
    const relics = [['relic_gold', -1.9, C.gold], ['relic_red', -0.75, H('#b8323a')], ['relic_horn', 0.4, H('#1d1d22')], ['relic_tag', 1.55, H('#79b2df')]];
    for (const [name, x, col] of relics) {
        m.cube(name, 'body', [x, 19.0, -2.45], [x + 0.75, 20.1, -2.0], b => {
            K.base(b, col, {grad: .3, grain: .02});
            if (b.face === 'north') b.set(0, 0, K.mul(col, 1.25));
        });
    }
    // quatre ceintures bleues a la taille, boucles decalees
    [16.15, 15.45, 14.75, 14.05].forEach((y, i) => {
        m.cube('belt_' + (i + 1), 'body', [-4.25, y, -2.25], [4.25, y + 0.45, 2.25], b => {
            K.base(b, C.blue, {grad: .45, grain: .03, ao: .9});
            if (b.face === 'up') return;
            if (b.face === 'north') {
                const x = [4, 9, 5, 10][i];
                b.set(x, 0, C.silver); b.set(x + 1, 0, K.mul(C.silver, .75));
            } else for (let x = 1; x < b.w; x += 3) b.set(x, 0, K.mul(C.blue, 1.2));
        }, {inflate: 0.02});
    });
    // deux ceintures plus bas, en biais, qui portent la sacoche
    m.cube('hip_belt_1', 'body', [-4.35, 12.35, -2.35], [4.35, 12.95, 2.35], b => {
        K.base(b, C.leather, {grad: .4});
        if (b.face === 'north') b.set(3, 0, C.gold);
    }, {origin: [0, 12.6, 0], rotation: [0, 0, 7]});
    m.cube('hip_belt_2', 'body', [-4.35, 11.45, -2.35], [4.35, 12.05, 2.35], b => K.base(b, C.leatherDark, {grad: .4}), {origin: [0, 11.8, 0], rotation: [0, 0, 12]});
    m.mirror('pouch_strap', 'body', [4.25, 10.0, -0.3], [4.7, 12.4, 0.3], b => K.base(b, C.leatherDark));
    m.mirror('pouch', 'body', [4.05, 7.0, -1.5], [5.75, 10.5, 1.5], b => {
        K.base(b, C.leather, {grad: .2});
        if (b.face === 'up') return;
        const flap = Math.round(b.h * .42);
        for (let y = 0; y < flap; y++) for (let x = 0; x < b.w; x++) b.set(x, y, K.mul(b.get(x, y), .82));
        b.hline(flap, C.leatherLight);
        if (outer(b)) { const cx = Math.floor(b.w / 2); b.set(cx, flap, C.gold); b.set(cx - 1, flap, C.gold); b.set(cx, flap + 1, K.mul(C.gold, .7)); }
        for (let y = flap + 2; y < b.h - 1; y += 2) { b.set(1, y, C.leatherLight); b.set(b.w - 2, y, C.leatherLight); }
    });

    // ------------------------------------------------------------------ cape grise a capuche
    const capePaint = (o = {}) => b => {
        if (b.face === 'north' && o.inside) { K.base(b, C.capeInside, {grad: .1}); K.folds(b, .06, 6); return; }
        K.base(b, C.cape, {grad: o.grad || .18});
        if (b.face !== 'up' && b.face !== 'down') K.folds(b, o.fold || .07, o.period || 7, o.seed || 2);
        if (b.face === 'up') return;
        if (o.dye) for (let y = Math.round(b.h * .72); y < b.h; y++) b.shadeRect(0, y, b.w, 1, 1 - .25 * (y - b.h * .72) / (b.h * .28));
        if (o.hem) { b.hline(b.h - 1, C.capeHem); b.hline(b.h - 2, C.capeDark); }
    };
    m.cube('mantle', 'body', [1.0, 21.2, -2.7], [6.3, 24.5, 3.0], capePaint({hem: true, period: 5}));
    m.mirror('mantle_r', 'body', [1.0, 21.2, -2.7], [6.3, 24.5, 3.0], capePaint({hem: true, period: 5, seed: 4}));
    m.cube('mantle_back', 'body', [-1.2, 21.2, 1.3], [1.2, 24.5, 3.0], capePaint({hem: true}), {faces: ['south', 'up', 'down']});
    m.cube('hood', 'body', [-3.6, 21.2, 2.9], [3.6, 25.0, 5.3], b => {
        K.base(b, C.cape, {grad: .25});
        if (b.face === 'up') { b.rect(1, 1, b.w - 2, b.h - 2, C.capeDark); return; }
        // replis de la capuche baissee
        for (let x = 1; x < b.w - 1; x++) {
            const y = Math.round(b.h * .45 + Math.sin(x * .8) * 1.2);
            b.set(x, y, C.capeDark); b.set(x, y - 1, C.capeLight);
        }
    });
    m.cube('cape', 'body', [-6.1, 4.6, 2.7], [6.1, 21.6, 3.6], capePaint({hem: true, inside: true, fold: .15, period: 7, dye: true}), {origin: [0, 21.6, 3.1], rotation: [CAPE_TILT * 7, 0, 0]});

    // ------------------------------------------------------------------ bras
    // Dans Blockbench le personnage regarde vers -Z et sa droite est en +X ; les os sont nommes a l'envers
    // (arm_left est son bras droit, en +X ; l'export Bedrock retourne l'axe X).
    const sleeve = b => {
        K.base(b, C.jacket, {grad: .18});
        if (b.face === 'up' || b.face === 'down') return;
        b.hline(Math.round(b.h * .48), K.mul(C.jacket, .78), 1, b.w - 1);
        b.hline(Math.round(b.h * .48) - 1, C.jacketLight, 1, b.w - 1);
        if (outer(b)) b.vline(Math.floor(b.w / 2), K.mul(C.jacket, .85));
    };
    const cuff = b => {
        K.base(b, C.jacketDark, {grad: .2});
        if (b.face !== 'up' && b.face !== 'down') b.hline(0, C.capeLight), b.hline(b.h - 1, K.mul(C.jacketDark, .7));
    };
    const hand = scar => b => {
        K.base(b, C.skin, {grad: .18, grain: .03});
        if (b.face === 'down') { K.base(b, K.mul(C.skin, .9)); return; }
        if (b.face === 'north' || b.face === 'south') for (let x = 1; x < b.w - 1; x += 2) b.vline(x, K.mul(C.skin, .9), Math.round(b.h * .5), b.h);
        if (scar && b.face !== 'up') b.hline(1, H('#f2d8c8'), 1, b.w - 1);
    };
    m.cube('sleeve', 'arm_left', [4.5, 13.4, -1.9], [8.3, 23.4, 1.9], sleeve);
    m.cube('cuff', 'arm_left', [4.35, 12.5, -2.05], [8.45, 14.0, 2.05], cuff);
    m.cube('hand', 'arm_left', [4.65, 10.8, -1.75], [8.15, 12.6, 1.75], hand(false));
    m.mirror('sleeve_r', 'arm_right', [4.5, 13.4, -1.9], [8.3, 23.4, 1.9], sleeve);
    m.mirror('cuff_r', 'arm_right', [4.35, 12.5, -2.05], [8.45, 14.0, 2.05], cuff);
    m.mirror('hand_r', 'arm_right', [4.65, 10.8, -1.75], [8.15, 12.6, 1.75], hand(true));

    // ------------------------------------------------------------------ jambes et bottes claires a quatre sangles
    const trousers = b => {
        K.base(b, C.trousers, {grad: .12});
        if (b.face === 'north') { b.vline(Math.floor(b.w / 2), K.mul(C.trousers, 1.15), 0, b.h); b.hline(Math.round(b.h * .55), K.mul(C.trousers, .8), 1, b.w - 1); }
    };
    const boot = b => {
        K.base(b, C.boot, {grad: .2, grain: .04});
        if (b.face === 'north') { b.vline(Math.floor(b.w / 2), C.bootLight, 1, b.h - 1); }
        if (b.face === 'up') b.rect(1, 1, b.w - 2, b.h - 2, C.trousers);
        if (b.face !== 'up' && b.face !== 'down') b.hline(b.h - 1, C.bootDark);
    };
    const foot = b => {
        K.base(b, C.boot, {grad: .3, grain: .04});
        if (b.face !== 'up' && b.face !== 'down') { b.hline(0, C.bootLight); b.hline(b.h - 1, C.sole); b.hline(b.h - 2, K.mul(C.sole, 1.4)); }
        if (b.face === 'down') K.base(b, C.sole, {grad: 0});
    };
    const bootTop = b => { K.base(b, C.bootLight, {grad: .3}); if (b.face === 'up') b.rect(1, 1, b.w - 2, b.h - 2, K.mul(C.bootDark, .8)); else b.hline(b.h - 1, C.bootDark); };
    const strap = b => {
        K.base(b, C.strap, {grad: .5, grain: .03});
        if (b.face === 'up' || b.face === 'down') return;
        b.hline(0, K.mul(C.strap, 1.35));
        if (outer(b)) { const x = b.face === 'east' ? 1 : b.w - 4; b.rect(x, 0, 3, b.h, C.silver); b.set(x + 1, b.h - 1, K.mul(C.silver, .6)); }
    };
    for (const [leg, side] of [['leg_left', ''], ['leg_right', '_r']]) {
        const add = side ? m.mirror : m.cube;
        add('trousers' + side, leg, [0.05, 7.0, -1.9], [3.85, 13.0, 1.9], trousers);
        add('boot' + side, leg, [0.0, 1.4, -2.05], [3.9, 7.3, 1.95], boot);
        add('boot_top' + side, leg, [-0.2, 7.0, -2.25], [4.1, 8.0, 2.15], bootTop);
        add('foot' + side, leg, [-0.05, 0, -2.95], [3.95, 1.6, 2.0], foot);
        [2.1, 3.35, 4.6, 5.85].forEach((y, i) => add('strap_' + (i + 1) + side, leg, [-0.1, y, -2.15], [4.0, y + 0.4, 2.05], strap,
            {origin: [1.95, y + 0.2, 0], rotation: [0, 0, i % 2 ? -7 : 7]}));
    }

    const skip = opts.skip || [];
    m.cubes = m.cubes.filter(c => !skip.some(p => c.name === p || (p.endsWith('*') && c.name.startsWith(p.slice(0, -1)))));
    return m;
    };
    if (window.NACHT_LIBRARY_ONLY) return 'library';
    return K.apply(window.NachtBody(), 'nacht_faust.png');
})();
