package com.flarewebdesign.overworldpost;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Chest screen where a player picks up to four inventory stacks to attach. */
final class AttachmentPicker extends SimpleGui {
    private static final Item EMPTY_SLOT =
            BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace("light_gray_stained_glass_pane"));
    private final Letter draft;
    private final MailList origin;

    AttachmentPicker(ServerPlayer player, Letter draft, MailList origin) {
        super(MenuType.GENERIC_9x3, player, true);
        this.draft = draft;
        this.origin = origin;
        setTitle(
                Component.literal(
                        Post.bedrock(player)
                                ? "Attach up to " + Letter.SLOTS + " stacks"
                                : Letter.SLOTS + " stacks  |  E or Esc to return"));
        setLockPlayerInventory(true);
        setSlot(
                22,
                new GuiElementBuilder(Items.WRITABLE_BOOK)
                        .setName(Component.literal("Back to letter"))
                        .setCallback(
                                () -> {
                                    if (!isOpen() || !Post.allowed(player)) return;
                                    close();
                                    new LetterComposer(player, origin).compose(draft, "");
                                }));
        draw();
    }

    @Override
    public void onPlayerClose(boolean allowed) {
        // E and Escape send a client close. Forced closes must not reopen the draft.
        if (allowed) new LetterComposer(getPlayer(), origin).compose(draft, "");
    }

    private void draw() {
        var attachments = draft.attachments();
        var selected = List.copyOf(attachments.keySet());
        String help =
                selected.size() == Letter.SLOTS
                        ? "Remove a stack to attach another"
                        : "Select a stack below";
        setSlot(
                4,
                new GuiElementBuilder(Items.PAPER)
                        .setName(
                                Component.literal(
                                        "Attachments " + selected.size() + "/" + Letter.SLOTS))
                        .addLoreLine(Component.literal(help))
                        .addLoreLine(Component.literal("Items stay with you until Send.")));
        for (int i = 0; i < Letter.SLOTS; i++) {
            int at = 10 + 2 * i;
            if (i < selected.size()) {
                int slot = selected.get(i);
                setSlot(at, icon(attachments.get(slot), slot, true));
            } else
                setSlot(
                        at,
                        new GuiElementBuilder(EMPTY_SLOT)
                                .setName(Component.literal("Attachment " + (i + 1) + " • Empty")));
        }
        // Mirror the 27 main slots and then the hotbar. No inventory transfers while composing.
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            int slot = (i + Inventory.SELECTION_SIZE) % Inventory.INVENTORY_SIZE;
            var stack = getPlayer().getInventory().getItem(slot);
            if (stack.isEmpty()) clearSlot(27 + i);
            else setSlot(27 + i, icon(stack, slot, attachments.containsKey(slot)));
        }
    }

    private GuiElementBuilder icon(ItemStack stack, int slot, boolean selected) {
        if (!selected && draft.attachmentCount() == Letter.SLOTS)
            return GuiElementBuilder.from(stack.copy())
                    .addLoreLine(
                            Component.literal(
                                    Letter.SLOTS
                                            + "/"
                                            + Letter.SLOTS
                                            + " attached • Remove one first"));
        return GuiElementBuilder.from(stack.copy())
                .addLoreLine(
                        Component.literal(
                                selected
                                        ? "Attached • Click to remove"
                                        : "Click to attach the whole stack"))
                .setCallback(
                        () -> {
                            if (isOpen() && draft.toggle(getPlayer(), slot)) draw();
                        });
    }
}
