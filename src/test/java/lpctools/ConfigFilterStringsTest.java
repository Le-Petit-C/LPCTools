package lpctools;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import fi.dy.masa.malilib.config.IConfigBase;
import lpctools.lpcfymasaapi.LPCConfigPage;
import lpctools.lpcfymasaapi.LPCConfigUtils;
import lpctools.lpcfymasaapi.configButtons.UpdateTodo;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ConfigListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.LPCUniqueConfigBase;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.MutableConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigReadable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 校验 {@link LPCConfigUtils#resolveFilterStrings} 对列表子项搜索过滤词的解析行为：
 * <ul>
 *     <li>普通配置透传原始过滤词列表；</li>
 *     <li>{@link ConfigListConfig.MutableConfigOption}（包括 LPC 化 Tweakeroo 列表子项）继承父列表的 name、displayName 与 modified 标记，不再因自身名称为空而在搜索中被过滤掉；</li>
 *     <li>空白缩进展示名不会被加入过滤词；</li>
 *     <li>若子项自身带有非空名称，同时保留自身和父列表的过滤词；</li>
 *     <li>多层嵌套列表会向上收集到所属顶层列表，且当收集结果为空时回退原始列表以避免触发 MaLiLib 空列表全匹配。</li>
 * </ul>
 */
public class ConfigFilterStringsTest {
	private static final class DummyReadable implements ILPCConfigReadable {
		@Override public @NotNull Iterable<? extends ILPCConfig> getConfigs() { return List.of(); }
		@Override public void setAlignedIndent(int indent) {}
		@Override public int getAlignedIndent() { return 0; }
		@Override public @NotNull ILPCConfigReadable getParent() { return this; }
		@Override public @NotNull String getNameKey() { return "root"; }
		@Override public @NotNull LPCConfigPage getPage() { return null; }
		@Override public @Nullable JsonElement getAsJsonElement() { return JsonNull.INSTANCE; }
		@Override public UpdateTodo setValueFromJsonElementEx(@NotNull JsonElement element) { return new UpdateTodo(); }
	}

	private static final class DummyItem extends LPCUniqueConfigBase {
		DummyItem(@NotNull ILPCConfigReadable parent, @NotNull String nameKey) {
			super(parent, nameKey, null);
		}
		@Override public void getButtonOptions(ButtonOptionArrayList res) {}
		@Override public @Nullable JsonElement getAsJsonElement() { return JsonNull.INSTANCE; }
		@Override public UpdateTodo setValueFromJsonElementEx(@NotNull JsonElement element) { return new UpdateTodo(); }
		@Override public void onValueChanged() {}
	}

	private static final class TestListConfig extends ConfigListConfig<DummyItem> {
		private final String exposedName;
		private final String exposedDisplayName;
		private boolean modified;

		TestListConfig(ILPCConfigReadable parent, String name, String displayName, boolean modified) {
			super(parent, name, c -> new DummyItem(c, "entry"), null);
			this.exposedName = name;
			this.exposedDisplayName = displayName;
			this.modified = modified;
		}

		@Override public String getName() { return exposedName; }
		@Override public @NotNull String getTranslatedName() { return exposedDisplayName; }
		@Override public boolean isModified() { return modified; }
		@Override public void onValueChanged() {}

		ILPCConfig addDummyChild() {
			// Directly add without touching LPCConfigPage
			setSubConfigsValueFromJsonElement(com.google.gson.JsonParser.parseString("[null]"));
			return getConfigs().iterator().next();
		}
	}

	private static void assertEquals(Object expected, Object actual, String label) {
		if (!expected.equals(actual)) {
			throw new AssertionError(label + ": expected " + expected + " but got " + actual);
		}
	}

	public static void main(String[] args) {
		DummyReadable root = new DummyReadable();

		// 1. Non-MutableConfigOption passes original list through unchanged
		DummyItem plain = new DummyItem(root, "plainConfig");
		List<String> origPlain = List.of("plainconfig");
		if (LPCConfigUtils.resolveFilterStrings(plain, origPlain) != origPlain) {
			throw new AssertionError("Plain config should return original filter list instance");
		}
		if (LPCConfigUtils.resolveFilterStrings(null, origPlain) != origPlain) {
			throw new AssertionError("Null config should return original filter list instance");
		}

		// 2. Tweakeroo-like LPC list child (empty name & empty display name) inherits parent filter strings
		TestListConfig tweakerooList = new TestListConfig(root, "blockTypeBreakRestrictionBlackList", "方块类型破坏限制黑名单", false);
		ILPCConfig child = tweakerooList.addDummyChild();
		List<String> resolved = LPCConfigUtils.resolveFilterStrings(child, List.of(""));
		assertEquals(List.of("blocktypebreakrestrictionblacklist", "方块类型破坏限制黑名单"), resolved, "unmodified tweakeroo list child");

		// 3. Modified parent propagates "modified" to its child rows
		tweakerooList.modified = true;
		List<String> resolvedModified = LPCConfigUtils.resolveFilterStrings(child, List.of(""));
		assertEquals(List.of("blocktypebreakrestrictionblacklist", "方块类型破坏限制黑名单", "modified"), resolvedModified, "modified tweakeroo list child");

		// 4. Blank whitespace-only indented display name (like LPCTools's extraSpawnBlocks.block) is ignored
		child.setTranslatedName("    ");
		List<String> resolvedBlankDisplay = LPCConfigUtils.resolveFilterStrings(child, List.of("", "    "));
		assertEquals(List.of("blocktypebreakrestrictionblacklist", "方块类型破坏限制黑名单", "modified"), resolvedBlankDisplay, "blank indented child displayName");

		// 5. Named child keeps its own trimmed display name alongside parent filter strings
		child.setTranslatedName("    实体");
		List<String> resolvedNamed = LPCConfigUtils.resolveFilterStrings(child, List.of("", "    实体"));
		assertEquals(List.of("实体", "blocktypebreakrestrictionblacklist", "方块类型破坏限制黑名单", "modified"), resolvedNamed, "named child displayName");

		// 6. MutableConfig child inherits parent MutableConfig filter strings
		MutableConfig<DummyItem> mutableConfig = new MutableConfig<>(root, "mutableList", "prefix",
			ImmutableMap.of("item", DummyItem::new), null) {
			@Override public @NotNull String getTranslatedName() { return "可变列表"; }
			@Override public boolean isModified() { return false; }
			@Override public void onValueChanged() {}
		};
		mutableConfig.setSubConfigsValueFromJsonElement(com.google.gson.JsonParser.parseString("[{\"suppliers\":\"item\",\"value\":null}]"));
		ILPCConfig mutableChild = mutableConfig.getConfigs().iterator().next();
		List<String> resolvedMutable = LPCConfigUtils.resolveFilterStrings(mutableChild, List.of(""));
		assertEquals(List.of("mutablelist", "可变列表"), resolvedMutable, "mutable config child");

		// 7. Nested ConfigListConfig inside MutableConfig walks all the way to the top-level owning list
		MutableConfig<TestListConfig> outerMutable = new MutableConfig<>(root, "outerList", "prefix",
			ImmutableMap.of("inner", (p, k) -> new TestListConfig(p, "innerList", "内层列表", false)), null) {
			@Override public @NotNull String getTranslatedName() { return "外层列表"; }
			@Override public boolean isModified() { return true; }
			@Override public void onValueChanged() {}
		};
		outerMutable.setSubConfigsValueFromJsonElement(com.google.gson.JsonParser.parseString("[{\"suppliers\":\"inner\",\"value\":{\"mutableValues\":[]}}]"));
		TestListConfig innerList = outerMutable.iterateConfigs().iterator().next();
		ILPCConfig nestedChild = innerList.addDummyChild();
		List<String> resolvedNested = LPCConfigUtils.resolveFilterStrings(nestedChild, List.of(""));
		assertEquals(List.of("innerlist", "内层列表"), resolvedNested, "nested ConfigListConfig child inherits its owning list");

		// 8. Blank parent falls back to original non-empty list (never returns empty list)
		TestListConfig blankParent = new TestListConfig(root, "", "", false);
		ILPCConfig blankChild = blankParent.addDummyChild();
		List<String> origBlank = List.of("");
		List<String> resolvedBlank = LPCConfigUtils.resolveFilterStrings(blankChild, origBlank);
		if (resolvedBlank != origBlank) {
			throw new AssertionError("Blank parent should fall back to original list to avoid empty-list match-all");
		}

		System.out.println("ALL TESTS PASSED");
	}
}
