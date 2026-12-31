package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.MailboxTop;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Breaks the whole mailbox when a player mines its upper block. */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @Shadow @Final protected ServerPlayer player;

    // After the upper block passes normal permission/tool checks, break the post through the
    // same vanilla path. Its neighbor update removes the top without a second drop or tool use.
    @Inject(
            method = "destroyBlock",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"),
            cancellable = true)
    private void mineMailbox(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
        var level = player.level();
        if (!MailboxTop.isPaired(level, pos)) return;
        var post = pos.below();
        boolean mined =
                player.isWithinBlockInteractionRange(post, 0)
                        && level.mayInteract(player, post)
                        && player.gameMode.destroyBlock(post);
        if (!mined) player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        result.setReturnValue(mined);
    }
}
