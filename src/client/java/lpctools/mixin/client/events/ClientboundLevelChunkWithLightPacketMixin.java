package lpctools.mixin.client.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import lpctools.lpcfymasaapi.Registries;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.RunningOnDifferentThreadException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientboundLevelChunkWithLightPacket.class)
public class ClientboundLevelChunkWithLightPacketMixin {
	@WrapOperation(method = "handle(Lnet/minecraft/network/protocol/game/ClientGamePacketListener;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientGamePacketListener;handleLevelChunkWithLight(Lnet/minecraft/network/protocol/game/ClientboundLevelChunkWithLightPacket;)V"))
	void wrapHandle(ClientGamePacketListener instance, ClientboundLevelChunkWithLightPacket packet, Operation<Void> original) {
		if(Minecraft.getInstance().isSameThread()) {
			original.call(instance, packet);
			return;
		}
		Registries.BEFORE_CLIENTBOUND_LEVEL_CHUNK_WITH_LIGHT_PACKET_HANDLE.runner()
			.input(instance, packet, (i, p) -> {
				try {original.call(i, p);} catch (RunningOnDifferentThreadException _) {}
			});
	}
}
