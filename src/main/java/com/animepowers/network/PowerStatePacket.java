package com.animepowers.network;

import com.animepowers.client.ClientPowerState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server -> Client: Eine Toggle-Power eines Spielers ist an oder aus.
 * Wird an alle gesendet, die den Spieler sehen (und an den Spieler selbst). Ersetzt das alte WingsStatePacket.
 */
public class PowerStatePacket {
    private final UUID playerId;
    private final String powerId;
    private final boolean active;

    public PowerStatePacket(UUID playerId, ResourceLocation powerId, boolean active) {
        this(playerId, powerId.toString(), active);
    }

    private PowerStatePacket(UUID playerId, String powerId, boolean active) {
        this.playerId = playerId;
        this.powerId = powerId;
        this.active = active;
    }

    public static void encode(PowerStatePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerId);
        buf.writeUtf(msg.powerId, 128);
        buf.writeBoolean(msg.active);
    }

    public static PowerStatePacket decode(FriendlyByteBuf buf) {
        return new PowerStatePacket(buf.readUUID(), buf.readUtf(128), buf.readBoolean());
    }

    public static void handle(PowerStatePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPowerState.setActive(msg.playerId, ResourceLocation.tryParse(msg.powerId), msg.active)));
        ctx.setPacketHandled(true);
    }
}
