package io.github.tenol.microfab.logic;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** All gates sample the same settled signals and publish their results one game tick later. */
public final class GateNetwork {
    private static final Map<ServerLevel,Set<BlockPos>> DIRTY=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<BlockPos,Transition>> PENDING=new WeakHashMap<>();
    private record Transition(GateBlock gate,Direction facing,boolean powered){}
    private GateNetwork(){}
    public static void mark(ServerLevel level,BlockPos pos){
        DIRTY.computeIfAbsent(level,l->new LinkedHashSet<>()).add(pos.immutable());
    }
    public static void cancel(ServerLevel level,BlockPos pos){
        Set<BlockPos> dirty=DIRTY.get(level);if(dirty!=null)dirty.remove(pos);
        Map<BlockPos,Transition> pending=PENDING.get(level);if(pending!=null)pending.remove(pos);
    }
    /** Publish the values sampled on the previous tick, before settling the wire networks. */
    public static void apply(ServerLevel level){
        Map<BlockPos,Transition> due=PENDING.remove(level);
        if(due==null)return;
        for(var entry:due.entrySet()){
            BlockPos pos=entry.getKey();Transition next=entry.getValue();
            if(!level.hasChunkAt(pos))continue;
            BlockState state=level.getBlockState(pos);
            if(!state.is(next.gate)||state.getValue(GateBlock.FACING)!=next.facing)continue;
            if(state.getValue(GateBlock.POWERED)!=next.powered){
                level.setBlock(pos,state.setValue(GateBlock.POWERED,next.powered),Block.UPDATE_ALL);
                level.updateNeighborsAt(pos.relative(next.facing),next.gate);
            }
        }
    }
    /** After wire/bus propagation, take a snapshot of every changed gate's inputs. */
    public static void sample(ServerLevel level){
        Set<BlockPos> dirty=DIRTY.remove(level);
        if(dirty==null||dirty.isEmpty())return;
        Map<BlockPos,Transition> next=new LinkedHashMap<>();
        for(BlockPos pos:dirty){
            if(!level.hasChunkAt(pos))continue;
            BlockState state=level.getBlockState(pos);
            if(!(state.getBlock() instanceof GateBlock gate))continue;
            boolean powered=gate.output(level,pos,state);
            if(powered!=state.getValue(GateBlock.POWERED)){
                next.put(pos,new Transition(gate,state.getValue(GateBlock.FACING),powered));
                // Persistent wake-up for pending gates if a chunk/server is saved.
                if(!level.getBlockTicks().hasScheduledTick(pos,gate))level.scheduleTick(pos,gate,1);
            }
        }
        if(!next.isEmpty())PENDING.put(level,next);
    }
}
