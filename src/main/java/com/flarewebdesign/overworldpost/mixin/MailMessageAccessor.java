package com.flarewebdesign.overworldpost.mixin;

import net.borisshoes.fabricmail.MailMessage;
import net.minecraft.nbt.CompoundTag;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Replaces the parcel stored on a Fabric Mail message. */
@Mixin(value = MailMessage.class, remap = false)
public interface MailMessageAccessor {
    @Accessor("parcel")
    void overworld_post$setParcel(CompoundTag tag);
}
