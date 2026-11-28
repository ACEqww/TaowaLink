package com.taowalink.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small programmatic-UI toolkit: colors, dimensions, rounded surfaces and buttons. */
public final class Ui {
    public static final int BG = 0xFF0F1012;
    public static final int SURFACE = 0xFF1A1C20;
    public static final int SURFACE_2 = 0xFF22252B;
    public static final int INSET = 0xFF14161A;
    public static final int STROKE = 0xFF2E333B;
    public static final int TEXT = 0xFFF2F3F5;
    public static final int DIM = 0xFFA7AEB9;
    public static final int FAINT = 0xFF6C7480;
    public static final int ACCENT = 0xFF4C8DFF;
    public static final int TERRA = 0xFFD97757;
    public static final int GREEN = 0xFF4CD08A;
    public static final int RED = 0xFFFF6B6B;
    public static final int AMBER = 0xFFF0B45A;
    public static final int GRAY = 0xFF8A93A0;

    private Ui() {
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    public static Typeface bold() {
        return Typeface.create("sans-serif", Typeface.BOLD);
    }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = round(c, color, radiusDp);
        d.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(float radiusDp, int start, int end) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(radiusDp);
        return d;
    }

    public static Drawable ripple(Context c, Drawable content, float radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(c, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, mask);
    }

    public static Drawable rippleOnly(Context c, float radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(c, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x26FFFFFF), null, mask);
    }

    public static TextView text(Context c, CharSequence value, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(bold ? bold() : Typeface.create("sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(c, 4), 1.0f);
        return t;
    }

    public static TextView mono(Context c, CharSequence value, float sizeSp, int color, boolean bold) {
        TextView t = text(c, value, sizeSp, color, bold);
        t.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    public static TextView button(Context c, String label, int textColor, int fill, int stroke, float radiusDp, float textSizeSp) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        t.setTextColor(textColor);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        Drawable bg = stroke == 0
                ? round(c, fill, radiusDp)
                : roundStroke(c, fill, radiusDp, stroke, 1f);
        t.setBackground(ripple(c, bg, radiusDp));
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinWidth(0);
        t.setMinHeight(0);
        return t;
    }

    public static TextView primaryButton(Context c, String label) {
        return button(c, label, 0xFFFFFFFF, 0xFF3F7DE0, 0, 12f, 15.5f);
    }

    public static TextView outlineButton(Context c, String label) {
        return button(c, label, 0xFFDDE2EA, 0xFF191B1F, 0xFF343A44, 12f, 15.5f);
    }

    public static TextView chip(Context c, String label, int color) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        t.setTextColor(color);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        t.setBackground(round(c, withAlpha(color, 0x22), 999));
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 18);
        box.setPadding(p, p, p, p);
        box.setBackground(roundStroke(c, SURFACE, 18, STROKE, 1));
        return box;
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, int left, int top, int right, int bottom) {
        p.setMargins(left, top, right, bottom);
        return p;
    }

    public static View spacer(Context c, int widthDp, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(lp(dp(c, widthDp), dp(c, heightDp)));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(STROKE);
        v.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static void setEnabled(TextView v, boolean enabled) {
        v.setEnabled(enabled);
        v.setAlpha(enabled ? 1f : 0.42f);
        v.setClickable(enabled);
    }

    public static int colorWithAlpha(int color, float alpha) {
        int a = Math.round(Color.alpha(color) * alpha);
        return (color & 0x00FFFFFF) | (a << 24);
    }
}
