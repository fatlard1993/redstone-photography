package justfatlard.redstone_photography;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Opens its holder's own album. A photograph clicked onto it goes on its pages, and stays in the player's hand. */
public class AlbumItem extends Item {
	public AlbumItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer reader)) return InteractionResult.SUCCESS;
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		AlbumScreen.open(reader);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public boolean overrideOtherStackedOnMe(ItemStack album, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried) {
		Prints.Print print = Prints.read(other);
		if (print == null) return false;
		if (!(player instanceof ServerPlayer owner)) return true;
		if (Albums.get(owner.level().getServer()).put(owner.getUUID(), print)) {
			owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		} else {
			owner.sendOverlayMessage(owner.getUUID().equals(print.proof().taker())
				? Component.translatableWithFallback("redstone-photography.album.no_page", "Your album has no page for what is in this one.")
				: Component.translatableWithFallback("redstone-photography.album.not_yours", "Your album only takes photographs known to be yours."));
		}
		return true;
	}
}
