/* ThorMapTransform - world XY (Unity +Y up) to view XY (Android +Y down), with fit, pan and zoom.
 * Pure Java so the companion tests can run without the Android SDK.
 * GPL-3.0-or-later. */
package com.oriport.android;

public final class ThorMapTransform {
    public float minX, minY, maxX, maxY;
    public boolean empty = true;
    public float scale = 1f, panX, panY;
    public int viewW = 1, viewH = 1;
    public float pad = 16f;

    public void setView(int w, int h) {
        viewW = Math.max(1, w);
        viewH = Math.max(1, h);
    }

    /* Inclusive bounds of the given XY pairs. Empty or missing input leaves empty=true. */
    public void boundsOf(float[] xy, int count) {
        empty = true;
        minX = minY = Float.POSITIVE_INFINITY;
        maxX = maxY = Float.NEGATIVE_INFINITY;
        if (xy == null || count < 2) return;
        int n = Math.min(count, xy.length) & ~1;
        for (int i = 0; i < n; i += 2) include(xy[i], xy[i + 1]);
    }

    public void include(float x, float y) {
        if (Float.isNaN(x) || Float.isNaN(y) || Float.isInfinite(x) || Float.isInfinite(y)) return;
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        empty = false;
    }

    /* Fit the current bounds into the view, keeping aspect. Hidden-only / empty bounds use a unit square. */
    public void fit() {
        if (empty) {
            minX = -0.5f; minY = -0.5f; maxX = 0.5f; maxY = 0.5f;
        }
        float bw = Math.max(1e-3f, maxX - minX);
        float bh = Math.max(1e-3f, maxY - minY);
        float sx = (viewW - pad * 2f) / bw;
        float sy = (viewH - pad * 2f) / bh;
        scale = Math.max(0.01f, Math.min(sx, sy));
        panX = panY = 0f;
    }

    public void centerOn(float worldX, float worldY) {
        float[] p = toView(worldX, worldY);
        panX += viewW * 0.5f - p[0];
        panY += viewH * 0.5f - p[1];
    }

    public void zoomBy(float factor, float focusX, float focusY) {
        float next = clamp(scale * factor, 0.05f, 80f);
        float wx = toWorldX(focusX), wy = toWorldY(focusY);
        scale = next;
        float[] p = toView(wx, wy);
        panX += focusX - p[0];
        panY += focusY - p[1];
    }

    public void panBy(float dx, float dy) { panX += dx; panY += dy; }

    /* Unity +Y-up maps to Android +Y-down. */
    public float[] toView(float worldX, float worldY) {
        float cx = (minX + maxX) * 0.5f, cy = (minY + maxY) * 0.5f;
        float x = viewW * 0.5f + (worldX - cx) * scale + panX;
        float y = viewH * 0.5f - (worldY - cy) * scale + panY;
        return new float[]{x, y};
    }

    public float toWorldX(float viewX) {
        float cx = (minX + maxX) * 0.5f;
        return cx + (viewX - viewW * 0.5f - panX) / scale;
    }

    public float toWorldY(float viewY) {
        float cy = (minY + maxY) * 0.5f;
        return cy - (viewY - viewH * 0.5f - panY) / scale;
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
