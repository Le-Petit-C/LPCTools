package lpctools.mixin.client.tweaks.blockInteractionEnhancements;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import lpctools.mixin.client.accessors.ParticleAccessor;
import lpctools.tweaks.BlockInteractionEnhancements;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
	@Unique private static final String sxa = "lpctools$xa";
	@Unique private static final String sya = "lpctools$ya";
	@Unique private static final String sza = "lpctools$za";
	@WrapOperation(method = "lambda$addDestroyBlockEffect$0",
		at = @At(value = "NEW", target = "(Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDDLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/client/particle/TerrainParticle;"))
	TerrainParticle wrapNewParticle(
		ClientLevel level, double x, double y, double z, double xa, double ya, double za, BlockState blockState, BlockPos pos, Operation<TerrainParticle> original,
		@Share(sxa) LocalDoubleRef rxa, @Share(sya) LocalDoubleRef rya, @Share(sza) LocalDoubleRef rza) {
		rxa.set(xa); rya.set(ya); rza.set(za);
		return original.call(level, x, y, z, xa, ya, za, blockState, pos);
	}

	@WrapOperation(method = "lambda$addDestroyBlockEffect$0",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleEngine;add(Lnet/minecraft/client/particle/Particle;)V"))
	void lpctools$blockInteractionEnhancements$captureAdd(
		ParticleEngine instance, Particle p, Operation<Void> original,
		@Share(sxa) LocalDoubleRef rxa, @Share(sya) LocalDoubleRef rya, @Share(sza) LocalDoubleRef rza) {
		var list = BlockInteractionEnhancements.getRecordedParticles();
		if(list == null) original.call(instance, p);
		else {
			ParticleAccessor a = (ParticleAccessor)p;
			list.add(ImmutablePair.of(new Vec3(a.getX(), a.getY(), a.getZ()), new Vec3(rxa.get(), rya.get(), rza.get())));
		}
	}
}
