package lpctools.lpcfymasaapi.render.instance;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import lpctools.generic.async.TaskPriority;

import java.util.function.Supplier;

/**
 * 延迟到主线程执行的 encoder 收尾任务。
 * <p>执行任务，并返回该任务预计经 {@code encoder.writeToBuffer} 上传到显存的字节数。
 * 字节数由任务自己按其写入的缓冲区大小给出，用于在 {@link RenderInstance#flushEncoderTasks}
 * 中估算内存到显存的传输耗时。所有任务当前只通过 writeToBuffer 上传；若以后改用
 * writeToTexture 等其他上传方式，需要相应把字节数加进返回值。</p>
 */
@FunctionalInterface
interface EncoderTask {
	long run(CommandEncoder encoder);
	interface EncoderTaskSupplier extends Supplier<EncoderTask> {
		TaskPriority taskType();
	}
}
