package org.dseelis.sc_qeusts.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.dseelis.sc_qeusts.Sc_qeusts;

import java.util.List;
import java.util.Locale;

public final class TerritoryNetwork {
    public static final int MAP_RADIUS = 12;
    public static final int MAX_CHUNK_COORDINATE = 1_875_000;

    public enum Action { VIEW, CLAIM, RELEASE, FORCE, UNFORCE, TRANSFER, OVERLAY }

    public enum Permission {
        BREAK, PLACE, USE, CONTAINER;

        public int mask() { return 1 << ordinal(); }

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Limits(boolean enabled, boolean forceEnabled, int claims, int force, int serverForce) {
        static final StreamCodec<ByteBuf, Limits> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Limits::enabled, ByteBufCodecs.BOOL, Limits::forceEnabled,
                ByteBufCodecs.VAR_INT, Limits::claims, ByteBufCodecs.VAR_INT, Limits::force,
                ByteBufCodecs.VAR_INT, Limits::serverForce, Limits::new);
    }

    public record Request(Action action, ResourceLocation dimension, int x, int z, String team) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Sc_qeusts.id("territory_request"));
        static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(index -> index >= 0 && index < Action.values().length ? Action.values()[index] : Action.VIEW,
                        Action::ordinal), Request::action,
                ResourceLocation.STREAM_CODEC, Request::dimension,
                ByteBufCodecs.VAR_INT, Request::x,
                ByteBufCodecs.VAR_INT, Request::z,
                ByteBufCodecs.stringUtf8(24), Request::team,
                Request::new);

        @Override
        public Type<Request> type() { return TYPE; }
    }

    public record ClaimArea(int minX, int minZ, int maxX, int maxZ) {
        private static final StreamCodec<ByteBuf, ClaimArea> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ClaimArea::minX, ByteBufCodecs.VAR_INT, ClaimArea::minZ,
                ByteBufCodecs.VAR_INT, ClaimArea::maxX, ByteBufCodecs.VAR_INT, ClaimArea::maxZ,
                ClaimArea::new);

        public boolean valid() {
            return minX >= -MAX_CHUNK_COORDINATE && minZ >= -MAX_CHUNK_COORDINATE
                    && maxX <= MAX_CHUNK_COORDINATE && maxZ <= MAX_CHUNK_COORDINATE
                    && minX <= maxX && minZ <= maxZ
                    && (long) maxX - minX <= 2 * MAP_RADIUS && (long) maxZ - minZ <= 2 * MAP_RADIUS;
        }

        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    public record BatchClaim(ResourceLocation dimension, ClaimArea area, String team) implements CustomPacketPayload {
        static final Type<BatchClaim> TYPE = new Type<>(Sc_qeusts.id("territory_batch_claim"));
        static final StreamCodec<ByteBuf, BatchClaim> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, BatchClaim::dimension,
                ClaimArea.CODEC, BatchClaim::area,
                ByteBufCodecs.stringUtf8(24), BatchClaim::team,
                BatchClaim::new);

        @Override
        public Type<BatchClaim> type() { return TYPE; }
    }

    public record Tile(int x, int z, String team, boolean forced) {
        static final StreamCodec<ByteBuf, Tile> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Tile::x, ByteBufCodecs.VAR_INT, Tile::z,
                ByteBufCodecs.stringUtf8(24), Tile::team, ByteBufCodecs.BOOL, Tile::forced, Tile::new);
    }

    public record View(ResourceLocation dimension, int x, int z, String team, boolean operator, boolean owner,
                       int claimed, int forced, Limits limits, boolean overlay, List<Tile> tiles) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(Sc_qeusts.id("territory_view"));
        static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.of((buf, view) -> {
            ResourceLocation.STREAM_CODEC.encode(buf, view.dimension);
            ByteBufCodecs.VAR_INT.encode(buf, view.x);
            ByteBufCodecs.VAR_INT.encode(buf, view.z);
            ByteBufCodecs.stringUtf8(24).encode(buf, view.team);
            ByteBufCodecs.BOOL.encode(buf, view.operator);
            ByteBufCodecs.BOOL.encode(buf, view.owner);
            ByteBufCodecs.VAR_INT.encode(buf, view.claimed);
            ByteBufCodecs.VAR_INT.encode(buf, view.forced);
            Limits.CODEC.encode(buf, view.limits);
            ByteBufCodecs.BOOL.encode(buf, view.overlay);
            TILES.encode(buf, view.tiles);
        }, buf -> new View(ResourceLocation.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.stringUtf8(24).decode(buf),
                ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), Limits.CODEC.decode(buf), ByteBufCodecs.BOOL.decode(buf), TILES.decode(buf)));

        @Override
        public Type<View> type() { return TYPE; }
    }

    public record AccessRequest(String team, int permission, boolean value, boolean lock) implements CustomPacketPayload {
        static final Type<AccessRequest> TYPE = new Type<>(Sc_qeusts.id("territory_access_request"));
        static final StreamCodec<ByteBuf, AccessRequest> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(24), AccessRequest::team, ByteBufCodecs.VAR_INT, AccessRequest::permission,
                ByteBufCodecs.BOOL, AccessRequest::value, ByteBufCodecs.BOOL, AccessRequest::lock, AccessRequest::new);

        public AccessRequest(String team, int permission, boolean allow) {
            this(team, permission, allow, false);
        }

        @Override
        public Type<AccessRequest> type() { return TYPE; }
    }

    public record Access(String team, int allowed, int locked, int teamLocks, boolean canManage, boolean operator) implements CustomPacketPayload {
        static final Type<Access> TYPE = new Type<>(Sc_qeusts.id("territory_access"));
        static final StreamCodec<ByteBuf, Access> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(24), Access::team, ByteBufCodecs.VAR_INT, Access::allowed,
                ByteBufCodecs.VAR_INT, Access::locked, ByteBufCodecs.VAR_INT, Access::teamLocks,
                ByteBufCodecs.BOOL, Access::canManage, ByteBufCodecs.BOOL, Access::operator, Access::new);

        @Override
        public Type<Access> type() { return TYPE; }
    }

    public record Notice(String key) implements CustomPacketPayload {
        static final Type<Notice> TYPE = new Type<>(Sc_qeusts.id("territory_notice"));
        static final StreamCodec<ByteBuf, Notice> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Notice::key, Notice::new);

        @Override
        public Type<Notice> type() { return TYPE; }
    }

    private static final int MAP_SIDE = MAP_RADIUS * 2 + 1;
    private static final StreamCodec<ByteBuf, List<Tile>> TILES = Tile.CODEC.apply(ByteBufCodecs.list(MAP_SIDE * MAP_SIDE));
}
