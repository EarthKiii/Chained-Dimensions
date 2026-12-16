package dev.chaineddimensions.portal;

import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.registry.ModRegistries;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Remembers which link a portal block belongs to (the lower dimension of the pair it connects) and the two key
 * ingredients of that link, which clients use to colour the portal.
 */
public class PortalBlockEntity extends BlockEntity {
    @Nullable
    private ResourceKey<Level> link;
    /** Where this portal leads. Null on portals made before this was stored: see {@link #destination(Level)}. */
    @Nullable
    private ResourceKey<Level> destination;
    @Nullable
    private ResourceLocation creatureItem, lootItem;
    /**
     * Non-zero: covered by Immersive Portals portals carrying this link id (they draw the view and move entities, this
     * block only frames it). Portals with another id are left over from an older link and get removed.
     */
    private long seeThrough;
    /** The opening on the other side this one was last joined to, in the destination: found again, or rebuilt there. */
    @Nullable
    private FrameShape twin;

    public PortalBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.PORTAL_BE.get(), pos, state);
    }

    @Nullable
    public ResourceKey<Level> link() {
        return link;
    }

    /** Where this portal leads from {@code here}: the stored destination, or for older portals the other end of its link. */
    @Nullable
    public ResourceKey<Level> destination(ResourceKey<Level> here) {
        if (destination != null) return destination;
        if (link == null) return null;
        return here.equals(link) ? Chain.next(link).orElse(null) : link;
    }

    @Nullable
    public ResourceLocation creatureItem() {
        return creatureItem;
    }

    @Nullable
    public ResourceLocation lootItem() {
        return lootItem;
    }

    public boolean isSeeThrough() {
        return seeThrough != 0;
    }

    /** The id of the see-through link, 0 for none. */
    public long seeThroughId() {
        return seeThrough;
    }

    public void setSeeThrough(long seeThrough) {
        if (this.seeThrough == seeThrough) return;
        this.seeThrough = seeThrough;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Nullable
    public FrameShape twin() {
        return twin;
    }

    public void setTwin(FrameShape twin) {
        if (twin.equals(this.twin)) return;
        this.twin = twin;
        setChanged();
    }

    public void setLink(ResourceKey<Level> link, ResourceKey<Level> destination, @Nullable ResourceLocation creatureItem, @Nullable ResourceLocation lootItem) {
        this.link = link;
        this.destination = destination;
        this.creatureItem = creatureItem;
        this.lootItem = lootItem;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (link != null) tag.putString("link", link.location().toString());
        if (destination != null) tag.putString("destination", destination.location().toString());
        if (creatureItem != null) tag.putString("creature_item", creatureItem.toString());
        if (lootItem != null) tag.putString("loot_item", lootItem.toString());
        if (seeThrough != 0) tag.putLong("see_through", seeThrough);
        if (twin != null) {
            BlockPos p = twin.bottomLeft();
            tag.putIntArray("twin", new int[]{p.getX(), p.getY(), p.getZ(), twin.axis() == Direction.Axis.Z ? 1 : 0, twin.width(), twin.height()});
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = read(tag, "link");
        link = id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
        ResourceLocation dest = read(tag, "destination");
        destination = dest == null ? null : ResourceKey.create(Registries.DIMENSION, dest);
        creatureItem = read(tag, "creature_item");
        lootItem = read(tag, "loot_item");
        seeThrough = tag.getLong("see_through");
        int[] t = tag.getIntArray("twin");
        twin = t.length == 6 ? new FrameShape(t[3] == 1 ? Direction.Axis.Z : Direction.Axis.X, new BlockPos(t[0], t[1], t[2]), t[4], t[5]) : null;
    }

    @Nullable
    private static ResourceLocation read(CompoundTag tag, String key) {
        String s = tag.getString(key);
        return s.isEmpty() ? null : ResourceLocation.tryParse(s);
    }

    // Sent to clients when the chunk loads and when the block changes, for the colours.
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
