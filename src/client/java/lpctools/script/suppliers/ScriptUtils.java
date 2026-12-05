package lpctools.script.suppliers;

import lpctools.script.IScript;
import lpctools.script.exceptions.ScriptRuntimeException;
import lpctools.util.DirectionVectorPredicator;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class ScriptUtils {
	public static <T extends Enum<T>> Predicate<T> enumContains(IScript source, @Nullable Object[] enums, Class<T> clazz) throws ScriptRuntimeException {
		if(enums == null) return _ -> true;
		boolean[] predicate = new boolean[clazz.getEnumConstants().length];
		for(var o : enums) {
			if(clazz.isInstance(o)) predicate[clazz.cast(o).ordinal()] = true;
			else throw ScriptRuntimeException.illegalArgument(source, "cannot interpret \"" + o + "\" as enum \"" + clazz.getName() + "\"");
		}
		return d -> predicate[d.ordinal()];
	}
	public static Predicate<Direction> directionContains(IScript source, @Nullable Object[] directions) throws ScriptRuntimeException {
		return enumContains(source, directions, Direction.class);
	}
	public static DirectionVectorPredicator directionVectorContains(IScript source, @Nullable Object[] directions) throws ScriptRuntimeException {
		Predicate<Direction> directionContains = directionContains(source, directions);
		return (x, y, z) -> directionContains.test(Direction.getApproximateNearest(x, y, z));
	}
	public static DirectionVectorPredicator directionVectorContainsHorizontal(IScript source, @Nullable Object[] directions) throws ScriptRuntimeException {
		Predicate<Direction> directionContains = directionContains(source, directions);
		return (x, _, z) -> directionContains.test(Direction.getApproximateNearest(x, 0, z));
	}
}
