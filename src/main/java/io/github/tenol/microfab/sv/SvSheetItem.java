package io.github.tenol.microfab.sv;

import io.github.tenol.microfab.client.SvSheetScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The source is already synchronized in the item stack; opening it needs no server payload. */
public final class SvSheetItem extends Item {
    public SvSheetItem(Properties properties){super(properties);}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        ItemStack stack=player.getItemInHand(hand);
        if(level.isClientSide)SvSheetScreen.open(stack);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}
