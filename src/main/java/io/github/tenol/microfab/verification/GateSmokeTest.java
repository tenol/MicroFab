package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.logic.*;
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
public class GateSmokeTest {
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void gateTruthTables(GameTestHelper h){
        var registered=new java.util.HashSet<GateBlock>();
        for(GateKind kind:GateKind.values()){
            GateBlock gate=GateRegistry.gate(kind);registered.add(gate);
            for(int mask=0;mask<(1<<kind.inputs());mask++){
                int n=Integer.bitCount(mask);
                boolean expected=switch(kind){
                    case AND,AND3 -> n==kind.inputs();
                    case NAND,NAND3 -> n!=kind.inputs();
                    case OR,OR3,BUF -> n>0;
                    case NOR,NOR3,NOT -> n==0;
                    case XOR,XOR3 -> n%2==1;
                    case XNOR,XNOR3 -> n%2==0;
                };
                h.assertTrue(kind.evaluate(n)==expected,"Incorrect truth table "+kind+" "+mask);
            }
            for(Direction front:Direction.Plane.HORIZONTAL){
                var state=gate.defaultBlockState().setValue(GateBlock.FACING,front).setValue(GateBlock.POWERED,true);
                for(Direction side:Direction.values()){
                    boolean port=side==front||side==front.getOpposite()&&kind.inputs()!=2||
                            side.getAxis().isHorizontal()&&side.getAxis()!=front.getAxis()&&kind.inputs()>=2;
                    h.assertTrue(gate.canConnectRedstone(state,h.getLevel(),h.absolutePos(new BlockPos(2,2,2)),side.getOpposite())==port,"Wrong gate port "+kind);
                    h.assertTrue(state.getSignal(h.getLevel(),h.absolutePos(new BlockPos(2,2,2)),side.getOpposite())==(side==front?15:0),"Wrong output face "+kind);
                }
            }
        }
        h.assertTrue(registered.size()==14,"Expected fourteen distinct gate blocks");
        h.succeed();
    }
    private static void source(GameTestHelper h,BlockPos p,int power){
        h.setBlock(p,Blocks.TARGET);
        h.setBlock(p,Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER,power));
    }
    private static WiringEntity wire(GameTestHelper h,BlockPos p){
        h.setBlock(p.below(),Blocks.STONE);
        h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity entity=h.getBlockEntity(p);
        h.assertTrue(entity.add(Direction.DOWN.get3DDataValue()),"Wire placement failed");
        return entity;
    }
    @GameTest(template="wiring_test",timeoutTicks=100)
    public static void gatePropagation(GameTestHelper h){
        BlockPos gatePos=new BlockPos(7,2,4);
        var and=GateRegistry.gate(GateKind.AND3);
        h.setBlock(gatePos.below(),Blocks.STONE);
        h.setBlock(gatePos,and.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        var input=wire(h,gatePos.west());
        source(h,gatePos.west().west(),8);
        source(h,gatePos.north(),15);
        var output=wire(h,gatePos.east());
        var not=GateRegistry.gate(GateKind.NOT);
        BlockPos notPos=gatePos.east(2);
        h.setBlock(notPos.below(),Blocks.STONE);
        h.setBlock(notPos,not.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        var inverted=wire(h,notPos.east());
        h.runAfterDelay(12,()->{
            h.assertTrue(input.part(0).power()==8,"Gate input wire has wrong signal");
            h.assertTrue(output.part(0).power()==0&&inverted.part(0).power()==15,"Initial AND/NOT output wrong");
            source(h,gatePos.south(),1);
        });
        h.runAfterDelay(26,()->{
            h.assertTrue(output.part(0).power()==15&&inverted.part(0).power()==0,"AND3 did not drive NOT through wire");
            h.setBlock(gatePos.west().west(),Blocks.AIR);
        });
        h.runAfterDelay(40,()->{
            h.assertTrue(output.part(0).power()==0&&inverted.part(0).power()==15,"Gate output stayed latched");
            h.succeed();
        });
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void equalWireAndBusTiming(GameTestHelper h){
        var buf=GateRegistry.gate(GateKind.BUF);
        BlockPos plainIn=new BlockPos(1,2,2),busIn=new BlockPos(1,2,5);
        BlockPos plainGate=new BlockPos(17,2,2),busGate=new BlockPos(17,2,5);
        BlockPos directGate=new BlockPos(3,2,8),directIn=directGate.west();
        WiringEntity plainEnd=null,busEnd=null;
        for(int x=2;x<=16;x++){
            plainEnd=wire(h,new BlockPos(x,2,2));
            BlockPos pos=new BlockPos(x,2,5);
            if(x==2||x==16)busEnd=wire(h,pos);
            else{
                h.setBlock(pos.below(),Blocks.STONE);h.setBlock(pos,WireRegistry.BLOCK.get());
                WiringEntity e=h.getBlockEntity(pos);h.assertTrue(e.add(0,null,true),"Bus placement failed");
            }
        }
        final WiringEntity plain=plainEnd,bundled=busEnd;
        for(BlockPos pos:new BlockPos[]{plainGate,busGate,directGate}){
            h.setBlock(pos.below(),Blocks.STONE);
            h.setBlock(pos,buf.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        }
        var a=wire(h,plainGate.east());var b=wire(h,busGate.east());var c=wire(h,directGate.east());
        h.runAfterDelay(5,()->{
            source(h,plainIn,13);source(h,busIn,13);source(h,directIn,13);
        });
        h.runAfterDelay(6,()->{
            h.assertTrue(plain.part(0).power()==13&&bundled.part(0).power()==13,
                    "Wire and bus must settle at the same tick without loss");
            h.assertTrue(a.part(0).power()==0&&b.part(0).power()==0&&c.part(0).power()==0,
                    "Gate output changed without one tick of delay");
        });
        h.runAfterDelay(7,()->{
            h.assertTrue(a.part(0).power()==15&&b.part(0).power()==15&&c.part(0).power()==15,
                    "Gate output did not propagate through both networks at the same tick");
            h.setBlock(plainIn,Blocks.AIR);h.setBlock(busIn,Blocks.AIR);h.setBlock(directIn,Blocks.AIR);
        });
        h.runAfterDelay(8,()->{
            h.assertTrue(plain.part(0).power()==0&&bundled.part(0).power()==0,
                    "Wire and bus fall times differ");
            h.assertTrue(a.part(0).power()==15&&b.part(0).power()==15&&c.part(0).power()==15,
                    "Gate falling transition was not delayed");
        });
        h.runAfterDelay(9,()->{
            h.assertTrue(a.part(0).power()==0&&b.part(0).power()==0&&c.part(0).power()==0,
                    "Falling transition did not propagate equally after one tick");
            h.succeed();
        });
    }

    private static void dff(GameTestHelper h,BlockPos pos){
        h.setBlock(pos.below(),Blocks.STONE);
        h.setBlock(pos,GateRegistry.DFF.get().defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void dffPulseCapture(GameTestHelper h){
        BlockPos pos=new BlockPos(5,2,4);
        dff(h,pos);
        var gate=GateRegistry.DFF.get();
        for(Direction front:Direction.Plane.HORIZONTAL){
            var state=gate.defaultBlockState().setValue(GateBlock.FACING,front).setValue(GateBlock.POWERED,true);
            for(Direction side:Direction.values()){
                boolean port=side==front||side==front.getOpposite()||side==front.getCounterClockWise();
                h.assertTrue(gate.canConnectRedstone(state,h.getLevel(),h.absolutePos(pos),side.getOpposite())==port,"DFF port");
                h.assertTrue(state.getSignal(h.getLevel(),h.absolutePos(pos),side.getOpposite())==(side==front?15:0),"DFF output face");
            }
        }
        var q=wire(h,pos.east());
        h.runAfterDelay(5,()->{source(h,pos.west(),7);source(h,pos.north(),10);});
        h.runAfterDelay(6,()->{
            h.assertTrue(q.part(0).power()==0,"DFF changed Q too early");
            h.setBlock(pos.west(),Blocks.AIR);h.setBlock(pos.north(),Blocks.AIR);
        });
        h.runAfterDelay(7,()->h.assertTrue(q.part(0).power()==15,"DFF lost captured D after CLK and D fell"));
        h.runAfterDelay(10,()->source(h,pos.north(),15));
        h.runAfterDelay(11,()->h.assertTrue(q.part(0).power()==15,"DFF cleared too early"));
        h.runAfterDelay(12,()->{
            h.assertTrue(q.part(0).power()==0,"DFF failed to capture low D");
            source(h,pos.west(),15);
        });
        h.runAfterDelay(14,()->{
            h.assertTrue(q.part(0).power()==0,"DFF transparent while CLK high");
            h.setBlock(pos.north(),Blocks.AIR);
        });
        h.runAfterDelay(16,()->source(h,pos.north(),15));
        h.runAfterDelay(17,()->h.assertTrue(q.part(0).power()==0,"DFF next edge changed Q too early"));
        h.runAfterDelay(18,()->{h.assertTrue(q.part(0).power()==15,"DFF next edge failed");h.succeed();});
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void dffSharedClock(GameTestHelper h){
        BlockPos a=new BlockPos(4,2,3),b=new BlockPos(15,2,3);
        dff(h,a);dff(h,b);
        var aq=wire(h,a.east());var bq=wire(h,b.east());
        for(int x=6;x<14;x++){
            BlockPos p=new BlockPos(x,2,3);
            h.setBlock(p.below(),Blocks.STONE);h.setBlock(p,WireRegistry.BLOCK.get());
            WiringEntity e=h.getBlockEntity(p);
            h.assertTrue(e.add(0,null,true),"Bus placement failed");
        }
        var bd=wire(h,b.west());
        h.runAfterDelay(5,()->{source(h,a.west(),15);source(h,a.north(),15);source(h,b.north(),15);});
        h.runAfterDelay(6,()->h.assertTrue(aq.part(0).power()==0&&bq.part(0).power()==0,"DFF Q early"));
        h.runAfterDelay(7,()->{
            h.assertTrue(aq.part(0).power()==15&&bd.part(0).power()==15&&bq.part(0).power()==0,"First edge raced through DFF chain");
            h.setBlock(a.west(),Blocks.AIR);h.setBlock(a.north(),Blocks.AIR);h.setBlock(b.north(),Blocks.AIR);
        });
        h.runAfterDelay(10,()->{source(h,a.north(),15);source(h,b.north(),15);});
        h.runAfterDelay(11,()->h.assertTrue(aq.part(0).power()==15&&bq.part(0).power()==0,"Second edge early"));
        h.runAfterDelay(12,()->{h.assertTrue(aq.part(0).power()==0&&bq.part(0).power()==15,"DFF chain failed on second edge");h.succeed();});
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void additionalFlipFlops(GameTestHelper h){
        var t=GateRegistry.TFF.get();var r=GateRegistry.DFF_R.get();var rs=GateRegistry.DFF_RS.get();
        BlockPos tp=new BlockPos(4,2,3),rp=new BlockPos(9,2,3),lp=new BlockPos(14,2,4),rr=lp.south();
        for(BlockPos p:new BlockPos[]{tp,rp,lp,rr})h.setBlock(p.below(),Blocks.STONE);
        h.setBlock(tp,t.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        h.setBlock(rp,r.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        var left=rs.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST);
        h.setBlock(lp,left);
        rs.setPlacedBy(h.getLevel(),h.absolutePos(lp),left,null,new net.minecraft.world.item.ItemStack(rs));
        h.assertTrue(h.getBlockState(rr).is(rs)&&h.getBlockState(rr).getValue(RsDffBlock.RIGHT),"RS right half missing");
        var tq=wire(h,tp.east());var rq=wire(h,rp.east());var q=wire(h,lp.east());
        h.setBlock(rr.east().below(),Blocks.STONE);h.setBlock(rr.east(),WireRegistry.BLOCK.get());
        WiringEntity nq=h.getBlockEntity(rr.east());
        h.assertTrue(nq.add(0,net.minecraft.world.item.DyeColor.RED,false),"Complement wire placement");
        h.runAfterDelay(5,()->{
            h.assertTrue(nq.part(0).power()==15&&q.part(0).power()==0,"Initial RS complement");
            source(h,tp.west(),15);source(h,rp.west(),15);source(h,lp.west(),15);
            source(h,tp.north(),15);source(h,rp.north(),15);source(h,lp.north(),15);
        });
        h.runAfterDelay(6,()->h.assertTrue(tq.part(0).power()==0&&rq.part(0).power()==0&&q.part(0).power()==0,"Flip-flop early Q"));
        h.runAfterDelay(7,()->{
            h.assertTrue(tq.part(0).power()==15&&rq.part(0).power()==15&&q.part(0).power()==15&&nq.part(0).power()==0,"Capture failed");
            h.setBlock(tp.north(),Blocks.AIR);source(h,rp.south(),15);source(h,rr.west(),15);
        });
        h.runAfterDelay(8,()->h.assertTrue(rq.part(0).power()==15&&q.part(0).power()==15,"Async reset early"));
        h.runAfterDelay(9,()->{
            h.assertTrue(rq.part(0).power()==0&&q.part(0).power()==0&&nq.part(0).power()==15,"Async reset failed");
            source(h,tp.north(),15);h.setBlock(rp.south(),Blocks.AIR);source(h,rr.south(),15);
        });
        h.runAfterDelay(11,()->{
            h.assertTrue(tq.part(0).power()==0&&rq.part(0).power()==0&&q.part(0).power()==0,"Toggle or reset priority failed");
            h.setBlock(rr.west(),Blocks.AIR);
        });
        h.runAfterDelay(13,()->{
            h.assertTrue(q.part(0).power()==15&&nq.part(0).power()==0,"Async set failed");
            h.setBlock(rr.south(),Blocks.AIR);h.setBlock(tp.west(),Blocks.AIR);h.setBlock(tp.north(),Blocks.AIR);
        });
        h.runAfterDelay(15,()->source(h,tp.north(),15));
        h.runAfterDelay(17,()->{
            h.assertTrue(tq.part(0).power()==0&&q.part(0).power()==15,"Hold failed");
            h.setBlock(rr,Blocks.AIR);
            h.assertTrue(h.getBlockState(lp).isAir(),"Paired block was not removed");
            h.succeed();
        });
    }
    private static WiringEntity wallWire(GameTestHelper h,BlockPos p,Direction mount){
        h.setBlock(p.relative(mount),Blocks.STONE);
        h.setBlock(p,WireRegistry.BLOCK.get());
        WiringEntity e=h.getBlockEntity(p);
        h.assertTrue(e.add(mount.get3DDataValue()),"Wall wire placement");
        return e;
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void gateWirePlane(GameTestHelper h){
        var buf=GateRegistry.gate(GateKind.BUF);
        BlockPos a=new BlockPos(5,2,3),b=new BlockPos(12,2,3);
        for(BlockPos p:new BlockPos[]{a,b}){
            h.setBlock(p.below(),Blocks.STONE);
            h.setBlock(p,buf.defaultBlockState().setValue(GateBlock.FACING,Direction.EAST));
        }
        int wall=Direction.SOUTH.get3DDataValue();
        var ai=wallWire(h,a.west(),Direction.SOUTH);var ao=wire(h,a.east());
        var bi=wire(h,b.west());var bo=wallWire(h,b.east(),Direction.SOUTH);
        source(h,a.west(2),15);source(h,b.west(2),15);
        h.runAfterDelay(8,()->{
            h.assertTrue(ai.part(wall).power()==15&&bi.part(0).power()==15,"Wire did not receive full block source");
            h.assertTrue((ai.part(wall).connections&(1<<Direction.EAST.get3DDataValue()))==0,"Wall wire renders an input arm");
            h.assertTrue((bo.part(wall).connections&(1<<Direction.WEST.get3DDataValue()))==0,"Wall wire renders an output arm");
            h.assertTrue(ao.part(0).power()==0&&bo.part(wall).power()==0,"Wall wire connected to gate");
            h.setBlock(a.west(),Blocks.AIR);h.setBlock(b.east(),Blocks.AIR);
            wire(h,a.west());wire(h,b.east());
        });
        h.runAfterDelay(16,()->{
            WiringEntity newBo=h.getBlockEntity(b.east());
            h.assertTrue(ao.part(0).power()==15&&newBo.part(0).power()==15,"Floor wire failed to connect");
            h.succeed();
        });
    }
}
