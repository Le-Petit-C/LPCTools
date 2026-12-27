package lpctools.lpcfymasaapi.render.instance;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.GenericConfigs;
import lpctools.generic.UpdateTimer;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.LPCRenderPipelines;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderTiming;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import lpctools.util.RenderUtils;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static lpctools.lpcfymasaapi.render.instance.InstanceUtils.*;

public class RenderInstance implements QuietAutoCloseable {
	public ShapeReference addShape(Shape<? extends IPositionVertex> shape) {
		// 自检：顶点写入量必须和管线格式的顶点大小一致，否则每个顶点都会多写/少写字节，
		// 表现为顶点数据错位，并在缓冲区写满时以 BufferOverflowException 崩溃（很难定位）
		int expectedSize = sizePerVertex();
		for(IPositionVertex vertex : shape.vertices) {
			int actualSize = vertex.byteSize();
			if(actualSize != expectedSize)
				throw new IllegalStateException("vertex size mismatch: shape=" + shape.getClass().getName()
					+ ", vertex=" + vertex.getClass().getName() + ", actual=" + actualSize + ", expected=" + expectedSize
					+ ", pipeline=" + renderOption.pipeline().getLocation());
		}
		var shapeRef = new ShapeRefImpl(shape, this);
		shapeRefChanged(shapeRef);
		return shapeRef;
	}

	public static RenderInstance getRenderInstance(RenderOption renderOption) {
		return renderInstances.computeIfAbsent(renderOption, RenderInstance::new);
	}

	// isLine 选线段/面管线；depthless 为 true 时不参与深度测试，并把渲染时机放到 END_MAIN。
	// timing 决定 render() 在半透明地形前还是最后执行，modelOffsetOntoMatrix 决定顶点偏移走矩阵还是 uniform
	public static RenderInstance defaultRenderInstance(boolean isLine, boolean depthless) {
		return getRenderInstance(new RenderOption(
			LPCRenderPipelines.positionColorPipeline(isLine, depthless),
			depthless ? RenderTiming.END_MAIN : RenderTiming.AFTER_TRANSLUCENT,
			true, ImmutableSet.of()));
	}

	/**
	 * 画这一帧的形状。
	 *
	 * <p>26.4 起 Fabric 的关卡渲染事件都在主 render pass <b>内部</b>触发，事件会把这个 pass 给我们
	 * （{@code LevelRenderPassRenderContext#renderPass()}）；此时必须直接画进它，不能再自己
	 * {@code createRenderPass}，否则 {@code FrontendCommandEncoder} 会抛“Close the existing render pass”。</p>
	 *
	 * @param givenPass 事件提供的 pass；为 null 时自行创建（旧行为），但若已有别的 pass 打开则跳过本帧
	 */
	public void render(@Nullable RenderPass givenPass) {
		// 第一件事就是收掉本帧的走树：它不依赖 context，也不该被后面的任何早退绕过，
		// 否则 prepareMarker 会被留到下一帧的 startPrepare 才处理（形状改动晚一帧生效）。
		joinPrepare();

		var context = recordedWorldRenderContext;
		if(context == null) return;
		Vec3 camPos = context.camera().pos;

		// TODO sort 放进异步任务中
		sortedRoots.clear();
		for(OctreeNode root : renderOctrees.values())
			if(root != null) sortedRoots.add(root);
		sortedRoots.sort((a, b)->Double.compare(manhattanToBox(b, camPos), manhattanToBox(a, camPos)));

		Matrix4f modelViewMatrix = RenderSystem.getModelViewMatrixCopy();
		if(givenPass != null) {
			drawRoots(givenPass, camPos, modelViewMatrix);
			return;
		}

		// 3) 一整帧共用一个 RenderPass（自己创建时）
		var fb = context.fb();
		GpuTextureView colorAttachmentView = lpctools.util.RenderUtils.colorAttachmentViewOrDef(fb);
		GpuTextureView depthAttachmentView = fb.hasDepth() ? fb.getDepthTextureView() : null;
		try (RenderPass renderPass = RenderUtils.createRenderPassDefault(RenderSystem.getDevice().createCommandEncoder(),
			renderPassLabel, colorAttachmentView, depthAttachmentView)) {
			drawRoots(renderPass, camPos, modelViewMatrix);
		}
	}

