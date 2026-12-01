package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.DashAfterimages;
import com.blackclover.mod.combat.FlashStep;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.FlashStepPacket;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import java.io.IOException;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import software.bernie.geckolib.event.GeoRenderEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rendu du pas eclair : corps masque pendant le trajet, puis un sillage d'energie en volume, fixe dans le monde,
 * etire du point de depart a celui d'arrivee, avec un eclat cristallin a chaque bout. Les volumes sont modelises
 * dans Blender par {@code tools/cinematic/build_flashstep_assets.py} ; ils tournent sur leur axe et s'eteignent en
 * une demi-seconde, a la couleur de la magie du combattant.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class FlashStepFx {
    private static final int LIFE = 10;
    private static final int THIN_LIFE = 6;
    /** Hauteur du sillage au-dessus des pieds : a la poitrine. */
    private static final double HEIGHT = .9;
    private static final Gson GSON = new Gson();
    private static final ResourceLocation STREAK_MESH =
            ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/flash_streak.json");
    private static final ResourceLocation BURST_MESH =
            ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/flash_burst.json");
    private static float[] streakMesh;
    private static float[] burstMesh;
    private static final double RANGE = 64;
    private static final Map<Integer, Long> HIDDEN = new HashMap<>();
    private static final List<Streak> STREAKS = new ArrayList<>();

    private FlashStepFx() {}

    public static void receive(FlashStepPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (packet.hide() > 0) HIDDEN.put(packet.entityId(), now + packet.hide());
        if (packet.from().distanceToSqr(packet.to()) >= .25
                && mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(packet.to()) < RANGE * RANGE) {
            STREAKS.add(new Streak(packet.from(), packet.to(), packet.matter().color,
                    packet.kind() == FlashStep.Kind.DODGE, now));
            if (STREAKS.size() > 32) STREAKS.remove(0);
        }
        if (packet.kind() != FlashStep.Kind.DASH) dissolve(mc, packet);
    }

    /** Esquive : images remanentes posees, et fragments de magie la ou le corps se dissout et se reforme. */
    private static void dissolve(Minecraft mc, FlashStepPacket packet) {
        if (!(mc.level.getEntity(packet.entityId()) instanceof LivingEntity entity)
                || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(packet.to()) > RANGE * RANGE) return;
        boolean jump = packet.kind() == FlashStep.Kind.DODGE;
        if (BCConfig.DASH_AFTERIMAGES.get()) {
            if (jump) for (int i = 0; i < 3; i++) {
                DashAfterimages.post(entity, packet.from().lerp(packet.to(), i / 3.0), packet.matter().color, 5 + i, .6f - .12f * i);
            } else DashAfterimages.post(entity, packet.from(), packet.matter().color, 5, .55f);
        }
        int amount = switch (mc.options.particles().get()) {
            case ALL -> 14;
            case DECREASED -> 7;
            case MINIMAL -> 0;
        };
        burst(mc, entity, packet.from(), packet.matter(), jump ? amount : amount * 2 / 3);
        if (jump) burst(mc, entity, packet.to(), packet.matter(), amount / 2);
    }

    private static void burst(Minecraft mc, LivingEntity entity, Vec3 at, FlashStep.Matter matter, int amount) {
        RandomSource random = mc.level.random;
        ParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(matter.color).toVector3f(), .8f);
        ParticleOptions spark = switch (matter) {
            case LIGHT -> ParticleTypes.END_ROD;
            case TIME -> ParticleTypes.WAX_ON;
            case SWORD -> ParticleTypes.CRIT;
            case DARK -> ParticleTypes.SMOKE;
            case NEUTRAL -> ParticleTypes.POOF;
        };
        for (int i = 0; i < amount; i++) {
            double x = at.x + (random.nextDouble() - .5) * entity.getBbWidth();
            double y = at.y + random.nextDouble() * entity.getBbHeight();
            double z = at.z + (random.nextDouble() - .5) * entity.getBbWidth();
            mc.level.addParticle((i & 1) == 0 ? dust : spark, x, y, z,
                    random.nextGaussian() * .03, matter == FlashStep.Matter.DARK ? -.02 : .04, random.nextGaussian() * .03);
        }
    }

    /** Le corps est masque pendant le trajet d'un pas eclair. */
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
        if (STREAKS.isEmpty()) return;

        if (streakMesh == null || burstMesh == null) return;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (Streak streak : STREAKS) {
            float elapsed = time - streak.start;
            float age = Mth.clamp(elapsed / (streak.thin ? THIN_LIFE : LIFE), 0, 1);
            float alpha = (float) Math.pow(1 - age, 1.4);
            // Le sillage jaillit du depart vers l'arrivee en deux ticks, tourne sur son axe puis s'amincit.
            float reveal = Mth.clamp(elapsed / 2, 0, 1);
            float width = (streak.thin ? .3f : .95f) * (1 - .55f * age);
            Vec3 axis = streak.to.subtract(streak.from);
            Vec3 forward = axis.normalize();
            Vec3 right = new Vec3(0, 1, 0).cross(forward);
            if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = forward.cross(right);
            Vec3 base = streak.from.add(0, HEIGHT, 0);
            mesh(buffer, pose, camera, streakMesh, base, right, up, forward, width, width, axis.length() * reveal,
                    elapsed * .55f, streak.color, alpha);
            // Eclats : petit au depart, large a l'arrivee, qui s'ouvrent puis s'eteignent.
            float open = 1 - (float) Math.pow(1 - Mth.clamp(age * 1.7f, 0, 1), 3);
            // L'eclat est a plat (anneau horizontal, pointes vers le haut) : il tourne autour de la verticale.
            float yaw = (float) Math.atan2(forward.x, forward.z);
            Vec3 vertical = new Vec3(0, 1, 0);
            float burstAlpha = (float) Math.pow(1 - age, 2);
            float arrival = .35f + 1.25f * open;
            float turn = yaw + elapsed * .2f;
            if (streak.thin) {
                // Esquive : un fil, puis une onde basse la ou le corps se reforme. Rien au depart.
                float wave = .2f + .6f * open;
                mesh(buffer, pose, camera, burstMesh, streak.to.add(0, .06, 0), flat(turn, 0), vertical, flat(turn, 1),
                        wave, .06, wave, 0, streak.color, burstAlpha * .6f);
                continue;
            }
            mesh(buffer, pose, camera, burstMesh, streak.to.add(0, HEIGHT, 0), flat(turn, 0), vertical, flat(turn, 1),
                    arrival, arrival * .8f, arrival, 0, streak.color, burstAlpha);
            float departure = .25f + .6f * open;
            float back = yaw - elapsed * .2f;
            mesh(buffer, pose, camera, burstMesh, base, flat(back, 0), vertical, flat(back, 1),
                    departure, departure * .8f, departure, 0, streak.color, burstAlpha * .7f);
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Axe horizontal tourne de {@code yaw} : 0 pour la droite, 1 pour l'avant. */
    private static Vec3 flat(float yaw, int axis) {
        return axis == 0 ? new Vec3(Math.cos(yaw), 0, -Math.sin(yaw)) : new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
    }

    /**
     * Pose un maillage modelise dans Blender dans le repere {@code right, up, forward} : x et y sont mis a
     * l'echelle de {@code width}, z de {@code length}, et tournes de {@code spin} autour de l'axe. La lueur du
     * sommet et un lisere face a la camera eclairent la couleur de la magie.
     */
    private static void mesh(BufferBuilder buffer, Matrix4f pose, Vec3 camera, float[] mesh, Vec3 origin, Vec3 right,
                             Vec3 up, Vec3 forward, double width, double height, double length, float spin, int color,
                             float alpha) {
        if (alpha <= .01f || length <= .01) return;
        float cos = Mth.cos(spin), sin = Mth.sin(spin);
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        double ox = origin.x - camera.x, oy = origin.y - camera.y, oz = origin.z - camera.z;
        for (int i = 0; i < mesh.length; i += 7) {
            float mx = mesh[i] * cos - mesh[i + 1] * sin, my = mesh[i] * sin + mesh[i + 1] * cos;
            float nx = mesh[i + 3] * cos - mesh[i + 4] * sin, ny = mesh[i + 3] * sin + mesh[i + 4] * cos;
            double px = ox + right.x * mx * width + up.x * my * height + forward.x * mesh[i + 2] * length;
            double py = oy + right.y * mx * width + up.y * my * height + forward.y * mesh[i + 2] * length;
            double pz = oz + right.z * mx * width + up.z * my * height + forward.z * mesh[i + 2] * length;
            double wx = right.x * nx + up.x * ny + forward.x * mesh[i + 5];
            double wy = right.y * nx + up.y * ny + forward.y * mesh[i + 5];
            double wz = right.z * nx + up.z * ny + forward.z * mesh[i + 5];
            double distance = Math.sqrt(px * px + py * py + pz * pz) + 1.0e-4;
            float facing = (float) Math.abs((wx * px + wy * py + wz * pz) / distance);
            float glow = mesh[i + 6];
            float bright = (.45f + .55f * glow) * (.65f + .75f * (1 - facing));
            // Les parties les plus lumineuses tirent vers le blanc, comme un coeur d'energie.
            float white = .35f * glow;
            buffer.vertex(pose, (float) px, (float) py, (float) pz)
                    .color(Math.min(1, (r + (1 - r) * white) * bright), Math.min(1, (g + (1 - g) * white) * bright),
                            Math.min(1, (b + (1 - b) * white) * bright), alpha)
                    .endVertex();
        }
    }

    private static void load(ResourceManager resources) {
        streakMesh = read(resources, STREAK_MESH);
        burstMesh = read(resources, BURST_MESH);
    }

    private static float[] read(ResourceManager resources, ResourceLocation file) {
        try (var reader = resources.openAsReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            float[] triangles = GSON.fromJson(json.get("triangles"), float[].class);
            return triangles.length % 21 == 0 ? triangles : null;
        } catch (IOException | RuntimeException failure) {
            BlackClover.LOGGER.warn("Maillage du pas eclair introuvable : {}", file, failure);
            return null;
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Loader {
        private Loader() {}

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) FlashStepFx::load);
        }
    }

    private record Streak(Vec3 from, Vec3 to, int color, boolean thin, long start) {}
}
