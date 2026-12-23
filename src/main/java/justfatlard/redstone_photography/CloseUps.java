package justfatlard.redstone_photography;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A click on something near enough to touch, with a camera in either hand, takes the picture, and
 * does nothing else the click could have done. Sneaking leaves the click alone.
 */
final class CloseUps {
	private static final Identifier FIRST = Identifier.fromNamespaceAndPath(Main.MOD_ID, "close_ups");
	/** Lead Line's own place ahead of every other mod. */
	private static final Identifier LEAD_LINE = Identifier.fromNamespaceAndPath("lead-line-justfatlard", "arrow_leads");
	/** The rest of one click can reach the server a tick behind its start; another click cannot come so soon. */
	private static final int ONE_CLICK_TICKS = 1;

	/** The server tick each player last clicked for a close-up. */
	private static final Map<UUID, Integer> CLICKED = new HashMap<>();

	private CloseUps() {}

	static void register() {
		UseEntityCallback.EVENT.addPhaseOrdering(FIRST, LEAD_LINE);
		UseEntityCallback.EVENT.addPhaseOrdering(LEAD_LINE, Event.DEFAULT_PHASE);
		UseEntityCallback.EVENT.register(FIRST, (player, level, hand, entity, hit) -> onUseEntity(player));
		UseItemCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
		UseItemCallback.EVENT.register(FIRST, (player, level, hand) -> onUseItem(player, hand));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CLICKED.remove(handler.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CLICKED.clear());
	}

	private static InteractionResult onUseEntity(Player player) {
		InteractionHand camera = cameraHand(player);
		if (camera == null || player.isSpectator() || player.isSecondaryUseActive()) return InteractionResult.PASS;
		if (player instanceof ServerPlayer shooter && !stillThatClick(shooter)) {
			// As a use of the item, so whatever would refuse the camera at a distance refuses it here
			shooter.gameMode.useItem(shooter, shooter.level(), shooter.getItemInHand(camera), camera);
			CLICKED.put(shooter.getUUID(), shooter.level().getServer().getTickCount());
		}
		return InteractionResult.SUCCESS;
	}

	/** A client without this mod sees nothing come of its click, and asks to use what is in each hand as well. */
	private static InteractionResult onUseItem(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer shooter) || !stillThatClick(shooter)) return InteractionResult.PASS;
		// That client has already drawn the item as used
		if (!shooter.getItemInHand(hand).is(Main.CAMERA)) shooter.containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}

	private static boolean stillThatClick(ServerPlayer player) {
		Integer clicked = CLICKED.get(player.getUUID());
		return clicked != null && player.level().getServer().getTickCount() - clicked <= ONE_CLICK_TICKS;
	}

	private static @Nullable InteractionHand cameraHand(Player player) {
		if (player.getMainHandItem().is(Main.CAMERA)) return InteractionHand.MAIN_HAND;
		return player.getOffhandItem().is(Main.CAMERA) ? InteractionHand.OFF_HAND : null;
	}
}
