package justfatlard.redstone_photography.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import com.google.gson.JsonParser;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.redstone_photography.Albums;
import justfatlard.redstone_photography.Film;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Photos;
import justfatlard.redstone_photography.Prints;
import justfatlard.redstone_photography.Proof;
import justfatlard.redstone_photography.Subject;
import justfatlard.redstone_photography.Subjects;
import justfatlard.redstone_photography.integration.PhotoRequests;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * A librarian asks for a photograph of what is in this game and nothing else, is content only with
 * the player's own, hands it back, and never asks for the same again; the request outlives a stop.
 * The album shows what was photographed, and pictures from before any of this still work.
 */
public final class LibrarianAsks implements FabricClientGameTest {
	private static final Identifier PIG = Identifier.parse("photo-subject-test:pig");
	private static final Identifier FOX = Identifier.parse("redstone-photography:fox");
	private static final int[] MAPS = {900, 901, 902, 903};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamerule spawn_mobs false");
			world.getServer().runCommand("gamemode survival @a");
			world.getServer().runOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				subjects(server);
				before(player);
				asks(player);
				outlives(player);
				album(player);
			});

			for (String shown : new String[] {"album", "album-page"}) {
				if (shown.equals("album-page")) world.getServer().runOnServer(server -> press(world.getConnection().getServerPlayer(), "tile:" + FOX));
				context.waitTicks(10);
				context.takeScreenshot(TestScreenshotOptions.of(shown).disableCounterPrefix());
			}
			world.getServer().runOnServer(server -> {
				press(world.getConnection().getServerPlayer(), "back");
				press(world.getConnection().getServerPlayer(), "next");
			});
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("album-next").disableCounterPrefix());
		}
		System.out.println("[redstone-photography test] PASSED LibrarianAsks");
	}

	/** Another mod's file is a subject here; one whose creature is missing, or written for a later version, is not. */
	static void subjects(MinecraftServer server) {
		List<Identifier> all = Subjects.all().stream().map(Subject::id).toList();
		check(all.contains(PIG), "a subject from another mod's file is not one: " + all);
		check(all.contains(FOX) && all.contains(Identifier.parse("redstone-photography:elder_guardian")), "the mod's own subjects are missing: " + all);
		check(!all.contains(Identifier.parse("redstone-photography:shark")), "a shark is a subject with no mod that has sharks");
		check(!all.contains(Identifier.parse("photo-subject-test:absent")), "a creature of an absent mod is a subject");
		check(!all.contains(Identifier.parse("photo-subject-test:later")), "a file with a word this version does not know was used without it");

		int read = 0;
		for (var file : server.getResourceManager().listResources("photo_subject", id -> id.getNamespace().equals(Main.MOD_ID)).entrySet()) {
			try (var reader = file.getValue().openAsReader()) {
				Subject subject = Subject.read(file.getKey(), JsonParser.parseReader(reader).getAsJsonObject());
				check(!subject.ask().isEmpty() && !subject.thanks().isEmpty() && !subject.hint().isEmpty(), file.getKey() + " leaves its words out");
				read++;
			} catch (IOException e) {
				throw new AssertionError("could not read " + file.getKey(), e);
			}
		}
		check(read == 10, "the mod ships " + read + " readable subjects, not ten");
	}

	/** Film, photographs and records exactly as saved before pictures said what was in them. */
	static void before(ServerPlayer player) {
		UUID photo = UUID.randomUUID();
		CompoundTag saved = new CompoundTag();
		saved.putString("photo", photo.toString());
		saved.putString("by", "Somebody");
		ItemStack film = new ItemStack(Main.EXPOSED_FILM);
		tag(film, saved);
		check(new Film.Exposure(photo, "Somebody", Proof.NONE).equals(Film.read(film)), "old film reads as " + Film.read(film));

		saved.putIntArray("maps", MAPS);
		ItemStack photograph = new ItemStack(Main.PHOTOGRAPH);
		tag(photograph, saved);
		Prints.Print print = Prints.read(photograph);
		check(print != null && print.photo().equals(photo) && print.proof().equals(Proof.NONE), "an old photograph reads as " + print);

		try {
			var file = Photos.file(player.level().getServer(), photo).resolveSibling(photo + ".json");
			Files.createDirectories(file.getParent());
			Files.writeString(file, "{\"photo\":\"" + photo + "\",\"dimension\":\"minecraft:overworld\",\"x\":1,\"y\":2,\"z\":3,\"yaw\":4.0,\"by\":\"Somebody\",\"taken\":5}");
			check(Photos.shots(player.level().getServer()).stream().anyMatch(shot -> shot.photo().equals(photo) && shot.x() == 1 && shot.taken() == 5),
				"an old record of a photo is not listed any more");
			Files.delete(file);
		} catch (IOException e) {
			throw new AssertionError("could not write an old record", e);
		}
	}

	static void asks(ServerPlayer player) {
		ServerLevel level = player.level();
		UUID me = player.getUUID();
		Albums albums = Albums.get(level.getServer());
		empty(player);
		player.getInventory().add(new ItemStack(Main.CAMERA));
		Villager librarian = librarian(player);

		Set<String> asked = new TreeSet<>();
		for (int seed = 0; seed < 400; seed++) asked.add(PhotoRequests.ask(librarian, "Lin", 100, new Random(seed), me).getObjective());
		check(asked.size() == 7, "a librarian who trusts the player asks for " + asked);
		check(asked.stream().anyMatch(objective -> shows(objective, "Pig")), "another mod's subject is never asked for: " + asked);
		for (int seed = 0; seed < 400; seed++) {
			String objective = PhotoRequests.ask(librarian, "Lin", 0, new Random(seed), me).getObjective();
			check(!shows(objective, "Elder Guardian"), "a stranger was asked to photograph an elder guardian");
		}

		VillagerQuest quest = askFor(player, librarian, "Fox");
		check(ActiveQuestManager.acceptQuest(player, quest, null), "the request was not taken on");
		for (int seed = 0; seed < 400; seed++) {
			check(!shows(PhotoRequests.ask(librarian, "Lin", 100, new Random(seed), me).getObjective(), "Fox"), "a fox was asked for while one is still waited for");
		}
		check(!quest.checkCompletion(player), "nothing to show, and it counted");
		player.getInventory().add(print(player, new Proof(UUID.randomUUID(), List.of(FOX))));
		check(!quest.checkCompletion(player), "somebody else's fox counted");
		player.getInventory().add(print(player, new Proof(me, List.of(PIG))));
		check(!quest.checkCompletion(player), "a picture of a pig counted as a fox");
		player.getInventory().add(print(player, Proof.NONE));
		check(!quest.checkCompletion(player), "a photograph from before counted");
		player.getInventory().add(print(player, new Proof(me, List.of(FOX))));
		check(quest.checkCompletion(player), "the player's own fox did not count");

		int prints = player.getInventory().countItem(Main.PHOTOGRAPH);
		ActiveQuestManager.completeQuest(player, quest, null, 0);
		check(player.getInventory().countItem(Main.PHOTOGRAPH) == prints, "the librarian kept the photograph");
		check(player.getInventory().countItem(Main.FILM) == 2, "the librarian gave " + player.getInventory().countItem(Main.FILM) + " film");

		// The same photograph again: from the same request, and from one put back
		quest.onComplete(player);
		check(player.getInventory().countItem(Main.FILM) == 2, "the same photograph was paid for twice");
		PhotoRequests.resume(level.getServer(), player);
		check(ActiveQuestManager.getActiveQuests(player).stream().noneMatch(left -> left != quest && shows(left.getObjective(), "Fox")),
			"a request already met was put back");
		for (int seed = 0; seed < 400; seed++) {
			check(!shows(PhotoRequests.ask(librarian, "Lin", 100, new Random(seed), me).getObjective(), "Fox"), "a fox was asked for a second time");
		}
		check(albums.requests(me).isEmpty(), "the album still holds " + albums.requests(me));
		librarian.discard();
	}

	/** Kept over a stop, dropped with its villager or when it has waited too long. */
	static void outlives(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		UUID me = player.getUUID();
		Albums albums = Albums.get(server);
		empty(player);
		player.getInventory().add(new ItemStack(Main.CAMERA));
		Villager librarian = librarian(player);
		check(ActiveQuestManager.acceptQuest(player, askFor(player, librarian, "Goat"), null), "the goat was not taken on");
		ActiveQuestManager.saveInterruptedQuests(server);
		check(ActiveQuestManager.getActiveQuests(player).isEmpty(), "the stop left the slate as it was");
		PhotoRequests.resume(server, player);
		PhotoRequests.resume(server, player);
		check(ActiveQuestManager.getActiveQuests(player).size() == 1, "after a stop the slate holds " + ActiveQuestManager.getActiveQuests(player).size());

		librarian.kill(player.level());
		check(albums.requests(me).isEmpty(), "a dead librarian's request is still kept");
		empty(player);

		albums.ask(me, new Albums.Request(FOX, UUID.randomUUID(), "Lin", "A fox.", System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000));
		PhotoRequests.resume(server, player);
		check(ActiveQuestManager.getActiveQuests(player).isEmpty() && albums.requests(me).isEmpty(), "a request eight days old was put back");
	}

	/** A photograph clicked onto the album goes on its page and stays on the cursor; then the album is opened. */
	static void album(ServerPlayer player) {
		empty(player);
		UUID me = player.getUUID();
		Albums albums = Albums.get(player.level().getServer());
		ItemStack album = new ItemStack(Main.ALBUM);
		player.getInventory().setItem(0, album);

		click(player, album, print(player, new Proof(UUID.randomUUID(), List.of(FOX))));
		check(!albums.hasFilled(me, FOX), "somebody else's photograph went into the album");
		ItemStack mine = print(player, new Proof(me, List.of(FOX, PIG)));
		click(player, album, mine);
		check(albums.hasFilled(me, FOX) && albums.hasFilled(me, PIG), "the player's own photograph did not fill its pages");
		check(!mine.isEmpty(), "the album kept the photograph");
		ItemStack better = print(player, new Proof(me, List.of(FOX)));
		click(player, album, better);
		check(albums.page(me, FOX).photo().equals(Prints.read(better).photo()), "a second photograph did not replace the first");
		check(albums.page(me, PIG).photo().equals(Prints.read(mine).photo()), "replacing the fox changed the pig");

		Identifier goat = Identifier.parse("redstone-photography:goat");
		albums.taken(UUID.randomUUID(), new Proof(me, List.of(goat, PIG)));
		check(albums.page(me, goat) != null && !albums.hasFilled(me, goat), "a goat on film has the page " + albums.page(me, goat));
		check(albums.hasFilled(me, PIG), "a new picture of a pig emptied its page");

		album.use(player.level(), player, InteractionHand.MAIN_HAND);
		check(PandoricalApi.screensImpl().openScreenId(me) != null, "using the album opened nothing");
	}

	// --- Helpers ---

	private static void click(ServerPlayer player, ItemStack album, ItemStack held) {
		check(album.overrideOtherStackedOnMe(held, player.inventoryMenu.getSlot(36), ClickAction.PRIMARY, player, null),
			"a photograph clicked onto the album was swapped with it");
	}

	private static void press(ServerPlayer player, String button) {
		var screens = PandoricalApi.screensImpl();
		screens.handleAction(player, new justfatlard.pandorical.protocol.ScreenActionC2S(
			screens.openScreenId(player.getUUID()), button, "click", java.util.Map.of()));
	}

	/** The objective names what is to be in the picture, and may go on to say where to find it. */
	private static boolean shows(String objective, String name) {
		return objective.endsWith(": " + name) || objective.contains(": " + name + ". ");
	}

	private static VillagerQuest askFor(ServerPlayer player, Villager librarian, String name) {
		for (int seed = 0; seed < 1000; seed++) {
			VillagerQuest quest = PhotoRequests.ask(librarian, "Lin", 100, new Random(seed), player.getUUID());
			if (quest != null && shows(quest.getObjective(), name)) return quest;
		}
		throw new AssertionError("a " + name + " is never asked for");
	}

	private static Villager librarian(ServerPlayer player) {
		return (Villager) InThePicture.put(player.level(), EntityTypes.VILLAGER, player.blockPosition().north(2));
	}

	/** A photograph printed on bands of colour. */
	private static ItemStack print(ServerPlayer player, Proof proof) {
		MapColor[] bands = {MapColor.COLOR_LIGHT_BLUE, MapColor.SNOW, MapColor.GRASS, MapColor.DIRT};
		for (int tile = 0; tile < MAPS.length; tile++) {
			MapItemSavedData data = MapItemSavedData.createForClient((byte) 0, true, player.level().dimension());
			for (int y = 0; y < 128; y++) {
				for (int x = 0; x < 128; x++) data.setColor(x, y, bands[tile / 2 * 2 + y / 64].getPackedId(MapColor.Brightness.HIGH));
			}
			player.level().setMapData(new MapId(MAPS[tile]), data);
		}
		return Prints.photograph(player.level(), new Prints.Print(UUID.randomUUID(), player.getName().getString(), proof, MAPS));
	}

	private static void tag(ItemStack stack, CompoundTag saved) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> root.put(Main.MOD_ID, saved.copy()));
	}

	private static void empty(ServerPlayer player) {
		player.getInventory().clearContent();
		for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
