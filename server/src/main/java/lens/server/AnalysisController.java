package lens.server;

import lens.GrokClient;
import lens.GrokClient.Message;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api")
class AnalysisController {
    private final History history;
    private final GrokClient grok;
    private final ObjectMapper json;
    private final Set<UUID> active = ConcurrentHashMap.newKeySet();

    record Request(UUID conversationId, String text) {}

    AnalysisController(History history, ObjectMapper json, GrokClient grok) {
        this.history = history;
        this.json = json;
        this.grok = grok;
    }

    @GetMapping("/conversations")
    List<History.Conversation> conversations() {
        return history.conversations();
    }

    @GetMapping("/conversations/{id}")
    List<Message> messages(@PathVariable UUID id) {
        return history.messages(id);
    }

    @PostMapping(value = "/analysis", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    StreamingResponseBody analyze(@RequestBody Request request) {
        if (request.text() == null || request.text().isBlank() || request.text().length() > 16000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入 1 至 16000 字符。");
        }
        UUID id = request.conversationId() == null ? UUID.randomUUID() : request.conversationId();
        return output -> {
            if (!active.add(id)) {
                send(output, "problem", "请等待当前回复完成。");
                return;
            }
            try {
                var previous = history.messages(id);
                if (request.conversationId() != null && previous.isEmpty()) {
                    send(output, "problem", "找不到该会话。");
                    return;
                }
                var input = new ArrayList<>(previous.subList(Math.max(0, previous.size() - 8), previous.size()));
                input.add(new Message("user", request.text()));
                StringBuilder answer = new StringBuilder();
                grok.stream(input, delta -> {
                    try {
                        send(output, "delta", delta);
                        answer.append(delta);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                if (answer.isEmpty()) throw new IOException("Grok 未返回可显示的文本。");
                history.saveTurn(id, previous.isEmpty(), request.text(), answer.toString());
                send(output, "done", id.toString());
            } catch (UncheckedIOException e) {
                throw e.getCause();
            } catch (IOException e) {
                send(output, "problem", e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                send(output, "problem", "请求已中断。");
            } catch (RuntimeException e) {
                send(output, "problem", "处理或保存会话失败。");
            } finally {
                active.remove(id);
            }
        };
    }

    private void send(OutputStream output, String event, String value) throws IOException {
        String frame = "event: " + event + "\ndata: " + json.writeValueAsString(value) + "\n\n";
        output.write(frame.getBytes(StandardCharsets.UTF_8));
        output.flush();
    }
}


