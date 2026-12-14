package com.blackclover.mod.client.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ScreenFx;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.FourDevilsPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

import static com.blackclover.mod.magic.shadow.FourDevilsTimeline.*;

/**
 * Image de l'Union des quatre demons (docs/gameplay/NACHT.md, section 5), deroulee sur l'horloge du client (GUIDE_01,
 * section 3) : l'ombre couvre le terrain, quatre betes se dressent et plongent en lui, puis une lame d'ombre de soixante
 * blocs de large part a l'horizontale. La camera est dans {@link FourDevilsCamera}.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class FourDevilsClient {
    private static final String[] BEASTS = {"canis", "equus", "felis", "gallus"};
    /** Hauteur des bustes Blockbench, en blocs : leur echelle en decoule. */
    private static final float BUST = 3;
    private static final int CANCEL_FADE = 14;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final List<Active> ACTIVE = new ArrayList<>();

    private FourDevilsClient() {}

    static final class Active {
        final FourDevilsPacket packet;
        final Vec3 origin, heading, side;
        final ShadowStain stain;
        final List<ShadowProps.Prop> beasts = new ArrayList<>();
        /** Lance par un PNJ : le monde montre l'attaque, sans bandes noires ni voile. */
        final boolean byNpc;
        int age, cancelledAt = -1;

        Active(FourDevilsPacket packet, ClientLevel level) {
            this.packet = packet;
            this.origin = packet.origin();
            this.heading = heading(packet.yaw());
            this.side = new Vec3(-heading.z, 0, heading.x);
            this.stain = new ShadowStain(level, origin, SHADOW_RADIUS, packet.casterId());
            Entity known = level.getEntity(packet.casterId());
            this.byNpc = known != null && !(known instanceof Player);
        }

        float time(float partial) { return age + partial; }

        float presence(float partial) { return cancelledAt < 0 ? 1 : Mth.clamp(1 - (age + partial - cancelledAt) / CANCEL_FADE, 0, 1); }

        boolean mine() {
            var player = Minecraft.getInstance().player;
            return player != null && player.getId() == packet.casterId();
        }

        /** 1 pour Nacht et la zone, moins pour un temoin lointain. */
        float witness() {
            var player = Minecraft.getInstance().player;
            if (player == null) return 0;
            return mine() ? 1 : 1 - Mth.clamp((float) (player.position().distanceTo(origin) - SHADOW_RADIUS) / 64, 0, 1);
        }
    }

    static Active mine() {
        for (Active active : ACTIVE) if (active.mine() && active.cancelledAt < 0) return active;
        return null;
    }

    public static void receive(FourDevilsPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (packet.cancel()) {
            for (Active active : ACTIVE) {
                // Un lanceur disparu arrive avec l'identifiant -1 : l'origine le designe.
                if (active.cancelledAt >= 0 || active.origin.distanceToSqr(packet.origin()) > .01) continue;
                active.cancelledAt = active.age;
                ShadowProps.sink(active.packet.casterId());
            }
            return;
        }
        ACTIVE.removeIf(active -> active.packet.casterId() == packet.casterId());
        if (ACTIVE.size() > 2) ACTIVE.remove(0);
        ACTIVE.add(new Active(packet, level));
    }

    // ---------------------------------------------------------------------------------------------- horloge

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) ACTIVE.clear();
        for (Active active : ACTIVE) {
            if (active.cancelledAt < 0) events(mc.level, active);
            active.age++;
        }
        ACTIVE.removeIf(active -> active.age > END || active.cancelledAt >= 0 && active.age > active.cancelledAt + CANCEL_FADE);
        FourDevilsCamera.tick();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        FourDevilsCamera.reset();
    }

    /** Le serveur le tient sur place ; ses touches ne font pas trembler la camera en attendant sa correction. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        Active active = mine();
        if (active == null || active.age >= RELEASE) return;
        var input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    private static void events(ClientLevel level, Active active) {
        int t = active.age;
        float w = active.witness();
        if (w <= 0) return;
        if (t == 0) {
            sound(SoundEvents.SCULK_CATALYST_BLOOM, active, 4, .5f);
            sound(SoundEvents.WARDEN_HEARTBEAT, active, 4, .5f);
        }
        if (t == RISE) {
            sound(SoundEvents.WARDEN_EMERGE, active, 6, .55f);
            shake(w, 1.4f, 30);
            for (int i = 0; i < BEASTS.length; i++) {
                Vec3 at = beast(active.origin, active.packet.yaw(), i);
                Vec3 toward = active.origin.subtract(at);
                float yaw = (float) (Mth.atan2(toward.z, toward.x) * Mth.RAD_TO_DEG) - 90;
                var prop = new ShadowProps.Prop("nacht_beast_" + BEASTS[i], "rise", 80, active.packet.casterId(), at, yaw,
                        (float) BEAST_HEIGHT / BUST, MERGE - RISE);
                active.beasts.add(prop);
                ShadowProps.add(prop);
            }
        }
        if (t > RISE && t < PLUNGE && t % 12 == 0) shake(w, .5f, 10);
        if (t == RISE + 26) {
            sound(SoundEvents.WARDEN_ROAR, active, 6, .6f);
            sound(SoundEvents.WOLF_GROWL, active, 5, .4f);
        }
        if (t >= PLUNGE && t < MERGE) {
            float k = (t + 1 - PLUNGE) / (float) (MERGE - PLUNGE);
            for (int i = 0; i < active.beasts.size(); i++) {
                ShadowProps.Prop prop = active.beasts.get(i);
                prop.at = beast(active.origin, active.packet.yaw(), i).lerp(active.origin, k * k)
                        .add(0, 10 * Math.sin(Math.PI * k), 0);
                prop.scale = Mth.lerp(k * k, (float) BEAST_HEIGHT / BUST, 1.2f);
            }
        }
        if (t == PLUNGE) sound(SoundEvents.TRIDENT_RIPTIDE_3, active, 5, .45f);
        if (t == MERGE) {
            active.beasts.clear();
            sound(SoundEvents.WARDEN_SONIC_BOOM, active, 5, .6f);
            sound(SoundEvents.GENERIC_EXPLODE, active, 4, .5f);
            shake(w, 3, 18);
            ring(level, active);
        }
        if (t == SWORD) sound(SoundEvents.TRIDENT_RETURN, active, 5, .5f);
        if (t == SLASH) {
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, active, 6, .4f);
            sound(SoundEvents.WARDEN_SONIC_BOOM, active, 6, .8f);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, active, 6, .6f);
            shake(w, 5, 30);
        }
        if (t >= SLASH && t < SLASH + FLIGHT) debris(level, active, front(t + 1));
        if (t == SLASH + FLIGHT) sound(SoundEvents.GENERIC_EXPLODE, active, 5, .45f);
    }

    /** Entendu partout pareil dans la zone : la camera s'eloigne du lanceur. */
    private static void sound(SoundEvent sound, Active active, float volume, float pitch) {
        var mc = Minecraft.getInstance();
        if (active.mine()) {
            mc.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS, 1, pitch,
                    RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        } else {
            mc.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch, RandomSource.create(),
                    active.origin.x, active.origin.y, active.origin.z));
        }
    }

    private static void shake(float witness, float strength, int ticks) {
        ScreenFx.trigger(strength * (.3f + .7f * witness), ticks, 0, 0, 0xFFFFFF);
    }

    private static int quality() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
    }

    private static void ring(ClientLevel level, Active active) {
        int count = 60 / quality();
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            level.addParticle(ParticleTypes.LARGE_SMOKE, true, active.origin.x + Math.cos(angle) * 3, active.origin.y + .3,
                    active.origin.z + Math.sin(angle) * 3, Math.cos(angle) * .5, .04, Math.sin(angle) * .5);
        }
    }

    /** Terre, pierre et feuilles projetees au passage de la lame. */
    private static void debris(ClientLevel level, Active active, double reach) {
        RandomSource random = level.random;
        for (int i = 0; i < 70 / quality(); i++) {
            double across = (random.nextDouble() * 2 - 1) * HALF_WIDTH * (random.nextBoolean() ? .25 : 1);
            Vec3 at = active.origin.add(active.heading.scale(reach - random.nextDouble() * SPEED)).add(active.side.scale(across));
            BlockPos floor = BlockPos.containing(at.x, active.origin.y - .5, at.z);
            BlockState state = level.getBlockState(floor);
            if (state.isAir()) state = level.getBlockState(floor.below((int) TRENCH_DEPTH));
            Vec3 fling = active.heading.scale(.3 + random.nextDouble() * .5);
            if (!state.isAir()) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, at.x, at.y + random.nextDouble() * 4, at.z,
                        fling.x * 4, .4 + random.nextDouble(), fling.z * 4);
            }
            if (i % 4 == 0) {
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, at.x, at.y + .5, at.z,
                        fling.x * .1, .04 + random.nextDouble() * .05, fling.z * .1);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- dessin

    static boolean visible() { return !ACTIVE.isEmpty(); }

    static void draw(DarkShapes s, float partial) {
        for (Active active : ACTIVE) {
            float t = active.time(partial), presence = active.presence(partial);
            if (!active.byNpc) ShadowFx.veil(s, 0x0A0F1C, .5f * night(t) * presence * active.witness());
            // L'ombre du sol rentre dans l'epee : elle se retire jusqu'a la taille.
            float spread = t < SWORD ? ramp(t, 0, RISE) : 1 - ramp(t, SWORD, SLASH);
            active.stain.draw(s, t, spread * spread * (3 - 2 * spread), presence, ShadowFx.RIM);
            if (t >= RISE && t < MERGE) tethers(s, active, t, presence, partial);
            if (t >= PLUNGE + 8 && t < SWORD + 8) cocoon(s, active, t, presence);
            if (t >= SWORD && t < SLASH) gather(s, active, t, presence);
            if (t >= SLASH) blade(s, active, t, presence);
        }
    }

    private static float ramp(float t, float from, float to) { return Mth.clamp((t - from) / (to - from), 0, 1); }

    /** La nuit tombe avec l'ombre et se leve apres la taille. */
    private static float night(float t) { return ramp(t, 4, RISE) * (1 - ramp(t, SLASH + FLIGHT, RELEASE)); }

    /** Liens d'ombre entre lui et ses quatre demons. */
    private static void tethers(DarkShapes s, Active active, float t, float alpha, float partial) {
        float k = ramp(t, RISE + 6, RISE + 24);
        for (int i = 0; i < active.beasts.size(); i++) {
            Vec3 at = active.beasts.get(i).at, from = active.origin.add(0, 1.1, 0);
            Vec3 chest = at.add(0, active.beasts.get(i).scale * 1.2, 0);
            Vec3 bend = chest.subtract(from).cross(Y).normalize();
            for (int line = 0; line < 3; line++) {
                Vec3[] path = new Vec3[12];
                for (int p = 0; p < path.length; p++) {
                    double u = p / (double) (path.length - 1) * k;
                    path[p] = from.lerp(chest, u).add(0, Math.sin(Math.PI * u) * (1 + line), 0)
                            .add(bend.scale(Math.sin(u * 7 + t * .18 + line * 2) * .8 * u));
                }
                s.strip(Pass.VOID, path, .9f, ShadowFx.BLACK, .9f * alpha);
                if (line == 0) s.strip(Pass.GLOW, path, .14f, ShadowFx.RIM, .7f * alpha);
            }
        }
    }

    /** Les betes se fondent en lui : une colonne d'ombre qui l'avale, puis eclate en anneau. */
    private static void cocoon(DarkShapes s, Active active, float t, float alpha) {
        float close = ramp(t, PLUNGE + 8, MERGE - 2), open = ramp(t, MERGE, SWORD + 8);
        Vec3 base = active.origin;
        double radius = Mth.lerp(close, 7, 2.4) * (1 - .5 * open), height = 10 + 16 * close;
        float shade = close * (1 - ShadowFx.ease(open * 1.6f)) * alpha;
        int columns = 20;
        for (int i = 0; i < columns; i++) {
            double from = Math.PI * 2 * i / columns + t * .12, to = Math.PI * 2 * (i + 1) / columns + t * .12;
            Vec3 a = base.add(Math.cos(from) * radius, 0, Math.sin(from) * radius), b = base.add(Math.cos(to) * radius, 0, Math.sin(to) * radius);
            double top = height * (.6 + .4 * DarkShapes.noise(7, i)), next = height * (.6 + .4 * DarkShapes.noise(7, (i + 1) % columns));
            Vec3 c = base.add(Math.cos(to + .5) * radius * .35, next, Math.sin(to + .5) * radius * .35);
            Vec3 d = base.add(Math.cos(from + .5) * radius * .35, top, Math.sin(from + .5) * radius * .35);
            s.quad(Pass.VOID, a, b, c, d, ShadowFx.BLACK, shade, shade, 0, 0);
            s.quad(Pass.GLOW, a, a.lerp(b, .18), d.lerp(c, .18), d, ShadowFx.RIM, .35f * shade, 0, 0, 0);
        }
        if (open > 0 && open < 1) {
            float wave = 4 + 34 * ShadowFx.ease(open), fade = (1 - open) * alpha;
            s.ring(Pass.VOID, base.add(0, .3, 0), X, Z, wave, 3, ShadowFx.BLACK, .8f * fade);
            s.ring(Pass.GLOW, base.add(0, .4, 0), X, Z, wave, .7f, ShadowFx.PALE, .8f * fade);
        }
    }

    /** L'ombre du terrain remonte en spirale vers l'epee levee. */
    private static void gather(DarkShapes s, Active active, float t, float alpha) {
        float k = ramp(t, SWORD, SLASH);
        Vec3 hand = active.origin.add(0, 2.4, 0).add(active.side.scale(.6));
        for (int i = 0; i < 14; i++) {
            double turn = i * 2.4, phase = (k * 2.2 + i / 14d) % 1;
            Vec3[] path = new Vec3[8];
            for (int p = 0; p < path.length; p++) {
                double u = Mth.clamp(phase - .25 + p * .035, 0, 1), reach = 16 * (1 - u) * (1 - u), angle = turn + u * 2.6;
                path[p] = hand.add(Math.cos(angle) * reach, -2.2 * (1 - u), Math.sin(angle) * reach);
            }
            float strength = (float) Math.sin(Math.PI * phase) * alpha;
            s.strip(Pass.VOID, path, .5f, ShadowFx.BLACK, .9f * strength);
            s.strip(Pass.GLOW, path, .08f, ShadowFx.RIM, .7f * strength);
        }
    }

    /**
     * La lame : un croissant noir couche, epais au centre, qui file devant lui et laisse un sillage. Le lisere clair n'est
     * que sur le tranchant.
     */
    private static void blade(DarkShapes s, Active active, float t, float alpha) {
        double reach = front(t);
        float fly = 1 - ramp(t, SLASH + FLIGHT - 1, SLASH + FLIGHT + 6), open = ShadowFx.ease((t - SLASH) / 4);
        Vec3 base = active.origin.add(0, 1.3, 0).add(active.heading.scale(reach));
        int segments = 36;
        if (fly > 0) {
            for (int echo = 0; echo < 4; echo++) {
                float a = alpha * fly * (1 - echo * .24f);
                Vec3 shift = active.heading.scale(-echo * 3.2);
                for (int i = 0; i < segments; i++) {
                    double u = i / (double) segments * 2 - 1, v = (i + 1) / (double) segments * 2 - 1;
                    Vec3 edgeA = edge(active, base, u, open).add(shift), edgeB = edge(active, base, v, open).add(shift);
                    Vec3 backA = active.heading.scale(-9 * (1 - u * u) * open), backB = active.heading.scale(-9 * (1 - v * v) * open);
                    Vec3 thickA = Y.scale(1.7 * (1 - u * u) * open), thickB = Y.scale(1.7 * (1 - v * v) * open);
                    Vec3 ridgeA = edgeA.add(backA.scale(.4)), ridgeB = edgeB.add(backB.scale(.4));
                    for (int face = -1; face <= 1; face += 2) {
                        Vec3 highA = ridgeA.add(thickA.scale(face)), highB = ridgeB.add(thickB.scale(face));
                        s.quad(Pass.VOID, edgeA, edgeB, highB, highA, ShadowFx.BLACK, a, a, a, a);
                        s.quad(Pass.VOID, highA, highB, edgeB.add(backB), edgeA.add(backA), ShadowFx.BLACK, a, a, 0, 0);
                    }
                    if (echo == 0) {
                        Vec3 out = active.heading.scale(.7);
                        s.quad(Pass.GLOW, edgeA, edgeB, edgeB.add(out), edgeA.add(out), ShadowFx.PALE, a, a, 0, 0);
                        s.quad(Pass.GLOW, edgeA, edgeB, ridgeB.add(thickB), ridgeA.add(thickA), ShadowFx.RIM, .8f * a, .8f * a, 0, 0);
                    }
                }
            }
        }
        // Rideau d'ombre dresse sur la tranchee, qui retombe.
        float curtain = (1 - ramp(t, SLASH + 8, RELEASE)) * alpha;
        int pieces = (int) (reach / 4);
        for (int i = 0; i < pieces; i++) {
            double from = i * 4, to = from + 4, high = 9 * DarkShapes.noise(3, i) * curtain + 1, next = 9 * DarkShapes.noise(3, i + 1) * curtain + 1;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 edge = active.side.scale(side * (TRENCH_HALF - .4));
                Vec3 a = active.origin.add(active.heading.scale(from)).add(edge), b = active.origin.add(active.heading.scale(to)).add(edge);
                s.quad(Pass.VOID, a, b, b.add(0, next, 0), a.add(0, high, 0), ShadowFx.BLACK, .8f * curtain, .8f * curtain, 0, 0);
                s.quad(Pass.GLOW, a, b, b.add(0, .5, 0), a.add(0, .5, 0), ShadowFx.RIM, .6f * curtain, .6f * curtain, 0, 0);
            }
        }
        // Eclair blanc d'un instant, au depart du coup.
        float flash = (1 - ramp(t, SLASH, SLASH + 3)) * alpha;
        if (flash > 0 && !active.byNpc) {
            Vec3 forward = new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector());
            Vec3 middle = s.camera().add(forward.scale(.25)), u = s.right.scale(2), v = s.up.scale(2);
            float a = .35f * flash * active.witness();
            s.quad(Pass.GLOW, middle.subtract(u).subtract(v), middle.add(u).subtract(v), middle.add(u).add(v), middle.subtract(u).add(v),
                    ShadowFx.PALE, a, a, a, a);
        }
    }

    /** Tranchant du croissant : {@code u} va de -1 a 1 d'une pointe a l'autre. */
    private static Vec3 edge(Active active, Vec3 base, double u, float open) {
        return base.add(active.side.scale(u * HALF_WIDTH * open)).add(active.heading.scale(-14 * u * u * open));
    }

    // ---------------------------------------------------------------------------------------------- cadre

    private static float letterbox(float partial) {
        float best = 0;
        for (Active active : ACTIVE) {
            if (active.byNpc) continue;
            float t = active.time(partial), on = ramp(t, 0, 8) * (1 - ramp(t, RELEASE - 4, RELEASE + 8)) * active.presence(partial);
            best = Math.max(best, on * (active.mine() && BCConfig.CINEMATIC_CAMERA.get() ? .115f : .05f * active.witness()));
        }
        return best;
    }

    @SubscribeEvent
    public static void hud(RenderGuiOverlayEvent.Pre event) {
        if (FourDevilsCamera.weight(event.getPartialTick()) < .5f) return;
        if (!event.getOverlay().id().getPath().equals("four_devils_letterbox")) event.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Overlays {
        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("four_devils_letterbox", (gui, graphics, partial, width, height) -> {
                int size = Math.round(height * letterbox(partial));
                if (size <= 0) return;
                graphics.fill(0, 0, width, size, 0xFF000000);
                graphics.fill(0, height - size, width, height, 0xFF000000);
            });
        }
    }
}
