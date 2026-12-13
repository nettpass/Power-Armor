package com.netpass.powerarmor.block;

import com.netpass.powerarmor.config.PowerArmorConfig;
import com.netpass.powerarmor.registry.Workshops;
import com.netpass.powerarmor.suit.Battery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Single physical slot and shared FE input budget across all six faces. */
public final class Charger extends BlockEntity implements IEnergyStorage {
    private Battery cell = Battery.NONE;
    private int buffer, accepted, clientCapacity;
    private long lastInput = Long.MIN_VALUE;
    private boolean dirty;
    private int lastCapacity, lastBufferLimit;

    public Charger(BlockPos pos, BlockState state) { super(Workshops.TYPE.get(), pos, state); }

    @Override public int getMaxEnergyStored() { return clientCapacity > 0 ? clientCapacity : Math.max(PowerArmorConfig.BUFFER_FE.get(), PowerArmorConfig.FE_PER_UNIT.get()); }
    @Override public int getEnergyStored() { return Math.min(buffer, getMaxEnergyStored()); }
    @Override public boolean canReceive() { return !isRemoved(); }
    @Override public boolean canExtract() { return false; }
    @Override public int extractEnergy(int requested, boolean simulate) { return 0; }

    @Override public int receiveEnergy(int requested, boolean simulate) {
        if (level == null || level.isClientSide || !canReceive() || requested <= 0) return 0;
        long now = level.getGameTime();
        int used = lastInput == now ? accepted : 0;
        int amount = Math.min(requested, Math.min(getMaxEnergyStored()-getEnergyStored(),
                Math.max(0, PowerArmorConfig.INPUT_FE.get()-used)));
        if (!simulate && amount > 0) {
            lastInput = now;
            accepted = used + amount;
            buffer += amount;
            changed();
        }
        return amount;
    }

    public Battery battery() { return cell; }
    public int signal() {
        if (cell.tier() == Battery.EMPTY) return 0;
        return Math.min(15, 1 + (int)(14 * (cell.energy()-cell.remainder()) / cell.capacity()));
    }

    public Component status() {
        return cell.tier() == Battery.EMPTY
                ? Component.translatable("message.powerarmor.charger_idle", getEnergyStored(), getMaxEnergyStored())
                : Component.translatable("message.powerarmor.charger_status", cell.energy(), cell.capacity(), getEnergyStored());
    }

    public void interact(Player player, ItemStack stack) {
        if (stack.isEmpty()) {
            if (player.isShiftKeyDown() || cell.tier()==Battery.EMPTY) {
                player.displayClientMessage(status(), true);
                return;
            }
            var result = take();
            if (!player.addItem(result)) player.drop(result, false);
        } else {
            var incoming = Battery.from(stack);
            if (cell.tier() != Battery.EMPTY || !incoming.rechargeable()) {
                player.displayClientMessage(Component.translatable(cell.tier()!=Battery.EMPTY
                        ? "message.powerarmor.charger_busy" : "message.powerarmor.charger_invalid"),true);
                return;
            }
            cell = incoming;
            if (!player.getAbilities().instabuild) stack.shrink(1);
            player.displayClientMessage(status(),true);
        }
        changed();
        updateDisplay();
        level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,
                net.minecraft.sounds.SoundSource.BLOCKS,.55f,1.25f);
    }

    public ItemStack take() {
        var result = cell.stack();
        cell = Battery.NONE;
        changed();
        return result;
    }

    private void changed() {
        setChanged();
        dirty = true;
    }

    public void tick() {
        if (lastCapacity != cell.capacity() || lastBufferLimit != getMaxEnergyStored()) {
            lastCapacity = cell.capacity();
            lastBufferLimit = getMaxEnergyStored();
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            dirty = true;
        }
        if (buffer > getMaxEnergyStored()) { buffer = getMaxEnergyStored(); changed(); }
        if (cell.rechargeable()) {
            int cost = PowerArmorConfig.FE_PER_UNIT.get();
            int target = cell.capacity();
            int extra = Math.min(Math.min(buffer/cost, PowerArmorConfig.UNITS_PER_TICK.get()),
                    Math.max(0, target-cell.energy()));
            // A partially spent unit is still included in the displayed integer charge.
            int finalFee = (int)Math.ceil(cost * cell.remainder());
            boolean topUp = cell.energy()+extra >= target && finalFee > 0
                    && extra < PowerArmorConfig.UNITS_PER_TICK.get() && buffer-extra*cost >= finalFee;
            if (extra > 0 || topUp || cell.energy() > target) {
                int oldSignal = signal();
                buffer -= extra*cost + (topUp ? finalFee : 0);
                int energy = Math.min(target, cell.energy()+extra);
                cell = new Battery(cell.tier(), energy, topUp ? 0 : cell.remainder(), false);
                if (signal()!=oldSignal) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
                changed();
            }
        }
        if (dirty && level.getGameTime()%5 == 0) updateDisplay();
    }

    private void updateDisplay() {
        dirty = false;
        int stage = cell.tier()==Battery.EMPTY ? 0 : signal()==15 ? 6 :
                buffer < PowerArmorConfig.FE_PER_UNIT.get() ? 1 : 2 + 4*cell.energy()/cell.capacity();
        BlockState state = getBlockState();
        if (state.getValue(ChargerBlock.STATUS) != stage)
            level.setBlock(worldPosition,state.setValue(ChargerBlock.STATUS,stage),Block.UPDATE_ALL);
        else level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putInt("FE",buffer);
        tag.put("Cell",Battery.CODEC.encodeStart(NbtOps.INSTANCE,cell).getOrThrow());
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        clientCapacity = level != null && level.isClientSide ? tag.getInt("Capacity") : 0;
        buffer = Math.max(0,tag.getInt("FE"));
        cell = tag.contains("Cell") ? Battery.CODEC.parse(NbtOps.INSTANCE,tag.get("Cell")).result()
                .filter(Battery::rechargeable).orElse(Battery.NONE) : Battery.NONE;
        dirty = true;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var result = saveWithoutMetadata(provider);
        result.putInt("Capacity",getMaxEnergyStored());
        return result;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
