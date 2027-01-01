package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.*;
import io.github.tenol.microfab.port.IoBlock;
import io.github.tenol.microfab.sv.*;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class SvSmokeTest {
    private static void foundation(GameTestHelper h,int x0,int x1,int z0,int z1){
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)h.setBlock(new BlockPos(x,1,z),MicroFab.PLATFORM.get());
    }
    private static void clear(GameTestHelper h,int x0,int x1,int z0,int z1){
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)h.setBlock(new BlockPos(x,1,z),Blocks.AIR);
    }
    private static void wire(GameTestHelper h,BlockPos p){
        h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(p);h.assertTrue(e.add(0),"Wire placement");
    }
    private static void port(GameTestHelper h,BlockPos p,Direction front,boolean output){
        var io=MicroFab.IO.get();var level=h.getLevel();BlockPos pos=h.absolutePos(p);
        var state=io.placementState(level,pos,front);
        h.assertTrue(state!=null,"IO placement failed");h.setBlock(p,state);
        h.assertTrue(io.configure(level,pos,state.getValue(IoBlock.CHANNEL),output),"IO config failed");
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void svCompiler(GameTestHelper h){
        foundation(h,2,15,2,8);
        BlockPos gen=new BlockPos(2,7,2),a=new BlockPos(3,2,4),b=new BlockPos(6,2,2),out=new BlockPos(12,2,4);
        h.setBlock(gen,MicroFab.SV_GENERATOR.get());
        h.assertTrue(h.getBlockState(gen).is(MicroFab.SV_GENERATOR.get()),"High generator placement");
        // Unsupported redstone below the platform must be ignored.
        h.setBlock(new BlockPos(5,0,4),Blocks.REDSTONE_BLOCK);
        port(h,a,Direction.WEST,false);port(h,b,Direction.NORTH,false);port(h,out,Direction.EAST,true);
        for(int x=4;x<12;x++)wire(h,new BlockPos(x,2,4));
        wire(h,new BlockPos(6,2,3));
        BlockPos t=new BlockPos(4,2,7),r=new BlockPos(7,2,7),rs=new BlockPos(13,2,6);
        h.setBlock(t,GateRegistry.TFF.get().defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        h.setBlock(r,GateRegistry.DFF_R.get().defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        var rsBlock=GateRegistry.DFF_RS.get();var state=rsBlock.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST);
        h.setBlock(rs,state);rsBlock.setPlacedBy(h.getLevel(),h.absolutePos(rs),state,null,new ItemStack(rsBlock));
        var result=SvCompiler.compile(h.getLevel(),h.absolutePos(gen));
        h.assertTrue(result.success(),"Compile failed: "+result.errors());
        String code=result.source();
        h.assertTrue(code.startsWith("module main(")&&code.contains("input wire north")&&code.contains("output wire east"),"Module/ports");
        h.assertTrue(code.contains("(north | west)")&&code.contains("assign east = n"),"OR network missing");
        h.assertTrue(code.contains("always_ff @(posedge")&&code.contains(" ^ ")&&code.contains("or posedge"),"Flip-flop HDL missing");
        h.assertTrue(code.contains(" & ~")&&code.contains("else if"),"Reset priority missing");
        h.assertTrue(SvImportValidator.validate(code).isEmpty(),"Generated HDL rejected: "+SvImportValidator.validate(code));
        var first=new ItemStack(MicroFab.SV_SHEET.get());first.set(MicroFab.SV_SOURCE.get(),new SvSource(code));
        first.set(DataComponents.CUSTOM_NAME,Component.literal("same"));
        var second=first.copy();second.set(MicroFab.SV_SOURCE.get(),new SvSource("module main(); endmodule"));
        h.assertTrue(!ItemStack.isSameItemSameComponents(first,second),"Equal names lost distinct code");
        var reloaded=ItemStack.parse(h.getLevel().registryAccess(),first.save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(reloaded.get(MicroFab.SV_SOURCE.get()).code().equals(code),"Source component round trip");
        // Multi-channel side validation belongs to compilation, not placement.
        var io=MicroFab.IO.get();var level=h.getLevel();BlockPos extra=new BlockPos(9,2,2);
        h.assertTrue(io.configure(level,h.absolutePos(b),1,false),"Switch to bus");
        port(h,extra,Direction.NORTH,false);
        var conflict=SvCompiler.compile(level,h.absolutePos(gen));
        h.assertTrue(!conflict.success()&&conflict.errors().stream().anyMatch(c->c.getString().contains(h.absolutePos(extra).toShortString())),"Duplicate color not diagnosed");
        h.setBlock(extra,Blocks.AIR);h.assertTrue(io.configure(level,h.absolutePos(b),0,false),"Restore scalar");
        h.setBlock(new BlockPos(2,1,2),Blocks.AIR);
        h.assertTrue(h.getBlockState(gen).isAir(),"Generator remained after platform removal");
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(gen)).inflate(2)).stream()
                .anyMatch(item->item.getItem().is(MicroFab.SV_GENERATOR_ITEM.get())),"Generator did not drop");
        clear(h,2,15,2,8);h.succeed();
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void svImport(GameTestHelper h){
        String[] good={
            "module main(); endmodule",
            "module main(input wire north,output wire south); logic [3:0] q; always_ff @(posedge north) q <= q+1; assign south=q[0]; endmodule",
            "module main(input wire north,input wire east,output wire south); logic [3:0] q; always_ff @(posedge north or posedge east) if(east) q<=4'd0; else q<=q+1; assign south=q[0]; endmodule",
            "module main(input wire north,output wire south); wire [1:0] v; assign v[0]=north; assign v[1]=v[0]; assign south=v[1]; endmodule",
            "module main(input wire north_red,output logic north_white); always_comb if(north_red) north_white=1'b0; else north_white=1'b1; endmodule"
        };
        String[] bad={
            "module wrong(); endmodule",
            "module main(input wire foo); endmodule",
            "module main(input wire north,output wire north_red); endmodule",
            "module main(input wire [1:0] north); endmodule",
            "module main(input wire north,output wire north); endmodule",
            "module main(output wire south); endmodule",
            "module main(input wire north,output wire south); assign south=north; assign south=1'b0; endmodule",
            "module main(input wire north,output logic south); always_comb if(north) south=1'b1; endmodule",
            "module main(output wire south); wire a,b; assign a=~b; assign b=~a; assign south=a; endmodule",
            "module main(output wire south); assign south=~south; endmodule",
            "module main(input wire north,output logic south); wire r; assign r=~south; always_ff @(posedge north or posedge r) if(r) south<=1'b0; else south<=1'b1; endmodule",
            "module main(); initial #5; endmodule",
            "module main(output wire south); assign south=1'bx; endmodule",
            "module main(); endmodule module extra(); endmodule"
        };
        for(String sv:good)h.assertTrue(SvImportValidator.validate(sv).isEmpty(),"Valid HDL rejected: "+sv+" "+SvImportValidator.validate(sv));
        for(String sv:bad)h.assertTrue(!SvImportValidator.validate(sv).isEmpty(),"Invalid HDL accepted: "+sv);
        h.succeed();
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void svCycle(GameTestHelper h){
        foundation(h,2,9,2,7);
        BlockPos gen=new BlockPos(2,5,2),not=new BlockPos(5,2,4);
        h.setBlock(gen,MicroFab.SV_GENERATOR.get());
        h.setBlock(not,GateRegistry.gate(GateKind.NOT).defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        for(BlockPos p:new BlockPos[]{not.west(),not.east(),not.west().south(),not.south(),not.east().south()})wire(h,p);
        var result=SvCompiler.compile(h.getLevel(),h.absolutePos(gen));
        h.assertTrue(!result.success(),"Combination feedback compiled");
        h.assertTrue(result.errors().stream().anyMatch(c->c.toString().contains("sv.error.cycle")),"Wrong diagnostic");
        clear(h,2,9,2,7);h.succeed();
    }
}
