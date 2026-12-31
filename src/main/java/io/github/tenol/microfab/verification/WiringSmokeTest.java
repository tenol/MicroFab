package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class WiringSmokeTest {
    private static final int FLOOR=Direction.DOWN.get3DDataValue();
    private static WiringEntity put(GameTestHelper h,BlockPos p,int slot){
        if(slot<6){
            Direction mount=Direction.from3DDataValue(slot);
            h.setBlock(p.relative(mount),Blocks.STONE);
        }
        if(!(h.getLevel().getBlockEntity(h.absolutePos(p)) instanceof WiringEntity))
            h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(p);
        h.assertTrue(e.add(slot),"Could not place wire part");
        return e;
    }
    private static int power(GameTestHelper h,BlockPos p,int slot){
        WiringEntity e=h.getBlockEntity(p);return e.part(slot).power();
    }
    private static void source(GameTestHelper h,BlockPos p,int power){
        h.setBlock(p,Blocks.TARGET);
        h.setBlock(p,Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,power));
    }
    @GameTest(template="wiring_test",timeoutTicks=80)
    public static void losslessAndNoFeedback(GameTestHelper h){
        for(int x=2;x<=22;x++)put(h,new BlockPos(x,2,2),FLOOR);
        source(h,new BlockPos(1,2,2),7);
        h.setBlock(new BlockPos(23,1,2),Blocks.STONE);
        h.setBlock(new BlockPos(23,2,2),Blocks.REDSTONE_WIRE);
        h.runAfterDelay(10,()->{
            h.assertTrue(power(h,new BlockPos(22,2,2),FLOOR)==7,"Long wire attenuated analog signal");
            h.assertTrue(h.getLevel().getSignal(h.absolutePos(new BlockPos(22,2,2)),Direction.WEST)==7,"Vanilla output is wrong");
            h.assertTrue(h.getBlockState(new BlockPos(23,2,2)).getValue(BlockStateProperties.POWER)==7,"Vanilla dust did not receive signal");
            h.setBlock(new BlockPos(1,2,2),Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(power(h,new BlockPos(22,2,2),FLOOR)==0,"Wire latched on its own dust output");
            h.assertTrue(h.getBlockState(new BlockPos(23,2,2)).getValue(BlockStateProperties.POWER)==0,"Dust stayed powered");
            source(h,new BlockPos(1,2,2),11);
            h.setBlock(new BlockPos(12,2,2),Blocks.AIR);
        });
        h.runAfterDelay(40,()->{
            h.assertTrue(power(h,new BlockPos(11,2,2),FLOOR)==11,"Input component not updated after split");
            h.assertTrue(power(h,new BlockPos(22,2,2),FLOOR)==0,"Disconnected component retained signal");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void strongestSource(GameTestHelper h){
        for(int x=2;x<=20;x++)put(h,new BlockPos(x,2,5),FLOOR);
        source(h,new BlockPos(1,2,5),5);
        source(h,new BlockPos(21,2,5),12);
        h.runAfterDelay(10,()->{
            h.assertTrue(power(h,new BlockPos(10,2,5),FLOOR)==12,"Maximum source was not selected");
            h.setBlock(new BlockPos(21,2,5),Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(power(h,new BlockPos(20,2,5),FLOOR)==5,"Network did not fall to the remaining source");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void cornersAndMultipart(GameTestHelper h){
        BlockPos top=new BlockPos(4,3,4),side=top.below().east();
        put(h,top,FLOOR);
        int west=Direction.WEST.get3DDataValue();
        put(h,side,west);
        put(h,side,FLOOR);
        put(h,side.east(),FLOOR);
        source(h,top.north(),9);
        // Another mounted wire shares the cell and joins the same circuit.
        put(h,top,Direction.SOUTH.get3DDataValue());
        h.runAfterDelay(10,()->{
            h.assertTrue(power(h,side,west)==9,"External corner failed");
            h.assertTrue(power(h,side.east(),FLOOR)==9,"Inner corner junction failed");
            h.assertTrue(power(h,top,Direction.SOUTH.get3DDataValue())==9,"Multipart wire was not connected");
            h.setBlock(top.below(),Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            WiringEntity sideEntity=h.getBlockEntity(side);
            h.assertTrue(sideEntity.part(west)==null&&sideEntity.part(FLOOR)!=null,"Unsupported part not removed independently");
            h.assertTrue(power(h,side.east(),FLOOR)==0,"Broken corner retained signal");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void vanillaDustBridge(GameTestHelper h){
        BlockPos start=new BlockPos(2,2,2),end=new BlockPos(7,2,2);
        put(h,start,FLOOR);put(h,end,FLOOR);
        for(int x=3;x<=6;x++){
            h.setBlock(new BlockPos(x,1,2),Blocks.STONE);
            h.setBlock(new BlockPos(x,2,2),Blocks.REDSTONE_WIRE);
        }
        source(h,start.west(),10);
        h.runAfterDelay(12,()->{
            h.assertTrue(power(h,end,FLOOR)==7,"Vanilla dust bridge should lose 3 levels, cable should not");
            h.setBlock(start.west(),Blocks.AIR);
        });
        h.runAfterDelay(30,()->{
            h.assertTrue(power(h,start,FLOOR)==0&&power(h,end,FLOOR)==0,"Dust bridge held a passive feedback loop");
            h.succeed();
        });
    }

    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void placementAndSupport(GameTestHelper h){
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos support=new BlockPos(4,2,4),target=support.above();
        h.setBlock(support,Blocks.STONE);
        h.setBlock(target.east(),Blocks.STONE);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var item=WireRegistry.WHITE_WIRE.get();
        player.setItemInHand(hand,new net.minecraft.world.item.ItemStack(item,2));
        var abs=h.absolutePos(support);
        var hit=new net.minecraft.world.phys.BlockHitResult(abs.getCenter().add(0,.5,0),Direction.UP,abs,false);
        h.assertTrue(item.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Floor placement failed");
        var wall=h.absolutePos(target.east());
        hit=new net.minecraft.world.phys.BlockHitResult(wall.getCenter().add(-.5,0,0),Direction.WEST,wall,false);
        h.assertTrue(item.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Wall placement failed");
        WiringEntity e=h.getBlockEntity(target);
        h.assertTrue(e.count()==2 && player.getItemInHand(hand).isEmpty(),"Two surfaces must share a cell and consume two items");
        h.runAfterDelay(5,()->{
            h.setBlock(support,Blocks.AIR);
            h.assertTrue(e.count()==1 && e.part(Direction.EAST.get3DDataValue())!=null,"Removing floor must retain separate wall part");
            h.setBlock(target.east(),Blocks.AIR);
        });
        h.runAfterDelay(10,()->{
            h.assertTrue(h.getBlockState(target).isAir(),"Unsupported wiring block stayed in the world");
            h.succeed();
        });
    }

}
