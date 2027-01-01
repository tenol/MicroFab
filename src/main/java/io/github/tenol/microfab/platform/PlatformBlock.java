package io.github.tenol.microfab.platform;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/** Foundation of a future circuit-export region. Only one foundation per vertical column. */
public final class PlatformBlock extends Block {
    public static final BooleanProperty NORTH=BooleanProperty.create("north");
    public static final BooleanProperty EAST=BooleanProperty.create("east");
    public static final BooleanProperty SOUTH=BooleanProperty.create("south");
    public static final BooleanProperty WEST=BooleanProperty.create("west");
    public static final BooleanProperty NE=BooleanProperty.create("ne");
    public static final BooleanProperty SE=BooleanProperty.create("se");
    public static final BooleanProperty SW=BooleanProperty.create("sw");
    public static final BooleanProperty NW=BooleanProperty.create("nw");
    public static final TicketController TICKETS=new TicketController(ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID,"platform"));
    public PlatformBlock(Properties properties){
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH,true).setValue(EAST,true)
                .setValue(SOUTH,true).setValue(WEST,true).setValue(NE,true).setValue(SE,true)
                .setValue(SW,true).setValue(NW,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(NORTH,EAST,SOUTH,WEST,NE,SE,SW,NW);
    }
    private boolean hasPlatform(LevelReader level,BlockPos pos){
        return level.getBlockState(pos).is(this);
    }
    public boolean columnFree(LevelReader level,BlockPos pos){
        BlockPos.MutableBlockPos scan=new BlockPos.MutableBlockPos();
        for(int y=level.getMinBuildHeight();y<level.getMaxBuildHeight();y++)
            if(y!=pos.getY()&&hasPlatform(level,scan.set(pos.getX(),y,pos.getZ())))return false;
        return true;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        BlockPos pos=context.getClickedPos();
        return columnFree(context.getLevel(),pos)?outline(context.getLevel(),pos,defaultBlockState()):null;
    }
    private BlockState outline(LevelReader level,BlockPos pos,BlockState state){
        boolean n=!hasPlatform(level,pos.north()),e=!hasPlatform(level,pos.east());
        boolean s=!hasPlatform(level,pos.south()),w=!hasPlatform(level,pos.west());
        return state.setValue(NORTH,n).setValue(EAST,e).setValue(SOUTH,s).setValue(WEST,w)
                .setValue(NE,n||e||!hasPlatform(level,pos.north().east()))
                .setValue(SE,s||e||!hasPlatform(level,pos.south().east()))
                .setValue(SW,s||w||!hasPlatform(level,pos.south().west()))
                .setValue(NW,n||w||!hasPlatform(level,pos.north().west()));
    }
    private void refresh(ServerLevel level,BlockPos pos){
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            BlockPos neighbor=pos.offset(x,0,z);
            if(!level.hasChunkAt(neighbor))continue;
            BlockState state=level.getBlockState(neighbor);
            if(state.is(this)){
                BlockState next=outline(level,neighbor,state);
                if(next!=state)level.setBlock(neighbor,next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }
    public static BlockPos ticketOwner(ServerLevel level,ChunkPos chunk){
        return new BlockPos(chunk.getMinBlockX(),level.getMinBuildHeight(),chunk.getMinBlockZ());
    }
    private void force(ServerLevel level,ChunkPos chunk,boolean add){
        TICKETS.forceChunk(level,ticketOwner(level,chunk),chunk.x,chunk.z,add,true);
    }
    private boolean containsPlatform(LevelChunk chunk){
        for(var section:chunk.getSections()){
            if(!section.maybeHas(state->state.is(this)))continue;
            for(int y=0;y<16;y++)for(int x=0;x<16;x++)for(int z=0;z<16;z++)
                if(section.getBlockState(x,y,z).is(this))return true;
        }
        return false;
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState oldState,boolean moving){
        super.onPlace(state,level,pos,oldState,moving);
        if(!oldState.is(this)&&level instanceof ServerLevel server){
            // Also enforce the invariant for commands and structure placement.
            if(!columnFree(server,pos)){server.removeBlock(pos,false);return;}
            force(server,new ChunkPos(pos),true);
            refresh(server,pos);
        }
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)&&level instanceof ServerLevel server){
            // The column no longer belongs to a platform, even if the generator is far above.
            BlockPos.MutableBlockPos scan=new BlockPos.MutableBlockPos();
            for(int y=pos.getY()+1;y<server.getMaxBuildHeight();y++){
                scan.set(pos.getX(),y,pos.getZ());
                if(server.getBlockState(scan).is(MicroFab.SV_GENERATOR.get())
                        &&io.github.tenol.microfab.sv.SvCompiler.platformBelow(server,scan)==null)server.destroyBlock(scan.immutable(),true);
            }
            refresh(server,pos);
            if(!containsPlatform(server.getChunkAt(pos)))force(server,new ChunkPos(pos),false);
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
}
