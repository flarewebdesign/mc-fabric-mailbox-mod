package com.flarewebdesign.overworldpost;

import com.mojang.authlib.GameProfile;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.BlockDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.SguiUtils;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;

import net.borisshoes.borislib.BorisLib;
import net.borisshoes.borislib.callbacks.PendingItemReturns;
import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.network.protocol.game.ServerboundRenameItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.*;

import java.io.IOException;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Drives the isolated mailbox lab with simulated players before and after a restart. */
public class PostTest implements ModInitializer {
    static final BlockPos A = new BlockPos(8, 90, 8), B = A.east(3);
    private static MinecraftServer server;
    private static ServerLevel level;
    private static boolean ran;

    static MinecraftServer server() {
        return server;
    }

    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(
                s -> {
                    if (ran || !Boolean.getBoolean("post.isolated")) return;
                    // Simulated players do not load chunks for dropped item entities.
                    if (s.getTickCount() == 1) s.overworld().setChunkForced(0, 0, true);
                    if (s.getTickCount() < 12 || !s.overworld().isPositionEntityTicking(A)) return;
                    ran = true;
                    server = s;
                    level = s.overworld();
                    try {
                        tests();
                        System.out.println("OVERWORLD_TEST_DONE PASS");
                    } catch (Throwable e) {
                        e.printStackTrace();
                        System.out.println("OVERWORLD_TEST_DONE FAIL");
                    } finally {
                        level.setChunkForced(0, 0, false);
                    }
                });
    }

    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("POST_TEST OK " + name);
    }

    static class TestConnection extends ServerGamePacketListenerImpl {
        private Dialog dialog;
        private boolean connected = true;

        Dialog dialog() {
            return dialog;
        }

        void setConnected(boolean connected) {
            this.connected = connected;
        }

        int clearCount() {
            return cleared;
        }

        @Override
        public boolean isAcceptingMessages() {
            return connected;
        }

        MultiActionDialog menu() {
            return (MultiActionDialog) dialog;
        }

        private int cleared;
        private int signEditors;
        final List<Integer> breakStages = new ArrayList<>();
        final Set<Integer> retiredParts = new HashSet<>();
        final List<String> messages = new ArrayList<>();

        TestConnection(ServerPlayer p, GameProfile profile) {
            super(
                    PostTest.server,
                    new Connection(PacketFlow.SERVERBOUND),
                    p,
                    CommonListenerCookie.createInitial(profile, false));
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener listener) {
            if (packet instanceof ClientboundSystemChatPacket chat)
                messages.add(chat.content().getString());
            super.send(packet, listener);
        }

        @Override
        public void send(Packet<?> packet) {
            if (packet instanceof ClientboundOpenSignEditorPacket) signEditors++;
            if (packet instanceof ClientboundRemoveEntitiesPacket removed)
                retiredParts.addAll(removed.entityIds());
            if (packet instanceof ClientboundBlockDestructionPacket damage)
                breakStages.add(damage.getProgress());
            if (packet instanceof ClientboundClearDialogPacket) cleared++;
            if (packet instanceof ClientboundShowDialogPacket show) {
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
                try {
                    ClientboundShowDialogPacket.STREAM_CODEC.encode(buf, show);
                    dialog = ClientboundShowDialogPacket.STREAM_CODEC.decode(buf).dialog().value();
                } finally {
                    buf.release();
                }
            }
            super.send(packet);
        }

        boolean addressedTo(String name) {
            return dialog.common().body().stream()
                    .anyMatch(
                            b ->
                                    b instanceof PlainMessage m
                                            && m.contents().getString().equals("To   " + name));
        }

        void typeName(String text, int ticks) {
            var search = (RecipientSearch) SguiUtils.getCurrentGui(player);
            handleRenameItem(new ServerboundRenameItemPacket(text));
            advance(search, ticks);
        }

        String field(String key) {
            var control =
                    dialog.common().inputs().stream()
                            .filter(i -> i.key().equals(key))
                            .findFirst()
                            .orElseThrow()
                            .control();
            return ((TextInput) control).initial();
        }

        ServerboundCustomClickActionPacket press(String title, CompoundTag input) {
            var actions =
                    dialog instanceof ConfirmationDialog c
                            ? c.mainActions().stream()
                            : Stream.concat(
                                    menu().actions().stream(), menu().exitAction().stream());
            var button =
                    actions.filter(b -> b.button().label().getString().startsWith(title))
                            .findFirst()
                            .orElseThrow(
                                    () ->
                                            new AssertionError(
                                                    "Missing "
                                                            + title
                                                            + " in "
                                                            + dialog.common().title()));
            var action = (CustomAll) button.action().orElseThrow();
            var packet = new ServerboundCustomClickActionPacket(action.id(), Optional.of(input));
            handleCustomClickAction(packet);
            return packet;
        }
    }

    private static List<String> ink(RecipientSearch search, int slot) {
        return search.getGuiElement(slot)
                .getItemStack()
                .get(DataComponents.CUSTOM_MODEL_DATA)
                .strings();
    }

    private static void checkStrip(
            RecipientSearch search, int first, int width, Component expected) {
        boolean same =
                IntStream.range(first, first + width)
                        .allMatch(
                                slot -> {
                                    var stack = search.getGuiElement(slot).getItemStack();
                                    var lore = stack.get(DataComponents.LORE);
                                    return Stationery.ADDRESS.equals(
                                                    stack.get(DataComponents.TOOLTIP_STYLE))
                                            && lore != null
                                            && lore.lines().equals(List.of(expected));
                                });
        check(same, "shared hover for slots " + first + " through " + (first + width - 1));
    }

    private static void testStationery(ServerPlayer alice, TestConnection first) {
        var pack = PolymerResourcePackUtils.getMainUuid();
        first.handleResourcePackResponse(
                new ServerboundResourcePackPacket(
                        pack, ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED));
        check(Stationery.available(alice), "accepted pack enables stationery");
        first.press("Write", new CompoundTag());
        var search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        first.typeName("Ju", 40);
        check(
                search.isOpen()
                        && ink(search, 4).equals(List.of("J", "u", "l"))
                        && ink(search, 13).equals(List.of("J", "u", "n")),
                "inline matches stay on the page as you type");
        checkStrip(search, 0, 3, Stationery.HELP);
        checkStrip(search, 3, 9, Stationery.focus(0, "Jules"));
        checkStrip(search, 12, 9, Stationery.focus(1, "Juniper"));
        checkStrip(search, 21, 9, Stationery.EMPTY_THIRD);
        checkStrip(search, 30, 4, Stationery.LIST);
        checkStrip(search, 34, 1, Stationery.GAP);
        checkStrip(search, 35, 4, Stationery.BACK);
        first.typeName("jUN", 1);
        check(
                ink(search, 4).equals(List.of("J", "u", "n"))
                        && !search.getGuiElement(13)
                                .getItemStack()
                                .has(DataComponents.CUSTOM_MODEL_DATA),
                "narrowing the search immediately clears the old row");
        checkStrip(search, 3, 9, Stationery.focus(0, "Juniper"));
        checkStrip(search, 12, 9, Stationery.EMPTY_SECOND);
        search.click(11, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        check(first.addressedTo("Juniper"), "clicking the row addresses the letter");
        var data = new CompoundTag();
        data.putString("subject", "Paper");
        data.putString("letter", "Keep this text");
        first.press("Recipient", data);
        search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        first.typeName("missing", 40);
        check(
                search.isOpen() && ink(search, 4).equals(List.of("N", "o", " ")),
                "no match remains editable");
        first.typeName("Ju", 1);
        search.click(33, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        check(
                first.menu().columns() == 1
                        && first.menu().actions().stream()
                                .map(action -> action.button().label().getString())
                                .toList()
                                .equals(List.of("Jules", "Juniper", "Edit search")),
                "List opens filtered keyboard choices");
        first.press("Edit search", new CompoundTag());
        search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        check(search.getInput().equals("Ju"), "edit restores the search prefix");
        search.click(38, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        check(
                first.addressedTo("Juniper")
                        && first.field("subject").equals("Paper")
                        && first.field("letter").equals("Keep this text"),
                "Back restores the addressed draft");
        var full = new CompoundTag();
        full.putString("subject", "Check escape");
        full.putString("letter", "q".repeat(960));
        first.press("Close letter", full);
        first.press("Keep writing", new CompoundTag());
        check(
                first.field("letter").equals("q".repeat(960)) && first.addressedTo("Juniper"),
                "Escape keeps the entire letter and recipient");
        first.press("Close letter", full);
        first.press("Save draft", new CompoundTag());
        check(
                !Post.drafts(alice).containsKey(player("OtherUser").getUUID()),
                "draft is private to the author");
        first.press("Write", new CompoundTag());
        check(
                first.field("subject").equals("Check escape")
                        && first.field("letter").length() == 960,
                "saved draft resumes through Write Letter");
        first.press("Close letter", full);
        first.press("Discard draft", new CompoundTag());
        check(
                !Post.drafts(alice).containsKey(alice.getUUID()),
                "only explicit discard clears a valid draft");
        first.handleResourcePackResponse(
                new ServerboundResourcePackPacket(
                        pack, ServerboundResourcePackPacket.Action.DISCARDED));
    }

    static void advance(RecipientSearch search, int ticks) {
        for (int tick = 0; tick < ticks; tick++) search.onTick();
    }

    static ServerPlayer player(String name) {
        var profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
        var p = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        p.connection = new TestConnection(p, profile);
        p.setPos(9.5, 90, 10.5);
        DataAccess.getPlayer(p.getUUID(), BorisLib.PLAYER_DATA_KEY).onLogin(p);
        Post.contacts(p).joined(p);
        return p;
    }

    static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    static BlockEntity place(ServerPlayer p, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var input =
                CraftingInput.of(
                        3,
                        1,
                        List.of(
                                new ItemStack(Items.PAPER),
                                new ItemStack(Items.BARREL),
                                new ItemStack(Items.COPPER_INGOT)));
        var recipe =
                server.getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, input, level)
                        .orElseThrow();
        ItemStack stack = recipe.value().assemble(input);
        var preview =
                recipe.value()
                        .display()
                        .getFirst()
                        .result()
                        .resolveForFirstStack(SlotDisplayContext.fromLevel(level));
        check(
                ItemStack.matches(preview, stack) && isMailboxKit(stack),
                "recipe book and crafted kit share the mailbox icon");
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var result =
                ((BlockItem) stack.getItem())
                        .place(
                                new BlockPlaceContext(
                                        p, InteractionHand.MAIN_HAND, stack, hit(pos.below())));
        BlockEntity box = level.getBlockEntity(pos);
        check(result.consumesAction() && Post.box(box) != null, "bind placed box");
        return box;
    }

    private static boolean isMailboxKit(ItemStack stack) {
        var model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return stack.is(Items.BARREL)
                && stack.getCount() == 1
                && Post.isKit(stack)
                && model != null
                && "overworld_post:mailbox_kit".equals(model.getString(0));
    }

    static void cmd(ServerPlayer p, String msg) {
        server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "mail " + msg);
    }

    static InteractionResult use(ServerPlayer p, BlockPos pos) {
        return UseBlockCallback.EVENT
                .invoker()
                .interact(p, level, InteractionHand.MAIN_HAND, hit(pos));
    }

    private static BlockPos aim(ServerPlayer player, Vec3 eye, Vec3 target) {
        var hit =
                level.clip(
                        new ClipContext(
                                eye,
                                target.add(target.subtract(eye)),
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                player));
        if (hit.getType() != HitResult.Type.BLOCK)
            throw new AssertionError("Missed " + target + " from " + eye);
        return hit.getBlockPos();
    }

    private static void checkBody(ServerPlayer player, BlockPos pos) {
        var start = player.position();
        var center = Vec3.atBottomCenterOf(pos);
        var top = pos.above();
        var state = level.getBlockState(top);
        check(MailboxTop.isPaired(level, top), "standing box has a solid upper half");
        var client = MailboxTop.BLOCK.getPolymerBlockState(state, null);
        check(
                state.getCollisionShape(level, top)
                        .bounds()
                        .equals(client.getCollisionShape(level, top).bounds()),
                "native client and server agree on the roof collision");
        for (var side : Direction.Plane.HORIZONTAL) {
            var offset = Vec3.atLowerCornerOf(side.getUnitVec3i());
            player.setPos(center.add(offset.scale(2)));
            player.move(MoverType.SELF, offset.scale(-3));
            check(
                    Math.abs(player.position().distanceTo(center) - (0.5 + player.getBbWidth() / 2))
                            < 1e-5,
                    "player stops at the " + side + " face, actual " + player.position());
            var eye = center.add(offset.scale(2)).add(0, 1.62, 0);
            var face = center.add(offset.scale(0.5));
            check(
                    aim(player, eye, face.add(0, 0.8, 0)).equals(pos),
                    "center of body from " + side + " reaches mailbox");
            check(
                    aim(player, eye, face.add(0, 1.15, 0)).equals(top),
                    "upper face from " + side + " reaches mailbox");
        }
        player.setPos(center.add(0, 2, 0));
        player.move(MoverType.SELF, new Vec3(0, -2, 0));
        check(
                player.onGround() && player.getY() == pos.getY() + 22.0 / 16,
                "feet land on the roof at " + player.getY());
        check(
                aim(player, player.getEyePosition(), center).equals(top),
                "looking straight down selects roof");
        player.setPos(start);
    }

    static void survivalTests() {
        var builder = player("Placer");
        var mover = player("Mover");
        var pos = A.south(3);
        builder.setGameMode(GameType.SURVIVAL);
        mover.setGameMode(GameType.SURVIVAL);
        var original = place(builder, pos);
        checkBody(mover, pos);
        var axe = new ItemStack(Items.IRON_AXE);
        mover.setItemInHand(InteractionHand.MAIN_HAND, axe);
        check(builder.getMainHandItem().isEmpty(), "survival placement consumes kit");
        mover.setOnGround(true);
        mover.gameMode.handleBlockBreakAction(
                pos.above(), Action.START_DESTROY_BLOCK, Direction.UP, level.getMaxY(), 0);
        for (int tick = 0; tick < 12; tick++) mover.gameMode.tick();
        check(
                MailboxTop.isPaired(level, pos.above()) && axe.getDamageValue() == 0,
                "iron axe makes gradual progress without a premature break");
        mover.gameMode.tick();
        check(
                level.isEmptyBlock(pos)
                        && level.isEmptyBlock(pos.above())
                        && Post.box(original) == null,
                "another player mines the roof in 13 ticks with an iron axe");
        var stages = ((TestConnection) mover.connection).breakStages;
        check(
                stages.contains(1) && stages.contains(9) && stages.getLast() == -1,
                "miner receives progressive damage stages and a final reset");
        check(axe.getDamageValue() == 1, "mining the top wears the axe once");
        mover.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var drops =
                level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).expandTowards(0, 1, 0));
        check(
                drops.size() == 1 && isMailboxKit(drops.getFirst().getItem()),
                "mining drops exactly one mailbox kit with its icon: " + drops);
        drops.getFirst().setNoPickUpDelay();
        drops.getFirst().playerTouch(mover);
        var kit = mover.getMainHandItem();
        check(isMailboxKit(kit), "second player picks up the kit");
        level.setBlockAndUpdate(pos.above(), Blocks.GLASS.defaultBlockState());
        var denied =
                ((BlockItem) kit.getItem())
                        .place(
                                new BlockPlaceContext(
                                        mover, InteractionHand.MAIN_HAND, kit, hit(pos.below())));
        check(
                !denied.consumesAction()
                        && level.isEmptyBlock(pos)
                        && level.getBlockState(pos.above()).is(Blocks.GLASS)
                        && isMailboxKit(mover.getMainHandItem()),
                "low ceiling preserved and placement refunded");
        level.removeBlock(pos.above(), false);
        ((BlockItem) kit.getItem())
                .place(
                        new BlockPlaceContext(
                                mover, InteractionHand.MAIN_HAND, kit, hit(pos.below())));
        check(
                mover.getMainHandItem().isEmpty()
                        && use(mover, pos).consumesAction()
                        && use(builder, pos).consumesAction()
                        && Post.allowed(mover)
                        && Post.allowed(builder),
                "both players can use the rebuilt mailbox");
        level.setBlockAndUpdate(pos.above(), Blocks.GLASS.defaultBlockState());
        Post.refresh(server);
        check(
                level.getBlockState(pos.above()).is(Blocks.GLASS),
                "existing mailbox never replaces a neighbor");
        level.removeBlock(pos.above(), false);
        Post.refresh(server);
        check(
                MailboxTop.isPaired(level, pos.above()),
                "existing mailbox gains collision once clear");
        var connection = (TestConnection) builder.connection;
        check(
                connection.signEditors == 0 && ((TestConnection) mover.connection).signEditors == 0,
                "placing and rebuilding never open the sign editor");
        check(
                builder.gameMode.destroyBlock(pos.below())
                        && level.isEmptyBlock(pos)
                        && level.isEmptyBlock(pos.above()),
                "a different player can remove the support under a rebuilt mailbox");
        var supportDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
        check(
                supportDrops.size() == 1 && isMailboxKit(supportDrops.getFirst().getItem()),
                "removing the support drops exactly one kit");
        Post.tick(server);
        check(
                !Post.allowed(builder) && !Post.allowed(mover),
                "removing the post closes both sessions");
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var sign = new ItemStack(Items.OAK_SIGN);
        builder.setItemInHand(InteractionHand.MAIN_HAND, sign);
        ((BlockItem) sign.getItem())
                .place(
                        new BlockPlaceContext(
                                builder, InteractionHand.MAIN_HAND, sign, hit(pos.below())));
        check(connection.signEditors == 1, "ordinary signs still open their editor");
        level.destroyBlock(pos, false);
        for (var block : List.of(Blocks.OAK_SIGN, Blocks.BARREL, Blocks.DAYLIGHT_DETECTOR)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var loot =
                    Block.getDrops(
                            level.getBlockState(pos),
                            level,
                            pos,
                            level.getBlockEntity(pos),
                            builder,
                            ItemStack.EMPTY);
            check(
                    loot.size() == 1
                            && loot.getFirst().is(block.asItem())
                            && !Post.isKit(loot.getFirst()),
                    "ordinary block keeps vanilla loot " + block);
            level.destroyBlock(pos, false);
        }
    }

    private static void checkBedrockHeight(Mailbox box, double y)
            throws ReflectiveOperationException {
        if (!Post.GEYSER) return;
        for (var name : List.of("bedrockDown", "bedrockUp")) {
            var field = Mailbox.class.getDeclaredField(name);
            field.setAccessible(true);
            var carrier = (VirtualElement) field.get(box);
            check(
                    carrier.getOffset().equals(new Vec3(0, y, 0)),
                    name + " matches the pack geometry at height " + y);
        }
    }

    static void placementTests() throws ReflectiveOperationException {
        survivalTests();
        var builder = player("Builder");
        var visitor = player("Visitor");
        var pos = A.south(2);
        for (int yaw = 0; yaw < 360; yaw += 90) {
            builder.setYRot(yaw);
            var anchor = place(builder, pos);
            Post.refresh(server);
            check(
                    anchor instanceof SignBlockEntity
                            && Post.box(anchor).attached()
                            && anchor.getBlockState().getValue(StandingSignBlock.ROTATION)
                                    == (yaw / 90 * 4 + 8) % 16,
                    "short mailbox faces builder at " + yaw + " " + anchor.getBlockState());
            level.destroyBlock(pos, false);
            check(
                    Post.box(anchor) == null && level.isEmptyBlock(pos.above()),
                    "removed model and collision at " + yaw);
        }
        level.setBlockAndUpdate(
                pos,
                Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST));
        var barrel = level.getBlockEntity(pos);
        check(
                HopperBlockEntity.getContainerAt(level, pos) == barrel,
                "ordinary barrels still accept hopper transfers");
        var marker = new CompoundTag();
        marker.putString("overworld_post", "kit");
        barrel.setComponents(
                DataComponentMap.builder()
                        .set(DataComponents.CUSTOM_DATA, CustomData.of(marker))
                        .build());
        Post.placed(builder, barrel);
        check(
                HopperBlockEntity.getContainerAt(level, pos) == null,
                "hoppers cannot see a mailbox barrel");
        var storage = ItemStorage.SIDED.find(level, pos, Direction.UP);
        check(
                storage == null || !storage.supportsInsertion(),
                "Fabric transfer cannot insert into a mailbox barrel");
        Post.refresh(server);
        check(
                Post.box(barrel).attached()
                        && use(visitor, pos).consumesAction()
                        && Post.allowed(visitor)
                        && InboxTest.title((TestConnection) visitor.connection).equals("Inbox"),
                "legacy barrel opens visitor inbox");
        var box = Post.box(barrel);
        checkBedrockHeight(box, 1);
        var parts = displays(modelOf(box));
        check(
                !parts.isEmpty() && parts.stream().allMatch(part -> part.getOffset().y() == 1),
                "fence mailbox displays sample light above the opaque barrel");
        var roof =
                parts.stream()
                        .filter(part -> part.getScale().x() == 18f / 16)
                        .findFirst()
                        .orElseThrow();
        check(
                roof.getOffset().y() + roof.getTranslation().y() == 13.0 / 16,
                "the lit roof stays aligned with the barrel");
        visitor.setGameMode(GameType.SURVIVAL);
        check(
                visitor.gameMode.destroyBlock(pos) && !Post.allowed(visitor),
                "another player can mine a legacy barrel mailbox and access closes");
    }

    static void tests() throws ReflectiveOperationException, IOException {
        var alice = player("PostAlice");
        var bob = player(".PostBob");
        if (Boolean.getBoolean("post.restart")) {
            ParcelTest.verifyOfflineMigration();
            verifyRestart(bob);
            return;
        }
        var a = place(alice, A);
        var b = place(bob, B);
        var model = checkModel(bob, b);
        checkMailboxAccess(alice, bob, b, model);
        checkInvalidDrafts(alice, bob);
        ParcelTest.run(alice, bob);
        checkParcelClaims(alice, bob, a, b);
        var data = addressDraft(alice);
        selectAttachments(alice, data);
        checkFullLengthDraft(alice, data);
        sendAndReturn(alice, bob, data);
        if (Post.GEYSER) {
            DeliveryTest.run(model, Post.box(b));
        } else {
            check(!Post.box(b).usesBedrockModel(alice), "Java-only mode without Geyser");
        }
        placementTests();
        prepareRestart(alice, bob);
        ParcelTest.leaveLegacyParcel(alice);
        // Save one pre-upgrade mailbox: the sign is marked but there is no top block.
        level.removeBlock(B.above(), false);
    }

    private static void verifyRestart(ServerPlayer bob) {
        var mail = Letter.storage();
        var loaded = level.getBlockEntity(B);
        check(Post.box(loaded) != null, "shared mailbox survived restart");
        Post.refresh(server);
        check(
                mail.getMailsFor(bob).size() == 3 && Post.box(loaded).raised(bob),
                "unread survived restart");
        check(
                MailboxTop.isPaired(level, B.above()) && use(bob, B.above()).consumesAction(),
                "old sign gained a working top on reload");
        var read = ReadLetters.get(server);
        check(
                mail.getMailsFor(bob).stream().filter(item -> read.contains(item.uuid())).count()
                        == 2,
                "read markers survived restart");
        use(bob, B);
        var last =
                mail.getMailsFor(bob).stream()
                        .filter(m -> m.message().startsWith("restart"))
                        .findFirst()
                        .orElseThrow();
        LetterReader.view(bob, last);
        ((TestConnection) bob.connection).press("Take all", new CompoundTag());
        check(bob.getInventory().countItem(Items.EMERALD) == 10, "restart parcel retrieved");
        Post.refresh(server);
        check(!Post.box(loaded).raised(bob), "lower after restart claim");
        if (Post.GEYSER) DeliveryTest.restart();
    }

    private static ElementHolder modelOf(Mailbox mailbox) throws ReflectiveOperationException {
        var field = Mailbox.class.getDeclaredField("model");
        field.setAccessible(true);
        return (ElementHolder) field.get(mailbox);
    }

    private static List<BlockDisplayElement> displays(ElementHolder model) {
        return model.getElements().stream()
                .filter(BlockDisplayElement.class::isInstance)
                .map(BlockDisplayElement.class::cast)
                .toList();
    }

    private static ElementHolder checkModel(ServerPlayer bob, BlockEntity b)
            throws ReflectiveOperationException {
        var mail = Letter.storage();
        mail.clearMailFor(bob);
        Post.refresh(server);
        check(!Post.box(b).raised(bob), "empty flag down");
        check(Post.box(b).attached(), "model attached");
        var model = modelOf(Post.box(b));
        check(
                b instanceof SignBlockEntity sign && sign.isWaxed(),
                "ground kit uses a sealed short post");
        checkBedrockHeight(Post.box(b), 6.0 / 16);
        var displays = displays(model);
        check(
                displays.stream().allMatch(part -> part.getOffset().y() == 0),
                "ground displays keep the original light position");
        var roof =
                displays.stream()
                        .filter(d -> d.getScale().x() == 18f / 16)
                        .findFirst()
                        .orElseThrow();
        var surface = roof.getTranslation().y() + roof.getScale().y();
        var feet =
                1
                        + level.getBlockState(B.above())
                                .getCollisionShape(level, B.above())
                                .bounds()
                                .maxY;
        check(
                surface >= feet && surface - feet <= 0.125 / 16,
                "no air gap between player and visible copper");
        var supports = displays.stream().filter(d -> d.getTranslation().y() < 6f / 16).toList();
        check(
                supports.size() == 1
                        && supports.getFirst().getTranslation().y() == 0
                        && supports.getFirst().getScale().equals(6f / 16, 6f / 16, 6f / 16),
                "one six-pixel square post from ground to mailbox");
        check(
                displays.stream()
                                .mapToDouble(d -> d.getTranslation().y() + d.getScale().y())
                                .max()
                                .orElseThrow()
                        == 23.0 / 16,
                "raised height stays at 23 pixels");
        return model;
    }

    private static void checkMailboxAccess(
            ServerPlayer alice, ServerPlayer bob, BlockEntity b, ElementHolder model)
            throws IOException {
        var mail = Letter.storage();
        model.startWatching(bob);
        model.startWatching(alice);
        InboxTest.run();
        server.getCommands().sendCommands(alice);
        check(level.getBlockEntity(A) != null, "command tree built");
        cmd(alice, "send .PostBob remote");
        check(mail.getMailsFor(bob).isEmpty(), "blocked without interaction");
        check(use(alice, B).consumesAction() && Post.allowed(alice), "shared access");
        check(use(alice, A).consumesAction(), "open global mailbox");
        cmd(alice, "gui");
        check(SguiUtils.getCurrentGui(alice) instanceof MailGui, "real Fabric Mail GUI");
        alice.closeContainer();
        cmd(alice, "send .PostBob letter");
        check(mail.getMailsFor(bob).size() == 1, "offline Floodgate-style name");
        alice.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 3));
        cmd(alice, "parcel .PostBob gift");
        check(
                mail.getMailsFor(bob).size() == 2 && alice.getMainHandItem().isEmpty(),
                "parcel removes held stack");
        Post.refresh(server);
        check(Post.box(b).raised(bob), "unread flag up");
        check(
                ((TestConnection) bob.connection).retiredParts.size() == 2
                        && ((TestConnection) alice.connection).retiredParts.isEmpty(),
                "only recipient loses lowered arm");
        var letters = mail.getMailsFor(bob);
        var text = letters.get(0);
        var gift = letters.get(1);
        cmd(bob, "read " + gift.uuid());
        check(!gift.parcel().isEmpty(), "no remote claim");
        check(use(bob, B.above()).consumesAction(), "solid mailbox face accepts use");
        check(
                Post.allowed(bob)
                        && InboxTest.title((TestConnection) bob.connection).startsWith("Inbox"),
                "short post face opens the inbox");
        cmd(bob, "gui");
        var gui = (MailGui) SguiUtils.getCurrentGui(bob);
        gui.getElemClickFunction().accept(text, 0, ClickType.MOUSE_LEFT);
        Post.refresh(server);
        check(
                Post.box(b).raised(bob) && ReadLetters.get(server).contains(text.uuid()),
                "partial read keeps flag");
        bob.closeContainer();
        cmd(bob, "read " + gift.uuid());
        check(!gift.parcel().isEmpty(), "legacy single-stack read requires explicit collection");
        var take = ((TestConnection) bob.connection).press("Take all", new CompoundTag());
        bob.connection.handleCustomClickAction(take);
        Post.refresh(server);
        check(!Post.box(b).raised(bob), "all read flag down");
        check(
                ((TestConnection) bob.connection).retiredParts.size() == 4
                        && ((TestConnection) alice.connection).retiredParts.isEmpty(),
                "only recipient loses raised arm");
        model.stopWatching(bob);
        model.stopWatching(alice);
        check(bob.getInventory().countItem(Items.DIAMOND) == 3, "exactly one delivery");
        bob.setPos(60, 90, 60);
        Post.tick(server);
        check(
                !Post.allowed(bob) && SguiUtils.getCurrentGui(bob) == null,
                "walking away closes access");
        check(
                new Letter().send(bob) == Letter.SendResult.OUT_OF_REACH,
                "delivery requires an active mailbox");
        gui.getElemClickFunction().accept(text, 0, ClickType.MOUSE_RIGHT);
        check(mail.getMailsFor(bob).size() == 2, "stale screen click rejected");
        cmd(bob, "delete all");
        check(mail.getMailsFor(bob).size() == 2, "no remote deletion");
        bob.setPos(9.5, 90, 10.5);
        use(bob, A);
    }

    private static void checkInvalidDrafts(ServerPlayer alice, ServerPlayer bob) {
        var draft = new Letter();
        check(draft.send(alice) == Letter.SendResult.INVALID_RECIPIENT, "missing recipient");
        draft.addressTo(new NameAndId(alice.getGameProfile()));
        check(draft.send(alice) == Letter.SendResult.INVALID_RECIPIENT, "cannot address yourself");
        draft.addressTo(new NameAndId(bob.getGameProfile()));
        check(draft.send(alice) == Letter.SendResult.INVALID_LETTER, "empty draft rejected");
        draft.setSubject("x".repeat(61));
        check(
                draft.send(alice) == Letter.SendResult.INVALID_LETTER
                        && Letter.storage().getMailsFor(bob).size() == 2,
                "oversized draft cannot bypass review");
        check(
                !draft.toggle(alice, -1)
                        && !draft.toggle(alice, 36)
                        && draft.attachmentCount() == 0,
                "only storage and hotbar slots may be selected");
    }

    private static void checkParcelClaims(
            ServerPlayer alice, ServerPlayer bob, BlockEntity a, BlockEntity b) {
        var mail = Letter.storage();
        Letter draft = new Letter();
        draft.addressTo(new NameAndId(bob.getGameProfile()));
        draft.setSubject("Supply run");
        draft.setBody("First line\nSecond line");
        new LetterComposer(alice, MailList.INBOX).compose(draft, "");
        var picker = new AttachmentPicker(alice, draft, MailList.INBOX);
        check(picker.open(), "open four attachment picker");
        picker.close();
        for (int i = 0; i < 5; i++)
            alice.getInventory().setItem(i, new ItemStack(Items.EMERALD, i + 1));
        for (int i = 0; i < 4; i++) check(draft.toggle(alice, i), "select stack " + i);
        check(
                !draft.toggle(alice, 4) && alice.getInventory().countItem(Items.EMERALD) == 15,
                "fifth rejected and draft non-destructive");
        draft.attachments().get(0).grow(1);
        check(
                draft.attachments().get(0).getCount() == 1,
                "preview cannot mutate the selected stack");
        alice.getInventory().getItem(0).grow(1);
        check(
                draft.send(alice) == Letter.SendResult.INVENTORY_CHANGED
                        && mail.getMailsFor(bob).size() == 2,
                "changed stack aborts");
        alice.getInventory().getItem(0).shrink(1);
        check(
                draft.send(alice) == Letter.SendResult.SENT
                        && alice.getInventory().countItem(Items.EMERALD) == 5,
                "single four-stack delivery");
        var parcel = mail.getMailsFor(bob).getLast();
        Post.refresh(server);
        check(
                Post.box(a).raised(bob) && Post.box(b).raised(bob) && !Post.box(a).raised(alice),
                "per-viewer flags across boxes");
        var intruder = player("Unrelated");
        use(intruder, A);
        LetterReader.view(intruder, parcel);
        check(
                !ReadLetters.get(server).contains(parcel.uuid())
                        && Letter.collect(intruder, parcel, false) == Letter.Claim.UNAVAILABLE,
                "shared access does not allow third-party reading or collection");
        LetterReader.view(bob, parcel);
        Post.refresh(server);
        check(
                !Post.box(a).raised(bob)
                        && !Post.box(b).raised(bob)
                        && Letter.unpack(bob, parcel).size() == 4,
                "read separately from collection");
        cmd(bob, "delete all");
        cmd(bob, "read " + parcel.uuid());
        cmd(bob, "delete " + parcel.uuid());
        check(
                mail.getMail(parcel.uuid()) == parcel && Letter.unpack(bob, parcel).size() == 4,
                "protected legacy parcel routes");
        for (int slot = 0; slot < 36; slot++)
            bob.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        check(
                Letter.collect(bob, parcel, false) == Letter.Claim.FULL
                        && Letter.unpack(bob, parcel).size() == 4
                        && DataAccess.getPlayer(bob.getUUID(), PendingItemReturns.KEY).isEmpty(),
                "full inventory leaves entire parcel attached without a delayed drop");
        bob.getInventory().setItem(10, new ItemStack(Items.EMERALD, 55));
        LetterReader.view(bob, parcel);
        ((TestConnection) bob.connection).press("Take all", new CompoundTag());
        check(
                bob.getInventory().countItem(Items.EMERALD) == 55
                        && Letter.unpack(bob, parcel).size() == 4
                        && InboxTest.notice((TestConnection) bob.connection, "Make room"),
                "one item short rolls back all merges and explains the failure");
        bob.getInventory().getItem(10).shrink(1);
        check(
                Letter.collect(bob, parcel, false) == Letter.Claim.TAKEN
                        && Letter.collect(bob, parcel, false) == Letter.Claim.UNAVAILABLE,
                "collect only once");
        check(
                bob.getInventory().countItem(Items.EMERALD) == 64,
                "all four stacks received in exact remaining space");
        bob.getInventory().clearContent();
        mail.removeMail(parcel.uuid());
    }

    private static CompoundTag addressDraft(ServerPlayer alice) {
        var first = (TestConnection) alice.connection;
        use(alice, B);
        player("Jules");
        player("Juniper");
        testStationery(alice, first);
        use(alice, B);
        check(!Stationery.available(alice), "declined pack uses standard controls");
        first.press("Write", new CompoundTag());
        var search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        check(search != null && search.isOpen(), "write starts with live recipient search");
        first.typeName("J", 6);
        first.typeName("Ju", 4);
        check(search.isOpen(), "typing a second letter postpones opening matches");
        advance(search, 10);
        check(
                !search.isOpen()
                        && first.menu().columns() == 1
                        && first.menu().actions().stream()
                                .map(a1 -> a1.button().label().getString())
                                .toList()
                                .equals(List.of("Jules", "Juniper", "Edit search")),
                "Ju automatically shows matching contacts in keyboard order");
        first.press("Juniper", new CompoundTag());
        check(first.addressedTo("Juniper"), "choosing a player opens addressed draft");
        var composer = first.menu();
        var body = (TextInput) composer.common().inputs().getLast().control();
        int rowWidth =
                composer.actions().stream().mapToInt(action -> action.button().width()).sum()
                        + (composer.columns() - 1) * 4;
        check(
                body.maxLength() == 960 && (body.width() - rowWidth) / 2 >= 46,
                "room for the full 960/960 counter and a gap beside the button row");
        var data = new CompoundTag();
        data.putString("subject", "Field notes");
        data.putString("letter", "Bring torches.\nSee you there!");
        for (int i : new int[] {0, 1, 2, 3}) {
            alice.getInventory().setItem(i, new ItemStack(Items.DIAMOND, 2));
        }
        first.press("Recipient", data);
        search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        first.typeName("post", 2);
        first.typeName("missing", 15);
        check(search.isOpen(), "no match cancels pending suggestions and keeps search editable");
        first.typeName("post", 15);
        check(
                first.dialog.common().afterAction() == DialogAction.NONE
                        && first.menu().columns() == 1
                        && first.menu().actions().stream()
                                .noneMatch(c -> c.button().label().getString().equals("PostAlice")),
                "ambiguous prefix shows vertical choices without self");
        first.press("Edit search", new CompoundTag());
        search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        first.typeName("post", 15);
        check(
                search.isOpen() && search.getInput().equals("post"),
                "restoring a search does not retrigger it");
        first.typeName("pOsTB", 15);
        check(
                first.menu().actions().size() == 2
                        && first.menu()
                                .actions()
                                .getFirst()
                                .button()
                                .label()
                                .getString()
                                .equals(".PostBob"),
                "unique Floodgate match ignores case and optional dot, requires selection");
        first.press(".PostBob", new CompoundTag());
        check(
                first.addressedTo(".PostBob")
                        && first.field("subject").equals("Field notes")
                        && first.field("letter").equals("Bring torches.\nSee you there!"),
                "changing contact preserves draft");
        return data;
    }

    private static void selectAttachments(ServerPlayer alice, CompoundTag data) {
        var first = (TestConnection) alice.connection;
        data.putString("to", "Juniper");
        first.press("Attach", data);
        var slots = (AttachmentPicker) SguiUtils.getCurrentGui(alice);
        check(slots != null && slots.isOpen(), "dialog to inventory");
        slots.click(54, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        first.dialog = null;
        first.handleContainerClose(new ServerboundContainerClosePacket(slots.getSyncId()));
        check(
                first.dialog != null
                        && first.addressedTo(".PostBob")
                        && first.field("subject").equals("Field notes")
                        && first.field("letter").equals("Bring torches.\nSee you there!")
                        && first.menu().actions().stream()
                                .anyMatch(
                                        bn ->
                                                bn.button()
                                                        .label()
                                                        .getString()
                                                        .equals("Attach (1/4)")),
                "E or Escape restores entire draft and selection");
        first.press("Attach", data);
        slots = (AttachmentPicker) SguiUtils.getCurrentGui(alice);
        first.dialog = null;
        alice.getInventory().setItem(4, new ItemStack(Items.FEATHER));
        for (int index : new int[] {55, 56, 57})
            slots.click(index, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        var tip = slots.getGuiElement(58).getItemStack().get(DataComponents.LORE);
        check(
                tip.lines().getLast().getString().contains("Remove one first"),
                "full picker explains fifth stack");
        slots.click(58, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        slots.click(22, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        check(
                first.dialog != null && first.addressedTo(".PostBob"),
                "book button returns to draft");
    }

    private static void checkFullLengthDraft(ServerPlayer alice, CompoundTag data) {
        var first = (TestConnection) alice.connection;
        var edited = new CompoundTag();
        edited.putString("subject", "New \u00a7title");
        edited.putString("letter", "Line one\n\u00a7aLine \u00a7two!");
        first.press("Review", edited);
        check(
                first.field("subject").equals("New title")
                        && first.field("letter").equals("Line one\naLine two!")
                        && first.addressedTo(".PostBob")
                        && InboxTest.notice(first, "Removed")
                        && Post.drafts(alice).get(alice.getUUID()).attachmentCount() == 4,
                "review removes only section signs and retains edits, recipient and attachments");
        var longData = data.copy();
        longData.putString("letter", "x".repeat(960));
        first.press("Recipient", longData);
        var search = (RecipientSearch) SguiUtils.getCurrentGui(alice);
        first.typeName("Ju", 2);
        first.typeName("", 15);
        check(search.isOpen(), "clearing input cancels pending suggestions");
        search.click(1, ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
        check(
                InboxTest.title(first).startsWith("Choose a player")
                        && first.menu().actions().stream()
                                .anyMatch(
                                        button ->
                                                button.button()
                                                        .label()
                                                        .getString()
                                                        .equals("Jules")),
                "book browses known players");
        first.press("Back to letter", new CompoundTag());
        check(
                first.addressedTo(".PostBob")
                        && first.field("letter").equals("x".repeat(960))
                        && first.menu().actions().stream()
                                .anyMatch(
                                        button ->
                                                button.button()
                                                        .label()
                                                        .getString()
                                                        .equals("Attach (4/4)")),
                "cancel preserves recipient, full message and all four attachments despite spoofed"
                        + " to field");
        var invalid = longData.copy();
        invalid.putString("letter", "x".repeat(961));
        first.press("Review", invalid);
        check(
                first.addressedTo(".PostBob") && first.field("letter").length() == 960,
                "oversized letter leaves the validated draft intact");
        first.press("Close letter", longData);
        first.press("Save draft", new CompoundTag());
        first.press("Write", new CompoundTag());
        check(
                first.menu().actions().stream()
                        .anyMatch(b -> b.button().label().getString().equals("Attach (4/4)")),
                "resumed draft keeps four uncommitted attachments");
        first.press("Review", longData);
        check(
                first.dialog instanceof ConfirmationDialog review
                        && review.yesButton().button().label().getString().equals("Send")
                        && review.noButton().button().label().getString().equals("Edit letter")
                        && review.onCancel().equals(review.noButton().action()),
                "fixed send and edit footer, cancel edits");
        first.press("Edit letter", new CompoundTag());
        check(
                first.field("letter").equals("x".repeat(960))
                        && first.menu().actions().stream()
                                .anyMatch(
                                        a1 ->
                                                a1.button()
                                                        .label()
                                                        .getString()
                                                        .equals("Attach (4/4)")),
                "edit keeps the full draft and all attachments");
    }

    private static void sendAndReturn(ServerPlayer alice, ServerPlayer bob, CompoundTag data) {
        var first = (TestConnection) alice.connection;
        var second = (TestConnection) bob.connection;
        var mail = Letter.storage();
        first.press("Review", data);
        var send = first.press("Send", new CompoundTag());
        first.handleCustomClickAction(send);
        var delivery = mail.getMailsFor(bob).getLast();
        check(
                mail.getMailsFor(bob).size() == 3
                        && delivery.message().equals("Field notes\nBring torches.\nSee you there!")
                        && Letter.unpack(bob, delivery).size() == 4,
                "four-slot review, multiline letter, no replay");
        LetterReader.view(bob, delivery);
        second.press("Reply", new CompoundTag());
        check(second.addressedTo("PostAlice"), "Reply selects sender");
        second.press("Close letter", new CompoundTag());
        second.press("Discard draft", new CompoundTag());
        LetterReader.view(bob, delivery);
        second.press("Return", new CompoundTag());
        second.press("Confirm", new CompoundTag());
        var returned = mail.getMailsFor(alice).getLast();
        check(
                Letter.unpack(alice, returned).size() == 4
                        && mail.getMail(delivery.uuid()) == null
                        && mail.getMailsFrom(bob).isEmpty(),
                "returns are private and cannot be recalled by the recipient");
        LetterReader.view(alice, returned);
        first.press("Take all", new CompoundTag());
        check(alice.getInventory().countItem(Items.DIAMOND) == 8, "return all stacks to sender");
        mail.removeMail(returned.uuid());
        alice.getInventory().clearContent();
    }

    private static void prepareRestart(ServerPlayer alice, ServerPlayer bob) {
        var second = (TestConnection) bob.connection;
        var mail = Letter.storage();
        Letter keep = new Letter();
        keep.addressTo(new NameAndId(bob.getGameProfile()));
        keep.setSubject("restart");
        for (int i = 0; i < 4; i++) {
            alice.getInventory().setItem(i, new ItemStack(Items.EMERALD, i + 1));
            keep.toggle(alice, i);
        }
        check(keep.send(alice) == Letter.SendResult.SENT, "send multi-stack before restart");
        check(mail.getMailsFor(bob).size() == 3, "pending restart parcel");
        MailScreen.open(bob, true);
        var search = (RecipientSearch) SguiUtils.getCurrentGui(bob);
        second.typeName("Ju", 1);
        second.dialog = null;
        check(
                bob.gameMode.destroyBlock(A),
                "recipient can mine the sender's mailbox with mail pending");
        Post.tick(server);
        advance(search, 15);
        check(
                !search.isOpen() && second.dialog == null,
                "removed mailbox cannot reopen a pending name search");
        check(
                !Post.allowed(bob) && Post.allowed(alice),
                "only users of broken mailbox lose access");
        Post.refresh(server);
    }
}
