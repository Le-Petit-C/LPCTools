package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.objects.ObjectHeapPriorityQueue;
import lpctools.util.data.ConcurrentObjectCache;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Range;
import org.jspecify.annotations.NonNull;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 一个限制元素数量的带优先级的堆
 * priority 越大，优先级越高
 * 元素数量到达上限后再加元素会将加入后优先级最低的元素抛弃
 * 但是优先级不小于 1 的元素总会保留
 * TODO: 周期更新并决定是否 trim
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class LimitedHeap<T> implements PrioritizedConsumer<T> {
	private final ObjectHeapPriorityQueue<PriEntry<T>> taskHeap = new ObjectHeapPriorityQueue<>();
	private final ConcurrentObjectCache<PriEntry<T>> cache = new ConcurrentObjectCache<>(PriEntry::new);
	private final ArrayBlockingQueue<PriEntry<T>> taskQueue = new ArrayBlockingQueue<>(64);
	private final AtomicBoolean hasThreadCleaningQueue = new AtomicBoolean(false);
	private PriEntry[] pourOutCache = new PriEntry[0];
	private int weakSizeLimit = 16;

	// add 是线程安全的，pourOut 和 setLimit 不是
	@Override public void add(double priority, T node) {
		try {
			taskQueue.put(cache.get().set(priority, node));
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
		while (!taskQueue.isEmpty() && !hasThreadCleaningQueue.getAndSet(true)) {
			try {
				while (taskQueue.poll() instanceof PriEntry<T> container) {
					if (taskHeap.size() >= weakSizeLimit) {
						if(taskHeap.first().priority < container.priority) {
							if(taskHeap.first().priority < 1)
								cache.restore(taskHeap.dequeue().clear());
						}
						else if(container.priority < 1) continue;
					}
					taskHeap.enqueue(container);
				}
			} finally {
				hasThreadCleaningQueue.set(false);
			}
		}
	}

	interface TaskConsumer<T> { void accept(double priority, T node); }

	void pourOut(TaskConsumer<T> consumer) {
		if(taskHeap.size() > pourOutCache.length)
			pourOutCache = new PriEntry[Math.max(pourOutCache.length * 2, taskHeap.size())];
		int i = 0;
		while(!taskHeap.isEmpty()) pourOutCache[i++] = taskHeap.dequeue();
		while (i != 0) {
			var task = pourOutCache[--i];
			consumer.accept(task.priority, (T) task.obj);
			cache.restore(task.clear());
		}
	}

	void setLimit(@Range(from = 1, to = Integer.MAX_VALUE / 2) int limit) {
		weakSizeLimit = limit;
		while (taskHeap.size() > limit) cache.restore(taskHeap.dequeue().clear());
	}

	private static class PriEntry<T> implements Comparable<PriEntry<T>> {
		double priority;
		T obj;

		PriEntry() {}

		@Override public int compareTo(LimitedHeap.@NonNull PriEntry o) {
			return Double.compare(priority, o.priority);
		}

		@Contract("->this")
		PriEntry<T> clear() {
			obj = null;
			return this;
		}

		@Contract("_,_->this")
		PriEntry<T> set(double priority, T obj) {
			this.priority = priority;
			this.obj = obj;
			return this;
		}
	}
}
