package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.NativeFactory;
import com.group_finity.mascot.image.NativeImage;
import com.group_finity.mascot.image.TranslucentWindow;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.SystemTray;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/** Linux/X11 smoke test. Uses synthetic artwork, no release assets or network. */
public final class LinuxSmoke {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        try {
            check(!Desktop.WIN, "requires Linux");
            if (args.length == 0) {
                NativeFactory factory = NativeFactory.getInstance();
                check(factory instanceof com.group_finity.mascot.generic.NativeFactoryImpl, "Linux must select generic desktop");
                factory.getEnvironment().init();
                check(factory.getEnvironment().getScreen().getWidth() > 0, "screen bounds");

                BufferedImage sprite = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = sprite.createGraphics();
                g.setColor(Color.RED);
                g.fillRect(8, 8, 16, 16);
                g.dispose();
                NativeImage nativeImage = factory.newNativeImage(sprite);
                TranslucentWindow window = factory.newTransparentWindow();
                try {
                    window.asComponent().setBounds(10, 10, 32, 32);
                    window.setAlwaysOnTop(true);
                    window.setImage(nativeImage);
                    window.asComponent().setVisible(true);
                    window.updateImage();
                    check(window.asComponent().isShowing(), "sprite window must be shown");
                } finally {
                    window.dispose();
                }
                if (!SystemTray.isSupported()) {
                    Method tray = Main.class.getDeclaredMethod("createTrayIcon");
                    tray.setAccessible(true);
                    tray.invoke(Main.getInstance()); // no tray must not abort startup
                }
            }
            check(!Ollama.bundled(), "no Windows executable");
            check(!LiveVoice.installed(), "no bundled Windows Python");
            check(!Addon.EAR.installed(), "no Windows speech recognition");
            AtomicBoolean done = new AtomicBoolean(false);
            Addon.MODEL.install(() -> done.set(true));
            check(done.get(), "Windows installer refused synchronously");
            done.set(false);
            Updater.install(null, () -> done.set(true));
            check(done.get(), "Windows updater refused synchronously");
            check(Desktop.screenshotBase64(256, null) == null, "screen capture must fail closed");
            System.out.println(args.length == 0 ? "Linux desktop smoke passed" : "Linux headless safety smoke passed");
            System.exit(0);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }
}
