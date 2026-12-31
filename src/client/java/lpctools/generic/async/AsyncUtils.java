package lpctools.generic.async;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class AsyncUtils {
	public static CompletableFuture<Void> runAsync(Runnable task, TaskPriority taskType) {
		CompletableFuture<Void> res = new CompletableFuture<>();
		TaskPriority.execute(() -> {
			if(res.isDone()) return;
			try {
				task.run();
				res.complete(null);
			} catch (Throwable e) {
				res.completeExceptionally(e);
			}
		}, taskType);
		return res;
	}

	public static <T> CompletableFuture<T> supplyAsync(Supplier<T> task, TaskPriority taskType) {
		CompletableFuture<T> res = new CompletableFuture<>();
		TaskPriority.execute(() -> {
			if(res.isDone()) return;
			try {
				res.complete(task.get());
			} catch (Throwable e) {
				res.completeExceptionally(e);
			}
		}, taskType);
		return res;
	}
}
