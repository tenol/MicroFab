package io.github.tenol.microfab.sv;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class GeneratorBlock extends Block {
    public GeneratorBlock(Properties p){super(p);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        return SvCompiler.platformBelow(ctx.getLevel(),ctx.getClickedPos())==null?null:defaultBlockState();
    }
    @Override protected void onPlace(BlockState s,Level level,BlockPos pos,BlockState old,boolean moving){
        if(!old.is(this)&&level instanceof ServerLevel server&&SvCompiler.platformBelow(server,pos)==null){
            server.removeBlock(pos,false);return;
        }
        super.onPlace(s,level,pos,old,moving);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level instanceof ServerLevel server)player.openMenu(new SimpleMenuProvider(
                (id,inv,p)->new GeneratorMenu(id,inv,server,pos),Component.translatable("gui.microfab.sv.title")));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
