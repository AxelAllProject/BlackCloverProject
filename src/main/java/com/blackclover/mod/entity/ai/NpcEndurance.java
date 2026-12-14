package com.blackclover.mod.entity.ai;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Endurance commune des PNJ : ce qui fait durer un combat entre deux personnages forts.
 *
 * <ul>
 *   <li><b>Resistance</b> : les degats subis sont divises par {@code 1 + toughnessPerRank x grade}, ou le grade est
 *   le plus faible des deux combattants (l'attaquant compte un grade de plus). Deux PNJ forts s'usent lentement ;
 *   un fort contre un faible garde l'avantage ; un joueur debutant ne se heurte pas a un mur.</li>
 *   <li><b>Plafond par coup</b> : un seul coup ne retire pas plus de {@code maxHitFraction} des PV d'un PNJ que
 *   l'attaquant ne depasse pas. Un Cataclysme ou un ultime entame un rival sans le finir d'un coup.</li>
 *   <li><b>Regeneration</b> : pendant une accalmie (aucun degat depuis quelques secondes, et sans cible ou a
 *   12 blocs d'elle : un repli), puis plus vite hors combat. Sous pression continue, rien ne remonte : le combat finit toujours.</li>
 *   <li><b>Soins sous pression</b> : face a une cible de rang superieur, les soins sont divises par
 *   {@code 1 + ecart de puissance}.</li>
 *   <li><b>PV minimum par grade</b> : un capitaine ou une legende ne garde pas les 42 PV d'un soldat.</li>
 * </ul>
 *
 * <p>Seuls les degats recus par les PNJ changent ; ceux qu'ils infligent aux joueurs restent les memes.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class NpcEndurance {
    private static final UUID HEALTH_ID = UUID.fromString("3c1b1f2e-5f3e-4f39-9b5e-6d1f0b8e2a41");
    /** Dernier degat recu, en temps de jeu, quelle qu'en soit la source (coup, chute, feu). */
    private static final Map<RpgNpcEntity, Long> LAST_DAMAGE = new WeakHashMap<>();

    /**
     * Suspendue sur le serveur de GameTests : les tests des autres mecaniques lisent les PV des PNJ comme signal
     * de touche, et la regeneration ou la resistance fausseraient leurs valeurs exactes. Les lots de GameTests
     * tournent en parallele : les tests de l'endurance l'activent PNJ par PNJ ({@link #enableForTest}), jamais
     * globalement.
     */
    private static volatile boolean suspended;
    private static final Map<RpgNpcEntity, Boolean> TESTED = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private NpcEndurance() {}

    public static boolean enabled(RpgNpcEntity npc) { return BCConfig.NPC_ENDURANCE.get() && live(npc); }

    /** Faux seulement sur le serveur de GameTests, pour un PNJ que son test n'a pas active. Vaut aussi pour ManaArts. */
    public static boolean live(RpgNpcEntity npc) { return !suspended || TESTED.containsKey(npc); }

    /** Reserve aux GameTests : active l'endurance pour ce seul PNJ sur le serveur de tests. */
    public static void enableForTest(RpgNpcEntity npc) {
        TESTED.put(npc, Boolean.TRUE);
        applyHealth(npc);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        suspended = event.getServer() instanceof GameTestServer;
    }

    /** Grade d'un combattant : celui de sa fiche pour un PNJ, sa progression RPG pour un joueur, 0 sinon. */
    public static double rank(Entity entity) {
        if (entity instanceof RpgNpcEntity npc) return npc.definition().rank().power();
        if (entity instanceof Player player) {
            return ManaCapability.get(player).map(data -> data.rpg().rank().power()).orElse(0.0);
        }
        return 0;
    }

    /** Paliers de puissance comptes en moins par palier d'avance de l'attaquant. */
    public static final double SUPERIORITY = 3;

    /** Diviseur des degats subis par {@code target} quand ils viennent d'un combattant de grade {@code attacker}. */
    public static double toughness(double target, double attacker) {
        // Un attaquant nettement plus fort perce la resistance : chaque palier d'avance retire trois paliers comptes.
        // Lucifero (9) frappe Yami (7) a 1,5 au lieu de 4,5 ; deux rivaux proches (Julius, Patry) s'usent toujours.
        double superiority = Math.max(0, attacker - target);
        return 1 + BCConfig.NPC_TOUGHNESS_PER_RANK.get() * Math.max(0, Math.min(target, attacker + 1) - SUPERIORITY * superiority);
    }

    /**
     * Diviseur face a un joueur. Le joueur n'a pas d'endurance de PNJ : la regle entre PNJ (deux forts s'usent
     * lentement) le bloquerait d'autant plus qu'il progresse, jusqu'a frapper Patry trois fois moins fort en Demon
     * supreme qu'en Civil. Ici, seul le grade qui lui manque encore compte, sans jamais depasser la regle commune.
     */
    public static double toughnessAgainstPlayer(double target, double attacker) {
        double counted = Math.min(Math.min(target, attacker + 1), Math.max(0, target - attacker));
        return 1 + BCConfig.NPC_TOUGHNESS_PER_RANK.get() * counted;
    }

    /** Part maximale des PV qu'un coup retire ; elle remonte vite quand l'attaquant depasse sa cible. */
    public static double maxHitFraction(double target, double attacker) {
        double gap = Math.max(0, attacker - target);
        return Math.min(1, BCConfig.NPC_MAX_HIT_FRACTION.get() * (1 + gap * gap));
    }

    /** Degats definitifs apres resistance et plafond, a partir des degats deja reduits par l'armure. */
    public static float endure(RpgNpcEntity npc, DamageSource source, float amount) {
        if (!enabled(npc) || amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        double target = npc.definition().rank().power();
        double attacker = rank(source.getEntity());
        double reduced = amount / (source.getEntity() instanceof Player
                ? toughnessAgainstPlayer(target, attacker) : toughness(target, attacker));
        double cap = npc.getMaxHealth() * maxHitFraction(target, attacker);
        return (float) Math.min(reduced, cap);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof RpgNpcEntity npc && !npc.level().isClientSide) {
            event.setAmount(endure(npc, event.getSource(), event.getAmount()));
            if (event.getAmount() > 0) LAST_DAMAGE.put(npc, npc.level().getGameTime());
        }
    }

    /**
     * Soins sous la pression d'un plus fort, la meme regle pour tous les PNJ : face a une cible de rang superieur,
     * les soins (sorts, regeneration) sont divises par 1 + l'ecart de puissance. Julius (8) face a Lucifero (9) ne
     * garde que la moitie de son Retour du temps ; entre egaux, rien ne change.
     */
    @SubscribeEvent
    public static void onHeal(net.minecraftforge.event.entity.living.LivingHealEvent event) {
        if (!(event.getEntity() instanceof RpgNpcEntity npc) || npc.level().isClientSide || !enabled(npc)) return;
        var foe = npc.getTarget();
        if (foe == null || !foe.isAlive()) return;
        double gap = rank(foe) - rank(npc);
        if (gap > 0) event.setAmount((float) (event.getAmount() / (1 + gap)));
    }

    /** Appele chaque seconde par le PNJ : PV minimum de son grade, puis regeneration selon son etat. */
    public static void tick(RpgNpcEntity npc) {
        applyHealth(npc);
        if (!enabled(npc) || !npc.isAlive() || npc.getHealth() >= npc.getMaxHealth()) return;
        Long last = LAST_DAMAGE.get(npc);
        long quiet = last == null ? Long.MAX_VALUE : npc.level().getGameTime() - last;
        double percent;
        if (npc.getTarget() == null && quiet >= BCConfig.NPC_REST_DELAY.get()) percent = BCConfig.NPC_REST_REGEN.get();
        else if (quiet >= BCConfig.NPC_RECOVERY_DELAY.get() && retreated(npc)) percent = BCConfig.NPC_RECOVERY_REGEN.get();
        else return;
        if (percent > 0) npc.heal((float) (npc.getMaxHealth() * percent / 100));
    }

    /** Distance a sa cible, en blocs, a partir de laquelle un PNJ en combat s'est replie et peut regenerer. */
    public static final double RETREAT_DISTANCE = 12;

    /**
     * Accalmie reelle : sans cible, ou a {@link #RETREAT_DISTANCE} blocs d'elle. Au contact, meme sans etre touche
     * depuis quelques secondes, le PNJ ne regenere pas : un plus fort qui encaisse peu ne remontait plus tout seul.
     */
    private static boolean retreated(RpgNpcEntity npc) {
        var target = npc.getTarget();
        return target == null || !target.isAlive() || npc.distanceTo(target) >= RETREAT_DISTANCE;
    }

    /** Combien un point ajoute rapporte de PV maximum, multiplicateurs compris. */
    private static double scale(AttributeInstance health, double without) {
        AttributeModifier probe = new AttributeModifier(HEALTH_ID, "probe", 1, AttributeModifier.Operation.ADDITION);
        health.addTransientModifier(probe);
        double gained = health.getValue() - without;
        health.removeModifier(HEALTH_ID);
        return gained > 1e-6 ? gained : 1;
    }

    /** PV minimum du grade, ajoutes par un modificateur : les PV de base plus eleves (boss) ne bougent pas. */
    public static void applyHealth(RpgNpcEntity npc) {
        AttributeInstance health = npc.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        AttributeModifier existing = health.getModifier(HEALTH_ID);
        double floor = enabled(npc) ? BCConfig.NPC_HEALTH_PER_RANK.get() * npc.definition().rank().power() : 0;
        // Les PV sans ce bonus, mesures sans lui : le multiplicateur commun des PNJ multiplie aussi un ajout, si bien
        // que soustraire le bonus de la valeur ne rend pas la valeur sans bonus (ancien calcul, plancher manque).
        if (existing != null) health.removeModifier(HEALTH_ID);
        double without = health.getValue();
        double bonus = 0;
        if (floor > without) {
            double scale = scale(health, without);
            bonus = Math.ceil((floor - without) / scale);
        }
        if (existing != null && existing.getAmount() == bonus) {
            health.addPermanentModifier(existing);
            return;
        }
        if (bonus > 0) health.addPermanentModifier(new AttributeModifier(HEALTH_ID, "Black Clover NPC endurance",
                bonus, AttributeModifier.Operation.ADDITION));
        if (npc.getHealth() > npc.getMaxHealth()) npc.setHealth(npc.getMaxHealth());
    }
}
