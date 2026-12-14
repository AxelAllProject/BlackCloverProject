package com.blackclover.mod.combat;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ManaFxPacket;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Zone de mana, active : le lanceur tient le mana autour de lui contre un cout par seconde. Ses sorts gagnent en
 * puissance et en portee ({@link SpellUtil#powerFactor}, {@link SpellUtil#rangeFactor}), et ceux qui declarent
 * {@link Spell#manaZone()} partent du point vise au lieu de la main ({@link #origin}). Meme regle pour le joueur et
 * pour les PNJ. L'etat est transitoire : il finit a la mort, au changement de monde et a la deconnexion.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class ManaZone {
    /** Cle de recharge dans {@code ManaData}, a cote de celles des sorts. */
    public static final String COOLDOWN = "mana_zone";
    /**
     * Un PNJ ne met dans sa zone que le surplus de sa reserve. Son IA garde pour ses contres le dernier cinquieme :
     * ses sorts de portee et de zone vivent de tout ce qui est au-dessus, et une zone qui le boit l'en prive (mesure
     * du 2026-12-14, fermee a 45 % : trois fois moins de Singularites et de Renversements pour Lucifero).
     */
    private static final float NPC_OPEN = .9f, NPC_CLOSE = .7f;

    /** Zones ouvertes et tick du prochain paiement. */
    private static final Map<LivingEntity, Long> OPEN = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NPC_READY = new WeakHashMap<>();
    /** Dernier depart de sort deplace, par lanceur : lu par les GameTests. */
    private static final Map<LivingEntity, Vec3> LAST_ORIGIN = new WeakHashMap<>();

    private ManaZone() {}

    public static boolean active(LivingEntity caster) { return !caster.level().isClientSide && OPEN.containsKey(caster); }

    public static float power(LivingEntity caster) { return active(caster) ? BCConfig.MANA_ZONE_POWER.get().floatValue() : 1f; }

    public static double range(LivingEntity caster) { return active(caster) ? BCConfig.MANA_ZONE_RANGE.get() : 1; }

    public static double radius() { return BCConfig.MANA_ZONE_RADIUS.get(); }

    /** Mana d'une seconde de zone : une part de la reserve entiere, pour durer autant a tous les niveaux. */
    public static float cost(LivingEntity caster) {
        return (float) (ManaArts.maxMana(caster) * BCConfig.MANA_ZONE_COST.get() / 100);
    }

    /** Touche de zone d'un joueur : ouvre, ou referme la zone ouverte. */
    public static void toggle(ServerPlayer player) {
        if (active(player)) {
            close(player);
            return;
        }
        if (!player.isAlive() || player.isSpectator() || TimeStop.isFrozen(player)) return;
        if (!ManaArts.masters(player, StoryUnlock.MANA_ZONE)) {
            fail(player, Component.translatable("message.blackclover.mana_zone_locked"));
            return;
        }
        int cooldown = cooldown(player);
        if (cooldown > 0) {
            fail(player, Component.translatable("message.blackclover.cooldown",
                    Component.translatable("rpg.blackclover.unlock.mana_zone"), String.format("%.1f", cooldown / 20f)));
            return;
        }
        if (!open(player)) fail(player, Component.translatable("message.blackclover.no_mana", Mth.ceil(cost(player))));
    }

    /** Ouvre la zone et paie la premiere seconde. Faux, sans rien depenser, si une condition manque. */
    public static boolean open(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level) || active(caster) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || !ManaArts.masters(caster, StoryUnlock.MANA_ZONE) || cooldown(caster) > 0 || !pay(caster)) return false;
        OPEN.put(caster, level.getGameTime() + 20);
        LAST_ORIGIN.remove(caster);
        announce(caster);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_ACTIVATE, 1.1f, 1.5f);
        SpellUtil.sound(level, caster.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, .6f);
        dirty(caster);
        return true;
    }

    /** Referme la zone ; sa recharge part maintenant. */
    public static void close(LivingEntity caster) {
        if (OPEN.remove(caster) == null) return;
        long now = caster.level().getGameTime();
        int ticks = BCConfig.MANA_ZONE_COOLDOWN.get();
        if (caster instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> data.startCooldown(COOLDOWN, now, ticks));
        } else {
            NPC_READY.put(caster, now + ticks);
        }
        BCNetwork.sendNear(caster, ManaFxPacket.zoneEnd(caster));
        if (caster.level() instanceof ServerLevel level) {
            SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_DEACTIVATE, .8f, 1.5f);
        }
    }

    /** Ticks avant de pouvoir rouvrir la zone. */
    public static int cooldown(LivingEntity caster) {
        long now = caster.level().getGameTime();
        if (caster instanceof ServerPlayer player) {
            return ManaCapability.get(player).map(data -> data.cooldownRemaining(COOLDOWN, now)).orElse(0);
        }
        return (int) Math.max(0, NPC_READY.getOrDefault(caster, 0L) - now);
    }

    private static boolean pay(LivingEntity caster) {
        float cost = cost(caster);
        if (ManaArts.mana(caster) < cost && !(caster instanceof ServerPlayer player && player.isCreative())) return false;
        ManaArts.spend(caster, cost);
        return true;
    }

    private static void announce(LivingEntity caster) {
        BCNetwork.sendNear(caster, ManaFxPacket.zone(caster, ManaArts.color(caster), (float) radius()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || OPEN.isEmpty()) return;
        long now = level.getGameTime();
        for (LivingEntity caster : List.copyOf(OPEN.keySet())) {
            if (caster.level() != level) continue;
            if (!caster.isAlive() || caster.isRemoved() || !ManaArts.masters(caster, StoryUnlock.MANA_ZONE)) {
                close(caster);
            } else if (now >= OPEN.get(caster)) {
                if (!pay(caster)) {
                    if (caster instanceof ServerPlayer player) {
                        fail(player, Component.translatable("message.blackclover.no_mana", Mth.ceil(cost(player))));
                    }
                    close(caster);
                    continue;
                }
                OPEN.put(caster, now + 20);
                // Chaque seconde : les temoins qui arrivent voient la zone, et un client sans nouvelles l'efface.
                announce(caster);
            }
        }
    }

    @SubscribeEvent
    public static void changedDimension(net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        close(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        close(event.getEntity());
    }

    /**
     * Decision d'un PNJ, la meme pour tous : face a un adversaire en vue et dans le rayon, il ouvre sa zone s'il a un
     * sort qui s'en sert et une reserve bien remplie ; il la referme sans adversaire ou quand elle l'entame trop.
     */
    public static void tickNpc(RpgNpcEntity npc) {
        if (npc.tickCount % 10 != 0) return;
        LivingEntity target = npc.getTarget();
        boolean engaged = target != null && npc.mayFight(target);
        float share = ManaArts.mana(npc) / Math.max(1, ManaArts.maxMana(npc));
        if (active(npc)) {
            if (!engaged || share < NPC_CLOSE) close(npc);
        } else if (engaged && share >= NPC_OPEN && cooldown(npc) == 0 && npc.distanceTo(target) <= radius()
                && ManaArts.masters(npc, StoryUnlock.MANA_ZONE) && npc.hasLineOfSight(target) && usesZone(npc)) {
            open(npc);
        }
    }

    private static boolean usesZone(RpgNpcEntity npc) {
        MagicAttribute magic = ManaArts.magic(npc);
        return magic != null && magic.spells().stream()
                .anyMatch(spell -> spell.manaZone() && npc.definition().knowsSpell(spell.id()));
    }

    /** Ce sort part-il du point vise pour ce lanceur, maintenant ? */
    public static boolean carries(LivingEntity caster, String spell) {
        if (!active(caster)) return false;
        MagicAttribute magic = ManaArts.magic(caster);
        return magic != null && magic.spells().stream().anyMatch(known -> known.manaZone() && known.id().equals(spell));
    }

    /** Point vise par un joueur : l'etre sous le reticule que {@code touched} accepte, sinon le decor. */
    public static Vec3 aimed(ServerPlayer player, double range, Predicate<LivingEntity> touched) {
        return SpellUtil.raycastEntity(player, range, entity -> entity instanceof LivingEntity living && touched.test(living))
                instanceof LivingEntity target ? target.getBoundingBox().getCenter() : SpellUtil.aimPoint(player, range);
    }

    /** Depart d'un sort : {@link #origin(LivingEntity, String, Vec3, Vec3, double, float)} dans l'axe du regard. */
    public static Vec3 origin(LivingEntity caster, String spell, Vec3 hand, Vec3 aim, double standoff) {
        return origin(caster, spell, hand, aim, standoff, 0);
    }

    /**
     * Depart d'un sort. Hors zone ou sort non compatible : la main. Dans la zone : le point vise, {@code standoff}
     * blocs avant lui pour que le sort se lise et le touche, sans sortir du rayon. {@code yaw} ecarte les tirs d'une
     * salve autour du point vise. Le decor compte toujours : le sort nait devant un mur, jamais derriere.
     */
    public static Vec3 origin(LivingEntity caster, String spell, Vec3 hand, Vec3 aim, double standoff, float yaw) {
        if (!carries(caster, spell) || !(caster.level() instanceof ServerLevel level)) return hand;
        Vec3 eye = caster.getEyePosition();
        Vec3 sight = aim.subtract(eye);
        double distance = sight.length();
        if (distance < standoff + 1.5) return hand;
        Vec3 direction = sight.scale(1 / distance);
        Vec3 point = distance - standoff > radius() ? eye.add(direction.scale(radius()))
                : aim.subtract(direction.yRot(yaw).scale(standoff));
        if (!level.hasChunksAt(BlockPos.containing(eye), BlockPos.containing(point))) return hand;
        BlockHitResult wall = level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        if (wall.getType() != HitResult.Type.MISS) point = wall.getLocation().subtract(direction.scale(.4));
        if (point.distanceToSqr(eye) < 1) return hand;
        LAST_ORIGIN.put(caster, point);
        BCNetwork.sendNear(caster, ManaFxPacket.emerge(caster, ManaArts.color(caster), point, aim.subtract(point).normalize()));
        return point;
    }

    /** Dernier depart de sort deplace par la zone ouverte de ce lanceur ; null s'il n'y en a pas eu. */
    @javax.annotation.Nullable
    public static Vec3 lastOrigin(LivingEntity caster) { return LAST_ORIGIN.get(caster); }

    private static void dirty(LivingEntity caster) {
        if (caster instanceof ServerPlayer player) ManaCapability.get(player).ifPresent(data -> data.markDirty());
    }

    private static void fail(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }
}
