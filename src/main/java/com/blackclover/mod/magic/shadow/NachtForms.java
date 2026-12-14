package com.blackclover.mod.magic.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les cinq formes de Nacht (docs/gameplay/NACHT.md, section 4). Leurs capacites sont des sorts de {@link ShadowCombat}. */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class NachtForms {
    /** Ticks qu'un PNJ passe dans une Union avant d'en changer. */
    static final int NPC_STAY = 240;
    private static final double GLIDE_PUSH = 1.1;

    public static final Form CANIS = Forms.register(union("canis", 600, 600, StoryUnlock.UNION_CANIS)
            .power(1.15f).build());
    public static final Form EQUUS = Forms.register(union("equus", 600, 800, StoryUnlock.UNION_EQUUS)
            .damageTaken(.5f).modifier(Attributes.KNOCKBACK_RESISTANCE, 1, Operation.ADDITION)
            .modifier(Attributes.MOVEMENT_SPEED, -.15, Operation.MULTIPLY_TOTAL).build());
    public static final Form FELIS = Forms.register(union("felis", 600, 600, StoryUnlock.UNION_FELIS)
            .modifier(Attributes.MOVEMENT_SPEED, .45, Operation.MULTIPLY_TOTAL)
            .behavior(new Form.Behavior() {
                @Override
                public void tick(LivingEntity entity) {
                    if (entity.tickCount % 10 == 0) {
                        entity.addEffect(new MobEffectInstance(MobEffects.JUMP, 15, 2, false, false, false));
                    }
                }
            }).build());
    public static final Form GALLUS = Forms.register(union("gallus", 600, 800, StoryUnlock.UNION_GALLUS)
            .power(1.15f).behavior(new Form.Behavior() {
                @Override
                public void tick(LivingEntity entity) {
                    // Les ailes portent la chute, sauf accroupi : il se laisse alors tomber.
                    if (entity.isShiftKeyDown()) entity.removeEffect(MobEffects.SLOW_FALLING);
                    else if (!entity.onGround() && entity.tickCount % 4 == 0) {
                        entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 8, 0, false, false, false));
                    }
                }
            }).build());
    /** Prise par l'ultime ({@link FourDevils}) ; ses quatre boucliers y vivent aussi. */
    public static final Form FOUR = Forms.register(union("four", 900, 600, StoryUnlock.UNION_FOUR)
            .power(1.4f).damageTaken(.6f).style(CombatStyle.SWORD)
            .modifier(Attributes.KNOCKBACK_RESISTANCE, 1, Operation.ADDITION)
            .modifier(Attributes.MOVEMENT_SPEED, .25, Operation.MULTIPLY_TOTAL)
            .modifier(Attributes.ATTACK_DAMAGE, 6, Operation.ADDITION)
            .behavior(new Form.Behavior() {
                @Override public void end(LivingEntity entity, Forms.End reason) { FourDevils.dropShields(entity); }
            }).build());

    private NachtForms() {}

    /** Force la declaration des formes, cote client aussi. */
    public static void init() {}

    private static Form.Builder union(String devil, int duration, int cooldown, StoryUnlock unlock) {
        return Form.builder("union_" + devil).model("nacht_unite_" + devil).color(ShadowMagic.COLOR)
                .duration(duration).cooldown(cooldown).unlock(unlock).magic(ShadowMagic.ID);
    }

    /** La fermete d'Equus : la gravite de Lucifero ne le plaque pas. */
    public static boolean steadfast(LivingEntity entity) { return Forms.is(entity, EQUUS) || Forms.is(entity, FOUR); }

    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        Form form = Forms.active(event.getEntity());
        if (form != null && (form == FELIS || form == GALLUS)) event.setDamageMultiplier(0);
    }

    /** Gallus : chaque saut devient un elan plane dans l'axe du regard. */
    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof ServerPlayer) || !Forms.is(entity, GALLUS) || ShadowCombat.busy(entity)) return;
        Vec3 look = entity.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) return;
        entity.setDeltaMovement(look.normalize().scale(GLIDE_PUSH).add(0, .75, 0));
        entity.hurtMarked = true;
    }
}
