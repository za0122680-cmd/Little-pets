package com.pets.town;

import android.app.Activity;
import java.io.IOException;
import java.io.FileOutputStream;
import android.widget.Toast;
import android.widget.SeekBar;
import android.view.MotionEvent;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.ImageDecoder;
import android.graphics.BitmapShader;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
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

        button(box, 0xffff9fb2, v -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 7)).setText("📷 اعمل نسخة مني");
        button(box, 0xffffffff, v -> {
            deleteFile("me.png");
            restart();
        }).setText("امسح نسختي");

        box.addView(text("الحجم", 16));
        LinearLayout sizes = new LinearLayout(this);
        String[] names = {"صغير", "وسط", "كبير"};
        int[] values = {38, 48, 60};
        for (int i = 0; i < 3; i++) {
            int size = values[i];
            Button b = button(sizes, 0xffffffff, v -> {
                getSharedPreferences("pets", MODE_PRIVATE).edit().putInt("size", size).apply();
                restart();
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
        // Android asks for the audio permission before an app may follow the beat of playing music.
        requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}
                : new String[]{"android.permission.RECORD_AUDIO"}, 1);
    }

    private void restart() {
        if (PetService.running) {
            stopService(new Intent(this, PetService.class));
            getWindow().getDecorView().postDelayed(this::start, 300);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 7 || result != RESULT_OK || data == null) return;
        try {
            cropFace(load(data.getData()));
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "الصورة ما فتحتش، جرّب صورة تانية", Toast.LENGTH_LONG).show();
        }
    }

    private Bitmap load(Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int big = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                        decoder.setTargetSampleSize(Math.max(1, big / 1500));
                    });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4;
        return BitmapFactory.decodeStream(getContentResolver().openInputStream(uri), null, options);
    }

    /** Lets the user drag and zoom until the face fills the circle. */
    private void cropFace(Bitmap photo) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xff1e2a4a);
        page.setPadding(dp(20), dp(30), dp(20), dp(20));
        page.addView(text("حرّك الصورة وكبّرها لحد ما وشك يملا الدايرة", 16));
        Crop crop = new Crop(this, photo);
        page.addView(crop, new LinearLayout.LayoutParams(-1, 0, 1));
        SeekBar zoom = new SeekBar(this);
        zoom.setMax(500);
        zoom.setProgress(0);
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                crop.zoom = 1 + value / 100f;
                crop.invalidate();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        page.addView(zoom);
        button(page, 0xffffd166, v -> {
            Bitmap face = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(face);
            c.scale(256f / crop.side(), 256f / crop.side());
            c.translate(-(crop.getWidth() - crop.side()) / 2f, -(crop.getHeight() - crop.side()) / 2f);
            crop.drawCircle(c);
            try (FileOutputStream out = openFileOutput("me.png", MODE_PRIVATE)) {
                face.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (IOException e) {
                Toast.makeText(this, "ما اتحفظتش، جرّب تاني", Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, "نسختك جاهزة!", Toast.LENGTH_SHORT).show();
            restart();
            recreate();
        }).setText("تمام");
        setContentView(page);
    }

    static class Crop extends View {
        private final Bitmap photo;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float zoom = 1, moveX, moveY, lastX, lastY;

        Crop(Context context, Bitmap photo) {
            super(context);
            this.photo = photo;
        }

        int side() {
            return Math.max(1, Math.min(getWidth(), getHeight()));
        }

        void drawCircle(Canvas c) {
            float scale = side() * zoom / Math.min(photo.getWidth(), photo.getHeight());
            Matrix place = new Matrix();
            place.postTranslate(-photo.getWidth() / 2f, -photo.getHeight() / 2f);
            place.postScale(scale, scale);
            place.postTranslate(getWidth() / 2f + moveX, getHeight() / 2f + moveY);
            BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(place);
            paint.setShader(shader);
            c.drawCircle(getWidth() / 2f, getHeight() / 2f, side() / 2f, paint);
        }

        @Override
        protected void onDraw(Canvas c) {
            drawCircle(c);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                moveX += e.getX() - lastX;
                moveY += e.getY() - lastY;
                invalidate();
            }
            lastX = e.getX();
            lastY = e.getY();
            return true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (overlay == null) return;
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
            art.face = BitmapFactory.decodeFile(context.getFileStreamPath("me.png").getPath());
        }

        @Override
        protected void onDraw(Canvas c) {
            float scale = Math.min(getWidth() / 530f, getHeight() / 140f);
            int count = art.face == null ? 4 : 5;
            for (int i = 0; i < count; i++) {
                c.save();
                c.translate(getWidth() / 2f + (i - count / 2f) * 105 * scale, getHeight() - 112 * scale);
                c.scale(scale, scale);
                long now = System.currentTimeMillis();
                pose.tick = now / 33;
                pose.beat = (int) (now / 500);
                pose.phase = now % 500 / 500f;
                pose.level = 0.4f;
                pose.dancing = true;
                art.draw(c, i, pose);
                c.restore();
            }
            postInvalidateDelayed(33);
        }
    }
}
