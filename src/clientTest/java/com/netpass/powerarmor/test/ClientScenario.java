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
    private static boolean started;
    private static final String WORLD = "T60-" + System.currentTimeMillis();
    private static int ticks;
    private static SuitState parked;
    private static UUID suitId;
    private static Vec3 start;
    private static int charged;
    private static int initial;
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
        PowerArmor.LOGGER.info("T60 CHECK {}", detail);
    }
    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.submit(() -> action.accept(server.getPlayerList().getPlayer(id))).join();
    }
    private static void screenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> PowerArmor.LOGGER.info("{}",msg.getString()));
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
        switch (++ticks) {
            case 20 -> server(mc, p -> {
                var level = p.serverLevel();
                for (int x=-8; x<=8; x++) for (int z=-8; z<=8; z++)
                    level.setBlockAndUpdate(new BlockPos(x,-60,z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setDayTime(2500);
                p.connection.teleport(2.2,-59,3.6,0,0);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.POWER_ARMOR_FRAME.get()));
                var hit = new BlockHitResult(new Vec3(.5,-59,.5),Direction.UP,new BlockPos(0,-60,0),false);
                var result=p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                check(result.consumesAction() && p.getMainHandItem().isEmpty(),"frame deployed and consumed");
                var suit=level.getEntitiesOfClass(PowerArmorEntity.class,p.getBoundingBox().inflate(6)).getFirst();
                suitId=suit.getUUID();
                int cap=ArmorSettings.get().maxBattery();
                initial=cap/4;
                suit.setSuitState(new SuitState(initial,1000,1000));
                p.connection.teleport(2.2,-59,3.6,151,6);
            });
            case 60 -> {mc.options.hideGui=true;}
            case 75 -> screenshot(mc,"t60-parked");
            case 80 -> {mc.options.hideGui=false;PANetwork.sendAction(SuitActionPayload.TOGGLE);}
            case 101 -> {
                check(ClientSuitState.isWearing(mc.player),"wearing state synchronized to client");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    var suit=SuitActions.currentSuit(p);check(suit!=null && suit.getUUID().equals(suitId),"entered original suit");
                    start=p.position();
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.1 * ArmorSettings.get().speedMultiplier()) < .001, "configured speed applied");
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.POWER_CELL.get(),2));
                    var radiation=p.damageSources().source(net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE,PowerArmor.id("radiation")));
                    float before=p.getHealth();p.hurt(radiation,10);
                    check(Math.abs(before-p.getHealth()-10*(1-ArmorSettings.get().radiationShield()))<.01,"radiation shielding " + ArmorSettings.get().radiationShield());
                    p.invulnerableTime=0; before=p.getHealth();p.hurt(p.damageSources().generic(),4);
                    check(Math.abs(before-p.getHealth()-4*(1-ArmorSettings.get().damageReduction()))<.01,"general damage reduction " + ArmorSettings.get().damageReduction());
                });
            }
            case 105 -> {mc.options.setCameraType(CameraType.FIRST_PERSON);}
            case 110 -> mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
            case 125 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(mc,p -> {
                    charged=SuitActions.currentSuit(p).getSuitState().energy();
                    check(charged>initial && p.getMainHandItem().getCount()==1,"one battery consumed and charge increased");
                });
                mc.options.keyUp.setDown(true);
            }
            case 140 -> screenshot(mc,"t60-walking");
            case 285 -> {
                mc.options.keyUp.setDown(false);
                server(mc,p -> {
                    check(p.position().distanceTo(start)>2,"walked in armor using client movement");
                    check(SuitActions.currentSuit(p).getSuitState().energy()<charged,"movement consumed energy");
                });
                PANetwork.sendAction(SuitActionPayload.TOGGLE);
            }
            case 310 -> {
                check(!ClientSuitState.isWearing(mc.player),"exit synchronized to client");
                server(mc,p -> {
                    var suit=(PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit!=null && !suit.isOccupied() && suit.isOpen(),"same suit parked at exit");
                    check(p.distanceTo(suit)<3,"parked beside pilot");
                    parked = suit.getSuitState();
                    var saved=new CompoundTag();
                    check(suit.save(saved),"parked entity included in world save");
                    var copy=net.minecraft.world.entity.EntityType.loadEntityRecursive(saved,p.serverLevel(),e->e);
                    check(copy instanceof PowerArmorEntity restored && restored.getUUID().equals(suitId)
                            && restored.getSuitState().equals(suit.getSuitState()),"UUID, charge and durability survive serialization");
                    check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-.1)<.001,"speed restored on exit");
                });
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                mc.createWorldOpenFlows().openWorld(WORLD, () -> { throw new AssertionError("reopen world"); });
            }
            case 360 -> {
                server(mc, p -> {
                    var suit = (PowerArmorEntity)p.serverLevel().getEntity(suitId);
                    check(suit != null && !suit.isOccupied() && suit.getSuitState().equals(parked),
                            "parked suit retained charge and durability after reopening the world");
                });
                PowerArmor.LOGGER.info("T60 CLIENT SCENARIO PASSED");
                mc.stop();
            }
        }
    }
}