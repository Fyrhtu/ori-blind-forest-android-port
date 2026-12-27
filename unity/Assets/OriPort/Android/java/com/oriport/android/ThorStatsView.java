/* ThorStatsView - live hearts, energy, XP, unspent ability points, inventory, completion, deaths, playtime,
 * difficulty, core abilities and the three skill-tree lanes. Drawn with Canvas; no game art.
 * GPL-3.0-or-later. */
package com.oriport.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

public class ThorStatsView extends View {
    static final int BG = 0xFF0C1016, TEXT = 0xFFECEFF4, DIM = 0xFF9AA3B2, CARD = 0xFF171D27;
    static final int HEART = 0xFFE85D6A, ENERGY = 0xFF5BA8FF, XP = 0xFFD4A0FF, ON = 0xFF7EE0D6, OFF = 0xFF3A4250;

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    ThorCompanionBridge.DynamicGameSnapshot snap = ThorCompanionBridge.DynamicGameSnapshot.waiting();

    public ThorStatsView(Context c) {
        super(c);
        setBackgroundColor(BG);
        text.setTypeface(Typeface.SANS_SERIF);
    }

    public void setSnapshot(ThorCompanionBridge.DynamicGameSnapshot s) {
        snap = s == null ? ThorCompanionBridge.DynamicGameSnapshot.waiting() : s;
        requestLayout();
        invalidate();
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = Math.max(MeasureSpec.getSize(heightMeasureSpec), Math.round(760 * getResources().getDisplayMetrics().density));
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float d = getResources().getDisplayMetrics().density;
        float x = 12 * d, y = 16 * d, w = getWidth() - 24 * d;
        if (!snap.gameplayActive) {
            text.setColor(DIM);
            text.setTextSize(16 * d);
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("Waiting for Ori gameplay...", getWidth() * 0.5f, getHeight() * 0.5f, text);
            return;
        }
        text.setTextAlign(Paint.Align.LEFT);
        y = section(c, x, y, w, d, "ORI");
        y = hearts(c, x, y, w, d);
        y = cells(c, x, y, w, d);
        y = xpBar(c, x, y, w, d);
        y = line(c, x, y, d, "Unspent ability points", String.valueOf(snap.skillPoints), ON);
        y = line(c, x, y, d, "Keystones", String.valueOf(snap.keystones), TEXT);
        y = line(c, x, y, d, "Map stone fragments", String.valueOf(snap.mapStones), TEXT);
        y = line(c, x, y, d, "Completion", snap.completionPercent + "%", TEXT);
        y = line(c, x, y, d, "Deaths", String.valueOf(snap.deaths), TEXT);
        y = line(c, x, y, d, "Playtime", formatTime(snap.playTimeSeconds), TEXT);
        y = line(c, x, y, d, "Difficulty", difficultyName(snap.difficulty), TEXT);
        y = line(c, x, y, d, "Area", snap.currentAreaName.length() == 0 ? "—" : snap.currentAreaName, TEXT);
        y += 8 * d;
        y = section(c, x, y, w, d, "CORE ABILITIES");
        y = badges(c, x, y, w, d, ThorAbilityBits.CORE);
        y += 8 * d;
        y = lane(c, x, y, w, d, "ENERGY", ThorAbilityBits.ENERGY_LANE);
        y = lane(c, x, y, w, d, "UTILITY", ThorAbilityBits.UTILITY_LANE);
        lane(c, x, y, w, d, "COMBAT", ThorAbilityBits.COMBAT_LANE);
    }

    float section(Canvas c, float x, float y, float w, float d, String title) {
        text.setColor(0xFF3B82F6);
        text.setTextSize(11 * d);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(title, x, y + 12 * d, text);
        text.setTypeface(Typeface.SANS_SERIF);
        return y + 20 * d;
    }

    float hearts(Canvas c, float x, float y, float w, float d) {
        int maxHearts = Math.max(0, Math.round(snap.maxHealth / 4f));
        float amount = snap.health;
        text.setColor(DIM); text.setTextSize(12 * d);
        c.drawText("Life", x, y + 12 * d, text);
        float hx = x + 52 * d, hy = y + 4 * d, s = 11 * d;
        for (int i = 0; i < maxHearts; i++) {
            float fillAmt = Math.max(0f, Math.min(1f, (amount - i * 4f) / 4f));
            fill.setColor(OFF);
            c.drawCircle(hx + s, hy + s, s, fill);
            if (fillAmt > 0f) {
                fill.setColor(HEART);
                c.drawCircle(hx + s, hy + s, s * (0.45f + 0.55f * fillAmt), fill);
            }
            hx += s * 2.3f;
            if (hx > x + w - s * 2) { hx = x + 52 * d; hy += s * 2.3f; }
        }
        return Math.max(y + 22 * d, hy + s * 2.4f);
    }

