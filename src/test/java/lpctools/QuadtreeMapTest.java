package lpctools;

import lpctools.util.MathUtils;
import lpctools.util.data.SimpleSurfaceQuadtreeMap;
import net.minecraft.world.level.ChunkPos;
import org.joml.Vector2i;

import java.util.*;
import java.util.function.ToDoubleFunction;

public class QuadtreeMapTest {
	static void check(boolean condition, String message) {
		if(!condition) throw new AssertionError(message);
	}

	static void compareWithMap(SimpleSurfaceQuadtreeMap<Integer> map, HashMap<Vector2i, Integer> expected) {
		check(map.size() == expected.size(), "size: " + map.size() + " != " + expected.size());
		for(var entry : expected.entrySet())
			check(Objects.equals(map.get(entry.getKey()), entry.getValue()), "get mismatch at " + entry.getKey());
		int[] count = new int[1];
		map.forEach((x, y, value) -> {
			++count[0];
			check(Objects.equals(expected.get(new Vector2i(x, y)), value), "forEach mismatch at (" + x + "," + y + ")");
		});
		check(count[0] == expected.size(), "forEach count: " + count[0] + " != " + expected.size());
	}

	static void checkOrdered(SimpleSurfaceQuadtreeMap<Integer> map, HashMap<Vector2i, Integer> expected,
	                         Iterable<SimpleSurfaceQuadtreeMap.QuadtreeEntry<Integer>> iterable,
	                         String label, ToDoubleFunction<Vector2i> distance) {
		HashSet<Vector2i> seen = new HashSet<>();
		double previous = -1;
		for(var entry : iterable) {
			Vector2i key = entry.getKey(new Vector2i());
			check(Objects.equals(expected.get(key), entry.getValue()), label + ": value mismatch at " + key);
			check(seen.add(key), label + ": duplicate key " + key);
			double current = distance.applyAsDouble(key);
			check(current >= previous, label + ": not ordered at " + key + ": " + previous + " > " + current);
			previous = current;
		}
		check(seen.equals(expected.keySet()), label + ": key set mismatch");
	}

	static int randomCoordinate(Random random, int[] extremes) {
		return switch(random.nextInt(5)) {
			case 0 -> extremes[random.nextInt(extremes.length)];
			case 1 -> random.nextInt(-32, 33);
			default -> random.nextInt();
		};
	}

