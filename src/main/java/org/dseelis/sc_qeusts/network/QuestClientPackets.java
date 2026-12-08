package org.dseelis.sc_qeusts.network;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.dseelis.sc_qeusts.client.QuestClient;

public final class QuestClientPackets {
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(QuestNetwork.Snapshot.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(QuestNetwork.Completed.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(QuestNetwork.TeamNotice.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(QuestNetwork.EditNotice.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(TerritoryNetwork.View.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(TerritoryNetwork.Notice.TYPE, (payload, context) -> QuestClient.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(TerritoryNetwork.Access.TYPE, (payload, context) -> QuestClient.receive(payload));
    }

    public static boolean available() {
        return canSend(QuestNetwork.Request.TYPE);
    }

    public static void send(CustomPacketPayload payload) {
        if (canSend(payload.type())) ClientPlayNetworking.send(payload);
    }

    private static boolean canSend(CustomPacketPayload.Type<?> type) {
        return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(type);
    }
}
