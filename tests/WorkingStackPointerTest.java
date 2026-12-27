import Hack.ComputerParts.Memory;
import Hack.ComputerParts.TrimmedAbsoluteMemorySegment;
import HackGUI.TrimmedValuesOnlyAbsoluteMemorySegmentComponent;
import java.awt.Point;
import java.awt.Rectangle;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

/** Run headless with Hack and HackGUI on the class path and assertions enabled. */
public class WorkingStackPointerTest extends TrimmedValuesOnlyAbsoluteMemorySegmentComponent {
    private static final int BASE = 256;
    private volatile int scrolledRows = -1;

    protected void scrollToPointer() {
        assert SwingUtilities.isEventDispatchThread();
        super.scrollToPointer();
        scrolledRows = segmentTable.getRowCount();
    }

    private void checkLayout(int rows) {
        JViewport viewport = scrollPane.getViewport();
        int height = segmentTable.getRowHeight();
        assert segmentTable.getRowCount() == rows;
        assert segmentTable.getHeight() == rows * height;
        assert viewport.getViewPosition().y == Math.max(0, rows * height - viewport.getHeight());
        if (rows > 0) {
            Rectangle last = segmentTable.getCellRect(rows - 1, 0, true);
            assert viewport.getViewRect().contains(last);
            // Animation targets are clamped to the last complete visible row.
            int row = Math.min(rows - 1, viewport.getHeight() / height - 1);
            Point actual = getCoordinates(BASE + rows - 1);
            assert actual.equals(SwingUtilities.convertPoint(segmentTable, 0, row * height, this));
            assert viewport.getViewRect().contains(segmentTable.getCellRect(row, 0, true));
        }
    }

    public static void main(String[] args) throws Exception {
        WorkingStackPointerTest[] holder = new WorkingStackPointerTest[1];
        SwingUtilities.invokeAndWait(() -> {
            WorkingStackPointerTest view = holder[0] = new WorkingStackPointerTest();
            view.setSize(150, 200);
            view.doLayout();
            view.setTopLevelLocation(view);
            view.setStartAddress(BASE);
            for (int rows : new int[] {0, 1, 1500, 1501, 700, 2, 0}) {
                view.setPointer(BASE + rows);
                view.checkLayout(rows);
            }
        });

        // Exercise the same synchronous write as a VM controller step.
        WorkingStackPointerTest view = holder[0];
        Memory ram = new Memory(2048, null);
        TrimmedAbsoluteMemorySegment stack = new TrimmedAbsoluteMemorySegment(ram, view);
        SwingUtilities.invokeAndWait(() -> stack.setStartAddress(BASE));
        stack.setValueAt(BASE + 1499, (short)42, true);
        assert view.scrolledRows == 1500;
        assert ram.getValueAt(BASE + 1499) == 42;
        SwingUtilities.invokeAndWait(() -> view.checkLayout(1500));

        Thread.currentThread().interrupt();
        stack.setPointerAddress(BASE);
        boolean interrupted = Thread.interrupted();
        assert interrupted;
        assert view.scrolledRows == 0;
        SwingUtilities.invokeAndWait(() -> view.checkLayout(0));
    }
}
