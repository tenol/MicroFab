package io.github.tenol.microfab.czochralski;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class CrystalPanelBlock extends Block {
    public CrystalPanelBlock(Properties properties) { super(properties); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (level.getBlockEntity(pos.relative(side)) instanceof CrystalCoreEntity core && core.isPanel(pos)) {
                    player.openMenu(new SimpleMenuProvider((id, inv, p) -> new CrystalMenu(id, inv, core, pos),
                            Component.translatable("gui.microfab.czochralski")));
                    return InteractionResult.CONSUME;
                }
            }
            player.displayClientMessage(Component.translatable("gui.microfab.czochralski.incomplete"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
