package lpctools.util.data;

import lpctools.util.MathUtils;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec2;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector2d;
import org.joml.Vector2i;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public class SimpleSurfaceQuadtreeMap<T> extends AbstractMap<Vector2i, T> {
	// root可以为空
	private final RootQuadtreeNode<T> root = new RootQuadtreeNode<>();
	private EntrySet entrySet;

	public SimpleSurfaceQuadtreeMap() {}

	public @NotNull EntrySet quadtreeEntrySet() {
		if(entrySet != null) return entrySet;
		else return entrySet = new EntrySet();
	}

	@Deprecated @Override public @NonNull Set<Entry<Vector2i, T>> entrySet() {
		EntrySet set = quadtreeEntrySet();
		return new AbstractSet<>() {
			@Override public @NonNull Iterator<Entry<Vector2i, T>> iterator() {
				SimpleIterator wrapped = set.iterator();
				return new Iterator<>() {
					@Override public boolean hasNext() { return wrapped.hasNext(); }
					@Override public QuadtreeEntry<T> next() { return wrapped.next(); }
					@Override public void remove() { wrapped.remove(); }
				};
			}
			@Override public int size() { return set.size(); }
			@Override public void clear() { set.clear(); }
		};
	}

	@Override public int size() { return root.size; }

	public T put(int x, int y, T value) { return getOrCreateEntry(x, y).replace(value); }
	@Override public T put(Vector2i key, T value) { return put(key.x, key.y, value); }

	public T remove(int x, int y) { return root.remove(x, y); }
	public T remove(@NotNull Vector2i key) { return remove(key.x, key.y); }
	public T remove(@NotNull ChunkPos key) { return remove(key.x(), key.z()); }
	@Override public T remove(Object key) { return key instanceof Vector2i vec ? remove(vec) : null; }

	public @Nullable QuadtreeEntry<T> getEntry(int x, int y) { return root.getEntry(x, y); }
	public @Nullable QuadtreeEntry<T> getEntry(@NotNull Vector2i key) { return getEntry(key.x, key.y); }
	public @Nullable QuadtreeEntry<T> getEntry(@NotNull ChunkPos key) { return getEntry(key.x(), key.z()); }

	public @NotNull QuadtreeEntry<T> getOrCreateEntry(int x, int y) { return root.getOrCreateEntry(x, y, (_, _)->null); }
	public @NotNull QuadtreeEntry<T> getOrCreateEntry(@NotNull Vector2i key) { return getOrCreateEntry(key.x, key.y); }
	public @NotNull QuadtreeEntry<T> getOrCreateEntry(@NotNull ChunkPos key) { return getOrCreateEntry(key.x(), key.z()); }

	public T get(int x, int y) { return getEntry(x, y) instanceof QuadtreeEntry<T> entry ? entry.getValue() : null; }
	public T get(@NotNull Vector2i key) { return get(key.x, key.y); }
	public T get(@NotNull ChunkPos key) { return get(key.x(), key.z()); }
	@Override public T get(Object key) { return key instanceof Vector2i vec ? get(vec) : null; }

	public boolean containsKey(int x, int y) { return root.containsKey(x, y); }
	public boolean containsKey(@NotNull Vector2i key) { return containsKey(key.x, key.y); }
	public boolean containsKey(@NotNull ChunkPos key) { return containsKey(key.x(), key.z()); }
	@Override public boolean containsKey(Object key) { return key instanceof Vector2i vec && containsKey(vec); }

	public T compute(int x, int y, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		var entry = getOrCreateEntry(x, y);
		return entry.value = remappingFunction.translateSurfaceEntry(entry.x, entry.y, entry.value);
	}
	public T compute(Vector2i key, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		return compute(key.x, key.y, remappingFunction);
	}
	public T compute(@NotNull ChunkPos key, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		return compute(key.x(), key.z(), remappingFunction);
	}
	@Deprecated @Override public T compute(Vector2i key, @NonNull BiFunction<? super Vector2i, ? super T, ? extends T> remappingFunction) {
		return compute(key, (x, y, value)->remappingFunction.apply(new Vector2i(x, y), value));
	}

	public T computeIfPresent(int x, int y, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		var entry = getEntry(x, y);
		return entry == null ? null : (entry.value = remappingFunction.translateSurfaceEntry(entry.x, entry.y, entry.value));
	}
	public T computeIfPresent(Vector2i key, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		return computeIfPresent(key.x, key.y, remappingFunction);
	}
	public T computeIfPresent(@NotNull ChunkPos key, @NonNull SurfaceEntryTranslator<? super T, ? extends T> remappingFunction) {
		return computeIfPresent(key.x(), key.z(), remappingFunction);
	}
	@Deprecated @Override public T computeIfPresent(Vector2i key, @NonNull BiFunction<? super Vector2i, ? super T, ? extends T> remappingFunction) {
		return computeIfPresent(key, (x, y, value)->remappingFunction.apply(new Vector2i(x, y), value));
	}

	public T computeIfAbsent(int x, int y, @NonNull SurfaceValueGenerator<? extends T> mappingFunction) {
		return root.getOrCreateEntry(x, y, mappingFunction).value;
	}
	public T computeIfAbsent(Vector2i key, @NonNull SurfaceValueGenerator<? extends T> mappingFunction) {
		return computeIfAbsent(key.x, key.y, mappingFunction);
	}
	public T computeIfAbsent(@NotNull ChunkPos key, @NonNull SurfaceValueGenerator<? extends T> mappingFunction) {
		return computeIfAbsent(key.x(), key.z(), mappingFunction);
	}
	@Deprecated @Override public T computeIfAbsent(Vector2i key, @NonNull Function<? super Vector2i, ? extends T> mappingFunction) {
		return computeIfAbsent(key, (x, y)->mappingFunction.apply(new Vector2i(x, y)));
	}

	public interface SurfaceEntryConsumer<T> { void acceptSurfaceEntry(int x, int y, T value); }
	public interface SurfaceEntryTranslator<T, U> { U translateSurfaceEntry(int x, int y, T value); }
	public interface SurfaceValueGenerator<T> { T generateSurfaceValue(int x, int y); }
	public void forEach(SurfaceEntryConsumer<T> action) { root.forEach(action); }
	@Deprecated @Override public void forEach(BiConsumer<? super Vector2i, ? super T> action)
	{ forEach((x, y, value)->action.accept(new Vector2i(x, y), value)); }

	public Iterable<QuadtreeEntry<T>> fromClosest(double x, double y) { return ()->new SimpleIterator(
		OrderedContainer.doubleCachedPriorityQueue(node -> node.distanceForFromClosest(x, y))); }
	public Iterable<QuadtreeEntry<T>> fromClosest(Vector2d pos) { return fromClosest(pos.x, pos.y); }
	public Iterable<QuadtreeEntry<T>> fromClosest(Vec2 pos) { return fromClosest(pos.x, pos.y); }
	public Iterable<QuadtreeEntry<T>> fromClosestCentered(double x, double y) { return ()->new SimpleIterator(
		OrderedContainer.doubleCachedPriorityQueue(node -> node.distanceForFromClosestCentered(x, y))); }
	public Iterable<QuadtreeEntry<T>> fromClosestCentered(Vector2d pos) { return fromClosestCentered(pos.x, pos.y); }
	public Iterable<QuadtreeEntry<T>> fromClosestCentered(Vec2 pos) { return fromClosestCentered(pos.x, pos.y); }
	public Iterable<QuadtreeEntry<T>> fromClosestBounds(double x, double y) { return ()->new SimpleIterator(
		OrderedContainer.doubleCachedPriorityQueue(node -> cycledSquaredClosestDistance(x, y, node))); }
	public Iterable<QuadtreeEntry<T>> fromClosestBounds(Vector2d pos) { return fromClosestBounds(pos.x, pos.y); }
	public Iterable<QuadtreeEntry<T>> fromClosestBounds(Vec2 pos) { return fromClosestBounds(pos.x, pos.y); }

	@Override public void clear() { root.clear(); }

	private static abstract class Node<T> {
		abstract int getX();
		abstract int getY();
		abstract int side();
		abstract int size();
		abstract boolean containsPos(int x, int y);
		abstract boolean containsKey(int x, int y);
		abstract @Nullable QuadtreeEntry<T> getEntry(int x, int y);
		// getOrCreateEntry 时约定 containsPos(x, y) 为 true
		abstract @NotNull QuadtreeEntry<T> getOrCreateEntry(int x, int y, @NonNull SurfaceValueGenerator<? extends T> remappingFunction);
		abstract T runRemove(int x, int y, AbstractQuadtreeNode<T> node, int index);
		abstract QuadtreeEntry<T> getOrSub(OrderedContainer<Node<T>> queue);
		abstract double distanceForFromClosest(double x, double y);
		abstract double distanceForFromClosestCentered(double x, double y);
		abstract void forEach(SurfaceEntryConsumer<T> action);
		boolean containsKey(Vector2i pos) { return containsKey(pos.x, pos.y); }
		QuadtreeNode<T> expand() {
			int newRadius = side();
			int mask = -(newRadius << 1);
			return new QuadtreeNode<>(getX() & mask, getY() & mask, newRadius);
		}
	}
	public static class QuadtreeEntry<T> extends Node<T> implements Entry<Vector2i, T> {
		public final int x, y;
		T value;
		private QuadtreeEntry(int x, int y, T value) { this.x = x; this.y = y; this.value = value; }
		@Deprecated @Override public Vector2i getKey() { return getKey(new Vector2i()); }
		public Vector2i getKey(Vector2i cache) { return cache.set(x, y); }
		public int getX() { return x; }
		public int getY() { return y; }
		int side() { return 1; }
		@Override public T getValue() { return value; }
		@Override public T setValue(T value) { T old = this.value; this.value = value; return old; }
		@Override int size() { return 1; }
		@Override boolean containsPos(int x, int y) { return x == this.x && y == this.y; }
		@Override boolean containsKey(int x, int y) { return containsPos(x, y); }
		@Override @Nullable QuadtreeEntry<T> getEntry(int x, int y) { return containsPos(x, y) ? this : null; }
		@Override @NotNull QuadtreeEntry<T> getOrCreateEntry(int x, int y, @NonNull SurfaceValueGenerator<? extends T> remappingFunction) { return this; }
		@Override T runRemove(int x, int y, AbstractQuadtreeNode<T> node, int index) { return node.removeOnEntry(this, index); }
		@Override QuadtreeEntry<T> getOrSub(OrderedContainer<Node<T>> queue) { return this; }
		@Override double distanceForFromClosest(double x, double y) {
			return MathUtils.cycledClosestDistanceSquared(x, y, getX(), getY());
		}
		@Override double distanceForFromClosestCentered(double x, double y) {
			return MathUtils.cycledClosestDistanceSquared(x - 0.5, y - 0.5, getX(), getY());
		}
		@Override void forEach(SurfaceEntryConsumer<T> action) { action.acceptSurfaceEntry(x, y, value); }
		public T replace(T newValue) {
			T oldValue = value;
			value = newValue;
			return oldValue;
		}
	}

	private abstract static class AbstractQuadtreeNode<T> extends Node<T> {
		// nodes可null但不可以有空Node或只有一个subNode的QuadtreeNode
		Object[] nodes = new Object[4];
		int size = 0;
		int nonNullSubNodeFlag = 0;

		abstract public int getX();
		abstract public int getY();
		int side() { return getRadius() << 1; }
		int getCenterX() { return getX() + getRadius(); }
		int getCenterY() { return getY() + getRadius(); }
		abstract int getRadius();

		static int indexFromXY(boolean x, boolean y) { return (x ? 1 : 0) | (y ? 2 : 0); }
		int indexFromXY(int x, int y) { return indexFromXY(x - getCenterX() >= 0, y - getCenterY() >= 0); }
		@SuppressWarnings("unchecked") Node<T> getNode(int i) { return (Node<T>) nodes[i]; }
		Node<T> getNode(int x, int y) { return containsPos(x, y) ? getNode(indexFromXY(x, y)) : null; }

		@Override int size() { return size; }
		@Override boolean containsPos(int x, int y) {
			return Integer.compareUnsigned(x - getX(), side()) < 0
				&& Integer.compareUnsigned(y - getY(), side()) < 0;
		}

		@Override boolean containsKey(int x, int y) {
			Node<T> subNode = getNode(x, y);
			return subNode != null && subNode.containsKey(x, y);
		}

		@Override @Nullable QuadtreeEntry<T> getEntry(int x, int y) {
			Node<T> subNode = getNode(x, y);
			return subNode == null ? null : subNode.getEntry(x, y);
		}

		@Override @NotNull QuadtreeEntry<T> getOrCreateEntry(int x, int y, @NonNull SurfaceValueGenerator<? extends T> mappingFunction) {
			int index = indexFromXY(x, y);
			Node<T> node = getNode(index);
			if(node == null) {
				QuadtreeEntry<T> res = new QuadtreeEntry<>(x, y, mappingFunction.generateSurfaceValue(x, y));
				nodes[index] = res;
				nonNullSubNodeFlag += index | 8;
				++size;
				return res;
			}
			else {
				if (node.containsPos(x, y)) {
					int oldSize = node.size();
					QuadtreeEntry<T> res = node.getOrCreateEntry(x, y, mappingFunction);
					size += node.size() - oldSize;
					return res;
				}
				else {
					QuadtreeNode<T> newNode = node.expand();
					while (!newNode.containsPos(x, y)) newNode = newNode.expand();
					nodes[index] = newNode;
					int i = newNode.indexFromXY(node.getX(), node.getY());
					newNode.nodes[i] = node;
					newNode.nonNullSubNodeFlag = i + 8;
					newNode.size = node.size();
					++size;
					return newNode.getOrCreateEntry(x, y, mappingFunction);
				}
			}
		}

		@Override T runRemove(int x, int y, AbstractQuadtreeNode<T> node, int index) { return node.removeOnNode(x, y, this, index); }
		@Override QuadtreeEntry<T> getOrSub(OrderedContainer<Node<T>> queue) {
			for(Object _node : nodes) {
				// noinspection unchecked
				Node<T> node = (Node<T>)_node;
				if(node != null) queue.add(node);
			}
			return null;
		}

		@Override void forEach(SurfaceEntryConsumer<T> action) {
			for(Object _node : nodes) {
				@SuppressWarnings("unchecked") Node<T> node = (Node<T>)_node;
				if(node != null) node.forEach(action);
			}
		}

		// remove 时约定 containsPos(x, y) 为 true
		@Nullable T remove(int x, int y) {
			int index = indexFromXY(x, y);
			Node<T> node = getNode(index);
			if(node != null && node.containsPos(x, y))
				return node.runRemove(x, y, this, index);
			else return null;
		}

		T removeOnNode(int x, int y, AbstractQuadtreeNode<T> node, int index) {
			int oldSize = node.size;
			T res = node.remove(x, y);
			size += node.size - oldSize;
			if(node.nonNullSubNodeFlag < 16)
				nodes[index] = node.nodes[node.nonNullSubNodeFlag & 3];
			return res;
		}

		T removeOnEntry(QuadtreeEntry<T> node, int index) {
			nodes[index] = null;
			nonNullSubNodeFlag -= index | 8;
			--size;
			return node.value;
		}
	}

	private static class QuadtreeNode<T> extends AbstractQuadtreeNode<T> {
		final int x, y, radius;

		QuadtreeNode(int x, int y, int radius) {
			this.x = x;
			this.y = y;
			this.radius = radius;
		}

		@Override public int getX() { return x; }
		@Override public int getY() { return y; }

		@Override int getRadius() { return radius; }

		@Override double distanceForFromClosest(double x, double y) { return cycledSquaredClosestDistance(x, y, this); }
		@Override double distanceForFromClosestCentered(double x, double y) { return cycledSquaredClosestDistance(x, y, this); }
	}

	private static class RootQuadtreeNode<T> extends AbstractQuadtreeNode<T> {
		@Override public int getX() { return Integer.MIN_VALUE; }
		@Override public int getY() { return Integer.MIN_VALUE; }
		@Override int getRadius() { return Integer.MIN_VALUE; }
		@Override boolean containsPos(int x, int y) { return true; }
		@Override double distanceForFromClosest(double x, double y) { return 0; }
		@Override double distanceForFromClosestCentered(double x, double y) { return 0; }
		void clear() {
			Arrays.fill(nodes, null);
			nonNullSubNodeFlag = 0;
			size = 0;
		}
	}

	public class EntrySet extends AbstractSet<QuadtreeEntry<T>> {
		@Override public @NonNull SimpleIterator iterator() { return new SimpleIterator(0, 0); }
		@Override public int size() { return SimpleSurfaceQuadtreeMap.this.size(); }
		@Override public void clear() { root.clear(); }
	}

	public class SimpleIterator implements Iterator<QuadtreeEntry<T>> {
		// orderedContainer中不可有空node
		final OrderedContainer<Node<T>> orderedContainer;
		QuadtreeEntry<T> lastReturned;

		SimpleIterator(OrderedContainer<Node<T>> orderedContainer) {
			this.orderedContainer = orderedContainer;
			if(root.size != 0) orderedContainer.add(root);
		}

		private SimpleIterator(double startX, double startY) {
			this(OrderedContainer.warpQueue(new PriorityQueue<>(Comparator.comparingDouble(node -> cycledSquaredClosestDistance(startX, startY, node)))));
		}

		@Override public boolean hasNext() { return !orderedContainer.isEmpty(); }

		@Override public QuadtreeEntry<T> next() {
			while (orderedContainer.poll() instanceof Node<T> node) {
				QuadtreeEntry<T> entry = node.getOrSub(orderedContainer);
				if(entry != null) {
					lastReturned = entry;
					return entry;
				}
			}
			throw new NoSuchElementException();
		}

		@Override public void remove() {
			if(lastReturned == null) throw new IllegalStateException();
			SimpleSurfaceQuadtreeMap.this.remove(lastReturned.x, lastReturned.y);
			lastReturned = null;
		}
	}

	private static double cycledSquaredClosestDistance(double startX, double startY, Node<?> node) {
		return MathUtils.cycledClosestDistanceSquared(startX, startY, node.getX(), node.getY(), node.side(), node.side());
	}

	public void validate() {
		int[] entryCount = new int[1];
		validateNode(root, entryCount, null, -1);
		if(entryCount[0] != root.size)
			throw new AssertionError("root.size=" + root.size + " but counted " + entryCount[0]);
		System.out.println("validate OK: " + entryCount[0] + " entries");
	}

	private void validateNode(Node<T> node, int[] count, AbstractQuadtreeNode<T> parent, int indexInParent) {
		if(parent != null) {
			int expectedIndex = parent.indexFromXY(node.getX(), node.getY());
			if(expectedIndex != indexInParent)
				throw new AssertionError("Wrong index: node (" + node.getX() + "," + node.getY()
					+ ") in parent slot " + indexInParent + ", expected " + expectedIndex
					+ ". parent=(" + parent.getX() + "," + parent.getY() + ",side=" + parent.side() + ")");
			if(!parent.containsPos(node.getX(), node.getY()))
				throw new AssertionError("Child origin outside parent: child=(" + node.getX() + "," + node.getY()
					+ ") parent=(" + parent.getX() + "," + parent.getY() + ",side=" + parent.side() + ")");
		}
		if(node instanceof QuadtreeEntry) {
			count[0]++;
		} else if(node instanceof SimpleSurfaceQuadtreeMap.AbstractQuadtreeNode<T> oct) {
			int actualNonNull = 0, sumChildSize = 0, expectedFlag = 0;
			for(int i = 0; i < oct.nodes.length; ++i) {
				@SuppressWarnings("unchecked")
				Node<T> child = (Node<T>)oct.nodes[i];
				if(child != null) {
					actualNonNull++;
					sumChildSize += child.size();
					expectedFlag += i | 8;
					validateNode(child, count, oct, i);
				}
			}
			if(oct.nonNullSubNodeFlag != expectedFlag)
				throw new AssertionError("nonNullSubNodeFlag mismatch: flag=" + oct.nonNullSubNodeFlag
					+ " expected=" + expectedFlag + " at (" + oct.getX() + "," + oct.getY() + ")");
			if(oct.size != sumChildSize)
				throw new AssertionError("size mismatch: node.size=" + oct.size + " sumChildren=" + sumChildSize
					+ " at (" + oct.getX() + "," + oct.getY() + ")");
			if(oct instanceof SimpleSurfaceQuadtreeMap.QuadtreeNode && actualNonNull == 1)
				throw new AssertionError("QuadtreeNode has only 1 child at (" + oct.getX() + "," + oct.getY() + ")");
		}
	}
}
