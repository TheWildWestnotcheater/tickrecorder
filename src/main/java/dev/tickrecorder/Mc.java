package dev.tickrecorder;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Minecraft 26.3: the game is not obfuscated, so the parts whose names moved around between snapshots are found by
 * name at runtime (tested in 26.3). Anything that is not found simply counts as
 * "not pressed" / "unknown" instead of crashing.
 */
final class Mc {
    private Mc() {}

    static final String MC = "26.3";

    // ------------------------------------------------------------------ keys
    private static Method isDown;
    private static boolean isDownSearched;
    private static KeyMapping[] hotbarKeys;
    private static boolean hotbarSearched;

    static boolean down(KeyMapping k) {
        if (k == null) return false;
        try {
            if (!isDownSearched) {
                isDownSearched = true;
                isDown = KeyMapping.class.getMethod("isDown");
            }
            return isDown != null && (Boolean) isDown.invoke(k);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isDown = null;
            return false;
        }
    }

    static boolean hotbarDown(int slot) {
        try {
            if (!hotbarSearched) {
                hotbarSearched = true;
                Object o = Minecraft.getInstance().options;
                for (Field f : o.getClass().getFields()) {
                    if (f.getType() == KeyMapping[].class && f.getName().toLowerCase(Locale.ROOT).contains("hotbar")) {
                        hotbarKeys = (KeyMapping[]) f.get(o);
                    }
                }
            }
            return hotbarKeys != null && slot >= 0 && slot < hotbarKeys.length && down(hotbarKeys[slot]);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hotbarKeys = null;
            return false;
        }
    }

    // ------------------------------------------------------------------ screen
    private static final List<Supplier<Screen>> SCREEN_WAYS = new ArrayList<>();
    private static Supplier<Screen> screenWay;

    static Screen screen() {
        if (SCREEN_WAYS.isEmpty()) buildScreenWays();
        if (screenWay != null) {
            Screen s = screenWay.get();
            if (s != null) return s;
        }
        for (Supplier<Screen> way : SCREEN_WAYS) {
            Screen s = way.get();
            if (s != null) {
                screenWay = way;
                return s;
            }
        }
        return null;
    }

    private static synchronized void buildScreenWays() {
        if (!SCREEN_WAYS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (Field f : Minecraft.class.getDeclaredFields()) {
            if (!Screen.class.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
            } catch (Exception ignored) {
                continue;
            }
            SCREEN_WAYS.add(() -> {
                try {
                    return (Screen) f.get(mc);
                } catch (Exception e) {
                    return null;
                }
            });
        }
        for (Object holder : new Object[]{mc, gui(mc)}) {
            if (holder == null) continue;
            for (Method m : holder.getClass().getMethods()) {
                if (m.getParameterCount() != 0 || !Screen.class.isAssignableFrom(m.getReturnType())) continue;
                SCREEN_WAYS.add(() -> {
                    try {
                        return (Screen) m.invoke(holder);
                    } catch (Exception e) {
                        return null;
                    }
                });
            }
        }
        if (SCREEN_WAYS.isEmpty()) SCREEN_WAYS.add(() -> null);
    }

    private static Object gui(Minecraft mc) {
        try {
            for (Field f : Minecraft.class.getDeclaredFields()) {
                if (f.getName().equals("gui")) {
                    f.setAccessible(true);
                    return f.get(mc);
                }
            }
            for (Method m : Minecraft.class.getMethods()) {
                if (m.getParameterCount() == 0 && m.getName().equals("getGui")) return m.invoke(mc);
            }
        } catch (Exception ignored) {
            // no gui object
        }
        return null;
    }

    // ------------------------------------------------------------------ mouse
    private static Method xpos, ypos, getWindow, handle, glfwButton, mhLeft, mhRight, windowActive;
    private static boolean mouseSearched, windowActiveSearched;

    private static void searchMouse(Minecraft mc) {
        if (mouseSearched) return;
        mouseSearched = true;
        try {
            Object mh = mc.mouseHandler;
            xpos = mh.getClass().getMethod("xpos");
            ypos = mh.getClass().getMethod("ypos");
        } catch (ReflectiveOperationException | RuntimeException e) {
            xpos = null;
        }
        try {
            getWindow = Minecraft.class.getMethod("getWindow");
            Object win = getWindow.invoke(mc);
            for (String n : new String[]{"handle", "getWindow", "getHandle"}) {
                try {
                    Method m = win.getClass().getMethod(n);
                    if (m.getReturnType() == long.class) {
                        handle = m;
                        break;
                    }
                } catch (NoSuchMethodException ignored) {
                    // next name
                }
            }
            Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW", false, Minecraft.class.getClassLoader());
            glfwButton = glfw.getMethod("glfwGetMouseButton", long.class, int.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            glfwButton = null;
        }
        if (glfwButton == null || handle == null) {
            try {
                mhLeft = mc.mouseHandler.getClass().getMethod("isLeftPressed");
                mhRight = mc.mouseHandler.getClass().getMethod("isRightPressed");
            } catch (ReflectiveOperationException | RuntimeException e) {
                mhLeft = mhRight = null;
            }
        }
    }

    static double[] mouse() {
        Minecraft mc = Minecraft.getInstance();
        searchMouse(mc);
        if (xpos == null) return null;
        try {
            return new double[]{((Number) xpos.invoke(mc.mouseHandler)).doubleValue(),
                    ((Number) ypos.invoke(mc.mouseHandler)).doubleValue()};
        } catch (ReflectiveOperationException | RuntimeException e) {
            xpos = null;
            return null;
        }
    }

    static boolean mouseButton(int button) {
        Minecraft mc = Minecraft.getInstance();
        searchMouse(mc);
        if (glfwButton != null && handle != null) {
            try {
                long h = ((Number) handle.invoke(getWindow.invoke(mc))).longValue();
                return ((Number) glfwButton.invoke(null, h, button)).intValue() == 1;
            } catch (ReflectiveOperationException | RuntimeException e) {
                glfwButton = null;
            }
        }
        if (mhLeft == null) return false;
        try {
            return Boolean.TRUE.equals((button == 0 ? mhLeft : mhRight).invoke(mc.mouseHandler));
        } catch (ReflectiveOperationException | RuntimeException e) {
            mhLeft = null;
            return false;
        }
    }

    /** Minecraft in front? Without a screen: the mouse is captured; with a screen: the game window is active. */
    static boolean focused() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (screen() == null) return mc.mouseHandler.isMouseGrabbed();
            if (!windowActiveSearched) {
                windowActiveSearched = true;
                windowActive = Minecraft.class.getMethod("isWindowActive");
            }
            return windowActive == null || Boolean.TRUE.equals(windowActive.invoke(mc));
        } catch (Exception | LinkageError e) {
            return true;
        }
    }

