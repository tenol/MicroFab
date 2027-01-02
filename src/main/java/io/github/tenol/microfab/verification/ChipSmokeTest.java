package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.chip.*;
import io.github.tenol.microfab.sv.*;
import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class ChipSmokeTest {
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void scalarHierarchyAndSelectors(GameTestHelper h){
        String code="module main(input wire south,output wire north); assign north=~south; endmodule";
        var lib=SvHierarchy.library(code);
        String nested="module main(input wire south,output wire north); wire n; "+lib.root()+
                " a(.south(south),.north(n)); "+lib.root()+" b(.south(n),.north(north)); endmodule\n"+String.join("\n",lib.modules().values());
        h.assertTrue(SvImportValidator.validate(nested).isEmpty(),"Hierarchy rejected: "+SvImportValidator.validate(nested));
        var program=SvChipProgram.compile(nested);
        h.assertTrue(program.step(Map.of("south",true),new HashMap<>(),new HashMap<>()).get("north"),"Nested NOT pair failed");
        h.assertTrue(!program.step(Map.of("south",false),new HashMap<>(),new HashMap<>()).get("north"),"Nested NOT pair failed low");
        var mux=SvChipProgram.compile(MultiplexerBlock.source(false));
        var demux=SvChipProgram.compile(MultiplexerBlock.source(true));
        for(int channel=0;channel<16;channel++){
            Map<String,Boolean> in=new HashMap<>();
            for(int bit=0;bit<4;bit++)in.put("west_"+DyeColor.byId(bit).getName(),(channel&(1<<bit))!=0);
            in.put("south_"+DyeColor.byId(channel).getName(),true);
            h.assertTrue(mux.step(in,new HashMap<>(),new HashMap<>()).get("north"),"MUX wrong channel "+channel);
            in.put("south_"+DyeColor.byId(channel).getName(),false);in.put("south_"+DyeColor.byId((channel+1)%16).getName(),true);
            h.assertTrue(!mux.step(in,new HashMap<>(),new HashMap<>()).get("north"),"MUX leaked");
            in.put("south",true);var out=demux.step(in,new HashMap<>(),new HashMap<>());
            for(int i=0;i<16;i++)h.assertTrue(out.get("north_"+DyeColor.byId(i).getName())==(i==channel),"DEMUX wrong channel");
        }
        String ff="module main(input wire south,input wire west,output logic north); always_ff @(posedge west) north<=south; endmodule";
        program=SvChipProgram.compile(ff);Map<String,Boolean> regs=new HashMap<>(),edges=new HashMap<>();
        h.assertTrue(program.step(Map.of("west",true,"south",true),regs,edges).get("north"),"DFF did not capture");
        h.assertTrue(program.step(Map.of("west",true,"south",false),regs,edges).get("north"),"DFF changed without edge");
        h.assertTrue(program.step(Map.of("west",false,"south",false),regs,edges).get("north"),"DFF lost state");
        h.assertTrue(!program.step(Map.of("west",true,"south",false),regs,edges).get("north"),"DFF missed second edge");
        h.succeed();
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void compilePlacedChip(GameTestHelper h){
        for(int x=2;x<=8;x++)for(int z=2;z<=8;z++)h.setBlock(new BlockPos(x,1,z),MicroFab.PLATFORM.get());
        BlockPos generator=new BlockPos(2,5,2),chip=new BlockPos(5,2,5),south=chip.south(2),north=chip.north(2);
        h.setBlock(generator,MicroFab.SV_GENERATOR.get());
        h.setBlock(chip,MicroFab.CHIP.get().defaultBlockState().setValue(GateBlock.FACING,Direction.NORTH));
        ChipEntity e=h.getBlockEntity(chip);e.install("module main(input wire south,output wire north); assign north=~south; endmodule","Nested");
        var io=MicroFab.IO.get();var level=h.getLevel();
        h.setBlock(south,io.placementState(level,h.absolutePos(south),Direction.SOUTH));
        h.setBlock(north,io.placementState(level,h.absolutePos(north),Direction.NORTH));
        h.assertTrue(io.configure(level,h.absolutePos(north),0,true),"Output port configuration failed");
        for(BlockPos p:List.of(chip.south(),chip.north())){
            h.setBlock(p,WireRegistry.BLOCK.get());WiringEntity w=h.getBlockEntity(p);w.add(0);
        }
        var result=SvCompiler.compile(level,h.absolutePos(generator));
        h.assertTrue(result.success(),"Chip compilation failed: "+result.errors());
        h.assertTrue(result.source().contains("endmodule")&&result.source().contains("module mf_"),"Child module missing");
        var compiled=SvChipProgram.compile(result.source());
        h.assertTrue(compiled.step(Map.of("south",false),new HashMap<>(),new HashMap<>()).get("north"),"Compiled child output incorrect");
        h.assertTrue(!compiled.step(Map.of("south",true),new HashMap<>(),new HashMap<>()).get("north"),"Compiled child ignored input");
        for(int x=2;x<=8;x++)for(int z=2;z<=8;z++)h.setBlock(new BlockPos(x,1,z),Blocks.AIR);
        h.succeed();
    }
    @GameTest(template="wiring_test",timeoutTicks=50)
    public static void placedChip(GameTestHelper h){
        BlockPos p=new BlockPos(5,2,5);
        h.setBlock(p,MicroFab.CHIP.get().defaultBlockState().setValue(GateBlock.FACING,Direction.NORTH));
        ChipEntity e=h.getBlockEntity(p);
        e.install("module main(input wire south,output wire north); assign north=~south; endmodule","NOT");
        h.setBlock(p.north().below(),Blocks.STONE);h.setBlock(p.north(),WireRegistry.BLOCK.get());
        WiringEntity wire=h.getBlockEntity(p.north());wire.add(0);
        h.runAfterDelay(8,()->{
            h.assertTrue(wire.part(0).power()==15,"Chip output did not propagate");
            h.setBlock(p.south(),Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(16,()->{
            h.assertTrue(wire.part(0).power()==0,"Chip ignored input");
            h.assertTrue(e.stack().get(MicroFab.SV_SOURCE.get()).code().contains("assign north"),"Source not preserved");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void configurableSelectorsAndFullBusExport(GameTestHelper h){
        for(int bits=1;bits<=4;bits++){
            int count=1<<bits;
            var mux=SvChipProgram.compile(MultiplexerBlock.source(false,bits));
            var demux=SvChipProgram.compile(MultiplexerBlock.source(true,bits));
            h.assertTrue(mux.pins().size()==count+bits+1&&demux.pins().size()==count+bits+1,"Selector pin count");
            for(int channel=0;channel<count;channel++){
                Map<String,Boolean> input=new HashMap<>();
                for(int bit=0;bit<bits;bit++)input.put("west_"+DyeColor.byId(bit).getName(),(channel&(1<<bit))!=0);
                input.put("south_"+DyeColor.byId(channel).getName(),true);
                h.assertTrue(mux.step(input,new HashMap<>(),new HashMap<>()).get("north"),"Configured MUX");
                input.put("south",true);
                var out=demux.step(input,new HashMap<>(),new HashMap<>());
                for(int i=0;i<count;i++)h.assertTrue(out.get("north_"+DyeColor.byId(i).getName())==(i==channel),"Configured DEMUX");
            }
        }
        BlockPos selector=new BlockPos(12,2,5);
        h.setBlock(selector,MicroFab.MUX.get());
        ChipEntity e=h.getBlockEntity(selector);
        h.assertTrue(e.program().pins().size()==21,"Default selector width");
        h.assertTrue(MicroFab.MUX.get().configure(h.getLevel(),h.absolutePos(selector),2)&&e.program().pins().size()==7,"Selector did not reconfigure");
        for(int x=2;x<=8;x++)for(int z=2;z<=8;z++)h.setBlock(new BlockPos(x,1,z),MicroFab.PLATFORM.get());
        BlockPos generator=new BlockPos(2,5,2),chip=new BlockPos(5,2,6),port=new BlockPos(5,2,3);
        h.setBlock(generator,MicroFab.SV_GENERATOR.get());
        h.setBlock(chip,MicroFab.CHIP.get().defaultBlockState().setValue(GateBlock.FACING,Direction.NORTH));
        ChipEntity ce=h.getBlockEntity(chip);
        ce.install("module main(output wire north); assign north=1'b1; endmodule","Constant");
        var io=MicroFab.IO.get();var level=h.getLevel();
        h.setBlock(port,io.placementState(level,h.absolutePos(port),Direction.NORTH));
        h.assertTrue(io.configure(level,h.absolutePos(port),io.FULL_BUS,false),"Full bus configuration");
        h.setBlock(port.south(),WireRegistry.BLOCK.get());
        WiringEntity bus=h.getBlockEntity(port.south());bus.add(0,null,true);
        h.setBlock(chip.north(),WireRegistry.BLOCK.get());
        WiringEntity red=h.getBlockEntity(chip.north());red.add(0,DyeColor.RED,false);
        var result=SvCompiler.compile(level,h.absolutePos(generator));
        h.assertTrue(result.success(),"Full bus export: "+result.errors());
        h.assertTrue(result.source().contains("output wire north_red")&&result.source().contains("input wire north_white"),"Full bus direction inference");
        h.assertTrue(SvImportValidator.validate(result.source()).isEmpty(),"Full bus source invalid");
        h.assertTrue(SvChipProgram.compile(result.source()).step(Map.of(),new HashMap<>(),new HashMap<>()).get("north_red"),"Compiled full bus output");
        for(int x=2;x<=8;x++)for(int z=2;z<=8;z++)h.setBlock(new BlockPos(x,1,z),Blocks.AIR);
        h.succeed();
    }
}
