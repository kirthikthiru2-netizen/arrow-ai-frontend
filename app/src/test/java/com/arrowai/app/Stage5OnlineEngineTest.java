package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.ai.OnlineGroqEngine;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.dto.ChatMessageDto;
import com.arrowai.app.ui.chat.ChatMessage;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Stage 5 unit tests covering Groq message payload construction, URL normalization, and vision detection.
 */
public class Stage5OnlineEngineTest {

    @Test
    public void normalizeBaseUrl_appendsTrailingSlash() {
        assertEquals("http://10.0.2.2:3000/", GroqStreamClient.normalizeBaseUrl("http://10.0.2.2:3000"));
        assertEquals("https://api.example.com/", GroqStreamClient.normalizeBaseUrl("https://api.example.com/"));
    }

    @Test
    public void buildMessageList_includesSystemHistoryAndAttachment() {
        ChatMessage prior = new ChatMessage(
                1L, 1L, ChatMessage.ROLE_USER, "Previous question", "", "", null, null, 100L, false, false);
        List<ChatMessageDto> payload = OnlineGroqEngine.buildMessageList(
                Collections.singletonList(prior),
                "Summarize this file",
                "notes.txt",
                "Hello world"
        );
        assertEquals(3, payload.size());
        assertEquals("system", payload.get(0).role);
        assertEquals("user", payload.get(1).role);
        assertTrue(String.valueOf(payload.get(2).content).contains("[Attached notes.txt]:\nHello world"));
    }

    @Test
    public void isLikelyVisionModel_identifiesMultimodalModels() {
        assertTrue(OnlineGroqEngine.isLikelyVisionModel("qwen/qwen3.8-27b"));
        assertFalse(OnlineGroqEngine.isLikelyVisionModel("openai/gpt-oss-20b"));
    }
}
