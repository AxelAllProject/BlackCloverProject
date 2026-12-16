package com.blackclover.mod.rpg;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.UndeadEntity;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Attaque de la capitale, fin du chapitre 4 des chevaliers (docs/gameplay/ATTAQUE_CAPITALE.md). Une fois Catherine,
 * Valtos et Sally vaincus, une vague de morts-vivants marche sur le joueur, puis Rades vient lui-meme. Chaque joueur a
 * son attaque, enregistree dans le monde : la deconnexion, la mort ou un changement de dimension retirent ses
 * morts-vivants, et l'attaque reprend la ou elle en etait quelques secondes apres son retour.
 *
 * <p>Couts tenus bas : jamais plus de {@code aliveCap} morts a la fois, apparus par petits groupes ; tout est
 * re-evalue une fois par seconde.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CapitalAttack {
    public enum Phase { WAVE, RADES }

    /** Reglages, dans {@code [rpg.story.capitalAttack]}. */
    public record Rules(int waveSize, int aliveCap, int batch, int batchTicks, int distance, int resumeTicks) {
        static Rules current() {
            return new Rules(WAVE_SIZE.get(), ALIVE_CAP.get(), BATCH.get(), BATCH_TICKS.get(), DISTANCE.get(), RESUME_TICKS.get());
        }
    }

    private static ForgeConfigSpec.IntValue WAVE_SIZE, ALIVE_CAP, BATCH, BATCH_TICKS, DISTANCE, RESUME_TICKS;
    /** Un mort ou Rades plus loin que ca de son joueur s'est perdu : il disparait, un autre viendra. */
    private static final double STRAY = 128;
    /** Joueurs pilotes par un GameTest : un FakePlayer n'est pas dans la liste des joueurs du serveur. */
    private static final Map<UUID, ServerPlayer> DRIVEN = new HashMap<>();

    private CapitalAttack() {}

    static void define(ForgeConfigSpec.Builder builder) {
        builder.comment("Attaque de la capitale : vague de morts-vivants puis Rades, a la fin du chapitre 4").push("capitalAttack");
        WAVE_SIZE = builder.comment("Morts-vivants a abattre avant que Rades vienne").defineInRange("waveSize", 24, 1, 200);
        ALIVE_CAP = builder.comment("Morts-vivants debout a la fois, au plus, pour un joueur").defineInRange("aliveCap", 10, 1, 40);
        BATCH = builder.comment("Morts-vivants qui apparaissent ensemble").defineInRange("batch", 3, 1, 10);
        BATCH_TICKS = builder.comment("Ticks entre deux groupes").defineInRange("batchTicks", 40, 10, 1200);
        DISTANCE = builder.comment("Distance d'apparition, en blocs").defineInRange("distance", 30, 12, 64);
        RESUME_TICKS = builder.comment("Delai avant la reprise apres une deconnexion, une mort ou un voyage").defineInRange("resumeTicks", 200, 20, 6000);
        builder.pop();
    }

    // ---------------------------------------------------------------- etat par joueur

    /** Avancee de l'attaque d'un joueur. {@code session} change a chaque reprise : les morts d'avant ne comptent plus. */
    public static final class State {
        Phase phase = Phase.WAVE;
        int killed, session;
        float bearing;
        long nextSpawn, resumeAt;
        boolean away;
        @Nullable UUID rades;

        public Phase phase() { return phase; }
        public int killed() { return killed; }
        public int session() { return session; }
        public boolean away() { return away; }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Phase", phase.name());
            tag.putInt("Killed", killed);
            tag.putInt("Session", session);
            tag.putFloat("Bearing", bearing);
            tag.putBoolean("Away", away);
            if (rades != null) tag.putUUID("Rades", rades);
            return tag;
        }

        static State load(CompoundTag tag) {
            State state = new State();
            try {
                state.phase = Phase.valueOf(tag.getString("Phase"));
            } catch (IllegalArgumentException unknown) {
                state.phase = Phase.WAVE;
            }
            state.killed = Math.max(0, tag.getInt("Killed"));
            state.session = tag.getInt("Session");
            state.bearing = tag.getFloat("Bearing");
            // Au chargement du monde, personne n'est encore la : l'attaque reprendra a son arrivee.
            state.away = true;
            state.rades = tag.hasUUID("Rades") ? tag.getUUID("Rades") : null;
            return state;
        }
    }

    /** Attaques en cours, rangees dans la sauvegarde de l'Overworld. */
    public static final class Attacks extends SavedData {
        private final Map<UUID, State> states = new HashMap<>();

        @Nullable public State get(UUID player) { return states.get(player); }

        State begin(UUID player, float bearing) {
            State state = new State();
            state.bearing = bearing;
            states.put(player, state);
            setDirty();
            return state;
        }

        void end(UUID player) {
            if (states.remove(player) != null) setDirty();
        }

        public static Attacks load(CompoundTag tag) {
            Attacks attacks = new Attacks();
            for (Tag entry : tag.getList("Attacks", Tag.TAG_COMPOUND)) {
                CompoundTag compound = (CompoundTag) entry;
                if (compound.hasUUID("Player")) attacks.states.put(compound.getUUID("Player"), State.load(compound));
            }
            return attacks;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            states.forEach((player, state) -> {
                CompoundTag entry = state.save();
                entry.putUUID("Player", player);
                list.add(entry);
            });
            tag.put("Attacks", list);
            return tag;
        }
    }

    public static Attacks attacks(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Attacks::load, Attacks::new, "blackclover_capital_attack");
    }

    // ---------------------------------------------------------------- conditions

    /** Le joueur a vaincu les trois mages du chapitre 4 et attend Rades. */
    public static boolean due(ServerPlayer player) {
        return ManaCapability.get(player).map(data -> {
            RpgProfile profile = data.rpg();
            return StoryLine.current(profile) == StoryChapter.CAPITAL_ATTACK
                    && profile.rewarded(StoryQuest.CAPITAL_CATHERINE.rewardId())
                    && profile.rewarded(StoryQuest.CAPITAL_VALTOS.rewardId())
                    && profile.rewarded(StoryQuest.CAPITAL_SALLY.rewardId())
                    && !profile.rewarded(StoryQuest.CAPITAL_RADES.rewardId())
                    && data.level() >= StoryQuest.CAPITAL_RADES.objective().fromLevel();
        }).orElse(false);
    }

    /** Le joueur est la pour se battre : vivant, en survie, dans l'Overworld, hors du mode paisible. */
    static boolean present(ServerPlayer player) {
        return player.isAlive() && RpgProgression.eligible(player) && player.level().dimension() == Level.OVERWORLD
                && player.level().getDifficulty() != Difficulty.PEACEFUL;
    }

    // ---------------------------------------------------------------- deroulement

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % 20 != 0) return;
        Attacks attacks = attacks(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) tick(player, attacks, Rules.current(), now);
    }

    /** Une seconde d'attaque pour ce joueur : debut, vague, Rades, fin. Appele aussi par les GameTests. */
    public static void tick(ServerPlayer player, Attacks attacks, Rules rules, long now) {
        State state = attacks.get(player.getUUID());
        if (state == null) {
            if (present(player) && due(player) && !RpgNpcSpawns.bossNearby(player.serverLevel(), player.blockPosition())) {
                start(player, attacks, now);
            }
            return;
        }
        if (!due(player)) {
            // Rades est tombe, ou le chapitre a change : les morts encore debout retombent.
            clear(player.server, player.getUUID());
            attacks.end(player.getUUID());
            if (ManaCapability.get(player).map(data -> data.rpg().rewarded(StoryQuest.CAPITAL_RADES.rewardId())).orElse(false)) {
                player.displayClientMessage(Component.translatable("rpg.blackclover.capital.done").withStyle(ChatFormatting.GOLD), false);
            }
            return;
        }
        if (!present(player)) {
            leave(player.server, player.getUUID(), state, attacks);
            return;
        }
        if (state.away) {
            // Retour : on repart d'un lieu neuf, apres un temps pour souffler.
            state.away = false;
            state.session++;
            state.resumeAt = now + rules.resumeTicks();
            state.nextSpawn = state.resumeAt;
            attacks.setDirty();
            player.displayClientMessage(Component.translatable("rpg.blackclover.capital.resume", rules.resumeTicks() / 20)
                    .withStyle(ChatFormatting.GOLD), false);
            return;
        }
        if (now < state.resumeAt) return;
        ServerLevel level = player.serverLevel();
        if (state.phase == Phase.WAVE) {
            int alive = owned(level, player.getUUID(), state.session, UndeadEntity.class).size();
            int missing = rules.waveSize() - state.killed - alive;
            if (state.killed >= rules.waveSize()) {
                state.phase = Phase.RADES;
                state.nextSpawn = now + 60;
                attacks.setDirty();
                player.displayClientMessage(Component.translatable("rpg.blackclover.capital.silence").withStyle(ChatFormatting.DARK_AQUA), false);
                return;
            }
            if (now < state.nextSpawn || missing <= 0 || alive >= rules.aliveCap()) return;
            int count = Math.min(rules.batch(), Math.min(missing, rules.aliveCap() - alive));
            spawnBatch(level, player, state, rules, count);
            state.nextSpawn = now + rules.batchTicks();
            return;
        }
        // Rades : il revient a pleine sante s'il a disparu (joueur parti, perdu de vue).
        if (now < state.nextSpawn) return;
        if (state.rades != null && level.getEntity(state.rades) instanceof RpgNpcEntity rades && rades.isAlive()) return;
        RpgNpcEntity rades = spawnAt(level, player, state, ModEntities.RADES.get(), rules.distance() * .7, 0);
        if (rades == null) {
            state.nextSpawn = now + 20;
            return;
        }
        state.rades = rades.getUUID();
        attacks.setDirty();
        announce(player, rades, "rpg.blackclover.capital.rades");
    }

    static void start(ServerPlayer player, Attacks attacks, long now) {
        State state = attacks.begin(player.getUUID(), player.getRandom().nextFloat() * 360);
        state.nextSpawn = now + 40;
        Vec3 heading = Vec3.directionFromRotation(0, state.bearing);
        Direction side = Direction.getNearest(heading.x, 0, heading.z);
        player.displayClientMessage(Component.translatable("rpg.blackclover.capital.start",
                Component.translatable("rpg.blackclover.direction." + side.getName())).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.5f, .8f);
    }

    /** Commande : lance l'attaque d'un joueur qui l'attend, ou arrete la sienne. Faux s'il n'y a rien a faire. */
    public static boolean command(ServerPlayer player, boolean start) {
        Attacks attacks = attacks(player.server);
        if (!start) {
            if (attacks.get(player.getUUID()) == null) return false;
            clear(player.server, player.getUUID());
            attacks.end(player.getUUID());
            return true;
        }
        if (attacks.get(player.getUUID()) != null || !due(player) || !present(player)) return false;
        start(player, attacks, player.server.overworld().getGameTime());
        return true;
    }

    /** Le joueur s'en va (deconnexion, mort, autre dimension) : ses morts et Rades disparaissent, l'avancee reste. */
    static void leave(MinecraftServer server, UUID player, State state, Attacks attacks) {
        if (state.away) return;
        state.away = true;
        clear(server, player);
        attacks.setDirty();
    }

    /** Retire de tous les mondes les PNJ amenes par l'attaque de ce joueur. */
    static void clear(MinecraftServer server, UUID player) {
        for (ServerLevel level : server.getAllLevels()) {
            for (RpgNpcEntity npc : level.getEntities(EntityTypeTest.forClass(RpgNpcEntity.class), npc -> player.equals(npc.eventOwner()))) {
                npc.discard();
            }
        }
    }

    private static void spawnBatch(ServerLevel level, ServerPlayer player, State state, Rules rules, int count) {
        for (int i = 0; i < count; i++) {
            if (spawnAt(level, player, state, ModEntities.UNDEAD.get(), rules.distance(), (i - (count - 1) / 2f) * 9) == null) return;
        }
    }

    /** Un PNJ de l'attaque, au sol, a {@code distance} blocs du joueur dans la direction de l'attaque (decalee de {@code spread} degres). */
    @Nullable
    private static <T extends RpgNpcEntity> T spawnAt(ServerLevel level, ServerPlayer player, State state, EntityType<T> type,
                                                      double distance, float spread) {
        for (int attempt = 0; attempt < 8; attempt++) {
            float angle = state.bearing + spread + (attempt == 0 ? 0 : (level.random.nextFloat() - .5f) * 50);
            double reach = distance + (attempt == 0 ? 0 : level.random.nextInt(9) - 4);
            Vec3 heading = Vec3.directionFromRotation(0, angle);
            BlockPos column = BlockPos.containing(player.getX() + heading.x * reach, player.getY(), player.getZ() + heading.z * reach);
            if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) continue;
            BlockPos feet = ground(level, column);
            if (feet == null || !level.getWorldBorder().isWithinBounds(feet)) continue;
            T npc = type.create(level);
            if (npc == null) return null;
            npc.moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, angle + 180, 0);
            if (!level.noCollision(npc)) continue;
            npc.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.EVENT, null, null);
            npc.joinEvent(player.getUUID());
            npc.getPersistentData().putInt(SESSION, state.session);
            if (!level.addFreshEntity(npc)) return null;
            npc.provokedBy(player);
            return npc;
        }
        return null;
    }

    /** Sol libre le plus proche de la hauteur du joueur dans cette colonne : la surface, ou le fond de sa grotte. */
    @Nullable
    private static BlockPos ground(ServerLevel level, BlockPos column) {
        for (int step = 0; step <= 2 * REACH_Y; step++) {
            BlockPos feet = column.above(step % 2 == 0 ? step / 2 : -(step + 1) / 2);
            if (level.isOutsideBuildHeight(feet)) continue;
            if (level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                    && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty()) return feet;
        }
        return null;
    }

    /** Ecart de hauteur cherche autour du joueur pour poser un mort. */
    private static final int REACH_Y = 12;

    private static void announce(ServerPlayer player, RpgNpcEntity npc, String key) {
        var offset = npc.position().subtract(player.position());
        Direction side = Direction.getNearest(offset.x, 0, offset.z);
        player.displayClientMessage(Component.translatable(key, Component.translatable("rpg.blackclover.direction." + side.getName()))
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.2f, .6f);
    }

    private static final String SESSION = "BlackCloverEventSession";

    /** PNJ de cette classe amenes par l'attaque en cours de ce joueur. */
    public static <T extends RpgNpcEntity> List<T> owned(ServerLevel level, UUID player, int session, Class<T> type) {
        List<T> found = new java.util.ArrayList<>();
        level.getEntities(EntityTypeTest.forClass(type), npc -> npc.isAlive() && player.equals(npc.eventOwner())
                && npc.getPersistentData().getInt(SESSION) == session && !(npc instanceof UndeadEntity corpse && corpse.number() > 0), found);
        return found;
    }

    /**
     * Ce PNJ d'evenement a-t-il encore sa place ? Non si son joueur est absent, ailleurs ou trop loin, si l'attaque est
     * finie, ou s'il vient d'une session d'avant (rechargé avec son tronçon apres une deconnexion).
     */
    public static boolean keeps(RpgNpcEntity npc) {
        UUID owner = npc.eventOwner();
        MinecraftServer server = npc.getServer();
        if (owner == null || server == null) return true;
        ServerPlayer player = owner(npc);
        State state = attacks(server).get(owner);
        if (player == null || state == null || state.away || player.level() != npc.level() || !player.isAlive()
                || npc.distanceToSqr(player) > STRAY * STRAY) return false;
        // Les morts numerotes suivent leur maitre ; les autres doivent etre de la session en cours.
        if (npc instanceof UndeadEntity corpse && corpse.number() > 0) return true;
        return npc.getPersistentData().getInt(SESSION) == state.session;
    }

    /** Joueur que vise l'attaque qui a amene ce PNJ ; null hors evenement ou s'il n'est pas la. */
    @Nullable
    public static ServerPlayer owner(RpgNpcEntity npc) {
        UUID owner = npc.eventOwner();
        MinecraftServer server = npc.getServer();
        if (owner == null || server == null) return null;
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        return player != null ? player : DRIVEN.get(owner);
    }

    /** Un GameTest pilote ce joueur hors de la liste du serveur ; null pour l'oublier. */
    public static void drive(UUID id, @Nullable ServerPlayer player) {
        if (player == null) DRIVEN.remove(id);
        else DRIVEN.put(id, player);
    }

    // ---------------------------------------------------------------- evenements Forge

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        if (event.getEntity() instanceof UndeadEntity undead && undead.number() == 0 && undead.eventOwner() != null) {
            Attacks attacks = attacks(level.getServer());
            State state = attacks.get(undead.eventOwner());
            if (state != null && state.phase == Phase.WAVE && undead.getPersistentData().getInt(SESSION) == state.session) {
                state.killed++;
                attacks.setDirty();
            }
        } else if (event.getEntity() instanceof ServerPlayer player) {
            State state = attacks(level.getServer()).get(player.getUUID());
            if (state != null) leave(level.getServer(), player.getUUID(), state, attacks(level.getServer()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Attacks attacks = attacks(player.server);
        State state = attacks.get(player.getUUID());
        if (state != null) leave(player.server, player.getUUID(), state, attacks);
    }

    @SubscribeEvent
    public static void onTravel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Attacks attacks = attacks(player.server);
        State state = attacks.get(player.getUUID());
        if (state != null) leave(player.server, player.getUUID(), state, attacks);
    }
}
