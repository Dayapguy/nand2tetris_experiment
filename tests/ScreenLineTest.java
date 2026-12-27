import Hack.VMEmulator.CPU;
import Hack.VMEmulator.VMEmulator;
import java.nio.file.Files;
import java.nio.file.Path;

// Run from a scratch directory with the emulator and builtInVMCode on the classpath.
public class ScreenLineTest {
    private static final int[][] lines = {
        {0, 0, 511, 0}, {511, 255, 0, 255}, {15, 20, 15, 20},
        {2, 20, 13, 20}, {16, 20, 15, 20}, {17, 21, 46, 21},
        {497, 22, 3, 22}, {32, 23, 63, 23}, {511, 255, 511, 255},
        {7, 5, 7, 1}, {20, 1, 16, 5}
    };

    private static String draw(int[] line) {
        StringBuilder code = new StringBuilder();
        for (int coordinate : line)
            code.append("push constant ").append(coordinate).append("\n");
        return code + "call Screen.drawLine 4\npop temp 0\n";
    }

    private static void run() throws Exception {
        StringBuilder code = new StringBuilder("function Sys.init 0\n");
        for (int color : new int[]{1, 0}) {
            code.append("push constant ").append(color).append("\ncall Screen.setColor 1\npop temp 0\n");
            for (int[] line : lines)
                code.append(draw(line)).append("push constant 1\npop temp 1\n");
        }
        code.append(draw(new int[]{512, 0, 0, 0}))
            .append("label DONE\ngoto DONE\nfunction Sys.error 0\npush argument 0\npop temp 2\nlabel ERROR\ngoto ERROR\n");
        Path program = Files.createTempDirectory("screen-line").resolve("Sys.vm");
        program.getParent().toFile().deleteOnExit();
        program.toFile().deleteOnExit();
        Files.writeString(program, code);

        var field = VMEmulator.class.getDeclaredField("cpu");
        field.setAccessible(true);
        CPU cpu = (CPU) field.get(new VMEmulator());
        // Supply the GUI confirmation required to resolve built-ins in a headless VM.
        var vm = cpu.getProgram();
        var gui = vm.getClass().getDeclaredField("gui");
        gui.setAccessible(true);
        gui.set(vm, java.lang.reflect.Proxy.newProxyInstance(gui.getType().getClassLoader(),
            new Class<?>[]{gui.getType()}, (proxy, method, args) -> method.getName().equals("confirmBuiltInAccess")));
        var flag = Hack.ComputerParts.ComputerPart.class.getDeclaredField("hasGUI");
        flag.setAccessible(true);
        flag.setBoolean(vm, true);
        // Headless CPUs also omit the worker that handles built-in calls.
        var worker = CPU.class.getDeclaredField("builtInFunctionsRunner");
        worker.setAccessible(true);
        worker.set(cpu, new Hack.VMEmulator.BuiltInFunctionsRunner(cpu, new java.io.File("builtInVMCode")));
        vm.loadProgram(program.toString());
        cpu.boot();
        var ram = cpu.getRAM();
        short[] expected = new short[8192];
        for (boolean black : new boolean[]{true, false}) {
            for (int[] line : lines) {
                for (int i = 0; i < expected.length; i++) {
                    expected[i] = (short) 0xa55a;
                    ram.setValueAt(16384 + i, expected[i], false);
                }
                // Independent pixel reference for horizontal, vertical and 45 degree lines.
                int x = line[0], y = line[1];
                while (true) {
                    int word = y * 32 + x / 16;
                    int bit = 1 << (x % 16);
                    if (black) expected[word] |= bit;
                    else expected[word] &= ~bit;
                    if (x == line[2] && y == line[3]) break;
                    x += Integer.compare(line[2], x);
                    y += Integer.compare(line[3], y);
                }
                ram.setValueAt(6, (short) 0, false);
                for (int step = 0; step < 50 && ram.getValueAt(6) == 0; step++)
                    cpu.executeInstruction();
                if (ram.getValueAt(6) != 1) throw new AssertionError("Missing VM return");
                for (int i = 0; i < expected.length; i++)
                    if (ram.getValueAt(16384 + i) != expected[i])
                        throw new AssertionError(java.util.Arrays.toString(line) + " at word " + i);
            }
        }
        for (int step = 0; step < 50 && ram.getValueAt(7) == 0; step++)
            cpu.executeInstruction();
        if (ram.getValueAt(7) != 8) throw new AssertionError("Expected Sys.error(8)");
    }

    public static void main(String[] args) {
        try {
            run();
            System.out.println("ScreenLineTest passed");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0); // Stop the emulator's built-in worker thread.
    }
}
