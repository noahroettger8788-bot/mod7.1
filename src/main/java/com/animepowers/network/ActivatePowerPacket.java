package com.animepowers.network;

import com.animepowers.server.PowerManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> Server: "Ich habe die Aktivierungstaste gedrueckt." Enthaelt bewusst KEINE Daten:
 * welche Power gewaehlt ist, weiss nur der Server.
 */
public class ActivatePowerPacket {

    public ActivatePowerPacket() {
    }

    public static void encode(ActivatePowerPacket msg, FriendlyByteBuf buf) {
    }

    public static ActivatePowerPacket decode(FriendlyByteBuf buf) {
        return new ActivatePowerPacket();
    }

    public static void handle(ActivatePowerPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                PowerManager.onActivateKey(player);
            }
        });
        ctx.setPacketHandled(true);
    }
}
