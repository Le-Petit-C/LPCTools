package lpctools;

import lpctools.util.MathUtils;
import lpctools.util.data.SimpleSurfaceQuadtreeSet;
import net.minecraft.world.level.ChunkPos;
import org.joml.Vector2i;

import java.util.*;
import java.util.function.ToDoubleFunction;

public class QuadtreeSetTest {
	static void check(boolean condition, String message) {
		if(!condition) throw new AssertionError(message);
	}

	static void compareWithSet(SimpleSurfaceQuadtreeSet actual, Set<Vector2i> expected) {
		check(actual.size() == expected.size(), "size: " + actual.size() + " != " + expected.size());
		check(actual.equals(expected) && expected.equals(actual), "set equality mismatch");
		check(actual.hashCode() == expected.hashCode(), "hashCode mismatch");
		for(var key : expected)
			check(actual.contains(key), "contains false at " + key);
		HashSet<Vector2i> iterated = new HashSet<>();
		for(var key : actual)
			check(iterated.add(key), "duplicate iterator element " + key);
		check(iterated.equals(expected), "iterator key set mismatch");
		HashSet<Vector2i> forEachKeys = new HashSet<>();
		actual.forEach((Vector2i key) -> forEachKeys.add(key));
		check(forEachKeys.equals(expected), "forEach mismatch");
		HashSet<Vector2i> forEachCoords = new HashSet<>();
		actual.forEach((x, y) -> forEachCoords.add(new Vector2i(x, y)));
		check(forEachCoords.equals(expected), "forEach coords mismatch");
	}

	static void checkOrdered(SimpleSurfaceQuadtreeSet set, Set<Vector2i> expected,
	                         Iterable<Vector2i> iterable, String label, ToDoubleFunction<Vector2i> distance) {
		HashSet<Vector2i> seen = new HashSet<>();
		double previous = -1;
		for(var key : iterable) {
			check(expected.contains(key), label + ": unexpected key " + key);
			check(seen.add(key), label + ": duplicate key " + key);
			double current = distance.applyAsDouble(key);
			check(current >= previous, label + ": not ordered at " + key + ": " + previous + " > " + current);
			previous = current;
		}
		check(seen.equals(expected), label + ": key set mismatch");
	}

	static int randomCoordinate(Random random, int[] extremes) {
		return switch(random.nextInt(5)) {
			case 0 -> extremes[random.nextInt(extremes.length)];
			case 1 -> random.nextInt(-32, 33);
			default -> random.nextInt();
		};
	}

