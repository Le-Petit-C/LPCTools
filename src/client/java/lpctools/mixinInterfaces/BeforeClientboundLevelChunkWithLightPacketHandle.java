package lpctools.mixinInterfaces;

import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

import java.util.ArrayList;

public interface BeforeClientboundLevelChunkWithLightPacketHandle {
	/**
	 * 返回 true 表示已接管后续分发，必须且只能调用一次 furtherOperation；
	 * 返回 false 表示自动继续。further 在哪个线程调用，后续 handler 就在哪个线程执行；
	 * 最终 origin 会通过 ensureRunningOnSameThread 把 packet 排回主线程。
	 * 耗时逻辑可异步，但要注意 packet 顺序和进一步处理的时机。
	 */
	boolean beforeClientboundLevelChunkWithLightPacketHandle(ClientboundLevelChunkWithLightPacket packet, Further furtherOperation);

	static Input generateRunner(Iterable<BeforeClientboundLevelChunkWithLightPacketHandle> runners) {
		return (listener, packet, origin) -> {
			ArrayList<BeforeClientboundLevelChunkWithLightPacketHandle> handlers = null;
			for (var runner : runners) {
				if (handlers == null) handlers = new ArrayList<>();
				handlers.addLast(runner);
			}
			if (handlers != null) Helper.generateFurther(listener, origin, handlers, 0).further(packet);
			else origin.call(listener, packet);
		};
	}

	interface Further {
		void further(ClientboundLevelChunkWithLightPacket packet);
	}
	interface Input {
		void input(ClientGamePacketListener instance, ClientboundLevelChunkWithLightPacket packet, Origin origin);
	}
	interface Origin {
		void call(ClientGamePacketListener instance, ClientboundLevelChunkWithLightPacket packet);
	}

	class Helper {
		private static Further generateFurther(
			ClientGamePacketListener instance, Origin origin,
			ArrayList<BeforeClientboundLevelChunkWithLightPacketHandle> handlers, int index
		) {
			return (packet) -> {
				for (int i = index; i < handlers.size(); ++i) {
					if (handlers.get(i).beforeClientboundLevelChunkWithLightPacketHandle(packet, generateFurther(instance, origin, handlers, i + 1)))
						return;
				}
				origin.call(instance, packet);
			};
		}
	}
}
