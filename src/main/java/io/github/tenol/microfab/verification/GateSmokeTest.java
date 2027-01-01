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
}
