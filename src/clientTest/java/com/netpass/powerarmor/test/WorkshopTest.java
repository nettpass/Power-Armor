package com.netpass.powerarmor.test;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.block.Charger;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.*;
import com.netpass.powerarmor.suit.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class WorkshopTest {
    private static final BlockPos BASE = new BlockPos(0,-59,99), DOCK = BASE.west(2);
    private static final Battery PARTIAL = new Battery(2,247,.625,false);
    private static PowerArmorEntity suit;

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
        PowerArmor.LOGGER.info("WORKSHOP CHECK {}", detail);
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
    }

    private static void place(ServerPlayer p, ItemStack stack, BlockPos pos) {
        p.setItemInHand(MAIN_HAND, stack);
        var result = stack.useOn(new UseOnContext(p,MAIN_HAND,hit(pos)));
        check(result.consumesAction() && stack.isEmpty(), "survival placement at " + pos);
    }

    private static void useDock(ServerPlayer p, ItemStack stack) {
        p.setItemInHand(MAIN_HAND,stack);
        var level = p.serverLevel();
        level.getBlockState(DOCK).useItemOn(stack,level,p,MAIN_HAND,hit(DOCK));
    }

    private static ItemStack craft(ServerPlayer p, String name) {
        var level = p.serverLevel();
        var recipes = level.getRecipeManager();
        var id = PowerArmor.id(name);
        var recipe = (ShapedRecipe) recipes.byKey(id).orElseThrow().value();
        var grid = recipe.getIngredients().stream()
                .map(i -> i.isEmpty() ? ItemStack.EMPTY : i.getItems()[0].copy()).toList();
        var input = CraftingInput.of(3, 3, grid);
        var match = recipes.getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        check(match.id().equals(id), "workbench recipe " + id);
        return match.value().assemble(input, level.registryAccess());
    }

    static void run(ServerPlayer p, int tick) {
        var level = p.serverLevel();
        var dock = (Charger)level.getBlockEntity(DOCK);
        switch (tick) {
            case 1 -> {
                p.getInventory().clearContent();
                p.connection.teleport(.85,-59,95.5,12,3);
                p.setYRot(0);
                place(p,new ItemStack(PAItems.STAND.get()),BASE.below());
                place(p,new ItemStack(PAItems.CHARGER.get()),DOCK.below());
                var frame = new ItemStack(PAItems.frame(SuitSeries.T60));
                frame.set(PADataComponents.BATTERY,PARTIAL);
                place(p,frame,BASE);
                suit = level.getEntitiesOfClass(PowerArmorEntity.class,new AABB(BASE)).getFirst();
                check(suit.battery().equals(PARTIAL) && suit.capacity()==2500, "capacity follows installed cell");
            }
            case 6 -> p.connection.teleport(.85,-59,95.5,12,3);
            case 7, 15, 23 -> {
                int tier = (tick + 1) / 8;
                var stack = craft(p, switch (tier) {
                    case Battery.BASIC -> "power_cell";
                    case Battery.ADVANCED -> "advanced_cell";
                    default -> "elite_cell";
                });
                var empty = new Battery(tier, 0, 0, false);
                check(stack.is(PAItems.DEPLETED_CORE.get()) && stack.getCount() == (tier == Battery.BASIC ? 2 : 1)
                        && empty.equals(stack.get(PADataComponents.BATTERY)), "craft depleted tier " + tier);
                useDock(p, stack);
                check(dock.battery().equals(empty) && dock.receiveEnergy(100, false) == 100, "charge crafted tier " + tier);
            }
            case 12, 20, 28 -> {
                int tier = (tick - 4) / 8;
                var charged = dock.take();
                check(Battery.from(charged).equals(new Battery(tier, 1, 0, false)) && dock.getEnergyStored() == 0,
                        "first charge preserves tier " + tier);
                p.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
                if (tier == Battery.ELITE) check(Battery.from(craft(p, "fusion_core")).equals(Battery.full(Battery.FUSION)),
                        "crafted fusion core remains full");
            }
            case 37 -> {
                p.connection.teleport(.5,-59,97.5,0,0);
                p.setShiftKeyDown(true);
                suit.interact(p,MAIN_HAND);
                p.setShiftKeyDown(false);
                check(suit.removing(),"extract charged cell from closed back");
            }
            case 80 -> {
                var cell = p.getInventory().items.stream().filter(s -> s.is(PAItems.ADVANCED.get())).findFirst().orElseThrow();
                check(!suit.coreInstalled() && suit.capacity()==0 && Battery.from(cell).equals(PARTIAL), "fraction preserved");
                var recipe = level.getRecipeManager().byKey(PowerArmor.id("t45_frame")).orElseThrow().value();
                var ingredients = recipe.getIngredients().stream().map(i -> i.isEmpty() ? ItemStack.EMPTY :
                        i.test(new ItemStack(PAItems.POWER_CELL.get())) ? new Battery(1,89,.5,false).stack()
                                : i.getItems()[0].copy()).toList();
                var input = net.minecraft.world.item.crafting.CraftingInput.of(3,3,ingredients);
                var result = ((com.netpass.powerarmor.registry.FrameRecipe)recipe).assemble(input,level.registryAccess());
                check(Battery.inFrame(result).equals(new Battery(1,89,.5,false)), "crafting preserves fractional charge");
                var copy = cell.copy();
                p.getInventory().clearContent();
                useDock(p,Battery.full(4).stack());
                useDock(p,new Battery(4,0,0,false).stack());
                check(dock.battery().equals(Battery.NONE), "reject fresh and spent fusion cores");
                useDock(p,copy);
                check(copy.isEmpty() && dock.battery().equals(PARTIAL), "dock accepts partly spent cell");
                for (var face : Direction.values()) {
                    var port = level.getCapability(Capabilities.EnergyStorage.BLOCK,DOCK,face);
                    check(port!=null && port.receiveEnergy(9999,true)==2000 && !port.canExtract(), "simulate FE " + face);
                }
                var feInput = level.getCapability(Capabilities.EnergyStorage.BLOCK,DOCK,Direction.UP);
                check(feInput.receiveEnergy(9999,false)==2000 && level.getCapability(Capabilities.EnergyStorage.BLOCK,
                        DOCK,Direction.WEST).receiveEnergy(2000,false)==0, "shared FE budget");
                var restored = new Charger(DOCK,dock.getBlockState());
                restored.loadWithComponents(dock.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
                check(restored.getEnergyStored()==2000 && restored.battery().equals(PARTIAL),"station saved");
            }
            case 93 -> {
                check(dock.getEnergyStored()==0 && dock.battery().energy()==267, "2000 FE converted into 20 units");
                level.getBlockState(DOCK).useWithoutItem(level,p,hit(DOCK));
                var cell = p.getInventory().items.stream().filter(s -> s.is(PAItems.ADVANCED.get())).findFirst().orElseThrow().copy();
                p.getInventory().clearContent();
                p.setItemInHand(MAIN_HAND,cell);
                p.connection.teleport(.5,-59,97.5,0,ModelStyle.tall() ? -6 : 6);
                suit.interact(p,MAIN_HAND);
                check(suit.servicing() && cell.isEmpty(), "reinstall topped up battery");
            }
            case 126 -> {
                check(suit.readyToLock(), "dock cell ready to lock");
                suit.interact(p,MAIN_HAND);
            }
            case 141 -> {
                check(suit.battery().equals(new Battery(2,267,.625,false)),"preserved through reinstall");
                p.connection.teleport(.5,-59,101.5,180,0);
                p.setShiftKeyDown(true);
                suit.interact(p,MAIN_HAND);
                p.setShiftKeyDown(false);
                var frame = p.getInventory().items.stream().filter(s -> s.is(PAItems.frame(SuitSeries.T60))).findFirst().orElseThrow();
                check(suit.isRemoved() && Battery.inFrame(frame).equals(suit.battery()), "stand packs suit intact");
                useDock(p,new Battery(3,0,0,false).stack());
                dock.receiveEnergy(500,false);
            }
            case 149 -> {
                level.destroyBlock(DOCK,false);
                var drops = level.getEntitiesOfClass(ItemEntity.class,new AABB(DOCK).inflate(1));
                check(drops.size()==1 && Battery.from(drops.getFirst().getItem()).equals(new Battery(3,5,0,false)),
                        "break releases one recharged tier III battery");
            }
        }
    }
}
