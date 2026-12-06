package com.animepowers.network;

import com.animepowers.power.TelekinesisPower;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> Server: "Ich habe die Aktivierungstaste (G) losgelassen." Nur fuer Telekinesis: Der Server rechnet aus,
 * wie lange G gedrueckt war (kurz = loslassen/platzieren, lang = schleudern). Enthaelt bewusst KEINE Daten.
 */
public class TelekinesisReleasePacket {

    public TelekinesisReleasePacket() {
    }

    public static void encode(TelekinesisReleasePacket msg, FriendlyByteBuf buf) {
    }

    public static TelekinesisReleasePacket decode(FriendlyByteBuf buf) {
        return new TelekinesisReleasePacket();
    }

    public static void handle(TelekinesisReleasePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                TelekinesisPower.onKeyRelease(player);
            }
        });
        ctx.setPacketHandled(true);
    }
}
