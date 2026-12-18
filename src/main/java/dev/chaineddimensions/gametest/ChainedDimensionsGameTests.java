package dev.chaineddimensions.gametest;

import java.util.Map;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import dev.chaineddimensions.profile.MaterialPools;
import dev.chaineddimensions.chest.DimensionalChestBlockEntity;
import dev.chaineddimensions.profile.Candidate;
import dev.chaineddimensions.chain.WorldMaterials;
import net.neoforged.neoforge.common.ItemAbilities;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.tags.ItemTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.animal.Pig;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.guide.PlayerProgress;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.portal.FrameShape;
import dev.chaineddimensions.portal.PortalBlock;
import dev.chaineddimensions.portal.PortalBlockEntity;
import dev.chaineddimensions.portal.PortalTravel;
import dev.chaineddimensions.portal.SeeThrough;
import net.minecraft.world.entity.Entity;
import dev.chaineddimensions.portal.SealedPortals;
import dev.chaineddimensions.profile.DimensionProfile;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.structure.Structure;
import dev.chaineddimensions.chest.ChestLoot;
import dev.chaineddimensions.chest.DimensionalChestStructure;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests: run them with {@code gradlew runGameTestServer}. Only enabled where the
 * {@code neoforge.enabledGameTestNamespaces} property names this mod (the dev runs), never in a normal game.
 */
@GameTestHolder(ChainedDimensions.MODID)
@PrefixGameTestTemplate(false)
public final class ChainedDimensionsGameTests {
    private static final String EMPTY = "empty";
    /** Bottom-left block of every test frame's opening, relative to the test area. */
    private static final BlockPos OPENING = new BlockPos(2, 2, 4);

    // ------------------------------------------------------------------ frame shape