	static void main() {
		SimpleSurfaceQuadtreeSet set = new SimpleSurfaceQuadtreeSet();
		check(set.isEmpty() && set.size() == 0, "initial empty");
		check(set.add(1, 2), "first add");
		check(!set.add(1, 2) && !set.add(new Vector2i(1, 2)) && !set.add(new ChunkPos(1, 2)), "duplicate add");
		check(set.size() == 1, "duplicate add size");
		check(set.contains(1, 2) && set.contains(new Vector2i(1, 2)) && set.contains(new ChunkPos(1, 2)), "contains");
		Set<Vector2i> singleton = new HashSet<>(List.of(new Vector2i(1, 2)));
		compareWithSet(set, singleton);
		check(set.add(3, 4), "second add");
		check(set.remove(new ChunkPos(1, 2)) && !set.contains(1, 2), "remove ChunkPos");
		check(!set.remove(new Vector2i(1, 2)) && !set.remove(3, 5), "remove absent");
		check(set.remove(3, 4) && set.isEmpty(), "remove last");
		check(!set.remove(new ChunkPos(3, 4)) && !set.remove(new Vector2i(3, 4)), "remove after empty");
		set.validate();

		Random random = new Random(20261221);
		int[] extremes = {Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE};
		HashSet<Vector2i> expected = new HashSet<>();
		for(int i = 0; i < 60000; ++i) {
			int x = randomCoordinate(random, extremes), y = randomCoordinate(random, extremes);
			Vector2i key = new Vector2i(x, y);
			switch(random.nextInt(6)) {
				case 0, 1, 2 -> check(set.add(x, y) == expected.add(key), "add mismatch at " + key);
				case 3 -> {
					if(!expected.isEmpty()) {
						Vector2i existing = expected.iterator().next();
						check(set.remove(existing) == expected.remove(existing), "remove existing mismatch at " + existing);
					}
				}
				case 4 -> {
					if(!expected.contains(key))
						check(!set.remove(key), "remove absent returned true at " + key);
				}
				default -> check(set.contains(key) == expected.contains(key), "contains mismatch at " + key);
			}
			if((i & 4095) == 0) compareWithSet(set, expected);
		}
		compareWithSet(set, expected);
		set.validate();
		System.out.println("random operations OK: " + set.size());

		double[][] queries = {{0, 0}, {0.5, 0.5}, {-0.25, 12.75}, {1e6, -1e6},
			{random.nextDouble(Integer.MIN_VALUE, -(double)Integer.MIN_VALUE),
				random.nextDouble(Integer.MIN_VALUE, -(double)Integer.MIN_VALUE)}};
		for(double[] query : queries) {
			double x = query[0], y = query[1];
			ToDoubleFunction<Vector2i> point = key -> MathUtils.cycledClosestDistanceSquared(x, y, key.x, key.y);
			ToDoubleFunction<Vector2i> centered = key -> MathUtils.cycledClosestDistanceSquared(x - 0.5, y - 0.5, key.x, key.y);
			ToDoubleFunction<Vector2i> bounds = key -> MathUtils.cycledClosestDistanceSquared(x, y, key.x, key.y, 1, 1);
			checkOrdered(set, expected, set.fromClosest(x, y), "fromClosest", point);
			checkOrdered(set, expected, set.fromClosestCentered(x, y), "fromClosestCentered", centered);
			checkOrdered(set, expected, set.fromClosestBounds(x, y), "fromClosestBounds", bounds);
			// Reusing the returned Iterable must create a fresh iterator each time.
			Iterable<Vector2i> reusable = set.fromClosest(x, y);
			int count1 = 0, count2 = 0;
			for(var ignored : reusable) ++count1;
			for(var ignored : reusable) ++count2;
			check(count1 == expected.size() && count2 == expected.size(), "reusable iterable count");
		}
		set.validate();
		System.out.println("ordered queries OK");

		var orderedIterator = set.fromClosest(12.5, -34.5).iterator();
		int removedCount = 0;
		while(orderedIterator.hasNext() && removedCount < 500) {
			Vector2i key = orderedIterator.next();
			if((key.x & 1) == 0) {
				orderedIterator.remove();
				expected.remove(key);
				++removedCount;
			}
		}
		compareWithSet(set, expected);
		checkOrdered(set, expected, set.fromClosest(12.5, -34.5), "fromClosest after remove",
			key -> MathUtils.cycledClosestDistanceSquared(12.5, -34.5, key.x, key.y));
		set.validate();
		System.out.println("ordered iterator.remove OK: removed " + removedCount);

		var setIterator = set.iterator();
		int setRemoved = 0;
		while(setIterator.hasNext() && setRemoved < 500) {
			Vector2i key = setIterator.next();
			if((key.y & 1) != 0) {
				setIterator.remove();
				expected.remove(key);
				++setRemoved;
			}
		}
		compareWithSet(set, expected);
		set.validate();
		System.out.println("set iterator.remove OK: removed " + setRemoved);

		SimpleSurfaceQuadtreeSet collapse = new SimpleSurfaceQuadtreeSet();
		for(int[] pos : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}, {-1, -1}, {-2, -2}, {Integer.MIN_VALUE, Integer.MAX_VALUE},
			{Integer.MAX_VALUE, Integer.MIN_VALUE}})
			check(collapse.add(pos[0], pos[1]), "collapse add at (" + pos[0] + "," + pos[1] + ")");
		collapse.validate();
		for(int[] pos : new int[][]{{1, 1}, {0, 1}, {1, 0}, {-1, -1}, {-2, -2}, {Integer.MIN_VALUE, Integer.MAX_VALUE},
			{Integer.MAX_VALUE, Integer.MIN_VALUE}}) {
			check(collapse.remove(pos[0], pos[1]), "collapse remove at (" + pos[0] + "," + pos[1] + ")");
			collapse.validate();
		}
		check(collapse.size() == 1 && collapse.contains(0, 0), "collapse leftover");
		collapse.clear();
		check(collapse.isEmpty(), "clear size");
		check(!collapse.fromClosest(0, 0).iterator().hasNext(), "clear ordered iterator");
		collapse.validate();
		System.out.println("collapse/clear OK");

		SimpleSurfaceQuadtreeSet bulk = new SimpleSurfaceQuadtreeSet();
		List<Vector2i> first = List.of(new Vector2i(0, 0), new Vector2i(1, 1), new Vector2i(2, 2), new Vector2i(3, 3));
		check(bulk.addAll(first) && !bulk.addAll(first), "addAll");
		check(bulk.containsAll(first), "containsAll");
		check(bulk.removeAll(List.of(new Vector2i(0, 0), new Vector2i(9, 9))) && bulk.size() == 3, "removeAll");
		check(bulk.retainAll(List.of(new Vector2i(1, 1), new Vector2i(2, 2))) && bulk.size() == 2, "retainAll");
		check(bulk.removeIf(key -> key.x == 1) && bulk.size() == 1 && bulk.contains(2, 2), "removeIf");
		bulk.validate();
		System.out.println("bulk operations OK");

		System.out.println("ALL QUADTREE SET TESTS PASSED");
	}
}
