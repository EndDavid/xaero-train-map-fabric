package net.foxy.xaerotrainmap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;
import net.foxy.xaerotrainmap.server.TrainMapServer;

public class XaeroTrainMap implements ModInitializer {

	public static final String MODID = "xaerotrainmap";
	public static final Logger LOGGER = LoggerFactory.getLogger("Xaero Train Map");

	@Override
	public void onInitialize() {
		TrainMapServer.register();
		LOGGER.info("Xaero Train Map initialised");
	}
}
