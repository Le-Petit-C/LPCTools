package lpctools.util.javaex;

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
}
