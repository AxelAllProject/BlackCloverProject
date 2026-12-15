package com.blackclover.mod.magic.light;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.LightEffectEntity.Form;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.light.LightMagic.Technique;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CharacterClipPacket;
import com.blackclover.mod.network.LightFxPacket;
import com.blackclover.mod.network.LightFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class LightCombat {
    private static final int MAX_CASTS = 32;
    /** Recul des lames et des orbes devant le point vise, dans la Zone de mana : la volee doit tenir autour. */
    private static final double ZONE_STANDOFF = 5;
    private static final Map<ServerLevel, Map<UUID, Cast>> ACTIVE = new HashMap<>();
    private static final ThreadLocal<RainHit> RAIN_HIT = new ThreadLocal<>();

    private LightCombat() {}

    private record RainHit(LivingEntity source, LivingEntity target, float remaining) {}

    // Frise des cinq techniques (lot lumiere-refonte, .maestro/lots/lumiere-refonte/11-competences.md).
    // Les instants qui changent avec la forme de Patry sont dans LightForm.Pace.
    // t = age du sort ; le sort finit au premier t pour lequel advance renvoie faux.
    // Retour en client du 2026-12-02 : echelle Black Clover. Trois rangs de huit lames au lieu de huit, un fouet
    // plus long, plus large et plus durable, et des crateres bien plus grands. Le plafond de degats par cible
    // reste celui du cahier des charges (8 lames, 3 claquements) : chaque coup en porte une part.
    public static final int SWORD_ROWS = 3;
    public static final int SWORDS_PER_ROW = 8;
    public static final int SWORD_COUNT = SWORD_ROWS * SWORDS_PER_ROW;
    /** Lames armees par vague, aux ticks 0, 2, 4 et 6. */
    private static final int SWORD_ARM_WAVE = 6;
    public static final int SWORDS_PER_TICK = 2;
    static final double SWORD_RANGE = 36;
    /** Plafond de degats par cible : celui des huit lames du cahier des charges. */
    public static final int SWORD_DAMAGE_HITS = 8;
    /** Les lames partent du centre vers les bords, en alternant les rangs. */
    private static final int[] SWORD_ORDER = swordOrder();
    private static final int WHIP_SEGMENTS = 16;
    private static final double WHIP_SWAY = 1.2;
    /** Demi-largeur touchee de part et d'autre de la ligne du fouet. */
    static final double WHIP_REACH = 1.6;
    /** Entaille d'un claquement : cinq crateres de 2 blocs espaces de 1,5 le long du balayage. */
    static final double[] WHIP_GASH = {-3, -1.5, 0, 1.5, 3};
    static final double WHIP_GASH_RADIUS = 2.0;
    /** Rafale tenue : cinq secondes au plus, et au plus 72 PV par cible (douze coups de six, une lame sur deux). */
    static final int BARRAGE_MAX_TICKS = 100;
    static final int BARRAGE_DAMAGE_HITS = 12;
    /** Un palier de mana par seconde tenue ({@code SpellCaster.tickBarrage}) : la reserve borne la rafale. */
    static final int BARRAGE_UPKEEP_TICKS = 20;
    /** Plafond de degats par cible : celui des trois claquements du cahier des charges. */
    static final int WHIP_DAMAGE_HITS = 3;
    static final int FLASH_ORBS = 5;
    static final double FLASH_RANGE = 40;
    private static final double[] FLASH_SIDE = {-1.75, -.875, 0, .875, 1.75};
    private static final double[] FLASH_HEIGHT = {1.0, 1.45, 1.75, 1.45, 1.0};
    private static final int[] FLASH_ORDER = {2, 1, 3, 0, 4};
    static final int SHAFT_HIT = 4;
    static final int SHAFT_CRATER = 7;
    static final int SHAFT_END = 22;
    /** Seconde detonation de l'elfe noir : ticks apres le coup, et part des degats. */
    static final int SHAFT_ECHO = 10;
    static final float SHAFT_ECHO_SHARE = .5f;
    static final double SHAFT_RANGE = 44;
    static final double SHAFT_HALF_WIDTH = 2.2;
    /** Largeur affichee de la colonne, a l'echelle de la demi-largeur touchee (1,3 a l'origine). */
    private static final float SHAFT_SCALE = (float) (SHAFT_HALF_WIDTH / 1.3);
    private static final double SHAFT_TRENCH_RADIUS = 4.0;
    /** La tranchee commence assez loin pour ne pas creuser sous les pieds du lanceur (rayon + marge). */
    private static final double SHAFT_TRENCH_START = SHAFT_TRENCH_RADIUS + 1;
    static final int HEAL_EFFECT_LIFETIME = 42;
    /** Portee du soin du protecteur, et du soin vorace de l'elfe noir. */
    static final double HEAL_ALLY_RANGE = 12;
    static final double DEVOUR_RANGE = 9;

    private static final class Cast {
        final Technique technique;
        final Vec3 aim;
        final float damage;
        /** Vie reellement retiree par cible, pour les techniques a coups multiples (et la pluie). */
        final Map<UUID, Float> dealt = new HashMap<>();
        final boolean npc;
        /** Forme au lancement : un sort garde ses couleurs et sa frise meme si la forme tombe en route. */
        final LightForm form;
        int age;
        Vec3 flashOrigin;
        LightJudgment judgment;
        Vec3[] bladeOrigins;
        /** Premier point de decor touche par une lame : centre du cratere final. */
        Vec3 swordImpact;
        /** Rafale tenue (sort accroupi) : les lames partent tant que {@link #held} reste vrai. */
        boolean barrage;
        boolean held;
        /** Dernier tick ou le son de tir d'une lame a ete joue : il s'espace au lieu de partir a chaque lame. */
        int fireSound = -100;
        /** Zone de mana : point d'ou partent les lames ou les orbes ; null, elles partent de la main. */
        Vec3 source;
        Vec3 whipDirection;
        Vec3 whipContact;
        LivingEntity shaftSource;
        Vec3 shaftOrigin, shaftDirection, shaftEnd;
        boolean shaftBlocked;
        LightEffectEntity healEffect;

        Cast(Technique technique, Vec3 aim, float damage, boolean npc, LightForm form) {
            this.technique = technique;
            this.aim = aim;
            this.damage = damage;
            this.npc = npc;
            this.form = form;
        }
    }

    static boolean begin(LivingEntity caster, Vec3 aim, Technique technique, float damage) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || technique == Technique.HEAL && !needsHealing(caster, LightForm.of(caster))) return false;
        var casts = ACTIVE.computeIfAbsent(level, unused -> new HashMap<>());
        if (casts.size() >= MAX_CASTS || casts.containsKey(caster.getUUID())) return false;
        Cast cast = new Cast(technique, aim, damage, caster instanceof RpgNpcEntity, LightForm.of(caster));
        if (technique == Technique.RAIN) cast.judgment = LightJudgment.start(level, caster, aim, damage, cast.form);
        Vec3 hand = hand(caster);
        Vec3 source = ManaZone.origin(caster, technique.id, hand, aim, ZONE_STANDOFF);
        if (source != hand) cast.source = source;
        casts.put(caster.getUUID(), cast);
        pose(caster, cast);
        // L'ultime garde son carillon d'origine ; les autres techniques jouent leur propre son au tick 0.
        if (technique == Technique.RAIN) SpellUtil.sound(level, caster.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, .7f);
        return true;
    }

    /** Tick du clip du Rayon ou les mains s'ouvrent. */
    static final int SHAFT_CLIP_RELEASE = 23;

    /** Geste du sort d'un joueur dessine avec le modele de Patry ; un PNJ joue le sien ({@code PatryEntity}). */
    private static void pose(LivingEntity caster, Cast cast) {
        String id = cast.technique.id;
        float speed = cast.form.clipSpeed(id);
        switch (cast.technique) {
            case SWORDS -> pose(caster, id, Math.round(30 / speed), speed, false);
            case WHIP -> pose(caster, id, Math.round(48 / speed), speed, false);
            case FLASH -> pose(caster, id, Math.round(30 / speed), speed, false);
            // Le clip a deja joue la charge : il finit ici, vite si le rayon part avant la pleine charge.
            case SHAFT -> pose(caster, id, SHAFT_END, 1.6f, true);
            case HEAL -> pose(caster, id, HEAL_EFFECT_LIFETIME, 1, false);
            case RAIN -> pose(caster, id, JudgmentTimeline.RELEASE, 1, false);
        }
    }

    static void pose(LivingEntity caster, String clip, int ticks, float speed, boolean resume) {
        if (caster instanceof ServerPlayer) BCNetwork.sendNear(caster, new CharacterClipPacket(caster.getId(), clip, ticks, speed, resume));
    }

    /**
     * Demarre une rafale tenue. Elle part tant que {@link #endHold} n'est pas appele, c'est-a-dire tant que la
     * touche reste enfoncee, que le lanceur reste accroupi sur le meme sort et que son mana paie l'entretien
     * (tout cela est tenu par {@code SpellCaster}), et au plus {@link #BARRAGE_MAX_TICKS} ticks.
     */
    static boolean beginHold(LivingEntity caster, Vec3 aim, Technique technique, float damage) {
        if (technique != Technique.SWORDS || !begin(caster, aim, technique, damage)) return false;
        Cast cast = castOf(caster);
        // Le cercle du protecteur ne se tient pas : il reste plante tout seul.
        cast.barrage = cast.held = cast.form != LightForm.GUARDIAN;
        return true;
    }

    /** Vrai tant que la rafale tenue de ce lanceur part. */
    public static boolean barraging(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast != null && cast.barrage && cast.held;
    }

    /** Relachement de la touche : une rafale tenue s'arrete au prochain tick. Sans effet sur les autres sorts. */
    public static void endHold(LivingEntity caster) {
        Cast cast = castOf(caster);
        if (cast != null) cast.held = false;
    }

    private static Cast castOf(LivingEntity caster) {
        return ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
    }

    public static boolean committed(LivingEntity caster) {
        Cast cast = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return cast != null && cast.technique.commitsCaster();
    }

    /**
     * Seuls les ultimes echappent a la parade, a la garde et au delai de grace de l'esquive (GUIDE_03) : le
     * rayon et le soin bloquent leur lanceur ({@link #committed}) sans pour autant etre des ultimes.
     */
    public static boolean ultimate(LivingEntity caster) {
        return judgment(caster) != null;
    }

    static void cancel(ServerPlayer player) {
        var casts = ACTIVE.get(player.serverLevel());
        if (casts != null) stop(casts, player, casts.get(player.getUUID()), false);
    }

    /** Le Jugement en cours de ce lanceur, ou null. */
    public static LightJudgment judgment(LivingEntity caster) {
        Cast cast = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return cast == null ? null : cast.judgment;
    }

    /**
     * Retire un sort actif ; un Jugement interrompu previent les clients et rend le vol au lanceur. Un soin
     * coupe avant son terme retire ses perles, qui ne doivent pas continuer a converger.
     */
    private static void stop(Map<UUID, Cast> casts, LivingEntity caster, Cast cast, boolean completed) {
        if (cast != null && !completed) pose(caster, "", 0, 1, false);
        if (cast == null || !casts.remove(caster.getUUID(), cast)) return;
        if (cast.judgment != null) cast.judgment.finish(caster, cast.age < JudgmentTimeline.RELEASE);
        if (!completed && cast.healEffect != null) cast.healEffect.discard();
    }

    public static void dashTrail(LivingEntity caster, Vec3 heading) {
        Vec3 center = caster.position().add(0, .85, 0);
        fx(caster, Shape.TRAIL, center.subtract(heading.scale(2)), center, .26f);
        SpellUtil.sound((ServerLevel) caster.level(), center, SoundEvents.TRIDENT_RIPTIDE_1, .55f, 1.65f);
    }

    static void chargeSound(LivingEntity caster) {
        SpellUtil.sound((ServerLevel) caster.level(), caster.position(), ModSounds.LIGHT_SHAFT_CHARGE.get(), 1f, 1f);
    }

    static void charge(LivingEntity caster, float ratio) {
        Vec3 center = hand(caster);
        fx(caster, Shape.ORB, center, center, .22f + ratio * .95f);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interrupt(LivingDamageEvent event) {
        LivingEntity caster = event.getEntity();
        RainHit rain = RAIN_HIT.get();
        if (rain != null && rain.target == caster && rain.source == event.getSource().getEntity()) {
            event.setAmount(Math.min(event.getAmount(), rain.remaining));
        }
        if (!(caster.level() instanceof ServerLevel level) || event.getAmount() <= 0) return;
        if (caster instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> {
                var spell = data.selectedSpell();
                if (data.isCharging() && spell != null && spell.interruptibleCharge()) data.cancelCharge();
            });
        }
        var casts = ACTIVE.get(level);
        Cast cast = casts == null ? null : casts.get(caster.getUUID());
        // L'ultime ne s'interrompt pas : le lanceur encaisse moins, sans perdre son sort. Le rayon ne
        // s'interrompt plus une fois son coup porte : la tranchee et l'effet vont a leur terme.
        if (cast != null && cast.technique.commitsCaster() && cast.judgment == null
                && (cast.technique != Technique.SHAFT || cast.age <= shaftRelease(cast) + SHAFT_HIT)) {
            stop(casts, caster, cast, false);
        }
    }

    @SubscribeEvent
    public static void protect(LivingHurtEvent event) {
        LightJudgment judgment = judgment(event.getEntity());
        if (judgment != null) event.setAmount(event.getAmount() * BCConfig.LIGHT_JUDGMENT_DAMAGE_TAKEN.get().floatValue());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var casts = ACTIVE.get(level);
        if (casts == null) return;
        // Damage can interrupt another caster while an attack is being resolved.
        for (var entry : java.util.List.copyOf(casts.entrySet())) {
            UUID casterId = entry.getKey();
            Cast cast = entry.getValue();
            if (casts.get(casterId) != cast) continue;
            if (!(level.getEntity(casterId) instanceof LivingEntity caster)) {
                casts.remove(casterId, cast);
                if (cast.judgment != null) cast.judgment.abandon(level);
            } else if (!caster.isAlive() || TimeStop.isFrozen(caster) && cast.judgment == null) {
                stop(casts, caster, cast, false);
            } else if (!advance(level, caster, cast)) {
                stop(casts, caster, cast, true);
            }
        }
        if (casts.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, Cast cast) {
        int tick = cast.age++;
        return switch (cast.technique) {
            case SWORDS -> cast.barrage ? barrage(level, caster, cast, tick) : swords(level, caster, cast, tick);
            case WHIP -> whip(level, caster, cast, tick);
            case FLASH -> flash(level, caster, cast, tick);
            case SHAFT -> shaft(level, caster, cast, tick);
            case HEAL -> heal(level, caster, cast, tick);
            case RAIN -> cast.judgment.tick(level, caster, tick);
        };
    }

    /**
     * Vingt-quatre lames 丰 en trois rangs, armees en quatre vagues, puis tirees deux par tick du centre vers
     * les bords ; elles convergent sur la visee et y ouvrent un cratere.
     */
    private static boolean swords(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            cast.bladeOrigins = new Vec3[SWORD_COUNT];
            SpellUtil.sound(level, caster.position(), ModSounds.LIGHT_SWORDS_ARM.get(), 1.3f, 1f);
        }
        LightForm.Pace pace = cast.form.pace;
        if (tick == 0 && cast.form == LightForm.GUARDIAN) sanctuary(level, caster, cast);
        armSwords(level, caster, cast, tick, pace.swordEnd() - 2 - tick);
        int shot = tick - pace.swordFirst();
        for (int n = 0; shot >= 0 && n < pace.swordsPerTick(); n++) {
            int j = shot * pace.swordsPerTick() + n;
            if (j >= volley(cast)) break;
            Vec3 origin = cast.bladeOrigins[SWORD_ORDER[j]];
            beam(level, caster, cast, visibleOrigin(level, caster, cast, origin), cast.aim, SWORD_RANGE * cast.form.range, .20, true);
        }
        if (tick == pace.swordCrater() && cast.swordImpact != null) {
            rupture(level, caster, cast.swordImpact, 5.0, 3.5);
            fx(caster, Shape.IMPACT, cast.swordImpact, cast.swordImpact, 2.6f);
            fx(caster, Shape.RING, cast.swordImpact, cast.swordImpact, 3.2f);
            SpellUtil.sound(level, cast.swordImpact, ModSounds.LIGHT_SWORDS_IMPACT.get(), 2f, .8f);
            SpellUtil.screenFx(level, cast.swordImpact, 28, 1.8f, 8, .22f, 2);
        }
        return tick < pace.swordEnd();
    }

    /** Lames tirees vers la visee : le protecteur n'en garde qu'un tiers, les autres se plantent autour de lui. */
    private static int volley(Cast cast) { return cast.form == LightForm.GUARDIAN ? SWORD_COUNT / 3 : SWORD_COUNT; }

    /** Cercle de lames plantees la pointe au sol, autour du lanceur. */
    private static void sanctuary(ServerLevel level, LivingEntity caster, Cast cast) {
        LightSanctuary.open(level, caster, cast.damage);
        Vec3 down = new Vec3(0, -1, 0);
        for (int i = 0; i < LightSanctuary.BLADES; i++) {
            double angle = i * Math.PI * 2 / LightSanctuary.BLADES;
            Vec3 spot = caster.position().add(Math.cos(angle) * LightSanctuary.RADIUS, 0, Math.sin(angle) * LightSanctuary.RADIUS);
            BlockHitResult floor = clip(level, caster, spot.add(0, 2.5, 0), spot.add(0, -4, 0));
            Vec3 foot = floor == null || floor.getType() == HitResult.Type.MISS ? spot : floor.getLocation();
            effect(level, cast, Form.SWORD, foot.add(0, 1.8, 0), down, .6f, 1, LightSanctuary.DURATION);
        }
        fx(caster, Shape.RING, caster.position(), caster.position(), (float) LightSanctuary.RADIUS);
    }

    /** Armement des lames par vagues de six, aux ticks 0, 2, 4 et 6, pour {@code lifetime} ticks. */
    private static void armSwords(ServerLevel level, LivingEntity caster, Cast cast, int tick, int lifetime) {
        int step = cast.form.pace.armStep(), wave = tick / step;
        if (tick % step != 0 || wave * SWORD_ARM_WAVE >= volley(cast)) return;
        arm(level, caster, cast, wave * SWORD_ARM_WAVE, Math.min(volley(cast), (wave + 1) * SWORD_ARM_WAVE), lifetime);
    }

    /** Pose la tranche {@code [from, to)} de la volee autour du lanceur, pour {@code lifetime} ticks. */
    private static void arm(ServerLevel level, LivingEntity caster, Cast cast, int from, int to, int lifetime) {
        for (int j = from; j < Math.min(SWORD_COUNT, to); j++) {
            int index = SWORD_ORDER[j];
            Vec3 origin = formation(caster, cast, index);
            Vec3 heading = cast.aim.subtract(origin).normalize();
            cast.bladeOrigins[index] = origin;
            fx(caster, Shape.BLADE, origin, origin.add(heading.scale(2)), .22f);
            effect(level, cast, Form.SWORD, origin, heading, .6f, 1, Math.max(2, lifetime));
        }
    }

    /**
     * Sort tenu : armement puis rafale de deux lames par tick, dans l'ordre de tir en boucle, tant que la touche
     * reste enfoncee et sans depasser {@link #BARRAGE_MAX_TICKS}. La volee se repose entiere a chaque cycle :
     * sinon les lames s'eteignaient au bout d'une seconde et demie et la rafale partait de positions vides.
     */
    private static boolean barrage(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            cast.bladeOrigins = new Vec3[SWORD_COUNT];
            SpellUtil.sound(level, caster.position(), ModSounds.LIGHT_SWORDS_ARM.get(), 1.3f, 1f);
        }
        int first = cast.form.pace.swordFirst(), rate = cast.form.pace.swordsPerTick(), cycle = cast.form.pace.swordCycle();
        if (tick < first) {
            // Premier armement en quatre vagues, assez durable pour couvrir le premier cycle de tir.
            armSwords(level, caster, cast, tick, first + cycle - tick + 1);
        } else if (tick > first && (tick - first) % cycle == 0) {
            arm(level, caster, cast, 0, SWORD_COUNT, cycle + 1);
        }
        if (tick >= first) {
            for (int n = 0; n < rate; n++) {
                int j = ((tick - first) * rate + n) % SWORD_COUNT;
                Vec3 origin = cast.bladeOrigins[SWORD_ORDER[j]];
                beam(level, caster, cast, visibleOrigin(level, caster, cast, origin), cast.aim, SWORD_RANGE * cast.form.range, .20, true);
            }
        }
        return cast.held && tick < BARRAGE_MAX_TICKS;
    }

    /** Ordre de tir : du centre vers les bords, un rang apres l'autre a chaque colonne. */
    private static int[] swordOrder() {
        int[] columns = {3, 4, 2, 5, 1, 6, 0, 7};
        int[] order = new int[SWORD_COUNT];
        for (int k = 0; k < SWORD_COUNT; k++) order[k] = k % SWORD_ROWS * SWORDS_PER_ROW + columns[k / SWORD_ROWS];
        return order;
    }

    /** Six claquements d'une ligne de 24 blocs en S, direction figee au lancement ; le dernier s'abat d'en haut. */
    private static boolean whip(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            Vec3 hand = hand(caster);
            Vec3 difference = cast.aim.subtract(hand);
            Vec3 flat = new Vec3(difference.x, 0, difference.z);
            cast.whipDirection = flat.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, caster.getYRot()) : flat.normalize();
            effect(level, cast, Form.WHIP, hand, cast.whipDirection, 1,
                    LightEffectEntity.stretchTo(Form.WHIP, 1.5), cast.form.pace.whipEnd());
            SpellUtil.sound(level, hand, ModSounds.LIGHT_WHIP_ARM.get(), 1f, 1f);
        }
        int[] cracks = cast.form.pace.whipCracks();
        for (int crack = 0; crack < cracks.length; crack++) {
            if (tick == cracks[crack]) crack(level, caster, cast, crack);
        }
        return tick < cast.form.pace.whipEnd();
    }

    private static void crack(ServerLevel level, LivingEntity caster, Cast cast, int crack) {
        boolean last = crack == cast.form.pace.whipCracks().length - 1;
        Vec3 hand = hand(caster);
        Vec3 direction = cast.whipDirection;
        Vec3 side = side(direction);
        double sway = last ? 0 : crack % 2 == 0 ? WHIP_SWAY : -WHIP_SWAY;
        SpellUtil.sound(level, hand, ModSounds.LIGHT_WHIP_CRACK.get(), 1.4f, 1f);
        float cap = cap(caster, cast);
        float damage = hitDamage(cast);
        var hit = new java.util.HashSet<UUID>();
        Vec3 from = hand;
        Vec3 contact = null;
        BlockPos bitten = null;
        for (int i = 1; i <= WHIP_SEGMENTS; i++) {
            double part = i / (double) WHIP_SEGMENTS;
            double lift = last ? 1.2 * Math.sin(part * Math.PI) - .4 * part : .65 * Math.sin(part * Math.PI);
            Vec3 to = hand.add(direction.scale(cast.form.pace.whipLength() * part))
                    .add(side.scale(sway * Math.sin(part * Math.PI * 2))).add(0, lift, 0);
            BlockHitResult block = clip(level, caster, from, to);
            if (block == null) break;
            Vec3 end = block.getLocation();
            fx(caster, Shape.TRAIL, from, end, .12f);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(from, end).inflate(WHIP_REACH + .5), entity -> canHit(caster, entity))) {
                var box = target.getBoundingBox().inflate(WHIP_REACH);
                if ((box.contains(from) || box.clip(from, end).isPresent())
                        && visible(level, caster, from, target.getBoundingBox().getCenter()) && hit.add(target.getUUID())
                        && cappedHurt(caster, target, cast.dealt, cap, damage, cast.technique)) {
                    Vec3 push = caster.position().subtract(target.position());
                    if (cast.form == LightForm.DARK && last) reel(caster, target);
                    // L'elfe noir garde sa cible a portee du dernier claquement, qui la ramene ; le protecteur la chasse.
                    else target.knockback((last ? 1.8 : .9) * switch (cast.form) {
                        case BASE -> 1;
                        case DARK -> .2;
                        case GUARDIAN -> 1.8;
                    }, push.x, push.z);
                    target.hurtMarked = true;
                    impact(level, caster, target.getBoundingBox().getCenter(), 1.0f);
                }
            }
            if (cast.form == LightForm.GUARDIAN) soothe(level, caster, new AABB(from, end).inflate(WHIP_REACH), hit);
            if (block.getType() != HitResult.Type.MISS) {
                contact = end;
                bitten = block.getBlockPos();
                break;
            }
            from = to;
        }
        if (contact != null) {
            // Entaille de 10 blocs le long du balayage : cinq crateres instantanes, sans chantier.
            Vec3 along = last ? new Vec3(0, 1, 0) : side;
            for (double offset : WHIP_GASH) {
                Vec3 at = contact.add(along.scale(offset));
                pit(level, caster, bitten.offset(BlockPos.containing(along.scale(offset).add(.5, .5, .5))), at,
                        WHIP_GASH_RADIUS, WHIP_GASH_RADIUS, false);
            }
            fx(caster, Shape.IMPACT, contact, contact, 1.4f);
            cast.whipContact = contact;
        }
        if (last) {
            Vec3 collapse = cast.whipContact != null ? cast.whipContact : from;
            if (cast.whipContact != null) {
                rupture(level, caster, cast.whipContact, 7.0, 4.5);
                fx(caster, Shape.IMPACT, collapse, collapse, 3f);
                SpellUtil.screenFx(level, collapse, 32, 2.2f, 10, .28f, 2);
            }
            fx(caster, Shape.RING, collapse, collapse, 4f);
            SpellUtil.sound(level, collapse, ModSounds.LIGHT_WHIP_COLLAPSE.get(), 2f, .9f);
        }
    }

    /** Le dernier claquement de l'elfe noir ramene sa prise : elle retombe a deux blocs de lui. */
    private static void reel(LivingEntity caster, LivingEntity target) {
        Vec3 home = caster.position().subtract(target.position());
        double distance = Math.max(0, home.horizontalDistance() - 2), keep = 1 - target.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (keep <= 0 || distance <= 0) return;
        Vec3 pull = new Vec3(home.x, 0, home.z).normalize().scale(Math.min(2.6, distance * .16) * keep);
        target.setDeltaMovement(pull.x, .32 * keep, pull.z);
    }

    /** Le fouet du protecteur rend un peu de vie aux allies qu'il frole et leur retire un mauvais effet par claquement. */
    private static void soothe(ServerLevel level, LivingEntity caster, AABB area, java.util.Set<UUID> touched) {
        for (LivingEntity ally : LightAllies.in(level, caster, area)) {
            if (!touched.add(ally.getUUID())) continue;
            healAlly(caster, ally, ally.getMaxHealth() * .02f + 1);
            ally.getActiveEffects().stream().map(MobEffectInstance::getEffect)
                    .filter(effect -> effect.getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL)
                    .findFirst().ifPresent(ally::removeEffect);
        }
    }

    /** Soin donne a un allie ; compte comme magie utile pour le lanceur s'il a servi. */
    static void healAlly(LivingEntity caster, LivingEntity ally, float amount) {
        float before = ally.getHealth();
        ally.heal(amount);
        if (ally.getHealth() <= before) return;
        Vec3 at = ally.getBoundingBox().getCenter();
        fx(caster, Shape.ORB, at, at, .8f);
        if (caster instanceof ServerPlayer player) com.blackclover.mod.rpg.RpgProgression.effectiveMagic(player);
    }

    /** Couronne de cinq orbes, chacune s'etire en goutte puis crache un faisceau d'un bloc, a 3 ticks d'ecart. */
    private static boolean flash(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            cast.flashOrigin = muzzle(caster, cast);
            SpellUtil.sound(level, cast.flashOrigin, ModSounds.LIGHT_FLASH_CHARGE.get(), 1f, 1f);
        }
        if (tick == 0 || tick == 3 || tick == 6) {
            fx(caster, Shape.ORB, cast.flashOrigin, cast.flashOrigin, .25f + tick * .04f);
        }
        LightForm.Pace pace = cast.form.pace;
        Vec3 side = side(cast.aim.subtract(cast.flashOrigin));
        for (int k = 0; k < FLASH_ORBS; k++) {
            int slot = FLASH_ORDER[k];
            Vec3 origin = cast.flashOrigin.add(side.scale(FLASH_SIDE[slot])).add(0, FLASH_HEIGHT[slot], 0);
            int beamTick = pace.flashBeamTick(k);
            if (tick == pace.flashSpawnTick(k)) {
                fx(caster, Shape.ORB, origin, origin, .5f);
                // Duree de vie Pace.flashLife : le client en deduit l'indice de tir (LightVfxPhases.flashIndex).
                effect(level, cast, Form.FLASH, origin, cast.aim.subtract(origin), 1.0f, 1, pace.flashLife(k));
            }
            if (tick == beamTick - 2) fx(caster, Shape.ORB, origin, origin, .62f);
            if (tick == beamTick) {
                Vec3 source = visible(level, caster, cast.flashOrigin, origin) ? origin : cast.flashOrigin;
                beam(level, caster, cast, source, cast.aim, FLASH_RANGE * cast.form.range, .8, false);
            }
        }
        return tick < pace.flashEnd();
    }

    static int shaftRelease(Cast cast) { return cast.npc ? cast.form.pace.shaftCharge() : 0; }

    /** Filet, gonflement, coup unique a pleine largeur, tranchee etalee sur la tenue, puis cratere final. */
    private static boolean shaft(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        int release = shaftRelease(cast);
        if (tick < release) {
            if (tick == 0) chargeSound(caster);
            if (tick % 3 == 0) charge(caster, tick / (float) release);
            return true;
        }
        int t = tick - release;
        if (t == 0) {
            Vec3 origin = hand(caster);
            var launch = new LightBeamEvent(caster, origin, cast.aim.subtract(origin).normalize());
            // Un renvoi annule arrete le sort : ni coup, ni tranchee.
            if (MinecraftForge.EVENT_BUS.post(launch)) return false;
            cast.shaftSource = launch.source();
            cast.shaftOrigin = launch.origin();
            cast.shaftDirection = launch.direction().normalize();
            Vec3 far = cast.shaftOrigin.add(cast.shaftDirection.scale(SHAFT_RANGE * cast.form.range));
            BlockHitResult stop = clip(level, cast.shaftSource, cast.shaftOrigin, far);
            cast.shaftEnd = stop == null ? far : stop.getLocation();
            cast.shaftBlocked = stop != null && stop.getType() == HitResult.Type.BLOCK;
            effect(level, cast, Form.SHAFT, cast.shaftOrigin, cast.shaftDirection, SHAFT_SCALE,
                    LightEffectEntity.stretchTo(Form.SHAFT, SHAFT_RANGE * cast.form.range), SHAFT_END);
            fx(caster, Shape.RING, origin, origin, 3.6f);
            fx(caster, Shape.RAY, cast.shaftOrigin, cast.shaftEnd, .3f);
            SpellUtil.sound(level, origin, ModSounds.LIGHT_SHAFT_RELEASE.get(), 1.5f, 1f);
        }
        if (cast.shaftOrigin == null) return false;
        LivingEntity source = cast.shaftSource.isAlive() ? cast.shaftSource : caster;
        if (t == SHAFT_HIT) {
            beam(level, source, cast, cast.shaftOrigin, cast.shaftOrigin.add(cast.shaftDirection), SHAFT_RANGE * cast.form.range,
                    SHAFT_HALF_WIDTH, false);
            if (cast.form == LightForm.GUARDIAN) bless(level, source, cast);
            SpellUtil.sound(level, cast.shaftEnd, ModSounds.LIGHT_SHAFT_IMPACT.get(), 2f, 1f);
            SpellUtil.screenFx(level, cast.shaftOrigin, 40, 3.2f, 14, .4f, 3);
        }
        if (cast.form == LightForm.DARK && t == SHAFT_HIT + SHAFT_ECHO) echo(level, source, cast);
        if (BCConfig.LIGHT_BEAM_TRENCH.get()) {
            if (t >= SHAFT_HIT && t < SHAFT_HIT + 3) trench(level, source, cast, t - SHAFT_HIT);
            if (t == SHAFT_CRATER && cast.shaftBlocked) {
                rupture(level, source, cast.shaftEnd, 9.0, 6.0);
                fx(caster, Shape.IMPACT, cast.shaftEnd, cast.shaftEnd, 3.5f);
                fx(caster, Shape.RING, cast.shaftEnd, cast.shaftEnd, 5f);
            }
        }
        return t < SHAFT_END;
    }

    /** Elfe noir : la ligne percee eclate une seconde fois sur toute sa longueur, pour la moitie des degats. */
    private static void echo(ServerLevel level, LivingEntity source, Cast cast) {
        Vec3 from = cast.shaftOrigin, to = cast.shaftEnd;
        double length = from.distanceTo(to);
        for (double d = 3; d < length; d += 4) {
            Vec3 at = from.add(cast.shaftDirection.scale(d));
            fx(source, Shape.IMPACT, at, at, 2.2f);
            if (BCConfig.LIGHT_BEAM_TRENCH.get() && d > SHAFT_TRENCH_START + 3) {
                pit(level, source, BlockPos.containing(at.add(0, -1.5, 0)), at, SHAFT_TRENCH_RADIUS + 1, SHAFT_TRENCH_RADIUS + 1, false);
            }
        }
        fx(source, Shape.RAY, from.add(cast.shaftDirection.scale(2)), to, 1.4f);
        double width = SHAFT_HALF_WIDTH + 1;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width),
                entity -> canHit(source, entity))) {
            if (target.getBoundingBox().inflate(width).clip(from, to).isEmpty()
                    || !visible(level, source, from, target.getBoundingBox().getCenter())) continue;
            target.invulnerableTime = 0;
            hurt(source, target, cast.damage * SHAFT_ECHO_SHARE, cast.technique);
        }
        SpellUtil.sound(level, from.lerp(to, .5), ModSounds.LIGHT_SHAFT_IMPACT.get(), 2f, .7f);
        SpellUtil.screenFx(level, from.lerp(to, .5), 40, 2.4f, 10, .25f, 2);
    }

    /** Protecteur : le rayon rend de la vie aux allies qu'il traverse au lieu de les frapper. */
    private static void bless(ServerLevel level, LivingEntity source, Cast cast) {
        Vec3 from = cast.shaftOrigin, to = cast.shaftEnd;
        for (LivingEntity ally : LightAllies.in(level, source, new AABB(from, to).inflate(SHAFT_HALF_WIDTH))) {
            if (ally.getBoundingBox().inflate(SHAFT_HALF_WIDTH).clip(from, to).isEmpty()) continue;
            healAlly(source, ally, Math.max(cast.damage * .4f, ally.getMaxHealth() * .15f));
        }
    }

    /**
     * Un tiers de la tranchee du rayon : petits crateres instantanes tous les 2 blocs, un bloc sous l'axe, de
     * l'avant du lanceur jusqu'a 3 blocs du point d'impact (le cratere final couvre la fin).
     */
    private static void trench(ServerLevel level, LivingEntity source, Cast cast, int third) {
        double length = cast.shaftOrigin.distanceTo(cast.shaftEnd) - 3 - SHAFT_TRENCH_START;
        if (length < 0) return;
        int points = (int) Math.ceil(length / 2) + 1;
        // Tiers contigus : la tranchee avance du lanceur vers l'impact en trois ticks.
        for (int i = third * points / 3; i < (third + 1) * points / 3; i++) {
            double distance = SHAFT_TRENCH_START + Math.min(length, i * 2d);
            Vec3 point = cast.shaftOrigin.add(cast.shaftDirection.scale(distance)).add(0, -1, 0);
            pit(level, source, BlockPos.containing(point), point, SHAFT_TRENCH_RADIUS, SHAFT_TRENCH_RADIUS, false);
        }
    }

    /** Cratere de lumiere, confie au moteur de destruction partage (sans loot, restaurable). */
    static void rupture(ServerLevel level, LivingEntity caster, Vec3 point, double radius, double depth) {
        double scale = BCConfig.DESTRUCTION_SCALE.get() * LightForm.of(caster).terrain;
        Destruction.crater(level, caster, BlockPos.containing(point.x, point.y + .1, point.z), radius * scale, depth * scale,
                BCConfig.LIGHT_BLOCK_RESISTANCE.get());
    }

    /** Le protecteur peut soigner a pleine vie des qu'un allie proche est blesse ; les autres formes ne soignent qu'elles. */
    private static boolean needsHealing(LivingEntity caster, LightForm form) {
        return caster.getHealth() < caster.getMaxHealth()
                || form == LightForm.GUARDIAN && LightAllies.wounded(caster, HEAL_ALLY_RANGE);
    }

    /** Soin canalise : six impulsions ; les perles (vie 42) se dispersent cote client apres la fin serveur. */
    private static boolean heal(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            cast.healEffect = effect(level, cast, Form.HEAL, caster.position(), new Vec3(0, 0, 1), 1.15f, 1, HEAL_EFFECT_LIFETIME);
            if (cast.form == LightForm.GUARDIAN) {
                for (LivingEntity ally : LightAllies.near(caster, HEAL_ALLY_RANGE)) {
                    effect(level, cast, Form.HEAL, ally.position(), new Vec3(0, 0, 1), 1.15f, 1, HEAL_EFFECT_LIFETIME);
                }
            }
            SpellUtil.sound(level, caster.position(), ModSounds.LIGHT_HEAL_CHIME.get(), .9f, cast.form == LightForm.DARK ? .6f : 1f);
        }
        if (tick % 5 == 0) {
            Vec3 at = caster.position().add(0, .8, 0);
            fx(caster, Shape.ORB, at, at, 1.1f);
            if (tick >= 10 && tick <= 35) {
                float amount = Math.min(cast.damage / 6, caster.getMaxHealth() * .037f);
                float before = caster.getHealth();
                caster.heal(cast.form == LightForm.DARK ? amount * .6f : amount);
                if (caster instanceof ServerPlayer player && caster.getHealth() > before) {
                    com.blackclover.mod.rpg.RpgProgression.effectiveMagic(player);
                }
                if (cast.form == LightForm.DARK) devour(level, caster, cast, amount);
                if (cast.form == LightForm.GUARDIAN) {
                    for (LivingEntity ally : LightAllies.near(caster, HEAL_ALLY_RANGE)) {
                        healAlly(caster, ally, Math.max(amount, ally.getMaxHealth() * .037f));
                    }
                }
            }
        }
        return tick < 35 && needsHealing(caster, cast.form);
    }

    /** Soin vorace de l'elfe noir : trois ennemis proches au plus perdent de la vie a chaque impulsion, qu'il reprend. */
    private static void devour(ServerLevel level, LivingEntity caster, Cast cast, float amount) {
        var foes = level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(DEVOUR_RANGE), foe ->
                canHit(caster, foe) && foe.distanceToSqr(caster) <= DEVOUR_RANGE * DEVOUR_RANGE && caster.hasLineOfSight(foe));
        foes.sort(java.util.Comparator.comparingDouble(caster::distanceToSqr));
        Vec3 heart = caster.position().add(0, 1, 0);
        for (LivingEntity foe : foes.subList(0, Math.min(3, foes.size()))) {
            float before = foe.getHealth();
            foe.invulnerableTime = 0;
            if (!hurt(caster, foe, amount * .5f, cast.technique)) continue;
            caster.heal(Math.max(0, before - foe.getHealth()));
            fx(caster, Shape.TRAIL, foe.getBoundingBox().getCenter(), heart, .2f);
        }
    }

    /** Degats plafonnes de la pluie : la vie reellement perdue s'ajoute au compteur de la cible. */
    static void cappedHurt(LivingEntity caster, LivingEntity target, Map<UUID, Float> dealt, float cap, float damage) {
        cappedHurt(caster, target, dealt, cap, damage, Technique.RAIN);
    }

    /**
     * Un coup d'une technique a coups multiples : l'invulnerabilite vanilla est levee pour ce coup, la vie
     * reellement perdue s'ajoute au compteur de la cible et le total reste sous {@code cap}. Chaque coup passe
     * par {@link #hurt}, donc par la parade, la garde et l'esquive : une esquive consomme ce coup, pas le sort.
     */
    static boolean cappedHurt(LivingEntity caster, LivingEntity target, Map<UUID, Float> dealt, float cap, float damage,
                              Technique technique) {
        float remaining = cap - dealt.getOrDefault(target.getUUID(), 0f);
        if (remaining <= 0 || damage <= 0) return false;
        float before = target.getHealth();
        RainHit previous = RAIN_HIT.get();
        RAIN_HIT.set(new RainHit(caster, target, remaining));
        try {
            // Les coups se suivent plus vite que l'invulnerabilite vanilla.
            target.invulnerableTime = 0;
            CombatEvasion.consumeEvaded(target);
            if (hurt(caster, target, Math.min(remaining, damage), technique)) {
                dealt.merge(target.getUUID(), Math.max(0, before - target.getHealth()), Float::sum);
                return true;
            } else if (CombatEvasion.consumeEvaded(target)) {
                // Un coup esquive compte dans le plafond : sinon le sort rattraperait chaque esquive.
                dealt.merge(target.getUUID(), Math.min(remaining, damage), Float::sum);
            }
            return false;
        } finally {
            if (previous == null) RAIN_HIT.remove();
            else RAIN_HIT.set(previous);
        }
    }

    /** Multiplicateur de puissance : deja applique par {@link SpellUtil#hurt} aux sorts du joueur, par {@link #hurt} au PNJ. */
    private static float power(LivingEntity caster) { return SpellUtil.powerFactor(caster); }

    /** Plafond par cible d'une technique a coups multiples : nombre de coups x degats d'un coup. */
    private static float cap(LivingEntity caster, Cast cast) {
        int hits = switch (cast.technique) {
            case SWORDS -> cast.barrage ? BARRAGE_DAMAGE_HITS : SWORD_DAMAGE_HITS;
            case WHIP -> WHIP_DAMAGE_HITS;
            case FLASH -> FLASH_ORBS;
            default -> 1;
        };
        return hits * cast.damage * power(caster);
    }

    /** Degats d'un coup : les lames et les claquements se partagent le plafond du cahier des charges. */
    static float hitDamage(Cast cast) {
        return switch (cast.technique) {
            case SWORDS -> cast.barrage ? cast.damage / 2 : cast.damage * SWORD_DAMAGE_HITS / SWORD_COUNT;
            case WHIP -> cast.damage * WHIP_DAMAGE_HITS / cast.form.pace.whipCracks().length;
            default -> cast.damage;
        };
    }

    private static void beam(ServerLevel level, LivingEntity caster, Cast cast, Vec3 origin, Vec3 aim,
                             double range, double width, boolean blade) {
        Vec3 direction = aim.subtract(origin).normalize();
        if (direction.lengthSqr() == 0) return;
        BlockHitResult block = clip(level, caster, origin, origin.add(direction.scale(range)));
        if (block == null) return;
        Vec3 end = block.getLocation();
        var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(width),
                entity -> canHit(caster, entity));
        targets.sort(java.util.Comparator.comparingDouble(target -> target.distanceToSqr(origin)));
        boolean multi = cast.technique == Technique.SWORDS || cast.technique == Technique.FLASH;
        float cap = cap(caster, cast);
        // La lame de l'elfe noir traverse sa premiere cible.
        int remaining = blade ? cast.form == LightForm.DARK ? 2 : 1 : 12;
        Vec3 bladeEnd = end;
        for (LivingEntity target : targets) {
            var collision = target.getBoundingBox().inflate(width).clip(origin, end);
            if (collision.isEmpty() || !visible(level, caster, origin, target.getBoundingBox().getCenter())) continue;
            boolean landed = multi ? cappedHurt(caster, target, cast.dealt, cap, hitDamage(cast), cast.technique)
                    : hurt(caster, target, cast.damage, cast.technique);
            if (landed) {
                impact(level, caster, collision.get(), (float) (.4 + Math.min(width, 1)));
                if (cast.technique == Technique.FLASH) dazzle(caster, target, cast.form);
            }
            if (--remaining == 0) {
                bladeEnd = collision.get();
                break;
            }
        }
        fx(caster, blade ? Shape.TRAIL : Shape.RAY, origin, blade ? bladeEnd : end, (float) width);
        if (blade) fx(caster, Shape.BLADE, bladeEnd.subtract(direction.scale(1.7)), bladeEnd, .18f);
        if (block.getType() == HitResult.Type.BLOCK && remaining > 0) {
            switch (cast.technique) {
                case SWORDS -> {
                    // La lame perce le decor : un trou, puis une perforation trois blocs plus loin dans l'axe.
                    Vec3 beyond = end.add(direction.scale(3));
                    pit(level, caster, block.getBlockPos(), end, 2.4, 2.2, true);
                    pit(level, caster, BlockPos.containing(beyond), beyond, 1.8, 1.8, true);
                    SpellUtil.sound(level, end, ModSounds.LIGHT_SWORDS_IMPACT.get(), .9f, 1f);
                    // Le cratere se centre sur le premier impact : les lames suivantes creusent un tunnel dans l'axe.
                    if (cast.swordImpact == null) cast.swordImpact = end;
                }
                case FLASH -> {
                    impact(level, caster, end, (float) (.35 + width));
                    rupture(level, caster, end, 4.5, 3.5);
                }
                // Le rayon gere sa tranchee et son cratere final lui-meme.
                default -> impact(level, caster, end, (float) (.35 + Math.min(width, 1)));
            }
        }
        // Deux lames par tick pendant cinq secondes joueraient le meme echantillon deux cents fois : le son
        // de tir part une fois par tick en volee, une fois tous les trois ticks en rafale tenue.
        int gap = cast.technique == Technique.SWORDS ? cast.barrage ? 3 : 1 : 0;
        if (cast.age - cast.fireSound < gap) return;
        cast.fireSound = cast.age;
        SpellUtil.sound(level, origin, switch (cast.technique) {
            case SWORDS -> ModSounds.LIGHT_SWORDS_FIRE.get();
            case FLASH -> ModSounds.LIGHT_FLASH_BEAM.get();
            default -> SoundEvents.TRIDENT_THROW;
        }, .8f, 1f);
    }

    /** Eclat de l'eclair : l'elfe noir aveugle et freine un instant, le protecteur marque et affaiblit. */
    private static void dazzle(LivingEntity caster, LivingEntity target, LightForm form) {
        if (form == LightForm.DARK) {
            int ticks = RpgStats.controlTicks(caster, target, 30);
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false, true), caster);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1, false, false, true), caster);
        } else if (form == LightForm.GUARDIAN) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, true), caster);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, RpgStats.controlTicks(caster, target, 100), 0, false, false, true), caster);
        }
    }

    /**
     * Eventail de trois rangs autour du lanceur : rayons 1,6, 2,7 et 3,8 blocs, rang du milieu decale d'une
     * demi-colonne, chaque rang un peu plus en retrait que le precedent.
     */
    private static Vec3 formation(LivingEntity caster, Cast cast, int index) {
        int row = index / SWORDS_PER_ROW, column = index % SWORDS_PER_ROW;
        double radius = 1.6 + row * 1.1;
        double angle = (column - (SWORDS_PER_ROW - 1) / 2d) * .42 + (row == 1 ? .21 : 0);
        Vec3 hand = muzzle(caster, cast);
        Vec3 forward = cast.aim.subtract(hand);
        Vec3 side = side(forward);
        Vec3 back = new Vec3(forward.x, 0, forward.z).normalize().scale(-.6 * row);
        return hand.add(side.scale(Math.sin(angle) * radius)).add(0, Math.cos(angle) * radius, 0).add(back);
    }

    private static Vec3 side(Vec3 direction) { return new Vec3(-direction.z, 0, direction.x).normalize(); }

    private static Vec3 hand(LivingEntity caster) {
        return caster.getEyePosition().add(0, -.36, 0).add(caster.getLookAngle().scale(.44));
    }

    private static Vec3 muzzle(LivingEntity caster, Cast cast) { return cast.source != null ? cast.source : hand(caster); }

    private static Vec3 visibleOrigin(ServerLevel level, LivingEntity caster, Cast cast, Vec3 origin) {
        Vec3 muzzle = muzzle(caster, cast);
        return visible(level, caster, muzzle, origin) ? origin : muzzle;
    }

    static boolean visible(ServerLevel level, LivingEntity caster, Vec3 start, Vec3 end) {
        BlockHitResult result = clip(level, caster, start, end);
        return result != null && result.getType() == HitResult.Type.MISS;
    }

    /**
     * Collision avec le decor, sans jamais charger de tronçon : un trait qui part vers des tronçons non charges
     * est raccourci jusqu'au dernier point charge (un faisceau de 44 blocs ne doit pas disparaitre pour autant).
     * Renvoie null seulement si le depart lui-meme n'est pas charge.
     */
    static BlockHitResult clip(ServerLevel level, LivingEntity caster, Vec3 start, Vec3 end) {
        if (!level.hasChunkAt(BlockPos.containing(start))) return null;
        Vec3 reach = end;
        for (int i = 0; i < 12 && !level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(reach)); i++) {
            reach = start.lerp(reach, .5);
        }
        if (!level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(reach))) return null;
        return level.clip(new ClipContext(start, reach, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
    }

    static boolean canHit(LivingEntity caster, LivingEntity target) {
        if (caster == target || !target.isAlive() || target.isSpectator() || caster.isAlliedTo(target)) return false;
        if (caster instanceof RpgNpcEntity npc && !npc.mayFight(target)) return false;
        if (target instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return false;
        // Le protecteur epargne tous ses allies, meme ceux que l'equipe ne couvre pas.
        if (LightForm.of(caster) == LightForm.GUARDIAN && LightAllies.isAlly(caster, target)) return false;
        return !(caster instanceof Player player && target instanceof Player other) || player.canHarmPlayer(other);
    }

    static boolean hurt(LivingEntity caster, LivingEntity target, float damage, Technique technique) {
        if (caster instanceof ServerPlayer player) return SpellUtil.hurt(target, player, damage, technique.id);
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage * power(caster));
    }

    static void impact(ServerLevel level, LivingEntity caster, Vec3 point, float radius) {
        fx(caster, Shape.IMPACT, point, point, radius);
        SpellUtil.sound(level, point, SoundEvents.AMETHYST_BLOCK_HIT, .65f, 1.45f);
    }

    /**
     * Petit cratere instantane (sans chantier), centre sur le bloc touche lui-meme (un petit cratere centre sur
     * l'air devant la face ne creuserait que sa colonne centrale) ; {@code announce} envoie le paquet d'impact.
     */
    private static void pit(ServerLevel level, LivingEntity caster, BlockPos center, Vec3 point, double radius,
                            double depth, boolean announce) {
        double scale = BCConfig.DESTRUCTION_SCALE.get() * LightForm.of(caster).terrain;
        Destruction.combatPit(level, caster, center, radius * scale, depth * scale, BCConfig.LIGHT_BLOCK_RESISTANCE.get());
        if (announce) fx(caster, Shape.IMPACT, point, point, (float) (radius * .5));
    }

    /** Effet affiche aux couleurs du sort en cours, sinon de la forme du lanceur. */
    static void fx(LivingEntity caster, Shape shape, Vec3 start, Vec3 end, float size) {
        BCNetwork.sendNear(caster, new LightFxPacket(shape, start, end, size, look(caster)));
    }

    private static LightForm look(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast == null ? LightForm.of(caster) : cast.form;
    }

    private static LightEffectEntity effect(ServerLevel level, Cast cast, Form form, Vec3 at, Vec3 heading, float scale,
                                            float stretch, int lifetime) {
        return LightEffectEntity.spawn(level, form, at, heading, scale, stretch, lifetime, cast.form);
    }
}
