package lpctools.util.data;

public interface SpaceEntryConsumer<T> {
	void acceptSpaceEntry(int x, int y, int z, T value);
}
