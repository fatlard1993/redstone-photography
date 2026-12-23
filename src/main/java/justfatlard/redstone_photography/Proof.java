package justfatlard.redstone_photography;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the server settled as the shutter went: whose picture it is and which subjects are in it.
 * It goes with the picture from the camera to the film to the print. Film and photographs from
 * before it was kept read as {@link #NONE}: nobody's, of nothing.
 */
public record Proof(@Nullable UUID taker, List<Identifier> subjects) {
	public static final Proof NONE = new Proof(null, List.of());

	public Proof {
		subjects = List.copyOf(subjects);
	}

	public boolean shows(Identifier subject, UUID by) {
		return by.equals(taker) && subjects.contains(subject);
	}

	void write(CompoundTag tag) {
		if (taker != null) tag.putString("taker", taker.toString());
		if (subjects.isEmpty()) return;
		ListTag list = new ListTag();
		for (Identifier subject : subjects) list.add(StringTag.valueOf(subject.toString()));
		tag.put("subjects", list);
	}

	static Proof read(CompoundTag tag) {
		List<Identifier> subjects = new ArrayList<>();
		for (Tag entry : tag.getListOrEmpty("subjects")) {
			Identifier subject = entry.asString().map(Identifier::tryParse).orElse(null);
			if (subject != null) subjects.add(subject);
		}
		return new Proof(Film.uuid(tag.getStringOr("taker", "")), subjects);
	}
}
