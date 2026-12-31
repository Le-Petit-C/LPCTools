package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import lpctools.generic.async.TaskPriority;
import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.util.AlgorithmUtils;
import lpctools.util.data.minecraft.Vector3dEx;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Consumer;

class OctreeLeaf extends OctreeNode {
	@Override public void render(RenderPass renderPass, Vec3 cameraPos) {
		IndexType indexType = this.indexType;
		if(vertexBuffer == null || indexBuffer == null || indexType == null) return;
		renderPass.setVertexBuffer(0, vertexBuffer.slice());
		renderPass.setIndexBuffer(indexBuffer, indexType.mcType);
		renderPass.drawIndexed(uploadedIndexCount, 1, 0, 0, 0);
	}

	@Override protected boolean hasRunningTask() { return hasRunningTask; }

	@Override protected int shapeCount() { return shapeCount; }

	@Override protected boolean hasPendingShapeChanges() { return !thenToChange.isEmpty(); }

	@Override public void prepare(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean visible
		, ArrayList<ShapeRefImpl> toChange, int changeStartIndex, int changeEndIndex
		, PrioritizedConsumer<? super OctreeNode> taskHeap, boolean suppressStructModify) {
		updateDistanceCache(cameraPos);
		if(changeStartIndex != changeEndIndex) {
			if(thenToChange.isEmpty()) thisRef.notifyChanged();
			for(int i = changeStartIndex; i < changeEndIndex; ++i) thenToChange.add(toChange.get(i));
		}
		if(hasRunningTask) return;
		if(shapeCount == 0 && !suppressStructModify && thenToChange.isEmpty()) {
			thisRef.setNode(null);
			thisRef.notifyChanged();
			renderInstance.enqueueEncoderTask(_ -> {
				close();
				return 0;
			});
			return;
		}
		int modifiedSize = thenToChange.size();
		if(modifiedSize != 0) taskHeap.add(modifiedSize, this);
		else {
			double dx = cameraPos.x - startX - lastResortPos.x, dxSq = dx * dx;
			double dy = cameraPos.y - startY - lastResortPos.y, dySq = dy * dy;
			double dz = cameraPos.z - startZ - lastResortPos.z, dzSq = dz * dz;
			double oppSideSq
				= ((lastResortPos.x == 0 && dx <= 0) || (lastResortPos.x == side && dx >= 0) ? 0 : dxSq)
				+ ((lastResortPos.y == 0 && dy <= 0) || (lastResortPos.y == side && dy >= 0) ? 0 : dySq)
				+ ((lastResortPos.z == 0 && dz <= 0) || (lastResortPos.z == side && dz >= 0) ? 0 : dzSq);
			if(oppSideSq != 0) {
				double sinSquare = oppSideSq / (dxSq + dySq + dzSq);
				if(sinSquare >= InstanceUtils.minUpdateSinSq) taskHeap.add(sinSquare, this);
			}
		}
	}

	@Override public EncoderTask.EncoderTaskSupplier prepareUpdate(Vec3 cameraPos, double moveSpeed, Frustum frustum, boolean suppressStructModify) {
		hasRunningTask = true;
		thisRef.notifyChanged();
		ShapeRefList thenToChange = this.thenToChange;
		this.thenToChange = new ShapeRefList();
		return new EncoderTask.EncoderTaskSupplier() {
			@Override public TaskPriority taskType() { return thenToChange.isEmpty() ? TaskPriority.SHAPE_REBUILD : TaskPriority.SHAPE_MODIFY; }
			@Override public EncoderTask get() { return updateAsync(cameraPos, moveSpeed, frustum, thenToChange, suppressStructModify); }
		};
	}

	@Override protected void pourOutShapes(Consumer<ShapeRefImpl> shapeConsumer, Consumer<QuietAutoCloseable> closeActionConsumer) {
		for (int i = 0; i < arrangedShapes.length; i++) {
			var ref = arrangedShapes[i];
			if (ref != null) {
				ref.indexInList = -1;
				shapeConsumer.accept(ref);
				arrangedShapes[i] = null;
			}
		}
		for(var ref : thenToChange) shapeConsumer.accept(ref);
		thenToChange.clear();
		closeActionConsumer.accept(this);
	}

	@Override public void close() {
		vertexBuffer = tryClose(vertexBuffer);
		indexBuffer = tryClose(indexBuffer);
		vertexByteBuffer = tryClose(vertexByteBuffer);
		indexByteBuffer = tryClose(indexByteBuffer);
	}

