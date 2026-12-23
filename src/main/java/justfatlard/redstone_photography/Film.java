package justfatlard.redstone_photography;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Exposed film as an item: which picture on the server it holds, and who took it. */
public final class Film {
	private Film() {}

	public record Exposure(UUID photo, String by, Proof proof) {
		public Exposure(UUID photo, String by) {
			this(photo, by, Proof.NONE);
		}

		CompoundTag toTag() {
			CompoundTag tag = new CompoundTag();
			tag.putString("photo", photo.toString());
			tag.putString("by", by);
			proof.write(tag);
			return tag;
		}

		static @Nullable Exposure fromTag(CompoundTag tag) {
			UUID photo = uuid(tag.getStringOr("photo", ""));
			return photo == null ? null : new Exposure(photo, tag.getStringOr("by", ""), Proof.read(tag));
		}
	}

	public static ItemStack exposed(Exposure exposure) {
		ItemStack stack = new ItemStack(Main.EXPOSED_FILM);
		write(stack, exposure.toTag());
		List<Component> lore = new ArrayList<>();
		lore.add(grey(Component.translatableWithFallback("redstone-photography.film.taken_by", "Taken by %s", exposure.by())));
		shows(exposure.proof()).ifPresent(lore::add);
		lore.add(grey(Component.translatableWithFallback("redstone-photography.film.develop_hint",
			"Develop in a water cauldron, in a room lit only by redstone")));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	public static Exposure read(ItemStack stack) {
		if (!stack.is(Main.EXPOSED_FILM)) return null;
		return Exposure.fromTag(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty(Main.MOD_ID));
	}

	/** The line on film and photographs naming what is in the picture, if anything worth an album page is. */
	static Optional<Component> shows(Proof proof) {
		return Shutter.names(proof.subjects()).map(names ->
			grey(Component.translatableWithFallback("redstone-photography.film.shows", "Shows: %s", names)));
	}

	static UUID uuid(String text) {
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	static Component grey(Component line) {
		return line.copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY));
	}

	static void write(ItemStack stack, CompoundTag tag) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> root.put(Main.MOD_ID, tag));
	}
}
