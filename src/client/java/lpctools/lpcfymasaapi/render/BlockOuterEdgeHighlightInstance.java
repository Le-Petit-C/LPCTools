package lpctools.lpcfymasaapi.render;

import it.unimi.dsi.fastutil.ints.*;
import it.unimi.dsi.fastutil.longs.*;
import lpctools.compact.derived.ShapeList;
import lpctools.generic.ChunkedTaskInstance;
import lpctools.generic.UpdateCounter;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.translucentShapes.Quad;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeRegister;
import lpctools.util.ChunkedUtils;
import lpctools.util.DataUtils;
import lpctools.util.Packed;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.apache.commons.lang3.mutable.MutableInt;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import static lpctools.tools.ToolUtils.*;

public class BlockOuterEdgeHighlightInstance implements AutoCloseable, ClientLevelEvents.AfterClientLevelChange, Registries.BetweenRenderFrames {
    private final ChunkedTaskInstance taskInstance = new ChunkedTaskInstance(-2);
    
    // 为方便清理操作，给markedPoses分块，区块坐标->区块local坐标->颜色
    private final Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<MutableInt>> markedPoses = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<IntOpenHashSet> renderingPoses = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<IntOpenHashSet> posesNeedToUpdateRender = new Long2ObjectOpenHashMap<>();
    private Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<ShapeReference[]>> posQuads = new Long2ObjectOpenHashMap<>();
    
    private ShapeRegister<Quad> shapeRegister = Quad.register(true);
    
    private boolean useCullFace;
    private @Nullable ShapeList shapeList;
    
    private record TaskResult(@NotNull Int2ObjectOpenHashMap<MutableInt> markedPoses, IntOpenHashSet shownPoses, IntOpenHashSet posesNeedToUpdate){}
    
    public BlockOuterEdgeHighlightInstance() { registerAll(true); }
    
    public void setUseCullFace(boolean useCullFace) {
        this.useCullFace = useCullFace;
        reshapesAsync();
    }
    
    public void setRenderXRays(boolean xRays) {
        shapeRegister = Quad.register(xRays);
        reshapesAsync();
    }
    
    public void setRangeLimit(ShapeList shapeList) {
        this.shapeList = shapeList;
        reshapesAsync();
    }
    
    public boolean isEmpty() { return markedPoses.isEmpty() && taskInstance.isEmpty(); }
    public boolean containsKey(long packedBlockPos) { return ChunkedUtils.chunkedContainsKey(markedPoses, packedBlockPos); }
    public boolean containsKey(BlockPos pos) { return ChunkedUtils.chunkedContainsKey(markedPoses, pos.getX(), pos.getY(), pos.getZ()); }
    
