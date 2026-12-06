package com.animepowers.network;

import com.animepowers.server.PowerManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> Server: "Ich habe die Aktivierungstaste (G) losgelassen." Allgemeine Variante fuer Toggle-Powers mit
 * Halten/Loslassen (Kamehameha). Der Server reicht es an die aktive Power weiter (Power.onActivateKeyReleased); ohne aktive Power
 * passiert nichts. Enthaelt bewusst KEINE Daten. (Telekinesis hat weiterhin sein eigenes TelekinesisReleasePacket.)
 */
public class PowerReleasePacket {

    public PowerReleasePacket() {
    }

    public static void encode(PowerReleasePacket msg, FriendlyByteBuf buf) {
    }

    public static PowerReleasePacket decode(FriendlyByteBuf buf) {
        return new PowerReleasePacket();
    }

    public static void handle(PowerReleasePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                PowerManager.onReleaseKey(player);
            }
        });
        ctx.setPacketHandled(true);
    }
}
