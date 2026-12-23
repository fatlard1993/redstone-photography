package justfatlard.redstone_photography;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Something worth a photograph, read from {@code data/<namespace>/photo_subject/<name>.json}. The
 * format is docs/subjects.md.
 *
 * @param thanks   what the librarian says once shown it
 * @param standing the least a village has to think of a player before its librarian asks them
 */
public record Subject(Identifier id, Creature shows, Optional<Component> givenName, String hint, List<String> ask,
	List<String> thanks, int standing) {

	/**
	 * @param entity entity type ids, and entity type tags with a leading #
	 * @param within how near the camera has to be, in blocks, in place of how much of the picture it
	 *               has to fill
	 */
	public record Creature(List<String> entity, Optional<Double> within) {
		static final Set<String> KEYS = Set.of("type", "entity", "within");

		static final Codec<Creature> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ExtraCodecs.compactListCodec(Codec.STRING, ExtraCodecs.nonEmptyList(Codec.STRING.listOf())).fieldOf("entity").forGetter(Creature::entity),
			Codec.doubleRange(1, 128).optionalFieldOf("within").forGetter(Creature::within)
		).apply(instance, Creature::new));

		boolean is(EntityType<?> type) {
			for (String entry : entity) {
				if (entry.startsWith("#") ? type.builtInRegistryHolder().is(tag(entry)) : EntityType.getKey(type).toString().equals(entry)) return true;
			}
			return false;
		}

		/** The first of its creatures this game has, if it has any: none, when they are a mod's that is not installed. */
		Optional<EntityType<?>> first() {
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) if (is(type)) return Optional.of(type);
			return Optional.empty();
		}

		private static TagKey<EntityType<?>> tag(String entry) {
			return TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(entry.substring(1)));
		}
	}

	private record File(Creature shows, Optional<Component> name, String hint, List<String> ask, List<String> thanks, int standing) {
		static final Set<String> KEYS = Set.of("shows", "name", "hint", "ask", "thanks", "standing");

		static final Codec<File> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Creature.CODEC.fieldOf("shows").forGetter(File::shows),
			ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(File::name),
			Codec.STRING.optionalFieldOf("hint", "").forGetter(File::hint),
			Codec.STRING.listOf().optionalFieldOf("ask", List.of()).forGetter(File::ask),
			Codec.STRING.listOf().optionalFieldOf("thanks", List.of()).forGetter(File::thanks),
			Codec.INT.optionalFieldOf("standing", 0).forGetter(File::standing)
		).apply(instance, File::new));
	}

	/**
	 * A subject from its file. A word this version does not know refuses the whole file: written
	 * for a later one, it would otherwise be asked for without the part that makes it what it is.
	 *
	 * @throws IllegalArgumentException saying what is wrong with it
	 */
	public static Subject read(Identifier id, JsonObject json) {
		known(json, File.KEYS, "");
		if (!json.has("shows") || !json.get("shows").isJsonObject()) throw new IllegalArgumentException("it has no \"shows\" object");
		JsonObject shows = json.getAsJsonObject("shows");
		String type = shows.has("type") ? shows.get("type").getAsString() : "";
		if (!type.equals("creature")) throw new IllegalArgumentException("\"shows\" is of type \"" + type + "\", and this version knows only \"creature\"");
		known(shows, Creature.KEYS, " in \"shows\"");
		File file = File.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IllegalArgumentException::new);
		for (String entry : file.shows().entity()) Identifier.parse(entry.startsWith("#") ? entry.substring(1) : entry);
		return new Subject(id, file.shows(), file.name(), file.hint(), file.ask(), file.thanks(), file.standing());
	}

	private static void known(JsonObject json, Set<String> keys, String where) {
		for (String key : json.keySet()) {
			if (!keys.contains(key)) throw new IllegalArgumentException("this version does not know \"" + key + "\"" + where);
		}
	}

	public boolean isPresent() {
		return shows.first().isPresent();
	}

	public Component name() {
		return givenName.or(() -> shows.first().map(EntityType::getDescription)).orElse(Component.literal(id.getPath()));
	}
}
