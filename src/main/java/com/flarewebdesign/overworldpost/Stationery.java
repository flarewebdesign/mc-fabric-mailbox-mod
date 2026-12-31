package com.flarewebdesign.overworldpost;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Text components for the illustrated letter screens drawn by the resource pack. */
final class Stationery {
    static final Identifier BLANK = asset("blank");
    static final Identifier NAME = asset("name");
    static final Identifier ADDRESS = asset("address");
    private static final FontDescription FOCUS = new FontDescription.Resource(asset("focus"));
    private static final FontDescription FONT = new FontDescription.Resource(asset("letter"));

    private Stationery() {}

    private static Identifier asset(String path) {
        return Identifier.fromNamespaceAndPath("overworld_post", path);
    }

    static boolean available(ServerPlayer player) {
        return Stationery.class.getResource("/overworld-post-stationery") != null
                && PolymerResourcePackUtils.hasMainPack(player.connection);
    }

    private static Component glyph(String text) {
        return Component.literal(text)
                .withStyle(style -> style.withFont(FONT).withColor(0xffffff).withoutShadow());
    }

    static Component address() {
        return Component.empty().append(glyph("\ue000\ue001\ue002")).append(ink("Write Letter"));
    }

    // The private font encodes a strip or letter in the tint's blue byte.
    // text.vsh reserves 0..95 for three 32-position name rows.
    static final Component LIST = mark(0xe101, 96);
    static final Component BACK = mark(0xe102, 97);
    static final Component GAP = mark(0xe103, 98);
    static final Component HELP = mark(0xe104, 99);
    static final Component EMPTY_SECOND = mark(0xe105, 100);
    static final Component EMPTY_THIRD = mark(0xe106, 101);

    static Component input(String prefix) {
        // Preserve the anvil's initial text without printing it in the tooltip.
        return Component.literal(prefix).withStyle(style -> style.withFont(FOCUS));
    }

    static Component focus(int row, String label) {
        int base = row * 32;
        var line = Component.empty().append(mark(0xe100, base));
        for (int i = 0; i < label.length(); i++) {
            int narrow = i % 3 == 2 ? 128 : 0;
            if (label.charAt(i) != ' ')
                line.append(mark(0xe200 + narrow + label.charAt(i), base + 1 + i));
        }
        return line;
    }

    private static Component mark(int code, int position) {
        return Component.literal(Character.toString(code))
                .withStyle(
                        style ->
                                style.withFont(FOCUS)
                                        .withColor(0x0de100 + position)
                                        .withItalic(false)
                                        .withoutShadow());
    }

    static Component sheet() {
        // Cancel the 1px spacing between the halves of the sheet.
        return glyph("\ue004\ue005\ue007\ue006\ue004");
    }

    static Component ink(String label) {
        return Component.literal(label)
                .withStyle(style -> style.withColor(0x493328).withoutShadow());
    }

    static Component heading(String title) {
        return Component.empty().append(glyph("\ue003")).append("  ").append(title);
    }
}
