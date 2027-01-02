package io.github.tenol.microfab.chip;

import com.mojang.serialization.MapCodec;
import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.sv.SvSource;
import io.github.tenol.microfab.wiring.WireNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.*;
import javax.annotation.Nullable;
import java.util.List;

public class ChipBlock extends BaseEntityBlock {
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,8,16);
    public ChipBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(GateBlock.FACING,Direction.NORTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ChipBlock::new);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ChipEntity(pos,state);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(GateBlock.FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        return c.getItemInHand().has(MicroFab.SV_SOURCE.get())?defaultBlockState().setValue(GateBlock.FACING,c.getHorizontalDirection()):null;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return SHAPE;}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(GateBlock.FACING,r.rotate(s.getValue(GateBlock.FACING)));}
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,@Nullable LivingEntity placer,ItemStack stack){
        if(level.getBlockEntity(pos) instanceof ChipEntity e){
            SvSource source=stack.get(MicroFab.SV_SOURCE.get());
            if(source!=null)e.install(source.code(),stack.getHoverName().getString());
        }
        super.setPlacedBy(level,pos,state,placer,stack);
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder params){
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ChipEntity e?List.of(e.stack()):List.of();
    }
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult hit,LevelReader l,BlockPos pos,Player p){
        return l.getBlockEntity(pos) instanceof ChipEntity e?e.stack():new ItemStack(MicroFab.CHIP_ITEM.get());
    }
    @Override protected boolean isSignalSource(BlockState s){return true;}
    @Override protected int getSignal(BlockState s,BlockGetter l,BlockPos pos,Direction direction){
        return l.getBlockEntity(pos) instanceof ChipEntity e?e.output(direction.getOpposite(),0):0;
    }
    @Override protected int getDirectSignal(BlockState s,BlockGetter l,BlockPos p,Direction d){return getSignal(s,l,p,d);}
    @Override public boolean canConnectRedstone(BlockState s,BlockGetter l,BlockPos p,@Nullable Direction d){
        return d!=null&&l.getBlockEntity(p) instanceof ChipEntity e&&e.hasPin(d.getOpposite(),0);
    }
    @Override protected void onRemove(BlockState s,Level level,BlockPos p,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&level instanceof ServerLevel server){
            ChipNetwork.remove(server,p);
            WireNetwork.markAround(server,p);
            for(Direction d:Direction.Plane.HORIZONTAL)server.updateNeighborsAt(p.relative(d),this);
        }
        super.onRemove(s,level,p,replacement,moving);
    }
}
