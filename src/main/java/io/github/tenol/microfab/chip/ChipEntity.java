package io.github.tenol.microfab.chip;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.sv.*;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

public final class ChipEntity extends BlockEntity {
    private String source="",project="";
    private SvChipProgram program;
    private boolean parsed;
    private int parsedBits;
    private final Map<String,Boolean> registers=new HashMap<>(),edges=new HashMap<>();
    private Map<String,Boolean> outputs=new HashMap<>(),pending=new HashMap<>();
    public ChipEntity(BlockPos pos,BlockState state){super(MicroFab.CHIP_BE.get(),pos,state);}
    public String source(){return getBlockState().getBlock() instanceof MultiplexerBlock mux?mux.hdl(getBlockState().getValue(MultiplexerBlock.SELECT_BITS)):source;}
    public SvChipProgram program(){
        int bits=getBlockState().getBlock() instanceof MultiplexerBlock?getBlockState().getValue(MultiplexerBlock.SELECT_BITS):0;
        if(!parsed||parsedBits!=bits){parsed=true;parsedBits=bits;try{program=SvChipProgram.compile(source());}catch(RuntimeException invalid){program=null;}}
        return program;
    }
    public void selectorChanged(){
        parsed=false;program=null;registers.clear();edges.clear();outputs.clear();pending.clear();changed();
    }
    public void install(String code,String name){
        source=code;project=name;parsed=false;program=null;registers.clear();edges.clear();outputs.clear();pending.clear();program();
        changed();
    }
    public Direction worldSide(Direction local){
        Direction side=local;
        for(Direction f=Direction.NORTH;f!=getBlockState().getValue(GateBlock.FACING);f=f.getClockWise())side=side.getClockWise();
        return side;
    }
    public boolean hasPin(Direction side,int channel){
        SvChipProgram p=program();if(p==null)return false;
        return p.pins().stream().anyMatch(pin->worldSide(pin.side())==side&&pin.channel()==channel);
    }
    public boolean accepts(Direction side,WirePart wire,int channel){
        return wire.bus()?hasPin(side,channel+1):hasPin(side,0);
    }
    public int output(Direction side,int channel){
        SvChipProgram p=program();if(p==null)return 0;
        for(var pin:p.pins())if(pin.output()&&worldSide(pin.side())==side&&pin.channel()==channel)
            return outputs.getOrDefault(pin.name(),false)?15:0;
        return 0;
    }
    void sample(ServerLevel server){
        SvChipProgram p=program();if(p==null)return;
        Map<String,Boolean> input=new HashMap<>();
        for(var pin:p.pins())if(!pin.output()){
            Direction side=worldSide(pin.side());BlockPos next=worldPosition.relative(side);int signal=0;
            if(server.hasChunkAt(next)){
                if(server.getBlockEntity(next) instanceof WiringEntity w){
                    WirePart part=w.part(Direction.DOWN.get3DDataValue());
                    if(part!=null){
                        if(pin.channel()==0&&!part.bus())signal=part.power();
                        else if(pin.channel()>0&&part.bus())signal=part.power(pin.channel()-1);
                    }
                }else if(pin.channel()==0)signal=server.getSignal(next,side);
            }
            input.put(pin.name(),signal>0);
        }
        Map<String,Boolean> beforeRegisters=new HashMap<>(registers),beforeEdges=new HashMap<>(edges);
        Map<String,Boolean> next=p.step(input,registers,edges);
        if(!next.equals(pending)||!beforeRegisters.equals(registers)||!beforeEdges.equals(edges)){
            pending=next;setChanged();
        }
    }
    void publish(){
        if(!pending.equals(outputs)){outputs=new HashMap<>(pending);notifyNeighbors();}
    }
    private void changed(){
        setChanged();
        if(level instanceof ServerLevel s){
            s.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        notifyNeighbors();
    }
    private void notifyNeighbors(){
        setChanged();
        if(level instanceof ServerLevel s){
            WireNetwork.markAround(s,worldPosition);
            s.updateNeighborsAt(worldPosition,getBlockState().getBlock());
            for(Direction d:Direction.Plane.HORIZONTAL)if(s.hasChunkAt(worldPosition.relative(d)))s.updateNeighborsAt(worldPosition.relative(d),getBlockState().getBlock());
        }
    }
    public ItemStack stack(){
        ItemStack item=new ItemStack(MicroFab.CHIP_ITEM.get());
        if(!source.isEmpty())item.set(MicroFab.SV_SOURCE.get(),new SvSource(source));
        if(!project.isBlank())item.set(DataComponents.CUSTOM_NAME,Component.literal(project));
        return item;
    }
    @Override public void onLoad(){super.onLoad();if(level instanceof ServerLevel s){ChipNetwork.add(s,worldPosition);WireNetwork.markAround(s,worldPosition);}}
    @Override public void onChunkUnloaded(){if(level instanceof ServerLevel s)ChipNetwork.remove(s,worldPosition);super.onChunkUnloaded();}
    private static CompoundTag tags(Map<String,Boolean> map){
        CompoundTag tag=new CompoundTag();map.forEach(tag::putBoolean);return tag;
    }
    private static Map<String,Boolean> values(CompoundTag tag){
        Map<String,Boolean> map=new HashMap<>();for(String key:tag.getAllKeys())map.put(key,tag.getBoolean(key));return map;
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.saveAdditional(tag,lookup);ListTag list=new ListTag();
        for(int i=0;i<source.length();i+=8192)list.add(StringTag.valueOf(source.substring(i,Math.min(i+8192,source.length()))));
        tag.put("Source",list);tag.putString("Project",project);tag.put("Registers",tags(registers));tag.put("Edges",tags(edges));
        tag.put("Outputs",tags(outputs));tag.put("Pending",tags(pending));
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);StringBuilder code=new StringBuilder();ListTag list=tag.getList("Source",Tag.TAG_STRING);
        for(int i=0;i<list.size()&&code.length()<=SvCompiler.MAX_SOURCE;i++)code.append(list.getString(i));
        source=code.length()>SvCompiler.MAX_SOURCE?"":code.toString();project=tag.getString("Project");parsed=false;program=null;
        registers.clear();registers.putAll(values(tag.getCompound("Registers")));edges.clear();edges.putAll(values(tag.getCompound("Edges")));
        outputs=values(tag.getCompound("Outputs"));pending=values(tag.getCompound("Pending"));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
