package lpctools.util.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * 并发对象缓存（对象池）：尽量复用对象，减少分配。方法均线程安全
 *
 * <p>两级结构：每个线程一个本地杂志（{@link ThreadLocal}，最多 {@value #MAX_LOCAL} 个对象），
 * 绝大多数的 {@link #get()} / {@link #restore(Object)} 只碰它，因此热路径上没有共享内存访问；
 * 全局 {@code 1 << bits} 个带自旋锁的桶只在本地溢出、或本地为空时兜底。
 *
 * <p>{@link #get()} 在缓存为空时用构造时传入的 {@code supplier} 新建一个对象；
 * {@link #restore(Object)} 在兜底桶忙时会直接丢弃对象，所以本类不保证对象一定被复用。
 *
 * <p>本类不会修改对象内容：如果对象持有大引用，归还前请自行置空，否则这些引用会被池子一直持有。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public class ConcurrentObjectCache<T> {
	private static final int HALF_LOCAL = 32;
	private static final int MAX_LOCAL = HALF_LOCAL * 2;
	private static final int bits = 4;
	private static final boolean useGlobal = true;
	private volatile ThreadLocal<ArrayList<T>> localNodeStore;
	private final AtomicBoolean[] isTaken;
	private final ArrayList[] caches;
	private final Supplier<T> supplier;

	public ConcurrentObjectCache(Supplier<T> supplier) {
		int n = 1 << bits;
		resetLocal();
		isTaken = new AtomicBoolean[n];
		caches = new ArrayList[n];
		this.supplier = supplier;
		Arrays.setAll(isTaken, _ -> new AtomicBoolean(false));
		Arrays.setAll(caches, _ -> new ArrayList<>());
	}

	/**
	 * 归还一个对象：优先放进当前线程的本地杂志；本地满了再溢到全局桶；全局也放不下就丢弃。
	 */
	public void restore(T obj) {
		var local = localNodeStore.get();
		if(local.size() < MAX_LOCAL) {
			local.addLast(obj);
			return;
		}
		if(!useGlobal) return;
		int prevSize = isTaken.length;
		int i = ThreadLocalRandom.current().nextInt(isTaken.length);
		for (int tried = 0; tried < bits; ++tried) {
			AtomicBoolean lock = isTaken[i];
			if(lock.compareAndSet(false, true)) {
				ArrayList<T> list = caches[i];
				if (list.size() > prevSize && tried + 1 < bits) {
					prevSize = list.size();
					lock.set(false);
					continue;
				}
				list.addLast(obj);
				while (local.size() != HALF_LOCAL)
					list.addLast(local.removeLast());
				lock.set(false);
				return;
			}
			i = nextIndex(i);
		}
	}

	/**
	 * 取一个对象：本地杂志空了就从全局桶借一批回来；仍然没有就用 {@code supplier} 新建。
	 */
	public T get() {
		var local = localNodeStore.get();
		if(!local.isEmpty()) return local.removeLast();
		if(useGlobal) {
			int i = ThreadLocalRandom.current().nextInt(isTaken.length);
			for(int tried = 0; tried < bits; ++tried) {
				AtomicBoolean lock = isTaken[i];
				if(lock.compareAndSet(false, true)) {
					ArrayList<T> list = caches[i];
					T res = list.isEmpty() ? null : list.removeLast();
					if(res != null) {
						while (local.size() != HALF_LOCAL && !list.isEmpty())
							local.addLast(list.removeLast());
					}
					lock.set(false);
					if(res != null) return res;
				}
				i = nextIndex(i);
			}
		}
		return supplier.get();
	}

	/**
	 * 清空缓存：逐个桶 tryLock 清空全局桶，并换掉 {@link ThreadLocal} 让各线程下次拿到新的本地杂志。
	 */
	public void clear() {
		resetLocal();
		for(int i = 0; i < (1 << bits); ++i) {
			AtomicBoolean lock = isTaken[i];
			if(lock.compareAndSet(false, true)) {
				caches[i].clear();
				lock.set(false);
			}
		}
	}

	/**
	 * 把 {@link ThreadLocal} 换成新的实例：所有线程下一次 get/restore 都会拿到一个空的本地杂志。
	 *
	 * <p>典型用途是<b>切换线程池</b>：让旧线程的杂志不再影响新线程。
	 *
	 * <p>注意它只是"丢弃"，不是"回收"：旧杂志里的对象既不回收也不回到全局桶，
	 * 要等线程下次访问某个 ThreadLocal 时被清理、最终由 GC 回收；全局桶不受影响，
	 * 新线程仍然可以从桶里借到对象。
	 */
	public void resetLocal() {
		localNodeStore = ThreadLocal.withInitial(ArrayList::new);
	}

	private int nextIndex(int i) {
		int next = i + 1;
		return next == isTaken.length ? 0 : next;
	}
}
