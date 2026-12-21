package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.arrowai.app.ai.DeviceCompatibilityChecker;
import com.arrowai.app.data.local.ArrowDatabase;
import com.arrowai.app.data.local.ConversationEntity;
import com.arrowai.app.data.local.MessageEntity;
import com.arrowai.app.ui.main.MainActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Stage 9 instrumentation tests validating UI navigation, Room database persistence, and device diagnostics.
 */
@RunWith(AndroidJUnit4.class)
public class ArrowAiInstrumentedTest {

    @Test
    public void roomDatabase_persistsConversationAndMessages() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ArrowDatabase db = ArrowDatabase.getInstance(ctx);
        db.conversationDao().deleteAll();

        long now = System.currentTimeMillis();
        long convId = db.conversationDao().insert(new ConversationEntity("Test Thread", "openai/gpt-oss-20b", now, now));
        db.messageDao().insert(new MessageEntity(
                convId, "user", "Hello Arrow", "", "", "photo.jpg", "[Image]", "/data/local/tmp/photo.jpg", now, false));
        db.messageDao().insert(new MessageEntity(
                convId, "assistant", "Hi there!", "openai/gpt-oss-20b", "Online", null, null, null, now + 1, false));

        List<MessageEntity> msgs = db.messageDao().getMessagesForConversationSync(convId);
        assertEquals(2, msgs.size());
        assertEquals("Hello Arrow", msgs.get(0).content);
        assertEquals("/data/local/tmp/photo.jpg", msgs.get(0).attachmentPath);
        assertEquals("Hi there!", msgs.get(1).content);
        db.conversationDao().deleteAll();
    }

    @Test
    public void deviceCompatibilityChecker_reportsWithoutCrashing() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(ctx);
        assertNotNull(report);
        assertNotNull(report.message);
    }

    @Test
    public void mainActivity_launchesDashboardAndNavigatesToLibraryAndSettings() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicBoolean verifiedDashboard = new AtomicBoolean(false);
            scenario.onActivity(activity -> {
                TextView greeting = activity.findViewById(R.id.tvGreeting);
                assertNotNull(greeting);
                assertEquals(activity.getString(R.string.dashboard_greeting), greeting.getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.etMessageInput).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnMic).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnAttach).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnSendStop).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnModelSelector).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.pillConnectionStatus).getVisibility());
                verifiedDashboard.set(true);

                // Open Drawer
                activity.findViewById(R.id.btnDrawerMenu).performClick();
            });
            assertTrue(verifiedDashboard.get());

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(400);

            scenario.onActivity(activity -> {
                DrawerLayout drawer = activity.findViewById(R.id.drawerLayout);
                assertTrue(drawer.isDrawerOpen(GravityCompat.START) || drawer.isDrawerVisible(GravityCompat.START));
                activity.findViewById(R.id.navItemLibrary).performClick();
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(300);

            scenario.onActivity(activity -> {
                EditText librarySearch = activity.findViewById(R.id.etLibrarySearch);
                assertNotNull(librarySearch);
                assertEquals(View.VISIBLE, librarySearch.getVisibility());

                // Navigate via Drawer to Settings
                activity.findViewById(R.id.btnDrawerMenu).performClick();
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(400);

            scenario.onActivity(activity -> activity.findViewById(R.id.navItemSettings).performClick());

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(300);

            scenario.onActivity(activity -> {
                EditText backendUrl = activity.findViewById(R.id.etBackendUrl);
                assertNotNull(backendUrl);
                assertEquals(View.VISIBLE, backendUrl.getVisibility());

                // Navigate back to New Chat and submit prompt to test chat stream & graceful offline fallback
                activity.findViewById(R.id.btnQuickNewChat).performClick();
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(300);

            scenario.onActivity(activity -> {
                EditText input = activity.findViewById(R.id.etMessageInput);
                input.setText("Hello Arrow AI");
                activity.findViewById(R.id.btnSendStop).performClick();
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Thread.sleep(1500);

            scenario.onActivity(activity -> {
                RecyclerView rvMessages = activity.findViewById(R.id.rvMessages);
                assertNotNull(rvMessages);
                assertEquals(View.VISIBLE, rvMessages.getVisibility());
                assertTrue(rvMessages.getAdapter() != null && rvMessages.getAdapter().getItemCount() >= 2);
            });
        }
    }
}
