package com.flarewebdesign.overworldpost;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.util.Optional;

/** Dialog for reading one letter and acting on its parcel. */
public final class LetterReader {
    private final ServerPlayer player;
    private final MailList origin;

    private LetterReader(ServerPlayer player, MailList origin) {
        this.player = player;
        this.origin = origin;
    }

    public static void view(ServerPlayer player, MailMessage mail) {
        view(
                player,
                mail,
                player.getUUID().equals(mail.senderId()) ? MailList.SENT : MailList.INBOX);
    }

    static void view(ServerPlayer player, MailMessage mail, MailList origin) {
        if (!Post.allowed(player) || !Letter.permitted(player, "gui")) return;
        if (Letter.storage().getMail(mail.uuid()) != mail) {
            origin.show(player, "That letter is no longer available.");
            return;
        }
        boolean sent = player.getUUID().equals(mail.senderId());
        if (!sent && !player.getUUID().equals(mail.recipientId())) return;
        if (!Letter.permitted(player, sent ? "list" : "read")) return;
        if (!sent) ReadLetters.get(player.level().getServer()).mark(mail.uuid());
        new LetterReader(player, origin).read(mail, sent);
    }

    private void read(MailMessage mail, boolean sent) {
        var screen = new MailScreen(player, origin);
        screen.line(
                (sent ? "To " + mail.recipient() : "From " + mail.sender()), ChatFormatting.GOLD);
        int end = mail.message().indexOf('\n');
        if (end < 0) screen.line(MailText.display(mail.message()), ChatFormatting.WHITE);
        else {
            screen.line(MailText.subject(mail.message()), ChatFormatting.AQUA);
            String message = mail.message().substring(end + 1);
            if (!message.isBlank()) screen.line(MailText.display(message), ChatFormatting.WHITE);
        }
        var sender =
                sent
                        ? Optional.<NameAndId>empty()
                        : Post.contacts(player).find(player, mail.senderId());
        if (mail.parcel().isEmpty()) {
            screen.button(
                    sent ? "Recall letter" : "Delete letter",
                    () ->
                            confirm(
                                    sent ? "Recall this letter?" : "Delete this letter?",
                                    () -> removeLetter(mail, sent),
                                    () -> view(player, mail, origin)));
        } else {
            parcelActions(screen, mail, sent, sender.isPresent());
        }
        if (!sent) sender.ifPresent(to -> screen.button("Reply", () -> reply(mail, to)));
        screen.show("Letter", 2, origin.folder().label, () -> origin.show(player, ""));
    }

    private void parcelActions(
            MailScreen screen, MailMessage mail, boolean sent, boolean canReturn) {
        var stacks = Letter.unpack(player, mail);
        if (stacks.isEmpty()) {
            screen.line("Parcel unavailable. Items remain in the mailbox.", ChatFormatting.RED);
            return;
        }
        stacks.forEach(screen::preview);
        if (!sent) screen.button("Take all", () -> collect(mail, false));
        if (sent || canReturn)
            screen.button(
                    sent ? "Recall parcel" : "Return to sender",
                    () ->
                            confirm(
                                    sent ? "Recall this parcel?" : "Return to sender’s inbox?",
                                    () -> collect(mail, true),
                                    () -> view(player, mail, origin)));
    }

    private void removeLetter(MailMessage mail, boolean sent) {
        boolean removed =
                Letter.permitted(player, sent ? "revoke" : "delete")
                        && Letter.storage().getMail(mail.uuid()) == mail
                        && mail.parcel().isEmpty()
                        && Letter.storage().removeMail(mail.uuid());
        if (removed) DataAccess.markGlobalDirty();
        origin.show(player, removed ? "Letter removed." : "Cannot remove this letter.");
    }

    private void reply(MailMessage mail, NameAndId to) {
        Letter draft = new Letter();
        draft.addressTo(to);
        draft.setSubject(MailText.replySubject(mail.message()));
        new LetterComposer(player, origin).reply(draft);
    }

    private void confirm(String title, Runnable yes, Runnable no) {
        var screen = new MailScreen(player, origin);
        screen.button("Confirm", yes);
        screen.show(title, 1, "Cancel", no);
    }

    private void collect(MailMessage mail, boolean back) {
        String notice =
                switch (Letter.collect(player, mail, back)) {
                    case TAKEN -> "Items collected.";
                    case RECALLED -> "Parcel recalled. Items collected.";
                    case RETURNED -> "Returned to the sender’s inbox.";
                    case FULL -> "Make room in your inventory. The parcel is still attached.";
                    case UNAVAILABLE -> "Parcel unavailable.";
                };
        origin.show(player, notice);
    }
}
