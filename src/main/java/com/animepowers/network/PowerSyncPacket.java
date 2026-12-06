package com.animepowers.network;

import com.animepowers.client.ClientPowerState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> eigener Client: gewaehlte Power und verbleibender Cooldown dieser Power (in Ticks).
 * Wird bei Login, Respawn, Dimensionswechsel, Wechsel der Power und Start eines Cooldowns gesendet.
 * Der Client zaehlt den Cooldown danach selbst herunter (nur fuer die HUD-Anzeige, der Server entscheidet).
 */
public class PowerSyncPacket {
    private final String selectedId; // leer = keine Power gewaehlt
    private final int cooldownTicks;

    public PowerSyncPacket(ResourceLocation selected, int cooldownTicks) {
        this(selected == null ? "" : selected.toString(), cooldownTicks);
    }

    private PowerSyncPacket(String selectedId, int cooldownTicks) {
        this.selectedId = selectedId;
        this.cooldownTicks = cooldownTicks;
    }

    public static void encode(PowerSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.selectedId, 128);
        buf.writeVarInt(msg.cooldownTicks);
    }

    public static PowerSyncPacket decode(FriendlyByteBuf buf) {
        return new PowerSyncPacket(buf.readUtf(128), buf.readVarInt());
    }

    public static void handle(PowerSyncPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPowerState.applySync(
                        msg.selectedId.isEmpty() ? null : ResourceLocation.tryParse(msg.selectedId),
                        msg.cooldownTicks)));
        ctx.setPacketHandled(true);
    }
}
