package com.blackclover.mod.magic.light;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.LightFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Les deux formes de Patry (docs/gameplay/PATRY.md). Leurs sorts lisent {@link LightForm}. */
public final class LightForms {
    private static final ResourceLocation MAGIC = ResourceLocation.fromNamespaceAndPath("blackclover", "light");
    /** Contrecoup du desespoir : six secondes sans regeneration de mana, ralenti. */
    public static final int BACKLASH = 120;

    /** Elfe noir : tout donner, quarante-cinq secondes. */
    public static final Form DARK_ELF = Forms.register(Form.builder("dark_elf").model("patry_dark").grimoire("light_grimoire_dark")
            .color(0xE0B040).duration(900).cooldown(1800).mana(.20f, .015f).power(1.2f).keyed()
            .unlock(StoryUnlock.PATRY_DARK_ELF).magic(MAGIC).behavior(new Form.Behavior() {
                @Override
                public void enter(LivingEntity entity) {
                    if (!(entity.level() instanceof ServerLevel level)) return;
                    Vec3 heart = entity.position().add(0, 1, 0);
                    LightCombat.fx(entity, Shape.ORB, heart, heart, 3.6f);
                    LightCombat.fx(entity, Shape.RING, entity.position(), entity.position(), 5);
                    for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(4, 2, 4),
                            foe -> LightCombat.canHit(entity, foe))) {
                        foe.knockback(.9, entity.getX() - foe.getX(), entity.getZ() - foe.getZ());
                        foe.hurtMarked = true;
                    }
                    SpellUtil.sound(level, heart, ModSounds.LIGHT_SHAFT_IMPACT.get(), 1.6f, .55f);
                    SpellUtil.screenFx(level, heart, 20, 1.2f, 8, .2f, 3);
                }

                @Override
                public void end(LivingEntity entity, Forms.End reason) {
                    if (reason == Forms.End.DEATH || reason == Forms.End.LOST) return;
                    long now = entity.level().getGameTime();
                    if (entity instanceof ServerPlayer player) ManaCapability.get(player).ifPresent(data -> data.blockRegenUntil(now + BACKLASH));
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BACKLASH, 0, false, false, true));
                }
            }).build());

    /** Protecteur d'Elysia : moins de degats, plus de tenue, et tous ses sorts servent aussi ses allies. */
    public static final Form PROTECTOR = Forms.register(Form.builder("elysia_protector").model("patry_elysia")
            .grimoire("light_grimoire_elysia").color(0xB9DC7E).duration(1200).cooldown(1200).mana(.15f, .01f).power(.85f)
            .damageTaken(.8f).keyed().unlock(StoryUnlock.PATRY_PROTECTOR).magic(MAGIC).behavior(new Form.Behavior() {
                @Override
                public void enter(LivingEntity entity) {
                    if (!(entity.level() instanceof ServerLevel level)) return;
                    LightCombat.fx(entity, Shape.RING, entity.position(), entity.position(), 4);
                    SpellUtil.sound(level, entity.position(), ModSounds.LIGHT_HEAL_CHIME.get(), 1.2f, 1.1f);
                }
            }).build());

    private LightForms() {}

    /** Declare les formes des deux cotes, avec leur magie. */
    static void init() {}
}
