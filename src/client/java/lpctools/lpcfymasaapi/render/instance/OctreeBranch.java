package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import lpctools.lpcfymasaapi.render.IVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Supplier;

// TODO shapeCount
class OctreeBranch<T extends IVertex> extends OctreeNode<T> {
	final OctreeNode<?>[] subNodes = new OctreeNode[8];
	final int[] renderOrder = new int[8];
	int renderCount = 0;
	boolean shouldUpdateStatistics = false;
	int shapeCount = 0;
	boolean thisHasRunningTask;
	int subRunningTaskCount;

	OctreeBranch(RenderInstance2 instance, NodeRef<T> thisRef, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		super(instance, thisRef, basePoint, startX, startY, startZ, side);
		int halfSide = side >> 1;
		Arrays.setAll(subNodes, i -> new OctreeLeaf<>(
			renderInstance, new BranchSubNodeRef(i), basePoint,
			startX + (((i & 1) == 0) ? 0 : halfSide),
			startY + (((i & 2) == 0) ? 0 : halfSide),
			startZ + (((i & 4) == 0) ? 0 : halfSide),
			halfSide
		));
		Arrays.setAll(renderOrder, i -> i);
		// 8 个子节点在构造时就全部建好了，所以固定画 8 个（空叶子自己会跳过）
		renderCount = 8;
	}

	static int subNodeIndex(boolean x, boolean y, boolean z) {
		return (x ? 1 : 0) | (y ? 2 : 0) | (z ? 4 : 0);
	}

	/**
	 * 返回包含坐标点 (x, y, z) 的子节点下标（0~7）。
	 * <p>下标按位编码：bit0=+X、bit1=+Y、bit2=+Z（坐标落在分割面上时归入正半区）。
	 *
	 * <p><b>调用约定：</b>调用方必须保证该点落在本节点范围内（{@code isIn(x, y, z)}）；
	 * 本方法不做越界检查，点越界时返回的下标无意义。
	 */
	int subNodeIndex(double x, double y, double z) {
		int halfSide = side >> 1;
		return subNodeIndex(x >= startX + halfSide, y >= startY + halfSide, z >= startZ + halfSide);
	}

	@Override public void render(RenderPass renderPass, Vec3 cameraPos) {
		for(int i = 0; i < renderCount; ++i)
			subNodes[renderOrder[i]].render(renderPass, cameraPos);
	}

	@Override protected boolean hasRunningTask() { return subRunningTaskCount > 0 || thisHasRunningTask; }

	@Override protected int shapeCount() {
		tryUpdateStatistics();
		return shapeCount;
	}

	@Override public void prepare(Vec3 cameraPos
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<OctreeNode<T>> taskHeap) {
		if(hasRunningTask()) return;
		updateDistanceCache(cameraPos);
		if(shapeCount() < InstanceUtils.mergeLimit(cameraPos, this)) {
			taskHeap.add(1, this);
		}
		else {
			for(int i : renderOrder) {
				var container = subNodes[i];
				var node = container.getNode();
				if(node != null) node.prepare(container, cameraPos, taskHeap);
				// TODO 更新 renderOrder
			}
		}
	}

	@Override public Supplier<Consumer<CommandEncoder>> prepareUpdate(Vec3 cameraPos) {
		// Branch 触发了 prepareUpdate 只能是触发了 merge 的情况
		OctreeLeaf newOne = new OctreeLeaf(parent, basePoint, startX, startY, startZ, side);
		for(var sub : subNodes) {
			var node = sub.getNode();
			if(node != null) {

			}
		}
		return null;
	}

	private void tryUpdateStatistics() {
		if(!shouldUpdateStatistics) return;
		shapeCount = 0;
		for(OctreeNode<?> node : subNodes) {
			shapeCount += node.shapeCount();
		}
	}

	private class BranchSubNodeRef implements NodeRef<T> {
		final int index;
		BranchSubNodeRef(int index) { this.index = index; }

		@Override public void setNode(OctreeNode<T> node) { subNodes[index] = node; }
		@Override public void notifyChanged() { shouldUpdateStatistics = true; }
		@Override public RenderInstance2 getInstance() { return thisRef.getInstance(); }
	}
}
