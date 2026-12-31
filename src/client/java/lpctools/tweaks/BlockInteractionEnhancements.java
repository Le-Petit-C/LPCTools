package lpctools.tweaks;

import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import lpctools.generic.GenericUtils;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ArrayOptionListConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.HotkeyConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.BooleanThirdListConfig;
import lpctools.mixin.client.accessors.AbstractBlockAccessor;
import lpctools.mixin.client.accessors.MinecraftAccessor;
import lpctools.util.DataUtils;
import lpctools.util.inGame.InGameManager;
import lpctools.util.mixin.PacketRecorder;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static lpctools.lpcfymasaapi.LPCConfigStatics.*;

public class BlockInteractionEnhancements {
    public static final BooleanThirdListConfig blockInteractionEnhancements = new BooleanThirdListConfig(TweakConfigs.tweaks, "blockInteractionEnhancements", false, null);
    static { listStack.push(blockInteractionEnhancements); }
    public static final HotkeyConfig blockReplaceHotkey = addHotkeyConfig("blockReplaceHotkey", null, BlockInteractionEnhancements::blockReplaceHotkeyCallback);
    public static final HotkeyConfig setBlockReplaceHotkey = addHotkeyConfig("setBlockReplaceHotkey", null, BlockInteractionEnhancements::setBlockReplaceHotkeyCallback);
    public static final HotkeyConfig quietBlockBreakHotkey = addHotkeyConfig("quietBlockBreakHotkey", null, BlockInteractionEnhancements::quietBlockBreakHotkeyCallback);
	public static final ArrayOptionListConfig<BroadcastMode> broadcastMode = addArrayOptionListConfig("broadcastMode");
	static {
		for(var mode : BroadcastMode.values()) {
			String optionStorageKey = mode.name().toLowerCase(Locale.ROOT);
			broadcastMode.addOption(
				broadcastMode.getFullPath().append(".").append(optionStorageKey).toString(),
				optionStorageKey, mode);
		}
	}
    public static final BooleanConfig preferSilent = addBooleanConfig("preferSilent", true);
    static { listStack.pop(); }

	public enum BroadcastMode {
		NONE(true, false, false) {@Override void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState) {}},
		SETBLOCK_DESTROY(false, true, true) {
			@Override void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState) {
				manager.trySendCommand(buildKillCommand(prefix, pos, EntityTypes.ITEM));
				manager.trySendCommand(buildKillCommand(prefix, pos, EntityTypes.EXPERIENCE_ORB));
			}

