package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

class RenderPreparer implements Runnable {
	private final RenderInstance2 parent;
	private final ShapeRefList emptyChangeList = new ShapeRefList();
	private Long2ObjectOpenHashMap<ShapeRefList> changes;
	private LimitedHeap<OctreeNode> taskHeap;
	private Vec3 cameraPos;

	public RenderPreparer(RenderInstance2 parent) { this.parent = parent; }

	Runnable initPrepare(Long2ObjectOpenHashMap<ShapeRefList> changes, Vec3 cameraPos, LimitedHeap<OctreeNode> taskHeap) {
		this.changes = changes;
		this.cameraPos = cameraPos;
		this.taskHeap = taskHeap;
		return this;
	}

	@Override public void run() {
		Long2ObjectOpenHashMap<ShapeRefList> changes = this.changes;
		Vec3 cameraPos = this.cameraPos;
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

	record RootNodeRef(RenderInstance2 instance, long key) implements OctreeNode.NodeRef {
		@Override public void setNode(OctreeNode node) {
			if (node == null) {
				//noinspection resource
				instance.enqueueEncoderTask(_ -> instance.renderOctrees.remove(key));
			}
			else instance.renderOctrees.put(key, node);
		}

		@Override public void notifyChanged() {}
	}
}
