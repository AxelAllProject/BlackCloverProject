package com.blackclover.mod.magic.light;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.light.JudgmentTimeline.Strike;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.JudgmentPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Autorite serveur de l'ultime de lumiere, les Fleches du jugement. Le minutage vient de
 * {@link JudgmentTimeline} ; ce fichier n'en tire que ce qui compte pour le jeu : vol du lanceur,
 * coups de la pluie, fleche colossale, destruction. Tout le spectacle est client
 * ({@code client.judgment}), declenche par un seul {@link JudgmentPacket}.
 */
public final class LightJudgment {
    /** Les joueurs a cette distance du centre ou du lanceur recoivent la cinematique. */
    private static final double AUDIENCE = 192;
    /** Elfe noir : ticks entre le choc et l'onde qui ramene les survivants au cratere. */
    static final int UNDERTOW = 10;
    /** Protecteur : part de la vie rendue par une fleche, et plafond par allie pour toute la pluie. */
    private static final float MERCY = .01f, MERCY_CAP = .4f;

    private final long seed;
    private final Vec3 start;
    private final Vec3 center;
    private final double ceiling;
    private final double radius;
    private final double hover;
    private final float damage;
    private final LightForm form;
    private final List<Strike> strikes;
    private final Map<UUID, Float> dealt = new HashMap<>();
    private final Map<UUID, Float> healed = new HashMap<>();
    private int cratersLeft;

    private LightJudgment(long seed, Vec3 start, Vec3 center, double ceiling, double radius, double hover, float damage, LightForm form) {
        this.form = form;
        this.seed = seed;
        this.start = start;
        this.center = center;
        this.ceiling = ceiling;
        this.radius = radius;
        this.hover = hover;
        this.damage = damage;
        this.strikes = JudgmentTimeline.strikes(seed, radius);
        this.cratersLeft = BCConfig.LIGHT_JUDGMENT_ARROW_CRATERS.get();
    }

