package justfatlard.redstone_photography;

import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.PixelCanvas;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The album: six subjects to a leaf, each a small print or an empty mount, and one of them large
 * with what is known about it. A player whose client has no Pandorical is told the same in chat.
 */
public final class AlbumScreen {
	private AlbumScreen() {}

	public static final String TYPE = Main.MOD_ID + ":album";

	private static final int PAD = 8;
	private static final int TOP = 20;
	private static final int GAP = 4;
	private static final int BUTTON = 20;
	private static final int COLUMNS = 3;
	private static final int ROWS = 2;
	private static final int LEAF = COLUMNS * ROWS;
	private static final int TILE_W = 92;
	private static final int TILE_H = 70;
	private static final int SMALL = Photos.THUMBNAIL_SIDE;
	private static final int LARGE = 136;
	private static final int WIDTH = PAD * 2 + COLUMNS * TILE_W + (COLUMNS - 1) * GAP;
	private static final int FOOT = TOP + ROWS * (TILE_H + GAP);
	private static final int HEIGHT = FOOT + BUTTON + PAD;
	private static final int WORDS_X = PAD + LARGE + PAD;
	private static final int WORDS_W = WIDTH - WORDS_X - PAD;
	/** The game's own colours for words on a panel. */
	private static final String INK = "#FF404040";
	private static final String FAINT = "#FF707070";

	private static final int EMPTY = 0xFF8B8B8B;
	/** The darkroom's red. */
	private static final int ON_FILM = 0xFF6E1F1A;

	private static final String TILE = "tile:";

	/** @param subject the one shown large, or null for the leaf of six */
	private record Open(int leaf, Identifier subject) {}

	private static final Map<UUID, Open> OPEN = new HashMap<>();

	static void register() {
		PandoricalApi.screens().onActionFallback(TYPE, AlbumScreen::pressed);
	}

	static void forget() {
		OPEN.clear();
	}

	static void forget(UUID player) {
		OPEN.remove(player);
	}

	public static void open(ServerPlayer player) {
		if (PandoricalApi.isAvailable(player)) show(player, new Open(0, null));
		else tell(player);
	}

	private static void pressed(ServerPlayer player, Map<String, String> data) {
		String id = data.get(ScreenApi.FALLBACK_COMPONENT_ID_KEY);
		Open open = OPEN.get(player.getUUID());
		if (id == null || open == null) return;
		switch (id) {
			case "prev" -> show(player, new Open(open.leaf() - 1, null));
			case "next" -> show(player, new Open(open.leaf() + 1, null));
			case "back" -> show(player, new Open(open.leaf(), null));
			default -> {
				if (!id.startsWith(TILE)) return;
				Identifier subject = Identifier.tryParse(id.substring(TILE.length()));
				if (subject != null && Subjects.get(subject) != null) show(player, new Open(open.leaf(), subject));
			}
		}
	}

	private static void show(ServerPlayer player, Open asked) {
		List<Subject> subjects = Subjects.all();
		int leaves = Math.max(1, (subjects.size() + LEAF - 1) / LEAF);
		Open open = new Open(Math.clamp(asked.leaf(), 0, leaves - 1), asked.subject());
		OPEN.put(player.getUUID(), open);

		ScreenBuilder screen = new ScreenBuilder(TYPE).title("Photo Album").pauseGame(false).size(WIDTH, HEIGHT);
		screen.panel("album", 0, 0, WIDTH, HEIGHT, Map.of(ComponentType.PROP_BORDER, "beveled"));
		Subject subject = open.subject() == null ? null : Subjects.get(open.subject());
		if (subject != null) large(screen, player, subject);
		else leaf(screen, player, subjects, open.leaf(), leaves);
		PandoricalApi.screens().open(player, screen.build());
	}

	private static void leaf(ScreenBuilder screen, ServerPlayer player, List<Subject> subjects, int leaf, int leaves) {
		Albums albums = Albums.get(player.level().getServer());
		screen.component(text("title", PAD, 7, WIDTH - PAD * 2, Component.translatableWithFallback("redstone-photography.album.title",
			"%s's Photo Album", player.getName()), INK));
		screen.component(text("count", PAD, 7, WIDTH - PAD * 2, count(albums, player, subjects), FAINT).prop(ComponentType.PROP_ALIGN, "right"));

		for (int i = 0; i < LEAF && leaf * LEAF + i < subjects.size(); i++) {
			Subject subject = subjects.get(leaf * LEAF + i);
			int x = PAD + (i % COLUMNS) * (TILE_W + GAP);
			int y = TOP + (i / COLUMNS) * (TILE_H + GAP);
			screen.component(new ComponentBuilder(TILE + subject.id(), ComponentType.BUTTON).bounds(x, y, TILE_W, TILE_H)
				.prop(ComponentType.PROP_TOOLTIP, state(albums.page(player.getUUID(), subject.id())).getString()));
			picture(screen, player, "picture:" + i, albums.page(player.getUUID(), subject.id()), x + (TILE_W - SMALL) / 2, y + 4, SMALL);
			screen.component(text("name:" + i, x, y + TILE_H - 12, TILE_W, subject.name(), "#FFFFFFFF")
				.prop(ComponentType.PROP_ALIGN, "center").prop(ComponentType.PROP_SHADOW, true));
		}

		if (leaves == 1) return;
		screen.component(button("prev", PAD, FOOT, BUTTON, "<").prop(ComponentType.PROP_ENABLED, leaf > 0));
		screen.component(text("page", PAD, FOOT + 6, WIDTH - PAD * 2, Component.translatableWithFallback("redstone-photography.album.page",
			"%s of %s", leaf + 1, leaves), INK).prop(ComponentType.PROP_ALIGN, "center"));
		screen.component(button("next", WIDTH - PAD - BUTTON, FOOT, BUTTON, ">").prop(ComponentType.PROP_ENABLED, leaf + 1 < leaves));
	}

