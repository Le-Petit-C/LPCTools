package lpctools.generic;

import lpctools.lpcfymasaapi.Registries;
import lpctools.util.javaex.QuietAutoCloseable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

// TODO 替换为基于时间的
public class UpdateCounter {
	public static void reset() {
		int updateLimit = GenericConfigs.updateLimitPerFrame.getAsInt();
		if(updateCount > 0) updateCount = updateLimit;
		else updateCount += updateLimit;
		// 小于0重设为0感觉是一个可选功能，不一定要做
		if(updateCount < 0) updateCount = 0;
		while (!isTired() && scheduledClearTasks.pollFirst() instanceof IntSupplier clearTask)
			updated(clearTask.getAsInt());
	}
	public static boolean reserves() { return updateCount > 0; }
	public static boolean isTired() { return updateCount <= 0; }
	public static boolean updated(int count) { return (updateCount -= count) > 0; }
	public static boolean updated() { return --updateCount > 0; }
	public static void scheduleCostiveClearTask(IntSupplier clearTask) {
		scheduledClearTasks.addLast(clearTask);
	}

	public static void scheduleCostiveClearTask(QuietAutoCloseable toClose, int size) {
		scheduleCostiveClearTask(() -> {
			toClose.close();
			return size;
		});
	}

	public static <T extends QuietAutoCloseable> void scheduleCostiveClearTask(@Nullable T toClose, ToIntFunction<T> sizeGetter) {
		if(toClose == null) return;
		scheduleCostiveClearTask(() -> {
			int res = sizeGetter.applyAsInt(toClose);
			toClose.close();
			return res;
		});
	}

	private static int updateCount = 0;
	private static final ArrayDeque<IntSupplier> scheduledClearTasks = new ArrayDeque<>();

	static {
		Registries.BETWEEN_RENDER_FRAMES.register(UpdateCounter::reset);
	}
}
