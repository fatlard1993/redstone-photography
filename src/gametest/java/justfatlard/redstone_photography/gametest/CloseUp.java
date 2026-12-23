package justfatlard.redstone_photography.gametest;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Roll;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * With a camera in hand, a click on something near enough to touch is one picture and nothing else:
 * the player's own wolf stays sitting, the horse is not mounted, the villager does not trade, and
 * no other mod is asked, Better Companions among them. Sneaking still reaches the animal.
 */
public final class CloseUp implements FabricClientGameTest {
	private static final String BETTER_COMPANIONS = "better-companions-justfatlard";
	private static final int FILM = 4;

	private final List<String> wrong = new ArrayList<>();
	private final AtomicInteger othersAsked = new AtomicInteger();
	private ClientGameTestContext context;
	private TestServerContext server;
	private TestServerConnection connection;
	private BlockPos at;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide()) othersAsked.incrementAndGet();
			return InteractionResult.PASS;
		});
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			at = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			server.runOnServer(s -> InThePicture.clear(connection.getServerPlayer().level(), at));

			Consumer<Mob> sittingWolf = mob -> {
				((TamableAnimal) mob).tame(connection.getServerPlayer());
				((TamableAnimal) mob).setOrderedToSit(true);
			};
			Function<Mob, String> stoodUp = mob -> ((TamableAnimal) mob).isOrderedToSit() ? "" : "it was told to stand up";

			click("your own sitting wolf", EntityTypes.WOLF, sittingWolf, stoodUp);
			click("a tame horse", EntityTypes.HORSE, mob -> ((AbstractHorse) mob).setTamed(true),
				mob -> connection.getServerPlayer().isPassenger() ? "it was mounted" : "");
			click("a villager with trades", EntityTypes.VILLAGER,
				mob -> ((Villager) mob).setVillagerData(((Villager) mob).getVillagerData().withProfession(mob.registryAccess(), VillagerProfession.FARMER)),
				mob -> connection.getServerPlayer().hasContainerOpen() ? "it opened a screen" : "");

			// Better Companions pets with an empty main hand, which a camera in the other leaves free
			stand(EntityTypes.COW, mob -> {}, ItemStack.EMPTY, camera(FILM));
			press(false);
			expect("a cow, the camera in the off hand", 1);
			if (FabricLoader.getInstance().isModLoaded(BETTER_COMPANIONS)) {
				if (server.computeOnServer(s -> petted(connection.getServerPlayer()))) wrong.add("a cow, the camera in the off hand: Better Companions petted it");
				System.out.println("[redstone-photography test] CloseUp ran with Better Companions");
			}

			packets("a camera in the main hand and pearls in the other", camera(FILM), new ItemStack(Items.ENDER_PEARL, 3));
			packets("pearls in the main hand and a camera in the other", new ItemStack(Items.ENDER_PEARL, 3), camera(FILM));
			packets("a camera in each hand", camera(FILM), camera(FILM));

			stand(EntityTypes.WOLF, sittingWolf, camera(0), ItemStack.EMPTY);
			press(false);
			expect("a camera with no film", 0);
			String standing = server.computeOnServer(s -> stoodUp.apply(subject()));
			if (!standing.isEmpty()) wrong.add("a camera with no film: " + standing);
			String told = context.computeOnClient(client -> {
				try {
					java.lang.reflect.Field field = net.minecraft.client.gui.Hud.class.getDeclaredField("overlayMessageString");
					field.setAccessible(true);
					Object said = field.get(client.gui.hud);
					return said == null ? "" : ((net.minecraft.network.chat.Component) said).getString();
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("could not read what the player was told", e);
				}
			});
			if (!told.startsWith("No film")) wrong.add("a camera with no film said \"" + told + "\"");

			stand(EntityTypes.WOLF, sittingWolf, camera(FILM), ItemStack.EMPTY);
			press(true);
			if (server.computeOnServer(s -> pictures()) != 0) wrong.add("sneaking took a picture");
			if (server.computeOnServer(s -> stoodUp.apply(subject())).isEmpty()) wrong.add("sneaking did not reach the wolf");
		}
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		System.out.println("[redstone-photography test] PASSED CloseUp");
	}

	private void click(String what, EntityType<? extends Mob> type, Consumer<Mob> setUp, Function<Mob, String> disturbed) {
		stand(type, setUp, camera(FILM), ItemStack.EMPTY);
		press(false);
		expect(what, 1);
		String how = server.computeOnServer(s -> disturbed.apply(subject()));
		if (!how.isEmpty()) wrong.add(what + ": " + how);
		server.runOnServer(s -> {
			connection.getServerPlayer().stopRiding();
			connection.getServerPlayer().closeContainer();
		});
		context.waitTicks(5);
	}

	/** All that a client without this mod sends for one click on a cow, which it sees do nothing. */
	private void packets(String what, ItemStack main, ItemStack off) {
		stand(EntityTypes.COW, mob -> {}, main, off);
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			for (InteractionHand hand : InteractionHand.values()) {
				player.connection.handleInteract(new ServerboundInteractPacket(subject().getId(), hand, new Vec3(0, 1, 0), false));
				player.connection.handleUseItem(new ServerboundUseItemPacket(hand, 0, player.getYRot(), player.getXRot()));
			}
		});
		context.waitTicks(30);
		expect(what, 1);
		int pearls = server.computeOnServer(s -> connection.getServerPlayer().getInventory().countItem(Items.ENDER_PEARL));
		if (pearls != main.getCount() + off.getCount() - 1 && (main.is(Items.ENDER_PEARL) || off.is(Items.ENDER_PEARL))) {
			wrong.add(what + ": a pearl was thrown, leaving " + pearls);
		}
	}

	/** The only creature about, two blocks in front of the player and looked at. */
	private void stand(EntityType<? extends Mob> type, Consumer<Mob> setUp, ItemStack main, ItemStack off) {
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(30))) mob.discard();
			Mob mob = InThePicture.put(player.level(), type, at.north(2));
			setUp.accept(mob);
			player.setItemInHand(InteractionHand.MAIN_HAND, main.copy());
			player.setItemInHand(InteractionHand.OFF_HAND, off.copy());
			Vec3 to = mob.getBoundingBox().getCenter().subtract(at.getX() + 0.5, at.getY() + player.getEyeHeight(), at.getZ() + 0.5);
			player.connection.teleport(at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
				(float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
		});
		context.waitTicks(30);
		othersAsked.set(0);
	}

	private void press(boolean sneaking) {
		if (sneaking) {
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(5);
		}
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(30);
		if (sneaking) context.getInput().releaseKey(options -> options.keyShift);
	}

	private void expect(String what, int pictures) {
		int taken = server.computeOnServer(s -> pictures());
		if (taken != pictures) wrong.add(what + ": " + taken + " pictures, not " + pictures);
		if (othersAsked.get() != 0) wrong.add(what + ": other mods were asked about the click");
	}

	private int pictures() {
		ServerPlayer player = connection.getServerPlayer();
		int taken = 0;
		for (InteractionHand hand : InteractionHand.values()) {
			if (player.getItemInHand(hand).is(Main.CAMERA)) taken += Roll.read(player.getItemInHand(hand)).exposed().size();
		}
		return taken;
	}

	private Mob subject() {
		ServerPlayer player = connection.getServerPlayer();
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(6)).getFirst();
	}

	private static ItemStack camera(int film) {
		ItemStack camera = new ItemStack(Main.CAMERA);
		new Roll(film, List.of()).write(camera);
		return camera;
	}

	private static boolean petted(ServerPlayer player) {
		try {
			java.lang.reflect.Field field = Class.forName("justfatlard.better_companions.Petting").getDeclaredField("lastPet");
			field.setAccessible(true);
			return ((Map<?, ?>) field.get(null)).containsKey(player.getUUID());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not read whom Better Companions has petting", e);
		}
	}
}
