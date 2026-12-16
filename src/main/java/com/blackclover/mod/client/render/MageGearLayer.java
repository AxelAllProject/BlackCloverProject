package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/**
 * Pieces en volume de la tenue d'un mage sans nom : cape, col, epaulieres, pans de robe, capuche, et un petit grimoire
 * a la hanche teinte par son element, pour savoir ce qu'il lance avant qu'il le lance. Textures :
 * {@code textures/entity/mage/<id>_gear.png}, faites par {@code tools/make_mage_outfits.py}, qui partage ce decoupage.
 */
final class MageGearLayer extends RenderLayer<RpgNpcEntity, CombatPlayerModel<RpgNpcEntity>> {
    /** Pieces portees et longueur de la cape, en pixels de modele ; 0 : pas de cape. */
    private record Gear(int cape, boolean collar, boolean pauldrons, boolean skirt, boolean hood) {}

    private static final Map<RpgNpcDefinition, Gear> GEAR = new EnumMap<>(Map.ofEntries(
            Map.entry(RpgNpcDefinition.BANDIT, new Gear(10, false, false, false, false)),
            Map.entry(RpgNpcDefinition.CLOVER_KNIGHT, new Gear(11, true, false, true, false)),
            Map.entry(RpgNpcDefinition.CLOVER_INTERMEDIATE, new Gear(15, true, false, true, false)),
            Map.entry(RpgNpcDefinition.CLOVER_SENIOR, new Gear(19, true, true, true, false)),
            Map.entry(RpgNpcDefinition.SCOUT, new Gear(13, false, false, false, true)),
            Map.entry(RpgNpcDefinition.CAPTAIN, new Gear(20, true, true, true, false)),
            Map.entry(RpgNpcDefinition.GUARD, new Gear(0, true, true, true, false)),
            Map.entry(RpgNpcDefinition.ICE_DISCIPLE, new Gear(16, true, false, true, false)),
            Map.entry(RpgNpcDefinition.HOODED_MAGE, new Gear(20, false, false, true, true)),
            // Morts de Rades : haillons, une cape dechiree, rien d'autre ; les numerotes gardent leur tenue d'avant.
            Map.entry(RpgNpcDefinition.UNDEAD, new Gear(9, false, false, true, false)),
            Map.entry(RpgNpcDefinition.RADES_CORPSE, new Gear(14, true, false, true, false))));

    private static final Map<RpgNpcDefinition, ResourceLocation> TEXTURES = new EnumMap<>(RpgNpcDefinition.class);
    private static ModelPart model;

    MageGearLayer(RenderLayerParent<RpgNpcEntity, CombatPlayerModel<RpgNpcEntity>> parent) { super(parent); }

    static boolean dresses(RpgNpcDefinition definition) { return GEAR.containsKey(definition); }
    static boolean hooded(RpgNpcDefinition definition) { return dresses(definition) && GEAR.get(definition).hood(); }

