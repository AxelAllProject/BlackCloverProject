package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import com.blackclover.mod.network.GravityFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Presence de Lucifero (docs/gameplay/LUCIFERO.md, sections 3.3 et 5) : pression gravitationnelle permanente autour
 * de lui, corps de demon sans degats de chute, vol du joueur contre du mana et apparition mise en scene. Le boss et
 * le joueur qui porte la magie de gravite y passent de la meme facon ; l'aura visible est composee par les clients.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class DevilPresence {
    /** Periode de la pression, en ticks. */
    static final int PRESSURE_PERIOD = 10;
    /** Duree de l'apparition du boss et de la transformation du joueur. */
    public static final int ENTRANCE_TICKS = 80, TRANSFORM_TICKS = 40;
    /** Rayon de l'onde d'arrivee du boss. */
    static final double ENTRANCE_RADIUS = 24;
    /** Le vol reprend une fois cette part du mana revenue. */
    private static final float FLIGHT_RESUME = .1f;

    /** Marque persistante des joueurs a qui la gravite a donne le vol : on le leur reprend, meme apres reconnexion. */
    private static final String FLIGHT_TAG = "BlackCloverGravityFlight";
    /** Joueurs dont le vol est coupe faute de mana. */
    private static final Set<UUID> GROUNDED = new HashSet<>();
    /** Magie de gravite portee au tick precedent : un passage a vrai est une transformation. */
    private static final Map<ServerPlayer, Boolean> WORE = new WeakHashMap<>();

    private DevilPresence() {}

    /** Ce vivant est-il Lucifero (le boss, ou un joueur qui porte la magie de gravite) ? */
    public static boolean isDevil(LivingEntity entity) {
        return entity instanceof LuciferoEntity
                || entity instanceof ServerPlayer player && SpellUtil.attributeOf(player) == MagicAttributes.GRAVITY;
    }

    // ------------------------------------------------------------------------------------------ champ

    /** Effet du champ sur un etre : rien, il tient debout (rang eleve), ou il est plaque au sol (KO). */
    public enum Hold { NONE, TANK, PINNED }

    /** Etre plaque au sol jusqu'au tick {@code until} par le champ du demon {@code devil}. */
    private record Pin(long until, int devil) {}

    /** Etres plaques au sol, maintenus a chaque tick (le champ ne repasse que tous les {@link #PRESSURE_PERIOD}). */
    private static final Map<LivingEntity, Pin> PINNED = new WeakHashMap<>();
    /** Prochain cratere de champ, par demon et par etre plaque (tick de jeu). */
    private static final Map<LivingEntity, Long> NEXT_CRATER = new WeakHashMap<>();
    /** Derniere onde visible du champ, par demon. */
    private static final Map<LivingEntity, Long> LAST_PULSE = new WeakHashMap<>();
    /** Dernier retrait de PV du champ, par etre : une fois par seconde au plus. */
    private static final Map<LivingEntity, Long> LAST_SQUEEZE = new WeakHashMap<>();
    /** Rayon d'un cratere de champ : sous un etre plaque, et au hasard dans le champ. */
    static final double PIN_CRATER = 7, FIELD_CRATER_MIN = 12, FIELD_CRATER_MAX = 22;
    /** Profondeur des crateres de champ : larges et peu profonds (rapport d'environ 1 pour 6). */
    static final double FIELD_CRATER_DEPTH = 2;

    /** Rayon du champ : il grossit de moitie dans la deuxieme phase du boss. */
    public static double radius(LivingEntity devil) {
        double radius = BCConfig.GRAVITY_FIELD_RADIUS.get();
        return devil instanceof LuciferoEntity boss && boss.phase() >= 2 ? radius * 1.5 : radius;
    }

    /**
     * Ce que le champ de ce demon fait a cet etre, d'apres les puissances de rang ({@link RpgRank#power()}, jamais
     * l'ordre de declaration). Rang egal ou superieur : rien. Au-dessus du seuil {@code fieldTankPower} (Capitaine
     * par defaut) : il tient debout et encaisse. En dessous (Vice-capitaine et moins) : plaque au sol, KO.
     */
    public static Hold hold(LivingEntity devil, LivingEntity living) {
        double power = RpgStats.rank(living).power();
        if (RpgStats.rank(devil).power() - power <= 0) return Hold.NONE;
        return power >= BCConfig.GRAVITY_FIELD_TANK_POWER.get() ? Hold.TANK : Hold.PINNED;
    }

    /** Le champ touche les joueurs, les PNJ du RPG et les monstres ennemis, jamais les animaux ni les allies. */
    public static boolean subject(LivingEntity devil, LivingEntity living) {
        if (living == devil || !living.isAlive() || living.isSpectator() || isDevil(living)) return false;
        if (living instanceof ServerPlayer player && player.isCreative()) return false;
        if (!(living instanceof net.minecraft.world.entity.player.Player || living instanceof RpgNpcEntity
                || living instanceof net.minecraft.world.entity.monster.Enemy)) return false;
        return GravityCombat.canHit(devil, living);
    }

    /**
     * Les etres qui tiennent dans le champ frappent affaiblis : un palier de puissance d'ecart avec le demon retire
     * 25 % a leurs coups contre lui (Julius 75 %, Yami 50 %), jamais sous 35 %. Reglage tire du duel
     * Lucifero contre Yami et Julius ({@code LuciferoDuelTests}).
     */
    @SubscribeEvent
    public static void weakenedBlows(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        LivingEntity devil = event.getEntity();
        if (devil.level().isClientSide || !(devil instanceof LuciferoEntity)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || attacker.distanceTo(devil) > radius(devil) || hold(devil, attacker) != Hold.TANK) return;
        double gap = RpgStats.rank(devil).power() - RpgStats.rank(attacker).power();
        event.setAmount((float) (event.getAmount() * Math.max(.35, 1 - .25 * gap)));
    }

    /** Coups du roi des demons : ses sorts et ses poings portent le double de degats sur tout ce qui n'est pas demon. */
    public static final float DEVIL_BLOWS = 2f;

    @SubscribeEvent
    public static void devilBlows(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || isDevil(target)
                || !(event.getSource().getEntity() instanceof LuciferoEntity)) return;
        event.setAmount(event.getAmount() * DEVIL_BLOWS);
    }

    /** Part des soins gardee par ceux qui tiennent dans le champ d'un Lucifero au combat : la gravite les ecrase. */
    public static final float CRUSHED_HEALING = .4f;

    @SubscribeEvent
    public static void crushedHealing(net.minecraftforge.event.entity.living.LivingHealEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide || isDevil(living)) return;
        double reach = BCConfig.GRAVITY_FIELD_RADIUS.get() * 1.5;
        for (LuciferoEntity devil : living.level().getEntitiesOfClass(LuciferoEntity.class, living.getBoundingBox().inflate(reach))) {
            if (devil.getTarget() != null && devil.distanceTo(living) <= radius(devil) && hold(devil, living) == Hold.TANK) {
                event.setAmount(event.getAmount() * CRUSHED_HEALING);
                return;
            }
        }
    }

    /** Vrai tant que le champ d'un demon plaque cet etre au sol : ni deplacement, ni saut, ni attaque, ni sort. */
    public static boolean pinned(LivingEntity living) {
        Pin pin = PINNED.get(living);
        return pin != null && living.level().getGameTime() <= pin.until;
    }

    /**
     * Une impulsion du champ, tous les {@link #PRESSURE_PERIOD} ticks : les etres plus faibles que le seuil sont
     * plaques au sol et prennent de gros degats, les plus forts ralentissent et encaissent un peu. Le champ seul ne
     * tue pas ({@code fieldHealthFloor}). Les projectiles sont rabattus ; des crateres larges s'ouvrent.
     */
    public static void press(ServerLevel level, LivingEntity devil) {
        if (!BCConfig.GRAVITY_AURA_PRESSURE.get()) return;
        double radius = radius(devil);
        if (radius <= 0) return;
        double power = RpgStats.rank(devil).power();
        long now = level.getGameTime();
        boolean engaged = false;
        AABB area = devil.getBoundingBox().inflate(radius);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.distanceToSqr(devil) <= radius * radius && subject(devil, e))) {
            // La cible du Poing en vol n'est pas plaquee : le coup l'emporte, le champ la reprend a l'atterrissage.
            if (GravityCombat.flying(living)) continue;
            Hold hold = hold(devil, living);
            if (hold == Hold.NONE) continue;
            engaged = true;
            double gap = power - RpgStats.rank(living).power();
            if (hold == Hold.TANK) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PRESSURE_PERIOD + 6,
                        Math.min((int) Math.ceil(gap), 3) - 1, false, false, true));
                squeeze(living, now, (float) (BCConfig.GRAVITY_FIELD_TANK_DAMAGE.get() * gap));
                continue;
            }
            boolean fresh = !pinned(living);
            PINNED.put(living, new Pin(now + PRESSURE_PERIOD + 2, devil.getId()));
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PRESSURE_PERIOD + 6, 9, false, false, true));
            // Saut negatif : le corps ne decolle plus du sol, joueur compris (sa physique est cote client).
            living.addEffect(new MobEffectInstance(MobEffects.JUMP, PRESSURE_PERIOD + 6, -10, false, false, false));
            if (living instanceof RpgNpcEntity npc) {
                npc.getNavigation().stop();
                if (npc.getTarget() == devil) npc.setTarget(null);
            }
            // Pose couchee cote client, renouvelee a chaque impulsion tant que l'etre reste plaque.
            BCNetwork.sendNear(living, new GravityFxPacket(Shape.PIN, living.getId(), living.position(),
                    living.position(), living.getBbWidth(), PRESSURE_PERIOD + 4));
            squeeze(living, now, BCConfig.GRAVITY_FIELD_KO_DAMAGE.get().floatValue());
            if (fresh || now >= NEXT_CRATER.getOrDefault(living, 0L)) {
                NEXT_CRATER.put(living, now + BCConfig.GRAVITY_FIELD_CRATER_TICKS.get() * 3L);
                crater(level, devil, living.position(), PIN_CRATER);
            }
        }
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area,
                p -> p.getOwner() != devil && p.distanceToSqr(devil) <= radius * radius)) {
            projectile.setDeltaMovement(projectile.getDeltaMovement().add(0, -.12, 0));
            projectile.hurtMarked = true;
        }
        if (!engaged) return;
        if (now - LAST_PULSE.getOrDefault(devil, -1000L) >= 200) {
            LAST_PULSE.put(devil, now);
            Vec3 feet = GravityCombat.ground(level, devil.position());
            BCNetwork.sendNear(devil, new GravityFxPacket(Shape.PRESSURE, devil.getId(), feet, feet, (float) radius, 30));
        }
        if (now >= NEXT_CRATER.getOrDefault(devil, 0L)) {
            NEXT_CRATER.put(devil, now + BCConfig.GRAVITY_FIELD_CRATER_TICKS.get());
            double size = FIELD_CRATER_MIN + level.random.nextDouble() * (FIELD_CRATER_MAX - FIELD_CRATER_MIN);
            Vec3 at = craterSpot(level, devil, area, radius, size);
            if (at != null) crater(level, devil, at, size);
        }
    }

    /** Derniers crateres de champ, par demon : les suivants s'ouvrent ailleurs. */
    private static final Map<LivingEntity, java.util.ArrayDeque<Vec3>> RECENT_CRATERS = new WeakHashMap<>();
    private static final int RECENT_CRATER_COUNT = 16;

    /**
     * Point d'un cratere de champ : au hasard dans le rayon, mais loin des combattants (le demon et ceux qui tiennent
     * dans son champ) et des derniers crateres. Autant de destruction, repartie sur le terrain : sans cela, les
     * crateres s'empilaient sous le combat, qui finissait au fond d'une fosse. Rien si aucune place ne convient.
     */
    public static Vec3 craterSpot(ServerLevel level, LivingEntity devil, AABB area, double radius, double size) {
        List<LivingEntity> fighters = new java.util.ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, area,
                living -> living != devil && subject(devil, living)));
        fighters.add(devil);
        var recent = RECENT_CRATERS.computeIfAbsent(devil, d -> new java.util.ArrayDeque<>());
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double distance = radius * (.25 + .7 * Math.sqrt(level.random.nextDouble()));
            Vec3 at = devil.position().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            boolean clear = fighters.stream().noneMatch(f -> horizontal(f.position(), at) < size + 4)
                    && recent.stream().noneMatch(r -> horizontal(r, at) < size + FIELD_CRATER_MIN * .5);
            if (!clear) continue;
            recent.addLast(at);
            if (recent.size() > RECENT_CRATER_COUNT) recent.removeFirst();
            return at;
        }
        return null;
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /**
     * Cratere de champ : large et peu profond, pose sur la surface sous le point (carte des hauteurs, a 24 blocs au
     * plus du demon). Il passe par {@link Destruction#press}, budget en temps et sans empilement.
     */
    public static boolean crater(ServerLevel level, LivingEntity devil, Vec3 at, double radius) {
        if (!BCConfig.GRAVITY_FIELD_CRATERS.get()) return false;
        int x = net.minecraft.util.Mth.floor(at.x), z = net.minecraft.util.Mth.floor(at.z);
        if (!level.hasChunk(x >> 4, z >> 4)) return false;
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(top - at.y) > 24) top = net.minecraft.util.Mth.floor(at.y);
        double scale = BCConfig.DESTRUCTION_SCALE.get();
        return Destruction.press(level, devil, new BlockPos(x, top, z), radius * scale, FIELD_CRATER_DEPTH * scale,
                radius * .3 * scale, GravityCombat.resistance());
    }

    /** Degats du champ : magiques, sans auteur (ni esquive ni recul), jamais sous le plancher de PV. */
    private static void squeeze(LivingEntity living, long now, float amount) {
        // Une fois par seconde et par etre, quel que soit le nombre de demons ou d'impulsions qui le touchent.
        if (now - LAST_SQUEEZE.getOrDefault(living, -1000L) < 20) return;
        float room = living.getHealth() - living.getMaxHealth() * BCConfig.GRAVITY_FIELD_HEALTH_FLOOR.get().floatValue();
        if (amount <= 0 || room <= 0) return;
        // Retrait direct, sans passer par hurt : ni posture, ni multiplicateurs RPG, ni fenetre d'invulnerabilite volee
        // aux vrais coups. Le champ ne tue jamais, il n'a donc pas besoin de la mort de hurt. Le flash rouge reste.
        LAST_SQUEEZE.put(living, now);
        living.setHealth(living.getHealth() - Math.min(amount, room));
        if (living.level() instanceof ServerLevel level) level.broadcastDamageEvent(living, living.damageSources().magic());
    }

    /**
     * Maintien des etres plaques, au debut de leur tick (avant leur deplacement) : vitesse nulle, corps rabattu au
     * sol, pas de degats de chute. Le joueur bouge cote client : sa vitesse lui est renvoyee.
     */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (PINNED.isEmpty() || living.level().isClientSide) return;
        Pin pin = PINNED.get(living);
        if (pin == null) return;
        if (!living.isAlive() || living.level().getGameTime() > pin.until() || GravityCombat.flying(living)) {
            PINNED.remove(living);
            return;
        }
        Vec3 motion = living.getDeltaMovement();
        living.setDeltaMovement(0, living.onGround() ? Math.min(motion.y, 0) : Math.min(motion.y, -.8), 0);
        living.fallDistance = 0;
        living.hurtMarked = true;
    }

    // ------------------------------------------------------------------------------------------ apparition

    /**
     * Apparition : une sphere noire s'ouvre au-dessus de Lucifero, il en descend, puis une onde plaque au sol ce qui
     * l'entoure et un cercle de fissures s'ouvre. La version courte (transformation du joueur) epargne les autres.
     */
    public static void entrance(LivingEntity devil, boolean full) {
        if (!(devil.level() instanceof ServerLevel level)) return;
        int ticks = full ? ENTRANCE_TICKS : TRANSFORM_TICKS;
        Vec3 feet = devil.position();
        BCNetwork.sendNear(devil, GravityFxPacket.pose(devil.getId(), Pose.ENTRANCE, ticks));
        BCNetwork.sendNear(devil, new GravityFxPacket(Shape.ENTRANCE, devil.getId(), feet, feet.add(0, 8, 0),
                full ? (float) ENTRANCE_RADIUS : 6f, ticks));
        SpellUtil.sound(level, feet, ModSounds.GRAVITY_ENTRANCE.get(), full ? 4f : 1.6f, 1f);
    }

    /** Arrivee du boss au sol, a la fin de l'apparition : l'onde de pression et le cercle de fissures. */
    public static void landing(LivingEntity devil) {
        if (!(devil.level() instanceof ServerLevel level)) return;
        Vec3 feet = devil.position();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, devil.getBoundingBox().inflate(ENTRANCE_RADIUS),
                e -> e != devil && e.isAlive() && !e.isSpectator() && e.distanceToSqr(devil) <= ENTRANCE_RADIUS * ENTRANCE_RADIUS)) {
            if (living instanceof ServerPlayer player && player.isCreative()) continue;
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 5, false, false, true));
            living.setDeltaMovement(living.getDeltaMovement().multiply(.2, 0, .2).add(0, -1.2, 0));
            living.hurtMarked = true;
        }
        Destruction.crater(level, devil, BlockPos.containing(feet.x, feet.y - .5, feet.z),
                7 * BCConfig.DESTRUCTION_SCALE.get(), 1.5, GravityCombat.resistance());
        BCNetwork.sendNear(devil, new GravityFxPacket(Shape.PRESSURE, devil.getId(), feet, feet,
                (float) ENTRANCE_RADIUS, 40));
        SpellUtil.sound(level, feet, ModSounds.GRAVITY_DESCEND.get(), 3f, 1f);
        SpellUtil.screenFx(level, feet, ENTRANCE_RADIUS * 3, 1.6f, 24, .1f, 4, GravityMagic.COLOR);
    }

    // ---------------------------------------------------------------------------------------- joueur

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        boolean devil = isDevil(player);
        Boolean before = WORE.put(player, devil);
        if (!devil) {
            if (Boolean.TRUE.equals(before) || player.getPersistentData().getBoolean(FLIGHT_TAG)) release(player);
            return;
        }
        if (Boolean.FALSE.equals(before)) entrance(player, false);
        player.fallDistance = 0;
        if (player.tickCount % PRESSURE_PERIOD == 0) press(player.serverLevel(), player);
        fly(player);
    }

    /**
     * Vol : la gravite donne le vol du mode creatif (double saut), et chaque tick en l'air coute du mana. A sec, le
     * joueur retombe en planant (pas de degats de chute) et ne revole qu'une fois un dixieme du mana revenu.
     */
    private static void fly(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        var data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        var abilities = player.getAbilities();
        boolean grounded = GROUNDED.contains(player.getUUID());
        if (grounded && data.mana() >= data.maxMana() * FLIGHT_RESUME) GROUNDED.remove(player.getUUID());
        boolean allowed = !GROUNDED.contains(player.getUUID());
        if (abilities.flying) {
            float cost = BCConfig.GRAVITY_FLIGHT_MANA.get().floatValue() / 20f;
            if (data.mana() < cost) {
                GROUNDED.add(player.getUUID());
                allowed = false;
            } else {
                data.addMana(-cost);
            }
        }
        player.getPersistentData().putBoolean(FLIGHT_TAG, true);
        if (abilities.mayfly != allowed || !allowed && abilities.flying) {
            abilities.mayfly = allowed;
            if (!allowed) abilities.flying = false;
            player.onUpdateAbilities();
        }
    }

    /** La magie quitte le joueur : le vol qu'elle donnait lui est repris. */
    public static void release(ServerPlayer player) {
        GROUNDED.remove(player.getUUID());
        if (!player.getPersistentData().getBoolean(FLIGHT_TAG)) return;
        player.getPersistentData().remove(FLIGHT_TAG);
        if (player.isCreative() || player.isSpectator()) return;
        var abilities = player.getAbilities();
        abilities.mayfly = false;
        abilities.flying = false;
        player.onUpdateAbilities();
    }

    /** Corps de demon : jamais de degats de chute. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (isDevil(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GROUNDED.remove(player.getUUID());
            WORE.remove(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WORE.remove(player);
    }
}
