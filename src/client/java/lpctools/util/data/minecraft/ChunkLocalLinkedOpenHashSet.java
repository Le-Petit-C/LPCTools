package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import lpctools.util.Packed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import org.jetbrains.annotations.Contract;

public class ChunkLocalLinkedOpenHashSet extends IntLinkedOpenHashSet {
	@Contract(pure = true) public boolean contains(int x, int y, int z) { return contains(pack(x, y, z)); }
	@Contract(pure = true) public boolean contains(Vec3i pos) { return contains(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public boolean add(int x, int y, int z) { return add(pack(x, y, z)); }
	public boolean add(Vec3i pos) { return add(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public boolean remove(int x, int y, int z) { return remove(pack(x, y, z)); }
	public boolean remove(Vec3i pos) { return remove(pack(pos.getX(), pos.getY(), pos.getZ())); }
	@Contract("_->param1")
	public BlockPos.MutableBlockPos removeFirst(BlockPos.MutableBlockPos res) {
		int packed = removeFirst();
		return res.set(unpackX(packed), unpackY(packed), unpackZ(packed));
	}
	@Contract("_->param1")
	public BlockPos.MutableBlockPos removeLast(BlockPos.MutableBlockPos res) {
		int packed = removeLast();
		return res.set(unpackX(packed), unpackY(packed), unpackZ(packed));
	}
	private static int pack(int x, int y, int z) { return Packed.packChunkLocal(x, y, z); }
	private static int unpackX(int packed) { return Packed.unpackChunkLocalX(packed); }
	private static int unpackY(int packed) { return Packed.unpackChunkLocalY(packed); }
	private static int unpackZ(int packed) { return Packed.unpackChunkLocalZ(packed); }
}
