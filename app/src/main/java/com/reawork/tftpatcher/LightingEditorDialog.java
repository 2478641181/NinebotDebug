package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.CompletableFuture;

/** Custom editor for the three base lighting modes and independent power strobe. */
final class LightingEditorDialog extends Dialog {
    interface Actions {
        CompletableFuture<LightingProtocol.Settings> applyBase(LightingProtocol.State setting);
        void openPowerPeak();
    }

    private final int zone;
    private final Actions actions;
    private final TextView[] modeChips = new TextView[3];
    private final TextView message;
    private final TextView apply;
    private final LightingColorPanel colors;
    private int baseMode;
    private boolean busy;

    LightingEditorDialog(Context context, int zone, LightingProtocol.State base, Actions actions) {
        super(context);
        this.zone = zone;
        this.actions = actions;
        baseMode = base.mode;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = column();
        root.setPadding(dp(20), dp(18), dp(20), dp(12));
        root.setBackground(LightingColorPanel.background(0xFF0D131E, 0xFF344057, dp(24)));
        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(LightingProtocol.zoneName(zone), 20, 0xFFF2F6FF);
        title.setTypeface(null, Typeface.BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView close = button("关闭", false);
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(56), dp(48)));
        close.setOnClickListener(v -> { if (!busy) dismiss(); });
        root.addView(titleRow);
        TextView help = text("设置仅本次开机有效，关机后重置。", 11, 0xFFA0AEC4);
        help.setPadding(0, dp(4), 0, dp(10));
        root.addView(help);
        LinearLayout modes = new LinearLayout(context);
        for (int i = 0; i < modeChips.length; i++) {
            final int choice = i;
            TextView chip = button(LightingProtocol.modeName(i), false);
            modeChips[i] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1);
            lp.setMarginEnd(i == modeChips.length - 1 ? 0 : dp(5));
            modes.addView(chip, lp);
            chip.setOnClickListener(v -> {
                if (busy) return;
                baseMode = choice;
                refreshSelection();
            });
        }
        root.addView(modes);
        if (zone == LightingProtocol.RUNNING) {
            TextView powerPeak = button("功率爆闪  ›", false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
            lp.topMargin = dp(8);
            root.addView(powerPeak, lp);
            powerPeak.setOnClickListener(v -> { if (!busy) { dismiss(); actions.openPowerPeak(); } });
        }
        ScrollView scroll = new ScrollView(context);
        LinearLayout body = column();
        body.setPadding(0, dp(12), 0, dp(8));
        colors = new LightingColorPanel(context, base.rgb());
        body.addView(colors);
        TextView hint = text(zone == LightingProtocol.RUNNING
                ? "单色保留原厂功率变蓝；爆闪、呼吸使用所选颜色。"
                : "选择黑色可关闭本组灯。", 11, 0xFF8D9DB4);
        hint.setPadding(0, dp(8), 0, dp(4));
        body.addView(hint);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        message = text("调整后点击应用。", 11, 0xFF93A5BE);
        message.setPadding(0, dp(8), 0, dp(9));
        root.addView(message);
        apply = button("应用设置", true);
        root.addView(apply, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        apply.setOnClickListener(v -> { if (!busy) sendBase(); });
        TextView defaults = text("恢复默认", 12, 0xFF8FACD1);
        defaults.setGravity(Gravity.CENTER);
        defaults.setMinHeight(dp(48));
        root.addView(defaults);
        defaults.setOnClickListener(v -> {
            if (busy) return;
            LightingProtocol.State value = LightingProtocol.defaultState(zone);
            baseMode = value.mode;
            colors.setColor(value.rgb());
            refreshSelection();
            sendBase();
        });
        setContentView(root);
        setCanceledOnTouchOutside(false);
        refreshSelection();
    }

    @Override public void show() {
        super.show();
        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(getContext().getResources().getDisplayMetrics().widthPixels - dp(24), dp(480));
            int height = Math.min(getContext().getResources().getDisplayMetrics().heightPixels - dp(70), dp(820));
            window.setLayout(width, height);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void refreshSelection() {
        for (int i = 0; i < modeChips.length; i++) {
            boolean selected = i == baseMode;
            modeChips[i].setTextColor(selected ? 0xFFF7E9FF : 0xFFAFBDD2);
            modeChips[i].setBackground(LightingColorPanel.background(selected ? 0xFF513066 : 0xFF182131,
                    selected ? 0xFFD193E8 : 0xFF2B3A51, dp(13)));
        }
    }

    private void sendBase() {
        try {
            int color = colors.selectedColor();
            setBusy(true);
            actions.applyBase(new LightingProtocol.State(zone, baseMode, Color.red(color), Color.green(color), Color.blue(color)))
                    .whenComplete((settings, error) -> message.post(() -> {
                        setBusy(false);
                        if (error != null) { fail(error); return; }
                        LightingProtocol.State state = settings.state(zone);
                        baseMode = state.mode;
                        colors.setColor(state.rgb());
                        message.setText("已应用。");
                        refreshSelection();
                    }));
        } catch (IllegalArgumentException error) { message.setText(error.getMessage()); }
    }

    private void setBusy(boolean value) {
        busy = value;
        setCancelable(!value);
        apply.setEnabled(!value);
        apply.setAlpha(value ? .45f : 1);
        if (value) message.setText("正在应用…");
    }

    private void fail(Throwable error) {
        while (error.getCause() != null) error = error.getCause();
        message.setText("设置未确认：" + (error.getMessage() == null ? "连接失败" : error.getMessage()));
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private TextView button(String label, boolean accent) {
        TextView view = text(label, 14, accent ? 0xFFFDEEFF : 0xFFC0CEE1);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(null, Typeface.BOLD);
        view.setClickable(true);
        view.setFocusable(true);
        view.setBackground(LightingColorPanel.background(accent ? 0xFF793C92 : 0xFF1A2536,
                accent ? 0xFFB578D0 : 0xFF34455E, dp(13)));
        return view;
    }

    private int dp(float value) { return Math.round(value * getContext().getResources().getDisplayMetrics().density); }
}
