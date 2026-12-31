package com.flarewebdesign.overworldpost;

import com.flarewebdesign.overworldpost.mixin.MailMessageAccessor;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.FabricMail;
import net.borisshoes.fabricmail.MailMessage;
import net.borisshoes.fabricmail.MailStorage;
import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A draft letter, and the rules for sending, collecting and returning mail. */
public final class Letter {
    static final int SLOTS = 4;
    // Fabric Mail's non-player identity for system deliveries.
    private static final NameAndId SYSTEM =
            new NameAndId(UUID.fromString("291af7c7-2114-45bb-a97a-d3b4077392e8"), "System");
    private final Map<Integer, ItemStack> items = new LinkedHashMap<>();
    private NameAndId to;
    private String subject = "";
    private String body = "";

    /** The chosen recipient, or null until the player picks one. */
    NameAndId recipient() {
        return to;
    }

    void addressTo(NameAndId recipient) {
        to = recipient;
    }

    void clearRecipient() {
        to = null;
    }

    String subject() {
        return subject;
    }

    void setSubject(String subject) {
        this.subject = subject;
    }

    String body() {
        return body;
    }

    void setBody(String body) {
        this.body = body;
    }

    static MailStorage storage() {
        return DataAccess.getGlobal(MailStorage.KEY);
    }

    boolean addressed(ServerPlayer player) {
        return to != null
                && Post.contacts(player).find(player, to.id()).filter(to::equals).isPresent();
    }

    int attachmentCount() {
        return items.size();
    }

    Map<Integer, ItemStack> attachments() {
        var copies = new LinkedHashMap<Integer, ItemStack>();
        items.forEach((slot, stack) -> copies.put(slot, stack.copy()));
        return Collections.unmodifiableMap(copies);
    }

    boolean empty() {
        return subject.isBlank() && body.isBlank() && items.isEmpty();
    }

    boolean toggle(ServerPlayer player, int slot) {
        if (!Post.allowed(player) || slot < 0 || slot >= Inventory.INVENTORY_SIZE) return false;
        if (items.remove(slot) != null) return true;
        var stack = player.getInventory().getItem(slot);
        if (stack.isEmpty() || items.size() >= SLOTS) return false;
        items.put(slot, stack.copy());
        return true;
    }

    static boolean permitted(ServerPlayer player, String action) {
        return ((PermissionContextOwner) player.createCommandSourceStack())
                .checkPermission(
                        Identifier.fromNamespaceAndPath("fabricmail", "mail." + action),
                        PermissionLevel.ALL);
    }

    enum SendResult {
        SENT,
        OUT_OF_REACH,
        INVALID_RECIPIENT,
        INVALID_LETTER,
        DISABLED,
        PARCEL_LIMIT,
        INVENTORY_CHANGED,
        PACKING_FAILED,
        DELIVERY_FAILED
    }

    SendResult send(ServerPlayer player) {
        if (!Post.allowed(player)) return SendResult.OUT_OF_REACH;
        if (!addressed(player)) return SendResult.INVALID_RECIPIENT;
        if (!MailText.valid(subject, body) || empty()) return SendResult.INVALID_LETTER;
        if (!permitted(player, items.isEmpty() ? "send" : "parcel")) return SendResult.DISABLED;
        if (!items.isEmpty() && atParcelLimit(player)) return SendResult.PARCEL_LIMIT;
        var tag = Parcels.pack(player.registryAccess(), List.copyOf(items.values()));
        if (tag.isEmpty()) return SendResult.PACKING_FAILED;
        String defaultSubject = items.isEmpty() ? "Letter" : "Parcel";
        String title = subject.isBlank() ? defaultSubject : subject;
        var message =
                new MailMessage(
                        new NameAndId(player.getGameProfile()),
                        to.name(),
                        to.id(),
                        title + "\n" + body,
                        tag.orElseThrow());
        var result = deliver(player, message);
        if (result != SendResult.SENT) return result;
        DataAccess.markGlobalDirty();
        Post.drafts(player).remove(player.getUUID(), this);
        notifyRecipient(player);
        return SendResult.SENT;
    }

