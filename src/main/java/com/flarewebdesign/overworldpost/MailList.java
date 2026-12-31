package com.flarewebdesign.overworldpost;

import static net.minecraft.ChatFormatting.AQUA;
import static net.minecraft.ChatFormatting.GRAY;
import static net.minecraft.ChatFormatting.RED;
import static net.minecraft.ChatFormatting.WHITE;
import static net.minecraft.ChatFormatting.YELLOW;

import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One page of a mail folder, with search, filters and paging. */
record MailList(Folder folder, String query, int page) {
    enum Folder {
        INBOX("Inbox"),
        UNREAD("Unread"),
        READ("Read"),
        PARCELS("Parcels"),
        SENT("Sent");
        final String label;

        Folder(String label) {
            this.label = label;
        }

        boolean permitted(ServerPlayer player) {
            return Letter.permitted(player, this == SENT ? "list" : "read");
        }
    }

    static final MailList INBOX = new MailList(Folder.INBOX, "", 0);
    static final MailList SENT = new MailList(Folder.SENT, "", 0);
    private static final int PAGE_SIZE = 4;
    private static final int MAX_QUERY = 48;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMM d, uuuu  HH:mm 'UTC'", Locale.ENGLISH)
                    .withZone(ZoneOffset.UTC);

    private MailList at(int index) {
        return new MailList(folder, query, index);
    }

    private String contact(MailMessage mail) {
        return folder == Folder.SENT ? mail.recipient() : mail.sender();
    }

    void show(ServerPlayer player, String notice) {
        if (!Post.allowed(player) || !Letter.permitted(player, "gui")) return;
        if (!folder.permitted(player)) {
            // A player with send-only access still needs a way to start a draft.
            var screen = new MailScreen(player, this);
            screen.line("You can't view this folder.", GRAY);
            screen.button("Write Letter", 87, () -> new LetterComposer(player, this).write());
            if (Folder.INBOX.permitted(player))
                screen.button("Inbox", () -> INBOX.show(player, ""));
            if (Folder.SENT.permitted(player)) screen.button("Sent", () -> SENT.show(player, ""));
            screen.show("Mailbox", 2, "Done", () -> {});
            return;
        }
        var store = Letter.storage();
        boolean sent = folder == Folder.SENT;
        var all = sent ? store.getMailsFrom(player) : store.getMailsFor(player);
        var read = ReadLetters.get(player.level().getServer());
        String needle = query.toLowerCase(Locale.ROOT);
        var results = new ArrayList<MailMessage>();
        int unread = 0;
        for (var mail : all.reversed()) {
            boolean fresh = !sent && !read.contains(mail.uuid());
            if (fresh) unread++;
            if ((folder == Folder.UNREAD && !fresh) || (folder == Folder.READ && fresh)) continue;
            if (folder == Folder.PARCELS && mail.parcel().isEmpty()) continue;
            if (!needle.isEmpty()
                    && !contact(mail).toLowerCase(Locale.ROOT).contains(needle)
                    && !mail.message().toLowerCase(Locale.ROOT).contains(needle)) continue;
            results.add(mail);
        }
        int pages = Math.max(1, Math.ceilDiv(results.size(), PAGE_SIZE));
        // After a removal the last page can vanish. Reuse this scan to render the new last page.
        var current = page < pages ? this : at(pages - 1);
        var screen = new MailScreen(player, current);
        current.rows(screen, player, notice, results, pages, read);
        var title = current.heading(screen, Post.bedrock(player), unread, all.size(), pages);
        current.controls(screen, player, pages);
        screen.showList(title, folder == Folder.INBOX && query.isEmpty(), all);
    }

    private void rows(
            MailScreen screen,
            ServerPlayer player,
            String notice,
            List<MailMessage> results,
            int pages,
            ReadLetters read) {
        if (!notice.isEmpty()) screen.line(notice, AQUA);
        if (!query.isEmpty()) screen.line("Search   “" + MailText.shorten(query, 32) + "”", YELLOW);
        if (results.isEmpty()) {
            screen.line(
                    !query.isEmpty()
                            ? "No matches. Try another name or word."
                            : switch (folder) {
                                case INBOX -> "Your inbox is empty.";
                                case UNREAD -> "You're all caught up.";
                                case READ -> "No letters opened yet.";
                                case PARCELS -> "No parcels waiting for pickup.";
                                case SENT -> "No sent letters yet.";
                            },
                    WHITE);
        }
        int start = page * PAGE_SIZE;
        for (var mail : results.subList(start, Math.min(start + PAGE_SIZE, results.size())))
            row(screen, player, mail, folder != Folder.SENT && !read.contains(mail.uuid()));

        // Reserve missing two-line rows so the controls stay put on the last page.
        if (pages > 1 && !Post.bedrock(player)) {
            for (int i = results.size() - start; i < PAGE_SIZE; i++) screen.line(" \n ", GRAY);
        }
    }

