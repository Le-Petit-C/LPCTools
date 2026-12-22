package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.ints.Int2ObjectFunction;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import lpctools.util.Packed;
import lpctools.util.data.SpaceEntryConsumer;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import org.joml.Vector3ic;

import java.util.function.BiFunction;

public class ChunkLocalOpenHashMap<T> extends Int2ObjectOpenHashMap<T> {
	public boolean containsKey(int x, int y, int z) { return containsKey(pack(x, y, z)); }
	public boolean containsKey(Vec3i pos) { return containsKey(pack(pos)); }
	public T put(int x, int y, int z, T o) { return put(pack(x, y, z), o); }
	public T put(Vec3i pos, T o) { return put(pack(pos), o); }
	public T get(int x, int y, int z) { return get(pack(x, y, z)); }
	public T get(Vec3i pos) { return get(pack(pos)); }
	public T remove(int x, int y, int z) { return remove(pack(x, y, z)); }
	public T remove(Vec3i pos) { return remove(pack(pos)); }
	public T compute(int x, int y, int z, BiFunction<? super Integer, ? super T, ? extends T> fn) { return compute(pack(x, y, z), fn); }
	public T compute(Vec3i pos, BiFunction<? super Integer, ? super T, ? extends T> fn) { return compute(pack(pos), fn); }
	public T computeIfPresent(int x, int y, int z, BiFunction<? super Integer, ? super T, ? extends T> fn) { return computeIfPresent(pack(x, y, z), fn); }
	public T computeIfPresent(Vec3i pos, BiFunction<? super Integer, ? super T, ? extends T> fn) { return computeIfPresent(pack(pos), fn); }
	public T computeIfAbsent(int x, int y, int z, Int2ObjectFunction<? extends T> fn) { return computeIfAbsent(pack(x, y, z), fn); }
	public T computeIfAbsent(Vec3i pos, Int2ObjectFunction<? extends T> fn) { return computeIfAbsent(pack(pos), fn); }
	public void forEachChunkLocal(SpaceEntryConsumer<T> consumer) { forEach((k, v) -> consumer.acceptSpaceEntry(unpackX(k), unpackY(k), unpackZ(k), v)); }
	public void forEachChunkLocal(int baseX, int baseY, int baseZ, SpaceEntryConsumer<T> consumer) { forEach((k, v) -> consumer.acceptSpaceEntry(unpackX(k) + baseX, unpackY(k) + baseY, unpackZ(k) + baseZ, v)); }
	public void forEachChunkLocal(Vec3i base, SpaceEntryConsumer<T> consumer) { forEachChunkLocal(base.getX(), base.getY(), base.getZ(), consumer); }
	public void forEachChunkLocal(Vector3ic base, SpaceEntryConsumer<T> consumer) { forEachChunkLocal(base.x(), base.y(), base.z(), consumer); }
	public void forEachChunkLocal(int chunkX, int chunkZ, SpaceEntryConsumer<T> consumer) { forEachChunkLocal(Packed.getBlockCoord(chunkX), 0, Packed.getBlockCoord(chunkX), consumer); }
	public void forEachChunkLocal(ChunkPos base, SpaceEntryConsumer<T> consumer) { forEachChunkLocal(base.x(), base.z(), consumer); }
	private static int pack(int x, int y, int z) { return Packed.packChunkLocal(x, y, z); }
	private static int pack(Vec3i pos) { return Packed.packChunkLocal(pos); }
	private static int unpackX(int packed) { return Packed.unpackChunkLocalX(packed); }
	private static int unpackY(int packed) { return Packed.unpackChunkLocalY(packed); }
	private static int unpackZ(int packed) { return Packed.unpackChunkLocalZ(packed); }
}
