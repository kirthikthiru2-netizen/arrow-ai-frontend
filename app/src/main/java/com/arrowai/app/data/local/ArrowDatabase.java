package com.arrowai.app.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.arrowai.app.util.AppExecutors;

/**
 * Singleton Room SQLite database for ARROW AI conversation history, attachments, snippets, and bookmarks.
 */
@Database(
        entities = {
                ConversationEntity.class,
                MessageEntity.class,
                LibraryItemEntity.class,
                LibraryFolderEntity.class
        },
        version = 2,
        exportSchema = false
)
public abstract class ArrowDatabase extends RoomDatabase {

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE messages ADD COLUMN attachmentPath TEXT");
        }
    };

    private static volatile ArrowDatabase instance;

    public abstract ConversationDao conversationDao();

    public abstract MessageDao messageDao();

    public abstract LibraryDao libraryDao();

    public static ArrowDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (ArrowDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    ArrowDatabase.class,
                                    "arrow_ai.db"
                            )
                            .addMigrations(MIGRATION_1_2)
                            .addCallback(new Callback() {
                                @Override
                                public void onCreate(@NonNull SupportSQLiteDatabase db) {
                                    super.onCreate(db);
                                    AppExecutors.getInstance().diskIo().execute(() -> seedDefaultFolders(getInstance(context)));
                                }
                            })
                            .build();
                }
            }
        }
        return instance;
    }

    public static void seedDefaultFolders(ArrowDatabase database) {
        long now = System.currentTimeMillis();
        LibraryDao dao = database.libraryDao();
        dao.insertFolder(new LibraryFolderEntity("General", now));
        dao.insertFolder(new LibraryFolderEntity("Work", now + 1));
        dao.insertFolder(new LibraryFolderEntity("Code", now + 2));
    }
}
