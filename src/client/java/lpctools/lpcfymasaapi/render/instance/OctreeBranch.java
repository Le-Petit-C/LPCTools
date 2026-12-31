package lpctools.lpcfymasaapi.render.instance;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.ints.IntComparator;
import lpctools.generic.async.TaskPriority;
import lpctools.util.AlgorithmUtils;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.Consumer;

class OctreeBranch extends OctreeNode {
	@Override public void render(RenderPass renderPass, Vec3 cameraPos) {
		for (int j = 0; j < renderNodeCount; j++) {
			int i = renderOrder[j];
			subNodes[i].render(renderPass, cameraPos);
		}
	}

	@Override protected boolean hasRunningTask() {
		tryUpdateStatistics();
		return subHasRunningTask || thisHasRunningTask;
	}

	@Override protected int shapeCount() {
		tryUpdateStatistics();
		return shapeCount;
	}

	@Override protected boolean hasPendingShapeChanges() {
		tryUpdateStatistics();
		return subHasPendingShapeChanges;
	}

	@Override public void prepare(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean visible
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<? super OctreeNode> taskHeap, boolean suppressStructModify) {
		updateDistanceCache(cameraPos);
		PrioritizedConsumer<? super OctreeNode> modifiedTaskHeap;
		boolean shouldMerge = !suppressStructModify && !hasRunningTask() && shapeCount() < InstanceUtils.mergeLimit(cameraPos, moveSpeed,  this);
		if(shouldMerge) taskHeap.add(1, this);
		modifiedTaskHeap = shouldMerge || thisHasRunningTask ? ((_, _) -> {}) : taskHeap;
		toChange.subList(changeStartIndex, changeEndIndex).sort(Comparator.comparingInt(ref -> subNodeIndex(ref.center)));
		int[] separates = new int[9];
		separates[0] = changeStartIndex; separates[8] = changeEndIndex;
		separates[4] = AlgorithmUtils.binarySearch(toChange, separates[0], separates[8], ref -> subNodeIndex(ref.center) >= 4);
		for(int i = 2; i < 8; i += 4) {
			int finalI = i;
			separates[i] = AlgorithmUtils.binarySearch(toChange, separates[i - 2], separates[i + 2], ref -> subNodeIndex(ref.center) >= finalI);
		}
		for(int i = 1; i < 8; i += 2) {
			int finalI = i;
			separates[i] = AlgorithmUtils.binarySearch(toChange, separates[i - 1], separates[i + 1], ref -> subNodeIndex(ref.center) >= finalI);
		}
		renderNodeCount = 0;
		for(int i = 0; i < 8; ++i) {
			OctreeNode node = subNodes[i];
			int start = separates[i], end = separates[i + 1];
			if(node == null && start != end) {
				shouldUpdateStatistics = true;
				//noinspection resource
				node = subNodes[i] = allocateLeaf(i);
			}
			if (node != null) {
				boolean subVisible = visible && node.isVisible(frustum);
				node.prepare(cameraPos, moveSpeed, frustum, subVisible, toChange, start, end, modifiedTaskHeap, suppressStructModify || shouldMerge || thisHasRunningTask);
				if(subVisible && subNodes[i] != null) renderOrder[renderNodeCount++] = i;
			}
		}
		tryUpdateStatistics();
		// Branch 在 shapeCount == 0 时会自己 merge 成 Leaf 再把自己清理了，这里也许不用写额外逻辑
		IntArrays.quickSort(renderOrder, 0, renderNodeCount, IntComparator.comparingDouble(i -> -subNodes[i].distanceSquaredCache));
	}

	@Override public EncoderTask.EncoderTaskSupplier prepareUpdate(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean suppressStructModify) {
		if (suppressStructModify) throw new IllegalArgumentException();
		final boolean shapeModified = hasPendingShapeChanges();
		thisHasRunningTask = true;
		return new EncoderTask.EncoderTaskSupplier() {
			@Override public TaskPriority taskType() { return shapeModified ? TaskPriority.SHAPE_MODIFY : TaskPriority.SHAPE_REBUILD; }
			@Override public EncoderTask get() { return merge(cameraPos, moveSpeed, frustum); }
		};
	}

