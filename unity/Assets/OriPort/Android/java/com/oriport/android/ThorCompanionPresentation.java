/* ThorCompanionPresentation - bottom-screen companion: header + Split | Map | Stats.
 * Default Split puts the live map on the left (~60%) and stats on the right (~40%).
 * GPL-3.0-or-later. */
package com.oriport.android;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

public class ThorCompanionPresentation extends Presentation implements ThorCompanionBridge.Listener {
    static final int BG = 0xFF101318, CARD = 0xFF1B2029, TEXT = 0xFFECEFF4, DIM = 0xFF9AA3B2, ACCENT = 0xFF3B82F6;
    static final int MODE_SPLIT = 0, MODE_MAP = 1, MODE_STATS = 2;

    ThorMapView map;
    ThorStatsView stats;
    LinearLayout body, mapCol, statsCol;
    Button splitBtn, mapBtn, statsBtn, areaBtn;
    ScrollView statsScroll;
    int mode = MODE_SPLIT;

    public ThorCompanionPresentation(Context outer, Display display) {
        super(outer, display);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(getContext());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(CARD);
        header.setPadding(dp(10), dp(6), dp(10), dp(6));

        android.widget.TextView title = new android.widget.TextView(getContext());
        title.setText("Ori companion");
        title.setTextColor(TEXT);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        splitBtn = modeButton("Split");
        mapBtn = modeButton("Map");
        statsBtn = modeButton("Stats");
        splitBtn.setOnClickListener(v -> setMode(MODE_SPLIT));
        mapBtn.setOnClickListener(v -> setMode(MODE_MAP));
        statsBtn.setOnClickListener(v -> setMode(MODE_STATS));
        header.addView(splitBtn);
        header.addView(mapBtn);
        header.addView(statsBtn);
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        body = new LinearLayout(getContext());
        body.setOrientation(LinearLayout.HORIZONTAL);
        map = new ThorMapView(getContext());
        stats = new ThorStatsView(getContext());
        statsScroll = new ScrollView(getContext());
        statsScroll.addView(stats, new ScrollView.LayoutParams(-1, -2));
        stats.setMinimumHeight(dp(720));

        mapCol = new LinearLayout(getContext());
        mapCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tools = new LinearLayout(getContext());
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setPadding(dp(6), dp(4), dp(6), dp(4));
        tools.addView(toolButton("−", v -> map.zoomOut()));
        tools.addView(toolButton("+", v -> map.zoomIn()));
        tools.addView(toolButton("Center on Ori", v -> map.centerOnOri()));
        areaBtn = toolButton("Current Area", v -> {
            map.toggleAreas();
            areaBtn.setText(map.showingAllAreas() ? "All Areas" : "Current Area");
        });
        tools.addView(areaBtn);
        mapCol.addView(tools, new LinearLayout.LayoutParams(-1, -2));
        mapCol.addView(map, new LinearLayout.LayoutParams(-1, 0, 1));

        statsCol = new LinearLayout(getContext());
        statsCol.setOrientation(LinearLayout.VERTICAL);
        statsCol.addView(statsScroll, new LinearLayout.LayoutParams(-1, -1));

        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        setMode(MODE_SPLIT);

        ThorCompanionBridge.setListener(this);
        map.setGeometry(ThorCompanionBridge.geometry());
        map.setSnapshot(ThorCompanionBridge.snapshot());
        stats.setSnapshot(ThorCompanionBridge.snapshot());
    }

    @Override protected void onStop() {
        if (ThorCompanionBridge.snapshot() != null) ThorCompanionBridge.setListener(null);
        super.onStop();
    }

    @Override public void onMapGeometry(ThorCompanionBridge.MapGeometrySnapshot geometry) {
        if (map != null) map.setGeometry(geometry);
    }

    @Override public void onDynamicSnapshot(ThorCompanionBridge.DynamicGameSnapshot snapshot) {
        if (map != null) map.setSnapshot(snapshot);
        if (stats != null) stats.setSnapshot(snapshot);
    }

    void setMode(int next) {
        mode = next;
        body.removeAllViews();
        paintMode(splitBtn, mode == MODE_SPLIT);
        paintMode(mapBtn, mode == MODE_MAP);
        paintMode(statsBtn, mode == MODE_STATS);
        if (mode == MODE_SPLIT) {
            body.setOrientation(LinearLayout.HORIZONTAL);
            body.addView(mapCol, new LinearLayout.LayoutParams(0, -1, 60));
            body.addView(statsCol, new LinearLayout.LayoutParams(0, -1, 40));
        } else if (mode == MODE_MAP) {
            body.setOrientation(LinearLayout.VERTICAL);
            body.addView(mapCol, new LinearLayout.LayoutParams(-1, -1));
        } else {
            body.setOrientation(LinearLayout.VERTICAL);
            body.addView(statsCol, new LinearLayout.LayoutParams(-1, -1));
        }
    }

    Button modeButton(String label) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMargins(dp(4), 0, 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    Button toolButton(String label, View.OnClickListener click) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(TEXT);
        b.setBackgroundColor(CARD);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
        lp.setMargins(0, 0, dp(4), 0);
        b.setLayoutParams(lp);
        return b;
    }

    void paintMode(Button b, boolean on) {
        b.setTextColor(on ? Color.WHITE : DIM);
        b.setBackgroundColor(on ? ACCENT : CARD);
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
