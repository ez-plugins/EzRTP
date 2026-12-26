package com.skyblockexp.ezrtp.util;

import com.skyblockexp.ezrtp.EzRtpPlugin;
import com.skyblockexp.ezrtp.config.EzRtpConfiguration;
import com.skyblockexp.ezrtp.message.MessageKey;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;


public final class PluginMessageHelper {

    private PluginMessageHelper() {}

    public static void sendCooldownMessage(CommandSender sender, EzRtpPlugin plugin,
                                           EzRtpConfiguration configuration, long waitSeconds) {
        if (sender == null || plugin == null) return;

        String timeValue = (configuration != null && configuration.isHumanReadableCooldown())
            ? TimeUtil.formatCooldownTime(waitSeconds)
            : String.valueOf(waitSeconds);

        String template = plugin.getMessageProvider().getMessage(MessageKey.COOLDOWN);
        if (configuration != null && configuration.isHumanReadableCooldown()) {
            // The formatted time has its own units: "4m 20s", not "4m 20s seconds".
            template = template.replaceAll("(<seconds>(?:</[a-z_]+>)?)\\s+seconds\\b", "$1");
        }
        MessageUtil.send(sender, MessageUtil.parseMiniMessage(template.replace("<seconds>", timeValue)));
    }

    public static void sendLimitMessage(CommandSender sender, EzRtpPlugin plugin, String limitType) {
        if (sender == null || plugin == null || limitType == null) return;

        MessageKey key = "daily".equalsIgnoreCase(limitType) ? MessageKey.LIMIT_DAILY : MessageKey.LIMIT_WEEKLY;
        Component message = plugin.getMessageProvider().format(key);
        MessageUtil.send(sender, message);
    }
}
