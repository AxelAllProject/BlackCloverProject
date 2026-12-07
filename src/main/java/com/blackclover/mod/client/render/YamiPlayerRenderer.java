package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientAppearance;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DarkFx;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.config.BCClientConfig;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3d;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Apparence A : le modele GeckoLib de Yami a la place du skin. Il prend tout le rendu a la troisieme
 * personne (melee, sorts, ruee d'Epic Fight), pour qu'un seul rendu dessine le joueur a la fois.
 */
public final class YamiPlayerRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, YamiPlayerRenderer.YamiBody> {
    private static final String[] COMBAT_BONES = {"body", "arm_left", "arm_right", "leg_left", "leg_right", "weapon"};
    private static final Map<Integer, Tip> TIPS = new HashMap<>();
    private static YamiPlayerRenderer instance;

    /** Pointe et garde relevees au dernier rendu ; {@code tick} : instant du rendu, en nanosecondes. */
    private record Tip(Vec3 offset, Vec3 base, long tick) {}

    /** Epaule du sabre dans le modele, en blocs : a gauche du torse (os arm_right, pivot x = -5) et a 23 pixels. */
    private static final double SHOULDER_SIDE = 5 / 16d * .94, SHOULDER_HEIGHT = 1.42;

    private YamiPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new YamiModel(), new YamiBody());
        addRenderLayer(new HeldItems(this));
    }

    /** Ce joueur est-il dessine avec le modele de Yami, a cet instant et pour cet observateur ? */
    public static boolean replaces(Player player) {
        return instance != null && BCClientConfig.YAMI_APPEARANCE.get() && ClientAppearance.isYami(player.getId())
                && !player.isSpectator();
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class YamiRenderSetup {
        @SubscribeEvent
        public static void create(EntityRenderersEvent.AddLayers event) {
            instance = new YamiPlayerRenderer(event.getContext());
            DarkFx.setBladeLocator(new DarkFx.BladeLocator() {
                @Override public Vec3 tip(LivingEntity caster, float partialTick) { return YamiPlayerRenderer.tip(caster, partialTick, false); }

                @Override public Vec3 base(LivingEntity caster, float partialTick) { return YamiPlayerRenderer.tip(caster, partialTick, true); }

                @Override public Vec3 shoulder(LivingEntity caster, float partialTick) {
                    return YamiPlayerRenderer.shoulder(caster, partialTick);
                }
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class YamiRenderEvents {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void replace(RenderPlayerEvent.Pre event) {
            if (!(event.getEntity() instanceof AbstractClientPlayer player) || !replaces(player)) return;
            event.setCanceled(true);
            MultiBufferSource buffers = event.getMultiBufferSource();
            // La teinte du gel est branchee sur RenderLivingEvent, que ce rendu n'emet pas.
            if (ClientFrozen.isFrozen(player.getId())) buffers = new FrozenTintBufferSource(buffers);
            float yaw = Mth.lerp(event.getPartialTick(), player.yRotO, player.getYRot());
            instance.render(player, yaw, event.getPartialTick(), event.getPoseStack(), buffers, event.getPackedLight());
        }
    }

    /** Pointe (ou garde) de la lame vue a la derniere image, ou null si ce rendu ne dessine pas le lanceur. */
    static Vec3 tip(LivingEntity caster, float partialTick, boolean base) {
        Tip tip = TIPS.get(caster.getId());
        if (tip == null || !(caster instanceof Player player) || !replaces(player)
                || System.nanoTime() - tip.tick() > 250_000_000L) return null;
        if (base && tip.base() == null) return null;
        return caster.getPosition(partialTick).add(base ? tip.base() : tip.offset());
    }

    /**
     * Epaule qui tient le sabre, d'apres l'orientation du corps ; null si ce rendu ne dessine pas le lanceur. La
     * position suivie de l'os arm_right sort du mauvais cote du torse : elle n'est pas utilisable ici.
     */
    private static Vec3 shoulder(LivingEntity caster, float partialTick) {
        if (!(caster instanceof Player player) || !replaces(player)) return null;
        float yaw = Mth.rotLerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD;
        // A gauche du corps : vers +X quand il regarde vers +Z.
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        return caster.getPosition(partialTick).add(left.scale(SHOULDER_SIDE)).add(0, SHOULDER_HEIGHT, 0);
    }

    private static boolean drawn(Player player) {
        DarkPoses.Frame frame = DarkPoses.frame(player, Minecraft.getInstance().getFrameTime());
        return frame == null ? player.getMainHandItem().is(ModItems.YAMI_KATANA.get()) : frame.blade();
    }

    @Override
    public void preRender(PoseStack pose, YamiBody body, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        super.preRender(pose, body, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        // Les os sont partages par tous les joueurs : l'etat se repose a chaque rendu. Jamais deux lames.
        boolean drawn = drawn(currentEntity);
        model.getBone("weapon").ifPresent(bone -> bone.setHidden(!drawn));
        model.getBone("katana_hilt").ifPresent(bone -> bone.setHidden(drawn));
        // La cape suit l'emplacement du torse : visible tant que la Cape du Taureau noir y est portee.
        boolean caped = com.blackclover.mod.item.YamiBullCape.worn(currentEntity);
        model.getBone("cape").ifPresent(bone -> bone.setHidden(!caped));
        model.getBone("blade_tip").ifPresent(bone -> bone.setTrackingMatrices(true));
        model.getBone("blade_base").ifPresent(bone -> bone.setTrackingMatrices(true));
    }

    @Override
    public void render(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(player, yaw, partialTick, pose, buffers, light);
        if (TIPS.size() > 64) TIPS.clear();
        getGeoModel().getBone("blade_tip").ifPresent(bone -> {
            Vector3d at = bone.getLocalPosition();
            Vec3 base = getGeoModel().getBone("blade_base").map(b -> {
                Vector3d p = b.getLocalPosition();
                return new Vec3(p.x, p.y, p.z);
            }).orElse(null);
            TIPS.put(player.getId(), new Tip(new Vec3(at.x, at.y, at.z), base, System.nanoTime()));
        });
    }

    /** Nage et elytres : memes bascules que le rendu vanilla du joueur. */
    @Override
    protected void applyRotations(YamiBody body, PoseStack pose, float age, float yaw, float partialTick) {
        super.applyRotations(body, pose, age, yaw, partialTick);
        AbstractClientPlayer player = currentEntity;
        float swim = player.getSwimAmount(partialTick);
        if (player.isFallFlying()) {
            float ticks = player.getFallFlyingTicks() + partialTick;
            if (!player.isAutoSpinAttack()) {
                pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(ticks * ticks / 100, 0, 1) * (-90 - player.getXRot())));
            }
        } else if (swim > 0) {
            float pitch = player.isInWater() ? -90 - player.getXRot() : -90;
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0, pitch)));
            if (player.isVisuallySwimming()) pose.translate(0, -1, .3);
        }
    }

    /** Un seul objet anime pour tous les joueurs ; GeckoLib garde un etat par identifiant d'entite. */
    public static final class YamiBody implements GeoReplacedEntity {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
        private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
        private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
        private static final RawAnimation DASH = RawAnimation.begin().thenPlayAndHold("animation.dash");
        private static final Map<String, RawAnimation> SPELLS = new HashMap<>();
        /** Debut de la derniere pose jouee, par joueur : un meme clip relance doit repartir du debut. */
        private static final Map<Integer, Long> STARTED = new HashMap<>();

        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType() { return EntityType.PLAYER; }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "main", 4, YamiBody::animate));
        }

        private static PlayState animate(AnimationState<YamiBody> state) {
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return PlayState.STOP;
            AnimationController<YamiBody> controller = state.getController();
            DarkPoses.Frame frame = DarkPoses.frame(player, state.getPartialTick());
            if (frame != null) {
                // Sans transition : elle retarderait le contact, qui suit les ticks du serveur.
                controller.transitionLength(0);
                if (STARTED.size() > 64) STARTED.clear();
                Long previous = STARTED.put(player.getId(), frame.start());
                if (previous == null || previous != frame.start()) controller.forceAnimationReset();
                return state.setAndContinue(spell(frame.clip()));
            }
            controller.transitionLength(4);
            if (EpicFightMobilityRenderer.dashing(player)) return state.setAndContinue(DASH);
            if (!player.onGround() && !player.isPassenger() && !player.isInWater() && !player.onClimbable()) {
                return state.setAndContinue(AIR);
            }
            return state.setAndContinue(state.getLimbSwingAmount() > .1f && !player.isPassenger() ? WALK : IDLE);
        }

        private static RawAnimation spell(String clip) {
            // Charge et maintien forment une seule animation : le passage se fait au tick 40.
            if (clip.equals("dimension_slash_charge") || clip.equals("dimension_slash_hold")) {
                return SPELLS.computeIfAbsent("charge", unused -> RawAnimation.begin()
                        .then("animation.dimension_slash_charge", Animation.LoopType.PLAY_ONCE)
                        .thenLoop("animation.dimension_slash_hold"));
            }
            return SPELLS.computeIfAbsent(clip, name -> RawAnimation.begin().thenPlayAndHold("animation." + name));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final class YamiModel extends BCGeoModel<YamiBody> {
        private static final String[] KATANA_BONES = {"root", "body", "head", "arm_right", "forearm_right", "weapon",
                "arm_left", "forearm_left", "leg_right", "leg_left"};
        /** Derniere pose de katana affichee, par joueur : depart du fondu quand le coup suivant coupe celui-ci. */
        private static final Map<Integer, KatanaPose> KATANA = new HashMap<>();

        YamiModel() { super("yami_sukehiro", "entity", true); }

        @Override
        public void setCustomAnimations(YamiBody body, long instanceId, AnimationState<YamiBody> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return;
            float partialTick = state.getPartialTick();
            DarkPoses.Frame spell = DarkPoses.frame(player, partialTick);
            if (spell == null) {
                melee(player, partialTick);
                swing(player, partialTick);
            } else if (!spell.legs()) {
                float stride = Mth.cos(state.getLimbSwing() * .6662f) * 1.4f * state.getLimbSwingAmount();
                rotate("leg_right", -stride, 0, 0);
                rotate("leg_left", stride, 0, 0);
            }
            if (player.isPassenger()) {
                rotate("leg_right", 1.41f, .31f, -.08f);
                rotate("leg_left", 1.41f, -.31f, .08f);
            } else if (player.isCrouching() && spell == null) {
                CoreGeoBone torso = getAnimationProcessor().getBone("body");
                if (torso != null) torso.setRotX(torso.getRotX() - .35f);
            }
        }

        /** Clips de melee partages. Le rig de Yami est le miroir de celui de Patry : Y et Z changent de signe. */
        private void melee(Player player, float partialTick) {
            CombatClient.Frame frame = CombatClient.frame(player, partialTick);
            if (katana(player, frame, partialTick)) return;
            CombatAnimations.Clip clip = frame == null ? null : CombatAnimations.clip(frame.style(), frame.step());
            if (clip == null) return;
            for (String name : COMBAT_BONES) {
                CoreGeoBone bone = getAnimationProcessor().getBone(name);
                if (bone == null) continue;
                var rotation = clip.sample(name, frame.progress());
                rotate(name, Mth.lerp(frame.blend(), bone.getRotX(), -rotation.x),
                        Mth.lerp(frame.blend(), bone.getRotY(), rotation.y),
                        Mth.lerp(frame.blend(), bone.getRotZ(), -rotation.z));
            }
        }

        /**
         * Combo d'epee : clips katana_* de Yami, sur tous ses os, coudes compris. Un coup qui en coupe un autre part
         * de la pose deja affichee et la rejoint en quelques ticks : l'enchainement reste d'un seul trait.
         */
        private boolean katana(Player player, CombatClient.Frame frame, float partialTick) {
            YamiKatanaClips.Clip clip = YamiKatanaClips.clip(frame);
            if (clip == null) return false;
            float time = clip.time(frame.progress());
            float now = player.level().getGameTime() + partialTick;
            KatanaPose last = KATANA.get(player.getId());
            if (last == null || last.step != frame.step() || frame.progress() + .15f < last.progress) {
                float[][] origin = last != null && now - last.time < 3 ? last.pose : null;
                last = new KatanaPose(frame.step(), now, origin);
                KATANA.put(player.getId(), last);
                if (KATANA.size() > 64) KATANA.keySet().removeIf(id -> id != player.getId());
            }
            int blendTicks = Math.max(1, BCConfig.COMBAT_BLEND.get() + 1);
            float fade = last.origin == null ? 0 : 1 - Mth.clamp((now - last.start) / blendTicks, 0, 1);
            fade = fade * fade * (3 - 2 * fade);
            float[][] pose = new float[KATANA_BONES.length][];
            for (int i = 0; i < KATANA_BONES.length; i++) {
                float[] rotation = clip.rotation(KATANA_BONES[i], time);
                float[] position = clip.position(KATANA_BONES[i], time);
                float[] scale = clip.scale(KATANA_BONES[i], time);
                float[] p = {0, 0, 0, 0, 0, 0, 1, 1, 1};
                if (rotation != null) System.arraycopy(rotation, 0, p, 0, 3);
                if (position != null) System.arraycopy(position, 0, p, 3, 3);
                if (scale != null) System.arraycopy(scale, 0, p, 6, 3);
                float[] from = last.origin == null ? null : last.origin[i];
                if (from != null && fade > 0) {
                    // Orientation melangee au plus court, pas angle par angle : deux jeux d'angles d'Euler peuvent
                    // decrire la meme pose (fin du tour complet a 360 degres, autre solution du poignet).
                    Vector3f r = slerp(p[0], p[1], p[2], from[0], from[1], from[2], fade);
                    p[0] = r.x;
                    p[1] = r.y;
                    p[2] = r.z;
                    for (int k = 3; k < 9; k++) p[k] += (from[k] - p[k]) * fade;
                }
                pose[i] = p;
                apply(KATANA_BONES[i], p, rotation != null, position != null, scale != null || from != null && fade > 0,
                        frame.blend());
            }
            last.pose = pose;
            last.time = now;
            last.progress = frame.progress();
            return true;
        }

        private void apply(String name, float[] p, boolean rotates, boolean moves, boolean scales, float blend) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) return;
            if (name.equals("head")) {
                // S'ajoute au regard deja pose par BCGeoModel.
                bone.setRotX(bone.getRotX() + blend * p[0]);
                bone.setRotY(bone.getRotY() + blend * p[1]);
                bone.setRotZ(bone.getRotZ() + blend * p[2]);
                return;
            }
            var rest = bone.getInitialSnapshot();
            if (rotates) {
                Vector3f r = slerp(bone.getRotX(), bone.getRotY(), bone.getRotZ(),
                        rest.getRotX() + p[0], rest.getRotY() + p[1], rest.getRotZ() + p[2], blend);
                bone.setRotX(r.x);
                bone.setRotY(r.y);
                bone.setRotZ(r.z);
            }
            if (moves) {
                bone.setPosX(Mth.lerp(blend, bone.getPosX(), p[3]));
                bone.setPosY(Mth.lerp(blend, bone.getPosY(), p[4]));
                bone.setPosZ(Mth.lerp(blend, bone.getPosZ(), p[5]));
            }
            if (scales) {
                // Lame etiree des coupes : l'os blade_tip suit, la traine s'allonge avec.
                bone.setScaleX(Mth.lerp(blend, bone.getScaleX(), p[6]));
                bone.setScaleY(Mth.lerp(blend, bone.getScaleY(), p[7]));
                bone.setScaleZ(Mth.lerp(blend, bone.getScaleZ(), p[8]));
            }
        }

        /** Melange de deux orientations d'os au plus court ; angles de GeckoLib, appliques en Z, puis Y, puis X. */
        private static Vector3f slerp(float ax, float ay, float az, float bx, float by, float bz, float t) {
            if (t <= 0) return new Vector3f(ax, ay, az);
            if (t >= 1) return new Vector3f(bx, by, bz);
            Quaternionf a = new Quaternionf().rotateZ(az).rotateY(ay).rotateX(ax);
            Quaternionf b = new Quaternionf().rotateZ(bz).rotateY(by).rotateX(bx);
            // Angles relus sur la matrice (M = Rz Ry Rx) ; getEulerAnglesZYX de JOML ne suit pas cet ordre.
            Matrix3f m = new Matrix3f().set(a.slerp(b, t));
            return new Vector3f((float) Math.atan2(m.m12, m.m22), (float) Math.asin(Mth.clamp(-m.m02, -1, 1)),
                    (float) Math.atan2(m.m01, m.m00));
        }

        /** Geste vanilla (minage, pose de bloc). */
        private void swing(Player player, float partialTick) {
            float swing = player.getAttackAnim(partialTick);
            CoreGeoBone arm = getAnimationProcessor().getBone("arm_right");
            if (swing <= 0 || arm == null || CombatClient.frame(player, partialTick) != null) return;
            arm.setRotX(arm.getRotX() + Mth.sin(swing * Mth.PI) * 1.2f);
        }

        private void rotate(String name, float x, float y, float z) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) return;
            bone.setRotX(x);
            bone.setRotY(y);
            bone.setRotZ(z);
        }
    }

    private static final class KatanaPose {
        final int step;
        final float start;
        final float[][] origin;
        float[][] pose;
        float time;
        float progress;

        KatanaPose(int step, float start, float[][] origin) {
            this.step = step;
            this.start = start;
            this.origin = origin;
            this.time = start;
        }
    }

    /** Objets tenus. La main principale de Yami est celle de son os {@code weapon}, quelle que soit l'option vanilla. */
    private static final class HeldItems extends BlockAndItemGeoLayer<YamiBody> {
        private final YamiPlayerRenderer owner;

        HeldItems(YamiPlayerRenderer owner) {
            super(owner);
            this.owner = owner;
        }

        @Override
        protected ItemStack getStackForBone(GeoBone bone, YamiBody body) {
            Player player = owner.currentEntity;
            if (bone.getName().equals("weapon")) {
                // Lame deja dessinee par le modele.
                return drawn(player) || player.getMainHandItem().is(ModItems.YAMI_KATANA.get()) ? null : player.getMainHandItem();
            }
            return bone.getName().equals("arm_left") ? player.getOffhandItem() : null;
        }

        @Override
        protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, YamiBody body) {
            return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        }

        @Override
        protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, YamiBody body, MultiBufferSource buffers,
                                          float partialTick, int light, int overlay) {
            // weapon pivote deja dans la main ; arm_left pivote a l'epaule.
            if (bone.getName().equals("arm_left")) pose.translate(-2 / 16f, -11 / 16f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            super.renderStackForBone(pose, bone, stack, body, buffers, partialTick, light, OverlayTexture.NO_OVERLAY);
        }
    }
}
