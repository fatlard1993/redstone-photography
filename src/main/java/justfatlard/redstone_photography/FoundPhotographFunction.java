package justfatlard.redstone_photography;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Optional;

/** An item modifier, {@code redstone-photography:found_photograph}: the item becomes one of the {@link FoundPhotographs}. */
public final class FoundPhotographFunction extends LootItemConditionalFunction {
	public static final MapCodec<FoundPhotographFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
		commonFields(instance).apply(instance, FoundPhotographFunction::new));

	private FoundPhotographFunction(Optional<Holder<LootItemCondition>> condition) {
		super(condition);
	}

	@Override
	public MapCodec<FoundPhotographFunction> codec() {
		return CODEC;
	}

	@Override
	protected ItemStack run(ItemStack stack, LootContext context) {
		return FoundPhotographs.any(context.getLevel(), context.getRandom());
	}

	@Override
	protected void validateCustom(ValidationContext context) {}
}