    @GameTest(template = EMPTY)
    public static void smallestFrameIsFound(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, true);
        FrameShape shape = find(helper, OPENING.above(), Blocks.STONE_BRICKS)
                .orElseThrow(() -> new GameTestAssertException("a 2x3 frame was not found"));
        check(helper, shape.axis() == Direction.Axis.X && shape.width() == 2 && shape.height() == 3, "wrong shape " + shape);
        check(helper, shape.bottomLeft().equals(helper.absolutePos(OPENING)), "wrong corner " + shape);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void largerFrameAlongZIsFound(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.Z, 3, 4, true);
        FrameShape shape = find(helper, OPENING.above(2).south(), Blocks.STONE_BRICKS)
                .orElseThrow(() -> new GameTestAssertException("a 3x4 frame along Z was not found"));
        check(helper, shape.axis() == Direction.Axis.Z && shape.width() == 3 && shape.height() == 4, "wrong shape " + shape);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void cornersAreOptional(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, false);
        check(helper, find(helper, OPENING, Blocks.STONE_BRICKS).isPresent(), "a frame without corners was not found");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void frameWithAGapIsRejected(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, true);
        helper.setBlock(OPENING.west().above(), Blocks.AIR);
        check(helper, find(helper, OPENING, Blocks.STONE_BRICKS).isEmpty(), "a frame with a missing side block was accepted");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void frameOfAnotherBlockIsRejected(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, true);
        check(helper, find(helper, OPENING, Blocks.COBBLESTONE).isEmpty(), "a stone brick frame counted as cobblestone");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mixedFrameIsRejected(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, true);
        helper.setBlock(OPENING.east(2).above(), Blocks.COBBLESTONE);
        check(helper, find(helper, OPENING, Blocks.STONE_BRICKS).isEmpty(), "a frame with a foreign block was accepted");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void blockedOpeningIsRejected(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 3, true);
        helper.setBlock(OPENING.east().above(2), Blocks.DIRT);
        check(helper, find(helper, OPENING, Blocks.STONE_BRICKS).isEmpty(), "a frame with a block inside was accepted");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void tooShortFrameIsRejected(GameTestHelper helper) {
        frame(helper, Blocks.STONE_BRICKS, Direction.Axis.X, 2, 2, true);
        check(helper, find(helper, OPENING, Blocks.STONE_BRICKS).isEmpty(), "a 2x2 opening was accepted");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void fillPlacesLinkedPortal(GameTestHelper helper) {
        Block frameBlock = endFrame(helper);
        frame(helper, frameBlock, Direction.Axis.X, 2, 3, true);
        FrameShape shape = find(helper, OPENING, frameBlock).orElseThrow(() -> new GameTestAssertException("frame not found"));
        shape.fill(helper.getLevel(), Level.END, Level.END);
        for (BlockPos p : opening(Direction.Axis.X, 2, 3)) {
            helper.assertBlockPresent(ModRegistries.PORTAL.get(), p);
            helper.assertBlockProperty(p, PortalBlock.AXIS, Direction.Axis.X);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void portalCollapsesWhenFrameBreaks(GameTestHelper helper) {
        Block frameBlock = endFrame(helper);
        frame(helper, frameBlock, Direction.Axis.X, 2, 3, true);
        find(helper, OPENING, frameBlock).orElseThrow(() -> new GameTestAssertException("frame not found"))
                .fill(helper.getLevel(), Level.END, Level.END);
        helper.setBlock(OPENING.west().above(), Blocks.AIR);
        helper.succeedWhen(() -> opening(Direction.Axis.X, 2, 3).forEach(p -> helper.assertBlockNotPresent(ModRegistries.PORTAL.get(), p)));
    }

    // ------------------------------------------------------------------ blocking

    @GameTest(template = EMPTY)
    public static void sealedPortalBlockCannotBePlaced(GameTestHelper helper) {
        try {
            SealedPortals.sealForTesting(Set.of(Blocks.NETHER_PORTAL), Set.of());
            helper.setBlock(OPENING, Blocks.NETHER_PORTAL);
            helper.assertBlockNotPresent(Blocks.NETHER_PORTAL, OPENING);
        } finally {
            SealedPortals.rebuild(helper.getLevel().getServer());
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void sealedPortalEntityCannotJoin(GameTestHelper helper) {
        try {
            SealedPortals.sealForTesting(Set.of(), Set.of(EntityType.ARMOR_STAND));
            helper.spawn(EntityType.ARMOR_STAND, OPENING);
            helper.assertEntityNotPresent(EntityType.ARMOR_STAND);
        } finally {
            SealedPortals.rebuild(helper.getLevel().getServer());
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void vanillaPortalsAreNeverSealed(GameTestHelper helper) {
        SealedPortals.rebuild(helper.getLevel().getServer());
        for (Block b : List.of(Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.END_GATEWAY)) {
            check(helper, !SealedPortals.isSealed(b), b + " is sealed");
        }
        helper.setBlock(OPENING, Blocks.NETHER_PORTAL);
        helper.assertBlockPresent(Blocks.NETHER_PORTAL, OPENING);
        helper.succeed();
    }

    // ------------------------------------------------------------------ key names

    /** A key is named after the dimension it is made in: "End Key", "Twilight Forest Key". */
    @GameTest(template = EMPTY)
    public static void keyIsNamedAfterItsDimension(GameTestHelper helper) {
        check(helper, "End".equals(nameArgument(testKey())), "the End's key is named after " + nameArgument(testKey()));
        String modded = KeyItem.shortName(ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest")).getString();
        check(helper, "Twilight Forest".equals(modded), "a modded dimension's key is named after " + modded);
        helper.succeed();
    }

    /** Where a key leads reads ??? until the player has been to the key's own dimension; revealChain shows it always. */
    @GameTest(template = EMPTY)
    public static void destinationShowsOnceTheKeysDimensionIsVisited(GameTestHelper helper) {
        KeyData data = testKey().get(ModRegistries.KEY_DATA.get());
        boolean before = KeyItem.revealAll;
        try {
            KeyItem.revealAll = false;
            check(helper, "???".equals(KeyItem.destinationName(data, id -> false).getString()), "the destination shows before visiting the End");
            String seen = KeyItem.destinationName(data, id -> id.equals(Level.END.location())).getString();
            check(helper, "Overworld".equals(seen), "after visiting the End, the destination reads " + seen);
            KeyItem.revealAll = true;
            check(helper, !"???".equals(KeyItem.destinationName(data, id -> false).getString()), "revealChain did not show the destination");
        } finally {
            KeyItem.revealAll = before;
        }
        helper.succeed();
    }

    /** A dimension's key ingredients come from its own mod; other items only when that mod has none. */
    @GameTest(template = EMPTY)
    public static void ingredientsComeFromTheDimensionsMod(GameTestHelper helper) {
        ResourceLocation dim = ResourceLocation.fromNamespaceAndPath("somemod", "somewhere");
        Candidate own = new Candidate(ResourceLocation.fromNamespaceAndPath("somemod", "relic"), "", 0.02);
        Candidate vanilla = new Candidate(ResourceLocation.withDefaultNamespace("diamond"), "", 0.02);
        check(helper, WorldMaterials.ownMod(List.of(vanilla, own), dim).equals(List.of(own)), "another mod's item can still be drawn");
        check(helper, WorldMaterials.ownMod(List.of(vanilla), dim).equals(List.of(vanilla)), "a mod without items of its own got no ingredient");
        helper.succeed();
    }

    // ------------------------------------------------------------------ atlas progress

    /** Arriving in a dimension records it (through the vanilla dimension-change triggers). */
    @GameTest(template = EMPTY)
    public static void arrivalIsRecorded(GameTestHelper helper) {
        if (SeeThrough.present()) { // Immersive Portals sends its own packets on the trip, which a test player can't take
            helper.succeed();
            return;
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("no Nether");
        player.changeDimension(new DimensionTransition(nether, new Vec3(0.5, 100, 0.5), Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
        check(helper, player.level() == nether, "the test player did not reach the Nether");
        check(helper, PlayerProgress.visited(player).contains(Level.NETHER.location()), "arriving in the Nether was not recorded");
        player.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ see-through (Immersive Portals)

    /**
     * With Immersive Portals installed: lighting builds a same-size twin on the other side and covers both openings
     * with see-through portals; lighting again replaces them (left-overs over there are dropped once loaded); breaking
     * one frame removes them all and leaves the other side a normal portal. Passes trivially without the mod.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void seeThroughPairLinksAndUnlinks(GameTestHelper helper) throws ReflectiveOperationException {
        if (!SeeThrough.enabled()) {
            helper.succeed();
            return;
        }
        ServerLevel here = helper.getLevel();
        ServerLevel nether = here.getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("no Nether");
        Block frameBlock = endFrame(helper);
        frame(helper, frameBlock, Direction.Axis.X, 3, 4, true);
        FrameShape shape = find(helper, OPENING, frameBlock).orElseThrow(() -> new GameTestAssertException("frame not found"));
        shape.fill(here, Level.END, Level.NETHER);
        PortalTravel.linkSeeThrough(here, shape);
        check(helper, seeThroughFaces(here, shape).size() == 2, "expected 2 see-through faces here");

        // Again: the faces here are replaced; any over there that can't be reached yet are now left-overs.
        PortalTravel.linkSeeThrough(here, shape);
        List<Entity> faces = seeThroughFaces(here, shape);
        check(helper, faces.size() == 2, "expected 2 see-through faces here after lighting again, found " + faces.size());
        check(helper, faces.stream().allMatch(SeeThrough::isCurrent), "the faces here don't match their opening");
        check(helper, allSeeThrough(here, shape, true), "the portal blocks here are not marked see-through");

        Vec3 dest = (Vec3) faces.get(0).getClass().getMethod("getDestPos").invoke(faces.get(0));
        FrameShape twin = FrameShape.ofPortal(nether, BlockPos.containing(dest))
                .orElseThrow(() -> new GameTestAssertException("no portal at the other side " + dest));
        check(helper, twin.sameSize(shape), "the twin is " + twin + ", not the same size as " + shape);
        check(helper, allSeeThrough(nether, twin, true), "the twin's blocks are not marked see-through");

        ChunkPos twinChunk = new ChunkPos(twin.bottomLeft());
        // Keep the twin's chunk loaded so its entities come into play, as a player going there would (a full chunk is
        // enough; forcing it would wait for the ring around it to generate).
        nether.getChunkSource().addRegionTicket(TicketType.FORCED, twinChunk, 0, twinChunk);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    List<Entity> stay = seeThroughFaces(here, shape);
                    check(helper, stay.size() == 2 && stay.stream().allMatch(SeeThrough::isCurrent), "the faces here didn't last: " + stay.size());
                    List<Entity> there = seeThroughFaces(nether, twin);
                    check(helper, there.size() == 2 && there.stream().allMatch(SeeThrough::isCurrent),
                            "expected the 2 current faces in the Nether, found " + there.size());
                })
                .thenExecute(() -> helper.setBlock(OPENING.west().above(), Blocks.AIR)) // break the frame: the portal here collapses
                .thenWaitUntil(() -> {
                    check(helper, seeThroughFaces(here, shape).isEmpty(), "see-through faces left here");
                    check(helper, seeThroughFaces(nether, twin).isEmpty(), "see-through faces left in the Nether");
                    check(helper, FrameShape.ofPortal(nether, twin.bottomLeft()).isPresent(), "the twin should stay lit");
                    check(helper, allSeeThrough(nether, twin, false), "the twin should be a normal portal again");
                })
                .thenExecute(() -> nether.getChunkSource().removeRegionTicket(TicketType.FORCED, twinChunk, 0, twinChunk))
                .thenSucceed();
    }

    /**
     * Going through a portal builds its twin at the same size; once that side is broken, going through again repairs
     * and relights it in place instead of building another frame.
     */
    @GameTest(template = EMPTY)
    public static void aLonePortalRepairsItsTwin(GameTestHelper helper) {
        ServerLevel here = helper.getLevel();
        ServerLevel nether = here.getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("no Nether");
        Block frameBlock = endFrame(helper);
        frame(helper, frameBlock, Direction.Axis.X, 3, 4, true);
        FrameShape shape = find(helper, OPENING, frameBlock).orElseThrow(() -> new GameTestAssertException("frame not found"));
        shape.fill(here, Level.NETHER, Level.NETHER); // a link of its own: other tests' portals nearby don't match

        FrameShape twin = travel(here, shape, nether);
        check(helper, twin.sameSize(shape), "the twin is " + twin + ", not the same size as " + shape);

        // Break this side, then come back from the other side.
        helper.setBlock(OPENING.west().above(), Blocks.AIR);
        check(helper, FrameShape.ofPortal(here, shape.bottomLeft()).isEmpty(), "the portal here should have collapsed");
        FrameShape back = travel(nether, twin, here);
        check(helper, back.equals(shape), "coming back built " + back + " instead of repairing " + shape);
        helper.assertBlockPresent(frameBlock, OPENING.west().above());
        check(helper, travel(here, shape, nether).equals(twin), "going again found another twin");
        helper.succeed();
    }

    /** Where a pig standing in {@code shape} would come out, as an opening on the other side. */
    private static FrameShape travel(ServerLevel level, FrameShape shape, ServerLevel target) {
        Pig pig = EntityType.PIG.create(level);
        if (pig == null) throw new GameTestAssertException("no pig");
        pig.moveTo(shape.center());
        DimensionTransition transition = ((PortalBlock) ModRegistries.PORTAL.get()).getPortalDestination(level, pig, shape.bottomLeft());
        if (transition == null || transition.newLevel() != target) throw new GameTestAssertException("no way through " + shape);
        return FrameShape.ofPortal(target, BlockPos.containing(transition.pos()))
                .orElseThrow(() -> new GameTestAssertException("no portal where " + shape + " leads: " + transition.pos()));
    }

    /**
     * With Immersive Portals installed: a frame broken and lit again joins its old twin instead of building another,
     * from either side. Passes trivially without the mod.
     */
    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void relightingFindsTheTwin(GameTestHelper helper) {
        if (!SeeThrough.enabled()) {
            helper.succeed();
            return;
        }
        ServerLevel here = helper.getLevel();
        ServerLevel nether = here.getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("no Nether");
        Block frameBlock = endFrame(helper);
        frame(helper, frameBlock, Direction.Axis.X, 2, 3, true);
        FrameShape shape = find(helper, OPENING, frameBlock).orElseThrow(() -> new GameTestAssertException("frame not found"));
        shape.fill(here, Level.END, Level.NETHER);
        PortalTravel.linkSeeThrough(here, shape);
        FrameShape twin = otherSide(here, shape, nether);

        // Break this side and light it again.
        helper.setBlock(OPENING.west().above(), Blocks.AIR);
        check(helper, FrameShape.ofPortal(here, shape.bottomLeft()).isEmpty(), "the portal here should have collapsed");
        helper.setBlock(OPENING.west().above(), frameBlock);
        shape.fill(here, Level.END, Level.NETHER);
        PortalTravel.linkSeeThrough(here, shape);
        FrameShape again = otherSide(here, shape, nether);
        check(helper, again.bottomLeft().equals(twin.bottomLeft()), "lighting again built " + again + " instead of joining " + twin);

        // Break the twin and light it again: it joins this side.
        BlockPos twinFrame = twin.bottomLeft().relative(FrameShape.rightOf(twin.axis()).getOpposite()).above();
        BlockState twinFrameState = nether.getBlockState(twinFrame);
        nether.setBlockAndUpdate(twinFrame, Blocks.AIR.defaultBlockState());
        check(helper, FrameShape.ofPortal(nether, twin.bottomLeft()).isEmpty(), "the twin should have collapsed");
        nether.setBlockAndUpdate(twinFrame, twinFrameState);
        twin.fill(nether, Level.END, here.dimension());
        PortalTravel.linkSeeThrough(nether, twin);
        // Read from this side: the Nether's new faces may sit in a chunk whose entities aren't loaded yet.
        List<Entity> faces = seeThroughFaces(here, shape);
        check(helper, faces.size() == 2 && faces.stream().allMatch(SeeThrough::isCurrent), "lighting the twin again didn't join " + shape);
        FrameShape back = otherSide(here, shape, nether);
        check(helper, back.bottomLeft().equals(twin.bottomLeft()), "lighting the twin again joined " + back + " instead of " + twin);
        helper.succeed();
    }

    /** The opening the see-through faces of {@code shape} lead to. */
    private static FrameShape otherSide(ServerLevel level, FrameShape shape, ServerLevel target) {
        List<Entity> faces = seeThroughFaces(level, shape);
        if (faces.isEmpty()) throw new GameTestAssertException("no see-through faces at " + shape);
        try {
            Vec3 dest = (Vec3) faces.get(0).getClass().getMethod("getDestPos").invoke(faces.get(0));
            return FrameShape.ofPortal(target, BlockPos.containing(dest)).orElseThrow(() -> new GameTestAssertException("no portal at " + dest));
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("can't read the destination: " + e);
        }
    }

    private static List<Entity> seeThroughFaces(ServerLevel level, FrameShape shape) {
        return level.getEntities((Entity) null, shape.plane().inflate(1), e -> e.isAlive() && e.getTags().contains("chained_dimensions_portal"));
    }

    private static boolean allSeeThrough(ServerLevel level, FrameShape shape, boolean expected) {
        return shape.positions().stream().allMatch(p -> level.getBlockEntity(p) instanceof PortalBlockEntity be && be.isSeeThrough() == expected);
    }

    // ------------------------------------------------------------------ keys as weapons

    /** A key is a netherite sword, plus 1.5 attack damage and 0.2 attack speed per tier. */
    @GameTest(template = EMPTY)
    public static void keyStatsGrowWithTier(GameTestHelper helper) {
        for (int tier : new int[]{1, 3}) {
            ItemStack key = testKey();
            KeyData data = key.get(ModRegistries.KEY_DATA.get());
            key.set(ModRegistries.KEY_DATA.get(), new KeyData(data.source(), data.target(), data.creatureItem(), data.lootItem(), tier));
            double damage = modifier(key, Attributes.ATTACK_DAMAGE), speed = modifier(key, Attributes.ATTACK_SPEED);
            // Shown in the tooltip as 1 + damage and 4 + speed: 8 and 1.6 for a netherite sword.
            check(helper, Math.abs(damage - (7 + 1.5 * tier)) < 1e-6, "tier " + tier + " damage modifier is " + damage);
            check(helper, Math.abs(speed - (-2.4 + 0.2 * tier)) < 1e-6, "tier " + tier + " speed modifier is " + speed);
        }
        ItemStack key = testKey();
        check(helper, key.is(ItemTags.SWORDS), "a key should be a sword");
        check(helper, key.getMaxDamage() == 32, "a key should last as long as a golden sword, not " + key.getMaxDamage());
        check(helper, key.has(DataComponents.FIRE_RESISTANT), "a key should survive lava, like netherite");
        check(helper, key.canPerformAction(ItemAbilities.SWORD_SWEEP), "a key should sweep like a sword");
        helper.succeed();
    }

    private static double modifier(ItemStack stack, Holder<Attribute> attribute) {
        double[] total = {0};
        stack.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (a, m) -> {
            if (a.equals(attribute)) total[0] += m.amount();
        });
        return total[0];
    }

    // ------------------------------------------------------------------ dimensional chests

    /**
     * A dimensional chest stays locked to any other key, and unbreakable; its own dimension's key unlocks it for 1
     * durability and fills it with 2-3 rare creature drops and 2-3 rare chest items of that dimension.
     */
    @GameTest(template = EMPTY)
    public static void chestOpensOnlyWithItsKey(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(OPENING);
        level.setBlockAndUpdate(pos, ModRegistries.DIMENSIONAL_CHEST.get().defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof DimensionalChestBlockEntity chest)) throw new GameTestAssertException("no chest");
        chest.setDimension(Level.END);
        ServerPlayer player = FakePlayerFactory.getMinecraft(level); // a test player can't take Immersive Portals' packets
        check(helper, level.getBlockState(pos).getDestroySpeed(level, pos) >= 0
                && level.getBlockState(pos).getDestroyProgress(player, level, pos) == 0, "a locked chest can be broken");

        ItemStack wrong = testKey();
        KeyData data = wrong.get(ModRegistries.KEY_DATA.get());
        wrong.set(ModRegistries.KEY_DATA.get(), new KeyData(Level.NETHER.location(), data.target(), data.creatureItem(), data.lootItem(), 1));
        use(level, pos, player, wrong);
        check(helper, chest.isLocked(), "another dimension's key opened the chest");
        check(helper, wrong.getDamageValue() == 0, "a key that doesn't fit was worn down");

        ItemStack key = testKey();
        use(level, pos, player, key);
        check(helper, !chest.isLocked(), "the chest's own key did not open it");
        check(helper, key.getDamageValue() == 1, "unlocking should cost the key 1 durability, not " + key.getDamageValue());

        MaterialPools pools = Chain.pools(Level.END);
        DimensionProfile profile = Chain.profile(Level.END);
        if (pools != null && profile != null) {
            List<Item> recipe = List.of(profile.creatureItem(), profile.lootItem());
            // Each kind gives 2 or 3 items; a kind with nothing but the key's ingredients leaves its share to the other.
            boolean any = false;
            for (List<Candidate> pool : List.of(pools.creatureDrops(), pools.rareLoot())) {
                any |= pool.stream().anyMatch(c -> !recipe.contains(BuiltInRegistries.ITEM.get(c.item())));
            }
            int expectedMin = any ? 2 * ChestLoot.MIN_EACH : 0, expectedMax = any ? 2 * ChestLoot.MAX_EACH : 0;
            List<ResourceLocation> all = new ArrayList<>();
            pools.creatureDrops().forEach(c -> all.add(c.item()));
            pools.rareLoot().forEach(c -> all.add(c.item()));
            int total = 0;
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (stack.isEmpty()) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (!all.contains(id)) throw new GameTestAssertException("the chest holds " + id + ", not loot of the End");
                if (recipe.contains(stack.getItem())) throw new GameTestAssertException("the chest holds " + id + ", an ingredient of its key");
                total++;
            }
            check(helper, total >= expectedMin && total <= expectedMax,
                    "the chest holds " + total + " items, expected " + expectedMin + " to " + expectedMax);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.succeed();
    }

    /**
     * A dimension without creatures (or without chests) makes its key of two items of the other kind; one with fewer
     * than two items, or no frame block, can't make a key and is left out of the chain.
     */
    @GameTest(template = EMPTY)
    public static void keysFallBackOnTwoOfAKind(GameTestHelper helper) {
        ResourceLocation dim = ResourceLocation.fromNamespaceAndPath("testplanet", "moon");
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dim);
        List<ResourceLocation> frames = List.of(BuiltInRegistries.BLOCK.getKey(Blocks.END_STONE));
        List<Candidate> chests = List.of(new Candidate(BuiltInRegistries.ITEM.getKey(Items.DIAMOND), "testplanet:chests/base", 0.02),
                new Candidate(BuiltInRegistries.ITEM.getKey(Items.EMERALD), "testplanet:chests/base", 0.02));
        List<Candidate> one = List.of(chests.get(0));

        MaterialPools noCreatures = new MaterialPools(dim, List.of(), chests, frames);
        check(helper, WorldMaterials.canMakeKey(noCreatures, dim), "two chest items should make a key");
        check(helper, WorldMaterials.canMakeKey(new MaterialPools(dim, chests, List.of(), frames), dim), "two creature drops should make a key");
        check(helper, !WorldMaterials.canMakeKey(new MaterialPools(dim, List.of(), one, frames), dim), "a single item can't make a key");
        check(helper, !WorldMaterials.canMakeKey(new MaterialPools(dim, List.of(), chests, List.of()), dim), "no frame block, no key");

        DimensionProfile p = new WorldMaterials().draw(List.of(key), Map.of(key, noCreatures), 42L, false).get(key);
        check(helper, p != null && p.isComplete(), "no key drawn from two chest items: " + p);
        check(helper, Set.of(p.creatureItem(), p.lootItem()).equals(Set.of(Items.DIAMOND, Items.EMERALD)), "the key should take both chest items: " + p);
        helper.succeed();
    }

    /** The Master Key: a tier 1 key's stats, no wear, every chest, and any portal of the chain. */
    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void masterKeyOpensEverything(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack master = new ItemStack(ModRegistries.MASTER_KEY.get());
        check(helper, Math.abs(modifier(master, Attributes.ATTACK_DAMAGE) - 8.5) < 1e-6
                && Math.abs(modifier(master, Attributes.ATTACK_SPEED) - (-2.2)) < 1e-6, "the master key should fight like a tier 1 key");
        check(helper, !master.isDamageableItem(), "the master key should never wear out");
        check(helper, master.is(ItemTags.SWORDS), "the master key should be a sword");

        // Every dimension's chest, even one without a key of its own.
        BlockPos pos = helper.absolutePos(OPENING);
        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        for (ResourceKey<Level> dimension : List.of(Level.END, Level.NETHER)) {
            level.setBlockAndUpdate(pos, ModRegistries.DIMENSIONAL_CHEST.get().defaultBlockState());
            if (!(level.getBlockEntity(pos) instanceof DimensionalChestBlockEntity chest)) throw new GameTestAssertException("no chest");
            chest.setDimension(dimension);
            use(level, pos, player, master);
            check(helper, !chest.isLocked(), "the master key did not open a chest of " + dimension.location());
            chest.clearContent();
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(helper, master.getDamageValue() == 0, "opening chests wore the master key down");

        // Outside the chain too: a frame of the End's block in the Overworld leads to the End's next dimension.
        DimensionProfile endProfile = Chain.profile(Level.END);
        if (endProfile != null && Chain.hasKey(Level.END)) {
            frame(helper, endProfile.frame(), Direction.Axis.X, 2, 3, true);
            InteractionResult result = useOn(level, helper.absolutePos(OPENING.below()), master);
            check(helper, result == InteractionResult.CONSUME && level.getBlockEntity(helper.absolutePos(OPENING)) instanceof PortalBlockEntity portal
                    && Chain.next(Level.END).orElseThrow().equals(portal.destination()), "the master key did not light a portal in the Overworld");
        }

        // In the End, a frame of the End's block opens the way to the next dimension.
        ServerLevel end = level.getServer().getLevel(Level.END);
        DimensionProfile profile = Chain.profile(Level.END);
        if (end != null && profile != null && Chain.hasKey(Level.END)) {
            Block frameBlock = profile.frame();
            BlockPos base = new BlockPos(3200, 100, 3200); // the void, far from the islands
            end.getChunk(base);
            List<BlockPos> blocks = new ArrayList<>();
            for (int dx = -1; dx <= 2; dx++) {
                for (int dy = -1; dy <= 3; dy++) {
                    BlockPos p = base.offset(dx, dy, 0);
                    blocks.add(p);
                    boolean edge = dx == -1 || dx == 2 || dy == -1 || dy == 3;
                    end.setBlockAndUpdate(p, edge ? frameBlock.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
            InteractionResult result = useOn(end, base.below(), master);
            boolean lit = end.getBlockEntity(base) instanceof PortalBlockEntity portal
                    && Chain.next(Level.END).orElseThrow().equals(portal.destination());
            for (BlockPos p : blocks) end.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            check(helper, result == InteractionResult.CONSUME && lit, "the master key did not light the End's portal");
            check(helper, master.getDamageValue() == 0, "lighting a portal wore the master key down");
        }
        helper.succeed();
    }

    /** Uses {@code stack} on the top face of {@code pos} in {@code level}, with no player. */
    private static InteractionResult useOn(ServerLevel level, BlockPos pos, ItemStack stack) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return stack.getItem().useOn(new UseOnContext(level, null, InteractionHand.MAIN_HAND, stack, hit) {});
    }

    /** Chests are structures: /locate finds them in a chain dimension with a key, and nowhere else. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void dimensionalChestsCanBeLocated(GameTestHelper helper) {
        ServerLevel overworld = helper.getLevel().getServer().overworld();
        ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        if (end == null || !Chain.hasKey(Level.END)) {
            helper.succeed();
            return;
        }
        HolderSet<Structure> chests = HolderSet.direct(overworld.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(ChainedDimensions.MODID, "dimensional_chest"))));
        var inEnd = end.getChunkSource().getGenerator().findNearestMapStructure(end, chests, BlockPos.ZERO, 24, false);
        check(helper, inEnd != null, "no dimensional chest found near the End's main island");
        // Each dimension picks its own candidate chunks: two dimensions must not share their layout.
        int same = 0, either = 0;
        for (int cx = 0; cx < 32; cx++) {
            for (int cz = 0; cz < 32; cz++) {
                ChunkPos chunk = new ChunkPos(cx, cz);
                boolean a = DimensionalChestStructure.chosen(DimensionalChestStructure.random(42L, Level.END.location(), chunk), 0.25F);
                boolean b = DimensionalChestStructure.chosen(DimensionalChestStructure.random(42L, Level.NETHER.location(), chunk), 0.25F);
                if (a || b) either++;
                if (a && b) same++;
            }
        }
        check(helper, either > 0 && same * 2 < either, "two dimensions share their chests' layout (" + same + " of " + either + ")");
        var inOverworld = overworld.getChunkSource().getGenerator().findNearestMapStructure(overworld, chests, BlockPos.ZERO, 12, false);
        check(helper, inOverworld == null, "a dimensional chest was found in the Overworld, which is not in the chain");
        helper.succeed();
    }

    private static void use(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, hit);
    }

    // ------------------------------------------------------------------ helpers

    private static ItemStack testKey() {
        ItemStack key = new ItemStack(ModRegistries.KEY.get());
        key.set(ModRegistries.KEY_DATA.get(), new KeyData(Level.END.location(), Level.OVERWORLD.location(),
                BuiltInRegistries.ITEM.getKey(Items.DRAGON_BREATH), BuiltInRegistries.ITEM.getKey(Items.ELYTRA), 1));
        return key;
    }

    /** The destination shown in "Key to %s" (the server has no mod translations, so read the argument). */
    private static String nameArgument(ItemStack key) {
        Component name = key.getHoverName();
        if (!(name.getContents() instanceof TranslatableContents t) || t.getArgs().length == 0) return name.getString();
        Object arg = t.getArgs()[0];
        return arg instanceof Component c ? c.getString() : String.valueOf(arg);
    }

    /** Builds a frame around an opening of {@code width} x {@code height} whose bottom-left block is {@link #OPENING}. */
    private static void frame(GameTestHelper helper, Block block, Direction.Axis axis, int width, int height, boolean corners) {
        Direction right = FrameShape.rightOf(axis);
        for (int w = -1; w <= width; w++) {
            for (int h = -1; h <= height; h++) {
                boolean sideW = w == -1 || w == width, sideH = h == -1 || h == height;
                if (!sideW && !sideH) continue;
                if (sideW && sideH && !corners) continue;
                helper.setBlock(OPENING.above(h).relative(right, w), block);
            }
        }
    }

    private static List<BlockPos> opening(Direction.Axis axis, int width, int height) {
        Direction right = FrameShape.rightOf(axis);
        List<BlockPos> list = new ArrayList<>();
        for (int w = 0; w < width; w++) {
            for (int h = 0; h < height; h++) list.add(OPENING.above(h).relative(right, w));
        }
        return list;
    }

    private static Optional<FrameShape> find(GameTestHelper helper, BlockPos inside, Block frame) {
        return FrameShape.find(helper.getLevel(), helper.absolutePos(inside), frame);
    }

    /** The End's frame block in this world: portals linked to the End only stand in a frame of it. */
    private static Block endFrame(GameTestHelper helper) {
        DimensionProfile profile = Chain.profile(Level.END);
        if (profile == null || profile.frameBlock() == null) throw new GameTestAssertException("the End has no frame block");
        return profile.frame();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private ChainedDimensionsGameTests() {}
}
