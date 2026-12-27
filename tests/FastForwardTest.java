import Hack.Controller.ControllerEvent;
import Hack.Controller.ControllerGUI;
import Hack.Controller.HackController;
import Hack.CPUEmulator.CPUEmulator;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

// Compile and run with Hack and Simulators on the classpath. No display required.
public class FastForwardTest {
    public static void main(String[] arguments) throws Exception {
        List<String> events = new ArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        ControllerGUI gui = (ControllerGUI) Proxy.newProxyInstance(
            ControllerGUI.class.getClassLoader(), new Class<?>[] { ControllerGUI.class },
            (proxy, method, args) -> {
                if (method.getName().equals("disableSpeedSlider"))
                    events.add("disabled");
                if (method.getName().equals("displayMessage")) {
                    String message = String.valueOf(args[0]);
                    if (message.equals("Running...") || message.equals("first") || message.equals("last"))
                        events.add(message);
                    if (message.contains("End of script"))
                        done.countDown();
                }
                return null;
            });
        HackController controller = new HackController(gui, new CPUEmulator() {
            public int getInitialAnimationMode() { return HackController.NO_DISPLAY_CHANGES; }
            public void prepareFastForward() { events.add("prepared"); }
            public void refresh() {}
        }, Path.of("tests", "FastForward.tst").toAbsolutePath().toString());

        Field task = HackController.class.getDeclaredField("fastForwardTask");
        task.setAccessible(true);
        ControllerEvent start = new ControllerEvent(gui, ControllerEvent.FAST_FORWARD, null);
        // Hold the step lock so neither worker can consume the first command.
        synchronized (controller) {
            controller.actionPerformed(start);
            Runnable stale = (Runnable) task.get(controller);
            controller.actionPerformed(new ControllerEvent(gui, ControllerEvent.STOP, null));
            controller.actionPerformed(start);
            if (stale == task.get(controller))
                throw new AssertionError("Restart reused the stopped task");
            // Simulate the old worker acquiring the lock first after restart.
            stale.run();
            if (events.contains("first"))
                throw new AssertionError("Stopped task advanced the script");
        }
        if (!done.await(10, TimeUnit.SECONDS) ||
            !events.equals(Arrays.asList("prepared", "Running...", "disabled",
                                         "prepared", "Running...", "disabled", "first", "last")))
            throw new AssertionError(events);
    }
}
