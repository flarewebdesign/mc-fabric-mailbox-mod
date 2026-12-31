package com.flarewebdesign.overworldpost;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.sgui.api.SguiUtils;

import net.borisshoes.fabricmail.MailGui;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.attachment.v1.GlobalAttachmentsProvider;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;

/** Mod entry point. Tracks placed mailboxes and decides who may use them. */
public final class Post implements ModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("Overworld Post");
    static final boolean GEYSER = FabricLoader.getInstance().isModLoaded("geyser-fabric");

    private static final int REFRESH_TICKS = 20;
    private static final String KEY = "overworld_post";
    private static final ResourceKey<Recipe<?>> MAILBOX_RECIPE =
            ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(KEY, "mailbox"));
    private static final AttachmentType<State> RUNTIME =
            AttachmentRegistry.createDefaulted(
                    Identifier.fromNamespaceAndPath(KEY, "runtime"), State::new);

    // Fabric owns one transient instance per server. Only ReadLetters and Fabric Mail persist.
    private static final class State {
        final Contacts contacts = new Contacts();
        final Map<UUID, Letter> drafts = new HashMap<>();
        final Map<BlockEntity, Mailbox> boxes = new IdentityHashMap<>();
        final Map<ServerPlayer, BlockEntity> sessions = new IdentityHashMap<>();
        final Map<ServerPlayer, MailScreen> screens = new IdentityHashMap<>();
        final Mailbox.BedrockModels bridge = GEYSER ? Bedrock.initialize() : null;

        void register(BlockEntity entity) {
            boxes.computeIfAbsent(entity, e -> new Mailbox(e, bridge));
        }
    }

    static boolean bedrock(ServerPlayer player) {
        return GEYSER && Bedrock.player(player);
    }

    private static State state(MinecraftServer server) {
        return ((GlobalAttachmentsProvider) server)
                .globalAttachments()
                .getAttachedOrCreate(RUNTIME);
    }

    static Contacts contacts(ServerPlayer player) {
        return state(player.level().getServer()).contacts;
    }

    static Map<UUID, Letter> drafts(ServerPlayer player) {
        return state(player.level().getServer()).drafts;
    }

    static Map<ServerPlayer, MailScreen> screens(ServerPlayer player) {
        return state(player.level().getServer()).screens;
    }

    @Override
    public void onInitialize() {
        MailboxTop.register();
        PolymerResourcePackUtils.addModAssets(KEY);
        // Subscribe before Geyser defines its packs and custom models.
        ServerLifecycleEvents.SERVER_STARTING.register(Post::state);
        ServerLifecycleEvents.SERVER_STARTED.register(
                server -> {
                    Parcels.migrate(server.registryAccess());
                    state(server).contacts.load();
                });
        registerAnchors();
        registerInteractions();
        ServerTickEvents.END_SERVER_TICK.register(Post::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(Post::stop);
    }

    public static boolean mailboxBarrel(BlockEntity entity) {
        return entity instanceof BarrelBlockEntity && hasMailboxMarker(entity);
    }

    private static void registerAnchors() {
        ItemStorage.SIDED.registerForBlocks(
                (level, pos, state, entity, side) -> mailboxBarrel(entity) ? Storage.empty() : null,
                Blocks.BARREL);
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(
                (entity, level) -> {
                    if (isAnchor(entity) && hasMailboxMarker(entity))
                        state(level.getServer()).register(entity);
                });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(
                (entity, level) -> {
                    if (!isAnchor(entity)) return;
                    Mailbox box = state(level.getServer()).boxes.remove(entity);
                    if (box != null) box.destroy();
                });
        LootTableEvents.MODIFY_DROPS.register(
                (table, context, drops) -> {
                    var entity = context.getOptional(LootContextParams.BLOCK_ENTITY);
                    if (!isAnchor(entity) || drops.isEmpty()) return;
                    if (entity.getBlockState()
                            .getBlock()
                            .getLootTable()
                            .filter(table::is)
                            .isPresent())
                        replaceDrop(entity, context.getLevel().getServer(), drops);
                });
    }

    private static void registerInteractions() {
        UseBlockCallback.EVENT.register(
                (player, level, hand, hit) -> {
                    if (!(player instanceof ServerPlayer actor)) return InteractionResult.PASS;
                    var pos = hit.getBlockPos();
                    BlockEntity entity =
                            level.getBlockEntity(
                                    MailboxTop.isPaired(level, pos) ? pos.below() : pos);
                    if (box(entity) == null) return InteractionResult.PASS;
                    return use(actor, entity, player.isShiftKeyDown());
                });
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> state(server).contacts.joined(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    state(server).contacts.left(handler.player.getUUID());
                    state(server).sessions.remove(handler.player);
                    MailScreen.clear(handler.player);
                });
    }

    private static void stop(MinecraftServer server) {
        State runtime = state(server);
        runtime.sessions.keySet().forEach(MailScreen::clear);
        runtime.sessions.clear();
        runtime.screens.clear();
        runtime.boxes.values().forEach(Mailbox::destroy);
        runtime.boxes.clear();
    }

    private static void replaceDrop(
            BlockEntity entity, MinecraftServer server, List<ItemStack> drops) {
        // The anchor can be unloaded before the loot roll.
        if (!hasMailboxMarker(entity)) return;
        var recipe = server.getRecipeManager().byKey(MAILBOX_RECIPE);
        if (recipe.isEmpty() || !(recipe.orElseThrow().value() instanceof ShapelessRecipe mailbox))
            return;
        var kit = mailbox.assemble(CraftingInput.EMPTY);
        if (!isKit(kit)) return;
        var original = entity.getBlockState().getBlock().asItem();
        for (int i = 0; i < drops.size(); i++) {
            if (drops.get(i).is(original)) {
                drops.set(i, kit);
                return;
            }
        }
    }

    private static boolean isAnchor(BlockEntity entity) {
        return entity instanceof BarrelBlockEntity
                || (entity instanceof SignBlockEntity
                        && entity.getBlockState().is(Blocks.OAK_SIGN));
    }

    public static boolean isKit(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getString(KEY).orElse("").equals("kit");
    }

    private static String marker(BlockEntity entity) {
        CustomData data = entity.components().get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(KEY).orElse("");
    }

    // Keep the original UUID marker for save compatibility. It grants no ownership.
    private static boolean hasMailboxMarker(BlockEntity entity) {
        String id = marker(entity);
        if (id.isEmpty() || id.equals("kit")) return false;
        try {
            UUID.fromString(id);
            return true;
        } catch (IllegalArgumentException malformed) {
            LOGGER.warn("Invalid mailbox marker at {}", entity.getBlockPos());
            return false;
        }
    }

    public static void placed(ServerPlayer player, BlockEntity entity) {
        if (!isAnchor(entity) || !marker(entity).equals("kit")) return;
        if (entity instanceof SignBlockEntity sign) sign.setWaxed(true);
        CustomData tag = entity.components().get(DataComponents.CUSTOM_DATA);
        entity.setComponents(
                DataComponentMap.builder()
                        .addAll(entity.components())
                        .set(
                                DataComponents.CUSTOM_DATA,
                                tag.update(t -> t.putString(KEY, player.getUUID().toString())))
                        .build());
        entity.setChanged();
        state(player.level().getServer()).register(entity);
        if (entity instanceof SignBlockEntity)
            MailboxTop.placeIfClear(player.level(), entity.getBlockPos().above());
        player.sendSystemMessage(
                Component.literal(
                        "Mailbox placed. Everyone can check their own mail here. Sneak-use to"
                                + " write."));
    }

    static InteractionResult use(ServerPlayer player, BlockEntity entity, boolean write) {
        var sessions = state(player.level().getServer()).sessions;
        sessions.put(player, entity);
        if (!allowed(player)) {
            sessions.remove(player);
            player.sendSystemMessage(Component.literal("Move closer to the mailbox."));
            return InteractionResult.FAIL;
        }
        MailScreen.open(player, write);
        return InteractionResult.SUCCESS;
    }

    public static boolean allowed(ServerPlayer player) {
        var runtime = state(player.level().getServer());
        BlockEntity entity = runtime.sessions.get(player);
        Mailbox box = runtime.boxes.get(entity);
        return box != null
                && !entity.isRemoved()
                && player.connection.isAcceptingMessages()
                && player.isAlive()
                && !player.isSpectator()
                && player.level() == entity.getLevel()
                && player.isWithinBlockInteractionRange(entity.getBlockPos(), 0)
                && player.level().getBlockEntity(entity.getBlockPos()) == entity;
    }

    static void tick(MinecraftServer server) {
        var runtime = state(server);
        runtime.sessions.keySet().removeIf(Post::closeInvalidSession);
        if (server.getTickCount() % REFRESH_TICKS == 0 && !runtime.boxes.isEmpty()) refresh(server);
    }

    private static boolean closeInvalidSession(ServerPlayer player) {
        if (allowed(player)) return false;
        MailScreen.clear(player);
        var screen = SguiUtils.getCurrentGui(player);
        if (screen instanceof MailGui
                || screen instanceof AttachmentPicker
                || screen instanceof RecipientSearch) {
            player.closeContainer();
        }
        return true;
    }

    public static void notifyLogin(ServerPlayer player) {
        var read = ReadLetters.get(player.level().getServer());
        int unread = 0;
        int parcels = 0;
        for (var mail : Letter.storage().getMailsFor(player)) {
            if (!read.contains(mail.uuid())) unread++;
            if (!mail.parcel().isEmpty()) parcels++;
        }
        if (unread == 0 && parcels == 0) return;
        var notices = new StringJoiner(" · ");
        if (unread > 0) notices.add(unread + " unread");
        if (parcels > 0) notices.add(parcels + (parcels == 1 ? " parcel" : " parcels"));
        player.sendSystemMessage(
                Component.literal("Mail: " + notices + ". Visit any mailbox.")
                        .withStyle(ChatFormatting.GOLD));
    }

    static void refresh(MinecraftServer server) {
        var receipts = ReadLetters.get(server);
        Set<UUID> current = new HashSet<>();
        Set<UUID> waiting = new HashSet<>();
        var runtime = state(server);
        var screens = runtime.screens.values();
        var inboxes = MailScreen.openInboxes(screens);
        for (var message : Letter.storage().getMails()) {
            current.add(message.uuid());
            var recipient = message.recipientId();
            if (recipient == null) continue;
            var inbox = inboxes.get(recipient);
            if (inbox != null) inbox.add(message);
            if (!receipts.contains(message.uuid())) waiting.add(recipient);
        }
        receipts.prune(current);
        MailScreen.refreshInboxes(screens, inboxes);
        var snapshot = Set.copyOf(waiting);
        runtime.boxes.forEach(
                (entity, box) -> {
                    box.attach(entity);
                    box.update(snapshot);
                });
    }

    static Mailbox box(BlockEntity entity) {
        if (entity == null || !(entity.getLevel() instanceof ServerLevel level)) return null;
        return state(level.getServer()).boxes.get(entity);
    }
}
