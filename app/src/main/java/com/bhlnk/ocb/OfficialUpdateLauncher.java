package com.bhlnk.ocb;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

/** Opens the system-owned update UI without requesting elevated privileges. */
final class OfficialUpdateLauncher {
    private OfficialUpdateLauncher() {}

    static boolean open(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_SYSTEM_UPDATE_SETTINGS));
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity,
                    "System updater unavailable. Open Settings and check for Local Update.",
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
