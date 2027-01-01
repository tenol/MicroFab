package io.github.tenol.microfab.sv;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.List;

public final class GeneratorMenu extends AbstractContainerMenu {
    private final ServerLevel level;
    private final BlockPos pos;
    private long lastCompile=Long.MIN_VALUE;
    private List<Component> messages=List.of();
    private boolean success;
    private int revision;
    public GeneratorMenu(int id,Inventory inv){this(id,inv,null,BlockPos.ZERO);}
    public GeneratorMenu(int id,Inventory inv,ServerLevel level,BlockPos pos){
        super(MicroFab.SV_MENU.get(),id);this.level=level;this.pos=pos;
    }
    @Override public boolean stillValid(Player player){
        return level==null||level.getBlockState(pos).is(MicroFab.SV_GENERATOR.get())&&player.distanceToSqr(pos.getCenter())<=64;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
    public List<Component> messages(){return messages;}
    public boolean success(){return success;}
    public int revision(){return revision;}
    public void receive(boolean ok,List<Component> lines){success=ok;messages=List.copyOf(lines);revision++;}
    private void reply(ServerPlayer p,boolean ok,List<Component> lines){
        PacketDistributor.sendToPlayer(p,new SvPackets.Reply(containerId,ok,lines));
    }
    public void compile(ServerPlayer player,String project){
        if(level==null||!stillValid(player))return;
        // Limit repeated expensive server requests; never trust the client's text or menu ID.
        long now=level.getGameTime();
        if(lastCompile!=Long.MIN_VALUE&&now-lastCompile<10){
            reply(player,false,List.of(Component.translatable("gui.microfab.sv.wait")));return;
        }
        lastCompile=now;
        String name=project.strip();
        if(name.isBlank()||name.length()>64||name.codePoints().anyMatch(Character::isISOControl)){
            reply(player,false,List.of(Component.translatable("gui.microfab.sv.invalid_name")));return;
        }
        SvCompiler.Result result=SvCompiler.compile(level,pos);
        if(!result.success()){reply(player,false,result.errors());return;}
        ItemStack sheet=new ItemStack(MicroFab.SV_SHEET.get());
        sheet.set(MicroFab.SV_SOURCE.get(),new SvSource(result.source()));
        sheet.set(DataComponents.CUSTOM_NAME,Component.literal(name));
        if(!player.getInventory().add(sheet)){
            reply(player,false,List.of(Component.translatable("gui.microfab.sv.inventory_full")));return;
        }
        reply(player,true,List.of(Component.translatable("gui.microfab.sv.success",name)));
    }
}
