package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.GateBlock;
import io.github.tenol.microfab.port.IoBlock;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class IoSmokeTest {
    private static WiringEntity wire(GameTestHelper h,BlockPos pos,DyeColor color,boolean bus){
        h.setBlock(pos,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(pos);
        h.assertTrue(e.add(0,color,bus),"IO wire placement");
        return e;
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void ioPorts(GameTestHelper h){
        var level=h.getLevel();var io=MicroFab.IO.get();var platform=MicroFab.PLATFORM.get();
        for(int x=2;x<=14;x++)for(int z=3;z<=5;z++)h.setBlock(new BlockPos(x,1,z),platform);
        BlockPos in=new BlockPos(4,2,4),out=new BlockPos(11,2,4),extra=new BlockPos(7,2,5);
        BlockPos i=h.absolutePos(in),o=h.absolutePos(out),e=h.absolutePos(extra);
        var initial=io.placementState(level,i,Direction.WEST);
        h.assertTrue(initial!=null&&initial.getValue(IoBlock.CHANNEL)==0,"First port should be single");
        h.setBlock(in,initial);
        h.assertTrue(io.placementState(level,e,Direction.WEST)==null,"Second port allowed on single side");
        int red=DyeColor.RED.getId()+1;
        h.assertTrue(io.configure(level,i,red,false),"Cannot switch first port to bus");
        var additional=io.placementState(level,e,Direction.WEST);
        h.assertTrue(additional!=null&&additional.getValue(IoBlock.CHANNEL)>0,"Additional bus port not allowed");
        h.setBlock(extra,additional);
        h.assertTrue(io.configure(level,e,red,false),"Duplicate bus color prematurely rejected");
        h.assertTrue(!io.configure(level,i,0,false)&&!io.configure(level,e,0,false),"Mixed side allowed");
        h.setBlock(out,io.placementState(level,o,Direction.EAST));
        h.assertTrue(io.configure(level,o,red,true),"Output configuration failed");
        var src=wire(h,in.west(2),DyeColor.RED,false);
        var inBus=wire(h,in.west(),null,true);
        WiringEntity internal=null;
        for(int x=5;x<11;x++)internal=wire(h,new BlockPos(x,2,4),DyeColor.WHITE,false);
        final var inside=internal;
        var outBus=wire(h,out.east(),null,true);
        var dst=wire(h,out.east(2),DyeColor.RED,false);
        var other=wire(h,out.east().north(),DyeColor.BLUE,false);
        h.runAfterDelay(5,()->{
            h.setBlock(in.west(3),Blocks.TARGET);
            h.setBlock(in.west(3),Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,9));
        });
        h.runAfterDelay(6,()->{
            h.assertTrue(src.part(0).power()==9&&inBus.part(0).power(DyeColor.RED.getId())==9,"Input bus signal");
            h.assertTrue(inside.part(0).power()==9&&dst.part(0).power()==9&&outBus.part(0).power(DyeColor.RED.getId())==9,"Port delay or loss");
            h.assertTrue(other.part(0).power()==0,"Bus channels mixed");
            h.setBlock(in.west(3),Blocks.AIR);
        });
        h.runAfterDelay(7,()->{
            h.assertTrue(inside.part(0).power()==0&&dst.part(0).power()==0,"Port circuit latched");
            h.setBlock(out.east(3),Blocks.TARGET);
            h.setBlock(out.east(3),Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,12));
        });
        h.runAfterDelay(8,()->{
            h.assertTrue(dst.part(0).power()==12&&inside.part(0).power()==0,"OUT drove backwards");
            h.setBlock(in,Blocks.AIR);h.setBlock(out,Blocks.AIR);h.setBlock(extra,Blocks.AIR);
            for(int x=2;x<=14;x++)for(int z=3;z<=5;z++)h.setBlock(new BlockPos(x,1,z),Blocks.AIR);
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void wholeBus(GameTestHelper h){
        var level=h.getLevel();var io=MicroFab.IO.get();
        for(int x=2;x<=14;x++)for(int z=3;z<=5;z++)h.setBlock(new BlockPos(x,1,z),MicroFab.PLATFORM.get());
        BlockPos port=new BlockPos(7,2,4),p=h.absolutePos(port);
        h.setBlock(port,io.placementState(level,p,Direction.WEST));
        var state=level.getBlockState(p);var single=new WirePart(DyeColor.WHITE,false);
        h.assertTrue(IoBlock.accepts(state,Direction.EAST,single,0)&&!IoBlock.accepts(state,Direction.WEST,single,0)&&!IoBlock.accepts(state,Direction.NORTH,single,0),"Scalar terminal placement");
        h.assertTrue(io.configure(level,p,IoBlock.FULL_BUS,true),"Cannot configure whole bus");
        h.assertTrue(!level.getBlockState(p).getValue(IoBlock.OUTPUT),"Whole bus must be passive");
        h.assertTrue(io.placementState(level,h.absolutePos(port.north()),Direction.WEST)==null,"Whole-bus side is not exclusive");
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var full=level.getBlockState(p).setValue(GateBlock.FACING,facing);
            for(Direction side:Direction.values())
                h.assertTrue(IoBlock.accepts(full,side,new WirePart(null,true),0)==(side==facing.getOpposite()),"Wrong full bus face "+facing+" / "+side);
        }
        var left=wire(h,port.west(),null,true);var right=wire(h,port.east(),null,true);
        var red=wire(h,port.west(2),DyeColor.RED,false);var blue=wire(h,port.east(2),DyeColor.BLUE,false);
        int r=DyeColor.RED.getId(),b=DyeColor.BLUE.getId();
        h.runAfterDelay(3,()->{
            h.setBlock(port.west(3),Blocks.TARGET);
            h.setBlock(port.west(3),Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,9));
            h.setBlock(port.east(3),Blocks.TARGET);
            h.setBlock(port.east(3),Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,12));
        });
        h.runAfterDelay(4,()->{
            h.assertTrue(left.part(0).power(r)==9&&right.part(0).power(r)==0&&left.part(0).power(b)==0&&right.part(0).power(b)==12,"Whole bus bridged the front and back");
            h.assertTrue((left.part(0).connections & (1<<Direction.EAST.get3DDataValue()))==0,"Front bus visually connected");
            h.assertTrue((right.part(0).connections & (1<<Direction.WEST.get3DDataValue()))!=0,"Rear bus not visually connected");
            h.assertTrue(left.part(0).power(0)==0&&right.part(0).power(0)==0,"Whole bus mixed colors");
            h.setBlock(port.west(3),Blocks.AIR);h.setBlock(port.east(3),Blocks.AIR);
        });
        h.runAfterDelay(5,()->{
            h.assertTrue(red.part(0).power()==0&&blue.part(0).power()==0&&left.part(0).power()==0&&right.part(0).power()==0,"Whole bus latched");
            for(int x=2;x<=14;x++)for(int z=3;z<=5;z++)h.setBlock(new BlockPos(x,1,z),Blocks.AIR);
            h.succeed();
        });
    }
}
