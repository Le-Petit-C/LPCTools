package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import lpctools.util.Packed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

public class ChunkLocalArrayList extends IntArrayList {
	public ChunkLocalArrayList() {}
	public ChunkLocalArrayList(IntList copy) { super(copy); }

	public boolean add(int x, int y, int z) { return add(pack(x, y, z)); }
	public boolean add(Vec3i pos) { return add(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public BlockPos.MutableBlockPos get(int index, BlockPos.MutableBlockPos res) {
		int packed = getInt(index);
		return res.set(unpackX(packed), unpackY(packed), unpackZ(packed));
	}
	public BlockPos.MutableBlockPos removeLast(BlockPos.MutableBlockPos res) {
		int packed = removeInt(size() - 1);
		return res.set(unpackX(packed), unpackY(packed), unpackZ(packed));
	}
	private static int pack(int x, int y, int z) { return Packed.packChunkLocal(x, y, z); }
	private static int unpackX(int packed) { return Packed.unpackChunkLocalX(packed); }
	private static int unpackY(int packed) { return Packed.unpackChunkLocalY(packed); }
	private static int unpackZ(int packed) { return Packed.unpackChunkLocalZ(packed); }
}
