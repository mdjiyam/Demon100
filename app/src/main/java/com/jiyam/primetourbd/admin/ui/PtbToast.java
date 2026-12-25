package com.jiyam.primetourbd.admin.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/** Styled success / error popup for the admin panel (replaces plain Android toasts). */
public final class PtbToast {

    private static View current;
    private static final String[] ERROR_WORDS = {
            "fail", "error", "invalid", "wrong", "incorrect", "cannot", "can't", "unable", "denied",
            "no permission", "required", "enter ", "select ", "must ", "not found", "empty",
            "missing", "try again", "not allowed", "suspended"
    };

    private PtbToast() {}

    public static void show(Context ctx, int resId) {
        if (ctx == null) return;
        show(ctx, ctx.getString(resId));
    }

    public static void show(Context ctx, CharSequence message) {
        if (ctx == null || message == null) return;
        String text = message.toString().trim();
        if (text.isEmpty()) return;

        Activity act = findActivity(ctx);
        if (act == null || act.isFinishing()) {
            Toast.makeText(ctx.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
            return;
        }
        final String lower = text.toLowerCase(Locale.ROOT);
        boolean err = false;
        boolean ok = lower.contains("success");
        for (String w : ok ? new String[0] : ERROR_WORDS) {
            if (lower.contains(w)) { err = true; break; }
        }
        final boolean error = err;
        final int accent = error ? Color.parseColor("#FF2D2D") : Color.parseColor("#22C55E");
        final float d = act.getResources().getDisplayMetrics().density;

        act.runOnUiThread(() -> {
            ViewGroup root = act.findViewById(android.R.id.content);
            if (root == null) return;
            if (current != null && current.getParent() instanceof ViewGroup) {
                ((ViewGroup) current.getParent()).removeView(current);
            }

            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            int padH = (int) (18 * d), padV = (int) (14 * d);
            card.setPadding(padH, padV, padH, padV);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(error ? Color.parseColor("#120708") : Color.parseColor("#07100C"));
            bg.setCornerRadius(22 * d);
            bg.setStroke((int) (1.5f * d), (accent & 0x00FFFFFF) | 0x8C000000);
            card.setBackground(bg);
            card.setElevation(12 * d);

            TextView icon = new TextView(act);
            icon.setText(error ? "\u2715" : "\u2713");
            icon.setTextColor(Color.BLACK);
            icon.setTypeface(Typeface.DEFAULT_BOLD);
            icon.setTextSize(15);
            icon.setGravity(Gravity.CENTER);
            GradientDrawable ib = new GradientDrawable();
            ib.setShape(GradientDrawable.OVAL);
            ib.setColor(accent);
            icon.setBackground(ib);
            int is = (int) (30 * d);
            card.addView(icon, new LinearLayout.LayoutParams(is, is));

            TextView tv = new TextView(act);
            tv.setText(text.toUpperCase(Locale.ROOT));
            tv.setTextColor(Color.parseColor("#EDEDED"));
            tv.setTextSize(13);
            tv.setLetterSpacing(0.05f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setMaxLines(3);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = (int) (14 * d);
            card.addView(tv, tlp);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.BOTTOM;
            lp.leftMargin = lp.rightMargin = (int) (16 * d);
            lp.bottomMargin = (int) (72 * d);
            root.addView(card, lp);
            current = card;

            card.setAlpha(0f);
            card.setTranslationY(60 * d);
            card.animate().alpha(1f).translationY(0f).setDuration(280).start();
            card.postDelayed(() -> card.animate().alpha(0f).translationY(30 * d).setDuration(260)
                    .withEndAction(() -> {
                        if (card.getParent() instanceof ViewGroup) {
                            ((ViewGroup) card.getParent()).removeView(card);
                        }
                        if (current == card) current = null;
                    }).start(), 2600);
        });
    }

    private static Activity findActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }
}
