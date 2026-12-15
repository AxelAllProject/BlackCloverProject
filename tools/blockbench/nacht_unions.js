// Unions de Nacht (docs/lore/LORE_nacht_sorts.md, tableau des Unite) et forme a quatre demons.
// A executer dans Blockbench apres nacht_kit.js et nacht_faust.js (avec window.NACHT_LIBRARY_ONLY = true),
// sur le projet blockbench/nacht_unite_<demon>.bbmodel ouvert : window.NachtUnion('canis') remplace ses cubes et
// sa texture, et garde ses os (aura, queue, ailes, boucliers, epee, cape) et ses clips.
// Rappel : dans Blockbench le personnage regarde vers -Z, sa droite est en +X ; les os *_left sont en +X.
(function () {
    const K = window.NachtKit, H = K.hex;
    const S = {
        sh0: H('#0e0e15'), sh1: H('#1a1b27'), sh2: H('#262839'), sh3: H('#383c55'), sh4: H('#4e5574'),
        rim: H('#8fa6c8'), rimDark: H('#55678a'), glow: H('#cfe6ff'), bone: H('#ddd6c6'), boneDark: H('#a59c88'),
        steel: H('#9aa3b5'), red: H('#a3283a'), redDark: H('#5e1420'), gold: H('#d9b45a'),
        stone: H('#555a6c'), stoneLight: H('#6c7288'), stoneDark: H('#383b4b'), mortar: H('#232533'),
        felis: H('#3f5a7e'), felisLight: H('#7d9cc4'), felisDark: H('#26364d'),
        feather: H('#1d1e2b'), featherLight: H('#454a66'),
    };
    // Habits de Nacht passes a l'ombre : memes volumes, couleurs de la magie d'ombre.
    const SHADOW_CLOTHES = {
        jacket: H('#202232'), jacketLight: H('#363a52'), jacketDark: H('#13141d'), seam: H('#0a0a10'),
        trousers: H('#1b1c28'), button: S.rim,
        blue: H('#33466c'), blueLight: S.rim, blueDark: H('#222e47'), silver: S.rim,
        boot: H('#2a2d3f'), bootLight: H('#3f4460'), bootDark: H('#191a25'), strap: H('#101118'), sole: H('#0a0a10'),
        leather: H('#2a2533'), leatherLight: H('#4a4458'), leatherDark: H('#1a1720'), cord: H('#101118'),
    };
    const outer = b => (b.face === 'east') !== !!b.cube.mirrored;
    const side = b => b.face !== 'up' && b.face !== 'down';

    // ------------------------------------------------------------------ matieres
    /** Ombre solide : bord superieur eclaire par la magie, grain fin. */
    const shade = (col, o = {}) => b => {
        K.base(b, col, Object.assign({grad: .2, grain: .04}, o));
        if (side(b) && o.rim !== false) for (let x = 0; x < b.w; x++) b.set(x, 0, K.mix(b.get(x, 0), S.rim, o.rimAmount || .35));
        if (o.glowEdge && side(b)) for (let x = 0; x < b.w; x++) b.glow(x, 0, K.mix(S.rim, S.glow, .3));
    };
    /** Fourrure : meches verticales aux pointes claires, bas dentele. */
    const fur = (col, o = {}) => b => {
        K.base(b, col, {grad: .25, grain: .06, ao: .92, seed: o.seed || 21});
        if (!side(b)) return;
        for (let x = 0; x < b.w; x++) {
            const k = .85 + .3 * K.hash(x, 1, o.seed || 21);
            for (let y = 0; y < b.h; y++) b.set(x, y, K.mul(b.get(x, y), k));
            const tip = b.h - 1 - Math.floor(K.hash(x, 2, o.seed || 21) * (o.jag || 2));
            b.set(x, tip, K.mix(b.get(x, tip), S.rim, .45));
            if (K.hash(x, 7, o.seed || 21) > .55) b.set(x, Math.floor(b.h * K.hash(x, 8, 3)), K.mix(b.get(x, 0), S.rim, .25));
        }
        if (o.jag) K.jag(b, o.jag, o.seed || 21);
    };
    /** Pierre de tour : briques decalees, joints sombres, teinte par brique. */
    const stone = (o = {}) => b => {
        K.base(b, S.stone, {grad: .18, grain: .07, seed: o.seed || 31});
        const bh = o.brick || 4, bw = 7;
        for (let y = 0; y < b.h; y++) {
            const row = Math.floor(y / bh), shift = row % 2 ? Math.floor(bw / 2) : 0;
            for (let x = 0; x < b.w; x++) {
                const col = Math.floor((x + shift) / bw), t = K.hash(col, row, o.seed || 31);
                b.set(x, y, K.mul(b.get(x, y), .88 + .24 * t));
                if (y % bh === 0 || (x + shift) % bw === 0) b.set(x, y, K.mix(b.get(x, y), S.mortar, .75));
                else if (y % bh === 1) b.set(x, y, K.mix(b.get(x, y), S.stoneLight, .25));
            }
        }
    };
    /** Plume : rachis central, barbes en biais, pointe claire, bas dentele. */
    const feather = (o = {}) => b => {
        K.base(b, S.feather, {grad: .3, grain: .05, seed: o.seed || 41});
        if (!side(b)) return;
        const cx = Math.floor(b.w / 2);
        for (let y = 0; y < b.h; y++) {
            b.set(cx, y, K.mix(b.get(cx, y), S.featherLight, .6));
            for (let x = 0; x < b.w; x++) if ((x + y) % 3 === 0 && x !== cx) b.set(x, y, K.mul(b.get(x, y), .85));
        }
        for (let x = 0; x < b.w; x++) b.set(x, b.h - 1, K.mix(b.get(x, b.h - 1), S.rim, .4));
        for (let y = 0; y < b.h; y++) { b.set(0, y, K.mix(b.get(0, y), S.featherLight, .5)); b.set(b.w - 1, y, K.mul(b.get(b.w - 1, y), .7)); }
        if (o.jag !== 0) K.jag(b, o.jag || 2, o.seed || 41);
    };
    /** Plaque d'armure : biseau clair en haut, sombre en bas, lignes lumineuses en option. */
    const plate = (col, o = {}) => b => {
        K.base(b, col, {grad: .25, grain: .03, seed: o.seed || 51});
        if (!side(b)) return;
        b.hline(0, K.mix(col, S.rim, .55)); b.hline(1, K.mix(col, S.rim, .2));
        b.hline(b.h - 1, K.mul(col, .6));
        if (o.seams) for (const f of o.seams) {
            const y = Math.round(b.h * f);
            for (let x = 1; x < b.w - 1; x++) (o.glow ? b.glow : b.set)(x, y, o.glow ? K.mix(S.rim, S.glow, .4) : S.rimDark);
        }
    };
    /** Panneau d'aile : rangees de plumes en ecailles, bord d'attaque eclaire. */
    const wingPanel = (o = {}) => b => {
        K.base(b, S.feather, {grad: .15, grain: .04, seed: o.seed || 61});
        if (!side(b)) return;
        const rowH = 5, fw = 4;
        for (let y = 0; y < b.h; y++) {
            const row = Math.floor(y / rowH), shift = row % 2 ? 2 : 0;
            for (let x = 0; x < b.w; x++) {
                const fx = (x + shift) % fw, fy = y % rowH;
                let k = 1 - .05 * fy;
                if (fy === 0) k = 1.35;
                if (fx === 0) k *= .78;
                if (fy === rowH - 1 && (fx === 1 || fx === 2)) k *= .7;
                b.set(x, y, K.mul(b.get(x, y), k));
            }
        }
        b.hline(0, K.mix(S.featherLight, S.rim, .5));
        if (o.jag) K.jag(b, o.jag, o.seed || 61);
    };
    const claws = (m, bone, mirror, n = 3, len = 1.3) => {
        for (let i = 0; i < n; i++) {
            const x0 = 4.9 + i * 1.15, from = [x0, 10.8 - len, -2.0], to = [x0 + .6, 10.9, -1.3];
            (mirror ? m.mirror : m.cube)('claw_' + (i + 1) + (mirror ? '_r' : ''), bone, from, to, b => {
                K.base(b, S.bone, {grad: .5, grain: .02});
                if (side(b)) b.hline(b.h - 1, S.boneDark);
            }, {origin: [x0 + .3, 10.8, -1.6], rotation: [-14, 0, 0]});
        }
    };
    /** Volutes d'ombre autour des pieds (os aura) : socle sombre, pointe aux reflets de la magie. */
    const aura = (m, list, glow) => {
        list.forEach(([pos, size], i) => {
            const tip = i % 2 === 1;
            m.cube('wisp_' + (i + 1), 'aura', pos, [pos[0] + size[0], pos[1] + size[1], pos[2] + size[2]], b => {
                K.base(b, tip ? S.sh3 : S.sh1, {grad: .4, grain: .05, seed: 60 + i});
                if (side(b) && tip) for (let y = 0; y < Math.min(2, b.h); y++) for (let x = 0; x < b.w; x++) (glow ? b.glow : b.set)(x, y, K.mix(S.rim, S.glow, .2 * (1 - y)));
            });
        });
    };
    const pairs = flat => { const out = []; for (let i = 0; i < flat.length; i += 2) out.push([flat[i], flat[i + 1]]); return out; };
    // Positions des volutes reprises des anciens modeles (meme rayon, memes clips).
    const AURA = {
        canis: pairs([[5.5, 0, -0.4], [1.4, 1.5, 1.4], [5.82, 1.3, -0.08], [0.76, 1.6, 0.76], [3.7, 0, 3.9], [1.4, 2.2, 1.4], [4.02, 2, 4.22], [0.76, 1.6, 0.76], [-1, 0, 5.7], [1.4, 2.9, 1.4], [-0.68, 2.7, 6.02], [0.76, 1.6, 0.76], [-5.3, 0, 3.7], [1.4, 3.6, 1.4], [-4.98, 3.4, 4.02], [0.76, 1.6, 0.76], [-6.9, 0, -1], [1.4, 1.5, 1.4], [-6.58, 1.3, -0.68], [0.76, 1.6, 0.76], [-4.9, 0, -5.3], [1.4, 2.2, 1.4], [-4.58, 2, -4.98], [0.76, 1.6, 0.76], [-0.3, 0, -6.9], [1.4, 2.9, 1.4], [0.02, 2.7, -6.58], [0.76, 1.6, 0.76], [3.9, 0, -4.9], [1.4, 3.6, 1.4], [4.22, 3.4, -4.58], [0.76, 1.6, 0.76]]),
        equus: pairs([[8.6, 0, -0.5], [1.6, 1.6, 1.6], [8.98, 1.4, -0.12], [0.84, 1.7, 0.84], [6, 0, 5.6], [1.6, 4, 1.6], [6.38, 3.8, 5.98], [0.84, 1.7, 0.84], [-1.1, 0, 8.2], [1.6, 3.2, 1.6], [-0.72, 3, 8.58], [0.84, 1.7, 0.84], [-7.6, 0, 5.4], [1.6, 2.4, 1.6], [-7.22, 2.2, 5.78], [0.84, 1.7, 0.84], [-10.2, 0, -1.2], [1.6, 1.6, 1.6], [-9.82, 1.4, -0.82], [0.84, 1.7, 0.84], [-7.4, 0, -7.4], [1.6, 4, 1.6], [-7.02, 3.8, -7.02], [0.84, 1.7, 0.84], [-0.4, 0, -9.6], [1.6, 3.2, 1.6], [-0.02, 3, -9.22], [0.84, 1.7, 0.84], [6, 0, -7], [1.6, 2.4, 1.6], [6.38, 2.2, -6.62], [0.84, 1.7, 0.84]]),
        felis: pairs([[5.65, 0, -0.55], [1.5, 1.6, 1.5], [6, 1.4, -0.2], [0.8, 1.7, 0.8], [3.85, 0, 4.05], [1.5, 2.3, 1.5], [4.2, 2.1, 4.4], [0.8, 1.7, 0.8], [-1.05, 0, 5.85], [1.5, 3, 1.5], [-0.7, 2.8, 6.2], [0.8, 1.7, 0.8], [-5.55, 0, 3.85], [1.5, 3.7, 1.5], [-5.2, 3.5, 4.2], [0.8, 1.7, 0.8], [-7.15, 0, -1.05], [1.5, 1.6, 1.5], [-6.8, 1.4, -0.7], [0.8, 1.7, 0.8], [-5.15, 0, -5.55], [1.5, 2.3, 1.5], [-4.8, 2.1, -5.2], [0.8, 1.7, 0.8], [-0.35, 0, -7.15], [1.5, 3, 1.5], [0, 2.8, -6.8], [0.8, 1.7, 0.8], [4.05, 0, -5.15], [1.5, 3.7, 1.5], [4.4, 3.5, -4.8], [0.8, 1.7, 0.8]]),
        gallus: pairs([[10.6, 0, -0.4], [1.6, 1.5, 1.6], [10.98, 1.3, -0.02], [0.84, 1.6, 0.84], [7.4, 0, 7], [1.6, 3.9, 1.6], [7.78, 3.7, 7.38], [0.84, 1.6, 0.84], [-1.2, 0, 10.2], [1.6, 3.1, 1.6], [-0.82, 2.9, 10.58], [0.84, 1.6, 0.84], [-9, 0, 6.8], [1.6, 2.3, 1.6], [-8.62, 2.1, 7.18], [0.84, 1.6, 0.84], [-12.2, 0, -1.3], [1.6, 1.5, 1.6], [-11.82, 1.3, -0.92], [0.84, 1.6, 0.84], [-8.8, 0, -8.8], [1.6, 3.9, 1.6], [-8.42, 3.7, -8.42], [0.84, 1.6, 0.84], [-0.3, 0, -11.6], [1.6, 3.1, 1.6], [0.08, 2.9, -11.22], [0.84, 1.6, 0.84], [7.4, 0, -8.4], [1.6, 2.3, 1.6], [7.78, 2.1, -8.02], [0.84, 1.6, 0.84]]),
    };
    AURA.four = AURA.canis;

    let TEX = [256, 128];
    const base = (skip, extra = {}) => window.NachtBody(Object.assign({colors: SHADOW_CLOTHES, skip, size: TEX[0], uv: TEX[1]}, extra));
    const LOOSE = ['mantle*', 'hood', 'cape', 'pouch*', 'hip_belt*'];
    const PONYTAIL = ['tie', 'tail_1', 'tail_2', 'tail_3'];

    // ------------------------------------------------------------------ Canis (Gimodelo)
    // Fourrure, collier clouté à chaîne brisée, chapeau à oreilles, gants griffus ; queue de chien.
    function canis() {
        const m = base([...LOOSE, ...PONYTAIL, 'hair_top', 'crown', 'fringe', 'collar', 'hand', 'hand_r', 'strap_*', 'boot_top*']);
        m.cube('hat', 'head', [-3.95, 29.8, -3.95], [3.95, 32.3, 3.95], shade(S.sh1, {rimAmount: .25}));
        m.cube('hat_brim', 'head', [-4.6, 29.5, -5.0], [4.6, 30.1, 4.6], b => {
            shade(S.sh2)(b);
            if (b.face === 'up') for (let x = 0; x < b.w; x++) b.set(x, 1, K.mix(b.get(x, 1), S.rim, .3));
        });
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, sfx = mir ? '_r' : '';
            add('dog_ear' + sfx, 'head', [1.0, 31.8, -1.3], [3.8, 33.9, 0.5], b => {
                shade(S.sh1, {rimAmount: .3})(b);
                if (b.face === 'north') b.rect(2, 1, b.w - 4, b.h - 1, K.mix(S.sh3, S.redDark, .35));
            }, {origin: [2.4, 31.8, -0.4], rotation: [0, 0, -24]});
            add('dog_ear_mid' + sfx, 'head', [1.6, 33.8, -1.0], [3.3, 35.0, 0.3], b => { shade(S.sh1, {rimAmount: .3})(b); if (b.face === 'north') b.rect(1, 0, b.w - 2, b.h - 1, K.mix(S.sh3, S.redDark, .35)); }, {origin: [2.4, 31.8, -0.4], rotation: [0, 0, -24]});
            add('dog_ear_tip' + sfx, 'head', [2.1, 34.9, -0.7], [2.9, 35.8, 0.1], shade(S.sh1, {rimAmount: .5}), {origin: [2.4, 31.8, -0.4], rotation: [0, 0, -24]});
        }
        m.cube('dog_collar', 'body', [-3.95, 23.0, -3.95], [3.95, 24.5, 3.35], b => {
            K.base(b, S.sh0, {grad: .3});
            if (!side(b)) return;
            b.hline(0, S.sh3);
            for (let x = 1; x < b.w - 1; x += 3) { b.set(x, 1, S.steel); b.set(x, 2, K.mul(S.steel, .7)); }
        });
        [[21.9, 0], [20.75, 1], [19.7, 2]].forEach(([y, i]) => m.cube('chain_' + (i + 1), 'body', [-0.45 + (i === 2 ? .2 : 0), y, -4.3], [0.45 + (i === 2 ? .2 : 0), y + 1.0, -3.9], b => {
            K.base(b, S.steel, {grad: .5});
            if (b.face === 'north') b.rect(1, 1, b.w - 2, b.h - 2, S.sh0);
        }, {rotation: [0, i === 1 ? 45 : 0, i === 2 ? 18 : 0], origin: [0, y + .5, -4.1]}));
        m.cube('fur_mantle', 'body', [-6.6, 19.4, -3.2], [6.6, 24.8, 3.8], fur(S.sh4, {jag: 4, seed: 25}));
        m.cube('fur_ruff', 'body', [-4.4, 24.3, -3.0], [4.4, 25.4, 3.4], fur(S.sh4, {seed: 19}), {faces: ['north', 'east', 'west', 'south', 'up']});
        m.cube('fur_cape', 'body', [-5.9, 4.4, 2.8], [5.9, 20.6, 3.8], fur(S.sh3, {jag: 4, seed: 26}), {origin: [0, 20.6, 3.3], rotation: [-6, 0, 0]});
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, bone = mir ? 'arm_right' : 'arm_left', sfx = mir ? '_r' : '';
            add('glove' + sfx, bone, [4.6, 10.7, -1.8], [8.2, 12.7, 1.8], shade(S.sh1));
            claws(m, bone, mir, 3, 1.4);
            const leg = mir ? 'leg_right' : 'leg_left';
            add('fur_cuff' + sfx, leg, [-0.25, 6.6, -2.3], [4.15, 8.2, 2.2], fur(S.sh4, {jag: 2, seed: 27}));
        }
        m.cube('dog_tail_1', 'tail', [-0.9, 9.2, 3.0], [0.9, 12.4, 4.6], fur(S.sh2, {seed: 28}), {origin: [0, 12, 3.4], rotation: [-30, 0, 0]});
        m.cube('dog_tail_2', 'tail', [-1.2, 6.4, 4.1], [1.2, 9.8, 6.3], fur(S.sh1, {seed: 29}), {origin: [0, 9.6, 5.0], rotation: [-38, 0, 0]});
        m.cube('dog_tail_3', 'tail', [-1.0, 3.8, 5.6], [1.0, 6.8, 7.6], fur(S.sh1, {jag: 2, seed: 30}), {origin: [0, 6.6, 6.4], rotation: [-46, 0, 0]});
        aura(m, AURA.canis);
        return m;
    }

    // ------------------------------------------------------------------ Equus (Slotos)
    // Armure en tour de chateau : heaume ferme a creneaux, deux grands boucliers flottants (os racine).
    function equus() {
        const m = base([...LOOSE, 'head', 'hair_*', 'crown', 'fringe', 'lock*', 'collar', 'relic_*', 'belt_*', 'strap_*', 'hand', 'hand_r']);
        m.cube('helm', 'head', [-3.9, 23.9, -3.9], [3.9, 31.5, 3.9], b => {
            stone({seed: 32})(b);
            if (b.face === 'north') {
                const y = Math.round(b.h * .42);
                b.rect(2, y, b.w - 4, 2, S.sh0);
                for (let x = 3; x < b.w - 3; x++) b.set(x, y, K.mix(S.rim, S.glow, .3));
                b.vline(Math.floor(b.w / 2), S.mortar, y + 2, b.h);
            }
        });
        [[-3.9, -3.9], [1.9, -3.9], [-3.9, 1.9], [1.9, 1.9]].forEach(([x, z], i) => m.cube('merlon_' + (i + 1), 'head', [x, 31.5, z], [x + 2.0, 33.0, z + 2.0], stone({brick: 3, seed: 33 + i})));
        m.cube('gorget', 'body', [-4.1, 22.8, -3.4], [4.1, 24.4, 3.4], plate(S.stoneDark));
        m.cube('cuirass', 'body', [-4.6, 13.6, -2.7], [4.6, 23.6, 2.7], b => {
            plate(S.sh2, {seams: [.55]})(b);
            if (b.face === 'north') {
                // porte de chateau en relief : arche et herse
                const cx = Math.floor(b.w / 2);
                b.rect(cx - 3, 5, 6, 8, S.stoneDark); b.rect(cx - 2, 4, 4, 1, S.stoneDark);
                for (let x = cx - 2; x < cx + 2; x += 1) for (let y = 6; y < 13; y++) b.set(x, y, (x + y) % 2 ? S.sh0 : K.mix(S.sh0, S.rim, .25));
                b.hline(3, K.mix(S.stoneLight, S.rim, .3), cx - 2, cx + 2);
            }
        });
        m.cube('battle_belt', 'body', [-4.8, 12.4, -2.9], [4.8, 13.9, 2.9], plate(S.stoneDark));
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, arm = mir ? 'arm_right' : 'arm_left', leg = mir ? 'leg_right' : 'leg_left', sfx = mir ? '_r' : '';
            add('tower' + sfx, arm, [4.0, 19.8, -2.7], [9.2, 24.4, 2.7], stone({seed: 35}));
            add('tower_merlon' + sfx, arm, [7.2, 24.4, -2.7], [9.2, 25.6, -0.7], stone({brick: 3, seed: 36}));
            add('tower_merlon_b' + sfx, arm, [7.2, 24.4, 0.7], [9.2, 25.6, 2.7], stone({brick: 3, seed: 37}));
            add('vambrace' + sfx, arm, [4.3, 12.3, -2.15], [8.5, 17.4, 2.15], plate(S.stoneDark, {seams: [.5]}));
            add('gauntlet' + sfx, arm, [4.55, 10.6, -1.85], [8.25, 12.6, 1.85], plate(S.sh2));
            add('tasset' + sfx, leg, [-0.25, 8.4, -2.4], [4.15, 13.2, 2.3], plate(S.sh3, {seams: [.5]}));
            add('greave' + sfx, leg, [-0.2, 1.4, -2.35], [4.1, 7.6, 2.15], plate(S.sh3, {seams: [.35, .7]}));
            // grand bouclier-tour, flottant de son cote
            add('tower_shield' + sfx, 'root', [10.2, 7.0, -3.6], [14.2, 24.6, 3.6], b => {
                stone({seed: 40 + (mir ? 1 : 0)})(b);
                if (side(b)) { b.shadeRect(0, 0, b.w, b.h, 1.18); for (let i = 0; i < 2; i++) { b.vline(i, S.sh1); b.vline(b.w - 1 - i, S.sh1); b.hline(b.h - 1 - i, S.sh1); } }
                if (outer(b)) {
                    const cx = Math.floor(b.w / 2), y0 = Math.round(b.h * .3);
                    b.rect(cx - 2, y0, 5, 8, S.sh0);
                    b.rect(cx - 1, y0 + 1, 3, 2, K.mix(S.sh0, S.rim, .5));
                    b.rect(cx, y0 + 3, 1, 4, K.mix(S.sh0, S.rim, .35));
                }
            });
            add('shield_boss' + sfx, 'root', [14.2, 13.6, -1.6], [15.1, 18.4, 1.6], plate(S.sh2, {seams: [.5]}));
            add('shield_merlon' + sfx, 'root', [10.2, 24.6, -3.6], [11.6, 26.2, -1.0], stone({brick: 3, seed: 42}));
            add('shield_merlon_b' + sfx, 'root', [10.2, 24.6, 1.0], [11.6, 26.2, 3.6], stone({brick: 3, seed: 43}));
            add('shield_merlon_c' + sfx, 'root', [12.8, 24.6, -1.3], [14.2, 26.2, 1.3], stone({brick: 3, seed: 44}));
        }
        aura(m, AURA.equus);
        return m;
    }

    // ------------------------------------------------------------------ Felis (Plumede)
    // Ninja : capuche a oreilles de chat, echarpe sur la bouche, bandes aux bras, griffes ; queue de chat.
    function felis() {
        const m = base([...LOOSE, 'hair_top', 'crown', 'fringe', 'hair_side*', 'lock*', 'collar', 'hand', 'hand_r', 'strap_*', 'boot_top*'],
            {colors: Object.assign({}, SHADOW_CLOTHES, {blue: S.felis, blueLight: S.felisLight, blueDark: S.felisDark})});
        m.cube('cowl', 'head', [-3.85, 24.3, -3.85], [3.85, 31.7, 3.85], b => {
            shade(S.sh1, {rimAmount: .2})(b);
            if (b.face === 'north') {
                // ouverture du visage : on y voit les yeux
                for (let y = 4; y < 10; y++) for (let x = 2; x < b.w - 2; x++) b.clear(x, y);
                b.hline(3, S.sh0, 2, b.w - 2);
            }
        });
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, sfx = mir ? '_r' : '';
            const tilt = {origin: [2.5, 31.6, -0.4], rotation: [0, 0, -12]};
            add('cat_ear' + sfx, 'head', [0.9, 31.5, -1.4], [3.9, 32.9, 0.4], b => {
                shade(S.sh1)(b);
                if (b.face === 'north') b.rect(2, 1, b.w - 4, b.h - 1, S.felisDark);
            }, tilt);
            add('cat_ear_mid' + sfx, 'head', [1.5, 32.8, -1.2], [3.5, 33.9, 0.2], b => { shade(S.sh1)(b); if (b.face === 'north') b.rect(1, 0, b.w - 2, b.h, S.felisDark); }, tilt);
            add('cat_ear_tip' + sfx, 'head', [2.3, 33.8, -1.0], [3.3, 34.8, 0.0], shade(S.sh1), tilt);
        }
        m.cube('mask', 'head', [-3.95, 24.1, -4.0], [3.95, 26.6, -3.5], b => {
            K.base(b, S.felis, {grad: .3});
            if (b.face === 'north') { b.hline(0, S.felisLight); for (let x = 2; x < b.w; x += 4) b.vline(x, S.felisDark, 1, b.h); }
        });
        m.cube('scarf', 'body', [-4.1, 22.5, -4.1], [4.1, 24.6, 3.8], b => {
            K.base(b, S.felis, {grad: .35});
            if (side(b)) { b.hline(0, S.felisLight); for (let x = 1; x < b.w; x += 5) b.vline(x, S.felisDark, 1, b.h); }
        });
        m.cube('scarf_tail', 'body', [0.4, 13.5, 3.6], [2.0, 22.8, 4.2], b => { K.base(b, S.felis, {grad: .3}); if (side(b)) K.jag(b, 2, 45); }, {origin: [1.2, 22.8, 3.9], rotation: [-14, 0, -6]});
        m.cube('scarf_tail_b', 'body', [-2.2, 15.0, 3.7], [-0.6, 22.6, 4.3], b => { K.base(b, K.mul(S.felis, .85), {grad: .3}); if (side(b)) K.jag(b, 2, 46); }, {origin: [-1.4, 22.6, 4.0], rotation: [-20, 0, 8]});
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, arm = mir ? 'arm_right' : 'arm_left', leg = mir ? 'leg_right' : 'leg_left', sfx = mir ? '_r' : '';
            add('wrap' + sfx, arm, [4.4, 12.8, -2.0], [8.4, 18.6, 2.0], b => {
                K.base(b, S.felisDark, {grad: .2});
                if (side(b)) for (let y = 0; y < b.h; y++) for (let x = 0; x < b.w; x++) if ((x + y * 2) % 6 < 2) b.set(x, y, S.felis);
            });
            add('glove' + sfx, arm, [4.6, 10.7, -1.8], [8.2, 12.8, 1.8], shade(S.sh1));
            claws(m, arm, mir, 3, 1.8);
            add('leg_wrap' + sfx, leg, [-0.15, 1.4, -2.2], [4.05, 6.8, 2.1], b => {
                K.base(b, S.felisDark, {grad: .2});
                if (side(b)) for (let y = 0; y < b.h; y++) for (let x = 0; x < b.w; x++) if ((x + y * 2) % 6 < 2) b.set(x, y, S.felis);
            });
        }
        // queue de chat en escalier continu, bout releve
        [[[-0.8, 10.4, 3.0], [0.8, 12.8, 4.4]], [[-0.75, 8.8, 4.0], [0.75, 11.0, 5.6]], [[-0.7, 7.4, 5.2], [0.7, 9.4, 6.8]],
            [[-0.65, 6.6, 6.4], [0.65, 8.2, 8.0]], [[-0.6, 7.6, 7.6], [0.6, 10.0, 8.8]]]
            .forEach(([a, b2], i) => m.cube('cat_tail_' + (i + 1), 'tail', a, b2, b => {
                shade(S.sh1, {seed: 70 + i})(b);
                if (i === 4 && side(b)) b.rect(0, 0, b.w, Math.ceil(b.h / 2), S.felis);
            }));
        aura(m, AURA.felis);
        [[7.1, 9.5, 0.7], [-7.7, 12.4, -2.1], [1.9, 15.2, 6.9], [-3.5, 7.2, -7.7]].forEach((p, i) =>
            m.cube('spark_' + (i + 1), 'aura', p, [p[0] + 1, p[1] + 1.4, p[2] + 1], b => K.base(b, S.felisLight, {grad: .4})));
        return m;
    }

    // ------------------------------------------------------------------ Gallus (Walgner)
    // Oiseau : masque a bec, haut-de-forme a plume, deux grandes ailes, longue queue.
    function gallus() {
        const m = base([...LOOSE, ...PONYTAIL, 'hair_top', 'crown', 'fringe', 'collar', 'hand', 'hand_r', 'strap_*', 'boot_top*']);
        m.cube('top_brim', 'head', [-4.9, 30.6, -4.9], [4.9, 31.2, 4.9], shade(S.sh1));
        m.cube('top_hat', 'head', [-3.2, 31.2, -3.2], [3.2, 36.6, 3.2], b => {
            shade(S.sh1, {rimAmount: .2})(b);
            if (side(b)) { const y = b.h - 3; b.rect(0, y - 1, b.w, 2, S.red); b.hline(y - 2, K.mix(S.red, S.rim, .3)); }
        });
        m.cube('hat_plume', 'head', [2.5, 33.0, -0.8], [3.3, 39.0, 1.8], feather({seed: 47, jag: 0}), {origin: [2.9, 33, 0.5], rotation: [0, 0, -16]});
        m.cube('bird_mask', 'head', [-3.8, 26.3, -4.05], [3.8, 29.0, -3.5], b => {
            K.base(b, S.sh1, {grad: .2});
            if (b.face === 'north') {
                b.hline(0, K.mix(S.sh1, S.rim, .4));
                for (const x0 of [1, b.w - 5]) { b.rect(x0, 2, 4, 2, S.gold); b.set(x0 + 1, 2, H('#fff1b0')); b.set(x0 + (x0 < 5 ? 3 : 0), 3, S.sh0); b.set(x0 + (x0 < 5 ? 2 : 1), 3, S.sh0); }
            }
        });
        m.cube('beak', 'head', [-0.75, 25.4, -5.4], [0.75, 26.8, -3.9], b => { K.base(b, S.sh2, {grad: .4}); if (side(b)) b.hline(0, K.mix(S.sh2, S.rim, .5)); },
            {origin: [0, 27, -4], rotation: [12, 0, 0]});
        m.cube('ruff', 'body', [-4.5, 21.8, -3.3], [4.5, 24.6, 3.6], feather({seed: 48, jag: 3}));
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, arm = mir ? 'arm_right' : 'arm_left', wing = mir ? 'wing_right' : 'wing_left', sfx = mir ? '_r' : '';
            add('glove' + sfx, arm, [4.6, 10.7, -1.8], [8.2, 12.7, 1.8], shade(S.sh1));
            claws(m, arm, mir, 3, 1.1);
            add('wing_arm' + sfx, wing, [4.6, 17.0, 3.3], [11.5, 29.5, 4.3], wingPanel({seed: 80, jag: 2}));
            add('wing_mid' + sfx, wing, [11.0, 13.0, 3.5], [17.5, 27.0, 4.4], wingPanel({seed: 81, jag: 2}));
            add('wing_tip' + sfx, wing, [17.0, 9.0, 3.6], [22.5, 23.5, 4.5], wingPanel({seed: 82, jag: 3}));
            for (let i = 0; i < 6; i++) {
                const x = 19.8 - 2.2 * i, y = 6 + 1.2 * i;
                add('primary_' + (i + 1) + sfx, wing, [x, y, 3.5], [x + 2, y + 4.2, 4.3], feather({seed: 83 + i, jag: 2}));
            }
            for (let i = 0; i < 4; i++) {
                const x = 8.6 + 3 * i, y = 20 - 3 * i;
                add('covert_' + (i + 1) + sfx, wing, [x - (i === 3 ? .5 : 0), y, 4.4], [x + 3.4 - (i === 3 ? .5 : 0), y + 5, 5.2], b => {
                    feather({seed: 90 + i, jag: 2})(b);
                    if (b.face === 'south') b.hline(0, K.mix(S.feather, S.rim, .5));
                });
            }
        }
        m.cube('tail_fan', 'tail', [-2.6, 7.5, 3.6], [2.6, 15.5, 4.8], feather({seed: 95, jag: 0}));
        m.cube('tail_long', 'tail', [-2.0, 1.5, 4.4], [2.0, 8.5, 5.6], feather({seed: 96, jag: 0}));
        m.cube('tail_low', 'tail', [-1.3, -3.5, 5.0], [1.3, 2.5, 6.0], feather({seed: 97, jag: 0}));
        m.cube('tail_tip', 'tail', [-0.8, -7.5, 5.4], [0.8, -2.5, 6.2], b => { feather({seed: 98, jag: 2})(b); if (side(b)) b.rect(0, b.h - 4, b.w, 2, S.red); });
        aura(m, AURA.gallus);
        return m;
    }

    // ------------------------------------------------------------------ Quatre demons
    // Armure bestiale, longue cape aux plumes, coiffe a huit cornes, quatre boucliers, grande epee d'ombre.
    function four() {
        const glowLine = K.mix(S.rim, S.glow, .45);
        const m = base([...LOOSE, ...PONYTAIL, 'crown', 'collar', 'hand', 'hand_r', 'strap_*', 'boot_top*', 'belt_*', 'relic_*'],
            {eyeGlow: S.glow, colors: Object.assign({}, SHADOW_CLOTHES, {iris: S.glow, irisDark: S.rim, pupil: H('#5d79a8')})});
        m.cube('hair_long', 'head', [-3.6, 20.5, 3.1], [3.6, 25.0, 3.9], b => { K.hair(b, H('#17181f'), H('#46506a'), {sheenAt: .2}); if (side(b)) K.jag(b, 3, 49); });
        m.cube('crown_band', 'head', [-4.0, 29.6, -4.0], [4.0, 30.8, 4.0], b => {
            plate(S.sh1)(b);
            if (side(b)) for (let x = 1; x < b.w; x += 4) b.glow(x, Math.floor(b.h / 2), glowLine);
        });
        // huit cornes en couronne autour du bandeau, penchees vers l'exterieur, plus hautes vers l'arriere
        for (let i = 0; i < 8; i++) {
            const a = (22.5 + 45 * i) * Math.PI / 180, x = Math.cos(a) * 3.1, z = Math.sin(a) * 3.1;
            const w = 1.3, len = 4.0 + 1.4 * (1 + Math.sin(a)) + (i % 2 ? .6 : 0), tilt = 24;
            m.cube('horn_' + (i + 1), 'head', [x - w / 2, 30.4, z - w / 2], [x + w / 2, 30.4 + len, z + w / 2], b => {
                K.base(b, S.sh1, {grad: .5, grain: .03});
                if (side(b)) { for (let y = 2; y < b.h; y += 3) b.hline(y, S.sh0); b.vline(0, K.mix(S.sh1, S.rim, .35)); b.glow(Math.floor(b.w / 2), 0, glowLine); }
            }, {origin: [x, 30.6, z], rotation: [tilt * Math.sin(a), 0, -tilt * Math.cos(a)]});
        }
        m.cube('fur_collar', 'body', [-4.6, 22.4, -3.6], [4.6, 24.8, 3.8], fur(S.sh2, {jag: 2, seed: 100}));
        m.cube('chest_plate', 'body', [-4.4, 15.4, -2.6], [4.4, 22.6, 2.4], b => {
            plate(S.sh2, {seams: [.35, .7], glow: true})(b);
            if (b.face === 'north') { const cx = Math.floor(b.w / 2); for (let y = 1; y < b.h - 1; y++) b.glow(cx, y, glowLine); }
        });
        m.cube('waist_plate', 'body', [-4.5, 12.2, -2.7], [4.5, 15.6, 2.6], plate(S.sh1, {seams: [.5], glow: true}));
        for (const mir of [false, true]) {
            const add = mir ? m.mirror : m.cube, arm = mir ? 'arm_right' : 'arm_left', leg = mir ? 'leg_right' : 'leg_left', sfx = mir ? '_r' : '';
            add('pauldron' + sfx, arm, [4.0, 20.4, -2.7], [9.0, 24.2, 2.7], b => {
                plate(S.sh2, {seams: [.6], glow: true})(b);
                if (b.face === 'up') for (let x = 1; x < b.w; x += 3) b.set(x, 1, S.rim);
            });
            add('spike' + sfx, arm, [7.2, 23.6, -0.6], [8.4, 26.0, 0.6], b => { K.base(b, S.sh1, {grad: .5}); if (side(b)) b.glow(0, 0, glowLine); },
                {origin: [7.8, 24, 0], rotation: [0, 0, -22]});
            add('gauntlet' + sfx, arm, [4.4, 10.6, -2.0], [8.4, 15.2, 2.0], plate(S.sh1, {seams: [.6], glow: true}));
            claws(m, arm, mir, 3, 1.6);
            add('greave' + sfx, leg, [-0.25, 1.2, -2.4], [4.15, 8.0, 2.25], plate(S.sh2, {seams: [.3, .65], glow: true}));
            add('knee' + sfx, leg, [0.2, 7.2, -2.7], [3.7, 9.4, -1.8], plate(S.sh1));
            // cape : pans des cotes
            add('cape_side' + sfx, 'cape', [5.8, 12.0, -1.6], [7.0, 23.4, 3.6], fur(S.sh1, {jag: 2, seed: 101}), {origin: [6.4, 23.4, 1.0], rotation: [0, 0, -3]});
        }
        m.cube('cape_top', 'cape', [-6.6, 13.0, 2.8], [6.6, 24.0, 3.9], b => {
            K.base(b, S.sh1, {grad: .2, seed: 102}); K.folds(b, .12, 6);
            if (b.face === 'south') b.hline(0, S.rimDark);
        }, {origin: [0, 24, 3], rotation: [-5, 0, 0]});
        m.cube('cape_mid', 'cape_low', [-8.4, 5.0, 3.6], [8.4, 13.6, 4.8], b => { K.base(b, S.sh1, {grad: .2, seed: 103}); K.folds(b, .12, 7, 4); }, {origin: [0, 13, 4.2], rotation: [-6, 0, 0]});
        m.cube('cape_hem', 'cape_low', [-10.4, 0.4, 4.6], [10.4, 6.0, 5.8], b => {
            K.base(b, S.sh1, {grad: .3, seed: 104}); K.folds(b, .14, 7, 5);
            if (side(b)) for (let x = 0; x < b.w; x++) b.glow(x, b.h - 2, K.mix(S.rimDark, S.rim, .6));
        }, {origin: [0, 6, 5], rotation: [-9, 0, 0]});
        [7.6, 4.1, 0.6, -2.9, -6.4, -9.9].forEach((x, i) => m.cube('hem_feather_' + (i + 1), 'cape_low', [x, i % 2 ? -0.7 : -1.6, 5.4], [x + 2, 1.0, 6.4], feather({seed: 110 + i, jag: 1})));
        // quatre boucliers, un par demon : meme forme, embleme lumineux different
        const sigils = [
            [[3, 2], [4, 2], [2, 3], [5, 3], [2, 4], [3, 4], [4, 4], [5, 4], [3, 5], [4, 5], [3, 6], [4, 6]], // Canis, tete de chien
            [[2, 1], [3, 1], [4, 1], [5, 1], [2, 2], [5, 2], [2, 3], [3, 3], [4, 3], [5, 3], [3, 4], [4, 4], [3, 5], [4, 5], [2, 6], [5, 6]], // Equus, tour
            [[2, 1], [5, 1], [2, 2], [3, 2], [4, 2], [5, 2], [2, 3], [5, 3], [3, 4], [4, 4], [3, 5], [4, 5]], // Felis, tete de chat
            [[4, 1], [3, 2], [4, 2], [5, 2], [2, 3], [3, 3], [4, 3], [3, 4], [4, 4], [5, 4], [4, 5], [3, 6], [5, 6]], // Gallus, coq
        ];
        for (let s = 0; s < 4; s++) {
            const bone = 'shield_' + (s + 1), p = 'shield' + (s + 1) + '_';
            m.cube(p + 'face', bone, [-4.4, 7.0, -17.0], [4.4, 25.0, -15.2], b => {
                K.base(b, S.sh2, {grad: .25, seed: 120 + s});
                if (!side(b)) return;
                b.hline(0, K.mix(S.sh2, S.rim, .5)); b.vline(0, K.mix(S.sh2, S.rim, .3)); b.vline(b.w - 1, K.mul(S.sh2, .6));
                if (b.face === 'north') {
                    b.rect(2, 2, b.w - 4, b.h - 4, S.sh1);
                    for (let x = 2; x < b.w - 2; x++) { b.glow(x, 2, glowLine); b.glow(x, b.h - 3, glowLine); }
                    for (let y = 2; y < b.h - 2; y++) { b.glow(2, y, glowLine); b.glow(b.w - 3, y, glowLine); }
                    const ox = Math.floor(b.w / 2) - 4, oy = Math.floor(b.h * .32);
                    for (const [x, y] of sigils[s]) for (let k = 0; k < 2; k++) for (let j = 0; j < 2; j++) b.glow(ox + x * 1 + j, oy + y * 2 + k, S.glow);
                }
            });
            [[1.2, 1.8], [-0.9, 2.6], [-3.0, 1.8]].forEach(([x, h], i) => m.cube(p + 'merlon_' + (i + 1), bone, [x, 25.0, -16.8], [x + 1.8, 25.0 + h, -15.4], plate(S.sh2)));
            m.cube(p + 'point', bone, [-3.0, 4.4, -16.8], [3.0, 7.0, -15.4], plate(S.sh2));
            m.cube(p + 'tip', bone, [-1.4, 2.4, -16.6], [1.4, 4.4, -15.6], plate(S.sh1));
        }
        // grande epee d'ombre, tenue dans la main droite (arm_left), lame vers l'avant au repos
        m.cube('sword_grip', 'weapon', [6.0, 11.0, -3.4], [7.2, 12.2, 4.6], b => {
            K.base(b, S.sh1, {grad: .2});
            if (side(b)) for (let x = 0; x < b.w; x += 2) b.vline(x, S.rimDark);
        });
        m.cube('sword_pommel', 'weapon', [5.8, 10.6, 4.4], [7.4, 12.6, 6.0], b => { plate(S.sh2)(b); if (side(b)) b.glow(Math.floor(b.w / 2), Math.floor(b.h / 2), S.glow); });
        m.cube('sword_guard', 'weapon', [5.8, 8.0, -4.6], [7.4, 15.2, -3.2], plate(S.sh2, {seams: [.5], glow: true}));
        m.cube('sword_ricasso', 'weapon', [5.9, 9.2, -6.4], [7.3, 14.0, -4.4], plate(S.sh1));
        const blade = b => {
            K.base(b, S.sh0, {grad: .15, grain: .03, seed: 130});
            if (b.face === 'up' || b.face === 'down') { for (let x = 0; x < b.w; x++) b.glow(x, Math.floor(b.h / 2), glowLine); return; }
            if (b.face === 'east' || b.face === 'west') {
                for (let x = 0; x < b.w; x++) { b.glow(x, 0, glowLine); b.glow(x, b.h - 1, K.mul(glowLine, .8)); b.set(x, Math.floor(b.h / 2), S.sh2); }
            }
        };
        m.cube('sword_blade', 'weapon', [6.15, 9.0, -28.0], [7.05, 14.2, -6.4], blade);
        m.cube('sword_blade_b', 'weapon', [6.2, 9.8, -32.0], [7.0, 13.8, -28.0], blade);
        m.cube('sword_blade_c', 'weapon', [6.25, 10.8, -35.0], [6.95, 13.2, -32.0], blade);
        m.cube('sword_point', 'weapon', [6.3, 11.6, -37.0], [6.9, 12.6, -35.0], blade);
        aura(m, AURA.four, true);
        return m;
    }

    const BUILDERS = {canis, equus, felis, gallus, four};
    window.NachtUnion = name => {
        // meme densite que le corps de base (deux texels par pixel du modele) ; texture agrandie si elle deborde
        for (const tex of [[256, 128], [512, 256]]) {
            TEX = tex;
            const m = BUILDERS[name]();
            if (K.pack(m)) return Object.assign(K.apply(m, 'nacht_unite_' + name + '.png'), {texture: tex});
        }
        throw new Error('Texture trop petite');
    };
    return Object.keys(BUILDERS);
})();
