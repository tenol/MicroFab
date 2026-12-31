package io.github.tenol.microfab.czochralski;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

public final class CrystalCoreBlock extends KineticBlock implements IBE<CrystalCoreEntity> {
    public CrystalCoreBlock(Properties properties) { super(properties); }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction side) {
        return side.getAxis().isHorizontal();
    }
    @Override public Class<CrystalCoreEntity> getBlockEntityClass() { return CrystalCoreEntity.class; }
    @Override public BlockEntityType<CrystalCoreEntity> getBlockEntityType() { return MicroFab.CRYSTAL_CORE_BE.get(); }
    @Override public PushReaction getPistonPushReaction(BlockState state) { return PushReaction.BLOCK; }
}
