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
					"{former} is gone. They were teaching you pictures, and I'd hate to see good film wasted. ",
					"You were {former}'s student, for the camera. I'd not have said a word while they were here. Since they aren't: ",
					"*closes a book* You learned the camera off {former}. I know how far they got you. "),
				LessonApi.lines(
					"There's another lesson when you want it. Bring your camera.",
					"*straightening a shelf* The next one's ready. Pictures keep. That's rather the point of them.",
					"I've the next one for you, whenever you've a moment."),
				LessonApi.lines(
					"{former} is gone. Their pictures are still on the wall, and nobody knows how they made them.",
					"You'll have heard about {former}. They were showing you the camera, weren't they."),
				LessonApi.lines(
					"*notices the camera* You've never once lit a torch in a darkroom. Somebody told you.",
					"Your pictures come out. Most people's are fog the first time. You knew about the redstone.",
					"{mentor} taught you pictures, didn't they. They always start with the film.")),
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
					teacher.says("Film. Go and take a picture of something worth keeping.");
					teacher.laterInTheVillage("There is a new picture on a wall in the village. Somebody stops in front of it, "
						+ "and then stops again on the way back.", 0);
				}
			}));
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"You've seen the cameras. Obsidian, copper, an amethyst shard for the lens. Make one, make some film from paper and "
					+ "ink, and load it. In your inventory, click the film onto the camera, like putting things in a bundle. "
					+ "Then show me.",
				"show {name} a camera with film in it",
				"Click film onto the camera, like a bundle. It holds 16.",
				"*holds it up to the window* Loaded. Left click puts in all the film that fits, right click puts in one. Sixteen at "
					+ "most, and the pictures you take stay inside, using up room, until you take them out.",
				"Right-click with it and it takes a picture of what you see, without your hand or your hotbar in the way. One film "
					+ "each. It won't take one while you've a screen open, so close your bag first.",
				Main.CAMERA, LOADED_CAMERA, 6),

			new LessonApi.Lesson(
				"Now take a picture, and get it out of the camera. Open your inventory and right-click the camera with nothing in "
					+ "your hand. Bring me what comes out.",
				"show {name} a piece of exposed film",
				"Right-click the camera in your bag, empty-handed, to get the film out.",
				"*reads the label* Exposed film, and your name on it. That's the picture, but you can't see it yet. Nobody can. "
					+ "It's still only film.",
				"It has to be developed first. That's the next lesson, and it's the one everybody gets wrong. Keep this safe.",
				Main.FILM, EXPOSED_FILM, 6),

			new LessonApi.Lesson(
				"Here's the secret. Film is developed in a cauldron of water, in a room with no daylight at all, lit only by "
					+ "redstone. A redstone lamp, or a redstone torch. Not a torch, not a lantern, nothing else. Put the film in the "
					+ "water, wait, and bring me the photograph.",
				"develop film in a darkroom lit only by redstone, and show {name} the photograph",
				"Water cauldron. No daylight. Only redstone light. Ten seconds.",
				"*smiles at it* There. You did it right first time, which almost nobody does. Ten seconds in the water, and any other "
					+ "light getting in while it floats fogs it, and it's gone. The redstone light going off does no harm.",
				"If the room's wrong, the cauldron tells you why and you keep the film. Then hang the picture: right-click a flat wall "
					+ "and it goes up two blocks by two. Hit it to take it down.",
				Items.CAULDRON, PHOTOGRAPH, 10),

			new LessonApi.Lesson(
				"Last one. A camera doesn't need you holding it. Sneak and right-click a block to set it down, here near me, and "
					+ "put a button right next to it. Press the button. Then come and talk to me.",
				"set a camera down near {name} and take a picture with redstone",
				"Sneak-click to set a camera down. Redstone takes the picture.",
				"*looks at the camera, then the button* There. Every time the power comes on, it takes a picture through its lens. "
					+ "A pressure plate works. So does a tripwire, if you want to catch whoever walks past.",
				"Right-click it with film to load it, and with an empty hand to take the pictures out. Break it and it comes back as a "
					+ "camera with its film inside. Somebody has to be nearby with the place loaded for it to work.",
				Items.STONE_BUTTON, CAMERA_SET_DOWN, 10));
	}
}