			private static String buildKillCommand(String prefix, BlockPos pos, EntityType<?> entityType) {
				double width = Math.min(entityType.getWidth(), 0.5), height = Math.min(entityType.getHeight(), 0.5);
				String selector = String.format(Locale.ROOT,
					"@e[type=%s,x=%f,y=%f,z=%f,dx=%f,dy=%f,dz=%f]",
					BuiltInRegistries.ENTITY_TYPE.getKey(entityType),
					pos.getX() + width / 2, pos.getY() + height / 2, pos.getZ() + width / 2,
					1 - width, 1 - height, 1 - width
				);
				return String.format(Locale.ROOT, "%sexecute if entity %s run kill %s", prefix, selector, selector);
			}
		},
		SOUND_RESEND(true, false, true) {
			@Override void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState) {
				sendSoundCommands(manager, prefix, pos, oldState, false);
			}
		},
		SOUND_PARTICLE_RESEND(true, false, true) {
			@Override void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState) {
				sendSoundCommands(manager, prefix, pos, oldState, false);
				sendParticlesCommands(manager, prefix, pos, oldState, false);
			}
		},
		SOUND_PARTICLE_ALL_FROM_COMMAND(false, false, true) {
			@Override void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState) {
				sendSoundCommands(manager, prefix, pos, oldState, true);
				sendParticlesCommands(manager, prefix, pos, oldState, true);
			}
		};
		final boolean localEffect, useDestroy, swingCommand;

		abstract void afterCommand(InGameManager manager, String prefix, BlockPos pos, BlockState oldState);

		BroadcastMode(boolean localEffect, boolean useDestroy, boolean swingCommand) {
			this.localEffect = localEffect;
			this.useDestroy = useDestroy;
			this.swingCommand = swingCommand;
		}
	}

    private static boolean shouldModifyClientTest = false;
	private static @Nullable ArrayList<ImmutablePair<Vec3, Vec3>> recordedParticles = null;
	@ApiStatus.Internal public static boolean shouldModifyClientTest() { return shouldModifyClientTest; }
	@ApiStatus.Internal public static @Nullable ArrayList<ImmutablePair<Vec3, Vec3>> getRecordedParticles() { return recordedParticles; }
    /** 总开关：关闭时本组的三个热键一律什么都不做 */
    private static boolean enabled() { return blockInteractionEnhancements.getBooleanValue(); }

    private static boolean replaceKeysEquals() { return Objects.equals(blockReplaceHotkey.getKeybind().getKeys(), setBlockReplaceHotkey.getKeybind().getKeys()); }
    private static void warnOperationFailed() { DataUtils.clientMessage(Component.translatable("lpctools.configs.tweaks.operationFailed"), true); }

    private static @Nullable String setBlockPrefix(InGameManager manager) {
		boolean silent = preferSilent.getBooleanValue();
        if(silent && GenericUtils.hasCommand(manager, "qsetblock", true)) return "qsetblock";
		else if(silent && GenericUtils.hasCommand(manager, "execute silent run setblock", true)) return "execute silent run setblock";
        else if(GenericUtils.hasCommand(manager, "setblock", true)) return "setblock";
        else return null;
    }

	private static String playersSelector(InGameManager manager, boolean includeSelf) {
		return includeSelf ? "@a" : String.format("@a[name=!\"%s\"]", manager.player.nameAndId().name());
	}

	private static void sendSoundCommands(InGameManager manager, String prefix, BlockPos pos, BlockState oldState, boolean includeSelf) {
		if(!includeSelf && manager.level.players().size() <= 1) return;
		if(!GenericUtils.hasCommand(manager, "playsound", true)) return;
		ResourceKey<BlockSoundSet> soundSetKey = oldState.getSounds().orElse(null);
		Registry<BlockSoundSet> soundSetRegistry = manager.getRegistry(Registries.BLOCK_SOUND_SET);
		if(soundSetKey == null || soundSetRegistry == null) return;
		Holder.Reference<BlockSoundSet> soundsRef = soundSetRegistry.get(soundSetKey).orElse(null);
		if(soundsRef == null) return;
		BlockSoundSet soundSet = soundsRef.value();
		Holder<SoundEvent> breakSound = soundSet.breakSound().orElse(null);
		if(breakSound == null) return;
		Identifier soundId = BuiltInRegistries.SOUND_EVENT.getKey(breakSound.value());
		String command = String.format("%splaysound %s block %s %f %f %f %f %f", prefix, soundId,
			playersSelector(manager, includeSelf), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
			(soundSet.volume() + 1.0f) / 2.0f, soundSet.pitch() * 0.8
		);
		manager.trySendCommand(command);
	}

	private static void sendParticlesCommands(InGameManager manager, String prefix, BlockPos pos, BlockState oldState, boolean includeSelf) {
		if(!includeSelf && manager.level.players().size() <= 1) return;
		if(!GenericUtils.hasCommand(manager, "particle", true)) return;
		recordedParticles = new ArrayList<>();
		try {
			manager.level.addDestroyBlockEffect(pos, oldState);
			for(var particle : recordedParticles) {
				StringBuilder command = new StringBuilder(prefix)
					.append("particle minecraft:block{block_state:{id:\"")
					.append(BuiltInRegistries.BLOCK.getKey(oldState.getBlock()))
					.append("\"");
				var properties = oldState.getProperties();
				if(!properties.isEmpty()) {
					command.append(",properties:{");
					boolean isFirst = true;
					for(var property : properties) {
						if(isFirst) isFirst = false;
						else command.append(",");
						appendProperty(command, property, oldState);
					}
					command.append("}");
				}
				Vec3 pPos = particle.left;
				Vec3 pSpeed = particle.right;
				command.append("}} ").append(pPos.x)
					.append(" ").append(pPos.y)
					.append(" ").append(pPos.z)
					.append(" ").append(pSpeed.x)
					.append(" ").append(pSpeed.y)
					.append(" ").append(pSpeed.z)
					.append(" 1 0 normal ")
					.append(playersSelector(manager, includeSelf));
				manager.trySendCommand(command.toString());
			}
		} finally {
			recordedParticles = null;
		}
	}

	private static boolean trySwing(InGameManager manager) {
		if(!GenericUtils.hasCommand(manager, "swing", true)) return false;
		manager.trySendCommand(getSilentPrefix(manager) + "swing");
		return true;
	}

	private static  <T extends Comparable<T>> void appendProperty(StringBuilder command, Property<T> property, BlockState state) {
		command.append(property.getName()).append(":\"").append(property.getName(state.getValue(property))).append("\"");
	}

    private static boolean normalReplacePair() {
        ((MinecraftAccessor) Minecraft.getInstance()).invokeStartAttack();
        ((MinecraftAccessor)Minecraft.getInstance()).invokeStartUseItem();
        return true;
    }

    private static boolean blockReplaceHotkeyCallback(KeyAction keyAction, IKeybind iKeybind) {
        if(!enabled()) return false;
        if(replaceKeysEquals()) return false;
        else return normalReplacePair();
    }

	private static String getSilentPrefix(InGameManager manager) {
		if(preferSilent.getBooleanValue() && GenericUtils.hasCommand(manager, "execute silent run", true))
			return "execute silent run ";
		else return  "";
	}

    private static boolean setBlockReplaceHotkeyCallback(KeyAction keyAction, IKeybind iKeybind){
        if(!enabled()) return false;
        InGameManager manager = InGameManager.get();
        var client = Minecraft.getInstance();
		if (manager != null && client.hitResult instanceof BlockHitResult hitResult) {
            String commandPrefix = setBlockPrefix(manager);
            if (commandPrefix != null) {
                var pos = hitResult.getBlockPos();
                try (var recorder = PacketRecorder.startInterceptedPackets()) {
					BlockState oldState = manager.getBlockState(pos);
					BroadcastMode mode = broadcastMode.get();
					if (mode.localEffect) ((MinecraftAccessor) Minecraft.getInstance()).invokeStartAttack();
					else manager.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_NONE, 0);
					shouldModifyClientTest = true;
					try {
						((MinecraftAccessor) Minecraft.getInstance()).invokeStartUseItem();
					} finally {
						shouldModifyClientTest = false;
					}
                    BlockState state = manager.getBlockState(pos);
                    BlockEntity blockEntity = manager.getBlockEntity(pos);
                    StringBuilder blockData = new StringBuilder(BlockStateParser.serialize(state));
                    if (blockEntity != null)
                        blockData.append(blockEntity.saveWithoutMetadata(manager.player.registryAccess()));
                    String command = String.format(Locale.ROOT, "%s %d %d %d %s%s", commandPrefix, pos.getX(), pos.getY(), pos.getZ(), blockData, mode.useDestroy ? " destroy" : "");
					recorder.clear();
					String prefix = getSilentPrefix(manager);
                    if(manager.trySendCommand(command)) {
						mode.afterCommand(manager, prefix, pos, oldState);
						if(mode.swingCommand) {
							if(!trySwing(manager) && !mode.localEffect)
								manager.swing(InteractionHand.MAIN_HAND);
						}
					}
                }
                return true;
            }
        }
        if(replaceKeysEquals()) return normalReplacePair();
        else {
            warnOperationFailed();
            return true;
        }
	}
    
    private static boolean quietBlockBreakHotkeyCallback(KeyAction keyAction, IKeybind iKeybind) {
        if(!enabled()) return false;
        var client = Minecraft.getInstance();
        InGameManager manager = InGameManager.get();
		if (manager != null && client.hitResult instanceof BlockHitResult hitResult) {
			String commandPrefix = setBlockPrefix(manager);
			if (commandPrefix != null) {
				BroadcastMode mode = broadcastMode.get();
				LinkedHashMap<BlockPos, BlockState> brokenStates = buildBrokenBlockPoses(hitResult.getBlockPos(), manager.level);
				for (var entry : brokenStates.reversed().entrySet()) {
					var pos = entry.getKey();
					var state = entry.getValue();
					boolean shouldCommand;
					// 一些特判，有空应该想办法把它改为自动的或可配置的，或许可以暂时设为TODO
					if (state.getBlock() instanceof PistonHeadBlock) shouldCommand = false;
					else if (state.getBlock() instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER)
						shouldCommand = false;
					else if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER)
						shouldCommand = false;
					else shouldCommand = true;
					if (shouldCommand) {
						String command = String.format(commandPrefix + " %d %d %d minecraft:air" + (mode.useDestroy ? " destroy" : ""), pos.getX(), pos.getY(), pos.getZ());
						if(manager.trySendCommand(command)) {
							String prefix = getSilentPrefix(manager);
							mode.afterCommand(manager, prefix, pos, state);
						}
					}
					BlockSoundSet blockSoundGroup = state.getSounds(manager.level);
					Optional<Holder<SoundEvent>> breakSound = blockSoundGroup.breakSound();
					if(mode.localEffect) {
						breakSound.ifPresent(soundEventHolder -> manager.playLocalSound(pos, soundEventHolder.value(), SoundSource.BLOCKS,
							(blockSoundGroup.volume() + 1.0F) / 2.0F, blockSoundGroup.pitch() * 0.8F, false));
						manager.addDestroyBlockEffect(pos, state);
					}
				}
				if(!mode.swingCommand || !trySwing(manager))
					manager.swing(InteractionHand.MAIN_HAND);
				return true;
			}
		}
        warnOperationFailed();
        return true;
	}
    
    private static void addBroken(Level world, BlockPos pos, LinkedHashSet<BlockPos> posesToUpdate, LinkedHashMap<BlockPos, BlockState> brokenStates) {
        if(brokenStates.containsKey(pos)) return;
        var oldState = world.getBlockState(pos);
        if(oldState.isAir()) return;
        brokenStates.put(pos.immutable(), oldState);
        world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        for(var direction : Direction.values()) posesToUpdate.add(pos.relative(direction).immutable());
        if(oldState.getBlock() instanceof DoorBlock && oldState.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) addBroken(world, pos.below(), posesToUpdate, brokenStates);
        else if(oldState.getBlock() instanceof DoublePlantBlock && oldState.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) addBroken(world, pos.below(), posesToUpdate, brokenStates);
        else if(oldState.getBlock() instanceof PistonHeadBlock) addBroken(world, pos.relative(oldState.getValue(PistonHeadBlock.FACING).getOpposite()), posesToUpdate, brokenStates);
    }
    
    private static LinkedHashMap<BlockPos, BlockState> buildBrokenBlockPoses(BlockPos startPos, Level world) {
        LinkedHashSet<BlockPos> posesToUpdate = new LinkedHashSet<>();
        LinkedHashMap<BlockPos, BlockState> brokenStates = new LinkedHashMap<>();
        addBroken(world, startPos, posesToUpdate, brokenStates);
        while (!posesToUpdate.isEmpty()) {
            BlockPos pos = posesToUpdate.removeFirst();
            var state = world.getBlockState(pos);
            if(!((AbstractBlockAccessor)state.getBlock()).invokeCanSurvive(state, world, pos))
                addBroken(world, pos, posesToUpdate, brokenStates);
        }
        return brokenStates;
    }
}
