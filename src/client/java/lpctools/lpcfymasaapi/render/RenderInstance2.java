package lpctools.lpcfymasaapi.render;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.translucentShapes.IRenderCallback;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static lpctools.util.MathUtils.square;

public class RenderInstance2 implements QuietAutoCloseable, Registries.WorldPreMainRender, IRenderCallback {

	public ShapeReference addShape(Shape<? extends IPositionVertex> shape) {
		var shapeRef = new ShapeRefImpl(shape);
		shapeRef.moveToList(shapesToAdd);
		return shapeRef;
	}

	public RenderInstance2(RenderOption renderOption) { this.renderOption = renderOption; }

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		if(renderPrepareScheduleTask != null) {
			renderPrepareScheduleTask.join();
			renderPrepareTasks.clear();
		}
		updater.cameraPos = context.camera().pos;
		renderPrepareScheduleTask = GenericUtils.supplyAsync(updater);
	}

	@Override public void render() {
		if(renderPrepareScheduleTask != null) {
			renderPrepareScheduleTask.join();
			renderPrepareScheduleTask = null;
			for(var task : renderPrepareTasks)
				task.join().upload();
			for(var task : renderPrepareTasks)
				task.join().render();
			renderPrepareTasks.clear();
		}
	}

	@Override public void close() {

	}

	private final RenderOption renderOption;
	private final ShapeRefList shapesToAdd = new ShapeRefList();
	private final Long2ObjectOpenHashMap<OctreeNode> renderOctrees = new Long2ObjectOpenHashMap<>();
	private final ArrayList<CompletableFuture<RenderTask>> renderPrepareTasks = new ArrayList<>();
	private final AsyncUpdater updater = new AsyncUpdater();
	private @Nullable CompletableFuture<CompletableFuture<Void>> renderPrepareScheduleTask;

	private static final int renderRegionSideShift = 11; // (32 - 11) * 3 = 63 < 64
	private static final int renderRegionCoordShift = 32 - renderRegionSideShift;
	private static final int renderRegionSideLength = 1 << renderRegionCoordShift;

	private static long packedRegionCoordFromBlockPos(int x, int y, int z) {
		final int sideShift = renderRegionSideShift, coordShift = renderRegionCoordShift;
		return ((((long)(z >>> sideShift) << coordShift) | (y >>> sideShift)) << coordShift) | (x >>> sideShift);
	}

	private class AsyncUpdater implements Supplier<CompletableFuture<Void>> {
		Vec3 cameraPos;
		final ArrayList<OctreeNode> sortCache = new ArrayList<>();
		final ArrayList<CompletableFuture<OctreeNode>> taskCache = new ArrayList<>();

		@Override public CompletableFuture<Void> get() {
			return updateDistanceStage();
		}

		public CompletableFuture<Void> updateDistanceStage() {
			sortCache.clear();
			taskCache.clear();
			sortCache.addAll(renderOctrees.values());
			sortCache.forEach(node -> taskCache.add(GenericUtils.supplyAsync(
				() -> {
					node.updateDistanceCache(cameraPos);
					return node;
				}
			)));
			return CompletableFuture.allOf(
				sortCache.stream()
					.map(node -> GenericUtils.runAsync(() -> node.updateDistanceCache(cameraPos)))
					.toArray(CompletableFuture[]::new)
			).thenCompose(_ -> sortStage());
		}

		CompletableFuture<Void> sortStage() {

		}
	}

	private static class ShapeRefList extends ArrayList<ShapeRefImpl> {
		int modCount() { return modCount; }
	}

	private interface RenderTask {
		void upload();
		void render();
	}

	private static class ShapeRefImpl implements ShapeReference {
		final Shape<? extends IPositionVertex> shape;
		int indexInList;
		@Nullable ShapeRefList list;

		ShapeRefImpl(Shape<? extends IPositionVertex> shape) { this.shape = shape; }

		@Override public void removeShape() { moveToList(null); }

		void moveToList(@Nullable ShapeRefList list) {
			if(this.list != null) {
				var prevLast = this.list.removeLast();
				if(prevLast != this) {
					prevLast.indexInList = this.indexInList;
					this.list.set(indexInList, prevLast);
				}
			}
			if(list != null) {
				indexInList = list.size();
				list.add(this);
			}
			this.list = list;
		}
	}

	private static abstract class OctreeNode {
		protected final Vec3 basePoint;
		protected final int startX, startY, startZ, side;
		double distanceSquaredCache;

		abstract void addShape(ShapeRefImpl shape);
		abstract CompletableFuture<OctreeNode> updateTreeStruct(Vec3 cameraPos);
		abstract void updateUploadData();
		abstract Either<OctreeBranch, OctreeLeaf> getAsEither();
		abstract void render();

		boolean isIn(double x, double y, double z) {
			return x >= startX && x < startX + side
				&& y >= startY && y < startY + side
				&& z >= startZ && z < startZ + side;
		}

		void updateDistanceCache(Vec3 cameraPos) {
			double x = Math.clamp(cameraPos.x, startX, startX + side);
			double y = Math.clamp(cameraPos.y, startY, startY + side);
			double z = Math.clamp(cameraPos.z, startZ, startZ + side);
			distanceSquaredCache = square(cameraPos.x - x) + square(cameraPos.y - y) + square(cameraPos.z - z);
		}

		OctreeNode(Vec3 basePoint, int startX, int startY, int startZ, int side) {
			this.basePoint = basePoint;
			this.startX = startX;
			this.startY = startY;
			this.startZ = startZ;
			this.side = side;
		}
	}

	private static class OctreeBranch extends OctreeNode {
		final OctreeNode[] subNodes = new OctreeNode[8];

		OctreeBranch(Vec3 basePoint, int startX, int startY, int startZ, int side) {
			super(basePoint, startX, startY, startZ, side);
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

		OctreeNode getOrCreate(int index) {
			OctreeNode prev = subNodes[index];
			if(prev != null) return prev;
			int halfSide = side >> 1;
			return subNodes[index] = new OctreeLeaf(basePoint,
				startX + ((index & 1) != 0 ? halfSide : 0),
				startY + ((index & 2) != 0 ? halfSide : 0),
				startZ + ((index & 4) != 0 ? halfSide : 0),
				halfSide);
		}

		@Override public void addShape(ShapeRefImpl shape) {
			Vector3d center = shape.shape.center;
			getOrCreate(subNodeIndex(center.x, center.y, center.z)).addShape(shape);
		}
		@Override public void render() { for(OctreeNode node : subNodes) node.render(); }

		@Override public CompletableFuture<OctreeNode> updateTreeStruct(Vec3 cameraPos) {
			updateDistanceCache(cameraPos);
			for(int i = 0; i < subNodes.length; ++i) {
				if(subNodes[i] != null) {
					subNodes[i] = subNodes[i].updateTreeStruct(cameraPos);
				}
			}
			return CompletableFuture.completedFuture(this);
		}
		@Override public void updateUploadData() {}

		@Override Either<OctreeBranch, OctreeLeaf> getAsEither() { return Either.left(this); }
	}

	private static class OctreeLeaf extends OctreeNode {
		final ShapeRefList list = new ShapeRefList();
		int prevModCount = list.modCount();
		OctreeLeaf(Vec3 basePoint, int startX, int startY, int startZ, int side) {
			super(basePoint, startX, startY, startZ, side);
		}
		@Override public void addShape(ShapeRefImpl shape) {
			shape.moveToList(list);
		}
		@Override Either<OctreeBranch, OctreeLeaf> getAsEither() { return Either.right(this); }

		@Override public void render() {

		}
		@Override CompletableFuture<OctreeNode> updateTreeStruct(Vec3 cameraPos) {
			updateDistanceCache(cameraPos);
		}
		@Override public void updateUploadData() {}
	}
}
