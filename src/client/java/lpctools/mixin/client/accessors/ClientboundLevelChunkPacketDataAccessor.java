package lpctools.mixin.client.accessors;

import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Map;

@Mixin(ClientboundLevelChunkPacketData.class)
public interface ClientboundLevelChunkPacketDataAccessor {
	@Invoker("<init>")
	static ClientboundLevelChunkPacketData lpctools$create(
		Map<Heightmap.Types, long[]> heightmaps, byte[] buffer, List<?> blockEntities
	) {
		throw new AssertionError();
	}

	@Accessor("blockEntitiesData")
	List<?> lpctools$getBlockEntitiesData();
}
