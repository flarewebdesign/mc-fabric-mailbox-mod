package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.MailboxTop;
import com.flarewebdesign.overworldpost.Post;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Places a mailbox kit as a marked sign or barrel. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Shadow
    protected abstract boolean canPlace(BlockPlaceContext context, BlockState state);

    // A standing sign supplies a real short stem without placing or removing a fence.
    @Inject(method = "getPlacementState", at = @At("HEAD"), cancellable = true)
    private void shortPost(BlockPlaceContext context, CallbackInfoReturnable<BlockState> cir) {
        if (((BlockItem) (Object) this).getBlock() != Blocks.BARREL
                || !(context.getPlayer() instanceof ServerPlayer)
                || !Post.isKit(context.getItemInHand())) return;
        var below = context.getClickedPos().below();
        if (!context.getLevel()
                .getBlockState(below)
                .isFaceSturdy(context.getLevel(), below, Direction.UP)) return;
        var top = context.getClickedPos().above();
        if (!context.getLevel().mayInteract(context.getPlayer(), top)
                || !MailboxTop.hasRoom(context.getLevel(), top)) {
            cir.setReturnValue(null);
            return;
        }
        int rotation = Math.round(context.getHorizontalDirection().getOpposite().toYRot() / 90) * 4;
        var sign =
                Blocks.OAK_SIGN
                        .defaultBlockState()
                        .setValue(StandingSignBlock.ROTATION, Math.floorMod(rotation, 16));
        cir.setReturnValue(canPlace(context, sign) ? sign : null);
    }

    // Bind after kit components are applied, before SignBlock can ask the client to edit it.
    @Inject(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;setPlacedBy("
                                        + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
                                        + "Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void bind(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (((BlockItem) (Object) this).getBlock() == Blocks.BARREL
                && Post.isKit(context.getItemInHand())
                && context.getPlayer() instanceof ServerPlayer player) {
            Post.placed(player, context.getLevel().getBlockEntity(context.getClickedPos()));
        }
    }
}
