package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatAction.Reaction;
import com.blackclover.mod.config.BCConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Effets de mouvement des combats, les memes pour tous (GUIDE_02, section 6.1 bis) : un anneau d'air la ou un corps
 * prend son appui, et une trainee a la couleur de sa magie derriere tout corps qui bondit, plonge, dashe ou se fait
 * projeter. Fixe dans le monde, vue par tous les temoins.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class AerialFx {
    private static final double RANGE = 64;
    /** Duree de vie de la trainee, en ticks, et largeur a sa tete, en blocs. */
    private static final float LIFE = 9;
    private static final double WIDTH = .34;
    /** Vitesse, en blocs par tick, a partir de laquelle un corps laisse une trainee. */
    private static final double SPEED = .38;
    private static final int AIR = 0xEAF2FF, THROWN = 0xC9CED6;
    private static final Map<Integer, Path> PATHS = new HashMap<>();

    private AerialFx() {}

    /** Depart d'un bond, d'un Plongeon ou d'une projection : anneau d'air et poussiere aux pieds. */
    static void onPose(LivingEntity entity, int slot) {
        if (slot != Reaction.LEAP.slot() && slot != Reaction.BACKFLIP.slot() && slot != CombatAction.PLUNGE.slot()) return;
        Minecraft mc = Minecraft.getInstance();
        if (BCConfig.COMBAT_EFFECTS.get() <= 0 || mc.level == null) return;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position()) > RANGE * RANGE) return;
        boolean plunge = slot == CombatAction.PLUNGE.slot();
        ImpactBurstFx.ring(entity.position().add(0, plunge ? .5 : .1, 0), plunge ? CombatColors.of(entity, AIR) : AIR, plunge ? 1.7 : 2.3);
        int amount = switch (mc.options.particles().get()) {
            case ALL -> 12;
            case DECREASED -> 6;
            case MINIMAL -> 0;
        };
        for (int i = 0; i < amount; i++) {
            double angle = Math.PI * 2 * i / amount;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            mc.level.addParticle(ParticleTypes.CLOUD, entity.getX() + dx * .4, entity.getY() + .1, entity.getZ() + dz * .4,
                    dx * .2, .02, dz * .2);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        if (BCConfig.COMBAT_EFFECTS.get() > 0) {
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof LivingEntity living) || living.isInvisible() || living.distanceToSqr(eye) > RANGE * RANGE) continue;
                Vec3 at = middle(living);
                Vec3 before = new Vec3(living.xOld, living.yOld + living.getBbHeight() * .5, living.zOld);
                double speed = at.distanceTo(before);
                Integer color = speed < SPEED || speed > 6 ? null : color(living);
                Path path = PATHS.get(living.getId());
                if (color == null) {
                    if (path != null) path.live = false;
                    continue;
                }
                if (path == null) PATHS.put(living.getId(), path = new Path(living));
                if (!path.live) path.points.addLast(new Point(before, now - 1, true));
                path.color = color;
                path.live = true;
                path.points.addLast(new Point(at, now, false));
            }
        }
        PATHS.values().forEach(path -> path.points.removeIf(point -> now - point.time > LIFE));
        PATHS.values().removeIf(path -> path.points.isEmpty());
    }

    /** Teinte de la trainee, ou {@code null} si ce corps ne bouge pas pour un motif de combat. */
    private static Integer color(LivingEntity entity) {
        if (FlashStepFx.hidden(entity)) return null;
        CombatClient.Frame frame = CombatClient.frame(entity, 0);
        if (frame != null) {
            if (frame.step() == Reaction.LAUNCHED.slot()) return THROWN;
            return CombatColors.of(entity, AIR);
        }
        return DashFx.afterimageAlpha(entity) > 0 || RunPoses.running(entity) ? CombatColors.of(entity, AIR) : null;
    }

    private static Vec3 middle(LivingEntity entity) { return entity.position().add(0, entity.getBbHeight() * .5, 0); }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { PATHS.clear(); }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || PATHS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        float now = mc.level.getGameTime() + event.getPartialTick();
        boolean own = mc.options.getCameraType().isFirstPerson();
        BufferBuilder buffer = VolumeMesh.begin();
        RenderSystem.defaultBlendFunc();
        for (Path path : PATHS.values()) {
            if (own && path.entity == mc.getCameraEntity()) continue;
            draw(buffer, pose, camera, path, now, event.getPartialTick());
        }
        VolumeMesh.end(buffer);
    }

    /** Ruban tourne vers la camera : large et clair a la tete, nul a la queue. */
    private static void draw(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Path path, float now, float delta) {
        Point last = null;
        for (Point point : path.points) {
            if (last != null && !point.first) {
                // Le dernier troncon suit le corps entre deux ticks, sans le devancer.
                boolean head = path.live && point == path.points.peekLast();
                Vec3 to = head ? last.at.lerp(point.at, delta) : point.at;
                Vec3 along = to.subtract(last.at);
                if (along.lengthSqr() > 1.0e-4) {
                    Vec3 side = along.cross(camera.subtract(to)).normalize();
                    float a = weight(last.time, now), b = weight(head ? now - 1 : point.time, now);
                    band(buffer, pose, camera, last.at, to, side, a, b, WIDTH, path.color, .5f);
                    band(buffer, pose, camera, last.at, to, side, a, b, WIDTH * .3, 0xFFFFFF, .6f);
                }
            }
            last = point;
        }
    }

    private static float weight(float time, float now) { return Mth.clamp(1 - (now - 1 - time) / LIFE, 0, 1); }

    private static void band(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 from, Vec3 to, Vec3 side, float a, float b,
                             double width, int color, float alpha) {
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 edgeA = from.add(side.scale(sign * width * a)), edgeB = to.add(side.scale(sign * width * b));
            vertex(buffer, pose, camera, from, color, alpha * a * a);
            vertex(buffer, pose, camera, to, color, alpha * b * b);
            vertex(buffer, pose, camera, edgeB, color, 0);
            vertex(buffer, pose, camera, from, color, alpha * a * a);
            vertex(buffer, pose, camera, edgeB, color, 0);
            vertex(buffer, pose, camera, edgeA, color, 0);
        }
    }

    private static void vertex(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 at, int color, float alpha) {
        buffer.vertex(pose, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (alpha * 255)).endVertex();
    }

    private record Point(Vec3 at, long time, boolean first) {}

    private static final class Path {
        final LivingEntity entity;
        final Deque<Point> points = new ArrayDeque<>();
        int color;
        boolean live;

        Path(LivingEntity entity) { this.entity = entity; }
    }
}