	@Override public void close() {
		for(var node : subNodes)
			if(node != null) node.close();
	}

	@Override protected void pourOutShapes(Consumer<ShapeRefImpl> shapeConsumer, Consumer<QuietAutoCloseable> closeActionConsumer) {
		for(var node : subNodes) {
			if(node != null)
				node.pourOutShapes(shapeConsumer, closeActionConsumer);
		}
	}

	final OctreeNode[] subNodes = new OctreeNode[8];
	final int[] renderOrder = new int[8];
	boolean shouldUpdateStatistics = false;
	int shapeCount = 0;
	int renderNodeCount = 0;
	boolean thisHasRunningTask = false;
	boolean subHasRunningTask = false;
	boolean subHasPendingShapeChanges = false;

	OctreeBranch(RenderInstance instance, NodeRef thisRef, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		super(instance, thisRef, basePoint, startX, startY, startZ, side);
	}

	static int subNodeIndex(boolean x, boolean y, boolean z) { return (x ? 1 : 0) | (y ? 2 : 0) | (z ? 4 : 0); }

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

	int subNodeIndex(Vec3 pos) { return subNodeIndex(pos.x, pos.y, pos.z); }

	private EncoderTask merge(Vec3 cameraPos, double moveSpeed, Frustum frustum) {
		OctreeLeaf newLeaf = new OctreeLeaf(renderInstance, thisRef, basePoint, startX, startY, startZ, side);
		ShapeRefList list = new ShapeRefList();
		ArrayList<QuietAutoCloseable> closeActions = new ArrayList<>();
		pourOutShapes(list::add, closeActions::add);
		newLeaf.prepare(cameraPos, moveSpeed, frustum, list, 0, list.size(), (_, _) -> {}, true);
		EncoderTask leafComplete = newLeaf.prepareUpdate(cameraPos, moveSpeed, frustum, true).get();
		return encoder -> completeMerge(encoder, newLeaf, leafComplete, closeActions);
	}

	private long completeMerge(CommandEncoder encoder, OctreeLeaf newLeaf, EncoderTask leafComplete, ArrayList<QuietAutoCloseable> closeActions) {
		thisRef.setNode(newLeaf);
		pourOutShapes(renderInstance::shapeRefChanged, _ -> {});
		for (QuietAutoCloseable o : closeActions) o.close();
		long uploadedBytes = leafComplete.run(encoder);
		thisRef.notifyChanged();
		return uploadedBytes;
	}

	private OctreeLeaf allocateLeaf(int i) {
		int halfSide = side >> 1;
		return new OctreeLeaf(
			renderInstance, new BranchSubNodeRef(this, i), basePoint,
			startX + (((i & 1) == 0) ? 0 : halfSide),
			startY + (((i & 2) == 0) ? 0 : halfSide),
			startZ + (((i & 4) == 0) ? 0 : halfSide),
			halfSide
		);
	}

	private void tryUpdateStatistics() {
		if(!shouldUpdateStatistics) return;
		shouldUpdateStatistics = false;
		shapeCount = 0;
		subHasRunningTask = false;
		subHasPendingShapeChanges = false;
		for (OctreeNode node : subNodes) {
			if (node != null) {
				shapeCount += node.shapeCount();
				subHasRunningTask |= node.hasRunningTask();
				subHasPendingShapeChanges |= node.hasPendingShapeChanges();
			}
		}
	}

	private record BranchSubNodeRef(OctreeBranch branch, int index) implements NodeRef {
		@Override public void setNode(@NonNull OctreeNode node) { branch.subNodes[index] = node; }
		@Override public void removeNode() { branch.subNodes[index] = null; }
		@Override public void notifyChanged() {
			if(branch.shouldUpdateStatistics) return;
			branch.shouldUpdateStatistics = true;
			branch.thisRef.notifyChanged();
		}
	}
}
