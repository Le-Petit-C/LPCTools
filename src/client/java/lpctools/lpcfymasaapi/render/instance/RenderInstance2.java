package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.IRenderCallback;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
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
import java.util.concurrent.CompletableFuture;

import static lpctools.lpcfymasaapi.render.instance.InstanceUtils.*;

public class RenderInstance2 implements QuietAutoCloseable, Registries.WorldPreMainRender, IRenderCallback {
	private Registries.MASAWorldRenderContext recordedWorldRenderContext;
	private final RenderOption renderOption;
	private final ShapeRefList shapesToChange = new ShapeRefList();
	private final ArrayList<CompletableFuture<RenderTask>> renderPrepareTasks = new ArrayList<>();
	private final RenderPreparer preparer = new RenderPreparer(this);
	private @Nullable CompletableFuture<CompletableFuture<Void>> renderPrepareScheduleTask;
	private final byte[] emptyBytes;

	public int sizePerVertex() { return emptyBytes.length; }
	byte[] emptyBytes() { return emptyBytes; }

	public ShapeReference addShape(Shape<? extends IPositionVertex> shape) {
		var shapeRef = new ShapeRefImpl(shape, this);
		shapeRefChanged(shapeRef);
		return shapeRef;
	}

	void shapeRefChanged(ShapeRefImpl ref) { shapesToChange.add(ref); }

	public RenderInstance2(RenderOption renderOption) {
		this.renderOption = renderOption;
		emptyBytes = new byte[renderOption.pipeline().getVertexFormatBinding(0).getVertexSize()];
	}

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		if(renderPrepareScheduleTask != null) {
			renderPrepareScheduleTask.join();
			renderPrepareTasks.clear();
		}
		preparer.cameraPos = context.camera().pos;
		renderPrepareScheduleTask = GenericUtils.supplyAsync(preparer);
	}

	@Override public void render() {
		var context = recordedWorldRenderContext;
		if(context == null) return;
		waitForTasks();
		var commandEncoder = RenderSystem.getDevice().createCommandEncoder();
		if(!subChunksNeedUpload.isEmpty()) {
			for (var subChunk : subChunksNeedUpload) subChunk.upload(commandEncoder);
			subChunksNeedUpload.clear();
		}
		var fb = context.fb();
		GpuTextureView colorAttachmentView = lpctools.util.RenderUtils.colorAttachmentViewOrDef(fb);
		GpuTextureView depthAttachmentView = fb.useDepth ? fb.getDepthTextureView() : null;
		Vec3 camPos = context.camera().pos;
		Vector3f offset = new Vector3f((float) (basePoint.x - camPos.x), (float) (basePoint.y - camPos.y), (float) (basePoint.z - camPos.z));
		Matrix4f modelViewMatrix = RenderSystem.getModelViewMatrixCopy();
		if(renderOption.modelOffsetOntoMatrix()) {
			modelViewMatrix.translate(offset);
			offset.set(0, 0, 0);
		}
		GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
			.writeTransform(modelViewMatrix, new Vector4f(1.0F, 1.0F, 1.0F, 1.0F), offset, new Matrix4f());
		try (RenderPass renderPass = commandEncoder
			.createRenderPass(renderPassLabel, colorAttachmentView, Optional.empty(), depthAttachmentView, OptionalDouble.empty())) {
			renderPass.setPipeline(renderOption.pipeline());
			RenderSystem.bindDefaultUniforms(renderPass);
			renderPass.setUniform("DynamicTransforms", dynamicTransforms);
			for(var extraBindings : renderOption.extraBindings())
				extraBindings.bindExtra(renderPass);
			for (var subChunk : sortedRenderSubChunks)
				subChunk.render(renderPass);
		}
	}

	@Override public void close() {

	}

	final Long2ObjectOpenHashMap<OctreeNode> renderOctrees = new Long2ObjectOpenHashMap<>();
}