    static LightJudgment start(ServerLevel level, LivingEntity caster, Vec3 aim, float damage, LightForm form) {
        double radius = BCConfig.LIGHT_JUDGMENT_RADIUS.get();
        Vec3 center = ground(level, caster, aim);
        // Le lanceur s'arrete sous un plafond : il ne traverse pas une voute.
        Vec3 feet = caster.position();
        BlockHitResult roof = level.clip(new ClipContext(feet.add(0, caster.getBbHeight(), 0),
                feet.add(0, caster.getBbHeight() + JudgmentTimeline.RISE + 1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double hover = roof.getType() == HitResult.Type.MISS ? JudgmentTimeline.RISE
                : Math.max(0, roof.getLocation().y - feet.y - caster.getBbHeight() - .4);
        // Le sceau domine toujours Licht, meme s'il vise un creux depuis une colline. Les clients
        // retirent les nuages vanilla pendant le Jugement : ils ne le masquent pas.
        double above = feet.y + hover + 12;
        double ceiling = Math.max(center.y + JudgmentTimeline.ceiling(radius), above);
        ceiling = Math.min(ceiling, level.getMaxBuildHeight() + 24);
        var judgment = new LightJudgment(level.random.nextLong(), feet, center, ceiling, radius, hover, damage, form);
        judgment.broadcast(level, caster, false);
        return judgment;
    }

    /** Point au sol sous la visee : la pluie tombe sur le terrain, pas dans le vide. */
    private static Vec3 ground(ServerLevel level, LivingEntity caster, Vec3 aim) {
        BlockHitResult hit = level.clip(new ClipContext(aim.add(0, 2, 0), aim.add(0, -48, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, caster));
        return hit.getType() == HitResult.Type.MISS ? aim : hit.getLocation();
    }

    private void broadcast(ServerLevel level, LivingEntity caster, boolean cancel) {
        var packet = new JudgmentPacket(caster.getId(), start, center, ceiling, (float) radius, (float) hover, seed, cancel, form);
        double audience = audience();
        for (ServerPlayer player : level.players()) {
            if (player == caster || player.distanceToSqr(center) < audience * audience
                    || player.distanceToSqr(caster) < audience * audience) BCNetwork.sendTo(player, packet);
        }
    }

    /** Avance d'un tick. Renvoie false quand le lanceur est rendu a lui-meme. */
    boolean tick(ServerLevel level, LivingEntity caster, int tick) {
        caster.fallDistance = 0;
        hold(caster, tick);
        if (tick > JudgmentTimeline.RAIN && tick <= JudgmentTimeline.COLOSSUS + 4 + JudgmentTimeline.FALL_TICKS) rain(level, caster, tick);
        if (tick == JudgmentTimeline.IMPACT) colossus(level, caster);
        if (form == LightForm.DARK && tick == JudgmentTimeline.IMPACT + UNDERTOW) undertow(level, caster);
        return tick < JudgmentTimeline.RELEASE;
    }

    /**
     * Vol stationnaire. Un PNJ est deplace par le serveur ; un joueur se deplace lui-meme (le client
     * suit la meme courbe) et la levitation evite qu'un serveur dedie l'expulse pour vol.
     */
    private void hold(LivingEntity caster, int tick) {
        double target = start.y + Math.min(hover, JudgmentTimeline.lift(tick + 1));
        if (caster instanceof Player) {
            if (caster instanceof ServerPlayer && tick % 10 == 0) {
                caster.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 22, 0, false, false, false));
            }
            return;
        }
        if (caster.isPassenger()) return;
        double dy = Math.max(-1.2, Math.min(1.2, target - caster.getY()));
        caster.setDeltaMovement(0, dy, 0);
        caster.hurtMarked = true;
    }

    /**
     * Les fleches qui touchent le sol a ce tick. Chacune est un impact reel, la ou le client la voit
     * tomber : degats autour du point d'impact, cratere dans le sol. Elles s'arretent sur le premier
     * obstacle (toit, feuillage) : un abri protege vraiment. Ce ne sont pas des entites vanilla, des
     * milliers de projectiles ecraseraient le serveur ; leur trajectoire est simulee a l'identique des
     * deux cotes du reseau.
     */
    private void rain(ServerLevel level, LivingEntity caster, int tick) {
        List<LivingEntity> targets = null;
        List<LivingEntity> allies = form == LightForm.GUARDIAN ? allies(level, caster) : List.of();
        java.util.Set<LivingEntity> soothed = new java.util.HashSet<>();
        Map<LivingEntity, Float> hits = new HashMap<>();
        boolean dig = Destruction.allowed(level, caster);
        double pitRadius = BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.get() * BCConfig.DESTRUCTION_SCALE.get() * form.terrain;
        double resistance = BCConfig.LIGHT_BLOCK_RESISTANCE.get();
        for (Strike strike : strikes) {
            if (strike.landing() != tick) continue;
            int x = net.minecraft.util.Mth.floor(center.x + strike.dx());
            int z = net.minecraft.util.Mth.floor(center.z + strike.dz());
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = JudgmentTimeline.ground(level, x, z, ceiling);
            if (y == Integer.MIN_VALUE) continue;
            Vec3 impact = new Vec3(x + .5, y, z + .5);
            if (targets == null) targets = targets(level, caster);
            double reach = strike.heavy() ? 6 : 4;
            float hit = damage * (strike.heavy() ? .7f : .35f);
            for (LivingEntity target : targets) {
                double dx = target.getX() - impact.x, dz = target.getZ() - impact.z;
                double dy = target.getY() - impact.y;
                if (dx * dx + dz * dz > reach * reach || dy < -2.5 || dy > 4) continue;
                // Une cible ne prend qu'une fleche par tick : la plus forte.
                hits.merge(target, hit, Math::max);
            }
            for (LivingEntity ally : allies) {
                double dx = ally.getX() - impact.x, dz = ally.getZ() - impact.z;
                if (dx * dx + dz * dz <= reach * reach) soothed.add(ally);
            }
            if (dig && pitRadius > 0 && cratersLeft > 0) {
                cratersLeft--;
                double radius = pitRadius * (strike.heavy() ? 1.9 : 1);
                Destruction.pitNow(level, caster, BlockPos.containing(impact.x, impact.y - .5, impact.z),
                        radius, radius * (strike.heavy() ? .9 : .75), resistance);
            }
        }
        float cap = BCConfig.LIGHT_JUDGMENT_DAMAGE_CAP.get().floatValue();
        hits.forEach((target, amount) -> LightCombat.cappedHurt(caster, target, dealt, cap, amount));
        for (LivingEntity ally : soothed) {
            float left = ally.getMaxHealth() * MERCY_CAP - healed.getOrDefault(ally.getUUID(), 0f);
            float amount = Math.min(left, ally.getMaxHealth() * MERCY);
            if (amount <= 0 || ally.getHealth() >= ally.getMaxHealth()) continue;
            healed.merge(ally.getUUID(), amount, Float::sum);
            LightCombat.healAlly(caster, ally, amount);
        }
    }

    /** L'onde revient : les survivants sont happes vers le cratere et englues quelques secondes. */
    private void undertow(ServerLevel level, LivingEntity caster) {
        double reach = JudgmentTimeline.blast(radius) * 1.3;
        for (LivingEntity target : targets(level, caster)) {
            double distance = horizontal(target.position());
            if (distance > reach) continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    com.blackclover.mod.rpg.RpgStats.controlTicks(caster, target, 60), 1, false, false, true), caster);
            if (distance < 2) continue;
            double keep = 1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
            Vec3 pull = new Vec3(center.x - target.getX(), 0, center.z - target.getZ()).normalize()
                    .scale(Math.min(2.4, .4 + distance * .09) * Math.max(0, keep));
            target.setDeltaMovement(pull.x, .3 * keep, pull.z);
            target.hurtMarked = true;
        }
        LightCombat.fx(caster, com.blackclover.mod.network.LightFxPacket.Shape.RING, center, center, 18);
        SpellUtil.sound(level, center, com.blackclover.mod.registry.ModSounds.LIGHT_SHAFT_IMPACT.get(), 3f, .5f);
    }

