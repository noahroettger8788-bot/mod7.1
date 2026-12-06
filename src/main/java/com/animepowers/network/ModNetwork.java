package com.animepowers.network;

import com.animepowers.AnimePowers;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class ModNetwork {
    // Version 2: Power-System (neue Pakete, WingsStatePacket/ToggleWingsPacket entfernt)
    // Version 3: Telekinesis (TelekinesisGrabPacket, TelekinesisHoldPacket)
    // Version 4: Telekinesis neu (greift echte Bloecke/Mobs): nur noch TelekinesisReleasePacket (G losgelassen)
    // Version 5: Kamehameha (keine neuen Pakete; Version erhoeht, damit Client/Server mit gleichem Power-Satz verbunden sind)
    // Version 6: Kamehameha Halten/Loslassen: neue Pakete PowerReleasePacket (Client->Server) und KamehamehaFirePacket (Server->Client)
    private static final String PROTOCOL_VERSION = "6";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AnimePowers.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static boolean registered = false;

    private ModNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;
        // Client -> Server
        CHANNEL.registerMessage(id++, ActivatePowerPacket.class,
                ActivatePowerPacket::encode, ActivatePowerPacket::decode, ActivatePowerPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, SelectPowerPacket.class,
                SelectPowerPacket::encode, SelectPowerPacket::decode, SelectPowerPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, TelekinesisReleasePacket.class,
                TelekinesisReleasePacket::encode, TelekinesisReleasePacket::decode, TelekinesisReleasePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, PowerReleasePacket.class,
                PowerReleasePacket::encode, PowerReleasePacket::decode, PowerReleasePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        // Server -> Client
        CHANNEL.registerMessage(id++, PowerStatePacket.class,
                PowerStatePacket::encode, PowerStatePacket::decode, PowerStatePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, PowerSyncPacket.class,
                PowerSyncPacket::encode, PowerSyncPacket::decode, PowerSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, KamehamehaFirePacket.class,
                KamehamehaFirePacket::encode, KamehamehaFirePacket::decode, KamehamehaFirePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
