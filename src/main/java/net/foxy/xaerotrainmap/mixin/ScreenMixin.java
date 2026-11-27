package net.foxy.xaerotrainmap.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.fabricmc.loader.api.FabricLoader;
import net.foxy.xaerotrainmap.client.XaeroIntegration;
import net.minecraft.client.gui.screens.Screen;

/**
 * Xaero's map inherits the default "pause the game" behaviour. Like the
 * original mod, keep the world ticking so trains actually move while the map is
 * open. Xaero classes stay behind {@link XaeroIntegration} so this screen hook
 * is harmless when Xaero's World Map is not installed.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {

	@Inject(method = "isPauseScreen", at = @At("HEAD"), cancellable = true)
	private void xaerotrainmap$isPauseScreen(CallbackInfoReturnable<Boolean> cir) {
		if (FabricLoader.getInstance().isModLoaded("xaeroworldmap")
			&& XaeroIntegration.isWorldMap((Screen) (Object) this))
			cir.setReturnValue(false);
	}
}
