package com.blackclover.mod.rpg;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class RpgNpcSpawns {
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
        }
        for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
            if (definition.retired()) continue;
            if (level.getDifficulty() == Difficulty.PEACEFUL && definition.behavior() == RpgNpcDefinition.Temperament.HOSTILE) continue;
            var rule = definition.spawn();
            if (active.getOrDefault(definition, 0) >= rule.cap().get() || !ledger.available(definition, level.getGameTime())
                    || !rule.dimensions().get().contains(level.dimension().location().toString())) continue;
            List<ServerPlayer> candidates = level.players().stream().filter(RpgProgression::eligible)
                    .filter(player -> ManaCapability.get(player).map(data -> data.level() >= rule.minimumLevel().get()
                            || StoryLine.named(data.rpg(), definition)).orElse(rule.minimumLevel().get() <= 1))
                    .toList();
            if (candidates.isEmpty()) continue;
            ServerPlayer player = candidates.get(level.random.nextInt(candidates.size()));
            double chance = ManaCapability.get(player).map(data -> StoryLine.spawnChance(data.rpg(), definition))
                    .orElse(rule.chance().get());
            if (level.random.nextDouble() >= chance) continue;
            for (int attempt = 0; attempt < 6; attempt++) {
                BlockPos site = nearbySurface(level, player, level.random);
                if (site != null && spawn(level, site, definition, ledger)) break;
            }
        }
    }

    private static BlockPos nearbySurface(ServerLevel level, ServerPlayer player, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2;
        double radius = 28 + random.nextInt(37);
        BlockPos column = player.blockPosition().offset((int) (radius * Math.cos(angle)), 0, (int) (radius * Math.sin(angle)));
        if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) return null;
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }

    private static boolean spawn(ServerLevel level, BlockPos pos, RpgNpcDefinition definition, Ledger ledger) {
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
                || level.hasNearbyAlivePlayer(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 22)
                || !biomeAllowed(level, pos, definition.spawn().biomes().get())) return false;
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(definition.character());
        if (type == null || !(type.create(level) instanceof RpgNpcEntity npc)) return false;
        npc.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, level.random.nextFloat() * 360, 0);
        if (!level.noCollision(npc) || !ForgeEventFactory.checkSpawnPosition(npc, level, MobSpawnType.NATURAL)) return false;
        ForgeEventFactory.onFinalizeSpawn(npc, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null, null);
        if (npc.isSpawnCancelled() || !level.addFreshEntity(npc)) return false;
        if (definition.spawn().unique().get()) ledger.reserve(definition, npc.getUUID());
        return true;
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

        public boolean available(RpgNpcDefinition definition, long now) {
            return (!definition.spawn().unique().get() || !residents.containsKey(definition))
                    && now >= nextSpawn.getOrDefault(definition, 0L);
        }

        public boolean reserve(RpgNpcDefinition definition, UUID id) {
            UUID previous = residents.putIfAbsent(definition, id);
            if (previous == null) setDirty();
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
                tag.put(definition.id(), entry);
            }
            return tag;
        }
    }
}
