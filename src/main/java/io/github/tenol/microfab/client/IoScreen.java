package io.github.tenol.microfab.client;

import io.github.tenol.microfab.port.IoMenu;
import io.github.tenol.microfab.port.IoBlock;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

public final class IoScreen extends AbstractContainerScreen<IoMenu> {
    private Button direction,single,channel,whole;
    private final Button[] colors=new Button[16];
    public IoScreen(IoMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=228;imageHeight=158;
    }
    private void action(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        single=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.io.single"),b->action(1)).bounds(leftPos+8,topPos+31,68,20).build());
        channel=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.io.bus"),b->action(18)).bounds(leftPos+80,topPos+31,68,20).build());
        whole=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.io.full_bus"),b->action(19)).bounds(leftPos+152,topPos+31,68,20).build());
        direction=addRenderableWidget(Button.builder(Component.empty(),b->action(0)).bounds(leftPos+8,topPos+55,212,20).build());
        for(int i=0;i<16;i++){
            int id=i;DyeColor c=DyeColor.byId(i);
            colors[i]=addRenderableWidget(Button.builder(Component.empty(),b->action(id+2))
                .bounds(leftPos+26+(i%8)*22,topPos+96+(i/8)*22,18,18)
                .tooltip(Tooltip.create(Component.translatable("color.minecraft."+c.getName()))).build());
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        boolean isFull=menu.channel()==IoBlock.FULL_BUS;
        direction.setMessage(isFull?Component.translatable("gui.microfab.io.bidirectional"):Component.literal(menu.output()?"OUT":"IN"));
        direction.active=!isFull;
        single.active=menu.channel()!=0;channel.active=menu.channel()==0||isFull;whole.active=!isFull;
        for(Button b:colors)b.active=menu.channel()>0&&!isFull;
        super.render(g,mx,my,partial);
        for(int i=0;i<16;i++){
            Button b=colors[i];int x=b.getX(),y=b.getY();
            int rgb=DyeColor.byId(i).getTextureDiffuseColor();
            g.fill(x+3,y+3,x+15,y+15,0xFF000000|rgb);
            if(menu.channel()==i+1)g.renderOutline(x+1,y+1,16,16,0xFFFFFFFF);
        }
        renderTooltip(g,mx,my);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xFF292929);
        g.fill(leftPos+1,topPos+1,leftPos+imageWidth-1,topPos+imageHeight-1,0xFFC6C6C6);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,6,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.io.side",Component.translatable("direction."+Direction.from2DDataValue(menu.facing()).getName())),8,18,0x404040,false);
        g.drawString(font,Component.translatable(menu.channel()==IoBlock.FULL_BUS?"gui.microfab.io.auto":menu.channel()==0?"gui.microfab.io.channel.disabled":"gui.microfab.io.channel"),8,82,0x404040,false);
        if(menu.error())g.drawString(font,Component.translatable("gui.microfab.io.conflict"),8,144,0xA00000,false);
    }
}
