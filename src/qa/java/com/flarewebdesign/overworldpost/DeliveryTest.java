package com.flarewebdesign.overworldpost;

import static com.flarewebdesign.overworldpost.InboxTest.*;
import static com.flarewebdesign.overworldpost.PostTest.*;

import eu.pb4.polymer.virtualentity.api.ElementHolder;

import net.borisshoes.fabricmail.FabricMail;
import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.item.*;

import java.util.*;

/** Checks private delivery notifications, flags and reconnects across editions. */
final class DeliveryTest {
    private static final CompoundTag EMPTY = new CompoundTag();

    private static List<String> labels(TestConnection ui) {
        return ui.menu().actions().stream().map(b -> b.button().label().getString()).toList();
    }

    private static ServerboundCustomClickActionPacket action(TestConnection ui, String title) {
        var button =
                ui.menu().actions().stream()
                        .filter(b -> b.button().label().getString().equals(title))
                        .findFirst()
                        .orElseThrow();
        var action = (CustomAll) button.action().orElseThrow();
        return new ServerboundCustomClickActionPacket(action.id(), Optional.of(EMPTY));
    }

    private static MailMessage send(
            ServerPlayer from, ServerPlayer to, String title, Item... items) {
        var draft = new Letter();
        draft.addressTo(new NameAndId(to.getGameProfile()));
        draft.setSubject(title);
        for (int i = 0; i < items.length; i++) {
            if (!from.getInventory().getItem(i).isEmpty())
                throw new AssertionError("occupied test slot");
            var stack = new ItemStack(items[i], i + 1);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Shipment " + i));
            from.getInventory().setItem(i, stack);
            if (!draft.toggle(from, i)) throw new AssertionError("attachment " + i);
        }
        var result = draft.send(from);
        if (result != Letter.SendResult.SENT) throw new AssertionError(result);
        return Letter.storage().getMailsFor(to).getLast();
    }

