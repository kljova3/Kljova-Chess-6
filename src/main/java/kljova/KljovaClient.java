package kljova;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class KljovaClient implements ClientModInitializer {
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(KljovaMod.Challenge.TYPE, (c, ctx) -> ctx.client().execute(() -> {
            if (ctx.client().level.getEntity(c.id()) instanceof net.minecraft.world.entity.LivingEntity e)
                ctx.client().setScreen(new ChessScreen(e, c.friendly()));
            else ClientPlayNetworking.send(new KljovaMod.Result(c.id(), false));
        }));
    }
}
