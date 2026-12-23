package justfatlard.redstone_photography;

import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Every subject any mod or datapack ships a file for, this mod's own first. */
public final class Subjects implements ResourceManagerReloadListener {
	private static final Logger LOGGER = LoggerFactory.getLogger(Main.MOD_ID);
	private static final String FOLDER = "photo_subject";
	private static final Comparator<Identifier> OURS_FIRST =
		Comparator.<Identifier, Boolean>comparing(id -> !id.getNamespace().equals(Main.MOD_ID)).thenComparing(Comparator.naturalOrder());

	private static volatile Map<Identifier, Subject> loaded = Map.of();

	/** The subjects whose creatures are in this game. */
	public static List<Subject> all() {
		return loaded.values().stream().filter(Subject::isPresent).toList();
	}

	public static @Nullable Subject get(Identifier id) {
		Subject subject = loaded.get(id);
		return subject != null && subject.isPresent() ? subject : null;
	}

	static void register() {
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Identifier.fromNamespaceAndPath(Main.MOD_ID, FOLDER), new Subjects());
	}

	@Override
	public void onResourceManagerReload(ResourceManager manager) {
		Map<Identifier, Subject> read = new TreeMap<>(OURS_FIRST);
		for (Map.Entry<Identifier, Resource> entry : manager.listResources(FOLDER, file -> file.getPath().endsWith(".json")).entrySet()) {
			Identifier file = entry.getKey();
			Identifier id = file.withPath(path -> path.substring(FOLDER.length() + 1, path.length() - ".json".length()));
			try (BufferedReader reader = entry.getValue().openAsReader()) {
				read.put(id, Subject.read(id, JsonParser.parseReader(reader).getAsJsonObject()));
			} catch (Exception e) {
				LOGGER.warn("Photograph subject {} is left out: {}", file, e.getMessage());
			}
		}
		loaded = read;
	}
}
