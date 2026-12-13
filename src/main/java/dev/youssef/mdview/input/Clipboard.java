package dev.youssef.mdview.input;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import org.jline.terminal.Terminal;

public final class Clipboard {
    public record Result(int chars, boolean copied, String message) {}

    private final Terminal terminal;
    private final ClipboardSupport.Detection detection;

    public Clipboard(Terminal terminal) {
        this(terminal, ClipboardSupport.detect());
    }

    Clipboard(Terminal terminal, ClipboardSupport.Detection detection) {
        this.terminal = terminal;
        this.detection = detection;
    }

    public String note() {
        return detection.note();
    }

    public String shortNote() {
        return detection.shortNote();
    }

    public Result copy(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        for (ClipboardSupport.Helper helper : detection.helpers()) {
            if (runHelper(helper, bytes)) {
                return new Result(text.length(), true, "copied via " + helper.name());
            }
        }
        if (detection.osc52() != ClipboardSupport.Osc52.UNSUPPORTED) {
            try {
                writeOsc52(bytes);
                String method = detection.osc52() == ClipboardSupport.Osc52.SUPPORTED
                        ? "sent via OSC 52"
                        : "sent via OSC 52 (unverified)";
                return new Result(text.length(), true, method);
            } catch (IOException e) {
                return new Result(0, false, "clipboard write failed: " + e.getMessage());
            }
        }
        String message = detection.note();
        return new Result(0, false, message.isEmpty() ? "clipboard unavailable" : message);
    }

    private void writeOsc52(byte[] bytes) throws IOException {
        String encoded = Base64.getEncoder().encodeToString(bytes);
        terminal.writer().write("\033]52;c;" + encoded + "\007");
        terminal.writer().flush();
    }

    private boolean runHelper(ClipboardSupport.Helper helper, byte[] bytes) {
        Process process;
        try {
            process = new ProcessBuilder(helper.command())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            return false;
        }
        try (OutputStream input = process.getOutputStream()) {
            input.write(bytes);
        } catch (IOException e) {
            process.destroyForcibly();
            return false;
        }
        try {
            if (!process.waitFor(1500, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return false;
        }
    }
}
