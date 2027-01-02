package io.github.tenol.microfab.client;

import io.github.tenol.microfab.chip.SelectorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

public final class SelectorScreen extends AbstractContainerScreen<SelectorMenu>{
    private final Button[] buttons=new Button[4];
    public SelectorScreen(SelectorMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=200;imageHeight=104;}
    @Override protected void init(){
        super.init();
        for(int i=0;i<4;i++){
            int bits=i+1;
            buttons[i]=addRenderableWidget(Button.builder(Component.literal(Integer.toString(bits)),b->{
                if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,bits);
            }).bounds(leftPos+8+i*47,topPos+31,43,20).build());
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        for(int i=0;i<4;i++)buttons[i].active=menu.bits()!=i+1;
        super.render(g,mx,my,partial);renderTooltip(g,mx,my);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xFF292929);
        g.fill(leftPos+1,topPos+1,leftPos+imageWidth-1,topPos+imageHeight-1,0xFFC6C6C6);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,6,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.selector.bits"),8,19,0x404040,false);
        int size=1<<menu.bits();
        g.drawString(font,Component.translatable("gui.microfab.selector.channels",menu.demux()?"1 → "+size:size+" → 1"),8,60,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.selector.select"),8,76,0x404040,false);
        for(int i=0;i<menu.bits();i++)g.fill(8+i*15,88,20+i*15,100,0xFF000000|DyeColor.byId(i).getTextureDiffuseColor());
    }
}
