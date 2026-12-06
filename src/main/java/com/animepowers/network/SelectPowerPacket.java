package com.animepowers.network;

import com.animepowers.server.PowerManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> Server: "Ich moechte diese Power waehlen." Der Server prueft, ob die ID existiert und spielbar ist.
 * Die ID wird als Text gesendet und mit tryParse gelesen, damit ein manipulierter Client keine Decode-Exception ausloest.
 */
public class SelectPowerPacket {
    private final String powerId;

    public SelectPowerPacket(ResourceLocation powerId) {
        this.powerId = powerId.toString();
    }

    private SelectPowerPacket(String powerId) {
        this.powerId = powerId;
    }

    public static void encode(SelectPowerPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.powerId, 128);
    }

    public static SelectPowerPacket decode(FriendlyByteBuf buf) {
        return new SelectPowerPacket(buf.readUtf(128));
    }

    public static void handle(SelectPowerPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                // null (ungueltiger Text) wird vom Manager abgelehnt
                PowerManager.select(player, ResourceLocation.tryParse(msg.powerId));
            }
        });
        ctx.setPacketHandled(true);
    }
}
