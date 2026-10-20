package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IVertex;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;

import static lpctools.util.MathUtils.square;

abstract class OctreeNode<T extends IVertex> {
	protected @Nullable OctreeNode<T> parent;
	protected final Vec3 basePoint;
	protected final int startX, startY, startZ, side;
	protected volatile boolean hasRunningTask = false;
	double distanceSquaredCache;
	boolean updateTaskSubmitted = false;

	public abstract void prepare(OctreeNodeContainer<T> me, Vec3 cameraPos
		, ArrayList<ShapeRefImpl> toAdd, int addStartIndex, int addEndIndex
		, ArrayList<ShapeRefImpl> toRemove, int removeStartIndex, int removeEndIndex
		, PrioritizedConsumer<OctreeNode<T>> taskHeap);
	public abstract void render(Vec3 cameraPos);
	public abstract void giveOutAllShapes(ShapeRefList list);
	public abstract Runnable update(Vec3 cameraPos);

	public boolean isIn(double x, double y, double z) {
		return x >= startX && x < startX + side
			&& y >= startY && y < startY + side
			&& z >= startZ && z < startZ + side;
	}

	protected void updateDistanceCache(Vec3 cameraPos) {
		double x = Math.clamp(cameraPos.x, startX, startX + side);
		double y = Math.clamp(cameraPos.y, startY, startY + side);
		double z = Math.clamp(cameraPos.z, startZ, startZ + side);
		distanceSquaredCache = square(cameraPos.x - x) + square(cameraPos.y - y) + square(cameraPos.z - z);
	}

	OctreeNode(@Nullable OctreeNode parent, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		this.parent = parent;
		this.basePoint = basePoint;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.side = side;
	}
}