    private void colossus(ServerLevel level, LivingEntity caster) {
        float cap = BCConfig.LIGHT_JUDGMENT_DAMAGE_CAP.get().floatValue();
        // Les degats de base de l'ultime (15) servent d'etalon : niveau et charge du lanceur s'y appliquent.
        float finisher = BCConfig.LIGHT_JUDGMENT_FINISHER.get().floatValue() * damage / LightMagic.Technique.RAIN.damage;
        Vec3 core = center.add(0, 2.5, 0);
        double blast = JudgmentTimeline.blast(radius);
        for (LivingEntity target : targets(level, caster)) {
            Vec3 at = target.getBoundingBox().getCenter();
            double distance = horizontal(at);
            if (distance > blast + .5) continue;
            if (!LightCombat.visible(level, caster, core, at)
                    && !LightCombat.visible(level, caster, at, new Vec3(at.x, ceiling - 1, at.z))) continue;
            double falloff = 1 - .55 * Math.min(1, distance / blast);
            LightCombat.cappedHurt(caster, target, dealt, cap, (float) (finisher * falloff));
            Vec3 away = new Vec3(at.x - center.x, 0, at.z - center.z);
            away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
            double push = 1.9 * (1 - Math.min(1, distance / blast)) + .25;
            target.push(away.x * push, .55 + .5 * push, away.z * push);
            target.hurtMarked = true;
        }
        SpellUtil.screenFx(level, center, Math.max(radius * 1.5, blast * 4), 2.6f, 26, .9f, 4, 0xFFF1C9);
        for (LivingEntity ally : form == LightForm.GUARDIAN ? allies(level, caster) : List.<LivingEntity>of()) {
            ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 3, false, false, true), caster);
        }
        double scale = BCConfig.DESTRUCTION_SCALE.get() * form.terrain;
        double craterRadius = BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.get();
        if (craterRadius > 0 && Destruction.allowed(level, caster)) {
            // Le sol cede en une vague d'un bloc par tick environ (un peu plus d'une seconde pour 30 blocs) :
            // chaque anneau tient dans le temps libre d'un tick, le serveur ne prend pas de retard.
            double size = craterRadius * scale;
            Destruction.burst(level, caster, BlockPos.containing(center.x, center.y + .1, center.z),
                    size, BCConfig.LIGHT_JUDGMENT_CRATER_DEPTH.get() * scale,
                    BCConfig.LIGHT_BLOCK_RESISTANCE.get(), Math.max(1, size / 26));
        }
    }

    private List<LivingEntity> targets(ServerLevel level, LivingEntity caster) {
        AABB area = new AABB(center.x - radius, center.y - 10, center.z - radius,
                center.x + radius, ceiling, center.z + radius);
        return level.getEntitiesOfClass(LivingEntity.class, area, entity -> LightCombat.canHit(caster, entity)
                && horizontal(entity.position()) <= radius + .5);
    }

    private List<LivingEntity> allies(ServerLevel level, LivingEntity caster) {
        AABB area = new AABB(center.x - radius, center.y - 10, center.z - radius, center.x + radius, ceiling, center.z + radius);
        return LightAllies.in(level, caster, area).stream().filter(ally -> horizontal(ally.position()) <= radius).toList();
    }

    private double horizontal(Vec3 point) {
        double dx = point.x - center.x;
        double dz = point.z - center.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Fin du sort : interrompu (mort, retrait de l'attribut) ou acheve. Le lanceur redescend en planant. */
    void finish(LivingEntity caster, boolean interrupted) {
        caster.removeEffect(MobEffects.LEVITATION);
        caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 70, 0, false, false, false));
        caster.fallDistance = 0;
        if (interrupted && caster.level() instanceof ServerLevel level) broadcast(level, caster, true);
    }

    /** Le lanceur a quitte le monde : seuls les clients restent a prevenir. */
    void abandon(ServerLevel level) {
        var packet = new JudgmentPacket(-1, start, center, ceiling, (float) radius, (float) hover, seed, true, form);
        double audience = audience();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) < audience * audience) BCNetwork.sendTo(player, packet);
        }
    }

    /** Tout le royaume voit le sceau : le public s'etend bien au-dela de la zone frappee. */
    private double audience() {
        return Math.max(AUDIENCE, radius * 2.5);
    }

    public LightForm form() { return form; }

    public Vec3 center() { return center; }

    public double radius() { return radius; }

    public long seed() { return seed; }
}
