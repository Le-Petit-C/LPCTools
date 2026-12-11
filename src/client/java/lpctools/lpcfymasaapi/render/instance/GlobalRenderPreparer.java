package lpctools.lpcfymasaapi.render.instance;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderTiming;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

public class GlobalRenderPreparer implements Registries.WorldPreMainRender, Registries.BetweenRenderFrames {
	public static void init() {}

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		taskHeap.setLimit(Math.max(InstanceUtils.updateTaskLimit - submittedTaskCount, 1));
		lastCameraPos = context.camera().pos;
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.renderPrepare(context, taskHeap);
		}
	}

	@Override public void betweenFrames() {
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.joinPrepare();
		}
		taskHeap.pourOut((_, node) -> {
			CompletableFuture.supplyAsync(node.prepareUpdate(lastCameraPos, false), Util.backgroundExecutor())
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
	}

	@SuppressWarnings("unused") private static final GlobalRenderPreparer instance = new GlobalRenderPreparer();

	private final LimitedHeap<OctreeNode> taskHeap = new LimitedHeap<>();
	private final ConcurrentLinkedQueue<CompletedAsyncTask> completedAsyncTasks = new ConcurrentLinkedQueue<>();
	private Vec3 lastCameraPos = Vec3.ZERO;
	private int submittedTaskCount = 0;

	private GlobalRenderPreparer() {
		Registries.PRE_MAIN.register(this);
		Registries.BETWEEN_RENDER_FRAMES.register(this);
	}

	private interface CompletedAsyncTask {
		RenderInstance instance();
		Consumer<CommandEncoder> task();
	}

	private record NormallyCompletedAsyncTask(RenderInstance instance, Consumer<CommandEncoder> task) implements CompletedAsyncTask {}
	private record ExceptionallyCompletedAsyncTask(RuntimeException t) implements CompletedAsyncTask {
		ExceptionallyCompletedAsyncTask(Throwable t) { this(t instanceof RuntimeException re ? re : new CompletionException(t)); }
		@Override public RenderInstance instance() { throw t; }
		@Override public Consumer<CommandEncoder> task() { throw t; }
	}
}
