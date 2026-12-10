package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.suit.PlayerSuitLink;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Вложения (persistent data) игрока. */
public final class PAAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, PowerArmor.MOD_ID);

    /**
     * Ссылка на костюм, в котором находится игрок.
     *
     * <p>Вложение синхронизируется с клиентом: от него зависят модель,
     * HUD и блокировка обычной брони.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerSuitLink>> SUIT_LINK =
            ATTACHMENTS.register("suit_link", () -> AttachmentType.builder(() -> PlayerSuitLink.NONE)
                    .serialize(PlayerSuitLink.CODEC)
                    .sync(PlayerSuitLink.STREAM_CODEC)
                    .build());

    private PAAttachments() {
    }
}
