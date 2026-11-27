package net.foxy.xaerotrainmap.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.PoseStack;

import net.foxy.xaerotrainmap.client.TrainMap;
import net.minecraft.client.gui.screens.Screen;
import xaero.map.gui.GuiMap;

/**
 * Hooks Xaero's world map. Field names ({@code scale}, {@code cameraX},
 * {@code cameraZ}, {@code mouseBlockPosX/Z}) are confirmed against
 * Xaero's World Map 1.40.2 for 1.18.2.
 */
@Mixin(GuiMap.class)
public abstract class GuiMapMixin {

	@Shadow
	private double scale;

	@Shadow
	private double cameraX;

	@Shadow
	private double cameraZ;

	@Shadow
	private int mouseBlockPosX;

	@Shadow
	private int mouseBlockPosZ;

	@Inject(method = "render", at = @At("TAIL"))
	private void xaerotrainmap$render(PoseStack pose, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
		TrainMap.onRender((Screen) (Object) this, pose, mouseX, mouseY, partialTicks, scale, cameraX, cameraZ,
			mouseBlockPosX, mouseBlockPosZ);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void xaerotrainmap$mouseClicked(double mouseX, double mouseY, int button,
											CallbackInfoReturnable<Boolean> cir) {
		if (button == 0 && TrainMap.onMouseClick((Screen) (Object) this, mouseX, mouseY))
			cir.setReturnValue(true);
	}
}
