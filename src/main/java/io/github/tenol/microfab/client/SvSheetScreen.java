package io.github.tenol.microfab.client;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.sv.SvSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Scrollable source viewer; no edits to the canonical code stored in the item. */
public final class SvSheetScreen extends Screen {
    private record Row(int line,FormattedCharSequence text){}
    private final String project;
    private final String source;
    private List<Row> rows=List.of();
    private int x,y,w,h,top,bottom,offset;
    private Component status=Component.empty();
    private boolean error;
    private SvSheetScreen(ItemStack stack){
        super(stack.getHoverName().copy());
        project=stack.getHoverName().getString();
        SvSource data=stack.get(MicroFab.SV_SOURCE.get());
        source=data==null?null:data.code();
    }
    public static void open(ItemStack stack){Minecraft.getInstance().setScreen(new SvSheetScreen(stack));}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        w=Math.min(680,width-20);h=Math.min(420,height-20);x=(width-w)/2;y=(height-h)/2;
        top=y+49;bottom=y+h-37;
        int buttonWidth=Math.min(120,(w-32)/2);
        addRenderableWidget(Button.builder(Component.translatable("gui.microfab.sv.export"),b->export())
                .bounds(x+8,y+22,buttonWidth,20).build()).active=source!=null;
        Button copy=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.sv.copy"),b->{})
                .bounds(x+12+buttonWidth,y+22,buttonWidth,20).build());
        copy.active=false;copy.setTooltip(Tooltip.create(Component.translatable("gui.microfab.sv.copy_later")));
        addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose())
                .bounds(x+w-80,y+h-25,72,20).build());
        rebuildRows();
    }
    private void rebuildRows(){
        if(source==null){rows=List.of();return;}
        List<Row> list=new ArrayList<>();String[] lines=source.split("\\R",-1);
        for(int i=0;i<lines.length;i++){
            // Keep the original file unchanged; only the on-screen view wraps long lines.
            String line=lines[i].replace("\t","    ");
            List<FormattedCharSequence> wrapped=font.split(Component.literal(line),Math.max(32,w-58));
            if(wrapped.isEmpty())list.add(new Row(i+1,Component.empty().getVisualOrderText()));
            else for(int j=0;j<wrapped.size();j++)list.add(new Row(j==0?i+1:0,wrapped.get(j)));
        }
        rows=list;scroll(0);
    }
    private int visible(){return Math.max(1,(bottom-top-6)/10);}
    private void scroll(int delta){offset=Math.max(0,Math.min(Math.max(0,rows.size()-visible()),offset+delta));}
    private void export(){
        if(source==null||minecraft==null)return;
        try{
            Path saved=SvExport.write(minecraft.gameDirectory.toPath(),project,source);
            status=Component.translatable("gui.microfab.sv.saved",saved.getFileName().toString());error=false;
        }catch(IOException|RuntimeException ex){
            status=Component.translatable("gui.microfab.sv.export_failed");error=true;
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial){
        super.renderBackground(g,mx,my,partial);
        g.fill(x,y,x+w,y+h,0xFF35383A);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xFFBDBDBD);
        g.drawString(font,font.plainSubstrByWidth(title.getString(),w-16),x+8,y+8,0xFF303030,false);
        g.fill(x+8,top,x+w-8,bottom,0xFF202428);
        g.fill(x+9,top+1,x+42,bottom-1,0xFF30363B);
        g.enableScissor(x+9,top+1,x+w-15,bottom-1);
        if(source==null)g.drawString(font,Component.translatable("gui.microfab.sv.no_source"),x+46,top+6,0xFFFFB1A8,false);
        for(int i=0;i<visible()&&offset+i<rows.size();i++){
            Row row=rows.get(offset+i);int py=top+4+i*10;
            if(row.line>0)g.drawString(font,Integer.toString(row.line),x+12,py,0xFF9BA4AC,false);
            g.drawString(font,row.text,x+46,py,0xFFE2E5E8,false);
        }
        g.disableScissor();
        if(rows.size()>visible()){
            int track=bottom-top-4,thumb=Math.max(8,track*visible()/rows.size());
            int at=top+2+(track-thumb)*offset/Math.max(1,rows.size()-visible());
            g.fill(x+w-14,top+2,x+w-10,bottom-2,0xFF454C50);
            g.fill(x+w-14,at,x+w-10,at+thumb,0xFF9AA1A5);
        }
        String text=status.getString();
        if(text.isEmpty())text=Component.translatable("gui.microfab.sv.export_path").getString();
        g.drawString(font,font.plainSubstrByWidth(text,w-98),x+8,y+h-18,error?0xFF9F2020:0xFF303030,false);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(mx>=x&&mx<x+w&&my>=top&&my<bottom){scroll(-(int)Math.signum(dy)*3);return true;}
        return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button==0&&mx>=x+w-16&&mx<x+w-7&&my>=top&&my<bottom&&rows.size()>visible()){
            offset=(int)((my-top)/(bottom-top)*(rows.size()-visible()));scroll(0);return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        switch(key){
            case 266 -> {scroll(-visible());return true;}
            case 267 -> {scroll(visible());return true;}
            case 268 -> {offset=0;return true;}
            case 269 -> {offset=Math.max(0,rows.size()-visible());return true;}
            default -> {return super.keyPressed(key,scan,mods);}
        }
    }
}
