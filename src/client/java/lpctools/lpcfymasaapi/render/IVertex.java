package lpctools.lpcfymasaapi.render;

import java.nio.ByteBuffer;

public interface IVertex {
	void putBytes(ByteBuffer buffer);
	int putBytes(int index, ByteBuffer buffer);
	/** 这个顶点写入缓冲时占多少字节；必须和所在管线的顶点格式大小一致（见 {@code RenderInstance#addShape} 的自检） */
	int byteSize();
}