    // 清理超出距离的区块
    public void clearChunksOutOfRange(double chunkedCamX, double chunkedCamZ, double chunkedDistanceSquared) {
        taskInstance.clearTasksOutOfRange(chunkedCamX, chunkedCamZ, chunkedDistanceSquared);
        clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkedDistanceSquared, markedPoses, Int2ObjectOpenHashMap::isEmpty, null);
        clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkedDistanceSquared, renderingPoses, IntOpenHashSet::isEmpty, null);
        clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkedDistanceSquared, posesNeedToUpdateRender, IntOpenHashSet::isEmpty, null);
        clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkedDistanceSquared, posQuads, Int2ObjectOpenHashMap::isEmpty, quads->clearQuads(quads.values()));
    }

    public void clearData() {
        taskInstance.clearTasks();
        new ShapeClearTask(posQuads);
        posQuads = new Long2ObjectOpenHashMap<>();
        posesNeedToUpdateRender.clear();
        renderingPoses.clear();
        markedPoses.clear();
    }
    
    public void mark(int x, int y, int z, @Nullable MutableInt color) {
        boolean oldChanged;
        if(color == null) {
            oldChanged = ChunkedUtils.chunkedRemove(renderingPoses, x, y, z);
            ChunkedUtils.chunkedRemoveKey(markedPoses, x, y, z);
        }
        else {
            oldChanged = (shapeList == null || shapeList.testPos(x, y, z)) && ChunkedUtils.chunkedAdd(renderingPoses, x, y, z);
            ChunkedUtils.chunkedPut(markedPoses, x, y, z, color);
        }
        if(oldChanged || color != null) {
            ChunkedUtils.chunkedAdd(posesNeedToUpdateRender, x, y, z);
            for(var d : Direction.values())
                ChunkedUtils.chunkedAdd(posesNeedToUpdateRender, x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
        }
    }
    
    public void mark(long packedBlockPos, @Nullable MutableInt color) {
        mark(Packed.unpackBlockPosX(packedBlockPos), Packed.unpackBlockPosY(packedBlockPos), Packed.unpackBlockPosZ(packedBlockPos), color);
    }
    
    public void mark(BlockPos pos, @Nullable MutableInt color) { mark(pos.getX(), pos.getY(), pos.getZ(), color); }
    
    public void resetChunk(long packedChunkPos, Int2ObjectOpenHashMap<MutableInt> markedPoses) {
        taskInstance.scheduleTask(packedChunkPos, callback->{
            var basePosesNeedToUpdate = recordCollection(new IntOpenHashSet(), posQuads.get(packedChunkPos), Int2ObjectOpenHashMap::keySet);
            callback.task = ()->{
                TaskResult res = generateFullTaskResult(packedChunkPos, markedPoses, shapeList, basePosesNeedToUpdate);
                return ()->resetChunk(packedChunkPos, res);
            };
        });
    }
    
    public @Nullable Int2ObjectOpenHashMap<MutableInt> getChunkMarks(long packedChunkPos) {
        return markedPoses.get(packedChunkPos);
    }
    
    @Override public void close(){
        registerAll(false);
        clearData();
        taskInstance.close();
    }
    
    @Override public void afterLevelChange(@NonNull Minecraft mc, @NonNull ClientLevel world) {clearData();}
    
    @Override public void betweenFrames() {
        var camPos = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        double chunkedCamX = DataUtils.chunkedCoord(camPos.x);
        double chunkedCamZ = DataUtils.chunkedCoord(camPos.z);
        updatePosesNeedToUpdate(chunkedCamX, chunkedCamZ);
    }
    
    public void reshapesAsync() {
        LongOpenHashSet dataChunks = new LongOpenHashSet(markedPoses.keySet());
        dataChunks.removeAll(taskInstance.delayedTaskChunkPoses());
        for(long packedChunkPos : dataChunks) {
            taskInstance.scheduleTask(
                packedChunkPos,
                callback -> {
                    var recordedMarkedPoses = recordMap(new Int2ObjectOpenHashMap<>(), markedPoses.get(packedChunkPos));
                    callback.task = ()->()->{
                        resetChunk(packedChunkPos, recordedMarkedPoses);
                        return ChunkedTaskInstance.CallbackStatus.CONTINUE;
                    };
                }
            );
        }
    }
    
    // 更新某pos的渲染面状态
    private void updatePosRender(long packedBlockPos){
        UpdateCounter.updated();
        int x = BlockPos.getX(packedBlockPos);
        int y = BlockPos.getY(packedBlockPos);
        int z = BlockPos.getZ(packedBlockPos);
        ShapeReference[] old = ChunkedUtils.chunkedRemoveKey(posQuads, x, y, z);
        if(!ChunkedUtils.chunkedContains(renderingPoses, x, y, z)) {
            if(old != null) {
                for(var ref : old)
                    if(ref != null) ref.close();
            }
            return;
        }
        var colorSource = ChunkedUtils.chunkedGet(markedPoses, packedBlockPos);
        
        int color = colorSource.intValue();
        var quads = old == null ? new ShapeReference[Direction.values().length] : old;
        for(int i = 0; i < quads.length; ++i){
            if(quads[i] != null) {
                quads[i].close();
                quads[i] = null;
            }
        }
        class Temp{
            static final int[][] quadOffsets = new int[Direction.values().length][];
            static {
                quadOffsets[Direction.WEST .get3DDataValue()] = new int[]{Direction.WEST .get3DDataValue(),-1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 0};
                quadOffsets[Direction.EAST .get3DDataValue()] = new int[]{Direction.EAST .get3DDataValue(), 1, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1};
                quadOffsets[Direction.DOWN .get3DDataValue()] = new int[]{Direction.DOWN .get3DDataValue(), 0,-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
                quadOffsets[Direction.UP   .get3DDataValue()] = new int[]{Direction.UP   .get3DDataValue(), 0, 1, 0, 0, 1, 0, 0, 0, 1, 1, 0, 0};
                quadOffsets[Direction.NORTH.get3DDataValue()] = new int[]{Direction.NORTH.get3DDataValue(), 0, 0,-1, 0, 0, 0, 0, 1, 0, 1, 0, 0};
                quadOffsets[Direction.SOUTH.get3DDataValue()] = new int[]{Direction.SOUTH.get3DDataValue(), 0, 0, 1, 0, 0, 1, 1, 0, 0, 0, 1, 0};
            }
        }
        for(var o : Temp.quadOffsets){
            if(!ChunkedUtils.chunkedContains(renderingPoses, x + o[1], y + o[2], z + o[3]))
				//noinspection resource
				quads[o[0]] = shapeRegister.register(new Quad(x + o[4], y + o[5], z + o[6], o[7], o[8], o[9], o[10], o[11], o[12], color, useCullFace));
            else {
                Direction attachedDirection = Direction.from3DDataValue(o[0]);
                Direction oppositeDirection = attachedDirection.getOpposite();
                int oppositeIndex = oppositeDirection.get3DDataValue();
                long attachedBlockPos = BlockPos.offset(packedBlockPos, attachedDirection);
                var attached = ChunkedUtils.chunkedGet(posQuads, attachedBlockPos);
                if(attached != null && attached[oppositeIndex] != null) {
                    attached[oppositeIndex].close();
                    attached[oppositeIndex] = null;
                    boolean isEmpty = true;
                    for(var v : attached) {
                        if(v != null) {
                            isEmpty = false;
                            break;
                        }
                    }
                    if(isEmpty) ChunkedUtils.chunkedRemoveKey(posQuads, attachedBlockPos);
                }
            }
        }
		for (ShapeReference quad : quads) {
			if (quad != null) {
				ChunkedUtils.chunkedPut(posQuads, x, y, z, quads);
				break;
			}
		}
    }
    
    void clearQuads(Iterable<ShapeReference[]> quadSet) {
        for(var quads : quadSet){
            for(var quad : quads) {
                if (quad != null) {
                    quad.close();
                    UpdateCounter.updated();
                }
            }
        }
    }
    
    void updatePosesNeedToUpdate(double chunkedCamX, double chunkedCamZ) {
        if(UpdateCounter.isTired()) return;
        if(!posesNeedToUpdateRender.isEmpty()) {
            LongHeapPriorityQueue chunksNeedToUpdate = new LongHeapPriorityQueue(posesNeedToUpdateRender.keySet(),
                LongComparator.comparingDouble(packedChunkPos->{
                int x = Packed.unpackChunkPosX(packedChunkPos);
                int z = Packed.unpackChunkPosZ(packedChunkPos);
                return Mth.square(x - chunkedCamX) + Mth.square(z - chunkedCamZ);
            }));
            while(!chunksNeedToUpdate.isEmpty()){
                long packedChunkPos = chunksNeedToUpdate.firstLong();
                var chunkUpdates = posesNeedToUpdateRender.get(packedChunkPos);
                var it = chunkUpdates.iterator();
                while(it.hasNext()){
                    updatePosRender(Packed.packBlockPosFromChunkLocal(packedChunkPos, it.nextInt()));
                    it.remove();
                    if(!UpdateCounter.updated()) return;
                }
                posesNeedToUpdateRender.remove(chunksNeedToUpdate.dequeueLong());
            }
        }
    }
    
    TaskResult generateFullTaskResult(long packedChunkPos, Int2ObjectOpenHashMap<MutableInt> markedPoses, @Nullable ShapeList rangeLimit, IntOpenHashSet basePosesNeedToUpdate) {
        var taskResult = new TaskResult(markedPoses, new IntOpenHashSet(), basePosesNeedToUpdate);
        buildShownPoses(taskResult.shownPoses, rangeLimit, taskResult.markedPoses.keySet(), packedChunkPos);
        markEdgePoses(taskResult.shownPoses, taskResult.shownPoses, taskResult.posesNeedToUpdate);
        return taskResult;
    }
    
    void registerAll(boolean b){
        Registries.AFTER_CLIENT_LEVEL_CHANGE.register(this, b);
        Registries.BETWEEN_RENDER_FRAMES.register(this, b);
    }

    private record ShapeClearTask(Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<ShapeReference[]>> posQuads) implements Registries.BetweenRenderFrames {
        ShapeClearTask { Registries.BETWEEN_RENDER_FRAMES.register(this); }

        @Override public void betweenFrames() {
            while (!UpdateCounter.isTired() && !posQuads.isEmpty()) {
                var it = posQuads.long2ObjectEntrySet().iterator();
                var quadSet = it.next().getValue();
                it.remove();
                for(var quads : quadSet.values())
                    for(var ref : quads)
                        if(ref != null) ref.close();
                UpdateCounter.updated(quadSet.size() * 6);
            }
            if(posQuads.isEmpty()) Registries.BETWEEN_RENDER_FRAMES.unregister(this);
        }
    }
    
    private ChunkedTaskInstance.CallbackStatus resetChunk(long packedChunkPos, TaskResult res) {
        this.markedPoses.put(packedChunkPos, res.markedPoses);
        renderingPoses.put(packedChunkPos, res.shownPoses);
        posesNeedToUpdateRender.put(packedChunkPos, combineCollections(res.posesNeedToUpdate, posesNeedToUpdateRender.get(packedChunkPos)));
        return ChunkedTaskInstance.CallbackStatus.CONTINUE;
    }
    
    private static void buildShownPoses(IntOpenHashSet shownPoses, @Nullable ShapeList rangeLimit, IntSet chunkLocalMarkedPoses, long packedChunkPos) {
        int chunkBlockX = Packed.getBlockCoord(Packed.unpackChunkPosX(packedChunkPos));
        int chunkBlockZ = Packed.getBlockCoord(Packed.unpackChunkPosZ(packedChunkPos));
        var it = chunkLocalMarkedPoses.iterator();
        while (it.hasNext()) {
            int localPos = it.nextInt();
            int x = chunkBlockX + Packed.unpackChunkLocalX(localPos);
            int y = Packed.unpackChunkLocalY(localPos);
            int z = chunkBlockZ + Packed.unpackChunkLocalZ(localPos);
            if(rangeLimit == null || rangeLimit.testPos(x, y, z))
                shownPoses.add(localPos);
        }
    }
    
    static void markEdgePoses(IntSet poses, IntIterable posesToTest, IntOpenHashSet markedPoses) {
        var it = posesToTest.iterator();
        while(it.hasNext()){
            var pos = it.nextInt();
            int x = Packed.unpackChunkLocalX(pos);
            int y = Packed.unpackChunkLocalY(pos);
            int z = Packed.unpackChunkLocalZ(pos);
            for(var direction : Direction.values()){
                if(!poses.contains(Packed.packChunkLocal(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ()))){
                    markedPoses.add(pos);
                    break;
                }
            }
        }
    }
}
