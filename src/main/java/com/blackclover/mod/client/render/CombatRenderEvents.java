package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CombatRenderEvents {
    private CombatRenderEvents() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class CombatModels {
        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) CombatAnimations::reload);
            event.registerReloadListener((ResourceManagerReloadListener) YamiKatanaClips::reload);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void bind(EntityRenderersEvent.AddLayers event) {
            try {
                // Forge exposes PlayerRenderer at reload. Only replace its stock model and keep every layer.
                var model = ObfuscationReflectionHelper.findField(LivingEntityRenderer.class, "f_115290_");
                for (String skin : event.getSkins()) {
                    if (!(event.getPlayerSkin(skin) instanceof PlayerRenderer renderer)
                            || renderer.getModel().getClass() != PlayerModel.class) continue;
                    boolean slim = skin.equals("slim");
                    model.set(renderer, new CombatPlayerModel<>(event.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim));
                }
            } catch (ReflectiveOperationException | ObfuscationReflectionHelper.UnableToFindFieldException e) {
                BlackClover.LOGGER.error("Cannot install combat poses on the player model", e);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class CombatHands {
        @SubscribeEvent
        public static void renderMainHand(RenderHandEvent event) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null || player.isInvisible() || event.getHand() != InteractionHand.MAIN_HAND) return;
            if (renderDarkHand(event, mc, player)) return;
            CombatClient.Frame frame = CombatClient.frame(player, event.getPartialTick());
            if (frame == null || !CombatClient.wields(player, frame.style())) return;
            CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
            if (clip == null || !(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
            event.setCanceled(true);
            HumanoidArm main = player.getMainArm();
            if (frame.style() == CombatStyle.SWORD && CastGesture.at(frame.step()) != null) {
                // Geste de sort : l'arme reste ou elle est, la main libre lance.
                event.setCanceled(false);
                if (player.getOffhandItem().isEmpty()) {
                    drawBlenderFist(event, player, renderer, main.getOpposite(), "arm_left", clip, frame);
                }
            } else if (frame.style() == CombatStyle.SWORD) {
                drawSword(event, mc, player, renderer, main, clip, frame, event.getItemStack());
            } else {
                Vector3f root = clip.sample("root", frame.progress());
                if (frame.step() == 2) drawKick(event, player, renderer.getModel(), main,
                        clip.sample("leg_right", frame.progress()), root, frame.blend());
                if (clip.baked()) {
                    drawBlenderFist(event, player, renderer, main, "arm_right", clip, frame);
                    if (player.getOffhandItem().isEmpty()) {
                        drawBlenderFist(event, player, renderer, main.getOpposite(), "arm_left", clip, frame);
                    }
                } else {
                    Vector3f hand = clip.sample("arm_right", frame.progress());
                    Vector3f torso = clip.sample("body", frame.progress());
                    drawFist(event, player, renderer, main, hand, torso, root, frame.blend());
                    if (!player.getOffhandItem().isEmpty()) return;
                    drawFist(event, player, renderer, main.getOpposite(), clip.sample("arm_left", frame.progress()),
                            torso, root, frame.blend());
                }
            }
        }

        /** Sort de tenebres : la lame apparait en main pendant le sort, meme sans l'objet. */
        private static boolean renderDarkHand(RenderHandEvent event, Minecraft mc, LocalPlayer player) {
            DarkPoses.Frame dark = DarkPoses.frame(player, event.getPartialTick());
            CombatAnimations.Clip clip = dark == null || !dark.blade() ? null : CombatAnimations.dark(dark.clip());
            if (clip == null || !(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return false;
            event.setCanceled(true);
            ItemStack held = event.getItemStack();
            drawSword(event, mc, player, renderer, player.getMainArm(), clip, dark.asCombat(),
                    CombatStyle.SWORD.matches(held) ? held : DarkPlayerAnimation.blade());
            return true;
        }

        private static void drawBlenderFist(RenderHandEvent event, LocalPlayer player, PlayerRenderer renderer,
                                            HumanoidArm side, String bone, CombatAnimations.Clip clip,
                                            CombatClient.Frame frame) {
            boolean left = side == HumanoidArm.LEFT;
            boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
            float sign = left ? -1 : 1;
            float time = frame.progress();
            float weight = frame.blend();
            Vector3f offset = clip.position(bone, time).mul(weight / 16);
            if (mirror) offset.x = -offset.x;
            Vector3f angles = CombatPlayerModel.mirror(clip.sample(bone, time), mirror);
            Quaternionf shoulder = new Quaternionf().rotationX(-.6f)
                    .slerp(CombatPlayerModel.rotation(angles), weight);
            var rest = (left ? renderer.getModel().leftArm : renderer.getModel().rightArm).getInitialPose();
            PoseStack pose = event.getPoseStack();
            // Geste de sort : la main redescend hors de l'ecran des que le geste est rendu.
            float sink = CastGesture.at(frame.step()) == null ? 0
                    : Math.max(1 - weight, Mth.clamp((time - .68f) / .16f, 0, 1));
            pose.pushPose();
            try {
                pose.translate(sign * .33 - offset.x, -.26 - offset.y - sink * .8f, -.30 + offset.z);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                pose.mulPose(shoulder);
                pose.translate(-rest.x / 16, -rest.y / 16, -rest.z / 16);
                CharacterPlayerRenderer.drawHand(renderer, pose, event.getMultiBufferSource(), event.getPackedLight(), player, side);
            } finally {
                pose.popPose();
            }
        }

        private static void drawKick(RenderHandEvent event, LocalPlayer player, PlayerModel<?> model,
                                     HumanoidArm side, Vector3f rotation, Vector3f root, float weight) {
            float lift = Mth.clamp((-rotation.x / Mth.DEG_TO_RAD - 40) / 64, 0, 1) * weight;
            if (lift <= 0) return;
            boolean right = side == HumanoidArm.RIGHT;
            float sign = right ? 1 : -1;
            ModelPart leg = right ? model.rightLeg : model.leftLeg;
            ModelPart pants = right ? model.rightPants : model.leftPants;
            var legPose = leg.storePose();
            var pantsPose = pants.storePose();
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            try {
                leg.resetPose();
                pants.resetPose();
                pose.translate(sign * (.28 - .10 * lift), -1.12 + .58 * lift, -.60 + root.z * .045 * weight);
                pose.mulPose(Axis.XP.rotationDegrees(-135 + lift * 45));
                pose.mulPose(Axis.YP.rotation(sign * (.10f - rotation.y * .50f)));
                pose.translate(-leg.x / 16, -leg.y / 16, -leg.z / 16);
                var skin = player.getSkinTextureLocation();
                leg.render(pose, event.getMultiBufferSource().getBuffer(RenderType.entitySolid(skin)),
                        event.getPackedLight(), OverlayTexture.NO_OVERLAY);
                pants.render(pose, event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(skin)),
                        event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            } finally {
                leg.loadPose(legPose);
                pants.loadPose(pantsPose);
                pose.popPose();
            }
        }

        /** Bascule de la lame vers le haut du champ, en radians. */
        private static final float VIEW_TILT = -14 * Mth.DEG_TO_RAD;
        /** Coude hors champ, en bas du cote de l'epee : l'avant-bras part toujours de la. Repere du modele, en blocs. */
        private static final Vector3f VIEW_ELBOW = new Vector3f(-.46f, 1.05f, -.05f);
        /** Main au repos, ou l'epee se tient avant et apres le coup. */
        private static final Vector3f VIEW_REST = new Vector3f(-.44f, .42f, -.72f);
        private static final float VIEW_SCALE = .82f;
        /** Recul maximal de la lame vers la camera (composante de sa direction). */
        private static final float VIEW_BACK = .12f;
        /** Derniere pose de l'epee en premiere personne : main et orientation de la lame, repere du modele. */
        private record HandPose(Vector3f hand, Quaternionf blade) {}
        private static final PoseFade<HandPose> HAND_FADE = new PoseFade<>();

        /**
         * Epee en premiere personne : la main et la lame du clip, ramenees dans le champ. Dessiner le bras entier
         * depuis l'epaule laissait la lame sous l'ecran ou collait le poing a la camera : ici la course de la main est
         * comprimee devant l'oeil, la lame garde l'orientation exacte du coup, et l'avant-bras rejoint le bas de l'ecran.
         */
        private static void drawSword(RenderHandEvent event, Minecraft mc, LocalPlayer player, PlayerRenderer renderer,
                                      HumanoidArm handSide, CombatAnimations.Clip clip, CombatClient.Frame frame, ItemStack sword) {
            boolean left = handSide == HumanoidArm.LEFT;
            float sign = left ? -1 : 1;
            float weight = frame.blend();
            float time = frame.progress();
            var rest = (left ? renderer.getModel().leftArm : renderer.getModel().rightArm).getInitialPose();
            // Pivot du poignet par rapport a l'epaule, en blocs (CombatPlayerModel.rotateItemAtWrist).
            Vector3f grip = new Vector3f(-sign / 16, 9 / 16f, -1 / 16f);

            Quaternionf arm = CombatPlayerModel.rotation(CombatPlayerModel.mirror(clip.limb("arm_right", time), left));
            Quaternionf elbow = CombatAnimations.elbow(CombatPlayerModel.mirror(clip.bend("arm_right", time), left));
            Vector3f pivot = new Vector3f(-sign / 16, 4 / 16f, 0);
            Vector3f hand = elbow.transform(new Vector3f(grip).sub(pivot)).add(pivot);
            arm.transform(hand);
            Vector3f shoulder = clip.limbPosition("arm_right", time).sub(clip.position("head", time)).div(16);
            if (left) shoulder.x = -shoulder.x;
            // Main vue de l'oeil, quatre pixels au-dessus du cou.
            hand.add(shoulder).add(rest.x / 16, rest.y / 16 + .25f, rest.z / 16);
            Quaternionf blade = arm.mul(elbow, new Quaternionf())
                    .mul(CombatPlayerModel.rotation(CombatPlayerModel.mirror(clip.limb("weapon", time), left)));
            if (!clip.baked()) {
                Quaternionf torso = CombatPlayerModel.rotation(CombatPlayerModel.mirror(clip.sample("body", time), left));
                torso.transform(hand);
                torso.mul(blade, blade);
            }
            new Quaternionf().rotationX(VIEW_TILT).mul(blade, blade);
            // Armement au-dessus de la tete : la lame qui pointe vers l'oeil remplirait l'ecran, elle reste dressee.
            Vector3f edge = blade.transform(new Vector3f(0, 0, -1));
            if (edge.z > VIEW_BACK) {
                Vector3f upright = new Vector3f(edge.x, edge.y - .2f, 0).normalize((float) Math.sqrt(1 - VIEW_BACK * VIEW_BACK));
                upright.z = VIEW_BACK;
                new Quaternionf().rotationTo(edge, upright).mul(blade, blade);
            }
            // Devant, la course est comprimee ; derriere le corps (coup tournant), la main sort vraiment du champ.
            hand.set(hand.x * .72f, .13f + hand.y * (hand.y < 0 ? .62f : .36f), -.60f + hand.z * (hand.z < 0 ? .34f : 1.1f));

            Vector3f held = new Vector3f(VIEW_REST.x * sign, VIEW_REST.y, VIEW_REST.z).lerp(hand, weight);
            Quaternionf aim = new Quaternionf().rotationX(-.60f).slerp(blade, weight);
            // Coup qui en remplace un autre : depart de l'epee telle qu'elle etait affichee, pas de la garde.
            float now = player.level().getGameTime() + event.getPartialTick();
            HandPose from = HAND_FADE.origin(player, frame, now);
            if (from != null) {
                held.lerp(from.hand(), frame.originWeight());
                aim.slerp(from.blade(), frame.originWeight());
            }
            HAND_FADE.remember(player, new HandPose(new Vector3f(held), new Quaternionf(aim)), now);
            Vector3f reach = new Vector3f(held).sub(VIEW_ELBOW.x * sign, VIEW_ELBOW.y, VIEW_ELBOW.z).normalize();

            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            try {
                // Les axes X et Y du modèle humanoïde sont inversés dans l'espace de la caméra.
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                pose.translate(held.x, held.y, held.z);
                pose.scale(VIEW_SCALE, VIEW_SCALE, VIEW_SCALE);
                pose.pushPose();
                try {
                    pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), reach));
                    pose.translate(-grip.x - rest.x / 16, -grip.y - rest.y / 16, -grip.z - rest.z / 16);
                    CharacterPlayerRenderer.drawHand(renderer, pose, event.getMultiBufferSource(), event.getPackedLight(), player,
                            left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
                } finally {
                    pose.popPose();
                }
                pose.mulPose(aim);
                pose.translate(-grip.x, -grip.y, -grip.z);
                // Même prise que la couche d'objet tenu pour que la garde de l'épée reste dans la main.
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate(sign / 16, .125, -.625);
                if (clip.baked()) SwordBladeTrail.firstPerson(mc, player, sword, pose, left, frame);
                mc.getItemRenderer().renderStatic(player, sword,
                        left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                        left, pose, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                        player.getId());
            } finally {
                pose.popPose();
            }
        }

        private static void drawFist(RenderHandEvent event, LocalPlayer player, PlayerRenderer renderer,
                                     HumanoidArm side, Vector3f hand, Vector3f torso, Vector3f root, float weight) {
            PoseStack pose = event.getPoseStack();
            float sign = side == HumanoidArm.RIGHT ? 1 : -1;
            float mirror = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            float armPitch = (-hand.x - torso.x * .34f) / Mth.DEG_TO_RAD;
            float extension = Mth.clamp((armPitch - 50) / 58, -.57f, 1f) * weight;
            float rise = Mth.clamp((armPitch - 105) / 55, 0, 1) * weight;
            float sweep = Mth.clamp(hand.y + torso.y * .65f, -1.1f, 1.1f) * weight * mirror;
            pose.pushPose();
            pose.translate(sign * (.63 - .24 * extension) + .29 * sweep - mirror * root.x * .04 * weight,
                    -.66 + .23 * extension + .28 * rise - root.y * .035 * weight,
                    -.60 - .21 * extension + root.z * .027 * weight);
            pose.mulPose(Axis.YP.rotation(sign * .16f + sweep * .60f));
            pose.mulPose(Axis.XP.rotationDegrees(-105 + 23 * extension + 38 * rise));
            pose.mulPose(Axis.ZP.rotation(sign * .18f - mirror * (hand.z + torso.z * .55f) * .60f * weight));
            CharacterPlayerRenderer.drawHand(renderer, pose, event.getMultiBufferSource(), event.getPackedLight(), player, side);
            pose.popPose();
        }
    }
}
