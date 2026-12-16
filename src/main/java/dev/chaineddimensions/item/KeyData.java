package dev.chaineddimensions.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Stored on a key stack.
 *
 * @param source       dimension whose materials made the key; the portal links {@code source} and the next dimension
 * @param target       next dimension in the chain at crafting time (display only)
 * @param creatureItem first ingredient, the creature drop (gives the first tint)
 * @param lootItem     second ingredient, the rare loot (gives the second tint)
 * @param tier         place of {@code source} in the chain, 1 for the End: the key's strength as a weapon
 */
public record KeyData(ResourceLocation source, ResourceLocation target, ResourceLocation creatureItem, ResourceLocation lootItem, int tier) {
    public static final Codec<KeyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("source").forGetter(KeyData::source),
            ResourceLocation.CODEC.fieldOf("target").forGetter(KeyData::target),
            ResourceLocation.CODEC.fieldOf("creature_item").forGetter(KeyData::creatureItem),
            ResourceLocation.CODEC.fieldOf("loot_item").forGetter(KeyData::lootItem),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(KeyData::tier)
    ).apply(i, KeyData::new));

    public static final StreamCodec<ByteBuf, KeyData> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, KeyData::source,
            ResourceLocation.STREAM_CODEC, KeyData::target,
            ResourceLocation.STREAM_CODEC, KeyData::creatureItem,
            ResourceLocation.STREAM_CODEC, KeyData::lootItem,
            ByteBufCodecs.VAR_INT, KeyData::tier,
            KeyData::new);
}
