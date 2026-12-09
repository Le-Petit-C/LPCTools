package lpctools.lpcfymasaapi.render.instance;

import java.nio.ByteBuffer;

public enum IndexType {
	INT(com.mojang.renderpearl.api.pipeline.IndexType.INT) {
		@Override public void nextIndex(ByteBuffer buffer, int value) { buffer.putInt(value); }
	},
	SHORT(com.mojang.renderpearl.api.pipeline.IndexType.SHORT) {
		@Override public void nextIndex(ByteBuffer buffer, int value) { buffer.putShort((short)value); }
	}
	;
	public final com.mojang.renderpearl.api.pipeline.IndexType mcType;
	public abstract void nextIndex(ByteBuffer buffer, int value);
	public com.mojang.renderpearl.api.pipeline.IndexType mcType() { return mcType; }
	public static IndexType getFitType(int indexRange) { return indexRange <= 65536 ? SHORT : INT; }
	IndexType(com.mojang.renderpearl.api.pipeline.IndexType mcType) { this.mcType = mcType; }
}
