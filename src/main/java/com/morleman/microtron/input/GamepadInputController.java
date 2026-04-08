package com.morleman.microtron.input;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.models.Direction;

import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;

/**
 * Reads D-pad (POV hat) input from the first available gamepad (Xbox / PlayStation).
 * extracts and loads JInput's native DLLs at class-load time
 * so the controller works regardless of launch method (IDE, mvn javafx:run, JAR).
 */
public class GamepadInputController implements InputController {

    public static final boolean LOGGING = false;
    private static final Logger LOG = Logger.getLogger(GamepadInputController.class.getName());

    // CAVE: Load JInput natives first before ControllerEnvironment is first accessed!
    static {
        if (!LOGGING) {
            LOG.setLevel(Level.OFF);
            Logger root = Logger.getLogger("");
            for (java.util.logging.Handler h : root.getHandlers()) {
                final java.util.logging.Filter prev = h.getFilter();
                h.setFilter(r -> !r.getLoggerName().startsWith("net.java.games.input")
                        && (prev == null || prev.isLoggable(r)));
            }
        }
        loadJInputNatives();
    }

    private static final float STICK_DEADZONE = 0.5f;

    private Controller controller;
    private Component  povComponent;
    private Component  xAxisComponent; //stick support
    private Component  yAxisComponent;

    private Component        itemUseButton;
    private volatile boolean lastItemButtonState = false;

    // only on rising edge to prevent spaming items while holding the button down
    private final AtomicBoolean itemUsePending = new AtomicBoolean(false);

    /**
     * Creates a controller wrapping the gamepad at position {@code gamepadIndex}
     * in the ordered list returned by {@link #findGamepads()} (0 = best match).
     */
    public GamepadInputController(int gamepadIndex) {
        try {
            List<Controller> pads = findGamepads();
            if (pads.isEmpty()) {
                LOG.warning("JInput: no gamepads enumerated.");
                return;
            }
            if (gamepadIndex < 0 || gamepadIndex >= pads.size()) {
                LOG.log(Level.WARNING, "Gamepad index {0} out of range (found {1})", new Object[]{gamepadIndex, pads.size()});
                return;
            }
            Controller c = pads.get(gamepadIndex);
            for (Component comp : c.getComponents()) {
                Component.Identifier id = comp.getIdentifier();
                if (id == Component.Identifier.Axis.POV)     povComponent   = comp;
                if (id == Component.Identifier.Axis.X)       xAxisComponent = comp;
                if (id == Component.Identifier.Axis.Y)       yAxisComponent = comp;
                if (id == Component.Identifier.Button._0)    itemUseButton  = comp;
            }
            if (povComponent != null || (xAxisComponent != null && yAxisComponent != null)) {
                controller = c;
                LOG.log(Level.INFO, "Gamepad[{0}] selected: {1}", new Object[]{gamepadIndex, c.getName()});
                return;
            }
            LOG.log(Level.WARNING, "Gamepad {0} has no POV/D-pad or analog stick component", c.getName());
        } catch (Exception | Error e) {
            LOG.log(Level.WARNING, "Gamepad initialisation failed", e);
        }
    }

    public GamepadInputController() {
        this(0);
    }

    /**
     * Scans for all gamepads with a D-pad (POV hat) and returns them ordered by
     * type priority (GAMEPAD > STICK > UNKNOWN) and name-based score
     * This is neccessary if you have multiple controllers or even a CAD mouse (which shows up as a joystick even tho I only installed the driver for it and it isn´t plugged in)
     * I don´t want the game to use the CAD mouse as input device obviously, so the gamepad detection needs to be sorted. The best match is returned first (so not the CAD mouse ;)
     */
    static List<Controller> findGamepads() {
        Controller[] all;
        try {
            all = ControllerEnvironment.getDefaultEnvironment().getControllers();
        } catch (Exception | Error e) {
            LOG.log(Level.WARNING, "Could not enumerate controllers", e);
            return new ArrayList<>();
        }

        for (Controller c : all) {
            LOG.log(Level.INFO, "JInput device: \"{0}\" [type={1}]", new Object[]{c.getName(), c.getType()});
        }

        List<Controller> result = new ArrayList<>();
        for (Controller.Type preferred : new Controller.Type[]{
                Controller.Type.GAMEPAD,
                Controller.Type.STICK,
                Controller.Type.UNKNOWN}) {
            List<Controller> tier = new ArrayList<>();
            for (Controller c : all) {
                if (c.getType() != preferred) continue;
                if (!isXboxOrPlayStation(c)) continue;
                boolean hasPov = false, hasX = false, hasY = false;
                for (Component comp : c.getComponents()) {
                    Component.Identifier id = comp.getIdentifier();
                    if (id == Component.Identifier.Axis.POV) hasPov = true;
                    if (id == Component.Identifier.Axis.X)   hasX   = true;
                    if (id == Component.Identifier.Axis.Y)   hasY   = true;
                }
                if (hasPov || (hasX && hasY)) {
                    tier.add(c);
                }
            }
            tier.sort((a, b) -> Integer.compare(gamepadScore(b), gamepadScore(a)));
            result.addAll(tier);
        }
        return result;
    }

