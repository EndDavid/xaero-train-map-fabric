package net.foxy.xaerotrainmap.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Rasterises the track network into 128x128 block textures, mirroring Create
 * 6's {@code TrainMapRenderer}. The 1.21 version draws those textures through
 * {@code GuiGraphics}; here they are drawn with vanilla 1.18.2 immediate mode.
 */
public class TrainMapRenderer {

	public static final TrainMapRenderer INSTANCE = new TrainMapRenderer();
	public static final int WIDTH = 128;
	public static final int HEIGHT = 128;

	private final Map<Section, Instance> maps = new HashMap<>();

	public int trackingChecksum = Integer.MIN_VALUE;
	public ResourceKey<Level> trackingDim;
	public TrainMapConfig.Theme trackingTheme;

	private Instance previouslyAccessed;

	private TrainMapRenderer() {
	}

	public void startDrawing() {
		previouslyAccessed = null;
		maps.values()
			.forEach(instance -> {
				instance.untouched = true;
				instance.dirty = true;
				instance.image.fillRect(0, 0, WIDTH, HEIGHT, 0);
			});
	}

	public void finishDrawing() {
		previouslyAccessed = null;
		Set<Section> stale = new HashSet<>();
		maps.forEach((key, instance) -> {
			// Sections that were not touched by this redraw are empty/stale.
			if (!instance.untouched)
				return;
			stale.add(key);
		});
		stale.forEach(key -> {
			Instance removed = maps.remove(key);
			if (removed != null)
				removed.close();
		});
	}

	public void reset() {
		previouslyAccessed = null;
		for (Instance instance : maps.values())
			instance.close();
		maps.clear();
		trackingChecksum = Integer.MIN_VALUE;
	}

	public void setPixel(int xCoord, int zCoord, int color) {
		Instance instance = getOrCreateAt(xCoord, zCoord);
		instance.touch();
		instance.image.setPixelRGBA(Mth.positiveModulo(xCoord, WIDTH), Mth.positiveModulo(zCoord, HEIGHT), color);
	}

	public int getPixel(int xCoord, int zCoord) {
		Section key = toSectionKey(xCoord, zCoord);
		if (!maps.containsKey(key))
			return 0;
		Instance instance = getOrCreateAt(xCoord, zCoord);
		return instance.image.getPixelRGBA(Mth.positiveModulo(xCoord, WIDTH), Mth.positiveModulo(zCoord, HEIGHT));
	}

	public void setPixels(int xCoordFrom, int zCoordFrom, int xCoordTo, int zCoordTo, int color) {
		for (int x = Math.min(xCoordFrom, xCoordTo); x <= Math.max(xCoordFrom, xCoordTo); x++)
			for (int z = Math.min(zCoordFrom, zCoordTo); z <= Math.max(zCoordFrom, zCoordTo); z++)
				setPixel(x, z, color);
	}

	public boolean is(int x, int z, int color) {
		return (getPixel(x, z) & 0xFFFFFF) == (color & 0xFFFFFF);
	}

	public boolean isEmpty(int x, int z) {
		return getPixel(x, z) == 0;
	}

	public int alphaAt(int x, int z) {
		int pixel = getPixel(x, z);
		return (pixel & 0xFFFFFF) != 0 ? (pixel >>> 24) & 0xFF : 0;
	}

	public void render(PoseStack pose, Rect2i bounds) {
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		for (Map.Entry<Section, Instance> entry : maps.entrySet()) {
			Instance instance = entry.getValue();
			if (instance.canBeSkipped(bounds))
				continue;
			instance.draw(pose);
		}
	}

	public Section toSectionKey(int xCoord, int zCoord) {
		return new Section(Mth.floor(xCoord / (float) WIDTH), Mth.floor(zCoord / (float) HEIGHT));
	}

	private Instance getOrCreateAt(int xCoord, int zCoord) {
		Section key = toSectionKey(xCoord, zCoord);
		if (previouslyAccessed != null && previouslyAccessed.section.equals(key))
			return previouslyAccessed;

		Instance instance = maps.computeIfAbsent(key, Instance::new);
		previouslyAccessed = instance;
		return instance;
	}

	public record Section(int x, int z) {
	}

	private final class Instance {

		private final Section section;
		private final DynamicTexture texture;
		private final ResourceLocation location;
		private final NativeImage image;
		private final Rect2i bounds;

		private boolean dirty = true;
		private boolean untouched = true;

		private Instance(Section section) {
			this.section = section;
			this.texture = new DynamicTexture(WIDTH, HEIGHT, true);
			// DynamicTexture leaves the GL filters at their mipmap defaults; force
			// nearest filtering while the texture is still bound by its constructor.
			this.texture.setFilter(false, false);
			this.image = texture.getPixels();
			this.location = Minecraft.getInstance()
				.getTextureManager()
				.register("xaerotrainmap/trainmap_" + section.x() + "_" + section.z(), texture);
			this.bounds = new Rect2i(section.x() * WIDTH, section.z() * HEIGHT, WIDTH, HEIGHT);
		}

		private void touch() {
			untouched = false;
			dirty = true;
		}

		private boolean canBeSkipped(Rect2i other) {
			return other.getX() + other.getWidth() < bounds.getX()
				|| bounds.getX() + bounds.getWidth() < other.getX()
				|| other.getY() + other.getHeight() < bounds.getY()
				|| bounds.getY() + bounds.getHeight() < other.getY();
		}

		private void draw(PoseStack pose) {
			if (image == null)
				return;

			if (dirty) {
				texture.upload();
				dirty = false;
			}

			RenderSystem.setShader(GameRenderer::getPositionTexShader);
			RenderSystem.setShaderTexture(0, location);

			float x = section.x() * WIDTH;
			float y = section.z() * HEIGHT;
			Matrix4f matrix = pose.last()
				.pose();
			BufferBuilder buffer = Tesselator.getInstance()
				.getBuilder();
			buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
			buffer.vertex(matrix, x, y + HEIGHT, 0.0F).uv(0.0F, 1.0F).endVertex();
			buffer.vertex(matrix, x + WIDTH, y + HEIGHT, 0.0F).uv(1.0F, 1.0F).endVertex();
			buffer.vertex(matrix, x + WIDTH, y, 0.0F).uv(1.0F, 0.0F).endVertex();
			buffer.vertex(matrix, x, y, 0.0F).uv(0.0F, 0.0F).endVertex();
			Tesselator.getInstance()
				.end();
		}

		private void close() {
			texture.close();
		}
	}
}
