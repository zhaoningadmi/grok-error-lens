package lens.cli;

import lens.GrokClient;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

public final class Main {
    private static final int MAX_BYTES = 64 * 1024;
    private static final String USAGE = "Usage: java -jar grok-error-lens.jar [--file PATH | - | --help]";

    public static void main(String[] args) {
        if (args.length == 1 && "--help".equals(args[0])) {
            System.out.println(USAGE);
            return;
        }
        try {
            String text;
            if (args.length == 0 || (args.length == 1 && "-".equals(args[0]))) {
                text = read(System.in);
            } else if (args.length == 2 && "--file".equals(args[0])) {
                try (InputStream file = Files.newInputStream(Path.of(args[1]))) {
                    text = read(file);
                }
            } else {
                throw new IllegalArgumentException(USAGE);
            }
            if (text.isBlank()) throw new IllegalArgumentException("请输入报错日志或代码。");
            var out = new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), true);
            GrokClient.fromEnvironment().stream(List.of(new GrokClient.Message("user", text)), delta -> {
                out.print(delta);
                out.flush();
            });
            out.println();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("请求已中断。");
            System.exit(130);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static String read(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) throw new IOException("输入超过 64 KiB。");
        return new String(bytes, StandardCharsets.UTF_8);
    }
}

