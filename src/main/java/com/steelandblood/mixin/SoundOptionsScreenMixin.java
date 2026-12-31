package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;

import com.steelandblood.client.MusicVolume;

/** Põe a barra da música do mod logo abaixo do volume geral. */
@Mixin(SoundOptionsScreen.class)
abstract class SoundOptionsScreenMixin extends OptionsSubScreen {
	private SoundOptionsScreenMixin(Screen last, Options options, Component title) {
		super(last, options, title);
	}

	@Inject(method = "addOptions", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/OptionsList;addBig(Lnet/minecraft/client/OptionInstance;)V", ordinal = 0,
			shift = At.Shift.AFTER))
	private void sab$music(CallbackInfo info) {
		list.addBig(MusicVolume.option());
	}
}
