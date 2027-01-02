package io.github.tenol.microfab.port;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.wiring.WireNetwork;
import io.github.tenol.microfab.wiring.WirePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import javax.annotation.Nullable;
import java.util.*;

public final class IoBlock extends Block {
    public static final BooleanProperty OUTPUT=BooleanProperty.create("output");
    public static final IntegerProperty CHANNEL=IntegerProperty.create("channel",0,17);
    public static final int FULL_BUS=17;
    public static final IntegerProperty POWER=BlockStateProperties.POWER;
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,16,16);
    public IoBlock(Properties properties){
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GateBlock.FACING,Direction.NORTH)
                .setValue(OUTPUT,false).setValue(CHANNEL,0).setValue(POWER,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(GateBlock.FACING,OUTPUT,CHANNEL,POWER);
    }
    public static Direction input(BlockState s){return s.getValue(OUTPUT)?s.getValue(GateBlock.FACING).getOpposite():s.getValue(GateBlock.FACING);}
    public static Direction output(BlockState s){return input(s).getOpposite();}
    public static Direction inside(BlockState s){return s.getValue(GateBlock.FACING).getOpposite();}
    public static boolean fullBus(BlockState s){return s.getValue(CHANNEL)==FULL_BUS;}
    public static int channel(BlockState s,Direction face){return face==s.getValue(GateBlock.FACING)||fullBus(s)?s.getValue(CHANNEL):0;}
    public static boolean scalar(BlockState s,Direction face){return !fullBus(s)&&channel(s,face)==0;}
    /** Scalar wiring is allowed only at the inward terminal. A bus is allowed on the external bus face. */
    public static boolean accepts(BlockState s,Direction face,WirePart wire,int channel){
        if(fullBus(s))return face.getAxis()==s.getValue(GateBlock.FACING).getAxis()&&wire.bus()&&wire.supports(channel);
        if(face==inside(s))return !wire.bus()&&wire.supports(channel);
        if(face!=s.getValue(GateBlock.FACING))return false;
        int pin=s.getValue(CHANNEL);
        return pin>0&&wire.bus()&&channel==pin-1;
    }
    private static BlockPos platformBelow(Level level,BlockPos pos){
        BlockPos.MutableBlockPos scan=new BlockPos.MutableBlockPos();
        for(int y=pos.getY()-1;y>=level.getMinBuildHeight();y--)
            if(level.getBlockState(scan.set(pos.getX(),y,pos.getZ())).is(MicroFab.PLATFORM.get()))return scan.immutable();
        return null;
    }
    /** 0 empty, 1 single, 2 channel ports, 4 whole bus; -1 no platform. Ignore the edited port. */
    public static int sideKind(ServerLevel level,BlockPos pos,Direction face){
        BlockPos base=platformBelow(level,pos);
        if(base==null)return -1;
        Set<BlockPos> visited=new HashSet<>();ArrayDeque<BlockPos> todo=new ArrayDeque<>();
        visited.add(base);todo.add(base);int kind=0;
        Map<Long,List<Integer>> sections=new HashMap<>();
        while(!todo.isEmpty()){
            BlockPos p=todo.removeFirst();
            var chunk=level.getChunkAt(p);
            List<Integer> candidates=sections.computeIfAbsent(chunk.getPos().toLong(),key->{
                List<Integer> found=new ArrayList<>();
                for(int i=0;i<chunk.getSectionsCount();i++)
                    if(chunk.getSection(i).maybeHas(s->s.getBlock() instanceof IoBlock))found.add(i);
                return found;
            });
            for(int section:candidates){
                int y0=level.getSectionYFromSectionIndex(section)*16;
                for(int y=Math.max(p.getY()+1,y0);y<y0+16;y++){
                    if(pos.getX()==p.getX()&&pos.getZ()==p.getZ()&&pos.getY()==y)continue;
                    BlockState state=chunk.getSection(section).getBlockState(p.getX()&15,y&15,p.getZ()&15);
                    if(state.getBlock() instanceof IoBlock&&state.getValue(GateBlock.FACING)==face)
                        kind|=state.getValue(CHANNEL)==0?1:fullBus(state)?4:2;
                    if((kind&4)!=0||(kind&1)!=0&&(kind&2)!=0)return kind;
                }
            }
            for(Direction d:Direction.Plane.HORIZONTAL){
                BlockPos n=p.relative(d);
                if(visited.add(n)&&level.hasChunkAt(n)&&level.getBlockState(n).is(MicroFab.PLATFORM.get()))todo.add(n);
            }
        }
        return kind;
    }
    public BlockState placementState(ServerLevel level,BlockPos pos,Direction facing){
        int kind=sideKind(level,pos,facing);
        if(kind<0||(kind&5)!=0)return null;
        return defaultBlockState().setValue(GateBlock.FACING,facing).setValue(CHANNEL,kind==2?1:0);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        Direction facing=context.getHorizontalDirection();
        return context.getLevel() instanceof ServerLevel server?placementState(server,context.getClickedPos(),facing):
                defaultBlockState().setValue(GateBlock.FACING,facing);
    }
    public boolean configure(ServerLevel level,BlockPos pos,int channel,boolean output){
        BlockState s=level.getBlockState(pos);
        if(!s.is(this)||channel<0||channel>FULL_BUS)return false;
        int kind=sideKind(level,pos,s.getValue(GateBlock.FACING));
        if(kind<0||((channel==0||channel==FULL_BUS)?kind!=0:(kind&5)!=0))return false;
        BlockState next=s.setValue(CHANNEL,channel).setValue(OUTPUT,channel!=FULL_BUS&&output).setValue(POWER,0);
        if(next!=s){
            level.setBlock(pos,next,Block.UPDATE_ALL);
            WireNetwork.markAround(level,pos);
            for(Direction d:Direction.values())level.updateNeighborsAt(pos.relative(d),this);
        }
        return true;
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx){return SHAPE;}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(GateBlock.FACING,rotation.rotate(state.getValue(GateBlock.FACING)));}
    @Override protected BlockState mirror(BlockState state,Mirror mirror){return rotate(state,mirror.getRotation(state.getValue(GateBlock.FACING)));}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){
        if(!old.is(this)&&level instanceof ServerLevel server){
            int kind=sideKind(server,pos,state.getValue(GateBlock.FACING));
            if(kind<0||((state.getValue(CHANNEL)==0||fullBus(state))?kind!=0:(kind&5)!=0)){
                server.removeBlock(pos,false);return;
            }
            WireNetwork.markAround(server,pos);
        }
        super.onPlace(state,level,pos,old,moving);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&level instanceof ServerLevel server)WireNetwork.markAround(server,pos);
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override protected void neighborChanged(BlockState s,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){
        if(level instanceof ServerLevel server)WireNetwork.markAround(server,pos);
    }
    @Override protected boolean isSignalSource(BlockState s){return true;}
    @Override protected int getSignal(BlockState s,BlockGetter level,BlockPos pos,Direction dir){
        Direction face=dir.getOpposite();
        return !fullBus(s)&&face==output(s)&&scalar(s,face)&&!WireNetwork.readingInputs()?s.getValue(POWER):0;
    }
    @Override protected int getDirectSignal(BlockState s,BlockGetter level,BlockPos pos,Direction dir){return getSignal(s,level,pos,dir);}
    @Override public boolean canConnectRedstone(BlockState s,BlockGetter level,BlockPos pos,@Nullable Direction dir){
        return dir!=null&&dir.getAxis()==s.getValue(GateBlock.FACING).getAxis()&&scalar(s,dir.getOpposite());
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level instanceof ServerLevel server)player.openMenu(new SimpleMenuProvider(
                (id,inv,p)->new IoMenu(id,inv,server,pos),Component.translatable("gui.microfab.io")));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
