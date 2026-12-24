package lpctools.util.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import lpctools.util.MathUtils;
import lpctools.util.data.minecraft.Vector3fEx;
import lpctools.util.inGame.BlockBreaking;
import lpctools.util.inGame.InGameManager;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Vector2f;
import org.joml.Vector3fc;

import static lpctools.generic.Bypassing.*;
import static lpctools.util.MathUtils.*;

public class PlayerRotManaging {
	private static final Vector2f targetRot = new Vector2f();
	private static boolean hasTargetRot = false;
	private static boolean rotModifiedLastTick = false;

	public static void setTargetRot(float YRot, float XRot) {
		targetRot.y = modToCenter(YRot, Mth.TWO_PI);
		targetRot.x = Math.clamp(XRot, -Mth.HALF_PI, Mth.HALF_PI);
		hasTargetRot = true;
	}

	public static class CloserRotSet implements QuietAutoCloseable {
		private final float playerYRot, playerXRot;
		private final float targetDistSqr = (float)square(maxRotateSpeed.getAsDouble());
		private float currentDistSqr = Float.POSITIVE_INFINITY;
		private float targetYRot, targetXRot;
		private CloserRotSet(float playerYRot, float playerXRot) {
			this.playerYRot = playerYRot;
			this.playerXRot = playerXRot;
		}
		public void setIfCloser(float YRot, float XRot) {
			float distSqr = rotDistanceSquared(playerYRot, playerXRot, YRot, XRot);
			boolean shouldExchange;
			if(distSqr < targetDistSqr) {
				if(currentDistSqr < targetDistSqr) shouldExchange = distSqr > currentDistSqr;
				else shouldExchange = true;
			}
			else {
				if(currentDistSqr < targetDistSqr) shouldExchange = false;
				else shouldExchange = distSqr < currentDistSqr;
			}
			if(shouldExchange) {
				currentDistSqr = distSqr;
				targetYRot = YRot;
				targetXRot = XRot;
			}
		}

		public void setIfCloser(Vector3fc target) {
			float YRot = MathUtils.YRotOrDefault(target.x(), target.y(), target.z(), playerYRot);
			float XRot = MathUtils.XRotOrDefault(target.x(), target.y(), target.z(), playerXRot);
			setIfCloser(YRot, XRot);
		}

		@Override public void close() {
			if(Float.isFinite(currentDistSqr)) setTargetRotIfCloser(playerYRot, playerXRot, targetYRot, targetXRot);
		}
	}

	public static CloserRotSet closerRotSet(float playerYRot, float playerXRot) { return new CloserRotSet(playerYRot, playerXRot); }
	public static CloserRotSet closerRotSet(InGameManager manager) { return closerRotSet(manager.yRotLast(), manager.xRotLast()); }

	public static void setTargetRotIfCloser(float playerYRot, float playerXRot, float YRot, float XRot) {
		float targetYRot = modToCenter(YRot, Mth.TWO_PI);
		float targetXRot = Math.clamp(XRot, -Mth.HALF_PI, Mth.HALF_PI);
		if(!hasTargetRot || MathUtils.rotDistanceSquared(playerYRot, playerXRot, targetYRot, targetXRot)
			< MathUtils.rotDistanceSquared(playerYRot, playerXRot, PlayerRotManaging.targetRot.y, PlayerRotManaging.targetRot.x)
		) setTargetRot(YRot, XRot);
	}

	public static void setTargetRotIfCloser(InGameManager manager, float YRot, float XRot) {
		setTargetRotIfCloser(manager.yRotLast(), manager.xRotLast(), YRot, XRot);
	}

	public static void setTargetRotIfCloser(InGameManager manager, Vector3fc target) {
		float YRot = MathUtils.YRotOrDefault(target.x(), target.y(), target.z(), manager.yRotLast());
		float XRot = MathUtils.XRotOrDefault(target.x(), target.y(), target.z(), manager.xRotLast());
		PlayerRotManaging.setTargetRotIfCloser(manager, YRot, XRot);
	}

	@ApiStatus.Internal
	public static void wrapSendPositionInTick(LocalPlayer player, Operation<Void> original, Vector2f rotLastDegrees) {
		if(!rotModifiedLastTick && !hasTargetRot)
			original.call(player);
		else {
			Vector2f suppressedRotDegrees = new Vector2f(player.getXRot(), player.getYRot());
			Vector2f suppressedRot = new Vector2f(suppressedRotDegrees).mul(Mth.PI / 180);
			Vector2f targetRot = new Vector2f();
			Vector2f rotLast = new Vector2f(rotLastDegrees).mul(Mth.PI / 180);
			if (hasTargetRot) targetRot.set(PlayerRotManaging.targetRot);
			else targetRot.set(suppressedRot);
			if(restrictRotateSpeed.getBooleanValue()) clampRot(rotLast, targetRot);
			setPlayerRot(player, targetRot);
			InGameManager manager = InGameManager.get();
			if(manager != null) {
				BlockBreaking.BreakingTester tester = BlockBreaking.createBreakingTester(manager);
				Vector3fEx directionVec = new Vector3fEx();
				if(restrictRotateSpeed.getBooleanValue() && tester.testBreakingDirection(directionVec))
					setPlayerRot(player, clampRot(rotLast, MathUtils.XYRotOrDef(directionVec, rotLast, targetRot)));
				if(!restrictRotateSpeed.getBooleanValue() || !forceClampRotateSpeed.getBooleanValue()) {
					if(tester.testBreakingDirection(directionVec))
						setPlayerRot(player, MathUtils.XYRotOrDef(directionVec, rotLast, targetRot));
				}
			}
			try {
				original.call(player);
			} finally {
				setPlayerRotDegrees(player, suppressedRotDegrees);
			}
			rotModifiedLastTick = !targetRot.equals(suppressedRot);
			hasTargetRot = false;
		}
	}

	private static Vector2f clampRot(Vector2f rotLast, Vector2f rotToClamp) {
		Vector2f dRot = new Vector2f(rotToClamp.x - rotLast.x, modToCenter(rotToClamp.y - rotLast.y, Mth.PI * 2));
		float rotDistance = dRot.length();
		float maxRotSpeed = (float) maxRotateSpeed.getDoubleValue();
		if(rotDistance > maxRotSpeed) {
			float k = maxRotSpeed / rotDistance;
			rotLast.fma(k, dRot, rotToClamp);
		}
		return rotToClamp;
	}

	private static void setPlayerRot(LocalPlayer player, Vector2f rot) {
		final float scaler = 180 / Mth.PI;
		player.setYRot(rot.y * scaler);
		player.setXRot(rot.x * scaler);
	}

	private static void setPlayerRotDegrees(LocalPlayer player, Vector2f rotDegrees) {
		player.setYRot(rotDegrees.y);
		player.setXRot(rotDegrees.x);
	}
}
