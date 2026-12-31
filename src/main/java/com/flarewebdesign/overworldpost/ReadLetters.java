package com.flarewebdesign.overworldpost;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Saved set of letter IDs that their recipients have opened. */
public final class ReadLetters extends SavedData {
    // Only read markers. Fabric Mail owns every message and item.
    private static final SavedDataType<ReadLetters> TYPE =
            new SavedDataType<>(
                    Identifier.fromNamespaceAndPath("overworld_post", "read"),
                    () -> new ReadLetters(Set.of()),
                    UUIDUtil.CODEC_SET.fieldOf("ids").codec().xmap(ReadLetters::new, r -> r.ids),
                    null);
    private final Set<UUID> ids;

    private ReadLetters(Set<UUID> ids) {
        this.ids = new HashSet<>(ids);
    }

    public static ReadLetters get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    boolean contains(UUID id) {
        return ids.contains(id);
    }

    void prune(Set<UUID> current) {
        if (ids.retainAll(current)) setDirty();
    }

    public void mark(UUID id) {
        if (ids.add(id)) setDirty();
    }
}
