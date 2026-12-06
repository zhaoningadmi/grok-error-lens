package lens;

import java.io.StringReader;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GrokClientTest {
    @Test void readsTextAndIgnoresOtherEvents() throws IOException {
        String fixture = "data: {\"type\":\"response.created\"}\n\n"
                + "data: {\"type\":\"response.output_text.delta\",\"delta\":\"修复\"}\n\n"
                + "data: {\"type\":\"response.completed\"}\n\n";
        StringBuilder output = new StringBuilder();
        GrokClient.readEvents(new StringReader(fixture), output::append);
        assertEquals("修复", output.toString());
    }

    @Test void rejectsAnInterruptedStream() {
        assertThrows(IOException.class, () -> GrokClient.readEvents(new StringReader(""), text -> {}));
    }

    @Test void rejectsAnUpstreamErrorEvent() {
        String fixture = "data: {\"type\":\"response.failed\"}\n\n";
        assertThrows(IOException.class,
                () -> GrokClient.readEvents(new StringReader(fixture), text -> {}));
    }
}

