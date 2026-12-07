package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Custom diagnostic panel. Packet age is distinct from unknown vehicle source age. */
final class PowerDiagnosticDialog extends Dialog {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PowerDiagnosticPoller<PowerDiagnosticProtocol.Sample> poller;
    private final TextView value;
    private final TextView state;
    private final TextView detail;
    private final TextView timing;
    private final TextView toggle;
    private long lastSuccessAt;
    private String lastSuccessWall = "尚无回执";
    private boolean dismissed;
    private boolean latestFailed;
    private PowerDiagnosticProtocol.Sample latest;

    private final Runnable ageRefresh = new Runnable() {
        @Override public void run() {
            if (dismissed) return;
            renderAge();
            handler.postDelayed(this, 250);
        }
    };

    PowerDiagnosticDialog(Context context, PowerDiagnosticPoller.Reader<PowerDiagnosticProtocol.Sample> reader) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = column();
        root.setPadding(dp(20), dp(18), dp(20), dp(16));
        root.setBackground(LightingColorPanel.background(0xFF0D131E, 0xFF344057, dp(24)));
        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("实时功率诊断", 21, 0xFFF2F6FF);
        title.setTypeface(null, Typeface.BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView close = button("关闭");
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(58), dp(48)));
        close.setOnClickListener(v -> dismiss());
        root.addView(titleRow);
        ScrollView scroll = new ScrollView(context);
        LinearLayout body = column();
        TextView label = text("当前功率 raw · 未标定瓦数", 13, 0xFFA8BBD6);
        label.setPadding(0, dp(12), 0, 0);
        body.addView(label);
        value = text("—", 46, 0xFFF2F6FF);
        value.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        value.setPadding(0, dp(8), 0, dp(4));
        body.addView(value);
        state = text("尚未开始读取", 14, 0xFFFFCF84);
        body.addView(state);
        timing = text("", 12, 0xFF9CAEC6);
        timing.setPadding(0, dp(12), 0, dp(12));
        body.addView(timing);
        LinearLayout details = column();
        details.setVisibility(View.GONE);
        TextView more = button("详细数据  ›");
        body.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        more.setOnClickListener(v -> {
            boolean open = details.getVisibility() != View.VISIBLE;
            details.setVisibility(open ? View.VISIBLE : View.GONE);
            more.setText(open ? "收起  ⌃" : "详细数据  ›");
        });
        detail = text("车速字段：—\n功率 / 车速比值：—", 12, 0xFFB4C7E0);
        detail.setTypeface(Typeface.MONOSPACE);
        detail.setPadding(0, dp(16), 0, dp(8));
        detail.setTextIsSelectable(true);
        details.addView(detail);
        body.addView(details);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        toggle = button("开始实时读取");
        root.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        setContentView(root);
        setCanceledOnTouchOutside(false);
        poller = new PowerDiagnosticPoller<>((action, delay) -> {
            handler.postDelayed(action, delay);
            return () -> handler.removeCallbacks(action);
        }, reader, new PowerDiagnosticPoller.Listener<PowerDiagnosticProtocol.Sample>() {
            @Override public void onSample(PowerDiagnosticProtocol.Sample sample) { receive(sample); }
            @Override public void onError(Throwable error) { failed(error); }
            @Override public void onRunningChanged(boolean running) {
                toggle.setText(running ? "暂停读取" : "继续读取");
                if (!running) { value.setText("—"); state.setText("已暂停 · 显示上次数值"); renderDetail(true); }
                else state.setText("正在读取…");
                renderAge();
            }
        });
        toggle.setOnClickListener(v -> { if (poller.isRunning()) poller.pause(); else poller.start(); });
    }

    @Override public void show() {
        super.show();
        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels - dp(24), dp(500)),
                    Math.min(getContext().getResources().getDisplayMetrics().heightPixels - dp(70), dp(820)));
        }
        handler.post(ageRefresh);
    }

    @Override public void dismiss() {
        if (!dismissed) {
            dismissed = true;
            poller.close();
            handler.removeCallbacksAndMessages(null);
        }
        super.dismiss();
    }

    void connectionStopped(String reason) {
        if (dismissed) return;
        poller.pause();
        toggle.setEnabled(false);
        toggle.setAlpha(.45f);
        toggle.setText("已断开");
        value.setText("—");
        state.setText("已停止：" + reason);
        renderDetail(true);
    }

    private void receive(PowerDiagnosticProtocol.Sample sample) {
        latest = sample;
        latestFailed = false;
        lastSuccessAt = SystemClock.elapsedRealtime();
        lastSuccessWall = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(new Date());
        value.setText(sample.rawValid() ? sample.rawText() : "—");
        state.setText(sample.rawValid() ? "已更新" : "功率 raw 不可用");
        renderDetail(false);
        renderAge();
    }

    private void failed(Throwable error) {
        latestFailed = true;
        while (error.getCause() != null) error = error.getCause();
        value.setText("—");
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        state.setText("读取失败：" + message);
        renderDetail(true);
        renderAge();
    }

    private void renderAge() {
        if (timing == null || poller == null) return;
        long age = lastSuccessAt == 0 ? -1 : SystemClock.elapsedRealtime() - lastSuccessAt;
        timing.setText("上次回执 " + lastSuccessWall + (age < 0 ? "" : String.format(Locale.getDefault(), " · %.1f 秒前", age / 1000.0)));
        if (poller.isRunning() && age > 2500 && !latestFailed && latest != null) {
            value.setText("—");
            state.setText("回执已过期 · 等待新的读取结果");
            renderDetail(true);
        }
    }

    private void renderDetail(boolean historical) {
        if (latest == null) return;
        detail.setText((historical ? "上次数值\n" : "")
                + "车速字段：" + latest.divisorText() + "\n功率 / 车速比值：" + latest.normalizedText());
    }

    private LinearLayout column() { LinearLayout result = new LinearLayout(getContext()); result.setOrientation(LinearLayout.VERTICAL); return result; }
    private TextView text(String content, int size, int color) { TextView view = new TextView(getContext()); view.setText(content); view.setTextSize(size); view.setTextColor(color); return view; }
    private TextView button(String content) { TextView view = text(content, 14, Color.WHITE); view.setGravity(Gravity.CENTER); view.setBackground(LightingColorPanel.background(0xFF25354E, 0xFF516B91, dp(12))); return view; }
    private int dp(int value) { return Math.round(value * getContext().getResources().getDisplayMetrics().density); }
}
