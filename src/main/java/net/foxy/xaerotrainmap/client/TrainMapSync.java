package net.foxy.xaerotrainmap.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.foxy.xaerotrainmap.TrainMapData.TrainSnapshot;
import net.foxy.xaerotrainmap.network.TrainMapNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Client cache of the snapshots pushed by {@link net.foxy.xaerotrainmap.server.TrainMapServer}.
 * The most recent two snapshots are kept so movement can be interpolated.
 */
public final class TrainMapSync {

	public static final int UPDATE_INTERVAL_TICKS = 3;

	private static List<TrainSnapshot> current = List.of();
	private static List<TrainSnapshot> previous = List.of();
	private static Map<java.util.UUID, TrainSnapshot> currentById = Map.of();
	private static Map<java.util.UUID, TrainSnapshot> previousById = Map.of();
	private static long receivedAtNanos;
	private static int requestTimer;
	private static ResourceKey<Level> lastDimension;

	private TrainMapSync() {
	}

	public static void accept(List<TrainSnapshot> snapshots) {
		previous = current;
		previousById = currentById;
		current = snapshots;

		Map<java.util.UUID, TrainSnapshot> byId = new HashMap<>(snapshots.size());
		for (TrainSnapshot train : snapshots)
			byId.put(train.id(), train);
		currentById = byId;

		receivedAtNanos = System.nanoTime();
	}

	public static List<TrainSnapshot> current() {
		return current;
	}

	public static TrainSnapshot current(java.util.UUID id) {
		return currentById.get(id);
	}

	public static TrainSnapshot previous(java.util.UUID id) {
		return previousById.get(id);
	}

	public static float interpolation() {
		if (current.isEmpty() || receivedAtNanos == 0L)
			return 1.0F;
		long elapsed = System.nanoTime() - receivedAtNanos;
		return Mth.clamp(elapsed / (float) (UPDATE_INTERVAL_TICKS * 50_000_000L), 0.0F, 1.0F);
	}

	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft.level == null) {
			if (!current.isEmpty()) {
				current = List.of();
				previous = List.of();
				currentById = Map.of();
				previousById = Map.of();
				receivedAtNanos = 0L;
			}
			lastDimension = null;
			return;
		}

		ResourceKey<Level> dimension = minecraft.level.dimension();
		if (lastDimension != null && !lastDimension.equals(dimension)) {
			current = List.of();
			previous = List.of();
			currentById = Map.of();
			previousById = Map.of();
			receivedAtNanos = 0L;
		}
		lastDimension = dimension;

		if (!XaeroIntegration.isWorldMapOpen(minecraft))
			return;
		if (!TrainMapConfig.get().showTrainMapOverlay)
			return;

		TrainMapManager.tick();

		if (++requestTimer < UPDATE_INTERVAL_TICKS)
			return;
		requestTimer = 0;
		ClientPlayNetworking.send(TrainMapNetworking.REQUEST_TRAINS, TrainMapNetworking.emptyBuffer());
	}
}
