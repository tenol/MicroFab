package io.github.tenol.microfab.verification;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.czochralski.CrystalCoreEntity;
import io.github.tenol.microfab.czochralski.CrystalMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class CrystalSmokeTest {
    private static Block create(String name) { return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name)); }
    private static void setBurner(GameTestHelper h, BlockPos p, boolean hot) {
        h.setBlock(p, create("blaze_burner").defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL,
                hot ? BlazeBurnerBlock.HeatLevel.SEETHING : BlazeBurnerBlock.HeatLevel.KINDLED));
        BlazeBurnerBlockEntity burner = h.getBlockEntity(p);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("isCreative",true);
        burner.loadWithComponents(tag,h.getLevel().registryAccess());
    }
    private static void build(GameTestHelper h, BlockPos c, Direction front) {
        Direction right=front.getClockWise();
        for (int y=-3;y<=1;y++) for(int z=-1;z<=1;z++) for(int x=-1;x<=1;x++){
            BlockPos p=c.relative(front,z).relative(right,x).above(y);
            if(y==-3) setBurner(h,p,(z+1)*3+x+1 <5);
            else if(y==-1&&x==0&&z==0) h.setBlock(p,create("fluid_tank"));
            else if(y==0&&x==0&&z==0) h.setBlock(p,MicroFab.CRYSTAL_CORE.get());
            else if(y==0&&x==0&&z==1) h.setBlock(p,MicroFab.CRYSTAL_PANEL.get());
            else if(y==0&&z==0&&x!=0) h.setBlock(p,create("gearbox").defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
            else h.setBlock(p,create("industrial_iron_block"));
        }
    }
    @GameTest(template="crystal_test",timeoutTicks=450)
    public static void production(GameTestHelper h) {
        BlockPos c=new BlockPos(3,4,3);
        Direction front=Direction.EAST, right=front.getClockWise();
        build(h,c,front);
        BlockPos motor=c.relative(right,2);
        h.setBlock(motor,create("creative_motor").defaultBlockState().setValue(CreativeMotorBlock.FACING,right.getOpposite()));
        h.runAfterDelay(12,()->{
            CreativeMotorBlockEntity m=h.getBlockEntity(motor);
            m.getBehaviour(ScrollValueBehaviour.TYPE).setValue(256);
            CrystalCoreEntity core=h.getBlockEntity(c);
            h.assertTrue(core.isPanel(h.absolutePos(c.relative(front))),"Rotated structure not formed");
            h.assertTrue(core.items.insertItem(0,new ItemStack(MicroFab.POLYCRYSTALLINE_SILICON.get(),17),false).getCount()==1,"Input limit incorrect");
            h.assertTrue(core.items.insertItem(1,new ItemStack(MicroFab.LOW_GRADE_MONOCRYSTALLINE_INGOT.get(),2),false).getCount()==1,"Seed limit incorrect");
        });
        h.runAfterDelay(40,()->{
            CrystalCoreEntity core=h.getBlockEntity(c);
            h.assertTrue(core.rpm()==256,"Kinetic power did not reach core");
            h.assertTrue(core.heat()==5&&core.percent()==0,"Reaction needs six superheated burners");
            setBurner(h,c.relative(front).relative(right).below(3),true);
        });
        h.runAfterDelay(70,()->{
            CrystalCoreEntity core=h.getBlockEntity(c);
            h.assertTrue(core.percent()>0,"Heated recipe did not progress");
            h.setBlock(c.relative(front).relative(right).below(3),Blocks.AIR);
        });
        h.runAfterDelay(76,()->{
            CrystalCoreEntity core=h.getBlockEntity(c);
            h.assertTrue(core.formed()&&core.isPanel(h.absolutePos(c.relative(front))),"Removing burner dismantled structure");
            h.assertTrue(core.heat()==5&&core.percent()==0&&core.hasIngredients(),"Heat loss must reset progress without dropping ingredients");
            setBurner(h,c.relative(front).relative(right).below(3),true);
        });
        h.runAfterDelay(400,()->{
            CrystalCoreEntity core=h.getBlockEntity(c);
            h.assertTrue(core.items.getStackInSlot(2).is(MicroFab.MONOCRYSTALLINE_INGOT.get()),"Ingot not produced");
            h.assertTrue(core.items.getStackInSlot(0).isEmpty()&&core.items.getStackInSlot(1).isEmpty(),"Input not consumed");
            var player=h.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(h.absolutePos(c.relative(front)).getCenter());
            CrystalMenu menu=new CrystalMenu(1,player.getInventory(),core,h.absolutePos(c.relative(front)));
            h.assertTrue(menu.stillValid(player),"Complete structure menu invalid");
            h.setBlock(c.above(),Blocks.AIR);
            h.runAfterDelay(3,()->{
                h.assertTrue(!menu.stillValid(player)&&core.items.getStackInSlot(2).isEmpty(),"Breaking casing did not dismantle inventory");
                h.succeed();
            });
        });
    }
}
