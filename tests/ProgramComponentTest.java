import Hack.VMEmulator.VMEmulatorInstruction;
import SimulatorsGUI.ProgramComponent;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.Arrays;
import javax.swing.*;

// Run from the repository root with a desktop JDK (PowerShell):
// javac -d out -sourcepath 'SimulatorsGUIPackageSource;HackGUIPackageSource;HackPackageSource;SimulatorsPackageSource;CompilersPackageSource' tests/ProgramComponentTest.java
// java -Xmx128m -XX:ActiveProcessorCount=1 -cp out ProgramComponentTest
public class ProgramComponentTest extends ProgramComponent {
    private static ProgramComponentTest panel;
    private static JFrame frame;

    private static void check(boolean condition, String message) {
        if (!condition)
            throw new AssertionError(message);
    }

    private static VMEmulatorInstruction[] program(int size) {
        VMEmulatorInstruction[] rows = new VMEmulatorInstruction[size];
        Arrays.fill(rows, new VMEmulatorInstruction((byte) 1, (short) 0));
        return rows;
    }

    private static Object field(Object owner, Class<?> type, String name) {
        try {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void verify(int size) {
        check(programTable.getRowCount() == size, "row count");
        Object search = field(this, ProgramComponent.class, "searchWindow");
        check(field(search, search.getClass(), "instructions") == instructions, "stale search");
        check(programTable.getSelectedRow() == -1, "stale selection");
        if (size == 0)
            return;
        int last = size - 1;
        check(instructions[last] != null, "caller array was retained");
        check(programTable.getVisibleRect().contains(programTable.getCellRect(last, 0, true)),
              "last instruction outside viewport");
        check(Color.YELLOW.equals(programTable.prepareRenderer(
              programTable.getCellRenderer(last, 0), last, 0).getBackground()), "highlight");
    }

    private void measure(int size) {
        VMEmulatorInstruction[] rows = program(size);
        long[] times = new long[15];
        for (int i = -2; i < times.length; i++) {
            long start = System.nanoTime();
            setContents(rows, size);
            setCurrentInstruction(size - 1);
            if (i >= 0)
                times[i] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        System.out.println(size + " rows median ms " + times[7] / 1e6);
        check(times[7] < 100_000_000L, "fixed wait regression");
    }

    private static void runWorker(Runnable update) {
        Thread worker = new Thread(update);
        worker.start();
        try {
            worker.join(5000);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        check(!worker.isAlive(), "worker blocked waiting for EDT");
    }

    public static void main(String[] args) throws Exception {
        try {
            SwingUtilities.invokeAndWait(() -> {
                panel = new ProgramComponentTest();
                panel.setVisibleRows(15);
                frame = new JFrame();
                frame.setContentPane(panel);
                frame.pack();
                panel.programTable.getModel().addTableModelListener(event ->
                    check(SwingUtilities.isEventDispatchThread(), "worker changed model"));
                panel.measure(32);
                panel.verify(32);
                panel.measure(30000);
                panel.verify(30000);
                panel.programTable.setRowSelectionInterval(2, 2);
                panel.reset();
                panel.verify(0);
            });
            VMEmulatorInstruction[] rows = program(30001);
            SwingUtilities.invokeAndWait(() -> {
                // Hold the EDT while the worker queues a load and multiple PC updates.
                runWorker(() -> {
                    panel.setContents(rows, 30000);
                    rows[29999] = null;
                    panel.setCurrentInstruction(0);
                    panel.setCurrentInstruction(29999);
                });
            });
            SwingUtilities.invokeAndWait(() -> panel.verify(30000));
            panel.reset();
            panel.setContents(program(32), 32);
            panel.setCurrentInstruction(31);
            SwingUtilities.invokeAndWait(() -> panel.verify(32));
            SwingUtilities.invokeAndWait(() -> {
                runWorker(() -> panel.setContents(program(100), 100));
                panel.reset();
                panel.verify(0);
            });
            SwingUtilities.invokeAndWait(() -> panel.verify(0));
            panel.setContents(program(32), 32);
            panel.setCurrentInstruction(31);
            panel.reset();
            SwingUtilities.invokeAndWait(() -> panel.verify(0));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (frame != null)
                    frame.dispose();
            });
        }
    }
}
