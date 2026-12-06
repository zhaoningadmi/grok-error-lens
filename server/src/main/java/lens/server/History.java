package lens.server;

import lens.GrokClient.Message;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;

@Repository
class History {
    record Conversation(UUID id, String title) {}
    private final JdbcTemplate db;

    History(JdbcTemplate db) {
        this.db = db;
        db.execute("""
                CREATE TABLE IF NOT EXISTS conversation (
                  id UUID PRIMARY KEY, title VARCHAR(120) NOT NULL,
                  updated TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
                )
                """);
        db.execute("""
                CREATE TABLE IF NOT EXISTS message (
                  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                  conversation_id UUID NOT NULL REFERENCES conversation(id),
                  speaker VARCHAR(16) NOT NULL, content CLOB NOT NULL
                )
                """);
    }

    public List<Conversation> conversations() {
        return db.query("SELECT id, title FROM conversation ORDER BY updated DESC",
                (row, index) -> new Conversation(row.getObject(1, UUID.class), row.getString(2)));
    }

    public List<Message> messages(UUID id) {
        return db.query("SELECT speaker, content FROM message WHERE conversation_id = ? ORDER BY id",
                (row, index) -> new Message(row.getString(1), row.getString(2)), id);
    }

    @Transactional
    public void saveTurn(UUID id, boolean first, String prompt, String answer) {
        if (first) {
            String title = prompt.lines().filter(line -> !line.isBlank()).findFirst().orElse("排错对话").strip();
            title = title.substring(0, title.offsetByCodePoints(0, Math.min(60, title.codePointCount(0, title.length()))));
            db.update("INSERT INTO conversation (id, title) VALUES (?, ?)", id, title);
        } else {
            db.update("UPDATE conversation SET updated = CURRENT_TIMESTAMP WHERE id = ?", id);
        }
        String insert = "INSERT INTO message (conversation_id, speaker, content) VALUES (?, ?, ?)";
        db.update(insert, id, "user", prompt);
        db.update(insert, id, "assistant", answer);
    }
}

