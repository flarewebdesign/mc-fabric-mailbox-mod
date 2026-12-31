package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.MailboxTop;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;

import org.spongepowered.asm.mixin.Mixin;

/** Gives a mailbox post the mining time of a barrel. */
@Mixin(StandingSignBlock.class)
abstract class StandingSignBlockMixin extends SignBlock {
    protected StandingSignBlockMixin(WoodType type, Properties properties) {
        super(type, properties);
    }

    @Override
    protected float getDestroyProgress(
            BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (MailboxTop.isPost(level, pos))
            return Blocks.BARREL.defaultBlockState().getDestroyProgress(player, level, pos);
        return super.getDestroyProgress(state, player, level, pos);
    }
}
