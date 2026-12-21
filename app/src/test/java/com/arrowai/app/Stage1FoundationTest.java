package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.data.local.PreferencesManager;

import org.junit.Test;

/**
 * Stage 1 baseline unit tests verifying core project constants and configuration invariants.
 */
public class Stage1FoundationTest {

    @Test
    public void defaultModelAndRoutes_areValid() {
        assertEquals("auto", PreferencesManager.MODE_AUTO);
        assertEquals("gemma-4-E4B-it.litertlm", PreferencesManager.OFFLINE_MODEL_FILENAME);
        assertTrue(PreferencesManager.DEFAULT_BACKEND_URL.startsWith("http://"));
    }
}
