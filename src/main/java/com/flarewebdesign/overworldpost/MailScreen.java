package com.flarewebdesign.overworldpost;

import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Builds one dialog and owns the click handlers that belong to it. */
public final class MailScreen {
    private final Map<Identifier, Consumer<CompoundTag>> actions = new HashMap<>();
    private final ServerPlayer player;
    private final List<ActionButton> buttons = new ArrayList<>();
    private final List<DialogBody> body = new ArrayList<>();
    private final List<Input> inputs = new ArrayList<>();

    private final MailList origin;
    private boolean showingList;
    private List<MailMessage> openInbox;

    MailScreen(ServerPlayer player, MailList origin) {
        this.player = player;
        this.origin = origin;
    }

    static void clear(ServerPlayer player) {
        if (Post.screens(player).remove(player) != null && player.connection.isAcceptingMessages())
            player.connection.send(ClientboundClearDialogPacket.INSTANCE);
    }

    static void open(ServerPlayer player, boolean write) {
        if (!Post.allowed(player) || !Letter.permitted(player, "gui")) return;
        if (write) new LetterComposer(player, MailList.INBOX).write();
        else MailList.INBOX.show(player, "");
    }

    public static void click(ServerPlayer player, ServerboundCustomClickActionPacket packet) {
        var active = Post.screens(player);
        var screen = active.get(player);
        if (screen == null) return;
        if (!Post.allowed(player) || !Letter.permitted(player, "gui")) {
            clear(player);
            return;
        }
        var task = screen.actions.get(packet.id());
        if (task == null) return;
        active.remove(player);
        var payload =
                packet.payload()
                        .filter(CompoundTag.class::isInstance)
                        .map(CompoundTag.class::cast)
                        .orElseGet(CompoundTag::new);
        task.accept(payload);
        // Keep the cursor unlocked across replacements. Only dismiss a terminal dialog.
        if (!active.containsKey(player) && player.containerMenu == player.inventoryMenu)
            player.connection.send(ClientboundClearDialogPacket.INSTANCE);
    }

    private Identifier register(Consumer<CompoundTag> task) {
        var id = Identifier.fromNamespaceAndPath("overworld_post", UUID.randomUUID().toString());
        actions.put(id, task);
        return id;
    }

    ActionButton action(String title, int width, Consumer<CompoundTag> task) {
        return new ActionButton(
                new CommonButtonData(Component.literal(title), width),
                Optional.of(new CustomAll(register(task), Optional.empty())));
    }

    void letter(Item icon, Component label, String hint, Runnable open) {
        if (Post.bedrock(player)) {
            button((icon == Items.CHEST ? "Parcel · " : "") + label.getString(), open);
            return;
        }
        var click = new ClickEvent.Custom(register(t -> open.run()), Optional.empty());
        var hover = new HoverEvent.ShowText(Component.literal(hint));
        var text =
                label.copy().withStyle(style -> style.withClickEvent(click).withHoverEvent(hover));
        body.add(
                new ItemBody(
                        ItemStackTemplate.fromNonEmptyStack(new ItemStack(icon)),
                        Optional.of(new PlainMessage(text, 202)),
                        false,
                        false,
                        18,
                        18));
    }

    void textField(String key, String label, String value, int length) {
        textField(key, Component.literal(label), value, length, Optional.empty());
    }

    void textField(
            String key,
            Component label,
            String value,
            int length,
            Optional<TextInput.MultilineOptions> multiline) {
        inputs.add(new Input(key, new TextInput(290, label, true, value, length, multiline)));
    }

    void buttons(ActionButton... actions) {
        buttons.addAll(List.of(actions));
    }

    void inputButton(String title, Consumer<CompoundTag> task) {
        buttons.add(action(title, 145, task));
    }

    void button(String title, Runnable task) {
        button(title, 145, task);
    }

    void button(String title, int width, Runnable task) {
        buttons.add(action(title, width, t -> task.run()));
    }

    void line(String text, ChatFormatting color) {
        line(Component.literal(text).withStyle(color), 300);
    }

    void line(Component text, int width) {
        body.add(new PlainMessage(text, width));
    }

    void show(String title, int columns, String back, Runnable exit) {
        show(Component.literal(title), columns, back, exit);
    }

    void pageButton(String title, boolean enabled, Runnable turn) {
        if (enabled) button(title, 46, turn);
        else if (!Post.bedrock(player))
            buttons.add(
                    new ActionButton(
                            new CommonButtonData(
                                    Component.literal(title).withStyle(ChatFormatting.DARK_GRAY),
                                    46),
                            Optional.empty()));
    }

    // Populate only open lists during the existing once-per-second flag scan.
    static Map<UUID, List<MailMessage>> openInboxes(Collection<MailScreen> screens) {
        Map<UUID, List<MailMessage>> inboxes = new HashMap<>();
        for (var screen : screens) {
            if (screen.openInbox != null) inboxes.put(screen.player.getUUID(), new ArrayList<>());
        }
        return inboxes;
    }

    static void refreshInboxes(
            Collection<MailScreen> screens, Map<UUID, List<MailMessage>> inboxes) {
        for (var screen : List.copyOf(screens)) {
            var viewer = screen.player;
            if (screen.showingList
                    && (!screen.origin.folder().permitted(viewer)
                            || !Letter.permitted(viewer, "gui"))) {
                clear(viewer);
                continue;
            }
            // A sender can recall an older letter while the newest letter stays put.
            if (screen.openInbox != null
                    && !screen.openInbox.equals(inboxes.get(viewer.getUUID()))
                    && viewer.containerMenu == viewer.inventoryMenu
                    && Post.allowed(viewer)) screen.origin.show(viewer, "");
        }
    }

    void showList(Component title, boolean home, List<MailMessage> messages) {
        showingList = true;
        if (origin.folder() != MailList.Folder.SENT) openInbox = List.copyOf(messages);
        if (home) show(title, buttons.size(), "Done", () -> {});
        else show(title, buttons.size(), "Inbox", () -> MailList.INBOX.show(player, ""));
    }

    private CommonDialogData common(Component title) {
        // Geyser restores the previous form on NONE, racing the new screen.
        var after = Post.bedrock(player) ? DialogAction.CLOSE : DialogAction.NONE;
        return new CommonDialogData(title, Optional.empty(), true, false, after, body, inputs);
    }

    void show(Component title, int columns, String back, Runnable exit) {
        show(title, columns, back, data -> exit.run());
    }

    void show(Component title, int columns, String back, Consumer<CompoundTag> exit) {
        openDialog(
                new MultiActionDialog(
                        common(title), buttons, Optional.of(action(back, 150, exit)), columns));
    }

    void confirm(String title, ActionButton accept, ActionButton cancel) {
        openDialog(new ConfirmationDialog(common(Component.literal(title)), accept, cancel));
    }

    private void openDialog(Dialog dialog) {
        Post.screens(player).put(player, this);
        player.openDialog(Holder.direct(dialog));
    }

    void preview(ItemStack stack) {
        if (Post.bedrock(player)) {
            line(stack.getCount() + " × " + stack.getHoverName().getString(), ChatFormatting.WHITE);
            return;
        }
        body.add(
                new ItemBody(
                        ItemStackTemplate.fromNonEmptyStack(stack),
                        Optional.of(
                                new PlainMessage(
                                        Component.literal(stack.getCount() + " × ")
                                                .append(stack.getHoverName()),
                                        240)),
                        true,
                        true,
                        16,
                        16));
    }
}
