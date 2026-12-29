package lpctools.generic;

import lpctools.lpcfymasaapi.Registries;
import lpctools.util.javaex.QuietAutoCloseable;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayDeque;

/**
 * <p>更新计时器，用于限制每帧的主线程可推迟操作，避免占用主线程时间过多导致高卡顿
 * <p>应当仅在主线程中被使用
 */
public interface UpdateTimer extends QuietAutoCloseable {
	boolean isTired();
	void costExtraNanos(long nanos);

	static void scheduleCostiveCloseable(QuietAutoCloseable clearTask) { TimerSource.instance.scheduleCostiveClearTask(clearTask); }
	static UpdateTimer pushTimer() { return TimerSource.instance.push(); }
	static void notifyLimitConfigChanged() { TimerSource.instance.notifyLimitConfigChanged(); }

	@ApiStatus.Internal static Registries.BetweenRenderFrames timerSource() { return TimerSource.instance; }
}

class TimerSource implements UpdateTimer, Registries.BetweenRenderFrames {
	static final TimerSource instance = new TimerSource();
	static { instance.notifyLimitConfigChanged(); }

	@Override public boolean isTired() {
		long currentNano = System.nanoTime();
		updateTimer -= currentNano - startNano;
		startNano = currentNano;
		return updateTimer <= 0;
	}

	@Override public void costExtraNanos(long nanos) { updateTimer -= nanos; }

	@Override public void close() {
		if(--depth == 0) updateTimer -= System.nanoTime() - startNano;
	}

	@Override public void betweenFrames() {
		updateTimer = Math.clamp(updateTimer + updateLimit, 0, updateLimit);
		try(UpdateTimer timerSource = push()) {
			while (!timerSource.isTired()) {
				QuietAutoCloseable clearTask = scheduledClearTasks.pollFirst();
				if (clearTask == null) break;
				clearTask.close();
			}
		}
	}

	final ArrayDeque<QuietAutoCloseable> scheduledClearTasks = new ArrayDeque<>();
	int depth;
	long updateTimer = 0, updateLimit;
	long startNano;

	TimerSource push() {
		if(depth++ == 0) startNano = System.nanoTime();
		return this;
	}

	void scheduleCostiveClearTask(QuietAutoCloseable clearTask) { scheduledClearTasks.addLast(clearTask); }

	void notifyLimitConfigChanged() {
		updateLimit = (long) (GenericConfigs.updateMillisLimitPerFrame.getDoubleValue() * 1000000);
		updateTimer = Math.clamp(updateTimer, 0, updateLimit);
	}
}

