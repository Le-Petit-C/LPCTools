package lpctools.util.inGame;

import lpctools.util.GameTime;
import lpctools.util.data.minecraft.Vector3fEx;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.NonNull;

import java.util.*;

import static lpctools.generic.Bypassing.blockBreakBypass;
import static lpctools.util.inGame.BlockBreakBypassMethod.*;
import static lpctools.util.inGame.BlockOperationRunner.*;

public class BlockBreaking extends BasicBlockOperation<BlockBreaking, BlockBreaking.BreakState, BlockBreaking.BlockBreakRunner> {
	public enum BreakState implements ResultMarkedState{
		SUCCEEDED(true, true),
		BREAKING(false, false),
		WAITING(false, false),
		CANCELED(true, false);
		public final boolean isResultState, succeeded;
		BreakState(boolean isResultState, boolean succeeded) {
			this.isResultState = isResultState;
			this.succeeded = succeeded;
		}
		@Override public boolean isResultState() { return isResultState; }
		@Override public boolean succeeded() { return succeeded; }
	}

	@Override public BlockBreaking getThis() { return this; }
	@Override public BreakState getCancelState() { return BreakState.CANCELED; }

	@Override
	@NonNull BlockBreakRunner getRunner() { return runner; }

	public static BlockBreaking scheduleBreak(BlockPos pos) { return new BlockBreaking(pos); }

	public static BlockBreaking scheduleRemoveOnResultBreakIfAbsent(Map<BlockPos, BlockBreaking> map, BlockPos pos) {
		return map.computeIfAbsent(pos.immutable(), p->{
			var res = BlockBreaking.scheduleBreak(p);
			res.appendRemoveOnResultCallback(map);
			return res;
		});
	}

	public static BlockBreakingCollection createBreakingCollection() { return new BlockBreakingCollection(); }

	public static class BlockBreakingCollection implements QuietAutoCloseable {
		private final HashMap<BlockPos, BlockBreaking> breakingCache = new HashMap<>();
		private final HashSet<BlockPos> posCache = new HashSet<>();
		public interface BreakingScheduler extends QuietAutoCloseable { void scheduleBreak(BlockPos pos); }

		public void clear() {
			ArrayList<BlockBreaking> stored = new ArrayList<>(breakingCache.values());
			stored.forEach(BlockBreaking::cancel);
			breakingCache.clear();
		}

		public BreakingScheduler startUpdateBreakings() {
			posCache.addAll(breakingCache.keySet());
			return new BreakingScheduler() {
				@Override public void scheduleBreak(BlockPos pos) {
					scheduleRemoveOnResultBreakIfAbsent(breakingCache, pos);
					posCache.remove(pos);
				}
				@Override public void close() {
					posCache.forEach(p->breakingCache.remove(p).cancel());
					posCache.clear();
				}
			};
		}
		@Override public void close() { clear(); }
	}

	private BlockBreaking(BlockPos pos) {
		super(pos, BreakState.WAITING);
		scheduleUpdate();
	}

	public static boolean progressedLastTick() { return runner.lastProgressTick + 1 >= GameTime.getClientTickCount(); }

	/**
	 * 用于检测转向是否会打断正在执行的挖掘操作，并尝试给出一个不会打断挖掘操作的替代方向。
	 */
	public interface BreakingTester {

		/**
		 * 检测当前的转向是否会打断正在执行的挖掘操作，并尝试寻找一个不会打断挖掘操作的方向。
		 *
		 * <p>返回值约定：
		 * <ul>
		 *     <li>返回 {@code true}：转向会打断正在执行的挖掘操作，但找到了一个不会打断挖掘操作的方向，并将其写入 {@code resVec}；</li>
		 *     <li>返回 {@code false}：转向不会打断正在执行的挖掘操作，或者转向会打断挖掘操作但找不到不会打断挖掘操作的方向。</li>
		 * </ul>
		 *
		 * @param resVec 用于接收找到的合适方向；仅在返回 {@code true} 时内容有效，返回 {@code false} 时调用方不应读取
		 * @return 找到不会打断挖掘操作的合适方向时返回 {@code true}，否则返回 {@code false}
		 */
		boolean testBreakingDirection(Vector3fEx resVec);
	}

