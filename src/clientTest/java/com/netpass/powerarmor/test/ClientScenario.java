package com.netpass.powerarmor.test;

import com.netpass.powerarmor.suit.PlayerSuitLink;
import com.netpass.powerarmor.suit.SuitBody;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EntityType;
import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.client.ClientSuitState;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.network.PANetwork;
import com.netpass.powerarmor.network.SuitActionPayload;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.suit.SuitActions;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.UUID;
import java.util.function.Consumer;

/** Runs only with -PclientTest, on its own singleplayer save. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class ClientScenario {
    private static final SuitSeries SERIES = SuitSeries.parse(System.getProperty("powerarmor.testSeries", "t60"));
    private static boolean started;
    private static final String WORLD = SERIES.id + "-" + System.currentTimeMillis();
    private static int ticks;
    private static SuitState parked;
    private static UUID suitId;
    private static int clientId;
    private static PowerArmorEntity falling;
    private static Vec3 start;
    private static int charged;
    private static int initial;
    private static Vec3 sampleStart;
    private static double phaseStart, normalTravel, normalPhase;
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
        PowerArmor.LOGGER.info("{} CHECK {}", SERIES.name(), detail);
    }
    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.submit(() -> action.accept(server.getPlayerList().getPlayer(id))).join();
    }
    private static void screenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, (SERIES.id + "-" + name.replace("t60-", "")) + ".png", mc.getMainRenderTarget(), msg -> PowerArmor.LOGGER.info("{}",msg.getString()));
    }

    private static final BlockPos RUIN = new BlockPos(8,-59,42);
    private static java.util.List<? extends String> previousRules;
    private static UUID foundSuit;

    private static net.minecraft.world.level.block.entity.ChestBlockEntity lootChest(
            ServerPlayer p, BlockPos pos, String name) {
        var level = p.serverLevel();
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(pos);
        chest.setLootTable(net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("chests/"+name)), 1234L);
        chest.setChanged();
        return chest;
    }

    private static void prepareRuins(ServerPlayer p) {
        var rules = com.netpass.powerarmor.config.PowerArmorConfig.LOOT_RULES;
        previousRules = rules.get();
        String model = SERIES.id;
        rules.set(java.util.List.of(
                "minecraft:chests/simple_dungeon | "+model+" | 1 | parked",
                "minecraft:chests/abandoned_mineshaft | "+model+" | 1 | frame",
                "minecraft:chests/stronghold_corridor | "+model+" | 1 | frame | minecraft:stronghold",
                "minecraft:chests/ancient_city | "+model+" | 0 | frame",
                "minecraft:chests/bastion_treasure | "+model+" | 1 | mixed"));
        lootChest(p, RUIN, "simple_dungeon");
        var chest = lootChest(p, RUIN.south(12), "abandoned_mineshaft");
        chest.unpackLootTable(p);
        var frame = PAItems.frame(SERIES);
        check(chest.countItem(frame)==1, "one frame in matching loot table");
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            ItemStack item = chest.getItem(slot);
            if (!item.is(frame)) continue;
            var cfg = ArmorSettings.forModel(SERIES);
            SuitState s = SuitState.of(item, cfg);
            check(s.maxDurability()==cfg.maxDurability() && s.durabilityFraction()>=.149
                    && s.durabilityFraction()<=.701 && s.energyFraction(cfg.maxBattery())<=.351,
                    "random condition and remaining charge on frame");
        }
        var wrong = lootChest(p, RUIN.south(16), "stronghold_corridor");
        wrong.unpackLootTable(p);
        check(wrong.countItem(frame)==0, "structure filter rejected matching table outside stronghold");
        // Register one vanilla corridor in the test world, leaving the previous chest outside.
        var level = p.serverLevel();
        var inside = RUIN.north(18);
        var chunk = level.getChunkAt(inside);
        var stronghold = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("stronghold"));
        var room = new StrongholdPieces.ChestCorridor(1, level.getRandom(), new BoundingBox(
                6, -60, 21, 10, -56, 27), Direction.SOUTH);
        var start = new StructureStart(stronghold,chunk.getPos(),0,new PiecesContainer(java.util.List.of(room)));
        var section = net.minecraft.core.SectionPos.of(inside);
        level.structureManager().setStartForStructure(section,stronghold,start,chunk);
        level.structureManager().addReferenceForStructure(section,stronghold,chunk.getPos().toLong(),chunk);
        var right = lootChest(p, inside, "stronghold_corridor");
        right.unpackLootTable(p);
        check(right.countItem(frame)==1, "structure filter accepted a stronghold corridor");
        var never = lootChest(p, RUIN.south(20), "ancient_city");
        never.unpackLootTable(p);
        check(never.countItem(frame)==0, "zero probability");
        var cramped = lootChest(p, RUIN.south(26), "bastion_treasure");
        for (int x=-4; x<=4; x++) for (int z=-4; z<=4; z++)
            p.serverLevel().setBlockAndUpdate(cramped.getBlockPos().offset(x,2,z), Blocks.STONE.defaultBlockState());
    }

    private static void inspectRuins(ServerPlayer p, boolean second) {
        var level = p.serverLevel();
        var suits = level.getEntitiesOfClass(PowerArmorEntity.class, new net.minecraft.world.phys.AABB(RUIN).inflate(5));
        check(suits.size()==1 && suits.getFirst().series()==SERIES && suits.getFirst().isOpen(),
                "one open abandoned suit after reload, count=" + suits.size());
        var found = suits.getFirst();
        if (second) {
            check(found.getUUID().equals(foundSuit), "same discovery across two loads");
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(RUIN);
            check(chest.getLootTable()!=null, "discovery did not consume unopened loot");
            chest.unpackLootTable(p);
            check(chest.countItem(PAItems.frame(SERIES))==0,
                    "no duplicate frame beside parked suit");
            com.netpass.powerarmor.config.PowerArmorConfig.LOOT_RULES.set(previousRules);
        } else {
            foundSuit = found.getUUID();
            check(found.getSuitState().durabilityFraction() <= .701 && found.rearClear(p), "accessible weathered suit");
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(RUIN.south(26));
            chest.unpackLootTable(p);
            check(chest.countItem(PAItems.frame(SERIES))==1,
                    "mixed mode delivers frame under low ceiling");
        }
    }

    private static void checkFallout(ServerPlayer p, PowerArmorEntity suit) {
        if (!net.neoforged.fml.ModList.get().isLoaded("falloutzone")) {
            check(!Boolean.getBoolean("powerarmor.expectFallout"), "standalone optional compatibility");
            return;
        }
        var level = p.serverLevel();
        var pos = p.blockPosition().east(2);
        var block = level.getBlockState(pos);
        var state = suit.getSuitState();
        try {
            level.setBlockAndUpdate(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
            var scanner = Class.forName("com.netpass.falloutzone.radiation.RadiationScanner");
            var method = scanner.getMethod("sample", net.minecraft.server.level.ServerLevel.class,
                    net.minecraft.world.entity.LivingEntity.class);
            for (boolean powered : new boolean[]{true, false}) {
                suit.setSuitState(powered ? state : state.withEnergy(0));
                var sample = method.invoke(null, level, p);
                var type = sample.getClass();
                double raw = type.getField("rate").getDouble(sample);
                double effective = type.getField("effectiveRate").getDouble(sample);
                var cfg = ArmorSettings.forModel(SERIES);
                double factor = powered ? cfg.radiationShield() : cfg.unpoweredShield();
                check(raw > 0 && Math.abs(effective/raw - (1-factor)) < 1e-6,
                        "FalloutZone dose powered=" + powered + " raw=" + raw + " effective=" + effective);
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        } finally {
            level.setBlockAndUpdate(pos, block);
            suit.setSuitState(state);
        }
    }

    private static void clickSuit(Minecraft mc) {
        if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity() instanceof PowerArmorEntity suit && suit.getUUID().equals(suitId)) {
            if (!mc.gameMode.interactAt(mc.player, suit, hit, InteractionHand.MAIN_HAND).consumesAction()) {
                mc.gameMode.interact(mc.player, suit, InteractionHand.MAIN_HAND);
            }
        }
    }

    private static int handTicks;
    private static void handDemo(Minecraft mc) {
        int h = ++handTicks;
        if (h == 1) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.getInventory().selected=2;
        }
        if (h==11 || h==23 || h==46) mc.player.swing(InteractionHand.MAIN_HAND);
        if (h==30) mc.options.keyShift.setDown(true);
        if (h==52) mc.options.keyShift.setDown(false);
        if (h==58) mc.player.getInventory().selected=3;
        if (h==62) mc.options.keyUse.setDown(true);
        if (h==72) check(mc.player.isUsingItem() && mc.player.getUseItem().is(Items.GOLDEN_APPLE),"animated item use");
        if (h==82) mc.options.keyUse.setDown(false);
        if (h==87) mc.player.getInventory().selected=2;
        if (h==88) server(mc,p -> p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD)));
        if (h==92) mc.options.keyUse.setDown(true);
        if (h==101) check(mc.player.isUsingItem() && mc.player.getUsedItemHand()==InteractionHand.OFF_HAND,
                "offhand shield in use");
        if (h==108) mc.options.keyUse.setDown(false);
        if (h==110) server(mc,p -> p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.TORCH)));
        if (h==114) mc.getEntityRenderDispatcher().setRenderHitBoxes(true);
        if (h==133) {
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            mc.player.getInventory().selected=0;
        }
        screenshot(mc,"action-"+h);
    }

    private static boolean filmingGait() {
        return ticks >= 333 && ticks <= 550 && Boolean.getBoolean("powerarmor.captureMotion");
    }

    @SubscribeEvent
    public static void frameGait(net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent event) {
        if (filmingGait()) event.setDistance(3.38F);
    }

    @SubscribeEvent
    public static void filmGait(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (filmingGait()) {
            event.setYaw(event.getYaw() + (ticks == 333 ? 49 - handTicks*.54F : 26));
            event.setPitch(-12);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!started && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            started = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.renderDistance().set(6);
            mc.options.simulationDistance().set(5);
            var settings = new LevelSettings(SERIES.title + " test", GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                    new WorldOptions(60L, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            return;
        }
        if (started && mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen)
            throw new AssertionError("Disconnected during client scenario at tick " + ticks);
        if (!started || mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null) return;
        if (ticks==333 && handTicks<133 && Boolean.getBoolean("powerarmor.captureMotion")) {
            handDemo(mc);
            return;
        }
        ++ticks;
        // Minecraft clears held keys on focus changes. Drive the controls for the entire test interval.
        if (ticks >= 334 && ticks < 554) {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(ticks >= 454);
        }
        if (Boolean.getBoolean("powerarmor.captureMotion")) {
            if (ticks >= 340 && ticks <= 405) screenshot(mc, "walk-demo-" + (ticks - 340));
            if (ticks >= 466 && ticks <= 541) screenshot(mc, "run-demo-" + (ticks - 466));
            if (ticks == 210) screenshot(mc, "parked-open");
        }
        boolean entry = ticks >= 218 && ticks <= 288;
        if (entry || (ticks >= 556 && ticks <= 624)) {
            int age = ticks - (entry ? 217 : 554);
            if (Boolean.getBoolean("powerarmor.captureMotion"))
                screenshot(mc, (entry ? "entry-" : "exit-") + age);
            if (age == 28 || age == 45) {
                check(mc.getCameraEntity() != mc.player, "boarding camera shows the pilot");
                var attack = new net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered(
                        0, mc.options.keyAttack, InteractionHand.MAIN_HAND);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(attack);
                check(attack.isCanceled() && !attack.shouldSwingHand(), "detached camera blocks self-interaction");
                server(mc,p -> {
                    var suit = SuitActions.currentSuit(p);
                    check(suit != null && suit.transitioning() && suit.entering() == entry, "reserved suit during transition");
                    check(suit.boardingPilot() == p && suit.position().distanceTo(p.position()) > .15,
                            "visible pilot travels between rear step and cockpit");
                });
            }
        }
        switch (ticks) {
            case 20 -> server(mc, p -> {
                var level = p.serverLevel();
                var ops = net.minecraft.nbt.NbtOps.INSTANCE;
                var legacy = new CompoundTag();
                legacy.putUUID("suit", p.getUUID());
                legacy.putInt("energy", 120);
                legacy.putInt("capacity", 600);
                for (var old : java.util.List.of(SuitSeries.T60, SuitSeries.T45)) {
                    if (old == SuitSeries.T45) legacy.putBoolean("t45", true);
                    check(PlayerSuitLink.CODEC.parse(ops, legacy).getOrThrow().equals(
                            PlayerSuitLink.of(p.getUUID(), 120, 600, old)), "legacy pilot data " + old);
                }
                for (var series : SuitSeries.values()) {
                    var link = PlayerSuitLink.of(p.getUUID(), 120, series.battery, series);
                    var encoded = PlayerSuitLink.CODEC.encodeStart(ops, link).getOrThrow();
                    check(PlayerSuitLink.CODEC.parse(ops, encoded).getOrThrow().equals(link),
                            "pilot data roundtrip " + series);
                    var key = PowerArmor.id(series.entityId() + "_frame");
                    var recipe = level.getRecipeManager().byKey(key).orElseThrow().value();
                    check(recipe.getResultItem(level.registryAccess()).is(PAItems.frame(series)), "crafting " + key);
                }
                for (int x=-12; x<=12; x++) for (int z=-12; z<=105; z++)
                    level.setBlockAndUpdate(new BlockPos(x,-60,z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setDayTime(2500);
                p.connection.teleport(2.2,-59,3.6,0,0);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.frame(SERIES)));
                var hit = new BlockHitResult(new Vec3(.5,-59,.5),Direction.UP,new BlockPos(0,-60,0),false);
                var result=p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                check(result.consumesAction() && p.getMainHandItem().isEmpty(),"frame deployed and consumed");
                var suit=level.getEntitiesOfClass(PowerArmorEntity.class,p.getBoundingBox().inflate(6)).getFirst();
                check(suit.series() == SERIES, "deployed selected series");
                Vec3 anchor = suit.position();
                suit.push(1, 0, 0);
                suit.move(net.minecraft.world.entity.MoverType.PISTON, new Vec3(.5, 0, 0));
                check(suit.position().equals(anchor) && suit.getDeltaMovement().equals(Vec3.ZERO)
                        && !suit.isPushedByFluid(), "parked armor resists impulse, piston movement and currents");
                suitId=suit.getUUID();
                clientId=suit.getId();
                falling=com.netpass.powerarmor.registry.PAEntities.suit(SERIES).create(level);
                falling.moveTo(-7.5,-52,.5,0,0);
                falling.setOpen(true);
                level.addFreshEntity(falling);
                falling.setDeltaMovement(new Vec3(1,1,1));
                int cap=ArmorSettings.forModel(SERIES).maxBattery();
                initial=0;
                check(suit.getSuitState().energy()==cap && suit.getSuitState().maxDurability()==ArmorSettings.forModel(SERIES).maxDurability(), "fresh model capacity and durability");
                suit.setSuitState(suit.getSuitState().withEnergy(initial));
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.POWER_CELL.get(),2));
                p.connection.teleport(2.2,-59,3.4,150,7);
            });
            case 60 -> {
                server(mc,p -> {
                    check(falling.onGround() && Math.abs(falling.getY()+59)<.001 && falling.getX()==-7.5
                            && falling.getZ()==.5 && falling.isOpen(), "vertical gravity without drift");
                    p.attack(falling);
                    check(falling.isAlive(), "survival cannot remove parked suit");
                    var type=p.gameMode.getGameModeForPlayer();
                    p.setGameMode(GameType.CREATIVE);
                    try {
                        p.attack(falling);
                        check(falling.isRemoved(), "creative attack removes parked suit");
                    } finally {p.setGameMode(type);}
                });
                mc.options.hideGui=true;
                var model = com.netpass.powerarmor.client.anim.SuitAssets.model(SERIES);
                check(model.identifier().contains(SERIES.id) && model.bone("core") != null
                        && !model.bone("left_greave").cubes().isEmpty()
                        && !model.bone("left_gate").cubes().isEmpty(), "client model and working hinges " + model.identifier());
            }
            case 75 -> screenshot(mc,"t60-parked");
            case 80 -> clickSuit(mc);
            case 90 -> server(mc,p -> {
                var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                check(!suit.servicing() && p.getMainHandItem().getCount()==2, "front access refused without consuming power cell");
                check(!SuitActions.enterSuit(p,suit) && !suit.isOccupied(), "entry from in front refused");
                p.connection.teleport(1.45,-59,-1.65,24,-22);
            });
            case 96 -> clickSuit(mc);
            case 100 -> server(mc,p -> {
                var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                check(!suit.servicing() && p.getMainHandItem().getCount()==2, "aiming above socket refuses installation from rear");
                p.connection.teleport(1.45,-59,-1.65,27,9);
            });
            case 105 -> screenshot(mc,"t60-socket-empty");
            case 110 -> clickSuit(mc);
            case 116 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit.servicing() && suit.getSuitState().energy()==0 && p.getMainHandItem().getCount()==1,
                            "insertion is pending and reserves exactly one cell");
                    check(!SuitActions.enterSuit(p,suit) && suit.isAlive(),
                            "occupancy interlocked during installation");
                });
                clickSuit(mc);
            }
            case 142 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit.readyToLock() && suit.getSuitState().energy()==0, "core seated and awaiting manual lock");
                });
                clickSuit(mc);
            }
            case 160 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(!suit.servicing() && suit.getSuitState().energy()==ArmorSettings.forModel(SERIES).energyPerCell()
                            && p.getMainHandItem().getCount()==1,"locking the core commits exactly one recharge");
                });
                screenshot(mc,"t60-socket-seated");
            }
            case 169 -> mc.player.getInventory().selected = 1;
            case 175 -> {
                if (SERIES == SuitSeries.T45) mc.options.keyUse.setDown(true);
                else PANetwork.sendAction(SuitActionPayload.TOGGLE);
            }
            case 181 -> server(mc, p -> {
                var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                check(suit.isOpen() && suit.hatchMoving() && !suit.isOccupied(), "first action opens empty armor");
                check(!SuitActions.enterSuit(p,suit), "boarding blocked until the opening motion ends");
            });
            case 211 -> {
                mc.options.keyUse.setDown(false);
                server(mc, p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit.isOpen() && !suit.hatchMoving() && !suit.isOccupied() && suit.hatchTime(0)==.75F,
                            "open suit waits for a new press");
                    var slot=net.minecraft.world.entity.EquipmentSlot.CHEST;
                    var chest=new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE);
                    p.setItemSlot(slot,chest);
                    check(!SuitActions.enterSuit(p,suit) && !suit.isOccupied() && p.getItemBySlot(slot)==chest,
                            "boarding refused without removing equipment");
                    var allowed = com.netpass.powerarmor.config.PowerArmorConfig.UNDER_ARMOR;
                    var old = allowed.get();
                    try {
                        allowed.set(java.util.List.of("minecraft:iron_chestplate"));
                        check(com.netpass.powerarmor.suit.SuitProtection.incompatibleArmor(p).isEmpty(), "allowed equipment ID");
                        allowed.set(java.util.List.of("#minecraft:chest_armor"));
                        check(com.netpass.powerarmor.suit.SuitProtection.incompatibleArmor(p).isEmpty(), "allowed equipment tag");
                    } finally {
                        allowed.set(old);
                        p.setItemSlot(slot,ItemStack.EMPTY);
                    }
                });
            }
            case 217 -> {
                if (SERIES == SuitSeries.T45) clickSuit(mc);
                else PANetwork.sendAction(SuitActionPayload.TOGGLE);
            }
            case 291 -> mc.player.getInventory().selected = 0;
            case 310 -> {
                check(mc.getCameraEntity() == mc.player, "restored camera after entry");
                check(Math.abs(mc.player.getBbWidth()-SuitBody.WIDTH)<.001 && Math.abs(mc.player.getBbHeight()-SuitBody.HEIGHT)<.001,
                        "client drives with the armor body");
                var shell=(PowerArmorEntity)mc.level.getEntity(clientId);
                check(shell.isInvisible() && shell.getBoundingBox().getSize()==0 && !shell.isPickable(), "no second client hitbox");
                check(ClientSuitState.link(mc.player).series() == SERIES && ClientSuitState.isWearing(mc.player),"wearing state synchronized to client");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    var suit=SuitActions.currentSuit(p);check(suit!=null && suit.getUUID().equals(suitId),"entered original suit");
                    check(suit.getBoundingBox().getSize()==0 && !suit.isPickable() && !suit.canBeCollidedWith()
                            && !suit.isAttackable() && !suit.blocksBuilding && !suit.canBeHitByProjectile(), "inactive server shell");
                    check(Math.abs(p.getBbWidth()-SuitBody.WIDTH)<.001 && Math.abs(p.getBbHeight()-SuitBody.HEIGHT)<.001
                            && p.getBoundingBox().contains(p.position().add(.52,2.31,0)), "pilot occupies full armor hitbox");
                    var above = p.blockPosition().above(2);
                    p.serverLevel().setBlockAndUpdate(above,Blocks.STONE.defaultBlockState());
                    try {
                        check(!p.serverLevel().noCollision(p,p.getBoundingBox()) && p.serverLevel().noCollision(p,
                                p.getDimensions(net.minecraft.world.entity.Pose.CROUCHING).makeBoundingBox(p.position())),
                                "two-block clearance fits only crouched armor");
                        check(!SuitActions.exitSuit(p) && !suit.transitioning(),"cannot leave standing armor inside ceiling");
                    } finally {p.serverLevel().removeBlock(above,false);}
                    var horse=EntityType.HORSE.create(p.serverLevel());
                    check(!p.startRiding(horse,true) && !p.isPassenger(), "forced animal mount blocked");
                    start=p.position();
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.1 * ArmorSettings.forModel(SERIES).speedMultiplier()) < .001, "configured speed applied");

                    checkFallout(p, suit);
                    var radiation=p.damageSources().source(net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE,PowerArmor.id("radiation")));
                    float before=p.getHealth();p.hurt(radiation,10);
                    check(Math.abs(before-p.getHealth()-10*(1-ArmorSettings.forModel(SERIES).radiationShield()))<.01,"radiation shielding " + ArmorSettings.forModel(SERIES).radiationShield());
                    p.invulnerableTime=0; before=p.getHealth();p.hurt(p.damageSources().generic(),4);
                    check(Math.abs(before-p.getHealth()-4*(1-ArmorSettings.forModel(SERIES).damageReduction()))<.01,"general damage reduction " + ArmorSettings.forModel(SERIES).damageReduction());
                });
            }
            case 314 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(mc,p -> {
                    p.getInventory().setItem(2,new ItemStack(Items.DIAMOND_PICKAXE));
                    p.getInventory().setItem(3,new ItemStack(Items.GOLDEN_APPLE));
                    p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.TORCH));
                });
            }

            case 334 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    charged=SuitActions.currentSuit(p).getSuitState().energy();
                    check(charged>initial && p.getMainHandItem().getCount()==1,"one battery consumed and charge increased");
                });
                mc.player.getInventory().selected=2;
                mc.options.keyRight.setDown(false);
                mc.options.hideGui=true;
            }
            case 340 -> mc.options.keyShift.setDown(true);
            case 350 -> {
                check(mc.player.isCrouching() && Math.abs(mc.player.getBbHeight()-SuitBody.CROUCH.height())<.001, "crouched armor dimensions");
                server(mc,p -> check(p.isCrouching() && Math.abs(p.getBbHeight()-SuitBody.CROUCH.height())<.001, "server crouched hitbox"));
                screenshot(mc,"crouched");
            }
            case 357 -> mc.options.keyShift.setDown(false);
            case 366 -> {
                check(mc.player.getMainHandItem().is(Items.DIAMOND_PICKAXE) && mc.player.getOffhandItem().is(Items.TORCH),"both hands synced");
                screenshot(mc,"hands");
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            case 369 -> screenshot(mc,"swing");
            case 371 -> screenshot(mc,"swing-through");
            case 375 -> mc.player.swing(InteractionHand.OFF_HAND);
            case 378 -> screenshot(mc,"offhand");
            case 384 -> mc.options.keyJump.setDown(true);
            case 389 -> { mc.options.keyJump.setDown(false);screenshot(mc,"jump"); }
            case 409 -> screenshot(mc,"t60-walking");
            case 415, 439 -> {
                sampleStart = mc.player.position();
                phaseStart = com.netpass.powerarmor.client.GaitProbe.phase(mc.player);
            }
            case 427 -> {
                normalTravel = mc.player.position().distanceTo(sampleStart);
                normalPhase = Math.abs(com.netpass.powerarmor.client.GaitProbe.phase(mc.player) - phaseStart);
                server(mc,p -> p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, false)));
            }
            case 451 -> {
                double travel = mc.player.position().distanceTo(sampleStart);
                double phase = Math.abs(com.netpass.powerarmor.client.GaitProbe.phase(mc.player) - phaseStart);
                check(travel < normalTravel * .8 && normalPhase > .05 && travel > .1
                        && Math.abs(phase/travel - normalPhase/normalTravel) < .035,
                        "gait phase per block at regular and reduced walking speeds: " + normalPhase + "/" + normalTravel + " and " + phase + "/" + travel);
                server(mc,p -> p.removeEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN));
            }
            case 481 -> {
                check(mc.player.isSprinting(), "client entered sprint");
                screenshot(mc,"t60-sprint");
            }
            case 554 -> {
                mc.options.keySprint.setDown(false);
                mc.options.keyUp.setDown(false);
                mc.options.keyRight.setDown(false);
                mc.options.hideGui=true;
                server(mc,p -> {
                    check(p.position().distanceTo(start)>2,"walked in armor using client movement");
                    check(SuitActions.currentSuit(p).getSuitState().energy()<charged,"movement consumed energy");
                });
                PANetwork.sendAction(SuitActionPayload.TOGGLE);
            }
            case 651 -> {
                check(mc.getCameraEntity() == mc.player, "restored camera after exit");
                check(!ClientSuitState.isWearing(mc.player),"exit synchronized to client");
                check(Math.abs(mc.player.getBbWidth()-.6)<.001,"client dimensions restored on exit");
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit!=null && !suit.isOccupied() && suit.isOpen() && suit.hatchTime(0)==.75F,"same suit parked open at exit");
                    check(p.distanceTo(suit)<3,"parked beside pilot");
                    check(Math.abs(p.getBbHeight()-1.8)<.001 && suit.isPickable() && !suit.isInvisible()
                            && Math.abs(suit.getBoundingBox().getYsize()-SuitBody.HEIGHT)<.001,"separate bodies restored on exit");
                    prepareRuins(p);
                    parked = suit.getSuitState();
                    var saved=new CompoundTag();
                    check(suit.save(saved),"parked entity included in world save");
                    var copy=net.minecraft.world.entity.EntityType.loadEntityRecursive(saved,p.serverLevel(),e->e);
                    check(copy instanceof PowerArmorEntity restored && restored.getUUID().equals(suitId) && restored.series()==SERIES
                            && restored.isOpen() && restored.getSuitState().equals(suit.getSuitState()),"UUID, charge and durability survive serialization");
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-.1)<.001,"speed restored on exit");
                });
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                mc.createWorldOpenFlows().openWorld(WORLD, () -> { throw new AssertionError("reopen world"); });
            }
            case 701 -> {
                server(mc,p -> inspectRuins(p,false));
                server(mc, p -> {
                    var suit = (PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit != null && suit.isOpen() && !suit.hatchMoving() && !suit.isOccupied() && suit.getSuitState().equals(parked),
                            "parked suit retained charge and durability after reopening the world");
                });
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    Vec3 rear = Vec3.directionFromRotation(0, suit.getYRot()).scale(-2);
                    p.connection.teleport(suit.getX()+rear.x,suit.getY(),suit.getZ()+rear.z,suit.getYRot(),6);
                    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    p.setShiftKeyDown(true);
                    suit.interact(p, InteractionHand.MAIN_HAND);
                    p.setShiftKeyDown(false);
                    check(!suit.isOpen() && suit.hatchMoving() && !suit.isOccupied(), "manual close after reload");
                });
            }
            case 720 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.FUSION_CORE.get()));
                    suit.interact(p, InteractionHand.MAIN_HAND);
                    check(suit.servicing() && p.getMainHandItem().isEmpty(), "full fusion core accepted");
                });
            }
            case 725 -> {
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                mc.createWorldOpenFlows().openWorld(WORLD, () -> {throw new AssertionError("reopen during service");});
            }
            case 775 -> server(mc,p -> {
                inspectRuins(p,true);
                var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                check(suit.readyToLock() && suit.series()==SERIES, "unlocked core and armor series survive reload");
                suit.interact(p, InteractionHand.MAIN_HAND);
            });
            case 803 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(!suit.servicing() && suit.getSuitState().energy()==ArmorSettings.forModel(SERIES).maxBattery(),
                            "unfinished installation survived world reload and filled the reactor");
                });
                PowerArmor.LOGGER.info("{} CLIENT SCENARIO PASSED", SERIES.name());
                mc.stop();
            }
        }
    }
}