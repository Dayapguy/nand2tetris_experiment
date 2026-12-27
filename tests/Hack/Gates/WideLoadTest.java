package Hack.Gates;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.StringJoiner;

// Standalone regression test. Run from InstallDir with Nand and DFF compiled.
public class WideLoadTest {
    private static Path dir;

    private static GateClass load(String name, String body) throws Exception {
        Files.writeString(dir.resolve(name + ".hdl"), "CHIP " + name + " { " + body + " }");
        return GateClass.getGateClass(name, false);
    }

    private static void check(boolean condition, String message) {
        if (!condition)
            throw new AssertionError(message);
    }

    private static void wide(int width) throws Exception {
        StringJoiner pins = new StringJoiner(",");
        StringBuilder parts = new StringBuilder();
        for (int i = 0; i < width; i++) {
            pins.add("o" + i);
            parts.append("Nand(a=x,b=x,out=o").append(i).append(");\n");
        }
        GateClass chip = load("Wide" + width, "IN x; OUT " + pins + "; PARTS:\n" + parts);
        check(!chip.isInputClocked[0], "combinational input");
        check(Arrays.equals(chip.isOutputClocked, new boolean[width]), "combinational outputs");
        Gate gate = chip.newInstance();
        for (short x = 0; x <= 1; x++) {
            gate.getNode("x").set(x);
            gate.eval();
            for (Node output : gate.getOutputNodes())
                check(output.get() == 1 - x, "wrong inverted output");
        }
    }

    public static void main(String[] args) throws Exception {
        dir = Files.createTempDirectory("wide-hdl");
        GatesManager.getInstance().setWorkingDir(dir.toFile());
        GatesManager.getInstance().setBuiltInDir(new File("builtInChips"));
        dir.toFile().deleteOnExit();
        try {
            wide(1);
            wide(4096);
            GateClass delay = load("Delay", "IN x; OUT y; PARTS: DFF(in=x,out=y);");
            check(delay.isClocked() && delay.isInputClocked[0] && delay.isOutputClocked[0],
                  "clocked path");
            GateClass mixed = load("Mixed", "IN x,d; OUT y,q; PARTS: "
                + "Nand(a=t,b=t,out=y); Delay(x=d,y=q); Nand(a=x,b=x,out=t);");
            check(Arrays.equals(mixed.isInputClocked, new boolean[]{false, true}), "mixed inputs");
            check(Arrays.equals(mixed.isOutputClocked, new boolean[]{false, true}), "mixed outputs");
            load("Feedback", "OUT y; PARTS: DFF(in=t,out=q); Nand(a=q,b=q,out=t,out=y);");
            try {
                load("Cycle", "OUT y; PARTS: Nand(a=t,b=t,out=t,out=y);");
                throw new AssertionError("accepted combinational cycle");
            } catch (HDLException e) {
                check(e.getMessage().contains("circle"), e.getMessage());
            }

            // A new local override must win even with the built-in Nand still cached.
            Files.writeString(dir.resolve("Nand.hdl"),
                "CHIP Nand { IN a,b; OUT out; PARTS: DFF(in=a,out=out); }");
            GateClass local = load("Local", "IN x; OUT y; PARTS: Nand(a=x,b=x,out=y);");
            check(local.isClocked(), "stale part resolution");
        } finally {
            for (File file : dir.toFile().listFiles())
                file.deleteOnExit();
        }
    }
}
