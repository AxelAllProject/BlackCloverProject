package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.entity.ElementBoltEntity;
import com.blackclover.mod.entity.ElementFieldEntity;
import com.blackclover.mod.magic.element.Element;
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
 * Lumieres et volumes des sorts elementaires, dessines avec les passes communes de {@link DarkShapes}. Roche et glace
 * sont de vrais blocs, poses par {@code ElementRenderer}. Toute zone s'annonce de la meme facon : un anneau de sa
 * couleur qui se remplit jusqu'a la frappe.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ElementFx {
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final List<Entity> ACTIVE = new ArrayList<>();

    private ElementFx() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ACTIVE.clear();
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ElementBoltEntity || entity instanceof ElementFieldEntity) ACTIVE.add(entity);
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
            if (entity instanceof ElementBoltEntity bolt) {
                Vec3 heading = bolt.getDeltaMovement().lengthSqr() < 1e-6 ? Z : bolt.getDeltaMovement().normalize();
                bolt(shapes, bolt.element(), at.add(0, bolt.getBbHeight() / 2, 0), heading, age, bolt.getId());
            } else if (entity instanceof ElementFieldEntity field) field(shapes, field.element(), at.add(0, .06, 0), age, field.getId());
        }
    }

    // ---------------------------------------------------------------- projectile

    private static void bolt(DarkShapes s, Element element, Vec3 at, Vec3 heading, float age, int seed) {
        int color = element.color(), pale = element.pale();
        float beat = .9f + .1f * Mth.sin(age * 1.7f);
        Vec3 side = heading.cross(Math.abs(heading.y) > .95 ? X : Y).normalize(), top = side.cross(heading);
        switch (element) {
            case FIRE -> {
                glow(s, at, .62f * beat, color, .55f);
                glow(s, at, .3f, pale, .95f);
                for (int i = 0; i < 4; i++) {
                    double wave = Math.sin(age * .9 + i * 1.7) * .16, offset = (i - 1.5) * .11;
                    tail(s, at.add(top.scale(offset)), heading, side.scale(wave), 1.15 - .18 * Math.abs(i - 1.5), .3f, i % 2 == 0 ? color : pale, .75f);
                }
            }
            case WATER -> {
                volume(s, at, .27f, color, .62f);
                glow(s, at, .42f * beat, color, .35f);
                glow(s, at.add(s.up.scale(.09)).add(s.right.scale(-.08)), .11f, pale, .9f);
                for (int i = 0; i < 3; i++) {
                    float angle = age * .5f + i * Mth.TWO_PI / 3;
                    tail(s, at.add(DarkShapes.direction(side, top, angle).scale(.16)), heading,
                            DarkShapes.direction(side, top, angle + 1.2f).scale(.14), .85, .16f, i == 0 ? pale : color, .6f);
                }
            }
            case WIND -> {
                for (int i = 0; i < 3; i++) {
                    float spin = age * .85f + i * Mth.TWO_PI / 3;
                    crescent(s, at.subtract(heading.scale(i * .16)), side, top, spin, .46f - i * .05f, i == 0 ? pale : color, .85f - i * .15f);
                }
                tail(s, at, heading, Vec3.ZERO, 1.3, .1f, pale, .45f);
            }
            case EARTH -> tail(s, at, heading, Vec3.ZERO, .9, .4f, pale, .18f);
            case ICE -> {
                glow(s, at, .5f * beat, color, .45f);
                tail(s, at, heading, Vec3.ZERO, 1.2, .2f, pale, .55f);
            }
            case LIGHTNING -> {
                glow(s, at, .48f * beat, color, .6f);
                glow(s, at, .2f, pale, 1);
                int frame = seed * 31 + (int) (age * .75f);
                zigzag(s, at.subtract(heading.scale(1.9)), at.add(heading.scale(.35)), frame, .2, .16f, color, pale, 1);
                zigzag(s, at.subtract(heading.scale(1.2)), at, frame + 7, .32, .08f, color, pale, .8f);
            }
        }
    }

    // ---------------------------------------------------------------- zone

    private static void field(DarkShapes s, Element element, Vec3 at, float age, int seed) {
        float radius = ElementFieldEntity.RADIUS, delay = element.fieldDelay();
        int color = element.color(), pale = element.pale();
        if (age < delay) {
            float ready = Mth.clamp(age / delay, 0, 1);
            float open = Mth.clamp(age / 4, 0, 1);
            s.ring(Pass.GLOW, at, X, Z, radius * open, .22f, color, .9f);
            s.ring(Pass.GLOW, at, X, Z, radius * open, .07f, pale, .9f);
            s.disc(Pass.GLOW, at, X, Z, radius * ready, color, .10f, .10f + .4f * ready);
            for (int i = 0; i < 4; i++) {
                Vec3 spoke = DarkShapes.direction(X, Z, age * .12f + i * Mth.HALF_PI);
                s.strip(Pass.GLOW, new Vec3[]{at.add(spoke.scale(radius * .72)), at.add(spoke.scale(radius * .86)), at.add(spoke.scale(radius))},
                        .2f, pale, .8f * open);
            }
            return;
        }
        float time = age - delay, life = time / ElementFieldEntity.AFTERGLOW;
        if (life >= 1) return;
        float fade = Mth.clamp((1 - life) * 1.6f, 0, 1), rise = 1 - (float) Math.pow(1 - Mth.clamp(time / 5, 0, 1), 3);
        // Onde au sol, commune a tous les elements.
        s.ring(Pass.GLOW, at, X, Z, radius * (.35f + 1.05f * Mth.clamp(time / 7, 0, 1)), .5f, color, .75f * Mth.clamp(1 - time / 9, 0, 1));
        switch (element) {
            case FIRE -> {
                s.disc(Pass.GLOW, at, X, Z, radius, color, .65f * fade, .1f * fade);
                for (int i = 0; i < 22; i++) {
                    float angle = i * 2.39996f, spread = radius * Mth.sqrt((i + .5f) / 22);
                    Vec3 base = at.add(DarkShapes.direction(X, Z, angle).scale(spread));
                    double tall = (3.4 - spread * .9) * rise * (.65 + .35 * DarkShapes.noise(seed, i)) * (.45 + .55 * fade);
                    Vec3[] flame = new Vec3[6];
                    for (int p = 0; p < flame.length; p++) {
                        double t = p / 5d, sway = Math.sin(age * .7 + i + t * 4) * .22 * t;
                        flame[p] = base.add(sway - DarkShapes.direction(X, Z, angle).x * t * .35, tall * t, Math.cos(age * .6 + i * 2 + t * 3) * .22 * t);
                    }
                    s.strip(Pass.GLOW, flame, .85f, color, .5f * fade);
                    s.strip(Pass.GLOW, flame, .34f, pale, .6f * fade);
                }
            }
            case WATER -> {
                float tall = 3.6f * rise * (1 - .55f * life);
                for (int i = 0; i < 18; i++) {
                    float angle = i * Mth.TWO_PI / 18 + age * .12f, inner = i % 2 == 0 ? .75f : .35f;
                    Vec3 out = DarkShapes.direction(X, Z, angle);
                    Vec3[] jet = new Vec3[8];
                    for (int p = 0; p < jet.length; p++) {
                        double t = p / 7d, arch = t < .6 ? t / .6 : 1 - (t - .6) / .4 * (.5 + .5 * life);
                        jet[p] = at.add(out.scale(inner + radius * .75 * t * t)).add(0, tall * arch, 0);
                    }
                    s.strip(Pass.VOID, jet, .5f, color, .5f * fade);
                    s.strip(Pass.GLOW, jet, .2f, pale, .5f * fade);
                }
                s.disc(Pass.VOID, at, X, Z, radius, color, .5f * fade, .15f * fade);
            }
            case WIND -> {
                for (int i = 0; i < 9; i++) {
                    float level = i / 8f, width = .55f + radius * .62f * level;
                    Vec3 eye = at.add(Math.sin(age * .35 + i) * .12, 3.3 * level * rise, Math.cos(age * .35 + i) * .12);
                    for (int k = 0; k < 2; k++) {
                        crescent(s, eye, X, Z, age * (.75f - level * .2f) + i * 1.1f + k * Mth.PI, width, k == 0 ? pale : color, .7f * fade);
                    }
                }
            }
            case EARTH, ICE -> {
                s.disc(Pass.GLOW, at, X, Z, radius, color, .35f * fade, 0);
                if (element == Element.ICE) s.ring(Pass.GLOW, at, X, Z, radius * .8f, 1.1f, pale, .3f * fade);
            }
            case LIGHTNING -> {
                float flash = Mth.clamp(1 - time / 8, 0, 1);
                s.disc(Pass.GLOW, at, X, Z, radius, color, .9f * flash, .1f * flash);
                int frame = seed * 13 + (int) (age / 2);
                for (int i = 0; i < 3 && flash > 0; i++) {
                    Vec3 foot = at.add(DarkShapes.direction(X, Z, frame * 1.3f + i * 2.1f).scale(i == 0 ? .1 : radius * .7));
                    zigzag(s, foot.add(DarkShapes.noise(seed, i) - .5, 9, DarkShapes.noise(seed, i + 9) - .5), foot, frame + i * 17, .5,
                            i == 0 ? .42f : .2f, color, pale, flash);
                }
                for (int i = 0; i < 5; i++) {
                    Vec3 out = DarkShapes.direction(X, Z, frame * .7f + i * Mth.TWO_PI / 5);
                    zigzag(s, at, at.add(out.scale(radius)), frame + i * 29, .25, .12f, color, pale, fade * .8f);
                }
            }
        }
    }

    // ---------------------------------------------------------------- primitives

    /** Halo tourne vers la camera. */
    private static void glow(DarkShapes s, Vec3 at, float radius, int color, float alpha) {
        s.disc(Pass.GLOW, at, s.right, s.up, radius, color, alpha, 0);
    }

    /** Boule translucide, plus dense au bord qu'au centre : un liquide, pas une lumiere. */
    private static void volume(DarkShapes s, Vec3 at, float radius, int color, float alpha) {
        s.disc(Pass.VOID, at, s.right, s.up, radius, color, alpha * .7f, alpha);
    }

    /** Trainee effilee derriere le projectile, courbee par `bend`. */
    private static void tail(DarkShapes s, Vec3 at, Vec3 heading, Vec3 bend, double length, float width, int color, float alpha) {
        Vec3[] points = new Vec3[6];
        for (int i = 0; i < points.length; i++) {
            double t = i / 5d;
            points[i] = at.add(heading.scale(.22 - length * t)).add(bend.scale(Math.sin(t * Math.PI)));
        }
        s.strip(Pass.GLOW, points, width, color, alpha);
    }

    private static void crescent(DarkShapes s, Vec3 at, Vec3 u, Vec3 v, float spin, float radius, int color, float alpha) {
        Vec3[] points = new Vec3[9];
        for (int i = 0; i < points.length; i++) points[i] = at.add(DarkShapes.direction(u, v, spin + i * .3f).scale(radius));
        // Largeur bornee : sur un grand rayon, les croissants superposes du tourbillon tournaient au blanc uni.
        s.strip(Pass.GLOW, points, Math.min(.34f, radius * .42f), color, alpha);
    }

    private static void zigzag(DarkShapes s, Vec3 from, Vec3 to, int seed, double jitter, float width, int color, int pale, float alpha) {
        Vec3 along = to.subtract(from);
        Vec3 side = along.cross(Math.abs(along.y) > along.horizontalDistance() ? X : Y).normalize(), top = along.normalize().cross(side);
        int count = Mth.clamp((int) (along.length() * 1.6) + 3, 4, 14);
        Vec3 before = from;
        for (int i = 1; i <= count; i++) {
            double t = i / (double) count;
            double loose = i == count ? 0 : jitter;
            Vec3 point = from.add(along.scale(t)).add(side.scale((DarkShapes.noise(seed, i) - .5) * 2 * loose))
                    .add(top.scale((DarkShapes.noise(seed, i + 40) - .5) * 2 * loose));
            segment(s, before, point, width, color, alpha * .7f);
            segment(s, before, point, width * .35f, pale, alpha);
            before = point;
        }
    }

    /** Troncon droit de largeur constante : une ligne brisee garde ses angles. */
    private static void segment(DarkShapes s, Vec3 a, Vec3 b, float width, int color, float alpha) {
        Vec3 side = b.subtract(a).cross(s.camera().subtract(a));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(width / 2);
        s.quad(Pass.GLOW, a.add(side), a, b, b.add(side), color, 0, alpha, alpha, 0);
        s.quad(Pass.GLOW, a, a.subtract(side), b.subtract(side), b, color, alpha, 0, 0, alpha);
    }
}
