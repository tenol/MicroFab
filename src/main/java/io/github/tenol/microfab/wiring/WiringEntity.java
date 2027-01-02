package io.github.tenol.microfab.wiring;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.ArrayList;
import java.util.List;

public final class WiringEntity extends BlockEntity {
    private final WirePart[] parts=new WirePart[6];
    public WiringEntity(BlockPos pos,BlockState state) { super(WireRegistry.ENTITY.get(),pos,state); }
    public WirePart part(int slot) { return slot>=0&&slot<6?parts[slot]:null; }
    public int count(){ int n=0;for(WirePart p:parts)if(p!=null)n++;return n; }
    public List<ItemStack> drops(){
        List<ItemStack> list=new ArrayList<>();
        for(int i=0;i<6;i++)if(parts[i]!=null)list.add(parts[i].stack());
        return list;
    }
    public static boolean supported(Level level,BlockPos pos,int slot) {
        Direction mount=Direction.from3DDataValue(slot);
        BlockPos support=pos.relative(mount);
        return !level.hasChunkAt(support)||level.getBlockState(support).isFaceSturdy(level,support,mount.getOpposite());
    }
    public boolean add(int slot){return add(slot,DyeColor.WHITE);}
    public boolean add(int slot,DyeColor color){return add(slot,color,false);}
    public boolean add(int slot,DyeColor color,boolean bus){
        if(slot<0||slot>=6||parts[slot]!=null)return false;
        parts[slot]=new WirePart(color,bus);
        changedTopology();
        return true;
    }
    public void removePart(int slot,boolean drop) {
        WirePart p=parts[slot];
        if(p==null||level==null)return;
        parts[slot]=null;
        if(drop)Block.popResource(level,worldPosition,p.stack());
        if(count()==0) { level.removeBlock(worldPosition,false); return; }
        changedTopology();
    }
    public boolean hasUnsupportedPart(){
        if(level==null)return false;
        for(int i=0;i<6;i++)if(parts[i]!=null&&!supported(level,worldPosition,i))return true;
        return false;
    }
    public void validateSupports(){
        if(level==null||level.isClientSide)return;
        for(int i=0;i<6;i++)if(parts[i]!=null&&!supported(level,worldPosition,i))removePart(i,true);
    }
    public VoxelShape outline(){
        VoxelShape s=Shapes.empty();
        for(int i=0;i<6;i++)if(parts[i]!=null)
            for(var a:WireGeometry.boxes(i,parts[i],this::part))s=Shapes.or(s,Shapes.create(a));
        return s.isEmpty()?Shapes.box(.4,.4,.4,.6,.6,.6):s;
    }
    public int pick(Vec3 point){
        Vec3 v=point.subtract(worldPosition.getX(),worldPosition.getY(),worldPosition.getZ());
        int best=-1; double distance=Double.MAX_VALUE;
        for(int i=0;i<6;i++)if(parts[i]!=null)for(var a:WireGeometry.boxes(i,parts[i],this::part)){
            double dx=Math.max(a.minX-v.x,Math.max(0,v.x-a.maxX));
            double dy=Math.max(a.minY-v.y,Math.max(0,v.y-a.maxY));
            double dz=Math.max(a.minZ-v.z,Math.max(0,v.z-a.maxZ));
            double d=dx*dx+dy*dy+dz*dz;
            if(d<distance){distance=d;best=i;}
        }
        return best;
    }
    public void changedTopology() {
        sync();
        if(level instanceof ServerLevel server){
            WireNetwork.markAround(server,worldPosition);
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
            for(Direction d:Direction.values())if(server.hasChunkAt(worldPosition.relative(d)))
                server.updateNeighborsAt(worldPosition.relative(d),getBlockState().getBlock());
        }
    }
    public void sync() {
        setChanged();
        if(level!=null&&!level.isClientSide)
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel server)WireNetwork.markAround(server,worldPosition);
    }
    @Override public void onChunkUnloaded() {
        if(level instanceof ServerLevel server)WireNetwork.markAround(server,worldPosition);
        super.onChunkUnloaded();
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.saveAdditional(tag,lookup);
        ListTag list=new ListTag();
        for(int i=0;i<6;i++)if(parts[i]!=null){
            var p=parts[i];CompoundTag entry=new CompoundTag();
            entry.putInt("Slot",i);entry.putInt("Color",p.color()==null?-1:p.color().getId());entry.putBoolean("Bus",p.bus());entry.putInt("CornerBuses",p.cornerBuses);entry.putInt("CornerBare",p.cornerBare);if(p.bus())entry.putIntArray("Channels",p.channels());entry.putInt("Connections",p.connections);entry.putInt("OuterCorners",p.outerCorners);entry.putInt("Power",p.power());list.add(entry);
        }
        tag.put("Parts",list);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);
        java.util.Arrays.fill(parts,null);
        ListTag list=tag.getList("Parts",Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++){
            CompoundTag e=list.getCompound(i);int slot=e.getInt("Slot");
            if(slot<0||slot>=6)continue;
            boolean bus=e.getBoolean("Bus");
            WirePart p=new WirePart(e.getInt("Color")==-1?null:DyeColor.byId(e.getInt("Color")),bus);
            p.connections=e.getInt("Connections")&63;p.outerCorners=e.getInt("OuterCorners")&63;p.cornerBuses=e.getInt("CornerBuses")&63;p.cornerBare=e.getInt("CornerBare")&63;
            if(bus){int[] powers=e.getIntArray("Channels");for(int c=0;c<Math.min(powers.length,16);c++)p.setPower(c,powers[c]);}
            else p.setPower(e.getInt("Power"));
            parts[slot]=p;
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
