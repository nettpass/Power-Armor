package com.netpass.powerarmor.test;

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
    private static final boolean T45 = Boolean.getBoolean("powerarmor.testT45");
    private static boolean started;
    private static final String WORLD = "T60-" + System.currentTimeMillis();
    private static int ticks;
    private static SuitState parked;
    private static UUID suitId;
    private static Vec3 start;
    private static int charged;
    private static int initial;
    private static Vec3 sampleStart;
    private static double phaseStart, normalTravel, normalPhase;
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
        PowerArmor.LOGGER.info("{} CHECK {}", T45 ? "T45" : "T60", detail);
    }
    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.submit(() -> action.accept(server.getPlayerList().getPlayer(id))).join();
    }
    private static void screenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, (T45 ? (name.startsWith("t60") ? name.replace("t60", "t45") : "t45-" + name) : name) + ".png", mc.getMainRenderTarget(), msg -> PowerArmor.LOGGER.info("{}",msg.getString()));
    }

    private static void clickSuit(Minecraft mc) {
        if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity() instanceof PowerArmorEntity suit && suit.getUUID().equals(suitId)) {
            if (!mc.gameMode.interactAt(mc.player, suit, hit, InteractionHand.MAIN_HAND).consumesAction()) {
                mc.gameMode.interact(mc.player, suit, InteractionHand.MAIN_HAND);
            }
        }
    }

    private static boolean filmingGait() {
        return ticks >= 334 && ticks <= 550 && Boolean.getBoolean("powerarmor.captureMotion");
    }

    @SubscribeEvent
    public static void frameGait(net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent event) {
        if (filmingGait()) event.setDistance(3.15F);
    }

    @SubscribeEvent
    public static void filmGait(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (filmingGait()) {
            event.setYaw(event.getYaw() + 66);
            event.setPitch(-4);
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
            var settings = new LevelSettings("T-60 test", GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                    new WorldOptions(60L, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            return;
        }
        if (!started || mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null) return;
        ++ticks;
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
                for (int x=-12; x<=12; x++) for (int z=-12; z<=105; z++)
                    level.setBlockAndUpdate(new BlockPos(x,-60,z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setDayTime(2500);
                p.connection.teleport(2.2,-59,3.6,0,0);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(T45 ? PAItems.T45_FRAME.get() : PAItems.POWER_ARMOR_FRAME.get()));
                var hit = new BlockHitResult(new Vec3(.5,-59,.5),Direction.UP,new BlockPos(0,-60,0),false);
                var result=p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                check(result.consumesAction() && p.getMainHandItem().isEmpty(),"frame deployed and consumed");
                var suit=level.getEntitiesOfClass(PowerArmorEntity.class,p.getBoundingBox().inflate(6)).getFirst();
                check(suit.isT45() == T45, "deployed selected series");
                Vec3 anchor = suit.position();
                suit.push(1, 0, 0);
                suit.move(net.minecraft.world.entity.MoverType.PISTON, new Vec3(.5, 0, 0));
                check(suit.position().equals(anchor) && suit.getDeltaMovement().equals(Vec3.ZERO)
                        && !suit.isPushedByFluid(), "parked armor resists impulse, piston movement and currents");
                suitId=suit.getUUID();
                int cap=ArmorSettings.get().maxBattery();
                initial=0;
                suit.setSuitState(new SuitState(initial,1000,1000));
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.POWER_CELL.get(),2));
                p.connection.teleport(2.2,-59,3.4,150,7);
            });
            case 60 -> {mc.options.hideGui=true;}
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
                    check(!suit.servicing() && suit.getSuitState().energy()==ArmorSettings.get().energyPerCell()
                            && p.getMainHandItem().getCount()==1,"locking the core commits exactly one recharge");
                });
                screenshot(mc,"t60-socket-seated");
            }
            case 169 -> mc.player.getInventory().selected = 1;
            case 175 -> {
                if (T45) mc.options.keyUse.setDown(true);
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
                });
            }
            case 217 -> {
                if (T45) clickSuit(mc);
                else PANetwork.sendAction(SuitActionPayload.TOGGLE);
            }
            case 291 -> mc.player.getInventory().selected = 0;
            case 310 -> {
                check(mc.getCameraEntity() == mc.player, "restored camera after entry");
                check(ClientSuitState.link(mc.player).t45() == T45 && ClientSuitState.isWearing(mc.player),"wearing state synchronized to client");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    var suit=SuitActions.currentSuit(p);check(suit!=null && suit.getUUID().equals(suitId),"entered original suit");
                    start=p.position();
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.1 * ArmorSettings.get().speedMultiplier()) < .001, "configured speed applied");

                    var radiation=p.damageSources().source(net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE,PowerArmor.id("radiation")));
                    float before=p.getHealth();p.hurt(radiation,10);
                    check(Math.abs(before-p.getHealth()-10*(1-ArmorSettings.get().radiationShield()))<.01,"radiation shielding " + ArmorSettings.get().radiationShield());
                    p.invulnerableTime=0; before=p.getHealth();p.hurt(p.damageSources().generic(),4);
                    check(Math.abs(before-p.getHealth()-4*(1-ArmorSettings.get().damageReduction()))<.01,"general damage reduction " + ArmorSettings.get().damageReduction());
                });
            }
            case 314 -> {mc.options.setCameraType(CameraType.FIRST_PERSON);}

            case 334 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    charged=SuitActions.currentSuit(p).getSuitState().energy();
                    check(charged>initial && p.getMainHandItem().getCount()==1,"one battery consumed and charge increased");
                });
                mc.options.keyUp.setDown(true);
                mc.options.keyRight.setDown(false);
                mc.options.hideGui=true;
            }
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
            case 454 -> {
                mc.options.keyRight.setDown(false);
                mc.options.keySprint.setDown(true);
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
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit!=null && !suit.isOccupied() && suit.isOpen() && suit.hatchTime(0)==.75F,"same suit parked open at exit");
                    check(p.distanceTo(suit)<3,"parked beside pilot");
                    parked = suit.getSuitState();
                    var saved=new CompoundTag();
                    check(suit.save(saved),"parked entity included in world save");
                    var copy=net.minecraft.world.entity.EntityType.loadEntityRecursive(saved,p.serverLevel(),e->e);
                    check(copy instanceof PowerArmorEntity restored && restored.getUUID().equals(suitId) && restored.isT45()==T45
                            && restored.isOpen() && restored.getSuitState().equals(suit.getSuitState()),"UUID, charge and durability survive serialization");
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-.1)<.001,"speed restored on exit");
                });
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                mc.createWorldOpenFlows().openWorld(WORLD, () -> { throw new AssertionError("reopen world"); });
            }
            case 701 -> {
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
                var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                check(suit.readyToLock() && suit.isT45()==T45, "unlocked core and armor series survive reload");
                suit.interact(p, InteractionHand.MAIN_HAND);
            });
            case 803 -> {
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(!suit.servicing() && suit.getSuitState().energy()==ArmorSettings.get().maxBattery(),
                            "unfinished installation survived world reload and filled the reactor");
                });
                PowerArmor.LOGGER.info("{} CLIENT SCENARIO PASSED", T45 ? "T45" : "T60");
                mc.stop();
            }
        }
    }
}