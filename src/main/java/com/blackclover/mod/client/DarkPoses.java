package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Pose de sort de chaque lanceur, lue par les deux apparences (GeckoLib et Player Animator). Elle est
 * deduite des memes instants serveur que les effets : aucun paquet de pose supplementaire.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DarkPoses {
    private static final String CHARGE = "dimension_slash_charge", HOLD = "dimension_slash_hold";
    /** Clip de la cinematique de l'ultime (tools/anim/make_yami_clips.py). */
    public static final String ULTIMATE = "dimension_slash_ultimate";
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();

    private DarkPoses() {}

    /**
     * Horloge des poses, en ticks du client. L'heure du monde suit le serveur et saute quand il rame : la pose de
     * l'ultime se decalerait alors de sa cinematique, qui compte les ticks du client.
     */
    private static long clock;

    /** Clip enchaine en boucle a la fin d'un autre : maintien de la Dimension Slash, katana sur l'epaule. */
    private record Loop(String clip, int length, int contact) {}

    private static final Loop HOLD_LOOP = new Loop(HOLD, 8, 4);
    private static final Loop SHOULDER_LOOP = new Loop(KatanaStance.SHOULDER_IDLE, 24, 12);

    /**
     * Clip, duree, contact et sortie d'engagement, en ticks (voir 11-competences.md et 20-animations.md).
     * {@code idle} : pose hors combat (katana), jamais engagee ; tout coup de melee la coupe aussitot.
     */
    private record Playing(Entity entity, String clip, long start, int length, int contact, int exit, Loop loop,
                           boolean idle) {
        boolean charge() { return clip.equals(CHARGE); }
    }

    public record Frame(String clip, long start, float progress, float blend, boolean blade, boolean legs) {
        /** Image de combat equivalente. Le creneau de garde n'emet aucune trainee de lame. */
        public CombatClient.Frame asCombat() {
            return new CombatClient.Frame(CombatStyle.SWORD, CombatAction.GUARD.slot(), progress, blend, null, 0f, 0);
        }
    }

    public static void play(DarkCue cue, int ownerId, int ticks) {
        switch (cue) {
            case SLASH_WINDUP -> start(ownerId, "dark_cloaked_slash", 14, 5, 7);
            case THRUST_WINDUP -> start(ownerId, "death_thrust", 22, 9, 11);
            case KI_STANCE -> start(ownerId, "ki_perception", 12, 4, 0);
            case KI_DODGE -> {
                if (ticks == DarkCue.POSE_RIPOSTE) start(ownerId, "ki_perception_riposte", 10, 4, 0);
                else if (ticks == DarkCue.POSE_DODGE) start(ownerId, "ki_perception_dodge", 8, 2, 0);
            }
            case HOLE_OPEN -> start(ownerId, "black_hole", 18, 8, 11);
            case MOON_WINDUP -> start(ownerId, "black_moon", 28, 16, 18);
            case DIM_CHARGE -> start(ownerId, CHARGE, 40, 20, Integer.MAX_VALUE);
            case DIM_RELEASE -> start(ownerId, "dimension_slash", 26, 10, 16);
            case MOON_FAIL, DIM_CANCEL, CLEAR -> PLAYING.remove(ownerId);
            default -> { }
        }
    }

    /** Pose de la cinematique de l'ultime : un seul clip sur toute la duree, engage jusqu'a la liberation. */
    public static void cinematic(int ownerId, String clip, int length, int contact) {
        start(ownerId, clip, length, contact, length);
    }

    /** Fin anticipee de la cinematique : la pose est rendue. */
    public static void stop(int ownerId) { PLAYING.remove(ownerId); }

    private static void start(int ownerId, String clip, int length, int contact, int exit) {
        Minecraft mc = Minecraft.getInstance();
        Entity owner = mc.level == null ? null : mc.level.getEntity(ownerId);
        if (owner != null) PLAYING.put(ownerId, new Playing(owner, clip, clock, length, contact, exit,
                clip.equals(CHARGE) ? HOLD_LOOP : null, false));
    }

    /** Pose de katana hors combat ; un sort en cours garde la priorite. */
    static void idle(Entity entity, String clip, int length, int contact) {
        Playing current = playing(entity);
        if (current != null && !current.idle) return;
        Loop loop = clip.equals(KatanaStance.SHOULDER) ? SHOULDER_LOOP : null;
        PLAYING.put(entity.getId(), new Playing(entity, clip, clock, length, contact, 0, loop, true));
    }

    /** Clip de katana hors combat en cours (celui de la boucle une fois enchainee), ou null. */
    static String idleClip(Entity entity) {
        Playing playing = playing(entity);
        if (playing == null || !playing.idle) return null;
        return playing.loop != null && clock - playing.start >= playing.length ? playing.loop.clip() : playing.clip;
    }

    static void clearIdle(Entity entity) {
        Playing playing = playing(entity);
        if (playing != null && playing.idle) PLAYING.remove(entity.getId());
    }

    /**
     * Une vraie pose de sort est en cours (pas une pose de katana hors combat, qui boucle sans fin) : c'est ce qui
     * allume l'aura de tenebres.
     */
    public static boolean casting(Entity entity) {
        Playing playing = playing(entity);
        return playing != null && !playing.idle && frame(entity, 0f) != null;
    }

    /** Le lanceur est engage : sa pose passe devant toute autre. */
    public static boolean engaged(Entity entity) {
        Playing playing = playing(entity);
        return playing != null && clock - playing.start < playing.exit;
    }

    private static Playing playing(Entity entity) {
        Playing playing = PLAYING.get(entity.getId());
        return playing == null || playing.entity != entity ? null : playing;
    }

    public static Frame frame(Entity entity, float partialTick) {
        Playing playing = playing(entity);
        if (playing == null) return null;
        // Un coup de melee passe devant la pose de repos, sans attendre le tick suivant.
        if (playing.idle && CombatClient.frame(entity, partialTick) != null) return null;
        float elapsed = clock - playing.start + partialTick;
        String clip = playing.clip;
        float length = playing.length, contact = playing.contact, time = elapsed;
        float blend = Mth.clamp(elapsed * .8f, 0, 1);
        if (playing.loop != null) {
            if (elapsed >= length) {
                clip = playing.loop.clip();
                length = playing.loop.length();
                contact = playing.loop.contact();
                time = (elapsed - playing.length) % length;
            }
        } else {
            if (elapsed >= length) return null;
            // Le relachement enchaine sur la derniere image de la charge : pas de fondu d'entree.
            if (clip.equals("dimension_slash") || clip.equals(ULTIMATE)) blend = 1;
            // Le retour en garde part de l'epaule, ou la boucle s'est arretee : pas de fondu d'entree non plus.
            if (clip.equals(KatanaStance.READY)) blend = Math.max(blend, .85f);
            blend = Math.min(blend, Mth.clamp((length - elapsed) * .5f, 0, 1));
        }
        float progress = time <= contact ? .5f * time / contact : .5f + .5f * (time - contact) / (length - contact);
        // En marche, les jambes restent a la course. L'estoc fait exception : sa fente est la ruee.
        boolean legs = clip.equals("death_thrust") || entity.getDeltaMovement().horizontalDistanceSqr() < 2.5e-3;
        return new Frame(clip, playing.start, Mth.clamp(progress, 0, 1), blend, !clip.equals("ki_perception"), legs);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PLAYING.clear();
            return;
        }
        if (!mc.isPaused()) clock++;
        long now = clock;
        PLAYING.values().removeIf(pose -> {
            if (mc.level.getEntity(pose.entity.getId()) != pose.entity || !pose.entity.isAlive()) return true;
            long elapsed = now - pose.start;
            if (pose.charge()) return false;
            // Reprise libre : toute action lancee apres la sortie remplace la fin du clip.
            if (elapsed >= pose.exit && CombatClient.frame(pose.entity, 0) != null) return true;
            return pose.loop == null && elapsed >= pose.length;
        });
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PLAYING.clear();
        ClientAppearance.clear();
    }
}
