package com.netpass.powerarmor.menu;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.registry.PAMenus;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Меню костюма: два слота — батарея и ремкомплект.
 *
 * <p>Слоты виртуальные: их содержимое не хранится в мире. Когда предмет
 * кладут в слот, изменения сразу применяются к костюму, а предмет тратится.
 * Это сделано намеренно — иначе пришлось бы синхронизировать два инвентаря,
 * и один и тот же заряд мог бы «размножаться» при перезаписи чанка.
 */
public class PowerArmorMenu extends AbstractContainerMenu {

    /** Слот для силового элемента. */
    public static final int SLOT_CELL = 0;
    /** Слот для ремкомплекта. */
    public static final int SLOT_REPAIR = 1;

    private final Container container;
    private final UUID suitId;

    public PowerArmorMenu(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        this(containerId, inventory, buf.readUUID(), inventory.player.level());
    }

    public PowerArmorMenu(int containerId, Inventory inventory, UUID suitId, Level level) {
        super(PAMenus.SUIT.get(), containerId);
        this.suitId = suitId;
        this.container = new SimpleContainer(2) {
            @Override
            public void setChanged() {
                super.setChanged();
                PowerArmorMenu.this.applySlots(inventory.player);
            }
        };
        this.addSlot(new Slot(this.container, SLOT_CELL, 26, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(PAItems.POWER_CELL.get()) || stack.is(PAItems.FUSION_CORE.get());
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        this.addSlot(new Slot(this.container, SLOT_REPAIR, 134, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(PAItems.SERVO_REPAIR_KIT.get());
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        // Инвентарь игрока и хотбар.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
    }

    /**
     * Применяет предметы из виртуальных слотов к костюму и опустошает слоты.
     *
     * <p>Так игрок видит привычное поведение «положил батарею — заряд вырос»,
     * но состояние живёт в одном месте — в сущности костюма.
     */
    private void applySlots(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        PowerArmorEntity suit = resolveSuit(player.level());
        if (suit == null) {
            return;
        }
        ItemStack cell = this.container.getItem(SLOT_CELL);
        if (!cell.isEmpty()) {
            com.netpass.powerarmor.suit.SuitActions.chargeSuit(player, suit, cell, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        ItemStack repair = this.container.getItem(SLOT_REPAIR);
        if (!repair.isEmpty()) {
            com.netpass.powerarmor.suit.SuitActions.repairSuit(player, suit, repair,
                    net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    private PowerArmorEntity resolveSuit(Level level) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            if (server.getEntity(suitId) instanceof PowerArmorEntity suit) {
                return suit;
            }
        }
        if (level.isClientSide) {
            for (var player : level.players()) {
                var candidates = level.getEntitiesOfClass(PowerArmorEntity.class, player.getBoundingBox().inflate(9),
                        entity -> suitId.equals(entity.getUUID()));
                if (!candidates.isEmpty()) return candidates.getFirst();
            }
        }
        return null;
    }

    /** {@return UUID костюма} */
    public UUID suitId() {
        return suitId;
    }

    /** {@return снимок состояния костюма для интерфейса} */
    public int capacity(Player player) {
        var suit = resolveSuit(player.level());
        return com.netpass.powerarmor.config.ArmorSettings.forModel(suit != null ? suit.series() : SuitSeries.T60).maxBattery();
    }

    public SuitState state(Player player) {
        PowerArmorEntity suit = resolveSuit(player.level());
        return suit != null ? suit.getSuitState() : SuitState.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        PowerArmorEntity suit = resolveSuit(player.level());
        if (suiteMissing(suit, player)) {
            return false;
        }
        return player.distanceToSqr(suit.position()) <= 64.0;
    }

    private boolean suiteMissing(PowerArmorEntity suit, Player player) {
        return suit == null || suit.isRemoved();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, container);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < 2) {
            // Из слота костюма — обратно в инвентарь.
            if (!this.moveItemStackTo(stack, 2, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (stack.is(PAItems.POWER_CELL.get()) || stack.is(PAItems.FUSION_CORE.get())) {
                if (!this.moveItemStackTo(stack, SLOT_CELL, SLOT_CELL + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (stack.is(PAItems.SERVO_REPAIR_KIT.get())) {
                if (!this.moveItemStackTo(stack, SLOT_REPAIR, SLOT_REPAIR + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }
}
