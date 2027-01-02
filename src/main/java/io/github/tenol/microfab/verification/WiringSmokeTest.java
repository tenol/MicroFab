package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.wiring.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class WiringSmokeTest {
    private static final int FLOOR=Direction.DOWN.get3DDataValue();
    private static WiringEntity put(GameTestHelper h,BlockPos p,int slot){return put(h,p,slot,DyeColor.WHITE);}
    private static WiringEntity put(GameTestHelper h,BlockPos p,int slot,DyeColor color){
        if(slot<6){
            Direction mount=Direction.from3DDataValue(slot);
            h.setBlock(p.relative(mount),Blocks.STONE);
        }
        if(!(h.getLevel().getBlockEntity(h.absolutePos(p)) instanceof WiringEntity))
            h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(p);
        h.assertTrue(e.add(slot,color),"Could not place wire part");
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
    public static void innerCornerGeometry(GameTestHelper h){
        for(Direction a:Direction.values())for(Direction b:Direction.values()){
            if(a.getAxis()==b.getAxis())continue;
            for(boolean firstBus:new boolean[]{false,true})for(boolean secondBus:new boolean[]{false,true}){
                WirePart[] parts=new WirePart[6];
                int x=a.get3DDataValue(),y=b.get3DDataValue();
                parts[x]=new WirePart(DyeColor.WHITE,firstBus);
                parts[y]=new WirePart(DyeColor.WHITE,secondBus);
                parts[x].connections=1<<y;parts[y].connections=1<<x;
                var first=WireGeometry.pieces(x,parts[x],j->parts[j]).getLast();
                var second=WireGeometry.pieces(y,parts[y],j->parts[j]).getLast();
                h.assertTrue(first.innerTrimmed()!=second.innerTrimmed(),"Inner bend needs exactly one owner");
                h.assertTrue(!first.box().intersects(second.box()),"Inner bend arms overlap");
                var f=first.box();var g=second.box();
                double dx=Math.max(f.minX-g.maxX,g.minX-f.maxX);
                double dy=Math.max(f.minY-g.maxY,g.minY-f.maxY);
                double dz=Math.max(f.minZ-g.maxZ,g.minZ-f.maxZ);
                h.assertTrue(dx<=0&&dy<=0&&dz<=0,"Inner bend arms have a gap");
            }
        }
        h.succeed();
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void exteriorCornerGeometry(GameTestHelper h){
        // The extra segment has two thickness dimensions and one width in every orientation.
        for(Direction mount:Direction.values())for(Direction turn:Direction.values()){
            if(mount.getAxis()==turn.getAxis())continue;
            WirePart part=new WirePart();
            part.connections=part.outerCorners=1<<turn.get3DDataValue();
            var boxes=WireGeometry.boxes(mount.get3DDataValue(),part);
            h.assertTrue(boxes.size()==3,"Missing exterior corner box");
            var corner=boxes.getLast();
            double[] sizes={corner.getXsize(),corner.getYsize(),corner.getZsize()};
            for(Direction.Axis axis:Direction.Axis.values()){
                double expected=axis==mount.getAxis()||axis==turn.getAxis()?2/16.0:3/16.0;
                h.assertTrue(sizes[axis.ordinal()]==expected,"Corner dimensions are wrong");
            }
        }
        BlockPos top=new BlockPos(4,3,4),side=top.below().east();
        int west=Direction.WEST.get3DDataValue();
        int eastMask=1<<Direction.EAST.get3DDataValue();
        WiringEntity first=put(h,top,FLOOR),second=put(h,side,west);
        h.runAfterDelay(10,()->{
            h.assertTrue(first.part(FLOOR).outerCorners==eastMask&&second.part(west).outerCorners==0,
                    "Exterior corner must have exactly one owner");
            var box=WireGeometry.boxes(FLOOR,first.part(FLOOR)).getLast();
            h.assertTrue(box.minX==1&&box.maxX==1+2/16.0&&box.minY==0&&box.maxY==2/16.0
                    &&box.minZ==6.5/16.0&&box.maxZ==9.5/16.0,"Corner must fill the gap between the arms");
            h.setBlock(side,Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(first.part(FLOOR).outerCorners==0,"Removed wire left a floating corner");
            h.succeed();
        });
    }

    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void coloredIsolation(GameTestHelper h){
        var items=new java.util.HashSet<net.minecraft.world.item.Item>();
        for(DyeColor color:DyeColor.values())items.add(WireRegistry.item(color));
        h.assertTrue(items.size()==16,"Expected sixteen registered wire colors");
        BlockPos w=new BlockPos(3,2,2),r=w.east();
        put(h,w.west(),FLOOR);WiringEntity white=put(h,w,FLOOR);
        WiringEntity red=put(h,r,FLOOR,DyeColor.RED);
        put(h,r.east(),FLOOR,DyeColor.RED);
        source(h,w.west().west(),11);
        BlockPos top=new BlockPos(10,3,7),side=top.below().east();
        int west=Direction.WEST.get3DDataValue(),south=Direction.SOUTH.get3DDataValue();
        WiringEntity topWire=put(h,top,FLOOR);
        WiringEntity sideWire=put(h,side,west,DyeColor.BLUE);
        put(h,top,south,DyeColor.GREEN); // different colors in the same cell
        source(h,top.north(),9);
        h.runAfterDelay(10,()->{
            h.assertTrue(white.part(FLOOR).power()==11&&red.part(FLOOR).power()==0,"Different colors leaked power");
            h.assertTrue((white.part(FLOOR).connections&(1<<Direction.EAST.get3DDataValue()))==0&&
                    (red.part(FLOOR).connections&(1<<Direction.WEST.get3DDataValue()))==0,"Different colors visually joined");
            h.assertTrue(topWire.part(FLOOR).power()==9&&sideWire.part(west).power()==0,"Different colors leaked through an exterior corner/support");
            h.assertTrue(topWire.part(FLOOR).outerCorners==0&&sideWire.part(west).outerCorners==0,"Mixed-color corner was rendered");
            h.assertTrue(topWire.part(south).power()==0,"Different colors in one block leaked");
            h.assertTrue(red.part(FLOOR).stack().is(WireRegistry.item(DyeColor.RED)),"Colored part does not drop its color");
            source(h,r.east().east(),6);
            h.setBlock(w.west().west(),Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(power(h,w,FLOOR)==0&&power(h,r,FLOOR)==6,"Colored networks must remain independent");
            h.succeed();
        });
    }

    private static WiringEntity bus(GameTestHelper h,BlockPos p,int slot,DyeColor jacket){
        h.setBlock(p.relative(Direction.from3DDataValue(slot)),Blocks.STONE);
        if(!(h.getLevel().getBlockEntity(h.absolutePos(p)) instanceof WiringEntity))
            h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(p);
        h.assertTrue(e.add(slot,jacket,true),"Could not place bus");
        return e;
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void independentBusChannels(GameTestHelper h){
        var items=new java.util.HashSet<net.minecraft.world.item.Item>();
        items.add(WireRegistry.bus(null));
        for(DyeColor color:DyeColor.values())items.add(WireRegistry.bus(color));
        h.assertTrue(items.size()==17,"Expected seventeen bus jackets");
        BlockPos first=new BlockPos(3,2,3),last=new BlockPos(17,2,3);
        for(int x=3;x<=17;x++)bus(h,new BlockPos(x,2,3),FLOOR,x<=4?DyeColor.RED:x==5?null:DyeColor.BLUE);
        put(h,first.west(),FLOOR,DyeColor.WHITE);
        put(h,first.north(),FLOOR,DyeColor.RED);
        put(h,last.east(),FLOOR,DyeColor.WHITE);
        put(h,last.south(),FLOOR,DyeColor.RED);
        put(h,last.north(),FLOOR,DyeColor.BLUE);
        BlockPos split=new BlockPos(10,2,4);
        WiringEntity isolated=bus(h,split,FLOOR,DyeColor.YELLOW);
        source(h,first.west().west(),7);
        source(h,first.north().north(),12);
        source(h,new BlockPos(9,2,2),15); // buses cannot read vanilla redstone directly
        h.runAfterDelay(10,()->{
            WirePart trunk=((WiringEntity)h.getBlockEntity(last)).part(FLOOR);
            h.assertTrue(trunk.power(DyeColor.WHITE.getId())==7&&trunk.power(DyeColor.RED.getId())==12,"Bus altered or merged analog channels");
            h.assertTrue(power(h,last.east(),FLOOR)==7&&power(h,last.south(),FLOOR)==12&&power(h,last.north(),FLOOR)==0,"Incorrect bus taps");
            h.assertTrue(isolated.part(FLOOR).power()==0&&isolated.part(FLOOR).connections==0,"Different bus jackets joined directly");
            h.assertTrue(trunk.stack().is(WireRegistry.bus(DyeColor.BLUE)),"Bus does not preserve jacket on drop");
            h.setBlock(first.north().north(),Blocks.AIR);
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(power(h,last.south(),FLOOR)==0&&power(h,last.east(),FLOOR)==7,"Bus channels latched or interfered");
            h.setBlock(new BlockPos(5,2,3),Blocks.AIR);
        });
        h.runAfterDelay(40,()->{
            h.assertTrue(power(h,last.east(),FLOOR)==0,"Disconnected bus retained power");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void busWireCorner(GameTestHelper h){
        BlockPos top=new BlockPos(5,3,5),side=top.below().east();
        int west=Direction.WEST.get3DDataValue();
        WiringEntity topBus=bus(h,top,FLOOR,null);
        WiringEntity sideWire=put(h,side,west,DyeColor.RED);
        put(h,top.west(),FLOOR,DyeColor.RED);
        source(h,side.north(),10);
        h.runAfterDelay(10,()->{
            WirePart p=topBus.part(FLOOR);
            h.assertTrue(p.power(DyeColor.RED.getId())==10&&p.power(DyeColor.WHITE.getId())==0,"Mixed-size corner did not transmit correct channel");
            h.assertTrue(power(h,top.west(),FLOOR)==10,"Bus output at mixed corner failed");
            h.assertTrue(p.outerCorners==(1<<Direction.EAST.get3DDataValue())&&sideWire.part(west).outerCorners==0,"Mixed corner not owned exactly once");
            var b=WireGeometry.boxes(FLOOR,p).getLast();
            h.assertTrue(b.getXsize()==2/16.0&&b.getYsize()==4/16.0&&b.getZsize()==3/16.0,"Wrong mixed-size corner dimensions");
            h.succeed();
        });
    }

    @GameTest(template="wiring_test",timeoutTicks=65)
    public static void vanillaDustBridge(GameTestHelper h){
        BlockPos start=new BlockPos(2,2,2),end=new BlockPos(7,2,2);
        put(h,start,FLOOR);put(h,end,FLOOR,DyeColor.RED);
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
        });
        h.runAfterDelay(10,()->{
            h.assertTrue(e.count()==1 && e.part(Direction.EAST.get3DDataValue())!=null,"Removing floor must retain separate wall part");
            h.setBlock(target.east(),Blocks.AIR);
        });
        h.runAfterDelay(15,()->{
            h.assertTrue(h.getBlockState(target).isAir(),"Unsupported wiring block stayed in the world");
            h.succeed();
        });
    }

    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void bulkRemovalNoDrops(GameTestHelper h){
        BlockPos target=new BlockPos(4,3,4),remaining=target.offset(5,0,0);
        put(h,target,FLOOR);
        put(h,target,Direction.NORTH.get3DDataValue());
        put(h,remaining,FLOOR);
        var level=h.getLevel();
        var area=new net.minecraft.world.phys.AABB(h.absolutePos(target)).inflate(1.0);
        h.runAfterDelay(2,()->{
            // Simulate a region replacement that clears supports before multipart blocks.
            h.setBlock(target.below(),Blocks.AIR);
            h.setBlock(target.north(),Blocks.AIR);
            h.setBlock(target,Blocks.AIR);
            h.setBlock(remaining.below(),Blocks.AIR);
        });
        h.runAfterDelay(8,()->{
            h.assertTrue(h.getBlockState(target).isAir(),"Bulk removal retained wire");
            h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,area).isEmpty(),"Bulk removal dropped wires");
            h.assertTrue(h.getBlockState(remaining).isAir(),"Unsupported wire stayed");
            var single=new net.minecraft.world.phys.AABB(h.absolutePos(remaining)).inflate(1);
            h.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,single).isEmpty(),"Ordinary support loss did not drop wire");
            h.succeed();
        });
    }

    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void directContactAndBareWire(GameTestHelper h){
        BlockPos wall=new BlockPos(7,2,3),left=wall.west(),right=wall.east();
        int east=Direction.EAST.get3DDataValue(),west=Direction.WEST.get3DDataValue();
        var a=put(h,left,east);var b=put(h,right,west);
        BlockPos first=new BlockPos(3,2,6),middle=first.east(),last=middle.east();
        var white=put(h,first,FLOOR,DyeColor.WHITE);
        var bare=put(h,middle,FLOOR,null);var red=put(h,last,FLOOR,DyeColor.RED);
        BlockPos bp=middle.south();h.setBlock(bp.below(),Blocks.STONE);h.setBlock(bp,WireRegistry.BLOCK.get());
        WiringEntity bus=h.getBlockEntity(bp);h.assertTrue(bus.add(FLOOR,null,true),"Bus placement");
        var part=bare.part(FLOOR);
        h.assertTrue(part.bare()&&part.width()==2/16.0&&part.thickness()==1/16.0,"Wrong bare dimensions");
        source(h,left.north(),11);source(h,first.west(),9);
        h.runAfterDelay(6,()->{
            h.assertTrue(a.part(east).power()==11&&b.part(west).power()==0,"Signal transmitted through wall");
            var abs=h.absolutePos(left);
            h.assertTrue(h.getLevel().getBlockState(abs).getDirectSignal(h.getLevel(),abs,Direction.WEST)==0,"Wire strongly powered support");
            h.assertTrue(white.part(FLOOR).power()==9&&part.power()==9&&red.part(FLOOR).power()==9,"Bare wire did not join colors");
            h.assertTrue(bus.part(FLOOR).power()==0,"Bare wire joined bus directly");
            h.assertTrue(part.stack().is(WireRegistry.BARE_WIRE.get()),"Wrong bare wire item");
            h.setBlock(first.west(),Blocks.AIR);h.setBlock(left.north(),Blocks.AIR);
            source(h,wall.north(),12);
        });
        h.runAfterDelay(9,()->{
            h.assertTrue(part.power()==0&&red.part(FLOOR).power()==0,"Bare wire latched");
            h.assertTrue(a.part(east).power()==0&&b.part(west).power()==0,"Wire received through solid block");
            h.succeed();
        });
    }
}