    // ------------------------------------------------------------------ chat, folder
    private static Object chatTarget;
    private static Method chatMethod;
    private static boolean chatWithBoolean;

    static void chat(String msg) {
        Component text = Component.literal("[TickRecorder] " + msg);
        Minecraft mc = Minecraft.getInstance();
        try {
            if (chatMethod == null) findChat(mc);
            if (chatMethod != null) {
                if (chatWithBoolean) chatMethod.invoke(chatTarget, text, false);
                else chatMethod.invoke(chatTarget, text);
                return;
            }
        } catch (Exception e) {
            chatMethod = null;
        }
        TickRecorderClient.LOG.info("[TickRecorder] {}", msg);
    }

    private static void findChat(Minecraft mc) throws Exception {
        Object gui = gui(mc);
        if (gui != null) {
            for (Method g : gui.getClass().getMethods()) {
                if (g.getParameterCount() != 0 || !g.getName().toLowerCase(Locale.ROOT).contains("chat")) continue;
                Object chat = g.invoke(gui);
                if (chat == null) continue;
                for (Method m : chat.getClass().getMethods()) {
                    if (m.getName().equals("addMessage") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isAssignableFrom(Component.class)) {
                        chatTarget = chat;
                        chatMethod = m;
                        chatWithBoolean = false;
                        return;
                    }
                }
            }
        }
        Object player = mc.player;
        if (player != null) {
            for (String name : new String[]{"displayClientMessage", "sendSystemMessage", "sendMessage"}) {
                for (Method m : player.getClass().getMethods()) {
                    if (!m.getName().equals(name)) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 2 && p[0].isAssignableFrom(Component.class) && p[1] == boolean.class) {
                        chatTarget = player;
                        chatMethod = m;
                        chatWithBoolean = true;
                        return;
                    }
                    if (p.length == 1 && p[0].isAssignableFrom(Component.class)) {
                        chatTarget = player;
                        chatMethod = m;
                        chatWithBoolean = false;
                        return;
                    }
                }
            }
        }
    }

    static boolean openFolder(Path dir) {
        for (String cls : new String[]{"net.minecraft.util.Util", "net.minecraft.Util"}) {
            try {
                Class<?> util = Class.forName(cls, false, Minecraft.class.getClassLoader());
                Object os = util.getMethod("getPlatform").invoke(null);
                for (Method m : os.getClass().getMethods()) {
                    if (m.getParameterCount() != 1) continue;
                    if (m.getName().equals("openPath") && m.getParameterTypes()[0] == Path.class) {
                        m.invoke(os, dir);
                        return true;
                    }
                    if (m.getName().equals("openFile") && m.getParameterTypes()[0] == File.class) {
                        m.invoke(os, dir.toFile());
                        return true;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // next class name
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] cmd = os.contains("win") ? new String[]{"explorer.exe", dir.toAbsolutePath().toString()}
                : os.contains("mac") ? new String[]{"open", dir.toAbsolutePath().toString()}
                : new String[]{"xdg-open", dir.toAbsolutePath().toString()};
        try {
            new ProcessBuilder(cmd).start();
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }
}
