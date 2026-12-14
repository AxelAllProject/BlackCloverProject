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

/** Matiere des sorts des PNJ nommes, en vrais blocs ou en cristaux : chaines de Revchi, glace de Heath, cristal de Mars. Les lueurs sont dans {@link NamedFx}. */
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
                case ICE_FANG -> fang(bolt, age, partialTick, brush);
                case SMOKE -> {} // Tout est dans NamedFx : la fumee n'a pas de matiere.
            }
        } else if (entity instanceof NamedFieldEntity field) {
            switch (field.kind()) {
                case CHAIN_SNARE -> snare(field, age, partialTick, brush);
                case CHAIN_SWEEP -> sweep(field, age, partialTick, brush);
                case ICE_BURIAL -> burial(field, age, partialTick, brush);
                case ICE_SHIELD -> shield(field, age, brush);
                case CRYSTAL_SPIKES -> spikes(field, age, brush);
                case CRYSTAL_HARPE -> harpe(field, age, brush);
                case SMOKE_CLOUD, SMOKE_PUFF, PHOENIX_FLAME -> {}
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

    // ---------------------------------------------------------------- glace

    private static final int ICE = 0xCDEBFF, DEEP_ICE = 0x93C6F2;

    private static void fang(NamedBoltEntity bolt, float age, float partialTick, Brush brush) {
        Vec3 here = new Vec3(0, bolt.getBbHeight() / 2, 0), heading;
        float grown = 1;
        var caster = bolt.caster();
        if (bolt.winding()) {
            // Il pousse, puis s'incline vers sa cible juste avant de partir.
            grown = Mth.clamp((age - bolt.slot() * 2) / 7, .05f, 1);
            Vec3 ahead = caster == null ? new Vec3(0, 0, 1) : NamedFx.direction(Mth.lerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD);
            float aim = Mth.clamp((age - bolt.windup() + 7) / 6, 0, 1);
            heading = new Vec3(0, 1, 0).lerp(ahead.add(0, -.35, 0).normalize(), aim * .999).normalize();
        } else heading = bolt.getDeltaMovement().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : bolt.getDeltaMovement().normalize();
        brush.crystal(here.add(heading.scale(-.35 * grown)), heading, 1.15f * grown, .17f * grown, .35f, age * .12f, ICE, FULL);
        brush.crystal(here.add(heading.scale(-.2 * grown)), heading.scale(-1), .4f * grown, .15f * grown, .2f, age * .12f, DEEP_ICE, FULL);
    }

    /** Foret de cristaux : le plus grand au centre, les autres couches vers l'exterieur. */
    private static void burial(NamedFieldEntity field, float age, float partialTick, Brush brush) {
        var kind = field.kind();
        float time = age - kind.delay(), radius = kind.radius();
        int seed = field.getId();
        float out = time < 0 ? .1f * Mth.clamp(age / kind.delay(), 0, 1)
                : 1 - (float) Math.pow(1 - Mth.clamp(time / 3.5f, 0, 1), 3);
        out *= Mth.clamp((kind.after() - time) / 7, 0, 1);
        if (out < .01f) return;
        Entity held = field.held();
        for (int i = 0; i < 22; i++) {
            float angle = i * 2.39996f + seed, away = radius * Mth.sqrt((i + (held == null ? .1f : 2.2f)) / 24f);
            float chance = DarkShapes.noise(seed, i), tall = (2.9f - 1.9f * away / radius) * (.7f + .6f * chance);
            Vec3 way = new Vec3(Mth.cos(angle), 0, Mth.sin(angle));
            Vec3 axis = new Vec3(0, 1, 0).add(way.scale(.15 + .55 * away / radius * chance + .15)).normalize();
            brush.crystal(way.scale(away).add(0, -.15, 0), axis, tall * out, (.16f + .16f * chance) * Math.min(1, out * 2), .6f, angle, i % 3 == 0 ? DEEP_ICE : ICE, FULL);
        }
        if (held != null && time > 0 && time < com.blackclover.mod.magic.named.IceSpells.ROOT_TICKS) {
            Vec3 base = held.getPosition(partialTick).subtract(field.getPosition(partialTick));
            for (int i = 0; i < 6; i++) {
                float angle = i * Mth.TWO_PI / 6 + .4f;
                Vec3 way = new Vec3(Mth.cos(angle), 0, Mth.sin(angle));
                brush.crystal(base.add(way.scale(.55)).add(0, -.1, 0), new Vec3(0, 1, 0).subtract(way.scale(.28)).normalize(),
                        (.9f + .35f * (i % 2)) * out, .16f, .55f, angle, ICE, FULL);
            }
        }
    }

    /** Neuf lames de glace serrees, en arc devant lui. */
    private static void shield(NamedFieldEntity field, float age, Brush brush) {
        float yaw = field.facing() * Mth.DEG_TO_RAD;
        for (int i = -4; i <= 4; i++) {
            float up = Mth.clamp((age - Math.abs(i) * .6f) / 3.5f, 0, 1);
            if (up <= 0) continue;
            float angle = yaw + i * 18 * Mth.DEG_TO_RAD, chance = DarkShapes.noise(field.getId(), i + 9);
            Vec3 way = NamedFx.direction(angle);
            float tall = (2.35f - .16f * Math.abs(i) + .35f * chance) * up;
            brush.crystal(way.scale(field.kind().radius()).add(0, -.1, 0), new Vec3(0, 1, 0).add(way.scale(.10 + .06 * chance)).normalize(),
                    tall, .27f, .7f, angle, i % 2 == 0 ? ICE : DEEP_ICE, FULL);
        }
    }

    // ---------------------------------------------------------------- cristal

    private static final int GEM = 0xB2FFF9, DEEP_GEM = 0x62DCE2;

    /** Les pics filent devant Mars, de plus en plus hauts. */
    private static void spikes(NamedFieldEntity field, float age, Brush brush) {
        var kind = field.kind();
        float time = age - kind.delay();
        if (time < -1) return;
        float yaw = field.facing() * Mth.DEG_TO_RAD;
        Vec3 way = NamedFx.direction(yaw), side = new Vec3(way.z, 0, -way.x);
        for (int i = 0; i < 26; i++) {
            float far = (i + 1) / 26f, chance = DarkShapes.noise(field.getId(), i), aside = (DarkShapes.noise(field.getId(), i + 60) - .5f) * 2 * kind.half() * .85f;
            float out = Mth.clamp((time + 1 - far * 3.5f) / 2, 0, 1) * Mth.clamp((kind.after() - time - 1 + far * 2) / 6, 0, 1);
            if (out <= 0) continue;
            Vec3 axis = new Vec3(0, 1, 0).add(way.scale(.28 + .25 * chance)).add(side.scale(aside * .30)).normalize();
            float tall = (.8f + 1.35f * far) * (.65f + .6f * chance) * (1.15f - .35f * Math.abs(aside) / kind.half());
            brush.crystal(way.scale(.5 + far * (kind.radius() - .5)).add(side.scale(aside)).add(0, -.15, 0), axis, tall * out, .17f + .14f * chance,
                    .55f, chance * 6, i % 3 == 0 ? DEEP_GEM : GEM, FULL);
        }
    }

    /** La lame grandit au-dessus de lui, puis s'abat. */
    private static void harpe(NamedFieldEntity field, float age, Brush brush) {
        var kind = field.kind();
        float time = age - kind.delay(), grown = Mth.clamp(age / (kind.delay() * .7f), 0, 1) * Mth.clamp((kind.after() - time) / 5, 0, 1);
        if (grown <= .02f) return;
        // Elle part trois ticks avant l'impact et touche le sol a l'instant du coup.
        float fall = Mth.clamp((time + 3) / 3, 0, 1), angle = Mth.lerp(fall * fall, 1.92f, -.16f);
        Vec3 way = NamedFx.direction(field.facing() * Mth.DEG_TO_RAD), side = new Vec3(way.z, 0, -way.x);
        Vec3 axis = way.scale(Mth.cos(angle)).add(0, Mth.sin(angle), 0), edge = side.cross(axis);
        Vec3 hilt = way.scale(.55).add(0, Mth.lerp(fall, 1.95f, .95f), 0);
        float length = 4.7f * grown;
        brush.blade(hilt, axis, edge, length, .52f * grown, .13f * grown, .72f, GEM, FULL);
        brush.blade(hilt, axis, edge, length * .93f, .24f * grown, .19f * grown, .8f, 0xE6FFFC, FULL);
        for (int i = -1; i <= 1; i += 2) {
            brush.crystal(hilt.add(axis.scale(.25)), edge.scale(i).add(axis.scale(.45)).normalize(), 1.05f * grown, .15f * grown, .4f, 0, DEEP_GEM, FULL);
            brush.crystal(hilt.add(axis.scale(length * .45)), edge.scale(i).add(axis.scale(1.3)).normalize(), .95f * grown, .13f * grown, .4f, 0, DEEP_GEM, FULL);
        }
    }

    // ---------------------------------------------------------------- pose des blocs

    private static final int FULL = 0xF000F0;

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

        /**
         * Cristal a six pans qui part de `foot` le long de `axis` (unitaire) : il s'evase jusqu'a `shoulder` (part de sa
         * longueur) puis finit en pointe. Facettes plates, texture de neige teintee.
         */
        void crystal(Vec3 foot, Vec3 axis, float length, float radius, float shoulder, float spin, int rgb, int glow) {
            Vec3 side = axis.cross(Math.abs(axis.y) > .9 ? NamedFx.AXIS_X : NamedFx.AXIS_Y).normalize();
            prism(foot, axis, side, axis.cross(side), length, radius, radius, shoulder, spin, rgb, glow);
        }

        /** Lame plate : large de `wide` dans le sens du tranchant `edge`, epaisse de `thin`. */
        void blade(Vec3 foot, Vec3 axis, Vec3 edge, float length, float wide, float thin, float shoulder, int rgb, int glow) {
            prism(foot, axis, edge, axis.cross(edge), length, wide, thin, shoulder, 0, rgb, glow);
        }

        private void prism(Vec3 foot, Vec3 axis, Vec3 side, Vec3 other, float length, float wide, float thin, float shoulder, float spin, int rgb, int glow) {
            if (length < .02f) return;
            var sprite = Minecraft.getInstance().getModelManager().getBlockModelShaper().getParticleIcon(Blocks.SNOW_BLOCK.defaultBlockState());
            var vertices = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
            Vec3 waist = foot.add(axis.scale(length * shoulder)), tip = foot.add(axis.scale(length));
            for (int i = 0; i < 6; i++) {
                float a = spin + i * Mth.PI / 3, b = spin + (i + 1) * Mth.PI / 3;
                Vec3 from = side.scale(Mth.cos(a) * wide).add(other.scale(Mth.sin(a) * thin)), to = side.scale(Mth.cos(b) * wide).add(other.scale(Mth.sin(b) * thin));
                // Une facette sur deux plus sombre : la forme se lit meme en pleine lumiere.
                float shade = i % 3 == 0 ? 1 : i % 3 == 1 ? .86f : .72f;
                Vec3 normal = from.add(to).normalize();
                quad(vertices, sprite, foot.add(from.scale(.78)), foot.add(to.scale(.78)), waist.add(to), waist.add(from),
                        normal, rgb, shade * .92f, i, glow);
                quad(vertices, sprite, waist.add(from), waist.add(to), tip, tip, normal.add(axis).normalize(), rgb, Math.min(1, shade * 1.12f), i + 3, glow);
            }
        }

        private void quad(com.mojang.blaze3d.vertex.VertexConsumer vertices, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
                          Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, int rgb, float shade, int strip, int glow) {
            float u0 = sprite.getU(strip * 5 % 12), u1 = sprite.getU(strip * 5 % 12 + 4), v0 = sprite.getV(16), v1 = sprite.getV(0);
            corner(vertices, a, normal, rgb, shade, u0, v0, glow);
            corner(vertices, b, normal, rgb, shade, u1, v0, glow);
            corner(vertices, c, normal, rgb, shade, u1, v1, glow);
            corner(vertices, d, normal, rgb, shade, u0, v1, glow);
        }

        private void corner(com.mojang.blaze3d.vertex.VertexConsumer vertices, Vec3 at, Vec3 normal, int rgb, float shade, float u, float v, int glow) {
            var last = pose.last();
            vertices.vertex(last.pose(), (float) at.x, (float) at.y, (float) at.z)
                    .color((int) ((rgb >> 16 & 255) * shade), (int) ((rgb >> 8 & 255) * shade), (int) ((rgb & 255) * shade), 255)
                    .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(glow)
                    .normal(last.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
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
