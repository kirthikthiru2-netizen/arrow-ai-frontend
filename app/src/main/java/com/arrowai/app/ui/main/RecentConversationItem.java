package com.arrowai.app.ui.main;

/**
 * Drawer item representing a saved or recent conversation thread.
 */
public class RecentConversationItem {

    private final long id;
    private final String title;
    private final String modelBadge;
    private final long updatedAt;

    public RecentConversationItem(long id, String title, String modelBadge, long updatedAt) {
        this.id = id;
        this.title = title;
        this.modelBadge = modelBadge;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getModelBadge() {
        return modelBadge;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
