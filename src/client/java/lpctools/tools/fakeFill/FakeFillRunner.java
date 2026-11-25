package lpctools.tools.fakeFill;

import it.unimi.dsi.fastutil.ints.*;
import it.unimi.dsi.fastutil.longs.*;
import lpctools.generic.ChunkedTaskInstance;
import lpctools.generic.UpdateCounter;
import lpctools.lpcfymasaapi.Registries;
import lpctools.mixinInterfaces.BeforeClientboundLevelChunkWithLightPacketHandle;
import lpctools.tools.ToolUtils;
import lpctools.util.DataUtils;
import lpctools.util.Packed;
import lpctools.util.data.minecraft.*;
import lpctools.util.javaex.QuietAutoCloseable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

public class FakeFillRunner implements Registries.ClientWorldChunkSetBlockState, ClientChunkEvents.Load, ClientChunkEvents.Unload,
    BeforeClientboundLevelChunkWithLightPacketHandle, ClientLevelEvents.AfterClientLevelChange, ToolUtils.ToolRunner, QuietAutoCloseable {

    @Override public void onClientWorldChunkSetBlockState(LevelChunk chunk, BlockPos pos,
                                                          @Nullable BlockState lastState,
                                                          @Nullable BlockState newState) {
        if (skipSetBlockStateCheck > 0) return;

        addPendingVerify(chunk, pos);
        if (newState == null || !newState.isSolidRender()) {
            BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
            for(Direction d : Direction.values()) addPendingUpdate(chunk, tempPos.set(pos).move(d));
        }
    }

    @Override public void onChunkLoad(@NonNull ClientLevel level, @NonNull LevelChunk chunk) {
        FFChunkData data = chunkData.get(chunk.getPos());
        if(data == null) scheduleUpdateChunk(chunk);
        else applyChunkData(data, chunk);
    }

    @Override public void onChunkUnload(@NonNull ClientLevel level, @NonNull LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        int x = pos.x(), z = pos.z();
        taskInstance.cancelTask(x, z);
        chunkData.remove(x, z);
        checkAndClearPending(x, z);
        for(Direction d : Direction.Plane.HORIZONTAL)
            checkAndClearPending(x + d.getStepX(), z + d.getStepZ());
    }

    @Override public boolean beforeClientboundLevelChunkWithLightPacketHandle(
        ClientboundLevelChunkWithLightPacket packet, Further furtherOperation
    ) {
        if(closed) return false;
        ClientLevel level = Minecraft.getInstance().level;
        if(level == null) return false;

        // 在主线程处理 packet 前解析 section 并分类。原版 handle 被推迟到分类完成之后，
        // 因而 CHUNK_LOAD 触发时 chunkData 已经准备好，不会和异步初始化重复。
        int sectionCount = level.getSectionsCount();
        int minSectionY = level.getMinSectionY();
        int minY = level.getMinY(), maxY = level.getMaxY();
        PalettedContainerFactory factory = level.palettedContainerFactory();
        int chunkX = packet.x(), chunkZ = packet.z();

        CompletableFuture
            .supplyAsync(() -> snapshotFromPacket(packet, sectionCount, minSectionY, minY, maxY, factory, chunkX, chunkZ))
            .thenApply(snapshot -> initChunk(snapshot, null))
            .whenComplete((result, throwable) -> Minecraft.getInstance().execute(() -> {
                try {
                    if(Minecraft.getInstance().level == level && throwable == null && result != null && !closed)
                        applyInitResult(result);
                } finally {
                    // 无论预解析成功与否，都必须继续原版处理；失败时 onChunkLoad 会走普通异步初始化
                    furtherOperation.further(packet);
                }
            }));
        return true;
    }

    private static ChunkSnapshot snapshotFromPacket(
        ClientboundLevelChunkWithLightPacket packet,
        int sectionCount, int minSectionY, int minY, int maxY,
        PalettedContainerFactory factory, int chunkX, int chunkZ
    ) {
        FriendlyByteBuf buffer = packet.chunkData().getReadBuffer();
        LevelChunkSection[] sections = new LevelChunkSection[sectionCount];
        for(int i = 0; i < sectionCount; ++i) {
            LevelChunkSection section = new LevelChunkSection(factory);
            section.read(buffer);
            sections[i] = section;
        }
        return new ChunkSnapshot(chunkX, chunkZ, sections, minSectionY, minY, maxY);
    }

    @Override public void afterLevelChange(@NonNull Minecraft client, @NonNull ClientLevel level) {
        taskInstance.clearTasks();
        chunkData.clear();
        pendingUpdateData.clear();
    }

    @Override public void registerAll(boolean b) {
        Registries.CLIENT_WORLD_CHUNK_SET_BLOCK_STATE.register(this, b);
        Registries.CLIENT_CHUNK_LOAD.register(this, b);
        Registries.CLIENT_CHUNK_UNLOAD.register(this, b);
        Registries.BEFORE_CLIENTBOUND_LEVEL_CHUNK_WITH_LIGHT_PACKET_HANDLE.register(this, b);
    }

    @Override public void close() {
        closed = true;
        registerAll(false);
        ClientLevel level = Minecraft.getInstance().level;
        if(level != null) restoreChunks(level);
        pendingUpdateData.clear();
        taskInstance.close();
    }

    FakeFillRunner() {
        ClientLevel level = Minecraft.getInstance().level;
		if (level != null) init(level);
	}

    ChunkedTaskInstance taskInstance = new ChunkedTaskInstance(10);

    private final ChunkPosOpenHashMap<FFChunkData> chunkData = new ChunkPosOpenHashMap<>();
    // 搁置的区块更新数据
    private final ChunkPosOpenHashMap<ArrayList<PendedChanges>> pendingUpdateData = new ChunkPosOpenHashMap<>();
    private final BlockState fillState = FakeFill.fillerBlock.getBlock().defaultBlockState();
    private int skipSetBlockStateCheck = 0;
    private volatile boolean closed = false;
    private final Long2ObjectFunction<ArrayList<PendedChanges>> pendingAllocator = _ -> new ArrayList<>();

    private void checkAndClearPending(int x, int z) {
        if(chunkData.containsKey(x, z)) return;
        for(Direction d : Direction.Plane.HORIZONTAL) {
            if(chunkData.containsKey(x + d.getStepX(), z + d.getStepZ()))
                return;
        }
        pendingUpdateData.remove(x, z);
    }

    private void applyInitResult(ChunkInitResult result) {
        chunkData.put(result.snapshot.x, result.snapshot.z, result.data);
        result.nearbyPending.forEachShiftedChunkPos(result.chunk, this::addPendingUpdate);
        LevelChunk chunk = result.chunk;
        if(chunk != null) applyChunkData(result.data, result.chunk);
    }

    private void applyChunkData(FFChunkData data, LevelChunk chunk) {
        if(pendingUpdateData.containsKey(chunk.getPos())) scheduleUpdateChunk(chunk);

        BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
        UpdateCounter.updated(data.hiddenState.size() * 16);
        ++skipSetBlockStateCheck;
        try {
            for(var entry : data.hiddenState.int2ObjectEntrySet()) {
                if(entry.getValue() == fillState) continue;
                chunk.setBlockState(Packed.unpackChunkLocal(entry.getIntKey(), tempPos), fillState);
            }
        } finally { --skipSetBlockStateCheck; }

        markChunkDirty(chunk);
    }

    private void applyUpdateResult(ChunkUpdateResult result) {
        LevelChunk chunk = result.chunk;
        result.nearbyPending.forEachShiftedChunkPos(chunk, this::addPendingUpdate);

        UpdateCounter.updated(result.restorePoses.size());
        BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
        ++skipSetBlockStateCheck;
        try {
            var it = result.restorePoses.intIterator();
            while (it.hasNext()) {
                int pos = it.nextInt();
                BlockState state = result.data.hiddenState.remove(pos);
                // assert state != null;
                if(state == null || state == fillState) continue;
                chunk.setBlockState(Packed.unpackChunkLocal(pos, tempPos), state);
            }
        } finally { --skipSetBlockStateCheck; }

        markChunkDirty(chunk);
    }

    private void addPending(LevelChunk chunk, PendedChanges changes) {
        ChunkPos pos = chunk.getPos();
        pendingUpdateData.computeIfAbsent(pos.x(), pos.z(), pendingAllocator).add(changes);
        scheduleUpdateChunk(chunk);
    }

    private void addPendingUpdate(int x, int z, ChunkLocalArrayList poses, @Nullable LevelChunk chunk) {
        if(poses.isEmpty()) return;
        pendingUpdateData.computeIfAbsent(x, z, pendingAllocator).add(PendedChanges.notifyUpdate(poses));
        scheduleUpdateChunk(chunk);
    }
    private void addPendingUpdate(LevelChunk chunk, BlockPos pos) { addPending(chunk, PendedChanges.notifyUpdate(Packed.packChunkLocal(pos))); }
    private void addPendingVerify(LevelChunk chunk, BlockPos pos) { addPending(chunk, PendedChanges.blockVerified(Packed.packChunkLocal(pos))); }

    private void scheduleUpdateChunk(@Nullable LevelChunk chunk) {
        if(chunk != null) taskInstance.scheduleTask(chunk.getPos(), callback -> prepareUpdateChunk(chunk, callback));
    }

    private void prepareUpdateChunk(LevelChunk chunk, ChunkedTaskInstance.DelayedCallback callback) {
        int minY = chunk.getMinY(), maxY = chunk.getMaxY();
        if(!(chunkData.get(chunk.getPos()) instanceof FFChunkData data)) {
            // 区块快照必须在主线程完成，异步任务只读快照
            UpdateCounter.updated((maxY - minY + 1) * 16); // 1/16 per block
            ChunkSnapshot snapshot = ChunkSnapshot.of(chunk);
            callback.task = () -> {
                ChunkInitResult result = initChunk(snapshot, chunk);
                return () -> {
                    applyInitResult(result);
                    return ChunkedTaskInstance.CallbackStatus.CONTINUE;
                };
            };
        }
        else if(pendingUpdateData.remove(chunk.getPos()) instanceof ArrayList<PendedChanges> updateSeeds) {
            callback.task = () -> {
                ChunkUpdateResult result = updateChunk(data, updateSeeds, chunk, minY, maxY);
                return () -> {
                    applyUpdateResult(result);
                    return ChunkedTaskInstance.CallbackStatus.CONTINUE;
                };
            };
        }
    }

    private interface PendedChanges {
        void apply(FFChunkData data, IntConsumer updateScheduler);
        static PendedChanges notifyUpdate(int pos) {
            return (_, scheduler) -> scheduler.accept(pos);
        }
        static PendedChanges notifyUpdate(IntIterable seeds) {
            return (_, scheduler) -> seeds.forEach(scheduler);
        }
        static PendedChanges blockVerified(int pos) {
            return (data, _) -> data.hiddenState.remove(pos);
        }
    }
    // 异步更新任务认为相邻区块中需要更新的位置，字段名命名方式为negative/positive+x/z
    record NearbyPending(ChunkLocalArrayList nx, ChunkLocalArrayList nz, ChunkLocalArrayList px, ChunkLocalArrayList pz) {
        NearbyPending() { this(new ChunkLocalArrayList(), new ChunkLocalArrayList(), new ChunkLocalArrayList(), new ChunkLocalArrayList()); }
        interface ForEachShiftedChunkPosConsumer {  void accept(int x, int z, ChunkLocalArrayList list, @Nullable LevelChunk chunk); }
        void forEachShiftedChunkPos(@Nullable LevelChunk chunk, int x, int z, ForEachShiftedChunkPosConsumer consumer) {
            ChunkSource chunkSource = chunk != null ? chunk.getLevel().getChunkSource() : null;
            if(chunkSource == null && Minecraft.getInstance().level instanceof ClientLevel level)
                chunkSource = level.getChunkSource();
            consumer.accept(x - 1, z, nx, chunkSource == null ? null : chunkSource.getChunk(x - 1, z, false));
            consumer.accept(x, z - 1, nz, chunkSource == null ? null : chunkSource.getChunk(x, z - 1, false));
            consumer.accept(x + 1, z, px, chunkSource == null ? null : chunkSource.getChunk(x + 1, z, false));
            consumer.accept(x, z + 1, pz, chunkSource == null ? null : chunkSource.getChunk(x, z + 1, false));
        }
        void forEachShiftedChunkPos(LevelChunk chunk, ForEachShiftedChunkPosConsumer consumer) {
            forEachShiftedChunkPos(chunk, chunk.getPos().x(), chunk.getPos().z(), consumer);
        }
    }
    // 异步更新任务的结果，包括当前区块需要恢复的方块和相邻区块需要检测打开的方块坐标
    private record ChunkUpdateResult(FFChunkData data, NearbyPending nearbyPending, ChunkLocalArrayList restorePoses, LevelChunk chunk) {
        ChunkUpdateResult(FFChunkData data, LevelChunk chunk) { this(data, new NearbyPending(), new ChunkLocalArrayList(), chunk); }
    }
    // 主线程创建的区块 section 快照，异步任务只能读取它，不能访问 LevelChunk
    private record ChunkSnapshot(int x, int z, LevelChunkSection[] sections, int minSectionY, int minY, int maxY) {
        static ChunkSnapshot of(LevelChunk chunk) {
            LevelChunkSection[] source = chunk.getSections();
            LevelChunkSection[] sections = new LevelChunkSection[source.length];
            for(int i = 0; i < source.length; ++i) sections[i] = source[i].copy();
            ChunkPos pos = chunk.getPos();
            return new ChunkSnapshot(pos.x(), pos.z(), sections, chunk.getMinSectionY(), chunk.getMinY(), chunk.getMaxY());
        }
    }
    // 异步初始化任务的结果
    private record ChunkInitResult(FFChunkData data, NearbyPending nearbyPending, ChunkSnapshot snapshot, @Nullable LevelChunk chunk) {
        ChunkInitResult(ChunkSnapshot snapshot, @Nullable LevelChunk chunk) {this(new FFChunkData(), new NearbyPending(), snapshot, chunk);}
    }
    private ChunkInitResult initChunk(ChunkSnapshot snapshot, @Nullable LevelChunk chunk) {
        ChunkInitResult result = new ChunkInitResult(snapshot, chunk);
        FFChunkData data = result.data;
        Int2ObjectOpenHashMap<BlockState> hiddenState = data.hiddenState;
        NearbyPending nearbyPending = result.nearbyPending;
        int minY = snapshot.minY(), maxY = snapshot.maxY();
        ChunkLocalLinkedOpenHashSet floodPoses = new ChunkLocalLinkedOpenHashSet();
        for(int y = minY; y <= maxY; ++y) {
            int sectionIndex = (y >> 4) - snapshot.minSectionY();
            LevelChunkSection section = snapshot.sections()[sectionIndex];
            int localY = y & 15;
            for(int z = 0; z < 16; ++z) {
                for(int x = 0; x < 16; ++x) {
                    BlockState state = section.getBlockState(x, localY, z);
                    if(state.isSolidRender()) continue;
                    int packedPos = Packed.packChunkLocal(x, y, z);
                    hiddenState.put(packedPos, state.hasBlockEntity() ? fillState : state);
                    if(y == minY || y == maxY) floodPoses.add(packedPos);
                }
            }
        }
        class Helper {
            static void tryAddFloodPos(
                Int2ObjectOpenHashMap<BlockState> hiddenState, ChunkLocalLinkedOpenHashSet floodPoses,
                int x, int y, int z
            ) {
                int packed = Packed.packChunkLocal(x, y, z);
                if(!hiddenState.containsKey(packed)) return;
                floodPoses.add(packed);
            }
        }
        while (!floodPoses.isEmpty()) {
            int packedPos = floodPoses.removeFirstInt();
            hiddenState.remove(packedPos);
            int x = Packed.unpackChunkLocalX(packedPos);
            int y = Packed.unpackChunkLocalY(packedPos);
            int z = Packed.unpackChunkLocalZ(packedPos);
            if(x != 0) Helper.tryAddFloodPos(hiddenState, floodPoses, x - 1, y, z);
            else nearbyPending.nx.add(15, y, z);
            if(x != 15) Helper.tryAddFloodPos(hiddenState, floodPoses, x + 1, y, z);
            else nearbyPending.px.add(0, y, z);
            if(y != minY) Helper.tryAddFloodPos(hiddenState, floodPoses, x, y - 1, z);
            if(y != maxY) Helper.tryAddFloodPos(hiddenState, floodPoses, x, y + 1, z);
            if(z != 0) Helper.tryAddFloodPos(hiddenState, floodPoses, x, y, z - 1);
            else nearbyPending.nz.add(x, y, 15);
            if(z != 15) Helper.tryAddFloodPos(hiddenState, floodPoses, x, y, z + 1);
            else nearbyPending.pz.add(x, y, 0);
        }
        // setBlockState 在主线程中执行
        return result;
    }

    private void init(ClientLevel level) {
        for(LevelChunk chunk : DataUtils.loadedChunks(level))
            scheduleUpdateChunk(chunk);
    }

    private ChunkUpdateResult updateChunk(FFChunkData chunkData, ArrayList<PendedChanges> pendedChanges, LevelChunk chunk,
                                          int minY, int maxY) {
        ChunkUpdateResult result = new ChunkUpdateResult(chunkData, chunk);
        ChunkLocalArrayFIFOQueue seeds = new ChunkLocalArrayFIFOQueue();
        ChunkLocalOpenHashSet visited = new ChunkLocalOpenHashSet();
        for(var change : pendedChanges) change.apply(chunkData, seeds::enqueue);
        Int2ObjectOpenHashMap<BlockState> hiddenState = chunkData.hiddenState;
        ChunkLocalArrayList restorePoses = result.restorePoses;
        NearbyPending pending = result.nearbyPending;
        while (!seeds.isEmpty()) {
            int packedPos = seeds.dequeueInt();
            if(!visited.add(packedPos)) continue;
            if(!hiddenState.containsKey(packedPos)) continue;
            restorePoses.add(packedPos);
            int x = Packed.unpackChunkLocalX(packedPos);
            int y = Packed.unpackChunkLocalY(packedPos);
            int z = Packed.unpackChunkLocalZ(packedPos);
            if(x != 0) seeds.enqueue(x - 1, y, z);
            else pending.nx.add(15, y, z);
            if(x != 15) seeds.enqueue(x + 1, y, z);
            else pending.px.add(0, y, z);
            if(y != minY) seeds.enqueue(x, y - 1, z);
            if(y != maxY) seeds.enqueue(x, y + 1, z);
            if(z != 0) seeds.enqueue(x, y, z - 1);
            else pending.nz.add(x, y, 15);
            if(z != 15) seeds.enqueue(x, y, z + 1);
            else pending.pz.add(x, y, 0);
        }
        return result;
    }

    private static void markChunkDirty(LevelChunk chunk) {
        if (chunk.getLevel() instanceof ClientLevel level) {
            ChunkPos pos = chunk.getPos();
            level.setSectionRangeDirty(
                pos.x() - 1, level.getMinSectionY(), pos.z() - 1,
                pos.x() + 1, level.getMaxSectionY(), pos.z() + 1
            );
        }
    }

    void restoreChunks(ClientLevel level) {
        for (var entry : chunkData.long2ObjectEntrySet()) {
            long packed = entry.getLongKey();
            int x = Packed.unpackChunkPosX(packed);
            int z = Packed.unpackChunkPosZ(packed);
            LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            entry.getValue().restore(chunk, this);
        }
        chunkData.clear();
    }

    private static class FFChunkData {
        /** 被填充位置 -> 原来的方块状态。 */
        final Int2ObjectOpenHashMap<BlockState> hiddenState = new Int2ObjectOpenHashMap<>();

        void restore(LevelChunk chunk, FakeFillRunner instance) {
            BlockState fillState = instance.fillState;
            BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
            boolean restored = false;
            ++instance.skipSetBlockStateCheck;
            try {
                for (var entry : hiddenState.int2ObjectEntrySet()) {
                    BlockState state = entry.getValue();
                    if (state == null || state == fillState) continue;

                    int posPacked = entry.getIntKey();
                    int x = Packed.unpackChunkLocalX(posPacked);
                    int y = Packed.unpackChunkLocalY(posPacked);
                    int z = Packed.unpackChunkLocalZ(posPacked);

                    chunk.setBlockState(tempPos.set(x, y, z), state);
                    restored = true;
                }
            } finally { --instance.skipSetBlockStateCheck; }
            if (restored) markChunkDirty(chunk);
            hiddenState.clear();
        }
    }
}
