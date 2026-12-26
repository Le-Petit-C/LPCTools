package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.util.Packed;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jspecify.annotations.NonNull;

public class SectionCombinedBiomeResolver implements BiomeResolver {
	private final @NonNull Holder<Biome> biomeOutOfRange;
	private final Long2ObjectOpenHashMap<PalettedContainerRO<Holder<Biome>>> sectionMap = new Long2ObjectOpenHashMap<>();

	public SectionCombinedBiomeResolver(@NonNull Holder<Biome> biomeOutOfRange) {
		this.biomeOutOfRange = biomeOutOfRange;
	}

	public void putSection(SectionPos sectionPos, PalettedContainerRO<Holder<Biome>> sectionData) {
		sectionMap.put(Packed.packSectionPos(sectionPos), sectionData);
	}

	public void putSection(int sectionX, int sectionY, int sectionZ, PalettedContainerRO<Holder<Biome>> sectionData) {
		sectionMap.put(Packed.packSectionPos(sectionX, sectionY, sectionZ), sectionData);
	}

	@Override public @NonNull Holder<Biome> getNoiseBiome(int quarterX, int quarterY, int quarterZ) {
		PalettedContainerRO<Holder<Biome>> palettedBiome = sectionMap.get(
			Packed.packSectionPos(
				Packed.getSectionCoord(quarterX << 2),
				Packed.getSectionCoord(quarterY << 2),
				Packed.getSectionCoord(quarterZ << 2)
			)
		);
		return palettedBiome == null ? biomeOutOfRange : palettedBiome.get(quarterX & 3, quarterY & 3, quarterZ & 3);
	}
}
