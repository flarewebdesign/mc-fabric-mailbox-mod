package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.MailScreen;

import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Routes dialog button clicks to the player's open mail screen. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonPacketListenerImplMixin {
    // Vanilla has switched to the main thread by the time this handler returns.
    @Inject(method = "handleCustomClickAction", at = @At("TAIL"))
    private void postClick(ServerboundCustomClickActionPacket packet, CallbackInfo ci) {
        if ((Object) this instanceof ServerGamePacketListenerImpl game
                && packet.id().getNamespace().equals("overworld_post")) {
            MailScreen.click(game.player, packet);
        }
    }
}