	/**
	 * 创建一个用于检测转向是否会打断正在执行的挖掘操作的 {@link BreakingTester}。
	 *
	 * @return 新的 {@link BreakingTester} 实例
	 */
	public static BreakingTester createBreakingTester(InGameManager manager) { return runner.createBreakingTester(manager); }

	private static final BlockBreakRunner runner = new BlockBreakRunner();

	static class BlockBreakRunner extends BlockOperationRunner<BlockBreaking, StatusCalculator, BlockBreakBypassMethod> {
		long lastProgressTick;

		BlockBreakRunner() { super(blockBreakBypass); }
		@Override protected boolean prepare(TickOperationBasicData<StatusCalculator> data) {
			return !data.manager().gameModeExtraData().continueBreakUpdatedThisTick();
		}

		@Override protected boolean forEachPrepare(TickOperationBasicData<StatusCalculator> data) {
			return !data.manager().isDestroying();
		}

		@Override protected boolean forEachAction(TickOperationBasicData<StatusCalculator> data, BlockPos pos, Collection<BlockBreaking> operationInstances) {
			// assert !data.manager().isDestroying();
			if(data.bypassCalculator().getHitDirection(pos) instanceof Direction direction) {
				BreakState resultState;
				if(!data.manager().getBlockState(pos).isAir()) {
					data.manager().startDestroyBlock(pos, direction);
					data.limit().costBreakBlock();
					resultState = data.manager().isDestroying() ? BreakState.BREAKING : BreakState.SUCCEEDED;
				}
				else resultState = BreakState.SUCCEEDED;
				breakState(operationInstances, resultState);
			}
			if(!data.manager().isDestroying()) {
				if(!data.manager().getBlockState(pos).isAir()) {
					if(data.bypassCalculator().getTargetDirection(pos, data.vec3fCache()))
						data.rotSet().setIfCloser(data.vec3fCache());
				}
			}
			return data.manager().isDestroying();
		}

		@Override protected void afterAction(TickOperationBasicData<StatusCalculator> data) {
			if (data.manager().isDestroying()) {
				BlockPos pos = data.manager().getDestroyBlockPos();
				if (data.bypassCalculator().getTargetDirection(pos, data.vec3fCache()))
					data.rotSet().setIfCloser(data.vec3fCache());
				Direction direction = data.bypassCalculator().getHitDirection(pos);
				if(direction == null || !map.containsKey(pos)) {
					data.manager().stopDestroyBlock();
					breakState(pos, BreakState.WAITING);
				}
				else {
					if (data.manager().continueDestroyBlock(pos, direction)) {
						data.manager().addBreakingBlockEffect(pos, direction);
						data.manager().swing(InteractionHand.MAIN_HAND);
					}
				}
				if(!data.manager().isDestroying()) breakState(pos, BreakState.SUCCEEDED);
				else lastProgressTick = GameTime.getClientTickCount();
			}
		}
		private void breakState(BlockPos pos, BreakState state) { breakState(getOperations(pos), state); }
		private void breakState(Collection<BlockBreaking> breakings, BreakState state) {
			if(breakings == null) return;
			for(BlockBreaking breaking : breakings) breaking.setState(state);
		}
		private BreakingTester createBreakingTester(InGameManager manager) {
			if (manager.isDestroying()) {
				BlockPos destroyingPos = manager.getDestroyBlockPos();
				if (map.containsKey(destroyingPos)) {
					StatusCalculator calculator = createBypassCalculator(manager);
					return v -> {
						if (calculator.getHitDirection(destroyingPos) != null) return false;
						else return calculator.getTargetDirection(destroyingPos, v);
					};
				}
			}
			return _ -> false;
		}
	}
}
