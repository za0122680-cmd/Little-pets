package com.pets.town;

import android.app.Notification;
import java.util.Set;
import java.util.HashSet;
import android.widget.TextView;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.content.pm.ResolveInfo;
import android.app.usage.UsageStatsManager;
import android.app.usage.UsageEvents;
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
    private static final int W = 32;
    private static final int H = 34;
    private static final int OUTLINE = 0xff24202e;
    private static final int SKIN = 0xffe8ad7c;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Pet> pets = new ArrayList<>();
    private final Set<String> launchers = new HashSet<>();
    private final Random random = new Random();
    private WindowManager windows;
    private AudioManager audio;
    private UsageStatsManager usage;
    private String front;
    private long tick, checkedAt, nextMeet;
    private boolean hidden;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            tick++;
            if (tick % 8 == 0 || hidden) checkFrontApp();
            if (!hidden) {
                int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                boolean music = audio.isMusicActive();
                boolean night = hour >= 23 || hour < 7;
                for (Pet p : pets) p.step(music, night);
                meet();
            }
            handler.postDelayed(this, hidden ? 300 : 33);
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
        usage = getSystemService(UsageStatsManager.class);
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo info : getPackageManager().queryIntentActivities(home, 0)) {
            String name = info.activityInfo.packageName;
            if (!name.equals("com.android.settings")) launchers.add(name);
        }
        add(new Pet(Kind.BOY, "سمسم", 0xff3f7fd6, 0xff2a2440));
        add(new Pet(Kind.GIRL, "نونا", 0xffe0568a, 0xff6b3320));
        add(new Pet(Kind.DOG, "بندق", 0xffd9a864, 0xff96663a));
        add(new Pet(Kind.CAT, "مشمش", 0xfff39a45, 0xffc2641f));
        handler.post(loop);
    }

    /** Hides the pets whenever the app in front is not the home screen. */
    private void checkFrontApp() {
        long now = System.currentTimeMillis();
        UsageEvents events = usage.queryEvents(checkedAt == 0 ? now - 600000 : checkedAt - 1000, now);
        checkedAt = now;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) front = event.getPackageName();
        }
        boolean hide = front != null && !launchers.contains(front);
        if (hide == hidden) return;
        hidden = hide;
        for (Pet p : pets) p.show(!hide);
    }

    private void meet() {
        long now = System.currentTimeMillis();
        if (now < nextMeet) return;
        for (Pet a : pets) {
            for (Pet b : pets) {
                if (a == b || !a.free() || !b.free()) continue;
                if (Math.abs(a.x - b.x) > a.width * 0.8f || Math.abs(a.y - b.y) > a.height * 0.5f) continue;
                a.direction = b.x > a.x ? 1 : -1;
                b.direction = -a.direction;
                a.stop(2500);
                b.stop(2500);
                if (a.person() && b.person()) {
                    a.say("إزيك يا " + b.name + "؟");
                    a.wave();
                    handler.postDelayed(() -> b.say("الحمد لله!"), 1200);
                } else if (a.person()) {
                    a.say("تعالى يا " + b.name);
                    b.love();
                } else if (b.person()) {
                    continue;
                } else {
                    a.say(a.kind == Kind.DOG ? "هو! تعالى نجري" : "ابعد عني!");
                    b.jump();
                }
                nextMeet = now + 9000;
                return;
            }
        }
    }

    private void add(Pet p) {
        windows.addView(p, p.params);
        windows.addView(p.bubble, p.bubbleParams);
        pets.add(p);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        for (Pet p : pets) {
            windows.removeView(p);
            windows.removeView(p.bubble);
        }
        pets.clear();
        super.onDestroy();
    }

    enum Kind { BOY, GIRL, DOG, CAT }

    /** One character in its own small window, so the rest of the screen stays usable. */
    class Pet extends View {
        final WindowManager.LayoutParams params;
        final WindowManager.LayoutParams bubbleParams;
        final TextView bubble;
        final Kind kind;
        final String name;
        private final Paint paint = new Paint();
        private final Paint sharp = new Paint();
        private final Bitmap sprite = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        private final Canvas pixels = new Canvas(sprite);
        private final int[] in = new int[W * H];
        private final int[] out = new int[W * H];
        private final int body, dark;
        private final float unit;
        final int width, height;
        float x, y;
        int direction = 1;
        private float speed, fall, throwX, lastX, touchX, touchY, startX, startY;
        private boolean held, dragged, sleeping, dancing;
        private long awakeUntil, talkUntil, stopUntil, waveUntil, loveUntil, dizzyUntil, lastTap;

        Pet(Kind kind, String name, int body, int dark) {
            super(PetService.this);
            this.kind = kind;
            this.name = name;
            this.body = body;
            this.dark = dark;
            DisplayMetrics screen = getResources().getDisplayMetrics();
            unit = Math.max(2, Math.round(1.6f * screen.density));
            width = (int) (W * unit);
            height = (int) (H * unit);
            x = random.nextInt(Math.max(1, screen.widthPixels - width));
            y = screen.heightPixels * (0.45f + random.nextFloat() * 0.3f);
            speed = screen.density * (0.4f + random.nextFloat() * 0.5f);
            params = window(width, height, 0);
            params.x = (int) x;
            params.y = (int) y;
            bubble = new TextView(PetService.this);
            bubble.setTextSize(13);
            bubble.setTextColor(0xff24202e);
            bubble.setBackgroundColor(0xffffffff);
            int pad = (int) (6 * screen.density);
            bubble.setPadding(pad, pad / 2, pad, pad / 2);
            bubble.setVisibility(GONE);
            bubbleParams = window(WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            // Android 12+ only lets touches pass through overlays that are at most 80% opaque.
            bubbleParams.alpha = 0.8f;
        }

        private WindowManager.LayoutParams window(int w, int h, int extra) {
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | extra,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.LEFT;
            return p;
        }

        boolean person() {
            return kind == Kind.BOY || kind == Kind.GIRL;
        }

        boolean free() {
            return !held && !sleeping && !dancing && fall == 0 && System.currentTimeMillis() > stopUntil;
        }

        void stop(long ms) {
            stopUntil = System.currentTimeMillis() + ms;
        }

        void wave() {
            waveUntil = System.currentTimeMillis() + 2000;
        }

        void love() {
            loveUntil = System.currentTimeMillis() + 2000;
        }

        void jump() {
            if (fall == 0 && y > height) {
                fall = -unit * 3.5f;
                landing = y;
            }
        }

        private float landing;

        void show(boolean visible) {
            setVisibility(visible ? VISIBLE : GONE);
            if (!visible) {
                held = false;
                talkUntil = 0;
                bubble.setVisibility(GONE);
            }
        }

        private float floor() {
            return getResources().getDisplayMetrics().heightPixels - height * 2f;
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
                    x += throwX;
                    if (x <= 0 || x >= screenWidth - width) throwX = -throwX;
                    if (fall > 0 && y >= landing) {
                        y = landing;
                        if (fall > unit * 6) {
                            fall = -fall * 0.35f;
                        } else {
                            fall = 0;
                            throwX = 0;
                        }
                    }
                } else if (!dancing && !sleeping && now > stopUntil) {
                    x += speed * direction;
                    if (x <= 0) direction = 1;
                    if (x >= screenWidth - width) direction = -1;
                    if (random.nextInt(300) == 0) stop(1500 + random.nextInt(2500));
                    if (random.nextInt(600) == 0) jump();
                    if (random.nextInt(500) == 0) direction = -direction;
                    if (random.nextInt(900) == 0) say(idleWords());
                }
            }
            x = Math.max(0, Math.min(screenWidth - width, x));
            params.x = (int) x;
            params.y = (int) (y - (dancing ? Math.abs(Math.sin(tick * 0.25 + body)) * unit * 5 : 0));
            windows.updateViewLayout(this, params);
            boolean talking = now < talkUntil;
            bubble.setVisibility(talking ? VISIBLE : GONE);
            if (talking) {
                bubbleParams.x = (int) Math.max(0, Math.min(screenWidth - bubble.getWidth(),
                        x + width / 2f - bubble.getWidth() / 2f));
                bubbleParams.y = (int) Math.max(0, params.y - unit * 9);
                windows.updateViewLayout(bubble, bubbleParams);
            }
            invalidate();
        }

        void say(String text) {
            bubble.setText(text);
            talkUntil = System.currentTimeMillis() + 2500;
        }

        private String pick(String... list) {
            return list[random.nextInt(list.length)];
        }

        private String idleWords() {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (kind == Kind.DOG) return pick("هو هو!", "فين العضمة؟", "*بيهز ديله*");
            if (kind == Kind.CAT) return pick("مياو", "جعانة", "*بتتمطع*");
            return pick(hour < 12 ? "صباح الفل!" : "مساء الفل!", "متمسكش الموبايل كتير", "اشرب مية",
                    "يلا شغّل أغنية", "أنا زهقان");
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            long now = System.currentTimeMillis();
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    held = true;
                    dragged = false;
                    fall = 0;
                    throwX = 0;
                    touchX = lastX = e.getRawX();
                    touchY = e.getRawY();
                    startX = x;
                    startY = y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - touchX;
                    float dy = e.getRawY() - touchY;
                    if (!dragged && Math.hypot(dx, dy) > unit * 5) {
                        dragged = true;
                        say(pick("نزلني!", "واااو أنا طاير!", "براحة عليا"));
                    }
                    if (dragged) {
                        x = startX + dx;
                        y = startY + dy;
                        throwX = (e.getRawX() - lastX) * 0.6f;
                        lastX = e.getRawX();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    awakeUntil = now + 15000;
                    if (dragged) {
                        // Drop a short way below where it was let go; a hard flick leaves it dizzy.
                        landing = Math.min(floor(), y + unit * 18);
                        if (Math.abs(throwX) > unit * 6) {
                            dizzyUntil = now + 2500;
                            say("دوخت!");
                        }
                        fall = 1;
                    } else if (now - lastTap < 400) {
                        love();
                        jump();
                        say("بحبك!");
                    } else {
                        stop(2000);
                        wave();
                        if (sleeping) say(person() ? "هاه؟! أنا ما كنتش نايم" : "خخخ... إيه؟");
                        else if (kind == Kind.DOG) say("هو هو!");
                        else if (kind == Kind.CAT) say("برررر");
                        else say("أنا " + name + "، إزيك؟");
                    }
                    lastTap = now;
                    return true;
                default:
                    return false;
            }
        }

        private void box(int left, int top, int w, int h, int color) {
            paint.setColor(color);
            pixels.drawRect(left, top, left + w, top + h, paint);
        }

        /** A rectangle with its corners cut, which reads as round at this size. */
        private void round(int left, int top, int w, int h, int color) {
            box(left + 1, top, w - 2, h, color);
            box(left, top + 1, w, h - 2, color);
        }

        private void eye(int left, int top) {
            if (sleeping || tick % 100 < 4) {
                box(left, top + 2, 2, 1, OUTLINE);
            } else {
                box(left, top, 2, 3, OUTLINE);
                box(left, top, 1, 1, 0xffffffff);
            }
        }

        private void heart(int left, int top) {
            box(left, top, 2, 2, 0xffff4d6d);
            box(left + 3, top, 2, 2, 0xffff4d6d);
            box(left, top + 1, 5, 2, 0xffff4d6d);
            box(left + 1, top + 3, 3, 1, 0xffff4d6d);
            box(left + 2, top + 4, 1, 1, 0xffff4d6d);
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = System.currentTimeMillis();
            sprite.eraseColor(0);
            if (person()) drawPerson(now);
            else drawAnimal(now);
            // Trace a dark line around every shape so it stands out on any wallpaper.
            sprite.getPixels(in, 0, W, 0, 0, W, H);
            for (int i = 0; i < in.length; i++) {
                out[i] = in[i];
                if (in[i] != 0) continue;
                if ((i % W > 0 && in[i - 1] != 0) || (i % W < W - 1 && in[i + 1] != 0)
                        || (i >= W && in[i - W] != 0) || (i < W * (H - 1) && in[i + W] != 0)) {
                    out[i] = OUTLINE;
                }
            }
            sprite.setPixels(out, 0, W, 0, 0, W, H);
            if (now < loveUntil) heart(24, (int) (8 - tick / 4 % 6));
            if (now < dizzyUntil) {
                box(8 + (int) (tick / 2 % 14), 3, 2, 2, 0xffffd84d);
                box(22 - (int) (tick / 2 % 14), 6, 2, 2, 0xffffd84d);
            }
            if (sleeping) {
                int rise = (int) (tick / 12 % 4);
                box(25, 9 - rise, 4, 1, 0xffffffff);
                box(26, 10 - rise, 2, 1, 0xffffffff);
                box(25, 11 - rise, 4, 1, 0xffffffff);
            }
            c.drawBitmap(sprite, null, new Rect(0, 0, width, height), sharp);
        }

        private void drawPerson(long now) {
            if (sleeping) {
                box(2, 31, 28, 2, 0xff8a5a3a);
                round(2, 24, 9, 7, 0xffffffff);
                round(4, 19, 11, 11, SKIN);
                box(4, 18, 9, 3, dark);
                box(4, 20, 3, 7, dark);
                box(9, 24, 2, 1, OUTLINE);
                box(13, 24, 2, 1, OUTLINE);
                round(11, 26, 19, 6, body);
                box(11, 26, 3, 6, 0xffffffff);
                return;
            }
            boolean walking = !held && fall == 0 && !dancing && now > stopUntil;
            int step = walking && tick % 14 < 7 ? 1 : 0;
            boolean beat = tick % 16 < 8;
            box(11, 28 - step, 4, 4, 0xff35405e);
            box(17, 27 + step, 4, 4, 0xff35405e);
            box(10, 32 - step, 5, 2, 0xff4a2c22);
            box(17, 31 + step, 5, 2, 0xff4a2c22);
            round(9, 20, 14, 9, body);
            box(15, 21, 2, 7, 0x55ffffff);
            boolean leftUp = held || (dancing && beat);
            boolean rightUp = held || (dancing && !beat) || (now < waveUntil && tick % 8 < 4)
                    || (now < waveUntil);
            box(6, leftUp ? 14 : 21, 3, 7, body);
            box(6, leftUp ? 12 : 27, 3, 2, SKIN);
            int sway = now < waveUntil && tick % 8 < 4 ? 1 : 0;
            box(23 + sway, rightUp ? 14 : 21, 3, 7, body);
            box(23 + sway, rightUp ? 12 : 27, 3, 2, SKIN);
            if (kind == Kind.GIRL) round(6, 9, 20, 15, dark);
            round(8, 7, 16, 14, SKIN);
            round(8, 5, 16, 6, dark);
            box(8, 9, 3, 5, dark);
            box(21, 9, 3, 5, dark);
            if (kind == Kind.GIRL) {
                box(18, 5, 4, 2, 0xffffd84d);
                box(12, 10, 5, 2, dark);
            } else {
                box(13, 4, 7, 2, dark);
            }
            eye(11, 13);
            eye(19, 13);
            box(9, 16, 2, 1, 0xffff8a8a);
            box(21, 16, 2, 1, 0xffff8a8a);
            if (held || now < dizzyUntil) box(15, 17, 2, 3, 0xff7a2c30);
            else box(14, 18, 4, 1, 0xffa0403a);
        }

        private void drawAnimal(long now) {
            pixels.save();
            if (direction < 0) pixels.scale(-1, 1, W / 2f, 0);
            boolean walking = !sleeping && !held && fall == 0 && now > stopUntil;
            int step = walking && tick % 10 < 5 ? 1 : 0;
            int lie = sleeping ? 4 : 0;
            int wag = !sleeping && tick % (dancing ? 6 : 16) < (dancing ? 3 : 8) ? 1 : 0;
            if (!sleeping) {
                box(6, 28, 3, 6 - step, body);
                box(10, 28, 3, 5 + step, dark);
                box(17, 28, 3, 6 - step, body);
                box(21, 28, 3, 5 + step, dark);
            }
            round(5, 22 + lie, 19, 8, body);
            box(9, 27 + lie, 11, 3, 0xfffbe8cc);
            box(3 + wag, 17 + lie, 3, 8, dark);
            round(15, 12 + lie, 15, 14, body);
            if (kind == Kind.DOG) {
                round(13, 12 + lie, 5, 10, dark);
                round(28, 12 + lie, 4, 9, dark);
                round(21, 20 + lie, 10, 6, 0xfffbe8cc);
                box(27, 20 + lie, 3, 2, OUTLINE);
                if (!sleeping && (dancing || now < loveUntil)) box(25, 25, 3, 3, 0xffff7b93);
            } else {
                box(16, 9 + lie, 4, 4, body);
                box(17, 8 + lie, 2, 1, body);
                box(25, 9 + lie, 4, 4, body);
                box(26, 8 + lie, 2, 1, body);
                box(17, 11 + lie, 2, 2, 0xffff9ab0);
                box(26, 11 + lie, 2, 2, 0xffff9ab0);
                box(20, 13 + lie, 2, 3, dark);
                box(24, 13 + lie, 2, 3, dark);
                box(23, 21 + lie, 2, 1, 0xffff7b93);
                box(9, 22 + lie, 2, 4, dark);
                box(13, 22 + lie, 2, 4, dark);
            }
            box(15, 24 + lie, 9, 2, 0xffd93a4a);
            eye(19, 16 + lie);
            eye(26, 16 + lie);
            pixels.restore();
        }
    }
}
