package justfatlard.redstone_photography.gametest;

import justfatlard.pandorical.gametest.LootFinds;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Prints;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A librarian gives a hero of the village a photograph now and then, one of a few that share their maps, and what the game gives as often as ever. */
public final class LibrarianGivesPhotograph implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(s -> wrong(s.overworld(), world.getConnection().getServerPlayer().blockPosition()));
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[redstone-photography test] PASSED LibrarianGivesPhotograph");
	}

	private static String wrong(ServerLevel level, BlockPos at) {
		String wrong = LootFinds.wrong(level, at, BuiltInLootTables.LIBRARIAN_GIFT, Map.of("1 redstone-photography:photograph", 0.1), 4_000);
		if (!wrong.isEmpty()) return wrong;
		Set<UUID> photos = new HashSet<>();
		Set<Integer> maps = new HashSet<>();
		for (ItemStack given : LootFinds.rolls(level, at, BuiltInLootTables.LIBRARIAN_GIFT, 1_000)) {
			if (!given.is(Main.PHOTOGRAPH)) continue;
			Prints.Print print = Prints.read(given);
			if (print == null) return "a librarian's photograph cannot be hung: " + given;
			for (int map : print.maps()) {
				MapItemSavedData printed = level.getMapData(new MapId(map));
				if (printed == null) return "a librarian's photograph has no picture on map " + map;
				Set<Byte> colours = new HashSet<>();
				for (byte colour : printed.colors) colours.add(colour);
				if (colours.size() < 5) return "a librarian's photograph is blank on map " + map;
				maps.add(map);
			}
			photos.add(print.photo());
		}
		if (photos.size() < 6) return "a librarian gave only " + photos.size() + " different photographs";
		return maps.size() == photos.size() * 4 ? "" : photos.size() + " photographs took " + maps.size() + " maps";
	}
}
