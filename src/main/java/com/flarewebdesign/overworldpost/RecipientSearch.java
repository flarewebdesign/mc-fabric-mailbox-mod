package com.flarewebdesign.overworldpost;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.AnvilInputGui;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Anvil screen that searches recipients as the player types. A dialog text field reports only on
 * submit.
 */
final class RecipientSearch extends AnvilInputGui {
    private static final int PAUSE_TICKS = 8;
    private static final Pattern PRINTABLE = Pattern.compile("[a-zA-Z0-9_.? -]{1,24}");
    private final boolean stationery;
    private final Letter draft;
    private final MailList origin;
    private final List<NameAndId> contacts;
    private List<NameAndId> matches;
    private String query;
    private int remainingTicks;

    static void start(ServerPlayer player, Letter draft, MailList origin, String initial) {
        if (!Post.allowed(player)) return;
        var contacts = Post.contacts(player).others(player);
        if (contacts.isEmpty()) {
            new LetterComposer(player, origin).compose(draft, "No other players have joined yet.");
        } else if (Post.bedrock(player)) {
            new LetterComposer(player, origin).choosePlayer(draft, contacts, "", 0);
        } else if (!new RecipientSearch(
                        player, draft, origin, contacts, initial, Stationery.available(player))
                .open()) {
            new LetterComposer(player, origin).compose(draft, "Could not open recipient search.");
        }
    }

    private RecipientSearch(
            ServerPlayer player,
            Letter draft,
            MailList origin,
            List<NameAndId> contacts,
            String initial,
            boolean stationery) {
        super(player, stationery);
        this.stationery = stationery;
        this.draft = draft;
        this.origin = origin;
        this.contacts = contacts;
        query = initial;
        setLockPlayerInventory(true);
        if (!initial.isEmpty()) setDefaultInputValue(initial);
        if (stationery) {
            // Only this screen uses the letter overlay. Its cutout leaves the native edit box
            // interactive.
            setTitle(Stationery.address());
            setSlot(0, button(Stationery.HELP, () -> {}).setName(Stationery.input(initial)));
            setSlot(1, button(Stationery.HELP, () -> {}));
            setSlot(2, button(Stationery.HELP, () -> {}));
            setSlot(34, button(Stationery.GAP, () -> {}));
            for (int i = 0; i < 4; i++) {
                setSlot(30 + i, button(Stationery.LIST, this::list));
                setSlot(35 + i, button(Stationery.BACK, this::back));
            }
        } else {
            setTitle(Component.literal("To   Type a name"));
            setSlot(
                    1,
                    new GuiElementBuilder(Items.BOOK)
                            .setName(Component.literal("Browse all players"))
                            .setCallback(() -> choose(contacts, "")));
        }
        updateMatches();
    }

    private static GuiElementBuilder button(Component focus, Runnable onClick) {
        return new GuiElementBuilder(Items.PAPER)
                .model(Stationery.BLANK)
                .setName(Component.empty())
                .setComponent(DataComponents.TOOLTIP_STYLE, Stationery.ADDRESS)
                .addLoreLineRaw(focus)
                .setCallback(onClick);
    }

    private void back() {
        if (!isOpen() || !Post.allowed(getPlayer())) return;
        close();
        new LetterComposer(getPlayer(), origin).compose(draft, "");
    }

    private void list() {
        if (matches.isEmpty()) choose(contacts, "");
        else choose(matches, query.strip());
    }

    private void drawRows(List<NameAndId> previous) {
        // The virtual inventory is three clickable lines. No player items are exposed.
        for (int row = 0; row < 3; row++) {
            if (previous != null && row >= previous.size() && row >= matches.size()) continue;
            int start = 3 + row * 9;
            if (row < matches.size()) {
                var contact = matches.get(row);
                if (previous != null && row < previous.size() && contact.equals(previous.get(row)))
                    continue;
                drawRow(
                        start,
                        contact.name(),
                        () -> {
                            if (!isOpen()
                                    || !Post.allowed(getPlayer())
                                    || !matches.contains(contact)) return;
                            draft.addressTo(contact);
                            back();
                        });
            } else if (row == 0) {
                drawRow(start, "No matches", this::list);
            } else {
                var paper = row == 1 ? Stationery.EMPTY_SECOND : Stationery.EMPTY_THIRD;
                for (int i = 0; i < 9; i++) setSlot(start + i, button(paper, () -> {}));
            }
        }
    }

    private void drawRow(int start, String name, Runnable action) {
        // Open the full native list for names the compact alphabet cannot represent.
        boolean fits = PRINTABLE.matcher(name).matches();
        String label = fits ? name : "View full name";
        var focus = Stationery.focus((start - 3) / 9, label);
        for (int i = 0; i < 9; i++) {
            var item = button(focus, fits ? action : this::list);
            int offset = (i - 1) * 3;
            if (offset >= 0 && offset < label.length()) {
                var chars =
                        label.substring(offset, Math.min(offset + 3, label.length()))
                                .chars()
                                .mapToObj(Character::toString)
                                .toList();
                item.model(Stationery.NAME)
                        .setCustomModelData(List.of(), List.of(), chars, List.of());
            }
            setSlot(start + i, item);
        }
    }

    @Override
    public void onInput(String text) {
        if (!isOpen() || !Post.allowed(getPlayer()) || text.equals(query)) return;
        query = text;
        remainingTicks = 0;
        updateMatches();
        if (!stationery && !matches.isEmpty() && !query.isBlank()) remainingTicks = PAUSE_TICKS;
    }

    private void updateMatches() {
        String prefix = query.strip();
        var previous = matches;
        matches =
                query.length() > 32 || query.chars().anyMatch(Character::isISOControl)
                        ? List.of()
                        : contacts.stream()
                                .filter(c -> MailText.matchesRecipient(c.name(), prefix))
                                .toList();
        if (stationery) {
            drawRows(previous);
            return;
        }
        if (matches.isEmpty()) {
            setSlot(
                    2,
                    new GuiElementBuilder(Items.BARRIER)
                            .setName(Component.literal("No match. Try fewer letters.")));
            return;
        }
        var result =
                new GuiElementBuilder(Items.PAPER)
                        .setName(
                                Component.literal(
                                        matches.size() == 1
                                                ? "1 player"
                                                : matches.size() + " players"))
                        .setCallback(() -> choose(matches, prefix));
        matches.stream().limit(5).forEach(c -> result.addLoreLine(Component.literal(c.name())));
        setSlot(2, result);
    }

    @Override
    public void onTick() {
        if (remainingTicks > 0 && --remainingTicks == 0) {
            choose(matches, query.strip());
        }
    }

    private void choose(List<NameAndId> matches, String prefix) {
        if (!isOpen() || !Post.allowed(getPlayer())) return;
        close();
        new LetterComposer(getPlayer(), origin).choosePlayer(draft, matches, prefix, 0);
    }

    @Override
    public void onPlayerClose(boolean allowed) {
        if (allowed) new LetterComposer(getPlayer(), origin).compose(draft, "");
    }
}
