package app.lifemanager;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.time.LocalDate;

final class LocalDatabase extends SQLiteOpenHelper {
    static final int BACKUP_VERSION = 1;
    static final String ACTIVITY = "ACTIVITY";
    static final String SAVINGS = "SAVINGS";
    static final String INCOME = "INCOME";
    static final String EXPENSE = "EXPENSE";
    static final String SKILL = "SKILL";
    static final String EDUCATION = "EDUCATION";
    static final String STUDY = "STUDY";
    static final String TIMETABLE = "TIMETABLE";
    static final String TASK = "TASK";
    static final String EVENT = "EVENT";
    static final String GOAL = "GOAL";
    private static final String DATABASE_NAME = "life-manager.db";
    private static final int DATABASE_VERSION = 1;
    private static final List<String> CATEGORIES = Arrays.asList(
            ACTIVITY, SAVINGS, INCOME, EXPENSE, SKILL, EDUCATION,
            STUDY, TIMETABLE, TASK, EVENT, GOAL);

    static final class Entry {
        final long id;
        final String category;
        final String kind;
        final String title;
        final String details;
        final String date;
        final long cents;
        final double quantity;
        final double progress;
        final boolean completed;
        final long reminderAt;
        final String remoteId;
        final String syncState;

        Entry(long id, String category, String kind, String title, String details, String date,
              long cents, double quantity, double progress, boolean completed, long reminderAt,
              String remoteId, String syncState) {
            this.id = id;
            this.category = category;
            this.kind = kind;
            this.title = title;
            this.details = details;
            this.date = date;
            this.cents = cents;
            this.quantity = quantity;
            this.progress = progress;
            this.completed = completed;
            this.reminderAt = reminderAt;
            this.remoteId = remoteId;
            this.syncState = syncState;
        }
    }

    LocalDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "category TEXT NOT NULL," +
                "kind TEXT NOT NULL DEFAULT ''," +
                "title TEXT NOT NULL," +
                "details TEXT NOT NULL DEFAULT ''," +
                "event_date TEXT NOT NULL," +
                "value_cents INTEGER NOT NULL DEFAULT 0," +
                "quantity REAL NOT NULL DEFAULT 0," +
                "progress REAL NOT NULL DEFAULT 0 CHECK(progress >= 0 AND progress <= 100)," +
                "completed INTEGER NOT NULL DEFAULT 0 CHECK(completed IN (0,1))," +
                "reminder_at INTEGER NOT NULL DEFAULT 0," +
                "remote_id TEXT," +
                "sync_state TEXT NOT NULL DEFAULT 'LOCAL')");
        db.execSQL("CREATE INDEX entries_category_date ON entries(category, event_date DESC)");
        db.execSQL("CREATE INDEX entries_reminders ON entries(reminder_at) WHERE reminder_at > 0");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Unsupported database upgrade from " + oldVersion + " to " + newVersion);
    }

    long insert(String category, String kind, String title, String details, String date,
                long cents, double quantity, double progress, boolean completed, long reminderAt) {
        requireCategory(category);
        ContentValues values = values(category, kind, title, details, date, cents, quantity,
                progress, completed, reminderAt);
        return getWritableDatabase().insertOrThrow("entries", null, values);
    }

    void update(long id, String category, String kind, String title, String details, String date,
                long cents, double quantity, double progress, boolean completed, long reminderAt) {
        requireCategory(category);
        ContentValues values = values(category, kind, title, details, date, cents, quantity,
                progress, completed, reminderAt);
        if (getWritableDatabase().update("entries", values, "id=?", new String[]{Long.toString(id)}) != 1) {
            throw new IllegalArgumentException("The selected record no longer exists.");
        }
    }

    void delete(long id) {
        Entry entry = get(id);
        if (entry != null && entry.remoteId != null) {
            ContentValues values = new ContentValues();
            values.put("sync_state", "DELETE_PENDING");
            getWritableDatabase().update("entries", values, "id=?", new String[]{Long.toString(id)});
            return;
        }
        getWritableDatabase().delete("entries", "id=?", new String[]{Long.toString(id)});
    }

    void markSynced(long id, String remoteId) {
        ContentValues values = new ContentValues();
        values.put("remote_id", remoteId);
        values.put("sync_state", "SYNCED");
        getWritableDatabase().update("entries", values, "id=?", new String[]{Long.toString(id)});
    }

    void finishRemoteDelete(long id) {
        getWritableDatabase().delete("entries", "id=? AND sync_state='DELETE_PENDING'",
                new String[]{Long.toString(id)});
    }

    List<Entry> pendingSavingsSync() {
        return query("category=? AND sync_state IN ('LOCAL','PENDING','ERROR')",
                new String[]{SAVINGS}, "id ASC");
    }

    List<Entry> pendingSavingsDeletes() {
        return query("category=? AND sync_state='DELETE_PENDING' AND remote_id IS NOT NULL",
                new String[]{SAVINGS}, "id ASC");
    }

    void markSyncError(long id) {
        ContentValues values = new ContentValues();
        values.put("sync_state", "ERROR");
        getWritableDatabase().update("entries", values, "id=?", new String[]{Long.toString(id)});
    }

    void setCompleted(long id, boolean completed) {
        ContentValues values = new ContentValues();
        values.put("completed", completed ? 1 : 0);
        values.put("sync_state", "PENDING");
        if (getWritableDatabase().update("entries", values, "id=?", new String[]{Long.toString(id)}) != 1) {
            throw new IllegalArgumentException("The selected record no longer exists.");
        }
    }

    Entry get(long id) {
        try (Cursor cursor = getReadableDatabase().query("entries", null, "id=?",
                new String[]{Long.toString(id)}, null, null, null)) {
            return cursor.moveToFirst() ? read(cursor) : null;
        }
    }

    List<Entry> list(String category) {
        requireCategory(category);
        return query("category=? AND sync_state!='DELETE_PENDING'",
                new String[]{category}, "event_date DESC, id DESC");
    }

    List<Entry> recent(int limit) {
        return query("sync_state!='DELETE_PENDING'", null, "event_date DESC, id DESC", limit);
    }

    List<Entry> due(String date) {
        return query("event_date<=? AND completed=0 AND sync_state!='DELETE_PENDING'",
                new String[]{date}, "event_date ASC, id ASC");
    }

    List<Entry> remindersAfter(long afterMillis) {
        return query("reminder_at>=? AND sync_state!='DELETE_PENDING'",
                new String[]{Long.toString(afterMillis)}, "reminder_at ASC");
    }

    long count(String category) {
        requireCategory(category);
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM entries WHERE category=? AND sync_state!='DELETE_PENDING'", new String[]{category})) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    long countCompleted(String category) {
        requireCategory(category);
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM entries WHERE category=? AND completed=1 AND sync_state!='DELETE_PENDING'",
                new String[]{category})) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    long totalCents(String category, String kind, boolean completedOnly) {
        requireCategory(category);
        StringBuilder sql = new StringBuilder("SELECT COALESCE(SUM(value_cents),0) FROM entries WHERE category=? AND sync_state!='DELETE_PENDING'");
        ArrayList<String> args = new ArrayList<>();
        args.add(category);
        if (kind != null && !kind.isEmpty()) {
            sql.append(" AND kind=?");
            args.add(kind);
        }
        if (completedOnly) {
            sql.append(" AND completed=1");
        }
        try (Cursor cursor = getReadableDatabase().rawQuery(sql.toString(), args.toArray(new String[0]))) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    long completedCountForDate(String category, String date) {
        requireCategory(category);
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM entries WHERE category=? AND event_date=? AND completed=1 AND sync_state!='DELETE_PENDING'",
                new String[]{category, date})) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    JSONObject exportJson(JSONObject settings) throws JSONException {
        JSONObject backup = new JSONObject();
        backup.put("format", "life-manager-backup");
        backup.put("version", BACKUP_VERSION);
        backup.put("settings", settings == null ? new JSONObject() : settings);
        JSONArray records = new JSONArray();
        for (Entry entry : recent(Integer.MAX_VALUE)) {
            JSONObject item = new JSONObject();
            item.put("category", entry.category);
            item.put("kind", entry.kind);
            item.put("title", entry.title);
            item.put("details", entry.details);
            item.put("date", entry.date);
            item.put("cents", entry.cents);
            item.put("quantity", entry.quantity);
            item.put("progress", entry.progress);
            item.put("completed", entry.completed);
            item.put("reminderAt", entry.reminderAt);
            item.put("remoteId", entry.remoteId == null ? JSONObject.NULL : entry.remoteId);
            item.put("syncState", entry.syncState);
            records.put(item);
        }
        backup.put("records", records);
        return backup;
    }

    JSONObject restoreJson(JSONObject backup) throws JSONException {
        if (!"life-manager-backup".equals(backup.optString("format"))
                || backup.optInt("version", -1) != BACKUP_VERSION) {
            throw new JSONException("This file is not a supported Life Manager backup.");
        }
        JSONArray records = backup.optJSONArray("records");
        if (records == null) {
            throw new JSONException("The backup does not contain records.");
        }
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("entries", null, null);
            for (int index = 0; index < records.length(); index++) {
                JSONObject item = records.optJSONObject(index);
                if (item == null) {
                    throw new JSONException("A backup record is invalid.");
                }
                String category = item.optString("category");
                requireCategory(category);
                String title = item.optString("title").trim();
                String date = item.optString("date");
                try {
                    LocalDate.parse(date);
                } catch (Exception e) {
                    throw new JSONException("A backup record has an invalid date.");
                }
                if (title.isEmpty()) {
                    throw new JSONException("A backup record is missing its title or date.");
                }
                ContentValues values = values(category, item.optString("kind"), title,
                        item.optString("details"), date, item.optLong("cents"),
                        item.optDouble("quantity"), item.optDouble("progress"), item.optBoolean("completed"),
                        item.optLong("reminderAt"));
                Object remoteId = item.opt("remoteId");
                if (remoteId != null && remoteId != JSONObject.NULL) {
                    values.put("remote_id", remoteId.toString());
                }
                values.put("sync_state", item.optString("syncState", "LOCAL"));
                db.insertOrThrow("entries", null, values);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        JSONObject settings = backup.optJSONObject("settings");
        return settings == null ? new JSONObject() : settings;
    }

    private List<Entry> query(String where, String[] args, String order) {
        return query(where, args, order, 0);
    }

    private List<Entry> query(String where, String[] args, String order, int limit) {
        ArrayList<Entry> entries = new ArrayList<>();
        String limitArg = limit > 0 && limit < Integer.MAX_VALUE ? Integer.toString(limit) : null;
        try (Cursor cursor = getReadableDatabase().query("entries", null, where, args, null, null, order, limitArg)) {
            while (cursor.moveToNext()) {
                entries.add(read(cursor));
            }
        }
        return entries;
    }

    private Entry read(Cursor cursor) {
        return new Entry(
                cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("category")),
                cursor.getString(cursor.getColumnIndexOrThrow("kind")),
                cursor.getString(cursor.getColumnIndexOrThrow("title")),
                cursor.getString(cursor.getColumnIndexOrThrow("details")),
                cursor.getString(cursor.getColumnIndexOrThrow("event_date")),
                cursor.getLong(cursor.getColumnIndexOrThrow("value_cents")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("quantity")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("progress")),
                cursor.getInt(cursor.getColumnIndexOrThrow("completed")) == 1,
                cursor.getLong(cursor.getColumnIndexOrThrow("reminder_at")),
                cursor.getString(cursor.getColumnIndexOrThrow("remote_id")),
                cursor.getString(cursor.getColumnIndexOrThrow("sync_state")));
    }

    private ContentValues values(String category, String kind, String title, String details, String date,
                                 long cents, double quantity, double progress, boolean completed, long reminderAt) {
        ContentValues values = new ContentValues();
        values.put("category", category);
        values.put("kind", kind == null ? "" : kind);
        values.put("title", title);
        values.put("details", details == null ? "" : details);
        values.put("event_date", date);
        values.put("value_cents", cents);
        values.put("quantity", quantity);
        values.put("progress", progress);
        values.put("completed", completed ? 1 : 0);
        values.put("reminder_at", reminderAt);
        values.put("sync_state", "LOCAL");
        return values;
    }

    private void requireCategory(String category) {
        if (!CATEGORIES.contains(category)) {
            throw new IllegalArgumentException("Unsupported record category.");
        }
    }
}
