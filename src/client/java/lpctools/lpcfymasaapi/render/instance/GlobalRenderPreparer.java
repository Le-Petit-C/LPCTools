package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import lpctools.generic.RenderLimitParams;
import lpctools.generic.async.AsyncUtils;
import lpctools.lpcfymasaapi.Registries;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;

public class GlobalRenderPreparer implements Registries.WorldPreMainRender, Registries.BetweenRenderFrames, ClientTickEvents.EndTick {
	public static void init() {}

	@Override public void onRenderWorldPreMain(Registries.MASAWorldRenderContext context) {
		taskHeap.setLimit(Math.max(InstanceUtils.updateTaskLimit - submittedTaskCount, 1));
		var cameraPos = lastCameraPos = context.camera().pos;
		var frustum = lastFrustum = new Frustum(context.frustum());
		double moveSpeed = this.moveSpeed;
		fb = context.fb();
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.renderPrepare(cameraPos, moveSpeed, frustum, taskHeap);
		}
	}

	@Override public void betweenFrames() {
		for(RenderTiming timing : RenderTiming.values()) {
			for(RenderInstance instance : timing.runner())
				instance.joinPrepare();
		}
		double moveSpeed = this.moveSpeed;
		taskHeap.pourOut((_, node) -> {
			EncoderTask.EncoderTaskSupplier taskSupplier = node.prepareUpdate(lastCameraPos, moveSpeed, lastFrustum, false);
			AsyncUtils.supplyAsync(taskSupplier, taskSupplier.taskType())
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

	@Override public void onEndTick(@NonNull Minecraft client) {
		double factor = Math.exp(-RenderLimitParams.speedEaseFactor.getDoubleValue() / 20);
		LocalPlayer player = Minecraft.getInstance().player;
		double newSpeed;
		if(player == null) newSpeed = 0;
		else newSpeed = Math.sqrt(player.position().distanceToSqr(player.xOld, player.yOld, player.zOld)) * (20.0 / 16);
		moveSpeed = Math.min(RenderLimitParams.speedCap.getDoubleValue(), moveSpeed * factor + (1 - factor) * newSpeed);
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
	private double moveSpeed = 0;

	private GlobalRenderPreparer() {
		Registries.PRE_MAIN.register(this);
		Registries.BETWEEN_RENDER_FRAMES.register(this);
		Registries.END_CLIENT_TICK.register(this);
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
