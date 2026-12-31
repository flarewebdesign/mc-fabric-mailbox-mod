package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.Post;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides mailbox barrels from hoppers. */
@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
    @Inject(method = "getBlockContainer", at = @At("RETURN"), cancellable = true)
    private static void excludeMailbox(
            Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Container> result) {
        if (result.getReturnValue() instanceof BarrelBlockEntity barrel
                && Post.mailboxBarrel(barrel)) result.setReturnValue(null);
    }
}
