# Xaero Train Map — Fabric 1.18.2 port

Port of [xaero-train-map](https://github.com/1foxy2/xaero-train-map) (originally NeoForge 1.21.1 + Create 6)
to **Fabric 1.18.2** with **Create 0.5.1**.

The mod draws Create's railway network, stations and moving trains on top of
Xaero's World Map, with the same toggle widget in the top-left corner of the map.

## Requirements

| Mod | Version |
| --- | --- |
| Minecraft | 1.18.2 |
| Fabric Loader | 0.14.19+ (built against 0.18.4) |
| Fabric API | 0.67.0+1.18.2 (built against 0.77.0+1.18.2) |
| Create (Fabric) | 0.5.1 (tested with `0.5.1-c-build.1159+mc1.18.2`) |
| Xaero's World Map | 1.40.2 for 1.18.2 (client only; optional on servers) |
| Java | 17 |

Create 0.5.1 for Fabric additionally needs its own dependencies
(Porting Lib, Registrate, ForgeTags, Forge Config API Port, Milk, …), exactly as
a normal Create 0.5.1 installation does.

## Why this is not a one-to-one source port

Create 6 (1.20.1/1.21.1) has a built-in `com.simibubi.create.compat.trainmap`
package that the original mod hooks into. **Create 0.5.1 has no train-map API at
all**, and it does not synchronise train positions to clients — only train
metadata is sent on login. Therefore this port:

* reimplements Create 6's train-map renderer (`TrainMapManager`,
  `TrainMapRenderer`) against the 1.18.2 rendering API
  (`PoseStack` + `Tesselator` instead of `GuiGraphics`);
* samples train positions on the **server** from
  `Create.RAILWAYS.trains` / `TravellingPoint`s and pushes them to clients that
  have the world map open (`xaerotrainmap:request_trains` →
  `xaerotrainmap:train_data`);
* uses its own client config (`config/xaerotrainmap-client.json`) in place of
  Create's `showTrainMapOverlay` / `trainMapColorTheme` options;
* drops the original `StationScreenMixin`: it only toggled Create 6's
  "map colour" picker in the station screen, a feature that does not exist in
  0.5.1.

Track geometry is still read from Create's client-side synced railway graphs, so
the map also works on a server without this mod installed (only train markers
need the server-side half). Conversely, on a dedicated server the mod works
without Xaero's World Map being installed; `xaeroworldmap` is only a
`suggests`-level dependency and all Xaero classes are isolated so they are never
resolved on a server or on a client without the map mod.

## Status

* `./gradlew build` produces the remapped mod jar.
* The jar was loaded and initialised on a real Fabric 1.18.2 dedicated server
  (loader 0.14.25, Fabric API 0.77.0, Create `0.5.1-c-build.1159`) both with and
  without Xaero's World Map present.
* In game, the toggle widget and station markers were confirmed to render at the
  correct map positions. The first in-game test also exposed a bug in
  `TrainMapRenderer#finishDrawing` that deleted every section drawn by the
  current redraw (stations were unaffected because they are drawn directly from
  the graph). Fixed in 1.0.1.
* Train markers use a server snapshot; debug log lines report how many trains
  are sent/received. The first snapshot build used a read-only
  `PacketByteBufs.empty()` buffer and threw on every write
  (`IndexOutOfBoundsException`); 1.0.2 uses `PacketByteBufs.create()`.
* The test world's `create_tracks.dat` contains several assembled trains, so the
  remaining train-map check is purely whether they arrive/render.

## Known differences

* Curved track is rasterised by sampling `BezierConnection#getPosition`; Create 6
  uses a per-segment `rasterise()` helper that does not exist in 0.5.1.
* Train map colours are derived from the train UUID instead of Create 6's
  `Train#mapColorIndex`, because 0.5.1 has no such field.
* Waiting-at-signal state is derived from `Navigation#waitingForSignal`; the
  richer Create 6 signal states (chain signal, redstone) are not available.

## Building

```bash
./gradlew build
```

The jar is written to `build/libs/xaerotrainmap-1.0.2+1.18.2.jar`.

`libs/` contains the two local API jars used for compilation:

* `create-fabric-0.5.1-c-build.1159+mc1.18.2.jar`
* `XaerosWorldMap_1.40.2_Fabric_1.18.2.jar` (plus the XaeroLib it bundles)

`libs/dev/` holds Create's jar-in-jar dependencies, extracted only so that Loom
can declare them for development runs. They are not part of the mod jar.

> Development runs (`runClient`/`runServer`) currently fail while Loom remaps the
> local Create jar: `VirtualFluid` overrides a method from Registrate and Loom
> remaps that jar in isolation, leaving one intermediary method name behind. Use
> a normal 1.18.2 instance with the built jar, the Create 0.5.1 release and
> Xaero's World Map to test in game.

## Configuration

`config/xaerotrainmap-client.json`:

```json
{
  "showTrainMapOverlay": true,
  "trainMapColorTheme": "PURPLE"
}
```

`trainMapColorTheme` accepts `PURPLE`, `GREY` or `WHITE`, matching Create 6's
train-map colour themes. The toggle widget on the map flips
`showTrainMapOverlay`.

## Credits / licence

* Original mod: 1Foxy2, MIT.
* Train-map rendering and sprite assets: Create (MIT).
* Xaero's World Map integration targets Xaero's World Map 1.40.2 for 1.18.2.

This port is MIT licensed; see `LICENSE`.
