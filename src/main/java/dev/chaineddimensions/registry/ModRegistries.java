package dev.chaineddimensions.registry;

import dev.chaineddimensions.chest.DimensionalChestPiece;
import dev.chaineddimensions.chest.DimensionalChestStructure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import com.google.common.collect.ImmutableSet;
import dev.chaineddimensions.ChainedDimensions;
import dev.chaineddimensions.guide.GuideItem;
import dev.chaineddimensions.guide.PlayerProgress;
import dev.chaineddimensions.guide.KnownChain;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.item.MasterKeyItem;
import dev.chaineddimensions.portal.PortalBlock;
import dev.chaineddimensions.portal.PortalBlockEntity;
import dev.chaineddimensions.recipe.KeyRecipe;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import java.util.function.Supplier;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRegistries {
    private static final String ID = ChainedDimensions.MODID;

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ID);
    public static final DeferredRegister<PoiType> POI_TYPES = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, ID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, ID);

    public static final DeferredBlock<PortalBlock> PORTAL = BLOCKS.register("portal", () -> new PortalBlock(
            BlockBehaviour.Properties.of()
                    .noCollission()
                    .strength(-1.0F)
                    .sound(SoundType.GLASS)
                    .lightLevel(state -> 11)
                    .pushReaction(PushReaction.BLOCK)
                    .noLootTable()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PortalBlockEntity>> PORTAL_BE =
            BLOCK_ENTITIES.register("portal", () -> BlockEntityType.Builder.of(PortalBlockEntity::new, PORTAL.get()).build(null));

    /** Locked until its dimension's key is used on it; no item: found in the world only. */
    public static final DeferredBlock<dev.chaineddimensions.chest.DimensionalChestBlock> DIMENSIONAL_CHEST = BLOCKS.register("dimensional_chest",
            () -> new dev.chaineddimensions.chest.DimensionalChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.5F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .noLootTable()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.chaineddimensions.chest.DimensionalChestBlockEntity>> DIMENSIONAL_CHEST_BE =
            BLOCK_ENTITIES.register("dimensional_chest", () -> BlockEntityType.Builder.of(dev.chaineddimensions.chest.DimensionalChestBlockEntity::new, DIMENSIONAL_CHEST.get()).build(null));

    public static final DeferredHolder<StructureType<?>, StructureType<DimensionalChestStructure>> DIMENSIONAL_CHEST_STRUCTURE =
            STRUCTURE_TYPES.register("dimensional_chest", () -> () -> DimensionalChestStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> DIMENSIONAL_CHEST_PIECE =
            STRUCTURE_PIECES.register("dimensional_chest", () -> DimensionalChestPiece::new);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<KeyData>> KEY_DATA =
            COMPONENTS.registerComponentType("key_data", b -> b.persistent(KeyData.CODEC).networkSynchronized(KeyData.STREAM_CODEC));

    public static final DeferredItem<KeyItem> KEY = ITEMS.register("key", () -> new KeyItem(new Item.Properties()));

    /** Creative only: no recipe. */
    public static final DeferredItem<MasterKeyItem> MASTER_KEY = ITEMS.register("master_key", () -> new MasterKeyItem(new Item.Properties()));

    public static final DeferredItem<GuideItem> GUIDE = ITEMS.register("guide", () -> new GuideItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<KeyRecipe>> KEY_RECIPE =
            RECIPE_SERIALIZERS.register("key", () -> new SimpleCraftingRecipeSerializer<>(KeyRecipe::new));

    public static final DeferredHolder<PoiType, PoiType> PORTAL_POI = POI_TYPES.register("portal",
            () -> new PoiType(ImmutableSet.copyOf(PORTAL.get().getStateDefinition().getPossibleStates()), 0, 1));

    /** Portal particle, tinted with one of the portal's two colours. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> PORTAL_PARTICLE = PARTICLES.register("portal",
            () -> new ParticleType<ColorParticleOption>(false) {
                @Override
                public MapCodec<ColorParticleOption> codec() {
                    return ColorParticleOption.codec(this);
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                    return ColorParticleOption.streamCodec(this);
                }
            });

    /** Per-player progress: atlas received, dimensions visited. Kept through death. */
    public static final Supplier<AttachmentType<PlayerProgress>> PROGRESS = ATTACHMENTS.register("progress",
            () -> AttachmentType.builder(() -> PlayerProgress.EMPTY).serialize(PlayerProgress.CODEC).copyOnDeath().build());

    /** The atlas, then one key per step of the current world's chain (sent by the server on join). */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.chained_dimensions"))
            .icon(() -> new ItemStack(GUIDE.get()))
            .displayItems((params, output) -> {
                output.accept(GUIDE.get());
                output.accept(MASTER_KEY.get());
                KnownChain.keys().forEach(output::accept);
            })
            .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        COMPONENTS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        POI_TYPES.register(modBus);
        TABS.register(modBus);
        ATTACHMENTS.register(modBus);
        PARTICLES.register(modBus);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
    }

    private ModRegistries() {}
}
