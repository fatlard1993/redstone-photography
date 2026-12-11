package justfatlard.redstone_photography.gametest;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import justfatlard.redstone_photography.Film;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Roll;
import justfatlard.redstone_photography.integration.DarkroomLessons;
import justfatlard.village_quests.api.LessonApi;
import justfatlard.village_quests.quest.LessonProgress;
import justfatlard.village_quests.quest.LessonQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The librarian's darkroom lessons are registered with Village Quests; the first is finished by a
 * camera with film in it and not by an empty one, and the librarian hands it back; and the last sees
 * a camera set down near the player only once it holds a picture.
 */
public final class LibrarianTeaches implements FabricClientGameTest {

	/** Every chance in a lesson's policy taken: the offer is made whenever it may be. */
	private static final Random ALWAYS = new Random() {
		@Override
		public float nextFloat() {
			return 0F;
		}
	};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("gamemode survival @a");

			server.runOnServer(s -> {
				LessonApi.Craft craft = LessonApi.registered().stream()
					.filter(registered -> registered.key().equals(DarkroomLessons.KEY)).findFirst().orElse(null);
				check(craft != null, "the darkroom lessons are not registered with Village Quests");
				check(craft.profession().equals(DarkroomLessons.PROFESSION), "the darkroom lessons are taught by " + craft.profession());
				check(craft.lessons().size() == 4, "the darkroom lessons are " + craft.lessons().size() + " long");

				ServerLevel level = s.overworld();
				ServerPlayer player = connection.getServerPlayer();
				player.getInventory().clearContent();

				Villager librarian = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				check(librarian != null, "could not create a villager");
				VillagerQuest lesson = LessonQuest.tryCreate(librarian, "Lin", DarkroomLessons.PROFESSION, level, player.getUUID(), 100, ALWAYS);
				check(lesson != null, "a librarian offered no darkroom lesson to a player the village knows well");

				player.getInventory().add(new ItemStack(Main.CAMERA));
				check(!lesson.checkCompletion(player), "the first lesson counted as done with an empty camera");
				player.getInventory().clearContent();
				ItemStack camera = new ItemStack(Main.CAMERA);
				new Roll(3, List.of()).write(camera);
				player.getInventory().add(camera);
				check(lesson.checkCompletion(player), "the first lesson did not see a loaded camera");
				lesson.onComplete(player);
				check(LessonProgress.beatsDone(level, player.getUUID(), librarian.getUUID(), DarkroomLessons.KEY) == 1,
					"finishing the first lesson did not count");
				check(player.getInventory().countItem(Main.CAMERA) == 1, "the librarian took the camera they were shown");
				player.getInventory().clearContent();

				// The last lesson: a camera set down by the player, sneaking, seen once it holds a picture.
				check(!DarkroomLessons.CAMERA_SET_DOWN.near(player), "a camera set down was seen where there is none");
				BlockPos floor = player.blockPosition().offset(2, -1, 0);
				level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
				check(setDown(player, floor, new Roll(1, List.of())), "a camera with no picture was not set down");
				check(!DarkroomLessons.CAMERA_SET_DOWN.near(player), "a camera set down with no picture in it counted");
				level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
				check(setDown(player, floor, new Roll(0, List.of(new Film.Exposure(UUID.randomUUID(), player.getName().getString())))),
					"a camera with a picture was not set down");
				check(DarkroomLessons.CAMERA_SET_DOWN.near(player), "a camera set down with a picture in it, beside the player, was not seen");
				level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
				player.getInventory().clearContent();
			});
			System.out.println("[redstone-photography test] the librarian's four darkroom lessons are registered, and the first is finished by a loaded camera");
		}
		System.out.println("[redstone-photography test] PASSED LibrarianTeaches");
	}

	/** Sets a camera holding {@code roll} down on top of {@code floor}, as a sneaking player does. */
	private static boolean setDown(ServerPlayer player, BlockPos floor, Roll roll) {
		ItemStack camera = new ItemStack(Main.CAMERA);
		roll.write(camera);
		player.setItemInHand(InteractionHand.MAIN_HAND, camera);
		player.setShiftKeyDown(true);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
		camera.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
		player.setShiftKeyDown(false);
		return player.level().getBlockState(floor.above()).is(Main.CAMERA_BLOCK);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
