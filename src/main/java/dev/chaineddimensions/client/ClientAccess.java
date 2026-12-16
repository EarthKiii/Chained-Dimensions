package dev.chaineddimensions.client;

import dev.chaineddimensions.guide.GuidePayload;
import net.minecraft.client.Minecraft;

/** Client entry points called from common code; only ever invoked on the client. */
public final class ClientAccess {
    public static void openGuide(GuidePayload payload) {
        Minecraft.getInstance().setScreen(new GuideScreen(payload));
    }

    private ClientAccess() {}
}
