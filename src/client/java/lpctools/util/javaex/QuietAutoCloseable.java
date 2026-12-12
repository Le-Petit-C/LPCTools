package lpctools.util.javaex;

import com.mojang.renderpearl.util.UncheckedAutoCloseable;
import org.jetbrains.annotations.Contract;

public interface QuietAutoCloseable extends AutoCloseable {
	@Override void close();
	static void closeIfNotNull(QuietAutoCloseable closeable) { if(closeable != null) closeable.close(); }
	static <T extends AutoCloseable> T close(T v) {
		if(v != null) {
			try {
				v.close();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}
		return null;
	}
	@Contract("_->null")
	static <T extends QuietAutoCloseable> T closeQuiet(T v) {
		if(v != null) v.close();
		return null;
	}
	@Contract("_->null")
	static <T extends UncheckedAutoCloseable> T closeQuiet(T v) {
		if(v != null) v.close();
		return null;
	}
}
