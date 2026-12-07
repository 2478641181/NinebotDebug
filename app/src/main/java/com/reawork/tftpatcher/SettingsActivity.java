package com.reawork.tftpatcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Independent settings page; no vehicle connection or firmware operations. */
public final class SettingsActivity extends Activity {
    private static final int BACKGROUND = 0xFF050609;
    private static final int CARD = 0xFF0C0E13;
    private static final int BORDER = 0xFF232731;
    private static final int ACCENT = 0xFFEE4B58;
    private static final int TEXT = 0xFFE1E6ED;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setPadding(dp(16), dp(12), dp(16), dp(16));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("‹", 32, ACCENT);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("返回");
        back.setBackground(card(0xFF23161A, 0xFF583139, 14));
        back.setOnClickListener(view -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text("设置", 22, TEXT);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(16), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setPadding(0, dp(20), 0, 0);
        options.addView(option("贡献人员", "›", this::openContributors), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout about = option("关于", BuildConfig.VERSION_NAME + "  ›", this::showAbout);
        LinearLayout.LayoutParams aboutParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aboutParams.topMargin = dp(10);
        options.addView(about, aboutParams);
        scroll.addView(options);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    private LinearLayout option(String label, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(8), dp(18), dp(8));
        row.setMinimumHeight(dp(64));
        row.setBackground(card(CARD, BORDER, 18));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(label);
        TextView name = text(label, 16, TEXT);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView detail = text(value, 14, 0xFF848E9E);
        detail.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(detail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(view -> action.run());
        return row;
    }

    private void openContributors() {
        startActivity(new Intent(this, ContributorsActivity.class));
        overridePendingTransition(R.anim.settings_page_enter, R.anim.settings_page_exit);
    }

    private void showAbout() {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("关于")
                .setMessage("九号调试 " + BuildConfig.VERSION_NAME)
                .setPositiveButton("关闭", null)
                .show();
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(R.anim.settings_page_back_enter, R.anim.settings_page_back_exit);
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable card(int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setStroke(dp(1), stroke);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
