package io.github.tenol.microfab.reactor;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import io.github.tenol.microfab.MicroFab;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;

public final class ReactorPanelBlock extends BaseEntityBlock {
    public static final MapCodec<ReactorPanelBlock> CODEC = simpleCodec(ReactorPanelBlock::new);
    // FACING points away from the tank; the panel occupies the two pixels nearest the tank.
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public ReactorPanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (!face.getAxis().isHorizontal()) return null;
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        BlockState state = defaultBlockState().setValue(FACING, face);
        if (!state.canSurvive(level, pos)) return null;
        if (level.getBlockEntity(pos.relative(face.getOpposite())) instanceof FluidTankBlockEntity part) {
            FluidTankBlockEntity tank = part.getControllerBE();
            if (tank != null && (tank.boiler.isActive() || ReactorPanelBlockEntity.findPanel(level, tank) != null)) return null;
        }
        return state;
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos support = pos.relative(state.getValue(FACING).getOpposite());
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(support).getBlock())
                .equals(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank"));
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.canSurvive(level, pos) ? super.updateShape(state, direction, neighbor, level, pos, neighborPos)
                : Blocks.AIR.defaultBlockState();
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case NORTH -> Block.box(0, 0, 14, 16, 16, 16);
            case SOUTH -> Block.box(0, 0, 0, 16, 16, 2);
            case EAST -> Block.box(0, 0, 0, 2, 16, 16);
            case WEST -> Block.box(14, 0, 0, 16, 16, 16);
            default -> Block.box(0, 0, 14, 16, 16, 16);
        };
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReactorPanelBlockEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, MicroFab.REACTOR_PANEL_BE.get(), ReactorPanelBlockEntity::tick);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ReactorPanelBlockEntity panel) {
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) panel.collectOrInspect(player);
                else panel.selectNext(player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ReactorPanelBlockEntity panel) {
            if (FluidUtil.getFluidHandler(stack).isPresent()) {
                if (!level.isClientSide) FluidUtil.interactWithFluidHandler(player, hand, panel.fluidPort(null));
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (panel.acceptsItem(stack)) {
                if (!level.isClientSide) panel.insertByHand(player, stack);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!state.is(replacement.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ReactorPanelBlockEntity panel) panel.dropContents();
        super.onRemove(state, level, pos, replacement, moving);
    }
}
