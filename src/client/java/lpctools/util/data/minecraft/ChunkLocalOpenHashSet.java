package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import lpctools.util.Packed;
import net.minecraft.core.Vec3i;

public class ChunkLocalOpenHashSet extends IntOpenHashSet {
	public ChunkLocalOpenHashSet() {}
	public ChunkLocalOpenHashSet(IntCollection copy) { super(copy); }

	public boolean contains(int x, int y, int z) { return contains(pack(x, y, z)); }
	public boolean contains(Vec3i pos) { return contains(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public boolean add(int x, int y, int z) { return add(pack(x, y, z)); }
	public boolean add(Vec3i pos) { return add(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public boolean remove(int x, int y, int z) { return remove(pack(x, y, z)); }
	public boolean remove(Vec3i pos) { return remove(pack(pos.getX(), pos.getY(), pos.getZ())); }
	private static int pack(int x, int y, int z) { return Packed.packChunkLocal(x, y, z); }
	private static int unpackX(int packed) { return Packed.unpackChunkLocalX(packed); }
	private static int unpackY(int packed) { return Packed.unpackChunkLocalY(packed); }
	private static int unpackZ(int packed) { return Packed.unpackChunkLocalZ(packed); }
}
