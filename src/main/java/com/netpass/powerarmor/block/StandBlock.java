package com.netpass.powerarmor.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.Workshops;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class StandBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape BASE = box(0, 0, 0, 16, 2, 16);

    public StandBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack,
            net.minecraft.world.item.Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.powerarmor.stand_use")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.powerarmor.stand_take")
                .withStyle(net.minecraft.ChatFormatting.AQUA));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BASE;
    }

    public static boolean pack(Player player, PowerArmorEntity suit) {
        if (suit.isRemoved() || suit.isOccupied() || suit.transitioning() || suit.servicing() || suit.hatchMoving()) return false;
        Vec3 feet = DeckMotion.localFeet(suit);
        var pos = BlockPos.containing(feet);
        if (!suit.level().getBlockState(pos).is(Workshops.STAND.get()) ||
                Math.abs(feet.y - pos.getY() - .125) > .04 || !player.mayBuild()) return false;
        var frame = suit.packFrame();
        suit.discard();
        if (!player.addItem(frame)) player.drop(frame, false);
        player.displayClientMessage(Component.translatable("message.powerarmor.packed"), true);
        return true;
    }
}
