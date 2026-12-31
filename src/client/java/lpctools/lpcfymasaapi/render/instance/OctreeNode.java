package lpctools.lpcfymasaapi.render.instance;

import com.mojang.renderpearl.api.commands.RenderPass;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.function.Consumer;

import static lpctools.util.MathUtils.square;

abstract class OctreeNode implements QuietAutoCloseable {
	protected final RenderInstance renderInstance;
	protected final NodeRef thisRef;
	protected final Vec3 basePoint;
	protected final int startX, startY, startZ, side;
	public final AABB box;
	double distanceSquaredCache;

	public boolean isVisible(Frustum frustum) { return frustum.isVisible(box); }
	public void prepare(Vec3 cameraPos, double moveSpeed, Frustum frustum
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<? super OctreeNode> taskHeap, boolean suppressStructModify) {
		prepare(cameraPos, moveSpeed, frustum, isVisible(frustum), toChange, changeStartIndex, changeEndIndex, taskHeap, suppressStructModify);
	}
	public abstract void prepare(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean visible
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<? super OctreeNode> taskHeap, boolean suppressStructModify);
	public abstract void render(RenderPass renderPass, Vec3 cameraPos);
	protected abstract int shapeCount();
	protected abstract boolean hasRunningTask();
	protected abstract boolean hasPendingShapeChanges();
	protected abstract void pourOutShapes(Consumer<ShapeRefImpl> shapeConsumer, Consumer<QuietAutoCloseable> closeActionConsumer);
	// prepareUpdate 不一定会在主线程被调用，但是保证被调用时 startPrepare & render 不会在被调用
	// 进行一些准备后返回一个 Supplier<EncoderTask>
	// supplier.get() 在异步线程中被调用，可以异步准备数据
	// 最后得到的任务会在主线程中被调用进行收尾，并返回它上传的字节数
	public abstract EncoderTask.EncoderTaskSupplier prepareUpdate(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean suppressStructModify);

	// 该节点（及其子树）的顶点所相对的基点；render 时每个根节点按自己的基点重写一次 DynamicTransforms
	Vec3 basePoint() { return basePoint; }

	protected void updateDistanceCache(Vec3 cameraPos) {
		double x = Math.clamp(cameraPos.x, startX, startX + side);
		double y = Math.clamp(cameraPos.y, startY, startY + side);
		double z = Math.clamp(cameraPos.z, startZ, startZ + side);
		distanceSquaredCache = square(cameraPos.x - x) + square(cameraPos.y - y) + square(cameraPos.z - z);
	}

	// 一个“节点引用”，用于控制自己在父节点中的状态。
	// 因此子节点无需分开判断自己是否是根节点、自己在父节点中的位置等一系列内容，调用提供的接口方法即可
	interface NodeRef {
		// 使用新的节点替换自己，在 break 或 merge 之后调用
		void setNode(@NonNull OctreeNode node);
		// 把自己清理了
		void removeNode();
		// 告诉父节点自己的状态发生了改变，需要更新父节点状态，包括形状数、“运行中”标签和待处理形状修改
		void notifyChanged();
	}

	OctreeNode(RenderInstance renderInstance, NodeRef thisRef, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		this.renderInstance = renderInstance;
		this.thisRef = thisRef;
		this.basePoint = basePoint;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.side = side;
		this.box = new AABB(startX, startY, startZ, startX + side, startY + side, startZ + side);
	}
}
