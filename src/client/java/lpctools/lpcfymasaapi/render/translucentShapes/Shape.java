package lpctools.lpcfymasaapi.render.translucentShapes;

import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.IVertex;
import lpctools.lpcfymasaapi.render.instance.RenderInstance;
import lpctools.util.DataUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.function.Function;

/**
 * 形状的几何数据载体。
 *
 * <p>⚠️ 约定（渲染器依赖此约定）：
 * 本类及其子类的字段（{@code vertices} / {@code baseIndices} / {@code centers} / {@code center}）
 * 虽然被声明为 {@code final}，但它们引用的是<strong>可变对象</strong>（{@code Vector3d}、顶点对象、数组内容），
 * 因此"final"并不代表不可变。</p>
 *
 * <p><strong>注册后视为不可变：</strong>一旦通过 {@code ShapeRegister.register(...)} / {@code RenderInstance.addShape(...)}
 * 注册进渲染器，渲染器只会<em>读取</em>这些字段（构建顶点/索引缓冲、按中心排序），并在后台线程上访问它们。
 * 调用方不得在注册后原地修改形状内容（如 {@code Quad.update()}、{@code Line.updateCenter()}、顶点 setter）。
 * 想修改形状时，请 {@code remove} 旧实例后重新注册一个新实例（可复用 {@code Quad(Quad)} 克隆构造器创建副本）。</p>
 *
 * <p>注：{@code removeUnusedVertices()} 是唯一"函数式"的操作，返回新实例、不修改 {@code this}。</p>
 */
public class Shape<T extends IVertex> {
	public final T[] vertices;
	public final int[][] baseIndices;
	public final Vector3d[] centers;
	public final Vector3d center;
	public Shape(T[] vertices, int[][] baseIndices, Vector3d[] centers, Vector3d center) {
		this.vertices = vertices;
		this.baseIndices = baseIndices;
		this.centers = centers;
		this.center = center;
		if(centers.length != baseIndices.length) throw new IllegalArgumentException();
	}
	
	public Shape(T[] vertices, int[][] baseIndices, Vector3d center) {
		this(vertices, baseIndices, new Vector3d[baseIndices.length], center);
	}
	
	protected static <T extends Shape<? extends IPositionVertex>> ShapeRegister<T>
	genShapeRegister(RenderInstance renderInstance) {
		return new ShapeRegister<>(renderInstance);
	}
	
	@SuppressWarnings("unused") protected void setDefaultCenters(Function<T, Vector3d> centerFunction) {
		for(int i = 0; i < baseIndices.length; i++){
			var indices = baseIndices[i];
			if(centers[i] == null) centers[i] = new Vector3d();
			else centers[i].set(0);
			for(int j : indices) centers[i].add(centerFunction.apply(vertices[j]));
			centers[i].div(indices.length);
		}
	}

	// TODO deepseek 说这个的逻辑有问题，待查
	@SuppressWarnings("unused") public @Nullable Shape<T> removeUnusedVertices(){
		boolean[] used = new boolean[vertices.length];
		for(var v : baseIndices)
			for(var i : v)
				used[i] = true;
		int i = 0;
		int[] indexRemap = new int[vertices.length];
		for(int j = 0; j < vertices.length; ++j)
			if(used[j]) indexRemap[j] = i++;
		if(i == vertices.length) return this;
		else if(i == 0) return null;
		T[] newVertices = DataUtils.newArrayLike(vertices, i);
		for(int j = 0; j < vertices.length; ++j)
			if(used[j]) newVertices[j] = vertices[indexRemap[j]];
		int[][] newBaseIndices = new int[baseIndices.length][];
		for(int j = 0; j < newBaseIndices.length; ++j){
			var indices = baseIndices[j];
			int[] newIndices = new int[indices.length];
			for(int k = 0; k < indices.length; ++k)
				newIndices[k] = indexRemap[indices[k]];
			newBaseIndices[j] = newIndices;
		}
		return new Shape<>(newVertices, newBaseIndices, centers, center);
	}
}
