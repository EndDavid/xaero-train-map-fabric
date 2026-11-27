package net.foxy.xaerotrainmap.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;

import org.lwjgl.opengl.GL11;

import net.foxy.xaerotrainmap.XaeroTrainMap;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Textures and a small immediate-mode blitter used by the map overlay.
 * 1.18.2 has no {@code GuiGraphics}, so all overlay drawing goes through
 * {@link Tesselator} with the vanilla GUI position/tex shader.
 */
public final class TrainMapSprites {

	public static final ResourceLocation WIDGETS =
		new ResourceLocation(XaeroTrainMap.MODID, "textures/gui/trainmap_widgets.png");
	public static final ResourceLocation TRAIN_SHEET =
		new ResourceLocation(XaeroTrainMap.MODID, "textures/gui/trainmap_sprite_sheet.png");

	public static final int ATLAS_SIZE = 64;

	// toggle widget
	public static final int PANEL_U = 0;
	public static final int PANEL_V = 0;
	public static final int PANEL_W = 33;
	public static final int PANEL_H = 14;
	public static final int TOGGLE_ON_U = 0;
	public static final int TOGGLE_ON_V = 16;
	public static final int TOGGLE_OFF_U = 0;
	public static final int TOGGLE_OFF_V = 24;
	public static final int TOGGLE_W = 12;
	public static final int TOGGLE_H = 7;

	// stations
	public static final int STATION_ORTHO_U = 0;
	public static final int STATION_ORTHO_V = 34;
	public static final int STATION_DIAGO_U = 8;
	public static final int STATION_DIAGO_V = 34;
	public static final int STATION_W = 5;
	public static final int STATION_H = 5;
	public static final int STATION_ORTHO_HL_U = 0;
	public static final int STATION_ORTHO_HL_V = 40;
	public static final int STATION_DIAGO_HL_U = 10;
	public static final int STATION_DIAGO_HL_V = 40;
	public static final int STATION_HL_W = 7;
	public static final int STATION_HL_H = 7;

	// signal indicator
	public static final int SIGNAL_U = 0;
	public static final int SIGNAL_V = 48;
	public static final int SIGNAL_W = 5;
	public static final int SIGNAL_H = 10;

	// train sprite sheet
	public static final int TRAIN_SHEET_W = 512;
	public static final int TRAIN_SHEET_H = 256;

	private TrainMapSprites() {
	}

	public static void setupGuiState() {
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableDepthTest();
	}

	public static void blit(PoseStack pose, ResourceLocation texture, float x, float y, float z,
							int u, int v, int width, int height) {
		blit(pose, texture, x, y, z, u, v, width, height, ATLAS_SIZE, ATLAS_SIZE);
	}

	public static void blit(PoseStack pose, ResourceLocation texture, float x, float y, float z,
							int u, int v, int width, int height, int textureWidth, int textureHeight) {
		if (width <= 0 || height <= 0)
			return;

		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderTexture(0, texture);
		RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

		float u0 = (float) u / textureWidth;
		float v0 = (float) v / textureHeight;
		float u1 = (float) (u + width) / textureWidth;
		float v1 = (float) (v + height) / textureHeight;

		Matrix4f matrix = pose.last()
			.pose();
		BufferBuilder buffer = Tesselator.getInstance()
			.getBuilder();
		buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		buffer.vertex(matrix, x, y + height, z).uv(u0, v1).endVertex();
		buffer.vertex(matrix, x + width, y + height, z).uv(u1, v1).endVertex();
		buffer.vertex(matrix, x + width, y, z).uv(u1, v0).endVertex();
		buffer.vertex(matrix, x, y, z).uv(u0, v0).endVertex();
		Tesselator.getInstance()
			.end();
	}
}
