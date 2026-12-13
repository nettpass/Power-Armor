package com.netpass.powerarmor.registry;

import com.mojang.serialization.MapCodec;
import com.netpass.powerarmor.item.PowerCellItem;
import com.netpass.powerarmor.suit.Battery;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** Transfer the ingredient, including partial charge. Crafting a frame must never refill a cell. */
public final class FrameRecipe extends ShapedRecipe {
    private FrameRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(null), recipe.showNotification());
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        var frame = super.assemble(input, registries);
        for (var stack : input.items()) {
            if (stack.getItem() instanceof PowerCellItem) {
                var b = Battery.from(stack);
                frame.set(PADataComponents.BATTERY, new Battery(b.tier(), b.energy(), b.remainder(), false));
                break;
            }
        }
        return frame;
    }

    @Override public RecipeSerializer<?> getSerializer() { return Workshops.FRAME.get(); }

    public static final class Serializer implements RecipeSerializer<FrameRecipe> {
        private final ShapedRecipe.Serializer vanilla = new ShapedRecipe.Serializer();
        @Override public MapCodec<FrameRecipe> codec() { return vanilla.codec().xmap(FrameRecipe::new, r -> r); }
        @Override public StreamCodec<RegistryFriendlyByteBuf, FrameRecipe> streamCodec() {
            return vanilla.streamCodec().map(FrameRecipe::new, r -> r);
        }
    }
}
