package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.registry.ModEffects;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Vieillissement accelere [LORE, sans nom] — ch. 35 et 37, ep. 26-27 : en accelerant le temps de sa cible,
 * Julius peut la vieillir au point de la reduire en poussiere en une seconde.
 * En jeu : Julius vole le temps de la cible (gros gain de Temps stocke). La cible s'affaiblit et subit des degats
 * pendant 5 s ; si sa vie tombe sous 15 %, elle tombe en poussiere (sauf les boss).
 */
public class AcceleratedAgingSpell extends Spell {
    public static final int DURATION = 100;
    public static final int HITS = 5;
    public static final int STORED_TIME_GAIN = 10;
    public static final float DUST_THRESHOLD = 0.15f;

    private record Ticket(LivingEntity target, ServerPlayer caster, float perHit, int[] hitsLeft, long[] nextAt) {}

    private static final List<Ticket> TICKETS = new ArrayList<>();

    public AcceleratedAgingSpell(Builder b) { super(b); }

    @Override
    public float baseDamage() { return 14f; }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Entity hit = SpellUtil.raycastEntity(caster, 8, e -> e instanceof LivingEntity l && l.isAlive());
        if (!(hit instanceof LivingEntity target) || ChronoStasisSpell.isOwnPet(hit, caster)) {
            caster.displayClientMessage(Component.translatable("message.blackclover.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        target.addEffect(new MobEffectInstance(ModEffects.AGING.get(), DURATION, 0), caster);
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DURATION, 1), caster);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, DURATION, 1), caster);
        float perHit = scaledDamage(ctx) / HITS;
        TICKETS.add(new Ticket(target, caster, perHit, new int[]{HITS}, new long[]{level.getGameTime() + 20}));
        ctx.data().addStoredTime(STORED_TIME_GAIN);

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.AGING_DIAL, target.getX(), target.getY(), target.getZ(), 0.9f, DURATION)
                .attachTo(target, target.getBbHeight() + 0.7f);
        ChronoStasisSpell.beam(level, caster.getEyePosition().add(caster.getViewVector(1f)), target.getBoundingBox().getCenter());
        SpellUtil.sound(level, target.position(), SoundEvents.WITHER_SHOOT, 0.4f, 1.8f);
        SpellUtil.sound(level, target.position(), SoundEvents.SAND_BREAK, 1f, 0.6f);
        return true;
    }

    /** Appele chaque tick serveur par TimeEvents. */
    public static void tickAll(MinecraftServer server) {
        if (TICKETS.isEmpty()) return;
        Iterator<Ticket> it = TICKETS.iterator();
        while (it.hasNext()) {
            Ticket t = it.next();
            LivingEntity target = t.target;
            if (!target.isAlive() || target.isRemoved() || t.hitsLeft[0] <= 0) { it.remove(); continue; }
            if (!(target.level() instanceof ServerLevel level) || level.getGameTime() < t.nextAt[0]) continue;
            t.nextAt[0] = level.getGameTime() + 20;
            t.hitsLeft[0]--;
            // Le temps vole continue de s'ecouler meme si Julius est mort ou deconnecte
            ServerPlayer caster = t.caster;
            target.invulnerableTime = 0;
            SpellUtil.hurt(target, caster, t.perHit, "Vieillissement accelere");
            level.sendParticles(ModParticles.AGE_DUST.get(), target.getX(), target.getY(0.5), target.getZ(), 10,
                    target.getBbWidth() * 0.4, target.getBbHeight() * 0.3, target.getBbWidth() * 0.4, 0.02);
            boolean boss = target.getType().is(Tags.EntityTypes.BOSSES);
            if (!boss && target.isAlive() && target.getHealth() <= target.getMaxHealth() * DUST_THRESHOLD) {
                // Reduit en poussiere
                level.sendParticles(ModParticles.AGE_DUST.get(), target.getX(), target.getY(0.5), target.getZ(), 80,
                        target.getBbWidth() * 0.5, target.getBbHeight() * 0.4, target.getBbWidth() * 0.5, 0.05);
                SpellUtil.sound(level, target.position(), SoundEvents.SAND_BREAK, 1.2f, 0.4f);
                target.invulnerableTime = 0;
                SpellUtil.hurt(target, caster, target.getHealth() + 100f, "Vieillissement accelere (poussiere)");
                it.remove();
            }
        }
    }
}
