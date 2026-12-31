package lpctools.generic;

import com.mojang.brigadier.tree.CommandNode;
import lpctools.util.AlgorithmUtils;
import lpctools.util.data.minecraft.MutableAABB;
import lpctools.util.inGame.InGameManager;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;

import static lpctools.generic.GenericConfigs.*;

public class GenericUtils {
    public static class MobSpawnTest {
        private final MutableAABB entityAABB = new MutableAABB();
        private final MutableAABB blockAABBPartCache = new MutableAABB();
        private boolean booleanCache;
        private MobSpawnTest() {}
        public boolean mayMobSpawnAt(@NotNull BlockGetter world, @Nullable LevelLightEngine light, BlockPos pos){
            BlockState block = world.getBlockState(pos);
            // if(!block.getCollisionShape(world, pos).isEmpty()) return false;
            if(block.isSignalSource()) return false;
            if(block.getBlock() instanceof BaseRailBlock) return false;
            if(light != null && light.getRawBrightness(pos, 15) > spawnLightLevelLimit.getAsInt()) return false;
            Vec3 hitBoxSize = hitBoxRequirement.getPos();
            booleanCache = false;
            entityAABB.set(-hitBoxSize.x * 0.5, 0, -hitBoxSize.z * 0.5, hitBoxSize.x * 0.5, hitBoxSize.y, hitBoxSize.z * 0.5)
                .moveAndSet(0.5, 0.0, 0.5).moveAndSet(pos);
            for(BlockPos pos1 : AlgorithmUtils.iterateInBoxTouched(entityAABB)) {
                VoxelShape collisionShape = world.getBlockState(pos1).getCollisionShape(world, pos1);
                if(collisionShape.isEmpty()) continue;
                else collisionShape.move(pos1).forAllBoxes((x1, y1, z1, x2, y2, z2)->{
                    blockAABBPartCache.set(x1, y1, z1, x2, y2, z2);
                    if(entityAABB.intersects(blockAABBPartCache)) booleanCache = true;
                });
                if(booleanCache) return false;
            }
            int fluidLevel = block.getFluidState().getAmount();
            if(fluidLevel != 0){
                if(liquidPlacesAsCanSpawn.getAsBoolean()) return fluidLevel >= 8;
                else return false;
            }
            return mayMobSpawnOn(world.getBlockState(pos.below()));
        }
    }
    public static MobSpawnTest createSpawnTest() { return new MobSpawnTest(); }
    //检测是不是可生成方块
    public static boolean mayMobSpawnOn(BlockState steppedBlock){
        if(extraNoSpawnBlocks.contains(steppedBlock.getBlock())) return false;
        if(extraSpawnBlocks.contains(steppedBlock.getBlock())) return true;
        if(!steppedBlock.canOcclude()) return false;
        if(steppedBlock.isSolidRender()) return true;
        return steppedBlock.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, SupportType.FULL);
    }

    public static boolean hasCommand(InGameManager manager, String[] commandWords, boolean needCreative) {
        if(needCreative && !manager.player.isCreative()) return false;
        return switch (hasCommandMethod.get()) {
            case COMMAND_TREE -> hasCommandByTree(manager, commandWords);
            case PERMISSION -> manager.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        };
    }

    public static boolean hasCommand(InGameManager manager, String commandWords, boolean needCreative) {
        return hasCommand(manager, commandWords.split(" "), needCreative);
    }

    public static boolean hasCommandByTree(InGameManager manager, String[] commandWords) {
        CommandNode<?> node = manager.getCommands().getRoot();
        for(var name : commandWords) {
            node = node.getChild(name);
            if(node == null) return false;
            while (node.getRedirect() instanceof CommandNode<?> redirected)
                node = redirected;
        }
        return true;
    }
}