    float cells(Canvas c, float x, float y, float w, float d) {
        int max = Math.max(0, Math.round(snap.maxEnergy));
        text.setColor(DIM); text.setTextSize(12 * d);
        c.drawText("Energy", x, y + 12 * d, text);
        float cx = x + 52 * d;
        for (int i = 0; i < max; i++) {
            fill.setColor(snap.energy > i ? ENERGY : OFF);
            rect.set(cx, y + 2 * d, cx + 14 * d, y + 16 * d);
            c.drawRoundRect(rect, 3 * d, 3 * d, fill);
            cx += 18 * d;
        }
        return y + 24 * d;
    }

    float xpBar(Canvas c, float x, float y, float w, float d) {
        text.setColor(TEXT); text.setTextSize(13 * d);
        c.drawText("Level " + snap.level, x, y + 12 * d, text);
        float need = Math.max(1, snap.experienceForNextLevel);
        float t = Math.max(0f, Math.min(1f, snap.experience / need));
        fill.setColor(OFF);
        rect.set(x + 78 * d, y + 4 * d, x + w, y + 14 * d);
        c.drawRoundRect(rect, 4 * d, 4 * d, fill);
        fill.setColor(XP);
        rect.right = rect.left + (rect.width() * t);
        c.drawRoundRect(rect, 4 * d, 4 * d, fill);
        text.setColor(DIM); text.setTextSize(11 * d);
        c.drawText(snap.experience + " / " + snap.experienceForNextLevel + " XP", x + 78 * d, y + 28 * d, text);
        return y + 36 * d;
    }

    float line(Canvas c, float x, float y, float d, String k, String v, int col) {
        text.setColor(DIM); text.setTextSize(12 * d); text.setTextAlign(Paint.Align.LEFT);
        c.drawText(k, x, y + 12 * d, text);
        text.setColor(col); text.setTypeface(Typeface.DEFAULT_BOLD); text.setTextAlign(Paint.Align.RIGHT);
        c.drawText(v, getWidth() - 12 * d, y + 12 * d, text);
        text.setTypeface(Typeface.SANS_SERIF); text.setTextAlign(Paint.Align.LEFT);
        return y + 18 * d;
    }

    float badges(Canvas c, float x, float y, float w, float d, int[] bits) {
        float cx = x, rowH = 22 * d;
        text.setTextSize(10 * d);
        for (int bit : bits) {
            String name = ThorAbilityBits.NAMES[bit];
            float tw = text.measureText(name) + 12 * d;
            if (cx + tw > x + w) { cx = x; y += rowH; }
            boolean on = ThorAbilityBits.has(snap.abilities, bit);
            fill.setColor(on ? 0xFF1F3D44 : CARD);
            rect.set(cx, y, cx + tw, y + 18 * d);
            c.drawRoundRect(rect, 8 * d, 8 * d, fill);
            text.setColor(on ? ON : DIM);
            c.drawText(name, cx + 6 * d, y + 13 * d, text);
            cx += tw + 6 * d;
        }
        return y + rowH;
    }

    float lane(Canvas c, float x, float y, float w, float d, String title, int[] bits) {
        int got = ThorAbilityBits.unlockedCount(snap.abilities, bits);
        text.setColor(TEXT); text.setTextSize(12 * d); text.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(title + "  " + got + "/" + bits.length, x, y + 12 * d, text);
        text.setTypeface(Typeface.SANS_SERIF);
        y += 18 * d;
        return badges(c, x, y, w, d, bits) + 4 * d;
    }

    static String formatTime(float seconds) {
        int s = Math.max(0, Math.round(seconds));
        int h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
    }

    static String difficultyName(int d) {
        switch (d) {
            case 0: return "Easy";
            case 1: return "Normal";
            case 2: return "Hard";
            case 3: return "One Life";
            default: return "Unknown";
        }
    }
}
