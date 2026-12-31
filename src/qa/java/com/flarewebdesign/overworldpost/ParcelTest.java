package com.flarewebdesign.overworldpost;

import static com.flarewebdesign.overworldpost.PostTest.*;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.List;
import java.util.UUID;

/** Checks parcel transfer, storage migration and recovery on a disposable server(). */
final class ParcelTest {
    private static final UUID OFFLINE = UUID.fromString("c7f8a2e5-54d2-4399-8502-cd21d00a23f3");

    private static List<ItemStack> contents() {
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.APPLE, 7))));
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        sword.setDamageValue(16);
        return List.of(
                box, new ItemStack(Items.DIAMOND, 64), sword, new ItemStack(Items.DIAMOND, 3));
    }

    private static MailMessage message(ServerPlayer sender, CompoundTag tag) {
        return new MailMessage(
                new NameAndId(sender.getGameProfile()), "Offline", OFFLINE, "Legacy fixture", tag);
    }

    static void leaveLegacyParcel(ServerPlayer sender) {
        var tag = new CompoundTag();
        tag.put(
                Parcels.LEGACY,
                ItemStack.CODEC
                        .listOf()
                        .encodeStart(
                                RegistryOps.create(NbtOps.INSTANCE, server().registryAccess()),
                                contents())
                        .getOrThrow());
        check(Letter.storage().addMail(message(sender, tag)), "offline legacy parcel queued");
        DataAccess.markGlobalDirty();
    }

    static void verifyOfflineMigration() {
        var mail =
                Letter.storage().getMails().stream()
                        .filter(m -> OFFLINE.equals(m.recipientId()))
                        .findFirst()
                        .orElseThrow();
        check(!mail.parcel().contains(Parcels.LEGACY), "migrated before offline player signed in");
        var migrated = mail.parcel();
        check(
                Parcels.migrate(server().registryAccess()) == 0 && mail.parcel() == migrated,
                "second migration is a no-op");
        var chest =
                message(player("LegacyCheck"), migrated.copy())
                        .popParcel(server().registryAccess());
        var stacks = chest.get(DataComponents.CONTAINER).itemCopies().toList();
        check(stacks.size() == 4, "Fabric Mail reads the migrated parcel");
        for (int i = 0; i < 4; i++)
            check(
                    ItemStack.matches(stacks.get(i), contents().get(i)),
                    "restart preserved legacy slot " + i);
        Letter.storage().removeMail(mail.uuid());
    }

    private static void checkFailedDelivery(ServerPlayer sender) {
        var inventory = sender.getInventory();
        var oldFirst = inventory.getItem(8).copy();
        var oldLast = inventory.getItem(35).copy();
        var first = new ItemStack(Items.DIAMOND, 5);
        var last = new ItemStack(Items.EMERALD, 3);
        inventory.setItem(8, first.copy());
        inventory.setItem(35, last.copy());
        var draft = new Letter();
        use(sender, A);
        check(
                draft.toggle(sender, 8) && draft.toggle(sender, 35),
                "select exact slots for rollback");
        var tag = Parcels.pack(sender.registryAccess(), List.of(first, last)).orElseThrow();
        var mail = message(sender, tag);
        inventory.setItem(35, ItemStack.EMPTY);
        check(
                draft.deliver(sender, mail) == Letter.SendResult.INVENTORY_CHANGED
                        && ItemStack.matches(inventory.getItem(8), first)
                        && inventory.getItem(35).isEmpty()
                        && Letter.storage().getMail(mail.uuid()) == null,
                "late slot mismatch rolls back the first extraction");
        inventory.setItem(35, last.copy());
        check(Letter.storage().addMail(mail), "duplicate ID fixture");
        check(
                draft.deliver(sender, mail) == Letter.SendResult.DELIVERY_FAILED
                        && ItemStack.matches(inventory.getItem(8), first)
                        && ItemStack.matches(inventory.getItem(35), last)
                        && Letter.storage().getMail(mail.uuid()) == mail,
                "storage refusal restores all selected slots and preserves the existing mail");
        Letter.storage().removeMail(mail.uuid());
        inventory.setItem(8, oldFirst);
        inventory.setItem(35, oldLast);
    }

    static void run(ServerPlayer sender, ServerPlayer recipient) {
        var registries = server().registryAccess();
        var items = contents();
        var tag = Parcels.pack(registries, items).orElseThrow();
        var chest = message(sender, tag.copy()).popParcel(registries);
        check(chest.is(Items.CHEST), "Fabric Mail popParcel decodes ordinary chest");
        var pos = A.west(3);
        server().overworld().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        recipient.setItemInHand(InteractionHand.MAIN_HAND, chest);
        var placed =
                ((BlockItem) chest.getItem())
                        .place(
                                new BlockPlaceContext(
                                        recipient,
                                        InteractionHand.MAIN_HAND,
                                        chest,
                                        hit(pos.below())));
        check(placed.consumesAction(), "unwrapped vanilla chest can be placed");
        var container = (ChestBlockEntity) server().overworld().getBlockEntity(pos);
        for (int i = 0; i < 4; i++)
            check(
                    ItemStack.matches(container.getItem(i), items.get(i)),
                    "vanilla chest restores exact stack " + i);
        container.clearContent();
        server().overworld().destroyBlock(pos, false);
        recipient.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var ordinary = new ItemStack(Items.CHEST);
        ordinary.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        var single = Parcels.pack(registries, List.of(ordinary)).orElseThrow();
        check(
                ItemStack.matches(ordinary, Parcels.unpack(registries, single).getFirst()),
                "ordinary containers stay sealed");
        checkFailedDelivery(sender);
        var broken = new CompoundTag();
        broken.putString(Parcels.LEGACY, "corrupt fixture");
        var mail = message(sender, broken);
        Letter.storage().addMail(mail);
        check(
                Parcels.migrate(registries) == 1
                        && mail.parcel() == broken
                        && Letter.collect(sender, mail, false) == Letter.Claim.UNAVAILABLE
                        && mail.parcel() == broken,
                "malformed parcel remains attached");
        Letter.storage().removeMail(mail.uuid());
        int before = Letter.storage().getMails().size();
        cmd(sender, "send " + recipient.getGameProfile().name() + " \u00a7cFake");
        check(Letter.storage().getMails().size() == before, "legacy send rejects formatting codes");
    }
}
