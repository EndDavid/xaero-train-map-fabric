package net.foxy.xaerotrainmap.client;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.foxy.xaerotrainmap.TrainMapData.TrainSnapshot;
import net.foxy.xaerotrainmap.XaeroTrainMap;
import net.foxy.xaerotrainmap.network.TrainMapNetworking;

public class XaeroTrainMapClient implements ClientModInitializer {

	private static boolean loggedFirstPacket;

	@Override
	public void onInitializeClient() {
		TrainMapConfig.load();

		ClientPlayNetworking.registerGlobalReceiver(TrainMapNetworking.TRAIN_DATA,
			(client, handler, buffer, responseSender) -> {
				List<TrainSnapshot> snapshots = TrainMapNetworking.read(buffer);
				if (!loggedFirstPacket) {
					loggedFirstPacket = true;
					XaeroTrainMap.LOGGER.info("Received first train map packet: {} trains", snapshots.size());
				}
				client.execute(() -> TrainMapSync.accept(snapshots));
			});

		// Without Xaero's World Map there is no map screen to draw on. Skip the
		// tick hook entirely so Xaero classes are never resolved.
		if (FabricLoader.getInstance().isModLoaded("xaeroworldmap"))
			ClientTickEvents.END_CLIENT_TICK.register(client -> TrainMapSync.tick());
	}
}
