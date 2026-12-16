package com.pets.town;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

public class PetService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Pet> pets = new ArrayList<>();
    private final Random random = new Random();
    private WindowManager windows;
    private AudioManager audio;
    private long tick;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            tick++;
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            boolean music = audio.isMusicActive();
            boolean night = hour >= 23 || hour < 7;
            for (Pet p : pets) p.step(music, night);
            handler.postDelayed(this, 33);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel("pets", "Pets", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "pets")
                .setContentTitle("أصحابك على الشاشة")
                .setContentText("اضغط هنا عشان تخبّيهم")
                .setSmallIcon(android.R.drawable.star_on)
                .setContentIntent(open)
                .build());
        windows = getSystemService(WindowManager.class);
        audio = getSystemService(AudioManager.class);
        add(new Pet(Kind.PERSON, 0xff8a5a32, 0xff1d2b4a));
        add(new Pet(Kind.PERSON, 0xff7b5cd6, 0xff5a2a1a));
        add(new Pet(Kind.DOG, 0xffc99a5b, 0xff8d6436));
        add(new Pet(Kind.CAT, 0xffe8833a, 0xffb85d1f));
        handler.post(loop);
    }

    private void add(Pet p) {
        windows.addView(p, p.params);
        pets.add(p);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(loop);
        for (Pet p : pets) windows.removeView(p);
        pets.clear();
        super.onDestroy();
    }

    enum Kind { PERSON, DOG, CAT }

    /** One character in its own small window, so the rest of the screen stays usable. */
    class Pet extends View {
        final WindowManager.LayoutParams params;
        private final Paint paint = new Paint();
        private final Kind kind;
        private final int body;
        private final int dark;
        private final float unit;
        private final int width;
        private final int height;
        private float x, y, speed, fall;
        private float touchX, touchY, startX, startY;
        private boolean held, dragged, sleeping, dancing;
        private long awakeUntil, talkUntil;
        private String words = "";
        private int direction = 1;

        Pet(Kind kind, int body, int dark) {
            super(PetService.this);
            this.kind = kind;
            this.body = body;
            this.dark = dark;
            DisplayMetrics screen = getResources().getDisplayMetrics();
            unit = 2.6f * screen.density;
            width = (int) (32 * unit);
            height = (int) (32 * unit);
            x = random.nextInt(Math.max(1, screen.widthPixels - width));
            y = screen.heightPixels * (0.45f + random.nextFloat() * 0.3f);
            speed = screen.density * (0.4f + random.nextFloat() * 0.5f);
            params = new WindowManager.LayoutParams(width, height,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.x = (int) x;
            params.y = (int) y;
        }

        private float floor() {
            return getResources().getDisplayMetrics().heightPixels - height * 1.6f;
        }

        void step(boolean music, boolean night) {
            long now = System.currentTimeMillis();
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            dancing = music && !held;
            sleeping = night && !music && !held && now > awakeUntil;
            if (!held) {
                if (fall != 0) {
                    y += fall;
                    fall += unit * 0.35f;
                    if (y >= floor()) {
                        y = floor();
                        fall = 0;
                    }
                } else if (!dancing && !sleeping) {
                    x += speed * direction;
                    if (x <= 0) direction = 1;
                    if (x >= screenWidth - width) direction = -1;
                }
            }
            x = Math.max(0, Math.min(screenWidth - width, x));
            params.x = (int) x;
            params.y = (int) (y - (dancing ? Math.abs(Math.sin(tick * 0.25 + body)) * unit * 6 : 0));
            windows.updateViewLayout(this, params);
            invalidate();
        }

        private void say(String text) {
            words = text;
            talkUntil = System.currentTimeMillis() + 2500;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    held = true;
                    dragged = false;
                    fall = 0;
                    touchX = e.getRawX();
                    touchY = e.getRawY();
                    startX = x;
                    startY = y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - touchX;
                    float dy = e.getRawY() - touchY;
                    if (!dragged && Math.hypot(dx, dy) > unit * 4) {
                        dragged = true;
                        say("نزلني!");
                    }
                    if (dragged) {
                        x = startX + dx;
                        y = startY + dy;
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    awakeUntil = System.currentTimeMillis() + 12000;
                    if (dragged) {
                        if (y < floor()) fall = 1;
                    } else if (kind == Kind.DOG) {
                        say("هو هو!");
                    } else if (kind == Kind.CAT) {
                        say("مياو");
                    } else {
                        say(sleeping ? "أنا صاحي!" : "إزيك؟");
                    }
                    return true;
                default:
                    return false;
            }
        }

        private void box(Canvas c, float left, float top, float w, float h, int color) {
            paint.setColor(color);
            c.drawRect(left * unit, top * unit, (left + w) * unit, (top + h) * unit, paint);
        }

        private void eyes(Canvas c, float left, float top, float gap) {
            float h = sleeping || tick % 100 < 4 ? 0.4f : 1;
            box(c, left, top, 1, h, 0xff111111);
            box(c, left + gap, top, 1, h, 0xff111111);
        }

        @Override
        protected void onDraw(Canvas c) {
            c.save();
            c.translate(width / 2f, height - unit);
            if (kind == Kind.PERSON) drawPerson(c);
            else drawAnimal(c);
            c.restore();
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(unit * 3.4f);
            if (System.currentTimeMillis() < talkUntil) {
                paint.setColor(0xffffffff);
                c.drawRect(unit, 0, width - unit, unit * 6, paint);
                paint.setColor(0xff111111);
                c.drawText(words, width / 2f, unit * 4.2f, paint);
            } else if (sleeping) {
                paint.setColor(0xffffffff);
                paint.setShadowLayer(unit, 0, 0, 0xff000000);
                c.drawText("z Z", width * 0.7f, unit * (7 - (tick / 15) % 3), paint);
                paint.clearShadowLayer();
            }
        }

        private void drawPerson(Canvas c) {
            if (sleeping) {
                box(c, -13, -2, 26, 2, 0xff6b4a32);
                box(c, -13, -7, 8, 5, 0xffffffff);
                box(c, -11, -12, 7, 7, 0xffd99a6c);
                box(c, -13, -13, 9, 3, dark);
                box(c, -8, -10, 0.5f, 1.5f, 0xff111111);
                box(c, -4, -9, 17, 7, 0xff3f7fd6);
                return;
            }
            float step = fall == 0 && !held && tick % 14 < 7 ? 1 : 0;
            float arm = dancing && tick % 16 < 8 ? -15 : -11;
            float other = dancing && tick % 16 >= 8 ? -15 : -11;
            box(c, -3, -4 - step, 2.5f, 4, 0xff2b2b3a);
            box(c, 0.5f, -5 + step, 2.5f, 4, 0xff2b2b3a);
            box(c, -4, -11, 8, 7, body);
            box(c, -6, arm, 2, 6, body);
            box(c, 4, other, 2, 6, body);
            box(c, -4, -19, 8, 8, 0xffd99a6c);
            box(c, -5, -21, 10, 3, dark);
            box(c, -5, -19, 1.5f, 4, dark);
            box(c, 3.5f, -19, 1.5f, 4, dark);
            eyes(c, -2.5f, -17, 4);
            box(c, -1, -13.5f, 2, 0.8f, 0xffa0403a);
        }

        private void drawAnimal(Canvas c) {
            if (direction < 0) c.scale(-1, 1);
            float lie = sleeping ? 3 : 0;
            float step = !sleeping && tick % 10 < 5 ? 1 : 0;
            if (!sleeping) {
                box(c, -6, -4, 2, 4 - step, body);
                box(c, -3, -4, 2, 3 + step, dark);
                box(c, 2, -4, 2, 4 - step, body);
                box(c, 5, -4, 2, 3 + step, dark);
            }
            box(c, -7, -9 + lie, 13, 6, body);
            box(c, -9, -12 + lie + step, 2, 5, dark);
            box(c, 3, -14 + lie, 8, 7, body);
            if (kind == Kind.DOG) {
                box(c, 2, -15 + lie, 2, 5, dark);
                box(c, 10, -15 + lie, 2, 4, dark);
                box(c, 9, -10 + lie, 4, 3, 0xfff1d8b0);
            } else {
                box(c, 3, -17 + lie, 2, 3, dark);
                box(c, 9, -17 + lie, 2, 3, dark);
            }
            eyes(c, 5, -12 + lie, 3);
        }
    }
}
