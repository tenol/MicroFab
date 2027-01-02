package io.github.tenol.microfab.chip;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.sv.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class FabricatorBlock extends Block {
    public FabricatorBlock(Properties p){super(p);}
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(!stack.is(MicroFab.SV_SHEET.get()))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(level.isClientSide)return ItemInteractionResult.SUCCESS;
        SvSource source=stack.get(MicroFab.SV_SOURCE.get());
        ItemStack wafer=ItemStack.EMPTY;
        for(int i=0;i<player.getInventory().getContainerSize();i++){
            ItemStack item=player.getInventory().getItem(i);
            if(item.is(MicroFab.SILICON_WAFER.get())){wafer=item;break;}
        }
        if(wafer.isEmpty()){player.displayClientMessage(Component.translatable("gui.microfab.chip.wafer"),true);return ItemInteractionResult.CONSUME;}
        try{
            if(source==null)throw new IllegalArgumentException();
            SvChipProgram.compile(source.code());
        }catch(RuntimeException ex){player.displayClientMessage(Component.translatable("gui.microfab.chip.unsupported"),false);return ItemInteractionResult.CONSUME;}
        ItemStack result=new ItemStack(MicroFab.CHIP_ITEM.get());result.set(MicroFab.SV_SOURCE.get(),source);
        result.set(DataComponents.CUSTOM_NAME,stack.getHoverName().copy());
        if(player.getInventory().add(result)){
            wafer.shrink(1);player.displayClientMessage(Component.translatable("gui.microfab.chip.created"),true);
        }else player.displayClientMessage(Component.translatable("gui.microfab.sv.inventory_full"),true);
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!level.isClientSide)player.displayClientMessage(Component.translatable("gui.microfab.chip.instructions"),true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
