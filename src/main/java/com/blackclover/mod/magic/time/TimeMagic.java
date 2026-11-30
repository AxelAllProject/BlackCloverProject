package com.blackclover.mod.magic.time;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig.Attack;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.time.spells.AcceleratedAgingSpell;
import com.blackclover.mod.magic.time.spells.AcceleratedReturnSpell;
import com.blackclover.mod.magic.time.spells.ChronoAnastasisSpell;
import com.blackclover.mod.magic.time.spells.ChronoStasisSpell;
import com.blackclover.mod.magic.time.spells.OffensiveTimeSpell;
import com.blackclover.mod.magic.time.spells.GrigoraSpell;
import com.blackclover.mod.magic.time.spells.ManaZoneSpell;
import com.blackclover.mod.magic.time.spells.TimeAccelerationSpell;
import com.blackclover.mod.magic.time.spells.TimeReversalSpell;
import com.blackclover.mod.magic.time.spells.TimeStopSpell;
import com.blackclover.mod.magic.time.spells.UltimateAnastasisSpell;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie du Temps (時間魔法) de Julius Novachrono.
 * Grimoire sans couverture, trefle a trois feuilles (fiche du volume 16).
 * Ressource secondaire : le Temps stocke (vol de temps), qui alimente l'Inversion temporelle, l'ultime
 * et la resurrection temporelle.
 */
public class TimeMagic extends MagicAttribute {
    public static final int STORED_TIME_PER_HIT = 2;

    public TimeMagic() {
        super(new ResourceLocation(BlackClover.MODID, "time"), 0xE8C35A, 3);
        setSpells(List.of(
                new ChronoStasisSpell(Spell.builder("chrono_stasis").mana(25).cooldown(60).charge(30)),
                new GrigoraSpell(Spell.builder("chrono_stasis_grigora").mana(40).cooldown(300)),
                new AcceleratedReturnSpell(Spell.builder("accelerated_return").mana(30).cooldown(80).charge(20)),
                new TimeAccelerationSpell(Spell.builder("time_acceleration").mana(35).cooldown(200)),
                new AcceleratedAgingSpell(Spell.builder("accelerated_aging").mana(30).cooldown(120)),
                new TimeReversalSpell(Spell.builder("time_reversal").mana(20).storedTime(20).cooldown(200)),
                new ChronoAnastasisSpell(Spell.builder("chrono_anastasis").mana(80).cooldown(600).charge(40)),
                new ManaZoneSpell(Spell.builder("mana_zone").mana(50).cooldown(500)),
                new OffensiveTimeSpell(Spell.builder("condensed_time").mana(42).storedTime(10).cooldown(120).charge(24), Attack.BARRAGE),
                new UltimateAnastasisSpell(Spell.builder("chrono_anastasis_ultimate").mana(150).storedTime(100).cooldown(6000).charge(60).ultimate()),
                new OffensiveTimeSpell(Spell.builder("chrono_blast").mana(18).cooldown(32).charge(12), Attack.BLAST),
                new OffensiveTimeSpell(Spell.builder("chrono_burst").mana(30).cooldown(80), Attack.BURST),
                new TimeStopSpell(Spell.builder("time_stop").mana(45).cooldown(260)),
                new OffensiveTimeSpell(Spell.builder("chrono_cataclysm").mana(95).storedTime(55).cooldown(900).charge(55).ultimate(), Attack.CATACLYSM)
        ));
    }

    /** Mana Zone : les sorts frappent plus fort tant que la zone est ouverte. */
    @Override
    public float powerFactor(ServerPlayer caster) {
        return TimeState.manaZoneActive(caster.getUUID(), caster.level().getGameTime()) ? TimeState.MANA_ZONE_POWER : 1f;
    }

    /** Mana Zone : les sorts portent plus loin tant que la zone est ouverte. */
    @Override
    public float rangeFactor(ServerPlayer caster) {
        return TimeState.manaZoneActive(caster.getUUID(), caster.level().getGameTime()) ? TimeState.MANA_ZONE_RANGE : 1f;
    }

    @Override
    public boolean usesStoredTime() { return true; }

    @Override
    public String grimoireModel() { return "julius_grimoire"; }

    @Override
    public void onUnequipped(ServerPlayer player) {
        TimeState state = TimeState.of(player.getUUID());
        state.accelerationUntil = 0;
        state.grigoraUntil = 0;
        state.manaZoneUntil = 0;
        state.zones.clear();
        state.historyIndex = 0;
        state.historyFilled = false;
        TimeAccelerationSpell.tickAcceleration(player, state);
    }

    @Override
    public void onPlayerTick(ServerPlayer player, ManaData data) {
        TimeState state = TimeState.of(player.getUUID());
        state.recordHealth(player.getHealth());
        GrigoraSpell.tickStance(player, state);
        TimeAccelerationSpell.tickAcceleration(player, state);
        ManaZoneSpell.tickZone(player, state);
        if (!state.zones.isEmpty()) {
            long now = player.level().getGameTime();
            state.zones.removeIf(z -> now >= z.until());
            if (player.tickCount % 5 == 0) {
                for (TimeState.Zone z : state.zones) ChronoAnastasisSpell.applyZone(player, z.center(), z.radius(), false);
            }
        }
    }

    /** Vol de temps : chaque coup renforce au mana vole un peu de temps a la cible. */
    @Override
    public void onReinforcedHit(ServerPlayer player, LivingEntity target, ManaData data) {
        data.addStoredTime(STORED_TIME_PER_HIT);
    }
}
