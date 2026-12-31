package com.flarewebdesign.overworldpost;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Dialogs for writing, reviewing and sending one player's draft. */
record LetterComposer(ServerPlayer player, MailList origin) {
    private static final int CONTACT_PAGE_SIZE = 32;

    void write() {
        Letter draft = Post.drafts(player).get(player.getUUID());
        if (draft == null || draft.empty()) RecipientSearch.start(player, new Letter(), origin, "");
        else compose(draft, "");
    }

    void reply(Letter reply) {
        var previous = Post.drafts(player).get(player.getUUID());
        if (previous == null || previous.empty()) {
            compose(reply, "");
            return;
        }
        var screen = new MailScreen(player, origin);
        screen.button("Discard and reply", () -> compose(reply, ""));
        screen.show("Replace your draft?", 1, "Keep writing", () -> compose(previous, ""));
    }

    private void closeDraft(Letter draft) {
        var screen = new MailScreen(player, origin);
        screen.line(
                "Saved drafts last until the server restarts. Items stay in your inventory.",
                ChatFormatting.GRAY);
        screen.button(
                "Save draft",
                () -> origin.show(player, "Draft saved. Select Write Letter to resume."));
        screen.button("Discard draft", () -> discard(draft));
        screen.show("Close this letter?", 2, "Keep writing", () -> compose(draft, ""));
    }

    private void discard(Letter draft) {
        Post.drafts(player).remove(player.getUUID(), draft);
        origin.show(player, "");
    }

    private enum Edit {
        RECIPIENT,
        ATTACH,
        EXPAND,
        REVIEW,
        CLOSE
    }

    void compose(Letter draft, String error) {
        String body = draft.body();
        var parts =
                Post.bedrock(player) && body.length() >= MailText.BEDROCK_FIELD
                        ? MailText.bedrockParts(body)
                        : List.of(body);
        compose(draft, error, parts);
    }

    private void compose(Letter draft, String error, List<String> parts) {
        if (!Post.allowed(player)) return;
        if (!draft.empty() || draft.recipient() != null)
            Post.drafts(player).put(player.getUUID(), draft);
        var screen = new MailScreen(player, origin);
        if (!error.isEmpty()) screen.line(error, ChatFormatting.RED);
        boolean bedrock = Post.bedrock(player);
        boolean paper = !bedrock && Stationery.available(player);
        var title = address(screen, draft, bedrock, paper);
        fields(screen, draft, paper, bedrock, parts);
        // The vanilla client paints 960/960 below the right edge of the multiline field.
        var recipient =
                screen.action("Recipient", 64, data -> edit(draft, parts, data, Edit.RECIPIENT));
        var attach =
                screen.action(
                        "Attach (" + draft.attachmentCount() + "/" + Letter.SLOTS + ")",
                        72,
                        data -> edit(draft, parts, data, Edit.ATTACH));
        var review = screen.action("Review", 50, data -> edit(draft, parts, data, Edit.REVIEW));
        if (bedrock) {
            // Geyser appends the exit action. Keep Review first so Submit only previews.
            screen.buttons(review, attach);
            if (parts.size() == 1)
                screen.inputButton("Long letter", data -> edit(draft, parts, data, Edit.EXPAND));
            screen.buttons(recipient);
        } else screen.buttons(recipient, attach, review);
        screen.show(title, 3, "Close letter", data -> edit(draft, parts, data, Edit.CLOSE));
    }

    private Component address(MailScreen screen, Letter draft, boolean bedrock, boolean paper) {
        if (bedrock)
            return Component.literal(
                    draft.recipient() == null
                            ? "Choose a player"
                            : "Letter to " + draft.recipient().name());
        String address =
                "To   "
                        + (draft.recipient() == null
                                ? "Choose a player"
                                : draft.recipient().name());
        if (paper) {
            screen.line(Stationery.sheet(), 300);
            screen.line(Stationery.ink(address), 240);
            return Stationery.heading("Write Letter");
        }
        screen.line(address, ChatFormatting.GOLD);
        return Component.literal("Write Letter");
    }

    private void fields(
            MailScreen screen, Letter draft, boolean paper, boolean bedrock, List<String> parts) {
        var subject = paper ? Stationery.ink("Subject") : Component.literal("Subject");
        screen.textField(
                "subject", subject, draft.subject(), MailText.MAX_SUBJECT, Optional.empty());
        if (bedrock) {
            for (int i = 0; i < parts.size(); i++) {
                String label =
                        parts.size() == 1
                                ? "Letter (" + MailText.BEDROCK_FIELD + ") or Long letter"
                                : "Letter " + (i + 1) + "/" + parts.size();
                screen.textField(fieldKey(i), label, parts.get(i), MailText.BEDROCK_FIELD);
            }
            return;
        }
        var letter = paper ? Stationery.ink("Letter") : Component.literal("Letter");
        var multiline = new TextInput.MultilineOptions(Optional.empty(), Optional.of(36));
        screen.textField("letter", letter, draft.body(), MailText.MAX_BODY, Optional.of(multiline));
    }

    private static String fieldKey(int index) {
        return index == 0 ? "letter" : "letter" + (index + 1);
    }

