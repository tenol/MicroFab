package io.github.tenol.microfab.client;

import io.github.tenol.microfab.czochralski.CrystalMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CrystalScreen extends AbstractContainerScreen<CrystalMenu> {
    public CrystalScreen(CrystalMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176; imageHeight = 175;
        titleLabelY = 7; inventoryLabelY = 81;
    }
    private void slot(GuiGraphics g, int x, int y) {
        g.fill(x-1,y-1,x+17,y+17,0xFF555555);
        g.fill(x,y,x+17,y+17,0xFFFFFFFF);
        g.fill(x,y,x+16,y+16,0xFF8B8B8B);
    }
    @Override protected void renderBg(GuiGraphics g, float pt, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x,y,x+176,y+175,0xFF333333);
        g.fill(x+1,y+1,x+175,y+174,0xFFC6C6C6);
        for (int xx : new int[]{24,54,134}) slot(g,x+xx,y+30);
        for (int r=0;r<3;r++) for (int c=0;c<9;c++) slot(g,x+8+c*18,y+93+r*18);
        for (int c=0;c<9;c++) slot(g,x+8+c*18,y+151);
        g.fill(x+82,y+32,x+119,y+44,0xFF606060);
        g.fill(x+83,y+33,x+83+35*menu.progress()/100,y+43,0xFF65A7A2);
        g.drawCenteredString(font, menu.progress()+"%",x+100,y+35,0xFFFFFFFF);
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font,title,8,7,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.crystal.stats",menu.rpm(),menu.heat()),8,55,0x404040,false);
        String status = menu.heat()<6 ? "heat" : menu.rpm()==0 ? "rpm" : "ready";
        g.drawString(font,Component.translatable("gui.microfab.crystal."+status),8,67,0x404040,false);
        g.drawString(font,playerInventoryTitle,8,81,0x404040,false);
        g.drawString(font,"16",24,19,0x404040,false);
        g.drawString(font,"1",54,19,0x404040,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        super.render(g,mx,my,pt);
        renderTooltip(g,mx,my);
    }
}
