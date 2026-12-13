package com.netpass.powerarmor.config;

import com.electronwill.nightconfig.toml.TomlParser;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.network.ModelPayload;
import com.netpass.powerarmor.suit.ModelStyle;
import com.netpass.powerarmor.suit.SuitActions;
import com.netpass.powerarmor.suit.SuitAttributes;
import com.netpass.powerarmor.suit.SuitBody;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.nio.file.Files;

public final class ConfigReload {
    @SubscribeEvent
    public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("powerarmor")
                .then(Commands.literal("reload").requires(source -> source.hasPermission(2))
                        .executes(ctx -> reload(ctx.getSource()))));
    }

    @SubscribeEvent
    public void start(ServerAboutToStartEvent event) {
        settings().apply();
    }

    private static ModelPayload settings() {
        return new ModelPayload("tall".equals(PowerArmorConfig.MODEL_TYPE.get()), PowerArmorConfig.BASIC.get(),
                PowerArmorConfig.ADVANCED.get(), PowerArmorConfig.ELITE.get(), PowerArmorConfig.FUSION.get());
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PacketDistributor.sendToPlayer(player, settings());
    }

    // NeoForge may reload COMMON on a file watcher thread, outside a running world.
    public static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != PowerArmorConfig.SPEC) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) server.execute(() -> apply(server));
    }

    private static int reload(CommandSourceStack source) {
        var config = PowerArmorConfig.common;
        try {
            var candidate = new TomlParser().parse(Files.readString(config.getFullPath()));
            // Validate a private copy. isCorrect() would also reject custom comments.
            var invalid = new java.util.ArrayList<String>();
            PowerArmorConfig.SPEC.correct(candidate, (action, path, oldValue, newValue) ->
                    invalid.add(String.join(".", path)));
            if (!invalid.isEmpty()) {
                source.sendFailure(Component.literal("Проверьте параметр " + invalid.getFirst()
                        + " в powerarmor-common.toml. Настройки не применены."));
                return 0;
            }
            // Keep NeoForge's file-backed config and watcher. Never save over the edited file.
            config.getLoadedConfig().config().putAll(candidate);
            PowerArmorConfig.SPEC.afterReload();
        } catch (Exception error) {
            PowerArmor.LOGGER.warn("Ошибка чтения powerarmor-common.toml", error);
            source.sendFailure(Component.literal("Не удалось прочитать powerarmor-common.toml. Подробности в журнале."));
            return 0;
        }
        apply(source.getServer());
        source.sendSuccess(() -> Component.literal("Настройки силовой брони обновлены. Модели — "
                + PowerArmorConfig.MODEL_TYPE.get() + "."), true);
        return 1;
    }

    private static void apply(MinecraftServer server) {
        if (server != ServerLifecycleHooks.getCurrentServer() || server.isStopped()) return;
        var payload = settings();
        payload.apply();
        for (var level : server.getAllLevels()) {
            for (var entity : level.getAllEntities()) {
                if (!(entity instanceof PowerArmorEntity suit)) continue;
                var state = suit.getSuitState();
                var fitted = state.fit(ArmorSettings.forModel(suit.series()));
                suit.setSuitState(fitted);
                suit.updateSize();
            }
        }
        for (var player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
            var suit = SuitActions.currentSuit(player);
            if (suit == null || suit.transitioning()) continue;
            SuitBody.resize(player, true);
            SuitAttributes.apply(player, ArmorSettings.forModel(suit.series()), suit.getSuitState(), !suit.equipmentBlocked());
        }
    }
}
