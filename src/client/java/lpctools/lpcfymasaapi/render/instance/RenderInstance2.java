package lpctools.lpcfymasaapi.render.instance;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.LPCRenderPipelines;
import lpctools.lpcfymasaapi.render.translucentShapes.IRenderCallback;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderTiming;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

import static lpctools.lpcfymasaapi.render.instance.InstanceUtils.*;

public class RenderInstance2 implements QuietAutoCloseable, Registries.WorldPreMainRender, IRenderCallback {
	private Registries.MASAWorldRenderContext recordedWorldRenderContext;
	private final RenderOption renderOption;
	private Long2ObjectOpenHashMap<ShapeRefList> shapesToChange = new Long2ObjectOpenHashMap<>();
	private Long2ObjectOpenHashMap<ShapeRefList> shapesToChangeSwap = new Long2ObjectOpenHashMap<>();
	private final RenderPreparer preparer = new RenderPreparer(this);
	private @Nullable CompletableFuture<Void> renderPrepareScheduleTask;
	private final byte[] emptyBytes;

	// preparer 线程产生、render 线程消费的“收尾任务”（缓冲上传、分裂换节点等）。
	// 由 RenderPreparer 在异步阶段把 prepareUpdate 返回的 Consumer 塞进来，render 时在主线程统一执行。
	private final Queue<Consumer<CommandEncoder>> pendingEncoderTasks = new ConcurrentLinkedQueue<>();
	// 根节点按 L1 距离由远到近排好的顺序（复用，避免每帧分配）
	private final ArrayList<OctreeNode<?>> sortedRoots = new ArrayList<>();
	// 每个根节点的 DynamicTransforms 都要单独写一份；unitColor/identityMatrix 不会被修改，
	// 可以安全复用（见 render() 里的注释：会被修改的对象不能复用）
	private final Vector4f unitColor = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
	private final Matrix4f identityMatrix = new Matrix4f();

	void enqueueEncoderTask(Consumer<CommandEncoder> task) { pendingEncoderTasks.add(task); }

	public int sizePerVertex() { return emptyBytes.length; }
	byte[] emptyBytes() { return emptyBytes; }

	public ShapeReference addShape(Shape<? extends IPositionVertex> shape) {
		var shapeRef = new ShapeRefImpl(shape, this);
		shapeRefChanged(shapeRef);
		return shapeRef;
	}

	void shapeRefChanged(ShapeRefImpl ref) {
		shapesToChange.computeIfAbsent(InstanceUtils.packedRegionCoord(ref.center), p -> new ShapeRefList()).add(ref);
	}

	private RenderInstance2(RenderOption renderOption) {
		this.renderOption = renderOption;
		emptyBytes = new byte[renderOption.pipeline().getVertexFormatBinding(0).getVertexSize()];
		Registries.PRE_MAIN.register(this);
		renderOption.timing().register(this, true);
	}

	public static RenderInstance2 getRenderInstance(RenderOption renderOption) {
		return renderInstances.computeIfAbsent(renderOption, RenderInstance2::new);
	}

