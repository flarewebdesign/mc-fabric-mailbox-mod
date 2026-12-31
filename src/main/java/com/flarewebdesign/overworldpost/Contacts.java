package com.flarewebdesign.overworldpost;

import net.borisshoes.borislib.BorisLib;
import net.borisshoes.borislib.datastorage.DataAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/** Server-thread index. Load persisted names once, then update only the joining player. */
final class Contacts {
    private final Map<UUID, NameAndId> known = new HashMap<>();
    private final Map<UUID, NameAndId> online = new HashMap<>();
    private final Map<UUID, NameAndId> reachable = new HashMap<>();
    private List<NameAndId> sorted = List.of();

    void load() {
        for (var data : DataAccess.snapshotAllPlayerData(BorisLib.PLAYER_DATA_KEY).values()) {
            String name = data.getUsername();
            if (name != null
                    && !name.isBlank()
                    && !data.getPlayerID().toString().equals(BorisLib.BLANK_UUID))
                known.put(data.getPlayerID(), new NameAndId(data.getPlayerID(), name));
        }
        rebuild();
    }

    void joined(ServerPlayer player) {
        var entry = new NameAndId(player.getGameProfile());
        known.put(entry.id(), entry);
        online.put(entry.id(), entry);
        rebuild();
    }

    void left(UUID id) {
        online.remove(id);
        rebuild();
    }

    private void rebuild() {
        var names = new TreeMap<String, NameAndId>(String.CASE_INSENSITIVE_ORDER);
        var ambiguous = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (var entry : known.values()) {
            if (names.put(entry.name(), entry) != null) ambiguous.add(entry.name());
        }
        ambiguous.forEach(names::remove);
        for (var entry : online.values()) names.put(entry.name(), entry);
        sorted = List.copyOf(names.values());
        reachable.clear();
        sorted.forEach(entry -> reachable.put(entry.id(), entry));
    }

    Optional<NameAndId> find(ServerPlayer player, UUID id) {
        return id == null || id.equals(player.getUUID())
                ? Optional.empty()
                : Optional.ofNullable(reachable.get(id));
    }

    List<NameAndId> others(ServerPlayer player) {
        return sorted.stream().filter(n -> !n.id().equals(player.getUUID())).toList();
    }
}
