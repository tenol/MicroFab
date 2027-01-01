package io.github.tenol.microfab.wiring;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class WireItem extends Item {
    private final DyeColor color;
    private final boolean bus;
    public WireItem(Properties props,DyeColor color,boolean bus) { super(props);this.color=color;this.bus=bus; }
    @Override public InteractionResult useOn(UseOnContext ctx) {
        Level level=ctx.getLevel();
        BlockPos clicked=ctx.getClickedPos(); Direction face=ctx.getClickedFace();
        BlockPos target=clicked.relative(face);
        int slot=face.getOpposite().get3DDataValue();
        if(ctx.getPlayer()!=null && !ctx.getPlayer().mayUseItemAt(target,face,ctx.getItemInHand())) return InteractionResult.FAIL;
        if(!level.getWorldBorder().isWithinBounds(target)||level.isOutsideBuildHeight(target)) return InteractionResult.FAIL;
        if(!WiringEntity.supported(level,target,slot)) return InteractionResult.FAIL;
        boolean existing=level.getBlockEntity(target) instanceof WiringEntity;
        if(existing && ((WiringEntity)level.getBlockEntity(target)).part(slot)!=null) return InteractionResult.FAIL;
        if(!existing && !level.getBlockState(target).canBeReplaced()) return InteractionResult.FAIL;
        if(level.isClientSide) return InteractionResult.SUCCESS;
        if(!existing && !level.setBlockAndUpdate(target,WireRegistry.BLOCK.get().defaultBlockState())) return InteractionResult.FAIL;
        if(!(level.getBlockEntity(target) instanceof WiringEntity entity) || !entity.add(slot,color,bus)) return InteractionResult.FAIL;
        level.playSound(null,target,net.minecraft.sounds.SoundEvents.COPPER_PLACE,SoundSource.BLOCKS,.7f,1.3f);
        if(ctx.getPlayer()==null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
