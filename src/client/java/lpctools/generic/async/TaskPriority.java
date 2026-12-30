package lpctools.generic.async;

import lpctools.LPCTools;
import net.minecraft.util.Util;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;

public enum TaskPriority {
	RENDER_PREPARE(()->Integer.MAX_VALUE),
	SHAPE_MODIFY(AsyncLimitParams.maxVertexRebuild),
	SHAPE_REBUILD(AsyncLimitParams.maxIndexResort),
	TOOL_ASYNC_TASK(AsyncLimitParams.maxToolAsyncTask);

	static void updateLimitParams() {
		for(var e : values()) e.taskLimit = e.updatedTaskLimitGetter.getAsInt();
		submitExecutes();
	}

	static void execute(Runnable task, TaskPriority priority) {
		priority.queueSize.getAndIncrement();
		if(!priority.tasks.add(task)) {
			priority.queueSize.getAndDecrement();
			throw new AssertionError();
		}
		submitExecutes();
	}

	private static final Runnable submitTask = TaskPriority::chooseTaskAndExecute;
	private static final AtomicBoolean lock = new AtomicBoolean(false);
	private static final AtomicInteger submittedExecutes = new AtomicInteger();
	private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
	private final AtomicInteger queueSize = new AtomicInteger();
	private final IntSupplier updatedTaskLimitGetter;
	private volatile int taskLimit;

	TaskPriority(IntSupplier updatedTaskLimitGetter) { this.updatedTaskLimitGetter = updatedTaskLimitGetter; }

	private static Executor executor() { return Util.backgroundExecutor(); }
	private static void chooseTaskAndExecute() {
		try {
			for(var e : values()) {
				Runnable task = e.tasks.poll();
				if(task != null) {
					e.queueSize.getAndDecrement();
					task.run();
					break;
				}
			}
		} finally {
			submittedExecutes.getAndDecrement();
			submitExecutes();
		}
	}
	private static void submitExecutes() {
		// shouldSubmitExecute 若判断错误
		// 只可能是有其他线程在 updateLimitParams, execute, chooseTaskAndExecute, 或者此循环内修改了相关数值
		// 而这些位置之后都会执行到此处
		// 故最终至少会有一个线程判断正确进入循环
		while (shouldSubmitExecute() && lock.compareAndSet(false, true)) {
			try {
				while (shouldSubmitExecute()) {
					executor().execute(submitTask);
					submittedExecutes.getAndIncrement();
				}
			} catch (Throwable t) {
				LPCTools.LOGGER.warn("Failed to submit task", t);
				break;
			} finally {
				lock.set(false);
			}
		}
	}
	private static boolean shouldSubmitExecute() {
		int submitted = submittedExecutes.get();
		int required = 0;
		for(var e : values()) {
			if(required < e.taskLimit) required = Math.min(required + e.queueSize.get(), e.taskLimit);
			if(required > submitted) return true;
		}
		return false;
	}
}
