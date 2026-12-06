package com.animepowers.network;

import com.animepowers.client.ClientKamehamehaState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server -> Client: Ein Spieler hat sein Kamehameha abgefeuert. Enthaelt den Ladegrad (0..1), aus dem der Client
 * Laenge, Dicke und Dauer des Strahls ableitet (gleiche Formeln wie der Server, siehe KamehamehaPower).
 * Wird an alle gesendet, die den Spieler sehen (und an den Spieler selbst). Das Aufladen selbst braucht kein Paket:
 * es beginnt mit dem PowerStatePacket, und der Client zaehlt die Ticks selbst.
 */
public class KamehamehaFirePacket {
    private final UUID playerId;
    private final float charge;

    public KamehamehaFirePacket(UUID playerId, float charge) {
        this.playerId = playerId;
        this.charge = charge;
    }

    public static void encode(KamehamehaFirePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerId);
        buf.writeFloat(msg.charge);
    }

    public static KamehamehaFirePacket decode(FriendlyByteBuf buf) {
        return new KamehamehaFirePacket(buf.readUUID(), buf.readFloat());
    }

    public static void handle(KamehamehaFirePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientKamehamehaState.onFire(msg.playerId, msg.charge)));
        ctx.setPacketHandled(true);
    }
}
