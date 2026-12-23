package justfatlard.redstone_photography;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every player's album, kept with the world and not in the item, so a lost album loses nothing.
 * Only a player's own photographs go in theirs.
 */
public final class Albums extends SavedData {
	/** @param maps the print's maps, or empty while the picture is still on film */
	public record Page(UUID photo, List<Integer> maps) {
		static final Codec<Page> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.STRING_CODEC.fieldOf("photo").forGetter(Page::photo),
			Codec.INT.listOf().optionalFieldOf("maps", List.of()).forGetter(Page::maps)
		).apply(instance, Page::new));

		public boolean isFilled() {
			return !maps.isEmpty();
		}
	}

	/**
	 * A photograph a villager is waiting to be shown.
	 *
	 * @param promised when the player said they would, in epoch milliseconds
	 */
	public record Request(Identifier subject, UUID villager, String villagerName, String words, long promised) {
		static final Codec<Request> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("subject").forGetter(Request::subject),
			UUIDUtil.STRING_CODEC.fieldOf("villager").forGetter(Request::villager),
			Codec.STRING.fieldOf("villager_name").forGetter(Request::villagerName),
			Codec.STRING.fieldOf("words").forGetter(Request::words),
			Codec.LONG.fieldOf("promised").forGetter(Request::promised)
		).apply(instance, Request::new));
	}

	/**
	 * @param requests what has been asked of the player and not shown yet, by subject
	 * @param shown    the photo that answered each request already met, by subject
	 */
	private record Album(Map<Identifier, Page> pages, Map<Identifier, Request> requests, Map<Identifier, UUID> shown) {
		static final Codec<Album> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Identifier.CODEC, Page.CODEC).optionalFieldOf("pages", Map.of()).forGetter(Album::pages),
			Codec.unboundedMap(Identifier.CODEC, Request.CODEC).optionalFieldOf("requests", Map.of()).forGetter(Album::requests),
			Codec.unboundedMap(Identifier.CODEC, UUIDUtil.STRING_CODEC).optionalFieldOf("shown", Map.of()).forGetter(Album::shown)
		).apply(instance, Album::new));

		Album {
			pages = new HashMap<>(pages);
			requests = new LinkedHashMap<>(requests);
			shown = new HashMap<>(shown);
		}

		Album() {
			this(Map.of(), Map.of(), Map.of());
		}
	}

	private static final Codec<Albums> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Album.CODEC).xmap(Albums::new, albums -> albums.byPlayer);
	private static final SavedDataType<Albums> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(Main.MOD_ID, "albums"), Albums::new, CODEC, DataFixTypes.LEVEL);

	private final Map<UUID, Album> byPlayer;

	private Albums() {
		this(Map.of());
	}

	private Albums(Map<UUID, Album> saved) {
		byPlayer = new HashMap<>(saved);
	}

	public static Albums get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	private static final Album NONE = new Album();

	private Album of(UUID player) {
		return byPlayer.getOrDefault(player, NONE);
	}

	private Album change(UUID player) {
		setDirty();
		return byPlayer.computeIfAbsent(player, id -> new Album());
	}

	// --- Pages ---

	public @Nullable Page page(UUID player, Identifier subject) {
		return of(player).pages().get(subject);
	}

	public boolean hasFilled(UUID player, Identifier subject) {
		Page page = page(player, subject);
		return page != null && page.isFilled();
	}

	/** Whether the player has anything in theirs, on film or printed. */
	public boolean isStarted(UUID player) {
		return !of(player).pages().isEmpty();
	}

	public void taken(UUID photo, Proof proof) {
		if (proof.taker() == null) return;
		for (Identifier subject : proof.subjects()) {
			if (!hasFilled(proof.taker(), subject)) change(proof.taker()).pages().put(subject, new Page(photo, List.of()));
		}
	}

	/** A photograph came out of the cauldron: it fills its taker's empty pages, whoever developed it. */
	void developed(Prints.Print print) {
		UUID taker = print.proof().taker();
		if (taker == null) return;
		for (Identifier subject : print.proof().subjects()) {
			if (!hasFilled(taker, subject)) change(taker).pages().put(subject, page(print));
		}
	}

	/** The player's own choice of photograph for its pages. False when it is not theirs or shows nothing an album has a page for. */
	boolean put(UUID player, Prints.Print print) {
		if (!player.equals(print.proof().taker())) return false;
		boolean any = false;
		for (Identifier subject : print.proof().subjects()) {
			if (Subjects.get(subject) == null) continue;
			change(player).pages().put(subject, page(print));
			any = true;
		}
		return any;
	}

	private static Page page(Prints.Print print) {
		return new Page(print.photo(), java.util.Arrays.stream(print.maps()).boxed().toList());
	}

	/** Whether a picture of this is still worth something to the player: a page to fill, or somebody waiting. */
	boolean wants(UUID player, Identifier subject) {
		return !hasFilled(player, subject) || of(player).requests().containsKey(subject);
	}

	// --- Requests ---

	public List<Request> requests(UUID player) {
		return List.copyOf(of(player).requests().values());
	}

	/** Whether this has been asked of the player, whether or not they have shown it yet. */
	public boolean hasBeenAsked(UUID player, Identifier subject) {
		return of(player).requests().containsKey(subject) || of(player).shown().containsKey(subject);
	}

	public void ask(UUID player, Request request) {
		change(player).requests().put(request.subject(), request);
	}

	public void withdraw(UUID player, Identifier subject) {
		if (of(player).requests().containsKey(subject)) change(player).requests().remove(subject);
	}

	/** Met by this photo, for good. False when nobody is waiting for it any longer, so it is never met twice. */
	public boolean meet(UUID player, Identifier subject, UUID photo) {
		if (!of(player).requests().containsKey(subject)) return false;
		Album album = change(player);
		album.requests().remove(subject);
		return album.shown().putIfAbsent(subject, photo) == null;
	}

	/** Nobody is left to be shown what this villager asked for. */
	public void forgetVillager(UUID villager) {
		for (Album album : byPlayer.values()) {
			if (album.requests().values().removeIf(request -> request.villager().equals(villager))) setDirty();
		}
	}
}
