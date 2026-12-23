package justfatlard.redstone_photography.gametest;

import justfatlard.pandorical.gametest.CreativePlacing;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.redstone_photography.Main;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;

/**
 * The camera and its film sit in Tools and Utilities straight after the spyglass, and the camera
 * again in Redstone Blocks straight after the observer: no tab of their own.
 */
public final class CreativeTabPlacing implements FabricClientGameTest {
	private static final String MOD_ID = "redstone-photography";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, MOD_ID, session -> {
			CreativePlacing.check(session, MOD_ID)
				.after(CreativeModeTabs.TOOLS_AND_UTILITIES, Items.SPYGLASS, Main.CAMERA, Main.FILM, Main.ALBUM)
				.after(CreativeModeTabs.REDSTONE_BLOCKS, Items.OBSERVER, Main.CAMERA)
				.verify();
		});
		System.out.println("[redstone-photography test] PASSED CreativeTabPlacing");
	}
}
