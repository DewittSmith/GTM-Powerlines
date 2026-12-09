package com.github.dewittsmith.gtm_powerlines.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.github.dewittsmith.gtm_powerlines.GTMPowerlines;

import javax.annotation.Nullable;

public record WireAttachment(ResourceKey<Level> dimension, BlockPos pos) {

    private static final String TAG_ATTACHMENT = GTMPowerlines.MOD_ID + ":wire_attachment";
    private static final String TAG_DIMENSION = "dimension";
    private static final String TAG_POS = "pos";

    public static @Nullable WireAttachment get(ItemStack stack) {
        var tag = stack.getTagElement(TAG_ATTACHMENT);
        if (tag == null || !tag.contains(TAG_POS, Tag.TAG_LONG) || !tag.contains(TAG_DIMENSION, Tag.TAG_STRING)) {
            return null;
        }

        var dimension = ResourceLocation.tryParse(tag.getString(TAG_DIMENSION));
        if (dimension == null) return null;
        return new WireAttachment(ResourceKey.create(Registries.DIMENSION, dimension),
                BlockPos.of(tag.getLong(TAG_POS)));
    }

    public static void set(ItemStack stack, Level level, BlockPos pos) {
        var tag = new CompoundTag();
        tag.putString(TAG_DIMENSION, level.dimension().location().toString());
        tag.putLong(TAG_POS, pos.asLong());
        stack.addTagElement(TAG_ATTACHMENT, tag);
    }

    public static void clear(ItemStack stack) {
        stack.removeTagKey(TAG_ATTACHMENT);
    }
}
