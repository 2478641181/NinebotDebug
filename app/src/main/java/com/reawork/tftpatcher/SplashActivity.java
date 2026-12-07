package com.reawork.tftpatcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

public final class SplashActivity extends Activity {
    private static final String TAG = "NinebotUpdate";
    private static final long VERSION_CHECK_HARD_TIMEOUT_MS = 4000L;

    private boolean transitionStarted;
    private boolean introFinished;
    private boolean versionCheckFinished;
    private boolean mainTransitionScheduled;
    private boolean waitingForBrowser;
    private boolean leftForBrowser;
    private View contentRoot;
    private AlertDialog updateDialog;
    private VersionChecker.UpdateInfo updateInfo;
    private final Runnable versionCheckTimeout = () -> finishVersionCheck(null);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(3, 4, 6));
        getWindow().setNavigationBarColor(Color.rgb(3, 4, 6));
        contentRoot = createContentView();
        setContentView(contentRoot);
        contentRoot.postDelayed(versionCheckTimeout, VERSION_CHECK_HARD_TIMEOUT_MS);
        VersionChecker.check(this, this::finishVersionCheck);
    }

    private void finishVersionCheck(VersionChecker.UpdateInfo info) {
        if (versionCheckFinished || transitionStarted || isFinishing() || isDestroyed()) {
            return;
        }
        versionCheckFinished = true;
        updateInfo = info;
        contentRoot.removeCallbacks(versionCheckTimeout);
        continueAfterStartupChecks();
    }

    private View createContentView() {
        FrameLayout root = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(1, 2, 4),
                        Color.rgb(6, 7, 10),
                        Color.rgb(18, 6, 10)
                }
        );
        root.setBackground(background);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.app_icon_eye);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setAlpha(0f);
        icon.setScaleX(0.92f);
        icon.setScaleY(0.92f);
        icon.setTranslationY(dp(-8));
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(
                dp(164),
                dp(164),
                Gravity.CENTER
        );
        root.addView(icon, iconParams);

        TextView brand = new TextView(this);
        brand.setText("恶世科技");
        brand.setTextColor(Color.rgb(225, 230, 237));
        brand.setTextSize(18);
        brand.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        brand.setLetterSpacing(0.24f);
        brand.setGravity(Gravity.CENTER);
        brand.setAlpha(0f);
        brand.setTranslationY(dp(118));
        brand.setShadowLayer(dp(12), 0f, dp(2), Color.rgb(120, 20, 32));
        root.addView(brand, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        ));

        root.post(() -> playIntro(icon, brand, root));
        return root;
    }

    private void playIntro(ImageView icon, TextView brand, View root) {
        ObjectAnimator iconAlpha = ObjectAnimator.ofFloat(icon, View.ALPHA, 0f, 1f);
        iconAlpha.setDuration(920);

        ObjectAnimator iconLift = ObjectAnimator.ofFloat(
                icon,
                View.TRANSLATION_Y,
                dp(-8),
                dp(-32)
        );
        iconLift.setDuration(1180);

        ObjectAnimator iconScaleX = ObjectAnimator.ofFloat(icon, View.SCALE_X, 0.92f, 1f);
        ObjectAnimator iconScaleY = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 0.92f, 1f);
        iconScaleX.setDuration(1080);
        iconScaleY.setDuration(1080);

        ObjectAnimator brandAlpha = ObjectAnimator.ofFloat(brand, View.ALPHA, 0f, 1f);
        brandAlpha.setStartDelay(680);
        brandAlpha.setDuration(760);

        ObjectAnimator brandRise = ObjectAnimator.ofFloat(
                brand,
                View.TRANSLATION_Y,
                dp(128),
                dp(112)
        );
        brandRise.setStartDelay(680);
        brandRise.setDuration(820);

        AnimatorSet intro = new AnimatorSet();
        intro.playTogether(
                iconAlpha,
                iconLift,
                iconScaleX,
                iconScaleY,
                brandAlpha,
                brandRise
        );
        intro.setInterpolator(new DecelerateInterpolator(1.65f));
        intro.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                introFinished = true;
                continueAfterStartupChecks();
            }
        });
        intro.start();
    }

    private void continueAfterStartupChecks() {
        if (!introFinished || !versionCheckFinished || transitionStarted
                || mainTransitionScheduled || waitingForBrowser || isFinishing() || isDestroyed()) {
            return;
        }
        if (updateInfo != null && updateInfo.updateAvailable) {
            showUpdateDialog(updateInfo);
            return;
        }
        mainTransitionScheduled = true;
        contentRoot.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) fadeIntoMain(contentRoot);
        }, 330L);
    }

    private void showUpdateDialog(VersionChecker.UpdateInfo info) {
        if (updateDialog != null && updateDialog.isShowing()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("发现新版本")
                .setMessage("当前版本：" + VersionChecker.currentVersionName(this)
                        + "\n最新版本：" + info.remoteVersionName)
                .setPositiveButton("打开下载", null);
        if (info.force) {
            builder.setCancelable(false);
        } else {
            builder.setNegativeButton("稍后", (dialog, which) -> openMain());
            builder.setOnCancelListener(dialog -> openMain());
        }
        AlertDialog dialog = builder.create();
        updateDialog = dialog;
        dialog.setOnDismissListener(dismissed -> {
            if (updateDialog == dialog) updateDialog = null;
        });
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    if (openDownload(info.downloadUrl)) dialog.dismiss();
                }));
        dialog.show();
    }

    private boolean openDownload(String url) {
        if (waitingForBrowser || transitionStarted || isFinishing() || isDestroyed()) {
            return false;
        }
        String downloadUrl = VersionChecker.normalizeDownloadUrl(url);
        if (downloadUrl.isEmpty()) {
            Log.w(TAG, "Missing or invalid HTTPS download URL");
            Toast.makeText(this, "下载链接无效，请稍后重试", Toast.LENGTH_LONG).show();
            return false;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        waitingForBrowser = true;
        leftForBrowser = false;
        try {
            Log.i(TAG, "Requesting an external browser for the update download");
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException error) {
            Log.w(TAG, "No browser can open the update download", error);
            Toast.makeText(this, "未找到可打开链接的浏览器", Toast.LENGTH_LONG).show();
        } catch (SecurityException error) {
            Log.w(TAG, "Browser launch was blocked", error);
            Toast.makeText(this, "浏览器打开受限，请检查系统设置", Toast.LENGTH_LONG).show();
        }
        waitingForBrowser = false;
        leftForBrowser = false;
        return false;
    }

    @Override protected void onPause() {
        super.onPause();
        if (waitingForBrowser) leftForBrowser = true;
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingForBrowser && leftForBrowser) {
            waitingForBrowser = false;
            leftForBrowser = false;
            openMain();
        }
    }

    @Override protected void onDestroy() {
        if (contentRoot != null) contentRoot.removeCallbacks(versionCheckTimeout);
        if (updateDialog != null) {
            updateDialog.dismiss();
            updateDialog = null;
        }
        super.onDestroy();
    }

    private void fadeIntoMain(View root) {
        root.animate()
                .alpha(0f)
                .setDuration(320)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(this::openMain)
                .start();
    }

    private void openMain() {
        if (transitionStarted || isFinishing() || isDestroyed()) {
            return;
        }
        transitionStarted = true;
        startActivity(new Intent(this, VehicleHandshakeActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