    static void run(ElementHolder model, Mailbox box) {
        var desktop = player("Desk");
        var tablet = player(".Tablet");
        var java = (TestConnection) desktop.connection;
        var bed = (TestConnection) tablet.connection;
        var store = Letter.storage();
        use(desktop, B);
        use(tablet, B);
        model.startWatching(desktop);
        model.startWatching(tablet);
        check(
                box.usesBedrockModel(tablet)
                        && !Post.bedrock(desktop)
                        && title(bed).equals("Inbox")
                        && bed.menu().common().afterAction() == DialogAction.CLOSE
                        && labels(bed).equals(List.of("Write Letter", "Search / Filter")),
                "Bedrock empty layout with pack registered");
        bed.messages.clear();
        FabricMail.informMail(tablet);
        check(bed.messages.isEmpty(), "no login hint for empty inbox");
        send(desktop, tablet, "Letter 1");
        FabricMail.informMail(tablet);
        check(
                bed.messages.equals(List.of("Mail: 1 unread. Visit any mailbox.")),
                "login counts unread without command");
        Post.refresh(server());
        check(
                title(bed).equals("Inbox   1 unread · 0 read")
                        && labels(bed).getFirst().startsWith("Letter 1")
                        && box.raised(tablet)
                        && !box.raised(desktop)
                        && bed.retiredParts.size() == 3
                        && java.retiredParts.isEmpty(),
                "delivery refreshes only recipient list and swaps only their Bedrock flag");
        var current = bed.dialog();
        Post.refresh(server());
        check(bed.dialog() == current, "unchanged inbox does not flash");
        bed.press("Letter 1", EMPTY);
        bed.messages.clear();
        FabricMail.informMail(tablet);
        check(bed.messages.isEmpty(), "no login hint for already read text");
        Post.refresh(server());
        check(
                !box.raised(tablet) && bed.retiredParts.size() == 6 && java.retiredParts.isEmpty(),
                "opening this letter lowers only the Bedrock reader's flag");
        bed.press("Inbox", EMPTY);
        for (int n = 2; n <= 99; n++)
            store.addMail(
                    new MailMessage(
                            new NameAndId(desktop.getGameProfile()),
                            ".Tablet",
                            tablet.getUUID(),
                            "Letter " + n,
                            new CompoundTag()));
        Post.refresh(server());
        check(
                title(bed).equals("Inbox   98 unread · 1 read")
                        && notice(bed, "Page 1 of 25")
                        && labels(bed).size() == 7
                        && labels(bed).getFirst().startsWith("Letter 99")
                        && !labels(bed).contains("< Prev")
                        && rows(bed).isEmpty(),
                "Bedrock 99 letters, only usable controls");
        var next = bed.press("Next >", EMPTY);
        bed.handleCustomClickAction(next);
        check(
                notice(bed, "Page 2 of 25") && labels(bed).getFirst().startsWith("Letter 95"),
                "Bedrock Next cannot skip two pages on replay");
        bed.press("< Prev", EMPTY);
        bed.press("Search", EMPTY);
        bed.press("Go to Page", EMPTY);
        bed.press("Last page", EMPTY);
        check(
                notice(bed, "Page 25 of 25")
                        && labels(bed).size() == 6
                        && !labels(bed).contains("Next >")
                        && labels(bed).get(2).startsWith("Letter 1"),
                "Bedrock last page has three letters and no dead Next button");
        bed.press("Search", EMPTY);
        bed.press("Read", EMPTY);
        check(
                labels(bed).getFirst().startsWith("Letter 1") && labels(bed).size() == 3,
                "Bedrock read filter");
        bed.press("Write", EMPTY);
        bed.press("Desk", EMPTY);
        current = bed.dialog();
        send(desktop, tablet, "New mail while typing");
        Post.refresh(server());
        check(
                current == bed.dialog()
                        && labels(bed)
                                .equals(
                                        List.of(
                                                "Review",
                                                "Attach (0/4)",
                                                "Long letter",
                                                "Recipient"))
                        && bed.menu()
                                .exitAction()
                                .orElseThrow()
                                .button()
                                .label()
                                .getString()
                                .equals("Close letter"),
                "new mail does not overwrite a Bedrock draft");
        var body = new CompoundTag();
        body.putString("subject", "Bedrock");
        body.putString("letter", "Keep \u00a7my text");
        bed.press("Close letter", body);
        check(
                bed.field("subject").equals("Bedrock")
                        && bed.field("letter").equals("Keep my text")
                        && notice(bed, "Removed"),
                "Bedrock close warns and keeps the newly entered text");
        body.putString("letter", bed.field("letter"));
        bed.press("Close letter", body);
        bed.press("Save draft", EMPTY);
        bed.press("Write", EMPTY);
        check(
                bed.field("letter").equals("Keep my text"),
                "Bedrock explicit close preserves submitted text");
        longLetter(bed);
        bed.press("Close letter", EMPTY);
        bed.press("Discard draft", EMPTY);
        check(
                title(bed).equals("Read   99 unread · 1 read"),
                "draft exit keeps filter and catches up counts");
        var oldest = store.getMailsFor(tablet).getFirst();
        LetterReader.view(desktop, oldest);
        java.press("Recall letter", EMPTY);
        java.press("Confirm", EMPTY);
        Post.refresh(server());
        check(
                title(bed).equals("Read   99 unread · 0 read")
                        && notice(bed, "No letters opened yet"),
                "recalling an older letter refreshes an open filtered inbox");
        use(desktop, B);
        bed.press("Inbox", EMPTY);
        bed.press("Done", EMPTY);
        current = bed.dialog();
        send(desktop, tablet, "Closed");
        Post.refresh(server());
        check(current == bed.dialog(), "closed inbox stays closed");
        store.clearMailFor(tablet);
        Post.refresh(server());
        use(tablet, B);
        var gift =
                send(tablet, desktop, "Parcel", Items.TORCH, Items.APPLE, Items.PAPER, Items.BREAD);
        Post.refresh(server());
        check(
                box.raised(desktop)
                        && !box.raised(tablet)
                        && java.retiredParts.size() == 2
                        && has(java, "Parcel"),
                "opposite direction refreshes Java rows and only the Java flag");
        LetterReader.view(desktop, gift);
        var pending = action(java, "Take all");
        java.setConnected(false);
        java.handleCustomClickAction(pending);
        Post.tick(server());
        check(
                Letter.unpack(desktop, gift).size() == 4 && desktop.getInventory().isEmpty(),
                "disconnect before claim preserves all stacks");
        java.setConnected(true);
        use(desktop, B);
        java.handleCustomClickAction(pending);
        check(desktop.getInventory().isEmpty(), "reconnected client cannot reuse old claim");
        LetterReader.view(tablet, gift);
        bed.press("Recall parcel", EMPTY);
        LetterReader.view(desktop, gift);
        var taken = java.press("Take all", EMPTY);
        java.setConnected(false);
        Post.tick(server());
        bed.press("Confirm", EMPTY);
        java.setConnected(true);
        use(desktop, B);
        java.handleCustomClickAction(taken);
        check(
                store.getMail(gift.uuid()) == gift
                        && gift.parcel().isEmpty()
                        && tablet.getInventory().isEmpty()
                        && desktop.getInventory().countItem(Items.BREAD) == 4
                        && desktop.getInventory().countItem(Items.TORCH) == 1
                        && desktop.getInventory().countItem(Items.APPLE) == 2
                        && desktop.getInventory().countItem(Items.PAPER) == 3,
                "claim beats stale recall and disconnect replay without losing the letter");
        desktop.getInventory().clearContent();
        store.removeMail(gift.uuid());
        var recall = send(desktop, tablet, "Recall", Items.PAPER, Items.EMERALD);
        LetterReader.view(tablet, recall);
        var stale = action(bed, "Take all");
        for (int slot = 0; slot < 36; slot++)
            desktop.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        LetterReader.view(desktop, recall);
        java.press("Recall", EMPTY);
        java.press("Confirm", EMPTY);
        check(
                notice(java, "Make room") && Letter.unpack(tablet, recall).size() == 2,
                "full sender cannot partially recall");
        desktop.getInventory().clearContent();
        LetterReader.view(desktop, recall);
        java.press("Recall", EMPTY);
        java.press("Confirm", EMPTY);
        bed.handleCustomClickAction(stale);
        check(
                tablet.getInventory().isEmpty()
                        && desktop.getInventory().countItem(Items.EMERALD) == 2
                        && store.getMail(recall.uuid()) == null,
                "recall wins against stale Take all");
        desktop.getInventory().clearContent();
        var damaged = send(desktop, tablet, "Damaged", Items.BREAD, Items.EMERALD, Items.APPLE);
        damaged.parcel()
                .getCompound("components")
                .orElseThrow()
                .getList("minecraft:container")
                .orElseThrow()
                .getCompound(1)
                .orElseThrow()
                .getCompound("item")
                .orElseThrow()
                .remove("id");
        check(
                Letter.collect(tablet, damaged, false) == Letter.Claim.UNAVAILABLE
                        && tablet.getInventory().isEmpty()
                        && !damaged.parcel().isEmpty(),
                "invalid middle stack cannot cause partial delivery");
        store.removeMail(damaged.uuid());
        var longTitle = send(desktop, tablet, "x".repeat(54) + "📨".repeat(3));
        LetterReader.view(tablet, longTitle);
        bed.press("Reply", EMPTY);
        check(
                bed.field("subject").equals("Re: " + "x".repeat(54) + "…"),
                "reply fits without splitting emoji");
        store.removeMail(longTitle.uuid());
        var first = send(desktop, tablet, "Shared", Items.PAPER);
        var copy =
                new MailMessage(
                        new NameAndId(desktop.getGameProfile()),
                        "PostBob",
                        UUID.randomUUID(),
                        "Shared",
                        first.parcel());
        store.addMail(copy);
        LetterReader.view(tablet, first);
        bed.messages.clear();
        FabricMail.informMail(tablet);
        check(
                bed.messages.equals(List.of("Mail: 1 parcel. Visit any mailbox.")),
                "read parcel still prompts pickup");
        bed.press("Take all", EMPTY);
        check(
                first.parcel().isEmpty()
                        && tablet.getInventory().countItem(Items.PAPER) == 1
                        && Letter.unpack(tablet, copy).size() == 1,
                "claim leaves other airdrop recipient intact");
        store.removeMail(first.uuid());
        store.removeMail(copy.uuid());
        tablet.getInventory().clearContent();
        checkFourStacks(desktop, tablet);
        checkFourStacks(tablet, desktop);
        var original = send(desktop, tablet, "Offline", Items.EMERALD, Items.BREAD);
        java.setConnected(false);
        Post.tick(server());
        LetterReader.view(tablet, original);
        bed.press("Return", EMPTY);
        bed.press("Confirm", EMPTY);
        check(
                store.getMailsFor(desktop).size() == 1 && store.getMail(original.uuid()) == null,
                "offline return waits as one private delivery");
        model.stopWatching(desktop);
        model.stopWatching(tablet);
        MailScreen.clear(tablet);
    }