	static void main() {
		SimpleSurfaceQuadtreeMap<String> chunkMap = new SimpleSurfaceQuadtreeMap<>();
		ChunkPos chunk = new ChunkPos(3, -7);
		check(chunkMap.get(chunk) == null && !chunkMap.containsKey(chunk), "empty ChunkPos lookup");
		check("value".equals(chunkMap.computeIfAbsent(chunk, (x, y) -> {
			check(x == 3 && y == -7, "computeIfAbsent ChunkPos axes");
			return "value";
		})), "computeIfAbsent ChunkPos");
		check("value".equals(chunkMap.get(3, -7)) && "value".equals(chunkMap.get(new Vector2i(3, -7))), "ChunkPos maps x/z");
		check(chunkMap.getEntry(chunk) != null && "value".equals(chunkMap.getEntry(chunk).getValue()), "getEntry ChunkPos");
		check("value".equals(chunkMap.getOrCreateEntry(chunk).getValue()), "getOrCreateEntry ChunkPos");
		check("value!".equals(chunkMap.computeIfPresent(chunk, (x, y, value) -> {
			check(x == 3 && y == -7, "computeIfPresent ChunkPos axes");
			return value + "!";
		})), "computeIfPresent ChunkPos");
		check("value!?".equals(chunkMap.compute(chunk, (x, y, value) -> {
			check(x == 3 && y == -7, "compute ChunkPos axes");
			return value + "?";
		})), "compute ChunkPos");
		check("value!?".equals(chunkMap.remove(chunk)) && chunkMap.isEmpty(), "remove ChunkPos");
		check(chunkMap.computeIfPresent(chunk, (x, y, value) -> value) == null, "computeIfPresent absent ChunkPos");
		check(chunkMap.remove(chunk) == null && !chunkMap.containsKey(chunk), "remove absent ChunkPos");
		chunkMap.validate();

		SimpleSurfaceQuadtreeMap<Integer> map = new SimpleSurfaceQuadtreeMap<>();
		HashMap<Vector2i, Integer> expected = new HashMap<>();
		ArrayList<Vector2i> putKeys = new ArrayList<>();
		Random random = new Random(20261221);
		int[] extremes = {Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE};
		for(int i = 0; i < 60000; ++i) {
			Vector2i key = new Vector2i(randomCoordinate(random, extremes), randomCoordinate(random, extremes));
			switch(random.nextInt(6)) {
				case 0, 1, 2 -> {
					Integer value = random.nextInt();
					if(!expected.containsKey(key)) putKeys.add(key);
					check(Objects.equals(map.put(key, value), expected.put(key, value)), "put mismatch at " + key);
				}
				case 3 -> {
					if(!putKeys.isEmpty()) {
						int index = random.nextInt(putKeys.size());
						Vector2i removedKey = putKeys.get(index);
						putKeys.set(index, putKeys.getLast());
						putKeys.removeLast();
						check(Objects.equals(map.remove(removedKey), expected.remove(removedKey)), "remove mismatch at " + removedKey);
					}
				}
				case 4 -> {
					if(!expected.containsKey(key))
						check(map.remove(key) == null, "remove absent returned non-null at " + key);
				}
				default -> {
					check(Objects.equals(map.get(key), expected.get(key)), "get mismatch at " + key);
					check(map.containsKey(key) == expected.containsKey(key), "containsKey mismatch at " + key);
				}
			}
			if((i & 4095) == 0) compareWithMap(map, expected);
		}
		compareWithMap(map, expected);
		map.validate();
		System.out.println("random operations OK: " + map.size() + " entries");

		double[][] queries = {{0, 0}, {0.5, 0.5}, {-0.25, 12.75}, {1e6, -1e6},
			{random.nextDouble(Integer.MIN_VALUE, -(double)Integer.MIN_VALUE),
				random.nextDouble(Integer.MIN_VALUE, -(double)Integer.MIN_VALUE)}};
		for(double[] query : queries) {
			double x = query[0], y = query[1];
			checkOrdered(map, expected, map.fromClosest(x, y), "fromClosest",
				key -> MathUtils.cycledClosestDistanceSquared(x, y, key.x, key.y));
			checkOrdered(map, expected, map.fromClosestCentered(x, y), "fromClosestCentered",
				key -> MathUtils.cycledClosestDistanceSquared(x - 0.5, y - 0.5, key.x, key.y));
			checkOrdered(map, expected, map.fromClosestBounds(x, y), "fromClosestBounds",
				key -> MathUtils.cycledClosestDistanceSquared(x, y, key.x, key.y, 1, 1));
		}
		map.validate();
		System.out.println("ordered queries OK");

		var iterator = map.fromClosest(12.5, -34.5).iterator();
		int removedCount = 0;
		while(iterator.hasNext() && removedCount < 500) {
			var entry = iterator.next();
			if((entry.x & 1) == 0) {
				Vector2i key = new Vector2i(entry.x, entry.y);
				iterator.remove();
				expected.remove(key);
				++removedCount;
			}
		}
		compareWithMap(map, expected);
		checkOrdered(map, expected, map.fromClosest(12.5, -34.5), "fromClosest after iterator.remove",
			key -> MathUtils.cycledClosestDistanceSquared(12.5, -34.5, key.x, key.y));
		map.validate();
		System.out.println("iterator.remove OK: removed " + removedCount);

		SimpleSurfaceQuadtreeMap<Integer> collapse = new SimpleSurfaceQuadtreeMap<>();
		for(int[] pos : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}, {-1, -1}, {-2, -2}, {Integer.MIN_VALUE, Integer.MAX_VALUE},
			{Integer.MAX_VALUE, Integer.MIN_VALUE}})
			collapse.put(pos[0], pos[1], pos[0] ^ pos[1]);
		collapse.validate();
		for(int[] pos : new int[][]{{1, 1}, {0, 1}, {1, 0}, {-1, -1}, {-2, -2}, {Integer.MIN_VALUE, Integer.MAX_VALUE},
			{Integer.MAX_VALUE, Integer.MIN_VALUE}}) {
			check(collapse.remove(pos[0], pos[1]) != null, "collapse remove at (" + pos[0] + "," + pos[1] + ")");
			collapse.validate();
		}
		check(collapse.size() == 1 && collapse.get(0, 0) == 0, "collapse leftover");
		collapse.clear();
		check(collapse.isEmpty(), "clear size");
		check(!collapse.fromClosest(0, 0).iterator().hasNext(), "clear iterator");
		collapse.validate();
		System.out.println("collapse/clear OK");

		SimpleSurfaceQuadtreeMap<String> duplicate = new SimpleSurfaceQuadtreeMap<>();
		check(duplicate.put(42, -7, "first") == null, "first put");
		check("first".equals(duplicate.put(new Vector2i(42, -7), "second")), "replacement old value");
		check(duplicate.size() == 1 && "second".equals(duplicate.get(42, -7)), "replacement new value");
		duplicate.validate();
		System.out.println("duplicate put OK");

		System.out.println("ALL QUADTREE TESTS PASSED");
	}
}
