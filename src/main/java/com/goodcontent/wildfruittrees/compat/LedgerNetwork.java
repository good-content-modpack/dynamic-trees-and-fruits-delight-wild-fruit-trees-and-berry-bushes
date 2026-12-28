package com.goodcontent.wildfruittrees.compat;

import com.goodcontent.wildfruittrees.WildFruitTrees;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.List;
import java.util.Optional;

/** Only provenance is synchronized; production clocks and allowance are server-owned. */
@Mod.EventBusSubscriber(modid = WildFruitTrees.MOD_ID)
public final class LedgerNetwork {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(WildFruitTrees.MOD_ID, "root_provenance"), () -> "2", "2"::equals, "2"::equals);
    private record Snapshot(ResourceLocation dimension, int x, int z, boolean reset, List<BlockPos> roots) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension); buffer.writeInt(x); buffer.writeInt(z); buffer.writeBoolean(reset);
            buffer.writeCollection(roots, FriendlyByteBuf::writeBlockPos);
        }
        static Snapshot decode(FriendlyByteBuf buffer) {
            var dimension = buffer.readResourceLocation(); int x = buffer.readInt(), z = buffer.readInt();
            boolean reset = buffer.readBoolean();
            int count = buffer.readVarInt();
            if (count < 0 || count > 1024) throw new IllegalArgumentException("Invalid fruit root snapshot");
            var roots = new java.util.ArrayList<BlockPos>(count);
            for (int i = 0; i < count; i++) {
                var root = buffer.readBlockPos();
                if ((root.getX() >> 4) != x || (root.getZ() >> 4) != z) throw new IllegalArgumentException("Root outside tracked chunk");
                roots.add(root);
            }
            return new Snapshot(dimension, x, z, reset, roots);
        }
    }
    private record Delta(ResourceLocation dimension, BlockPos root, boolean inherited) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension); buffer.writeBlockPos(root); buffer.writeBoolean(inherited);
        }
        static Delta decode(FriendlyByteBuf buffer) {
            return new Delta(buffer.readResourceLocation(), buffer.readBlockPos(), buffer.readBoolean());
        }
    }
    static {
        CHANNEL.registerMessage(0, Snapshot.class, Snapshot::encode, Snapshot::decode, (packet, context) -> {
            context.get().enqueueWork(() -> ClientState.accept(packet));
            context.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Delta.class, Delta::encode, Delta::decode, (packet, context) -> {
            context.get().enqueueWork(() -> ClientState.accept(packet));
            context.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void initialize() {}
    private static List<Snapshot> snapshots(ServerLevel level, int x, int z) {
        var provenance = RootLedger.get(level).inheritedInChunk(x, z);
        // Unreadable data cannot authorize a reset to empty on watch or after a change.
        if (provenance.isEmpty()) return List.of();
        // Validate loaded roots before advertising them; historical unmarked mega roots are never inferred.
        var roots = provenance.get().stream()
            .filter(root -> RootLedger.inherited(level, root, RootLedger.speciesAt(level, root))).toList();
        var packets = new java.util.ArrayList<Snapshot>();
        // Empty snapshots still clear stale client provenance. Page dense chunks rather than sending
        // an encoder payload that our bounded decoder would reject, or dropping legitimate roots.
        for (int offset = 0; offset < roots.size() || offset == 0; offset += 1024)
            packets.add(new Snapshot(level.dimension().location(), x, z, offset == 0,
                roots.subList(offset, Math.min(offset + 1024, roots.size()))));
        return packets;
    }
    @SubscribeEvent public static void watch(ChunkWatchEvent.Watch event) {
        for (var packet : snapshots(event.getLevel(), event.getPos().x, event.getPos().z))
            CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
    }
    @SubscribeEvent public static void chunkDetached(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var pos = event.getChunk().getPos(); RootLedger.get(level).suspendChunk(pos.x, pos.z);
        }
    }
    @SubscribeEvent public static void chunkAttached(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var pos = event.getChunk().getPos(); RootLedger.get(level).suspendChunk(pos.x, pos.z);
        }
    }
    public static void changed(ServerLevel level, BlockPos root, boolean inherited) {
        var chunk = level.getChunkSource().getChunkNow(root.getX() >> 4, root.getZ() >> 4);
        if (chunk == null) return;
        if (inherited && !RootLedger.inherited(level, root, RootLedger.speciesAt(level, root))) return;
        CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk),
                new Delta(level.dimension().location(), root, inherited));
    }
    public static boolean inherited(Level level, BlockPos root) { return ClientState.contains(level, root); }

    @Mod.EventBusSubscriber(modid = WildFruitTrees.MOD_ID, value = Dist.CLIENT)
    public static final class ClientState {
        private static final RootClientIndex ROOTS = new RootClientIndex();
        static void accept(Snapshot packet) {
            ROOTS.page(packet.dimension, packet.x, packet.z, packet.reset, packet.roots);
        }
        static void accept(Delta packet) { ROOTS.change(packet.dimension, packet.root, packet.inherited); }
        static boolean contains(Level level, BlockPos root) { return ROOTS.contains(level.dimension().location(), root); }
        @SubscribeEvent public static void unload(ChunkEvent.Unload event) {
            if (event.getLevel() instanceof Level level && level.isClientSide) {
                var pos = event.getChunk().getPos();
                ROOTS.unload(level.dimension().location(), pos.x, pos.z);
            }
        }
        @SubscribeEvent public static void disconnect(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) { ROOTS.clear(); }
        @SubscribeEvent public static void levelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) ROOTS.clear();
        }
    }
}
