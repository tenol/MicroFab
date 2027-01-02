package io.github.tenol.microfab.sv;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.*;
import io.github.tenol.microfab.chip.*;
import io.github.tenol.microfab.port.IoBlock;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/** Compile geometry to scalar nets. No world power levels or game-tick delays enter the HDL. */
public final class SvCompiler {
    public static final int MAX_SOURCE=250_000;
    private static final Comparator<BlockPos> ORDER=Comparator.<BlockPos>comparingInt(p->p.getY()).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX);
    private static final int FLOOR=Direction.DOWN.get3DDataValue();
    public record Result(String source,List<Component> errors){public boolean success(){return errors.isEmpty();}}
    public static BlockPos platformBelow(net.minecraft.world.level.LevelReader level,BlockPos pos){
        BlockPos.MutableBlockPos scan=new BlockPos.MutableBlockPos();
        for(int y=pos.getY()-1;y>=level.getMinBuildHeight();y--)
            if(level.getBlockState(scan.set(pos.getX(),y,pos.getZ())).is(MicroFab.PLATFORM.get()))return scan.immutable();
        return null;
    }
    public static Result compile(ServerLevel level,BlockPos pos){
        return new SvCompiler(level,pos).run();
    }
    private final ServerLevel level;
    private final BlockPos generator;
    private final List<Component> errors=new ArrayList<>();
    private final Map<BlockPos,BlockState> devices=new TreeMap<>(ORDER);
    private final Map<BlockPos,WirePart[]> wires=new TreeMap<>(ORDER);
    private final Set<Long> footprint=new HashSet<>();
    private int baseY;
    private record Node(BlockPos pos,int slot,int channel){}
    private record Face(BlockPos pos,Direction direction){}
    private record BusFace(BlockPos pos,Direction direction,int channel){}
    private record Chip(BlockPos pos,ChipEntity entity,String name,String module){}
    private record Port(BlockPos pos,String name,Direction side,int channel,boolean out){}
    private static final class Net {
        final String name;final BlockPos pos;final Set<String> drivers=new LinkedHashSet<>();
        Net(String name,BlockPos pos){this.name=name;this.pos=pos;}
    }
    private record Expr(String text,Set<String> deps){}
    private record Assignment(BlockPos pos,Expr expr){}
    private final Map<Node,Node> parent=new HashMap<>();
    private final Map<Node,Net> nets=new HashMap<>();
    private final List<Net> allNets=new ArrayList<>();
    private final Map<Face,String> outputs=new HashMap<>();
    private final Map<BusFace,String> busOutputs=new HashMap<>();
    private final List<Chip> chips=new ArrayList<>();
    private final Set<String> chipOutputs=new LinkedHashSet<>();
    private final Map<String,String> modules=new TreeMap<>();
    private final List<String> instances=new ArrayList<>();
    private final Map<String,Assignment> assignments=new LinkedHashMap<>();
    private final Map<BlockPos,String> gateNames=new HashMap<>();
    private final List<Port> ports=new ArrayList<>(),wholePorts=new ArrayList<>();
    private final Map<String,Net> wholeOutputs=new HashMap<>();
    private final Set<String> registers=new LinkedHashSet<>();
    private final List<String> sequential=new ArrayList<>();
    private SvCompiler(ServerLevel level,BlockPos generator){this.level=level;this.generator=generator;}
    private void error(String key,BlockPos pos,String detail){
        if(errors.size()<64)errors.add(Component.translatable("gui.microfab.sv.error."+key,pos.toShortString(),detail));
    }
    private Result run(){
        BlockPos base=platformBelow(level,generator);
        if(base==null){error("platform",generator,"");return failed();}
        scan(base);
        if(!errors.isEmpty())return failed();
        buildWireNets();
        declareDevices();
        if(!errors.isEmpty())return failed();
        connectOutputs();
        resolveWholePorts();
        if(!errors.isEmpty())return failed();
        for(Net net:allNets)assign(net.name,net.pos,or(net.drivers));
        buildLogic();
        checkCycles();
        if(!errors.isEmpty())return failed();
        String source=emit();
        if(source.length()>MAX_SOURCE){error("size",generator,Integer.toString(MAX_SOURCE));return failed();}
        if(!chips.isEmpty()){
            List<Component> validation=SvImportValidator.validate(source);
            if(!validation.isEmpty()){error("chip",generator,validation.getFirst().getString());return failed();}
        }
        return new Result(source,List.of());
    }
    private Result failed(){return new Result("",List.copyOf(errors));}
    private boolean inside(BlockPos p){return p.getY()>baseY&&footprint.contains(ChunkPos.asLong(p.getX(),p.getZ()));}
    private static boolean relevant(BlockState s){
        return s.getBlock() instanceof GateBlock||s.getBlock() instanceof DffBlock||s.getBlock() instanceof IoBlock||s.getBlock() instanceof ChipBlock
                ||s.is(WireRegistry.BLOCK.get())||s.isSignalSource();
    }
    private void scan(BlockPos base){
        baseY=base.getY();
        ArrayDeque<BlockPos> todo=new ArrayDeque<>();todo.add(base);footprint.add(ChunkPos.asLong(base.getX(),base.getZ()));
        Map<Long,List<Integer>> sections=new HashMap<>();
        while(!todo.isEmpty()){
            BlockPos p=todo.removeFirst();var chunk=level.getChunkAt(p);
            List<Integer> candidates=sections.computeIfAbsent(chunk.getPos().toLong(),key->{
                List<Integer> found=new ArrayList<>();
                for(int i=0;i<chunk.getSectionsCount();i++)
                    if(chunk.getSection(i).maybeHas(SvCompiler::relevant))found.add(i);
                return found;
            });
            for(int i:candidates){
                int y0=level.getSectionYFromSectionIndex(i)*16;
                for(int y=Math.max(baseY+1,y0);y<y0+16;y++){
                    BlockState s=chunk.getSection(i).getBlockState(p.getX()&15,y&15,p.getZ()&15);
                    if(!relevant(s))continue;
                    BlockPos at=new BlockPos(p.getX(),y,p.getZ());
                    if(s.is(WireRegistry.BLOCK.get())){
                        if(level.getBlockEntity(at) instanceof WiringEntity e){
                            WirePart[] parts=new WirePart[6];for(int j=0;j<6;j++)parts[j]=e.part(j);
                            wires.put(at,parts);
                        }else error("wire",at,"");
                    }else if(s.getBlock() instanceof GateBlock||s.getBlock() instanceof DffBlock||s.getBlock() instanceof IoBlock||s.getBlock() instanceof ChipBlock)
                        devices.put(at,s);
                    else error("unsupported",at,s.getBlock().getDescriptionId());
                }
            }
            for(Direction d:Direction.Plane.HORIZONTAL){
                BlockPos n=p.relative(d);long key=ChunkPos.asLong(n.getX(),n.getZ());
                if(!footprint.contains(key)&&level.hasChunkAt(n)&&level.getBlockState(n).is(MicroFab.PLATFORM.get())){
                    footprint.add(key);todo.add(n);
                }
            }
        }
    }
    private WirePart part(BlockPos p,int slot){WirePart[] a=wires.get(p);return a==null?null:a[slot];}
    private Node root(Node n){
        Node r=n;
        while(!parent.get(r).equals(r))r=parent.get(r);
        while(!parent.get(n).equals(n)){Node next=parent.get(n);parent.put(n,r);n=next;}
        return r;
    }
    private void union(Node a,Node b){
        Node ra=root(a),rb=root(b);if(!ra.equals(rb))parent.put(rb,ra);
    }
    private void link(Node a,BlockPos p,int slot){
        WirePart first=part(a.pos,a.slot),second=part(p,slot);
        if(first.connects(second)){
            int channel=second.linkedChannel(a.channel);
            if(second.supports(channel)&&(!first.bus()||channel==a.channel))union(a,new Node(p,slot,channel));
        }
    }
    private void buildWireNets(){
        List<Node> nodes=new ArrayList<>();
        for(var e:wires.entrySet())for(int slot=0;slot<6;slot++){
            WirePart p=e.getValue()[slot];if(p==null)continue;
            for(int c=0;c<=16;c++)if(p.supports(c)){Node n=new Node(e.getKey(),slot,c);nodes.add(n);parent.put(n,n);}
        }
        for(Node n:nodes){
            Direction mount=Direction.from3DDataValue(n.slot);
            for(Direction d:Direction.values()){
                if(d.getAxis()==mount.getAxis())continue;
                link(n,n.pos,d.get3DDataValue());
                link(n,n.pos.relative(d),n.slot);
                BlockPos middle=n.pos.relative(d);
                if(level.hasChunkAt(middle)&&!level.getBlockState(middle).isRedstoneConductor(level,middle))
                    link(n,n.pos.relative(mount).relative(d),d.getOpposite().get3DDataValue());
            }
        }
        Map<Node,Net> roots=new HashMap<>();
        for(Node n:nodes){
            Net net=roots.computeIfAbsent(root(n),r->{Net v=new Net("n"+allNets.size(),n.pos);allNets.add(v);return v;});
            nets.put(n,net);
        }
    }
    private boolean conductor(BlockPos p,Direction from){
        return inside(p)&&level.getBlockState(p).shouldCheckWeakPower(level,p,from);
    }
    private void declareDevices(){
        Map<Direction,List<Port>> sides=new EnumMap<>(Direction.class);
        int index=0;
        for(var e:devices.entrySet()){
            BlockPos p=e.getKey();BlockState s=e.getValue();Direction front=s.getValue(GateBlock.FACING);
            if(s.getBlock() instanceof ChipBlock){
                if(!(level.getBlockEntity(p) instanceof ChipEntity chip)||chip.program()==null){error("chip",p,"");continue;}
                try{
                    SvHierarchy.Library library=SvHierarchy.library(chip.source());
                    for(var entry:library.modules().entrySet()){
                        String existing=modules.putIfAbsent(entry.getKey(),entry.getValue());
                        if(existing!=null&&!existing.equals(entry.getValue()))throw new IllegalArgumentException("Module collision");
                    }
                    String name="c"+index++;chips.add(new Chip(p,chip,name,library.root()));
                    for(var pin:chip.program().pins())if(pin.output()){
                        String signal=name+"_"+pin.name();chipOutputs.add(signal);
                        Direction face=chip.worldSide(pin.side());
                        if(pin.channel()==0)outputs.put(new Face(p,face),signal);
                        else busOutputs.put(new BusFace(p,face,pin.channel()-1),signal);
                    }
                }catch(RuntimeException invalid){error("chip",p,"Invalid module");}
                continue;
            }
            if(s.getBlock() instanceof IoBlock){
                int channel=s.getValue(IoBlock.CHANNEL);boolean out=s.getValue(IoBlock.OUTPUT);
                String name=front.getName()+(channel==0||channel==IoBlock.FULL_BUS?"":"_"+DyeColor.byId(channel-1).getName());
                Port port=new Port(p,name,front,channel,out);
                if(channel==IoBlock.FULL_BUS)wholePorts.add(port);else ports.add(port);
                for(Port other:sides.computeIfAbsent(front,k->new ArrayList<>()))
                    if(channel==0||channel==IoBlock.FULL_BUS||other.channel==0||other.channel==IoBlock.FULL_BUS||other.channel==channel){error("port",p,other.pos.toShortString());break;}
                sides.get(front).add(port);
                if(!out&&channel!=IoBlock.FULL_BUS)outputs.put(new Face(p,front.getOpposite()),name);
                continue;
            }
            if(s.getBlock() instanceof RsDffBlock&&s.getValue(RsDffBlock.RIGHT)){
                BlockPos left=p.relative(front.getCounterClockWise());
                if(!paired(left,p,front))error("pair",p,left.toShortString());
                continue;
            }
            String name="g"+index++;gateNames.put(p,name);outputs.put(new Face(p,front),name);
            if(s.getBlock() instanceof DffBlock)registers.add(name);
            if(s.getBlock() instanceof RsDffBlock){
                BlockPos right=p.relative(front.getClockWise());
                if(!paired(p,right,front)){error("pair",p,right.toShortString());continue;}
                String inverse=name+"_n";outputs.put(new Face(right,front),inverse);
                assign(inverse,right,new Expr("~"+name,Set.of(name)));
            }
        }
    }
    private boolean paired(BlockPos left,BlockPos right,Direction f){
        BlockState a=devices.get(left),b=devices.get(right);
        return a!=null&&b!=null&&a.getBlock() instanceof RsDffBlock&&b.getBlock() instanceof RsDffBlock
                &&!a.getValue(RsDffBlock.RIGHT)&&b.getValue(RsDffBlock.RIGHT)
                &&a.getValue(GateBlock.FACING)==f&&b.getValue(GateBlock.FACING)==f;
    }
    private Net scalarWire(BlockPos pos,int slot){
        WirePart p=part(pos,slot);
        return p==null||p.bus()?null:nets.get(new Node(pos,slot,p.channel()));
    }
    private void connectOutputs(){
        for(var e:outputs.entrySet()){
            Face f=e.getKey();BlockPos next=f.pos.relative(f.direction);
            Net net=scalarWire(next,FLOOR);if(net!=null)net.drivers.add(e.getValue());
        }
        for(var e:busOutputs.entrySet()){
            BusFace f=e.getKey();BlockPos next=f.pos.relative(f.direction);
            WirePart part=part(next,FLOOR);
            if(part!=null&&part.bus()){
                Net net=nets.get(new Node(next,FLOOR,f.channel));if(net!=null)net.drivers.add(e.getValue());
            }
        }
    }
    private void resolveWholePorts(){
        // Snapshot internal drivers before introducing any inferred external inputs.
        Set<Net> driven=new HashSet<>();
        for(Net n:allNets)if(!n.drivers.isEmpty())driven.add(n);
        for(Port port:wholePorts){
            BlockPos neighbor=port.pos.relative(port.side.getOpposite());
            WirePart wire=part(neighbor,FLOOR);
            if(wire==null||!wire.bus()){error("bus",port.pos,"");continue;}
            for(int c=0;c<16;c++){
                Net net=nets.get(new Node(neighbor,FLOOR,c));
                if(net==null){error("bus",port.pos,"");break;}
                String name=port.side.getName()+"_"+DyeColor.byId(c).getName();
                boolean out=driven.contains(net);
                ports.add(new Port(port.pos,name,port.side,c+1,out));
                if(out)wholeOutputs.put(name,net);else net.drivers.add(name);
            }
        }
    }
    /** Gates can still strongly drive ordinary adjacent blocks; wires never do. */
    private Set<String> strongSources(BlockPos p){
        Set<String> refs=new LinkedHashSet<>();
        for(Direction d:Direction.values()){
            String output=outputs.get(new Face(p.relative(d),d.getOpposite()));if(output!=null)refs.add(output);
        }
        return refs;
    }
    private Expr input(BlockPos pos,Direction side){
        BlockPos next=pos.relative(side);Set<String> refs=new LinkedHashSet<>();
        Net net=scalarWire(next,FLOOR);if(net!=null)refs.add(net.name);
        String direct=outputs.get(new Face(next,side.getOpposite()));if(direct!=null)refs.add(direct);
        if(conductor(next,side))refs.addAll(strongSources(next));
        return or(refs);
    }
    private static Expr or(Collection<String> refs){
        if(refs.isEmpty())return new Expr("1'b0",Set.of());
        // Deterministic output, irrespective of hash-map iteration.
        List<String> sorted=new ArrayList<>(refs);Collections.sort(sorted);
        return new Expr(sorted.size()==1?sorted.getFirst():"("+String.join(" | ",sorted)+")",new LinkedHashSet<>(sorted));
    }
    private void assign(String name,BlockPos pos,Expr expr){assignments.put(name,new Assignment(pos,expr));}
    private void buildLogic(){
        for(Chip chip:chips){
            List<String> connections=new ArrayList<>();
            for(var pin:chip.entity.program().pins()){
                String signal=chip.name+"_"+pin.name();Direction side=chip.entity.worldSide(pin.side());
                if(!pin.output()){
                    Expr value;
                    if(pin.channel()==0)value=input(chip.pos,side);
                    else{
                        BlockPos next=chip.pos.relative(side);WirePart part=part(next,FLOOR);
                        Net net=part!=null&&part.bus()?nets.get(new Node(next,FLOOR,pin.channel()-1)):null;
                        value=or(net==null?Set.of():Set.of(net.name));
                    }
                    assign(signal,chip.pos,value);
                }
                connections.add("."+pin.name()+"("+signal+")");
            }
            instances.add("    "+chip.module+" "+chip.name+" ("+String.join(", ",connections)+");");
        }
        for(Port p:ports)if(p.out){
            Net net=wholeOutputs.get(p.name);
            assign(p.name,p.pos,net==null?input(p.pos,p.side.getOpposite()):or(Set.of(net.name)));
        }
        for(var e:devices.entrySet()){
            BlockPos p=e.getKey();BlockState s=e.getValue();String name=gateNames.get(p);
            if(name==null)continue;
            Direction f=s.getValue(GateBlock.FACING);
            if(s.getBlock() instanceof GateBlock gate){
                GateKind k=gate.kind();List<Expr> inputs=new ArrayList<>();
                if(k.inputs()>=2){inputs.add(input(p,f.getCounterClockWise()));inputs.add(input(p,f.getClockWise()));}
                if(k.inputs()!=2)inputs.add(input(p,f.getOpposite()));
                String op=switch(k){
                    case AND,AND3,NAND,NAND3->" & ";case OR,OR3,NOR,NOR3->" | ";case XOR,XOR3,XNOR,XNOR3->" ^ ";default->"";
                };
                boolean invert=switch(k){case NAND,NAND3,NOR,NOR3,XNOR,XNOR3,NOT->true;default->false;};
                Set<String> deps=new LinkedHashSet<>();List<String> values=new ArrayList<>();
                for(Expr x:inputs){deps.addAll(x.deps);values.add(x.text);}
                String text=String.join(op,values);if(inputs.size()>1)text="("+text+")";if(invert)text="~"+text;
                assign(name,p,new Expr(text,deps));
            }else if(s.getBlock() instanceof DffBlock){
                // Named event signals ensure valid edge expressions even with merged drivers.
                String clk=name+"_clk",data=name+"_d";
                assign(clk,p,input(p,f.getCounterClockWise()));assign(data,p,input(p,f.getOpposite()));
                String rhs=s.is(GateRegistry.TFF.get())?name+" ^ "+data:data;
                StringBuilder ff=new StringBuilder("    always_ff @(posedge ").append(clk);
                String reset=null,set=null;
                if(s.is(GateRegistry.DFF_R.get())||s.getBlock() instanceof RsDffBlock){
                    reset=name+"_r";BlockPos rp=s.getBlock() instanceof RsDffBlock?p.relative(f.getClockWise()):p;
                    assign(reset,rp,input(rp,s.getBlock() instanceof RsDffBlock?f.getOpposite():f.getClockWise()));
                    ff.append(" or posedge ").append(reset);
                    if(s.getBlock() instanceof RsDffBlock){
                        String raw=name+"_s";set=name+"_set";
                        assign(raw,rp,input(rp,f.getClockWise()));
                        assign(set,rp,new Expr("("+raw+" & ~"+reset+")",Set.of(raw,reset)));
                        ff.append(" or posedge ").append(set);
                    }
                }
                ff.append(") begin\n");
                if(reset!=null)ff.append("        if (").append(reset).append(") ").append(name).append(" <= 1'b0;\n");
                if(set!=null)ff.append("        else if (").append(set).append(") ").append(name).append(" <= 1'b1;\n");
                ff.append(reset==null?"        ":"        else ").append(name).append(" <= ").append(rhs).append(";\n    end\n");
                sequential.add(ff.toString());
            }
        }
    }
    private void checkCycles(){
        Map<String,Integer> degree=new HashMap<>();Map<String,List<String>> uses=new HashMap<>();ArrayDeque<String> ready=new ArrayDeque<>();
        for(var e:assignments.entrySet()){
            int count=0;for(String dep:e.getValue().expr.deps)if(assignments.containsKey(dep)){
                count++;uses.computeIfAbsent(dep,k->new ArrayList<>()).add(e.getKey());
            }
            degree.put(e.getKey(),count);if(count==0)ready.add(e.getKey());
        }
        while(!ready.isEmpty())for(String next:uses.getOrDefault(ready.removeFirst(),List.of()))
            if(degree.merge(next,-1,Integer::sum)==0)ready.add(next);
        // Follow unresolved dependencies until a real loop is found (not just its downstream).
        Set<String> reported=new HashSet<>();
        for(String start:assignments.keySet())if(degree.get(start)>0&&!reported.contains(start)){
            Map<String,Integer> path=new LinkedHashMap<>();String cur=start;
            while(cur!=null&&!reported.contains(cur)&&!path.containsKey(cur)){
                path.put(cur,path.size());
                cur=assignments.get(cur).expr.deps.stream().filter(d->degree.getOrDefault(d,0)>0).findFirst().orElse(null);
            }
            if(cur!=null&&path.containsKey(cur))error("cycle",assignments.get(cur).pos,cur);
            reported.addAll(path.keySet());
        }
    }
    private String emit(){
        StringBuilder b=new StringBuilder("module main");
        if(ports.isEmpty())b.append("();\n");
        else{
            b.append("(\n");
            for(int i=0;i<ports.size();i++){
                Port p=ports.get(i);b.append("    ").append(p.out?"output wire ":"input wire ").append(p.name)
                    .append(i+1==ports.size()?"\n":",\n");
            }
            b.append(");\n");
        }
        Set<String> names=new HashSet<>();for(Port p:ports)names.add(p.name);
        for(String n:chipOutputs)b.append("    wire ").append(n).append(";\n");
        for(String n:registers)b.append("    logic ").append(n).append(";\n");
        for(String n:assignments.keySet())if(!names.contains(n))b.append("    wire ").append(n).append(";\n");
        b.append('\n');
        for(var e:assignments.entrySet())b.append("    assign ").append(e.getKey()).append(" = ").append(e.getValue().expr.text).append(";\n");
        for(String ff:sequential)b.append('\n').append(ff);
        for(String instance:instances)b.append(instance).append('\n');
        b.append("endmodule\n");
        for(String module:modules.values())b.append('\n').append(module);
        return b.toString();
    }
}
