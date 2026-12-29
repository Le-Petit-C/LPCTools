package lpctools.util.javaex.optional;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import java.util.stream.DoubleStream;

public final class OptionalDoubleEx {
	private static final OptionalDoubleEx EMPTY = new OptionalDoubleEx();

	private final boolean isPresent;
	private final double value;

	private OptionalDoubleEx() {
		this.isPresent = false;
		this.value = Double.NaN;
	}

	public static OptionalDoubleEx empty() { return EMPTY; }

	private OptionalDoubleEx(double value) {
		this.isPresent = true;
		this.value = value;
	}

	public static OptionalDoubleEx of(double value) { return new OptionalDoubleEx(value); }
	public double getAsDouble() {
		if (isPresent) return value;
		else throw new NoSuchElementException("No value present");
	}

	public boolean isPresent() { return isPresent; }
	public boolean isEmpty() { return !isPresent; }

	public void ifPresent(DoubleConsumer action) { if (isPresent) action.accept(value); }

	public void ifPresentOrElse(DoubleConsumer action, Runnable emptyAction) {
		if (isPresent) action.accept(value);
		else emptyAction.run();
	}

	public DoubleStream stream() {
		if (isPresent) return DoubleStream.of(value);
		else return DoubleStream.empty();
	}

	public double orElse(double other) { return isPresent ? value : other; }
	public OptionalDoubleEx or(OptionalDoubleEx other) { return isPresent ? this : other; }

	public double orElseGet(DoubleSupplier supplier) { return isPresent ? value : supplier.getAsDouble(); }
	public OptionalDoubleEx or(Supplier<? extends OptionalDoubleEx> supplier) {
		Objects.requireNonNull(supplier);
		if (isPresent()) return this;
		else return Objects.requireNonNull(supplier.get());
	}

	public double orElseThrow() {
		if (isPresent) return value;
		else throw new NoSuchElementException("No value present");
	}

	public<X extends Throwable> double orElseThrow(Supplier<? extends X> exceptionSupplier) throws X {
		if (isPresent) return value;
		else throw exceptionSupplier.get();
	}

	@Override public boolean equals(Object obj) {
		if (this == obj) return true;
		return obj instanceof OptionalDoubleEx other
			&& (isPresent && other.isPresent
			? Double.compare(value, other.value) == 0
			: isPresent == other.isPresent);
	}

	@Override public int hashCode() {
		return isPresent ? Double.hashCode(value) : 0;
	}

	@Override public String toString() {
		return isPresent
			? ("OptionalDoubleEx[" + value + "]")
			: "OptionalDoubleEx.empty";
	}
}