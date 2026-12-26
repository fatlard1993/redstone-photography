package justfatlard.redstone_photography.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import justfatlard.redstone_photography.Albums;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Prints;
import justfatlard.redstone_photography.Subject;
import justfatlard.redstone_photography.Subjects;
import justfatlard.village_quests.api.QuestRegistry;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.util.VillagerVoice;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A librarian asking for a photograph of something out in the world, and content to be shown it.
 *
 * <p>Village Quests forgets its quests at a stop, and these can take a journey of days, so the
 * album keeps them and they are put back as their player joins.
 *
 * <p>This class must only be touched behind a mod-loaded check: it refers to Village Quests types.
 */
public final class PhotoRequests {
	private PhotoRequests() {}

	private static final int STANDING = 8;
	private static final int FILM = 2;
	private static final long PATIENCE_MS = 7L * 24 * 60 * 60 * 1000;
	/** How often somebody with no camera and nothing in their album is asked anyway: it is how they hear of it. */
	private static final float WITHOUT_A_CAMERA = 0.25F;

	public static void register() {
		QuestRegistry.registerProfessionQuestFor(DarkroomLessons.PROFESSION, PhotoRequests::ask);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> resume(server, handler.player));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Villager villager && villager.level().getServer() instanceof MinecraftServer server) {
				Albums.get(server).forgetVillager(villager.getUUID());
			}
		});
	}

	/** Something the player has not been asked for before, or null. */
	public static VillagerQuest ask(Villager villager, String name, int standing, Random random, UUID playerId) {
		MinecraftServer server = villager.level().getServer();
		ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(playerId);
		if (player == null) return null;
		Albums albums = Albums.get(server);
		if (player.getInventory().countItem(Main.CAMERA) == 0 && !albums.isStarted(playerId) && random.nextFloat() >= WITHOUT_A_CAMERA) return null;

		List<Subject> open = new ArrayList<>(Subjects.all());
		open.removeIf(subject -> subject.ask().isEmpty() || standing < subject.standing() || albums.hasBeenAsked(playerId, subject.id()));
		if (open.isEmpty()) return null;
		Subject subject = open.get(random.nextInt(open.size()));
		String words = subject.ask().get(random.nextInt(subject.ask().size()));
		return new Asked(albums, playerId, new Albums.Request(subject.id(), villager.getUUID(), name, words, System.currentTimeMillis()));
	}

	/** What the player still owes, back on their slate, less what has waited too long or lost its subject's mod. */
	public static void resume(MinecraftServer server, ServerPlayer player) {
		Albums albums = Albums.get(server);
		for (Albums.Request request : albums.requests(player.getUUID())) {
			if (System.currentTimeMillis() - request.promised() >= PATIENCE_MS) {
				albums.withdraw(player.getUUID(), request.subject());
			} else if (Subjects.get(request.subject()) != null) {
				Asked quest = new Asked(albums, player.getUUID(), request);
				quest.setAcceptedAtMs(request.promised());
				QuestRegistry.resume(player, quest);
			}
		}
	}

	/** The player's own photograph of this, among what they carry; null if there is none. */
	private static Prints.Print carried(ServerPlayer player, Identifier subject) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			Prints.Print print = Prints.read(player.getInventory().getItem(slot));
			if (print != null && print.proof().shows(subject, player.getUUID())) return print;
		}
		return null;
	}

	private static final class Asked extends VillagerQuest {
		private final Albums albums;
		private final UUID playerId;
		private Albums.Request request;

		Asked(Albums albums, UUID playerId, Albums.Request request) {
			super(QuestType.FETCH, request.villagerName(), request.villager(), STANDING);
			this.albums = albums;
			this.playerId = playerId;
			this.request = request;
		}

		private String subjectName() {
			Subject subject = Subjects.get(request.subject());
			return subject == null ? request.subject().getPath() : subject.name().getString();
		}

		@Override
		public String getDescription() {
			return request.words();
		}

		@Override
		public String getObjective() {
			Subject subject = Subjects.get(request.subject());
			String where = subject == null || subject.hint().isEmpty() ? "" : ". " + subject.hint();
			return "Show " + requesterName + " a photograph you took of this: " + subjectName() + where;
		}

		@Override
		public boolean checkCompletion(ServerPlayer player) {
			return carried(player, request.subject()) != null;
		}

		@Override
		public Item getSubmissionItem() {
			return Main.PHOTOGRAPH;
		}

		@Override
		public String getProgressHint(ServerPlayer player) {
			Albums.Page page = albums.page(playerId, request.subject());
			if (page == null && player.getInventory().countItem(Main.CAMERA) == 0) {
				return "You'll need a camera! You can make one with two obsidian, two copper ingots, a stone button, an amethyst shard and some redstone.";
			}
			if (page == null) return "Haven't you taken it yet? There's no hurry!";
			if (!page.isFilled()) return "Have you got it on film? Now develop it in a cauldron of water, in a dark room with only redstone light.";
			return "I heard you took one! Please bring it here, so I can see it.";
		}

		@Override
		public void onAccept(ServerPlayer player) {
			request = new Albums.Request(request.subject(), villagerUuid, requesterName, request.words(), System.currentTimeMillis());
			albums.ask(playerId, request);
		}

		@Override
		public void setVillagerUuid(UUID villager) {
			super.setVillagerUuid(villager);
			request = new Albums.Request(request.subject(), villager, requesterName, request.words(), request.promised());
			if (albums.requests(playerId).stream().anyMatch(kept -> kept.subject().equals(request.subject()))) albums.ask(playerId, request);
		}

		@Override
		public void onDropped(ServerPlayer player) {
			albums.withdraw(playerId, request.subject());
		}

		@Override
		public void onComplete(ServerPlayer player) {
			Prints.Print print = carried(player, request.subject());
			if (print == null || !albums.meet(playerId, request.subject(), print.photo())) return;
			completed = true;
			Subject subject = Subjects.get(request.subject());
			String thanks = subject == null || subject.thanks().isEmpty() ? "That's a lovely picture! Thank you for showing me."
				: subject.thanks().get(player.getRandom().nextInt(subject.thanks().size()));
			VillagerVoice.queueBeats(player, villagerUuid, requesterName, List.of(thanks,
				"You can keep the picture. Here's some more film for your camera!"));
			player.getInventory().placeItemBackInInventory(new ItemStack(Main.FILM, FILM), Prediction.SERVER_ONLY);
		}

		@Override
		public long patienceMs() {
			return PATIENCE_MS;
		}

		@Override
		public boolean keptByItsMod() {
			return true;
		}

		@Override
		public boolean sendsThankYouLetter() {
			return false;
		}
	}
}
