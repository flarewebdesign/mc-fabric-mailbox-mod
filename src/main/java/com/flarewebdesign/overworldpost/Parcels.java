package com.flarewebdesign.overworldpost;

import com.flarewebdesign.overworldpost.mixin.MailMessageAccessor;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.Optional;

/** Fabric Mail must still be able to pop a single usable vanilla item after uninstall. */
final class Parcels {
    static final String LEGACY = "overworld_post_items";
    private static final String COUNT = "overworld_post:parcel_v1";

    private Parcels() {}

    static Optional<CompoundTag> pack(HolderLookup.Provider registries, List<ItemStack> stacks) {
        if (stacks.isEmpty()) return Optional.of(new CompoundTag());
        if (stacks.size() > Letter.SLOTS || stacks.stream().anyMatch(ItemStack::isEmpty))
            return Optional.empty();
        ItemStack parcel = stacks.getFirst();
        if (stacks.size() > 1) {
            parcel = new ItemStack(Items.CHEST);
            var marker = new CompoundTag();
            marker.putInt(COUNT, stacks.size());
            parcel.set(DataComponents.CUSTOM_DATA, CustomData.of(marker));
            parcel.set(
                    DataComponents.CUSTOM_NAME, Component.literal("Mail parcel (place to open)"));
            parcel.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(stacks));
        }
        return ItemStack.CODEC
                .encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), parcel)
                .result()
                .filter(CompoundTag.class::isInstance)
                .map(CompoundTag.class::cast)
                .filter(tag -> matches(stacks, unpack(registries, tag)));
    }

    private static boolean matches(List<ItemStack> expected, List<ItemStack> actual) {
        if (actual.size() != expected.size()) return false;
        for (int i = 0; i < expected.size(); i++)
            if (!ItemStack.matches(expected.get(i), actual.get(i))) return false;
        return true;
    }

    static List<ItemStack> unpack(HolderLookup.Provider registries, CompoundTag tag) {
        if (tag.isEmpty()) return List.of();
        var ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        if (tag.contains(LEGACY)) {
            if (tag.size() != 1) return List.of();
            return ItemStack.CODEC
                    .listOf(2, Letter.SLOTS)
                    .parse(ops, tag.get(LEGACY))
                    .result()
                    .orElse(List.of());
        }
        var stack = ItemStack.CODEC.parse(ops, tag).result().orElse(ItemStack.EMPTY);
        if (stack.isEmpty()) return List.of();
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return List.of(stack);
        var marker = data.copyTag();
        if (!marker.contains(COUNT)) return List.of(stack);
        int count = marker.getIntOr(COUNT, 0);
        var contents = stack.get(DataComponents.CONTAINER);
        if (!stack.is(Items.CHEST)
                || stack.getCount() != 1
                || contents == null
                || count < 2
                || count > Letter.SLOTS) return List.of();
        var items = contents.itemCopies().toList();
        return items.size() == count && items.stream().noneMatch(ItemStack::isEmpty)
                ? items
                : List.of();
    }

    // Walk global storage, including offline players. Replace only verified round trips.
    static int migrate(HolderLookup.Provider registries) {
        int converted = 0;
        int failures = 0;
        for (var mail : Letter.storage().getMails()) {
            if (!mail.parcel().contains(LEGACY)) continue;
            var items = unpack(registries, mail.parcel());
            var replacement =
                    items.isEmpty() ? Optional.<CompoundTag>empty() : pack(registries, items);
            if (replacement.isEmpty()) {
                Post.LOGGER.error(
                        "Cannot convert parcel {}. Kept original data. Do not remove Overworld"
                                + " Post.",
                        mail.uuid());
                failures++;
                continue;
            }
            ((MailMessageAccessor) mail).overworld_post$setParcel(replacement.orElseThrow());
            converted++;
        }
        if (converted > 0) DataAccess.markGlobalDirty();
        Post.LOGGER.info("Legacy parcels converted: {}, unresolved: {}", converted, failures);
        return failures;
    }
}
