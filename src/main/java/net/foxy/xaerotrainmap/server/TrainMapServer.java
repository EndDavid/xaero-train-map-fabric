package net.foxy.xaerotrainmap.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.foundation.utility.Pair;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.foxy.xaerotrainmap.XaeroTrainMap;
import net.foxy.xaerotrainmap.TrainMapData.CarriageSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainState;
import net.foxy.xaerotrainmap.network.TrainMapNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Server side of the train map. Create 0.5.1 only synchronises train metadata
 * (not positions) to clients, so the map data has to be sampled on the server
 * and sent to clients that currently have the world map open.
 */
public final class TrainMapServer {

	private static final int MIN_TICKS_BETWEEN_UPDATES = 2;
	private static final Map<UUID, Integer> LAST_UPDATE = new HashMap<>();
	private static final Map<UUID, Integer> LAST_LOG = new HashMap<>();

	private TrainMapServer() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(TrainMapNetworking.REQUEST_TRAINS,
			(server, player, handler, buf, responseSender) -> {
				// The buffer is released after this callback, but the request is empty
				// anyway; hop to the server thread before touching railway data.
				server.execute(() -> handleRequest(server, player));
			});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			LAST_UPDATE.remove(handler.player.getUUID());
			LAST_LOG.remove(handler.player.getUUID());
		});
	}

	private static void handleRequest(MinecraftServer server, ServerPlayer player) {
		if (player == null || player.isRemoved())
			return;

		int now = server.getTickCount();
		Integer last = LAST_UPDATE.get(player.getUUID());
		if (last != null && now - last < MIN_TICKS_BETWEEN_UPDATES)
			return;
		LAST_UPDATE.put(player.getUUID(), now);

		try {
			ResourceLocation dimension = player.getLevel().dimension().location();
			List<TrainSnapshot> snapshots = collect(server, player, dimension);
			FriendlyByteBuf buf = TrainMapNetworking.newBuffer();
			TrainMapNetworking.write(buf, snapshots);
			ServerPlayNetworking.send(player, TrainMapNetworking.TRAIN_DATA, buf);

			Integer lastLog = LAST_LOG.get(player.getUUID());
			if (lastLog == null || now - lastLog >= 200) {
				LAST_LOG.put(player.getUUID(), now);
				XaeroTrainMap.LOGGER.info("Train map -> {}: {} trains, {} carriages", player.getGameProfile().getName(),
					snapshots.size(), snapshots.stream().mapToInt(t -> t.carriages().size()).sum());
			}
		} catch (Exception e) {
			XaeroTrainMap.LOGGER.error("Failed to build train map data", e);
		}
	}

	private static List<TrainSnapshot> collect(MinecraftServer server, ServerPlayer player,
											   ResourceLocation dimension) {
		List<TrainSnapshot> result = new ArrayList<>();

		for (Train train : Create.RAILWAYS.trains.values()) {
			if (train == null || train.invalid || train.graph == null || train.carriages.isEmpty())
				continue;

			List<CarriageSnapshot> carriages = new ArrayList<>();
			for (Carriage carriage : train.carriages) {
				TravellingPoint leading = carriage.getLeadingPoint();
				TravellingPoint trailing = carriage.getTrailingPoint();
				if (leading == null || trailing == null || leading.edge == null || trailing.edge == null)
					continue;

				ResourceKey<Level> carriageDimension = leading.edge.node1.getLocation().dimension;
				if (carriageDimension == null || !carriageDimension.location().equals(dimension))
					continue;

				Vec3 first = leading.getPosition(train.graph);
				Vec3 second = trailing.getPosition(train.graph);
				if (first == null || second == null)
					continue;

				carriages.add(new CarriageSnapshot(dimension, first.x, first.y, first.z,
					second.x, second.y, second.z, carriage.bogeySpacing));
			}

			if (carriages.isEmpty())
				continue;

			TrainState state = determineState(train);
			GlobalStation destination = train.navigation == null ? null : train.navigation.destination;
			String stationName = destination == null ? "" : destination.name;
			int stationDistance = destination == null ? 0 : (int) Math.max(0, train.navigation.distanceToDestination);

			UUID waitingFor = null;
			if (train.navigation != null && train.navigation.waitingForSignal != null) {
				Pair<UUID, Boolean> waiting = train.navigation.waitingForSignal;
				waitingFor = waiting.getFirst();
			}

			result.add(new TrainSnapshot(train.id, train.name == null ? "" : train.name.getString(),
				colorIndex(train.id), state, stationName, stationDistance, ownerName(server, train),
				waitingFor, train.currentlyBackwards, carriages));
		}

		return result;
	}

	private static TrainState determineState(Train train) {
		if (train.derailed)
			return TrainState.DERAILED;

		if (train.runtime != null && train.runtime.paused)
			return TrainState.SCHEDULE_INTERRUPTED;

		if (train.manualTick)
			return TrainState.RUNNING_MANUALLY;

		boolean hasConductor = train.hasForwardConductor() || train.hasBackwardConductor();
		boolean hasSchedule = train.runtime != null && train.runtime.getSchedule() != null;
		if (!hasConductor && (hasSchedule || (train.navigation != null && train.navigation.isActive())))
			return TrainState.CONDUCTOR_MISSING;

		return TrainState.RUNNING;
	}

	private static String ownerName(MinecraftServer server, Train train) {
		if (train.owner == null)
			return "";
		ServerPlayer owner = server.getPlayerList().getPlayer(train.owner);
		return owner == null ? "" : owner.getGameProfile().getName();
	}

	/**
	 * Create 6 assigns every train a 16 colour map palette index. 0.5.1 has no
	 * such field, so derive a stable index from the train id instead.
	 */
	private static int colorIndex(UUID id) {
		long hash = id.getMostSignificantBits() * 31L + id.getLeastSignificantBits();
		return (int) Math.floorMod(hash, 16L);
	}
}
