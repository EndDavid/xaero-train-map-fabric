package net.foxy.xaerotrainmap.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import xaero.map.gui.GuiMap;

/**
 * Kept in its own class so that the rest of the mod can run (on a server, or on
 * a client without Xaero's World Map) without resolving Xaero classes.
 */
public final class XaeroIntegration {

	private XaeroIntegration() {
	}

	public static boolean isWorldMapOpen(Minecraft minecraft) {
		return minecraft.screen instanceof GuiMap;
	}

	public static boolean isWorldMap(Screen screen) {
		return screen instanceof GuiMap;
	}
}