    // Returns the display names of all detected gamepads, in priority order
    public static List<String> getAvailableGamepadNames() {
        List<String> names = new ArrayList<>();
        for (Controller c : findGamepads()) names.add(getControllerDisplayName(c));
        return names;
    }

    // Returns a user-friendly label for a controller ("Xbox Controller" or "PlayStation Controller")
    // sry but we don´t want to show "Sony Interactive Entertainment Wireless Controller" in the UI :)
    static String getControllerDisplayName(Controller c) {
        String name = c.getName().toLowerCase(Locale.ROOT);
        if (name.contains("xbox") || name.contains("xinput")) return "Xbox Controller";
        return "PlayStation Controller";
    }

    // space mouse crying in the corner
    private static boolean isXboxOrPlayStation(Controller c) {
        String name = c.getName().toLowerCase(Locale.ROOT);
        return name.contains("xbox") || name.contains("xinput")
            || name.contains("wireless controller")
            || name.contains("dualshock") || name.contains("dualsense")
            || name.contains("playstation");
    }

    public boolean isConnected() {
        return controller != null;
    }

    public static void rescanControllers() {
        try {
            java.lang.reflect.Field f =
                    ControllerEnvironment.class.getDeclaredField("defaultEnvironment");
            f.setAccessible(true);
            f.set(null, null);
            LOG.info("JInput default environment reset for controller rescan.");
        } catch (Exception | Error e) {
            LOG.log(Level.FINE, "Could not reset JInput default environment for rescan", e);
        }
    }

    @Override
    public Direction getNextDirection(Direction current) {
        if (controller == null) return current;
        try {
            if (!controller.poll()) {
                controller = null; // controller disconnected
                return current;
            }

            // Detect rising edge on item-use button (Button _0)
            if (itemUseButton != null) {
                boolean pressed = itemUseButton.getPollData() > 0.5f;
                if (pressed && !lastItemButtonState) {
                    itemUsePending.set(true);
                }
                lastItemButtonState = pressed;
            }

            Direction candidate = null;
            if (povComponent != null) {
                candidate = povToDirection(povComponent.getPollData());
            }
            if (candidate == null) {
                candidate = stickToDirection();
            }
            if (candidate != null && candidate != current.opposite()) {
                return candidate;
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "Gamepad poll error", e);
        }
        return current;
    }

    // we love CAS
    @Override
    public boolean consumeItemUse() {
        return itemUsePending.compareAndSet(true, false);
    }

    private Direction stickToDirection() {
        if (xAxisComponent == null || yAxisComponent == null) return null;
        float x = xAxisComponent.getPollData();
        float y = yAxisComponent.getPollData();
        if (Math.abs(x) < STICK_DEADZONE && Math.abs(y) < STICK_DEADZONE) return null;
        if (Math.abs(x) >= Math.abs(y)) {
            return x > 0 ? Direction.RIGHT : Direction.LEFT;
        } else {
            return y > 0 ? Direction.DOWN : Direction.UP;
        }
    }

    // filters after names of every device which is connected to the PC. And it makes a scoring for each device
    // Helps by sorting the devices, that the controllers are first in the devices list
    private static int gamepadScore(Controller c) {
        String name = c.getName().toLowerCase(Locale.ROOT);
        if (name.contains("controller") || name.contains("gamepad")
                || name.contains("dualshock") || name.contains("dualsense")
                || name.contains("xbox"))                           return  2;
        if (name.contains("wireless") || name.contains("joystick")
                || name.contains("playstation"))                    return  1;
        if (name.contains("3dconnexion") || name.contains("spacemouse")
                || name.contains("aura")   || name.contains("led")
                || name.contains("keyboard") || name.contains("mouse")
                || name.contains("audio")  || name.contains("microphone")
                || name.contains("headset") || name.contains("emulator")) return -1;
        return 0;
    }

