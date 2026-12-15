package com.blackclover.mod.rpg;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class RpgNpcSpawns {
    /** Sous ce niveau, un mage sans nom vient seul : deux bandits ensemble tuent un debutant. */
    public static final int BEGINNER_LEVEL = 4;
    /** Sous ce niveau, un groupe se limite a deux mages. */
    public static final int NOVICE_LEVEL = 8;
    /** Distance a laquelle un camarade deja present empeche un mage seul d'apparaitre. */
    private static final double SOLO_SPACING = 40;

    private RpgNpcSpawns() {}

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.players().isEmpty()
                || level.getGameTime() % RpgConfig.SPAWN_INTERVAL.get() != 0
                || !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)) return;
        Ledger ledger = ledger(level);
        Map<RpgNpcDefinition, Integer> active = new EnumMap<>(RpgNpcDefinition.class);
        for (RpgNpcEntity npc : level.getEntities(EntityTypeTest.forClass(RpgNpcEntity.class),
                entity -> entity.naturallySpawned() && entity.isAlive())) {
            active.merge(npc.definition(), 1, Integer::sum);
            if (npc.definition().spawn().unique().get()) ledger.seen(npc.definition(), level.getGameTime());
        }
        for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
            if (definition.retired() || definition.eventOnly()) continue;
            if (level.getDifficulty() == Difficulty.PEACEFUL && definition.behavior() == RpgNpcDefinition.Temperament.HOSTILE) continue;
            var rule = definition.spawn();
            // Un adversaire que l'histoire demande ne se perd pas : laisse trop loin, il revient pres de qui le cherche.
            if (rule.unique().get() && level.players().stream().anyMatch(player -> awaits(player, definition))) {
                ledger.releaseLost(definition, level.getGameTime());
            }
            if (active.getOrDefault(definition, 0) >= rule.cap().get() || !ledger.available(definition, level.getGameTime())
                    || !rule.dimensions().get().contains(level.dimension().location().toString())) continue;
            List<ServerPlayer> candidates = level.players().stream().filter(RpgProgression::eligible)
                    .filter(player -> ManaCapability.get(player).map(data -> data.level() >= rule.minimumLevel().get()
                            || StoryLine.named(data.rpg(), data.level(), definition)).orElse(rule.minimumLevel().get() <= 1))
                    .toList();
            if (candidates.isEmpty()) continue;
            ServerPlayer player = candidates.get(level.random.nextInt(candidates.size()));
            int playerLevel = ManaCapability.get(player).map(data -> data.level()).orElse(1);
            double chance = ManaCapability.get(player).map(data -> StoryLine.spawnChance(data.rpg(), definition))
                    .orElse(rule.chance().get());
            if (level.random.nextDouble() >= chance) continue;
            for (int attempt = 0; attempt < 6; attempt++) {
                BlockPos site = nearbySurface(level, player, level.random);
                if (site == null || !biomeAllowed(level, site, rule.biomes().get())) continue;
                if (!definition.nameless()) {
                    if (bossNearby(level, site)) break;
                    if (spawn(level, site, definition, ledger) == null) continue;
                    for (ServerPlayer near : level.players()) {
                        if (near.blockPosition().closerThan(site, 96) && awaits(near, definition)) announce(near, site, definition);
                    }
                    break;
                }
                int size = squadSize(level.random, playerLevel);
                if (size == 1 && accompanied(level, site, definition)) continue;
                List<RpgNpcEntity> squad = spawnSquad(level, site, definition, size, playerLevel, active);
                if (squad.isEmpty()) continue;
                if (level.random.nextDouble() < RpgConfig.SKIRMISH_CHANCE.get()) spawnRivals(level, site, definition, playerLevel, active);
                break;
            }
        }
    }

    /** Un chapitre peut demander deux adversaires nommes : ils viennent l'un apres l'autre, jamais ensemble. */
    public static boolean bossNearby(ServerLevel level, BlockPos site) {
        return !level.getEntitiesOfClass(com.blackclover.mod.entity.NamedMageEntity.class, new AABB(site).inflate(128), RpgNpcEntity::isAlive).isEmpty();
    }

    /** L'histoire de ce joueur demande-t-elle cet adversaire par son nom ? */
    private static boolean awaits(ServerPlayer player, RpgNpcDefinition definition) {
        return RpgProgression.eligible(player) && ManaCapability.get(player)
                .map(data -> StoryLine.named(data.rpg(), data.level(), definition)).orElse(false);
    }

    /** Un adversaire unique peut apparaitre derriere une colline : le joueur apprend sa venue et sa direction. */
    private static void announce(ServerPlayer player, BlockPos site, RpgNpcDefinition definition) {
        var offset = site.getCenter().subtract(player.position());
        Direction side = Direction.getNearest(offset.x, 0, offset.z);
        player.displayClientMessage(Component.translatable("rpg.blackclover.boss_near",
                Component.translatable("entity.blackclover." + definition.id()),
                Component.translatable("rpg.blackclover.direction." + side.getName())).withStyle(ChatFormatting.GOLD), false);
    }

    private static BlockPos nearbySurface(ServerLevel level, ServerPlayer player, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2;
        double radius = 28 + random.nextInt(37);
        BlockPos column = player.blockPosition().offset((int) (radius * Math.cos(angle)), 0, (int) (radius * Math.sin(angle)));
        if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) return null;
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }

    /** Un mage seul pres d'un debutant, puis deux, puis un vrai groupe de deux a quatre. */
    public static int squadSize(RandomSource random, int playerLevel) {
        return playerLevel < BEGINNER_LEVEL ? 1 : playerLevel < NOVICE_LEVEL ? 2 : 2 + random.nextInt(3);
    }

    /** Un mage seul ne l'est plus si un camarade apparu plus tot attend a cote : les solitaires gardent leurs distances. */
    public static boolean accompanied(ServerLevel level, BlockPos site, RpgNpcDefinition definition) {
        return !level.getEntitiesOfClass(RpgNpcEntity.class, new AABB(site).inflate(SOLO_SPACING),
                npc -> npc.isAlive() && npc.definition().nameless() && npc.definition().faction().equals(definition.faction())).isEmpty();
    }

    /**
     * Groupe de mages sans nom : {@code leader} le mene, les autres sont de sa faction et jamais plus grades que lui.
     * Les plafonds de chaque fiche comptent tous les membres ; le biome est a verifier avant l'appel. Liste vide si le lieu ne permet pas au moins deux mages.
     */
    public static List<RpgNpcEntity> spawnSquad(ServerLevel level, BlockPos site, RpgNpcDefinition leader, int size,
                                                int playerLevel, Map<RpgNpcDefinition, Integer> active) {
        List<RpgNpcEntity> squad = new ArrayList<>();
        RpgNpcEntity chief = spawn(level, site, leader, ledger(level));
        if (chief == null) return squad;
        UUID id = UUID.randomUUID();
        chief.joinSquad(id);
        squad.add(chief);
        active.merge(leader, 1, Integer::sum);
        for (int attempt = 0; attempt < 24 && squad.size() < size; attempt++) {
            RpgNpcDefinition recruit = recruit(level, leader, playerLevel, active);
            if (recruit == null) break;
            double angle = level.random.nextDouble() * Math.PI * 2, radius = 1.8 + level.random.nextDouble() * 2.4;
            BlockPos column = site.offset((int) Math.round(Math.cos(angle) * radius), 0, (int) Math.round(Math.sin(angle) * radius));
            // Sol praticable a la hauteur du chef : ni cime au-dessus de lui, ni fond de ravin.
            RpgNpcEntity member = null;
            for (int y = 3; y >= -3 && member == null; y--) member = place(level, column.above(y), recruit);
            if (member == null) continue;
            member.joinSquad(id);
            squad.add(member);
            active.merge(recruit, 1, Integer::sum);
        }
        if (squad.size() > 1 || size < 2) return squad;
        active.merge(leader, -1, Integer::sum);
        chief.discard();
        return new ArrayList<>();
    }

    /** Un camarade au hasard : meme faction, grade egal ou inferieur, plafond et niveau minimal respectes. */
    private static RpgNpcDefinition recruit(ServerLevel level, RpgNpcDefinition leader, int playerLevel, Map<RpgNpcDefinition, Integer> active) {
        List<RpgNpcDefinition> choices = new ArrayList<>();
        for (RpgNpcDefinition other : RpgNpcDefinition.values()) {
            if (!other.nameless() || !other.faction().equals(leader.faction()) || other.rank().power() > leader.rank().power()
                    || other.spawn().minimumLevel().get() > playerLevel || full(other, active)) continue;
            choices.add(other);
        }
        // Un chef a surtout des subordonnes : il ne recrute un egal que faute de moins grade.
        List<RpgNpcDefinition> below = choices.stream().filter(other -> other.rank().power() < leader.rank().power()).toList();
        if (!below.isEmpty()) choices = below;
        return choices.isEmpty() ? null : choices.get(level.random.nextInt(choices.size()));
    }

    /** Un groupe ennemi a portee de vue du premier : le monde se bat sans attendre le joueur. */
    private static void spawnRivals(ServerLevel level, BlockPos site, RpgNpcDefinition first, int playerLevel,
                                    Map<RpgNpcDefinition, Integer> active) {
        List<RpgNpcDefinition> rivals = new ArrayList<>();
        for (RpgNpcDefinition other : RpgNpcDefinition.values()) {
            if (other.nameless() && RpgDiplomacy.between(first, other) == RpgKingdom.Relation.HOSTILE && !full(other, active)
                    && other.spawn().chance().get() > 0 && other.spawn().minimumLevel().get() <= playerLevel
                    && other.spawn().dimensions().get().contains(level.dimension().location().toString())
                    && (level.getDifficulty() != Difficulty.PEACEFUL || other.behavior() != RpgNpcDefinition.Temperament.HOSTILE)) rivals.add(other);
        }
        for (int attempt = 0; attempt < 8 && !rivals.isEmpty(); attempt++) {
            RpgNpcDefinition rival = rivals.get(level.random.nextInt(rivals.size()));
            double angle = level.random.nextDouble() * Math.PI * 2, radius = 13 + level.random.nextInt(6);
            BlockPos column = site.offset((int) (Math.cos(angle) * radius), 0, (int) (Math.sin(angle) * radius));
            if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) continue;
            BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (biomeAllowed(level, spot, rival.spawn().biomes().get())
                    && !spawnSquad(level, spot, rival, squadSize(level.random, playerLevel), playerLevel, active).isEmpty()) return;
        }
    }

    private static boolean full(RpgNpcDefinition definition, Map<RpgNpcDefinition, Integer> active) {
        return active.getOrDefault(definition, 0) >= definition.spawn().cap().get();
    }

    private static RpgNpcEntity spawn(ServerLevel level, BlockPos pos, RpgNpcDefinition definition, Ledger ledger) {
        RpgNpcEntity npc = place(level, pos, definition);
        if (npc != null && definition.spawn().unique().get()) ledger.reserve(definition, npc.getUUID());
        return npc;
    }

    private static RpgNpcEntity place(ServerLevel level, BlockPos pos, RpgNpcDefinition definition) {
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
                || level.hasNearbyAlivePlayer(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 22)) return null;
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(definition.character());
        if (type == null || !(type.create(level) instanceof RpgNpcEntity npc)) return null;
        npc.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, level.random.nextFloat() * 360, 0);
        if (!level.noCollision(npc) || !ForgeEventFactory.checkSpawnPosition(npc, level, MobSpawnType.NATURAL)) return null;
        ForgeEventFactory.onFinalizeSpawn(npc, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null, null);
        return npc.isSpawnCancelled() || !level.addFreshEntity(npc) ? null : npc;
    }

    private static boolean biomeAllowed(ServerLevel level, BlockPos pos, List<? extends String> biomes) {
        var biome = level.getBiome(pos);
        for (String name : biomes) {
            if (name.startsWith("#")) {
                ResourceLocation key = ResourceLocation.tryParse(name.substring(1));
                if (key != null && biome.is(TagKey.create(Registries.BIOME, key))) return true;
            } else if (biome.unwrapKey().map(key -> key.location().toString().equals(name)).orElse(false)) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof RpgNpcEntity npc)
                || !event.loadedFromDisk() || !npc.naturallySpawned() || !npc.definition().spawn().unique().get()) return;
        if (!ledger(level).reserve(npc.definition(), npc.getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRemove(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof RpgNpcEntity npc) || !npc.naturallySpawned()
                || npc.getRemovalReason() == null || !npc.getRemovalReason().shouldDestroy()) return;
        var def = npc.definition();
        if (def.spawn().unique().get() || npc.getRemovalReason() == Entity.RemovalReason.KILLED) {
            ledger(level).removed(def, npc.getUUID(), level.getGameTime() + def.spawn().respawnDelay().get());
        }
    }

    private static Ledger ledger(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Ledger::load, Ledger::new, "blackclover_npc_spawns");
    }

    public static final class Ledger extends SavedData {
        private final Map<RpgNpcDefinition, UUID> residents = new EnumMap<>(RpgNpcDefinition.class);
        private final Map<RpgNpcDefinition, Long> nextSpawn = new EnumMap<>(RpgNpcDefinition.class);
        private final Map<RpgNpcDefinition, Long> lastSeen = new EnumMap<>(RpgNpcDefinition.class);
        /** Un personnage unique qu'aucun joueur n'approche pendant dix minutes est considere comme parti. */
        public static final long LOST_AFTER = 12_000;

        public void seen(RpgNpcDefinition definition, long now) {
            lastSeen.put(definition, now);
            setDirty();
        }

        /** Libere la place d'un personnage reste dans une region dechargee ; s'il la rouvre, {@code onJoin} l'ecarte. */
        public boolean releaseLost(RpgNpcDefinition definition, long now) {
            if (!residents.containsKey(definition)) return false;
            Long seen = lastSeen.putIfAbsent(definition, now);
            if (seen == null || now - seen < LOST_AFTER) return false;
            residents.remove(definition);
            lastSeen.remove(definition);
            setDirty();
            return true;
        }

        public boolean available(RpgNpcDefinition definition, long now) {
            return (!definition.spawn().unique().get() || !residents.containsKey(definition))
                    && now >= nextSpawn.getOrDefault(definition, 0L);
        }

        public boolean reserve(RpgNpcDefinition definition, UUID id) {
            UUID previous = residents.putIfAbsent(definition, id);
            if (previous == null) {
                lastSeen.remove(definition);
                setDirty();
            }
            return previous == null || previous.equals(id);
        }

        public void removed(RpgNpcDefinition definition, UUID id, long next) {
            if (definition.spawn().unique().get() && !residents.remove(definition, id)) return;
            nextSpawn.put(definition, next);
            setDirty();
        }

        public static Ledger load(CompoundTag tag) {
            Ledger ledger = new Ledger();
            for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
                CompoundTag entry = tag.getCompound(definition.id());
                if (entry.hasUUID("Resident")) ledger.residents.put(definition, entry.getUUID("Resident"));
                ledger.nextSpawn.put(definition, Math.max(0, entry.getLong("NextSpawn")));
                if (entry.contains("LastSeen")) ledger.lastSeen.put(definition, entry.getLong("LastSeen"));
            }
            return ledger;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
                CompoundTag entry = new CompoundTag();
                UUID id = residents.get(definition);
                if (id != null) entry.putUUID("Resident", id);
                entry.putLong("NextSpawn", nextSpawn.getOrDefault(definition, 0L));
                if (lastSeen.containsKey(definition)) entry.putLong("LastSeen", lastSeen.get(definition));
                tag.put(definition.id(), entry);
            }
            return tag;
        }
    }
}
