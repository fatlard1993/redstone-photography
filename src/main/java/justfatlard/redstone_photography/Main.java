package justfatlard.redstone_photography;

import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import net.minecraft.world.level.block.sounds.BlockSoundSets;
public class Main implements ModInitializer {
	public static final String MOD_ID = "redstone-photography";
	static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final Identifier CAMERA_ID = Identifier.fromNamespaceAndPath(MOD_ID, "camera");
	public static final Identifier FILM_ID = Identifier.fromNamespaceAndPath(MOD_ID, "film");
	public static final Identifier EXPOSED_FILM_ID = Identifier.fromNamespaceAndPath(MOD_ID, "exposed_film");
	public static final Identifier PHOTOGRAPH_ID = Identifier.fromNamespaceAndPath(MOD_ID, "photograph");

	public static final Identifier ALBUM_ID = Identifier.fromNamespaceAndPath(MOD_ID, "photo_album");

	public static final CameraBlock CAMERA_BLOCK = new CameraBlock(BlockBehaviour.Properties.of()
		.setId(ResourceKey.create(Registries.BLOCK, CAMERA_ID))
		.mapColor(MapColor.COLOR_BLACK)
		.strength(1.5F)
		.sound(BlockSoundSets.COPPER)
		.noOcclusion());

	public static final BlockEntityType<CameraBlockEntity> CAMERA_BLOCK_ENTITY =
		new BlockEntityType<>(CameraBlockEntity::new, Set.of(CAMERA_BLOCK));

	public static final Item CAMERA = new CameraItem(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, CAMERA_ID))
		.stacksTo(1));

	public static final Item FILM = new Item(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, FILM_ID))
		.stacksTo(16));

	public static final Item EXPOSED_FILM = new Item(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, EXPOSED_FILM_ID))
		.stacksTo(1));

	public static final Item PHOTOGRAPH = new PhotographItem(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, PHOTOGRAPH_ID))
		.stacksTo(1));

	public static final Item ALBUM = new AlbumItem(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, ALBUM_ID))
		.stacksTo(1));

	private static final Set<ItemFrame> FRAMES = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Set<Display.ItemDisplay> DEVELOPING = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final int CHECK_EVERY_TICKS = 20;

	@Override
	public void onInitialize() {
		PandoricalApi.content().registerBlock(CAMERA_ID.toString(), new BlockRegistration()
			.baseBlock("minecraft:copper_block")
			.interactive()
			.strength(1.5F)
			.requiresCorrectTool(false)
			.model(MOD_ID + ":block/camera"));
		PandoricalApi.content().registerItem(CAMERA_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/camera").maxStackSize(1));
		PandoricalApi.content().registerItem(FILM_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/film").maxStackSize(16));
		PandoricalApi.content().registerItem(EXPOSED_FILM_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/exposed_film").maxStackSize(1));
		PandoricalApi.content().registerItem(PHOTOGRAPH_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/photograph").maxStackSize(1));
		PandoricalApi.content().registerItem(ALBUM_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/photo_album").maxStackSize(1));
		PandoricalApi.content().registerModAssets(MOD_ID);
		PhotoMarkers.register();
		Subjects.register();
		AlbumScreen.register();
		// Isolated in its own class and only reached from here: it refers to Village Quests types
		// directly, so it must not load without that mod.
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("village-quests-justfatlard")) {
			justfatlard.redstone_photography.integration.DarkroomLessons.register();
			try {
				justfatlard.redstone_photography.integration.PhotoRequests.register();
			} catch (LinkageError older) {
				LOGGER.info("This Village Quests is too old to ask for photographs; 1.3.0 or later does");
			}
		}

		Registry.register(BuiltInRegistries.BLOCK, CAMERA_ID, CAMERA_BLOCK);
		Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, CAMERA_ID, CAMERA_BLOCK_ENTITY);
		Registry.register(BuiltInRegistries.ITEM, CAMERA_ID, CAMERA);
		Registry.register(BuiltInRegistries.ITEM, FILM_ID, FILM);
		Registry.register(BuiltInRegistries.ITEM, EXPOSED_FILM_ID, EXPOSED_FILM);
		Registry.register(BuiltInRegistries.ITEM, PHOTOGRAPH_ID, PHOTOGRAPH);
		Registry.register(BuiltInRegistries.ITEM, ALBUM_ID, ALBUM);
		Registry.register(BuiltInRegistries.LOOT_FUNCTION_TYPE,
			Identifier.fromNamespaceAndPath(MOD_ID, "found_photograph"), FoundPhotographFunction.CODEC);
		Finds.register();
		CloseUps.register();

		// The camera and its film beside the spyglass, the other lens a player carries; the camera
		// again among the redstone blocks after the observer, as a set-down camera is a block that
		// shoots through its face on a signal.
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output ->
			output.insertAfter(Items.SPYGLASS, CAMERA, FILM, ALBUM));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(output ->
			output.insertAfter(Items.OBSERVER, CAMERA));

		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(level instanceof ServerLevel server)) return InteractionResult.PASS;
			return Developing.use(server, hit.getBlockPos(), player, hand);
		});

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!Prints.isPrint(entity)) return InteractionResult.PASS;
			if (!player.mayBuild() || !level.mayInteract(player, ((ItemFrame) entity).getPos())) return InteractionResult.FAIL;
			if (level instanceof ServerLevel server) Prints.takeDown(server, (ItemFrame) entity, player);
			return InteractionResult.SUCCESS;
		});

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (Prints.isPrint(entity)) FRAMES.add((ItemFrame) entity);
			else if (Developing.isTray(entity)) DEVELOPING.add((Display.ItemDisplay) entity);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ItemFrame frame) FRAMES.remove(frame);
			else if (entity instanceof Display.ItemDisplay display) {
				DEVELOPING.remove(display);
				Developing.forget(display);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			// Singleplayer opens the next world in this JVM; the last one's entities are not in it.
			FRAMES.clear();
			DEVELOPING.clear();
			Developing.forget();
			AlbumScreen.forget();
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> AlbumScreen.forget(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % CHECK_EVERY_TICKS != 0) return;
			for (ItemFrame frame : new ArrayList<>(FRAMES)) {
				if (frame.level() instanceof ServerLevel level) Prints.check(level, frame);
			}
			for (Display.ItemDisplay tray : new ArrayList<>(DEVELOPING)) {
				if (tray.level() instanceof ServerLevel level) Developing.check(level, tray);
			}
		});

		LOGGER.info("Loaded redstone-photography (server-side with Pandorical)");
	}
}
