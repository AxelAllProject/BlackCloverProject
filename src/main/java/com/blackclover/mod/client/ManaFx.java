package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.ManaFxPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rendu commun de la Peau et de la Zone de mana, seulement teinte par la magie du lanceur. La zone est un anneau bas qui
 * suit le relief a son rayon : il se lit de loin, du dedans comme du dehors, sans rien poser devant l'ecran. Le depart
 * d'un sort dans la zone est un petit anneau tourne vers sa cible. La pellicule de la Peau est dessinee par
 * {@link com.blackclover.mod.client.render.ManaFilm}.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ManaFx {
    private static final int SEGMENTS = 96;
    private static final float OPENING = 10, CLOSING = 8, EMERGE = 12, FILM = 9, SHATTER = 16;
    /** Le serveur redonne la zone chaque seconde : au-dela, on l'a perdue de vue. */
    private static final int SILENCE = 45;
    private static final double CURTAIN = 1.7;

    private static final Map<Integer, Zone> ZONES = new HashMap<>();
    private static final Map<Integer, Film> FILMS = new HashMap<>();
    private static final List<Gate> GATES = new ArrayList<>();

    private ManaFx() {}

    public static void play(ManaFxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = now(mc, mc.getFrameTime());
        switch (packet.kind()) {
            case ZONE -> {
                Zone zone = ZONES.get(packet.entity());
                if (zone == null || zone.closed >= 0) ZONES.put(packet.entity(), zone = new Zone(now));
                zone.color = bright(packet.color());
                zone.radius = packet.size();
                zone.heard = now;
            }
            case ZONE_END -> {
                Zone zone = ZONES.get(packet.entity());
                if (zone != null && zone.closed < 0) zone.closed = now;
            }
            case SKIN, SKIN_BREAK -> FILMS.put(packet.entity(),
                    new Film(bright(packet.color()), now, packet.kind() == ManaFxPacket.Kind.SKIN_BREAK));
            case EMERGE -> {
                GATES.add(new Gate(packet.at(), packet.direction(), bright(packet.color()), now));
                if (GATES.size() > 48) GATES.remove(0);
            }
        }
    }

    public static void reset() {
        ZONES.clear();
        FILMS.clear();
        GATES.clear();
    }

    /** Eclat de la pellicule d'un etre, de 1 a l'impact a 0 ; 0 sans impact recent. */
    public static float film(Entity entity, float partialTick) {
        Film film = FILMS.get(entity.getId());
        if (film == null) return 0;
        float age = (now(Minecraft.getInstance(), partialTick) - film.start) / (film.broken ? SHATTER : FILM);
        if (age < 0 || age >= 1) return 0;
        // A la rupture, la pellicule clignote avant de lacher.
        float flicker = film.broken ? .55f + .45f * Mth.sign(Mth.sin(age * 22)) : 1;
        return (1 - age) * (1 - age * .4f) * flicker;
    }

    public static int filmColor(Entity entity) {
        Film film = FILMS.get(entity.getId());
        return film == null ? 0 : film.color;
    }

    /** Une magie sombre resterait illisible : meme teinte, montee a pleine valeur. */
    static int bright(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        float scale = 255f / Math.max(1, Math.max(r, Math.max(g, b)));
        return (int) (r * scale) << 16 | (int) (g * scale) << 8 | (int) (b * scale);
    }

    private static float now(Minecraft mc, float partialTick) { return mc.level == null ? 0 : mc.level.getGameTime() + partialTick; }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            reset();
            return;
        }
        float now = now(mc, 0);
        FILMS.values().removeIf(film -> now - film.start > SHATTER || now < film.start - 2);
        GATES.removeIf(gate -> now - gate.start > EMERGE || now < gate.start - 2);
        ZONES.entrySet().removeIf(entry -> {
            Zone zone = entry.getValue();
            return now - zone.heard > SILENCE || now < zone.start - 2 || zone.closed >= 0 && now - zone.closed > CLOSING
                    || mc.level.getEntity(entry.getKey()) == null;
        });
        ZONES.forEach((id, zone) -> {
            Entity caster = mc.level.getEntity(id);
            zone.ground(mc, caster);
            if (zone.closed >= 0 || now - zone.start < OPENING) return;
            // Quelques poussieres montent de l'anneau : la zone vit, sans nuage devant la vue.
            for (int i = 0; i < 2; i++) {
                int at = mc.level.random.nextInt(SEGMENTS);
                double angle = Mth.TWO_PI * at / SEGMENTS;
                mc.level.addParticle(new DustParticleOptions(new Vector3f((zone.color >> 16 & 255) / 255f,
                                (zone.color >> 8 & 255) / 255f, (zone.color & 255) / 255f), .9f),
                        caster.getX() + Math.cos(angle) * zone.radius, zone.height[at] + mc.level.random.nextDouble() * 1.6,
                        caster.getZ() + Math.sin(angle) * zone.radius, 0, .04, 0);
            }
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ZONES.isEmpty() && GATES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick(), now = now(mc, partial);
        Vec3 camera = event.getCamera().getPosition();
        Brush brush = new Brush(VolumeMesh.begin(), event.getPoseStack().last().pose(), camera);
        ZONES.forEach((id, zone) -> {
            Entity caster = mc.level.getEntity(id);
            if (caster != null && zone.sampled) zone.draw(brush, caster.getPosition(partial), now);
        });
        for (Gate gate : GATES) gate.draw(brush, now);
        // Melange normal : en lumiere additive, une magie violette devient grise sur l'herbe en plein jour.
        RenderSystem.defaultBlendFunc();
        VolumeMesh.end(brush.buffer);
    }

    private static final class Zone {
        private final float start;
        private final double[] height = new double[SEGMENTS];
        private int color;
        private float radius, heard, closed = -1;
        private boolean sampled;
        private int turn;

        private Zone(float start) { this.start = start; }

        /** Un quart de l'anneau par tick suffit a suivre un lanceur qui court. */
        private void ground(Minecraft mc, Entity caster) {
            if (caster == null) return;
            int step = sampled ? 4 : 1;
            for (int i = turn % step; i < SEGMENTS; i += step) {
                double angle = Mth.TWO_PI * i / SEGMENTS;
                double x = caster.getX() + Math.cos(angle) * radius, z = caster.getZ() + Math.sin(angle) * radius;
                var hit = mc.level.clip(new ClipContext(new Vec3(x, caster.getY() + 7, z), new Vec3(x, caster.getY() - 12, z),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, caster));
                // Sans sol proche (vide, lanceur en vol, interieur d'une colline), l'anneau reste a hauteur des pieds.
                double target = hit.getType() == HitResult.Type.MISS || hit.isInside() ? caster.getY() : hit.getLocation().y;
                height[i] = sampled ? Mth.lerp(.6, height[i], target) : target;
            }
            turn++;
            sampled = true;
        }

        private void draw(Brush brush, Vec3 center, float now) {
            float opened = Mth.clamp((now - start) / OPENING, 0, 1);
            float open = 1 - (float) Math.pow(1 - opened, 3);
            float fade = closed < 0 ? 1 : Mth.clamp(1 - (now - closed) / CLOSING, 0, 1);
            double reach = radius * open;
            for (int i = 0; i < SEGMENTS; i++) {
                int j = (i + 1) % SEGMENTS;
                double a = Mth.TWO_PI * i / SEGMENTS, b = Mth.TWO_PI * (i + 1) / SEGMENTS;
                double ya = Mth.lerp(open, center.y, height[i]) + .05, yb = Mth.lerp(open, center.y, height[j]) + .05;
                Vec3 from = new Vec3(center.x + Math.cos(a) * reach, ya, center.z + Math.sin(a) * reach);
                Vec3 to = new Vec3(center.x + Math.cos(b) * reach, yb, center.z + Math.sin(b) * reach);
                float la = flow(a, now), lb = flow(b, now);
                // Rideau bas : plein au sol, rien a hauteur des yeux.
                double ha = CURTAIN * (.55 + .45 * la), hb = CURTAIN * (.55 + .45 * lb);
                brush.quad(from, to, to.add(0, hb, 0), from.add(0, ha, 0), color,
                        .5f * la * fade, .5f * lb * fade, 0, 0);
                // Trait de sol, clair, et sa lueur vers l'interieur.
                Vec3 inA = inward(center, from, .2), inB = inward(center, to, .2);
                brush.quad(from, to, inB, inA, white(color, .35f), .95f * la * fade, .95f * lb * fade, .95f * lb * fade, .95f * la * fade);
                Vec3 farA = inward(center, from, 1.3), farB = inward(center, to, 1.3);
                brush.quad(inA, inB, farB, farA, color, .42f * la * fade, .42f * lb * fade, 0, 0);
            }
        }

        /** Trois arcs plus vifs tournent lentement autour de l'anneau. */
        private static float flow(double angle, float now) {
            double wave = Math.max(0, Math.cos(3 * angle - now * .07));
            return .5f + .5f * (float) Math.pow(wave, 4);
        }

        private static Vec3 inward(Vec3 center, Vec3 point, double width) {
            Vec3 radial = new Vec3(point.x - center.x, 0, point.z - center.z);
            double length = radial.length();
            return length < width ? new Vec3(center.x, point.y, center.z) : point.subtract(radial.scale(width / length));
        }
    }

    private record Film(int color, float start, boolean broken) {}

    /** Depart d'un sort au point vise : deux anneaux face a la cible, qui s'ouvrent et s'effacent. */
    private record Gate(Vec3 at, Vec3 direction, int color, float start) {
        private void draw(Brush brush, float now) {
            float age = Mth.clamp((now - start) / EMERGE, 0, 1);
            float open = 1 - (float) Math.pow(1 - Mth.clamp(age * 2.2f, 0, 1), 3), alpha = (1 - age) * (1 - age);
            Vec3 right = direction.cross(Math.abs(direction.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            Vec3 up = right.cross(direction);
            ring(brush, right, up, .35 + .75 * open, .1, white(color, .6f), alpha, 0);
            ring(brush, right, up, .2 + .75 * open, .55, color, .45f * alpha, 0);
            // Traits courts pousses vers l'avant : d'ou part le sort, et vers ou.
            for (int i = 0; i < 8; i++) {
                double angle = Mth.TWO_PI * i / 8 + start;
                Vec3 radial = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3 side = direction.cross(radial).scale(.035);
                Vec3 from = at.add(radial.scale(.3 + .75 * open)), to = from.add(direction.scale(.4 + 1.1 * open));
                brush.quad(from.subtract(side), from.add(side), to.add(side), to.subtract(side), white(color, .4f),
                        .9f * alpha, .9f * alpha, 0, 0);
            }
        }

        private void ring(Brush brush, Vec3 right, Vec3 up, double radius, double width, int color, float outer, float inner) {
            for (int i = 0; i < 28; i++) {
                Vec3 a = spoke(right, up, i), b = spoke(right, up, i + 1);
                brush.quad(at.add(a.scale(radius)), at.add(b.scale(radius)), at.add(b.scale(Math.max(0, radius - width))),
                        at.add(a.scale(Math.max(0, radius - width))), color, outer, outer, inner, inner);
            }
        }

        private static Vec3 spoke(Vec3 right, Vec3 up, int index) {
            double angle = Mth.TWO_PI * index / 28;
            return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
        }
    }

    private static int white(int color, float share) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        return (int) Mth.lerp(share, r, 255) << 16 | (int) Mth.lerp(share, g, 255) << 8 | (int) Mth.lerp(share, b, 255);
    }

    private record Brush(BufferBuilder buffer, Matrix4f pose, Vec3 camera) {
        private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float aa, float ab, float ac, float ad) {
            vertex(a, color, aa);
            vertex(b, color, ab);
            vertex(c, color, ac);
            vertex(a, color, aa);
            vertex(c, color, ac);
            vertex(d, color, ad);
        }

        private void vertex(Vec3 at, int color, float alpha) {
            buffer.vertex(pose, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha).endVertex();
        }
    }
}
