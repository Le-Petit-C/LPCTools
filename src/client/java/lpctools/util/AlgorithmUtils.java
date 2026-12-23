package lpctools.util;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.longs.Long2BooleanFunction;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterable;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.objects.ObjectDoubleImmutablePair;
import lpctools.util.data.OrderedContainer;
import lpctools.util.data.minecraft.MutableAABB;
import lpctools.util.javaex.Object2BooleanFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2d;
import org.joml.Vector2i;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

import static lpctools.util.MathUtils.*;

@SuppressWarnings("unused")
public class AlgorithmUtils {
    public static final ToDoubleBiFunction<Vec3, BlockPos> toCenterEuclideanClosestComparator =
        (center, pos) -> pos.distToCenterSqr(center);
    public static final ToDoubleBiFunction<Vec3, BlockPos> toEuclideanClosestBoundsComparator =
        (center, pos) -> MathUtils.cycledClosestDistanceSquared(center.x, center.y, center.z, pos.getX(), pos.getY(), pos.getZ(), 1, 1, 1);
    //遍历长方体形状内的方块坐标
    @Contract(pure = true)
    public static Iterable<BlockPos> iterateInBox(int x1, int y1, int z1, int x2, int y2, int z2){
        return new InBoxIterable(
            Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
            Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2)
        );
    }
    @Contract(pure = true)
    public static Iterable<BlockPos> iterateInBox(BlockPos pos1, BlockPos pos2){
        return iterateInBox(pos1.getX(), pos1.getY(), pos1.getZ(), pos2.getX(), pos2.getY(), pos2.getZ());
    }
    @Contract(pure = true)
    public static Iterable<Vector2i> iterateInSquare(int minX, int minY, int maxX, int maxY){
        return new InSquareIterable(minX, minY, maxX, maxY);
    }
    public static Iterable<BlockPos> iterateInBoxIntersected(double x1, double y1, double z1, double x2, double y2, double z2){
        return new InBoxIterable(
            (int) Math.floor(Math.min(x1, x2)), (int) Math.floor(Math.min(y1, y2)), (int) Math.floor(Math.min(z1, z2)),
            (int) Math.ceil(Math.max(x1, x2)) - 1, (int) Math.ceil(Math.max(y1, y2)) - 1, (int) Math.ceil(Math.max(z1, z2)) - 1
        );
    }
    public static Iterable<BlockPos> iterateInBoxIntersected(AABB box){
        return new InBoxIterable(
            (int) Math.floor(box.minX), (int) Math.floor(box.minY), (int) Math.floor(box.minZ),
            (int) Math.ceil(box.maxX) - 1, (int) Math.ceil(box.maxY) - 1, (int) Math.ceil(box.maxZ) - 1
        );
    }
    public static Iterable<BlockPos> iterateInBoxTouched(double x1, double y1, double z1, double x2, double y2, double z2){
        return new InBoxIterable(
            (int) Math.ceil(Math.min(x1, x2)) - 1, (int) Math.ceil(Math.min(y1, y2)) - 1, (int) Math.ceil(Math.min(z1, z2)) - 1,
            (int) Math.floor(Math.max(x1, x2)), (int) Math.floor(Math.max(y1, y2)), (int) Math.floor(Math.max(z1, z2))
        );
    }
    public static Iterable<BlockPos> iterateInBoxTouched(MutableAABB box) {
        return iterateInBoxTouched(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }
    public static Iterable<BlockPos> iterateInBoxTouched(AABB box){
        return iterateInBoxTouched(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }
    //遍历曼哈顿距离内的方块坐标
    public static Iterable<BlockPos> iterateInManhattanDistance(BlockPos center, int distance) {
        return new ManhattanIterable(center, distance);
    }
    //从近到远遍历方块坐标
    public static Iterable<BlockPos> iterateFromClosest(Vec3 center) {
        return () -> new ContainerBasedIterator3D(center, toCenterEuclideanClosestComparator);
    }
    public static Iterable<BlockPos> iterateFromClosestInDistance(Vec3 center, double distance) {
        return () -> new EuclideanInClosestIterator3D(center, toCenterEuclideanClosestComparator, distance);
    }
    public static Iterable<BlockPos> iterateFromClosestBounds(Vec3 center) {
        return () -> new ContainerBasedIterator3D(center, toEuclideanClosestBoundsComparator);
    }
    public static Iterable<BlockPos> iterateFromClosestBoundsInDistance(Vec3 center, double distance) {
        return () -> new EuclideanInClosestIterator3D(center, toEuclideanClosestBoundsComparator, distance);
    }
    public static Iterable<BlockPos> playerTouchablePoses(Player player) {
        return iterateFromClosestBoundsInDistance(player.getEyePosition(), player.blockInteractionRange());
    }
    //从远到近遍历方块坐标
    public static Iterable<BlockPos> iterateFromFurthestInDistance(Vec3 center, double distance) {
        ArrayList<BlockPos> list = new ArrayList<>();
        for(BlockPos pos : iterateFromClosestInDistance(center, distance))
            list.add(pos.mutable());
        Collections.reverse(list);
        return list;
    }
    //从近到远遍历格点
    public static Iterable<Vector2i> iterateFromClosest(Vector2i center){
        return () -> new ClosestIterator2i(center);
    }
    public static Iterable<Vector2i> iterateFromClosestInDistance(Vector2i center, double distance){
        return () -> new InClosestIterator2I(center, distance);
    }
    //从远到近遍历格点
    public static ArrayList<Vector2i> iterateFromFurthestInDistance(Vector2i center, double distance){
        ArrayList<Vector2i> result = new ArrayList<>();
        for(Vector2i pos : iterateFromClosestInDistance(center, distance))
            result.add(pos);
        Collections.reverse(result);
        return result;
    }
    //从近到远遍历已加载的区块
    public static Iterable<ChunkAccess> iterateLoadedChunksFromClosest(Level world, Vector2d center){
        return new Iterable<>() {
            @Override public @NotNull Iterator<ChunkAccess> iterator() {
                return new Iterator<>() {
                    private final Vector2d compareCenter = center.mul(1.0 / 16, new Vector2d());
                    private double getSquaredDistance(ChunkPos pos){
                        double dx = (pos.x() - compareCenter.x);
                        double dy = (pos.z() - compareCenter.y);
                        return dx * dx + dy * dy;
                    }
                    private final HashSet<ChunkPos> remainingPoses = new HashSet<>();
                    private final PriorityQueue<ChunkAccess> remainingChunks = initRemainingChunks();
                    private PriorityQueue<ChunkAccess> initRemainingChunks(){
                        PriorityQueue<ChunkAccess> ret = new PriorityQueue<>(Comparator.comparingDouble(v->getSquaredDistance(v.getPos())));
                        ChunkPos chunkPos = new ChunkPos((int)Math.floor(compareCenter.x + 0.5), (int)Math.floor(compareCenter.y + 0.5));
                        ChunkAccess chunk;
                        chunk = world.getChunk(chunkPos.x(), chunkPos.z(), ChunkStatus.FULL, false);
                        if(chunk != null) {ret.add(chunk);remainingPoses.add(chunk.getPos());}
                        chunk = world.getChunk(chunkPos.x() + 1, chunkPos.z(), ChunkStatus.FULL, false);
                        if(chunk != null) {ret.add(chunk);remainingPoses.add(chunk.getPos());}
                        chunk = world.getChunk(chunkPos.x(), chunkPos.z() + 1, ChunkStatus.FULL, false);
                        if(chunk != null) {ret.add(chunk);remainingPoses.add(chunk.getPos());}
                        chunk = world.getChunk(chunkPos.x() + 1, chunkPos.z() + 1, ChunkStatus.FULL, false);
                        if(chunk != null) {ret.add(chunk);remainingPoses.add(chunk.getPos());}
                        return ret;
                    }
                    @Override public boolean hasNext() {
                        return !remainingChunks.isEmpty();
                    }
                    @Override public ChunkAccess next() {
                        ChunkAccess chunk = remainingChunks.remove();
                        ChunkPos pos = chunk.getPos();
                        remainingPoses.remove(pos);
                        double distanceSquared = getSquaredDistance(pos);
                        ChunkPos pos1;
                        pos1 = new ChunkPos(pos.x() - 1, pos.z());
                        if(getSquaredDistance(pos1) > distanceSquared && world.getChunk(pos1.x(), pos1.z(), ChunkStatus.FULL, false) instanceof ChunkAccess chunk1 && remainingPoses.add(chunk1.getPos()))
                            remainingChunks.add(chunk1);
                        pos1 = new ChunkPos(pos.x() + 1, pos.z());
                        if(getSquaredDistance(pos1) > distanceSquared && world.getChunk(pos1.x(), pos1.z(), ChunkStatus.FULL, false) instanceof ChunkAccess chunk1 && remainingPoses.add(chunk1.getPos()))
                            remainingChunks.add(chunk1);
                        pos1 = new ChunkPos(pos.x(), pos.z() - 1);
                        if(getSquaredDistance(pos1) > distanceSquared && world.getChunk(pos1.x(), pos1.z(), ChunkStatus.FULL, false) instanceof ChunkAccess chunk1 && remainingPoses.add(chunk1.getPos()))
                            remainingChunks.add(chunk1);
                        pos1 = new ChunkPos(pos.x(), pos.z() + 1);
                        if(getSquaredDistance(pos1) > distanceSquared && world.getChunk(pos1.x(), pos1.z(), ChunkStatus.FULL, false) instanceof ChunkAccess chunk1 && remainingPoses.add(chunk1.getPos()))
                            remainingChunks.add(chunk1);
                        return chunk;
                    }
                };
            }
        };
    }
    public static Iterable<ChunkAccess> iterateLoadedChunksFromClosest(Level world, Vec3 center){
        return iterateLoadedChunksFromClosest(world, new Vector2d(center.x, center.z));
    }
    //数据中是否有null
    public static boolean hasNull(Object... objects){
        for(Object object : objects)
            if(object == null) return true;
        return false;
    }
    //只是转化而已
    public static Vector2i toVector2i(ChunkPos chunkPos){
        return new Vector2i(chunkPos.x(), chunkPos.z());
    }
    public static ChunkPos toChunkPos(Vector2i vec){
        return new ChunkPos(vec.x, vec.y);
    }
    
    public record InBoxIterable(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) implements Iterable<BlockPos>{
        @Override public @NotNull Iterator<BlockPos> iterator() {
            return new Iterator<>() {
                private final BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(maxX, maxY, minZ - 1);
                @Override public boolean hasNext() {
                    return mutable.getZ() < maxZ || mutable.getY() < maxY || mutable.getX() < maxX;
                }
                @Override public BlockPos next() {
                    mutable.setX(mutable.getX() + 1);
                    if(mutable.getX() > maxX){
                        mutable.setX(minX);
                        mutable.setY(mutable.getY() + 1);
                        if(mutable.getY() > maxY){
                            mutable.setY(minY);
                            mutable.setZ(mutable.getZ() + 1);
                        }
                    }
                    return mutable;
                }
            };
        }
    }

    public record InSquareIterable(int minX, int minY, int maxX, int maxY) implements Iterable<Vector2i>{
        @Override public @NotNull Iterator<Vector2i> iterator() {
            return new Iterator<>() {
                private final Vector2i mutable = new Vector2i(maxX, minY - 1);
                @Override public boolean hasNext() {
                    return mutable.y < maxY || mutable.x < maxX;
                }
                @Override public Vector2i next() {
                    ++mutable.x;
                    if(mutable.x > maxX){
                        mutable.x = minX;
                        ++mutable.y;
                    }
                    return mutable;
                }
            };
        }
    }
    
    public record ManhattanIterable(BlockPos center, int distance) implements Iterable<BlockPos>{
        @Override public @NotNull Iterator<BlockPos> iterator() {
            return new Iterator<>() {
                final BlockPos.MutableBlockPos currentPos = new BlockPos.MutableBlockPos(-distance - 1, 0, 0);
                final BlockPos.MutableBlockPos returnPos = new BlockPos.MutableBlockPos();
                @Override public boolean hasNext() {
                    return currentPos.getX() < distance;
                }
                @Override public BlockPos next() {
                    currentPos.setZ(currentPos.getZ() + 1);
                    if(getManhattanDistanceToZero(currentPos) > distance){
                        int lastX = currentPos.getX();
                        int lastY = currentPos.getY();
                        currentPos.setY(lastY + 1);
                        currentPos.setZ(Math.abs(lastY + 1) + Math.abs(lastX) - distance);
                        if(currentPos.getZ() > 0){
                            currentPos.setX(lastX + 1);
                            currentPos.setY(Math.abs(lastX + 1) - distance);
                            currentPos.setZ(0);
                        }
                    }
                    return returnPos.set(
                        center.getX() + currentPos.getX(),
                        center.getY() + currentPos.getY(),
                        center.getZ() + currentPos.getZ()
                    );
                }
            };
        }
    }

    public static class ContainerBasedIterator3D implements Iterator<BlockPos> {
		private final BlockPos startPos;
        protected final OrderedContainer<BlockPos> poses;
        ContainerBasedIterator3D(@NotNull Vec3 center, OrderedContainer<BlockPos> container){
			startPos = BlockPos.containing(center);
            poses = container;
            poses.add(startPos);
        }
        ContainerBasedIterator3D(@NotNull Vec3 center, ToDoubleBiFunction<Vec3, BlockPos> distanceCalculator) {
            this(center, OrderedContainer.doubleCachedPriorityQueue(pos->distanceCalculator.applyAsDouble(center, pos)));
        }
        @Override public boolean hasNext() { return true; }
        @Override public BlockPos next() {
            BlockPos res = poses.poll();
            int opIndex;
			//noinspection DataFlowIssue
			if(res.getX() != startPos.getX()) {
                poses.add(res.offset(res.getX() < startPos.getX() ? -1 : 1, 0, 0));
                // 热点代码，直接返回可以省下跳过else{}代码块的“跳转开销”
                return res;
            }
            else {
                poses.add(res.offset(-1, 0, 0));
                poses.add(res.offset( 1, 0, 0));
                if(res.getY() != startPos.getY()) {
                    poses.add(res.offset(0, res.getY() < startPos.getY() ? -1 : 1, 0));
                    return res;
                }
                else {
                    poses.add(res.offset( 0,-1, 0));
                    poses.add(res.offset( 0, 1, 0));
					//noinspection IfStatementWithIdenticalBranches
					if(res.getZ() != startPos.getZ()) {
                        poses.add(res.offset(0, 0, res.getZ() < startPos.getZ() ? -1 : 1));
                        return res;
                    }
                    else {
                        poses.add(res.offset( 0, 0,-1));
                        poses.add(res.offset( 0, 0, 1));
                        return res;
					}
				}
			}
		}
    }
    public static class EuclideanInClosestIterator3D extends ContainerBasedIterator3D {
        public final double maxSquaredDistance;
        EuclideanInClosestIterator3D(@NotNull Vec3 center, ToDoubleBiFunction<Vec3, BlockPos> distanceCalculator, double maxDistance) {
            super(center, distanceCalculator);
            maxSquaredDistance = maxDistance * maxDistance;
        }
        @Override public boolean hasNext() {
            return ((OrderedContainer.DoubleCachedOrderedContainer<BlockPos>)poses).peekPair() instanceof ObjectDoubleImmutablePair<BlockPos> pair
                && pair.rightDouble() <= maxSquaredDistance;
        }
    }
    public static class ClosestIterator2i implements Iterator<Vector2i>{
        private final @NotNull Vector2i center;
        protected final PriorityQueue<Vector2i> poses;
        protected final HashSet<Vector2i> posSet;
        ClosestIterator2i(@NotNull Vector2i center){
            this.center = center;
            poses = new PriorityQueue<>(
                (o1, o2) -> {
                    long v = getSquaredDistance(o1) - getSquaredDistance(o2);
                    return v == 0 ? 0 : (v < 0 ? -1 : 1);
                }
            );
            poses.add(center);
            posSet = new HashSet<>(poses);
        }
        public long getSquaredDistance(Vector2i pos) {
            return center.distanceSquared(pos);
        }
        public double getNextDistance(){
            assert !poses.isEmpty();
            return getSquaredDistance(poses.peek());
        }
        @Override public boolean hasNext() {return true;}
        @Override public Vector2i next() {
            assert !poses.isEmpty();
            Vector2i ret = poses.remove();
            posSet.remove(ret);
            for (Vector2i direction : directions) {
                Vector2i nextPos = new Vector2i(ret).add(direction);
                if (getSquaredDistance(nextPos) <= getSquaredDistance(ret)) continue;
                if (posSet.contains(nextPos)) continue;
                posSet.add(nextPos);
                poses.add(nextPos);
            }
            return ret;
        }
        static final Vector2i[] directions = {
            new Vector2i(1, 0),
            new Vector2i(0, 1),
            new Vector2i(-1, 0),
            new Vector2i(0, -1)};
    }
    public static class InClosestIterator2I extends ClosestIterator2i {
        public final double maxSquaredDistance;
        InClosestIterator2I(@NotNull Vector2i center, double maxDistance) {
            super(center);
            maxSquaredDistance = maxDistance * maxDistance;
        }
        @Override public boolean hasNext() {return getNextDistance() <= maxSquaredDistance;}
    }
    //快速从ArrayList中移除内容，但是不保序
    public static <T> void fastRemove(ArrayList<T> source, Object2BooleanFunction<T> shouldRemove){
        for(int a = 0; a < source.size(); ++a){
            while (shouldRemove.getBoolean(source.get(a))){
                Collections.swap(source, a, source.size() - 1);
                source.removeLast();
                if(a >= source.size()) break;
            }
        }
    }
    public static <T> void fastRemove(LongArrayList source, Long2BooleanFunction shouldRemove){
        for(int a = 0; a < source.size(); ++a){
            while (shouldRemove.get(source.getLong(a))){
                Collections.swap(source, a, source.size() - 1);
                source.removeLast();
                if(a >= source.size()) break;
            }
        }
    }
    //软取消任务并阻塞等待剩余任务完成
    public static void cancelTask(@Nullable CompletableFuture<?> task){
        if(task == null) return;
        task.cancel(false);
        try{task.join();
        }catch (Exception ignored){}
    }
    //软取消元素关联的所有任务，清空原始集合并阻塞等待剩余任务完成
    public static <T> void cancelTasks(Collection<T> collection, Function<T, @Nullable CompletableFuture<?>> futureGetter){
        CompletableFuture<?>[] futures = new CompletableFuture<?>[collection.size()];
        int a = 0;
        for(T futureT : collection){
            CompletableFuture<?> future = futureGetter.apply(futureT);
            if(future == null) continue;
            future.cancel(false);
            futures[a++] = future;
        }
        collection.clear();
        try{CompletableFuture.allOf(futures).join();
        }catch (Exception ignored){}
    }
    public static void cancelTasks(Collection<? extends @Nullable CompletableFuture<?>> collection){
        CompletableFuture<?>[] futures = new CompletableFuture<?>[collection.size()];
        int a = 0;
        for(CompletableFuture<?> future : collection){
            if(future == null) continue;
            future.cancel(false);
            futures[a++] = future;
        }
        collection.clear();
        try{CompletableFuture.allOf(futures).join();
        }catch (Exception ignored){}
    }
    //处理并移除所有已完成的任务
    public static <T> void consumeCompletedTasks(Collection<? extends CompletableFuture<T>> tasks, Consumer<T> consumer){
        ArrayList<CompletableFuture<T>> completedTasks = new ArrayList<>();
        for(CompletableFuture<T> task : tasks){
            if(!task.isDone()) continue;
            completedTasks.add(task);
            consumer.accept(task.join());
        }
        completedTasks.forEach(tasks::remove);
    }
    public static <T> void consumeCompletedTasks(ArrayList<? extends CompletableFuture<T>> tasks, Consumer<T> consumer){
        HashSet<CompletableFuture<T>> completedTasks = new HashSet<>();
        for(CompletableFuture<T> task : tasks){
            if(!task.isDone()) continue;
            completedTasks.add(task);
            consumer.accept(task.join());
        }
        fastRemove(tasks, completedTasks::contains);
    }
    public static <T, U> void consumeCompletedTasks(Map<T, ? extends CompletableFuture<U>> tasks, BiConsumer<T, U> consumer){
        ArrayList<T> completedTasks = new ArrayList<>();
        tasks.forEach((t, task)->{
            if(!task.isDone()) return;
            completedTasks.add(t);
            consumer.accept(t, task.join());
        });
        completedTasks.forEach(tasks::remove);
    }
    public static <T extends AutoCloseable> void closeNoExcept(@NotNull Collection<T> closeableCollection){
        closeableCollection.forEach(AlgorithmUtils::closeNoExcept);
        closeableCollection.clear();
    }
    public static void closeNoExcept(@Nullable AutoCloseable closeable){
        if(closeable != null) try{closeable.close();}catch(Exception ignored){}
    }
    //转换集合内元素
    public static <T, U, V extends Collection<? super U>> @NotNull V convert(@NotNull V collection, @Nullable Iterable<T> values, Function<? super T, U> converter){
        if(values != null) values.forEach(value->collection.add(converter.apply(value)));
        return collection;
    }
    public static <T, U> @NotNull ImmutableList<U> convertToImmutableList(@Nullable Iterable<T> values, Function<? super T, U> converter){
        return ImmutableList.copyOf(convert(new ArrayList<>(), values, converter));
    }
    public static <T, U> @NotNull HashSet<U> convertToHashSet(@Nullable Iterable<T> values, Function<T, U> converter){
        return convert(new HashSet<>(), values, converter);
    }
    public static <T, U> @NotNull Iterable<U> convertIterable(@NotNull Iterable<T> iterable, Function<T, U> converter){
        return new Iterable<>() {
            @Override public @NotNull Iterator<U> iterator() {
                return new Iterator<>() {
                    final Iterator<T> iterator = iterable.iterator();
                    @Override public boolean hasNext() {return iterator.hasNext();}
                    @Override public U next() {return converter.apply(iterator.next());}
                };
            }
        };
    }
    
    // 遍历的是packed ChunkSectionPos，使用时注意解包
    public static LongIterable renderIterate(Vec3 cameraPos, int bottomY, int topY, int renderDistance){
        return new RenderIterable(cameraPos, bottomY, topY, renderDistance);
    }
    public static class RenderIterable implements LongIterable {
        private final double chunkedCamX, chunkedCamZ, squaredRenderDistance;
        private final SectionPos startPos;
        private final int bottomY, topY, renderDistance;
        private final int bottomZ, topZ;
        public RenderIterable(Vec3 cameraPos, int bottomY, int topY, int renderDistance) {
            if(bottomY >= topY || renderDistance <= 0) throw new IllegalArgumentException();
            this.chunkedCamX = cameraPos.x / 16;
            this.chunkedCamZ = cameraPos.z / 16;
            this.squaredRenderDistance = (double)renderDistance * renderDistance;
            this.bottomY = bottomY;
            this.topY = topY;
            this.renderDistance = renderDistance;
            this.startPos = SectionPos.of(Mth.floor(chunkedCamX),
                Math.clamp(Mth.floor(cameraPos.y / 16), bottomY, topY - 1), Mth.floor(chunkedCamZ));
            this.bottomZ = Mth.floor(chunkedCamZ - renderDistance);
            this.topZ = Mth.ceil(chunkedCamZ + renderDistance);
        }
        @Override public @NotNull LongIterator iterator() { return new RenderIterator(); }
        
        private class RenderIterator implements LongIterator {
            int x = startPos.getX(), y = startPos.getY(), z = startPos.getZ();
            int bottomX = Mth.floor(chunkedCamX - renderDistance);
            int topX = Mth.ceil(chunkedCamX + renderDistance);
            @Override public boolean hasNext() { return z >= bottomZ; }
            @Override public long nextLong() {
                var res = SectionPos.asLong(x, y, z);
                if(y < startPos.getY()) --y;
                else {
                    ++y;
                    if(y >= topY) y = startPos.getY() - 1;
                }
                if(y < bottomY){
                    y = startPos.getY();
                    if(x < startPos.getX()) --x;
                    else {
                        ++x;
                        if(x >= topX) x = startPos.getX() - 1;
                    }
                    if(x < bottomX){
                        x = startPos.getX();
                        if(z < startPos.getZ()) --z;
                        else {
                            ++z;
                            if(z >= topZ) z = startPos.getZ() - 1;
                        }
						double dz = z < startPos.getZ() ? chunkedCamZ - z - 1 : z - chunkedCamZ;
                        double v = squaredRenderDistance - dz * dz;
                        double dx = v > 0 ? Math.sqrt(v) : 0;
                        bottomX = Mth.floor(chunkedCamX - dx);
                        topX = Mth.ceil(chunkedCamX + dx);
                    }
                }
                return res;
            }
        }
    }
    public static <T> Iterator<T> iteratorWeakReferences(Iterable<WeakReference<T>> iterable) {
        return new Iterator<T>() {
            static <T> T nextFromWeakReferences(Iterator<WeakReference<T>> iterator) {
                T res = null;
                while(iterator.hasNext() && res == null)
                    res = iterator.next().get();
                return res;
            }
            final Iterator<WeakReference<T>> iterator = iterable.iterator();
            T nextVal = nextFromWeakReferences(iterator);
            @Override public boolean hasNext() { return nextVal != null; }
            @Override public T next() {
                if(nextVal == null) throw new NoSuchElementException();
                T res = nextVal;
                nextVal = nextFromWeakReferences(iterator);
                return res;
            }
        };
    }
    public static <T> Iterable<T> iterableWeakReferences(Iterable<WeakReference<T>> iterable) {
        return () -> iteratorWeakReferences(iterable);
    }

    // 二分查找，isBehind.test(obj) 返回“obj是否在目标索引间隙之后”。注意索引间隙表示的是索引对应元素之前、索引对应元素的前一个元素之后的那个“两个元素间的间隙”
    public static <T> int binarySearch(T[] arr, int startBottom, int startTop, Predicate<? super T> isBehind) {
        int bottom = startBottom, top = startTop;
        while (bottom != top) {
            int mid = (bottom + top) >> 1;
            if(isBehind.test(arr[mid])) top = mid;
            else bottom = mid + 1;
        }
        return bottom;
    }
    public static <T> int binarySearch(List<T> list, int startBottom, int startTop, Predicate<? super T> isBehind) {
        int bottom = startBottom, top = startTop;
        while (bottom != top) {
            int mid = (bottom + top) >> 1;
            if(isBehind.test(list.get(mid))) top = mid;
            else bottom = mid + 1;
        }
        return bottom;
    }
}
