package justfatlard.redstone_photography;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What is in a picture, worked out by the server from where the camera is and which way it faces
 * as the shutter goes. The picture itself comes from a client and is never looked at.
 */
public final class Shutter {
	private Shutter() {}

	/**
	 * Half of 70 degrees: what Pandorical draws a placed camera's picture at, and the game's own
	 * field of view unless a player changes it, which the server is never told.
	 */
	private static final double FRAME = 35;
	/** The least of the picture a creature may fill, as a share of its area. */
	private static final double LEAST_FILL = 1 / 225.0;
	/** Past this much of the view, nobody was trying to take a picture of it. */
	private static final double NOTICED = 45;

	private static final double[] ACROSS = {0.15, 0.5, 0.85};
	private static final double[] UP = {0.1, 0.37, 0.63, 0.9};
	private static final int POINTS = ACROSS.length * UP.length * ACROSS.length;
	private static final int LEAST_CLEAR = POINTS / 3;

	/** How far past counting a creature may be and still be told of as too far. */
	private static final double FAR_NOTICED = 3;
	/** How far off anything is looked for, in blocks. */
	private static final double LOOKS = 128;

	public enum Why { TOO_FAR, NEAR_THE_EDGE, HIDDEN }

	/** @param within how near it has to be, in blocks */
	public record Miss(Subject subject, Why why, int within) {
		public Component describe() {
			return switch (why) {
				case TOO_FAR -> Component.translatableWithFallback("redstone-photography.shot.too_far",
					"%s: too small in the picture to count. Get closer, within %s blocks.", subject.name(), within);
				case NEAR_THE_EDGE -> Component.translatableWithFallback("redstone-photography.shot.edge",
					"%s: not all in the picture, so it doesn't count. Turn towards it.", subject.name());
				case HIDDEN -> Component.translatableWithFallback("redstone-photography.shot.hidden",
					"%s: too much of it is hidden to count.", subject.name());
			};
		}
	}

	/** @param missed the subjects that were in sight and did not count, the most nearly in the middle first */
	public record Seen(List<Identifier> subjects, List<Miss> missed) {
		/**
		 * What to tell the photographer, or null when there is nothing to say: what is on the film,
		 * or why something they still want is not.
		 */
		public @Nullable Component describe(Predicate<Identifier> wanted) {
			if (!subjects.isEmpty()) return names(subjects).map(names -> (Component) Component.translatableWithFallback(
				"redstone-photography.shot.counted", "On film: %s", names)).orElse(null);
			return missed.stream().filter(miss -> wanted.test(miss.subject().id())).findFirst().map(Miss::describe).orElse(null);
		}
	}

	/** The names of those subjects still in this game, in a row. */
	static Optional<Component> names(List<Identifier> subjects) {
		MutableComponent names = null;
		for (Identifier id : subjects) {
			Subject subject = Subjects.get(id);
			if (subject == null) continue;
			names = names == null ? subject.name().copy() : names.append(", ").append(subject.name());
		}
		return Optional.ofNullable(names);
	}

	public static Seen inHand(ServerLevel level, Entity photographer) {
		return look(level, photographer.getEyePosition(), photographer.getYRot(), photographer.getXRot(), photographer);
	}

	public static Seen placed(ServerLevel level, Vec3 lens, float yRot, float xRot) {
		return look(level, lens, yRot, xRot, null);
	}

	private static Seen look(ServerLevel level, Vec3 eye, float yRot, float xRot, @Nullable Entity photographer) {
		View view = new View(eye, yRot, xRot);
		Set<Identifier> counted = new LinkedHashSet<>();
		record Near(Miss miss, double offCentre) {}
		List<Near> missed = new ArrayList<>();
		List<Subject> subjects = Subjects.all();
		for (Entity creature : level.getEntities(photographer, new AABB(eye, eye).inflate(LOOKS),
				entity -> entity.isAlive() && !entity.isInvisible())) {
			for (Subject subject : subjects) {
				if (!subject.shows().is(creature.getType())) continue;
				Verdict verdict = judge(level, view, subject, creature);
				if (verdict.counts()) counted.add(subject.id());
				else if (verdict.miss() != null) missed.add(new Near(verdict.miss(), view.offCentre(creature.getBoundingBox().getCenter())));
			}
		}
		missed.removeIf(near -> counted.contains(near.miss().subject().id()));
		missed.sort(Comparator.comparingDouble(Near::offCentre));
		return new Seen(List.copyOf(counted), missed.stream().map(Near::miss).toList());
	}

	/** @param miss why it does not count, or null when it does or was not in sight at all */
	private record Verdict(boolean counts, @Nullable Miss miss) {
		static final Verdict COUNTS = new Verdict(true, null);
		static final Verdict OUT_OF_SIGHT = new Verdict(false, null);
	}

