package com.pets.town;

import android.graphics.Canvas;
import android.graphics.Shader;
import android.graphics.RadialGradient;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Draws the original characters in a 100 x 110 box, feet at y = 104. */
final class Art {
    static final int SAILOR = 0, MAGE = 1, DOG = 2, CAT = 3, ME = 4;
    static final int LINE = 0xff2b2438;
    private static final int SKIN = 0xffffd7b5;

    static final class Pose {
        boolean walking, dancing, sleeping, held, waving, love, dizzy;
        long tick;
        int beat;
        float phase, level;
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Canvas c;
    /** The viewer's own face, already cut into a circle. */
    Bitmap face;

    /** Light from the top left, so flat shapes read as rounded. */
    private void shade(int color, float x, float y, float r) {
        p.setColor(color);
        p.setShader(new RadialGradient(x - r * 0.35f, y - r * 0.45f, Math.max(1, r * 1.7f),
                new int[]{mix(color, 0xffffffff, 0.45f), color, mix(color, 0xff3a1f4a, 0.35f)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
    }

    private static int mix(int a, int b, float t) {
        int out = a & 0xff000000;
        for (int bit = 0; bit <= 16; bit += 8) {
            int x = (a >> bit) & 255, y = (b >> bit) & 255;
            out |= (int) (x + (y - x) * t) << bit;
        }
        return out;
    }

    private void fill(Path path, int color) {
        p.setStyle(Paint.Style.FILL);
        android.graphics.RectF r = new android.graphics.RectF();
        path.computeBounds(r, true);
        shade(color, r.centerX(), r.centerY(), Math.max(r.width(), r.height()) / 2);
        c.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setColor(LINE);
        c.drawPath(path, p);
    }

    private void oval(float x, float y, float rx, float ry, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawOval(new RectF(x - rx, y - ry, x + rx, y + ry), p);
    }

    private void ball(float x, float y, float rx, float ry, int color) {
        oval(x, y, rx + 1.2f, ry + 1.2f, LINE);
        p.setStyle(Paint.Style.FILL);
        shade(color, x, y, Math.max(rx, ry));
        c.drawOval(new RectF(x - rx, y - ry, x + rx, y + ry), p);
        p.setShader(null);
    }

    private void line(float x1, float y1, float x2, float y2, float w, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(w);
        p.setColor(color);
        c.drawLine(x1, y1, x2, y2, p);
    }

    private void limb(float x1, float y1, float x2, float y2, float w, int color) {
        line(x1, y1, x2, y2, w + 2.4f, LINE);
        line(x1, y1, x2, y2, w, color);
    }

    private static Path shape(float... v) {
        Path path = new Path();
        path.moveTo(v[0], v[1]);
        for (int i = 2; i + 3 < v.length; i += 4) path.quadTo(v[i], v[i + 1], v[i + 2], v[i + 3]);
        path.close();
        return path;
    }

    private void eye(float x, float y, int iris, Pose s) {
        if (s.sleeping || s.tick % 110 < 5) {
            line(x - 4, y, x + 4, y + 1, 1.8f, LINE);
            return;
        }
        oval(x, y, 4.6f, 6, LINE);
        oval(x, y + 1, 3.4f, 4.4f, iris);
        oval(x, y + 1, 1.6f, 2.4f, LINE);
        oval(x - 1.6f, y - 2, 1.7f, 2, 0xffffffff);
        oval(x + 1.6f, y + 3, 0.8f, 0.8f, 0xffffffff);
    }

    void draw(Canvas canvas, int kind, Pose s) {
        c = canvas;
        oval(50, 105, 24, 3.5f, 0x40000000);
        c.save();
        if (s.dancing) dance(s);
        if (kind == DOG || kind == CAT) animal(kind, s);
        else if (s.sleeping) asleep(kind, s);
        else person(kind, s);
        c.restore();
        if (s.dancing) {
            float y = 30 - s.phase * 22;
            ball(10, y + 14, 5, 4, 0xffffd166);
            line(14, y + 14, 14, y, 2.5f, 0xffffd166);
            line(14, y, 21, y + 4, 2.5f, 0xffffd166);
        }
        if (s.dizzy) {
            float x = 50 + (float) Math.cos(s.tick * 0.3) * 30;
            ball(x, 8, 4, 4, 0xffffd166);
            ball(100 - x, 14, 4, 4, 0xffffd166);
        }
        if (s.sleeping) {
            float y = 20 - s.tick % 45 * 0.3f;
            line(78, y, 90, y, 3, 0xffffffff);
            line(90, y, 78, y + 12, 3, 0xffffffff);
            line(78, y + 12, 90, y + 12, 3, 0xffffffff);
        }
        if (s.love) {
            float y = 24 - s.tick % 30 * 0.6f;
            oval(82, y, 4, 4, 0xffff4d6d);
            oval(89, y, 4, 4, 0xffff4d6d);
            fill(shape(78, y + 1, 85.5f, y + 5, 93, y + 1, 90, y + 8, 85.5f, y + 12, 81, y + 8, 78, y + 1), 0xffff4d6d);
        }
    }

    /** Four moves, changing every eight beats, all timed to the beat. */
    private void dance(Pose s) {
        float hop = (float) Math.sin(s.phase * Math.PI);
        float side = s.beat % 2 == 0 ? 1 : -1;
        float power = 0.6f + s.level;
        int move = s.beat / 8 % 4;
        c.translate(50, 104);
        if (move == 0) {
            c.translate(0, -hop * 14 * power);
            float squash = (1 - hop) * 0.14f * power;
            c.scale(1 + squash, 1 - squash);
        } else if (move == 1) {
            c.translate(side * hop * 9, -hop * 4);
            c.rotate(side * hop * 17 * power);
        } else if (move == 2) {
            c.translate(0, -hop * 12);
            if (s.beat % 4 == 3) c.scale((float) Math.cos(s.phase * Math.PI * 2), 1);
            else c.rotate(side * hop * 8);
        } else {
            c.translate(side * (s.phase - 0.5f) * 14, -hop * 24 * power);
            c.rotate(side * hop * 10);
        }
        c.translate(-50, -104);
    }

    private void asleep(int kind, Pose s) {
        c.save();
        c.translate(-2, 80);
        c.rotate(-90);
        c.translate(-50, 0);
        person(kind, s);
        c.restore();
        fill(shape(48, 60, 80, 52, 101, 66, 106, 84, 100, 104, 70, 108, 48, 102, 42, 80, 48, 60), 0xff4a86d9);
        line(50, 63, 47, 99, 5, 0xffdcebff);
    }

    private void person(int kind, Pose s) {
        boolean sailor = kind == SAILOR, me = kind == ME;
        int hair = sailor ? 0xffbcd9f5 : 0xff6a3fa0;
        int coat = me ? 0xffe04f5f : sailor ? 0xff2f5d8c : 0xff8e4fc0;
        int trim = sailor ? 0xffffffff : 0xffffd166;
        float swing = s.walking ? (float) Math.sin(s.tick * 0.35) * 7 : 0;
        float beat = s.dancing ? (s.beat % 2 == 0 ? 1 : -1) * (float) Math.sin(s.phase * Math.PI)
                : (float) Math.sin(s.tick * 0.4);
        if (me) {
            // No back hair: the photo supplies it.
        } else if (sailor) {
            fill(shape(27, 36, 12, 62, 22, 82, 34, 70, 38, 52), hair);
        } else {
            fill(shape(22, 30, 14, 66, 30, 74, 50, 70, 70, 74, 86, 66, 78, 30), coat);
        }
        limb(43, 82, 43 - swing, 100, 7, 0xff3b4266);
        limb(57, 82, 57 + swing, 100, 7, 0xff3b4266);
        ball(43 - swing, 101, 6, 3.5f, 0xff6b4330);
        ball(57 + swing, 101, 6, 3.5f, 0xff6b4330);
        fill(shape(40, 62, 50, 58, 60, 62, 66, 76, 68, 87, 50, 91, 32, 87, 34, 76, 40, 62), coat);
        line(36, 82, 64, 82, 3.5f, trim);
        float lx = 28, ly = 80 + swing / 2, rx = 72, ry = 80 - swing / 2;
        if (s.held) {
            lx = 22; ly = 50; rx = 78; ry = 50;
        } else if (s.dancing) {
            int move = s.beat / 8 % 4;
            boolean both = move == 0 || move == 3;
            lx = 20; ly = both ? 60 - Math.abs(beat) * 26 : 62 - beat * 22;
            rx = 80; ry = both ? 60 - Math.abs(beat) * 26 : 62 + beat * 22;
        } else if (s.waving) {
            rx = 82 + beat * 4; ry = 50;
        }
        limb(40, 66, lx, ly, 6, coat);
        limb(60, 66, rx, ry, 6, coat);
        ball(lx, ly, 3.6f, 3.6f, SKIN);
        ball(rx, ry, 3.6f, 3.6f, SKIN);
        if (me) {
            head(s);
            return;
        }
        ball(50, 38, 25, 23, SKIN);
        eye(40, 43, sailor ? 0xff2aa7a0 : 0xffd9892b, s);
        eye(60, 43, sailor ? 0xff2aa7a0 : 0xffd9892b, s);
        oval(33, 51, 4, 2.2f, 0x66ff6b81);
        oval(67, 51, 4, 2.2f, 0x66ff6b81);
        if (s.held || s.dancing) ball(50, 53, 3, 3, 0xffa8434f);
        else line(46, 53, 54, 53, 1.6f, 0xffa8434f);
        fill(shape(24, 42, 18, 10, 50, 11, 82, 10, 76, 42, 70, 28, 62, 24, 56, 34, 50, 24, 40, 36, 36, 26, 28, 30, 24, 42), hair);
        if (sailor) {
            line(27, 22, 73, 22, 4, 0xff6b4330);
            ball(40, 21, 7, 6, 0xff9fe3ff);
            ball(60, 21, 7, 6, 0xff9fe3ff);
            fill(shape(38, 62, 50, 70, 62, 62, 56, 72, 50, 74, 44, 72, 38, 62), 0xffffd166);
        } else {
            fill(shape(20, 24, 50, 20, 80, 24, 64, 14, 62, -2, 50, 8, 36, 16, 20, 24), coat);
            ball(61, 2, 4, 4, trim);
            ball(50, 67, 3.5f, 3.5f, trim);
        }
    }

    private void head(Pose s) {
        oval(50, 36, 30, 30, LINE);
        c.drawBitmap(face, null, new RectF(22, 8, 78, 64), p);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(40, 24, 46, new int[]{0x30ffffff, 0x00ffffff, 0x553a1f4a},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(22, 8, 78, 64), p);
        p.setShader(null);
        if (s.sleeping) oval(50, 36, 28, 28, 0x44203060);
    }

    private void animal(int kind, Pose s) {
        boolean dog = kind == DOG;
        int fur = dog ? 0xffe3a85f : 0xffb9b4c7;
        int dark = dog ? 0xffa96d34 : 0xff77708c;
        int cream = 0xfffff0d8;
        float step = s.walking || s.dancing ? (float) Math.sin(s.tick * 0.45) * 5 : 0;
        float wag = (float) Math.sin(s.tick * (s.dancing ? 0.6 : 0.2)) * 6;
        float low = s.sleeping ? 9 : 0;
        limb(25, 80 + low, 13 + wag, 58 + low, 7, dark);
        if (!s.sleeping) {
            limb(32, 86, 32 - step, 100, 8, dark);
            limb(58, 86, 58 - step, 100, 8, dark);
            limb(40, 88, 40 + step, 101, 8, fur);
            limb(66, 88, 66 + step, 101, 8, fur);
        }
        ball(47, 82 + low, 26, 16, fur);
        oval(52, 89 + low, 16, 7, cream);
        float y = 58 + low * 2;
        if (!dog) {
            fill(shape(48, y - 10, 48, y - 34, 52, y - 34, 62, y - 26, 68, y - 16), fur);
            fill(shape(90, y - 10, 90, y - 34, 86, y - 34, 76, y - 26, 70, y - 16), fur);
        }
        ball(69, y, 23, 21, fur);
        if (dog) {
            fill(shape(52, y - 16, 36, y - 8, 44, y + 12, 52, y + 14, 54, y - 2), dark);
            fill(shape(86, y - 16, 100, y - 8, 94, y + 12, 88, y + 14, 84, y - 2), dark);
        }
        oval(70, y + 9, 13, 9, cream);
        eye(60, y - 3, dog ? 0xff7a4a22 : 0xff4bb36a, s);
        eye(79, y - 3, dog ? 0xff7a4a22 : 0xff4bb36a, s);
        oval(70, y + 5, 3.5f, 2.5f, LINE);
        line(70, y + 7, 66, y + 11, 1.4f, LINE);
        line(70, y + 7, 74, y + 11, 1.4f, LINE);
        if (dog && (s.dancing || s.love)) ball(70, y + 14, 3, 4, 0xffff7b93);
        if (!dog) {
            line(52, y + 7, 40, y + 5, 1, LINE);
            line(52, y + 10, 41, y + 12, 1, LINE);
            line(89, y + 7, 100, y + 5, 1, LINE);
            line(89, y + 10, 99, y + 12, 1, LINE);
        }
        line(58, y + 19, 80, y + 19, 4, 0xffd93a4a);
        ball(69, y + 22, 3, 3, 0xffffd166);
    }
}
