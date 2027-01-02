package io.github.tenol.microfab.wiring;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.List;
import javax.annotation.Nullable;

public final class WiringBlock extends BaseEntityBlock {
    public WiringBlock(Properties p){super(p);}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(WiringBlock::new);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new WiringEntity(pos,state);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx){
        return level.getBlockEntity(pos) instanceof WiringEntity e?e.outline():Shapes.box(.4,.4,.4,.6,.6,.6);
    }
    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return emitted(level,pos,direction.getOpposite());
    }
    @Override protected int getDirectSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        // Weak, direct-neighbor output only: never strongly energize a support block.
        return 0;
    }
    private int emitted(BlockGetter level,BlockPos pos,Direction side){
        if(WireNetwork.readingInputs()||!(level.getBlockEntity(pos) instanceof WiringEntity e))return 0;
        int max=0;
        for(int i=0;i<6;i++){
            WirePart p=e.part(i);
            if(p==null||p.bus()||!WirePart.canContact(i,side,level.getBlockState(pos.relative(side))))continue;
            max=Math.max(max,p.power());
        }
        return max;
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,@Nullable Direction direction) {
        if(direction==null||!(level.getBlockEntity(pos) instanceof WiringEntity e))return false;
        for(int i=0;i<6;i++)if(e.part(i)!=null&&!e.part(i).bus()&&WirePart.canContact(i,direction.getOpposite(),level.getBlockState(pos.relative(direction.getOpposite()))))return true;
        return false;
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){
        if(level instanceof ServerLevel server&&level.getBlockEntity(pos) instanceof WiringEntity e){
            // Defer support loss until bulk edits have had a chance to remove the wire
            // itself. Direct block replacement has no loot; a remaining unsupported wire
            // still drops normally on the following tick.
            if(e.hasUnsupportedPart()&&!server.getBlockTicks().hasScheduledTick(pos,this))
                server.scheduleTick(pos,this,1);
            WireNetwork.markAround(server,pos);
        }
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        if(level.getBlockEntity(pos) instanceof WiringEntity e)e.validateSupports();
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!state.is(replacement.getBlock())&&level instanceof ServerLevel server){
            WireNetwork.markAround(server,pos);
            for(Direction d:Direction.values())if(server.hasChunkAt(pos.relative(d)))server.updateNeighborsAt(pos.relative(d),this);
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override public PushReaction getPistonPushReaction(BlockState state){return PushReaction.DESTROY;}
    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params){
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof WiringEntity e?e.drops():List.of();
    }
    @Override public ItemStack getCloneItemStack(BlockState state,HitResult hit,LevelReader level,BlockPos pos,Player player){
        if(level.getBlockEntity(pos) instanceof WiringEntity e){int slot=e.pick(hit.getLocation());if(slot>=0)return e.part(slot).stack();}
        return ItemStack.EMPTY;
    }
    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,boolean canHarvest,FluidState fluid){
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof WiringEntity e&&e.count()>1){
            var hit=player.pick(player.blockInteractionRange(),1,false);
            if(hit instanceof BlockHitResult blockHit&&blockHit.getBlockPos().equals(pos)){
                int slot=e.pick(hit.getLocation());
                if(slot>=0){e.removePart(slot,canHarvest&&!player.isCreative());return false;}
            }
        }
        return super.onDestroyedByPlayer(state,level,pos,player,canHarvest,fluid);
    }
}