	private static Verdict judge(ServerLevel level, View view, Subject subject, Entity creature) {
		AABB box = creature.getBoundingBox();
		double within = subject.shows().within().orElseGet(() -> fillsFrom(box, view.eye()));
		double away = box.getCenter().distanceTo(view.eye());
		if (away > within * FAR_NOTICED) return Verdict.OUT_OF_SIGHT;

		List<Vec3> points = new ArrayList<>(POINTS);
		for (double x : ACROSS) for (double y : UP) for (double z : ACROSS) {
			points.add(new Vec3(box.minX + x * box.getXsize(), box.minY + y * box.getYsize(), box.minZ + z * box.getZsize()));
		}
		if (points.stream().noneMatch(point -> view.holds(point, NOTICED))) return Verdict.OUT_OF_SIGHT;

		List<Vec3> clear = points.stream().filter(point -> clear(level, view.eye(), point)).toList();
		// Not a point of it to be seen: saying so would tell a player what is behind a wall
		if (clear.stream().noneMatch(point -> view.holds(point, NOTICED))) return Verdict.OUT_OF_SIGHT;
		if (away > within) return new Verdict(false, new Miss(subject, Why.TOO_FAR, (int) within));
		if (clear.size() < LEAST_CLEAR) return new Verdict(false, new Miss(subject, Why.HIDDEN, (int) within));

		if (points.stream().allMatch(point -> view.holds(point, FRAME))) return Verdict.COUNTS;
		// Too big to fit from here however the camera is turned: aimed at is as good as it gets
		View straightAt = view.turnedTo(box.getCenter());
		boolean fits = points.stream().allMatch(point -> straightAt.holds(point, FRAME));
		if (!fits && box.clip(view.eye(), view.eye().add(view.forward().scale(within + box.getSize())))
				.filter(point -> clear(level, view.eye(), point)).isPresent()) return Verdict.COUNTS;
		return new Verdict(false, new Miss(subject, Why.NEAR_THE_EDGE, (int) within));
	}

	/** How far off something this size, seen from here, still fills {@link #LEAST_FILL} of a picture. */
	private static double fillsFrom(AABB box, Vec3 eye) {
		Vec3 along = box.getCenter().subtract(eye).normalize();
		double outline = Math.abs(along.x) * box.getYsize() * box.getZsize()
			+ Math.abs(along.y) * box.getXsize() * box.getZsize()
			+ Math.abs(along.z) * box.getXsize() * box.getYsize();
		return Math.sqrt(outline / LEAST_FILL) / (2 * Math.tan(Math.toRadians(FRAME)));
	}

	/** A square view: along {@code forward}, as wide as it is high. */
	private record View(Vec3 eye, Vec3 forward, Vec3 right, Vec3 up) {
		View(Vec3 eye, float yRot, float xRot) {
			this(eye, Vec3.directionFromRotation(xRot, yRot), Vec3.directionFromRotation(0, yRot + 90), Vec3.directionFromRotation(xRot - 90, yRot));
		}

		View turnedTo(Vec3 point) {
			Vec3 to = point.subtract(eye);
			return new View(eye, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
		}

		boolean holds(Vec3 point, double half) {
			Vec3 to = point.subtract(eye);
			double ahead = to.dot(forward);
			double most = ahead * Math.tan(Math.toRadians(half));
			return ahead > 0 && Math.abs(to.dot(right)) <= most && Math.abs(to.dot(up)) <= most;
		}

		double offCentre(Vec3 point) {
			return 1 - point.subtract(eye).normalize().dot(forward);
		}
	}

	/** Whether nothing solid stands between: glass, bars, water, plants and the like do not hide what is behind them. */
	private static boolean clear(ServerLevel level, Vec3 eye, Vec3 point) {
		return BlockGetter.traverseBlocks(eye, point, level, (blocks, pos) -> hides(blocks, pos, eye, point) ? Boolean.FALSE : null, blocks -> Boolean.TRUE);
	}

	private static boolean hides(ServerLevel level, BlockPos pos, Vec3 eye, Vec3 point) {
		if (!level.hasChunkAt(pos)) return true;
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return false;
		// Walked through, so without a shape of its own, and as good as a wall to look at
		if (state.is(Blocks.POWDER_SNOW)) return true;
		FluidState fluid = state.getFluidState();
		if (fluid.is(FluidTags.LAVA) && hit(fluid.getShape(level, pos), eye, point, pos)) return true;
		if (state.getRenderShape() == RenderShape.INVISIBLE) return false;
		if (state.getVisualShape(level, pos, CollisionContext.empty()).isEmpty()) return false;
		// The outline, not what is bumped into: a fence stops a jump half a block above its top
		return hit(state.getShape(level, pos), eye, point, pos);
	}

	private static boolean hit(VoxelShape shape, Vec3 eye, Vec3 point, BlockPos pos) {
		return !shape.isEmpty() && shape.clip(eye, point, pos) != null;
	}
}
