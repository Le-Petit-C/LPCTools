package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;

// TODO shapeCount
class OctreeBranch<T extends IVertex> extends OctreeNode<T> {
	final OctreeNodeContainer[] subNodes = new OctreeNodeContainer[8];
	final int[] renderOrder = new int[8];
	@Nullable Shape[] shapesToAdd, shapesToRemove;
	int shapeCount = 0;

	OctreeBranch(OctreeNode<T> parent, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		super(parent, basePoint, startX, startY, startZ, side);
		Arrays.setAll(subNodes, _ -> new OctreeNodeContainer<>());
		Arrays.setAll(renderOrder, i -> i);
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

	OctreeNode<T> getOrCreate(int index) {
		OctreeNode<T> prev = subNodes[index].getNode();
		if (prev != null) return prev;
		int halfSide = side >> 1;
		subNodes[index].setNode(new OctreeLeaf(this, basePoint,
			startX + ((index & 1) != 0 ? halfSide : 0),
			startY + ((index & 2) != 0 ? halfSide : 0),
			startZ + ((index & 4) != 0 ? halfSide : 0),
			halfSide));
		return subNodes[index].getNode();
	}

	@Override public void render(Vec3 cameraPos) {
		for (OctreeNodeContainer<T> nodeContainer : subNodes) {
			var node = nodeContainer.getNode();
			if (node != null) node.render(cameraPos);
		}
	}

	@Override public void giveOutAllShapes(ShapeRefList list) {
		for(var sub : subNodes) {
			var node = sub.getNode();
			if(node != null) node.giveOutAllShapes(list);
		}
	}

	@Override public Runnable update(Vec3 cameraPos) {
		// Branch 触发了 update 只能是触发了 merge 的情况
		OctreeLeaf newOne = new OctreeLeaf(parent, basePoint, startX, startY, startZ, side);
		for(var sub : subNodes) {
			var node = sub.getNode();
			if(node != null) {

			}
		}
	}

	@Override public void prepare(OctreeNodeContainer<T> me, Vec3 cameraPos
		, ArrayList<ShapeRefImpl> toAdd, int addStartIndex, int addEndIndex
		, ArrayList<ShapeRefImpl> toRemove, int removeStartIndex, int removeEndIndex
		, PrioritizedConsumer<OctreeNode<T>> taskHeap) {
		if(hasRunningTask) return;
		updateDistanceCache(cameraPos);
		if(shapeCount < InstanceUtils.mergeLimit(cameraPos, this)) {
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
}
