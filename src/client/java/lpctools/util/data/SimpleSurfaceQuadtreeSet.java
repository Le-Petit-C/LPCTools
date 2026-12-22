package lpctools.util.data;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec2;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector2d;
import org.joml.Vector2i;
import org.jspecify.annotations.NonNull;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Consumer;

public class SimpleSurfaceQuadtreeSet extends AbstractSet<Vector2i> {
	private final SimpleSurfaceQuadtreeMap<Boolean> map = new SimpleSurfaceQuadtreeMap<>();

	public SimpleSurfaceQuadtreeSet() {}

	@Override public int size() { return map.size(); }
	@Override public void clear() { map.clear(); }

	public boolean add(int x, int y) { return map.put(x, y, Boolean.TRUE) == null; }
	public boolean add(@NotNull ChunkPos key) { return add(key.x(), key.z()); }
	@Override public boolean add(@NotNull Vector2i key) { return add(key.x, key.y); }

	public boolean remove(int x, int y) { return map.remove(x, y) != null; }
	public boolean remove(@NotNull ChunkPos key) { return remove(key.x(), key.z()); }
	public boolean remove(@NotNull Vector2i key) { return remove(key.x, key.y); }
	@Override public boolean remove(Object key) { return key instanceof Vector2i vec && remove(vec); }

	public boolean contains(int x, int y) { return map.containsKey(x, y); }
	public boolean contains(@NotNull ChunkPos key) { return contains(key.x(), key.z()); }
	public boolean contains(@NotNull Vector2i key) { return contains(key.x, key.y); }
	@Override public boolean contains(Object key) { return key instanceof Vector2i vec && contains(vec); }

	public Iterable<Vector2i> fromClosest(double x, double y) { return keys(map.fromClosest(x, y)); }
	public Iterable<Vector2i> fromClosest(Vector2d pos) { return fromClosest(pos.x, pos.y); }
	public Iterable<Vector2i> fromClosest(Vec2 pos) { return fromClosest(pos.x, pos.y); }
	public Iterable<Vector2i> fromClosestCentered(double x, double y) { return keys(map.fromClosestCentered(x, y)); }
	public Iterable<Vector2i> fromClosestCentered(Vector2d pos) { return fromClosestCentered(pos.x, pos.y); }
	public Iterable<Vector2i> fromClosestCentered(Vec2 pos) { return fromClosestCentered(pos.x, pos.y); }
	public Iterable<Vector2i> fromClosestBounds(double x, double y) { return keys(map.fromClosestBounds(x, y)); }
	public Iterable<Vector2i> fromClosestBounds(Vector2d pos) { return fromClosestBounds(pos.x, pos.y); }
	public Iterable<Vector2i> fromClosestBounds(Vec2 pos) { return fromClosestBounds(pos.x, pos.y); }

	private static Iterable<Vector2i> keys(Iterable<SimpleSurfaceQuadtreeMap.QuadtreeEntry<Boolean>> entries) {
		return () -> {
			Iterator<SimpleSurfaceQuadtreeMap.QuadtreeEntry<Boolean>> iterator = entries.iterator();
			return new Iterator<>() {
				@Override public boolean hasNext() { return iterator.hasNext(); }
				@Override public Vector2i next() {
					if(!iterator.hasNext()) throw new NoSuchElementException();
					var entry = iterator.next();
					return new Vector2i(entry.x, entry.y);
				}
				@Override public void remove() { iterator.remove(); }
			};
		};
	}

	@Override public @NonNull Iterator<Vector2i> iterator() {
		return keys(map.quadtreeEntrySet()).iterator();
	}

	@Override public void forEach(@NonNull Consumer<? super Vector2i> action) {
		Objects.requireNonNull(action);
		map.forEach((x, y, _) -> action.accept(new Vector2i(x, y)));
	}
	public interface SurfacePointConsumer { void acceptSurfacePoint(int x, int y); }
	public void forEach(@NonNull SurfacePointConsumer action) {
		Objects.requireNonNull(action);
		map.forEach((x, y, _) -> action.acceptSurfacePoint(x, y));
	}

	public void validate() { map.validate(); }
}
