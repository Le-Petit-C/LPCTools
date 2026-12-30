package lpctools.generic;

import it.unimi.dsi.fastutil.longs.*;
import lpctools.generic.async.AsyncUtils;
import lpctools.generic.async.TaskPriority;
import lpctools.lpcfymasaapi.Registries;
import lpctools.util.Packed;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.mutable.MutableDouble;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static lpctools.tools.ToolUtils.clearMapDataOutOfRange;

// TODO 拓展三维 ChunkedTaskInstance (SubChunkedTaskInstance?)
public class ChunkedTaskInstance implements AutoCloseable {
	private final Long2ObjectOpenHashMap<RunningTask> runningTasks = new Long2ObjectOpenHashMap<>();
	// 套两层，第一层用于启动运行前的准备，第二层才是CompletableFuture真正并行运行的任务。Consumer通过设置参数对象成员模拟返回。callbackStatus传入时初始为CONTINUE
	private final Long2ObjectOpenHashMap<DelayedTask> delayedTasks = new Long2ObjectOpenHashMap<>();
	
	private final double negPriority;
	
	private boolean scheduled = false;
	
	public static class DelayedCallback {
		public CallbackStatus callbackStatus = CallbackStatus.CONTINUE; // 准备的结果
		// 套两层，第一层是CompletableFuture异步运行的任务，第二层是任务完成后需要回到主线程中进行的最后处理
		public Supplier<Supplier<CallbackStatus>> task = null;
		public DelayedCallback() {}
	}
	
	/**
	 * 回调状态枚举，用于控制分块任务处理流程
	 */
	public enum CallbackStatus {
		/**表示当前任务已<em>成功完成</em>，移除当前任务并继续执行下一项任务*/
		CONTINUE(false, true),
		/**表示需要中断处理流程，但是当前任务已<em>成功完成</em>，不需要再次处理，故立即完全移除当前任务*/
		BREAK_FULL_COMPLETED(true, true),
		/**表示需要中断处理流程，但是当前任务<em>未完成</em>，需要保留当前任务在下次处理周期中继续执行*/
		BREAK_NOT_FULL_COMPLETED(true, false);
		public final boolean shouldBreak, isCompleted;
		CallbackStatus(boolean shouldBreak, boolean isCompleted) {
			this.shouldBreak = shouldBreak;
			this.isCompleted = isCompleted;
		}
	}
	
	public ChunkedTaskInstance() { this(0); }
	public ChunkedTaskInstance(double priority) { negPriority = -priority; }

	public CompletableFuture<Void> scheduleTask(ChunkPos pos, Consumer<DelayedCallback> delayedTask) { return scheduleTask(Packed.packChunkPos(pos), delayedTask); }
	public CompletableFuture<Void> scheduleTask(int x, int z, Consumer<DelayedCallback> delayedTask) { return scheduleTask(Packed.packChunkPos(x, z), delayedTask); }
	public CompletableFuture<Void> scheduleTask(long packedChunkPos, Consumer<DelayedCallback> delayedTask) {
		DelayedTask newTask = new DelayedTask(this, packedChunkPos, new MutableDouble(), delayedTask, new CompletableFuture<>());
		DelayedTask old = delayedTasks.put(packedChunkPos, newTask);
		HelperClass.instance.schedule(this);
		if(old != null) old.marker.completeExceptionally(new CancellationException("Replaced by another schedule task"));
		return newTask.marker;
	}

	public void cancelTask(int x, int z) { cancelTask(Packed.packChunkPos(x, z)); }

	public void cancelTask(long packedChunkPos) {
		RunningTask task = runningTasks.remove(packedChunkPos);
		if(task != null) {
			task.task.cancel(true);
			task.marker.completeExceptionally(new CancellationException("Cancelled by cancelTask(pos)"));
		}
		delayedTasks.remove(packedChunkPos);
	}
	
	public void clearTasks() {
		for (var task : runningTasks.values()) {
			task.task.cancel(true);
			task.marker.completeExceptionally(new CancellationException("Cancelled for task clear"));
		}
		runningTasks.clear();
		for (var task : delayedTasks.values()) task.marker.completeExceptionally(new CancellationException("Cancelled for task clear"));
		delayedTasks.clear();
	}

