package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.buffers.GpuBuffer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;

class OctreeLeaf extends OctreeNode {
	final ShapeRefList list = new ShapeRefList();
	final ShapeRefList thenToAdd = new ShapeRefList();
	final Vector3f lastResortPos = new Vector3f();
	final Vector3f lastResortDirection = new Vector3f();
	GpuBuffer vertexBuffer = null, indexBuffer = null;

	OctreeLeaf(@Nullable OctreeNode parent, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		super(parent, basePoint, startX, startY, startZ, side);
	}

	@Override public void addShape(ShapeRefImpl shape) {
		shape.moveToList(thenToAdd);
	}

	@Override public void render(Vec3 cameraPos) {
		// TODO
	}

	@Override public void giveOutAllShapes(ShapeRefList list) {
		while(!this.list.isEmpty()) this.list.getLast().moveToList(list);
		while (!thenToAdd.isEmpty()) thenToAdd.getLast().moveToList(list);
	}

	@Override public Runnable update(Vec3 cameraPos) {
		// TODO
	}

	@Override public void prepare(OctreeNodeContainer me, Vec3 cameraPos
		, ArrayList<ShapeRefImpl> toAdd, int addStartIndex, int addEndIndex
		, ArrayList<ShapeRefImpl> toRemove, int removeStartIndex, int removeEndIndex
		, PrioritizedConsumer<OctreeNode> taskHeap) {
		updateDistanceCache(cameraPos);
		if(!thenToAdd.isEmpty()) taskHeap.add(1, this);
		else {
			// TODO 根据 lastResort 和 cameraPos 数据计算是否需要 resort 以及 resort 的优先级
		}
	}

	private Runnable resort(Vec3 cameraPos) {
		Vector3d projectedPos = new Vector3d();
		projectedPos.set(
			Math.clamp(cameraPos.x, startX, startX + side),
			Math.clamp(cameraPos.y, startY, startY + side),
			Math.clamp(cameraPos.z, startZ, startZ + side)
		);
		Vector3d directionVector = new Vector3d(cameraPos.x, cameraPos.y, cameraPos.z);
		directionVector.sub(projectedPos);
		if(directionVector.x == 0 && directionVector.y == 0 && directionVector.z == 0) {

		}
		else {
			directionVector.normalize();
		}
	}

	private Runnable breakApart(OctreeNodeContainer me, Vec3 cameraPos) {
		OctreeBranch branch = new OctreeBranch(basePoint, startX, startY, startZ, side);
		ArrayList<Runnable> uploadTasks = new ArrayList<>(8);
		for(var shape : list) branch.addShape(shape);
		branch.prepare(me, cameraPos, (_, task, _) -> uploadTasks.add(task.get()));
		return () -> uploadTasks.forEach(Runnable::run);
	}
}
