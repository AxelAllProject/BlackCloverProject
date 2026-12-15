package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.particle.TimeParticle;
import com.blackclover.mod.client.render.FrozenTintBufferSource;
import com.blackclover.mod.client.render.TimeEffectRenderer;
import com.blackclover.mod.client.render.TimeHandOrbLayer;
import com.blackclover.mod.client.render.TimeOrbModel;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Rendu client de la Magie du Temps : particules, effets, teinte froide des entites figees, tremblement et flash.
 *
 * <p>ATTENTION : les classes d'abonnement ont des noms uniques dans tout le package. L'EventBus de Forge
 * genere pour chaque methode @SubscribeEvent une classe nommee {@code __<NomSimpleDeLaClasse>_<methode>_<Event>}
 * dans le package de la classe. Deux classes de meme nom simple (ClientEvents.ModBus et TimeClientEvents.ModBus)
 * produisent donc le meme nom genere : le second listener reexecute le code du premier. Ne pas renommer en
 * {@code ModBus} / {@code ForgeBus}.</p>
 */
public final class TimeClientEvents {
    private TimeClientEvents() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class TimeModBus {
        @SubscribeEvent
        public static void registerOrbResources(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) TimeOrbModel::reload);
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.TIME_EFFECT.get(), TimeEffectRenderer::new);
            event.registerEntityRenderer(ModEntities.LIGHT_EFFECT.get(), com.blackclover.mod.client.render.ClientRenderers::lightEffect);
            event.registerEntityRenderer(ModEntities.DARK_EFFECT.get(), com.blackclover.mod.client.render.DarkEffectRenderer::new);
            event.registerEntityRenderer(ModEntities.FLOATING_GRIMOIRE.get(), com.blackclover.mod.client.render.ClientRenderers::floatingGrimoire);
            event.registerEntityRenderer(ModEntities.GUARD.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.SCOUT.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.CAPTAIN.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.CLOVER_KNIGHT.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.BANDIT.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            for (var mage : java.util.List.of(ModEntities.CLOVER_INTERMEDIATE, ModEntities.CLOVER_SENIOR, ModEntities.ICE_DISCIPLE, ModEntities.HOODED_MAGE)) {
                event.registerEntityRenderer(mage.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            }
            event.registerEntityRenderer(ModEntities.ELEMENT_BOLT.get(), com.blackclover.mod.client.render.ElementRenderer::new);
            event.registerEntityRenderer(ModEntities.ELEMENT_FIELD.get(), com.blackclover.mod.client.render.ElementRenderer::new);
            event.registerEntityRenderer(ModEntities.NAMED_BOLT.get(), com.blackclover.mod.client.render.NamedSpellRenderer::new);
            event.registerEntityRenderer(ModEntities.NAMED_FIELD.get(), com.blackclover.mod.client.render.NamedSpellRenderer::new);
            event.registerEntityRenderer(ModEntities.REVCHI.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.HEATH.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.LOTUS.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.MARS.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, true));
            event.registerEntityRenderer(ModEntities.CATHERINE.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.VALTOS.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.SALLY.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, false));
            event.registerEntityRenderer(ModEntities.RADES.get(), context -> com.blackclover.mod.client.render.ClientRenderers.named(context, true));
            event.registerEntityRenderer(ModEntities.UNDEAD.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.RADES_CORPSE.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.LICHT.get(), com.blackclover.mod.client.render.ClientRenderers::npc);
            event.registerEntityRenderer(ModEntities.PATRY.get(), com.blackclover.mod.client.render.ClientRenderers::patry);
            event.registerEntityRenderer(ModEntities.JULIUS.get(), com.blackclover.mod.client.render.ClientRenderers::julius);
            event.registerEntityRenderer(ModEntities.LUCIFERO.get(), com.blackclover.mod.client.render.LuciferoRenderers::boss);
            event.registerEntityRenderer(ModEntities.YAMI.get(), com.blackclover.mod.client.render.ClientRenderers::yami);
            event.registerEntityRenderer(ModEntities.NACHT.get(), com.blackclover.mod.client.render.NachtRenderers::nacht);
            event.registerEntityRenderer(ModEntities.SHADOW_CLONE.get(), com.blackclover.mod.client.render.NachtRenderers::clone);
        }

        @SubscribeEvent
        public static void addHandOrbLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new TimeHandOrbLayer(renderer));
                }
            }
        }

        @SubscribeEvent
        public static void registerParticles(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(ModParticles.TIME_SPARK.get(), s -> new TimeParticle.Provider(s, TimeParticle.Style.SPARK));
            event.registerSpriteSet(ModParticles.TIME_STREAK.get(), s -> new TimeParticle.Provider(s, TimeParticle.Style.STREAK));
            event.registerSpriteSet(ModParticles.AGE_DUST.get(), s -> new TimeParticle.Provider(s, TimeParticle.Style.DUST));
            event.registerSpriteSet(ModParticles.CHRONO_STREAK.get(), s -> new TimeParticle.Provider(s, TimeParticle.Style.CHRONO_STREAK));
            event.registerSpriteSet(ModParticles.CHRONO_FRAGMENT.get(), s -> new TimeParticle.Provider(s, TimeParticle.Style.CHRONO_FRAGMENT));
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("time_flash", (gui, g, partialTick, w, h) -> {
                if (ScreenFx.flash <= 0.01f) return;
                int a = (int) (Math.min(1f, ScreenFx.flash) * 0.65f * 255);
                g.fill(0, 0, w, h, (a << 24) | ScreenFx.flashColor);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class TimeForgeBus {
        private static boolean rendering = false;

        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            TimeHandOrbLayer.renderFirstPerson(event);
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
            ClientFrozen.tick();
            ScreenFx.tick();
        }

        /** Entites figees : rendues avec une teinte froide. */
        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public static void onRenderLiving(RenderLivingEvent.Pre event) {
            if (rendering) return;
            LivingEntity entity = event.getEntity();
            if (!ClientFrozen.isFrozen(entity.getId())) return;
            event.setCanceled(true);
            rendering = true;
            try {
                LivingEntityRenderer renderer = event.getRenderer();
                float yaw = Mth.lerp(event.getPartialTick(), entity.yRotO, entity.getYRot());
                renderer.render(entity, yaw, event.getPartialTick(), event.getPoseStack(),
                        new FrozenTintBufferSource(event.getMultiBufferSource()), event.getPackedLight());
            } finally {
                rendering = false;
            }
        }

        /** Tremblement d'ecran. */
        @SubscribeEvent
        public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
            if (ScreenFx.shakeTicks <= 0 || !BCConfig.SCREEN_SHAKE.get()) return;
            float t = (float) (ScreenFx.shakeTicks - event.getPartialTick()) / Math.max(1, ScreenFx.shakeTotal);
            float k = ScreenFx.shake * Math.max(0, t) * BCConfig.SHAKE_INTENSITY.get().floatValue();
            double time = (Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0) + event.getPartialTick();
            event.setYaw(event.getYaw() + (float) (Math.sin(time * 2.7) * k));
            event.setPitch(event.getPitch() + (float) (Math.cos(time * 3.3) * k * 0.8));
            event.setRoll(event.getRoll() + (float) (Math.sin(time * 4.1) * k * 0.6));
        }

        /** Arret sur image a l'impact : coup de zoom bref. */
        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov event) {
            if (ScreenFx.hitstopTicks <= 0 || !BCConfig.SCREEN_SHAKE.get()) return;
            float t = ScreenFx.hitstopTicks / (float) Math.max(1, ScreenFx.hitstopTotal);
            event.setFOV(event.getFOV() * (1 - 0.1 * t * BCConfig.SHAKE_INTENSITY.get()));
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientFrozen.clear();
            ScreenFx.clear();
        }
    }
}
