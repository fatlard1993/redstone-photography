package justfatlard.redstone_photography.gametest;

import java.util.List;

import justfatlard.redstone_photography.Shutter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * What the server says is in a picture: a creature in view, near and in the clear, and not one
 * beside the frame, behind a wall, mostly hidden or too far; and what it tells the photographer.
 */
public final class InThePicture implements FabricClientGameTest {
	private static final Identifier FOX = Identifier.parse("redstone-photography:fox");
	private static final Identifier ENDERMAN = Identifier.parse("redstone-photography:enderman");
	/** Facing north. */
	private static final float AHEAD = 180;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamerule spawn_mobs false");
			world.getServer().runOnServer(server -> checks(world.getConnection().getServerPlayer()));
		}
		System.out.println("[redstone-photography test] PASSED InThePicture");
	}

	static void checks(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos at = player.blockPosition();
		clear(level, at);

		Mob fox = put(level, EntityTypes.FOX, at.north(5));
		counts(look(player, fox, 0), FOX, "a fox straight ahead");
		counts(look(player, fox, 25), FOX, "a fox 25 degrees off the middle");
		misses(look(player, fox, 35), FOX, Shutter.Why.NEAR_THE_EDGE, "a fox cut in half by the edge");
		misses(look(player, fox, 42), FOX, Shutter.Why.NEAR_THE_EDGE, "a fox just past the edge");
		unseen(look(player, fox, 90), "a fox a quarter turn away");
		unseen(look(player, fox, 180), "a fox behind the camera");

		Vec3 lens = Vec3.atCenterOf(at);
		counts(Shutter.placed(level, lens, AHEAD + 25, 0), FOX, "a fox 25 degrees off a placed camera's middle");
		misses(Shutter.placed(level, lens, AHEAD + 35, 0), FOX, Shutter.Why.NEAR_THE_EDGE, "a fox cut in half by a placed camera's edge");
		misses(Shutter.placed(level, lens, AHEAD + 42, 0), FOX, Shutter.Why.NEAR_THE_EDGE, "a fox past a placed camera's edge");

		wall(level, at.north(3), Blocks.STONE, 4);
		unseen(look(player, fox, 0), "a fox behind a stone wall");
		wall(level, at.north(3), Blocks.GLASS, 4);
		counts(look(player, fox, 0), FOX, "a fox behind glass");
		wall(level, at.north(3), Blocks.IRON_BARS, 4);
		counts(look(player, fox, 0), FOX, "a fox behind bars");
		wall(level, at.north(3), Blocks.OAK_LEAVES, 4);
		unseen(look(player, fox, 0), "a fox behind leaves");
		wall(level, at.north(3), Blocks.AIR, 4);

		fox.setInvisible(true);
		unseen(look(player, fox, 0), "an invisible fox");
		fox.setInvisible(false);

		move(fox, at.north(6));
		counts(look(player, fox, 0), FOX, "a fox six blocks away");
		move(fox, at.north(12));
		misses(look(player, fox, 0), FOX, Shutter.Why.TOO_FAR, "a fox twelve blocks away");
		String told = look(player, fox, 0).describe(subject -> true).getString();
		check(told.contains("Fox") && told.contains("closer, within 7 blocks"), "too far was told as: " + told);
		check(look(player, fox, 0).describe(subject -> false) == null, "a miss nobody wanted was told of");
		move(fox, at.north(25));
		unseen(look(player, fox, 0), "a fox twenty-five blocks away");
		fox.discard();

		Mob enderman = put(level, EntityTypes.ENDERMAN, at.north(6));
		counts(look(player, enderman, 0), ENDERMAN, "an enderman in the open");
		wall(level, at.north(3), Blocks.STONE, 2);
		misses(look(player, enderman, 0), ENDERMAN, Shutter.Why.HIDDEN, "an enderman with its head over a wall");
		wall(level, at.north(3), Blocks.AIR, 2);
		move(enderman, at.north(13));
		counts(look(player, enderman, 0), ENDERMAN, "an enderman, bigger, as far as a fox was too far");
		move(enderman, at.north(28));
		misses(look(player, enderman, 0), ENDERMAN, Shutter.Why.TOO_FAR, "an enderman 28 blocks away");
		// Nose to nose it cannot fit, so being pointed at is enough, and not being is not
		move(enderman, at.north(1));
		counts(look(player, enderman, 0), ENDERMAN, "an enderman too close to fit");
		misses(look(player, enderman, 40), ENDERMAN, Shutter.Why.NEAR_THE_EDGE, "an enderman too close to fit, and looked past");
		enderman.discard();
	}

	/** The player turned to the middle of the creature, then {@code off} degrees round from it. */
	private static Shutter.Seen look(ServerPlayer player, Mob creature, float off) {
		Vec3 to = creature.getBoundingBox().getCenter().subtract(player.getEyePosition());
		player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)) + off);
		player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
		return Shutter.inHand(player.level(), player);
	}

	static Mob put(ServerLevel level, EntityType<? extends Mob> type, BlockPos pos) {
		Mob mob = type.create(level, EntitySpawnReason.COMMAND);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		move(mob, pos);
		level.addFreshEntity(mob);
		return mob;
	}

	private static void move(Mob mob, BlockPos pos) {
		mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
	}

	static void clear(ServerLevel level, BlockPos at) {
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -1, -30), at.offset(12, 8, 6))) {
			level.setBlock(pos, (pos.getY() < at.getY() ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		for (Mob mob : level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(at).inflate(40))) mob.discard();
	}

	private static void wall(ServerLevel level, BlockPos middle, Block block, int high) {
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-6, 0, 0), middle.offset(6, high - 1, 0))) {
			level.setBlock(pos, Block.updateFromNeighbourShapes(block.defaultBlockState(), level, pos), Block.UPDATE_ALL);
		}
	}

	private static void counts(Shutter.Seen seen, Identifier subject, String what) {
		check(seen.subjects().equals(List.of(subject)), what + " did not count: " + seen);
		check(seen.describe(any -> true).getString().startsWith("On film"), what + " was told as " + seen.describe(any -> true).getString());
	}

	private static void misses(Shutter.Seen seen, Identifier subject, Shutter.Why why, String what) {
		check(seen.subjects().isEmpty(), what + " counted: " + seen);
		check(seen.missed().size() == 1 && seen.missed().get(0).subject().id().equals(subject) && seen.missed().get(0).why() == why,
			what + " was not missed as " + why + ": " + seen);
	}

	private static void unseen(Shutter.Seen seen, String what) {
		check(seen.subjects().isEmpty(), what + " counted: " + seen);
		check(seen.missed().isEmpty(), what + " was told of: " + seen);
	}

	static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
