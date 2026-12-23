package justfatlard.redstone_photography;

import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The pictures themselves: kept on the server as PNG files in the world's
 * {@code redstone-photography} folder, named by the photo's id, and printed onto maps when their
 * film is developed.
 */
public final class Photos {
	private Photos() {}

	private static final Logger LOGGER = LoggerFactory.getLogger(Main.MOD_ID);

	public static final int TILES_ACROSS = 2;
	private static final int MAP_SIZE = 128;
	public static final int PRINT_SIDE = TILES_ACROSS * MAP_SIZE;

	/** Key in a photograph's custom data that Pandorical's {@code pandorical:picture} item model draws. */
	public static final String THUMBNAIL_KEY = Main.MOD_ID + ":thumbnail";
	/** Cells to a side of the icon's picture: four to each of the thirteen sprite pixels it covers. */
	static final int THUMBNAIL_SIDE = 52;
	/** A sprite pixel's worth of paper around it, as a print has. */
	private static final int THUMBNAIL_BORDER = 4;
	private static final int PAPER = 0xFFE9EAEB;

	private static final int[] PACKED = mapColors();
	private static final int[] PACKED_RGB = new int[PACKED.length];

	static {
		for (int i = 0; i < PACKED.length; i++) PACKED_RGB[i] = MapColor.getColorFromPackedId(PACKED[i]) & 0xFFFFFF;
	}

	/**
	 * Where a photo was taken and by whom: the camera's position and the way it faced, in degrees as
	 * an entity's yaw, and when, in epoch milliseconds. Kept beside the picture as {@code <id>.json}.
	 *
	 * @param subjects ids of the subjects in it; null in a file from before they were recorded
	 */
	public record Shot(UUID photo, String dimension, int x, int y, int z, float yaw, String by, long taken,
			@Nullable List<String> subjects) {
		public Shot(UUID photo, String dimension, int x, int y, int z, float yaw, String by, long taken) {
			this(photo, dimension, x, y, z, yaw, by, taken, null);
		}
	}

	private static final Gson GSON = new Gson();

	public static Path file(MinecraftServer server, UUID photo) {
		return folder(server).resolve(photo + ".png");
	}

	private static Path folder(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve(Main.MOD_ID);
	}

