package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.LetterReader;
import com.flarewebdesign.overworldpost.Post;

import eu.pb4.sgui.api.ClickType;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.MailGui;
import net.borisshoes.fabricmail.MailMessage;
import net.borisshoes.fabricmail.MailStorage;
import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies mailbox access checks to clicks in Fabric Mail's own screen. */
@Mixin(value = MailGui.class, remap = false)
abstract class MailGuiMixin {
    @Shadow private boolean outboundMode;

    @Inject(method = "lambda$new$1", at = @At("HEAD"), cancellable = true)
    private void requireAccess(
            ServerPlayer player,
            MailMessage message,
            Integer index,
            ClickType type,
            CallbackInfo ci) {
        var owner = outboundMode ? message.senderId() : message.recipientId();
        if (!Post.allowed(player)
                || !player.getUUID().equals(owner)
                || DataAccess.getGlobal(MailStorage.KEY).getMail(message.uuid()) != message) {
            ci.cancel();
        } else if (!message.parcel().isEmpty()) {
            ci.cancel();
            player.closeContainer();
            LetterReader.view(player, message);
        }
    }
}
