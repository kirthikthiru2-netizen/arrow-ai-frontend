package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.arrowai.app.voice.VoiceOutputManager;

import org.junit.Test;

/**
 * Stage 8 unit tests verifying Markdown stripping for clean spoken TTS output.
 */
public class Stage8VoiceSanitizerTest {

    @Test
    public void sanitizeForSpeech_removesMarkdownAndCodeBlocks() {
        String md = "## Summary\n**ARROW AI** works [great](https://example.com)!\n```java\nint a = 1;\n```\nUse `auto` mode.";
        String spoken = VoiceOutputManager.sanitizeForSpeech(md);
        assertFalse(spoken.contains("```"));
        assertFalse(spoken.contains("**"));
        assertFalse(spoken.contains("##"));
        assertEquals("Summary ARROW AI works great! code snippet omitted. Use auto mode.", spoken);
    }
}
