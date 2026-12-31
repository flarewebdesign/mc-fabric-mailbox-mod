package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.LetterReader;
import com.flarewebdesign.overworldpost.MailText;
import com.flarewebdesign.overworldpost.Post;
import com.mojang.brigadier.context.CommandContext;

import net.borisshoes.borislib.datastorage.DataAccess;
import net.borisshoes.fabricmail.FabricMail;
import net.borisshoes.fabricmail.MailStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Limits Fabric Mail's commands to players at a mailbox and keeps letter text out of its log. */
@Mixin(value = FabricMail.class, remap = false)
abstract class FabricMailMixin {
    @Inject(method = "informMail", at = @At("HEAD"), cancellable = true)
    private static void login(ServerPlayer player, CallbackInfo ci) {
        ci.cancel();
        Post.notifyLogin(player);
    }

    @ModifyArg(
            method = {"broadcast", "deliverMail"},
            at =
                    @At(
                            value = "INVOKE",
                            ordinal = 0,
                            target =
                                    "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"),
            index = 0,
            require = 2)
    private static Component received(Component original) {
        return Component.literal("New mail. Visit any mailbox.").withStyle(ChatFormatting.GOLD);
    }

    // Fabric Mail otherwise logs the body even with logCommandUsage=false.
    @ModifyArg(
            method = "deliverMail",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lorg/apache/logging/log4j/Logger;log(Lorg/apache/logging/log4j/Level;Ljava/lang/String;)V"),
            index = 1)
    private static String omitBody(String line) {
        int split = line.indexOf(": ");
        return split < 0 ? "Mail delivered" : line.substring(0, split);
    }

    @Unique
    private static void check(
            CommandContext<CommandSourceStack> ctx, CallbackInfoReturnable<Integer> cir) {
        var sender = ctx.getSource();
        if (sender.isPlayer() && !Post.allowed(sender.getPlayer())) {
            sender.sendFailure(Component.literal("Use your mailbox first and stay within reach."));
            cir.setReturnValue(0);
        }
    }

    @Inject(
            method = {"gui", "list", "listOutbound"},
            at = @At("HEAD"),
            cancellable = true,
            require = 3)
    private static void view(
            CommandContext<CommandSourceStack> ctx, CallbackInfoReturnable<Integer> cir) {
        check(ctx, cir);
    }

    @Inject(
            method = {"read", "revoke"},
            at = @At("HEAD"),
            cancellable = true,
            require = 2)
    private static void change(
            CommandContext<CommandSourceStack> ctx,
            String id,
            CallbackInfoReturnable<Integer> cir) {
        check(ctx, cir);
        if (cir.isCancelled() || !ctx.getSource().isPlayer()) return;
        var uuid = FabricMail.getIdOrNull(id);
        if (uuid == null) return;
        var mail = DataAccess.getGlobal(MailStorage.KEY).getMail(uuid);
        // All parcel routes must use the same inventory and confirmation checks.
        if (mail != null && !mail.parcel().isEmpty()) {
            LetterReader.view(ctx.getSource().getPlayer(), mail);
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "delete", at = @At("HEAD"), cancellable = true)
    private static void protectParcel(
            CommandContext<CommandSourceStack> ctx,
            String id,
            CallbackInfoReturnable<Integer> cir) {
        check(ctx, cir);
        if (cir.isCancelled() || !ctx.getSource().isPlayer()) return;
        var uuid = FabricMail.getIdOrNull(id);
        for (var mail :
                DataAccess.getGlobal(MailStorage.KEY).getMailsFor(ctx.getSource().getPlayer())) {
            if ((id.equals("all") || mail.uuid().equals(uuid)) && !mail.parcel().isEmpty()) {
                ctx.getSource()
                        .sendFailure(Component.literal("Collect or return your parcels first."));
                cir.setReturnValue(0);
                return;
            }
        }
    }

    @Inject(method = "send", at = @At("HEAD"), cancellable = true)
    private static void sendFromBox(
            CommandContext<CommandSourceStack> ctx,
            String to,
            String message,
            boolean parcel,
            CallbackInfoReturnable<Integer> cir) {
        check(ctx, cir);
        if (!cir.isCancelled() && !MailText.plain(message)) {
            ctx.getSource().sendFailure(Component.literal("Use plain text in letters."));
            cir.setReturnValue(0);
        }
    }
}
