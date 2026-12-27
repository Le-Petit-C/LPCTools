package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.UpdateTimer;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

import java.util.concurrent.CompletableFuture;

class RenderPreparer {
	private final RenderInstance parent;
	private final ShapeRefList emptyChangeList = new ShapeRefList();
	// assert (prepareMarker == null) == (prepareRunner == null)
	private CompletableFuture<Void> prepareMarker, prepareRunner;
	private Long2ObjectOpenHashMap<ShapeRefList> changes;
	private Vec3 cameraPos;
	private LimitedHeap<OctreeNode> taskHeap;

	public RenderPreparer(RenderInstance parent) { this.parent = parent; }

	void joinPrepare() {
		if(prepareMarker != null) {
			if(prepareMarker.complete(null)) {
				try (var _ = UpdateTimer.pushTimer()) {
					prepareRunner.cancel(false);
					runPrepare();
				}
			}
			else prepareRunner.join();
			prepareMarker = prepareRunner = null;
		}
	}

	void startPrepare(Long2ObjectOpenHashMap<ShapeRefList> changes, Vec3 cameraPos, LimitedHeap<OctreeNode> taskHeap) {
		joinPrepare();
		this.changes = changes;
		this.cameraPos = cameraPos;
		this.taskHeap = taskHeap;
		var marker = prepareMarker = new CompletableFuture<>();
		prepareRunner = CompletableFuture.runAsync(()->prepareAsyncThread(marker), Util.backgroundExecutor());
	}

	private void prepareAsyncThread(CompletableFuture<Void> marker) { if(marker.complete(null)) runPrepare(); }

	private void runPrepare() {
		Long2ObjectOpenHashMap<ShapeRefList> changes = this.changes;
		Vec3 cameraPos = this.cameraPos;
		LimitedHeap<OctreeNode> taskHeap = this.taskHeap;
		for(var entry : parent.renderOctrees.long2ObjectEntrySet()) {
			ShapeRefList changeList = changes.remove(entry.getLongKey());
			if(changeList == null) changeList = emptyChangeList;
			entry.getValue().prepare(cameraPos, changeList, 0, changeList.size(), taskHeap, false);
		}
		for(var entry : changes.long2ObjectEntrySet()) {
			long key = entry.getLongKey();
			ShapeRefList changeList = entry.getValue();
			OctreeLeaf node = createLeaf(key);
			parent.renderOctrees.put(key, node);
			node.prepare(cameraPos, changeList, 0, changeList.size(), taskHeap, false);
		}
	}

	private @NonNull OctreeLeaf createLeaf(long key) {
		int startX = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionX(key));
		int startY = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionY(key));
		int startZ = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionZ(key));
		int side = InstanceUtils.renderRegionSideLength;
		int halfSide = side >> 1;
		Vec3 basepoint = new Vec3(startX + halfSide, startY + halfSide, startZ + halfSide);
		return new OctreeLeaf(parent, new RootNodeRef(parent, key), basepoint, startX, startY, startZ, side);
	}

	record RootNodeRef(RenderInstance instance, long key) implements OctreeNode.NodeRef {
		@Override public void setNode(OctreeNode node) {
			if (node == null) {
				instance.enqueueEncoderTask(_ -> {
					//noinspection resource
					instance.renderOctrees.remove(key);
					return 0;
				});
			}
			else instance.renderOctrees.put(key, node);
		}

		@Override public void notifyChanged() {}
	}
}
