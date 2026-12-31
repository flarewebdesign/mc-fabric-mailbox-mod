package com.flarewebdesign.overworldpost;

import static com.flarewebdesign.overworldpost.PostTest.*;

import com.google.gson.Gson;

import eu.pb4.sgui.api.SguiUtils;

import net.borisshoes.fabricmail.MailMessage;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.item.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Exercises inbox screens, search and pagination through the dialog packet codec. */
final class InboxTest {
    static void run() throws IOException {
        var viewer = player("PostReader");
        var ui = (TestConnection) viewer.connection;
        var store = Letter.storage();
        var read = ReadLetters.get(server());
        var empty = new CompoundTag();
        use(viewer, A);
        checkEmpty(ui);
        checkPermissions(viewer, ui);
        use(viewer, A);
        snapshot(ui, "empty");
        var fixture = new ArrayList<MailMessage>();
        var ops = RegistryOps.create(NbtOps.INSTANCE, viewer.registryAccess());
        var tag =
                (CompoundTag)
                        ItemStack.CODEC
                                .encodeStart(ops, new ItemStack(Items.TORCH, 16))
                                .getOrThrow();
        String[] people = {"Juniper", "StoneFox", "OakAndEmber", "River", "Birch"};
        String[] subjects = {
            "For the new farm",
            "The north bridge",
            "Dinner at spawn",
            "Map of the valley",
            "Spare torches"
        };
        long now = System.currentTimeMillis();
        for (int i = 0; i < 99; i++) {
            int n = 98 - i;
            String name = people[n % 5];
            var from =
                    new NameAndId(
                            UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
            String title = n < 5 ? subjects[n] : "Dispatch " + (i + 1);
            if (i == 0) title = "A very long subject with a hidden ending and a compass";
            String message =
                    title + "\n" + (i == 3 ? "Take the Birchwood trail" : "Meet at the east gate.");
            var mail =
                    new MailMessage(
                            from,
                            "PostReader",
                            viewer.getUUID(),
                            message,
                            UUID.randomUUID(),
                            now - (n < 5 ? new int[] {2, 18, 63, 255, 413}[n] : n * 90L) * 60000,
                            n % 10 == 0 || n == 4 || n == 8 || n == 12
                                    ? tag.copy()
                                    : new CompoundTag());
            if (!store.addMail(mail)) throw new AssertionError("fixture delivery");
            fixture.add(mail);
            if (n >= 2 && n % 9 != 0) read.mark(mail.uuid());
        }
        use(viewer, A);
        check(
                ui.menu().columns() == 4
                        && ui.menu().actions().size() == 4
                        && title(ui).equals("Inbox   12 unread · 87 read   1 / 25")
                        && rows(ui).size() == 4
                        && has(ui, "For the new farm"),
                "99 letters start newest first, four rows");
        check(
                rows(ui).getFirst().item().create().is(Items.CHEST)
                        && rows(ui).get(1).item().create().is(Items.PAPER)
                        && rows(ui).getFirst()
                                .description()
                                .orElseThrow()
                                .contents()
                                .getString()
                                .contains("New\nFrom Juniper"),
                "chest and paper icons with subject and sender");
        check(
                ui.dialog().common().afterAction() == DialogAction.NONE
                        && ui.menu().actions().getFirst().action().isEmpty(),
                "first page keeps cursor and reserves previous");
        var widths = ui.menu().actions().stream().map(b -> b.button().width()).toList();
        snapshot(ui, "inbox");
        var replay = open(ui, "For the new farm");
        check(title(ui).equals("Letter"), "native text click opens unbranded letter");
        ui.press("Inbox", empty);
        ui.handleCustomClickAction(replay);
        check(
                !rows(ui).getFirst()
                                .description()
                                .orElseThrow()
                                .contents()
                                .getString()
                                .contains("New")
                        && title(ui).startsWith("Inbox"),
                "old text click cannot reopen the letter");
        check(
                title(ui).contains("11 unread · 88 read"),
                "read count updates on opening an unclaimed parcel");
        ui.press("Search", empty);
        ui.press("Read", empty);
        check(
                title(ui).startsWith("Read   11 unread · 88 read")
                        && has(ui, "For the new farm")
                        && !has(ui, "The north bridge")
                        && has(ui, "Dinner at spawn"),
                "opened only, including parcels");
        ui.press("Search", empty);
        ui.press("Unread", empty);
        check(
                !has(ui, "For the new farm") && has(ui, "The north bridge"),
                "opened parcel leaves unread");
        ui.press("Search", empty);
        ui.press("All mail", empty);
        check(
                title(ui).contains("11 unread · 88 read")
                        && has(ui, "Dinner at spawn")
                        && has(ui, "The north bridge"),
                "all mail preserves the newly read letter");
        int clears = ui.clearCount();
        var next = ui.press("Next", empty);
        ui.handleCustomClickAction(next);
        check(title(ui).endsWith("2 / 25") && has(ui, "Dispatch 94"), "next four letters");
        check(
                widths.equals(ui.menu().actions().stream().map(b -> b.button().width()).toList()),
                "navigation positions match first page");
        ui.press("< Prev", empty);
        check(
                title(ui).endsWith("1 / 25") && ui.clearCount() == clears,
                "no intermediate close or replay on page turns");
        ui.press("Done", empty);
        check(ui.clearCount() == clears + 1, "Done explicitly closes the inbox");
        use(viewer, A);
        ui.press("Search", empty);
        ui.press("Go to Page", empty);
        var page = new CompoundTag();
        page.putString("page", "99999999999999999");
        ui.press("Go to page", page);
        check(
                ui.dialog().common().title().getString().equals("Jump to page"),
                "bad page stays in picker");
        page.putString("page", "12");
        ui.press("Go to page", page);
        check(title(ui).endsWith("12 / 25") && has(ui, "Dispatch 55"), "jump straight to page 12");
        open(ui, "Dispatch 55");
        ui.press("Inbox", empty);
        check(title(ui).endsWith("12 / 25"), "reading keeps your place");
        ui.press("Write", empty);
        var search = (RecipientSearch) SguiUtils.getCurrentGui(viewer);
        ui.handleContainerClose(new ServerboundContainerClosePacket(search.getSyncId()));
        check(
                title(ui).equals("Write Letter"),
                "Escape from search opens unaddressed letter composer");
        ui.press("Close letter", empty);
        check(title(ui).endsWith("12 / 25"), "discard keeps your place");
        ui.press("Search", empty);
        ui.press("Go to Page", empty);
        ui.press("Last page", empty);
        check(
                title(ui).endsWith("25 / 25")
                        && rows(ui).size() == 3
                        && hint(rows(ui).getLast()).contains("compass"),
                "last three letters, full subject on hover");
        check(
                ui.menu().actions().getLast().action().isEmpty()
                        && ui.dialog().common().body().size() == 4
                        && widths.equals(
                                ui.menu().actions().stream().map(b -> b.button().width()).toList()),
                "last page reserves unused letter and next button");
        snapshot(ui, "last");
        ui.press("Search", empty);
        var query = new CompoundTag();
        query.putString("query", "bIrChWoOd");
        ui.press("All mail", query);
        check(has(ui, "Dispatch 4") && rows(ui).size() == 1, "body search ignores case");
        ui.press("Inbox", empty);
        ui.press("Search", empty);
        ui.press("Unread", empty);
        check(
                title(ui).startsWith("Unread")
                        && title(ui).endsWith("1 / 3")
                        && !has(ui, "Dinner at spawn"),
                "unread only");
        snapshot(ui, "unread");
        ui.press("Search", empty);
        ui.press("Parcels", empty);
        check(
                title(ui).equals("Parcels   1 / 4")
                        && rows(ui).stream().allMatch(r -> r.item().create().is(Items.CHEST)),
                "uncollected parcels");
        snapshot(ui, "parcels");
        ui.press("Search", empty);
        ui.press("Go to Page", empty);
        ui.press("Last page", empty);
        open(ui, "Dispatch 9");
        ui.press("Take all", empty);
        check(
                title(ui).endsWith("3 / 3") && has(ui, "Dispatch 19"),
                "claim clamps empty last page");
        ui.press("Search", empty);
        query.putString("query", "stonefox");
        ui.press("All mail", query);
        check(
                title(ui).endsWith("1 / 5")
                        && rows(ui).stream().allMatch(r -> hint(r).contains("StoneFox")),
                "filter by sender");
        ui.press("Search", empty);
        query.putString("query", "compass");
        ui.press("All mail", query);
        check(has(ui, "A very long"), "full subject searchable");
        open(ui, "A very long");
        ui.press("Delete letter", empty);
        ui.press("Confirm", empty);
        check(
                rows(ui).isEmpty() && title(ui).startsWith("Inbox"),
                "delete preserves search with no results");
        ui.press("Inbox", empty);
        store.removeMail(fixture.getLast().uuid());
        open(ui, "For the new farm");
        check(
                has(ui, "The north bridge") && !has(ui, "For the new farm"),
                "stale row refreshes safely");
        ui.press("Search", empty);
        ui.press("Sent", empty);
        check(
                rows(ui).isEmpty() && title(ui).equals("Sent"),
                "other players' sent mail stays private");
        for (var mail : fixture) store.removeMail(mail.uuid());
        Post.refresh(server());
        smallInboxes(viewer, ui, fixture);
        MailScreen.clear(viewer);
    }

    private static void smallInboxes(
            ServerPlayer viewer, TestConnection ui, List<MailMessage> fixture) throws IOException {
        var store = Letter.storage();
        var empty = new CompoundTag();
        if (!store.addMail(fixture.getFirst())) throw new AssertionError("single delivery");
        use(viewer, A);
        check(
                rows(ui).size() == 1
                        && title(ui).equals("Inbox   1 unread · 0 read")
                        && ui.menu().actions().size() == 2
                        && has(ui, "A very long"),
                "one unread letter, no page navigation");
        snapshot(ui, "one");
        open(ui, "A very long");
        ui.press("Inbox", empty);
        check(
                title(ui).equals("Inbox   0 unread · 1 read") && rows(ui).size() == 1,
                "one letter moves from unread to read");
        ui.press("Search", empty);
        ui.press("Unread", empty);
        check(
                rows(ui).isEmpty() && title(ui).equals("Unread   0 unread · 1 read"),
                "zero unread retains correct counts and a way back");
        ui.press("Inbox", empty);
        open(ui, "A very long");
        ui.press("Delete letter", empty);
        ui.press("Confirm", empty);
        checkEmpty(ui);

        for (int size = 1; size <= 5; size++) {
            if (!store.addMail(fixture.get(size - 1)))
                throw new AssertionError("pagination fixture");
            use(viewer, A);
            check(
                    rows(ui).size() == Math.min(size, 4)
                            && ui.menu().actions().size() == (size <= 4 ? 2 : 4),
                    "page navigation boundary at " + size + " letters");
        }
        ui.press("Next", empty);
        check(rows(ui).size() == 1 && title(ui).endsWith("2 / 2"), "fifth letter on its own page");
        open(ui, "A very long");
        ui.press("Delete letter", empty);
        ui.press("Confirm", empty);
        check(
                rows(ui).size() == 4 && !title(ui).contains("/") && ui.menu().actions().size() == 2,
                "removing final row on page two returns to four letters and hides navigation");
        for (var item : fixture.subList(0, 5)) store.removeMail(item.uuid());
        Post.refresh(server());
    }

    private static void checkPermissions(ServerPlayer viewer, TestConnection ui) {
        class Denial implements PermissionEvents.OnRequest {
            private String denied = "";

            @Override
            public <T> T handlePermissionRequest(
                    PermissionContext context, PermissionNode<T> node) {
                return node.key().toString().equals(denied) ? node.cast(false) : null;
            }
        }
        var permissions = new Denial();
        PermissionEvents.ON_REQUEST.register(permissions);
        var empty = new CompoundTag();
        ui.press("Search", empty);
        permissions.denied = "fabricmail:mail.list";
        var query = new CompoundTag();
        query.putString("query", "example");
        ui.press("Sent", query);
        check(
                title(ui).equals("Mailbox") && rows(ui).isEmpty(),
                "stale Sent filter checks list permission");
        ui.press("Inbox", empty);
        ui.press("Search", empty);
        check(
                ui.menu().actions().stream()
                        .noneMatch(a -> a.button().label().getString().equals("Sent")),
                "hidden Sent filter without list permission");
        permissions.denied = "";
        MailList.SENT.show(viewer, "");
        int before = ui.clearCount();
        permissions.denied = "fabricmail:mail.list";
        Post.refresh(server());
        check(ui.clearCount() == before + 1, "revoking list closes an open Sent screen");
        permissions.denied = "fabricmail:mail.read";
        use(viewer, A);
        check(
                title(ui).equals("Mailbox") && rows(ui).isEmpty(),
                "send-only access hides inbox previews");
        ui.press("Sent", empty);
        check(title(ui).startsWith("Sent"), "list permission works independently of read");
        permissions.denied = "";
    }

    private static void checkEmpty(TestConnection ui) {
        check(
                rows(ui).isEmpty()
                        && title(ui).equals("Inbox")
                        && ui.menu().actions().stream()
                                .map(a -> a.button().label().getString())
                                .toList()
                                .equals(List.of("Write Letter", "Search / Filter"))
                        && ui.menu()
                                .exitAction()
                                .orElseThrow()
                                .button()
                                .label()
                                .getString()
                                .equals("Done"),
                "empty inbox has no stale counts, pages or rows and keeps write, search and done");
    }

    static String title(TestConnection ui) {
        return ui.dialog().common().title().getString();
    }

    static boolean notice(TestConnection ui, String prefix) {
        return ui.dialog().common().body().stream()
                .anyMatch(
                        b ->
                                b instanceof PlainMessage m
                                        && m.contents().getString().startsWith(prefix));
    }

    static List<ItemBody> rows(TestConnection ui) {
        return ui.dialog().common().body().stream()
                .filter(ItemBody.class::isInstance)
                .map(ItemBody.class::cast)
                .toList();
    }

    static String hint(ItemBody row) {
        var style = row.description().orElseThrow().contents().getStyle();
        return ((HoverEvent.ShowText) style.getHoverEvent()).value().getString();
    }

    static boolean has(TestConnection ui, String prefix) {
        return rows(ui).stream()
                .anyMatch(
                        r ->
                                r.description()
                                        .orElseThrow()
                                        .contents()
                                        .getString()
                                        .startsWith(prefix));
    }

    static ServerboundCustomClickActionPacket open(TestConnection ui, String prefix) {
        var text =
                rows(ui).stream()
                        .map(r -> r.description().orElseThrow().contents())
                        .filter(c -> c.getString().startsWith(prefix))
                        .findFirst()
                        .orElseThrow();
        var click = (ClickEvent.Custom) text.getStyle().getClickEvent();
        var packet = new ServerboundCustomClickActionPacket(click.id(), click.payload());
        ui.handleCustomClickAction(packet);
        return packet;
    }

    // Synthetic fixtures after the server packet codec round-trip.
    static void snapshot(TestConnection ui, String name) throws IOException {
        var dialog = ui.menu();
        var entries =
                rows(ui).stream()
                        .map(
                                r ->
                                        List.of(
                                                r.item().create().is(Items.CHEST),
                                                r.description()
                                                        .orElseThrow()
                                                        .contents()
                                                        .getString(),
                                                hint(r)))
                        .toList();
        var buttons =
                dialog.actions().stream()
                        .map(a -> List.of(a.button().label().getString(), a.button().width()))
                        .toList();
        var data =
                Map.of(
                        "title",
                        title(ui),
                        "rows",
                        entries,
                        "buttons",
                        buttons,
                        "back",
                        dialog.exitAction().orElseThrow().button().label().getString());
        Files.writeString(Path.of("preview-" + name + ".json"), new Gson().toJson(data));
    }
}
