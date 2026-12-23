package justfatlard.redstone_photography;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Photographs nobody here took: every picture in a data pack's {@code found_photographs} folder. Each is
 * printed once in a world and its maps kept, so however many are found they are prints of the same few.
 */
final class FoundPhotographs extends SavedData {
	private static final String FOLDER = "found_photographs";
	private static final String BY = "an unknown hand";

	private static final Codec<FoundPhotographs> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.unboundedMap(Identifier.CODEC, Codec.INT.listOf()).fieldOf("prints").forGetter(found -> found.prints)
	).apply(instance, FoundPhotographs::new));
	private static final SavedDataType<FoundPhotographs> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(Main.MOD_ID, FOLDER), () -> new FoundPhotographs(Map.of()), CODEC, DataFixTypes.LEVEL);

	private final Map<Identifier, List<Integer>> prints;

	private FoundPhotographs(Map<Identifier, List<Integer>> prints) {
		this.prints = new HashMap<>(prints);
	}

	/** One of them, or nothing if there are none to be read. */
	static ItemStack any(ServerLevel level, RandomSource random) {
		Map<Identifier, Resource> pictures = level.getServer().getResourceManager()
			.listResources(FOLDER, file -> file.getPath().endsWith(".jpg") || file.getPath().endsWith(".png"));
		if (pictures.isEmpty()) return ItemStack.EMPTY;
		List<Identifier> names = new ArrayList<>(pictures.keySet());
		Identifier name = names.get(random.nextInt(names.size()));
		int[] maps = level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE).printed(level, name, pictures.get(name));
		if (maps == null) return ItemStack.EMPTY;
		UUID photo = UUID.nameUUIDFromBytes(name.toString().getBytes(StandardCharsets.UTF_8));
		return Prints.photograph(level, new Prints.Print(photo, BY, maps));
	}

	private int[] printed(ServerLevel level, Identifier name, Resource picture) {
		List<Integer> kept = prints.get(name);
		if (kept != null && kept.stream().allMatch(map -> level.getMapData(new MapId(map)) != null)) {
			return kept.stream().mapToInt(Integer::intValue).toArray();
		}
		BufferedImage image;
		try (InputStream in = picture.open()) {
			image = ImageIO.read(in);
		} catch (IOException e) {
			image = null;
		}
		if (image == null) {
			Main.LOGGER.warn("Could not read the found photograph {}", name);
			return null;
		}
		int width = image.getWidth(), height = image.getHeight();
		int[] maps = Photos.print(level, Photos.dither(Photos.scale(
			image.getRGB(0, 0, width, height, null, 0, width), width, height, Photos.PRINT_SIDE)));
		prints.put(name, java.util.Arrays.stream(maps).boxed().toList());
		setDirty();
		return maps;
	}
}
