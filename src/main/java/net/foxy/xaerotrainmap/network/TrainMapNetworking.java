package net.foxy.xaerotrainmap.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.foxy.xaerotrainmap.TrainMapData.CarriageSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainSnapshot;
import net.foxy.xaerotrainmap.TrainMapData.TrainState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public final class TrainMapNetworking {

	public static final ResourceLocation REQUEST_TRAINS =
		new ResourceLocation("xaerotrainmap", "request_trains");
	public static final ResourceLocation TRAIN_DATA =
		new ResourceLocation("xaerotrainmap", "train_data");

	private TrainMapNetworking() {
	}

	/** A read-only empty buffer, used for the request packet. */
	public static FriendlyByteBuf emptyBuffer() {
		return PacketByteBufs.empty();
	}

	/** A writable buffer for the server's reply. */
	public static FriendlyByteBuf newBuffer() {
		return PacketByteBufs.create();
	}

	public static void write(FriendlyByteBuf buf, List<TrainSnapshot> trains) {
		buf.writeVarInt(trains.size());

		for (TrainSnapshot train : trains) {
			buf.writeUUID(train.id());
			buf.writeUtf(train.name(), 256);
			buf.writeByte(train.colorIndex());
			buf.writeByte(train.state().ordinal());
			buf.writeUtf(train.stationName(), 256);
			buf.writeVarInt(train.stationDistance());
			buf.writeUtf(train.ownerName(), 64);
			buf.writeBoolean(train.waitingForTrain() != null);
			if (train.waitingForTrain() != null)
				buf.writeUUID(train.waitingForTrain());
			buf.writeBoolean(train.backwards());

			List<CarriageSnapshot> carriages = train.carriages();
			buf.writeVarInt(carriages.size());
			for (CarriageSnapshot carriage : carriages) {
				buf.writeResourceLocation(carriage.dimension());
				buf.writeDouble(carriage.x1());
				buf.writeDouble(carriage.y1());
				buf.writeDouble(carriage.z1());
				buf.writeDouble(carriage.x2());
				buf.writeDouble(carriage.y2());
				buf.writeDouble(carriage.z2());
				buf.writeVarInt(carriage.bogeySpacing());
			}
		}
	}

	public static List<TrainSnapshot> read(FriendlyByteBuf buf) {
		int trainCount = buf.readVarInt();
		List<TrainSnapshot> trains = new ArrayList<>(trainCount);

		for (int i = 0; i < trainCount; i++) {
			UUID id = buf.readUUID();
			String name = buf.readUtf(256);
			int colorIndex = buf.readByte();
			TrainState state = TrainState.values()[buf.readByte()];
			String stationName = buf.readUtf(256);
			int stationDistance = buf.readVarInt();
			String ownerName = buf.readUtf(64);
			UUID waitingFor = buf.readBoolean() ? buf.readUUID() : null;
			boolean backwards = buf.readBoolean();

			int carriageCount = buf.readVarInt();
			List<CarriageSnapshot> carriages = new ArrayList<>(carriageCount);
			for (int j = 0; j < carriageCount; j++) {
				ResourceLocation dimension = buf.readResourceLocation();
				double x1 = buf.readDouble();
				double y1 = buf.readDouble();
				double z1 = buf.readDouble();
				double x2 = buf.readDouble();
				double y2 = buf.readDouble();
				double z2 = buf.readDouble();
				int spacing = buf.readVarInt();
				carriages.add(new CarriageSnapshot(dimension, x1, y1, z1, x2, y2, z2, spacing));
			}

			trains.add(new TrainSnapshot(id, name, colorIndex, state, stationName, stationDistance, ownerName,
				waitingFor, backwards, carriages));
		}

		return trains;
	}
}
