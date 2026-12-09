package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import lpctools.lpcfymasaapi.render.IVertex;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static lpctools.util.MathUtils.square;

abstract class OctreeNode<T extends IVertex> implements QuietAutoCloseable {
	protected final RenderInstance2 renderInstance;
	protected final NodeRef<T> thisRef;
	protected final Vec3 basePoint;
	protected final int startX, startY, startZ, side;
	double distanceSquaredCache;

	protected abstract int shapeCount();
	public abstract void prepare(Vec3 cameraPos
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<? super OctreeNode<T>> taskHeap, boolean suppressStructModify);
	public abstract void render(RenderPass renderPass, Vec3 cameraPos);
	protected abstract boolean hasRunningTask();
	protected abstract void pourOutShapes(Consumer<ShapeRefImpl> shapeConsumer, Consumer<QuietAutoCloseable> closeActionConsumer);
	// prepareUpdate 不一定会在主线程被调用，但是保证被调用时 prepare & render 不会在被调用
	// 进行一些准备后返回一个 Supplier<Runnable>
	// supplier.get() 在异步线程中被调用，可以异步准备数据
	// 最后得到的 runnable 会被在主线程中调用进行收尾
	public abstract Supplier<Consumer<CommandEncoder>> prepareUpdate(Vec3 cameraPos, boolean suppressStructModify);

	// 该节点（及其子树）的顶点所相对的基点；render 时每个根节点按自己的基点重写一次 DynamicTransforms
	Vec3 basePoint() { return basePoint; }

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

	// 一个“节点引用”，用于控制自己在父节点中的状态。
	// 因此子节点无需分开判断自己是否是根节点、自己在父节点中的位置等一系列内容，调用提供的接口方法即可
	interface NodeRef<T extends IVertex> {
		// 使用新的节点替换自己，在 break 或 merge 之后调用
		void setNode(OctreeNode<T> node);
		// 告诉父节点自己的状态发生了改变，需要更新父节点状态，包括形状数和“运行中”标签
		void notifyChanged();
	}

	OctreeNode(RenderInstance2 renderInstance, NodeRef<T> thisRef, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		this.renderInstance = renderInstance;
		this.thisRef = thisRef;
		this.basePoint = basePoint;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.side = side;
	}
}
