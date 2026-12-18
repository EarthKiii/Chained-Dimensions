package dev.chaineddimensions.profile;

import dev.chaineddimensions.Config;
import dev.chaineddimensions.ChainedDimensions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * Finds every candidate material of a dimension from the game's data: the dimension's mobs and bosses (by mod
 * namespace and biome spawn lists), its mod's chest loot tables, and its blocks. Drop chances are measured by
 * rolling the loot tables many times, so loot conditions and functions are taken into account. Each list is
 * ordered best first.
 */
final class PoolDetector {
    private static final int ENTITY_ROLLS = 300;
    private static final int CHEST_ROLLS = 300;
    private static final long TABLE_BUDGET_NANOS = 1_500_000_000L;
    /** Boss loot dropped at least this often counts as "common". */
    private static final double COMMON_BOSS_DROP = 0.25;
    /** Chest loot only needs to be "about" as rare as the target: this much above it still counts. */
    private static final double LOOT_MARGIN = 1.75;
    /** Pool sizes: enough variety between worlds without dragging in poor picks. */
    private static final int MAX_CANDIDATES = 10, MAX_FRAMES = 8;

    private static final ResourceLocation END = Level.END.location();
    private static final List<ResourceLocation> END_CHEST_TABLES = List.of(ResourceLocation.withDefaultNamespace("chests/end_city_treasure"));

    private static final List<String> NATURAL_WORDS = List.of("stone", "rock", "slate", "dirt", "soil", "log", "wood", "stem",
            "moss", "clay", "mud", "ice", "crystal", "shale", "basalt", "marble", "granite", "nylium", "root", "cobble", "grass");
    private static final List<String> CRAFTED_WORDS = List.of("brick", "polished", "chiseled", "smooth", "cut_", "_cut", "plank",
            "slab", "stair", "wall", "fence", "gate", "door", "glass", "ore", "lamp", "tile", "pillar", "button", "plate",
            "carpet", "wool", "concrete", "terracotta", "table", "furnace", "chest", "storage");

    private final MinecraftServer server;
    private final double rareChance;

    PoolDetector(MinecraftServer server) {
        this.server = server;
        this.rareChance = Config.RARE_CHANCE.get();
    }

    List<Candidate> creatureDrops(ServerLevel level) {
        if (isEnd(level)) return List.of(new Candidate(BuiltInRegistries.ITEM.getKey(Items.DRAGON_BREATH), "minecraft:ender_dragon", -1));
        return detectCreatureDrops(level, namespace(level));
    }

    List<Candidate> rareLoot(ServerLevel level) {
        return detectRareLoot(level, namespace(level), isEnd(level) ? END_CHEST_TABLES : narrow(chestTables(namespace(level)), ResourceLocation::getPath, ownName(level)));
    }

    List<ResourceLocation> frameBlocks(ServerLevel level) {
        if (isEnd(level)) {
            List<ResourceLocation> frames = new ArrayList<>();
            for (Block b : List.of(Blocks.END_STONE, Blocks.PURPUR_BLOCK)) {
                if (isFrameCandidate(level, b)) frames.add(BuiltInRegistries.BLOCK.getKey(b));
            }
            return frames;
        }
        return detectFrames(level, namespace(level));
    }

    private static boolean isEnd(ServerLevel level) {
        return level.dimension().location().equals(END);
    }

    private static String namespace(ServerLevel level) {
        return level.dimension().location().getNamespace();
    }

    /**
     * The dimension's own name ("moon" for ad_astra:moon) when its mod has several dimensions, to tell their candidates
     * apart; null for a mod with a single dimension.
     */
    @Nullable
    private String ownName(ServerLevel level) {
        ResourceLocation id = level.dimension().location();
        long siblings = server.levelKeys().stream().filter(k -> k.location().getNamespace().equals(id.getNamespace())).count();
        return siblings > 1 ? id.getPath() : null;
    }

    /** The entries whose path mentions {@code name}, if there are any; else all of them. */
    private static <T> List<T> narrow(List<T> all, Function<T, String> path, @Nullable String name) {
        if (name == null) return all;
        List<T> named = all.stream().filter(t -> path.apply(t).contains(name)).toList();
        return named.isEmpty() ? all : named;
    }

    // ---------------------------------------------------------------- frame blocks