    private static void loadJInputNatives() {
        String os   = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean x64 = arch.contains("64");

        List<String> names = new ArrayList<>();
        if (os.contains("win")) {
            names.add(x64 ? "jinput-dx8_64.dll"    : "jinput-dx8.dll");
            names.add(x64 ? "jinput-raw_64.dll"    : "jinput-raw.dll");
            names.add(x64 ? "jinput-wintab_64.dll" : "jinput-wintab.dll");
        } else if (os.contains("mac")) {
            names.add("libjinput-osx.jnilib");
        } else {
            names.add(x64 ? "libjinput-linux64.so" : "libjinput-linux.so");
        }

        // first try: load JInput natives from bundled /natives resources (copied there by Maven build)
        if (extractAndLoadFromClasspath(names)) return;

        // attempt 2: load directly from target/natives/
        String fallback = System.getProperty("user.dir", ".")
                + File.separator + "target" + File.separator + "natives" + File.separator;
        loadFromDirectory(names, fallback);
    }

    private static boolean extractAndLoadFromClasspath(List<String> names) {
        try {
            Path tmpDir = Files.createTempDirectory("jinput");
            boolean anyLoaded = false;
            for (String name : names) {
                try (InputStream in = GamepadInputController.class.getResourceAsStream("/natives/" + name)) {
                    if (in == null) continue;
                    Path dest = tmpDir.resolve(name);
                    Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
                    System.load(dest.toAbsolutePath().toString());
                    LOG.log(Level.INFO, "Loaded JInput native from classpath: {0}", name);
                    anyLoaded = true;
                } catch (UnsatisfiedLinkError ule) {
                    anyLoaded = true; // already loaded by the JVM — that's fine
                } catch (Exception e) {
                    LOG.log(Level.FINE, "Classpath native load skipped for " + name, e);
                }
            }
            if (anyLoaded) {
                // JInput's DirectInputEnvironmentPlugin also calls System.loadLibrary() which
                // searches java.library.path. Add our temp dir to that search path so JInput
                // can find the DLLs we already loaded above
                ensureOnNativeLibraryPath(tmpDir);
            }
            return anyLoaded;
        } catch (IOException e) {
            return false;
        }
    }

    // best effort helper for JInput loadLibrary calls:
    // we already load natives via System.load(absolutePath), but JInput may later call
    // System.loadLibrary(name). so we add dir to java.library.path and try to clear
    // the ClassLoader native-path cache (sys_paths / usr_paths)
    // if reflection is blocked on newer JDKs, this can still work because those libs
    // are already loaded in this JVM process
    private static void ensureOnNativeLibraryPath(Path dir) {
        String dirStr = dir.toAbsolutePath().toString();
        System.setProperty("java.library.path",
                dirStr + File.pathSeparator + System.getProperty("java.library.path", ""));

        // Null the ClassLoader's cached native-path array so it re-reads the
        // updated system property on the next System.loadLibrary() call
        // Field names differ by JDK version; try both known names
        for (String fieldName : new String[]{"sys_paths", "usr_paths"}) {
            try {
                Field f = ClassLoader.class.getDeclaredField(fieldName);
                f.setAccessible(true);
                f.set(null, null);
                return; // cache cleared successfully
            } catch (NoSuchFieldException ignored) {
                // try the other candidate name
            } catch (ReflectiveOperationException e) {
                LOG.log(Level.FINE, "Could not reset ClassLoader." + fieldName
                        + " (add --add-opens java.base/java.lang=com.morleman.microtron to JVM args)", e);
                break;
            }
        }

        // Reflection is optional here. If it fails (or the field no longer exists),
        // the libs are still available because System.load(absolutePath)
        // already loaded them into the JVM process. Later System.loadLibrary()
        // calls from JInput will see them as already loaded, so we can continue.
    }

    private static void loadFromDirectory(List<String> names, String dir) {
        for (String name : names) {
            File lib = new File(dir + name);
            if (!lib.exists()) continue;
            try {
                System.load(lib.getAbsolutePath());
                LOG.log(Level.INFO, "Loaded JInput native from directory: {0}", lib.getAbsolutePath());
            } catch (UnsatisfiedLinkError ignored) {
                // already loaded
            }
        }
    }

    private static Direction povToDirection(float pov) {
        if (pov == Component.POV.UP)         return Direction.UP;
        if (pov == Component.POV.DOWN)       return Direction.DOWN;
        if (pov == Component.POV.LEFT)       return Direction.LEFT;
        if (pov == Component.POV.RIGHT)      return Direction.RIGHT;
        if (pov == Component.POV.UP_LEFT)    return Direction.UP;
        if (pov == Component.POV.UP_RIGHT)   return Direction.UP;
        if (pov == Component.POV.DOWN_LEFT)  return Direction.DOWN;
        if (pov == Component.POV.DOWN_RIGHT) return Direction.DOWN;
        return null; // POV.OFF — keep current direction
    }
}
