package io.github.tenol.microfab.wiring;

import io.github.tenol.microfab.logic.GateNetwork;
import io.github.tenol.microfab.chip.ChipEntity;
import io.github.tenol.microfab.chip.ChipNetwork;
import io.github.tenol.microfab.port.IoBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.*;

/** Batched, iterative connected-component solver. Each connected wire network carries the maximum external input. */
public final class WireNetwork {
    private static final Map<ServerLevel,Set<BlockPos>> DIRTY=new WeakHashMap<>();
    private static final ThreadLocal<Boolean> READING=ThreadLocal.withInitial(()->false);
    private WireNetwork(){}
    public static boolean readingInputs(){return READING.get();}
    public static void mark(ServerLevel level,BlockPos pos){DIRTY.computeIfAbsent(level,l->new LinkedHashSet<>()).add(pos.immutable());}
    public static void markAround(ServerLevel level,BlockPos pos){
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)mark(level,pos.offset(x,y,z));
    }
    public static void tick(LevelTickEvent.Post event){
        if(event.getLevel() instanceof ServerLevel level){
            GateNetwork.apply(level);
            ChipNetwork.apply(level);
            flush(level); // wires and every bus channel settle together, with no per-segment delay
            GateNetwork.sample(level);
            ChipNetwork.sample(level);
        }
    }
    public static void flush(ServerLevel level){
        Set<BlockPos> dirty=DIRTY.remove(level);
        if(dirty==null||dirty.isEmpty())return;
        new Solver(level).solve(dirty);
    }
    private record Part(BlockPos pos,int slot,int channel){
        Part(BlockPos pos,int slot){this(pos,slot,-1);}
        Part channel(int c){return new Part(pos,slot,c);}
        Part physical(){return channel(-1);}
    }
    private record Link(Part target,Direction direction){}
    private record Dust(BlockPos pos,int distance){}
    private record OutputEdge(Component target,int loss){}
    private record Work(Component component,int power){}
    private static final class Scan {
        int direct;
        final Map<Part,Integer> inputs=new HashMap<>();
        final Map<Component,Integer> ports=new HashMap<>();
        void add(Part n,int loss){inputs.merge(n,loss,Math::min);}
        void merge(Scan other,int loss){
            direct=Math.max(direct,other.direct-loss);
            for(var e:other.inputs.entrySet())if(e.getValue()+loss<15)add(e.getKey(),e.getValue()+loss);
            for(var e:other.ports.entrySet())if(e.getValue()+loss<15)ports.merge(e.getKey(),e.getValue()+loss,Math::min);
        }
    }
    private static final class Component {
        final List<Part> nodes=new ArrayList<>();
        final List<OutputEdge> outputs=new ArrayList<>();
        int power;
        BlockPos port;
    }
    private static final class Solver {
        private final ServerLevel level;
        private final Map<Part,List<Link>> links=new HashMap<>();
        private final Map<Part,Component> byNode=new HashMap<>();
        private final Map<BlockPos,Component> byPort=new HashMap<>();
        private final List<Component> components=new ArrayList<>();
        private final Set<BlockPos> updated=new LinkedHashSet<>(),powerChanged=new LinkedHashSet<>();
        private final Map<BlockPos,Scan> dustCache=new HashMap<>();
        Solver(ServerLevel level){this.level=level;}
        WiringEntity entity(BlockPos p){
            if(!level.hasChunkAt(p))return null;
            return level.getBlockEntity(p) instanceof WiringEntity e?e:null;
        }
        WirePart wire(Part ref){WiringEntity e=entity(ref.pos);return e==null?null:e.part(ref.slot);}
        void solve(Set<BlockPos> dirty){
            READING.set(true);
            try{
                for(BlockPos pos:dirty){
                    WiringEntity e=entity(pos);
                    if(e!=null){
                        for(int i=0;i<6;i++){
                            WirePart p=e.part(i);
                            if(p!=null)start(new Part(pos,i),p);
                        }
                    }else if(level.hasChunkAt(pos)){
                        BlockState s=level.getBlockState(pos);
                        // If a wire was removed beside a dust line, start from that line as well.
                        // Otherwise a loop of two cables connected by dust could keep stale power.
                        if(s.getBlock() instanceof IoBlock){
                            if(IoBlock.fullBus(s)){
                                for(Direction side:new Direction[]{IoBlock.inside(s),IoBlock.inside(s).getOpposite()}){
                                    BlockPos next=pos.relative(side);WiringEntity w=entity(next);
                                    if(w!=null&&w.part(0)!=null)start(new Part(next,0),w.part(0));
                                }
                            }else portComponent(pos);
                        }
                        else if(s.is(Blocks.REDSTONE_WIRE))
                            for(Part n:dustPower(pos).inputs.keySet())component(n);
                        else if(s.isRedstoneConductor(level,pos)){
                            for(Direction d:Direction.values()){
                                WiringEntity neighbor=entity(pos.relative(d));
                                if(neighbor==null)continue;
                                for(int i=0;i<6;i++){
                                    WirePart p=neighbor.part(i);
                                    if(p!=null&&!p.bus()&&WirePart.vanillaSide(i,d.getOpposite()))
                                        start(new Part(pos.relative(d),i),p);
                                }
                            }
                        }
                    }
                }
                // Traverse actual vanilla dust bridges backwards to the originating
                // cable components. Dust contributes its vanilla attenuation, cable edges zero.
                for(int index=0;index<components.size();index++){
                    Component comp=components.get(index);Scan scan=new Scan();
                    if(comp.port!=null)scan=portInput(comp.port);
                    else for(Part n:comp.nodes){
                        WirePart p=wire(n);
                        if(p==null)continue;
                        for(Direction d:Direction.values()){
                            BlockPos neighbor=n.pos.relative(d);
                            if(!level.hasChunkAt(neighbor))continue;
                            BlockState state=level.getBlockState(neighbor);
                            if(!WirePart.canContact(n.slot,d,state))continue;
                            if(level.getBlockEntity(neighbor) instanceof ChipEntity chip){
                                if(chip.accepts(d.getOpposite(),p,n.channel))
                                    scan.direct=Math.max(scan.direct,chip.output(d.getOpposite(),p.bus()?n.channel+1:0));
                            }else if(state.getBlock() instanceof IoBlock){
                                Direction face=d.getOpposite();
                                if(IoBlock.accepts(state,face,p,n.channel)){
                                    if(IoBlock.fullBus(state)){
                                        // A whole-bus port is a passive channel-preserving bridge.
                                        BlockPos far=neighbor.relative(d);WiringEntity w=entity(far);
                                        if(w!=null&&w.part(0)!=null&&w.part(0).bus())
                                            scan.add(new Part(far,0,n.channel),0);
                                    }else{
                                        Component port=portComponent(neighbor);
                                        if(face==IoBlock.output(state))scan.ports.put(port,0);
                                    }
                                }
                            }else if(!p.bus())scan.merge(external(neighbor,d,true,p.color()),0);
                        }
                    }
                    comp.power=scan.direct;
                    for(var entry:scan.inputs.entrySet()){
                        Component upstream=component(entry.getKey());
                        if(upstream!=comp)upstream.outputs.add(new OutputEdge(comp,entry.getValue()));
                    }
                    for(var entry:scan.ports.entrySet())
                        if(entry.getKey()!=comp)entry.getKey().outputs.add(new OutputEdge(comp,entry.getValue()));
                }
                // Start every component at its real non-cable source. A max-priority flood
                // establishes the least fixed point, so passive cycles can never latch on.
                PriorityQueue<Work> queue=new PriorityQueue<>(Comparator.comparingInt(Work::power).reversed());
                for(Component c:components)if(c.power>0)queue.add(new Work(c,c.power));
                while(!queue.isEmpty()){
                    Work w=queue.poll();if(w.power!=w.component.power)continue;
                    for(OutputEdge edge:w.component.outputs){
                        int signal=w.power-edge.loss;
                        if(signal>edge.target.power){edge.target.power=signal;queue.add(new Work(edge.target,signal));}
                    }
                }
                for(Component c:components)for(Part n:c.nodes){
                    WirePart p=wire(n);
                    if(p!=null&&p.setPower(n.channel,c.power)){
                        updated.add(n.pos);
                        if(!p.bus())powerChanged.add(n.pos);
                    }
                }
            }finally{READING.remove();}
            for(var entry:byPort.entrySet()){
                BlockPos pos=entry.getKey();BlockState state=level.getBlockState(pos);
                if(state.getBlock() instanceof IoBlock&&state.getValue(IoBlock.POWER)!=entry.getValue().power){
                    level.setBlock(pos,state.setValue(IoBlock.POWER,entry.getValue().power),Block.UPDATE_ALL);
                    level.updateNeighborsAt(pos.relative(IoBlock.output(state)),state.getBlock());
                }
            }
            for(BlockPos pos:updated){WiringEntity e=entity(pos);if(e!=null)e.sync();}
            for(BlockPos pos:powerChanged){
                if(entity(pos)==null)continue;
                level.updateNeighborsAt(pos,WireRegistry.BLOCK.get());
                for(Direction d:Direction.values())if(level.hasChunkAt(pos.relative(d)))level.updateNeighborsAt(pos.relative(d),WireRegistry.BLOCK.get());
            }
        }
        Component portComponent(BlockPos pos){
            Component existing=byPort.get(pos);if(existing!=null)return existing;
            Component comp=new Component();comp.port=pos.immutable();byPort.put(comp.port,comp);components.add(comp);
            BlockState s=level.getBlockState(pos);
            for(Direction d:new Direction[]{IoBlock.input(s),IoBlock.output(s)}){
                BlockPos neighbor=pos.relative(d);WiringEntity e=entity(neighbor);
                if(e!=null&&e.part(0)!=null)start(new Part(neighbor,0),e.part(0));
            }
            return comp;
        }
        Scan portInput(BlockPos pos){
            BlockState s=level.getBlockState(pos);Scan scan=new Scan();
            if(!(s.getBlock() instanceof IoBlock))return scan;
            Direction in=IoBlock.input(s),out=IoBlock.output(s);
            BlockPos neighbor=pos.relative(in),next=pos.relative(out);
            if(level.hasChunkAt(next)&&level.getBlockState(next).getBlock() instanceof IoBlock){
                BlockState target=level.getBlockState(next);
                if(!IoBlock.fullBus(target)&&IoBlock.input(target)==out.getOpposite())portComponent(next);
            }
            WiringEntity e=entity(neighbor);
            if(e!=null){
                WirePart p=e.part(0);
                if(p!=null){
                    int channel=p.bus()?IoBlock.channel(s,in)-1:p.channel();
                    if(channel>=0&&IoBlock.accepts(s,in,p,channel))scan.add(new Part(neighbor,0,channel),0);
                }
            }else if(IoBlock.scalar(s,in))scan.merge(external(neighbor,in,true,null),0);
            return scan;
        }
        void start(Part physical,WirePart p){
            if(p.bus()){for(int c=0;c<16;c++)component(physical.channel(c));}
            else component(physical.channel(p.channel()));
        }
        Component component(Part first){
            Component known=byNode.get(first);if(known!=null)return known;
            Component comp=new Component();components.add(comp);
            byNode.put(first,comp);comp.nodes.add(first);
            for(int i=0;i<comp.nodes.size();i++){
                Part n=comp.nodes.get(i);WirePart p=wire(n);
                if(p==null)continue;
                for(Link link:links.computeIfAbsent(n.physical(),this::findLinks)){
                    WirePart other=wire(link.target);
                    if(other==null)continue;
                    int channel=other.linkedChannel(n.channel);
                    if(!other.supports(channel)||other.bus()&&channel!=n.channel)continue;
                    // Bus-to-insulated taps are channel-specific even though their shapes connect.
                    if(p.bus()&&!other.bus()&&channel!=n.channel)continue;
                    Part next=link.target.channel(channel);
                    if(byNode.putIfAbsent(next,comp)==null)comp.nodes.add(next);
                }
            }
            return comp;
        }
        void add(List<Link> results,Part from,Part to,Direction dir){
            WirePart a=wire(from),b=wire(to);
            if(a!=null&&a.connects(b))results.add(new Link(to,dir));
        }
        List<Link> findLinks(Part ref){
            ArrayList<Link> list=new ArrayList<>(12);
            BlockPos pos=ref.pos;int slot=ref.slot;WirePart p=wire(ref);
            if(p==null)return list;
            Direction mount=Direction.from3DDataValue(slot);
            int corners=0,cornerBuses=0,cornerBare=0;
            for(Direction d:Direction.values()){
                if(d.getAxis()==mount.getAxis())continue;
                add(list,ref,new Part(pos,d.get3DDataValue()),d);
                add(list,ref,new Part(pos.relative(d),slot),d);
                BlockPos middle=pos.relative(d);
                if(level.hasChunkAt(middle)&&!level.getBlockState(middle).isRedstoneConductor(level,middle)){
                    Part around=new Part(pos.relative(mount).relative(d),d.getOpposite().get3DDataValue());
                    if(p.connects(wire(around))){
                        add(list,ref,around,d);
                        // The reverse link has the opposite ordering, so exactly one part
                        // renders the common 2x2x3 corner in the intervening cell.
                        if(slot<around.slot){
                            corners|=1<<d.get3DDataValue();
                            if(wire(around).bus())cornerBuses|=1<<d.get3DDataValue();
                            if(wire(around).bare())cornerBare|=1<<d.get3DDataValue();
                        }
                    }
                }
            }
            int mask=0;
            for(Link link:list)mask|=1<<link.direction.get3DDataValue();
            for(Direction d:Direction.values()){
                if(!WirePart.vanillaSide(slot,d)||d==Direction.from3DDataValue(slot))continue;
                BlockPos other=pos.relative(d);
                if(!level.hasChunkAt(other)||entity(other)!=null)continue;
                BlockState state=level.getBlockState(other);
                if(!WirePart.canContact(slot,d,state))continue;
                if(level.getBlockEntity(other) instanceof ChipEntity chip){
                    if(p.bus()){
                        for(int channel=0;channel<16;channel++)if(chip.accepts(d.getOpposite(),p,channel)){mask|=1<<d.get3DDataValue();break;}
                    }else if(chip.accepts(d.getOpposite(),p,p.channel()))mask|=1<<d.get3DDataValue();
                    continue;
                }
                if(state.getBlock() instanceof IoBlock){
                    int channel=p.bus()?(IoBlock.fullBus(state)?0:IoBlock.channel(state,d.getOpposite())-1):p.channel();
                    if(channel>=0&&IoBlock.accepts(state,d.getOpposite(),p,channel))mask|=1<<d.get3DDataValue();
                    continue;
                }
                if(p.bus())continue;
                if(state.getBlock().canConnectRedstone(state,level,other,d)||state.is(Blocks.REDSTONE_LAMP)
                        || state.is(Blocks.PISTON)||state.is(Blocks.STICKY_PISTON))
                    mask|=1<<d.get3DDataValue();
            }
            if(p.connections!=mask||p.outerCorners!=corners||p.cornerBuses!=cornerBuses||p.cornerBare!=cornerBare){
                p.connections=mask;p.outerCorners=corners;p.cornerBuses=cornerBuses;p.cornerBare=cornerBare;updated.add(pos);
            }
            return list;
        }
        // Vanilla dust can sample directly adjacent wire parts, never via solid blocks.
        void wireInputs(Scan scan,BlockPos pos,Direction side){
            WiringEntity entity=entity(pos);
            if(entity==null)return;
            for(int i=0;i<6;i++){
                WirePart p=entity.part(i);
                if(p==null||p.bus()||!WirePart.vanillaSide(i,side))continue;
                scan.add(new Part(pos,i,p.channel()),0);
            }
        }
        Scan external(BlockPos pos,Direction from,boolean allowDust,DyeColor color){
            Scan scan=new Scan();
            if(!level.hasChunkAt(pos)||entity(pos)!=null)return scan;
            BlockState s=level.getBlockState(pos);
            if(s.getBlock() instanceof IoBlock){
                Direction side=from.getOpposite();
                if(!IoBlock.fullBus(s)&&side==IoBlock.output(s)&&IoBlock.scalar(s,side))scan.ports.put(portComponent(pos),0);
                return scan;
            }
            if(s.is(Blocks.REDSTONE_WIRE)){
                if(allowDust&&dustEmits(s,from))scan.merge(dustPower(pos),0);
                return scan;
            }
            // Sample only the adjacent block's own signal. A passive support block
            // cannot relay a remote wire, gate or vanilla source to this wire.
            int max=s.getSignal(level,pos,from);
            scan.direct=Math.max(scan.direct,Math.min(15,Math.max(0,max)));
            return scan;
        }
        boolean dustEmits(BlockState s,Direction from){
            if(from==Direction.DOWN)return false;
            if(from==Direction.UP)return true;
            return s.getValue(RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(from.getOpposite())).isConnected();
        }
        Scan dustPower(BlockPos origin){
            Scan cached=dustCache.get(origin);
            if(cached!=null)return cached;
            ArrayDeque<Dust> queue=new ArrayDeque<>();Set<BlockPos> seen=new HashSet<>();
            seen.add(origin);queue.add(new Dust(origin,0));Scan result=new Scan();
            while(!queue.isEmpty()){
                Dust node=queue.removeFirst();BlockPos pos=node.pos;
                if(node.distance>=15||!level.hasChunkAt(pos)||!level.getBlockState(pos).is(Blocks.REDSTONE_WIRE))continue;
                for(Direction d:Direction.values()){
                    BlockPos neighbor=pos.relative(d);
                    Scan scan=external(neighbor,d,false,null);
                    wireInputs(scan,neighbor,d.getOpposite());
                    result.merge(scan,node.distance);
                }
                for(Direction d:Direction.Plane.HORIZONTAL){
                    BlockPos side=pos.relative(d);
                    if(!level.hasChunkAt(side))continue;
                    BlockState s=level.getBlockState(side);
                    pushDust(side,node.distance+1,seen,queue);
                    if(s.isRedstoneConductor(level,side)){
                        if(!level.getBlockState(pos.above()).isRedstoneConductor(level,pos.above()))
                            pushDust(side.above(),node.distance+1,seen,queue);
                    }else pushDust(side.below(),node.distance+1,seen,queue);
                }
            }
            dustCache.put(origin,result);return result;
        }
        void pushDust(BlockPos pos,int dist,Set<BlockPos> seen,ArrayDeque<Dust> queue){
            if(dist<15&&level.hasChunkAt(pos)&&level.getBlockState(pos).is(Blocks.REDSTONE_WIRE)&&seen.add(pos))queue.add(new Dust(pos,dist));
        }
    }
}
