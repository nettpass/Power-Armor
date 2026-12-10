package com.netpass.powerarmor.entity;

import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.item.PowerArmorFrameItem;
import com.netpass.powerarmor.registry.PAAttachments;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.registry.PASounds;
import com.netpass.powerarmor.suit.PlayerSuitLink;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Пустой костюм силовой брони, стоящий в мире.
 *
 * <p>Сущность неподвижна: её нельзя толкнуть или сдвинуть взрывом, она не тонет
 * и не горит. Костюм можно только:
 * <ul>
 *   <li>занять — ПКМ, если внутри пусто;</li>
 *   <li>разобрать — приседание + ПКМ, костюм станет каркасом в инвентаре;</li>
 *   <li>заправить батареей и починить ремкомплектом — ПКМ предметом.</li>
 * </ul>
 *
 * <p>Внутри игрока костюм едет вместе с ним: его позиция синхронизируется,
 * потому что от неё зависит, где он останется после выхода.
 */
public class PowerArmorEntity extends Entity implements com.netpass.powerarmor.client.render.AnimatedSuit {

    /** Состояние костюма: заряд и прочность. */
    private static final EntityDataAccessor<SuitState> DATA_STATE =
            SynchedEntityData.defineId(PowerArmorEntity.class, SuitState.SERIALIZER);
    /** Открыт ли люк (после выхода игрока костюм стоит «раскрытым»). */
    private static final EntityDataAccessor<Boolean> DATA_OPEN =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.BOOLEAN);
    /** Горит ли индикатор заряда. */
    private static final EntityDataAccessor<Boolean> DATA_POWERED =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.BOOLEAN);

    /** Время жизни в тиках — по нему идут анимации. */
    private float ageTicks;

    /** Сколько тиков игрок уже внутри — для анимации входа. */
    private int riddenTicks;
    /** Таймер открытого люка. */
    private static final EntityDataAccessor<Integer> PILOT =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.INT);
    public static final int SERVICE_TICKS = 36;
    private static final EntityDataAccessor<Long> SERVICE_END =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> SERVICE_OPERATOR =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.INT);
    private boolean pendingFusionCore;
    private int closeAfter;
    private float previousHatch;
    private float hatch;
    private double energyRemainder;

    public int consumeFraction(double cost) {
        double total = energyRemainder + cost;
        int whole = (int) total;
        energyRemainder = total - whole;
        return whole;
    }

    public float hatchTime(float partialTick) {
        return net.minecraft.util.Mth.lerp(partialTick, previousHatch, hatch) * 0.75F;
    }

    public void setPilot(Player player) {
        entityData.set(PILOT, player == null ? -1 : player.getId());
    }

    public boolean pilotedBy(Player player) {
        return entityData.get(PILOT) == player.getId();
    }

    public PowerArmorEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    // ------------------------------------------------------------------
    // Данные
    // ------------------------------------------------------------------

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, SuitState.EMPTY);
        builder.define(PILOT, -1);
        builder.define(DATA_OPEN, false);
        builder.define(SERVICE_END, -1L);
        builder.define(SERVICE_OPERATOR, 0);
        builder.define(DATA_POWERED, false);
    }

    /** {@return состояние костюма} */
    public SuitState getSuitState() {
        return this.entityData.get(DATA_STATE);
    }

    /** Записывает состояние костюма и обновляет индикатор заряда. */
    public void setSuitState(SuitState state) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_POWERED, state.powered());
    }

    /** {@return true, если люк открыт} */
    public boolean isOpen() {
        return this.entityData.get(DATA_OPEN);
    }

    /** Открывает или закрывает люк. */
    public void setOpen(boolean open) {
        this.entityData.set(DATA_OPEN, open);
        closeAfter = open ? 18 : 0;

    }

    public boolean servicing() {
        return entityData.get(SERVICE_END) >= 0;
    }

    public float serviceTime(float partialTick) {
        long remaining = entityData.get(SERVICE_END) - level().getGameTime();
        return net.minecraft.util.Mth.clamp((SERVICE_TICKS - remaining + partialTick) / 20F,
                0F, SERVICE_TICKS / 20F);
    }

    public boolean atRearSocket(Player player) {
        Vec3 relative = player.position().subtract(position());
        Vec3 horizontal = new Vec3(relative.x, 0, relative.z);
        return relative.lengthSqr() <= 12.25 && horizontal.lengthSqr() > 0.12
                && horizontal.normalize().dot(Vec3.directionFromRotation(0, getYRot())) < -0.4
                && player.hasLineOfSight(this);
    }

    /** The item is committed to this entity. Its installation continues after a chunk reload. */
    public boolean operatedBy(Player player) {
        return servicing() && Math.abs(entityData.get(SERVICE_OPERATOR)) == player.getId() && atRearSocket(player);
    }

    public boolean usesRightArm() {
        return entityData.get(SERVICE_OPERATOR) > 0;
    }

    public void startService(boolean fusionCore, Player player, InteractionHand hand) {
        boolean right = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        entityData.set(SERVICE_OPERATOR, right ? player.getId() : -player.getId());
        pendingFusionCore = fusionCore;
        setOpen(false);
        entityData.set(SERVICE_END, level().getGameTime() + SERVICE_TICKS);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.BLOCKS, 0.65F, 0.65F);
    }

    private void tickService() {
        long remaining = entityData.get(SERVICE_END) - level().getGameTime();
        if (remaining == 11) {
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,
                    SoundSource.BLOCKS, 0.8F, 0.78F);
        }
        if (remaining > 0) return;
        var settings = ArmorSettings.get();
        var item = pendingFusionCore ? PAItems.FUSION_CORE.get() : PAItems.POWER_CELL.get();
        setSuitState(item.apply(getSuitState(), settings, settings.maxBattery()));
        entityData.set(SERVICE_END, -1L);
        level().playSound(null, blockPosition(), PASounds.POWER_ON.get(), SoundSource.BLOCKS, 0.85F, 0.9F);
    }

    /** {@return true, если в костюме есть заряд} */
    public boolean isPowered() {
        return this.entityData.get(DATA_POWERED);
    }

    /** {@return true, если внутри уже кто-то есть} */
    public boolean isOccupied() {
        return entityData.get(PILOT) != -1;
    }

    /** {@return тики, сколько игрок уже сидит} */
    public int riddenTicks() {
        return riddenTicks;
    }

    @Override
    public float suitAge() {
        return this.ageTicks;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Поза выбирается по тому, что делает пассажир: так костюм повторяет
     * жизнь игрока, не имея собственного ИИ.
     */
    @Override
    public int suitPose() {
        if (!(level().getEntity(entityData.get(PILOT)) instanceof Player player)) {
            return 0;
        }
        if (!player.isAlive()) {
            return 6;
        }
        boolean moving = player.walkAnimation.isMoving() || player.getDeltaMovement().horizontalDistanceSqr() > 0.001;
        if (player.isSwimming() || player.isInWater()) {
            return 4;
        }
        if (!player.onGround() && Math.abs(player.getDeltaMovement().y) > 0.06) {
            return 5;
        }
        if (player.isShiftKeyDown()) {
            return 3;
        }
        if (player.isSprinting() && moving) {
            return 2;
        }
        return moving ? 1 : 0;
    }

    @Override
    public boolean suitOpen() {
        return isOpen() && !isOccupied();
    }
    // ------------------------------------------------------------------
    // Поведение
    // ------------------------------------------------------------------

    @Override
    public boolean isPickable() {
        return !isOccupied() && !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isOccupied();
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        previousHatch = hatch;
        hatch = net.minecraft.util.Mth.clamp(hatch + (isOpen() ? 1 : -1) / 15F, 0F, 1F);
        if (level().isClientSide) return;
        if (closeAfter > 0 && --closeAfter == 0) setOpen(false);
        if (servicing()) tickService();
        if (!isOccupied()) return;
        if (!(level().getEntity(entityData.get(PILOT)) instanceof Player pilot) || !pilot.isAlive()
                || !pilot.getData(PAAttachments.SUIT_LINK).suit().filter(getUUID()::equals).isPresent()) {
            setPilot(null);
            setOpen(true);
            return;
        }
        setPos(pilot.position());
        setYRot(pilot.getYRot());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ArmorSettings settings = ArmorSettings.get();
        ItemStack held = player.getItemInHand(hand);

        // Предметы (батарея, ремкомплект) обрабатываются своими классами.
        if (held.is(PAItems.POWER_CELL.get()) || held.is(PAItems.FUSION_CORE.get())
                || held.is(PAItems.SERVO_REPAIR_KIT.get())) {
            if (held.getItem() instanceof com.netpass.powerarmor.item.PowerCellItem) {
                com.netpass.powerarmor.suit.SuitActions.chargeSuit(player, this, held, hand);
                return InteractionResult.CONSUME;
            }
            com.netpass.powerarmor.suit.SuitActions.repairSuit(player, this, held, hand);
            return InteractionResult.CONSUME;
        }

        // Приседание + ПКМ — разобрать костюм обратно в каркас.
        if (player.isShiftKeyDown()) {
            return disassemble(player);
        }

        if (isOccupied()) {
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("message.powerarmor.occupied"), true);
            return InteractionResult.CONSUME;
        }
        com.netpass.powerarmor.suit.SuitActions.enterFromFrame(player, this);
        return InteractionResult.CONSUME;
    }

    /** Разбирает костюм в каркас и удаляет сущность. */
    public InteractionResult disassemble(Player player) {
        if (isOccupied() || servicing()) {
            return InteractionResult.FAIL;
        }
        ArmorSettings settings = ArmorSettings.get();
        ItemStack frame = new ItemStack(PAItems.POWER_ARMOR_FRAME.get());
        frame.set(com.netpass.powerarmor.registry.PADataComponents.SUIT_STATE, getSuitState());
        if (!player.getInventory().add(frame)) {
            player.drop(frame, false);
        }
        this.level().playSound(null, this.blockPosition(), PASounds.EXIT.get(), SoundSource.PLAYERS, 1.0F, 1.2F);
        if (this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(),
                    10, 0.3, 0.6, 0.3, 0.02);
        }
        this.discard();
        return InteractionResult.CONSUME;
    }

    // ------------------------------------------------------------------
    // Сев/запись
    // ------------------------------------------------------------------

    @Override
    public Vec3 getPassengerAttachmentPoint(Entity passenger, net.minecraft.world.entity.EntityDimensions dimensions,
                                            float partialTick) {
        // Игрок «внутри» костюма: глаза совпадают с его обычной высотой.
        return new Vec3(0.0, 0.0, 0.0);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        SuitState state = getSuitState();
        tag.putInt("Energy", state.energy());
        tag.putDouble("EnergyRemainder", energyRemainder);
        tag.putInt("Durability", state.durability());
        tag.putInt("MaxDurability", state.maxDurability());
        tag.putBoolean("Open", isOpen());
        if (servicing()) {
            tag.putLong("ServiceEnd", entityData.get(SERVICE_END));
            tag.putBoolean("FusionCorePending", pendingFusionCore);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setSuitState(new SuitState(tag.getInt("Energy"),
                tag.contains("Durability") ? tag.getInt("Durability") : 1000,
                tag.contains("MaxDurability") ? tag.getInt("MaxDurability") : 1000));
        setOpen(tag.getBoolean("Open"));
        entityData.set(SERVICE_END, tag.contains("ServiceEnd") ? tag.getLong("ServiceEnd") : -1L);
        pendingFusionCore = tag.getBoolean("FusionCorePending");
        energyRemainder = net.minecraft.util.Mth.clamp(tag.getDouble("EnergyRemainder"), 0, 0.999999);
    }

    @Override
    public ItemStack getPickResult() {
        return PowerArmorFrameItem.create(ArmorSettings.get());
    }

    /** Костюм не должен исчезать при перезагрузке чанка. */
    @Override
    public boolean shouldBeSaved() {
        return super.shouldBeSaved();
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return true;
    }
}
