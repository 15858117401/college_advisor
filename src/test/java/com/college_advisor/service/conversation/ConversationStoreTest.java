package com.college_advisor.service.conversation;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ConversationStoreTest {

    private static final String TEST_USER_ID = "00000000-0000-0000-0000-000000000001";

    private static HikariDataSource dataSource;
    private static SupabaseConversationStore store;
    private static JdbcTemplate jdbc;
    private static final List<String> createdConvIds = new ArrayList<>();

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = ConversationStoreTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(props.getProperty("spring.datasource.url"));
        hikari.setUsername(props.getProperty("spring.datasource.username").strip());
        hikari.setPassword(props.getProperty("spring.datasource.password").strip());
        dataSource = new HikariDataSource(hikari);
        jdbc = new JdbcTemplate(dataSource);
        store = new SupabaseConversationStore(jdbc);
        jdbc.update("INSERT INTO users (id) VALUES (?::uuid) ON CONFLICT DO NOTHING", TEST_USER_ID);
    }

    @AfterAll
    static void tearDown() {
        if (jdbc != null && !createdConvIds.isEmpty()) {
            for (String id : createdConvIds) {
                jdbc.update("DELETE FROM messages WHERE conversation_id = ?::uuid", id);
                jdbc.update("DELETE FROM conversations WHERE id = ?::uuid", id);
            }
        }
        if (dataSource != null) dataSource.close();
    }

    @Test
    void createConversationReturnsUuid() {
        String convId = store.createConversation(TEST_USER_ID);
        createdConvIds.add(convId);
        assertNotNull(convId);
        assertFalse(convId.isBlank());
        assertTrue(convId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }

    @Test
    void loadHistoryReturnsEmptyForNewConversation() {
        String convId = store.createConversation(TEST_USER_ID);
        createdConvIds.add(convId);
        assertTrue(store.loadHistory(convId).isEmpty());
    }

    @Test
    void appendAndLoadMessagesInOrder() {
        String convId = store.createConversation(TEST_USER_ID);
        createdConvIds.add(convId);

        store.appendMessage(convId, "user",      "Help me");
        store.appendMessage(convId, "assistant", "What would you like?");
        store.appendMessage(convId, "user",      "Course recommendations");

        List<ConversationMessage> history = store.loadHistory(convId);

        assertEquals(3, history.size());
        assertEquals("user",                   history.get(0).role());
        assertEquals("Help me",                history.get(0).content());
        assertEquals(0,                         history.get(0).turnIndex());
        assertEquals("assistant",              history.get(1).role());
        assertEquals(1,                         history.get(1).turnIndex());
        assertEquals("user",                   history.get(2).role());
        assertEquals("Course recommendations", history.get(2).content());
        assertEquals(2,                         history.get(2).turnIndex());
    }
}
