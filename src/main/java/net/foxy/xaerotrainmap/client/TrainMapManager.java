package net.foxy.xaerotrainmap.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;
import com.simibubi.create.CreateClient;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.foundation.utility.Couple;

import net.foxy.xaerotrainmap.TrainMapData.CarriageSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Port of Create 6's {@code TrainMapManager} to 1.18.2. Track data comes from
 * Create's client-side railway graphs; train positions come from this mod's
 * server snapshot packets.
 */
public final class TrainMapManager {

	private static final int OFF_SCREEN_MARGIN = 32;

	private static final int PHASE_BACKGROUND = 0;
	private static final int PHASE_STRAIGHTS = 1;
	private static final int PHASE_CURVES = 2;

	private static final int OUTLINE_COLOR = 0xFF_000000;
	private static final int PORTAL_FRAME_COLOR = 0xFF_4C2D5B;
	private static final int PORTAL_COLOR = 0xFF_FF7FD6;

	private TrainMapManager() {
	}

	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null)
			return;

		TrainMapRenderer map = TrainMapRenderer.INSTANCE;
		ResourceKey<Level> dimension = minecraft.level.dimension();
		TrainMapConfig.Theme theme = TrainMapConfig.get()
			.theme();
		int checksum = graphChecksum();

		if (map.trackingChecksum != checksum || map.trackingDim == null || !map.trackingDim.equals(dimension)
			|| map.trackingTheme != theme) {
			redrawAll(dimension, checksum, theme);
		}
	}

	private static int graphChecksum() {
		int result = 1;
		for (TrackGraph graph : CreateClient.RAILWAYS.trackNetworks.values())
			result = result * 31 + graph.getChecksum();
		return result;
	}

	public static List<Component> renderAndPick(PoseStack pose, int mouseX, int mouseY, Rect2i bounds) {
		Object hoveredElement = null;

		bounds.setX(bounds.getX() - OFF_SCREEN_MARGIN);
		bounds.setY(bounds.getY() - OFF_SCREEN_MARGIN);
		bounds.setWidth(bounds.getWidth() + 2 * OFF_SCREEN_MARGIN);
		bounds.setHeight(bounds.getHeight() + 2 * OFF_SCREEN_MARGIN);

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableDepthTest();

		TrainMapRenderer.INSTANCE.render(pose, bounds);
		hoveredElement = drawTrains(pose, mouseX, mouseY, hoveredElement, bounds);
		hoveredElement = drawPoints(pose, mouseX, mouseY, hoveredElement, bounds);

		RenderSystem.enableDepthTest();

		if (hoveredElement instanceof GlobalStation station)
			return List.of(new TextComponent(station.name));

		if (hoveredElement instanceof TrainSnapshot train)
			return listTrainDetails(train);

		return null;
	}

	public static void renderToggleWidget(PoseStack pose, int x, int y) {
		if (CreateClient.RAILWAYS.trackNetworks.isEmpty())
			return;

		TrainMapSprites.setupGuiState();
		TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, x, y, 0.0F, TrainMapSprites.PANEL_U,
			TrainMapSprites.PANEL_V, TrainMapSprites.PANEL_W, TrainMapSprites.PANEL_H);

		boolean enabled = TrainMapConfig.get().showTrainMapOverlay;
		int toggleV = enabled ? TrainMapSprites.TOGGLE_ON_V : TrainMapSprites.TOGGLE_OFF_V;
		TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, x + 18, y + 3, 0.0F, TrainMapSprites.TOGGLE_ON_U,
			toggleV, TrainMapSprites.TOGGLE_W, TrainMapSprites.TOGGLE_H);
	}

	public static boolean handleToggleWidgetClick(int mouseX, int mouseY, int x, int y) {
		if (!isToggleWidgetHovered(mouseX, mouseY, x, y))
			return false;
		TrainMapConfig.get()
			.toggleOverlay();
		return true;
	}

	public static boolean isToggleWidgetHovered(int mouseX, int mouseY, int x, int y) {
		if (CreateClient.RAILWAYS.trackNetworks.isEmpty())
			return false;
		if (mouseX < x || mouseX >= x + TrainMapSprites.PANEL_W)
			return false;
		return mouseY >= y && mouseY < y + TrainMapSprites.PANEL_H;
	}

	private static List<Component> listTrainDetails(TrainSnapshot train) {
		List<Component> output = new ArrayList<>();

		output.add(new TextComponent(train.name())
			.withStyle(ChatFormatting.WHITE));

		if (!train.ownerName().isBlank()) {
			output.add(new TranslatableComponent("xaerotrainmap.train_map.train_owned_by", train.ownerName())
				.withStyle(ChatFormatting.GRAY));
		}

		switch (train.state()) {
		case CONDUCTOR_MISSING:
			output.add(new TranslatableComponent("xaerotrainmap.train_map.conductor_missing")
				.withStyle(ChatFormatting.GOLD));
			return output;
		case DERAILED:
			output.add(new TranslatableComponent("xaerotrainmap.train_map.derailed")
				.withStyle(ChatFormatting.GOLD));
			return output;
		case SCHEDULE_INTERRUPTED:
			output.add(new TranslatableComponent("xaerotrainmap.train_map.schedule_interrupted")
				.withStyle(ChatFormatting.GOLD));
			return output;
		case RUNNING_MANUALLY:
			output.add(new TranslatableComponent("xaerotrainmap.train_map.player_controlled")
				.withStyle(ChatFormatting.GRAY));
			break;
		case RUNNING:
		default:
			break;
		}

		if (!train.stationName().isBlank()) {
			if (train.stationDistance() == 0) {
				output.add(new TranslatableComponent("xaerotrainmap.train_map.train_at_station", train.stationName())
					.withStyle(ChatFormatting.AQUA));
			} else {
				output.add(new TranslatableComponent("xaerotrainmap.train_map.train_moving_to_station",
						train.stationName(), train.stationDistance())
					.withStyle(ChatFormatting.AQUA));
			}
		}

		if (train.waitingForTrain() != null) {
			output.add(new TranslatableComponent("xaerotrainmap.train_map.waiting_at_signal")
				.withStyle(ChatFormatting.GOLD));

			TrainSnapshot other = TrainMapSync.current(train.waitingForTrain());
			if (other != null) {
				output.add(new TranslatableComponent("xaerotrainmap.train_map.for_other_train", other.name())
					.withStyle(ChatFormatting.GRAY));
			} else {
				output.add(new TranslatableComponent("xaerotrainmap.train_map.section_reserved")
					.withStyle(ChatFormatting.GRAY));
			}
		}

		return output;
	}

	private static Object drawPoints(PoseStack pose, int mouseX, int mouseY, Object hoveredElement, Rect2i bounds) {
		for (TrackGraph graph : CreateClient.RAILWAYS.trackNetworks.values()) {
			for (GlobalStation station : graph.getPoints(EdgePointType.STATION)) {
				Couple<TrackNodeLocation> edgeLocation = station.edgeLocation;
				TrackNode node = graph.locateNode(edgeLocation.getFirst());
				TrackNode other = graph.locateNode(edgeLocation.getSecond());
				if (node == null || other == null)
					continue;
				ResourceKey<Level> nodeDimension = node.getLocation().dimension;
				if (nodeDimension == null || !nodeDimension.equals(TrainMapRenderer.INSTANCE.trackingDim))
					continue;

				TrackEdge edge = graph.getConnection(Couple.create(node, other));
				if (edge == null)
					continue;

				double edgeLength = edge.getLength();
				if (edgeLength <= 0)
					continue;

				double tLength = station.getLocationOn(edge);
				double t = tLength / edgeLength;
				Vec3 position = edge.getPosition(graph, t);

				int x = Mth.floor(position.x);
				int y = Mth.floor(position.z);

				if (!bounds.contains(x, y))
					continue;

				Vec3 diff = edge.getDirectionAt(tLength)
					.normalize();
				int rotation = Mth.positiveModulo(Mth.floor(0.5 + (Math.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG + 90
					+ (station.isPrimary(node) ? 180 : 0)) / 45), 8);

				boolean diagonal = rotation % 2 != 0;
				int spriteU = diagonal ? TrainMapSprites.STATION_DIAGO_U : TrainMapSprites.STATION_ORTHO_U;
				int spriteV = diagonal ? TrainMapSprites.STATION_DIAGO_V : TrainMapSprites.STATION_ORTHO_V;
				int highlightU = diagonal ? TrainMapSprites.STATION_DIAGO_HL_U : TrainMapSprites.STATION_ORTHO_HL_U;
				int highlightV = diagonal ? TrainMapSprites.STATION_DIAGO_HL_V : TrainMapSprites.STATION_ORTHO_HL_V;

				boolean highlight = hoveredElement == null && Math.max(Math.abs(mouseX - x), Math.abs(mouseY - y)) < 3;

				pose.pushPose();
				pose.translate(x - 2, y - 2, 5);

				pose.translate(TrainMapSprites.STATION_W / 2.0, TrainMapSprites.STATION_H / 2.0, 0);
				pose.mulPose(Vector3f.ZP.rotationDegrees(90 * (rotation / 2)));
				pose.translate(-TrainMapSprites.STATION_W / 2.0, -TrainMapSprites.STATION_H / 2.0, 0);

				TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, 0, 0, 0, spriteU, spriteV,
					TrainMapSprites.STATION_W, TrainMapSprites.STATION_H);
				TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, 0, 0, 0, spriteU, spriteV,
					TrainMapSprites.STATION_W, TrainMapSprites.STATION_H);

				if (highlight) {
					pose.translate(0, 0, 5);
					TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, -1, -1, 0, highlightU, highlightV,
						TrainMapSprites.STATION_HL_W, TrainMapSprites.STATION_HL_H);
					hoveredElement = station;
				}

				pose.popPose();
			}
		}

		return hoveredElement;
	}

	private static Object drawTrains(PoseStack pose, int mouseX, int mouseY, Object hoveredElement, Rect2i bounds) {
		float time = TrainMapSync.interpolation();
		ResourceKey<Level> trackingDim = TrainMapRenderer.INSTANCE.trackingDim;
		int spriteYOffset = -3;

		int[] sliceXShiftByRotationIndex = new int[] { 0, 1, 2, 2, 3, -2, -2, -1 };
		int[] sliceYShiftByRotationIndex = new int[] { 3, 2, 2, 1, 0, 1, 2, 2 };

		for (TrainSnapshot train : TrainMapSync.current()) {
			TrainSnapshot previousTrain = TrainMapSync.previous(train.id());
			List<CarriageSnapshot> carriages = train.carriages();
			if (carriages.isEmpty())
				continue;

			Vec3 frontPos = null;
			boolean anyInDimension = false;

			for (int index = 0; index < carriages.size(); index++) {
				CarriageSnapshot carriage = carriages.get(index);
				if (trackingDim == null || !carriage.dimension()
					.equals(trackingDim.location()))
					continue;

				CarriageSnapshot previousCarriage = previousTrain != null
					&& previousTrain.carriages()
						.size() > index
							? previousTrain.carriages()
								.get(index)
							: null;
				if (previousCarriage != null && !previousCarriage.dimension()
					.equals(carriage.dimension()))
					previousCarriage = null;

				Vec3 pos1 = Vec3.ZERO;
				Vec3 pos2 = Vec3.ZERO;
				if (previousCarriage != null) {
					pos1 = new Vec3(Mth.lerp(time, previousCarriage.x1(), carriage.x1()),
						Mth.lerp(time, previousCarriage.y1(), carriage.y1()),
						Mth.lerp(time, previousCarriage.z1(), carriage.z1()));
					pos2 = new Vec3(Mth.lerp(time, previousCarriage.x2(), carriage.x2()),
						Mth.lerp(time, previousCarriage.y2(), carriage.y2()),
						Mth.lerp(time, previousCarriage.z2(), carriage.z2()));
				} else {
					pos1 = new Vec3(carriage.x1(), carriage.y1(), carriage.z1());
					pos2 = new Vec3(carriage.x2(), carriage.y2(), carriage.z2());
				}

				if (!bounds.contains(Mth.floor(pos1.x), Mth.floor(pos1.z))
					&& !bounds.contains(Mth.floor(pos2.x), Mth.floor(pos2.z)))
					continue;

				anyInDimension = true;

				if (!train.backwards() && index == 0)
					frontPos = pos1;
				if (train.backwards() && index == carriages.size() - 1)
					frontPos = pos2;

				Vec3 diff = pos2.subtract(pos1);
				int size = carriage.bogeySpacing() + 1;
				Vec3 center = pos1.add(pos2)
					.scale(0.5);

				double pX = center.x;
				double pY = center.z;
				int rotation = Mth.positiveModulo(
					Mth.floor(0.5 + (Math.atan2(diff.x, diff.z) * Mth.RAD_TO_DEG) / 22.5), 8);

				if (train.state() == TrainState.DERAILED) {
					long ticks = Minecraft.getInstance().level == null ? 0
						: Minecraft.getInstance().level.getGameTime();
					rotation = Mth.positiveModulo((int) ((ticks / 8 + index * 3) * (index % 2 == 0 ? 1 : -1)), 8);
				}

				int slices = 2;
				if (rotation == 0 || rotation == 4) {
					slices += Mth.floor((size - 2) / 3.0 + 0.5);
				} else if (rotation == 2 || rotation == 6) {
					slices += Mth.floor((size - (5 - 2 * Mth.SQRT_OF_TWO)) / (2 * Mth.SQRT_OF_TWO) + 0.5);
				} else {
					slices += Mth.floor((size - (5 - Mth.sqrt(5))) / Mth.sqrt(5) + 0.5);
				}
				slices = Math.max(2, slices);

				pose.pushPose();

				float pivotX = 7.5F + (slices - 3) * sliceXShiftByRotationIndex[rotation] / 2.0F;
				float pivotY = 6.5F + (slices - 3) * sliceYShiftByRotationIndex[rotation] / 2.0F;
				pose.translate(pX - pivotX, pY - pivotY, 0);

				int colorRow = train.colorIndex() / 4;
				int colorCol = train.colorIndex() % 4;

				for (int slice = 0; slice < slices; slice++) {
					int row = slice == 0 ? 1 : slice == slices - 1 ? 2 : 3;
					int sliceShifts = slice == 0 ? 0 : slice == slices - 1 ? slice - 2 : slice - 1;
					int col = rotation;

					int positionX = sliceShifts * sliceXShiftByRotationIndex[rotation];
					int positionY = sliceShifts * sliceYShiftByRotationIndex[rotation] + spriteYOffset;
					int sheetX = col * 16 + colorCol * 128;
					int sheetY = row * 16 + colorRow * 64;

					TrainMapSprites.blit(pose, TrainMapSprites.TRAIN_SHEET, positionX, positionY, 0,
						sheetX, sheetY, 16, 16, TrainMapSprites.TRAIN_SHEET_W,
						TrainMapSprites.TRAIN_SHEET_H);
				}

				pose.popPose();

				int margin = 1;
				int sizeX = 8 + (slices - 3) * sliceXShiftByRotationIndex[rotation];
				int sizeY = 12 + (slices - 3) * sliceYShiftByRotationIndex[rotation];
				double pXm = pX - sizeX / 2.0;
				double pYm = pY - sizeY / 2.0 + spriteYOffset;
				if (hoveredElement == null && mouseX < pXm + margin + sizeX && mouseX > pXm - margin
					&& mouseY < pYm + margin + sizeY && mouseY > pYm - margin)
					hoveredElement = train;
			}

			if (!anyInDimension || frontPos == null)
				continue;

			if (train.waitingForTrain() != null) {
				pose.pushPose();
				pose.translate(frontPos.x - 0.5, frontPos.z - 0.5, 20);
				TrainMapSprites.blit(pose, TrainMapSprites.WIDGETS, 0, -3, 0, TrainMapSprites.SIGNAL_U,
					TrainMapSprites.SIGNAL_V, TrainMapSprites.SIGNAL_W, TrainMapSprites.SIGNAL_H);
				pose.popPose();
			}
		}

		return hoveredElement;
	}

	public static void redrawAll(ResourceKey<Level> dimension, int checksum, TrainMapConfig.Theme theme) {
		TrainMapRenderer map = TrainMapRenderer.INSTANCE;
		map.trackingChecksum = checksum;
		map.trackingDim = dimension;
		map.trackingTheme = theme;
		map.startDrawing();

		int mainColor = 0xFF_7C57D4;
		int darkerColor = 0xFF_70437D;
		int darkerColorShadow = 0xFF_4A2754;

		switch (theme) {
		case GREY:
			mainColor = 0xFF_A8B5B5;
			darkerColor = 0xFF_776E6C;
			darkerColorShadow = 0xFF_56504E;
			break;
		case WHITE:
			mainColor = 0xFF_E8F9F9;
			darkerColor = 0xFF_889595;
			darkerColorShadow = 0xFF_56504E;
			break;
		default:
			break;
		}

		List<Pixel> collisions = new ArrayList<>();

		for (int phase = 0; phase <= 2; phase++)
			renderPhase(map, collisions, mainColor, darkerColor, phase);

		highlightYDifferences(map, collisions, mainColor, darkerColor, darkerColorShadow);

		map.finishDrawing();
	}

	private static void renderPhase(TrainMapRenderer map, List<Pixel> collisions, int mainColor, int darkerColor,
									int phase) {
		for (TrackGraph graph : CreateClient.RAILWAYS.trackNetworks.values()) {
			for (TrackNodeLocation nodeLocation : graph.getNodes()) {
				if (nodeLocation.dimension == null || !nodeLocation.dimension.equals(map.trackingDim))
					continue;

				TrackNode node = graph.locateNode(nodeLocation);
				Map<TrackNode, TrackEdge> connectionsFrom = graph.getConnectionsFrom(node);
				int hashCode = node.hashCode();

				for (Map.Entry<TrackNode, TrackEdge> entry : connectionsFrom.entrySet()) {
					TrackNode other = entry.getKey();
					TrackNodeLocation otherLocation = other.getLocation();
					TrackEdge edge = entry.getValue();
					BezierConnection turn = edge.getTurn();

					// Portal track
					if (edge.isInterDimensional()) {
						Vec3 vec = node.getLocation()
							.getLocation();
						int x = Mth.floor(vec.x);
						int z = Mth.floor(vec.z);
						if (phase == PHASE_CURVES)
							continue;
						if (phase == PHASE_BACKGROUND) {
							map.setPixels(x - 3, z - 2, x + 3, z + 2, OUTLINE_COLOR);
							map.setPixels(x - 2, z - 3, x + 2, z + 3, OUTLINE_COLOR);
							continue;
						}

						int a = mapYtoAlpha(Mth.floor(vec.y));
						for (int xi = x - 2; xi <= x + 2; xi++) {
							for (int zi = z - 2; zi <= z + 2; zi++) {
								int alphaAt = map.alphaAt(xi, zi);
								if (alphaAt > 0 && alphaAt != a)
									collisions.add(new Pixel(xi, zi));
								int color = (xi - x) * (xi - x) + (zi - z) * (zi - z) > 2 ? PORTAL_FRAME_COLOR
									: PORTAL_COLOR;
								if (alphaAt <= a)
									map.setPixel(xi, zi, markY(color, vec.y));
							}
						}
						continue;
					}

					if (other.hashCode() > hashCode)
						continue;

					if (turn == null) {
						if (phase == PHASE_CURVES)
							continue;

						float x1 = nodeLocation.getX();
						float z1 = nodeLocation.getZ();
						float x2 = otherLocation.getX();
						float z2 = otherLocation.getZ();

						double y1 = nodeLocation.getLocation()
							.y();
						double y2 = otherLocation.getLocation()
							.y();

						float xDiffSign = Math.signum(x2 - x1);
						float zDiffSign = Math.signum(z2 - z1);
						boolean diagonal = xDiffSign != 0 && zDiffSign != 0;

						if (xDiffSign != 0) {
							x2 -= xDiffSign * 0.25F;
							x1 += xDiffSign * 0.25F;
						}
						if (zDiffSign != 0) {
							z2 -= zDiffSign * 0.25F;
							z1 += zDiffSign * 0.25F;
						}

						x1 /= 2;
						x2 /= 2;
						z1 /= 2;
						z2 /= 2;

						int y = Mth.floor(y1);
						int a = mapYtoAlpha(y);

						if (diagonal) {
							int z = Mth.floor(z1);
							int x = Mth.floor(x1);

							for (int s = 0; s <= Math.abs(x1 - x2); s++) {
								if (phase == PHASE_BACKGROUND) {
									map.setPixels(x - 1, z, x + 1, z + 1, OUTLINE_COLOR);
									map.setPixels(x, z - 1, x, z + 2, OUTLINE_COLOR);
									x += xDiffSign;
									z += zDiffSign;
									continue;
								}

								int alphaAt = map.alphaAt(x, z);
								if (alphaAt > 0 && alphaAt != a)
									collisions.add(new Pixel(x, z));
								if (alphaAt <= a)
									map.setPixel(x, z, markY(mainColor, y));

								if (map.alphaAt(x, z + 1) < a)
									map.setPixel(x, z + 1, markY(darkerColor, y));

								x += xDiffSign;
								z += zDiffSign;
							}
							continue;
						}

						if (phase == PHASE_BACKGROUND) {
							int x1i = Mth.floor(Math.min(x1, x2));
							int z1i = Mth.floor(Math.min(z1, z2));
							int x2i = Mth.floor(Math.max(x1, x2));
							int z2i = Mth.floor(Math.max(z1, z2));

							map.setPixels(x1i - 1, z1i, x2i + 1, z2i, OUTLINE_COLOR);
							map.setPixels(x1i, z1i - 1, x2i, z2i + 1, OUTLINE_COLOR);
							continue;
						}

						int z = Mth.floor(z1);
						int x = Mth.floor(x1);
						float diff = Math.max(Math.abs(x1 - x2), Math.abs(z1 - z2));
						double yStep = (y2 - y1) / diff;

						for (int s = 0; s <= diff; s++) {
							int alphaAt = map.alphaAt(x, z);
							if (alphaAt > 0 && alphaAt != a)
								collisions.add(new Pixel(x, z));
							if (alphaAt <= a)
								map.setPixel(x, z, markY(mainColor, y));
							x += xDiffSign;
							y += yStep;
							z += zDiffSign;
						}
						continue;
					}

					if (phase == PHASE_STRAIGHTS)
						continue;

					renderCurve(map, collisions, turn, phase, mainColor, darkerColor);
				}
			}
		}
	}

	private static void renderCurve(TrainMapRenderer map, List<Pixel> collisions, BezierConnection turn, int phase,
									int mainColor, int darkerColor) {
		double length = turn.getLength();
		if (!(length > 0))
			return;

		int steps = Math.max(2, (int) Math.ceil(length * 2.0));
		Vec3 previous = turn.getPosition(0.0);
		for (int i = 1; i <= steps; i++) {
			Vec3 current = turn.getPosition(i / (double) steps);
			renderCurveSegment(map, collisions, previous, current, phase, mainColor, darkerColor);
			previous = current;
		}
	}

	private static void renderCurveSegment(TrainMapRenderer map, List<Pixel> collisions, Vec3 from, Vec3 to,
										   int phase, int mainColor, int darkerColor) {
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		int samples = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dz)) * 2.0));

		for (int step = 0; step <= samples; step++) {
			double f = step / (double) samples;
			int x = Mth.floor(from.x + dx * f);
			int z = Mth.floor(from.z + dz * f);
			int y = Mth.floor(from.y + (to.y - from.y) * f + 0.5);

			if (phase == PHASE_BACKGROUND) {
				map.setPixels(x - 1, z, x + 1, z, OUTLINE_COLOR);
				map.setPixels(x, z - 1, x, z + 1, OUTLINE_COLOR);
				continue;
			}

			int a = mapYtoAlpha(y);
			int alphaAt = map.alphaAt(x, z);
			if (alphaAt > 0 && alphaAt != a)
				collisions.add(new Pixel(x, z));

			if (alphaAt <= a)
				map.setPixel(x, z, markY(mainColor, y));
			if (map.alphaAt(x, z + 1) < a)
				map.setPixel(x, z + 1, markY(darkerColor, y));
		}
	}

	private static void highlightYDifferences(TrainMapRenderer map, List<Pixel> collisions, int mainColor,
											  int darkerColor, int darkerColorShadow) {
		for (Pixel pixel : collisions) {
			int x = pixel.x();
			int z = pixel.z();
			int a = map.alphaAt(x, z);
			if (a == 0)
				continue;

			for (int xi = x - 2; xi <= x + 2; xi++) {
				for (int zi = z - 2; zi <= z + 2; zi++) {
					if (map.alphaAt(xi, zi) >= a)
						continue;
					if (map.is(xi, zi, mainColor))
						map.setPixel(xi, zi, abgr(a, darkerColor));
					else if (map.is(xi, zi, darkerColor))
						map.setPixel(xi, zi, abgr(a, darkerColorShadow));
				}
			}
		}
	}

	private static int mapYtoAlpha(double y) {
		Minecraft minecraft = Minecraft.getInstance();
		int minY = minecraft.level == null ? 0 : minecraft.level.getMinBuildHeight();
		return Mth.clamp(32 + Mth.floor((y - minY) / 4.0), 0, 255);
	}

	private static int markY(int color, double y) {
		return abgr(mapYtoAlpha(y), color);
	}

	private static int abgr(int alpha, int rgb) {
		return (alpha & 0xFF) << 24 | (rgb & 0xFF) << 16 | (rgb >> 8 & 0xFF) << 8 | (rgb >> 16 & 0xFF);
	}

	private record Pixel(int x, int z) {
	}
}
