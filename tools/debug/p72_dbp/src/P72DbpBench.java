import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 3-Probe Debugger P10.2g, item dbp of the P7.2 gate (tools/debug/p72_gate.py): the device driver, run by app_process.
 *
 * <pre>
 * CLASSPATH=driver.zip app_process DIR P72DbpBench RUNNER.zip WORKLOAD.js WARMUP ROUNDS MODES LABEL=JAR.zip ...
 * </pre>
 *
 * <p>Each LABEL gets its own PathClassLoader over its dexed Rhino jar and the runner, so the jars run side by side in one
 * ART process. Every round runs each jar in each mode, the jars and the modes rotated by the round so that none is always
 * first. Prints one line per run: "RUN|WARM label mode key=value ...".
 *
 * <p>zh-CN: P7.2 门禁 dbp 项的设备端驱动, 由 app_process 运行. 每个标签用自己的 PathClassLoader 装各自 dex 化的 Rhino jar 与
 * runner, 在同一个 ART 进程里并排运行; 每轮每个 jar 每种模式各跑一次, 先后按轮次轮换. 每次运行输出一行.
 */
public final class P72DbpBench {
    private P72DbpBench() {}

    public static void main(String[] args) throws Exception {
        String runner = args[0];
        String source = new String(Files.readAllBytes(Paths.get(args[1])), StandardCharsets.UTF_8);
        int warmup = Integer.parseInt(args[2]);
        int rounds = Integer.parseInt(args[3]);
        String[] modes = args[4].split(",");
        ClassLoader boot = String.class.getClassLoader();
        Class<?> pathClassLoader = Class.forName("dalvik.system.PathClassLoader");
        List<String> labels = new ArrayList<>();
        List<Method> runs = new ArrayList<>();
        for (int i = 5; i < args.length; i++) {
            String[] kv = args[i].split("=", 2);
            ClassLoader loader = (ClassLoader) pathClassLoader.getConstructor(String.class, ClassLoader.class)
                    .newInstance(kv[1] + ":" + runner, boot);
            Class<?> type = Class.forName("org.autojs.p72dbp.Runner", true, loader);
            labels.add(kv[0]);
            runs.add(type.getMethod("run", String.class, String.class));
        }
        System.out.println("PROCESS pid=" + android.os.Process.myPid() + " labels=" + labels + " modes=" + String.join(",", modes));
        for (int r = 0; r < warmup + rounds; r++) {
            for (int j = 0; j < runs.size(); j++) {
                int jj = (j + r) % runs.size();
                for (int m = 0; m < modes.length; m++) {
                    String mode = modes[(m + r) % modes.length];
                    String line = (String) runs.get(jj).invoke(null, source, mode);
                    System.out.println((r < warmup ? "WARM " : "RUN ") + labels.get(jj) + " " + mode + " " + line);
                    System.out.flush();
                }
            }
        }
    }
}
