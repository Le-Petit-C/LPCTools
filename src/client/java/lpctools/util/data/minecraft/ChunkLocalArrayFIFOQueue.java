package lpctools.util.data.minecraft;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import lpctools.util.Packed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

public class ChunkLocalArrayFIFOQueue extends IntArrayFIFOQueue {
	public void enqueue(int x, int y, int z) { enqueue(pack(x, y, z)); }
	public void enqueue(Vec3i pos) { enqueue(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public void enqueueFirst(int x, int y, int z) { enqueueFirst(pack(x, y, z)); }
	public void enqueueFirst(Vec3i pos) { enqueueFirst(pack(pos.getX(), pos.getY(), pos.getZ())); }
	public BlockPos.MutableBlockPos first(BlockPos.MutableBlockPos res) { return unpack(firstInt(), res); }
	public BlockPos.MutableBlockPos last(BlockPos.MutableBlockPos res) { return unpack(lastInt(), res); }
	public BlockPos.MutableBlockPos dequeue(BlockPos.MutableBlockPos res) { return unpack(dequeueInt(), res); }
	public BlockPos.MutableBlockPos dequeueLast(BlockPos.MutableBlockPos res) { return unpack(dequeueLastInt(), res); }
	private static int pack(int x, int y, int z) { return Packed.packChunkLocal(x, y, z); }
	private static int unpackX(int packed) { return Packed.unpackChunkLocalX(packed); }
	private static int unpackY(int packed) { return Packed.unpackChunkLocalY(packed); }
	private static int unpackZ(int packed) { return Packed.unpackChunkLocalZ(packed); }
	private static BlockPos.MutableBlockPos unpack(int packed, BlockPos.MutableBlockPos res) {
		return res.set(unpackX(packed), unpackY(packed), unpackZ(packed));
	}
}