    /** Pixels de modele, Y vers le bas, avant vers -Z. Une piece par longueur de cape : la texture ne s'etire pas. */
    private static ModelPart model() {
        if (model != null) return model;
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (Gear gear : GEAR.values()) {
            if (gear.cape() == 0) continue;
            root.addOrReplaceChild("cape" + gear.cape(), CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-5.5f, 0, 0, 11, gear.cape(), 1), PartPose.offset(0, .1f, 2.35f));
        }
        root.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(24, 0)
                .addBox(-4.5f, -1.6f, -2.9f, 9, 3, 6, new CubeDeformation(.15f)), PartPose.ZERO);
        root.addOrReplaceChild("pauldron_right", CubeListBuilder.create().texOffs(0, 22)
                .addBox(-3.9f, -2.9f, -2.5f, 5, 4, 5, new CubeDeformation(.2f)), PartPose.ZERO);
        root.addOrReplaceChild("pauldron_left", CubeListBuilder.create().texOffs(0, 22).mirror()
                .addBox(-1.1f, -2.9f, -2.5f, 5, 4, 5, new CubeDeformation(.2f)), PartPose.ZERO);
        root.addOrReplaceChild("skirt_front", CubeListBuilder.create().texOffs(24, 10)
                .addBox(-4.4f, 0, -.5f, 9, 8, 1, new CubeDeformation(-.1f, 0, 0)), PartPose.offset(0, 10.5f, -2.3f));
        root.addOrReplaceChild("skirt_back", CubeListBuilder.create().texOffs(44, 10)
                .addBox(-4.4f, 0, -.5f, 9, 8, 1, new CubeDeformation(-.1f, 0, 0)), PartPose.offset(0, 10.5f, 2.3f));
        root.addOrReplaceChild("hood", CubeListBuilder.create().texOffs(0, 32)
                .addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(.95f)), PartPose.ZERO);
        // Le grimoire : couverture teintee, tranche claire.
        root.addOrReplaceChild("book", CubeListBuilder.create().texOffs(32, 32)
                .addBox(-.75f, 0, -2, 1.5f, 5, 4), PartPose.offsetAndRotation(-4.9f, 9.6f, 0, .08f, 0, .1f));
        model = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return model;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, RpgNpcEntity npc, float limbSwing, float limbAmount,
                       float partialTick, float age, float yaw, float pitch) {
        Gear gear = GEAR.get(npc.definition());
        if (gear == null || npc.isInvisible()) return;
        ModelPart parts = model();
        var body = getParentModel();
        VertexConsumer cloth = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURES.computeIfAbsent(npc.definition(),
                definition -> ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "textures/entity/mage/" + definition.id() + "_gear.png"))));
        int overlay = net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(npc, 0);

        pose.pushPose();
        body.body.translateAndRotate(pose);
        if (gear.cape() > 0) {
            // La cape s'ouvre avec la course et retombe a l'arret, avec un souffle lent.
            double speed = npc.position().subtract(npc.xo, npc.yo, npc.zo).horizontalDistance();
            float open = .08f + Mth.clamp((float) speed * 3.2f, 0, .95f) + .03f * Mth.sin(age * .09f)
                    + .05f * limbAmount * Mth.sin(limbSwing * .66f);
            ModelPart cape = parts.getChild("cape" + gear.cape());
            cape.xRot = open;
            cape.render(pose, cloth, light, overlay);
        }
        if (gear.collar()) parts.getChild("collar").render(pose, cloth, light, overlay);
        if (gear.skirt()) {
            // Chaque pan suit la jambe qui le pousse.
            ModelPart front = parts.getChild("skirt_front"), back = parts.getChild("skirt_back");
            front.xRot = Math.min(-.05f, Math.min(body.rightLeg.xRot, body.leftLeg.xRot) * .85f);
            back.xRot = Math.max(.07f, Math.max(body.rightLeg.xRot, body.leftLeg.xRot) * .85f);
            front.render(pose, cloth, light, overlay);
            back.render(pose, cloth, light, overlay);
        }
        Element element = npc.element();
        if (element != null) {
            int color = element.color();
            parts.getChild("book").render(pose, cloth, light, overlay, (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f,
                    (color & 255) / 255f, 1);
        }
        pose.popPose();

        if (gear.pauldrons()) {
            attach(pose, body.rightArm, parts.getChild("pauldron_right"), cloth, light, overlay);
            attach(pose, body.leftArm, parts.getChild("pauldron_left"), cloth, light, overlay);
        }
        if (gear.hood()) attach(pose, body.head, parts.getChild("hood"), cloth, light, overlay);
    }

    private static void attach(PoseStack pose, ModelPart bone, ModelPart piece, VertexConsumer buffer, int light, int overlay) {
        pose.pushPose();
        bone.translateAndRotate(pose);
        piece.render(pose, buffer, light, overlay);
        pose.popPose();
    }
}
