package io.github.tenol.microfab.chip;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.*;

public final class ChipNetwork {
    private static final Map<ServerLevel,Set<BlockPos>> LOADED=new WeakHashMap<>();
    private ChipNetwork(){}
    static void add(ServerLevel l,BlockPos p){LOADED.computeIfAbsent(l,k->new HashSet<>()).add(p.immutable());}
    static void remove(ServerLevel l,BlockPos p){Set<BlockPos> s=LOADED.get(l);if(s!=null)s.remove(p);}
    public static void apply(ServerLevel l){for(BlockPos p:List.copyOf(LOADED.getOrDefault(l,Set.of())))if(l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof ChipEntity e)e.publish();}
    public static void sample(ServerLevel l){for(BlockPos p:List.copyOf(LOADED.getOrDefault(l,Set.of())))if(l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof ChipEntity e)e.sample(l);}
}
