package lens.server;

import lens.GrokClient;
import lens.GrokClient.Message;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.net.URI;
import java.net.http.*;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:webflow;DB_CLOSE_DELAY=-1")
class WebFlowTest {
    @MockitoBean
    private GrokClient grok;
    @Value("${local.server.port}")
    private int port;

    @Test void streamsRepliesAndReloadsHistoryForFollowUp() throws Exception {
        doAnswer(invocation -> {
            List<Message> input = invocation.getArgument(0);
            Consumer<String> output = invocation.getArgument(1);
            if (input.size() == 1) {
                output.accept("检查引用");
                output.accept("是否为空");
            } else {
                assertEquals(List.of(new Message("user", "NullPointerException"),
                        new Message("assistant", "检查引用是否为空"),
                        new Message("user", "怎么验证？")), input);
                output.accept("增加空值用例");
            }
            return null;
        }).when(grok).stream(anyList(), any());

        String initial = post("{\"text\":\"NullPointerException\"}");
        assertTrue(initial.contains("event: delta\ndata: \"检查引用\""));
        assertTrue(initial.contains("event: delta\ndata: \"是否为空\""));
        var done = Pattern.compile("event: done\\ndata: \"([a-f0-9-]+)\"").matcher(initial);
        assertTrue(done.find());
        UUID id = UUID.fromString(done.group(1));
        assertTrue(get("/api/conversations").contains(id.toString()));
        String followUp = post("{\"conversationId\":\"" + id + "\",\"text\":\"怎么验证？\"}");
        assertTrue(followUp.contains("增加空值用例"));
        String history = get("/api/conversations/" + id);
        assertTrue(history.contains("检查引用是否为空"));
        assertTrue(history.contains("增加空值用例"));
    }

    private String post(String data) throws Exception {
        return read(HttpRequest.newBuilder(uri("/api/analysis"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(data)).build());
    }

    private String get(String path) throws Exception {
        return read(HttpRequest.newBuilder(uri(path)).GET().build());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private String read(HttpRequest request) throws Exception {
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.body();
    }
}

