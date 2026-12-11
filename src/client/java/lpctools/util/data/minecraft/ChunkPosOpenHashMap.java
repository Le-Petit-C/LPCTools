package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lpctools.util.Packed;
import net.minecraft.world.level.ChunkPos;

import java.util.function.BiFunction;

public class ChunkPosOpenHashMap<T> extends Long2ObjectOpenHashMap<T> {
	public boolean containsKey(int x, int z) { return containsKey(pack(x, z)); }
	public boolean containsKey(ChunkPos pos) { return containsKey(pack(pos)); }
	public T put(int x, int z, T o) { return put(pack(x, z), o); }
	public T put(ChunkPos pos, T o) { return put(pack(pos), o); }
	public T get(int x, int z) { return get(pack(x, z)); }
	public T get(ChunkPos pos) { return get(pack(pos)); }
	public T remove(int x, int z) { return remove(pack(x, z)); }
	public T remove(ChunkPos pos) { return remove(pack(pos)); }
	public T compute(int x, int z, BiFunction<? super Long, ? super T, ? extends T> fn) { return compute(pack(x, z), fn); }
	public T compute(ChunkPos pos, BiFunction<? super Long, ? super T, ? extends T> fn) { return compute(pack(pos), fn); }
	public T computeIfPresent(int x, int z, BiFunction<? super Long, ? super T, ? extends T> fn) { return computeIfPresent(pack(x, z), fn); }
	public T computeIfPresent(ChunkPos pos, BiFunction<? super Long, ? super T, ? extends T> fn) { return computeIfPresent(pack(pos), fn); }
	public T computeIfAbsent(int x, int z, Long2ObjectFunction<? extends T> fn) { return computeIfAbsent(pack(x, z), fn); }
	public T computeIfAbsent(ChunkPos pos, Long2ObjectFunction<? extends T> fn) { return computeIfAbsent(pack(pos), fn); }
	private static long pack(int x, int z) { return Packed.packChunkPos(x, z); }
	private static long pack(ChunkPos pos) { return Packed.packChunkPos(pos.x(), pos.z()); }
	private static int unpackX(long packed) { return Packed.unpackChunkPosX(packed); }
	private static int unpackZ(long packed) { return Packed.unpackChunkPosZ(packed); }
}
