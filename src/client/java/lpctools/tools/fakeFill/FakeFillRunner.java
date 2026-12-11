package lpctools.tools.fakeFill;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.*;
import lpctools.generic.ChunkedTaskInstance;
import lpctools.generic.UpdateCounter;
import lpctools.lpcfymasaapi.Registries;
import lpctools.mixin.client.accessors.ClientboundLevelChunkPacketDataAccessor;
import lpctools.mixin.client.accessors.LevelAccessor;
import lpctools.mixinInterfaces.BeforeClientboundLevelChunkWithLightPacketHandle;
import lpctools.tools.ToolUtils;
import lpctools.util.AlgorithmUtils;
import lpctools.util.DataUtils;
import lpctools.util.Packed;
import lpctools.util.data.minecraft.*;
import lpctools.util.javaex.QuietAutoCloseable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class FakeFillRunner implements Registries.ClientWorldChunkSetBlockState, ClientChunkEvents.Load, ClientChunkEvents.Unload,
    BeforeClientboundLevelChunkWithLightPacketHandle, ClientLevelEvents.AfterClientLevelChange, ClientTickEvents.EndTick,
    ClientEntityEvents.Load, ToolUtils.ToolRunner, QuietAutoCloseable {

    @Override public void onClientWorldChunkSetBlockState(LevelChunk chunk, BlockPos pos,
                                                          @Nullable BlockState lastState,
                                                          @Nullable BlockState newState) {
        if (skipSetBlockStateCheck > 0) return;

        boolean previousSolid = lastState != null && lastState.isSolidRender();
        boolean currentSolid = newState != null && newState.isSolidRender();
        int packed = Packed.packChunkLocal(pos);
        FFChunkData data = chunkData.get(chunk.getPos());
        if(data == null) {
            onChunkLoad(chunk);
            return;
        }
        addPending(data, (d, _) -> d.hiddenState.remove(packed));
        if(!currentSolid || !previousSolid) {
            interface RemoveOrAdd {void apply(ChunkLocalOpenHashSet instance, int x, int y, int z);}
            RemoveOrAdd operation = currentSolid ? ChunkLocalOpenHashSet::remove : ChunkLocalOpenHashSet::add;
            addPending(data, (d, _) -> {
                int x = Packed.unpackChunkLocalX(packed), z = Packed.unpackChunkLocalZ(packed);
                boolean onEdge = x == 0 || x == 15 || z == 0 || z == 15;
                if(onEdge) {
                    int y = Packed.unpackChunkLocalY(packed);
                    synchronized (d.nearbyPending) {
                        if(x == 0) operation.apply(d.nearbyPending.getByDirection(Direction.WEST), 15, y, z);
                        if(x == 15) operation.apply(d.nearbyPending.getByDirection(Direction.EAST), 0, y, z);
                        if(z == 0) operation.apply(d.nearbyPending.getByDirection(Direction.NORTH), x, y, 15);
                        if(z == 15) operation.apply(d.nearbyPending.getByDirection(Direction.SOUTH), x, y, 0);
                    }
                }
            });
        }
        if (!currentSolid) {
            int minY = chunk.getMinY(), maxY = chunk.getMaxY();
            BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
            for(Direction d : Direction.values()) {
                tempPos.set(pos).move(d);
                int y = tempPos.getY();
                if(y < minY || y > maxY) continue;
                addPendingUpdate(tempPos);
            }
        }
    }

    @Override public void onChunkLoad(@NonNull ClientLevel level, @NonNull LevelChunk chunk) { onChunkLoad(chunk); }

    @Override public void onChunkUnload(@NonNull ClientLevel level, @NonNull LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        int x = pos.x(), z = pos.z();
        taskInstance.cancelTask(x, z);
        chunkData.remove(x, z);
    }

    @Override public boolean beforeClientboundLevelChunkWithLightPacketHandle(
        ClientboundLevelChunkWithLightPacket packet, Further furtherOperation
    ) {
        if(Minecraft.getInstance().isSameThread())
            return handlePacket(packet, furtherOperation);
        else {
            Minecraft.getInstance().execute(()->{
                if(!handlePacket(packet, furtherOperation))
                    furtherOperation.further(packet);
            });
            return true;
        }
    }

    @Override public void onLoad(@NonNull Entity entity, @NonNull ClientLevel level) {
        entitiesPendingCheck.add(new EntityTimeEntry(entity));
    }

    @Override public void onEndTick(@NonNull Minecraft client) {
        AlgorithmUtils.fastRemove(entitiesPendingCheck, this::exposeEntityEyePos);
    }

    @Override public void registerAll(boolean b) {
        Registries.CLIENT_WORLD_CHUNK_SET_BLOCK_STATE.register(this, b);
        Registries.CLIENT_CHUNK_LOAD.register(this, b);
        Registries.CLIENT_CHUNK_UNLOAD.register(this, b);
        Registries.BEFORE_CLIENTBOUND_LEVEL_CHUNK_WITH_LIGHT_PACKET_HANDLE.register(this, b);
        Registries.CLIENT_ENTITY_LOAD.register(this, b);
        Registries.END_CLIENT_TICK.register(this, b);
        Registries.AFTER_CLIENT_LEVEL_CHANGE.register(this, b);
    }

    @Override public void afterLevelChange(@NonNull Minecraft client, @NonNull ClientLevel level) {
        taskInstance.clearTasks();
        chunkData.clear();
        entitiesPendingCheck.clear();
        setYRange(level);
    }

    @Override public void close() {
        closed = true;
        registerAll(false);
        taskInstance.clearAndWaitTasks();
        ClientLevel level = Minecraft.getInstance().level;
        if(level != null) restoreChunks();
        entitiesPendingCheck.clear();
    }

    FakeFillRunner() {
        ClientLevel level = Minecraft.getInstance().level;
		if (level != null) init(level);
	}

    ChunkedTaskInstance taskInstance = new ChunkedTaskInstance(10);

    private final ChunkPosOpenHashMap<FFChunkData> chunkData = new ChunkPosOpenHashMap<>();
    private final BlockState fillState = FakeFill.fillerBlock.getBlock().defaultBlockState();
    private final ArrayList<EntityTimeEntry> entitiesPendingCheck = new ArrayList<>();
    private int skipSetBlockStateCheck = 0;
    private volatile boolean closed = false;
    private int bottomY, topY;

    private boolean handlePacket(ClientboundLevelChunkWithLightPacket packet, Further furtherOperation) {
        if (!closed) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                CompletableFuture.runAsync(()->{
                    int sectionCount = level.getSectionsCount();
                    PalettedContainerFactory factory = level.palettedContainerFactory();
                    ChunkSnapshot snapshot = snapshotFromPacket(packet, sectionCount, factory);
                    Minecraft.getInstance().execute(()->scheduleInit(snapshot, level, packet, furtherOperation::further));
                }, Util.backgroundExecutor()).exceptionally(_->{
                    furtherOperation.further(packet);
                    return null;
                });
                return true;
            }
        }
        return false;
    }

    private static ChunkSnapshot snapshotFromPacket(
        ClientboundLevelChunkWithLightPacket packet, int sectionCount, PalettedContainerFactory factory
    ) {
        FriendlyByteBuf buffer = packet.chunkData().getReadBuffer();
        LevelChunkSection[] sections = new LevelChunkSection[sectionCount];
        for(int i = 0; i < sectionCount; ++i) {
            LevelChunkSection section = new LevelChunkSection(factory);
            section.read(buffer);
            sections[i] = section;
        }
        return new ChunkSnapshot(packet.x(), packet.z(), sections);
    }

    private static ClientboundLevelChunkWithLightPacket rebuildPacket(
        ClientboundLevelChunkWithLightPacket original, ChunkSnapshot snapshot
    ) {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        for(LevelChunkSection section : snapshot.sections()) section.write(out);
        byte[] buffer = new byte[out.writerIndex()];
        out.getBytes(0, buffer);

        ClientboundLevelChunkPacketData old = original.chunkData();
        ClientboundLevelChunkPacketData rebuilt = ClientboundLevelChunkPacketDataAccessor.lpctools$create(
            new HashMap<>(old.getHeightmaps()),
            buffer,
            ((ClientboundLevelChunkPacketDataAccessor) old).lpctools$getBlockEntitiesData()
        );
        return new ClientboundLevelChunkWithLightPacket(
            original.x(), original.z(), rebuilt, original.lightData()
        );
    }

    private void applyChunkData(FFChunkData data, LevelChunk chunk) {
        assert data.chunk == null;
        data.chunk = chunk;
        if(!data.prefilled) {
            BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
            UpdateCounter.updated(data.hiddenState.size() * 16);
            ++skipSetBlockStateCheck;
            try {
                for(var entry : data.hiddenState.int2ObjectEntrySet()) {
                    if(entry.getValue() == fillState) continue;
                    chunk.setBlockState(Packed.unpackChunkLocal(entry.getIntKey(), tempPos), fillState);
                }
            } finally { --skipSetBlockStateCheck; }
        }

        markChunkDirty(chunk);
    }

    private void applyUpdateResult(ChunkUpdateResult result) {
        FFChunkData data = result.data;
        LevelChunk chunk = data.chunk;
        for(Direction d : Direction.Plane.HORIZONTAL) {
            int x = data.x+ d.getStepX(), z = data.z + d.getStepZ();
            addPendingUpdate(x, z, result.nearbyPending.getByDirection(d));
        }

        UpdateCounter.updated(result.restorePoses.size());
        BlockPos.MutableBlockPos tempPos = new BlockPos.MutableBlockPos();
        if(chunk != null) {
            ++skipSetBlockStateCheck;
            try {
                for (var entry : result.restorePoses.int2ObjectEntrySet()) {
                    BlockState state = entry.getValue();
                    if (state == fillState) continue;
                    chunk.setBlockState(Packed.unpackChunkLocal(entry.getIntKey(), tempPos), state);
                }
            } finally { --skipSetBlockStateCheck; }
            markChunkDirty(chunk);
        }

        if(result.data.pendedChanges != null) scheduleUpdate(data);
    }

    private void addPending(FFChunkData data, PendedChanges changes) {
        data.addPendedChanges(changes);
        scheduleUpdate(data);
    }

    private void addPendingUpdate(FFChunkData data, IntCollection poses) {
        if(poses.isEmpty()) return;
        data.addPendedChanges(PendedChanges.notifyUpdate(poses));
        scheduleUpdate(data);
    }

    private void addPendingUpdate(int x, int z, IntCollection poses) {
        FFChunkData data = chunkData.get(x, z);
        if(data == null) return;
        addPendingUpdate(data, poses);
    }

    private boolean addPendingUpdate(int x, int z, BlockPos pos) {
        FFChunkData data = chunkData.get(x, z);
        if(data == null) return false;
        data.addPendedChanges(PendedChanges.notifyUpdate(Packed.packChunkLocal(pos)));
        scheduleUpdate(data);
        return true;
    }

    private boolean addPendingUpdate(BlockPos pos) {
        int x = Packed.getSectionCoord(pos.getX());
        int z = Packed.getSectionCoord(pos.getZ());
        return addPendingUpdate(x, z, pos);
    }

    private void onChunkLoad(@NonNull LevelChunk chunk) {
        if (chunk.getLevel() != Minecraft.getInstance().level) return;
        FFChunkData data = chunkData.get(chunk.getPos());
        if (data != null && data.chunk == null) {
            applyChunkData(data, chunk);
            int rx = data.x, rz = data.z;
            for(Direction direction : Direction.Plane.HORIZONTAL) {
                int x = rx + direction.getStepX(), z = rz + direction.getStepZ();
                addPendingUpdate(x, z, data.nearbyPending.getByDirection(direction));
            }
            scheduleUpdate(data);
        }
        else scheduleInit(chunk);
    }

    private void scheduleInit(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        taskInstance.scheduleTask(pos.x(), pos.z(), callback -> prepareInit(chunk, callback))
            .exceptionally(_->{
                chunkData.remove(pos);
                return null;
            });
    }

    private void scheduleInit(ChunkSnapshot snapshot, ClientLevel checkLevel,
                              ClientboundLevelChunkWithLightPacket packet,
                              Consumer<ClientboundLevelChunkWithLightPacket> further) {
        if(checkLevel != Minecraft.getInstance().level || closed) return;
        taskInstance.scheduleTask(snapshot.x, snapshot.z,
                callback -> prepareInit(snapshot, null, packet, further, callback))
            .whenComplete((_, t)->{
                if(t != null) {
                    chunkData.remove(snapshot.x, snapshot.z);
                    further.accept(packet);
                }
            });
    }

    private void scheduleUpdate(FFChunkData data) {
        if(!taskInstance.hasDelayedTask(data.x, data.z) && data.chunk != null)
            taskInstance.scheduleTask(data.x, data.z, callback -> prepareUpdate(data, callback));
    }

    private void prepareUpdate(FFChunkData data, ChunkedTaskInstance.DelayedCallback callback) {
        final int bottomY = this.bottomY, topY = this.topY;
        if(data.pendedChanges instanceof ArrayList<PendedChanges> updateSeeds) {
            data.pendedChanges = null;
            callback.task = () -> {
                ChunkUpdateResult result = updateChunk(data, bottomY, topY, updateSeeds);
                return () -> {
                    applyUpdateResult(result);
                    return ChunkedTaskInstance.CallbackStatus.CONTINUE;
                };
            };
        }
    }

    private void prepareInit(LevelChunk chunk, ChunkedTaskInstance.DelayedCallback callback) {
        // 区块快照必须在主线程完成，异步任务只读快照
        ChunkSnapshot snapshot = ChunkSnapshot.of(chunk);
        UpdateCounter.updated((topY - bottomY) * 16); // 1/16 per block
        prepareInit(snapshot, chunk, null, null, callback);
    }

    private void prepareInit(ChunkSnapshot snapshot, @Nullable LevelChunk chunk,
                             @Nullable ClientboundLevelChunkWithLightPacket packet,
                             @Nullable Consumer<ClientboundLevelChunkWithLightPacket> further,
                             ChunkedTaskInstance.DelayedCallback callback) {
        final int bottomY = this.bottomY, topY = this.topY;
        BlockState fillState = this.fillState;
        FFChunkData data = new FFChunkData(snapshot.x, snapshot.z);
        data.prefilled = packet != null;
        chunkData.put(data.x, data.z, data);
        IntCollection[] nearbyPending = new IntCollection[4];
        for(Direction direction : Direction.Plane.HORIZONTAL) {
            int x = data.x + direction.getStepX(), z = data.z + direction.getStepZ();
            int i = directionIndex(direction);
            if(chunkData.get(x, z) instanceof FFChunkData nearbyData) {
                Direction opposite = direction.getOpposite();
                synchronized (nearbyData.nearbyPending) {
                    nearbyData.taken.taken[directionIndex(opposite)] = true;
                    nearbyPending[i] = nearbyData.nearbyPending.getByDirection(opposite);
                }
            }
            else nearbyPending[i] = null;
        }
        callback.task = () -> {
            initChunk(data, snapshot, nearbyPending, bottomY, topY, fillState, data.prefilled);
            ClientboundLevelChunkWithLightPacket rebuilt = packet == null ? null : rebuildPacket(packet, snapshot);
            return () -> {
                if (rebuilt != null && further != null) further.accept(rebuilt);
                else if (chunk != null) onChunkLoad(chunk);
                return ChunkedTaskInstance.CallbackStatus.CONTINUE;
            };
        };
    }

    private static int directionIndex(Direction direction) {
        return switch (direction) {
            case WEST -> 0;
            case NORTH -> 1;
            case EAST -> 2;
            case SOUTH -> 3;
            default -> -1;
        };
    }

    private boolean exposeEntityEyePos(EntityTimeEntry entry) {
        if(entry.entity.isRemoved()) return true;
        if(entry.entity.level() != Minecraft.getInstance().level) return true;
        if(FakeFill.noExposeEntityList.contains(entry.entity.getType())) return true;
		if (entry.entity instanceof LivingEntity livingEntity) {
            if(livingEntity instanceof Player player && player.gameMode() == GameType.SPECTATOR) return true;
            if(livingEntity.hurtTime > 0) {
                entry.t = 0;
                return false;
            }
            else if(++entry.t < 20) return false;
		} else {
			if (FakeFill.exposeOnlyLivingEntities.getBooleanValue()) return true;
		}
        Vec3 eyePos = entry.entity.getEyePosition();
        BlockPos blockPos = BlockPos.containing(eyePos);
        if(!chunkData.containsKey(Packed.getSectionCoord(blockPos.getX()), Packed.getSectionCoord(blockPos.getZ()))) return false;
        return addPendingUpdate(blockPos);
    }

    private void setYRange(ClientLevel level) {
        bottomY = level.getMinY();
        topY = bottomY + level.getHeight();
    }

    private void init(ClientLevel level) {
        setYRange(level);
        for(Entity entity : ((LevelAccessor)level).invokeGetEntities().getAll())
            entitiesPendingCheck.add(new EntityTimeEntry(entity));
        for(LevelChunk chunk : DataUtils.loadedChunks(level)) onChunkLoad(chunk);
    }

    private void restoreChunks() {
        for (var data : chunkData.values()) data.restore(this);
        chunkData.clear();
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

    // 工作线程执行的方法设为 static 比较安全？
    private static void flood(ChunkLocalLinkedOpenHashSet floodSeeds, @Nullable NearbyPending newPending, FFChunkData data, int bottomY, int topY,
                              @Nullable ChunkLocalOpenHashMap<BlockState> floodResult) {
        var hiddenState = data.hiddenState;
        synchronized (data.nearbyPending) {
            data.nearbyPending.copyTaken(data.taken);
            while (!floodSeeds.isEmpty()) {
                int packedPos = floodSeeds.removeFirstInt();
                BlockState oldState = hiddenState.remove(packedPos);
                if(oldState == null) continue;
                if(floodResult != null) floodResult.put(packedPos, oldState);
                int x = Packed.unpackChunkLocalX(packedPos);
                int y = Packed.unpackChunkLocalY(packedPos);
                int z = Packed.unpackChunkLocalZ(packedPos);
                class Helper {
                    static void add(Direction direction, @Nullable NearbyPending pending1, NearbyPending pending2, int x, int y, int z) {
						if (pending1 != null) pending1.getByDirection(direction).add(x, y, z);
						pending2.getByDirection(direction).add(x, y, z);
                    }
                }
                if(x != 0) floodSeeds.add(x - 1, y, z);
                else Helper.add(Direction.WEST, newPending, data.nearbyPending, 15, y, z);
                if(x != 15) floodSeeds.add(x + 1, y, z);
                else Helper.add(Direction.EAST, newPending, data.nearbyPending, 0, y, z);
                if(y != bottomY) floodSeeds.add(x, y - 1, z);
                if(y + 1 != topY) floodSeeds.add(x, y + 1, z);
                if(z != 0) floodSeeds.add(x, y, z - 1);
                else Helper.add(Direction.NORTH, newPending, data.nearbyPending, x, y, 15);
                if(z != 15) floodSeeds.add(x, y, z + 1);
                else Helper.add(Direction.SOUTH, newPending, data.nearbyPending, x, y, 0);
            }
        }
    }

    private static void initChunk(FFChunkData data, ChunkSnapshot snapshot, IntCollection[] nearbyPending,
                                  int bottomY, int topY, BlockState fillState, boolean fillSections) {
        var hiddenState = data.hiddenState;
        ChunkLocalLinkedOpenHashSet floodSeeds = new ChunkLocalLinkedOpenHashSet();
        for(int y = bottomY; y < topY; ++y) {
            int sectionIndex = ((y - bottomY)>> 4);
            LevelChunkSection section = snapshot.sections()[sectionIndex];
            int localY = y & 15;
            for(int z = 0; z < 16; ++z) {
                for(int x = 0; x < 16; ++x) {
                    BlockState state = section.getBlockState(x, localY, z);
                    if(state.isSolidRender()) continue;
                    int packedPos = Packed.packChunkLocal(x, y, z);
                    hiddenState.put(packedPos, state.hasBlockEntity() ? fillState : state);
                    if(y == bottomY || y == topY - 1) floodSeeds.add(packedPos);
                }
            }
        }
        for(var collection : nearbyPending) {
            if(collection != null)
                floodSeeds.addAll(collection);
        }
        flood(floodSeeds, null, data, bottomY, topY, null);
        if(fillSections) {
            for(var entry : hiddenState.int2ObjectEntrySet()) {
                BlockState oldState = entry.getValue();
                if(oldState == fillState) continue;
                int packedPos = entry.getIntKey();
                int x = Packed.unpackChunkLocalX(packedPos);
                int y = Packed.unpackChunkLocalY(packedPos);
                int z = Packed.unpackChunkLocalZ(packedPos);
                snapshot.sections()[((y - bottomY) >> 4)].setBlockState(x, y & 15, z, fillState);
            }
        }
        // 未预填充时，setBlockState 在主线程中执行
    }

    private static ChunkUpdateResult updateChunk(FFChunkData chunkData, int bottomY, int topY, ArrayList<PendedChanges> pendedChanges) {
        ChunkUpdateResult result = new ChunkUpdateResult(chunkData);
        ChunkLocalLinkedOpenHashSet floodSeeds = new ChunkLocalLinkedOpenHashSet();
        for(var change : pendedChanges) change.apply(chunkData, floodSeeds::add);
        flood(floodSeeds, result.nearbyPending, chunkData, bottomY, topY, result.restorePoses);
        return result;
    }

    private interface PendedChanges {
        void apply(FFChunkData data, IntConsumer updateScheduler);
        static PendedChanges notifyUpdate(int pos) {
            return (_, scheduler) -> scheduler.accept(pos);
        }
        static PendedChanges notifyUpdate(IntIterable seeds) {
            return (_, scheduler) -> seeds.forEach(scheduler);
        }
    }

    static class NearbyTaken { boolean[] taken = new boolean[4]; }

    // 异步更新任务认为相邻区块中需要更新的位置，字段名命名方式为negative/positive+x/z
    static class NearbyPending {
        private final ChunkLocalOpenHashSet[] pending = new ChunkLocalOpenHashSet[4];

        NearbyPending() {
            for(int i = 0; i < 4; ++i)
                pending[i] = new ChunkLocalOpenHashSet();
        }

        ChunkLocalOpenHashSet getByDirection(Direction direction) {
            return pending[directionIndex(direction)];
        }

        void copyTaken(NearbyTaken taken) {
            for(int i = 0; i < 4; ++i) {
                if(!taken.taken[i]) continue;
                pending[i] = new ChunkLocalOpenHashSet(pending[i]);
                taken.taken[i] = false;
            }
        }
    }

    // 异步更新任务的结果，包括当前区块需要恢复的方块和相邻区块需要检测打开的方块坐标
    private record ChunkUpdateResult(FFChunkData data,NearbyPending nearbyPending, ChunkLocalOpenHashMap<BlockState> restorePoses) {
        ChunkUpdateResult(FFChunkData data) { this(data, new NearbyPending(), new ChunkLocalOpenHashMap<>()); }
    }
    // 主线程创建的区块 section 快照，异步任务只能读取它，不能访问 LevelChunk
    private record ChunkSnapshot(int x, int z, LevelChunkSection[] sections) {
        static ChunkSnapshot of(LevelChunk chunk) {
            LevelChunkSection[] source = chunk.getSections();
            LevelChunkSection[] sections = new LevelChunkSection[source.length];
            for(int i = 0; i < source.length; ++i) sections[i] = source[i].copy();
            ChunkPos pos = chunk.getPos();
            return new ChunkSnapshot(pos.x(), pos.z(), sections);
        }
    }

    private static class EntityTimeEntry {
        final Entity entity;
        int t = 0;

		private EntityTimeEntry(Entity entity) {
			this.entity = entity;
		}
    }

    private static class FFChunkData {
        /** 被填充位置 -> 原来的方块状态。 */
        final ChunkLocalOpenHashMap<BlockState> hiddenState = new ChunkLocalOpenHashMap<>();
        final NearbyPending nearbyPending = new NearbyPending();
        final NearbyTaken taken = new NearbyTaken();
        final int x, z;
        LevelChunk chunk;
        boolean prefilled = false;
        ArrayList<PendedChanges> pendedChanges = null;

		private FFChunkData(int x, int z) { this.x = x; this.z = z; }

		void addPendedChanges(PendedChanges changes) {
            if(pendedChanges == null) pendedChanges = new ArrayList<>();
            pendedChanges.add(changes);
        }

        void restore(FakeFillRunner instance) {
            if(chunk == null) return;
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