	ShapeRefImpl[] arrangedShapes = new ShapeRefImpl[0];
	IPositionVertex[] arrangedVertices = new IPositionVertex[0];
	ShapeRefImpl.ShapeElement[] shapeElements = new ShapeRefImpl.ShapeElement[0];
	int shapeCount = 0, firstUnusedShapeIndex = 0, nextShapeIndex = 0;
	int vertexCount = 0, firstUnusedVertexIndex = 0, nextVertexIndex = 0;
	int elementCount = 0, indexCount = 0, uploadedIndexCount = 0;
	int minNotRebuiltVertexIndex = 0;
	final Vector3dEx lastResortPos = new Vector3dEx();
	ShapeRefList thenToChange = new ShapeRefList();
	boolean hasRunningTask = false;
	@Nullable GpuBuffer vertexBuffer = null, indexBuffer = null;
	@Nullable ByteBuffer vertexByteBuffer = null, indexByteBuffer = null;
	// 当前索引缓冲用的索引类型（顶点数跨过 65536 时会在 SHORT/INT 之间切换），render 时需要交给 GPU
	@Nullable IndexType indexType = null;

	OctreeLeaf(RenderInstance instance, NodeRef thisRef, Vec3 basePoint, int startX, int startY, int startZ, int side) {
		super(instance, thisRef, basePoint, startX, startY, startZ, side);
	}

	private static ByteBuffer ensureCapacity(@Nullable ByteBuffer oldBuffer, int capacity) {
		if(oldBuffer == null) return MemoryUtil.memAlloc(Math.max(capacity, 64));
		else if(oldBuffer.capacity() < capacity) {
			int newSize = Math.max(oldBuffer.capacity() << 1, capacity);
			MemoryUtil.memFree(oldBuffer);
			return MemoryUtil.memAlloc(newSize);
		}
		else return oldBuffer.clear();
	}

	private ByteBuffer getVertexByteBuffer(int requiredSize) {
		return vertexByteBuffer = ensureCapacity(vertexByteBuffer, requiredSize);
	}

	private ByteBuffer getIndexByteBuffer(int requiredSize) {
		return indexByteBuffer = ensureCapacity(indexByteBuffer, requiredSize);
	}

	private int nextShapeIndex(int currentIndex) {
		int k = currentIndex;
		while(++k < arrangedShapes.length) {
			ShapeRefImpl ref = arrangedShapes[k];
			if(ref != null) break;
		}
		return k;
	}

	private int shapeStartVertexIndex(int k) {
		if(k < arrangedShapes.length) return arrangedShapes[k].startVertexIndex;
		else return arrangedVertices.length;
	}

