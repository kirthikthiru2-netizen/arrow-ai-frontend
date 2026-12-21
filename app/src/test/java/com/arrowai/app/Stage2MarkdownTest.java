package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.util.MarkdownRenderer;

import org.junit.Test;

/**
 * Stage 2 unit tests covering code snippet detection and extraction helpers.
 */
public class Stage2MarkdownTest {

    @Test
    public void extractFirstCodeBlock_returnsLanguageAndCode() {
        String md = "Here is a snippet:\n\n```java\nint x = 42;\nSystem.out.println(x);\n```\nDone.";
        assertTrue(MarkdownRenderer.containsCodeBlock(md));
        MarkdownRenderer.CodeSnippet snippet = MarkdownRenderer.extractFirstCodeBlock(md);
        assertNotNull(snippet);
        assertEquals("java", snippet.language);
        assertEquals("int x = 42;\nSystem.out.println(x);", snippet.code);
    }

    @Test
    public void containsCodeBlock_returnsFalseWhenNoFence() {
        assertFalse(MarkdownRenderer.containsCodeBlock("Plain response without fences."));
    }
}
