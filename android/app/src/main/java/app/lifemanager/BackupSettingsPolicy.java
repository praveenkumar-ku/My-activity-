package app.lifemanager;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

final class BackupSettingsPolicy {
    private BackupSettingsPolicy() {}

    static Map<String, Object> exportSettings(String profileName, String profileEmail,
                                              String currency, boolean darkMode) {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("profileName", profileName);
        settings.put("profileEmail", profileEmail);
        settings.put("currency", currency);
        settings.put("darkMode", darkMode);
        return Collections.unmodifiableMap(settings);
    }

    static Map<String, Object> restoreSettings(Map<String, ?> backupSettings) {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("profileName", stringValue(backupSettings, "profileName", ""));
        settings.put("profileEmail", stringValue(backupSettings, "profileEmail", ""));
        settings.put("currency", stringValue(backupSettings, "currency", "USD"));
        settings.put("darkMode", Boolean.TRUE.equals(backupSettings.get("darkMode")));
        return Collections.unmodifiableMap(settings);
    }

    private static String stringValue(Map<String, ?> values, String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : fallback;
    }
}
