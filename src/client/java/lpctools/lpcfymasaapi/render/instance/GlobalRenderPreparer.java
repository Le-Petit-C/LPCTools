package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.systems.CommandEncoder;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderTiming;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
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
			for(RenderInstance2 instance : timing.instances)
				prepareTasks.add(instance.renderPrepare(context, taskHeap));
		}
	}

	@Override public void betweenFrames() {
		for(var task : prepareTasks) task.join();
		prepareTasks.clear();

		taskHeap.pourOut((_, node) -> {
			GenericUtils.supplyAsync(node.prepareUpdate(lastCameraPos, false))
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
	private final ArrayList<CompletableFuture<Void>> prepareTasks = new ArrayList<>();
	private final ConcurrentLinkedQueue<CompletedAsyncTask> completedAsyncTasks = new ConcurrentLinkedQueue<>();
	private Vec3 lastCameraPos = Vec3.ZERO;
	private int submittedTaskCount = 0;

	private GlobalRenderPreparer() {
		Registries.PRE_MAIN.register(this);
		Registries.BETWEEN_RENDER_FRAMES.register(this);
	}

	private interface CompletedAsyncTask {
		RenderInstance2 instance();
		Consumer<CommandEncoder> task();
	}

	private record NormallyCompletedAsyncTask(RenderInstance2 instance, Consumer<CommandEncoder> task) implements CompletedAsyncTask {}
	private record ExceptionallyCompletedAsyncTask(RuntimeException t) implements CompletedAsyncTask {
		ExceptionallyCompletedAsyncTask(Throwable t) { this(t instanceof RuntimeException re ? re : new CompletionException(t)); }
		@Override public RenderInstance2 instance() { throw t; }
		@Override public Consumer<CommandEncoder> task() { throw t; }
	}
}
