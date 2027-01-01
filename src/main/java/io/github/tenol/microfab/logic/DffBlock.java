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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import javax.annotation.Nullable;

/** Positive-edge D flip-flop. Captured state and previous clock survive saves. */
public class DffBlock extends Block {
    public static final BooleanProperty CLOCK=BooleanProperty.create("clock");
    public static final IntegerProperty CAPTURED=IntegerProperty.create("captured",0,2);
    enum Kind { D, T, R, RS }
    private final Kind kind;
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,8,16);
    public DffBlock(Properties properties){
        this(properties,Kind.D);
    }
    DffBlock(Properties properties,Kind kind){
        super(properties);
        this.kind=kind;
        registerDefaultState(stateDefinition.any().setValue(GateBlock.FACING,Direction.NORTH)
                .setValue(GateBlock.POWERED,false).setValue(CLOCK,false).setValue(CAPTURED,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(GateBlock.FACING,GateBlock.POWERED,CLOCK,CAPTURED);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        return defaultBlockState().setValue(GateBlock.FACING,context.getHorizontalDirection());
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return SHAPE;}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){
        return state.setValue(GateBlock.FACING,rotation.rotate(state.getValue(GateBlock.FACING)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror mirror){
        return rotate(state,mirror.getRotation(state.getValue(GateBlock.FACING)));
    }
    protected void changed(Level level,BlockPos pos){
        if(level instanceof ServerLevel server)GateNetwork.mark(server,pos);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState oldState,boolean moving){
        if(!oldState.is(this))changed(level,pos);
        super.onPlace(state,level,pos,oldState,moving);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){
        changed(level,pos);
    }
    protected boolean high(Level level,BlockPos pos,Direction side){
        return level.getSignal(pos.relative(side),side)>0;
    }
    protected int forced(Level level,BlockPos pos,Direction front){
        return kind==Kind.R&&high(level,pos,front.getClockWise())?1:0;
    }
    void sample(ServerLevel level,BlockPos pos,BlockState state){
        Direction front=state.getValue(GateBlock.FACING);
        boolean clock=high(level,pos,front.getCounterClockWise());
        BlockState next=state.setValue(CLOCK,clock);
        int captured=forced(level,pos,front);
        if(captured==0&&clock&&!state.getValue(CLOCK)){
            boolean data=high(level,pos,front.getOpposite());
            if(kind==Kind.T)data=state.getValue(GateBlock.POWERED)^data;
            captured=data?2:1;
        }
        // Async controls override a clock edge. Release alone does not capture D.
        if(captured!=0&&(captured==2)!=state.getValue(GateBlock.POWERED)){
            next=next.setValue(CAPTURED,captured);
            if(!level.getBlockTicks().hasScheduledTick(pos,this))level.scheduleTick(pos,this,1);
        }
        if(next!=state)level.setBlock(pos,next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
    }
    void publish(ServerLevel level,BlockPos pos,BlockState state,boolean powered){
        boolean changed=state.getValue(GateBlock.POWERED)!=powered;
        BlockState next=state.setValue(GateBlock.POWERED,powered).setValue(CAPTURED,0);
        if(next!=state)level.setBlock(pos,next,changed?Block.UPDATE_ALL:Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        if(changed)level.updateNeighborsAt(pos.relative(state.getValue(GateBlock.FACING)),this);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        if(state.getValue(CAPTURED)!=0)GateNetwork.publishCaptured(level,pos,this,state);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&level instanceof ServerLevel server){
            GateNetwork.cancel(server,pos);
            if(state.getValue(GateBlock.POWERED))level.updateNeighborsAt(pos.relative(state.getValue(GateBlock.FACING)),this);
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return state.getValue(GateBlock.POWERED)&&state.getValue(GateBlock.FACING)==direction.getOpposite()?15:0;
    }
    @Override protected int getDirectSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return getSignal(state,level,pos,direction);
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,@Nullable Direction direction){
        if(direction==null)return false;
        Direction side=direction.getOpposite(),front=state.getValue(GateBlock.FACING);
        return side==front||side==front.getOpposite()||side==front.getCounterClockWise()||kind==Kind.R&&side==front.getClockWise();
    }
}
