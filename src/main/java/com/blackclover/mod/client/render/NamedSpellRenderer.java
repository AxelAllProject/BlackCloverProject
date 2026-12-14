package com.blackclover.mod.client.render;

import com.blackclover.mod.client.NamedFx;
import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Matiere des sorts des PNJ nommes, en vrais blocs : les chaines de Revchi. Les lueurs sont dans {@link NamedFx}. */
public final class NamedSpellRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final BlockState LINK = Blocks.CHAIN.defaultBlockState(), IRON = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
    /** Longueur d'un troncon de chaine, en blocs. */
    private static final float LINK_LENGTH = .5f;

    public NamedSpellRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(T entity) { return TextureAtlas.LOCATION_BLOCKS; }

    /** Une chaine depasse de loin la petite boite de son entite. */
    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return frustum.isVisible(entity.getBoundingBoxForCulling().inflate(14));
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = entity.tickCount + partialTick;
        Brush brush = new Brush(pose, buffers, light);
        if (entity instanceof NamedBoltEntity bolt) {
            switch (bolt.kind()) {
                case CHAIN -> thrownChain(bolt, age, partialTick, brush);
            }
        } else if (entity instanceof NamedFieldEntity field) {
            switch (field.kind()) {
                case CHAIN_SNARE -> snare(field, age, partialTick, brush);
                case CHAIN_SWEEP -> sweep(field, age, partialTick, brush);
            }
        }
    }

    // ---------------------------------------------------------------- chaines

    private static void thrownChain(NamedBoltEntity bolt, float age, float partialTick, Brush brush) {
        Vec3 here = new Vec3(0, bolt.getBbHeight() / 2, 0);
        Vec3 world = bolt.getPosition(partialTick);
        var caster = bolt.caster();
        if (bolt.winding()) {
            // Elle tournoie dans la main, de plus en plus vite.
            float spin = age * age * .09f;
            Vec3 ahead = caster == null ? new Vec3(0, 0, 1) : NamedFx.direction(Mth.lerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD);
            Vec3 before = here;
            for (int i = 1; i <= 9; i++) {
                float angle = spin - i * .34f, reach = .95f * i / 9;
                Vec3 point = here.add(ahead.scale(Mth.cos(angle) * reach)).add(0, Mth.sin(angle) * reach, 0);
                brush.chain(before, point, 0, .7f);
                before = point;
            }
            hook(brush, before, before.subtract(here).normalize());
            return;
        }
        Entity held = bolt.held();
        boolean caught = held != null;
        // Accrochee, la chaine suit le corps dessine : la position de l'entite a un instant de retard.
        if (caught) here = held.getPosition(partialTick).add(0, held.getBbHeight() * .55, 0).subtract(world);
        Vec3 hand = caster == null ? here : NamedMageEntity.hand(caster, partialTick).subtract(world);
        Vec3 heading = here.subtract(hand);
        brush.chain(hand, here, caught ? 0 : .22 * Math.sin(age * 1.4), .9f);
        if (!caught) hook(brush, here, heading.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : heading.normalize());
        else {
            // Trois tours autour du corps pris.
            for (int turn = 0; turn < 3; turn++) loop(brush, here.add(0, (turn - 1) * .32, 0), .48f, age * .25f + turn, .6f);
        }
    }

    /** Fer de lance a deux barbes. */
    private static void hook(Brush brush, Vec3 at, Vec3 heading) {
        Quaternionf aim = new Quaternionf().rotationTo(0, 1, 0, (float) heading.x, (float) heading.y, (float) heading.z);
        brush.block(IRON, at.add(heading.scale(.22)), aim, .08f, .46f, .08f);
        brush.block(IRON, at.add(heading.scale(.10)), new Quaternionf(aim).rotateY(Mth.PI / 4), .17f, .18f, .17f);
        brush.block(IRON, at.add(heading.scale(-.06)), aim, .34f, .06f, .09f);
    }

    /** Anneau de chaine horizontal. */
    private static void loop(Brush brush, Vec3 middle, float radius, float spin, float size) {
        int count = Math.max(6, (int) (radius * Mth.TWO_PI / (size * .8f)));
        for (int i = 0; i < count; i++) {
            float a = spin + Mth.TWO_PI * i / count, b = spin + Mth.TWO_PI * (i + 1) / count;
            brush.chain(middle.add(Mth.cos(a) * radius, 0, Mth.sin(a) * radius), middle.add(Mth.cos(b) * radius, 0, Mth.sin(b) * radius), 0, size);
        }
    }

    private static void snare(NamedFieldEntity field, float age, float partialTick, Brush brush) {
        var kind = field.kind();
        float time = age - kind.delay(), radius = kind.radius() * .86f;
        int seed = field.getId();
        for (int i = 0; i < 7; i++) {
            float angle = seed + i * Mth.TWO_PI / 7;
            Vec3 foot = new Vec3(Mth.cos(angle) * radius, 0, Mth.sin(angle) * radius);
            brush.block(IRON, foot.add(0, .03, 0), new Quaternionf().rotateY(-angle), .26f, .08f, .26f);
            if (time < 0) {
                // Elles fremissent hors du sol, de plus en plus haut.
                float rise = (.15f + .85f * age / kind.delay()) * (.75f + .25f * Mth.sin(age * 1.1f + i * 2));
                Vec3 tip = foot.scale(1 - .12 * rise).add(Mth.sin(age * .7f + i) * .12, rise, Mth.cos(age * .6f + i) * .12);
                brush.chain(foot, tip, .05, .75f);
                hook(brush, tip, tip.subtract(foot).normalize());
                continue;
            }
            float shut = Mth.clamp(time / 3, 0, 1), sink = Mth.clamp((time - kind.after() + 6) / 6, 0, 1);
            Entity held = field.held();
            Vec3 heart = held == null ? new Vec3(0, .7, 0) : held.getPosition(partialTick).subtract(field.getPosition(partialTick)).add(0, held.getBbHeight() * (.28 + .09 * (i % 5)), 0);
            Vec3 arch = foot.scale(.7).add(0, 1.9, 0);
            Vec3 end = arch.lerp(heart, shut).scale(1 - sink).add(foot.scale(sink));
            if (sink < 1) brush.chain(foot.add(0, -sink, 0), end.add(0, -sink, 0), held == null ? -.25 : .04, .8f);
        }
        Entity held = field.held();
        if (time > 2 && held != null && time < kind.after() - 4) {
            Vec3 base = held.getPosition(partialTick).subtract(field.getPosition(partialTick));
            for (int turn = 0; turn < 2; turn++) loop(brush, base.add(0, held.getBbHeight() * (.35 + .25 * turn), 0), .5f, turn * .4f, .6f);
        }
    }

    private static void sweep(NamedFieldEntity field, float age, float partialTick, Brush brush) {
        float time = age - field.kind().delay();
        if (time < -1 || time > 6.5f) return;
        float yaw = field.facing() * Mth.DEG_TO_RAD;
        var caster = field.caster();
        Vec3 from = caster == null ? new Vec3(0, .8, 0) : NamedMageEntity.hand(caster, partialTick).subtract(field.getPosition(partialTick));
        // La pointe mene, le milieu traine : la chaine se courbe en fouet.
        Vec3 before = from;
        for (int i = 1; i <= 8; i++) {
            float t = i / 8f, angle = yaw + NamedFx.sweepAngle(time - t * 1.1f);
            Vec3 point = NamedFx.direction(angle).scale(field.kind().radius() * t).add(0, Mth.lerp(Math.min(1, t * 2.2f), from.y, .32), 0);
            brush.chain(before, point, 0, .9f);
            before = point;
        }
        hook(brush, before, NamedFx.direction(yaw + NamedFx.sweepAngle(time)));
    }

    // ---------------------------------------------------------------- pose des blocs

    private record Brush(PoseStack pose, MultiBufferSource buffers, int light) {
        /** Chaine de `from` a `to`, qui pend de `sag` blocs en son milieu. */
        void chain(Vec3 from, Vec3 to, double sag, float size) {
            double length = from.distanceTo(to);
            if (length < .02) return;
            int count = Math.max(1, (int) Math.ceil(length / (LINK_LENGTH * size / .62f)));
            Vec3 before = from;
            for (int i = 1; i <= count; i++) {
                double t = i / (double) count;
                Vec3 point = from.lerp(to, t).add(0, -sag * 4 * t * (1 - t), 0), along = point.subtract(before);
                Vec3 axis = along.normalize();
                Quaternionf aim = new Quaternionf().rotationTo(0, 1, 0, (float) axis.x, (float) axis.y, (float) axis.z);
                block(LINK, before.lerp(point, .5), aim, size, (float) along.length() * 1.02f, size);
                before = point;
            }
        }

        void block(BlockState state, Vec3 at, Quaternionf turn, float x, float y, float z) {
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(turn);
            pose.scale(x, y, z);
            pose.translate(-.5, -.5, -.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY,
                    net.minecraftforge.client.model.data.ModelData.EMPTY, null);
            pose.popPose();
        }
    }
}
