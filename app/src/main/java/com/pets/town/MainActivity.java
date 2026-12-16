package com.pets.town;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private Button overlay, usage;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(32), dp(20), dp(24));

        box.addView(text("أصحابي الصغيرين", 28));
        box.addView(text("بيمشوا على شاشتك، بيرقصوا مع الأغاني، وبيناموا بالليل", 15));
        box.addView(new Preview(this), new LinearLayout.LayoutParams(-1, dp(130)));

        overlay = button(box, 0xffffffff, v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        usage = button(box, 0xffffffff, v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));

        box.addView(text("الحجم", 16));
        LinearLayout sizes = new LinearLayout(this);
        String[] names = {"صغير", "وسط", "كبير"};
        int[] values = {38, 48, 60};
        for (int i = 0; i < 3; i++) {
            int size = values[i];
            Button b = button(sizes, 0xffffffff, v -> {
                getSharedPreferences("pets", MODE_PRIVATE).edit().putInt("size", size).apply();
                if (PetService.running) {
                    stopService(new Intent(this, PetService.class));
                    v.postDelayed(this::start, 300);
                }
            });
            b.setText(names[i]);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        }
        box.addView(sizes);

        button(box, 0xffffd166, v -> start()).setText("طلّع أصحابي");
        button(box, 0xffffffff, v -> stopService(new Intent(this, PetService.class))).setText("خبّيهم");
        box.addView(text("المسهم: يكلموك\nلمستين: قلب ونطة\nاسحب وارمي: يطيروا ويدوخوا", 15));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff2b6f86, 0xff1e2a4a}));
        scroll.addView(box);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        overlay.setText((Settings.canDrawOverlays(this) ? "✔ " : "① فعّل: ") + "الظهور فوق التطبيقات");
        usage.setText((canSeeApps() ? "✔ " : "② فعّل: ") + "الاختفاء وقت فتح التطبيقات");
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xffffffff);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private Button button(LinearLayout parent, int color, View.OnClickListener click) {
        Button b = new Button(this);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(16));
        shape.setStroke(dp(3), 0x00000000);
        b.setBackground(shape);
        b.setTextColor(Art.LINE);
        b.setTextSize(16);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(4), dp(6), dp(4), dp(6));
        parent.addView(b, p);
        return b;
    }

    private boolean canSeeApps() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void start() {
        if (!Settings.canDrawOverlays(this)) {
            overlay.performClick();
        } else if (!canSeeApps()) {
            usage.performClick();
        } else {
            startForegroundService(new Intent(this, PetService.class));
            moveTaskToBack(true);
        }
    }

    /** The four characters dancing at the top of the screen. */
    static class Preview extends View {
        private final Art art = new Art();
        private final Art.Pose pose = new Art.Pose();

        Preview(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas c) {
            float scale = Math.min(getWidth() / 420f, getHeight() / 115f);
            for (int i = 0; i < 4; i++) {
                c.save();
                c.translate(getWidth() / 2f + (i - 2) * 105 * scale, getHeight() - 112 * scale);
                c.scale(scale, scale);
                pose.tick++;
                pose.dancing = i < 2;
                pose.walking = i >= 2;
                art.draw(c, i, pose);
                c.restore();
            }
            pose.tick -= 3;
            postInvalidateDelayed(33);
        }
    }
}
