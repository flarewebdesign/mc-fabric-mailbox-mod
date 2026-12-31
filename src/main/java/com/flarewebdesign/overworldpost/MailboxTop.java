package com.flarewebdesign.overworldpost;

import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;

import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Solid upper part of a standing mailbox. The marked post owns the model and the only drop. */
public final class MailboxTop extends Block implements PolymerBlock {
    private static final ResourceKey<Block> KEY =
            ResourceKey.create(
                    Registries.BLOCK,
                    Identifier.fromNamespaceAndPath("overworld_post", "mailbox_top"));
    private static final VoxelShape SHAPE = Block.column(16, 0, 6);
    static final MailboxTop BLOCK = new MailboxTop();

    private MailboxTop() {
        super(
                Properties.of()
                        .setId(KEY)
                        .strength(Blocks.BARREL.defaultDestroyTime(), 1.0f)
                        .sound(BlockSoundSets.WOOD)
                        .noOcclusion()
                        .noLootTable()
                        .pushReaction(PushReaction.IMMOVEABLE));
    }

    static void register() {
        Registry.register(BuiltInRegistries.BLOCK, KEY, BLOCK);
        // Use server-side mining on the marked sign too. Clients see a softer block.
        PolymerBlockUtils.SERVER_SIDE_MINING_CHECK.register(
                (state, pos, player) -> state.is(Blocks.OAK_SIGN) && isPost(player.level(), pos));
    }

    public static boolean hasRoom(Level level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos)
                && level.isEmptyBlock(pos)
                && level.isUnobstructed(BLOCK.defaultBlockState(), pos, CollisionContext.empty());
    }

    static void placeIfClear(Level level, BlockPos pos) {
        if (hasRoom(level, pos) && isPost(level, pos.below()))
            level.setBlockAndUpdate(pos, BLOCK.defaultBlockState());
    }

    public static boolean isPaired(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(BLOCK) && isPost(level, pos.below());
    }

    public static boolean isPost(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SignBlockEntity sign && Post.box(sign) != null;
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        // Both vanilla clients predict the same 6/16 height. Only the shape is borrowed.
        return Blocks.DAYLIGHT_DETECTOR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction side,
            BlockPos neighbor,
            BlockState neighborState,
            RandomSource random) {
        if (side == Direction.DOWN && !neighborState.is(Blocks.OAK_SIGN))
            return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, level, ticks, pos, side, neighbor, neighborState, random);
    }
}