    private void edit(Letter draft, List<String> parts, CompoundTag data, Edit action) {
        String rawSubject = data.getStringOr("subject", draft.subject());
        var submitted =
                IntStream.range(0, parts.size())
                        .mapToObj(i -> data.getStringOr(fieldKey(i), parts.get(i)))
                        .toList();
        String rawBody = String.join("", submitted);
        String subject = MailText.display(rawSubject);
        String body = MailText.display(rawBody);
        if (!MailText.valid(subject, body)) {
            // Ten native fields can hold 40 more characters than a letter. Keep the
            // overflow editable in this dialog without saving an invalid draft.
            if (parts.size() > 1
                    && MailText.valid(subject, "")
                    && submitted.stream()
                            .allMatch(part -> part.length() <= MailText.BEDROCK_FIELD)) {
                draft.setSubject(subject);
                compose(
                        draft,
                        "Letter too long. "
                                + body.length()
                                + "/"
                                + MailText.MAX_BODY
                                + " characters.",
                        submitted);
                return;
            }
            compose(draft, "Check the text length and keep the subject on one line.");
            return;
        }
        draft.setSubject(subject);
        draft.setBody(body);
        if (!subject.equals(rawSubject) || !body.equals(rawBody)) {
            compose(draft, "Removed formatting symbols. Check your letter.");
            return;
        }
        if (!draft.empty()) Post.drafts(player).put(player.getUUID(), draft);
        if (action == Edit.CLOSE) {
            if (draft.empty()) discard(draft);
            else closeDraft(draft);
        } else if (action == Edit.EXPAND) {
            compose(draft, "", MailText.bedrockParts(body));
        } else if (action == Edit.ATTACH) {
            new AttachmentPicker(player, draft, origin).open();
        } else if (action == Edit.RECIPIENT || draft.recipient() == null) {
            RecipientSearch.start(player, draft, origin, "");
        } else if (!draft.addressed(player)) {
            draft.clearRecipient();
            compose(draft, "Player list changed. Choose again.");
        } else if (draft.empty()) {
            compose(draft, "Write a letter or attach an item.");
        } else {
            review(draft);
        }
    }

    void choosePlayer(Letter draft, List<NameAndId> matches, String query, int start) {
        var screen = new MailScreen(player, origin);
        int end = Math.min(start + CONTACT_PAGE_SIZE, matches.size());
        for (var match : matches.subList(start, end)) {
            screen.button(
                    match.name(),
                    220,
                    () -> {
                        draft.addressTo(match);
                        compose(draft, "");
                    });
        }
        if (start > 0)
            screen.button(
                    "< Previous",
                    () -> choosePlayer(draft, matches, query, start - CONTACT_PAGE_SIZE));
        if (end < matches.size())
            screen.button("Next >", () -> choosePlayer(draft, matches, query, end));
        if (Post.bedrock(player)) {
            screen.show("Choose a player", 1, "Back", () -> compose(draft, ""));
            return;
        }
        screen.button("Edit search", () -> RecipientSearch.start(player, draft, origin, query));
        var title =
                Component.literal(query.isEmpty() ? "Choose a player" : "To   " + query)
                        .append(Component.literal("   ↑ ↓   Enter").withStyle(ChatFormatting.GRAY));
        screen.show(title, 1, "Back to letter", () -> compose(draft, ""));
    }

    private void review(Letter draft) {
        var screen = new MailScreen(player, origin);
        screen.line("To " + draft.recipient().name(), ChatFormatting.GOLD);
        if (!draft.subject().isEmpty()) screen.line(draft.subject(), ChatFormatting.AQUA);
        if (!draft.body().isEmpty()) screen.line(draft.body(), ChatFormatting.WHITE);
        if (Post.bedrock(player) && draft.body().length() == MailText.BEDROCK_FIELD)
            screen.line(
                    "First box full. Check the ending or choose Edit letter to continue.",
                    ChatFormatting.YELLOW);
        draft.attachments().values().forEach(screen::preview);
        var send = screen.action("Send", 145, data -> send(draft));
        var edit = screen.action("Edit letter", 145, data -> compose(draft, ""));
        // Confirmation actions stay in the footer even for a full-length letter.
        screen.confirm("Review your letter", send, edit);
    }

    private void send(Letter draft) {
        var result = draft.send(player);
        String notice =
                switch (result) {
                    case SENT -> "Delivered to " + draft.recipient().name() + ".";
                    case OUT_OF_REACH -> "Move closer to the mailbox.";
                    case INVALID_RECIPIENT -> "Choose a recipient.";
                    case INVALID_LETTER -> "Check your letter.";
                    case DISABLED -> "Sending is disabled.";
                    case PARCEL_LIMIT -> "You have reached your outstanding parcel limit.";
                    case INVENTORY_CHANGED -> "Your inventory changed. Reselect the attachments.";
                    case PACKING_FAILED -> "This item could not be packed.";
                    case DELIVERY_FAILED -> "Delivery failed. Please retry.";
                };
        if (result == Letter.SendResult.SENT) origin.show(player, notice);
        else compose(draft, notice);
    }
}
