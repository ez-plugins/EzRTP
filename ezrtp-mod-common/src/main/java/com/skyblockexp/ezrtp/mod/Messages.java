package com.skyblockexp.ezrtp.mod;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Translatable messages with the English text attached, so LAN guests without the mod see words
 * instead of translation keys.
 */
final class Messages {

    private static final Map<String, String> ENGLISH = loadEnglish();

    private Messages() {}

    static MutableComponent of(String key, Object... args) {
        String full = "ezrtp." + key;
        return Component.translatableWithFallback(full, ENGLISH.getOrDefault(full, full), args);
    }

    static Component chat(String key, Object... args) {
        return Component.literal("[EzRTP] ")
                .withStyle(ChatFormatting.AQUA)
                .append(of(key, args).withStyle(ChatFormatting.GRAY));
    }

    private static Map<String, String> loadEnglish() {
        try (InputStream stream = Messages.class.getResourceAsStream("/assets/ezrtp/lang/en_us.json")) {
            if (stream == null) {
                return Map.of();
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() {});
            }
        } catch (IOException ex) {
            return Map.of();
        }
    }
}
