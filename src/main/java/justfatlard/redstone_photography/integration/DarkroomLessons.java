package justfatlard.redstone_photography.integration;

import java.util.List;
import java.util.function.Predicate;

import justfatlard.redstone_photography.CameraBlockEntity;
import justfatlard.redstone_photography.Main;
import justfatlard.redstone_photography.Roll;
import justfatlard.village_quests.api.LessonApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A librarian teaching the camera, and above all the darkroom.
 *
 * <p>Registered with Village Quests when that mod is present. The one thing about this mod nobody
 * guesses is the third lesson: film develops in a water cauldron in a room with no daylight that is
 * lit only by redstone light, and a torch spoils it. The camera's own lore says it in a line, which
 * is a line most players never hover over. Around it, the two steps before (loading, and getting the
 * exposure out) and the one after: a camera set down and fired by redstone.
 *
 * <p>A librarian, because a photograph is a record and the librarian is the one who keeps records:
 * the shelves, the lectern, the long memory of the village. The cartographer was the other fit, and
 * already teaches the map.
 *
 * <p>Every lesson is an examination: the librarian keeps nothing, least of all a photograph somebody
 * waited in the dark for. The last lesson looks for a camera set down near the player rather than
 * asking for an item, through {@link LessonApi.Hooks#holdsElsewhere}.
 *
 * <p>This class must only be touched behind a mod-loaded check. It refers to Village Quests types
 * directly, so loading it without that mod present throws.
 */
public final class DarkroomLessons {
	private DarkroomLessons() {}

	public static final String KEY = "redstone-photography:darkroom";
	public static final String PROFESSION = "librarian";

	/** How far from where the player stands the librarian looks for a camera set down. */
	private static final int LOOKS = 8;

	/** A camera set down near the player, with a picture in it. No stack is one. */
	public record SetDown() implements Predicate<ItemStack> {
		@Override
		public boolean test(ItemStack stack) {
			return false;
		}

		public boolean near(ServerPlayer player) {
			if (!(player.level() instanceof ServerLevel level)) return false;
			BlockPos at = player.blockPosition();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-LOOKS, -LOOKS / 2, -LOOKS), at.offset(LOOKS, LOOKS / 2, LOOKS))) {
				if (!level.hasChunkAt(pos)) continue;
				if (level.getBlockEntity(pos) instanceof CameraBlockEntity camera && !camera.roll().exposed().isEmpty()) return true;
			}
			return false;
		}
	}

	public static final Predicate<ItemStack> LOADED_CAMERA = stack -> stack.is(Main.CAMERA) && Roll.read(stack).blank() > 0;
	public static final Predicate<ItemStack> EXPOSED_FILM = stack -> stack.is(Main.EXPOSED_FILM);
	public static final Predicate<ItemStack> PHOTOGRAPH = stack -> stack.is(Main.PHOTOGRAPH);
	public static final SetDown CAMERA_SET_DOWN = new SetDown();

	public static void register() {
		LessonApi.register(new LessonApi.Craft(
			KEY,
			PROFESSION,
			LessonApi.Policy.standard(),
			lessons(),
			new LessonApi.Openings(
				LessonApi.lines(
					"{former} has died, and I'm sorry. They were teaching you photography, and I can teach you the rest. ",
					"I know {former} was teaching you photography. I can carry on now that they've died. ",
					"You were {former}'s student. I'll start from where they stopped. "),
				LessonApi.lines(
					"I've got your next photography lesson ready. Bring your camera, and ask me for work.",
					"I can teach you something else about your camera. Ask me for work when you're ready.",
					"There's another photography lesson for you. Ask me for work whenever you like."),
				LessonApi.lines(
					"{former} has died. They were teaching you photography, weren't they? I can teach you the rest if you ask "
						+ "me for work.",
					"I heard about {former}. I know how a camera works too, so ask me for work if you want to finish your "
						+ "lessons."),
				LessonApi.lines(
					"You know how to develop film! Somebody taught you well.",
					"I hear you make your own photographs. I'd love to see them!",
					"{mentor} taught you photography, didn't they? They're a good teacher.")),
			new LessonApi.Hooks() {
				/** A camera, film and a photograph are all the player's to keep. The librarian only looks. */
				@Override
				public boolean takesTheWork() {
					return false;
				}

				@Override
				public boolean holdsElsewhere(ServerPlayer player, Predicate<ItemStack> wanted) {
					return wanted instanceof SetDown setDown && setDown.near(player);
				}

				@Override
				public void onGraduate(ServerPlayer player, ServerLevel world, LessonApi.Teacher teacher) {
					teacher.give(new ItemStack(Main.FILM, 8));
					teacher.says("Here's some film. Go and take pictures of your favorite things!");
					teacher.laterInTheVillage("I heard you finished all the photography lessons. Well done!", 0);
				}
			}));
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"Would you like to learn photography? You make a camera from obsidian, copper and an amethyst shard, and film "
					+ "from paper and ink. Then open your bag, pick up the film and click it onto the camera. Show me "
					+ "the camera when it has film in it.",
				"show {name} a camera with film in it",
				"Well done! It's ready to use.",
				"If you left-click film onto the camera, it takes as much as it can hold, and a right-click puts in just one. "
					+ "It holds 16. The pictures you take stay in the camera and use up that space until you take them "
					+ "out.",
				"To take a picture, hold the camera and right-click. Your hand and your hotbar won't be in it. Each picture "
					+ "uses one film.",
				Main.CAMERA, LOADED_CAMERA, 6),

			new LessonApi.Lesson(
				"Now take a picture and get it out of the camera. Open your bag and right-click the camera with nothing on "
					+ "your cursor. Then show me the film that comes out.",
				"take a picture, then show {name} the exposed film from your camera",
				"Well done! That's exposed film.",
				"Your picture is on that film, but you can't see it yet. It has to be developed first.",
				"Keep it safe, because you'll need it for the next lesson. I'll show you how to turn it into a photograph.",
				Main.FILM, EXPOSED_FILM, 6),

			new LessonApi.Lesson(
				"To develop film, you need a dark room with a cauldron of water in it. No daylight can get in, and the only "
					+ "light you can use is a redstone torch or a redstone lamp. Drop the film into the water, wait 10 "
					+ "seconds, and show me the photograph.",
				"develop film in a cauldron of water, in a dark room lit only by redstone, and show {name} the photograph",
				"Well done! That's a real photograph.",
				"If any other light gets in while the film is in the water, the picture is ruined, so shut the door first! It "
					+ "doesn't matter if the redstone light goes out.",
				"If something's wrong with the room before you start, the cauldron tells you what it is, and you keep your "
					+ "film. To hang a photograph up, right-click a wall. It takes up 2 blocks by 2. Hit it to take it "
					+ "down.",
				Items.CAULDRON, PHOTOGRAPH, 10),

			new LessonApi.Lesson(
				"This is the last lesson. A camera can take pictures by itself. Sneak and right-click a block near me to put "
					+ "your camera down, and put a button right next to it. Press the button, then come and tell me.",
				"put a camera down near {name} and take a picture with a button",
				"Well done! It took a picture by itself.",
				"The camera takes a picture every time it gets redstone power. You could use a pressure plate or a tripwire, "
					+ "and get a picture of whoever walks past!",
				"To put in more film, right-click the camera with it. To take the pictures out, right-click with an empty "
					+ "hand. If you break the camera, you get it back with the film still inside. It only works while "
					+ "somebody is close enough for that place to be loaded.",
				Items.STONE_BUTTON, CAMERA_SET_DOWN, 10));
	}
}