    private static void longLetter(TestConnection bed) {
        var input = new CompoundTag();
        String first = "First box " + "a".repeat(90);
        input.putString("letter", first);
        bed.press("Review", input);
        check(notice(bed, "First box full"), "Bedrock warns at the first input limit");
        bed.press("Edit letter", EMPTY);
        check(
                bed.field("letter").equals(first) && bed.field("letter10").isEmpty(),
                "editing a full first box offers continuation");
        input.putString("letter", "Begin ");
        bed.press("Review", input);
        bed.press("Edit letter", EMPTY);
        bed.press("Long letter", EMPTY);
        check(
                bed.field("letter").equals("Begin ") && !labels(bed).contains("Long letter"),
                "expanding a short note keeps its text and spaces");
        var expected = new StringBuilder(first);
        input.putString("letter", first);
        for (int i = 2; i <= 9; i++) {
            String text = String.valueOf(i).repeat(100);
            input.putString("letter" + i, text);
            expected.append(text);
        }
        String last = "z".repeat(54) + " Final";
        input.putString("letter10", last + "!");
        bed.press("Review", input);
        check(
                notice(bed, "Letter too long") && bed.field("letter10").equals(last + "!"),
                "an overlong letter stays editable");
        var correction = new CompoundTag();
        correction.putString("letter10", last);
        bed.press("Review", correction);
        check(
                notice(bed, expected.append(last).toString()),
                "Bedrock combines all 960 characters in order");
        bed.press("Edit letter", EMPTY);
        bed.press("Close letter", EMPTY);
        bed.press("Save draft", EMPTY);
        bed.press("Write", EMPTY);
        check(
                bed.field("letter").equals(first) && bed.field("letter10").equals(last),
                "all ten Bedrock inputs survive saving and reopening a draft");
    }