	/**
	 * 把待执行的 encoder 任务（缓冲上传、节点换入树等）全部执行掉；只能在 render pass 外面调用
	 *
	 * <p>每个任务通过 {@link EncoderTask#run} 返回自己经 {@code writeToBuffer} 上传的字节数，按 {@link GenericConfigs#estimatedUploadBandwidthGBps}
	 * 折算成理论传输时间，再用 {@link UpdateTimer#costExtraNanos} 从本次的更新预算里扣除。
	 * 这只是估算：假设链路单向有效带宽恒定为配置值（默认由本机 PCIe 规格推算），不考虑驱动开销、Vulkan 暂存缓冲、命令录制延迟，
	 * 也不代表实际 PCIe 吞吐（GL 下 glBufferSubData 立即调用，Vulkan 下真正的拷贝在提交后才执行）。</p>
	 */
	public void flushEncoderTasks(CommandEncoder encoder) {
		double uploadBandwidthGBps = GenericConfigs.estimatedUploadBandwidthGBps.getDoubleValue();
		try (var timer = UpdateTimer.pushTimer()) {
			while (!timer.isTired()) {
				EncoderTask task = pendingEncoderTasks.poll();
				if(task == null) break;
				long bytes = task.run(encoder);
				if(bytes > 0) {
					// GB/s 换算成 byte/ns 后数值相同，因此传输耗时(ns) = 字节数 / 假定带宽
					long nanos = (long) Math.ceil(bytes / uploadBandwidthGBps);
					timer.costExtraNanos(nanos);
				}
			}
		}
	}

	/** 在给定 pass 里按顺序画所有根节点 */
	private void drawRoots(RenderPass renderPass, Vec3 camPos, Matrix4f modelViewMatrix) {
		// 借来的 pass 可能还留着 vanilla 之前设置过的裁剪框（自己新建的没这个问题），先清掉
		renderPass.disableScissor();
		renderPass.setPipeline(RenderSystem.getCompiledPipeline(renderOption.pipeline(), renderPass.activeSubpass()));
		RenderSystem.bindDefaultUniforms(renderPass);
		for(var extraBindings : renderOption.extraBindings())
			extraBindings.bindExtra(renderPass);
		for(OctreeNode root : sortedRoots) {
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

	@Override public void close() {
		renderOption.timing().unregister(this);
		if(renderInstances.get(renderOption) == this)
			//noinspection resource
			renderInstances.remove(renderOption);
		for(OctreeNode node : renderOctrees.values())
			if(node != null) node.close();
		renderOctrees.clear();
	}

	private Registries.MASAWorldRenderContext recordedWorldRenderContext;
	private final RenderOption renderOption;
	private Long2ObjectOpenHashMap<ShapeRefList> shapesToChange = new Long2ObjectOpenHashMap<>();
	private Long2ObjectOpenHashMap<ShapeRefList> shapesToChangeSwap = new Long2ObjectOpenHashMap<>();
	private final byte[] emptyBytes;
	private final RenderPreparer preparer = new RenderPreparer(this);
	final Long2ObjectOpenHashMap<OctreeNode> renderOctrees = new Long2ObjectOpenHashMap<>();

	static {GlobalRenderPreparer.init();}

	// preparer 线程产生、render 线程消费的“收尾任务”（缓冲上传、分裂换节点等）。
	// 由 RenderPreparer 在异步阶段把 prepareUpdate 返回的 EncoderTask 塞进来，render 时在主线程统一执行。
	private final Queue<EncoderTask> pendingEncoderTasks = new ConcurrentLinkedQueue<>();
	// 根节点按 L1 距离由远到近排好的顺序（复用，避免每帧分配）
	private final ArrayList<OctreeNode> sortedRoots = new ArrayList<>();
	// 每个根节点的 DynamicTransforms 都要单独写一份；unitColor/identityMatrix 不会被修改，
	// 可以安全复用（见 render() 里的注释：会被修改的对象不能复用）
	private final Vector4f unitColor = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
	private final Matrix4f identityMatrix = new Matrix4f();

	private RenderInstance(RenderOption renderOption) {
		this.renderOption = renderOption;
		emptyBytes = new byte[renderOption.pipeline().getVertexFormatBinding(0).getVertexSize()];
		renderOption.timing().register(this, true);
	}

	void enqueueEncoderTask(EncoderTask task) { pendingEncoderTasks.add(task); }

	int sizePerVertex() { return emptyBytes.length; }
	byte[] emptyBytes() { return emptyBytes; }

	void shapeRefChanged(ShapeRefImpl ref) {
		shapesToChange.computeIfAbsent(InstanceUtils.packedRegionCoord(ref.center), _ -> new ShapeRefList()).add(ref);
	}

	void joinPrepare() { preparer.joinPrepare(); }

	void renderPrepare(Registries.MASAWorldRenderContext context, LimitedHeap<OctreeNode> taskHeap) {
		recordedWorldRenderContext = context;
		preparer.startPrepare(takeShapeChanges(), context.camera().pos, taskHeap);
	}

	// 相机到节点包围盒的曼哈顿距离（只算盒外那段）
	private static double manhattanToBox(OctreeNode node, Vec3 pos) {
		return Math.abs(pos.x - Math.clamp(pos.x, node.startX, node.startX + node.side))
			+ Math.abs(pos.y - Math.clamp(pos.y, node.startY, node.startY + node.side))
			+ Math.abs(pos.z - Math.clamp(pos.z, node.startZ, node.startZ + node.side));
	}

	Long2ObjectOpenHashMap<ShapeRefList> takeShapeChanges() {
		shapesToChangeSwap.clear();
		var res = shapesToChange;
		shapesToChange = shapesToChangeSwap;
		shapesToChangeSwap = res;
		return res;
	}
}
