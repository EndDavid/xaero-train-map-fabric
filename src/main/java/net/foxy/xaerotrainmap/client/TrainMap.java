package net.foxy.xaerotrainmap.client;

import java.util.List;
import java.util.Optional;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.util.Mth;

/**
 * Entry points used by {@code GuiMapMixin}: draws the rail network, trains,
 * stations and the overlay toggle widget on top of Xaero's world map.
 */
public final class TrainMap {

	private static final int TOGGLE_X = 3;
	private static final int TOGGLE_Y = 30;

	private TrainMap() {
	}

	public static void onRender(Screen screen, PoseStack pose, int mouseX, int mouseY, float partialTicks,
								double mapScale, double cameraX, double cameraZ,
								int mouseBlockX, int mouseBlockZ) {
		// Xaero 1.18.2 does its own framebuffer pass and may leave the pose stack
		// in map space. Rebase it so the overlay always draws in GUI pixels.
		pose.pushPose();
		pose.setIdentity();
		try {
			renderOverlay(screen, pose, mouseX, mouseY, mapScale, cameraX, cameraZ, mouseBlockX, mouseBlockZ);
		} finally {
			pose.popPose();
		}
	}

	private static void renderOverlay(Screen screen, PoseStack pose, int mouseX, int mouseY,
									  double mapScale, double cameraX, double cameraZ,
									  int mouseBlockX, int mouseBlockZ) {
		if (!TrainMapConfig.get().showTrainMapOverlay) {
			renderToggleWidgetAndTooltip(screen, pose, mouseX, mouseY);
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		Window window = minecraft.getWindow();

		double guiScale = window.getGuiScale();
		double scale = mapScale / guiScale;
		if (!(scale > 0.0) || !Double.isFinite(scale))
			return;

		pose.pushPose();
		pose.translate(screen.width / 2.0F, screen.height / 2.0F, 0);
		pose.scale((float) scale, (float) scale, 1.0F);
		pose.translate(-cameraX, -cameraZ, 0);

		Rect2i bounds = new Rect2i(
			Mth.floor(-screen.width / 2.0F / scale + cameraX),
			Mth.floor(-screen.height / 2.0F / scale + cameraZ),
			Mth.floor(screen.width / scale),
			Mth.floor(screen.height / scale));

		List<Component> tooltip = TrainMapManager.renderAndPick(pose, mouseBlockX, mouseBlockZ, bounds);

		pose.popPose();

		RenderSystem.enableDepthTest();
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

		boolean toggleTooltip = renderToggleWidgetAndTooltip(screen, pose, mouseX, mouseY);

		if (!toggleTooltip && tooltip != null && !tooltip.isEmpty()) {
			screen.renderTooltip(pose, tooltip, Optional.empty(), mouseX, mouseY);
		}
	}

	private static boolean renderToggleWidgetAndTooltip(Screen screen, PoseStack pose, int mouseX, int mouseY) {
		TrainMapManager.renderToggleWidget(pose, TOGGLE_X, TOGGLE_Y);
		RenderSystem.enableDepthTest();
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

		if (!TrainMapManager.isToggleWidgetHovered(mouseX, mouseY, TOGGLE_X, TOGGLE_Y))
			return false;

		screen.renderTooltip(pose,
			new TranslatableComponent("xaerotrainmap.train_map.toggle"), mouseX, mouseY + 20);
		return true;
	}

	public static boolean onMouseClick(Screen screen, double mouseX, double mouseY) {
		return TrainMapManager.handleToggleWidgetClick(Mth.floor(mouseX), Mth.floor(mouseY), TOGGLE_X, TOGGLE_Y);
	}
}
