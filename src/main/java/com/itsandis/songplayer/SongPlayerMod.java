package com.itsandis.songplayer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class SongPlayerMod implements ClientModInitializer {
    private static KeyBinding key(String name, int code, KeyBinding.Category cat) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, code, cat));
    }

    @Override
    public void onInitializeClient() {
        Cfg.load();
        MediaReader.start();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("songplayer", "main"));
        KeyBinding edit = key("key.songplayer.edit", GLFW.GLFW_KEY_K, cat);
        KeyBinding prev = key("key.songplayer.prev", GLFW.GLFW_KEY_LEFT_BRACKET, cat);
        KeyBinding toggle = key("key.songplayer.toggle", GLFW.GLFW_KEY_BACKSLASH, cat);
        KeyBinding next = key("key.songplayer.next", GLFW.GLFW_KEY_RIGHT_BRACKET, cat);
        KeyBinding lyrics = key("key.songplayer.lyrics", GLFW.GLFW_KEY_H, cat);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (edit.wasPressed()) client.setScreen(new SettingsScreen());
            while (prev.wasPressed()) MediaReader.command("prev");
            while (toggle.wasPressed()) MediaReader.command("toggle");
            while (next.wasPressed()) MediaReader.command("next");
            while (lyrics.wasPressed()) {
                Cfg.lyrics = !Cfg.lyrics;
                Cfg.save();
                if (client.player != null)
                    client.player.sendMessage(Text.literal("Lyrics: " + (Cfg.lyrics ? "ON" : "OFF")), true);
            }
        });

        HudElementRegistry.addLast(Identifier.of("songplayer", "hud"),
                (ctx, tickCounter) -> SongPlayerHud.render(ctx, false));
    }
}