	// 与旧 RenderInstance.defaultRenderInstance 的参数保持一致：
	// timing 决定 render() 在半透明地形前还是最后执行，modelOffsetOntoMatrix 决定顶点偏移走矩阵还是 uniform
	public static RenderInstance2 defaultRenderInstance(boolean isLine, boolean depthless) {
		return getRenderInstance(new RenderOption(
			LPCRenderPipelines.positionColorPipeline(isLine, depthless),
			depthless ? RenderTiming.END_MAIN : RenderTiming.BEFORE_TRANSLUCENT,
			true, ImmutableSet.of()));
	}

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		recordedWorldRenderContext = context;
		if(renderPrepareScheduleTask != null) renderPrepareScheduleTask.join();
		renderPrepareScheduleTask = CompletableFuture.runAsync(preparer.initPrepare(takeShapeChanges(), context.camera().pos));
	}

	@Override public void render() {
		// TODO: 这里的 join 仍会阻塞渲染线程，正是这次重构要消灭的东西。
		//       正确做法是 preparer 完成后把结果放进“待消费”槽位，render 时只做一次交换、
		//       没完成就跳过本帧。等 RenderPreparer 的流水线写完再改。
		if(renderPrepareScheduleTask != null) renderPrepareScheduleTask.join();
		var context = recordedWorldRenderContext;
		if(context == null) return;
		Vec3 camPos = context.camera().pos;

		// 1) 先把异步准备好的收尾任务在主线程执行掉：它们会往 encoder 里写顶点/索引缓冲，
		//    或者在分裂完成后把新节点换进树里，所以必须早于本次绘制。
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		for(Consumer<CommandEncoder> task = pendingEncoderTasks.poll(); task != null; task = pendingEncoderTasks.poll())
			task.accept(encoder);

		// 2) 根节点按 L1 距离由远到近排序：整体绘制顺序也必须是曼哈顿序，
		//    否则“八分区内顺序不变”的性质在 region 这一层就不成立了。
		sortedRoots.clear();
		for(OctreeNode<?> root : renderOctrees.values())
			if(root != null) sortedRoots.add(root);
		sortedRoots.sort((a, b)->Double.compare(manhattanToBox(b, camPos), manhattanToBox(a, camPos)));

		// 3) 一整帧共用一个 RenderPass，但 DynamicTransforms 必须每个根节点重写一次：
		//    顶点是相对各自 root 的 basePoint 存的，所以每画一个 root 就要换一次偏移。
		//    （basePoint 按 region 固定，局部坐标被限制在一个 region 内，float 精度足够）
		var fb = context.fb();
		GpuTextureView colorAttachmentView = lpctools.util.RenderUtils.colorAttachmentViewOrDef(fb);
		GpuTextureView depthAttachmentView = fb.useDepth ? fb.getDepthTextureView() : null;
		Matrix4f modelViewMatrix = RenderSystem.getModelViewMatrixCopy();
		try (RenderPass renderPass = encoder.createRenderPass(
			renderPassLabel, colorAttachmentView, Optional.empty(), depthAttachmentView, OptionalDouble.empty())) {
			renderPass.setPipeline(renderOption.pipeline());
			RenderSystem.bindDefaultUniforms(renderPass);
			for(var extraBindings : renderOption.extraBindings())
				extraBindings.bindExtra(renderPass);
			for(OctreeNode<?> root : sortedRoots) {
				Vec3 basePoint = root.basePoint();
				// 注意：DynamicUniforms.writeUniform 会把上一次写入的 Transform 缓存下来做去重，
				// 而 Transform 里存的是我们传进去的**引用**（record 不做防御性拷贝）。
				// 如果这里复用会被后续修改的临时矩阵/向量，第二次写入时缓存项的引用内容已经变成
				// 新值，equals 会误判为“相同”，从而直接沿用到上一个 root 的 uniform——
				// 表现就是所有 root 都用第一个 root 的变换。所以每次都必须传新对象。
				Vector3f modelOffset = new Vector3f(
					(float)(basePoint.x - camPos.x),
					(float)(basePoint.y - camPos.y),
					(float)(basePoint.z - camPos.z));
				Matrix4f rootModelView = new Matrix4f(modelViewMatrix);
				if(renderOption.modelOffsetOntoMatrix()) {
					rootModelView.translate(modelOffset);
					modelOffset.set(0, 0, 0);
				}
				GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
					.writeTransform(rootModelView, unitColor, modelOffset, identityMatrix);
				renderPass.setUniform("DynamicTransforms", dynamicTransforms);
				root.render(renderPass, camPos);
			}
		}
	}

	// 相机到节点包围盒的曼哈顿距离（只算盒外那段）
	private static double manhattanToBox(OctreeNode<?> node, Vec3 pos) {
		return Math.abs(pos.x - Math.clamp(pos.x, node.startX, node.startX + node.side))
			+ Math.abs(pos.y - Math.clamp(pos.y, node.startY, node.startY + node.side))
			+ Math.abs(pos.z - Math.clamp(pos.z, node.startZ, node.startZ + node.side));
	}

	@Override public void close() {
		Registries.PRE_MAIN.unregister(this);
		renderOption.timing().unregister(this);
		if(renderInstances.get(renderOption) == this) renderInstances.remove(renderOption);
		for(OctreeNode<?> node : renderOctrees.values())
			if(node != null) node.close();
		renderOctrees.clear();
	}

	final Long2ObjectOpenHashMap<OctreeNode<?>> renderOctrees = new Long2ObjectOpenHashMap<>();

	Long2ObjectOpenHashMap<ShapeRefList> takeShapeChanges() {
		shapesToChangeSwap.clear();
		var res = shapesToChange;
		shapesToChange = shapesToChangeSwap;
		shapesToChangeSwap = res;
		return res;
	}
}
