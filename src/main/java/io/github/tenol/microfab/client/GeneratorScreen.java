package io.github.tenol.microfab.client;

import io.github.tenol.microfab.sv.GeneratorMenu;
import io.github.tenol.microfab.sv.SvPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.ArrayList;
import java.util.List;

public final class GeneratorScreen extends AbstractContainerScreen<GeneratorMenu> {
    private EditBox name;private Button compile,importButton;
    private int offset,revision=-1;
    private List<FormattedCharSequence> lines=List.of();
    public GeneratorScreen(GeneratorMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=256;imageHeight=180;
    }
    @Override protected void init(){
        String previous=name==null?"":name.getValue();
        super.init();
        name=addRenderableWidget(new EditBox(font,leftPos+8,topPos+31,240,20,Component.translatable("gui.microfab.sv.name_or_file")));
        name.setMaxLength(64);name.setValue(previous);
        compile=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.sv.compile"),b->{
            PacketDistributor.sendToServer(new SvPackets.Request(menu.containerId,name.getValue()));
        }).bounds(leftPos+8,topPos+55,116,20).build());
        importButton=addRenderableWidget(Button.builder(Component.translatable("gui.microfab.sv.import"),b->{
            try{
                var file=SvImport.read(minecraft.gameDirectory.toPath(),name.getValue());
                PacketDistributor.sendToServer(new SvPackets.ImportRequest(menu.containerId,file.name(),file.source()));
            }catch(SvImport.Failure e){menu.receive(false,List.of(Component.translatable(e.key(),e.detail())));}
        }).bounds(leftPos+132,topPos+55,116,20).build());
        setInitialFocus(name);
    }
    private void updateLines(){
        if(revision==menu.revision())return;
        revision=menu.revision();offset=0;
        List<FormattedCharSequence> list=new ArrayList<>();
        for(Component c:menu.messages())list.addAll(font.split(c,232));
        lines=list;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        updateLines();compile.active=importButton.active=!name.getValue().isBlank();
        super.render(g,mx,my,partial);renderTooltip(g,mx,my);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xFF292929);
        g.fill(leftPos+1,topPos+1,leftPos+imageWidth-1,topPos+imageHeight-1,0xFFC6C6C6);
        g.fill(leftPos+8,topPos+91,leftPos+248,topPos+172,0xFF303030);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,6,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.sv.name_or_file"),8,20,0x404040,false);
        g.drawString(font,Component.translatable("gui.microfab.sv.results"),8,80,0x404040,false);
        for(int i=0;i<7&&offset+i<lines.size();i++)g.drawString(font,lines.get(offset+i),12,95+i*10,menu.success()?0xFF9CE59B:0xFFFFB1A8,false);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(x>=leftPos+8&&x<leftPos+248&&y>=topPos+91&&y<topPos+172){
            offset=Math.max(0,Math.min(Math.max(0,lines.size()-7),offset-(int)Math.signum(dy)));return true;
        }
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key!=256&&(name.keyPressed(key,scan,mods)||name.canConsumeInput()))return true;
        return super.keyPressed(key,scan,mods);
    }
}
