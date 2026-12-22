package lpctools.tools.biomeBorder;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import lpctools.generic.ChunkedTaskInstance;
import lpctools.generic.UpdateCounter;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.CubeSurfaceQuad;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.TranslucentShapes;
import lpctools.mixin.client.accessors.BiomeAccessor;
import lpctools.tools.ToolUtils;
import lpctools.util.AlgorithmUtils;
import lpctools.util.DataUtils;
import lpctools.util.MathUtils;
import lpctools.util.Packed;
import lpctools.util.data.minecraft.ChunkPosOpenHashMap;
import lpctools.util.data.minecraft.SectionCombinedBiomeResolver;
import lpctools.util.inGame.InGameManager;
import lpctools.util.javaex.QuietAutoCloseable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2d;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import static lpctools.tools.biomeBorder.BiomeBorder.*;

public class BiomeBorderRenderer implements ToolUtils.ToolRunner, QuietAutoCloseable,
	ClientChunkEvents.Load, ClientLevelEvents.AfterClientLevelChange, ClientTickEvents.EndTick {
	@Override public void registerAll(boolean b) {
		Registries.CLIENT_CHUNK_LOAD.register(this, b);
		Registries.AFTER_CLIENT_LEVEL_CHANGE.register(this, b);
		Registries.END_CLIENT_TICK.register(this, b);
	}

	@Override public void close() {
		registerAll(false);
		clear();
		taskInstance.close();
	}

	@Override public void onChunkLoad(@NonNull ClientLevel level, @NonNull LevelChunk chunk) {
		ChunkPos pos = chunk.getPos();
		for(int z = -1; z <= 1; ++z) for(int x = -1; x <= 1; ++x)
			scheduleUpdateChunk(pos.x() + x, pos.z() + z);
	}

	@Override public void afterLevelChange(@NonNull Minecraft client, @NonNull ClientLevel level) {
		clear();
		initBasicData(InGameManager.get(client));
	}

	@Override public void onEndTick(@NonNull Minecraft client) {
		InGameManager manager = InGameManager.get(client);
		if(manager != null) {
			Vec3 p = manager.playerPos();
			playerPos = new Vector2d(p.x, p.z).mul(1.0 / 16);
			int centerY = Packed.getSectionCoord(p.y);
			int recalculateLimit = recalculateVerticalMovement.getIntegerValue();
			if(recalculateLimit == 0 || Math.abs(centerY - centerSectionCoord) >= recalculateLimit)
				centerSectionCoord = centerY;
			markedShapes.long2ObjectEntrySet().removeIf(
				entry -> {
					boolean shouldRemove = isOutRenderRange(Packed.unpackChunkPosX(entry.getLongKey()), Packed.unpackChunkPosZ(entry.getLongKey()));
					if(shouldRemove) UpdateCounter.scheduleCostiveClearTask(entry.getValue(), entry.getValue().size());
					return shouldRemove;
				}
			);
			int renderDistance = renderChunkHorizontalRadius.getIntegerValue();
			var range = AlgorithmUtils.iterateInSquare(
				(int) Math.floor(playerPos.x - renderDistance), (int) Math.floor(playerPos.y - renderDistance),
				(int) Math.floor(playerPos.x + renderDistance), (int) Math.floor(playerPos.y + renderDistance)
			);
			for(var pos : range) scheduleUpdateChunk(pos.x, pos.y);
		}
		else playerPos = null;
	}

	private final ChunkPosOpenHashMap<MarkedShapes> markedShapes = new ChunkPosOpenHashMap<>();
	private final ChunkedTaskInstance taskInstance = new ChunkedTaskInstance();
	private int centerSectionCoord;
	private int levelMinY, levelTopY;
	private Object2IntOpenHashMap<Identifier> biomeColorMap = null;
	private Vector2d playerPos = null;

	private record MarkedShapes(TranslucentShapes shapes, int minY, int topY) implements QuietAutoCloseable {
		@Override public void close() { shapes.close(); }
		int size() { return shapes.size(); }
	}

	BiomeBorderRenderer() {
		InGameManager manager = InGameManager.get();
		if(manager != null) {
			for(var chunk : manager.loadedChunks())
				onChunkLoad(manager.level, chunk);
		}
		initBasicData(manager);
	}

	private void initBasicData(@Nullable InGameManager manager) {
		if(manager == null) {
			levelMinY = -64;
			levelTopY = 320;
			centerSectionCoord = 0;
		}
		else {
			levelMinY = manager.levelBottom();
			levelTopY = levelMinY + manager.levelHeight();
			centerSectionCoord = Packed.getSectionCoord(manager.player.position().y);
		}
	}

	private boolean isOutRenderRange(int chunkX, int chunkZ) {
		if(playerPos == null) return false;
		int renderDistance = renderChunkHorizontalRadius.getIntegerValue();
		return playerPos.distanceSquared(chunkX + 0.5, chunkZ + 0.5) > renderDistance * renderDistance;
	}

	private int currentMinY() { return Math.clamp(Packed.getBlockCoord(centerSectionCoord - renderChunkVerticalRadius.getIntegerValue()), levelMinY, levelTopY); }
	private int currentTopY() { return Math.clamp(Packed.getBlockCoord(centerSectionCoord + renderChunkVerticalRadius.getIntegerValue() + 1), levelMinY, levelTopY); }

	private boolean suppressUpdate(int chunkX, int chunkZ) {
		if(isOutRenderRange(chunkX, chunkZ)) return true;
		var marked = markedShapes.get(chunkX, chunkZ);
		return marked != null && marked.minY == currentMinY() && marked.topY == currentTopY();
	}

	private void clear() {
		for(MarkedShapes shapes : markedShapes.values())
			UpdateCounter.scheduleCostiveClearTask(shapes, shapes.size());
		markedShapes.clear();
		taskInstance.clearTasks();
		biomeColorMap = null;
		playerPos = null;
	}

	private static void increaseColor(Vector3f res, int color) {
		res.x += (float) (color & 0xff) / 255;
		res.y += (float) ((color >> 8) & 0xff) / 255;
		res.z += (float) ((color >> 16) & 0xff) / 255;
	}

	private Object2IntOpenHashMap<Identifier> getBiomeColorMap(Registry<Biome> biomes) {
		if(this.biomeColorMap != null) return this.biomeColorMap;
		Object2IntOpenHashMap<Identifier> biomeColorMap = new Object2IntOpenHashMap<>();
		Object2ObjectOpenHashMap<Identifier, Vector3f> biomeRawColor = new Object2ObjectOpenHashMap<>();
		for(Biome biome : biomes) {
			Vector3f rawColor = new Vector3f();
			// increaseColor(res, biome.getFoliageColor());
			// increaseColor(res, biome.getWaterColor());
			// increaseColor(res, biome.getDryFoliageColor());
			increaseColor(rawColor, ((BiomeAccessor)(Object)biome).invokeGetBaseGrassColor());
			/*res.add(biome.getAttributes().applyModifier(
				EnvironmentAttributes.SKY_COLOR,
				EnvironmentAttributes.SKY_COLOR.defaultValue()));
			res.add(biome.getAttributes().applyModifier(
				EnvironmentAttributes.NIGHT_VISION_COLOR,
				EnvironmentAttributes.NIGHT_VISION_COLOR.defaultValue()));*/
			rawColor.add(biome.getAttributes().applyModifier(
				EnvironmentAttributes.FOG_COLOR,
				EnvironmentAttributes.FOG_COLOR.defaultValue()));
			biomeRawColor.put(biomes.getKey(biome), rawColor.mul(1.0f / 2));
		}
		Vector3f averageColor = new Vector3f();
		biomeRawColor.values().forEach(averageColor::add);
		averageColor.div(biomeRawColor.size());
		for(var entry : biomeRawColor.entrySet()) {
			Vector3f resultColor = entry.getValue();
			resultColor.sub(averageColor);
			resultColor.x = (float) ((Math.tanh(resultColor.x) + 1) / 2);
			resultColor.y = (float) ((Math.tanh(resultColor.y) + 1) / 2);
			resultColor.z = (float) ((Math.tanh(resultColor.z) + 1) / 2);
			float[] hsb = DataUtils.fRGBtoHSB(resultColor.x, resultColor.y, resultColor.z, new float[3]);
			final double sShift = 1, bShift = 2;
			hsb[1] = (float)((Math.tanh(MathUtils.atanh((hsb[1] * 2) - 1) + sShift) + 1) / 2);
			hsb[2] = (float)((Math.tanh(MathUtils.atanh((hsb[2] * 2) - 1) + bShift) + 1) / 2);
			int biomeColor = (Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xffffff) | 0x7f000000;
			biomeColorMap.put(entry.getKey(), biomeColor);
		}
		biomes.getAny().map(Holder.Reference::unwrapKey).flatMap(v -> v).map(ResourceKey::identifier)
			.ifPresent(id->biomeColorMap.defaultReturnValue(biomeColorMap.getInt(id)));
		return this.biomeColorMap = biomeColorMap;
	}

	private void scheduleUpdateChunk(int chunkX, int chunkZ) {
		if(taskInstance.hasTask(chunkX, chunkZ) || suppressUpdate(chunkX, chunkZ)) return;
		taskInstance.scheduleTask(chunkX, chunkZ, callback -> prepareUpdateChunk(callback, chunkX, chunkZ));
	}

	private void prepareUpdateChunk(ChunkedTaskInstance.DelayedCallback callback, int chunkX, int chunkZ) {
		if (suppressUpdate(chunkX, chunkZ)) return;
		callback.callbackStatus = ChunkedTaskInstance.CallbackStatus.BREAK_NOT_FULL_COMPLETED;
		if (!(InGameManager.get() instanceof InGameManager manager)) return;
		if (!(manager.getRegistry(net.minecraft.core.registries.Registries.BIOME) instanceof Registry<Biome> biomeRegistry)) return;
		if (!(biomeRegistry.getAny().orElse(null) instanceof Holder<Biome> defaultBiome)) return;
		LevelChunk[] chunks = new LevelChunk[5];
		chunks[0] = manager.getChunkNullable(chunkX, chunkZ);
		chunks[1] = manager.getChunkNullable(chunkX - 1, chunkZ);
		chunks[2] = manager.getChunkNullable(chunkX + 1, chunkZ);
		chunks[3] = manager.getChunkNullable(chunkX, chunkZ - 1);
		chunks[4] = manager.getChunkNullable(chunkX, chunkZ + 1);
		for (var chunk : chunks) if (chunk == null) return;
		SectionCombinedBiomeResolver biomes = new SectionCombinedBiomeResolver(defaultBiome);
		for (var chunk : chunks) {
			int y = chunk.getMinSectionY();
			int x = chunk.getPos().x();
			int z = chunk.getPos().z();
			for (LevelChunkSection section : chunk.getSections())
				biomes.putSection(x, y++, z, section.getBiomes());
		}
		callback.callbackStatus = ChunkedTaskInstance.CallbackStatus.CONTINUE;
		callback.task = ()-> loadChunk(this, biomes, getBiomeColorMap(biomeRegistry), chunkX, chunkZ, currentMinY(), currentTopY());
	}

	private static Supplier<ChunkedTaskInstance.CallbackStatus>
	loadChunk(BiomeBorderRenderer instance, BiomeResolver biomes, Object2IntMap<Identifier> colorMap, int chunkX, int chunkZ, int minY, int topY) {
		ArrayList<CubeSurfaceQuad> result = new ArrayList<>();
		BlockPos.MutableBlockPos nearPosCache = new BlockPos.MutableBlockPos();
		Function<BlockPos, @Nullable Identifier> biomeIdGetter = pos ->
			biomes.getBiome(pos).unwrapKey().map(ResourceKey::identifier).orElse(null);
		for(BlockPos pos : AlgorithmUtils.iterateInBox(
			Packed.getBlockCoord(chunkX), minY, Packed.getBlockCoord(chunkZ),
			Packed.getBlockCoord(chunkX) + 15, topY - 1, Packed.getBlockCoord(chunkZ) + 15
		)) {
			Identifier biome = biomeIdGetter.apply(pos);
			for(Direction direction : Direction.values()) {
				nearPosCache.set(pos).move(direction);
				if(nearPosCache.getY() < minY || nearPosCache.getY() >= topY) continue;
				Identifier nearBiome = biomeIdGetter.apply(nearPosCache);
				if(Objects.equals(biome, nearBiome)) continue;
				result.add(new CubeSurfaceQuad(pos, direction, colorMap.getInt(biome), true));
			}
		}
		return ()->{
			instance.completeLoadChunk(result, chunkX, chunkZ, minY, topY);
			return ChunkedTaskInstance.CallbackStatus.CONTINUE;
		};
	}

	private void completeLoadChunk(List<? extends Shape<? extends IPositionVertex>> quads, int chunkX, int chunkZ, int minY, int topY) {
		if(isOutRenderRange(chunkX, chunkZ)) return;
		UpdateCounter.updated(quads.size());
		TranslucentShapes shapeContainer = new TranslucentShapes(false, false);
		shapeContainer.ensureCapacity(quads.size());
		for(var quad : quads) shapeContainer.addShape(quad);
		var old = markedShapes.put(chunkX, chunkZ, new MarkedShapes(shapeContainer, minY, topY));
		if(old != null) UpdateCounter.scheduleCostiveClearTask(old, old.size());
	}
}
