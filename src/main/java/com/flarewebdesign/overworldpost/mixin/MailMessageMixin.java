package com.flarewebdesign.overworldpost.mixin;

import com.flarewebdesign.overworldpost.ReadLetters;

import net.borisshoes.borislib.BorisLib;
import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks a letter as read when Fabric Mail hands over its contents. */
@Mixin(value = MailMessage.class, remap = false)
abstract class MailMessageMixin {
    // 2.2.2 calls this for text and parcels, in both the screen and /mail read.
    @Inject(method = "popParcel", at = @At("RETURN"))
    private void markRead(CallbackInfoReturnable<ItemStack> cir) {
        ReadLetters.get(BorisLib.SERVER).mark(((MailMessage) (Object) this).uuid());
    }
}
