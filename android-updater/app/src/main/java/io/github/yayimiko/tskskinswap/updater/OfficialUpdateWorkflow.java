package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;
import android.content.SharedPreferences;

final class OfficialUpdateWorkflow {
    private static final String PREFS = "official-update-workflow";
    private static final String ACTIVE = "active";
    private static final String MANUAL_BACKUP = "manual-backup";
    private static final String WAITING_FOR_RESTORE = "waiting-for-restore";

    static final String GAME_DATA_PATH =
            "/storage/emulated/0/Android/data/jp.co.fanzagames.twinklestarknightsx_a";
    static final String BACKUP_PATH =
            "/storage/emulated/0/Download/TskSkinSwap-game-data-backup";

    private final SharedPreferences preferences;

    OfficialUpdateWorkflow(Context context) {
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean isActive() {
        return preferences.getBoolean(ACTIVE, false);
    }

    boolean usesManualBackup() {
        return preferences.getBoolean(MANUAL_BACKUP, false);
    }

    boolean isWaitingForRestore() {
        return preferences.getBoolean(WAITING_FOR_RESTORE, false);
    }

    void begin(boolean manualBackup) {
        preferences.edit()
                .putBoolean(ACTIVE, true)
                .putBoolean(MANUAL_BACKUP, manualBackup)
                .putBoolean(WAITING_FOR_RESTORE, false)
                .apply();
    }

    void markWaitingForRestore() {
        preferences.edit().putBoolean(WAITING_FOR_RESTORE, true).apply();
    }

    void complete() {
        preferences.edit().clear().apply();
    }
}
