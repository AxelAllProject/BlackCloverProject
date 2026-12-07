package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.VolumeMesh;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Traînee du katana de Yami pendant son enchainement : la surface balayee par la lame, de la garde a la pointe,
 * relevee a chaque image sur les os suivis {@code blade_base} et {@code blade_tip}, puis dessinee en additif.
 * Elle n'apparait que la ou la lame va vite (rien quand le sabre se pose) et s'affine en vieillissant : la queue
 * ne garde que le bout de la lame, d'ou un croissant effile. Les coups lourds (tour, fendant) laissent une
 * traînee plus large, plus longue et plus claire, et des images remanentes de la lame le long de la coupe.
 * Pas d'aura, pas de texture : un effet commun, valable pour toute lame qu'on suit de la meme facon.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class KatanaTrail {
    /** Allure par etape du combo d'epee (horizontal, revers, montant, tour, fendant). */
    private static final Style[] STYLES = {
            new Style(4f, .3f, .8f, false), new Style(4f, .3f, .8f, false), new Style(4.5f, .24f, .9f, false),
            new Style(5.5f, .16f, 1f, true), new Style(6f, .12f, 1f, true)};
    /** Images remanentes de la lame : une toutes les {@code GHOST_GAP} ticks, visibles {@code GHOST_LIFE} ticks. */
    private static final float GHOST_GAP = .5f, GHOST_LIFE = 3f;
    /** Fenetre du coup ou la lame laisse une traînee (progression du moteur, .5 au contact). */
    private static final float START = .28f, END = .68f;
    /** Vitesse de pointe (blocs par tick) en dessous de laquelle rien ne se dessine, et celle de la pleine traînee. */
    private static final float SLOW = .18f, FAST = .9f;
    /** Subdivisions de Catmull-Rom entre deux images : l'arc reste rond a bas taux d'images. */
    private static final int SUB = 4;
    private static final Map<Integer, Deque<Sample>> TRAILS = new HashMap<>();

    private KatanaTrail() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            return;
        }
        float partial = event.getPartialTick();
        float now = mc.level.getGameTime() + partial;
        record(mc, partial, now);
        TRAILS.values().forEach(trail -> trail.removeIf(s -> now - s.time > style(s.step).life || s.time > now));
        TRAILS.values().removeIf(Deque::isEmpty);
        if (TRAILS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        BufferBuilder buffer = VolumeMesh.begin();
        for (Deque<Sample> trail : TRAILS.values()) {
            List<Sample> samples = new ArrayList<>(trail);
            draw(buffer, pose, camera, samples, now);
            ghosts(buffer, pose, camera, samples, now);
        }
        VolumeMesh.end(buffer);
    }

    private static void record(Minecraft mc, float partial, float now) {
        for (Player player : mc.level.players()) {
            if (!(player instanceof AbstractClientPlayer client) || !YamiPlayerRenderer.replaces(client)) continue;
            CombatClient.Frame frame = CombatClient.frame(player, partial);
            if (YamiKatanaClips.clip(frame) == null || frame.progress() < START || frame.progress() > END) continue;
            // Positions relevees par le rendu de Yami a cette image ; null s'il ne l'a pas dessine (premiere personne).
            Vec3 tip = YamiPlayerRenderer.tip(player, partial, false);
            Vec3 base = YamiPlayerRenderer.tip(player, partial, true);
            if (tip == null || base == null) continue;
            Deque<Sample> trail = TRAILS.computeIfAbsent(player.getId(), id -> new ArrayDeque<>());
            Sample last = trail.peekLast();
            if (last != null && now - last.time < 1.0e-3f) continue;     // jeu en pause : meme image
            trail.addLast(new Sample(now, base, tip, frame.step()));
            if (trail.size() > 96) trail.removeFirst();
        }
    }

    private static void draw(BufferBuilder buffer, Matrix4f pose, Vec3 camera, List<Sample> samples, float now) {
        List<Sample> dense = new ArrayList<>();
        for (int i = 0; i + 1 < samples.size(); i++) {
            Sample a = samples.get(i), b = samples.get(i + 1);
            if (a.step != b.step) {
                dense.add(null);                                      // un coup ne se raccorde pas au suivant
                continue;
            }
            Sample before = i > 0 && samples.get(i - 1).step == a.step ? samples.get(i - 1) : a;
            Sample after = i + 2 < samples.size() && samples.get(i + 2).step == a.step ? samples.get(i + 2) : b;
            for (int k = 0; k < SUB; k++) {
                float t = k / (float) SUB;
                dense.add(new Sample(Mth.lerp(t, a.time, b.time), spline(before.base, a.base, b.base, after.base, t),
                        spline(before.tip, a.tip, b.tip, after.tip, t), a.step));
            }
            if (i + 2 >= samples.size() || samples.get(i + 2).step != a.step) dense.add(b);
        }
        for (int i = 0; i + 1 < dense.size(); i++) {
            Sample a = dense.get(i), b = dense.get(i + 1);
            if (a == null || b == null) continue;
            float strength = strength(a, b);
            if (strength <= 0) continue;
            Style style = style(a.step);
            float ageA = (now - a.time) / style.life, ageB = (now - b.time) / style.life;
            float alphaA = strength * style.alpha * fade(ageA), alphaB = strength * style.alpha * fade(ageB);
            // Le pied de la traînee remonte vers la pointe en vieillissant : croissant plein a la lame, effile a la queue.
            double innerA = Mth.lerp(taper(ageA), style.inner, .82), innerB = Mth.lerp(taper(ageB), style.inner, .82);
            double midA = Mth.lerp(.55, innerA, 1), midB = Mth.lerp(.55, innerB, 1);
            // Corps : transparent au pied, plein au bout.
            band(buffer, pose, camera, a, b, innerA, innerB, midA, midB, 0, .45f, alphaA, alphaB, .62f, .74f, .98f);
            band(buffer, pose, camera, a, b, midA, midB, 1, 1, .45f, 1, alphaA, alphaB, .78f, .86f, 1);
            // Fil du tranchant : un liseré blanc tout au bout.
            band(buffer, pose, camera, a, b, .93, .93, 1.02, 1.02, .9f, 1, alphaA, alphaB, 1, 1, 1);
            // Coups lourds : un halo pale deborde au-dela de la pointe.
            if (style.heavy) band(buffer, pose, camera, a, b, 1.02, 1.02, 1.12, 1.12, .5f, 0, alphaA, alphaB, .7f, .8f, 1);
        }
    }

    /** Images remanentes : la lame reposee, fine et pale, aux instants recents ou elle allait vite (coups lourds). */
    private static void ghosts(BufferBuilder buffer, Matrix4f pose, Vec3 camera, List<Sample> samples, float now) {
        float last = -1;
        for (int i = samples.size() - 2; i >= 0; i--) {
            Sample a = samples.get(i), b = samples.get(i + 1);
            float age = now - a.time;
            if (age > GHOST_LIFE) break;
            if (a.step != b.step || !style(a.step).heavy || age < GHOST_GAP * .5f) continue;
            if (last >= 0 && last - a.time < GHOST_GAP) continue;
            float strength = strength(a, b);
            if (strength <= 0) continue;
            last = a.time;
            float alpha = .55f * strength * (1 - age / GHOST_LIFE);
            Vec3 base = a.at(.08), tip = a.tip;
            Vec3 side = tip.subtract(base).cross(base.add(tip).scale(.5).subtract(camera)).normalize().scale(.035);
            quad(buffer, pose, camera, base.subtract(side), tip.subtract(side), tip.add(side), base.add(side),
                    .8f, .88f, 1, alpha * .4f, alpha);
        }
    }

    /** Force de la traînee selon la vitesse de la pointe entre deux images. */
    private static float strength(Sample a, Sample b) {
        float dt = Math.max(1.0e-3f, b.time - a.time);
        float speed = (float) b.tip.distanceTo(a.tip) / dt;
        return Mth.clamp((speed - SLOW) / (FAST - SLOW), 0, 1);
    }

    private static Style style(int step) {
        return STYLES[Mth.clamp(step, 0, STYLES.length - 1)];
    }

    private static float taper(float age) {
        float t = Mth.clamp(age, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Fondu selon l'age, en part de la duree de vie. */
    private static float fade(float age) {
        float life = Mth.clamp(1 - age, 0, 1);
        return life * life * .85f;
    }

    /**
     * Bande entre deux positions de la lame : de {@code fromA} a {@code toA} de sa longueur sur la premiere (garde 0,
     * pointe 1), de {@code fromB} a {@code toB} sur la seconde.
     */
    private static void band(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Sample a, Sample b, double fromA,
                             double fromB, double toA, double toB, float innerAlpha, float outerAlpha, float alphaA,
                             float alphaB, float r, float g, float bl) {
        Vec3 a0 = a.at(fromA), a1 = a.at(toA), b0 = b.at(fromB), b1 = b.at(toB);
        vertex(buffer, pose, camera, a0, r, g, bl, alphaA * innerAlpha);
        vertex(buffer, pose, camera, a1, r, g, bl, alphaA * outerAlpha);
        vertex(buffer, pose, camera, b1, r, g, bl, alphaB * outerAlpha);
        vertex(buffer, pose, camera, a0, r, g, bl, alphaA * innerAlpha);
        vertex(buffer, pose, camera, b1, r, g, bl, alphaB * outerAlpha);
        vertex(buffer, pose, camera, b0, r, g, bl, alphaB * innerAlpha);
    }

    /** Quadrilatere en deux triangles, alpha {@code from} du cote p0-p3, {@code to} du cote p1-p2. */
    private static void quad(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             float r, float g, float b, float from, float to) {
        vertex(buffer, pose, camera, p0, r, g, b, from);
        vertex(buffer, pose, camera, p1, r, g, b, to);
        vertex(buffer, pose, camera, p2, r, g, b, to);
        vertex(buffer, pose, camera, p0, r, g, b, from);
        vertex(buffer, pose, camera, p2, r, g, b, to);
        vertex(buffer, pose, camera, p3, r, g, b, from);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 p, float r, float g, float b, float a) {
        buffer.vertex(pose, (float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z))
                .color(r, g, b, Mth.clamp(a, 0, 1)).endVertex();
    }

    private static Vec3 spline(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
        float t2 = t * t, t3 = t2 * t;
        return p1.scale(2).add(p2.subtract(p0).scale(t)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(t2))
                .add(p1.scale(3).subtract(p0).subtract(p2.scale(3)).add(p3).scale(t3)).scale(.5);
    }

    /** Duree de vie (ticks), pied de la traînee fraiche (part de la lame), opacite, coup lourd. */
    private record Style(float life, float inner, float alpha, boolean heavy) {}

    private record Sample(float time, Vec3 base, Vec3 tip, int step) {
        Vec3 at(double along) { return base.add(tip.subtract(base).scale(along)); }
    }
}
