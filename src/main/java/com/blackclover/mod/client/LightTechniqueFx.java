package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.LightEffectEntity.Form;
import com.blackclover.mod.magic.light.LightForm;
import com.blackclover.mod.network.LightFxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rendu des cinq techniques de lumiere de Patry (hors ultime) : volumes 3D modelises dans Blender
 * ({@code tools/cinematic/build_light_technique_assets.py}), fixes dans le monde, en lumiere additive.
 *
 * <p>Deux sources, toutes deux deja envoyees par le serveur (protocole inchange) :</p>
 * <ul>
 *     <li>les {@link LightEffectEntity} (lames, manche du fouet, orbes d'eclair, colonne du rayon,
 *     perles du soin), dont l'age et la duree de vie portent la frise ({@link LightVfxPhases}) ;</li>
 *     <li>les {@link LightFxPacket} (traits, faisceaux, sphere de charge, onde, impacts), qui deviennent
 *     des effets passagers.</li>
 * </ul>
 * <p>Tout est client et n'arbitre rien : degats, cout, recharge et destruction restent au serveur. Sans
 * maillage charge, le rendu GeckoLib et les particules de {@link LightFx} restent en place.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class LightTechniqueFx {
    /** Palette relevee dans {@code 05-references.md}. */
    static final int WHITE = 0xFFFFFF;
    static final int IVORY = 0xFFF1C9;
    static final int GOLD = 0xFFD65A;
    static final int SATURATED = 0xE9C23A;
    static final int DUST = 0x9C8B74;

    /** Coeur de la lumiere de l'elfe noir : un noir chaud, cerne de la meme lumiere que Patry (ni violet, ni fumee). */
    static final int INK = 0x0B0907;
    /** Part de la section laissee au coeur noir, et elargissement du lisere : d'un trait fin, puis d'un gros volume. */
    private static final float INK_WIDTH = .72f, RIM_WIDTH = 1.32f, INK_WIDE = .88f, RIM_WIDE = 1.1f;

    /** Forme dont on dessine ou recoit l'effet en cours : {@link #axial} y prend ses couleurs. */
    private static LightForm look = LightForm.BASE;
    /** Passe du coeur noir, en melange normal, par-dessus le lisere additif. */
    private static boolean ink;

    /** Teinte d'une couleur de la palette dans la forme donnee : le protecteur tire vers la seve et l'herbe claire. */
    static int tint(int color, LightForm form) {
        if (form != LightForm.GUARDIAN) return color;
        return switch (color) {
            case IVORY -> 0xEFFFD8;
            case GOLD -> 0xC6E884;
            case SATURATED -> 0x8FCB6E;
            default -> color;
        };
    }

    /** Un trait aussi fin est un segment du fouet (taille 0,12) ; au-dessus, le trait d'une lame (0,20). */
    static final float WHIP_TRAIL_MAX = .14f;
    private static final double RANGE = 96;
    private static final double ENTITY_RANGE = 128;
    private static final int MAX_BURSTS = 256;
    private static final int HEAL_PEARLS = 24;

    private static final ResourceLocation RING_TEXTURE = texture("ring");
    private static final ResourceLocation FAN_TEXTURE = texture("fan");
    private static float[] blade, star, segment, handle, orb, drop, column, pearl, rubble;

    private static final List<Burst> BURSTS = new ArrayList<>();
    /** Lames deja tirees (id d'entite → tick client du tir) : la lame part avec son trait. */
    private static final Map<Integer, Long> FIRED = new HashMap<>();
    /** Portee affichee de chaque rayon, coupee au premier bloc une fois pour toutes. */
    private static final Map<Integer, Double> REACH = new HashMap<>();

    private LightTechniqueFx() {}

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "textures/cinematic/light/" + name + ".png");
    }

    private static ResourceLocation mesh(String name) {
        return ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/light/" + name + ".json");
    }

    /** Vrai une fois un chargement tente : un maillage manquant n'est signale qu'une fois. */
    private static boolean attempted;

    private static void load(ResourceManager resources) {
        attempted = true;
        blade = CinematicMesh.read(resources, mesh("swords_blade"), "de lumiere");
        star = CinematicMesh.read(resources, mesh("impact_star"), "de lumiere");
        segment = CinematicMesh.read(resources, mesh("whip_segment"), "de lumiere");
        handle = CinematicMesh.read(resources, mesh("whip_handle"), "de lumiere");
        orb = CinematicMesh.read(resources, mesh("orb"), "de lumiere");
        drop = CinematicMesh.read(resources, mesh("flash_drop"), "de lumiere");
        column = CinematicMesh.read(resources, mesh("shaft_column"), "de lumiere");
        pearl = CinematicMesh.read(resources, mesh("heal_pearl"), "de lumiere");
        rubble = CinematicMesh.read(resources, mesh("rubble"), "de lumiere");
    }

    /**
     * Le listener de rechargement ({@link Loader}) n'a jamais ete appele en client de dev : sans maillage, le
     * rendu neuf restait eteint. On charge donc a la premiere utilisation depuis le gestionnaire du client ;
     * le listener reste pour les rechargements de ressources (F3+T).
     */
    private static boolean loaded() {
        if (!attempted) {
            ResourceManager resources = Minecraft.getInstance().getResourceManager();
            if (resources != null) load(resources);
        }
        return blade != null && star != null && segment != null && handle != null && orb != null && drop != null
                && column != null && pearl != null && rubble != null;
    }

    /** Vrai si l'entite est dessinee ici : le rendu GeckoLib s'efface alors. L'ultime garde le sien. */
    public static boolean drawsMesh(LightEffectEntity effect) {
        return effect.form() != Form.ARROW && loaded();
    }

    // ------------------------------------------------------------------ paquets

    /**
     * Transforme un paquet d'effet en volumes passagers. Renvoie vrai s'il est pris en charge : {@link LightFx}
     * n'ajoute alors que des etincelles d'accent.
     */
    public static boolean receive(LightFxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (!loaded() || mc.level == null) return false;
        Vec3 start = packet.start(), end = packet.end();
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(start) > RANGE * RANGE) return true;
        long now = mc.level.getGameTime();
        float size = Mth.clamp(packet.size(), .05f, 20f);
        look = packet.look();
        switch (packet.shape()) {
            case ORB -> add(new Burst(near(mc.level, start, Form.HEAL, 2.5) != null ? Kind.SOFT : Kind.ORB,
                    start, end, size, now, 0, Vec3.ZERO));
            case TRAIL -> {
                fire(mc.level, start, now);
                boolean whip = size <= WHIP_TRAIL_MAX;
                add(new Burst(whip ? Kind.WHIP : Kind.STREAK, start, end, size, now, 0, Vec3.ZERO));
                if (whip) whipContact(mc.level, start, end, now);
            }
            case BLADE -> {
                // L'armement envoie aussi une lame la ou nait l'entite : elle la dessine deja.
                if (near(mc.level, start, Form.SWORD, .9) == null) {
                    add(new Burst(Kind.BLADE, start, end, size, now, 0, Vec3.ZERO));
                }
            }
            case RAY -> {
                // Le rayon du chatiment porte sa colonne par son entite ; les autres faisceaux sont des bandes.
                if (near(mc.level, start, Form.SHAFT, 1.6) == null) {
                    add(new Burst(Kind.BAND, start, end, size, now, 0, Vec3.ZERO));
                }
            }
            case RING -> add(new Burst(Kind.RING, start, end, size, now, 0, Vec3.ZERO));
            case IMPACT -> impact(mc.level, start, end.subtract(start), size, now, true);
        }
        return true;
    }

    /** Etoile a quatre branches, gravats et poussiere du bloc touche. */
    private static void impact(ClientLevel level, Vec3 point, Vec3 incoming, float radius, long now, boolean withStar) {
        Vec3 normal = normalAt(level, point, incoming);
        long seed = BlockPos.containing(point).asLong();
        if (withStar) add(new Burst(Kind.STAR, point.add(normal.scale(.05)), point, radius, now, seed, normal));
        double intensity = BCConfig.COMBAT_EFFECTS.get() * particleFactor();
        int chunks = Math.min(10, (int) Math.round((withStar ? 5 : 3) * Math.min(2, radius) * intensity));
        RandomSource random = RandomSource.create(seed);
        Vec3 side = perpendicular(normal);
        Vec3 other = side.cross(normal);
        for (int i = 0; i < chunks; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double spread = .12 + random.nextDouble() * .22;
            Vec3 velocity = normal.scale(.18 + random.nextDouble() * .25)
                    .add(side.scale(Math.cos(angle) * spread)).add(other.scale(Math.sin(angle) * spread));
            add(new Burst(Kind.RUBBLE, point, point, (float) (.2 + random.nextDouble() * .3), now, random.nextLong(), velocity));
        }
        BlockState state = solidNear(level, point, normal);
        if (state == null) return;
        int dust = (int) Math.round((withStar ? 10 : 6) * intensity);
        var particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < dust; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            Vec3 drift = normal.scale(.08 + random.nextDouble() * .12)
                    .add(side.scale(Math.cos(angle) * .1)).add(other.scale(Math.sin(angle) * .1));
            level.addParticle(particle, point.x, point.y, point.z, drift.x, drift.y, drift.z);
        }
    }

    /** Un segment de fouet qui finit contre un bloc : l'entaille souleve un eventail de poussiere. */
    private static void whipContact(ClientLevel level, Vec3 start, Vec3 end, long now) {
        Vec3 direction = end.subtract(start);
        if (direction.lengthSqr() < 1.0e-4) return;
        Vec3 ahead = end.add(direction.normalize().scale(.35));
        if (level.getBlockState(BlockPos.containing(ahead)).isAir()) return;
        Vec3 normal = normalAt(level, end, direction);
        add(new Burst(Kind.FAN, end, end.add(direction), 1, now, BlockPos.containing(end).asLong(), normal));
        impact(level, end, direction, .8f, now, false);
    }

    /** Une lame dont le trait part de sa position est tiree : elle s'efface en filant. */
    private static void fire(ClientLevel level, Vec3 start, long now) {
        Entity sword = near(level, start, Form.SWORD, .9);
        if (sword != null) FIRED.putIfAbsent(sword.getId(), now);
    }

    private static LightEffectEntity near(ClientLevel level, Vec3 point, Form form, double radius) {
        LightEffectEntity best = null;
        double bestDistance = radius * radius;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LightEffectEntity effect) || effect.form() != form) continue;
            if (form == Form.SWORD && FIRED.containsKey(effect.getId())) continue;
            double distance = effect.position().distanceToSqr(point);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = effect;
            }
        }
        return best;
    }

    private static void add(Burst burst) {
        if (BURSTS.size() >= MAX_BURSTS) BURSTS.remove(0);
        BURSTS.add(burst);
    }

    private static double particleFactor() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> .5;
            case MINIMAL -> 0;
        };
    }

    /** Normale de la face touchee, deduite des blocs voisins ; le sens du trait sert de repli. */
    static Vec3 normalAt(ClientLevel level, Vec3 point, Vec3 incoming) {
        BlockPos at = BlockPos.containing(point);
        boolean inside = !level.getBlockState(at).isAir();
        Direction best = null;
        double bestGap = Double.MAX_VALUE;
        for (Direction direction : Direction.values()) {
            boolean neighbourAir = level.getBlockState(at.relative(direction)).isAir();
            // Dans un bloc : on sort par la face la plus proche donnant sur l'air.
            // Dans l'air : la normale s'oppose a la face pleine la plus proche.
            if (inside != neighbourAir) continue;
            double local = switch (direction.getAxis()) {
                case X -> point.x - at.getX();
                case Y -> point.y - at.getY();
                case Z -> point.z - at.getZ();
            };
            double gap = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - local : local;
            if (gap < bestGap) {
                bestGap = gap;
                best = direction;
            }
        }
        if (best != null) {
            Vec3 n = Vec3.atLowerCornerOf(best.getNormal());
            return inside ? n : n.reverse();
        }
        return incoming.lengthSqr() > 1.0e-4 ? incoming.normalize().reverse() : new Vec3(0, 1, 0);
    }

    private static BlockState solidNear(ClientLevel level, Vec3 point, Vec3 normal) {
        BlockState state = level.getBlockState(BlockPos.containing(point));
        if (!state.isAir()) return state;
        state = level.getBlockState(BlockPos.containing(point.subtract(normal.scale(.6))));
        return state.isAir() ? null : state;
    }

    // ------------------------------------------------------------------ poussiere de la tranchee

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused() || !loaded()) return;
        double intensity = BCConfig.COMBAT_EFFECTS.get() * particleFactor();
        if (intensity <= 0) return;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living) aura(mc, living, intensity);
            if (!(entity instanceof LightEffectEntity effect) || effect.form() != Form.SHAFT) continue;
            float u = LightVfxPhases.shaftTime(effect.tickCount, effect.lifetime());
            // La tranchee est creusee du tick 4 au tick 6 de la frise : la poussiere monte le long du sillon.
            if (u < LightVfxPhases.SHAFT_SWELL_END || u >= LightVfxPhases.SHAFT_SWELL_END + 3) continue;
            trenchDust(mc.level, effect, intensity);
        }
    }

    /**
     * Aura d'une forme de Patry : des eclats noirs cernes montent de l'elfe noir, des perles claires derivent autour du
     * protecteur. Rien autour de soi a la premiere personne : un eclat devant l'oeil couvrirait l'ecran.
     */
    private static void aura(Minecraft mc, LivingEntity entity, double intensity) {
        LightForm form = LightForm.of(ClientForms.active(entity.getId()));
        if (form == LightForm.BASE || entity.isInvisible()
                || entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        RandomSource random = mc.level.random;
        if (random.nextDouble() > intensity * (form == LightForm.DARK ? .55 : .35)) return;
        double angle = random.nextDouble() * Mth.TWO_PI, distance = .45 + random.nextDouble() * .5;
        Vec3 at = entity.position().add(Math.cos(angle) * distance, random.nextDouble() * 1.7, Math.sin(angle) * distance);
        look = form;
        Vec3 drift = form == LightForm.DARK ? new Vec3(0, .05 + random.nextDouble() * .05, 0)
                : new Vec3(-Math.sin(angle) * .03, .012, Math.cos(angle) * .03);
        add(new Burst(form == LightForm.DARK ? Kind.SHARD : Kind.MOTE, at, at, (float) (.7 + random.nextDouble() * .6),
                mc.level.getGameTime(), random.nextLong(), drift));
        look = LightForm.BASE;
    }

    private static void trenchDust(ClientLevel level, LightEffectEntity shaft, double intensity) {
        Vec3 axis = shaft.heading();
        double reach = REACH.getOrDefault(shaft.getId(), shaft.stretch() * LightEffectEntity.modelLength(Form.SHAFT));
        DustParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(DUST).toVector3f(), 2.2f);
        RandomSource random = level.random;
        for (double d = 2; d < reach; d += 2 / intensity) {
            Vec3 point = shaft.position().add(axis.scale(d)).add(0, -1, 0);
            if (random.nextFloat() > .45f) continue;
            level.addParticle(dust, point.x + random.nextGaussian() * .7, point.y + random.nextDouble() * .6,
                    point.z + random.nextGaussian() * .7, 0, .03 + random.nextDouble() * .04, 0);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BURSTS.clear();
        FIRED.clear();
        REACH.clear();
    }

    // ------------------------------------------------------------------ image

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !loaded()) return;
        long tick = mc.level.getGameTime();
        float partial = event.getPartialTick();
        float time = tick + partial;
        BURSTS.removeIf(burst -> time - burst.time > burst.kind.life);
        FIRED.values().removeIf(at -> tick - at > 40);
        Vec3 camera = event.getCamera().getPosition();
        List<LightEffectEntity> effects = new ArrayList<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LightEffectEntity effect && effect.form() != Form.ARROW
                    && effect.distanceToSqr(camera) < ENTITY_RANGE * ENTITY_RANGE) effects.add(effect);
        }
        REACH.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof LightEffectEntity));
        if (effects.isEmpty() && BURSTS.isEmpty()) return;

        Matrix4f pose = event.getPoseStack().last().pose();
        // En plein jour, le coeur tire davantage vers le blanc pour rester lisible (05-references, palette).
        float white = .35f + .25f * daylight(mc.level, partial);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        // 1. Lumiere additive : volumes Blender.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        volumes(buffer, pose, camera, mc.level, effects, partial, time, white);
        BufferUploader.drawWithShader(buffer.end());

        // 1 bis. Elfe noir : le meme volume, plus etroit et noir, couvre le milieu ; il ne reste qu'un lisere clair.
        boolean dark = effects.stream().anyMatch(effect -> effect.look() == LightForm.DARK)
                || BURSTS.stream().anyMatch(burst -> burst.look == LightForm.DARK);
        if (dark) {
            RenderSystem.defaultBlendFunc();
            ink = true;
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            volumes(buffer, pose, camera, mc.level, effects, partial, time, white);
            BufferUploader.drawWithShader(buffer.end());
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, RING_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (Burst burst : BURSTS) {
                if (burst.kind == Kind.RING && burst.look == LightForm.DARK) ring(buffer, pose, camera, burst, time - burst.time);
            }
            BufferUploader.drawWithShader(buffer.end());
            ink = false;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        }

        // 2. Ondes au sol (texture posee a plat, additive).
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, RING_TEXTURE);
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        for (Burst burst : BURSTS) if (burst.kind == Kind.RING) ring(buffer, pose, camera, burst, time - burst.time);
        BufferUploader.drawWithShader(buffer.end());

        // 3. Poussiere et gravats : melange normal, couleur de terre.
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, FAN_TEXTURE);
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        for (Burst burst : BURSTS) if (burst.kind == Kind.FAN) fan(buffer, pose, camera, burst, time - burst.time);
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.depthMask(true);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (Burst burst : BURSTS) if (burst.kind == Kind.RUBBLE) chunk(buffer, pose, camera, burst, time - burst.time);
        BufferUploader.drawWithShader(buffer.end());

        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Tous les volumes d'une passe ; la passe du coeur noir ne garde que ceux de l'elfe noir. */
    private static void volumes(BufferBuilder buffer, Matrix4f pose, Vec3 camera, ClientLevel level,
                                List<LightEffectEntity> effects, float partial, float time, float white) {
        for (LightEffectEntity effect : effects) {
            look = effect.look();
            if (!ink || look == LightForm.DARK) entity(buffer, pose, camera, level, effect, partial, time, white);
        }
        for (Burst burst : BURSTS) {
            look = burst.look;
            if (!ink || look == LightForm.DARK) glow(buffer, pose, camera, burst, time - burst.time, white);
        }
        look = LightForm.BASE;
    }

    private static float daylight(ClientLevel level, float partial) {
        // getSkyDarken vaut environ 0,2 la nuit et 1 en plein jour.
        return Mth.clamp((level.getSkyDarken(partial) - .2f) / .8f, 0, 1);
    }

    /** Une entite de sort, selon sa forme et son age. */
    private static void entity(BufferBuilder buffer, Matrix4f pose, Vec3 camera, ClientLevel level,
                               LightEffectEntity effect, float partial, float time, float white) {
        float age = effect.tickCount + partial;
        int life = effect.lifetime();
        Vec3 at = effect.getPosition(partial);
        Vec3 heading = effect.heading();
        float appear = LightVfxPhases.smooth(age / 2);
        float vanish = Mth.clamp((life - age) / 3, 0, 1);
        switch (effect.form()) {
            case SWORD -> {
                // Lame 丰 de 2 blocs (echelle 0,6), pointe vers la visee ; elle tremble pendant la tenue.
                double length = 3.3 * effect.scale();
                Long fired = FIRED.get(effect.getId());
                float alpha = appear * vanish;
                Vec3 offset = Vec3.ZERO;
                if (fired != null) {
                    float flight = time - fired;
                    if (flight > 3) return;
                    offset = heading.scale(flight * 5);
                    alpha *= 1 - flight / 3;
                } else if (age > 7) {
                    Vec3 side = perpendicular(heading);
                    offset = side.scale(.035 * Mth.sin(age * 2.6f + effect.getId()));
                }
                axial(buffer, pose, camera, blade, at.add(heading.scale(length)).add(offset), heading.reverse(),
                        length, length, 0, IVORY, alpha, 0, white);
            }
            case WHIP -> {
                // Manche de 1,5 bloc ne dans le poing ; la ligne elle-meme vient des traits.
                double length = 1.5 * effect.scale();
                axial(buffer, pose, camera, handle, at, heading, length, length, 0, SATURATED,
                        LightVfxPhases.smooth(age / 3) * Mth.clamp((life - age) / 4, 0, 1), 0, white);
            }
            case FLASH -> flash(buffer, pose, camera, effect, at, heading, age, life, appear, vanish, white);
            case SHAFT -> shaft(buffer, pose, camera, level, effect, at, heading, age, life, time, white);
            case HEAL -> heal(buffer, pose, camera, effect, at, age, life, white);
            default -> {}
        }
    }

    /** Orbe de la couronne : elle s'etire en goutte deux ticks avant son faisceau, puis s'eteint. */
    private static void flash(BufferBuilder buffer, Matrix4f pose, Vec3 camera, LightEffectEntity effect, Vec3 at,
                              Vec3 heading, float age, int life, float appear, float vanish, float white) {
        double diameter = .5 * effect.scale() * (1 + .05 * Mth.sin(age * 1.3f));
        int k = LightVfxPhases.flashIndex(look, life);
        if (k >= 0) {
            int dropAge = LightVfxPhases.flashDropAge(look, k), beamAge = LightVfxPhases.flashBeamAge(look, k);
            if (age >= dropAge && age < beamAge) {
                double stretch = 1 + 1.4 * LightVfxPhases.smooth((age - dropAge) / (beamAge - dropAge));
                axial(buffer, pose, camera, drop, at, heading, diameter * stretch, diameter, 0, GOLD, 1, 0, white + .2f);
                return;
            }
            if (age >= beamAge) {
                float spent = Mth.clamp((age - beamAge) / 3, 0, 1);
                if (spent >= 1) return;
                diameter *= 1 - .5 * spent;
                vanish *= 1 - spent;
            }
        }
        axial(buffer, pose, camera, orb, at, heading, diameter, diameter, age * .2f, GOLD, appear * vanish, 0, white + .2f);
    }

    /** Colonne : filet, gonflement en 4 ticks, tenue, filament qui s'efface (05-references, rayon). */
    private static void shaft(BufferBuilder buffer, Matrix4f pose, Vec3 camera, ClientLevel level, LightEffectEntity effect,
                              Vec3 at, Vec3 heading, float age, int life, float time, float white) {
        double reach = REACH.computeIfAbsent(effect.getId(), id -> clip(level, effect));
        float u = LightVfxPhases.shaftTime(age, life);
        float alpha = LightVfxPhases.shaftAlpha(u);
        boolean filament = LightVfxPhases.shaftFilament(u);
        if (!filament) alpha *= .9f + .1f * Mth.sin(time * 1.7f);
        double full = 2.6 * effect.scale();
        double width = filament ? full : full * LightVfxPhases.shaftWidth(u);
        axial(buffer, pose, camera, column, at, heading, reach, width, time * .15f, IVORY, alpha,
                filament ? .9f : 0, white + .3f);
        // La sphere tenue a deux mains se vide dans la colonne pendant le gonflement.
        float sphere = 1 - Mth.clamp(u / LightVfxPhases.SHAFT_SWELL_END, 0, 1);
        if (sphere > 0) axial(buffer, pose, camera, orb, at, heading, .9 * (1 + .4 * (1 - sphere)), .9, 0, IVORY, sphere, 0, white + .3f);
        // Eclat au point d'impact pendant la tenue.
        if (u >= LightVfxPhases.SHAFT_SWELL_END && u < LightVfxPhases.SHAFT_HOLD_END + 2) {
            float hit = 1 - Mth.clamp((u - LightVfxPhases.SHAFT_HOLD_END) / 2, 0, 1);
            double burst = full * .9 * (1 + .08 * Mth.sin(time * 2.1f));
            axial(buffer, pose, camera, orb, at.add(heading.scale(reach)), heading, burst, burst, time * .3f, WHITE,
                    .8f * hit, 0, white + .3f);
        }
    }

    /** Portee affichee : jusqu'au premier bloc (simple affichage, le toucher reste au serveur). */
    private static double clip(ClientLevel level, LightEffectEntity effect) {
        double reach = effect.stretch() * LightEffectEntity.modelLength(Form.SHAFT);
        Vec3 from = effect.position();
        Vec3 to = from.add(effect.heading().scale(reach));
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS ? reach : Math.max(.5, hit.getLocation().distanceTo(from));
    }

    /** Essaim de perles dorees qui converge vers le torse puis se disperse. */
    private static void heal(BufferBuilder buffer, Matrix4f pose, Vec3 camera, LightEffectEntity effect, Vec3 at,
                             float age, int life, float white) {
        Vec3 center = at.add(0, .95, 0);
        float radius = LightVfxPhases.healRadius(age, life);
        double size = .12 * effect.scale() / 1.15;
        Vec3 up = new Vec3(0, 1, 0);
        for (int i = 0; i < HEAL_PEARLS; i++) {
            float alpha = .8f * LightVfxPhases.healAlpha(age, life, i, HEAL_PEARLS);
            if (alpha <= .01f) continue;
            double angle = i * 2.399963 + age * (i % 2 == 0 ? .11 : -.09);
            double height = (((i * .618034) % 1) - .5) * 1.5 * (radius / 1.3);
            Vec3 point = center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            axial(buffer, pose, camera, pearl, point, up, size, size, age * .4f + i, GOLD, alpha, 0, white + .25f);
        }
    }

    /** Effets passagers additifs. */
    private static void glow(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Burst burst, float dt, float white) {
        float life = burst.kind.life;
        switch (burst.kind) {
            case ORB -> {
                // Sphere de charge du rayon, orbe d'armement de l'eclair : relayee toutes les 3 ticks.
                double diameter = .8 * burst.size * (.85 + .15 * LightVfxPhases.smooth(dt));
                float alpha = Mth.clamp((life - dt) / 1.5f, 0, 1);
                axial(buffer, pose, camera, orb, burst.start, new Vec3(0, 1, 0), diameter, diameter, dt * .3f, IVORY, alpha, 0, white + .2f);
            }
            case SOFT -> {
                // Pulsation du soin : lueur douce, sans eclat.
                double diameter = .55 * burst.size * (1 + .3 * dt / life);
                axial(buffer, pose, camera, orb, burst.start, new Vec3(0, 1, 0), diameter, diameter, 0, GOLD,
                        .22f * (1 - dt / life), 1, white);
            }
            case STREAK -> {
                Vec3 axis = burst.end.subtract(burst.start);
                double reveal = Mth.clamp(dt, 0, 1);
                axial(buffer, pose, camera, segment, burst.start, axis, axis.length() * reveal, burst.size * 1.2, 0, IVORY,
                        (float) Math.pow(1 - dt / life, 1.5), 0, white + .25f);
            }
            case WHIP -> whip(buffer, pose, camera, burst, dt, white);
            case SHARD -> {
                // Eclat d'aura de l'elfe noir : une pointe verticale qui monte et s'amincit.
                float k = dt / life;
                double length = .42 * burst.size * Mth.sin(Mth.PI * Math.min(1, k * 1.15f));
                axial(buffer, pose, camera, drop, burst.start.add(burst.extra.scale(dt)), burst.extra, length, length * .34,
                        burst.seed & 7, GOLD, Math.min(1, (1 - k) * 2), 0, white);
            }
            case MOTE -> {
                float k = dt / life;
                double diameter = .09 * burst.size;
                axial(buffer, pose, camera, pearl, burst.start.add(burst.extra.scale(dt)), new Vec3(0, 1, 0), diameter, diameter,
                        dt * .2f, GOLD, .8f * Mth.sin(Mth.PI * k), 0, white + .2f);
            }
            case BLADE -> {
                Vec3 axis = burst.start.subtract(burst.end);
                double length = Math.max(.5, axis.length() * 1.15);
                axial(buffer, pose, camera, blade, burst.end, axis, length, length, 0, IVORY, 1 - dt / life, 0, white);
            }
            case BAND -> {
                // Faisceau de l'eclair : 1 bloc de large, plein un tick, puis un filament qui s'eteint.
                Vec3 axis = burst.end.subtract(burst.start);
                boolean filament = dt > life - 1.5f;
                double width = 2 * burst.size * (dt < 1 ? .5 + .5 * dt : 1);
                float alpha = filament ? (life - dt) / 1.5f : 1;
                axial(buffer, pose, camera, column, burst.start, axis, axis.length(), width, dt * .4f, IVORY, alpha,
                        filament ? .9f : 0, white + .3f);
            }
            case STAR -> {
                double scale = Mth.clamp(burst.size * .8, .8, 1.6);
                scale *= dt < 1.5f ? 1.2 * LightVfxPhases.smooth(dt / 1.5f) : 1.2 - .25 * (dt - 1.5) / (life - 1.5);
                axial(buffer, pose, camera, star, burst.start, burst.extra, scale, scale, (burst.seed & 255) * .0245f,
                        WHITE, 1 - dt / life, 0, white + .4f);
            }
            default -> {}
        }
    }

    /**
     * Segment de la ligne du fouet. Les deux bouts ondulent selon leur position dans le monde, pour que
     * deux segments voisins restent soudes ; l'ondulation (au plus 0,25 bloc) ne change pas la zone de toucher.
     */
    private static void whip(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Burst burst, float dt, float white) {
        float life = burst.kind.life;
        Vec3 direction = burst.end.subtract(burst.start);
        Vec3 side = perpendicular(direction);
        float damp = .25f * (1 - dt / life);
        Vec3 from = burst.start.add(side.scale(damp * Mth.sin(dt * 1.6f + phase(burst.start))));
        Vec3 to = burst.end.add(side.scale(damp * Mth.sin(dt * 1.6f + phase(burst.end))));
        Vec3 axis = to.subtract(from);
        float alpha = dt < 2 ? 1 : 1 - (dt - 2) / (life - 2);
        axial(buffer, pose, camera, segment, from, axis, axis.length(), .2, 0, SATURATED, alpha, 0, white);
    }

    private static float phase(Vec3 point) {
        return (float) ((point.x + point.z) * .9 + point.y * .4);
    }

    /** Onde au sol : anneau qui s'ouvre puis palit. */
    private static void ring(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Burst burst, float dt) {
        float life = burst.kind.life;
        double radius = burst.size * (.3 + .95 * LightVfxPhases.smooth(dt / 8));
        float alpha = .9f * (1 - dt / life);
        double turn = dt * .05;
        Vec3 a = new Vec3(Math.cos(turn), 0, Math.sin(turn)).scale(radius);
        Vec3 b = new Vec3(-Math.sin(turn), 0, Math.cos(turn)).scale(radius);
        if (ink) quad(buffer, pose, camera, burst.start.add(0, .07, 0), a.scale(.9), b.scale(.9), INK, alpha);
        else quad(buffer, pose, camera, burst.start.add(0, .06, 0), a, b, tint(GOLD, burst.look), alpha);
    }

    /** Eventail de poussiere dresse contre la paroi entaillee par le fouet. */
    private static void fan(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Burst burst, float dt) {
        float life = burst.kind.life;
        double size = 1.6 + 1.2 * LightVfxPhases.smooth(dt / life);
        Vec3 normal = burst.extra;
        Vec3 side = perpendicular(normal);
        Vec3 center = burst.start.add(normal.scale(size * .5));
        quad(buffer, pose, camera, center, side.scale(size * .5), normal.scale(size * .5), DUST, .75f * (1 - dt / life));
    }

    /** Quadrilatere texture centre en {@code center}, demi-axes {@code a} et {@code b} (u le long de a). */
    private static void quad(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 center, Vec3 a, Vec3 b, int color,
                             float alpha) {
        if (alpha <= .01f) return;
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, bl = (color & 255) / 255f;
        Vec3 c = center.subtract(camera);
        Vec3[] corners = {c.subtract(a).subtract(b), c.add(a).subtract(b), c.add(a).add(b), c.subtract(a).add(b)};
        float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        for (int i = 0; i < 4; i++) {
            buffer.vertex(pose, (float) corners[i].x, (float) corners[i].y, (float) corners[i].z)
                    .color(r, g, bl, alpha).uv(uv[i][0], uv[i][1]).endVertex();
        }
    }

    /** Gravat : eclat projete, qui retombe et s'efface ; ombre simple selon sa normale. */
    private static void chunk(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Burst burst, float dt) {
        float life = burst.kind.life;
        Vec3 v = burst.extra;
        Vec3 at = burst.start.add(v.scale(dt)).add(0, -.04 * dt * dt / 2, 0);
        float alpha = Mth.clamp((life - dt) / 6, 0, 1);
        if (alpha <= .01f) return;
        double size = burst.size;
        float spin = dt * .35f + (burst.seed & 63) * .1f;
        float cos = Mth.cos(spin), sin = Mth.sin(spin);
        float r = (DUST >> 16 & 255) / 255f, g = (DUST >> 8 & 255) / 255f, b = (DUST & 255) / 255f;
        double ox = at.x - camera.x, oy = at.y - camera.y, oz = at.z - camera.z;
        for (int i = 0; i < rubble.length; i += 7) {
            float x = rubble[i] * cos - rubble[i + 2] * sin, z = rubble[i] * sin + rubble[i + 2] * cos;
            float ny = rubble[i + 4];
            float shade = .55f + .45f * Math.max(0, ny);
            buffer.vertex(pose, (float) (ox + x * size), (float) (oy + rubble[i + 1] * size), (float) (oz + z * size))
                    .color(r * shade, g * shade, b * shade, alpha).endVertex();
        }
    }

    /**
     * Pose un maillage dont l'axe long est +Y (format des volumes de lumiere) : {@code base} recoit l'origine du
     * maillage, l'axe suit {@code axis} sur {@code length} blocs, la section mesure {@code width}.
     */
    private static void axial(BufferBuilder buffer, Matrix4f pose, Vec3 camera, float[] mesh, Vec3 base, Vec3 axis,
                              double length, double width, float roll, int color, float alpha, float minGlow, float white) {
        if (axis.lengthSqr() < 1.0e-8 || length <= .01) return;
        color = tint(color, look);
        if (look == LightForm.DARK) {
            // A la premiere personne, l'orbe tenu en main boucherait la vue : il reste petit.
            if (mesh == orb && ownHand(camera, base)) {
                length *= .4;
                width *= .4;
            }
            // Le lisere garde a peu pres la meme epaisseur quelle que soit la taille du volume.
            float wide = Mth.clamp((float) (width - .4) / 1.6f, 0, 1);
            float share = ink ? Mth.lerp(wide, INK_WIDTH, INK_WIDE) : Mth.lerp(wide, RIM_WIDTH, RIM_WIDE);
            width *= share;
            // Dans la colonne, le lanceur doit voir sa cible : le volume s'eclaircit autour de lui.
            if (mesh == column && Minecraft.getInstance().options.getCameraType().isFirstPerson()
                    && inside(camera, base, axis.normalize(), length, width * .6)) alpha *= ink ? .45f : .2f;
            // Les volumes ronds sont centres sur leur origine : le lisere les entoure de tous les cotes.
            if (mesh == orb || mesh == pearl || mesh == star) length *= share;
            if (ink) {
                color = INK;
                white = 0;
            }
        }
        Vec3 up = axis.normalize();
        Vec3 right = perpendicular(up);
        Vec3 forward = right.cross(up);
        if (roll != 0) {
            Vec3 turned = right.scale(Mth.cos(roll)).add(forward.scale(Mth.sin(roll)));
            forward = turned.cross(up);
            right = turned;
        }
        CinematicMesh.place(buffer, pose, camera, mesh, base, right, up, forward, width, length, width, 0, color,
                alpha, minGlow, Math.min(1, white));
    }

    private static boolean ownHand(Vec3 camera, Vec3 at) {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson() && at.distanceToSqr(camera) < 4;
    }

    private static boolean inside(Vec3 camera, Vec3 base, Vec3 axis, double length, double radius) {
        Vec3 offset = camera.subtract(base);
        double along = offset.dot(axis);
        return along > -radius && along < length && offset.subtract(axis.scale(along)).lengthSqr() < radius * radius;
    }

    /** Un vecteur unitaire perpendiculaire, horizontal autant que possible. */
    static Vec3 perpendicular(Vec3 axis) {
        Vec3 n = axis.normalize();
        Vec3 side = n.cross(Math.abs(n.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
        return side.normalize();
    }

    private enum Kind {
        ORB(4), SOFT(6), STREAK(4), WHIP(7), BLADE(3), BAND(4), RING(12), STAR(6), FAN(10), RUBBLE(24),
        SHARD(16), MOTE(40);

        final float life;

        Kind(float life) { this.life = life; }
    }

    /** Effet passager : {@code extra} porte la normale (etoile, eventail) ou la vitesse (gravat). */
    private record Burst(Kind kind, Vec3 start, Vec3 end, float size, long time, long seed, Vec3 extra,
                         LightForm look) {
        Burst(Kind kind, Vec3 start, Vec3 end, float size, long time, long seed, Vec3 extra) {
            this(kind, start, end, size, time, seed, extra, LightTechniqueFx.look);
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Loader {
        private Loader() {}

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) LightTechniqueFx::load);
        }
    }
}
