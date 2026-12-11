package justfatlard.redstone_photography;

import justfatlard.pandorical.api.MapMarker;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where photos were taken, on every map that reads Pandorical's markers: the minimap among them. Photos
 * taken from one block, as a camera block's are, share one mark. The places are read from their files
 * once, off the server thread, when the world opens, and each new photo is added as it is kept, so the
 * map never reads a file on the tick.
 */
public final class PhotoMarkers {
	public static final String KIND = Main.MOD_ID + ":photo";

	private static final Map<UUID, Photos.Shot> SHOTS = new ConcurrentHashMap<>();
	/** Changed at every stop, so a reading still going from the last world is not taken into the next. */
	private static volatile Object world = new Object();

	private PhotoMarkers() {}

	static void register() {
		PandoricalApi.maps().markers(new MapMarker.Kind(KIND, "Photos", 0xFFF2F2F2, null), PhotoMarkers::spots);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			Object reading = world;
			CompletableFuture.supplyAsync(() -> Photos.shots(server), Util.ioPool()).thenAccept(shots -> {
				if (reading != world) return;
				for (Photos.Shot shot : shots) SHOTS.putIfAbsent(shot.photo(), shot);
				PandoricalApi.maps().markersChanged(KIND);
			});
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			world = new Object();
			SHOTS.clear();
		});
	}

	/** A photo just kept: marked from the next time the map asks. */
	public static void taken(Photos.Shot shot) {
		SHOTS.put(shot.photo(), shot);
	}

	private record Spot(String dimension, int x, int z) {}

	private static List<MapMarker> spots(MinecraftServer server) {
		Map<Spot, List<Photos.Shot>> spots = new LinkedHashMap<>();
		for (Photos.Shot shot : SHOTS.values()) {
			if (shot.dimension() == null) continue;
			spots.computeIfAbsent(new Spot(shot.dimension(), shot.x(), shot.z()), spot -> new ArrayList<>()).add(shot);
		}
		List<MapMarker> out = new ArrayList<>(spots.size());
		spots.forEach((spot, shots) -> {
			Identifier dimension = Identifier.tryParse(spot.dimension());
			if (dimension == null) return;
			ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimension);
			String by = shots.size() == 1 ? shots.get(0).by() : null;
			String label = shots.size() > 1 ? shots.size() + " photos" : by != null ? "Photo by " + by : "Photo";
			out.add(MapMarker.at(KIND, spot.dimension() + "/" + spot.x() + "/" + spot.z(), key, spot.x(), spot.z(), label));
		});
		return out;
	}
}
