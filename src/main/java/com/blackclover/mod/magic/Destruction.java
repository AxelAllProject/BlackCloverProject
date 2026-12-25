package com.blackclover.mod.magic;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.BlockHistory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Destruction partagee par la Magie du Temps et la Magie de Lumiere.
 *
 * <p>Un cratere n'est pas pose d'un coup : il est mis en file et creuse par couronnes concentriques
 * sur plusieurs ticks, sous un budget de blocs par tick. L'impact s'ouvre donc en vagues (plus
 * spectaculaire) et le serveur ne retire jamais des milliers de blocs dans le meme tick.</p>
 *
 * <p>Aucun bloc ne lache de loot et chaque retrait est enregistre dans {@link BlockHistory} : Chrono
 * Anastasis peut encore tout restaurer.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class Destruction {
    /** Avancee du rayon creuse par tick et par cratere, en blocs. */
    private static final double RADIUS_PER_TICK = 2.0;
    private static final int MAX_JOBS_PER_LEVEL = 48;
    private static final Map<ServerLevel, List<Job>> JOBS = new HashMap<>();
    /** Petits crateres en file (pluie de fleches) : creuses d'un coup, sous le meme budget que les grands. */
    private static final int MAX_PITS_PER_LEVEL = 16_000;
    private static final Map<ServerLevel, java.util.ArrayDeque<Pit>> PITS = new HashMap<>();

    private record Pit(UUID caster, BlockPos origin, double radius, double depth, double resistance, int floor) {}

    /**
     * Sol d'origine d'une zone deja marquee par des crateres de combat, par cellule de 4 x 4 colonnes :
     * {@code ground} est la surface avant le premier impact, {@code bottom} le fond le plus bas qu'un seul
     * cratere y a le droit d'atteindre. Les impacts repetes au meme endroit elargissent la zone au lieu de
     * l'enfoncer : un combat ne s'enterre plus coup apres coup.
     */
    private record Scar(int ground, int bottom, long until) {}

    private static final Map<ServerLevel, Map<Long, Scar>> SCARS = new HashMap<>();
    /** Duree de vie d'une cicatrice sans nouvel impact : dix minutes. */
    private static final long SCAR_TICKS = 12_000;
    private static final int MAX_SCARS_PER_LEVEL = 20_000;
    /** Aucun plancher : chantiers d'ultime, fleches de la pluie, coupes. */
    private static final int NO_FLOOR = Integer.MIN_VALUE;

    /**
     * Sol d'origine de chaque zone de 4 x 4 colonnes deja touchee par une destruction, par monde : aucune
     * destruction ne descend plus de {@code combatDepthLimit} blocs dessous, meme apres un ultime ou une
     * suite de crateres (le combat s'etend au lieu de s'enfoncer). Oublie apres {@link #SCAR_TICKS} sans impact.
     */
    private record Ground(int y, long until) {}
    private static final Map<ServerLevel, Map<Long, Ground>> GROUNDS = new HashMap<>();

    /** Plans verticaux en file (coupe dimensionnelle) : une colonne de blocs par entree, sous le meme budget. */
    private static final int MAX_COLUMNS_PER_LEVEL = 60_000;
    private static final Map<ServerLevel, java.util.ArrayDeque<Column>> COLUMNS = new HashMap<>();

    /** Colonne a vider, du sol - below au sol + above ; le sol est lu au moment de la vider. */
    private record Column(UUID caster, int x, int z, int fallback, int below, int above, double resistance) {}

    private Destruction() {}

    /**
     * Vide les cratères en attente d'un monde. Reserve aux GameTests : sans cela, les chantiers d'un lot
     * saturent la file de {@link #MAX_JOBS_PER_LEVEL} et un autre lot ne creuse plus rien. Sans effet en jeu.
     */
    public static void clearJobs(ServerLevel level) {
        JOBS.remove(level);
        COLUMNS.remove(level);
        SCARS.remove(level);
        GROUNDS.remove(level);
    }

    private static final class Job {
        final UUID caster;
        final BlockPos origin;
        final double radius;
        final double depth;
        final double resistance;
        /** Avancee du rayon par tick ; un impact d'ultime s'ouvre bien plus vite qu'un cratere ordinaire. */
        final double speed;
        /** Retrait sans mise a jour des voisins, et budget propre : l'ultime ne fait pas la queue. */
        final boolean burst;
        /** Hauteur du dome rase au-dessus du point d'impact, au centre, en blocs (1 : la couche juste au-dessus). */
        final double height;
        /** Altitude absolue sous laquelle ce cratere ne creuse plus ({@link #NO_FLOOR} : aucune limite). */
        final int floor;
        double carved;
        /** L'anneau courant a ete interrompu faute de temps : il sera repris au tick suivant. */
        boolean interrupted;

        Job(UUID caster, BlockPos origin, double radius, double depth, double resistance) {
            this(caster, origin, radius, depth, resistance, RADIUS_PER_TICK, false, 1, NO_FLOOR);
        }

        Job(UUID caster, BlockPos origin, double radius, double depth, double resistance, double speed, boolean burst) {
            this(caster, origin, radius, depth, resistance, speed, burst, 1, NO_FLOOR);
        }

        Job(UUID caster, BlockPos origin, double radius, double depth, double resistance, double speed, boolean burst,
            double height, int floor) {
            this.caster = caster;
            this.origin = origin;
            this.radius = radius;
            this.depth = depth;
            this.resistance = resistance;
            this.speed = speed;
            this.burst = burst;
            this.height = height;
            this.floor = floor;
        }

        /** Couches rasees au-dessus du centre pour une colonne a {@code edge} (0 au centre, 1 au bord). */
        int above(double edge) {
            return Math.max(1, (int) Math.round(height * Math.sqrt(Math.max(0, 1 - edge * edge))));
        }
    }

    /**
     * Temps deja consomme par la destruction dans le tick courant, par monde : {tick, nanosecondes}.
     * Les crateres d'ultime et de projectiles sont limites en temps, pas en blocs : ils creusent
     * autant que le tick le permet sans retarder le serveur, et reprennent au tick suivant.
     */
    private static final Map<ServerLevel, long[]> CLOCK = new HashMap<>();

    /**
     * Retire un bloc isole (arrache par un sort, ligne de coupe) avec les memes regles que les cratères :
     * resistance, bcSpellDestruction, permissions, BlockEvent. Renvoie true si le bloc a ete retire ; il est
     * alors enregistre dans BlockHistory pour une restauration. Aucun loot.
     */
    public static boolean removeBlock(ServerLevel level, LivingEntity caster, BlockPos pos, double resistance) {
        if (!allowed(level, caster)) return false;
        BlockState state = level.getBlockState(pos);
        if (!canRemove(level, caster, pos, state, resistance)) return false;
        if (!level.removeBlock(pos, false)) return false;
        BlockHistory.recordDestroyed(level, pos, state);
        return true;
    }

    /** La destruction est-elle autorisee ici, pour ce lanceur ? */
    public static boolean allowed(ServerLevel level, LivingEntity caster) {
        return BCGameRules.destructionAllowed(level)
                && (!(caster instanceof RpgNpcEntity) || BCConfig.NPC_DESTRUCTION.get());
    }

    /** Cratere en vagues decrit par la config d'une attaque (rayon, profondeur, resistance). */
    public static void crater(ServerLevel level, LivingEntity caster, BCConfig.Impact config, BlockPos center, double scale) {
        if (!config.destroysBlocks().get()) return;
        double factor = BCConfig.DESTRUCTION_SCALE.get() * Math.max(0, scale);
        crater(level, caster, center, config.craterRadius().get() * factor,
                config.craterDepth().get() * factor, config.blockResistance().get());
    }

    /**
     * Cratere en vagues : rayon et profondeur en blocs, resistance maximale des blocs au centre.
     *
     * <p>Le cratere de combat est plus horizontal que vertical : il ne garde qu'une part de sa profondeur
     * ({@code craterDepthFactor}) et rase en echange un dome au-dessus de l'impact ({@code craterHeightFactor}),
     * qui tranche collines, arbres et murs autour du combat. Les impacts repetes au meme endroit ne descendent
     * pas plus bas qu'un seul cratere ({@code limitCraterStacking}).</p>
     */
    public static void crater(ServerLevel level, LivingEntity caster, BlockPos center,
                              double radius, double depth, double resistance) {
        if (!allowed(level, caster) || radius < 1 || depth < 1 || caster == null) return;
        List<Job> jobs = JOBS.computeIfAbsent(level, ignored -> new ArrayList<>());
        if (jobs.size() >= MAX_JOBS_PER_LEVEL) return;
        double shaped = Math.max(1, depth * BCConfig.CRATER_DEPTH_FACTOR.get());
        double height = Math.max(1, radius * BCConfig.CRATER_HEIGHT_FACTOR.get());
        jobs.add(new Job(caster.getUUID(), center, radius, shaped, resistance, RADIUS_PER_TICK, false,
                height, floor(level, center, radius, shaped)));
    }

    /**
     * Cratere de pression (gravite de Lucifero) : large et peu profond, avec un dome rase de {@code height} blocs au
     * centre. Meme forme et meme regle d'empilement que {@link #crater} (la zone s'elargit au lieu de s'enfoncer),
     * mais creuse dans le budget en temps des crateres d'ultime, sans mise a jour des voisins : un champ de gravite
     * peut en ouvrir beaucoup sans retarder le serveur. Renvoie false si la file est pleine ou la destruction interdite.
     */
    public static boolean press(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth,
                                double height, double resistance) {
        if (!allowed(level, caster) || radius < 1 || depth < 1 || caster == null) return false;
        List<Job> jobs = JOBS.computeIfAbsent(level, ignored -> new ArrayList<>());
        if (jobs.size() >= MAX_JOBS_PER_LEVEL) return false;
        jobs.add(new Job(caster.getUUID(), center, radius, depth, resistance, RADIUS_PER_TICK * 2, true,
                Math.max(1, height), floor(level, center, radius, depth)));
        return true;
    }

    /** Crateres en file dans ce monde (GameTests). */
    public static int pendingCraters(ServerLevel level) {
        List<Job> jobs = JOBS.get(level);
        return jobs == null ? 0 : jobs.size();
    }

    /**
     * Petit cratere de combat instantane (lames et coups de lumiere) : comme {@link #pitNow}, mais sans
     * descendre sous le fond deja atteint par les impacts precedents au meme endroit.
     */
    public static void combatPit(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth,
                                 double resistance) {
        if (!allowed(level, caster) || radius < .5 || depth < .5 || caster == null) return;
        pitNow(level, caster, center, radius, depth, resistance, floor(level, center, radius, depth));
    }

    /**
     * Plancher d'un cratere de combat : la surface d'origine de la zone moins la profondeur du plus profond
     * cratere deja ouvert ici. Le premier impact n'est pas limite ; les suivants elargissent la zone.
     */
    private static int floor(ServerLevel level, BlockPos center, double radius, double depth) {
        if (!BCConfig.CRATER_STACKING_LIMIT.get()) return NO_FLOOR;
        Map<Long, Scar> scars = SCARS.computeIfAbsent(level, ignored -> new HashMap<>());
        long now = level.getGameTime();
        if (scars.size() >= MAX_SCARS_PER_LEVEL) scars.values().removeIf(scar -> scar.until() < now);
        int reach = (int) Math.ceil(depth);
        int cells = (int) Math.ceil(radius) >> 2;
        int cx = center.getX() >> 2;
        int cz = center.getZ() >> 2;
        int bottom = NO_FLOOR;
        for (int dx = -cells; dx <= cells; dx++) {
            for (int dz = -cells; dz <= cells; dz++) {
                if (dx * dx + dz * dz > (cells + .5) * (cells + .5)) continue;
                long key = BlockPos.asLong(cx + dx, 0, cz + dz);
                Scar scar = scars.get(key);
                boolean origin = dx == 0 && dz == 0;
                if (scar == null || scar.until() < now) {
                    int ground = surface(level, origin ? center
                            : new BlockPos(((cx + dx) << 2) + 2, center.getY(), ((cz + dz) << 2) + 2), radius);
                    scar = new Scar(ground, ground - reach, now + SCAR_TICKS);
                } else {
                    scar = new Scar(scar.ground(), Math.min(scar.bottom(), scar.ground() - reach), now + SCAR_TICKS);
                }
                if (scars.size() < MAX_SCARS_PER_LEVEL || scars.containsKey(key)) scars.put(key, scar);
                if (origin) bottom = scar.bottom();
            }
        }
        return bottom;
    }

    /**
     * Surface d'une colonne au moment de l'impact. Sous un plafond (grotte, toit) ou au-dessus d'un vide,
     * la surface vue du ciel ne veut rien dire : on garde alors l'altitude de l'impact.
     */
    private static int surface(ServerLevel level, BlockPos at, double radius) {
        if (!level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) return at.getY();
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                at.getX(), at.getZ()) - 1;
        if (top <= level.getMinBuildHeight() || top > at.getY() + radius + 2 || top < at.getY() - radius - 8) {
            return at.getY();
        }
        return top;
    }

    /**
     * Cratere d'ultime : il s'ouvre en quelques ticks (rayon par tick `speed`), avec son propre budget
     * et sans mise a jour des voisins, au lieu d'attendre derriere les crateres ordinaires.
     */
    public static void burst(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth,
                             double resistance, double speed) {
        if (!allowed(level, caster) || radius < 1 || depth < 1 || caster == null) return;
        JOBS.computeIfAbsent(level, ignored -> new ArrayList<>())
                .add(0, new Job(caster.getUUID(), center, radius, depth, resistance, speed, true));
    }

    /**
     * Petit cratere de projectile, creuse dans le tick meme de l'impact tant que le budget instantane
     * du tick le permet, mis en file au-dela. Enregistre dans {@link BlockHistory} comme les autres.
     */
    public static void pitNow(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth, double resistance) {
        if (!allowed(level, caster) || radius < .5 || depth < .5 || caster == null) return;
        pitNow(level, caster, center, radius, depth, resistance, NO_FLOOR);
    }

    private static void pitNow(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth,
                               double resistance, int floor) {
        // File d'attente non vide : on respecte l'ordre, le cratere attend son tour (quelques ticks au plus).
        var waiting = PITS.get(level);
        if ((waiting != null && !waiting.isEmpty()) || !timeLeft(level)) {
            var pits = PITS.computeIfAbsent(level, ignored -> new java.util.ArrayDeque<>());
            if (pits.size() < MAX_PITS_PER_LEVEL) pits.addLast(new Pit(caster.getUUID(), center, radius, depth, resistance, floor));
            return;
        }
        long start = System.nanoTime();
        carveQuiet(level, caster, new Job(caster.getUUID(), center, radius, depth, resistance, RADIUS_PER_TICK, false, 1, floor));
        long spent = System.nanoTime() - start;
        spend(level, spent);
        work(level, spent);
    }

    private static long[] clock(ServerLevel level) {
        long[] clock = CLOCK.computeIfAbsent(level, ignored -> new long[2]);
        if (clock[0] != level.getGameTime()) {
            clock[0] = level.getGameTime();
            clock[1] = 0;
        }
        return clock;
    }

    /** Debut du tick serveur courant : la destruction ne prend que le temps libre qui reste. */
    private static volatile long tickStart;
    /** Au-dela de ce temps ecoule dans le tick, plus aucun bloc n'est retire (un tick en dure 50). */
    private static final long TICK_CEILING = 35_000_000L;

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) tickStart = System.nanoTime();
    }

    /**
     * Reste-t-il du temps de destruction dans ce tick ? Deux limites : la part configuree, et le temps
     * deja ecoule dans le tick. Un serveur occupe (generation de terrain, combats) fait attendre les
     * crateres au lieu d'etre ralenti par eux.
     */
    private static boolean timeLeft(ServerLevel level) {
        return timeLeft(level, 0);
    }

    /** Idem, en comptant `pending` nanosecondes deja depensees mais pas encore enregistrees. */
    private static boolean timeLeft(ServerLevel level, long pending) {
        if (clock(level)[1] + pending >= BCConfig.DESTRUCTION_MILLIS.get() * 1_000_000L) return false;
        return tickStart == 0 || System.nanoTime() - tickStart < TICK_CEILING;
    }

    /**
     * Temps deja pris par la destruction limitee en temps (petits crateres, crateres d'ultime) dans le dernier
     * tick enregistre pour ce monde, en millisecondes. Lecture seule, pour mesurer le budget dans les GameTests.
     */
    public static double spentMillis(ServerLevel level) {
        long[] clock = CLOCK.get(level);
        return clock == null ? 0 : clock[1] / 1_000_000d;
    }

    private static void spend(ServerLevel level, long nanos) {
        clock(level)[1] += nanos;
    }

    /**
     * Temps total passe dans la destruction pendant le tick courant, par monde : {tick, nanosecondes}. Compte tous
     * les chantiers (crateres en vagues compris) et les petits crateres instantanes. Mesure seulement : rien ne
     * s'y regle, le budget de blocs et le budget de temps restent les seules limites.
     */
    private static final Map<ServerLevel, long[]> WORK = new HashMap<>();

    private static void work(ServerLevel level, long nanos) {
        long[] work = WORK.computeIfAbsent(level, ignored -> new long[2]);
        if (work[0] != level.getGameTime()) {
            work[0] = level.getGameTime();
            work[1] = 0;
        }
        work[1] += nanos;
    }

    /**
     * Temps total pris par la destruction (crateres en vagues, crateres d'ultime et petits crateres) dans le tick
     * courant de ce monde, en millisecondes ; 0 si rien n'a ete creuse dans ce tick. Lecture seule, pour les GameTests.
     */
    public static double workMillis(ServerLevel level) {
        long[] work = WORK.get(level);
        return work == null || work[0] != level.getGameTime() ? 0 : work[1] / 1_000_000d;
    }

    /**
     * Petit cratere de projectile, mis en file sans limite de chantiers simultanes : des milliers de
     * fleches peuvent chacune marquer le sol. Il est creuse en une fois quand le budget du tick le permet,
     * apres les grands crateres, et enregistre dans {@link BlockHistory} comme eux.
     */
    public static void pit(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth, double resistance) {
        if (!allowed(level, caster) || radius < .5 || depth < .5 || caster == null) return;
        var pits = PITS.computeIfAbsent(level, ignored -> new java.util.ArrayDeque<>());
        if (pits.size() < MAX_PITS_PER_LEVEL) pits.addLast(new Pit(caster.getUUID(), center, radius, depth, resistance, NO_FLOOR));
    }

    /**
     * Tranchee le long d'un segment (faisceau de lumiere, onde de choc) : une suite de petits
     * crateres espaces de deux blocs, creuses par le meme moteur.
     */
    public static void trench(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to,
                              double radius, double depth, double resistance) {
        if (!allowed(level, caster) || radius < 1) return;
        double length = from.distanceTo(to);
        int steps = (int) Math.min(18, Math.max(1, length / 2));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, i / (double) steps);
            crater(level, caster, BlockPos.containing(point.x, point.y, point.z), radius, depth, resistance);
        }
    }

    /**
     * Plan vertical le long d'un segment horizontal (coupe dimensionnelle) : chaque colonne de {@code half} blocs
     * de part et d'autre de la ligne est videe de {@code below} blocs sous le sol a {@code above} blocs au-dessus,
     * arbres, collines et batiments compris. Le sol est celui de chaque colonne : la coupe suit le relief. Les
     * colonnes sont videes dans l'ordre, en budget de temps, sans mise a jour des voisins ; elles sont
     * enregistrees dans {@link BlockHistory} comme les crateres.
     */
    public static void slice(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to, double half,
                             double below, double above, double resistance) {
        if (!allowed(level, caster) || caster == null || below + above < 1) return;
        var columns = COLUMNS.computeIfAbsent(level, ignored -> new java.util.ArrayDeque<>());
        Vec3 flat = new Vec3(to.x - from.x, 0, to.z - from.z);
        double length = flat.length();
        Vec3 side = length < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-flat.z / length, 0, flat.x / length);
        int steps = Math.max(1, (int) Math.ceil(length * 2));
        java.util.Set<Long> seen = new java.util.HashSet<>();
        int width = (int) Math.round(half);
        for (int i = 0; i <= steps && columns.size() < MAX_COLUMNS_PER_LEVEL; i++) {
            Vec3 point = from.lerp(to, i / (double) steps);
            for (int offset = -width; offset <= width; offset++) {
                int x = net.minecraft.util.Mth.floor(point.x + side.x * offset);
                int z = net.minecraft.util.Mth.floor(point.z + side.z * offset);
                if (seen.add(BlockPos.asLong(x, 0, z))) {
                    columns.addLast(new Column(caster.getUUID(), x, z, net.minecraft.util.Mth.floor(point.y),
                            (int) Math.round(below), (int) Math.round(above), resistance));
                }
            }
        }
    }

    /** Colonnes de coupe encore a vider dans ce monde (GameTests). */
    public static int pendingColumns(ServerLevel level) {
        var columns = COLUMNS.get(level);
        return columns == null ? 0 : columns.size();
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        if (!JOBS.containsKey(level) && !PITS.containsKey(level) && !COLUMNS.containsKey(level)) return;
        long start = System.nanoTime();
        columns(level);
        tickJobs(level);
        work(level, System.nanoTime() - start);
    }

    private static void tickJobs(ServerLevel level) {
        List<Job> jobs = JOBS.get(level);
        int budget = BCConfig.DESTRUCTION_BUDGET.get();
        if (jobs == null) {
            pits(level, budget);
            return;
        }
        for (Iterator<Job> it = jobs.iterator(); it.hasNext();) {
            Job job = it.next();
            if (!(level.getEntity(job.caster) instanceof LivingEntity caster) || !caster.isAlive()) {
                it.remove();
                continue;
            }
            if (job.burst ? !timeLeft(level) : budget <= 0) continue;
            double from = job.carved;
            double to = Math.min(job.radius, from + job.speed);
            long start = System.nanoTime();
            job.interrupted = false;
            int removed = carve(level, caster, job, from, to);
            if (job.burst) spend(level, System.nanoTime() - start);
            else budget -= removed;
            // Un anneau interrompu est repris tel quel : les blocs deja retires sont de l'air, vite passes.
            if (job.interrupted) continue;
            job.carved = to;
            if (to >= job.radius) it.remove();
        }
        if (jobs.isEmpty()) JOBS.remove(level);
        pits(level, budget);
    }

    /** Creuse les petits crateres en attente avec le temps qu'il reste dans le tick. */
    private static void pits(ServerLevel level, int budget) {
        var pits = PITS.get(level);
        if (pits == null) return;
        while (!pits.isEmpty() && timeLeft(level)) {
            Pit pit = pits.removeFirst();
            if (!(level.getEntity(pit.caster) instanceof LivingEntity caster) || !caster.isAlive()) continue;
            long start = System.nanoTime();
            carveQuiet(level, caster, new Job(pit.caster, pit.origin, pit.radius, pit.depth, pit.resistance,
                    RADIUS_PER_TICK, false, 1, pit.floor));
            spend(level, System.nanoTime() - start);
        }
        if (pits.isEmpty()) PITS.remove(level);
    }

    /** Vide les colonnes de coupe en attente, dans l'ordre, tant que le tick a du temps libre. */
    private static void columns(ServerLevel level) {
        var columns = COLUMNS.get(level);
        if (columns == null) return;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        while (!columns.isEmpty() && timeLeft(level)) {
            Column column = columns.removeFirst();
            if (!(level.getEntity(column.caster) instanceof LivingEntity caster) || !caster.isAlive()
                    || !level.hasChunk(column.x >> 4, column.z >> 4)) continue;
            long start = System.nanoTime();
            int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    column.x, column.z) - 1;
            // La coupe suit le relief, mais seulement dans sa propre hauteur : sous un plafond (grotte, toit,
            // ocean au-dessus d'une arene) ou au-dessus du vide, elle garde la hauteur de la ligne de coupe.
            int line = column.fallback - 1;
            int ground = surface <= level.getMinBuildHeight() || surface > line + column.above
                    || surface < line - column.below ? line : surface;
            int top = Math.min(level.getMaxBuildHeight() - 1, ground + column.above);
            int bottom = Math.max(level.getMinBuildHeight(), ground - column.below);
            for (int y = top; y >= bottom; y--) {
                cursor.set(column.x, y, column.z);
                BlockState state = level.getBlockState(cursor);
                if (!canRemove(level, caster, cursor, state, column.resistance)) continue;
                BlockPos pos = cursor.immutable();
                if (level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE)) {
                    BlockHistory.recordDestroyed(level, pos, state);
                }
            }
            spend(level, System.nanoTime() - start);
        }
        if (columns.isEmpty()) COLUMNS.remove(level);
    }

    /** Cratere entier, sans poussiere ni son : le client joue deja l'impact de chaque fleche. */
    private static int carveQuiet(ServerLevel level, LivingEntity caster, Job job) {
        int removed = 0;
        int bound = (int) Math.ceil(job.radius);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -bound; x <= bound; x++) {
            for (int z = -bound; z <= bound; z++) {
                double distance = Math.sqrt(x * x + z * z);
                if (distance > job.radius) continue;
                double edge = distance / job.radius;
                int depth = (int) Math.round(job.depth * Math.sqrt(Math.max(0, 1 - edge * edge)));
                for (int y = -job.above(edge); y < depth; y++) {
                    if (y >= 0 && job.origin.getY() - y < job.floor) break;
                    cursor.set(job.origin.getX() + x, job.origin.getY() - y, job.origin.getZ() + z);
                    BlockState state = level.getBlockState(cursor);
                    if (!canRemove(level, caster, cursor, state, job.resistance)) continue;
                    BlockPos pos = cursor.immutable();
                    // Sans mise a jour des voisins : des milliers de trous en quelques secondes resteraient
                    // sinon hors de portee du serveur. Le sable ne tombe pas, l'eau ne coule pas aussitot.
                    if (level.setBlock(pos, state.getFluidState().createLegacyBlock(),
                            net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE)) {
                        BlockHistory.recordDestroyed(level, pos, state);
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            JOBS.remove(level);
            GROUNDS.remove(level);
            PITS.remove(level);
            COLUMNS.remove(level);
            CLOCK.remove(level);
            WORK.remove(level);
            SCARS.remove(level);
        }
    }

    /** Creuse la couronne [from, to) d'un cratere et renvoie le nombre de blocs retires. */
    private static int carve(ServerLevel level, LivingEntity caster, Job job, double from, double to) {
        long started = System.nanoTime();
        int removed = 0;
        int bound = (int) Math.ceil(to);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState rim = null;
        for (int x = -bound; x <= bound; x++) {
            // Cratere d'ultime : on s'arrete des que le temps libre du tick est epuise.
            if (job.burst && !timeLeft(level, System.nanoTime() - started)) {
                job.interrupted = true;
                break;
            }
            for (int z = -bound; z <= bound; z++) {
                double distance = Math.sqrt(x * x + z * z);
                if (distance < from || distance >= to || distance > job.radius) continue;
                double edge = distance / job.radius;
                int depth = (int) Math.round(job.depth * Math.sqrt(Math.max(0, 1 - edge * edge)));
                double resistance = job.resistance * (1 - 0.70 * edge);
                // y < 0 : le dome rase au-dessus du centre (au moins la couche juste au-dessus) ; y > 0 : on
                // descend dans le sol, jamais sous le plancher de la zone.
                for (int y = -job.above(edge); y <= depth; y++) {
                    if (y >= 0 && job.origin.getY() - y < job.floor) break;
                    cursor.set(job.origin.getX() + x, job.origin.getY() - y, job.origin.getZ() + z);
                    BlockState state = level.getBlockState(cursor);
                    if (!canRemove(level, caster, cursor, state, resistance)) continue;
                    BlockPos pos = cursor.immutable();
                    boolean gone = job.burst
                            ? level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE)
                            : level.removeBlock(pos, false);
                    if (gone) {
                        BlockHistory.recordDestroyed(level, pos, state);
                        removed++;
                        if (rim == null) rim = state;
                    }
                }
            }
        }
        if (removed > 0) wave(level, job, to, rim);
        return removed;
    }

    /** Poussiere, eclats et effondrement sur la couronne qui vient de s'ouvrir. */
    private static void wave(ServerLevel level, Job job, double radius, BlockState debris) {
        Vec3 center = new Vec3(job.origin.getX() + .5, job.origin.getY() + .5, job.origin.getZ() + .5);
        double density = BCConfig.PARTICLE_INTENSITY.get();
        int points = Math.max(6, (int) (radius * 3 * density));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, center.y + .3, z, 1, .2, .1, .2, .02);
            if (debris != null && i % 2 == 0) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, debris), x, center.y + .5, z,
                        3, .3, .3, .3, .35);
            }
        }
        // Sol trop dur pour se creuser : souffle seul. Le grand nuage est garde aux gros impacts, il masquait le duel
        // entier (quatre blocs autour du centre) pour un simple coup final d'Assaut.
        if (job.carved <= 0 && radius >= 6) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        }
        SpellUtil.sound(level, center, SoundEvents.GENERIC_EXPLODE, Math.min(2.4f, (float) (radius * .18f)),
                (float) Math.max(.45, 1.3 - radius * .04));
    }

    /** Ce bloc est-il sous le plancher de combat de sa zone ? Le premier impact y retient le sol d'origine. */
    private static boolean belowCombatFloor(ServerLevel level, BlockPos pos) {
        int limit = BCConfig.COMBAT_DEPTH_LIMIT.get();
        if (limit <= 0) return false;
        Map<Long, Ground> grounds = GROUNDS.computeIfAbsent(level, ignored -> new HashMap<>());
        long now = level.getGameTime();
        long key = BlockPos.asLong(pos.getX() >> 2, 0, pos.getZ() >> 2);
        Ground ground = grounds.get(key);
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,
                pos.getX(), pos.getZ()) - 1;
        // Sous un plafond ou au-dessus du vide, la surface vue du ciel ne veut rien dire : le bloc vise sert de sol.
        int surface = top <= level.getMinBuildHeight() || top < pos.getY() - 24 || top > pos.getY() + 48 ? pos.getY() : top;
        // Les sorts ne descendent jamais sous le plancher : une colonne plus basse a change autrement (pioche,
        // explosion, terrain rebati ou GameTest suivant au meme endroit), et le sol retenu ne vaut plus.
        boolean stale = ground != null && surface < ground.y() - limit - 2;
        if (ground == null || ground.until() < now || stale) {
            if (grounds.size() >= MAX_SCARS_PER_LEVEL) grounds.values().removeIf(g -> g.until() < now);
            ground = new Ground(surface, now + SCAR_TICKS);
        } else {
            ground = new Ground(ground.y(), now + SCAR_TICKS);
        }
        grounds.put(key, ground);
        return pos.getY() < ground.y() - limit;
    }

    private static boolean canRemove(ServerLevel level, LivingEntity caster, BlockPos pos,
                                     BlockState state, double resistance) {
        if (state.isAir() || level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return false;
        if (belowCombatFloor(level, pos)) return false;
        if (state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(level, pos) < 0 || !state.canEntityDestroy(level, pos, caster)
                || state.getBlock().getExplosionResistance() > resistance) return false;
        if (caster instanceof Player player) {
            return level.mayInteract(player, pos) && player.mayBuild()
                    && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
        }
        return ForgeEventFactory.onEntityDestroyBlock(caster, pos, state);
    }
}