	static boolean save(MinecraftServer server, Shot shot, byte[] png) {
		Path file = file(server, shot.photo());
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, png);
			Files.writeString(file.resolveSibling(shot.photo() + ".json"), GSON.toJson(shot));
			PhotoMarkers.taken(shot);
			return true;
		} catch (IOException e) {
			LOGGER.warn("Could not save photo {}", file, e);
			return false;
		}
	}

	/** Every photo whose taking was recorded. Photos taken before it was are left out. Reads files. */
	public static List<Shot> shots(MinecraftServer server) {
		List<Shot> shots = new ArrayList<>();
		Path folder = folder(server);
		if (!Files.isDirectory(folder)) return shots;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.json")) {
			for (Path file : files) {
				try {
					Shot shot = GSON.fromJson(Files.readString(file), Shot.class);
					if (shot != null && shot.photo() != null) shots.add(shot);
				} catch (Exception unreadable) {
					LOGGER.warn("Could not read where photo {} was taken", file, unreadable);
				}
			}
		} catch (IOException e) {
			LOGGER.warn("Could not list photos in {}", folder, e);
		}
		return shots;
	}

	/**
	 * A photo scaled to the print and dithered into map colours, read and worked out off the
	 * server thread. Completes with null if the file is gone or unreadable.
	 */
	static CompletableFuture<byte[]> develop(MinecraftServer server, UUID photo) {
		Path file = file(server, photo);
		return CompletableFuture.supplyAsync(() -> {
			BufferedImage image;
			try {
				image = ImageIO.read(file.toFile());
			} catch (IOException e) {
				LOGGER.warn("Could not read photo {}", photo, e);
				return null;
			}
			if (image == null) return null;
			int width = image.getWidth(), height = image.getHeight();
			return dither(scale(image.getRGB(0, 0, width, height, null, 0, width), width, height, PRINT_SIDE));
		}, Util.backgroundExecutor()).exceptionally(e -> {
			LOGGER.warn("Could not develop photo {}", photo, e);
			return null;
		});
	}

	/** Print developed colours onto fresh locked maps, in reading order. */
	static int[] print(ServerLevel level, byte[] colors) {
		int[] maps = new int[TILES_ACROSS * TILES_ACROSS];
		for (int row = 0; row < TILES_ACROSS; row++) {
			for (int column = 0; column < TILES_ACROSS; column++) {
				MapId id = level.getFreeMapId();
				MapItemSavedData data = MapItemSavedData.createForClient((byte) 0, true, level.dimension());
				for (int y = 0; y < MAP_SIZE; y++) {
					for (int x = 0; x < MAP_SIZE; x++) {
						data.setColor(x, y, colors[column * MAP_SIZE + x + (row * MAP_SIZE + y) * PRINT_SIDE]);
					}
				}
				level.setMapData(id, data);
				maps[column + row * TILES_ACROSS] = id.id();
			}
		}
		return maps;
	}

	/** @param cells indices into {@code palette}, row by row; index 0 is the paper */
	record Picture(int[] palette, byte[] cells) {}

	/** The print in small, for the photograph's icon. Null if a map is gone. */
	static CompoundTag thumbnail(ServerLevel level, int[] maps) {
		Picture picture = small(level, maps, THUMBNAIL_SIDE);
		if (picture == null) return null;
		CompoundTag tag = new CompoundTag();
		tag.putInt("columns", THUMBNAIL_SIDE);
		tag.putInt("rows", THUMBNAIL_SIDE);
		tag.putIntArray("palette", picture.palette());
		tag.putByteArray("cells", picture.cells());
		return tag;
	}

	/**
	 * The print {@code side} cells across: averaged down from its maps and each cell matched to the
	 * nearest map colour, inside a paper border. Null if a map is gone.
	 */
	static @Nullable Picture small(ServerLevel level, int[] maps, int side) {
		int[] print = new int[PRINT_SIDE * PRINT_SIDE];
		for (int tile = 0; tile < maps.length; tile++) {
			MapItemSavedData data = level.getMapData(new MapId(maps[tile]));
			if (data == null) return null;
			int left = tile % TILES_ACROSS * MAP_SIZE, top = tile / TILES_ACROSS * MAP_SIZE;
			for (int y = 0; y < MAP_SIZE; y++) {
				for (int x = 0; x < MAP_SIZE; x++) {
					print[left + x + (top + y) * PRINT_SIDE] = MapColor.getColorFromPackedId(data.colors[x + y * MAP_SIZE]) & 0xFFFFFF;
				}
			}
		}

		int inner = side - 2 * THUMBNAIL_BORDER;
		int[] small = scale(print, PRINT_SIDE, PRINT_SIDE, inner);
		int[] palette = new int[PACKED_RGB.length + 1];
		int[] slot = new int[PACKED_RGB.length];
		palette[0] = PAPER;
		int used = 1;
		byte[] cells = new byte[side * side];
		for (int y = 0; y < inner; y++) {
			for (int x = 0; x < inner; x++) {
				int rgb = small[x + y * inner];
				int best = nearest((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
				if (slot[best] == 0) {
					slot[best] = used;
					palette[used++] = 0xFF000000 | PACKED_RGB[best];
				}
				cells[THUMBNAIL_BORDER + x + (THUMBNAIL_BORDER + y) * side] = (byte) slot[best];
			}
		}
		return new Picture(Arrays.copyOf(palette, used), cells);
	}

	/** A picture of one colour, inside the same paper border. */
	static Picture plain(int argb, int side) {
		byte[] cells = new byte[side * side];
		for (int y = THUMBNAIL_BORDER; y < side - THUMBNAIL_BORDER; y++) {
			Arrays.fill(cells, y * side + THUMBNAIL_BORDER, (y + 1) * side - THUMBNAIL_BORDER, (byte) 1);
		}
		return new Picture(new int[] {PAPER, argb}, cells);
	}

	/** Each pixel the average of the pixels it covers. */
	static int[] scale(int[] source, int width, int height, int side) {
		int[] scaled = new int[side * side];
		for (int y = 0; y < side; y++) {
			int top = y * height / side, bottom = Math.max(top + 1, (y + 1) * height / side);
			for (int x = 0; x < side; x++) {
				int left = x * width / side, right = Math.max(left + 1, (x + 1) * width / side);
				long r = 0, g = 0, b = 0;
				for (int sy = top; sy < bottom; sy++) {
					for (int sx = left; sx < right; sx++) {
						int argb = source[sx + sy * width];
						r += (argb >> 16) & 0xFF;
						g += (argb >> 8) & 0xFF;
						b += argb & 0xFF;
					}
				}
				int n = (bottom - top) * (right - left);
				scaled[x + y * side] = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
			}
		}
		return scaled;
	}

	/** Floyd-Steinberg onto the colours a map can show, as packed map colours. */
	static byte[] dither(int[] rgb) {
		int side = (int) Math.sqrt(rgb.length);
		float[] r = new float[rgb.length], g = new float[rgb.length], b = new float[rgb.length];
		for (int i = 0; i < rgb.length; i++) {
			r[i] = (rgb[i] >> 16) & 0xFF;
			g[i] = (rgb[i] >> 8) & 0xFF;
			b[i] = rgb[i] & 0xFF;
		}
		byte[] out = new byte[rgb.length];
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				int i = x + y * side;
				r[i] = Math.clamp(r[i], 0, 255);
				g[i] = Math.clamp(g[i], 0, 255);
				b[i] = Math.clamp(b[i], 0, 255);
				int best = nearest(r[i], g[i], b[i]);
				out[i] = (byte) PACKED[best];
				int chosen = PACKED_RGB[best];
				float er = r[i] - ((chosen >> 16) & 0xFF), eg = g[i] - ((chosen >> 8) & 0xFF), eb = b[i] - (chosen & 0xFF);
				spread(r, g, b, side, x + 1, y, er, eg, eb, 7 / 16F);
				spread(r, g, b, side, x - 1, y + 1, er, eg, eb, 3 / 16F);
				spread(r, g, b, side, x, y + 1, er, eg, eb, 5 / 16F);
				spread(r, g, b, side, x + 1, y + 1, er, eg, eb, 1 / 16F);
			}
		}
		return out;
	}

	private static void spread(float[] r, float[] g, float[] b, int side, int x, int y, float er, float eg, float eb, float share) {
		if (x < 0 || x >= side || y >= side) return;
		int i = x + y * side;
		r[i] += er * share;
		g[i] += eg * share;
		b[i] += eb * share;
	}

	/** By the "redmean" weighting, which tracks the eye better than plain distance at the same cost. */
	private static int nearest(float r, float g, float b) {
		int best = 0;
		float bestDistance = Float.MAX_VALUE;
		for (int i = 0; i < PACKED_RGB.length; i++) {
			int c = PACKED_RGB[i];
			float cr = (c >> 16) & 0xFF;
			float mean = (r + cr) / 2;
			float dr = r - cr, dg = g - ((c >> 8) & 0xFF), db = b - (c & 0xFF);
			float distance = (2 + mean / 256) * dr * dr + 4 * dg * dg + (2 + (255 - mean) / 256) * db * db;
			if (distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	/** Every packed colour a map can show: each base colour but the transparent one, at each brightness. */
	private static int[] mapColors() {
		int[] packed = new int[256];
		int count = 0;
		for (int id = 1; id < 64; id++) {
			MapColor color = MapColor.byId(id);
			if (color == null || color == MapColor.NONE) continue;
			for (MapColor.Brightness brightness : MapColor.Brightness.values()) {
				packed[count++] = color.getPackedId(brightness) & 0xFF;
			}
		}
		return Arrays.copyOf(packed, count);
	}
}
