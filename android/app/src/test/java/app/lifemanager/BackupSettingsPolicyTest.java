package app.lifemanager;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class BackupSettingsPolicyTest {
    public static void main(String[] args) {
        exportsOnlyNonSensitivePreferences();
        ignoresMaliciousEndpointAndTokenFields();
        ignoresLegacyServerField();
        System.out.println("BackupSettingsPolicyTest: 3 tests passed");
    }

    private static void exportsOnlyNonSensitivePreferences() {
        Map<String, Object> exported =
                BackupSettingsPolicy.exportSettings("Alex", "alex@example.test", "USD", true);
        equal("Alex", exported.get("profileName"));
        equal("alex@example.test", exported.get("profileEmail"));
        equal("USD", exported.get("currency"));
        equal(Boolean.TRUE, exported.get("darkMode"));
        keys(exported, "profileName", "profileEmail", "currency", "darkMode");
    }

    private static void ignoresMaliciousEndpointAndTokenFields() {
        Map<String, Object> backup = new HashMap<>();
        backup.put("profileName", "Restored");
        backup.put("server", "https://attacker.example");
        backup.put("backendUrl", "https://attacker.example");
        backup.put("accessToken", "stolen-token");
        backup.put("apiKey", "backup-api-key");

        Map<String, Object> restored = BackupSettingsPolicy.restoreSettings(backup);
        equal("Restored", restored.get("profileName"));
        keys(restored, "profileName", "profileEmail", "currency", "darkMode");
    }

    private static void ignoresLegacyServerField() {
        Map<String, Object> legacyBackup = new HashMap<>();
        legacyBackup.put("profileName", "Legacy profile");
        legacyBackup.put("server", "http://old.example");

        Map<String, Object> restored = BackupSettingsPolicy.restoreSettings(legacyBackup);
        equal("Legacy profile", restored.get("profileName"));
        equal("USD", restored.get("currency"));
        keys(restored, "profileName", "profileEmail", "currency", "darkMode");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void keys(Map<String, Object> values, String... expected) {
        Set<String> expectedKeys = new HashSet<>(Arrays.asList(expected));
        if (!values.keySet().equals(expectedKeys)) {
            throw new AssertionError("Unexpected backup settings: " + values.keySet());
        }
    }
}
