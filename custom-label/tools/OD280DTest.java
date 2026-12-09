import java.nio.file.Path;
import java.util.Scanner;
import javax.imageio.ImageIO;
import org.icpc.tools.balloon.LabelLayout;

// Standalone local test. No contest connection or changes to balloon records.
class OD280DTest {
    static final String QUEUE = "OD280D TSPL";
    static final String[] COLORS = {"red", "blue", "purple", "green", "orange", "yellow"};

    public static void main(String[] args) throws Exception {
        var layout = new LabelLayout(Path.of("custom-label/layout.properties"));
        if (layout.width != 40 || layout.height != 60)
            throw new IllegalStateException("Expected 40 x 60 mm");
        var input = new Scanner(System.in);
        System.out.println("OD280D TSPL | 40 x 60 mm | 独立编号测试，不修改比赛数据");
        System.out.print("张数 1-100（先用 1 张确认无乱码，直接回车退出）> ");
        String line = input.nextLine().trim();
        if (line.isEmpty()) return;
        int count = Integer.parseInt(line);
        if (count < 1 || count > 100) throw new IllegalArgumentException("1-100");
        System.out.print("每分钟提交张数 1-120，输入 0 表示尽快提交 > ");
        int rate = Integer.parseInt(input.nextLine().trim());
        if (rate < 0 || rate > 120) throw new IllegalArgumentException("0-120");
        var preview = Path.of("custom-output/od280d-preview.png").toFile();
        for (int i = 1; i <= count; i++) {
            var image = layout.render(fields(layout, i), 203);
            if (i == 1) ImageIO.write(image, "png", preview);
        }
        System.out.printf("已预渲染 %d 张，首张见 %s。按 3 mm 间隙估计用纸 %.2f m。%n",
                count, preview, count * 0.063);
        System.out.println("如仍印出 SIZE 或 BITMAP，请停止测试。Ctrl+C 可停止后续提交，已入队的任务需到 Windows 管理。");
        System.out.printf("向 %s 实际打印需输入 PRINT %d，其他输入退出 > ", QUEUE, count);
        if (!input.hasNextLine() || !input.nextLine().trim().equals("PRINT " + count)) return;
        long start = System.nanoTime();
        for (int i = 1; i <= count; i++) {
            long before = System.nanoTime();
            String id = String.format("OD-Test-%03d-of-%03d", i, count);
            System.out.printf("%s ... ", id);
            layout.print(fields(layout, i), QUEUE, id);
            System.out.printf("已提交 +%.2f s%n", (System.nanoTime() - start) / 1e9);
            if (rate > 0 && i < count) {
                long wait = 60_000_000_000L / rate - (System.nanoTime() - before);
                if (wait > 0) Thread.sleep(java.time.Duration.ofNanos(wait));
            }
        }
        System.out.println("提交结束。请等最后一张出纸再停表，按座位号核对漏打和重打。");
    }

    static java.util.Map<String, String> fields(LabelLayout layout, int i) {
        int j = (i - 1) % COLORS.length;
        return layout.fields("" + (503 + j), String.format("%03d", i), "压测",
                "" + (char) ('A' + j), COLORS[j]);
    }
}
