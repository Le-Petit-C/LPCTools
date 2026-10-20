package lpctools.lpcfymasaapi.render.instance;

import lpctools.generic.GenericUtils;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

class RenderPreparer implements Supplier<CompletableFuture<Void>> {
	private final RenderInstance2 parent;
	Vec3 cameraPos;
	final ArrayList<OctreeNode> sortCache = new ArrayList<>();
	final ArrayList<CompletableFuture<OctreeNode>> taskCache = new ArrayList<>();

	public RenderPreparer(RenderInstance2 parent) { this.parent = parent; }

	@Override public CompletableFuture<Void> get() {
		return updateDistanceStage();
	}

	public CompletableFuture<Void> updateDistanceStage() {
		sortCache.clear();
		taskCache.clear();
		sortCache.addAll(parent.renderOctrees.values());
		sortCache.forEach(node -> taskCache.add(GenericUtils.supplyAsync(
			() -> {
				node.updateDistanceCache(cameraPos);
				return node;
			}
		)));
		return CompletableFuture.allOf(
			sortCache.stream()
				.map(node -> GenericUtils.runAsync(() -> node.updateDistanceCache(cameraPos)))
				.toArray(CompletableFuture[]::new)
		).thenCompose(_ -> sortStage());
	}

	CompletableFuture<Void> sortStage() {

	}
}
