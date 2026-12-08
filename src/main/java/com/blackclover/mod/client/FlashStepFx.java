package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.DashAfterimages;
import com.blackclover.mod.combat.FlashStep;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.FlashStepPacket;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.event.GeoRenderEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rendu des teleportations, le meme pour tous les personnages : le corps est masque pendant le trajet, un
 * faisceau large de traits de vitesse file du depart a l'arrivee (0,7 s), une traine lumineuse reste sur le trajet,
 * une image remanente reste la ou etait le corps, un eclair et une gerbe d'etincelles marquent le depart, un eclair
 * et une onde de poussiere l'arrivee. Les
 * traits sont modelises dans Blender ({@code tools/cinematic/build_combat_fx.py}).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class FlashStepFx {
    /** Duree des traits de vitesse, en ticks. */
    private static final int LIFE = 14;
    /** Epaisseur du faisceau : assez large pour se lire de loin, en combat entre PNJ. */
    private static final double WIDTH = 2.6;
    /** Centre des traits au-dessus des pieds : mi-hauteur d'un corps. */
    private static final double HEIGHT = .9;
    /** Blanc a peine bleute, commun a tous. */
    private static final int COLOR = 0xEAF2FF;
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(.92f, .95f, 1f), .7f);
    private static final VolumeMesh LINES = VolumeMesh.of("speed_lines");
    private static final double RANGE = 64;
    private static final Map<Integer, Long> HIDDEN = new HashMap<>();
    private static final List<Streak> STREAKS = new ArrayList<>();

    private FlashStepFx() {}

    public static void receive(FlashStepPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (packet.hide() > 0) HIDDEN.put(packet.entityId(), now + packet.hide());
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(packet.to()) > RANGE * RANGE) return;
        boolean moved = packet.from().distanceToSqr(packet.to()) >= .25;
        if (moved) {
            STREAKS.add(new Streak(packet.from(), packet.to(), now));
            if (STREAKS.size() > 32) STREAKS.remove(0);
        }
        if (!(mc.level.getEntity(packet.entityId()) instanceof LivingEntity entity)) return;
        // Esquive et vacillement laissent une image du corps a l'endroit quitte ; le dash a deja les siennes.
        if (packet.kind() != FlashStep.Kind.DASH && BCConfig.DASH_AFTERIMAGES.get()) {
            DashAfterimages.post(entity, packet.from(), COLOR, 12, .8f);
        }
        int amount = switch (mc.options.particles().get()) {
            case ALL -> 16;
            case DECREASED -> 8;
            case MINIMAL -> 0;
        };
        dust(mc, entity, packet.from(), amount);
        if (moved) dust(mc, entity, packet.to(), amount / 2);
        if (amount == 0 || !moved && packet.kind() == FlashStep.Kind.DASH) return;
        // Eclair au depart et onde a l'arrivee : la teleportation se voit meme de loin, entre deux PNJ.
        mc.level.addParticle(ParticleTypes.FLASH, packet.from().x, packet.from().y + HEIGHT, packet.from().z, 0, 0, 0);
        sparks(mc, packet.from(), amount);
        ring(mc, moved ? packet.to() : packet.from(), amount);
        if (moved) {
            trail(mc, packet.from(), packet.to());
            mc.level.addParticle(ParticleTypes.FLASH, packet.to().x, packet.to().y + HEIGHT, packet.to().z, 0, 0, 0);
        }
    }

    /** Gerbe d'etincelles qui jaillit du corps au depart. */
    private static void sparks(Minecraft mc, Vec3 at, int amount) {
        RandomSource random = mc.level.random;
        for (int i = 0; i < amount; i++) {
            double angle = Math.PI * 2 * i / amount;
            mc.level.addParticle(ParticleTypes.END_ROD, at.x, at.y + HEIGHT, at.z,
                    Math.cos(angle) * .22, (random.nextDouble() - .3) * .18, Math.sin(angle) * .22);
        }
    }

    /** Traine lumineuse sur tout le trajet, qui reste un peu plus d'une seconde : on voit d'ou il est parti. */
    private static void trail(Minecraft mc, Vec3 from, Vec3 to) {
        RandomSource random = mc.level.random;
        double length = from.distanceTo(to);
        int points = (int) Math.min(48, Math.max(4, length * 2.5));
        for (int i = 0; i <= points; i++) {
            Vec3 at = from.lerp(to, i / (double) points);
            mc.level.addParticle(ParticleTypes.END_ROD, at.x + random.nextGaussian() * .08,
                    at.y + HEIGHT + random.nextGaussian() * .12, at.z + random.nextGaussian() * .08,
                    random.nextGaussian() * .005, .004, random.nextGaussian() * .005);
        }
    }

    /** Onde de poussiere qui s'ecarte au sol, en cercle. */
    private static void ring(Minecraft mc, Vec3 at, int amount) {
        for (int i = 0; i < amount; i++) {
            double angle = Math.PI * 2 * i / amount;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            mc.level.addParticle(ParticleTypes.CLOUD, at.x + dx * .4, at.y + .1, at.z + dz * .4, dx * .28, .01, dz * .28);
        }
    }

    /** Petite bouffee de poussiere aux pieds, la ou le corps part et la ou il arrive. */
    private static void dust(Minecraft mc, LivingEntity entity, Vec3 at, int amount) {
        RandomSource random = mc.level.random;
        for (int i = 0; i < amount; i++) {
            double x = at.x + (random.nextDouble() - .5) * entity.getBbWidth();
            double y = at.y + random.nextDouble() * entity.getBbHeight() * .35;
            double z = at.z + (random.nextDouble() - .5) * entity.getBbWidth();
            mc.level.addParticle((i & 1) == 0 ? DUST : ParticleTypes.POOF, x, y, z,
                    random.nextGaussian() * .04, .02, random.nextGaussian() * .04);
        }
    }

    /** Le corps est masque pendant le trajet d'une teleportation. */
    public static boolean hidden(Entity entity) {
        Long until = HIDDEN.get(entity.getId());
        return until != null && entity.level().getGameTime() < until;
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!HIDDEN.isEmpty() && hidden(event.getEntity())) event.setCanceled(true);
    }

    /** Julius et Patry sont rendus par GeckoLib, hors de l'evenement vanilla. */
    @SubscribeEvent
    public static void onRenderGeo(GeoRenderEvent.Entity.Pre event) {
        if (!HIDDEN.isEmpty() && hidden(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        HIDDEN.clear();
        STREAKS.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick();
        HIDDEN.values().removeIf(until -> until < mc.level.getGameTime() - 1);
        STREAKS.removeIf(streak -> time - streak.start > LIFE);
        if (STREAKS.isEmpty() || !LINES.ready()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        BufferBuilder buffer = VolumeMesh.begin();
        for (Streak streak : STREAKS) {
            float elapsed = time - streak.start;
            float age = Mth.clamp(elapsed / LIFE, 0, 1);
            // La tete file jusqu'a l'arrivee en un tick et demi, la queue la rattrape : un trait qui passe.
            float head = Mth.clamp(elapsed / 1.5f, 0, 1);
            float tail = (float) Math.pow(Mth.clamp((elapsed - 1) / (LIFE - 1), 0, 1), .7);
            Vec3 axis = streak.to.subtract(streak.from);
            double length = axis.length();
            Vec3 forward = axis.scale(1 / length);
            Vec3 right = new Vec3(0, 1, 0).cross(forward);
            if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = forward.cross(right);
            float alpha = (float) Math.pow(1 - age, 1.1);
            LINES.draw(buffer, pose, camera, streak.from.add(0, HEIGHT, 0), right, up, forward, WIDTH, WIDTH,
                    tail * length, head * length, 0, COLOR, alpha);
        }
        VolumeMesh.end(buffer);
    }

    private record Streak(Vec3 from, Vec3 to, long start) {}
}
