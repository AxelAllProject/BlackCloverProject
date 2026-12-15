package com.blackclover.mod.form;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.combat.ManaArts;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.FormPacket;
import com.blackclover.mod.rpg.StoryLine;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Formes declarees et formes prises, autorite serveur. Une seule forme par etre : en prendre une autre quitte la
 * premiere. L'etat est transitoire : il finit a son terme, a la mort, au changement de monde, a la deconnexion et au
 * changement de magie ; les clients recoivent des {@link FormPacket}.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class Forms {
    /** LEFT : quittee par son porteur ou son sort ; REPLACED : une autre forme la remplace ; LOST : monde, deconnexion, magie. */
    public enum End { EXPIRED, LEFT, REPLACED, DEATH, LOST }

    private static final Map<ResourceLocation, Form> REGISTERED = new LinkedHashMap<>();
    private static final Map<UUID, State> ACTIVE = new HashMap<>();
    /** Fin de recharge par etre et par forme. Gardee apres une deconnexion : se reconnecter ne recharge rien. */
    private static final Map<UUID, Map<ResourceLocation, Long>> READY = new HashMap<>();

    private record State(LivingEntity entity, ServerLevel level, Form form, long until) {}

    private Forms() {}

    public static Form register(Form form) {
        if (REGISTERED.putIfAbsent(form.id(), form) != null) throw new IllegalStateException("Duplicate form " + form.id());
        return form;
    }

    public static Form get(ResourceLocation id) { return REGISTERED.get(id); }

    public static Collection<Form> all() { return Collections.unmodifiableCollection(REGISTERED.values()); }

    // ---------------------------------------------------------------------------------------------- lecture

    /** Forme en cours, ou null. Cote client, lire {@code ClientForms}. */
    public static Form active(LivingEntity entity) {
        State state = state(entity);
        return state == null ? null : state.form;
    }

    public static boolean is(LivingEntity entity, Form form) { return active(entity) == form; }

    /** Ticks restants ; -1 sans limite, 0 sans forme. */
    public static int remaining(LivingEntity entity) {
        State state = state(entity);
        if (state == null) return 0;
        return state.until < 0 ? -1 : (int) Math.max(0, state.until - state.level.getGameTime());
    }

    public static float power(LivingEntity entity) {
        Form form = active(entity);
        return form == null ? 1 : form.power();
    }

    /** Style de melee impose par la forme en cours, ou null. */
    public static CombatStyle style(LivingEntity entity) {
        Form form = active(entity);
        return form == null ? null : form.style();
    }

    public static int cooldown(LivingEntity entity, Form form) {
        long ready = READY.getOrDefault(entity.getUUID(), Map.of()).getOrDefault(form.id(), 0L);
        return (int) Math.max(0, ready - entity.level().getGameTime());
    }

    /** L'histoire a-t-elle ouvert cette forme ? Un PNJ connait toutes les siennes. */
    public static boolean unlocked(LivingEntity entity, Form form) {
        return form.unlock() == null || !(entity instanceof ServerPlayer player)
                || ManaCapability.get(player).map(data -> StoryLine.unlocked(data.rpg(), form.unlock())).orElse(false);
    }

    private static State state(LivingEntity entity) {
        if (ACTIVE.isEmpty() || entity.level().isClientSide) return null;
        State state = ACTIVE.get(entity.getUUID());
        return state != null && state.entity == entity && state.level == entity.level() ? state : null;
    }

    // ---------------------------------------------------------------------------------------------- entree et sortie

    /** Pourquoi cet etre ne peut pas prendre cette forme ; null s'il le peut. */
    public static Component refusal(LivingEntity entity, Form form) {
        if (!unlocked(entity, form)) return Component.translatable("message.blackclover.form_locked", form.displayName());
        int cooldown = cooldown(entity, form);
        if (cooldown > 0) {
            return Component.translatable("message.blackclover.cooldown", form.displayName(), String.format("%.1f", cooldown / 20f));
        }
        if (form.manaEntry() > 0 && entity instanceof ServerPlayer player && !player.isCreative()) {
            float cost = ManaArts.maxMana(player) * form.manaEntry();
            if (ManaArts.mana(player) < cost) return Component.translatable("message.blackclover.no_mana", Math.round(cost));
        }
        return null;
    }

    /**
     * Touche commune : prend la premiere forme a touche de la magie du joueur, ou la seconde s'il est accroupi ;
     * en forme, elle en sort, sauf pour passer directement a la seconde.
     */
    public static void toggle(ServerPlayer player, boolean second) {
        var magic = ManaCapability.get(player).map(data -> data.attributeId()).orElse(null);
        if (magic == null) return;
        List<Form> forms = REGISTERED.values().stream().filter(form -> form.keyed() && magic.equals(form.magic())).toList();
        Form current = active(player);
        if (forms.isEmpty() || current != null && !current.keyed()) return;
        Form wanted = forms.get(second ? forms.size() - 1 : 0);
        if (current != null && (!second || current == wanted)) exit(player);
        else if (!GrimoireItem.hasOwnGrimoire(player, magic)) {
            player.displayClientMessage(Component.translatable("message.blackclover.no_grimoire").withStyle(ChatFormatting.RED), true);
        } else enter(player, wanted);
    }

    /** Prend la forme, ou previent le joueur et renvoie faux sans rien changer. */
    public static boolean enter(LivingEntity entity, Form form) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive() || entity.isSpectator()
                || TimeStop.isFrozen(entity) || is(entity, form)) return false;
        Component refusal = refusal(entity, form);
        if (refusal != null) {
            if (entity instanceof ServerPlayer player) player.displayClientMessage(refusal.copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (entity instanceof ServerPlayer && form.manaEntry() > 0) ManaArts.spend(entity, ManaArts.maxMana(entity) * form.manaEntry());
        end(ACTIVE.get(entity.getUUID()), End.REPLACED);
        ACTIVE.put(entity.getUUID(), new State(entity, level, form,
                form.duration() <= 0 ? -1 : level.getGameTime() + form.duration()));
        for (Form.Modifier modifier : form.modifiers()) {
            var attribute = entity.getAttribute(modifier.attribute());
            if (attribute == null) continue;
            attribute.removeModifier(modifier.value().getId());
            attribute.addTransientModifier(modifier.value());
        }
        publish(entity);
        if (form.style() != null) CombatEngine.formChanged(entity);
        form.behavior().enter(entity);
        return true;
    }

    public static void exit(LivingEntity entity) { end(state(entity), End.LEFT); }

    private static void end(State state, End reason) {
        if (state == null || !ACTIVE.remove(state.entity.getUUID(), state)) return;
        LivingEntity entity = state.entity;
        for (Form.Modifier modifier : state.form.modifiers()) {
            var attribute = entity.getAttribute(modifier.attribute());
            if (attribute != null) attribute.removeModifier(modifier.value().getId());
        }
        if (entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
        if (state.form.cooldown() > 0) {
            READY.computeIfAbsent(entity.getUUID(), unused -> new HashMap<>())
                    .put(state.form.id(), state.level.getGameTime() + state.form.cooldown());
        }
        publish(entity);
        if (state.form.style() != null) CombatEngine.formChanged(entity);
        state.form.behavior().end(entity, reason);
    }

    private static void publish(LivingEntity entity) { BCNetwork.sendNear(entity, packet(entity)); }

    private static FormPacket packet(LivingEntity entity) {
        Form form = active(entity);
        return new FormPacket(entity.getId(), form == null ? null : form.id(), remaining(entity));
    }

    // ---------------------------------------------------------------------------------------------- evenements

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (now % 1200 == 0) READY.values().removeIf(forms -> forms.values().stream().allMatch(ready -> ready <= now));
        if (ACTIVE.isEmpty()) return;
        for (State state : List.copyOf(ACTIVE.values())) {
            if (state.level != level) continue;
            LivingEntity entity = state.entity;
            if (entity.isRemoved() || entity.level() != level || !keepsMagic(entity, state.form)
                    || now % 20 == 0 && !unlocked(entity, state.form)) end(state, End.LOST);
            else if (!entity.isAlive()) end(state, End.DEATH);
            else if (state.until >= 0 && now >= state.until) end(state, End.EXPIRED);
            else if (!upkeep(state, now)) end(state, End.EXPIRED);
            else state.form.behavior().tick(entity);
        }
    }

    /** Entretien en mana d'un joueur, chaque seconde ; faux s'il ne peut plus payer. */
    private static boolean upkeep(State state, long now) {
        if (state.form.manaUpkeep() <= 0 || !(state.entity instanceof ServerPlayer player) || player.isCreative()
                || Math.floorMod(now - state.until, 20) != 10) return true;
        float cost = ManaArts.maxMana(player) * state.form.manaUpkeep();
        return ManaArts.spend(player, cost) >= cost - 1.0e-3f;
    }

    private static boolean keepsMagic(LivingEntity entity, Form form) {
        return form.magic() == null || !(entity instanceof ServerPlayer player)
                || ManaCapability.get(player).map(data -> form.magic().equals(data.attributeId())).orElse(false);
    }

    /** Degats recus par une forme qui protege, et coups de melee d'une forme qui renforce (les sorts passent par SpellUtil). */
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (ACTIVE.isEmpty()) return;
        var source = event.getSource();
        if (source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK))) {
            event.setAmount(event.getAmount() * power(attacker));
        }
        Form form = active(event.getEntity());
        if (form != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(event.getAmount() * form.damageTaken());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) { end(state(event.getEntity()), End.DEATH); }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        end(ACTIVE.get(event.getEntity().getUUID()), End.LOST);
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        end(ACTIVE.get(event.getEntity().getUUID()), End.LOST);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        ACTIVE.values().removeIf(state -> state.level == event.getLevel());
    }

    /** Qui arrive en vue d'un etre transforme voit sa forme. */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target
                && active(target) != null) BCNetwork.sendTo(viewer, packet(target));
    }
}