    SendResult deliver(ServerPlayer player, MailMessage message) {
        var inventory = PlayerInventoryStorage.of(player);
        try (var tx = Transaction.openOuter()) {
            for (var entry : items.entrySet()) {
                int slot = entry.getKey();
                var stack = entry.getValue();
                if (!ItemStack.matches(player.getInventory().getItem(slot), stack))
                    return SendResult.INVENTORY_CHANGED;
                int count = stack.getCount();
                if (inventory.getSlot(slot).extract(ItemVariant.of(stack), count, tx) != count)
                    return SendResult.INVENTORY_CHANGED;
            }
            // Fabric Mail can refuse a duplicate. Keep every extraction reversible until it
            // accepts.
            if (!storage().addMail(message)) return SendResult.DELIVERY_FAILED;
            tx.commit();
        }
        return SendResult.SENT;
    }

    private void notifyRecipient(ServerPlayer player) {
        var online = player.level().getServer().getPlayerList().getPlayer(to.id());
        if (online != null)
            online.sendSystemMessage(
                    Component.literal(
                                    "New mail from "
                                            + player.getGameProfile().name()
                                            + ". Visit any mailbox.")
                            .withStyle(ChatFormatting.GOLD));
    }

    private static boolean atParcelLimit(ServerPlayer player) {
        long pending =
                storage().getMailsFrom(player).stream().filter(m -> !m.parcel().isEmpty()).count();
        return pending >= FabricMail.CONFIG.getInt(FabricMail.MAX_PARCELS)
                && !((PermissionContextOwner) player.createCommandSourceStack())
                        .checkPermission(
                                Identifier.fromNamespaceAndPath(
                                        "fabricmail", "mail.parcel.bypass_limit"),
                                PermissionLevel.GAMEMASTERS);
    }

    static List<ItemStack> unpack(ServerPlayer player, MailMessage mail) {
        return Parcels.unpack(player.registryAccess(), mail.parcel());
    }

    enum Claim {
        TAKEN,
        RECALLED,
        RETURNED,
        FULL,
        UNAVAILABLE
    }

    static Claim collect(ServerPlayer player, MailMessage mail, boolean returnToSender) {
        boolean sender = player.getUUID().equals(mail.senderId());
        if (!Post.allowed(player)
                || storage().getMail(mail.uuid()) != mail
                || !(sender || player.getUUID().equals(mail.recipientId()))
                || !permitted(player, sender ? "revoke" : "read")) return Claim.UNAVAILABLE;
        var stacks = unpack(player, mail);
        if (stacks.isEmpty()) return Claim.UNAVAILABLE;
        if (returnToSender && !sender) return returnParcel(player, mail, stacks);

        // A partially filled inventory must never split a claim or drop leftovers.
        var inventory = PlayerInventoryStorage.of(player);
        try (var tx = Transaction.openOuter()) {
            for (var stack : stacks) {
                int count = stack.getCount();
                if (inventory.insert(ItemVariant.of(stack), count, tx) != count) return Claim.FULL;
            }
            tx.commit();
        }
        if (sender) {
            storage().removeMail(mail.uuid());
        } else {
            // Fabric Mail airdrops share one tag across recipients. Only detach this copy.
            ((MailMessageAccessor) mail).overworld_post$setParcel(new CompoundTag());
        }
        DataAccess.markGlobalDirty();
        player.inventoryMenu.broadcastChanges();
        return sender ? Claim.RECALLED : Claim.TAKEN;
    }

    private static Claim returnParcel(
            ServerPlayer player, MailMessage mail, List<ItemStack> stacks) {
        var parcel = Parcels.pack(player.registryAccess(), stacks);
        if (parcel.isEmpty()) return Claim.UNAVAILABLE;
        var target = Post.contacts(player).find(player, mail.senderId());
        if (target.isEmpty()) return Claim.UNAVAILABLE;
        // Keep returns in the sender's mailbox, even when they are offline or out of space.
        var returned =
                new MailMessage(
                        SYSTEM,
                        target.orElseThrow().name(),
                        mail.senderId(),
                        "Returned parcel\nReturned by "
                                + player.getGameProfile().name()
                                + " · "
                                + MailText.subject(mail.message()),
                        parcel.orElseThrow());
        if (!storage().addMail(returned)) return Claim.UNAVAILABLE;
        if (!storage().removeMail(mail.uuid())) {
            storage().removeMail(returned.uuid());
            return Claim.UNAVAILABLE;
        }
        DataAccess.markGlobalDirty();
        var online = player.level().getServer().getPlayerList().getPlayer(mail.senderId());
        if (online != null)
            online.sendSystemMessage(
                    Component.literal("A returned parcel is waiting in your inbox.")
                            .withStyle(ChatFormatting.GOLD));
        return Claim.RETURNED;
    }
}
