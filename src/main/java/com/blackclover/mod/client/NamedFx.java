package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Annonces au sol et lueurs des sorts des PNJ nommes, dessinees avec les passes communes de {@link DarkShapes}. La
 * matiere (chaines) est posee par {@code NamedSpellRenderer}. L'annonce a la meme lecture que celle des mages sans nom :
 * une forme qui se remplit, et le coup tombe quand elle est pleine.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class NamedFx {
    public static final Vec3 AXIS_X = new Vec3(1, 0, 0), AXIS_Y = new Vec3(0, 1, 0), AXIS_Z = new Vec3(0, 0, 1);
    private static final int STEEL = 0x7F97B4, STEEL_PALE = 0xE4EEFA, FROST = 0x4FA8E8, FROST_PALE = 0xD8F4FF,
            SMOKE = 0x8F8B98, SMOKE_PALE = 0xADAAB6, SMOKE_DARK = 0x4A4752,
            GEM = 0x46C8C8, GEM_PALE = 0xD2FFFA, FLAME = 0xFF7A1E, FLAME_PALE = 0xFFD98A;
    private static final List<Entity> ACTIVE = new ArrayList<>();

    private NamedFx() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ACTIVE.clear();
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof NamedBoltEntity || entity instanceof NamedFieldEntity) ACTIVE.add(entity);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { ACTIVE.clear(); }

    public static boolean visible() { return !ACTIVE.isEmpty(); }

    public static void draw(DarkShapes shapes, float partialTick) {
        for (Entity entity : ACTIVE) {
            if (entity.isRemoved()) continue;
            Vec3 at = entity.getPosition(partialTick);
            float age = entity.tickCount + partialTick;
            if (entity instanceof NamedBoltEntity bolt) bolt(shapes, bolt, at.add(0, bolt.getBbHeight() / 2, 0), age, partialTick);
            else if (entity instanceof NamedFieldEntity field) field(shapes, field, at.add(0, .06, 0), age);
        }
    }

    private static void bolt(DarkShapes s, NamedBoltEntity bolt, Vec3 at, float age, float partialTick) {
        switch (bolt.kind()) {
            case SMOKE -> smoke(s, bolt, at, age, partialTick);
            case ICE_FANG -> {
                float ready = Mth.clamp(age / bolt.windup(), 0, 1);
                if (bolt.winding()) ElementFx.glow(s, at, .3f + .35f * ready, FROST, .15f + .35f * ready * ready);
                else ElementFx.tail(s, at, bolt.getDeltaMovement().normalize(), Vec3.ZERO, 2.2, .3f, FROST, .6f);
            }
            case CHAIN -> {
                // Eclat bref au moment du depart : c'est lui qui dit "maintenant".
                float ready = Mth.clamp(age / bolt.windup(), 0, 1);
                if (bolt.winding()) ElementFx.glow(s, at, .25f + .45f * ready, STEEL, .25f + .45f * ready);
                else if (bolt.held() == null && bolt.getDeltaMovement().lengthSqr() > 1e-4) {
                    ElementFx.tail(s, at, bolt.getDeltaMovement().normalize(), Vec3.ZERO, 1.6, .22f, STEEL_PALE, .5f);
                }
            }
        }
    }

    private static void field(DarkShapes s, NamedFieldEntity field, Vec3 at, float age) {
        var kind = field.kind();
        float radius = kind.radius(), ready = Mth.clamp(age / kind.delay(), 0, 1), time = age - kind.delay();
        switch (kind) {
            case CRYSTAL_SPIKES, CRYSTAL_HARPE -> {
                Vec3 way = direction(field.facing() * Mth.DEG_TO_RAD), side = new Vec3(way.z, 0, -way.x).scale(kind.half());
                if (time < 0) {
                    // Couloir qui se remplit depuis Mars : le coup tombe quand il est plein.
                    Vec3 end = at.add(way.scale(radius)), filled = at.add(way.scale(radius * ready));
                    s.quad(Pass.GLOW, at.add(side), at.subtract(side), filled.subtract(side), filled.add(side), GEM, .10f, .10f, .16f + .4f * ready, .16f + .4f * ready);
                    ElementFx.segment(s, at.add(side), end.add(side), .14f, GEM_PALE, .85f);
                    ElementFx.segment(s, at.subtract(side), end.subtract(side), .14f, GEM_PALE, .85f);
                    ElementFx.segment(s, end.add(side), end.subtract(side), .14f, GEM_PALE, .85f);
                } else {
                    float flash = Mth.clamp(1 - time / 8, 0, 1);
                    Vec3 end = at.add(way.scale(radius));
                    s.quad(Pass.GLOW, at.add(side), at.subtract(side), end.subtract(side), end.add(side), GEM_PALE, .5f * flash, .5f * flash, .5f * flash, .5f * flash);
                }
            }
            case PHOENIX_FLAME -> phoenix(s, field, at, age, time, ready);
            case SMOKE_CLOUD -> {
                if (time < 0) warn(s, at, radius, ready, age, SMOKE, SMOKE_PALE);
                cloud(s, at, radius, field.getId(), age, ready, time < 0 ? 0 : Mth.clamp(time / 8, 0, 1), Mth.clamp((kind.after() - time) / 24, 0, 1));
            }
            case SMOKE_PUFF -> {
                float open = 1 - (float) Math.pow(1 - Mth.clamp(age / 9, 0, 1), 3), fade = Mth.clamp((kind.after() - time) / 18, 0, 1);
                for (int i = 0; i < 16; i++) {
                    float chance = DarkShapes.noise(field.getId(), i);
                    Vec3 way = direction(i * 2.39996f);
                    billow(s, at.add(way.scale(radius * open * (.2 + .8 * chance))).add(0, .25 + 1.9 * DarkShapes.noise(field.getId(), i + 30) + age * .02, 0),
                            (.45f + .45f * chance) * (.5f + .5f * open), i % 3 == 0 ? SMOKE_PALE : SMOKE, .75f * fade);
                }
            }
            case ICE_BURIAL -> {
                if (time < 0) {
                    warn(s, at, radius, ready, age, FROST, FROST_PALE);
                    // Givre : six branches qui poussent du centre, comme un flocon pose au sol.
                    for (int i = 0; i < 6; i++) {
                        Vec3 way = direction(i * Mth.PI / 3), side = new Vec3(-way.z, 0, way.x);
                        double reach = radius * .92 * ready;
                        ElementFx.segment(s, at, at.add(way.scale(reach)), .1f, FROST_PALE, .75f);
                        for (int j = 1; j <= 3; j++) {
                            Vec3 knot = at.add(way.scale(reach * j / 3.6));
                            for (int k = -1; k <= 1; k += 2) {
                                ElementFx.segment(s, knot, knot.add(way.add(side.scale(k)).scale(reach * .16)), .07f, FROST_PALE, .6f);
                            }
                        }
                    }
                } else {
                    s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * (1 + .25f * Mth.clamp(time / 8, 0, 1)), .7f, FROST_PALE, .8f * Mth.clamp(1 - time / 9, 0, 1));
                    s.disc(Pass.GLOW, at, AXIS_X, AXIS_Z, radius, FROST, .25f * Mth.clamp(1 - time / kind.after(), 0, 1), 0);
                }
            }
            case ICE_SHIELD -> {
                float yaw = field.facing() * Mth.DEG_TO_RAD;
                arc(s, at, yaw, 80 * Mth.DEG_TO_RAD, radius, .1f, FROST_PALE, .6f);
            }
            case CHAIN_SNARE -> {
                if (time < 0) warn(s, at, radius, ready, age, STEEL, STEEL_PALE);
                else {
                    s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * (1 - .5f * Mth.clamp(time / 6, 0, 1)), .5f, STEEL_PALE, .8f * Mth.clamp(1 - time / 8, 0, 1));
                    s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * .8f, .12f, STEEL, .7f * Mth.clamp(1 - time / kind.after(), 0, 1));
                }
            }
            case CHAIN_SWEEP -> {
                float yaw = field.facing() * Mth.DEG_TO_RAD, half = NamedFieldEntity.SWEEP_ANGLE * Mth.DEG_TO_RAD;
                if (time < 0) {
                    fan(s, at, yaw, half, radius, radius * ready, STEEL, .12f + .3f * ready);
                    arc(s, at, yaw, half, radius, .14f, STEEL_PALE, .9f);
                } else {
                    // Trainee derriere la chaine qui passe.
                    float head = sweepAngle(time), fade = Mth.clamp(1 - (time - 5) / 3, 0, 1);
                    for (int i = 0; i < 12; i++) {
                        float a = Math.min(half, head + i * .1f), b = Math.min(half, head + (i + 1) * .1f), alpha = .6f * fade * (1 - i / 12f);
                        Vec3 from = direction(yaw + a), to = direction(yaw + b);
                        Vec3 up = at.add(0, .4, 0);
                        s.quad(Pass.GLOW, up.add(from.scale(radius * .35)), up.add(from.scale(radius)), up.add(to.scale(radius)),
                                up.add(to.scale(radius * .35)), STEEL_PALE, 0, alpha, alpha, 0);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- flamme du phenix

    /** Deux ailes de feu se deploient dans son dos pendant qu'il se soigne, et s'ouvrent d'un coup s'il y parvient. */
    private static void phoenix(DarkShapes s, NamedFieldEntity field, Vec3 at, float age, float time, float ready) {
        float fade = Mth.clamp(1 - time / field.kind().after(), 0, 1), open = time < 0 ? .35f + .45f * ready : .8f + .5f * Mth.clamp(time / 5, 0, 1);
        Vec3 ahead = direction(field.facing() * Mth.DEG_TO_RAD), side = new Vec3(ahead.z, 0, -ahead.x);
        for (int wing = -1; wing <= 1; wing += 2) {
            for (int feather = 0; feather < 7; feather++) {
                float lift = (1.25f - feather * .27f) + .10f * Mth.sin(age * .35f + feather * .5f), length = (2.3f - feather * .18f) * open;
                Vec3 root = at.add(ahead.scale(-.25)).add(side.scale(wing * .18)).add(0, 1.45 - feather * .07, 0);
                Vec3 out = side.scale(wing * Mth.cos(lift)).add(0, Mth.sin(lift), 0).add(ahead.scale(-.25));
                Vec3[] points = new Vec3[8];
                for (int i = 0; i < points.length; i++) {
                    double t = i / 7d;
                    // Chaque plume retombe vers sa pointe.
                    points[i] = root.add(out.scale(length * t)).add(0, -.55 * t * t * length * .5 + .04 * Math.sin(age * .6 + i + feather), 0);
                }
                // La couche opaque garde l'orange en plein jour : additive seule, la plume devient blanche sur le ciel.
                s.strip(Pass.VOID, points, .46f, FLAME, .9f * fade * Math.min(1, age / 5));
                s.strip(Pass.GLOW, points, .16f, FLAME_PALE, .55f * fade * Math.min(1, age / 5));
            }
        }
        // Langues de feu qui montent le long du corps.
        for (int i = 0; i < 14; i++) {
            float climb = (age * .045f + DarkShapes.noise(field.getId(), i)) % 1;
            Vec3 point = at.add(direction(i * 2.39996f + age * .08f).scale(.62 - .25 * climb)).add(0, climb * 2.1, 0);
            ElementFx.glow(s, point, .26f * (1 - climb * .6f), i % 3 == 0 ? FLAME_PALE : FLAME, .7f * (1 - climb) * fade);
        }
        s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, time < 0 ? 1.3f * (1 - ready) + .35f : .4f + time * .28f, .22f, FLAME, .8f * fade);
    }

    // ---------------------------------------------------------------- fumee

    /** Une bouffee : le dessous dans l'ombre, le dessus eclaire, les bords qui se perdent. */
    private static void billow(DarkShapes s, Vec3 at, float radius, int color, float alpha) {
        s.disc(Pass.VOID, at.add(0, -radius * .22, 0), s.right, s.up, radius, SMOKE_DARK, alpha * .8f, 0);
        s.disc(Pass.VOID, at.add(0, radius * .14, 0), s.right, s.up, radius * .8f, color, alpha, 0);
    }

    private static final int PUFFS = 120;

    /** Volutes qui tournent : d'abord au ras du sol, aspirees vers le centre, puis en dome epais. */
    private static void cloud(DarkShapes s, Vec3 at, float radius, int seed, float age, float ready, float risen, float fade) {
        for (int i = 0; i < PUFFS; i++) {
            float chance = DarkShapes.noise(seed, i), high = DarkShapes.noise(seed, i + 90);
            float away = Mth.sqrt((i + .5f) / PUFFS), angle = i * 2.39996f + age * (.010f + .014f * (1 - away));
            double out = radius * away * (1 + .9 * (1 - ready));
            // Le dome : plus bas vers le bord. Le centre reste a hauteur de bouffee, sinon le sol la coupe net.
            float size = (.45f + .3f * chance) * (1 + .95f * risen);
            double up = size * .8 + high * 2.1 * Math.sqrt(1 - .8 * away * away) * risen + Math.sin(age * .06 + i) * .1;
            billow(s, at.add(direction(angle).scale(out)).add(0, up, 0), size, i % 4 == 0 ? SMOKE_PALE : SMOKE, fade * (.28f * ready + .50f * risen));
        }
    }

    private static void smoke(DarkShapes s, NamedBoltEntity bolt, Vec3 at, float age, float partialTick) {
        float ready = Mth.clamp(age / bolt.windup(), 0, 1);
        if (bolt.winding()) {
            for (int i = 0; i < 7; i++) {
                billow(s, at.add(direction(age * .35f + i * .9f).scale(.32 * ready)).add(0, .18 * Math.sin(age * .3 + i * 2), 0), .14f + .20f * ready, i % 2 == 0 ? SMOKE_PALE : SMOKE, .8f * ready);
            }
            return;
        }
        Entity held = bolt.held();
        if (held != null) {
            // Trois anneaux de fumee serres autour du corps pris.
            Vec3 foot = held.getPosition(partialTick);
            for (int ring = 0; ring < 3; ring++) {
                for (int i = 0; i < 9; i++) {
                    float angle = i * Mth.TWO_PI / 9 + age * (ring % 2 == 0 ? .13f : -.11f);
                    billow(s, foot.add(direction(angle).scale(held.getBbWidth() * .5 + .28)).add(0, held.getBbHeight() * (.25 + .24 * ring) + .07 * Math.sin(angle * 2 + age * .2), 0),
                            .26f, i % 3 == 0 ? SMOKE_PALE : SMOKE, .8f);
                }
            }
            return;
        }
        Vec3 motion = bolt.getDeltaMovement();
        if (motion.lengthSqr() < 1e-4) return;
        Vec3 heading = motion.normalize(), side = heading.cross(AXIS_Y).normalize(), top = side.cross(heading);
        for (int i = 18; i >= 0; i--) {
            // Deux meches torsadees derriere une tete epaisse.
            float turn = age * .5f - i * .55f, wide = .10f + .022f * i;
            Vec3 point = at.subtract(heading.scale(i * .17));
            Vec3 twist = side.scale(Mth.cos(turn) * wide).add(top.scale(Mth.sin(turn) * wide));
            float size = i == 0 ? .42f : .34f - .010f * i, alpha = .85f * (1 - i / 20f);
            billow(s, point.add(twist), size, SMOKE_PALE, alpha);
            if (i > 0) billow(s, point.subtract(twist), size, SMOKE, alpha);
        }
    }

    /** Angle de la chaine qui balaie, de la droite vers la gauche de Revchi, `time` ticks apres la frappe. */
    public static float sweepAngle(float time) {
        float half = NamedFieldEntity.SWEEP_ANGLE * Mth.DEG_TO_RAD, t = Mth.clamp((time + 1) / 6, 0, 1);
        return half - 2 * half * t * t * (3 - 2 * t);
    }

    /** Vecteur horizontal pour un lacet en radians. */
    public static Vec3 direction(float yaw) { return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)); }

    // ---------------------------------------------------------------- annonces

    /** Anneau qui s'ouvre puis se remplit ; le coup tombe quand le disque touche le bord. */
    static void warn(DarkShapes s, Vec3 at, float radius, float ready, float age, int color, int pale) {
        float open = Mth.clamp(age / 4, 0, 1);
        s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * open, .24f, color, .9f);
        s.ring(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * open, .07f, pale, .95f);
        s.disc(Pass.GLOW, at, AXIS_X, AXIS_Z, radius * ready, color, .08f, .12f + .4f * ready);
    }

    private static void fan(DarkShapes s, Vec3 at, float yaw, float half, float radius, float filled, int color, float alpha) {
        for (int i = 0; i < 24; i++) {
            Vec3 a = direction(yaw - half + 2 * half * i / 24), b = direction(yaw - half + 2 * half * (i + 1) / 24);
            s.quad(Pass.GLOW, at, at.add(a.scale(filled)), at.add(b.scale(filled)), at, color, alpha * .4f, alpha, alpha, alpha * .4f);
            if (i == 0) ElementFx.segment(s, at, at.add(a.scale(radius)), .1f, color, .8f);
            if (i == 23) ElementFx.segment(s, at, at.add(b.scale(radius)), .1f, color, .8f);
        }
    }

    private static void arc(DarkShapes s, Vec3 at, float yaw, float half, float radius, float width, int color, float alpha) {
        for (int i = 0; i < 24; i++) {
            ElementFx.segment(s, at.add(direction(yaw - half + 2 * half * i / 24).scale(radius)),
                    at.add(direction(yaw - half + 2 * half * (i + 1) / 24).scale(radius)), width, color, alpha);
        }
    }
}