	// should be called only from updateAsync
	private int addVertices(IPositionVertex[] vertices) {
		if(nextVertexIndex + vertices.length > arrangedVertices.length) {
			int indexInNewList, indexInOldList, nextShapeIndex;
			IPositionVertex[] newList;
			if(((vertexCount - firstUnusedVertexIndex) << 1) > arrangedVertices.length - firstUnusedVertexIndex
				|| vertexCount + vertices.length > arrangedVertices.length) {
				indexInNewList = indexInOldList = 0;
				newList = new IPositionVertex[Math.max(vertexCount + vertices.length, Math.max(arrangedVertices.length << 1, 16))];
				nextShapeIndex = nextShapeIndex(-1);
			}
			else {
				indexInNewList = firstUnusedVertexIndex;
				indexInOldList = firstUnusedVertexIndex + 1;
				newList = arrangedVertices;
				nextShapeIndex = AlgorithmUtils.binarySearch(arrangedShapes, 0, Math.min(this.nextShapeIndex, firstUnusedShapeIndex), ref -> ref.startVertexIndex >= firstUnusedVertexIndex);
				while (nextShapeIndex < arrangedShapes.length && (arrangedShapes[nextShapeIndex] == null || arrangedShapes[nextShapeIndex].startVertexIndex < firstUnusedVertexIndex)) ++nextShapeIndex;
			}
			int nextShapeFirstVertexIndex = shapeStartVertexIndex(nextShapeIndex);
			for(; indexInOldList < arrangedVertices.length; ++indexInOldList) {
				var r = arrangedVertices[indexInOldList];
				if(r != null) {
					if(indexInOldList == nextShapeFirstVertexIndex) {
						arrangedShapes[nextShapeIndex].startVertexIndex = indexInNewList;
						nextShapeFirstVertexIndex = shapeStartVertexIndex(nextShapeIndex = nextShapeIndex(nextShapeIndex));
					}
					arrangedVertices[indexInOldList] = null;
					newList[indexInNewList++] = r;
				}
			}
			arrangedVertices = newList;
			minNotRebuiltVertexIndex = Math.min(minNotRebuiltVertexIndex, firstUnusedVertexIndex);
			nextVertexIndex = indexInNewList;
			firstUnusedVertexIndex = arrangedVertices.length;
		}
		vertexCount += vertices.length;
		int res = nextVertexIndex;
		for(var vertex : vertices) arrangedVertices[nextVertexIndex++] = vertex;
		return res;
	}
	private void addElement(ShapeRefImpl.ShapeElement element) {
		if(elementCount == shapeElements.length)
			shapeElements = Arrays.copyOf(shapeElements, Math.max(shapeElements.length << 1, 16));
		shapeElements[element.order = elementCount++] = element;
		indexCount += element.baseIndices.length;
	}
	private void addShape(ShapeRefImpl ref) {
		ref.startVertexIndex = addVertices(ref.shape.vertices);
		if(arrangedShapes.length == nextShapeIndex) {
			ShapeRefImpl[] newList;
			int indexInNewList, indexInOldList;
			// 同 addVertices：空数组（0 >= 0）必须走扩容，否则压缩后长度仍是 0
			if(((shapeCount - firstUnusedShapeIndex) << 1) >= arrangedShapes.length - firstUnusedShapeIndex) {
				indexInNewList = indexInOldList = 0;
				newList = new ShapeRefImpl[Math.max(arrangedShapes.length << 1, 16)];
			}
			else {
				indexInNewList = firstUnusedShapeIndex;
				indexInOldList = firstUnusedShapeIndex + 1;
				newList = arrangedShapes;
			}
			for (; indexInOldList < arrangedShapes.length; ++indexInOldList) {
				var r = arrangedShapes[indexInOldList];
				if (r != null) {
					arrangedShapes[indexInOldList] = null;
					r.indexInList = indexInNewList;
					newList[indexInNewList++] = r;
				}
			}
			arrangedShapes = newList;
			nextShapeIndex = indexInNewList;
			firstUnusedShapeIndex = arrangedShapes.length;
		}
		++shapeCount;
		ref.indexInList = nextShapeIndex;
		ref.isRemoved = false;
		arrangedShapes[nextShapeIndex++] = ref;
		for(var element : ref.elements) addElement(element);
	}
	private void removeElement(ShapeRefImpl.ShapeElement element) {
		(shapeElements[element.order] = shapeElements[--elementCount]).order = element.order;
		// 这句需要吗？ ...还是置空方便GC回收吧
		shapeElements[elementCount] = null;

		indexCount -= element.baseIndices.length;
	}
	private void removeShape(ShapeRefImpl ref) {
		// 诊断检查：removeShape() 依赖 indexInList 指向本叶子 arrangedShapes 中对应的 ref。
		// 曾经发生过空叶子收到不属于自己的删除事件，原代码只会在这里表现为不透明的
		// ArrayIndexOutOfBoundsException（见 crash-reports/crash-2026-12-31_12.06.12-client.txt）。
		// 但是无法复现此 crash, 只能等有没有别人能够偶然触发然后提交 issue
		// 这里提前检查并把叶子和 ref 的状态写进异常信息，方便下次定位归属损坏的来源。
		int index = ref.indexInList;
		if(index < 0 || index >= arrangedShapes.length || arrangedShapes[index] != ref) {
			String slotState = index < 0 ? "negative index"
				: index >= arrangedShapes.length ? "index out of bounds"
				: arrangedShapes[index] == null ? "null"
				: "another shape";
			throw new IllegalStateException(
				"Shape ownership mismatch while removing a shape: "
					+ "leaf=[" + startX + "," + startY + "," + startZ + "] side=" + side
					+ ", shapeCount=" + shapeCount
					+ ", indexInList=" + index
					+ ", arrangedShapes.length=" + arrangedShapes.length
					+ ", nextShapeIndex=" + nextShapeIndex
					+ ", firstUnusedShapeIndex=" + firstUnusedShapeIndex
					+ ", pendingChanges=" + thenToChange.size()
					+ ", slotState=" + slotState
					+ ", refId=" + System.identityHashCode(ref)
					+ ", refCenter=[" + ref.center.x + "," + ref.center.y + "," + ref.center.z + "]"
			);
		}
		--shapeCount;
		arrangedShapes[ref.indexInList] = null;
		int numVertices = ref.shape.vertices.length;
		vertexCount -= numVertices;
		for(int i = 0; i < numVertices; ++i)
			arrangedVertices[ref.startVertexIndex + i] = null;
		firstUnusedShapeIndex = Math.min(firstUnusedShapeIndex, ref.indexInList);
		firstUnusedVertexIndex = Math.min(firstUnusedVertexIndex, ref.startVertexIndex);
		for(var element : ref.elements) removeElement(element);
		// 复位，否则同一个 ref 之后再被 add 时会被当成删除（见 addShape 里的说明）
		ref.indexInList = -1;
		ref.startVertexIndex = -1;
	}