	public void clearAndWaitTasks() {
		ArrayList<CompletableFuture<?>> running = null;
		for (var task : runningTasks.values()) {
			if(running == null) running = new ArrayList<>();
			running.add(task.task);
			task.marker.completeExceptionally(new CancellationException("Cancelled for task clear"));
		}
		runningTasks.clear();
		for (var task : delayedTasks.values()) task.marker.completeExceptionally(new CancellationException("Cancelled for task clear"));
		delayedTasks.clear();
		if (running != null) {
			try { CompletableFuture.allOf(running.toArray(new CompletableFuture<?>[0])).join();
			} catch (Throwable _) {}
		}
	}
	
	public void clearTasksOutOfRange(double chunkedCamX, double chunkedCamZ, double chunkDistanceLimitSquared) {
		clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkDistanceLimitSquared, delayedTasks, null, null);
		clearMapDataOutOfRange(chunkedCamX, chunkedCamZ, chunkDistanceLimitSquared, runningTasks, null, task->task.task.cancel(true));
	}
	
	public boolean isEmpty() { return runningTasks.isEmpty() && delayedTasks.isEmpty(); }

	public boolean hasTask(long packedChunkPos) { return runningTasks.containsKey(packedChunkPos) || delayedTasks.containsKey(packedChunkPos); }
	public boolean hasDelayedTask(long packedChunkPos) { return delayedTasks.containsKey(packedChunkPos); }
	public boolean hasRunningTask(long packedChunkPos) { return runningTasks.containsKey(packedChunkPos); }

	public boolean hasTask(int x, int z) { return hasTask(Packed.packChunkPos(x, z)); }
	public boolean hasDelayedTask(int x, int z) { return hasDelayedTask(Packed.packChunkPos(x, z)); }
	public boolean hasRunningTask(int x, int z) { return hasRunningTask(Packed.packChunkPos(x, z)); }

	public boolean hasTask(ChunkPos pos) { return hasTask(Packed.packChunkPos(pos)); }
	public boolean hasDelayedTask(ChunkPos pos) { return hasDelayedTask(Packed.packChunkPos(pos)); }
	public boolean hasRunningTask(ChunkPos pos) { return hasRunningTask(Packed.packChunkPos(pos)); }
	
	@Override public void close() {
		clearTasks();
	}
	
	public LongCollection delayedTaskChunkPoses() {
		return delayedTasks.keySet();
	}
	
	static <T, U extends ChunkPriorityData> PriorityQueue<U>
	nearFirstTasks(Iterable<T> vals, Function<? super T, Collection<U>> func, double chunkedCamX, double chunkedCamZ) {
		var res = new PriorityQueue<U>(Comparator.comparingDouble(data->data.distanceCache().doubleValue()));
		for(var val : vals) {
			var tasks = func.apply(val);
			for(var task : tasks) task.updatePriority(chunkedCamX, chunkedCamZ);
			res.addAll(tasks);
		}
		return res;
	}
	
	private interface ChunkPriorityData {
		long packedChunkPos();
		ChunkedTaskInstance instance();
		MutableDouble distanceCache();
		default void updatePriority(double chunkedCamX, double chunkedCamZ) {
			long packedChunkPos = packedChunkPos();
			int chunkX = Packed.unpackChunkPosX(packedChunkPos);
			int chunkZ = Packed.unpackChunkPosZ(packedChunkPos);
			distanceCache().setValue(Math.sqrt(Mth.square(chunkX - chunkedCamX) + Mth.square(chunkZ - chunkedCamZ)) + instance().negPriority);
		}
	}
	private record RunningTask(ChunkedTaskInstance instance, long packedChunkPos, MutableDouble distanceCache,
							   CompletableFuture<Supplier<CallbackStatus>> task, CompletableFuture<Void> marker) implements ChunkPriorityData {
		void remove() {
			if(instance.runningTasks.get(packedChunkPos) == this)
				instance.runningTasks.remove(packedChunkPos);
		}
	}
	private record DelayedTask(ChunkedTaskInstance instance, long packedChunkPos, MutableDouble distanceCache,
							   Consumer<DelayedCallback> taskGenerator, CompletableFuture<Void> marker) implements ChunkPriorityData {
		void remove() {
			if(instance.delayedTasks.get(packedChunkPos) == this)
				instance.delayedTasks.remove(packedChunkPos);
		}
	}
	
	
	private static class HelperClass implements Registries.BetweenRenderFrames {
		static final HelperClass instance = new HelperClass();
		final ArrayList<ChunkedTaskInstance> tasks = new ArrayList<>();
		
		// TODO 或许可以让这个变成可配置的
		final int runningTasksLimit = Runtime.getRuntime().availableProcessors() * 2;
		
		boolean scheduled = false;
		
		void schedule(ChunkedTaskInstance taskInstance) {
			if(taskInstance.scheduled) return;
			taskInstance.scheduled = true;
			tasks.add(taskInstance);
			if(scheduled) return;
			scheduled = true;
			Registries.BETWEEN_RENDER_FRAMES.register(this);
		}
		
		@Override public void betweenFrames() {
			try (var timer = UpdateTimer.pushTimer()){
				scheduled = false;
				Registries.BETWEEN_RENDER_FRAMES.unregister(this);
				Vec3 camPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
				for(ChunkedTaskInstance taskInstance : tasks) { taskInstance.scheduled = false; }
				var cachedTasks = new ArrayList<>(tasks);
				tasks.clear();
				double chunkedCamX = camPos.x / 16 - 0.5, chunkedCamZ = camPos.z / 16 - 0.5;
				if(consumeRunningTasks(timer, chunkedCamX, chunkedCamZ, cachedTasks))
					startDelayedTasks(timer, chunkedCamX, chunkedCamZ, cachedTasks);
				for(ChunkedTaskInstance task : cachedTasks)
					if(!task.runningTasks.isEmpty() || !task.delayedTasks.isEmpty())
						schedule(task);
			}
		}
		
		boolean consumeRunningTasks(UpdateTimer timer, double chunkedCamX, double chunkedCamZ, ArrayList<ChunkedTaskInstance> tasks) {
			if(timer.isTired()) return false;
			var runningTasks = nearFirstTasks(tasks, task->task.runningTasks.values(), chunkedCamX, chunkedCamZ);
			for (RunningTask task : runningTasks) {
				if(!task.task.isDone()) continue;
				try {
					var status = task.task.join().get();
					if(status.isCompleted) {
						task.remove();
						task.marker.complete(null);
					}
					if(status.shouldBreak) return false;
				} catch (Throwable t) {
					task.remove();
					task.marker.completeExceptionally(t);
				}
				if(timer.isTired()) return false;
			}
			return true;
		}
		void startDelayedTasks(UpdateTimer timer, double chunkedCamX, double chunkedCamZ, ArrayList<ChunkedTaskInstance> tasks) {
			int availableTaskCount = runningTasksLimit;
			for(var task : tasks) availableTaskCount -= task.runningTasks.size();
			if(availableTaskCount <= 0) return;
			var delayedTasks = nearFirstTasks(tasks, task->task.delayedTasks.values(), chunkedCamX, chunkedCamZ);
			var it = delayedTasks.iterator();
			DelayedCallback delayedCallback = new DelayedCallback();
			while (it.hasNext() && availableTaskCount > 0) {
				var task = it.next();
				if(task.instance.runningTasks.containsKey(task.packedChunkPos)) continue;
				delayedCallback.task = null;
				try {
					task.taskGenerator.accept(delayedCallback);
				} catch (Throwable t) {
					task.marker.completeExceptionally(t);
				}
				if(delayedCallback.callbackStatus.isCompleted){
					task.remove();
					if(delayedCallback.task != null) {
						var runningTask = new RunningTask(task.instance, task.packedChunkPos, task.distanceCache,
							AsyncUtils.supplyAsync(delayedCallback.task, TaskPriority.TOOL_ASYNC_TASK), task.marker);
						task.instance.runningTasks.put(task.packedChunkPos, runningTask);
						--availableTaskCount;
					}
					else task.marker.complete(null);
				}
				if(timer.isTired() || delayedCallback.callbackStatus.shouldBreak) break;
			}
		}
	}
}

