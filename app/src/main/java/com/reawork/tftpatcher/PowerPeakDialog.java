package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Independent custom editor; the learned peak and all settings live only in firmware RAM. */
final class PowerPeakDialog extends Dialog {
    interface Actions {
        CompletableFuture<PowerPeakProtocol.Snapshot> read();
        CompletableFuture<PowerPeakProtocol.Snapshot> apply(PowerPeakProtocol.Settings value);
        CompletableFuture<PowerPeakProtocol.Snapshot> clearPeak();
    }

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Actions actions;
    private final PowerDiagnosticPoller<PowerPeakProtocol.Snapshot> poller;
    private final TextView percent,readout,state,message,toggle,enabledChoice;
    private final EditText threshold;
    private final LightingColorPanel colors;
    private final List<TextView> controls=new ArrayList<>();
    private boolean busy,dismissed,connected=true;
    private boolean editedEnabled;
    private long lastResponse;

    private final Runnable ageRefresh=new Runnable() {
        @Override public void run() {
            if(dismissed)return;
            if(lastResponse!=0 && SystemClock.elapsedRealtime()-lastResponse>2500) {
                percent.setText("—");
                state.setText("回执已过期 · 等待更新");
            }
            handler.postDelayed(this,250);
        }
    };

    PowerPeakDialog(Context context,PowerPeakProtocol.Snapshot initial,Actions actions) {
        super(context);this.actions=actions;editedEnabled=initial.settings.enabled;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=column();root.setPadding(dp(20),dp(16),dp(20),dp(14));
        root.setBackground(LightingColorPanel.background(0xFF0D131E,0xFF344057,dp(24)));
        LinearLayout titleRow=new LinearLayout(context);titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("功率爆闪",20,0xFFF2F6FF);title.setTypeface(null,Typeface.BOLD);
        titleRow.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView close=button("关闭",false);titleRow.addView(close,new LinearLayout.LayoutParams(dp(54),dp(48)));
        close.setOnClickListener(v->dismiss());root.addView(titleRow);
        ScrollView scroll=new ScrollView(context);LinearLayout body=column();
        body.addView(text("相对本次开机峰值",12,0xFFA8BBD6));
        percent=text("—",44,0xFFFFB0D1);percent.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);body.addView(percent);
        state=text("",12,0xFFFFCF84);state.setPadding(0,dp(3),0,dp(6));body.addView(state);
        readout=text("",12,0xFFB4C7E0);readout.setTypeface(Typeface.MONOSPACE);readout.setTextIsSelectable(true);body.addView(readout);
        TextView resetNote=text("相对正 raw 峰值，非额定功率；关机后设置与峰值重置。",11,0xFF95A9C6);
        resetNote.setPadding(0,dp(6),0,dp(10));body.addView(resetNote);
        LinearLayout ruleRow=new LinearLayout(context);ruleRow.setGravity(Gravity.CENTER_VERTICAL);
        ruleRow.addView(text("功率爆闪",14,0xFFE3EBF8),new LinearLayout.LayoutParams(0,dp(48),1));
        enabledChoice=button("",false);controls.add(enabledChoice);ruleRow.addView(enabledChoice,new LinearLayout.LayoutParams(dp(92),dp(48)));body.addView(ruleRow);
        enabledChoice.setOnClickListener(v->{if(!busy&&connected){editedEnabled=!editedEnabled;refreshEnabledChoice();}});
        LinearLayout thresholdRow=new LinearLayout(context);thresholdRow.setGravity(Gravity.CENTER_VERTICAL);
        thresholdRow.addView(text("触发阈值",14,0xFFE3EBF8),new LinearLayout.LayoutParams(0,dp(48),1));
        TextView minus=button("−",false);controls.add(minus);thresholdRow.addView(minus,new LinearLayout.LayoutParams(dp(48),dp(48)));
        threshold=new EditText(context);threshold.setInputType(InputType.TYPE_CLASS_NUMBER);threshold.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        threshold.setSingleLine(true);threshold.setSelectAllOnFocus(true);threshold.setTextColor(Color.WHITE);threshold.setTextSize(17);threshold.setGravity(Gravity.CENTER);threshold.setPadding(0,0,0,0);
        threshold.setContentDescription("功率相对峰值阈值百分比，0 到 100");
        threshold.setBackground(LightingColorPanel.background(0xFF182233,0xFF3B506C,dp(10)));
        LinearLayout.LayoutParams inputLp=new LinearLayout.LayoutParams(dp(52),dp(48));inputLp.setMargins(dp(4),0,dp(4),0);thresholdRow.addView(threshold,inputLp);
        TextView plus=button("+",false);controls.add(plus);thresholdRow.addView(plus,new LinearLayout.LayoutParams(dp(48),dp(48)));thresholdRow.addView(text(" %",14,0xFFB9C8DC));body.addView(thresholdRow);
        minus.setOnClickListener(v->adjustThreshold(-1));plus.setOnClickListener(v->adjustThreshold(1));
        TextView ruleHint=text("超过阈值时等间隔闪烁，回落后恢复普通灯。",11,0xFF95A9C6);ruleHint.setPadding(0,dp(5),0,dp(5));body.addView(ruleHint);
        TextView colorLabel=text("爆闪颜色",13,0xFFE3EBF8);colorLabel.setPadding(0,dp(10),0,dp(7));body.addView(colorLabel);
        colors=new LightingColorPanel(context,initial.settings.rgb());body.addView(colors);
        LinearLayout details=column();details.setVisibility(View.GONE);
        TextView more=button("更多  ›",false);body.addView(more,spaced(48));
        more.setOnClickListener(v->{boolean open=details.getVisibility()!=View.VISIBLE;details.setVisibility(open?View.VISIBLE:View.GONE);more.setText(open?"收起  ⌃":"更多  ›");});
        toggle=button("暂停读取",false);details.addView(toggle,spaced(48));
        TextView clear=button("清除峰值，重新学习",false);
        controls.add(clear);details.addView(clear,spaced(48));
        clear.setOnClickListener(v->exclusive(actions::clearPeak,false,"峰值已清除，配置保留。"));
        body.addView(details);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        message=text("调整后点击应用。",11,0xFF9CAEC6);message.setPadding(0,dp(8),0,dp(8));root.addView(message);
        TextView apply=button("应用设置",true);controls.add(apply);root.addView(apply,full(48));apply.setOnClickListener(v->applyEdited(editedEnabled));
        setContentView(root);setCanceledOnTouchOutside(false);
        poller=new PowerDiagnosticPoller<>((action,delay)->{handler.postDelayed(action,delay);return ()->handler.removeCallbacks(action);},actions::read,
                new PowerDiagnosticPoller.Listener<PowerPeakProtocol.Snapshot>() {
                    public void onSample(PowerPeakProtocol.Snapshot sample){receive(sample,false);}
                    public void onError(Throwable error){percent.setText("—");state.setText("读取失败 · 上次值仅供参考");message.setText(safeMessage(error));}
                    public void onRunningChanged(boolean running){toggle.setText(running?"暂停读取":"继续读取");if(!running){percent.setText("—");state.setText("已暂停 · 显示上次数值");}}
                });
        toggle.setOnClickListener(v->{if(busy||!connected)return;if(poller.isRunning())poller.pause();else poller.start();});
        receive(initial,true);
    }

    @Override public void show(){super.show();Window window=getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels-dp(24),dp(500)),Math.min(getContext().getResources().getDisplayMetrics().heightPixels-dp(70),dp(840)));window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}handler.post(ageRefresh);poller.start();}
    @Override public void dismiss(){if(!dismissed){dismissed=true;poller.close();handler.removeCallbacksAndMessages(null);}super.dismiss();}
    void connectionStopped(String reason){if(dismissed)return;connected=false;poller.pause();setBusy(false);toggle.setEnabled(false);toggle.setText("已断开，请重新连接");percent.setText("—");state.setText("已断开 · 显示上次数值");message.setText(reason);}

    private void receive(PowerPeakProtocol.Snapshot sample,boolean updateEditor){
        lastResponse=SystemClock.elapsedRealtime();percent.setText(sample.percentText());
        readout.setText("raw "+sample.rawText()+"  /  峰值 "+sample.peakText());
        String current=sample.settings.enabled?"已启用":"未启用";
        state.setText(current+" · "+(!sample.sampled()?"等待取样":sample.thresholdMet()?"超过阈值":sample.percentValid()?"未超过阈值":sample.rawValid()&&sample.raw<0?"负 raw 不触发":"相对值不可用"));
        if(updateEditor){editedEnabled=sample.settings.enabled;refreshEnabledChoice();threshold.setText(Integer.toString(sample.settings.thresholdPercent));colors.setColor(sample.settings.rgb());}
    }
    private void refreshEnabledChoice(){enabledChoice.setText(editedEnabled?"启用  ●":"停用  ○");enabledChoice.setBackground(LightingColorPanel.background(editedEnabled?0xFF513066:0xFF1A2536,editedEnabled?0xFFB578D0:0xFF34455E,dp(12)));}
    private void applyEdited(boolean enabled){if(busy||!connected)return;try{int thresholdValue=Integer.parseInt(threshold.getText().toString());int color=colors.selectedColor();PowerPeakProtocol.Settings settings=new PowerPeakProtocol.Settings(enabled,thresholdValue,Color.red(color),Color.green(color),Color.blue(color));exclusive(()->actions.apply(settings),true,enabled?"已应用并启用。":"已应用，规则停用。");}catch(IllegalArgumentException error){threshold.setError("请输入 0 到 100");message.setText(safeMessage(error));}}
    private void exclusive(Command command,boolean updateEditor,String success){
        if(busy||!connected||dismissed)return;boolean resume=poller.isRunning();poller.pause();setBusy(true);message.setText("正在应用…");
        poller.whenIdle().whenComplete((ignored,drainError)->handler.post(()->{
            if(dismissed||!connected){setBusy(false);return;}
            CompletableFuture<PowerPeakProtocol.Snapshot> request;
            try{request=command.run();}catch(Throwable error){request=new CompletableFuture<>();request.completeExceptionally(error);}
            request.whenComplete((reply,error)->handler.post(()->{
                if(dismissed)return;setBusy(false);if(!connected)return;
                if(error!=null){percent.setText("—");message.setText("操作未确认："+safeMessage(error));}
                else{receive(reply,updateEditor);message.setText(success);}
                if(resume&&connected)poller.start();
            }));
        }));
    }
    private void setBusy(boolean value){busy=value;for(TextView control:controls){control.setEnabled(!value&&connected);control.setAlpha(value||!connected?.4f:1);}threshold.setEnabled(!value&&connected);toggle.setEnabled(!value&&connected);}
    private void adjustThreshold(int delta){if(busy||!connected)return;int n;try{n=Integer.parseInt(threshold.getText().toString());}catch(NumberFormatException e){n=50;}threshold.setText(Integer.toString(Math.max(0,Math.min(100,n+delta))));}
    private String safeMessage(Throwable error){while(error.getCause()!=null)error=error.getCause();return error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();}
    private interface Command {CompletableFuture<PowerPeakProtocol.Snapshot> run();}
    private LinearLayout column(){LinearLayout view=new LinearLayout(getContext());view.setOrientation(LinearLayout.VERTICAL);return view;}
    private TextView text(String value,int size,int color){TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);view.setTextColor(color);return view;}
    private TextView button(String value,boolean accent){TextView view=text(value,14,Color.WHITE);view.setGravity(Gravity.CENTER);view.setTypeface(null,Typeface.BOLD);view.setBackground(LightingColorPanel.background(accent?0xFF793C92:0xFF1A2536,accent?0xFFB578D0:0xFF34455E,dp(12)));return view;}
    private LinearLayout.LayoutParams full(int height){return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(height));}
    private LinearLayout.LayoutParams spaced(int height){LinearLayout.LayoutParams lp=full(height);lp.topMargin=dp(8);return lp;}
    private int dp(int value){return Math.round(value*getContext().getResources().getDisplayMetrics().density);}
}
