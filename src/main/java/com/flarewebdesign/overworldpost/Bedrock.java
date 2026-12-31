package com.flarewebdesign.overworldpost;

import net.minecraft.server.level.ServerPlayer;

import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomItemsEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineResourcePacksEvent;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.api.predicate.item.ItemMatchPredicate;
import org.geysermc.geyser.api.util.CreativeCategory;
import org.geysermc.geyser.api.util.Identifier;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Geyser bridge for the Bedrock mailbox models and kit icon. Loaded only when Geyser Fabric is
 * installed. Geyser calls it from network threads.
 */
final class Bedrock implements EventRegistrar, Mailbox.BedrockModels {
    private static final UUID PACK = UUID.fromString("00c9a8b8-8e19-44c1-9ea0-8336dff2cfa7");
    private final ConcurrentHashMap<UUID, CustomEntityDefinition> models =
            new ConcurrentHashMap<>();
    private volatile boolean packLoaded;
    private volatile boolean entitiesRegistered;
    private final CustomEntityDefinition down = CustomEntityDefinition.of("overworld_post:mailbox");
    private final CustomEntityDefinition up =
            CustomEntityDefinition.of("overworld_post:mailbox_unread");
    private final CustomEntityDefinition barrelDown =
            CustomEntityDefinition.of("overworld_post:mailbox_barrel");
    private final CustomEntityDefinition barrelUp =
            CustomEntityDefinition.of("overworld_post:mailbox_barrel_unread");

    static Mailbox.BedrockModels initialize() {
        var bridge = new Bedrock();
        var bus = GeyserApi.api().eventBus();
        bus.subscribe(
                bridge,
                GeyserDefineCustomItemsEvent.class,
                event -> {
                    var barrel = Identifier.of("minecraft:barrel");
                    var kit = Identifier.of("overworld_post:mailbox_kit");
                    event.register(
                            barrel,
                            CustomItemDefinition.builder(kit, barrel)
                                    .displayName("Overworld Post Mailbox")
                                    .bedrockOptions(
                                            CustomItemBedrockOptions.builder()
                                                    .icon("overworld_post_mailbox")
                                                    .creativeCategory(CreativeCategory.ITEMS))
                                    .predicate(
                                            ItemMatchPredicate.customModelData(
                                                    0, "overworld_post:mailbox_kit"))
                                    .build());
                });
        bus.subscribe(
                bridge,
                GeyserDefineEntitiesEvent.class,
                event -> {
                    event.register(bridge.down);
                    event.register(bridge.up);
                    event.register(bridge.barrelDown);
                    event.register(bridge.barrelUp);
                    bridge.entitiesRegistered = true;
                });
        bus.subscribe(
                bridge,
                GeyserDefineResourcePacksEvent.class,
                event -> {
                    bridge.packLoaded =
                            event.resourcePacks().stream()
                                    .anyMatch(pack -> PACK.equals(pack.manifest().header().uuid()));
                    Post.LOGGER.info("Bedrock mailbox pack loaded: {}", bridge.packLoaded);
                });
        bus.subscribe(bridge, ServerSpawnEntityEvent.class, bridge::spawn);
        return bridge;
    }

    static boolean player(ServerPlayer player) {
        return GeyserApi.api().isBedrockPlayer(player.getUUID());
    }

    @Override
    public boolean render(ServerPlayer viewer) {
        return entitiesRegistered && packLoaded && player(viewer);
    }

    @Override
    public void track(UUID id, boolean raised, boolean standing) {
        if (standing) models.put(id, raised ? up : down);
        else models.put(id, raised ? barrelUp : barrelDown);
    }

    @Override
    public void forget(UUID id) {
        models.remove(id);
    }

    private void spawn(ServerSpawnEntityEvent event) {
        var model = models.get(event.uuid());
        if (model == null) return;
        event.definition(model);
        // Keep use and mining on the real anchor, not the virtual model.
        event.preSpawnConsumer(
                entity -> {
                    entity.override(GeyserEntityDataTypes.WIDTH, 0f);
                    entity.override(GeyserEntityDataTypes.HEIGHT, 0f);
                });
    }
}