    private Component heading(
            MailScreen screen, boolean bedrock, int unread, int total, int pages) {
        var title = Component.literal(folder.label);
        if (folder != Folder.SENT && folder != Folder.PARCELS && total > 0) {
            title.append(
                    Component.literal("   " + unread + " unread")
                            .withStyle(unread > 0 ? YELLOW : GRAY));
            title.append(Component.literal(" · " + (total - unread) + " read").withStyle(GRAY));
        }
        if (bedrock) {
            // Bedrock renders titles on a light panel with limited space.
            title = Component.literal(title.getString());
            if (pages > 1) screen.line("Page " + (page + 1) + " of " + pages, WHITE);
        } else if (pages > 1) {
            title.append(Component.literal("   " + (page + 1) + " / " + pages).withStyle(GRAY));
        }
        return title;
    }

    private void controls(MailScreen screen, ServerPlayer player, int pages) {
        if (pages > 1) screen.pageButton("< Prev", page > 0, () -> at(page - 1).show(player, ""));
        screen.button("Write Letter", 87, () -> new LetterComposer(player, this).write());
        screen.button("Search / Filter", 96, () -> search(player, pages));
        if (pages > 1)
            screen.pageButton("Next >", page + 1 < pages, () -> at(page + 1).show(player, ""));
    }

    private void row(MailScreen screen, ServerPlayer player, MailMessage mail, boolean fresh) {
        String name = contact(mail);
        String subject = MailText.subject(mail.message());
        boolean parcel = !mail.parcel().isEmpty();
        String who = (folder == Folder.SENT ? "To " : "From ") + name;
        var label = Component.literal(MailText.shorten(subject, 26));
        if (fresh) label.append(Component.literal("  New").withStyle(YELLOW));
        label.append(
                Component.literal(
                                "\n" + MailText.shorten(who, 21) + "  ·  " + age(mail.timestamp()))
                        .withStyle(GRAY));
        String hint =
                (parcel ? "Open parcel" : "Read letter")
                        + "\n"
                        + MailText.shorten(subject, 80)
                        + "\n"
                        + who
                        + "\n"
                        + DATE.format(Instant.ofEpochMilli(mail.timestamp()));
        screen.letter(
                parcel ? Items.CHEST : Items.PAPER,
                label,
                hint,
                () -> LetterReader.view(player, mail, this));
    }

    private static String age(long timestamp) {
        long minutes = Math.max(0, (System.currentTimeMillis() - timestamp) / 60000);
        if (minutes == 0) return "Now";
        if (minutes < 60) return minutes + "m";
        if (minutes < 1440) return minutes / 60 + "h";
        return minutes / 1440 + "d";
    }

    private void search(ServerPlayer player, int pages) {
        var screen = new MailScreen(player, this);
        screen.textField("query", "Player, subject or message", query, MAX_QUERY);

        for (var option : Folder.values()) {
            if (!option.permitted(player)) continue;
            screen.inputButton(
                    option == Folder.INBOX ? "All mail" : option.label,
                    data -> {
                        String text = data.getStringOr("query", "").strip();
                        if (text.length() > MAX_QUERY) {
                            show(player, "Use up to " + MAX_QUERY + " characters for search.");
                            return;
                        }
                        new MailList(option, text, 0).show(player, "");
                    });
        }
        if (pages > 1) screen.button("Go to Page...", () -> jump(player, pages, ""));
        screen.show("Search / Filter", 2, "Back", () -> show(player, ""));
    }

    private void jump(ServerPlayer player, int pages, String error) {
        var screen = new MailScreen(player, this);
        if (!error.isEmpty()) screen.line(error, RED);
        screen.textField("page", "Page number (1–" + pages + ")", "", 9);
        screen.inputButton(
                "Go to page",
                data -> {
                    String text = data.getStringOr("page", "").strip();
                    if (text.matches("[0-9]{1,9}")) {
                        int target = Integer.parseInt(text);
                        if (target >= 1 && target <= pages) {
                            at(target - 1).show(player, "");
                            return;
                        }
                    }
                    jump(player, pages, "Enter a page from 1 to " + pages + ".");
                });
        screen.button("First page", () -> at(0).show(player, ""));
        screen.button("Last page", () -> at(pages - 1).show(player, ""));
        screen.show("Jump to page", 1, "Back", () -> show(player, ""));
    }
}
