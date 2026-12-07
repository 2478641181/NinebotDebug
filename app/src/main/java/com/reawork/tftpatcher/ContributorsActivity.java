package com.reawork.tftpatcher;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Scrollable contributor page backed by the contributor resource arrays. */
public final class ContributorsActivity extends Activity {
    private static final int BACKGROUND = 0xFF050609;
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
        TextView back = text("‹", 32, 0xFFEE4B58);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("返回");
        back.setBackground(card(0xFF23161A, 0xFF583139, 14));
        back.setOnClickListener(view -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text("贡献人员", 22, TEXT);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(16), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(0, dp(20), 0, 0);
        String[] contributors = getResources().getStringArray(R.array.contributors);
        String[] roles = getResources().getStringArray(R.array.contributors_roles);
        for (int i = 0; i < contributors.length; i++) {
            LinearLayout person = new LinearLayout(this);
            person.setOrientation(LinearLayout.VERTICAL);
            person.setGravity(Gravity.CENTER_VERTICAL);
            person.setPadding(dp(18), dp(16), dp(18), dp(16));
            person.setMinimumHeight(dp(64));
            person.setBackground(card(0xFF0C0E13, 0xFF232731, 18));
            TextView name = text(contributors[i], 18, TEXT);
            name.setTypeface(null, Typeface.BOLD);
            person.addView(name, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            String role = i < roles.length ? roles[i] : "";
            if (role != null && !role.trim().isEmpty()) {
                TextView description = text(role.trim(), 13, 0xFF89919E);
                LinearLayout.LayoutParams roleParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                roleParams.topMargin = dp(6);
                person.addView(description, roleParams);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (names.getChildCount() > 0) params.topMargin = dp(10);
            names.addView(person, params);
        }
        scroll.addView(names);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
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
