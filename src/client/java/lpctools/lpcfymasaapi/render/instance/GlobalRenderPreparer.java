package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import lpctools.lpcfymasaapi.Registries;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;

public class GlobalRenderPreparer implements Registries.WorldPreMainRender, Registries.BetweenRenderFrames {
	public static void init() {}

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		taskHeap.setLimit(Math.max(InstanceUtils.updateTaskLimit - submittedTaskCount, 1));
		var cameraPos = lastCameraPos = context.camera().pos;
		var frustum = lastFrustum = new Frustum(context.frustum());
		fb = context.fb();
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.renderPrepare(cameraPos, frustum, taskHeap);
		}
	}

	@Override public void betweenFrames() {
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.joinPrepare();
		}
		taskHeap.pourOut((_, node) -> {
			CompletableFuture.supplyAsync(node.prepareUpdate(lastCameraPos, lastFrustum, false), Util.backgroundExecutor())
				.whenComplete(
					(task, exception) -> {
						if(exception == null) completedAsyncTasks.add(new NormallyCompletedAsyncTask(node.renderInstance, task));
						else completedAsyncTasks.add(new ExceptionallyCompletedAsyncTask(exception));
					}
				);
			++submittedTaskCount;
		});
		while(completedAsyncTasks.poll() instanceof CompletedAsyncTask task) {
			task.instance().enqueueEncoderTask(task.task());
			--submittedTaskCount;
		}
		// 顶点/索引缓冲的上传只能在没有 render pass 打开时做，而这个时机（本帧渲染完成、提交之后）
		// 正好合适：既不在帧首挤占时间，又比下一帧的 PRE_MAIN 更早，不会多出一帧延迟
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.flushEncoderTasks(encoder);
		}
	}

	void render(@Nullable RenderPass pass, RenderInstance instance) {
		if(fb == null) return;
		instance.render(pass, lastCameraPos, fb);
	}

	static final GlobalRenderPreparer instance = new GlobalRenderPreparer();

	private final LimitedHeap<OctreeNode> taskHeap = new LimitedHeap<>();
	private final ConcurrentLinkedQueue<CompletedAsyncTask> completedAsyncTasks = new ConcurrentLinkedQueue<>();
	private Vec3 lastCameraPos = null;
	private Frustum lastFrustum = null;
	private RenderTarget fb = null;
	private int submittedTaskCount = 0;

	private GlobalRenderPreparer() {
		Registries.PRE_MAIN.register(this);
		Registries.BETWEEN_RENDER_FRAMES.register(this);
	}

	private interface CompletedAsyncTask {
		RenderInstance instance();
		EncoderTask task();
	}

	private record NormallyCompletedAsyncTask(RenderInstance instance, EncoderTask task) implements CompletedAsyncTask {}
	private record ExceptionallyCompletedAsyncTask(RuntimeException t) implements CompletedAsyncTask {
		ExceptionallyCompletedAsyncTask(Throwable t) { this(t instanceof RuntimeException re ? re : new CompletionException(t)); }
		@Override public RenderInstance instance() { throw t; }
		@Override public EncoderTask task() { throw t; }
	}
}
