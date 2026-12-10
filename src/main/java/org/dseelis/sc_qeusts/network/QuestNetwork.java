package org.dseelis.sc_qeusts.network;

import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.server.QuestServer;
import org.dseelis.sc_qeusts.server.QuestTerritory;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

public final class QuestNetwork {
    public static final int MAX_VIEW_SIZE = 4 * 1024 * 1024;
    public static final int EDIT_CHUNK_LENGTH = 6_500;
    public static final int MAX_EDIT_PARTS = (MAX_VIEW_SIZE / (EDIT_CHUNK_LENGTH - 1)) + 1;
    private static final int SNAPSHOT_CHUNK_LENGTH = 64_000;
    private static final int MAX_SNAPSHOT_PARTS = (MAX_VIEW_SIZE / (SNAPSHOT_CHUNK_LENGTH - 1)) + 1;

    public static List<String> split(String text, int maxChars) {
        if (maxChars < 2) throw new IllegalArgumentException("Chunk length must hold a Unicode character");
        var parts = new ArrayList<String>();
        for (int offset = 0; offset < text.length();) {
            int end = Math.min(offset + maxChars, text.length());
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            parts.add(text.substring(offset, end));
            offset = end;
        }
        return parts.isEmpty() ? List.of("") : parts;
    }

    public static List<Snapshot> snapshots(String json) {
        var parts = split(json, SNAPSHOT_CHUNK_LENGTH);
        var snapshots = new ArrayList<Snapshot>(parts.size());
        for (int index = 0; index < parts.size(); index++) {
            snapshots.add(new Snapshot(index, parts.size(), parts.get(index)));
        }
        return snapshots;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("18");
        registrar.playToServer(TerritoryNetwork.Request.TYPE, TerritoryNetwork.Request.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) QuestTerritory.handle(player, payload);
        });
        registrar.optional().playToServer(TerritoryNetwork.BatchClaim.TYPE, TerritoryNetwork.BatchClaim.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) QuestTerritory.handleBatch(player, payload);
        });
        registrar.playToServer(TerritoryNetwork.AccessRequest.TYPE, TerritoryNetwork.AccessRequest.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) QuestTerritory.handleAccess(player, payload);
        });
        registrar.playToClient(TerritoryNetwork.Access.TYPE, TerritoryNetwork.Access.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToClient(TerritoryNetwork.View.TYPE, TerritoryNetwork.View.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToClient(TerritoryNetwork.Notice.TYPE, TerritoryNetwork.Notice.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToServer(Request.TYPE, Request.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                QuestServer.handle(player, payload);
            }
        });
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToClient(Completed.TYPE, Completed.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToClient(TeamNotice.TYPE, TeamNotice.CODEC, (payload, context) -> QuestClient.receive(payload));
        registrar.playToServer(EditChunk.TYPE, EditChunk.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                QuestServer.edit(player, payload);
            }
        });
        registrar.playToClient(EditNotice.TYPE, EditNotice.CODEC, (payload, context) -> QuestClient.receive(payload));
    }

    public enum Action { OPEN, REFRESH, CHECK, CLAIM, TEAM_CREATE, TEAM_INVITE, TEAM_JOIN, TEAM_LEAVE, CLAIM_ALL, SUBMIT_ITEM, REPEAT, RESET_QUEST, RESET_CHAPTER, COMPLETE_QUEST, TEAM_COLOR, TEAM_ICON, TEAM_TRUST, TEAM_UNTRUST }

    public record Request(Action action, String quest, String task) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Sc_qeusts.id("request"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> i >= 0 && i < Action.values().length ? Action.values()[i] : Action.REFRESH,
                        Action::ordinal), Request::action,
                ByteBufCodecs.stringUtf8(128), Request::quest,
                ByteBufCodecs.stringUtf8(64), Request::task,
                Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    public record Snapshot(int index, int parts, String json) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(Sc_qeusts.id("snapshot"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Snapshot::index,
                ByteBufCodecs.VAR_INT, Snapshot::parts,
                ByteBufCodecs.stringUtf8(SNAPSHOT_CHUNK_LENGTH), Snapshot::json,
                Snapshot::new);

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }

    public static final class SnapshotReader {
        private StringBuilder pending;
        private int parts;
        private int next;

        // The play connection delivers the chunks in order.
        public String accept(Snapshot snapshot) {
            if (snapshot.index() == 0) {
                clear();
                if (snapshot.parts() < 1 || snapshot.parts() > MAX_SNAPSHOT_PARTS) {
                    return null;
                }
                pending = new StringBuilder(snapshot.json().length());
                parts = snapshot.parts();
            }
            if (pending == null || parts != snapshot.parts() || next != snapshot.index()
                    || pending.length() + snapshot.json().length() > MAX_VIEW_SIZE) {
                clear();
                return null;
            }
            pending.append(snapshot.json());
            if (++next != parts) {
                return null;
            }
            String json = pending.toString();
            clear();
            return json;
        }

        public void clear() {
            pending = null;
            parts = 0;
            next = 0;
        }
    }

    public record Completed(String quest, String title, String titleItem, String icon) implements CustomPacketPayload {
        static final Type<Completed> TYPE = new Type<>(Sc_qeusts.id("completed"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Completed> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(128), Completed::quest,
                ByteBufCodecs.stringUtf8(256), Completed::title,
                ByteBufCodecs.stringUtf8(1152), Completed::titleItem,
                ByteBufCodecs.stringUtf8(1152), Completed::icon,
                Completed::new);

        @Override
        public Type<Completed> type() {
            return TYPE;
        }
    }

    public record TeamNotice(String notice) implements CustomPacketPayload {
        static final Type<TeamNotice> TYPE = new Type<>(Sc_qeusts.id("team_notice"));
        static final StreamCodec<io.netty.buffer.ByteBuf, TeamNotice> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), TeamNotice::notice, TeamNotice::new);

        @Override
        public Type<TeamNotice> type() {
            return TYPE;
        }
    }

    public record EditChunk(long revision, int index, int parts, String data) implements CustomPacketPayload {
        static final Type<EditChunk> TYPE = new Type<>(Sc_qeusts.id("edit_chunk"));
        static final StreamCodec<io.netty.buffer.ByteBuf, EditChunk> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, EditChunk::revision,
                ByteBufCodecs.VAR_INT, EditChunk::index,
                ByteBufCodecs.VAR_INT, EditChunk::parts,
                ByteBufCodecs.stringUtf8(EDIT_CHUNK_LENGTH), EditChunk::data,
                EditChunk::new);

        @Override
        public Type<EditChunk> type() {
            return TYPE;
        }
    }

    public record EditNotice(String key, Component detail) implements CustomPacketPayload {
        static final Type<EditNotice> TYPE = new Type<>(Sc_qeusts.id("edit_notice"));
        static final StreamCodec<RegistryFriendlyByteBuf, EditNotice> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), EditNotice::key,
                ComponentSerialization.STREAM_CODEC, EditNotice::detail,
                EditNotice::new);

        @Override
        public Type<EditNotice> type() {
            return TYPE;
        }
    }
}
