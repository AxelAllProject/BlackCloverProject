package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatInputPacket;
import com.blackclover.mod.network.CombatInputPacket.Intent;
import com.blackclover.mod.network.CombatPosePacket;
import com.blackclover.mod.client.gravity.LuciferoPoses;
import com.blackclover.mod.client.render.CombatAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class CombatClient {
    private static CombatStyle style = CombatStyle.FISTS;
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();
    /** Fondu d'entree depuis la pose courante, en ticks : la garde s'installe pendant la preparation. */
    private static final float ENTER_TICKS = 2.5f;
    /**
     * Coup enchaine en pleine sortie du precedent : le clip demarre a sa preparation (progression .2, soit
     * 2,4 ticks sur 6 avant le contact) au lieu de repartir de la garde. Le fondu part de la pose affichee, la
     * lame va donc droit vers l'armee du coup suivant, sans aller-retour par la garde. Le contact ne bouge pas.
     */
    private static final float CHAIN_SKIP = .2f;
    /**
     * Clip lu a vitesse constante : vitesse minimale par rapport au clip d'origine. Une preparation plus courte que
     * le contact du serveur garde sa premiere pose le temps qu'il faut, au lieu d'un ralenti mou.
     */
    private static final float MIN_RATE = .8f;
    /** Clip lu a vitesse constante : fondu de sortie vers l'animation de base, le clip continuant de jouer. */
    private static final float SOURCE_EXIT_TICKS = 4;
    /** Ralenti d'impact d'un clip lu a vitesse constante : vitesse au creux, au milieu de la pause. */
    private static final float HITSTOP_FLOOR = .12f;
    /** Part de la pause configuree reellement jouee : plus longue, chaque contact ramollissait l'enchainement. */
    private static final float HITSTOP_PACE = .5f;
    /** Numero de chaque coup recu : un rendu sait ainsi qu'un nouveau coup commence et fond depuis sa pose. */
    private static int serials;
    /** Derniere pose rendue de chaque modele de combat, origine du fondu quand un coup en coupe un autre. */
    private static final Map<Entity, float[]> LAST_POSE = new WeakHashMap<>();
    /** Tick de jeu de la derniere pose memorisee : une pose plus ancienne ne decrit plus l'entite. */
    private static final Map<Entity, Long> LAST_POSE_TICK = new WeakHashMap<>();

    /** C enfonce au dernier tick, tel qu'envoye au serveur. */
    private static boolean guarding;

    private CombatClient() {}

    /** Porte-t-il l'arme de ce style ? Une forme armee n'a besoin d'aucun objet, comme cote serveur. */
    public static boolean wields(LivingEntity entity, CombatStyle wanted) {
        var form = ClientForms.active(entity.getId());
        return form != null && form.style() == wanted || wanted.matches(entity.getMainHandItem());
    }

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.screen != null || mc.player == null || mc.player.isSpectator()
                || mc.player.isUsingItem() || !wields(mc.player, style)
                || (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        BCNetwork.sendToServer(new CombatInputPacket(Intent.ATTACK));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        while (BCKeys.COMBAT_STYLE.consumeClick()) BCNetwork.sendToServer(new CombatInputPacket(Intent.STYLE));
        while (BCKeys.TECHNIQUE.consumeClick()) {
            if (mc.screen == null) BCNetwork.sendToServer(new CombatInputPacket(Intent.TECHNIQUE));
        }
        while (BCKeys.PROJECTION.consumeClick()) {
            if (mc.screen == null) BCNetwork.sendToServer(new CombatInputPacket(Intent.PROJECTION));
        }
        // Garde d'esquive tenue : seuls l'appui et le relachement partent au serveur.
        while (BCKeys.GUARD.consumeClick()) {}
        boolean guard = BCKeys.GUARD.isDown() && mc.screen == null;
        if (guard != guarding) {
            guarding = guard;
            BCNetwork.sendToServer(new CombatInputPacket(guard ? Intent.GUARD : Intent.GUARD_RELEASE));
        }
        long now = mc.level.getGameTime();
        PLAYING.values().removeIf(p -> mc.level.getEntity(p.entity.getId()) != p.entity || now > p.start + p.tail());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PLAYING.clear();
        guarding = false;
        LAST_POSE.clear();
        LAST_POSE_TICK.clear();
        style = CombatStyle.FISTS;
    }

    public static void receive(CombatPosePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (packet.step() == -2) {
            style = packet.style();
            return;
        }
        if (packet.step() == -1) {
            PLAYING.remove(packet.entityId());
            return;
        }
        Entity entity = mc.level.getEntity(packet.entityId());
        if (entity == null || packet.step() < 0 || packet.step() >= CombatAction.animationSlots()
                || packet.impactTick() <= 0 || packet.impactTick() >= packet.ticks()
                || packet.hold() >= packet.ticks() - packet.impactTick()) return;
        long now = mc.level.getGameTime();
        if (!packet.hit()) {
            Playing previous = PLAYING.get(packet.entityId());
            CastGesture gesture = CastGesture.at(packet.step());
            // Un corps qui joue deja son propre clip de sort (Patry, Nacht, Lucifero) n'a pas besoin du geste commun.
            if (gesture != null && (CharacterClips.frame(packet.entityId(), 0) != null
                    || LuciferoPoses.frame(packet.entityId(), 0) != null)) return;
            if (gesture == CastGesture.CHARGE && previous != null && previous.entity == entity
                    && previous.step == packet.step() && now - previous.start < previous.ticks) {
                // Charge toujours tenue : la pose se prolonge sans repartir de son debut.
                int longer = (int) (now - previous.start);
                PLAYING.put(packet.entityId(), new Playing(entity, previous.style, previous.step, previous.start,
                        packet.ticks() + longer, previous.impact, packet.hold() + longer, previous.linked, previous.origin,
                        previous.skip, previous.follows, previous.serial));
                return;
            }
            boolean live = previous != null && previous.entity == entity
                    && now - previous.start + mc.getFrameTime() < previous.tail() || RunPoses.running(entity);
            // Coup coupe en pleine sortie : on part de la pose affichee plutot que de sauter au clip suivant.
            boolean cut = live && previous != null && previous.entity == entity && now < previous.start + previous.ticks;
            boolean linked = !cut && previous != null && previous.entity == entity && previous.style == packet.style()
                    && previous.step < CombatStyle.COMBO_LENGTH && packet.step() < CombatStyle.COMBO_LENGTH
                    && (previous.step + 1) % CombatStyle.COMBO_LENGTH == packet.step()
                    && now <= previous.start + previous.ticks + 1;
            float[] origin = live ? lastPose(entity) : null;
            boolean chained = cut && origin != null && previous.style == packet.style()
                    && previous.step < CombatStyle.COMBO_LENGTH && packet.step() < CombatStyle.COMBO_LENGTH
                    && (previous.step + 1) % CombatStyle.COMBO_LENGTH == packet.step();
            // Un coup encore visible (sortie ou fondu de fin compris) : le suivant part de la pose affichee.
            boolean follows = live || linked;
            PLAYING.put(packet.entityId(), new Playing(entity, packet.style(), packet.step(), now,
                    packet.ticks(), packet.impactTick(), packet.hold(), linked,
                    origin == null ? null : origin.clone(), chained ? CHAIN_SKIP : 0, follows, ++serials));
            if (entity instanceof LivingEntity living) AerialFx.onPose(living, packet.step());
        } else {
            Playing playing = PLAYING.get(packet.entityId());
            if (playing != null && playing.entity == entity && playing.step == packet.step() && playing.style == packet.style()) {
                if (playing.hitAt < 0) {
                    float elapsed = now - playing.start + mc.getFrameTime();
                    playing.hitAt = Math.max(playing.impact, elapsed);
                    playing.hitstop = hitstop(playing.style, playing.step);
                }
            }
        }
    }

    /**
     * Pause visuelle du coup, proportionnelle a ses degats : la valeur de la config du coup le plus leger
     * du style jusqu'a celle du plus lourd. La pause reste declenchee par la confirmation serveur.
     */
    private static float hitstop(CombatStyle style, int step) {
        int light = BCConfig.COMBAT_HITSTOP.get();
        int heavy = BCConfig.COMBAT_HITSTOP_HEAVY.get();
        return Math.max(0, Math.round(HITSTOP_PACE * Mth.lerp(CombatAction.impactWeight(style, step), light, heavy)));
    }

    public static Frame frame(Entity entity, float partialTick) {
        Playing playing = PLAYING.get(entity.getId());
        if (playing == null || playing.entity != entity) return null;
        float elapsed = entity.level().getGameTime() - playing.start + partialTick;
        float tail = playing.tail();
        if (elapsed >= tail) return null;
        float progress = playing.progress(elapsed);
        boolean constant = CombatAnimations.timing(playing.style, playing.step).constant();
        // Clip a vitesse constante : le coup qui en suit un autre fond depuis la pose affichee (tableau du modele
        // vanilla, ou memoire propre du rendu GeckoLib et de la premiere personne), jamais depuis la garde.
        boolean fromPose = playing.origin != null || constant && playing.follows;
        float enter = playing.linked || fromPose ? 1 : Mth.clamp(elapsed / ENTER_TICKS, 0, 1);
        float exit = Mth.clamp((tail - elapsed) / (constant ? SOURCE_EXIT_TICKS : 2), 0, 1);
        float blend = Math.min(enter, exit);
        blend = blend * blend * (3 - 2 * blend);
        float originWeight = 0;
        int blendTicks = BCConfig.COMBAT_BLEND.get() + (constant ? 1 : 0);
        if (fromPose && blendTicks > 0) {
            float t = Mth.clamp(elapsed / blendTicks, 0, 1);
            originWeight = 1 - t * t * (3 - 2 * t);
        }
        return new Frame(playing.style, playing.step, progress, blend,
                originWeight > 0 ? playing.origin : null, originWeight, playing.serial);
    }

    /** Pose imposee au modele le temps de dessiner une image remanente, ou {@code null}. */
    private static float[] ghostPose;

    /** Memorise la pose finale du modele, pour un fondu si le prochain coup coupe celui-ci. */
    public static void storePose(Entity entity, float[] pose) {
        if (ghostPose != null) return;
        LAST_POSE.put(entity, pose);
        LAST_POSE_TICK.put(entity, entity.level().getGameTime());
    }

    /**
     * Pose rendue a ce tick ou au precedent, ou {@code null} si l'entite n'a pas ete dessinee recemment par le
     * modele de combat (corps masque par un pas eclair, rendu par Epic Fight pendant un dash, hors champ).
     */
    public static float[] lastPose(Entity entity) {
        Long tick = LAST_POSE_TICK.get(entity);
        if (tick == null || entity.level().getGameTime() - tick > 1) return null;
        return LAST_POSE.get(entity);
    }

    /** Impose une pose memorisee au prochain rendu du modele : celle d'une image remanente. */
    public static void ghostPose(float[] pose) {
        ghostPose = pose;
    }

    public static float[] ghostPose() {
        return ghostPose;
    }

    /**
     * Instant du clip a afficher. {@code progress} vaut .5 au contact ; {@code origin} est la pose de depart
     * d'un fondu du modele vanilla, a ponderer par {@code originWeight}. Un rendu sans ce tableau (GeckoLib,
     * premiere personne) fond depuis sa propre derniere pose avec le meme poids quand {@code serial} change.
     */
    public record Frame(CombatStyle style, int step, float progress, float blend, float[] origin,
                        float originWeight, int serial) {}

    private static final class Playing {
        final Entity entity;
        final CombatStyle style;
        final int step;
        final long start;
        final int ticks;
        final int impact;
        final int hold;
        final boolean linked;
        final float[] origin;
        /** Progression de depart avant le contact : 0 depuis la garde, plus pour un coup enchaine. */
        final float skip;
        /** Un coup etait encore visible a la reception : fondu depuis la pose affichee. */
        final boolean follows;
        final int serial;
        float hitstop;
        float hitAt = -1;

        /** Duree visible du clip : la pause retarde sa fin sans toucher aux timings serveur. */
        float tail() {
            return ticks + hitstop + (CombatAnimations.timing(style, step).constant() ? SOURCE_EXIT_TICKS : 2);
        }

        /**
         * Les trois temps du coup. Avant le contact, la courbe {@code x^snap} part lentement et finit sur une
         * frappe seche. Apres, la sortie freine jusqu'a la pose de fin de coup, tenue {@code hold} ticks, puis
         * le retour en garde. Sans pose tenue, la sortie freine d'un seul tenant. La pause d'impact fige le temps
         * du clip a la confirmation du serveur, la ou il en est.
         */
        float progress(float elapsed) {
            CombatAnimations.Timing timing = CombatAnimations.timing(style, step);
            if (timing.constant()) return constantProgress(elapsed, timing);
            if (hitAt >= 0 && elapsed > hitAt) elapsed = hitAt + Math.max(0, elapsed - hitAt - hitstop);
            float snap = timing.snap();
            if (elapsed <= impact) {
                return skip + (.5f - skip) * (float) Math.pow(Mth.clamp(elapsed / impact, 0, 1), snap);
            }
            float after = elapsed - impact;
            float post = Math.max(.001f, ticks - hold - impact);
            if (hold <= 0) return .5f + .5f * easeOut(after / post, snap);
            float pose = timing.hold();
            float follow = Math.max(1, post * pose);
            if (after <= follow) return .5f + .5f * pose * easeOut(after / follow, snap);
            if (after <= follow + hold) return .5f + .5f * pose;
            float back = Mth.clamp((after - follow - hold) / Math.max(.001f, post - follow), 0, 1);
            return .5f + .5f * (pose + (1 - pose) * back * back * (3 - 2 * back));
        }

        /**
         * Clip anime a la main, lu a vitesse constante d'un bout a l'autre : pas d'acceleration avant le contact,
         * pas de cassure de vitesse au contact, pas de gel en pleine coupe. La vitesse suit la cadence du coup
         * (preparation du clip ramenee au contact du serveur) sans depasser {@code rate} fois l'original, rehausse
         * comme la cadence du personnage (grade, Tempo). Une preparation trop longue est entamee en cours de route,
         * le fondu d'entree couvrant le debut saute ; le contact du clip tombe toujours sur celui du serveur.
         */
        private float constantProgress(float elapsed, CombatAnimations.Timing timing) {
            float length = timing.length();
            float contact = length * timing.impact();
            int base = CombatAction.baseImpact(style, step);
            float cadence = base > 0 ? Math.max(1, base / (float) impact) : 1;
            float rate = Mth.clamp(contact * 20 / impact, MIN_RATE, timing.rate() * (float) Math.sqrt(cadence));
            float time;
            float natural = contact * 20 / impact;
            if (elapsed < impact && natural < rate) {
                // Preparation du clip plus courte que celle du serveur meme au ralenti minimal (Projection) :
                // plutot qu'une pose figee au depart, la preparation demarre lentement et accelere jusqu'au
                // contact, ou elle rejoint la vitesse constante sans cassure.
                float e = Math.max(0, elapsed);
                float a = Math.max(0, 2 * natural - rate);
                float b = (natural * impact - a * impact) / (impact * impact);
                time = (a * e + b * e * e) / 20;
            } else {
                time = contact + rate * (dilated(elapsed) - impact) / 20;
            }
            time = Mth.clamp(time, 0, length);
            return time <= contact ? .5f * time / contact : .5f + .5f * (time - contact) / Math.max(1e-4f, length - contact);
        }

        /**
         * Pause d'impact sans arret net : le temps du clip ralentit jusqu'a {@link #HITSTOP_FLOOR} au milieu de la
         * pause et reprend en douceur. Vitesse {@code v(x) = f + (1 - f)(1 - sin(pi x))} sur la pause, integree.
         */
        private float dilated(float elapsed) {
            if (hitAt < 0 || elapsed <= hitAt || hitstop <= 0) return elapsed;
            float d = Math.min(elapsed - hitAt, hitstop);
            float slowed = HITSTOP_FLOOR * d + (1 - HITSTOP_FLOOR)
                    * (d - hitstop / Mth.PI * (1 - Mth.cos(Mth.PI * d / hitstop)));
            return hitAt + slowed + Math.max(0, elapsed - hitAt - hitstop);
        }

        private static float easeOut(float x, float snap) {
            return 1 - (float) Math.pow(1 - Mth.clamp(x, 0, 1), snap);
        }

        private Playing(Entity entity, CombatStyle style, int step, long start, int ticks, int impact, int hold,
                        boolean linked, float[] origin, float skip, boolean follows, int serial) {
            this.follows = follows;
            this.serial = serial;
            this.entity = entity;
            this.style = style;
            this.step = step;
            this.start = start;
            this.ticks = ticks;
            this.impact = impact;
            this.hold = hold;
            this.linked = linked;
            this.origin = origin;
            this.skip = skip;
        }
    }
}
