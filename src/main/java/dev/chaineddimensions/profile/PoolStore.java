package dev.chaineddimensions.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.chaineddimensions.ChainedDimensions;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLPaths;

/**
 * config/chained_dimensions/dimensions.json: the candidate materials of every dimension, shared by all worlds of the
 * modpack. Each world draws its own materials from these lists.
 * <p>
 * A missing list is detected and written back; a list already in the file is never changed. So editing a list
 * overrides detection (one entry pins the value), and deleting it asks for detection again.
 */
public final class PoolStore {
    private static final int FORMAT = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(ChainedDimensions.MODID).resolve("dimensions.json");
    }

    private record Entry(@Nullable List<Candidate> creature, @Nullable List<Candidate> loot, @Nullable List<ResourceLocation> frames) {}

    public static Map<ResourceKey<Level>, MaterialPools> loadAndComplete(MinecraftServer server, List<ResourceKey<Level>> dimensions) {
        Map<ResourceLocation, Entry> all = read();
        boolean changed = false;
        PoolDetector detector = null;
        for (ResourceKey<Level> key : dimensions) {
            Entry e = all.getOrDefault(key.location(), new Entry(null, null, null));
            if (e.creature != null && e.loot != null && e.frames != null) continue;
            ServerLevel level = server.getLevel(key);
            if (level == null) continue;
            if (detector == null) detector = new PoolDetector(server);
            long start = System.currentTimeMillis();
            e = new Entry(
                    e.creature != null ? e.creature : detector.creatureDrops(level),
                    e.loot != null ? e.loot : detector.rareLoot(level),
                    e.frames != null ? e.frames : detector.frameBlocks(level));
            ChainedDimensions.LOGGER.info("Detected candidates for {} in {} ms: {} creature drops, {} rare loot, {} frame blocks",
                    key.location(), System.currentTimeMillis() - start, e.creature.size(), e.loot.size(), e.frames.size());
            all.put(key.location(), e);
            changed = true;
        }
        if (changed) write(all);

        Map<ResourceKey<Level>, MaterialPools> result = new LinkedHashMap<>();
        for (ResourceKey<Level> key : dimensions) {
            Entry e = all.get(key.location());
            if (e == null) continue;
            result.put(key, new MaterialPools(key.location(), e.creature, e.loot, e.frames));
        }
        return result;
    }

    // ---------------------------------------------------------------- file

    private static Map<ResourceLocation, Entry> read() {
        Map<ResourceLocation, Entry> map = new TreeMap<>();
        Path path = file();
        if (!Files.exists(path)) return map;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("format") || root.get("format").getAsInt() != FORMAT) {
                Path old = path.resolveSibling("dimensions.v1.json");
                Files.move(path, old, StandardCopyOption.REPLACE_EXISTING);
                ChainedDimensions.LOGGER.warn("{} is not in the current format: moved to {}, detecting candidates again", path, old.getFileName());
                return map;
            }
            JsonObject dims = root.getAsJsonObject("dimensions");
            if (dims == null) return map;
            for (Map.Entry<String, JsonElement> d : dims.entrySet()) {
                ResourceLocation dim = ResourceLocation.tryParse(d.getKey());
                if (dim == null || !d.getValue().isJsonObject()) continue;
                JsonObject o = d.getValue().getAsJsonObject();
                map.put(dim, new Entry(candidates(o, "creature_drops"), candidates(o, "rare_loot"), ids(o, "frame_blocks")));
            }
        } catch (Exception ex) {
            ChainedDimensions.LOGGER.error("Could not read {}; candidates will be detected again", path, ex);
        }
        return map;
    }

    /** A list of {"item", "source", "chance"} objects, or plain item ids. Null if the field is missing. */
    @Nullable
    private static List<Candidate> candidates(JsonObject o, String field) {
        if (!o.has(field) || !o.get(field).isJsonArray()) return null;
        List<Candidate> list = new ArrayList<>();
        for (JsonElement el : o.getAsJsonArray(field)) {
            if (el.isJsonPrimitive()) {
                ResourceLocation id = ResourceLocation.tryParse(el.getAsString().trim());
                if (id != null) list.add(new Candidate(id, "", -1));
            } else if (el.isJsonObject()) {
                JsonObject c = el.getAsJsonObject();
                ResourceLocation id = c.has("item") ? ResourceLocation.tryParse(c.get("item").getAsString().trim()) : null;
                if (id == null) continue;
                list.add(new Candidate(id, c.has("source") ? c.get("source").getAsString() : "", c.has("chance") ? c.get("chance").getAsDouble() : -1));
            }
        }
        return list;
    }

    @Nullable
    private static List<ResourceLocation> ids(JsonObject o, String field) {
        if (!o.has(field) || !o.get(field).isJsonArray()) return null;
        List<ResourceLocation> list = new ArrayList<>();
        for (JsonElement el : o.getAsJsonArray(field)) {
            ResourceLocation id = ResourceLocation.tryParse(el.getAsString().trim());
            if (id != null) list.add(id);
        }
        return list;
    }

    private static void write(Map<ResourceLocation, Entry> all) {
        JsonObject root = new JsonObject();
        root.addProperty("_help", "Candidate materials of each dimension. Every world draws one creature drop and one rare loot "
                + "(they craft the key) and one frame block (the portal frame) per dimension. Edit a list to change the "
                + "candidates: keep a single entry to pin it in every world, delete the list to detect it again at next start. "
                + "'source' is shown in the Dimensional Atlas (an entity id, a loot table id or any text); 'chance' is informative.");
        root.addProperty("format", FORMAT);
        JsonObject dims = new JsonObject();
        all.forEach((dim, e) -> {
            JsonObject o = new JsonObject();
            o.add("creature_drops", toJson(e.creature));
            o.add("rare_loot", toJson(e.loot));
            JsonArray frames = new JsonArray();
            if (e.frames != null) e.frames.forEach(id -> frames.add(id.toString()));
            o.add("frame_blocks", frames);
            dims.add(dim.toString(), o);
        });
        root.add("dimensions", dims);
        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            ChainedDimensions.LOGGER.error("Could not write {}", path, ex);
        }
    }

    private static JsonArray toJson(@Nullable List<Candidate> list) {
        JsonArray a = new JsonArray();
        if (list == null) return a;
        for (Candidate c : list) {
            JsonObject o = new JsonObject();
            o.addProperty("item", c.item().toString());
            o.addProperty("source", c.source());
            if (c.chance() >= 0) o.addProperty("chance", Math.round(c.chance() * 10000) / 10000.0);
            a.add(o);
        }
        return a;
    }

    private PoolStore() {}
}
