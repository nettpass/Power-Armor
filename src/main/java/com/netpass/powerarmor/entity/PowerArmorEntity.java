package com.netpass.powerarmor.entity;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.suit.Battery;
import com.netpass.powerarmor.registry.PADataComponents;
import com.netpass.powerarmor.suit.SuitBody;
import com.netpass.powerarmor.suit.ModelStyle;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.MoverType;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.suit.BoardingMotion;
import com.netpass.powerarmor.suit.SuitActions;
import net.minecraft.server.level.ServerPlayer;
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

/** Пустой каркас падает вертикально, занятый хранит состояние и следует за пилотом. */
public class PowerArmorEntity extends Entity implements com.netpass.powerarmor.client.render.AnimatedSuit {

    /** Состояние костюма: заряд и прочность. */
    private static final EntityDataAccessor<SuitState> DATA_STATE =
            SynchedEntityData.defineId(PowerArmorEntity.class, SuitState.SERIALIZER);
    /** Открыт ли люк (после выхода игрока костюм стоит «раскрытым»). */
    private static final EntityDataAccessor<Boolean> DATA_OPEN =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.BOOLEAN);
    // A flat battery occupies the socket until the extraction finishes.
    private static final EntityDataAccessor<Integer> CORE_TIER =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> REMOVING =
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
    private static final int LOCK_TICKS = 10;
    private static final EntityDataAccessor<Boolean> NEEDS_LOCK =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.BOOLEAN);
    private Battery pendingCell = Battery.NONE;
    private java.util.UUID extractionOwner;
    private static final int HATCH_TICKS = 15;
    private static final EntityDataAccessor<Long> HATCH_END =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.LONG);
    // Signed end tick: positive for entry, negative for exit, zero while parked or driven.
    private static final EntityDataAccessor<Long> BOARDING_END =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.LONG);

    public boolean transitioning() { return entityData.get(BOARDING_END) != 0; }

    public boolean entering() { return entityData.get(BOARDING_END) > 0; }

    public Player boardingPilot() {
        return transitioning() && level().getEntity(entityData.get(PILOT)) instanceof Player p ? p : null;
    }

    public float boardingPhase(float partial) {
        long end = entityData.get(BOARDING_END);
        float elapsed = 1 - net.minecraft.util.Mth.clamp(
                (Math.abs(end) - level().getGameTime() - partial) / BoardingMotion.TICKS, 0, 1);
        return end > 0 ? elapsed : 1 - elapsed;
    }

    public Vec3 boardingFeet(float phase) {
        return position().add(BoardingMotion.localFeet(phase).yRot((float)Math.toRadians(180 - getYRot())));
    }

    public boolean rearClear(Player pilot) {
        Vec3 rear = boardingFeet(0);
        var box = Player.STANDING_DIMENSIONS.scale(pilot.getScale()).makeBoundingBox(rear);
        Vec3 travel = position().subtract(rear);
        var path = box.expandTowards(travel).inflate(0, .01, 0).move(0,.03,0);
        return level().getWorldBorder().isWithinBounds(box)
                && !level().getBlockCollisions(pilot, path).iterator().hasNext()
                && DeckMotion.clear(level(), path, position());
    }

    public void startBoarding(ServerPlayer pilot, boolean enter) {
        SuitBody.resize(pilot, false);
        setPilot(pilot);
        setOpen(false);
        long end = level().getGameTime() + BoardingMotion.TICKS;
        entityData.set(BOARDING_END, enter ? end : -end);
        guidePilot(pilot, enter ? 0 : 1, true);
    }

    public void endBoarding() { entityData.set(BOARDING_END, 0L); }

    private void guidePilot(ServerPlayer player, float phase, boolean align) {
        Vec3 feet = boardingFeet(phase);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (align || player.position().distanceToSqr(feet) > .0009)
            player.connection.teleport(feet.x, feet.y, feet.z, getYRot(), 0);
    }

    private double energyRemainder;

    public int consumeFraction(double cost) {
        double total = energyRemainder + cost;
        int whole = (int) total;
        energyRemainder = total - whole;
        return whole;
    }

    public float hatchTime(float partialTick) {
        float remaining = net.minecraft.util.Mth.clamp(
                (entityData.get(HATCH_END) - level().getGameTime() - partialTick) / HATCH_TICKS, 0F, 1F);
        return .75F * (isOpen() ? 1F - remaining : remaining);
    }

    public void setPilot(Player player) {
        entityData.set(PILOT, player == null ? -1 : player.getId());
    }

    public boolean pilotedBy(Player player) {
        return entityData.get(PILOT) == player.getId();
    }

    private final SuitSeries series;

    public PowerArmorEntity(EntityType<?> type, Level level, SuitSeries series) {
        super(type, level);
        this.series = series;
        updateSize();
        this.blocksBuilding = true;
    }

    // ------------------------------------------------------------------
    // Данные
    // ------------------------------------------------------------------

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, SuitState.EMPTY);
        builder.define(PILOT, -1);
        builder.define(BOARDING_END, 0L);
        builder.define(DATA_OPEN, false);
        builder.define(HATCH_END, 0L);
        builder.define(SERVICE_END, -1L);
        builder.define(SERVICE_OPERATOR, 0);
        builder.define(NEEDS_LOCK, false);
        builder.define(CORE_TIER, Battery.BASIC);
        builder.define(REMOVING, false);
        builder.define(DECK, new CompoundTag());
    }

    /** {@return состояние костюма} */
    public SuitState getSuitState() {
        return this.entityData.get(DATA_STATE);
    }

    /** Записывает состояние костюма и обновляет индикатор заряда. */
    public void setSuitState(SuitState state) {
        this.entityData.set(DATA_STATE, state.withEnergy(Math.min(capacity(), state.energy())));
        if (!isPowered()) energyRemainder = 0;
    }

    /** {@return true, если люк открыт} */
    public boolean isOpen() {
        return this.entityData.get(DATA_OPEN);
    }

    /** Открывает или закрывает люк. */
    public void setOpen(boolean open) {
        entityData.set(DATA_OPEN, open);
        entityData.set(HATCH_END, 0L);
    }

    public boolean hatchMoving() {
        return level().getGameTime() < entityData.get(HATCH_END);
    }

    public void moveParkedHatch(boolean open) {
        if (isOccupied() || servicing() || hatchMoving() || isOpen() == open) return;
        entityData.set(DATA_OPEN, open);
        entityData.set(HATCH_END, level().getGameTime() + HATCH_TICKS);
        level().playSound(null, blockPosition(), open ? net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN
                : net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .8F, .65F);
    }

    public boolean servicing() {
        return entityData.get(SERVICE_END) >= 0;
    }

    public float serviceTime(float partialTick) {
        long remaining = entityData.get(SERVICE_END) - level().getGameTime();
        if (removing()) return net.minecraft.util.Mth.clamp((remaining - partialTick) / 20F,
                0F, SERVICE_TICKS / 20F);
        if (readyToLock()) return (SERVICE_TICKS - LOCK_TICKS) / 20F;
        return net.minecraft.util.Mth.clamp((SERVICE_TICKS - remaining + partialTick) / 20F,
                0F, SERVICE_TICKS / 20F);
    }

    private boolean equipmentBlocked;

    public boolean equipmentBlocked() {
        return equipmentBlocked;
    }

    public void setEquipmentBlocked(boolean blocked) {
        equipmentBlocked = blocked;
    }

    public SuitSeries series() {
        return series;
    }

    public boolean aimingAtSocket(Player player) {
        if (!atRearSocket(player)) return false;
        Vec3 back = Vec3.directionFromRotation(0, getYRot()).scale(-1);
        Vec3 center = position().add(back.scale(0.46)).add(0, 21.2 * ModelStyle.bodyScale() / 16, 0);
        Vec3 eye = player.getEyePosition();
        Vec3 ray = player.getLookAngle();
        double facing = ray.dot(back);
        if (facing >= -0.1) return false;
        double t = center.subtract(eye).dot(back) / facing;
        if (t < 0 || t > player.entityInteractionRange()) return false;
        Vec3 hit = eye.add(ray.scale(t));
        return hit.distanceToSqr(center) <= 0.25 * 0.25
                && level().clip(new net.minecraft.world.level.ClipContext(eye, hit,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player))
                    .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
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

    private void setOperator(Player player, InteractionHand hand) {
        boolean right = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        entityData.set(SERVICE_OPERATOR, right ? player.getId() : -player.getId());
    }

    public boolean readyToLock() {
        return entityData.get(NEEDS_LOCK) && entityData.get(SERVICE_END) - level().getGameTime() <= LOCK_TICKS;
    }

    public int capacity() { return Battery.capacity(entityData.get(CORE_TIER)); }
    public boolean coreInstalled() { return entityData.get(CORE_TIER) != Battery.EMPTY; }

    public Battery battery() {
        return new Battery(entityData.get(CORE_TIER), getSuitState().energy(), energyRemainder, false).fit();
    }

    public void loadFrame(ItemStack frame) {
        var cell = Battery.inFrame(frame);
        entityData.set(CORE_TIER, cell.tier());
        energyRemainder = cell.remainder();
        setSuitState(SuitState.of(frame, ArmorSettings.forFrame(frame)));
    }

    public ItemStack packFrame() {
        var frame = new ItemStack(PAItems.frame(series));
        frame.set(PADataComponents.SUIT_STATE, getSuitState());
        frame.set(PADataComponents.BATTERY, battery());
        return frame;
    }

    public boolean depleted() {
        return coreInstalled() && !isPowered();
    }

    public boolean removing() {
        return entityData.get(REMOVING);
    }

    private void extract(Player player, InteractionHand hand) {
        setOperator(player, hand);
        extractionOwner = player.getUUID();
        entityData.set(REMOVING, true);
        entityData.set(NEEDS_LOCK, false);
        entityData.set(SERVICE_END, level().getGameTime() + SERVICE_TICKS);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.BLOCKS, .7F, .72F);
    }

    private void finishExtraction() {
        // Commit the empty socket before handing out the item. Never use a transient
        // entity ID to identify the recipient after a chunk or world reload.
        var owner = extractionOwner == null ? null : level().getPlayerByUUID(extractionOwner);
        extractionOwner = null;
        entityData.set(REMOVING, false);
        entityData.set(SERVICE_END, -1L);
        if (!coreInstalled()) return;
        var spent = battery().stack();
        entityData.set(CORE_TIER, Battery.EMPTY);
        setSuitState(getSuitState().withEnergy(0));
        if (owner != null && owner.isAlive() && owner.distanceToSqr(this) <= 16) {
            if (!owner.addItem(spent)) owner.drop(spent, false);
        } else {
            spawnAtLocation(spent, 1F);
        }
    }

    public void startService(Battery cell, Player player, InteractionHand hand) {
        setOperator(player, hand);
        entityData.set(NEEDS_LOCK, true);
        pendingCell = cell;
        setOpen(false);
        entityData.set(SERVICE_END, level().getGameTime() + SERVICE_TICKS);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.BLOCKS, 0.65F, 0.65F);
    }

    private void tickService() {
        if (entityData.get(NEEDS_LOCK)) return;
        long remaining = entityData.get(SERVICE_END) - level().getGameTime();
        if (remaining == 5) {
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,
                    SoundSource.BLOCKS, 0.8F, 0.78F);
        }
        if (remaining > 0) return;
        if (removing()) {
            finishExtraction();
            return;
        }
        var cell = pendingCell.fit();
        pendingCell = Battery.NONE;
        entityData.set(CORE_TIER, cell.tier());
        energyRemainder = cell.remainder();
        var state = getSuitState().withEnergy(cell.energy());
        if (cell.newFusion()) state = state.withDurability(state.durability()+250);
        setSuitState(state);
        entityData.set(SERVICE_END, -1L);
        level().playSound(null, blockPosition(), PASounds.POWER_ON.get(), SoundSource.BLOCKS, 0.85F, 0.9F);
    }

    /** {@return true, если в костюме есть заряд} */
    public boolean isPowered() {
        return getSuitState().powered();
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

    private boolean stowed() {
        return entityData != null && isOccupied() && !transitioning();
    }

    @Override
    protected AABB makeBoundingBox() {
        return stowed() ? new AABB(position(), position()) : super.makeBoundingBox();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == PILOT || key == BOARDING_END) {
            blocksBuilding = !isOccupied();
            setBoundingBox(makeBoundingBox());
        }
    }

    @Override
    public boolean isInvisible() {
        return stowed() || super.isInvisible();
    }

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
        return !isOccupied() && isAlive();
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (!(attacker instanceof Player player) || !player.isCreative() || !isAttackable()) return true;
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(ParticleTypes.POOF, getX(), getY()+1.1, getZ(), 18, .45, .8, .45, .04);
            server.playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_BREAK,
                    SoundSource.BLOCKS, .65F, 1.25F);
            discard();
        }
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    // Do not accept horizontal impulse from currents, explosions, pistons or other entities.
    private double fallSpeed;
    private static final EntityDataAccessor<CompoundTag> DECK =
            SynchedEntityData.defineId(PowerArmorEntity.class, EntityDataSerializers.COMPOUND_TAG);

    public CompoundTag deckAnchor() { return entityData.get(DECK); }
    public boolean onDeck() { return !deckAnchor().isEmpty(); }
    public void setDeckAnchor(CompoundTag value) { entityData.set(DECK, value); }
    public void clearDeck() { if (onDeck()) setDeckAnchor(new CompoundTag()); }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (!DeckMotion.follow(this)) super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    private void settle() {
        if (isNoGravity()) {
            fallSpeed = 0;
            return;
        }
        fallSpeed = Math.max(-3.92, (fallSpeed - .08) * .98);
        super.move(MoverType.SELF, new Vec3(0, fallSpeed, 0));
        if (onGround()) fallSpeed = 0;
        DeckMotion.afterGravity(this);
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        return SuitBody.standing();
    }

    public void updateSize() {
        if (getBbHeight() != SuitBody.standing().height()) refreshDimensions();
    }

    @Override
    public void tick() {
        super.tick();
        updateSize();
        ageTicks++;
        if (level().isClientSide) {
            DeckMotion.follow(this);
            return;
        }
        if (servicing()) tickService();
        if (!isOccupied()) {
            settle();
            return;
        }
        fallSpeed = 0;
        if (!(level().getEntity(entityData.get(PILOT)) instanceof Player pilot) || !pilot.isAlive()
                || !pilot.getData(PAAttachments.SUIT_LINK).suit().filter(getUUID()::equals).isPresent()) {
            endBoarding();
            setPilot(null);
            setOpen(false);
            return;
        }
        if (transitioning() && pilot instanceof ServerPlayer serverPilot) {
            // The pilot and the parked frame have separate paths until the hatch closes.
            if (DeckMotion.aboard(this) || DeckMotion.aboard(pilot)) settle();
            if (level().getGameTime() >= Math.abs(entityData.get(BOARDING_END))) {
                SuitActions.finishBoarding(serverPilot, this, entering());
            } else {
                guidePilot(serverPilot, boardingPhase(0), false);
            }
            return;
        }
        clearDeck();
        setPos(pilot.position());
        setYRot(pilot.getYRot());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        // After dismount the raised hatch covers the socket. One sneak-click closes it,
        // a separate sneak-click anywhere on the back operates the closed socket.
        boolean rearShortcut = hand == InteractionHand.MAIN_HAND && held.isEmpty()
                && player.isShiftKeyDown() && !isOccupied() && atRearSocket(player);
        boolean extract = !servicing() && coreInstalled() && !isOccupied() && !isOpen() && !hatchMoving()
                && held.isEmpty() && hand == InteractionHand.MAIN_HAND && (rearShortcut || (depleted() && aimingAtSocket(player)));
        if (hand == InteractionHand.MAIN_HAND && held.isEmpty() && player.isShiftKeyDown()
                && !rearShortcut && !level().isClientSide && com.netpass.powerarmor.block.StandBlock.pack(player, this))
            return InteractionResult.CONSUME;
        if (!extract && !servicing() && !rearShortcut
                && hand == InteractionHand.MAIN_HAND
                && !(held.getItem() instanceof com.netpass.powerarmor.item.PowerCellItem)
                && !held.is(PAItems.SERVO_REPAIR_KIT.get())
                && player.getOffhandItem().getItem() instanceof com.netpass.powerarmor.item.PowerCellItem) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (servicing()) {
            if (readyToLock() && aimingAtSocket(player)) {
                setOperator(player, hand);
                entityData.set(NEEDS_LOCK, false);
                entityData.set(SERVICE_END, level().getGameTime() + LOCK_TICKS);
                player.swing(hand, true);
            }
            return InteractionResult.CONSUME;
        }

        if (extract) {
            extract(player, hand);
            return InteractionResult.CONSUME;
        }
        if (rearShortcut && !isOpen() && !hatchMoving()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.powerarmor.empty_socket"), true);
            return InteractionResult.CONSUME;
        }
        if (held.is(PAItems.DEPLETED_CORE.get())) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.powerarmor.spent_cell"), true);
            return InteractionResult.CONSUME;
        }

        // Предметы (батарея, ремкомплект) обрабатываются своими классами.
        if (held.getItem() instanceof com.netpass.powerarmor.item.PowerCellItem
                || held.is(PAItems.SERVO_REPAIR_KIT.get())) {
            if (held.getItem() instanceof com.netpass.powerarmor.item.PowerCellItem) {
                com.netpass.powerarmor.suit.SuitActions.chargeSuit(player, this, held, hand);
                return InteractionResult.CONSUME;
            }
            com.netpass.powerarmor.suit.SuitActions.repairSuit(player, this, held, hand);
            return InteractionResult.CONSUME;
        }

        if (player.isShiftKeyDown()) {
            if (held.isEmpty() && atRearSocket(player) && isOpen() && !isOccupied()) {
                moveParkedHatch(false);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.FAIL;
        }

        if (isOccupied()) {
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("message.powerarmor.occupied"), true);
            return InteractionResult.CONSUME;
        }
        com.netpass.powerarmor.suit.SuitActions.enterFromFrame(player, this);
        return InteractionResult.CONSUME;
    }

    @Override
    public net.minecraft.world.level.material.PushReaction getPistonPushReaction() {
        return net.minecraft.world.level.material.PushReaction.IGNORE;
    }

    @Override
    public void move(net.minecraft.world.entity.MoverType cause, Vec3 motion) {
        // Only settle() and pilot tracking are allowed to move this entity.
    }

    @Override
    public void setDeltaMovement(Vec3 ignored) {
        super.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushedByFluid() { return false; }

    @Override
    protected boolean canRide(Entity vehicle) { return false; }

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
        tag.putBoolean("CoreInstalled", coreInstalled());
        tag.putInt("CoreTier", entityData.get(CORE_TIER));
        if (removing() && extractionOwner != null) tag.putUUID("ExtractionOwner", extractionOwner);
        if (servicing()) {
            tag.putLong("ServiceEnd", entityData.get(SERVICE_END));
            if (!removing()) tag.put("PendingBattery", Battery.CODEC.encodeStart(
                    net.minecraft.nbt.NbtOps.INSTANCE, pendingCell).getOrThrow());
            tag.putBoolean("NeedsLock", entityData.get(NEEDS_LOCK));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int legacy = tag.getInt("Energy") > 0 || !tag.contains("CoreInstalled") || tag.getBoolean("CoreInstalled")
                ? Battery.BASIC : Battery.EMPTY;
        int tier = tag.contains("CoreTier") ? tag.getInt("CoreTier") : legacy;
        entityData.set(CORE_TIER, tier >= 0 && tier <= Battery.FUSION ? tier : legacy);
        setSuitState(new SuitState(tag.getInt("Energy"),
                tag.contains("Durability") ? tag.getInt("Durability") : 1000,
                tag.contains("MaxDurability") ? tag.getInt("MaxDurability") : 1000).fit(ArmorSettings.forModel(series)));
        setOpen(tag.getBoolean("Open"));
        entityData.set(SERVICE_END, tag.contains("ServiceEnd") ? tag.getLong("ServiceEnd") : -1L);
        pendingCell = Battery.NONE;
        if (servicing() && !tag.hasUUID("ExtractionOwner")) {
            pendingCell = tag.contains("PendingBattery")
                    ? Battery.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("PendingBattery")).result().orElse(Battery.NONE)
                    : Battery.full(tag.getBoolean("FusionCorePending") ? Battery.FUSION : Battery.BASIC);
        }
        extractionOwner = servicing() && tag.hasUUID("ExtractionOwner") ? tag.getUUID("ExtractionOwner") : null;
        entityData.set(REMOVING, extractionOwner != null);
        entityData.set(NEEDS_LOCK, !removing() && tag.getBoolean("NeedsLock"));
        energyRemainder = net.minecraft.util.Mth.clamp(tag.getDouble("EnergyRemainder"), 0, Math.nextDown(1.0));
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(PAItems.frame(series));
    }

    /** Костюм не должен исчезать при перезагрузке чанка. */
    @Override
    public boolean shouldBeSaved() {
        return super.shouldBeSaved();
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
