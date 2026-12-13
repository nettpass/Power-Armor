package com.netpass.powerarmor.test;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.suit.ModelStyle;
import com.netpass.powerarmor.suit.SuitActions;
import com.netpass.powerarmor.suit.SuitBody;
import com.netpass.powerarmor.suit.SuitSeries;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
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
import org.joml.Vector3d;

/** Runs only in the separate -PflightTest profile with the three flight mods installed. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class FlightScenario {
    private static final boolean SABLE_ONLY = Boolean.getBoolean("powerarmor.sableOnly");
    private static boolean started;
    private static final String WORLD = "Flight-" + System.currentTimeMillis();
    private static int ticks;
    private static ServerSubLevel deck;
    private static PowerArmorEntity suit;
    private static Vec3 local;
    private static float yaw;
    private static int power;
    private static final java.util.List<PowerArmorEntity> fleet = new java.util.ArrayList<>();
    private static final DeckMotion.Travel relative = new DeckMotion.Travel();
    private static double walked;
    private static double initialY;
    private static final SuitSeries SERIES = SuitSeries.T60;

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


    private static void assemble(ServerPlayer p) {
        var level = p.serverLevel();
        level.setDayTime(4500);
        BlockPos origin = new BlockPos(0,-54,0);
        var blocks = new java.util.ArrayList<BlockPos>();
        var tile = SABLE_ONLY ? Blocks.SPRUCE_PLANKS : net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.parse("aeronautics:levitite"));
        check(tile != Blocks.AIR && (net.neoforged.fml.ModList.get().isLoaded("create") != SABLE_ONLY),
                SABLE_ONLY ? "Sable without Create" : "Create and Aeronautics registered");
        for (int x=-5;x<=5;x++) for (int z=-5;z<=5;z++) {
            var pos = origin.offset(x,0,z);
            level.setBlockAndUpdate(pos, (Math.abs(x)==5 ? tile : Blocks.OAK_PLANKS).defaultBlockState());
            blocks.add(pos);
        }
        deck = SubLevelAssemblyHelper.assembleBlocks(level,origin,blocks,
                new BoundingBox3i(origin.offset(-5,0,-5),origin.offset(5,0,5)));
        check(deck != null, "Sable deck assembled");
    }

    private static void drive(ServerPlayer p) {
        // Prescribe a repeatable course while leaving collision and networking to Sable.
        var pipe = SubLevelPhysicsSystem.get(p.level()).getPipeline();
        boolean moving = ticks >= 95;
        double height = -53.5 + Math.min(3.0, Math.max(0, ticks-110)*.025);
        double lift = (height - deck.logicalPose().position().y()) * 16;
        pipe.resetVelocity(deck);
        // Keep the platform level as pilots transfer weight between the corners.
        var up = deck.logicalPose().orientation().transform(new Vector3d(0,1,0));
        double bank = !SABLE_ONLY && ticks >= 105 && ticks < 185 ? .08 : 0;
        pipe.addLinearAndAngularVelocity(deck,new Vector3d(moving ? 1.3 : 0, lift, 0),
                new Vector3d(-up.z*12,moving ? .12 : 0,(up.x-bank)*12));
    }

    private static void serverTick(ServerPlayer p) {
        if (ticks == 20) assemble(p);
        if (deck == null) return;
        drive(p);
        var center = deck.getPlot().getCenterBlock();
        if (ticks == 40) {
            p.connection.teleport(.5,-52.85,-1.5,0,0);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.frame(SERIES)));
        }
        if (ticks == 55) {
            var ceiling = center.above(3);
            p.level().setBlockAndUpdate(ceiling, Blocks.IRON_BLOCK.defaultBlockState());
            var point = deck.logicalPose().transformPosition(Vec3.atBottomCenterOf(center.above()));
            check(!DeckMotion.clear(p.level(), SuitBody.standing().makeBoundingBox(point)), "low deck ceiling blocks placement");
            p.level().removeBlock(ceiling,false);
        }
        if (ticks == 65) {
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(center.above()),Direction.UP,center,false);
            var placement = p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
            check(placement.consumesAction(),
                    "placement on assembled deck");
            suit = p.serverLevel().getEntitiesOfClass(PowerArmorEntity.class,p.getBoundingBox().inflate(7)).getFirst();
            check(suit.position().distanceTo(new Vec3(.5,-53,.5))<.3, "physical position after placement");
        }
        if (suit==null) return;
        if (ticks == 75) {
            int x = -3;
            for (var series : SuitSeries.values()) {
                if (series == SERIES) continue;
                BlockPos tile = center.offset(x,0,3);
                var hit = new BlockHitResult(Vec3.atBottomCenterOf(tile.above()),Direction.UP,tile,false);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.frame(series)));
                check(p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit)).consumesAction(),
                        "placement " + series);
                var added=p.serverLevel().getEntitiesOfClass(PowerArmorEntity.class,p.getBoundingBox().inflate(12),
                        e -> e.series()==series).getFirst();
                fleet.add(added);
                x+=2;
            }
        }
        if (ticks>=250 && ticks<275) walked+=relative.sample(p).length();
        Vec3 feet=deck.logicalPose().transformPositionInverse(suit.position()).subtract(Vec3.atBottomCenterOf(center.above()));
        if (ticks % 20 == 0) PowerArmor.LOGGER.info("FLIGHT {} local={} yaw={} tracked={} pilot={} riding={} pos={}",
                ticks,feet,suit.getYRot(),DeckMotion.aboard(suit),DeckMotion.aboard(p),suit.isOccupied(),p.position());
        switch (ticks) {
            case 90 -> {
                check(DeckMotion.aboard(suit), "Sable tracks parked suit");
                local=feet;
                initialY=suit.getY();
                yaw=suit.getYRot();
            }
            case 150 -> {
                if (!SABLE_ONLY) check(deck.logicalPose().orientation().transform(new Vector3d(0,1,0)).x > .05,
                        "airship is banking");
                check(feet.distanceTo(local)<.24 && Math.abs(suit.getYRot()-yaw)>10, "parked suit follows translation and turn");
                check(SuitActions.enterSuit(p,suit) && suit.isOpen(),"open underway");
            }
            case 172 -> check(SuitActions.enterSuit(p,suit) && suit.transitioning(),"board underway");
            case 245 -> {
                check(SuitActions.currentSuit(p)==suit && !suit.transitioning(),"aboard");
                check(feet.distanceTo(local)<.45,"boarding stays on deck");
                power=suit.getSuitState().energy();
            }
            case 275 -> {
                check(DeckMotion.aboard(p) && suit.getSuitState().energy()==power && walked<.35,
                        "standing pilot avoids travel drain, relative distance " + walked);
                check(suit.getY()-initialY > 2.6, "rode ascending airship");
            }
            case 300 -> {
                check(feet.distanceTo(local) > .8 && DeckMotion.aboard(p), "walked across moving deck");
                local=feet;
                suit.setSuitState(suit.getSuitState().withEnergy(1));
                for (int i=0;i<2;i++) com.netpass.powerarmor.suit.SuitPowerTick.onJump(p,suit);
                check(suit.depleted() && com.netpass.powerarmor.suit.SuitAttributes.locked(p),
                        "depletion locks movement with core installed");
            }
            case 330 -> {
                check(feet.distanceTo(local) < .20 && DeckMotion.aboard(p), "locked pilot travels with deck");
                check(SuitActions.exitSuit(p),"exit underway while locked");
            }
            case 410 -> {
                check(!suit.isOccupied() && suit.isOpen() && p.distanceTo(suit)<2.6 && DeckMotion.aboard(suit),
                        "parked beside pilot after exit");
                check(feet.distanceTo(local)<.65, "no drift on deck");
                int x = -3;
                for (var other : fleet) {
                    Vec3 expected=Vec3.atBottomCenterOf(center.offset(x,1,3));
                    check(DeckMotion.aboard(other) && deck.logicalPose().transformPositionInverse(other.position())
                            .distanceTo(expected)<.25, "stable parked " + other.series());
                    x+=2;
                }
                check(suit.depleted(), "spent core stayed in suit");
                p.setShiftKeyDown(true);
                suit.interact(p,InteractionHand.MAIN_HAND);
                p.setShiftKeyDown(false);
            }
            case 435 -> {
                check(!suit.isOpen(), "closed after flight");
                p.setShiftKeyDown(true);
                suit.interact(p,InteractionHand.MAIN_HAND);
                p.setShiftKeyDown(false);
                check(suit.removing(), "extract on deck");
            }
            case 480, 510 -> {
                if (ticks == 480) {
                    PowerArmor.LOGGER.info("FLIGHT extraction complete installed={} distance={} spent={}", suit.coreInstalled(),
                            p.distanceTo(suit), p.getInventory().countItem(PAItems.DEPLETED_CORE.get()));
                    check(!suit.coreInstalled() && p.getInventory().countItem(PAItems.DEPLETED_CORE.get())==1,
                            "one spent core on deck");
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PAItems.POWER_CELL.get()));
                }
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        suit.position().add(Vec3.directionFromRotation(0,suit.getYRot()).scale(-.46))
                                .add(0,21.2*ModelStyle.bodyScale()/16,0));
                suit.interact(p, InteractionHand.MAIN_HAND);
                check(suit.servicing(), "battery servicing underway");
            }
            case 530 -> {
                check(suit.isPowered() && !suit.servicing(), "battery installed and locked");
                for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
                    p.level().removeBlock(center.offset(x+(int)Math.round(local.x),0,z+(int)Math.round(local.z)),false);
            }
            case 563 -> {
                check(suit.getY() < -55 && !DeckMotion.aboard(suit), "gravity after deck removed");
            }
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
        ticks++;
        server(mc, FlightScenario::serverTick);
        if (ticks >= 276 && ticks <= 283) mc.options.keyRight.setDown(true);
        if (ticks == 284) mc.options.keyRight.setDown(false);
        if (ticks >= 307 && ticks < 328) {
            mc.options.keyUp.setDown(true);
            mc.options.keyJump.setDown(true);
        }
        if (ticks == 328) {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            check(com.netpass.powerarmor.suit.SuitAttributes.locked(mc.player), "locked pilot input on deck");
        }
        if (ticks == 110) mc.options.hideGui=true;
        if (ticks == 140 || ticks == 200 || ticks == 380 || ticks == 450) {
            var frame = (PowerArmorEntity)mc.level.getEntity(suit.getId());
            check(frame != null && frame.onDeck(), "client receives local anchor at " + ticks);
            check(frame.distanceTo(mc.player) < 3.2, "client pilot stays with deck at " + ticks);
        }
        if (ticks == 413) mc.options.hideGui=false;
        if (ticks == 100 || ticks == 145 || ticks == 201 || ticks == 380 || ticks == 410 || ticks == 450)
            screenshot(mc,"flight-"+ticks);
        if (ticks == 565) {
            PowerArmor.LOGGER.info("FLIGHT SCENARIO PASSED");
            mc.stop();
        }
    }
}