	EncoderTask updateAsync(Vec3 cameraPos, double moveSpeed, Frustum frustum, ShapeRefList thenToChange, boolean suppressStructModify) {
		for(ShapeRefImpl ref : thenToChange) {
			if(ref.indexInList == -1) addShape(ref);
			else removeShape(ref);
		}
		boolean needBreak;
		if(!suppressStructModify && side != 1) {
			int breakLimit = InstanceUtils.breakLimit(cameraPos, moveSpeed, this);
			needBreak = shapeCount > breakLimit;
		}
		else needBreak = false;
		if(needBreak) {
			ArrayList<ShapeRefImpl> toChange = new ArrayList<>(shapeCount);
			for(var ref : arrangedShapes) {
				if(ref != null) {
					toChange.add(ref);
					ref.indexInList = -1;
				}
			}
			OctreeBranch newNode = new OctreeBranch(renderInstance, thisRef, basePoint, startX, startY, startZ, side);
			ArrayList<EncoderTask> subUpdates = new ArrayList<>();
			// 内层 prepareUpdate 也 suppressStructModify 虽然可能导致当前帧更新无法完成全部 break (如果形状都聚集在一个象限)
			// 但是推迟几帧之后也会更新
			// 此处抑制更新比较安全
			newNode.prepare(cameraPos, moveSpeed, frustum, toChange, 0, shapeCount,
				(_, node) -> subUpdates.add(node.prepareUpdate(cameraPos, moveSpeed, frustum, true).get()), true);
			return encoder->completeBreak(encoder, newNode, subUpdates);
		}
		else if(thenToChange.isEmpty()) return resort(cameraPos);
		else return rebuild(cameraPos);
	}

	long completeBreak(CommandEncoder encoder, OctreeBranch newNode, ArrayList<EncoderTask> subUpdates) {
		thisRef.setNode(newNode);
		for(var ref : thenToChange) renderInstance.shapeRefChanged(ref);
		long uploadedBytes = 0;
		for(EncoderTask task : subUpdates) uploadedBytes += task.run(encoder);
		thisRef.notifyChanged();
		close();
		return uploadedBytes;
	}

	private EncoderTask resort(Vec3 cameraPos) {
		// 空了也要把“已上传”的索引数清掉，否则这一帧还会用旧缓冲画出已经删掉的形状
		if(elementCount == 0) return _ -> {
			uploadedIndexCount = 0;
			hasRunningTask = false;
			return 0;
		};
		Vector3d resortPos = new Vector3d();
		resortPos.set(
			Math.clamp(cameraPos.x, startX, startX + side),
			Math.clamp(cameraPos.y, startY, startY + side),
			Math.clamp(cameraPos.z, startZ, startZ + side)
		);
		// TODO: 这里的“算距离 + 排序”可以优化成键内联（key inlining）形式
		//  现在 updateDistanceCache 要顺引用跳到 ShapeElement 里写 distanceCache，排序时再跳一次读它，
		//  且 Arrays.sort(Object[], comparator) 走 TimSort（每次调用分配临时数组，也没法做键内联）。
		//  实测 1024 个元素时比 packed long + Arrays.sort(long[]) 慢 3~4 倍，“几乎有序”时更明显。
		//  优化方案：下面这一遍直接算出定点键，打包成 (key << 32 | elementIndex) 写进复用的 long[]，
		//  升序排序即“远到近”（键取 MAX_KEY - key，或用负数）。
		//  键 key = Σ σₖ·(eₖ − boxMinₖ)：纯八分区（相机三轴都在盒外）时与相机无关、可缓存复用，
		//  某轴落在跨度内时该轴要改用 |eₖ − cₖ|。1/262144 格分辨率下 key 只占 31 位，元素索引 20 位足够。
		//  等其余部分都完成后再做，先保证功能正确。
		for(int i = 0; i < elementCount; ++i) shapeElements[i].updateDistanceCache(resortPos);
		Arrays.sort(shapeElements, 0, elementCount, (e1, e2)->Double.compare(e2.distanceCache, e1.distanceCache));
		IndexType indexType = IndexType.getFitType(nextVertexIndex);
		ByteBuffer indexByteBuffer = getIndexByteBuffer(indexCount * indexType.mcType.bytes);
		for(int i = 0; i < elementCount; ++i) {
			var element = shapeElements[i];
			element.order = i;
			int base = element.shape.startVertexIndex;
			for(int s : element.baseIndices)
				indexType.nextIndex(indexByteBuffer, base + s);
		}
		indexByteBuffer.flip();
		return encoder -> completeResort(encoder, indexByteBuffer, indexType, resortPos);
	}

