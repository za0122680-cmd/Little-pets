package com.pets.town;

import android.app.Notification;
import java.util.Set;
import java.util.HashSet;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import android.content.pm.ResolveInfo;
import android.app.usage.UsageStatsManager;
import android.app.usage.UsageEvents;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.audiofx.Visualizer;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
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
    static boolean running;
    private Visualizer listener;
    private final byte[] wave = new byte[Visualizer.getCaptureSizeRange()[1]];
    private int beat;
    private long beatAt;
    private float level, average, interval = 500;
    private boolean wasMusic;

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
                follow(music);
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
        running = true;
        add(new Pet(Art.SAILOR, "موجة"));
        add(new Pet(Art.MAGE, "نجمة"));
        add(new Pet(Art.DOG, "بندق"));
        add(new Pet(Art.CAT, "مشمش"));
        Bitmap face = BitmapFactory.decodeFile(getFileStreamPath("me.png").getPath());
        if (face != null) {
            Pet me = new Pet(Art.ME, "أنا التاني");
            me.art.face = face;
            add(me);
        }
        handler.post(loop);
    }

    /** Finds the beat in whatever is playing; keeps a steady 120 BPM if it cannot listen. */
    private void follow(boolean music) {
        long now = System.currentTimeMillis();
        if (music && !wasMusic) listen();
        wasMusic = music;
        if (!music) return;
        float loud = 0;
        if (listener != null && listener.getWaveForm(wave) == Visualizer.SUCCESS) {
            for (byte b : wave) loud += Math.abs((b & 255) - 128);
            loud /= wave.length * 64f;
        }
        level = Math.min(1, loud);
        boolean hit = loud > 0.05f && loud > average * 1.2f && now - beatAt > 300;
        average = average * 0.92f + loud * 0.08f;
        if (hit || now - beatAt > (average > 0.02f ? 800 : 500)) {
            if (beatAt > 0) interval = Math.max(300, Math.min(800, interval * 0.7f + (now - beatAt) * 0.3f));
            beatAt = now;
            beat++;
        }
    }

    private void listen() {
        if (listener != null) return;
        try {
            listener = new Visualizer(0);
            listener.setCaptureSize(wave.length);
            listener.setEnabled(true);
        } catch (RuntimeException e) {
            listener = null;
        }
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
                    a.say(a.kind == Art.DOG ? "هو! تعالى نجري" : "ابعد عني!");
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
        running = false;
        if (listener != null) listener.release();
        handler.removeCallbacksAndMessages(null);
        for (Pet p : pets) {
            windows.removeView(p);
            windows.removeView(p.bubble);
        }
        pets.clear();
        super.onDestroy();
    }

    /** One character in its own small window, so the rest of the screen stays usable. */
    class Pet extends View {
        final WindowManager.LayoutParams params;
        final WindowManager.LayoutParams bubbleParams;
        final TextView bubble;
        final int kind;
        final String name;
        private final Art art = new Art();
        private final Art.Pose pose = new Art.Pose();
        private final float unit;
        final int width, height;
        float x, y;
        int direction = 1;
        private float speed, fall, throwX, lastX, touchX, touchY, startX, startY;
        private boolean held, dragged, sleeping, dancing;
        private long awakeUntil, talkUntil, stopUntil, waveUntil, loveUntil, dizzyUntil, lastTap;

        Pet(int kind, String name) {
            super(PetService.this);
            this.kind = kind;
            this.name = name;
            DisplayMetrics screen = getResources().getDisplayMetrics();
            int size = getSharedPreferences("pets", MODE_PRIVATE).getInt("size", 48);
            width = (int) (size * screen.density);
            height = (int) (width * 1.36f);
            unit = width / 32f;
            x = random.nextInt(Math.max(1, screen.widthPixels - width));
            y = screen.heightPixels * (0.45f + random.nextFloat() * 0.3f);
            speed = screen.density * (0.4f + random.nextFloat() * 0.5f);
            params = window(width, height, 0);
            params.x = (int) x;
            params.y = (int) y;
            bubble = new TextView(PetService.this);
            bubble.setTextSize(13);
            bubble.setTextColor(0xff24202e);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(0xffffffff);
            shape.setCornerRadius(14 * screen.density);
            shape.setStroke((int) (1.5f * screen.density), Art.LINE);
            bubble.setBackground(shape);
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
            return kind == Art.SAILOR || kind == Art.MAGE || kind == Art.ME;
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
            params.y = (int) y;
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
            if (kind == Art.DOG) return pick("هو هو!", "فين العضمة؟", "*بيهز ديله*");
            if (kind == Art.CAT) return pick("مياو", "جعانة", "*بتتمطع*");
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
                        else if (kind == Art.DOG) say("هو هو!");
                        else if (kind == Art.CAT) say("برررر");
                        else say("أنا " + name + "، إزيك؟");
                    }
                    lastTap = now;
                    return true;
                default:
                    return false;
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = System.currentTimeMillis();
            pose.tick = tick + kind * 37;
            pose.sleeping = sleeping;
            pose.dancing = dancing;
            pose.beat = beat;
            pose.phase = Math.min(1, (now - beatAt) / interval);
            pose.level = level;
            pose.held = held;
            pose.walking = !sleeping && !held && fall == 0 && !dancing && now > stopUntil;
            pose.waving = now < waveUntil;
            pose.love = now < loveUntil;
            pose.dizzy = now < dizzyUntil;
            c.save();
            c.scale(width / 100f, width / 100f);
            c.translate(0, 28);
            if (!person() && direction < 0) c.scale(-1, 1, 50, 0);
            art.draw(c, kind, pose);
            c.restore();
        }
    }
}
