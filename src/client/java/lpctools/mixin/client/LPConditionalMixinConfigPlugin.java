package lpctools.mixin.client;

import me.fallenbreath.conditionalmixin.api.mixin.RestrictiveMixinConfigPlugin;

/**
 * Mixin config plugin that skips mixins annotated with
 * {@code @Restriction(...)} when their conditions are not satisfied.
 */
public class LPConditionalMixinConfigPlugin extends RestrictiveMixinConfigPlugin {}
