package dev.chaineddimensions.chest;

import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.item.MasterKeyItem;
import dev.chaineddimensions.registry.ModRegistries;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A dimensional chest: locked until its dimension's key is used on it, then filled with that dimension's best loot and
 * used like a chest. The lid opens and closes like a chest's.
 */
public class DimensionalChestBlockEntity extends BaseContainerBlockEntity implements LidBlockEntity {
    public static final int SIZE = 27;
    private static final int EVENT_OPEN_COUNT = 1;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private boolean locked = true;
    /** The dimension whose key opens it; null for the one it stands in (as generated). */
    @Nullable
    private ResourceKey<Level> dimension;

    private final ChestLidController lid = new ChestLidController();
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            sound(level, pos, SoundEvents.CHEST_OPEN);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            sound(level, pos, SoundEvents.CHEST_CLOSE);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int before, int count) {
            level.blockEvent(pos, state.getBlock(), EVENT_OPEN_COUNT, count);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.getContainer() == DimensionalChestBlockEntity.this;
        }
    };

    public DimensionalChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.DIMENSIONAL_CHEST_BE.get(), pos, state);
    }

    /** The dimension whose key opens this chest, and whose loot it holds. */
    public ResourceKey<Level> dimension() {
        if (dimension != null) return dimension;
        return level != null ? level.dimension() : Level.END;
    }

    public void setDimension(ResourceKey<Level> dimension) {
        this.dimension = dimension;
        setChanged();
    }

    public boolean isLocked() {
        return locked;
    }

    /** Whether {@code key} is this chest's dimension's key. */
    public boolean opensWith(ItemStack key) {
        if (key.getItem() instanceof MasterKeyItem) return true;
        var data = key.get(ModRegistries.KEY_DATA.get());
        return key.getItem() instanceof KeyItem && data != null && data.source().equals(dimension().location());
    }

    /** Unlocks the chest and fills it with its dimension's loot. */
    public void unlock(ServerLevel level) {
        if (!locked) return;
        locked = false;
        ChestLoot.fill(items, dimension(), level.random);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        level.playSound(null, worldPosition, SoundEvents.VAULT_OPEN_SHUTTER, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    // ---------------------------------------------------------------- container

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    /** Nothing goes in while it is locked (hoppers included). */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return !locked;
    }

    @Override
    public boolean canOpen(Player player) {
        return !locked && super.canOpen(player);
    }

    /** "Twilight Forest Chest". */
    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.chained_dimensions.chest", KeyItem.shortName(dimension().location()));
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return ChestMenu.threeRows(id, inventory, this);
    }

    // ---------------------------------------------------------------- lid

    @Override
    public void startOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.incrementOpeners(player, getLevel(), getBlockPos(), getBlockState());
    }

    @Override
    public void stopOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.decrementOpeners(player, getLevel(), getBlockPos(), getBlockState());
    }

    /** Called by the block's scheduled tick, which the openers counter asks for while the chest is open. */
    public void recheckOpen() {
        if (!remove) openers.recheckOpeners(getLevel(), getBlockPos(), getBlockState());
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == EVENT_OPEN_COUNT) {
            lid.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, DimensionalChestBlockEntity chest) {
        chest.lid.tickLid();
    }

    @Override
    public float getOpenNess(float partialTicks) {
        return lid.getOpenness(partialTicks);
    }

    private static void sound(Level level, BlockPos pos, SoundEvent sound) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
    }

    // ---------------------------------------------------------------- save and sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putBoolean("locked", locked);
        if (dimension != null) tag.putString("dimension", dimension.location().toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        locked = tag.getBoolean("locked");
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("dimension"));
        dimension = id == null || tag.getString("dimension").isEmpty() ? null : ResourceKey.create(Registries.DIMENSION, id);
    }

    /** Clients need the dimension (for the colours), not the contents. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("locked", locked);
        if (dimension != null) tag.putString("dimension", dimension.location().toString());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
