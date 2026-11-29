package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Chrono Anastasis Ultime (時間反転究極魔法) — ch. 389, guide Perfect Grimoire p. 244.
 * Grimoire ouvert, Julius deploie un cadran colossal qui rembobine toute la zone : blessures, terrain, sorts.
 * En jeu (rayon 32) : terrain restaure (5 min), allies soignes et purifies, projectiles dissous,
 * ennemis figes 10 s.
 * [ADAPTATION du cout] Dans le lore, ce sort lui coute la vie. Ici : tout le Temps stocke, et un contrecoup
 * de 30 s (mana bloque, faiblesse, lenteur).
 */
public class UltimateAnastasisSpell extends Spell {
    public static final double RADIUS = 32;
    public static final int ENEMY_FREEZE = 200;
    public static final int BACKLASH = 600;

    public UltimateAnastasisSpell(Builder b) { super(b); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Vec3 center = caster.position();

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.ULTIMATE_CLOCK, center.x, center.y + 14, center.z, 26f, 200);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.ANASTASIS_DOME, center.x, center.y + 0.05, center.z, (float) RADIUS, 200);

        List<BlockPos> restored = BlockHistory.rewind(level, center, RADIUS, 6000);
        for (BlockPos p : restored) {
            if (level.random.nextInt(4) == 0) level.sendParticles(ModParticles.TIME_SPARK.get(), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0);
        }

        int healed = 0, frozen = 0;
        AABB box = new AABB(center, center).inflate(RADIUS);
        double r2 = RADIUS * RADIUS;
        for (Entity e : level.getEntities((Entity) null, box, Entity::isAlive)) {
            if (e.position().distanceToSqr(center) > r2) continue;
            if (e instanceof Projectile p && p.getOwner() != caster) {
                TimeStop.release(p, false);
                level.sendParticles(ModParticles.TIME_SPARK.get(), p.getX(), p.getY(), p.getZ(), 6, 0.2, 0.2, 0.2, 0);
                p.discard();
            } else if (e instanceof LivingEntity l) {
                boolean ally = l == caster || l instanceof Player || (l instanceof OwnableEntity o && caster.getUUID().equals(o.getOwnerUUID()));
                if (l instanceof RpgNpcEntity npc && !npc.mayFight(caster)) {
                    if (RpgDiplomacy.between(npc, caster) == RpgKingdom.Relation.ALLIED) {
                        restore(l);
                        healed++;
                    }
                    continue;
                }
                if (ally && !(l instanceof Enemy)) {
                    restore(l);
                    healed++;
                } else if (TimeStop.freeze(l, ENEMY_FREEZE, caster) > 0) {
                    frozen++;
                }
            }
        }

        // Contrecoup (adaptation du « prix de sa vie »)
        long now = level.getGameTime();
        ctx.data().blockRegenUntil(now + BACKLASH);
        caster.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, BACKLASH, 1));
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BACKLASH, 0));
        caster.displayClientMessage(Component.translatable("message.blackclover.ultimate_backlash").withStyle(ChatFormatting.GOLD), false);

        SpellUtil.sound(level, center, SoundEvents.BELL_BLOCK, 4f, 0.5f);
        SpellUtil.sound(level, center, SoundEvents.BEACON_ACTIVATE, 3f, 0.5f);
        SpellUtil.sound(level, center, SoundEvents.TOTEM_USE, 1.5f, 0.6f);
        SpellUtil.screenFx(level, center, RADIUS * 2, 3f, 30, 0.85f, 6);
        com.blackclover.mod.BlackClover.LOGGER.info("[Diag] Chrono Anastasis Ultime : {} blocs restaures, {} allies soignes, {} ennemis figes",
                restored.size(), healed, frozen);
        return true;
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        double r = 2 + ctx.charge() * 10;
        if (caster.tickCount % 2 == 0) {
            SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 0.1, 0), r, 24 + (int) (r * 4), 0);
        }
        if (caster.tickCount % 20 == 0) {
            SpellUtil.sound(level, caster.position(), SoundEvents.BELL_RESONATE, 1f, 0.5f + ctx.charge() * 0.5f);
            SpellUtil.screenFx(level, caster.position(), 24, 0.3f + ctx.charge(), 20, 0, 0);
        }
    }

    private static void restore(LivingEntity l) {
        l.setHealth(l.getMaxHealth());
        l.clearFire();
        List<MobEffectInstance> bad = new ArrayList<>();
        for (MobEffectInstance e : l.getActiveEffects()) if (e.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(e);
        for (MobEffectInstance e : bad) l.removeEffect(e.getEffect());
        if (l.level() instanceof ServerLevel sl) {
            sl.sendParticles(ModParticles.TIME_SPARK.get(), l.getX(), l.getY(0.5), l.getZ(), 30, l.getBbWidth(), l.getBbHeight() * 0.5, l.getBbWidth(), 0);
        }
    }
}
