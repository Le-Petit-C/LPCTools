package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.systems.CommandEncoder;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.render.IVertex;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

class RenderPreparer implements Runnable {
	private final RenderInstance2 parent;
	private Long2ObjectOpenHashMap<ShapeRefList> changes;
	private final ShapeRefList emptyChangeList = new ShapeRefList();
	private Vec3 cameraPos;

	public RenderPreparer(RenderInstance2 parent) { this.parent = parent; }

	Runnable initPrepare(Long2ObjectOpenHashMap<ShapeRefList> changes, Vec3 cameraPos) {
		this.changes = changes;
		this.cameraPos = cameraPos;
		return this;
	}

	@Override public void run() {
		Long2ObjectOpenHashMap<ShapeRefList> changes = this.changes;
		Vec3 cameraPos = this.cameraPos;
		LimitedHeap<OctreeNode<?>> heap = new LimitedHeap<>();
		for(var entry : parent.renderOctrees.long2ObjectEntrySet()) {
			ShapeRefList changeList = changes.remove(entry.getLongKey());
			if(changeList == null) changeList = emptyChangeList;
			entry.getValue().prepare(cameraPos, changeList, 0, changeList.size(), heap);
		}
		for(var entry : changes.long2ObjectEntrySet()) {
			long key = entry.getLongKey();
			ShapeRefList changeList = entry.getValue();
			int startX = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionX(key));
			int startY = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionY(key));
			int startZ = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionZ(key));
			int side = InstanceUtils.renderRegionSideLength;
			int halfSide = side >> 1;
			Vec3 basepoint = new Vec3(startX + halfSide, startY + halfSide, startZ + halfSide);
			OctreeLeaf<?> node = new OctreeLeaf<>(parent, new RootNodeRef<>(parent, key), basepoint, startX, startY, startZ, side);
			parent.renderOctrees.put(key, node);
			node.prepare(cameraPos, changeList, 0, changeList.size(), heap);
		}
		heap.pourOut((priority, node) -> {
			Consumer<CommandEncoder> task = node.prepareUpdate(cameraPos).get();// 异步：排序 + 建字节缓冲
			parent.enqueueEncoderTask(task);// 主线程：上传
		});
	}

	static class RootNodeRef<T extends IVertex> implements OctreeNode.NodeRef<T> {
		final RenderInstance2 instance;
		final long key;

		RootNodeRef(RenderInstance2 instance, long key) {
			this.instance = instance;
			this.key = key;
		}

		@Override public void setNode(OctreeNode<T> node) { instance.renderOctrees.put(key, node); }
		@Override public void notifyChanged() {}
	}
}
