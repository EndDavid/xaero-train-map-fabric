package net.foxy.xaerotrainmap;

import java.util.List;
import java.util.UUID;

import net.minecraft.resources.ResourceLocation;

/**
 * Data model for the train map. It intentionally mirrors the information that
 * Create 6's {@code TrainMapSync} sends to clients, but is built from the
 * railway data that exists in Create 0.5.1 for Minecraft 1.18.2.
 */
public final class TrainMapData {

	private TrainMapData() {
	}

	public enum TrainState {
		RUNNING,
		DERAILED,
		CONDUCTOR_MISSING,
		SCHEDULE_INTERRUPTED,
		RUNNING_MANUALLY
	}

	/**
	 * One carriage's two bogey endpoints in world space.
	 */
	public record CarriageSnapshot(ResourceLocation dimension,
								   double x1, double y1, double z1,
								   double x2, double y2, double z2,
								   int bogeySpacing) {
	}

	public record TrainSnapshot(UUID id, String name, int colorIndex, TrainState state,
								String stationName, int stationDistance, String ownerName,
								UUID waitingForTrain, boolean backwards,
								List<CarriageSnapshot> carriages) {
	}
}
