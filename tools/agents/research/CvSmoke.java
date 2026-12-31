//@category CineVault
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.DecompInterface;
public class CvSmoke extends GhidraScript {
    public void run() throws Exception {
        var found = getGlobalFunctions("cv_lab_sum");
        if (found.size() != 1) throw new Exception("Expected precisely one fixture function");
        var iface = new DecompInterface();
        try {
            if (!iface.openProgram(currentProgram)) throw new Exception("Cannot open program");
            var result = iface.decompileFunction(found.get(0), 30, monitor);
            if (!result.decompileCompleted()) throw new Exception(result.getErrorMessage());
            var c = result.getDecompiledFunction().getC();
            if (!(c.contains("cv_lab_sum") && (c.contains("0x11") || c.contains("17"))))
                throw new Exception("Unexpected fixture decompilation");
            println("CV_SMOKE_PASS: cv_lab_sum and constant 17 recovered");
        } finally { iface.dispose(); }
    }
}
