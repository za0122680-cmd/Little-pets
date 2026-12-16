package com.pets.town;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(60, 60, 60, 60);
        Button start = new Button(this);
        start.setText("طلّع أصحابي");
        start.setOnClickListener(v -> start());
        Button stop = new Button(this);
        stop.setText("خبّيهم");
        stop.setOnClickListener(v -> stopService(new Intent(this, PetService.class)));
        box.addView(start);
        box.addView(stop);
        setContentView(box);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    private boolean canSeeApps() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void start() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل الظهور فوق التطبيقات وارجع اضغط تاني", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (!canSeeApps()) {
            Toast.makeText(this, "فعّل الوصول لبيانات الاستخدام لـ \"أصحابي الصغيرين\" وارجع اضغط تاني",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            return;
        }
        startForegroundService(new Intent(this, PetService.class));
        moveTaskToBack(true);
    }
}
