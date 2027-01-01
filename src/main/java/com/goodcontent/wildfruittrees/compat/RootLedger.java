package com.goodcontent.wildfruittrees.compat;

import com.goodcontent.wildfruittrees.ProductionRates;
import com.goodcontent.wildfruittrees.WildFruitPolicy;
import com.mojang.logging.LogUtils;
import com.ferreusveritas.dynamictrees.block.rooty.RootyBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Dimension-owned records for optional resources. Runtime clocks are deliberately not serialized. */
public final class RootLedger extends SavedData {
    private static final String NAME = "wild_fruit_trees_roots";
    public static final int SCHEMA = 1;
    public static final class Record {
        public final String source;
        public final String species;
        public long credit;
        long lastTick = Long.MIN_VALUE;
        long earnedThrough = -1;
        Record(String source, String species, long credit) {
            this.source = source; this.species = species;
            this.credit = Math.max(0, Math.min(ProductionRates.MAX_CREDIT, credit));
        }
    }
    private final Map<Long, Map<Long, Record>> chunks = new HashMap<>();
    private CompoundTag unsupported;
    public boolean supported() { return unsupported == null; }
    public void requireSupported() {
        if (!supported()) throw new IllegalStateException("Unreadable wild fruit root ledger; preserve the saved data and resolve its schema before continuing");
    }
    public static RootLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(RootLedger::load, RootLedger::new, NAME);
    }
    public static RootLedger load(CompoundTag tag) {
        // DimensionDataStorage can replace failed deserialization with a fresh ledger. Reject
        // the entire record set without throwing or publishing a partially decoded map.
        if (!tag.getAllKeys().equals(Set.of("schema", "roots")) || !tag.contains("schema", Tag.TAG_INT)
                || tag.getInt("schema") != SCHEMA || !(tag.get("roots") instanceof ListTag rows)
                || (rows.getElementType() != Tag.TAG_COMPOUND && !(rows.isEmpty() && rows.getElementType() == Tag.TAG_END)))
            return unreadable(tag);
        var result = new RootLedger();
        for (Tag entry : rows) {
            if (!(entry instanceof CompoundTag row) || !row.getAllKeys().equals(row.contains("earnedThrough")
                    ? Set.of("pos", "source", "species", "credit", "earnedThrough") : Set.of("pos", "source", "species", "credit"))
                    || (row.contains("earnedThrough") && (!row.contains("earnedThrough", Tag.TAG_LONG) || row.getLong("earnedThrough") < 0))
                    || !row.contains("pos", Tag.TAG_LONG) || !row.contains("source", Tag.TAG_STRING)
                    || !row.contains("species", Tag.TAG_STRING) || !row.contains("credit", Tag.TAG_LONG)) return unreadable(tag);
            String source = row.getString("source"), species = row.getString("species");
            long pos = row.getLong("pos"), credit = row.getLong("credit");
            if (!WildFruitPolicy.savedRoot(source) || !(source.equals(species)
                    || source.equals(WildFruitPolicy.SAGUARO) && species.equals(WildFruitPolicy.MEGA_CACTUS))
                    || credit < 0 || credit > ProductionRates.MAX_CREDIT) return unreadable(tag);
            var root = BlockPos.of(pos);
            if (result.recordAt(root) != null) return unreadable(tag);
            var record = new Record(source, species, credit);
            if (row.contains("earnedThrough")) record.earnedThrough = row.getLong("earnedThrough");
            result.putRecord(root, record);
        }
        return result;
    }
    private static RootLedger unreadable(CompoundTag tag) {
        var ledger = new RootLedger(); ledger.unsupported = tag.copy();
        LogUtils.getLogger().warn("Unreadable wild fruit root ledger; preserving original data and disabling ledger changes");
        return ledger;
    }
    @Override public CompoundTag save(CompoundTag tag) {
        if (unsupported != null) return unsupported.copy();
        tag.putInt("schema", SCHEMA);
        var list = new ListTag();
        for (var records : chunks.values()) records.forEach((pos, record) -> {
            var row = new CompoundTag();
            row.putLong("pos", pos); row.putString("source", record.source); row.putString("species", record.species);
            row.putLong("credit", record.credit);
            if (record.earnedThrough >= 0) row.putLong("earnedThrough", record.earnedThrough);
            list.add(row);
        });
        tag.put("roots", list);
        return tag;
    }
    public static String speciesAt(Level level, BlockPos root) {
        if (!level.hasChunkAt(root)) return "";
        var state = level.getBlockState(root);
        return state.getBlock() instanceof RootyBlock rooty
            ? rooty.getSpecies(state, level, root).getRegistryName().toString() : "";
    }
    public Record record(ServerLevel level, BlockPos root) {
        if (!supported() || !level.hasChunkAt(root)) return null;
        String species = speciesAt(level, root);
        var record = recordAt(root);
        if (record != null && !record.species.equals(species)) {
            remove(level, root); record = null;
        }
        if (record == null && WildFruitPolicy.savedRoot(species)) {
            record = new Record(species, species, 0);
            putRecord(root, record); setDirty();
        }
        return record;
    }
    public static boolean inherited(Level level, BlockPos root, String species) {
        if (!WildFruitPolicy.MEGA_CACTUS.equals(species)) return false;
        if (level instanceof ServerLevel server) {
            var record = get(server).record(server, root);
            return record != null && record.source.equals(WildFruitPolicy.SAGUARO);
        }
        return LedgerNetwork.inherited(level, root);
    }
    public void converted(ServerLevel level, BlockPos root) {
        if (!supported() || !speciesAt(level, root).equals(WildFruitPolicy.MEGA_CACTUS)) return;
        putRecord(root, new Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.MEGA_CACTUS, 0));
        setDirty(); LedgerNetwork.changed(level, root, true);
    }
    public void remove(ServerLevel level, BlockPos root) {
        if (!supported()) return;
        var old = removeRecord(root);
        if (old != null) {
            setDirty();
            if (old.species.equals(WildFruitPolicy.MEGA_CACTUS)) LedgerNetwork.changed(level, root, false);
        }
    }
    private static long chunkKey(BlockPos root) { return ChunkPos.asLong(root.getX() >> 4, root.getZ() >> 4); }
    Record recordAt(BlockPos root) { return chunks.getOrDefault(chunkKey(root), Map.of()).get(root.asLong()); }
    void putRecord(BlockPos root, Record record) {
        requireSupported();
        chunks.computeIfAbsent(chunkKey(root), key -> new HashMap<>()).put(root.asLong(), record);
    }
    Record removeRecord(BlockPos root) {
        requireSupported();
        long chunk = chunkKey(root);
        var records = chunks.get(chunk);
        if (records == null) return null;
        var removed = records.remove(root.asLong());
        if (records.isEmpty()) chunks.remove(chunk);
        return removed;
    }
    public void suspendChunk(int x, int z) {
        for (var record : chunks.getOrDefault(ChunkPos.asLong(x, z), Map.of()).values()) record.lastTick = Long.MIN_VALUE;
    }
    /** Absent means provenance could not be read. A present empty list is an authoritative empty chunk. */
    public Optional<List<BlockPos>> inheritedInChunk(int x, int z) {
        if (!supported()) return Optional.empty();
        return Optional.of(chunks.getOrDefault(ChunkPos.asLong(x, z), Map.of()).entrySet().stream()
            .filter(e -> e.getValue().source.equals(WildFruitPolicy.SAGUARO) && e.getValue().species.equals(WildFruitPolicy.MEGA_CACTUS))
            .map(e -> BlockPos.of(e.getKey())).toList());
    }
    /** Game time accrues up to two replacements. Only successful native placement spends credit. */
    public boolean reserve(ServerLevel level, BlockPos root) {
        var record = record(level, root);
        return record != null && reserve(record, level.getGameTime());
    }
    boolean reserve(Record record, long now) {
        if (record == null || record.species.equals(WildFruitPolicy.MEGA_CACTUS)) return false;
        long previous = record.credit;
        long start = record.lastTick == Long.MIN_VALUE ? record.earnedThrough : record.lastTick;
        if (start >= 0) record.credit = ProductionRates.accrue(previous, start, now);
        record.lastTick = now;
        // At cap no interval can add credit. A successful debit will persist its own clock.
        if (record.credit != previous || (record.credit < ProductionRates.MAX_CREDIT && record.earnedThrough != now)) {
            record.earnedThrough = now;
            setDirty();
        }
        return record.credit >= ProductionRates.FRUIT_INTERVAL;
    }
    public void debit(Record record) {
        if (supported()) {
            record.credit -= ProductionRates.FRUIT_INTERVAL;
            if (record.lastTick >= 0) record.earnedThrough = record.lastTick;
            setDirty();
        }
    }
    public void refund(Record record) {
        if (supported()) { record.credit = Math.min(ProductionRates.MAX_CREDIT, record.credit + ProductionRates.FRUIT_INTERVAL); setDirty(); }
    }
}
