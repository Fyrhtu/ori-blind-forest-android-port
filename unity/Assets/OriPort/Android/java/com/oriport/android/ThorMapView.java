/* ThorMapView - live vector area map drawn from CageStructureTool triangles. No game art.
 * Fog: Hidden faces are omitted; Discovered is dim slate-blue; Visited is brighter blue-teal.
 * Touch: drag to pan, pinch to zoom. Buttons: zoom, Center on Ori, Current Area / All Areas.
 * GPL-3.0-or-later. */
package com.oriport.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

public class ThorMapView extends View {
    static final int BG = 0xFF0C1016, TEXT = 0xFFECEFF4, DIM = 0xFF9AA3B2;
    static final int DISC_FILL = 0x66344A66, DISC_LINE = 0xAA6B86A8;
    static final int VIS_FILL = 0xCC1F7A86, VIS_LINE = 0xFF7EE0D6;
    static final int ORI = 0xFFF4F7FB, SOUL = 0xFFFFC857;

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final ThorMapTransform xf = new ThorMapTransform();
    final ScaleGestureDetector pinch;

    ThorCompanionBridge.MapGeometrySnapshot geometry = new ThorCompanionBridge.MapGeometrySnapshot(new ThorCompanionBridge.AreaGeom[0]);
    ThorCompanionBridge.DynamicGameSnapshot snap = ThorCompanionBridge.DynamicGameSnapshot.waiting();
    boolean allAreas, followOri = true, fitted;
    float lastX, lastY;
    int pointers;

