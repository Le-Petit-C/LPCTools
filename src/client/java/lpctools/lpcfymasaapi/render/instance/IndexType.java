package lpctools.lpcfymasaapi.render.instance;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;

public enum IndexType {
	INT(VertexFormat.IndexType.INT) {
		@Override public void nextIndex(ByteBuffer buffer, int value) { buffer.putInt(value); }
	},
	SHORT(VertexFormat.IndexType.SHORT) {
		@Override public void nextIndex(ByteBuffer buffer, int value) { buffer.putShort((short)value); }
	}
	;
	public final VertexFormat.IndexType mcType;
	public abstract void nextIndex(ByteBuffer buffer, int value);
	public VertexFormat.IndexType mcType() { return mcType; }
	public static IndexType getFitType(int indexRange) { return indexRange <= 65536 ? SHORT : INT; }
	IndexType(VertexFormat.IndexType mcType) { this.mcType = mcType; }
}