	private long completeResort(CommandEncoder encoder, ByteBuffer indexByteBuffer, IndexType indexType, Vector3d resortPos) {
		hasRunningTask = false;
		lastResortPos.set(resortPos).sub(startX, startY, startZ);
		if(indexBuffer == null || indexBuffer.size() < indexByteBuffer.limit()) {
			tryClose(indexBuffer);
			indexBuffer = RenderSystem.getDevice().createBuffer(
				InstanceUtils.indexBufferLabel,
				GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST,
				indexByteBuffer.capacity());
		}
		uploadedIndexCount = indexCount;
		int bytesToUpload = indexByteBuffer.limit();
		encoder.writeToBuffer(indexBuffer.slice(0, bytesToUpload), indexByteBuffer);
		this.indexType = indexType;
		return bytesToUpload;
	}

	private EncoderTask rebuild(Vec3 cameraPos) {
		EncoderTask resortTask = resort(cameraPos);
		int sizePerVertex = renderInstance.sizePerVertex();
		int fullSize = arrangedVertices.length * sizePerVertex;
		if(fullSize == 0) return resortTask;
		else if(vertexBuffer != null && fullSize == vertexBuffer.size()) {
			int start = minNotRebuiltVertexIndex, limit = nextVertexIndex;
			if(start == limit) return resortTask;
			int requiredSize = (limit - start) * renderInstance.sizePerVertex();
			ByteBuffer vertexByteBuffer = getVertexByteBuffer(requiredSize);
			for(int i = start; i < limit; ++i) {
				var vertex = arrangedVertices[i];
				if(vertex != null) vertex.putBytesRelatively(vertexByteBuffer, basePoint);
				else vertexByteBuffer.put(renderInstance.emptyBytes());
			}
			vertexByteBuffer.flip();
			minNotRebuiltVertexIndex = nextVertexIndex;
			GpuBufferSlice slice = vertexBuffer.slice((long)start * sizePerVertex, requiredSize);
			return encoder -> completeRebuildNoGrow(encoder, resortTask, vertexByteBuffer, slice);
		}
		else {
			ByteBuffer vertexByteBuffer = getVertexByteBuffer(fullSize);
			for (IPositionVertex vertex : arrangedVertices) {
				if (vertex != null) vertex.putBytesRelatively(vertexByteBuffer, basePoint);
				else vertexByteBuffer.put(renderInstance.emptyBytes());
			}
			vertexByteBuffer.flip();
			minNotRebuiltVertexIndex = nextVertexIndex;
			return encoder -> completeRebuildWithGrow(encoder, resortTask, vertexByteBuffer);
		}
	}

	private long completeRebuildNoGrow(CommandEncoder encoder, EncoderTask resortTask, ByteBuffer vertexByteBuffer, GpuBufferSlice slice) {
		long uploadedBytes = vertexByteBuffer.remaining();
		encoder.writeToBuffer(slice, vertexByteBuffer);
		return uploadedBytes + resortTask.run(encoder);
	}

	private long completeRebuildWithGrow(CommandEncoder encoder, EncoderTask resortTask, ByteBuffer vertexByteBuffer) {
		tryClose(vertexBuffer);
		vertexBuffer = RenderSystem.getDevice().createBuffer(
			InstanceUtils.vertexBufferLabel,
			GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
			vertexByteBuffer.limit());
		return completeRebuildNoGrow(encoder, resortTask, vertexByteBuffer, vertexBuffer.slice());
	}

	@Contract("_->null")
	private static GpuBuffer tryClose(@Nullable GpuBuffer gpuBuffer) {
		if(gpuBuffer != null) gpuBuffer.close();
		return null;
	}

	@Contract("_->null")
	private static ByteBuffer tryClose(@Nullable ByteBuffer byteBuffer) {
		if(byteBuffer != null) MemoryUtil.memFree(byteBuffer);
		return null;
	}
}
