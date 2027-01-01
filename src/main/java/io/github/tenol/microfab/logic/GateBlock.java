package io.github.tenol.microfab.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import javax.annotation.Nullable;

public final class GateBlock extends Block {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED=BlockStateProperties.POWERED;
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,8,16);
    private final GateKind kind;

    public GateBlock(Properties properties,GateKind kind){
        super(properties);this.kind=kind;
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(POWERED,false));
    }
    public GateKind kind(){return kind;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(FACING,POWERED);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return SHAPE;
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation){
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror mirror){
        return rotate(state,mirror.getRotation(state.getValue(FACING)));
    }
    private boolean input(Direction front,Direction side){
        if(side.getAxis().isVertical()||side==front)return false;
        if(side==front.getOpposite())return kind.inputs()!=2;
        return kind.inputs()>=2;
    }
    private boolean output(Level level,BlockPos pos,BlockState state){
        Direction front=state.getValue(FACING);
        int high=0;
        for(Direction side:Direction.Plane.HORIZONTAL)
            if(input(front,side)&&level.getSignal(pos.relative(side),side)>0)high++;
        return kind.evaluate(high);
    }
    private void schedule(Level level,BlockPos pos){
        if(level instanceof ServerLevel server&&!server.getBlockTicks().hasScheduledTick(pos,this))
            server.scheduleTick(pos,this,2);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState oldState,boolean moving){
        if(!oldState.is(this))schedule(level,pos);
        super.onPlace(state,level,pos,oldState,moving);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){
        if(!level.isClientSide&&output(level,pos,state)!=state.getValue(POWERED))schedule(level,pos);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        boolean powered=output(level,pos,state);
        if(powered!=state.getValue(POWERED)){
            level.setBlock(pos,state.setValue(POWERED,powered),Block.UPDATE_ALL);
            level.updateNeighborsAt(pos.relative(state.getValue(FACING)),this);
        }
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&state.getValue(POWERED)&&!level.isClientSide)
            level.updateNeighborsAt(pos.relative(state.getValue(FACING)),this);
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return state.getValue(POWERED)&&state.getValue(FACING)==direction.getOpposite()?15:0;
    }
    @Override protected int getDirectSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return getSignal(state,level,pos,direction);
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,@Nullable Direction direction){
        if(direction==null)return false;
        Direction side=direction.getOpposite(),front=state.getValue(FACING);
        return side==front||input(front,side);
    }
}
