package io.github.tenol.microfab.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import javax.annotation.Nullable;

/** Two-block DFF-RS: the left half is the controller; right exposes the complement. */
public final class RsDffBlock extends DffBlock {
    public static final BooleanProperty RIGHT=BooleanProperty.create("right");

    public RsDffBlock(Properties properties){
        super(properties,Kind.RS);
        registerDefaultState(defaultBlockState().setValue(RIGHT,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        super.createBlockStateDefinition(builder);builder.add(RIGHT);
    }
    private BlockPos partner(BlockPos pos,BlockState state){
        Direction front=state.getValue(GateBlock.FACING);
        return pos.relative(state.getValue(RIGHT)?front.getCounterClockWise():front.getClockWise());
    }
    private boolean matches(BlockState a,BlockState b){
        return b.is(this)&&a.getValue(GateBlock.FACING)==b.getValue(GateBlock.FACING)
                &&a.getValue(RIGHT)!=b.getValue(RIGHT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        BlockState left=super.getStateForPlacement(ctx);
        BlockPos right=partner(ctx.getClickedPos(),left);
        return ctx.getLevel().getWorldBorder().isWithinBounds(right)
                &&ctx.getLevel().getBlockState(right).canBeReplaced(ctx)?left:null;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,@Nullable LivingEntity placer,ItemStack stack){
        if(!level.isClientSide){
            BlockPos right=partner(pos,state);
            level.setBlock(right,state.setValue(RIGHT,true),Block.UPDATE_ALL);
            changed(level,pos);
        }
        super.setPlacedBy(level,pos,state,placer,stack);
    }
    @Override protected void changed(Level level,BlockPos pos){
        if(level instanceof ServerLevel server){
            BlockState state=level.getBlockState(pos);
            if(state.is(this))GateNetwork.mark(server,state.getValue(RIGHT)?partner(pos,state):pos);
        }
    }
    @Override protected int forced(Level level,BlockPos pos,Direction front){
        BlockPos right=pos.relative(front.getClockWise());
        if(high(level,right,front.getOpposite()))return 1;
        return high(level,right,front.getClockWise())?2:0;
    }
    @Override void sample(ServerLevel level,BlockPos pos,BlockState state){
        if(!state.getValue(RIGHT)&&matches(state,level.getBlockState(partner(pos,state))))super.sample(level,pos,state);
    }
    @Override void publish(ServerLevel level,BlockPos pos,BlockState state,boolean powered){
        if(state.getValue(RIGHT))return;
        BlockPos right=partner(pos,state);
        BlockState other=level.getBlockState(right);
        if(!matches(state,other))return;
        super.publish(level,pos,state,powered);
        if(other.getValue(GateBlock.POWERED)!=powered){
            level.setBlock(right,other.setValue(GateBlock.POWERED,powered),Block.UPDATE_ALL);
            level.updateNeighborsAt(right.relative(state.getValue(GateBlock.FACING)),this);
        }
    }
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction dir){
        return state.getValue(GateBlock.FACING)==dir.getOpposite()
                &&(state.getValue(GateBlock.POWERED)^state.getValue(RIGHT))?15:0;
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,@Nullable Direction direction){
        if(direction==null)return false;
        Direction side=direction.getOpposite(),front=state.getValue(GateBlock.FACING);
        return side==front||side==front.getOpposite()||side==(state.getValue(RIGHT)?front.getClockWise():front.getCounterClockWise());
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&level instanceof ServerLevel server){
            BlockPos other=partner(pos,state);
            if(matches(state,level.getBlockState(other)))level.removeBlock(other,false);
            GateNetwork.cancel(server,state.getValue(RIGHT)?other:pos);
            level.updateNeighborsAt(pos.relative(state.getValue(GateBlock.FACING)),this);
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override protected BlockState mirror(BlockState state,Mirror mirror){
        BlockState mirrored=super.mirror(state,mirror);
        return mirror==Mirror.NONE?mirrored:mirrored.setValue(RIGHT,!state.getValue(RIGHT));
    }
}
