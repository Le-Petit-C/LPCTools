package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import lpctools.generic.UpdateTimer;
import lpctools.generic.async.AsyncUtils;
import lpctools.generic.async.TaskPriority;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

class RenderPreparer {
	private final RenderInstance parent;
	private final ShapeRefList emptyChangeList = new ShapeRefList();
	// 根节点按 L1 距离由远到近排好的顺序（复用，避免每帧分配）
	private final ArrayList<OctreeNode> sortedRoots = new ArrayList<>();
	// prepare 期间请求删除的空根节点。不能等受每帧预算限制的 EncoderTask 再删：
	// 在被删前，旧的空根仍可能接收新形状，之后删除任务会把已经复用的根节点的映射删掉。
	private final LongOpenHashSet rootRemovals = new LongOpenHashSet();
	// assert (prepareMarker == null) == (prepareRunner == null)
	private AtomicBoolean prepareMarker;
	private CompletableFuture<Void> prepareRunner;
	private Long2ObjectOpenHashMap<ShapeRefList> changes;
	private Vec3 cameraPos;
	private Frustum frustum;
	private LimitedHeap<OctreeNode> taskHeap;
	private double moveSpeed;

	public RenderPreparer(RenderInstance parent) { this.parent = parent; }

	ArrayList<OctreeNode> joinPrepare() {
		if(prepareMarker != null) {
			if(prepareMarker.getAndSet(false)) {
				try (var _ = UpdateTimer.pushTimer()) {
					prepareRunner.cancel(false);
					runPrepare(sortedRoots);
				}
			}
			else prepareRunner.join();
			prepareMarker = null;
			prepareRunner = null;
		}
		return sortedRoots;
	}

	void startPrepare(Long2ObjectOpenHashMap<ShapeRefList> changes, Vec3 cameraPos, double moveSpeed, Frustum frustum, LimitedHeap<OctreeNode> taskHeap) {
		joinPrepare();
		this.changes = changes;
		this.cameraPos = cameraPos;
		this.moveSpeed = moveSpeed;
		this.taskHeap = taskHeap;
		var marker = prepareMarker = new AtomicBoolean(true);
		this.frustum = frustum;
		prepareRunner = AsyncUtils.runAsync(()->prepareAsyncThread(marker), TaskPriority.RENDER_PREPARE);
	}

	private void prepareAsyncThread(AtomicBoolean marker) { if(marker.getAndSet(false)) runPrepare(sortedRoots); }

	private void runPrepare(ArrayList<OctreeNode> sortedRoots) {
		Long2ObjectOpenHashMap<ShapeRefList> changes = this.changes;
		Vec3 cameraPos = this.cameraPos;
		Frustum frustum = this.frustum;
		LimitedHeap<OctreeNode> taskHeap = this.taskHeap;
		double moveSpeed = this.moveSpeed;

		sortedRoots.clear();
		try {
			for(var entry : parent.renderOctrees.long2ObjectEntrySet()) {
				long key = entry.getLongKey();
				ShapeRefList changeList = changes.remove(key);
				if(changeList == null) changeList = emptyChangeList;
				OctreeNode node = entry.getValue();
				boolean visible = node.isVisible(frustum);
				node.prepare(cameraPos, moveSpeed, frustum, visible, changeList, 0, changeList.size(), taskHeap, false);
				if(visible && !rootRemovals.contains(key)) sortedRoots.add(node);
			}
			for(var entry : changes.long2ObjectEntrySet()) {
				long key = entry.getLongKey();
				ShapeRefList changeList = entry.getValue();
				OctreeLeaf node = createLeaf(key);
				parent.renderOctrees.put(key, node);
				boolean visible = node.isVisible(frustum);
				node.prepare(cameraPos, moveSpeed, frustum, visible, changeList, 0, changeList.size(), taskHeap, false);
				if(visible && !rootRemovals.contains(key)) sortedRoots.add(node);
			}
			parent.renderOctrees.keySet().removeAll(rootRemovals);
		} finally {
			rootRemovals.clear();
		}
		sortedRoots.sort((a, b)->Double.compare(manhattanToBox(b, cameraPos), manhattanToBox(a, cameraPos)));
	}

	private @NonNull OctreeLeaf createLeaf(long key) {
		int startX = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionX(key));
		int startY = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionY(key));
		int startZ = InstanceUtils.regionCoord2BlockCoord(InstanceUtils.unpackRegionZ(key));
		int side = InstanceUtils.renderRegionSideLength;
		int halfSide = side >> 1;
		Vec3 basepoint = new Vec3(startX + halfSide, startY + halfSide, startZ + halfSide);
		return new OctreeLeaf(parent, new RootNodeRef(parent, this, key), basepoint, startX, startY, startZ, side);
	}

	record RootNodeRef(RenderInstance instance, RenderPreparer preparer, long key) implements OctreeNode.NodeRef {
		@Override public void setNode(@NonNull OctreeNode node) { instance.renderOctrees.put(key, node); }
		@Override public void removeNode() {
			// 不能立即改 renderOctrees：此时 runPrepare 有可能正在遍历它。
			preparer.rootRemovals.add(key);
		}

		@Override public void notifyChanged() {}
	}

	// 相机到节点包围盒的曼哈顿距离（只算盒外那段）
	private static double manhattanToBox(OctreeNode node, Vec3 pos) {
		return Math.abs(pos.x - Math.clamp(pos.x, node.startX, node.startX + node.side))
			+ Math.abs(pos.y - Math.clamp(pos.y, node.startY, node.startY + node.side))
			+ Math.abs(pos.z - Math.clamp(pos.z, node.startZ, node.startZ + node.side));
	}
}