    private static void checkFourStacks(ServerPlayer sender, ServerPlayer recipient) {
        var outbox = (TestConnection) sender.connection;
        var inbox = (TestConnection) recipient.connection;
        var inventory = recipient.getInventory();
        var gift =
                send(
                        sender,
                        recipient,
                        "Freight",
                        Items.TORCH,
                        Items.APPLE,
                        Items.PAPER,
                        Items.BREAD);
        var query = new CompoundTag();
        query.putString("query", "fReIgHt");
        use(sender, B);
        search(outbox, "Sent", query);
        check(hasFreight(outbox), "sent search finds the four-stack parcel");
        use(recipient, B);
        for (var folder : List.of("All mail", "Unread", "Parcels")) {
            search(inbox, folder, query);
            check(hasFreight(inbox), folder + " search finds incoming parcel");
        }
        search(inbox, "Read", query);
        check(notice(inbox, "No matches"), "read search excludes unopened parcel");
        search(inbox, "Parcels", query);
        if (Post.bedrock(recipient)) inbox.press("Parcel · Freight", EMPTY);
        else open(inbox, "Freight");
        for (int i = 0; i < 4; i++) {
            var preview = (i + 1) + " × Shipment " + i;
            check(
                    Post.bedrock(recipient) ? notice(inbox, preview) : has(inbox, preview),
                    "parcel preview includes count and custom name for stack " + i);
        }
        for (int i = 0; i < 33; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        inbox.press("Take all", EMPTY);
        check(
                notice(inbox, "Make room")
                        && inventory.getItem(33).isEmpty()
                        && inventory.getItem(34).isEmpty()
                        && inventory.getItem(35).isEmpty()
                        && Letter.unpack(recipient, gift).size() == 4,
                "three free slots leave all four stacks attached");
        search(inbox, "Read", query);
        check(hasFreight(inbox), "read search includes opened parcel");
        inventory.setItem(32, ItemStack.EMPTY);
        LetterReader.view(recipient, gift);
        var take = inbox.press("Take all", EMPTY);
        inbox.handleCustomClickAction(take);
        check(
                gift.parcel().isEmpty()
                        && inventory.countItem(Items.TORCH) == 1
                        && inventory.countItem(Items.APPLE) == 2
                        && inventory.countItem(Items.PAPER) == 3
                        && inventory.countItem(Items.BREAD) == 4
                        && inventory.countItem(Items.STONE) == 32 * 64,
                "exactly four slots allow one claim even after a repeated submit");
        search(inbox, "Parcels", query);
        check(notice(inbox, "No matches"), "claimed parcel leaves parcel search");
        inventory.clearContent();
        Letter.storage().removeMail(gift.uuid());
    }

    private static void search(TestConnection ui, String folder, CompoundTag query) {
        ui.press("Search / Filter", EMPTY);
        ui.press(folder, query);
    }

    private static boolean hasFreight(TestConnection ui) {
        return has(ui, "Freight") || labels(ui).getFirst().startsWith("Parcel · Freight");
    }

    static void restart() {
        var desk = player("Desk");
        var tablet = player(".Tablet");
        var store = Letter.storage();
        var result = store.getMailsFor(desk);
        check(
                result.size() == 1
                        && store.getMailsFor(tablet).isEmpty()
                        && store.getMailsFrom(tablet).isEmpty(),
                "only returned parcel survived restart");
        use(desk, B);
        var mail = result.getFirst();
        var ui = (TestConnection) desk.connection;
        LetterReader.view(desk, mail);
        check(
                !labels(ui).contains("Return to sender") && !labels(ui).contains("Reply"),
                "returned system parcel cannot bounce between players");
        var take = ui.press("Take all", EMPTY);
        ui.handleCustomClickAction(take);
        check(
                desk.getInventory().countItem(Items.BREAD) == 2
                        && desk.getInventory().countItem(Items.EMERALD) == 1
                        && desk.getInventory()
                                .getItem(0)
                                .getHoverName()
                                .getString()
                                .equals("Shipment 0")
                        && mail.parcel().isEmpty(),
                "offline return preserves custom components and exact counts after restart");
    }
}
