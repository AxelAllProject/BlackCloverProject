package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction.Reaction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Course de combat commune (GUIDE_02, section 6.1 ter) : au-dessus du pas de marche, le corps se couche vers l'avant,
 * les bras trainent derriere et les foulees suivent la distance parcourue. Deduite de la vitesse par le client, sans
 * paquet ; un coup, un sort ou un bond la remplace aussitot. Lucifero plane : il garde ses propres poses.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class RunPoses {
    private static final double RANGE = 64;
    /** Vitesse, en blocs par tick, au-dela de laquelle un PNJ court : un PNJ qui se promene reste en dessous. */
    private static final double NPC_SPEED = .21, PLAYER_SPEED = .2;
    /** Blocs parcourus par cycle de deux foulees, et part de cycle maximale par tick (jambes lisibles). */
    private static final double STRIDE = 3.2;
    private static final float MAX_CADENCE = .16f, FADE = .34f;
    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private RunPoses() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof RpgNpcEntity) && !(entity instanceof Player)) continue;
            LivingEntity living = (LivingEntity) entity;
            Run run = RUNS.get(living.getId());
            double dx = living.getX() - living.xOld, dz = living.getZ() - living.zOld;
            double speed = Math.sqrt(dx * dx + dz * dz);
            CombatStyle style = living.distanceToSqr(eye) > RANGE * RANGE ? null : style(living, speed, dx, dz);
            if (run == null || run.entity != living) {
                if (style == null) continue;
                RUNS.put(living.getId(), run = new Run(living));
            }
            run.lastWeight = run.weight;
            run.lastPhase = run.phase;
            if (style != null) run.style = style;
            // Un coup efface la course d'un bloc : son fondu part deja de la pose affichee.
            boolean striking = CombatClient.frame(living, 0) != null;
            run.weight = striking ? 0 : Mth.clamp(run.weight + (style != null ? FADE : -FADE), 0, 1);
            if (striking) run.lastWeight = 0;
            run.phase += Math.min(MAX_CADENCE, (float) (speed / STRIDE));
        }
        RUNS.values().removeIf(run -> run.weight <= 0 && run.lastWeight <= 0 || mc.level.getEntity(run.entity.getId()) != run.entity);
    }

    /** Style de la course, ou {@code null} si ce corps ne court pas. */
    private static CombatStyle style(LivingEntity entity, double speed, double dx, double dz) {
        if (speed > 3 || !entity.isAlive() || entity.isPassenger() || entity.isUnderWater()
                || entity.getFluidHeight(FluidTags.WATER) > .65 || entity.isFallFlying()
                || entity.isInvisible() || FlashStepFx.hidden(entity)) return null;
        if (entity instanceof Player player) {
            if (!player.isSprinting() || player.getAbilities().flying || player.isUsingItem() || speed < PLAYER_SPEED) return null;
        } else if (!(entity instanceof RpgNpcEntity npc) || npc.hovers() || npc.isCommittedToSpell() || speed < NPC_SPEED) {
            return null;
        }
        // Un recul ou un pas de cote n'est pas une course : le corps doit aller la ou il regarde.
        float yaw = entity.yBodyRot * Mth.DEG_TO_RAD;
        if (-Mth.sin(yaw) * dx + Mth.cos(yaw) * dz < speed * .5) return null;
        if (CombatStyle.SWORD.matches(entity.getMainHandItem())) return CombatStyle.SWORD;
        return entity instanceof RpgNpcEntity || CombatStyle.FISTS.matches(entity.getMainHandItem()) ? CombatStyle.FISTS : null;
    }

    /** Le corps affiche-t-il la course ? Un coup qui part fond alors depuis elle. */
    static boolean running(Entity entity) {
        Run run = RUNS.get(entity.getId());
        return run != null && run.entity == entity && run.weight > .4f;
    }

    /** Pose du corps a afficher : le coup en cours, sinon la course. La premiere personne garde ses bras vanilla. */
    public static CombatClient.Frame pose(Entity entity, float partialTick) {
        CombatClient.Frame frame = CombatClient.frame(entity, partialTick);
        if (frame != null) return frame;
        Run run = RUNS.get(entity.getId());
        if (run == null || run.entity != entity || DarkPoses.frame(run.entity, partialTick) != null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == entity) return null;
        float weight = Mth.lerp(partialTick, run.lastWeight, run.weight);
        if (weight <= 0) return null;
        float phase = Mth.frac(Mth.lerp(partialTick, run.lastPhase, run.phase));
        return new CombatClient.Frame(run.style, Reaction.RUN.slot(), phase, weight * weight * (3 - 2 * weight), null, 0, -1);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { RUNS.clear(); }

    private static final class Run {
        final LivingEntity entity;
        CombatStyle style = CombatStyle.FISTS;
        float weight, lastWeight, phase, lastPhase;

        Run(LivingEntity entity) { this.entity = entity; }
    }
}
