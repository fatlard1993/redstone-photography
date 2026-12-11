package justfatlard.redstone_photography.gametest;

import justfatlard.pandorical.api.MapMarker;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.redstone_photography.PhotoMarkers;
import justfatlard.redstone_photography.Photos;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/** Each place a photo was taken is a marker on every map, and photos from one block share one. */
public final class PhotosOnMaps implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "redstone-photography", session -> {
			AtomicReference<String> complaint = new AtomicReference<>();
			session.onServer(server -> {
				long now = System.currentTimeMillis();
				PhotoMarkers.taken(new Photos.Shot(UUID.randomUUID(), "minecraft:overworld", 300, 70, -40, 0F, "Ada", now));
				PhotoMarkers.taken(new Photos.Shot(UUID.randomUUID(), "minecraft:overworld", 300, 70, -40, 90F, "Ada", now));
				PhotoMarkers.taken(new Photos.Shot(UUID.randomUUID(), "minecraft:the_nether", 5, 60, 7, 0F, "Bo", now));
				PandoricalApi.maps().markersChanged(PhotoMarkers.KIND);
				List<MapMarker> marks = PandoricalApi.maps().markersForEveryone(server).stream()
					.filter(m -> m.kind().equals(PhotoMarkers.KIND)).toList();
				if (marks.stream().noneMatch(m -> m.x() == 300 && m.z() == -40 && "2 photos".equals(m.label())))
					complaint.set("two photos from one block should be one marker for both: " + marks);
				else if (marks.stream().noneMatch(m -> m.x() == 5 && m.z() == 7 && "Photo by Bo".equals(m.label())))
					complaint.set("a photo in the nether should be marked there, by who took it: " + marks);
			});
			if (complaint.get() != null) throw new AssertionError(complaint.get());
		});
	}
}
