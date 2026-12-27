package app.lifemanager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

public final class ReminderRescheduler extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        LocalDatabase database = new LocalDatabase(context);
        try {
            List<LocalDatabase.Entry> entries = database.remindersAfter(System.currentTimeMillis());
            for (LocalDatabase.Entry entry : entries) {
                MainActivity.scheduleReminder(context, entry);
            }
        } finally {
            database.close();
        }
    }
}