    private List<ResourceLocation> detectFrames(ServerLevel level, String ns) {
        List<ResourceLocation> frames = new ArrayList<>();
        // 1. The dimension's base terrain block, when it belongs to the dimension's mod.
        if (level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise) {
            Block base = noise.generatorSettings().value().defaultBlock().getBlock();
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base);
            if (id.getNamespace().equals(ns) && isFrameCandidate(level, base)) frames.add(id);
        }
        // 2. Natural-looking blocks of the mod (crafted-looking ones only if nothing else qualifies).
        // (For a mod with several dimensions, the blocks named after this one, if there are any.)
        List<Map.Entry<ResourceLocation, Block>> blocks = narrow(BuiltInRegistries.BLOCK.entrySet().stream()
                .filter(e -> e.getKey().location().getNamespace().equals(ns))
                .map(e -> Map.entry(e.getKey().location(), e.getValue()))
                .filter(e -> !frames.contains(e.getKey()))
                .toList(), e -> e.getKey().getPath(), ownName(level)).stream()
                .sorted(Comparator.<Map.Entry<ResourceLocation, Block>>comparingInt(e -> -naturalScore(e.getKey().getPath()))
                        .thenComparing(e -> e.getKey().toString()))
                .toList();
        for (Map.Entry<ResourceLocation, Block> e : blocks) {
            if (frames.size() >= MAX_FRAMES) break;
            if (naturalScore(e.getKey().getPath()) == 0 && !frames.isEmpty()) break;
            if (isFrameCandidate(level, e.getValue())) frames.add(e.getKey());
        }
        return frames;
    }

    private static int naturalScore(String path) {
        if (CRAFTED_WORDS.stream().anyMatch(path::contains)) return 0;
        return NATURAL_WORDS.stream().anyMatch(path::contains) ? 2 : 1;
    }

    private boolean isFrameCandidate(ServerLevel level, Block block) {
        if (block instanceof EntityBlock || block instanceof FallingBlock || block.asItem() == Items.AIR) return false;
        BlockState state = block.defaultBlockState();
        if (state.isAir() || !state.getFluidState().isEmpty()) return false;
        float hardness = state.getDestroySpeed(level, BlockPos.ZERO);
        if (hardness < 0.3F || hardness > 50F) return false;
        if (!state.isCollisionShapeFullBlock(level, BlockPos.ZERO)) return false;
        return dropsItself(level, block, state);
    }

    private boolean dropsItself(ServerLevel level, Block block, BlockState state) {
        if (block.getLootTable() == BuiltInLootTables.EMPTY) return false;
        try {
            LootTable table = server.reloadableRegistries().getLootTable(block.getLootTable());
            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.NETHERITE_PICKAXE))
                    .withParameter(LootContextParams.BLOCK_STATE, state)
                    .create(LootContextParamSets.BLOCK);
            RandomSource random = RandomSource.create(42);
            for (int i = 0; i < 4; i++) {
                for (ItemStack s : table.getRandomItems(params, random)) {
                    if (s.is(block.asItem())) return true;
                }
            }
        } catch (Exception ex) {
            ChainedDimensions.LOGGER.debug("Loot check failed for {}", block, ex);
        }
        return false;
    }

    // ---------------------------------------------------------------- creature drops

    private List<Candidate> detectCreatureDrops(ServerLevel level, String ns) {
        FakePlayer killer = FakePlayerFactory.getMinecraft(level);

        // Bosses of the dimension's mod: their common drops (the mod's own items, when there are any).
        List<Candidate> bossDrops = new ArrayList<>();
        BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(t -> t.is(Tags.EntityTypes.BOSSES))
                .filter(t -> BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(ns))
                .forEach(boss -> entityDrops(level, boss, killer).forEach((item, chance) -> {
                    if (chance >= COMMON_BOSS_DROP) bossDrops.add(new Candidate(item, BuiltInRegistries.ENTITY_TYPE.getKey(boss).toString(), chance));
                }));
        List<Candidate> ownBossDrops = bossDrops.stream().filter(c -> c.item().getNamespace().equals(ns)).toList();
        if (!ownBossDrops.isEmpty()) return best(ownBossDrops);

        // Rare drops of the dimension's regular mobs.
        Set<EntityType<?>> mobs = new LinkedHashSet<>();
        for (Holder<Biome> biome : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
            MobSpawnSettings spawns = biome.value().getMobSettings();
            for (MobCategory category : MobCategory.values()) {
                spawns.getMobs(category).unwrap().forEach(data -> mobs.add(data.type));
            }
        }
        BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(t -> t.getCategory() != MobCategory.MISC)
                .filter(t -> BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(ns))
                .forEach(mobs::add);
        mobs.removeIf(t -> t.is(Tags.EntityTypes.BOSSES));

        List<Candidate> drops = new ArrayList<>();
        for (EntityType<?> mob : mobs) {
            String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(mob).toString();
            entityDrops(level, mob, killer).forEach((item, chance) -> drops.add(new Candidate(item, mobId, chance)));
        }
        List<Candidate> mobDrops = rare(drops, ns, rareChance);
        // Priority: the mod's own boss loot, the mod's own rare mob drops, then vanilla boss loot, then vanilla mob drops.
        boolean ownMobDrops = mobDrops.stream().anyMatch(c -> c.item().getNamespace().equals(ns));
        if (ownMobDrops || bossDrops.isEmpty()) return mobDrops;
        return best(bossDrops);
    }

    private Map<ResourceLocation, Double> entityDrops(ServerLevel level, EntityType<?> type, FakePlayer killer) {
        Entity entity;
        try {
            entity = type.create(level);
        } catch (Exception ex) {
            return Map.of();
        }
        if (!(entity instanceof LivingEntity living)) return Map.of();
        entity.moveTo(Vec3.atCenterOf(level.getSharedSpawnPos()));
        ResourceKey<LootTable> key = living.getLootTable();
        if (key == null || key == BuiltInLootTables.EMPTY) return Map.of();
        LootTable table = server.reloadableRegistries().getLootTable(key);
        Supplier<LootParams> params = () -> new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(killer))
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, killer)
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, killer)
                .withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, killer)
                .create(LootContextParamSets.ENTITY);
        return sample(table, params, ENTITY_ROLLS, key.location());
    }

    // ---------------------------------------------------------------- rare chest loot

    private List<ResourceLocation> chestTables(String ns) {
        List<ResourceLocation> mine = server.reloadableRegistries().getKeys(Registries.LOOT_TABLE).stream()
                .filter(id -> id.getNamespace().equals(ns))
                .sorted()
                .toList();
        List<ResourceLocation> chests = mine.stream().filter(id -> id.getPath().contains("chest")).toList();
        if (!chests.isEmpty()) return chests;
        return mine.stream().filter(id -> {
            String path = id.getPath();
            return !(path.startsWith("entities/") || path.startsWith("entity/") || path.startsWith("blocks/") || path.startsWith("block/")
                    || path.startsWith("gameplay/") || path.startsWith("shearing/") || path.startsWith("equipment/"));
        }).toList();
    }

    private List<Candidate> detectRareLoot(ServerLevel level, String ns, List<ResourceLocation> tables) {
        FakePlayer opener = FakePlayerFactory.getMinecraft(level);
        Vec3 origin = Vec3.atCenterOf(level.getSharedSpawnPos());
        List<Candidate> found = new ArrayList<>();
        for (ResourceLocation id : tables) {
            LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
            if (table == LootTable.EMPTY) continue;
            Supplier<LootParams> params = () -> new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, origin)
                    .withOptionalParameter(LootContextParams.THIS_ENTITY, opener)
                    .create(LootContextParamSets.CHEST);
            sample(table, params, CHEST_ROLLS, id).forEach((item, chance) -> found.add(new Candidate(item, id.toString(), chance)));
        }
        return rare(found, ns, rareChance * LOOT_MARGIN);
    }

    // ---------------------------------------------------------------- shared

    /**
     * Items of the dimension's own mod when it has any (vanilla items otherwise); among them the ones at or below
     * {@code limit}, closest to it first. If none is that rare: the few rarest.
     */
    private static List<Candidate> rare(List<Candidate> all, String ns, double limit) {
        List<Candidate> own = all.stream().filter(c -> c.item().getNamespace().equals(ns)).toList();
        List<Candidate> pool = own.isEmpty() ? all : own;
        List<Candidate> rare = pool.stream().filter(c -> c.chance() > 0 && c.chance() <= limit + 1e-9).toList();
        if (!rare.isEmpty()) return best(rare);
        Map<ResourceLocation, Candidate> rarest = new LinkedHashMap<>();
        pool.stream().filter(c -> c.chance() > 0)
                .sorted(Comparator.comparingDouble(Candidate::chance).thenComparing(c -> c.item().toString()))
                .forEach(c -> rarest.putIfAbsent(c.item(), c));
        return rarest.values().stream().limit(3).toList();
    }

    /** One entry per item (its most frequent source), most frequent first, at most {@link #MAX_CANDIDATES}. */
    private static List<Candidate> best(List<Candidate> pool) {
        Map<ResourceLocation, Candidate> perItem = new LinkedHashMap<>();
        pool.stream()
                .sorted(Comparator.comparingDouble(Candidate::chance).reversed().thenComparing(c -> c.item().toString()))
                .forEach(c -> perItem.putIfAbsent(c.item(), c));
        return perItem.values().stream().limit(MAX_CANDIDATES).toList();
    }

    /** Fraction of rolls in which each item appears at least once. */
    private Map<ResourceLocation, Double> sample(LootTable table, Supplier<LootParams> params, int rolls, ResourceLocation tableId) {
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        RandomSource random = RandomSource.create(tableId.hashCode());
        long deadline = System.nanoTime() + TABLE_BUDGET_NANOS;
        int done = 0;
        try {
            for (; done < rolls && System.nanoTime() < deadline; done++) {
                Set<ResourceLocation> seen = new HashSet<>();
                for (ItemStack s : table.getRandomItems(params.get(), random)) {
                    if (!s.isEmpty()) seen.add(BuiltInRegistries.ITEM.getKey(s.getItem()));
                }
                seen.forEach(item -> counts.merge(item, 1, Integer::sum));
            }
        } catch (Exception ex) {
            ChainedDimensions.LOGGER.debug("Could not roll loot table {}", tableId, ex);
        }
        if (done == 0) return Map.of();
        Map<ResourceLocation, Double> chances = new HashMap<>();
        final int n = done;
        counts.forEach((item, c) -> chances.put(item, c / (double) n));
        return chances;
    }
}
