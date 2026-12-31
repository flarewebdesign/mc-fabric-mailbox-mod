package com.flarewebdesign.overworldpost;

import com.mojang.authlib.GameProfile;

import eu.pb4.polymer.core.api.block.PolymerBlockUtils;

import net.borisshoes.borislib.BorisLib;
import net.borisshoes.borislib.datastorage.DataAccess;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** Exercises mailbox blocks, inventory transfers and deliveries in a Fabric game world. */
public final class MailboxGameTest {
    @GameTest
    public void craftSharedMailbox(GameTestHelper test) {
        var level = test.getLevel();
        var input =
                CraftingInput.of(
                        3,
                        1,
                        List.of(
                                new ItemStack(Items.COPPER_INGOT),
                                new ItemStack(Items.PAPER),
                                new ItemStack(Items.BARREL)));
        var recipe =
                level.getServer()
                        .getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, input, level)
                        .orElseThrow();
        test.assertTrue(Post.isKit(recipe.value().assemble(input)), "Expected mailbox kit");
        test.assertTrue(!Post.isKit(new ItemStack(Items.BARREL)), "Normal barrels remain vanilla");
        test.succeed();
    }

    private static void placeStanding(ServerPlayer player, BlockPos pos) {
        var level = player.level();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState());
        var sign = level.getBlockEntity(pos);
        var marker = new CompoundTag();
        marker.putString("overworld_post", "kit");
        sign.setComponents(
                DataComponentMap.builder()
                        .set(DataComponents.CUSTOM_DATA, CustomData.of(marker))
                        .build());
        Post.placed(player, sign);
    }

    private static void dig(ServerPlayer miner, BlockPos pos, Action action) {
        miner.gameMode.handleBlockBreakAction(
                pos, action, Direction.UP, miner.level().getMaxY(), 0);
    }

    @GameTest
    public void cancelMiningWithEfficientAxe(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        var miner = player(test, "Woodcutter");
        miner.setGameMode(GameType.SURVIVAL);
        miner.setPos(Vec3.atBottomCenterOf(pos).add(0, 0, 1.5));
        var axe = new ItemStack(Items.NETHERITE_AXE);
        axe.enchant(
                level.registryAccess()
                        .lookupOrThrow(Registries.ENCHANTMENT)
                        .getOrThrow(Enchantments.EFFICIENCY),
                5);
        miner.setItemInHand(InteractionHand.MAIN_HAND, axe);
        miner.doTick();
        miner.setOnGround(true);

        placeStanding(miner, pos);
        var barrel = Blocks.BARREL.defaultBlockState();
        for (var target : List.of(pos.above(), pos)) {
            var state = level.getBlockState(target);
            test.assertTrue(
                    PolymerBlockUtils.shouldMineServerSide(miner, target, state)
                            && state.getDestroyProgress(miner, level, target)
                                    == barrel.getDestroyProgress(miner, level, target),
                    "Both targets should use server-side barrel mining speed");
            dig(miner, target, Action.START_DESTROY_BLOCK);
            test.assertTrue(MailboxTop.isPaired(level, pos.above()), "Tap broke the mailbox");
            miner.gameMode.tick();
            dig(miner, target, Action.ABORT_DESTROY_BLOCK);
            for (int tick = 0; tick < 6; tick++) miner.gameMode.tick();
            test.assertTrue(
                    MailboxTop.isPaired(level, pos.above()) && axe.getDamageValue() == 0,
                    "Early release must cancel mining");
        }
        dig(miner, pos, Action.START_DESTROY_BLOCK);
        for (int tick = 0; tick < 4; tick++) miner.gameMode.tick();
        test.assertTrue(
                level.isEmptyBlock(pos)
                        && level.isEmptyBlock(pos.above())
                        && axe.getDamageValue() == 1,
                "Holding on the post should break both halves and wear the axe once");

        var sign = Blocks.OAK_SIGN.defaultBlockState();
        level.setBlockAndUpdate(pos, sign);
        test.assertTrue(
                sign.getDestroyProgress(miner, level, pos) >= 1
                        && !PolymerBlockUtils.shouldMineServerSide(miner, pos, sign),
                "An ordinary sign put in the same spot still breaks instantly with Efficiency V");
        test.succeed();
    }

    @GameTest
    public void creativeMiningIsInstant(GameTestHelper test) {
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        var miner = player(test, "CreativeMiner");
        miner.setGameMode(GameType.CREATIVE);
        miner.setPos(Vec3.atBottomCenterOf(pos).add(0, 0, 1.5));
        placeStanding(miner, pos);
        dig(miner, pos.above(), Action.START_DESTROY_BLOCK);
        var level = test.getLevel();
        test.assertTrue(
                level.isEmptyBlock(pos)
                        && level.isEmptyBlock(pos.above())
                        && level.getEntitiesOfClass(
                                        ItemEntity.class, new AABB(pos).expandTowards(0, 1, 0))
                                .isEmpty(),
                "Creative removes both halves immediately without a drop");
        test.succeed();
    }

    @GameTest
    public void standOnAndMineRoof(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        var miner = player(test, "Miner");
        miner.setGameMode(GameType.SURVIVAL);
        miner.setPos(Vec3.atBottomCenterOf(pos).add(0, 2, 0));
        placeStanding(miner, pos);
        miner.move(MoverType.SELF, new Vec3(0, -2, 0));
        test.assertTrue(
                miner.onGround() && miner.getY() == pos.getY() + 22.0 / 16,
                "Feet should land on the copper roof");
        dig(miner, pos.above(), Action.START_DESTROY_BLOCK);
        for (int tick = 0; tick < 70; tick++) miner.gameMode.tick();
        test.assertTrue(
                MailboxTop.isPaired(level, pos.above()), "Bare hands should need a sustained hold");
        for (int tick = 0; tick < 10; tick++) miner.gameMode.tick();
        test.assertTrue(
                level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()),
                "Mining the roof should take the post too");
        var drops =
                level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).expandTowards(0, 1, 0));
        test.assertTrue(
                drops.size() == 1
                        && Post.isKit(drops.getFirst().getItem())
                        && drops.getFirst().getItem().getCount() == 1,
                "Expected just one kit");
        test.succeed();
    }

    @GameTest
    public void blockAutomationOnlyForMailboxes(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = level.getBlockEntity(pos);
        test.assertTrue(
                HopperBlockEntity.getContainerAt(level, pos) == barrel,
                "Ordinary barrel accepts vanilla automation");
        var accessible = ItemStorage.SIDED.find(level, pos, Direction.UP);
        test.assertTrue(
                accessible != null && accessible.supportsInsertion(),
                "Ordinary barrel accepts Fabric transfers");
        var marker = new CompoundTag();
        marker.putString("overworld_post", UUID.randomUUID().toString());
        barrel.setComponents(
                DataComponentMap.builder()
                        .set(DataComponents.CUSTOM_DATA, CustomData.of(marker))
                        .build());
        test.assertTrue(
                HopperBlockEntity.getContainerAt(level, pos) == null,
                "Hoppers cannot fill a mailbox");
        var storage = ItemStorage.SIDED.find(level, pos, Direction.UP);
        test.assertTrue(
                storage == null || !storage.supportsInsertion(), "Fabric cannot fill a mailbox");
        test.succeed();
    }

    @GameTest
    public void multiStackParcelRemainsVanilla(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        var items = List.of(new ItemStack(Items.PAPER, 64), new ItemStack(Items.APPLE, 3));
        var tag = Parcels.pack(registries, items).orElseThrow();
        var stack =
                ItemStack.CODEC
                        .parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag)
                        .getOrThrow();
        test.assertTrue(stack.is(Items.CHEST), "Vanilla can decode the parcel");
        var copies = stack.get(DataComponents.CONTAINER).itemCopies().toList();
        test.assertTrue(
                copies.size() == 2
                        && ItemStack.matches(copies.getFirst(), items.getFirst())
                        && ItemStack.matches(copies.getLast(), items.getLast()),
                "Both exact stacks survive");
        test.succeed();
    }

    private static ServerPlayer player(GameTestHelper test, String name) {
        var level = test.getLevel();
        var server = level.getServer();
        var profile = new GameProfile(UUID.randomUUID(), name);
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        player.connection =
                new ServerGamePacketListenerImpl(
                        server,
                        new Connection(PacketFlow.SERVERBOUND),
                        player,
                        CommonListenerCookie.createInitial(profile, false)) {
                    @Override
                    public boolean isAcceptingMessages() {
                        return true;
                    }
                };
        DataAccess.getPlayer(player.getUUID(), BorisLib.PLAYER_DATA_KEY).onLogin(player);
        Post.contacts(player).joined(player);
        return player;
    }

    @GameTest
    public void deliverWholeParcelOnce(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        var sender = player(test, "MailSender");
        var recipient = player(test, "MailRecipient");
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var box = level.getBlockEntity(pos);
        var marker = new CompoundTag();
        marker.putString("overworld_post", "kit");
        box.setComponents(
                DataComponentMap.builder()
                        .set(DataComponents.CUSTOM_DATA, CustomData.of(marker))
                        .build());
        Post.placed(sender, box);
        for (var player : List.of(sender, recipient)) {
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
            Post.use(player, box, false);
            test.assertTrue(Post.allowed(player), "Player can reach the shared mailbox");
        }
        var draft = new Letter();
        draft.addressTo(new NameAndId(recipient.getGameProfile()));
        var items = List.of(Items.APPLE, Items.PAPER, Items.TORCH, Items.IRON_INGOT);
        for (int i = 0; i < items.size(); i++) {
            sender.getInventory().setItem(i, new ItemStack(items.get(i), i + 1));
            test.assertTrue(draft.toggle(sender, i), "Stack selected");
        }
        var store = Letter.storage();
        sender.getInventory().setItem(0, new ItemStack(Items.APPLE, 2));
        test.assertTrue(
                draft.send(sender) == Letter.SendResult.INVENTORY_CHANGED,
                "Changed stack prevents delivery");
        test.assertTrue(store.getMailsFor(recipient).isEmpty(), "Stale parcel was not delivered");
        sender.getInventory().setItem(0, new ItemStack(Items.APPLE));
        test.assertTrue(draft.send(sender) == Letter.SendResult.SENT, "Four-stack parcel sent");
        var mail = store.getMailsFor(recipient).getLast();
        try {
            var inventory = recipient.getInventory();
            for (int i = 0; i < Inventory.INVENTORY_SIZE - 3; i++) {
                inventory.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            }
            test.assertTrue(
                    Letter.collect(recipient, mail, false) == Letter.Claim.FULL,
                    "Three slots are insufficient");
            test.assertTrue(
                    Letter.unpack(recipient, mail).size() == 4,
                    "Failed claim preserves all stacks");
            for (var item : items) {
                test.assertTrue(
                        sender.getInventory().countItem(item) == 0, "Sent items left sender");
                test.assertTrue(inventory.countItem(item) == 0, "No partial transfer");
            }
            inventory.setItem(0, ItemStack.EMPTY);
            test.assertTrue(
                    Letter.collect(recipient, mail, false) == Letter.Claim.TAKEN,
                    "Four slots suffice");
            test.assertTrue(
                    Letter.collect(recipient, mail, false) == Letter.Claim.UNAVAILABLE,
                    "No second claim");
            for (int i = 0; i < items.size(); i++) {
                test.assertTrue(
                        inventory.countItem(items.get(i)) == i + 1,
                        "Exact quantity delivered once");
            }
        } finally {
            store.removeMail(mail.uuid());
        }
        test.succeed();
    }
}
