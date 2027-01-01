package io.github.tenol.microfab.verification;

import io.github.tenol.microfab.MicroFab;
import io.github.tenol.microfab.platform.PlatformBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MicroFab.MOD_ID)
@PrefixGameTestTemplate(false)
public class PlatformSmokeTest {
    private static boolean ticking(ServerLevel level,ChunkPos chunk){
        var data=level.getDataStorage().computeIfAbsent(ForcedChunksSavedData.factory(),"chunks");
        return data.getBlockForcedChunks().getTickingChunks().values().stream()
                .anyMatch(chunks->chunks.contains(chunk.toLong()));
    }
    @GameTest(template="wiring_test",timeoutTicks=40)
    public static void platformOutlineAndChunkTicket(GameTestHelper h){
        ServerLevel level=h.getLevel();var platform=MicroFab.PLATFORM.get();
        BlockPos a=h.absolutePos(new BlockPos(4,2,4));
        if((a.getX()&15)==15)a=a.west();
        if((a.getZ()&15)==15)a=a.north();
        BlockPos b=a.east(),c=a.south(),d=c.east();
        ChunkPos chunk=new ChunkPos(a);
        level.setBlock(a,platform.defaultBlockState(),Block.UPDATE_ALL);
        h.assertTrue(ticking(level,chunk),"Platform did not acquire a ticking ticket");
        h.assertTrue(!platform.columnFree(level,a.above(20))&&!platform.columnFree(level,a.below()),"Duplicate column allowed");
        BlockPos duplicate=a.above(20);
        level.setBlock(duplicate,platform.defaultBlockState(),Block.UPDATE_ALL);
        h.assertTrue(!level.getBlockState(duplicate).is(platform),"Command bypassed column restriction");
        for(BlockPos p:new BlockPos[]{b,c,d})level.setBlock(p,platform.defaultBlockState(),Block.UPDATE_ALL);
        var nw=level.getBlockState(a);
        h.assertTrue(nw.getValue(PlatformBlock.NORTH)&&nw.getValue(PlatformBlock.WEST)
                &&!nw.getValue(PlatformBlock.SOUTH)&&!nw.getValue(PlatformBlock.EAST)
                &&!nw.getValue(PlatformBlock.SE),"Rectangle outline contains internal borders");
        level.setBlock(d,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        h.assertTrue(level.getBlockState(a).getValue(PlatformBlock.SE),"Missing concave corner");
        h.assertTrue(ticking(level,chunk),"Ticket removed with other platform blocks remaining");
        for(BlockPos p:new BlockPos[]{a,b,c})level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        h.assertTrue(!ticking(level,chunk),"Last platform block did not release ticket");
        h.assertTrue(platform.columnFree(level,a.above(20)),"Column remained blocked");
        h.succeed();
    }
}
