package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.data.repository.ChatRepository;

import org.junit.Test;

/**
 * Stage 4 unit tests covering repository helpers.
 */
public class Stage4DatabaseLogicTest {

    @Test
    public void deriveTitle_normalizesWhitespaceAndTruncatesLongPrompts() {
        assertEquals("New Conversation", ChatRepository.deriveTitle("   \n  "));
        assertEquals("Hello world", ChatRepository.deriveTitle("  Hello\n  world "));
        String longPrompt = "This is a very long technical prompt about Android Room SQLite database persistence and migrations";
        String title = ChatRepository.deriveTitle(longPrompt);
        assertTrue(title.endsWith("…"));
        assertTrue(title.length() <= 45);
    }
}