    public ThorMapView(Context c) {
        super(c);
        setBackgroundColor(BG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.SANS_SERIF);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                followOri = false;
                xf.zoomBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                invalidate();
                return true;
            }
        });
    }

    public void setGeometry(ThorCompanionBridge.MapGeometrySnapshot g) {
        geometry = g == null ? new ThorCompanionBridge.MapGeometrySnapshot(new ThorCompanionBridge.AreaGeom[0]) : g;
        fitted = false;
        invalidate();
    }

    public void setSnapshot(ThorCompanionBridge.DynamicGameSnapshot s) {
        snap = s == null ? ThorCompanionBridge.DynamicGameSnapshot.waiting() : s;
        if (followOri && snap.oriActive) {
            ensureFit();
            xf.centerOn(snap.oriX, snap.oriY);
        }
        invalidate();
    }

    public void centerOnOri() {
        followOri = true;
        ensureFit();
        if (snap.oriActive) xf.centerOn(snap.oriX, snap.oriY);
        invalidate();
    }

    public void toggleAreas() { allAreas = !allAreas; fitted = false; followOri = true; invalidate(); }
    public boolean showingAllAreas() { return allAreas; }
    public void zoomIn() { xf.zoomBy(1.25f, getWidth() * 0.5f, getHeight() * 0.5f); followOri = false; invalidate(); }
    public void zoomOut() { xf.zoomBy(0.8f, getWidth() * 0.5f, getHeight() * 0.5f); followOri = false; invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        xf.setView(w, h);
        fitted = false;
    }

    void ensureFit() {
        if (fitted && xf.viewW == getWidth() && xf.viewH == getHeight()) return;
        xf.setView(getWidth(), getHeight());
        collectBounds();
        xf.fit();
        fitted = true;
        if (snap.oriActive) xf.centerOn(snap.oriX, snap.oriY);
    }

    void collectBounds() {
        xf.empty = true;
        xf.minX = xf.minY = Float.POSITIVE_INFINITY;
        xf.maxX = xf.maxY = Float.NEGATIVE_INFINITY;
        int faceAt = 0;
        ThorCompanionBridge.AreaGeom[] areas = geometry.areas;
        for (int a = 0; a < areas.length; a++) {
            boolean use = allAreas || snap.currentAreaIndex < 0 || a == snap.currentAreaIndex;
            ThorCompanionBridge.FaceGeom[] faces = areas[a].faces;
            for (int f = 0; f < faces.length; f++, faceAt++) {
                byte state = faceState(faceAt);
                if (!use || state == ThorCompanionBridge.HIDDEN) continue;
                float[] xy = faces[f].xy;
                for (int i = 0; i + 1 < xy.length; i += 2) xf.include(xy[i], xy[i + 1]);
            }
        }
        if (snap.oriActive) xf.include(snap.oriX, snap.oriY);
        if (snap.soulActive) xf.include(snap.soulX, snap.soulY);
    }

    byte faceState(int index) {
        byte[] s = snap.faceStates;
        return s != null && index >= 0 && index < s.length ? s[index] : ThorCompanionBridge.HIDDEN;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!snap.gameplayActive) {
            text.setColor(DIM);
            text.setTextSize(sp(16));
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("Waiting for Ori gameplay...", getWidth() * 0.5f, getHeight() * 0.5f, text);
            return;
        }
        ensureFit();
        int faceAt = 0;
        ThorCompanionBridge.AreaGeom[] areas = geometry.areas;
        for (int a = 0; a < areas.length; a++) {
            boolean use = allAreas || snap.currentAreaIndex < 0 || a == snap.currentAreaIndex;
            ThorCompanionBridge.FaceGeom[] faces = areas[a].faces;
            for (int f = 0; f < faces.length; f++, faceAt++) {
                byte state = faceState(faceAt);
                if (!use || state == ThorCompanionBridge.HIDDEN) continue;
                drawFace(c, faces[f].xy, state);
            }
        }
        for (ThorCompanionBridge.MapIcon icon : snap.icons) drawIcon(c, icon);
        if (snap.soulActive) drawSoul(c, snap.soulX, snap.soulY);
        if (snap.oriActive) drawOri(c, snap.oriX, snap.oriY, snap.faceLeft);

        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(sp(12));
        text.setColor(DIM);
        String area = snap.currentAreaName.length() == 0 ? "Unknown area" : snap.currentAreaName;
        c.drawText(area + (allAreas ? "  ·  all areas" : "  ·  current area"), dp(10), dp(18), text);
    }

    void drawFace(Canvas c, float[] xy, byte state) {
        if (xy == null || xy.length < 6) return;
        boolean visited = state == ThorCompanionBridge.VISITED;
        fill.setColor(visited ? VIS_FILL : DISC_FILL);
        stroke.setColor(visited ? VIS_LINE : DISC_LINE);
        stroke.setStrokeWidth(visited ? dp(1.6f) : dp(1f));
        for (int i = 0; i + 5 < xy.length; i += 6) {
            path.reset();
            float[] a = xf.toView(xy[i], xy[i + 1]);
            float[] b = xf.toView(xy[i + 2], xy[i + 3]);
            float[] d = xf.toView(xy[i + 4], xy[i + 5]);
            path.moveTo(a[0], a[1]);
            path.lineTo(b[0], b[1]);
            path.lineTo(d[0], d[1]);
            path.close();
            c.drawPath(path, fill);
            c.drawPath(path, stroke);
        }
    }

    void drawIcon(Canvas c, ThorCompanionBridge.MapIcon icon) {
        float[] p = xf.toView(icon.x, icon.y);
        float r = dp(icon.collected ? 4.5f : 6.5f);
        int col = iconColor(icon.kind);
        if (icon.collected) col = (col & 0x00FFFFFF) | 0x66000000;
        fill.setColor(col);
        stroke.setColor(icon.collected ? 0x668890A0 : 0xEEFFFFFF);
        stroke.setStrokeWidth(dp(1.2f));
        switch (icon.kind) {
            case ThorCompanionBridge.ICON_SAVE:
                c.drawCircle(p[0], p[1], r, fill); c.drawCircle(p[0], p[1], r, stroke); break;
            case ThorCompanionBridge.ICON_HEALTH:
                path.reset();
                path.moveTo(p[0], p[1] + r);
                path.cubicTo(p[0] - r * 1.4f, p[1] + r * 0.1f, p[0] - r, p[1] - r, p[0], p[1] - r * 0.3f);
                path.cubicTo(p[0] + r, p[1] - r, p[0] + r * 1.4f, p[1] + r * 0.1f, p[0], p[1] + r);
                c.drawPath(path, fill); break;
            case ThorCompanionBridge.ICON_ENERGY:
                c.drawRect(p[0] - r * 0.7f, p[1] - r, p[0] + r * 0.7f, p[1] + r, fill); break;
            case ThorCompanionBridge.ICON_ABILITY:
                path.reset();
                path.moveTo(p[0], p[1] - r); path.lineTo(p[0] + r, p[1]);
                path.lineTo(p[0], p[1] + r); path.lineTo(p[0] - r, p[1]); path.close();
                c.drawPath(path, fill); break;
            case ThorCompanionBridge.ICON_KEYSTONE:
                c.drawRect(p[0] - r, p[1] - r, p[0] + r, p[1] + r, fill);
                c.drawRect(p[0] - r, p[1] - r, p[0] + r, p[1] + r, stroke); break;
            case ThorCompanionBridge.ICON_MAPSTONE:
            case ThorCompanionBridge.ICON_MAPSTONE_PICKUP:
                path.reset();
                path.moveTo(p[0], p[1] - r); path.lineTo(p[0] + r, p[1] + r * 0.7f);
                path.lineTo(p[0] - r, p[1] + r * 0.7f); path.close();
                c.drawPath(path, fill); break;
            case ThorCompanionBridge.ICON_DOOR:
                c.drawRect(p[0] - r * 0.6f, p[1] - r, p[0] + r * 0.6f, p[1] + r, stroke);
                c.drawCircle(p[0] + r * 0.25f, p[1], dp(1.4f), fill); break;
            case ThorCompanionBridge.ICON_BREAKABLE_WALL:
                c.drawLine(p[0] - r, p[1] - r, p[0] + r, p[1] + r, stroke);
                c.drawLine(p[0] + r, p[1] - r, p[0] - r, p[1] + r, stroke); break;
            case ThorCompanionBridge.ICON_STOMPABLE_FLOOR:
                c.drawLine(p[0] - r, p[1], p[0] + r, p[1], stroke);
                c.drawLine(p[0], p[1] - r, p[0], p[1] + r * 0.2f, stroke); break;
            default:
                c.drawCircle(p[0], p[1], r * 0.7f, fill); break;
        }
        if (icon.collected) {
            stroke.setColor(0xCCFFFFFF);
            c.drawLine(p[0] - r, p[1] + r, p[0] + r, p[1] - r, stroke);
        }
    }

    static int iconColor(int kind) {
        switch (kind) {
            case ThorCompanionBridge.ICON_SAVE: return 0xFF7CDB8A;
            case ThorCompanionBridge.ICON_HEALTH: return 0xFFE85D6A;
            case ThorCompanionBridge.ICON_ENERGY: return 0xFF5BA8FF;
            case ThorCompanionBridge.ICON_ABILITY: return 0xFFD4A0FF;
            case ThorCompanionBridge.ICON_KEYSTONE: return 0xFFE8C36A;
            case ThorCompanionBridge.ICON_MAPSTONE:
            case ThorCompanionBridge.ICON_MAPSTONE_PICKUP: return 0xFF6AD0E8;
            case ThorCompanionBridge.ICON_DOOR: return 0xFFC9B48A;
            case ThorCompanionBridge.ICON_BREAKABLE_WALL: return 0xFFD08A5A;
            case ThorCompanionBridge.ICON_STOMPABLE_FLOOR: return 0xFFB0B8C4;
            default: return 0xFF9AA3B2;
        }
    }

    void drawOri(Canvas c, float x, float y, boolean faceLeft) {
        float[] p = xf.toView(x, y);
        float r = dp(8);
        path.reset();
        if (faceLeft) {
            path.moveTo(p[0] - r, p[1]);
            path.lineTo(p[0] + r * 0.7f, p[1] - r * 0.7f);
            path.lineTo(p[0] + r * 0.7f, p[1] + r * 0.7f);
        } else {
            path.moveTo(p[0] + r, p[1]);
            path.lineTo(p[0] - r * 0.7f, p[1] - r * 0.7f);
            path.lineTo(p[0] - r * 0.7f, p[1] + r * 0.7f);
        }
        path.close();
        fill.setColor(ORI);
        c.drawPath(path, fill);
        stroke.setColor(0xFF1B2430);
        stroke.setStrokeWidth(dp(1.2f));
        c.drawPath(path, stroke);
    }

    void drawSoul(Canvas c, float x, float y) {
        float[] p = xf.toView(x, y);
        fill.setColor(SOUL);
        c.drawCircle(p[0], p[1], dp(5), fill);
        stroke.setColor(0xFFFFF1C2);
        stroke.setStrokeWidth(dp(1.4f));
        c.drawCircle(p[0], p[1], dp(8), stroke);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX(); lastY = e.getY(); pointers = 1; return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                pointers = e.getPointerCount(); return true;
            case MotionEvent.ACTION_MOVE:
                if (!pinch.isInProgress() && pointers == 1) {
                    followOri = false;
                    xf.panBy(e.getX() - lastX, e.getY() - lastY);
                    invalidate();
                }
                lastX = e.getX(); lastY = e.getY();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pointers = 0; return true;
            case MotionEvent.ACTION_POINTER_UP:
                pointers = Math.max(0, e.getPointerCount() - 1); return true;
        }
        return super.onTouchEvent(e);
    }

    float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }
}
