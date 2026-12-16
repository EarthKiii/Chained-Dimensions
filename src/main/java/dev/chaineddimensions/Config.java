package dev.chaineddimensions;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSION_BLACKLIST = BUILDER
            .comment("Dimensions left out of the chain (e.g. utility or mining dimensions), as ids like \"modid:dimension\".",
                    "A blacklisted dimension keeps its original way of access.")
            .defineListAllowEmpty("dimensionBlacklist", List.of(), () -> "modid:dimension", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue CREATIVE_BYPASS = BUILDER
            .comment("Players in creative or spectator mode may enter chained dimensions with commands (/tp, /execute in).",
                    "Other mods' portals stay blocked in every game mode.")
            .define("creativeBypass", true);

    public static final ModConfigSpec.BooleanValue SEAL_FOREIGN_PORTALS = BUILDER
            .comment("Prevent other mods' portals into chained dimensions from being lit or opened at all, and give back",
                    "whatever was used to try. Portal blocks and portal entities of a chained dimension's mod are sealed up",
                    "front; any other portal is sealed (and closed) the first time someone tries to go through it into a chained dimension.")
            .define("sealForeignPortals", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXTRA_SEALED_PORTALS = BUILDER
            .comment("More portal block or entity ids to seal up front, as \"modid:id\".")
            .defineListAllowEmpty("extraSealedPortals", List.of(), () -> "modid:portal_block", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue FIXED_MATERIALS = BUILDER
            .comment("If true, every world uses the first candidate of each list in config/chained_dimensions/dimensions.json.",
                    "If false, every world draws its materials from those lists using its seed (same seed, same materials).")
            .define("fixedMaterials", false);

    public static final ModConfigSpec.DoubleValue RARE_CHANCE = BUILDER
            .comment("Target drop chance used by auto-detection for the rare mob drop and the rare chest loot (0.03 = 3%).")
            .defineInRange("rareChance", 0.03, 0.001, 0.5);

    public static final ModConfigSpec.BooleanValue LIGHT_ANYWHERE = BUILDER
            .comment("If true, a key lights its portal in any dimension (the frame block is still required), and the portal",
                    "leads to the key's destination; the portal on the other side leads back to where it was lit.",
                    "If false, a key only works in its own dimension (or the next one, to rebuild the way back).")
            .define("lightAnywhere", false);

    public static final ModConfigSpec.BooleanValue GIVE_GUIDE_ON_JOIN = BUILDER
            .comment("Give every player a Dimensional Atlas the first time they join a world.")
            .define("giveGuideOnJoin", true);

    public static final ModConfigSpec.BooleanValue REVEAL_CHAIN = BUILDER
            .comment("If true, the Dimensional Atlas shows the whole chain from the start, and the chain's advancements are visible.",
                    "If false, each dimension (its name, and the way onward from it) is revealed once the player has been there.")
            .define("revealChain", false);

    public static final ModConfigSpec.BooleanValue SEE_THROUGH_PORTALS = BUILDER
            .comment("With Immersive Portals installed: chain portals are see-through and crossed seamlessly.",
                    "Lighting one builds its twin on the other side right away, the same size, so the view lines up.")
            .define("seeThroughPortals", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}
}
