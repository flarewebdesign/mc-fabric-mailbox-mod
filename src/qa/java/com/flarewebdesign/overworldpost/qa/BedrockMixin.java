package com.flarewebdesign.overworldpost.qa;

import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Selects the Bedrock layout for the isolated tablet fixture. */
@Mixin(targets = "com.flarewebdesign.overworldpost.Bedrock", remap = false)
abstract class BedrockMixin {
    @Inject(method = "player", at = @At("HEAD"), cancellable = true)
    private static void useTabletLayout(
            ServerPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (Boolean.getBoolean("post.isolated") && player.getGameProfile().name().equals(".Tablet"))
            result.setReturnValue(true);
    }
}