	private static void large(ScreenBuilder screen, ServerPlayer player, Subject subject) {
		Albums.Page page = Albums.get(player.level().getServer()).page(player.getUUID(), subject.id());
		picture(screen, player, "picture", page, PAD, TOP, LARGE);
		screen.component(text("title", PAD, 7, WIDTH - PAD * 2, subject.name(), INK));
		screen.component(text("state", WORDS_X, TOP, WORDS_W, state(page), INK).prop(ComponentType.PROP_WRAP_WIDTH, WORDS_W));
		screen.component(text("hint", WORDS_X, TOP + 28, WORDS_W, Component.literal(subject.hint()), FAINT).prop(ComponentType.PROP_WRAP_WIDTH, WORDS_W));
		int back = 60;
		screen.component(button("back", WIDTH - PAD - back, FOOT, back, Component.translatableWithFallback("redstone-photography.album.back", "Back").getString()));
	}

	/** The print, or an empty mount for it, {@code side} pixels square. */
	private static void picture(ScreenBuilder screen, ServerPlayer player, String id, Albums.Page page, int x, int y, int side) {
		Photos.Picture picture = page == null || !page.isFilled() ? null
			: Photos.small(player.level(), page.maps().stream().mapToInt(Integer::intValue).toArray(), side);
		if (picture == null) picture = Photos.plain(page == null ? EMPTY : ON_FILM, side);
		StringBuilder palette = new StringBuilder();
		for (int argb : picture.palette()) palette.append(palette.isEmpty() ? "" : ",").append(String.format("#%08X", argb));
		// With no ink a click falls through to the button beneath
		screen.component(new ComponentBuilder(id, ComponentType.PIXEL_CANVAS).bounds(x, y, side, side)
			.prop(ComponentType.PROP_CANVAS_COLUMNS, side)
			.prop(ComponentType.PROP_CANVAS_ROWS, side)
			.prop(ComponentType.PROP_CANVAS_INK, -1)
			.prop(ComponentType.PROP_CANVAS_PALETTE, palette.toString())
			.prop(ComponentType.PROP_CANVAS_PIXELS, PixelCanvas.encode(picture.cells())));
	}

	private static Component state(Albums.Page page) {
		if (page == null) return Component.translatableWithFallback("redstone-photography.album.empty", "No photograph yet");
		if (!page.isFilled()) return Component.translatableWithFallback("redstone-photography.album.on_film", "On film, waiting to be developed");
		return Component.translatableWithFallback("redstone-photography.album.filled", "Photographed");
	}

	private static Component count(Albums albums, ServerPlayer player, List<Subject> subjects) {
		long filled = subjects.stream().filter(subject -> albums.hasFilled(player.getUUID(), subject.id())).count();
		return Component.translatableWithFallback("redstone-photography.album.count", "%s of %s", filled, subjects.size());
	}

	/** The album in chat: every subject, how far along it is, and where to look for one not photographed. */
	private static void tell(ServerPlayer player) {
		Albums albums = Albums.get(player.level().getServer());
		List<Subject> subjects = Subjects.all();
		player.sendSystemMessage(Component.translatableWithFallback("redstone-photography.album.title", "%s's Photo Album", player.getName())
			.append(": ").append(count(albums, player, subjects)));
		for (Subject subject : subjects) {
			Albums.Page page = albums.page(player.getUUID(), subject.id());
			MutableComponent line = Component.empty().append(subject.name()).append(": ").append(state(page));
			if (page == null && !subject.hint().isEmpty()) line.append(". ").append(subject.hint());
			player.sendSystemMessage(line.withStyle(page != null && page.isFilled() ? ChatFormatting.WHITE : ChatFormatting.GRAY));
		}
	}

	private static ComponentBuilder button(String id, int x, int y, int w, String label) {
		return new ComponentBuilder(id, ComponentType.BUTTON).bounds(x, y, w, BUTTON).prop(ComponentType.PROP_LABEL, label);
	}

	private static ComponentBuilder text(String id, int x, int y, int w, Component words, String color) {
		return new ComponentBuilder(id, ComponentType.TEXT).bounds(x, y, w, 10)
			.prop(ComponentType.PROP_TEXT, words.getString())
			.prop(ComponentType.PROP_COLOR, color);
	}
}
