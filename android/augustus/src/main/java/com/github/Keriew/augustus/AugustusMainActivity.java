package com.github.Keriew.augustus;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.OrientationEventListener;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;

import org.libsdl.app.SDLActivity;

public class AugustusMainActivity extends SDLActivity {
    private static final int GET_FOLDER_RESULT = 500;
    private static final String PREFS_NAME = "AugustusPrefs";
    private static final String KEY_LOCKED_ORIENTATION = "locked_app_orientation";
    private static final long AUTO_HIDE_DELAY_MS = 5000;

    private OrientationEventListener orientationEventListener;
    private ImageButton rotateButton;
    private Handler mainHandler;
    private Runnable hideButtonRunnable;

    private int currentTargetOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
    private int suggestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private boolean isButtonVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        // Clean up legacy keys if present from earlier runs
        if (prefs.contains("background_orientation") || prefs.contains("app_orientation")) {
            prefs.edit().remove("background_orientation").remove("app_orientation").apply();
        }

        currentTargetOrientation = prefs.getInt(KEY_LOCKED_ORIENTATION, ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        setRequestedOrientation(currentTargetOrientation);

        super.onCreate(savedInstanceState);

        mainHandler = new Handler(Looper.getMainLooper());
        hideButtonRunnable = this::hideRotateButton;

        // Schedule force-landscape 3 seconds after boot to ensure game load finishes in landscape
        mainHandler.postDelayed(() -> {
            currentTargetOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
            applyAppOrientation();
            prefs.edit().putInt(KEY_LOCKED_ORIENTATION, currentTargetOrientation).apply();
        }, 3000);

        createRotateButton();
        initOrientationListener();
    }

    private void applyAppOrientation() {
        setRequestedOrientation(currentTargetOrientation);
    }

    @Override
    protected void onResume() {
        applyAppOrientation();
        super.onResume();
        if (orientationEventListener != null && orientationEventListener.canDetectOrientation()) {
            orientationEventListener.enable();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (orientationEventListener != null) {
            orientationEventListener.disable();
        }
        hideRotateButton();
    }

    private void createRotateButton() {
        rotateButton = new ImageButton(this);
        rotateButton.setImageResource(R.drawable.ic_rotate);
        rotateButton.setBackgroundResource(R.drawable.bg_rotate_button);

        float density = getResources().getDisplayMetrics().density;
        int buttonSize = (int) (52 * density);
        int padding = (int) (12 * density);
        int margin = (int) (24 * density);

        rotateButton.setPadding(padding, padding, padding, padding);
        rotateButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            rotateButton.setElevation(16 * density);
        }

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(buttonSize, buttonSize);
        params.gravity = Gravity.BOTTOM | Gravity.END;
        params.setMargins(margin, margin, margin, margin);

        rotateButton.setVisibility(View.GONE);
        rotateButton.setOnClickListener(v -> onRotateButtonClicked());

        addContentView(rotateButton, params);
    }

    private void onRotateButtonClicked() {
        if (suggestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            currentTargetOrientation = suggestedOrientation;
            applyAppOrientation();

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putInt(KEY_LOCKED_ORIENTATION, currentTargetOrientation).apply();

            hideRotateButton();
        }
    }

    private void showRotateButton() {
        if (rotateButton == null) return;

        mainHandler.removeCallbacks(hideButtonRunnable);

        if (!isButtonVisible) {
            isButtonVisible = true;
            rotateButton.setAlpha(0f);
            rotateButton.setVisibility(View.VISIBLE);
            rotateButton.animate()
                    .alpha(1f)
                    .setDuration(200)
                    .start();
        }

        mainHandler.postDelayed(hideButtonRunnable, AUTO_HIDE_DELAY_MS);
    }

    private void hideRotateButton() {
        if (rotateButton == null) return;

        mainHandler.removeCallbacks(hideButtonRunnable);

        if (isButtonVisible) {
            isButtonVisible = false;
            rotateButton.animate()
                    .alpha(0f)
                    .setDuration(200)
                    .withEndAction(() -> rotateButton.setVisibility(View.GONE))
                    .start();
        } else {
            rotateButton.setVisibility(View.GONE);
        }
    }

    private void initOrientationListener() {
        orientationEventListener = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int orientationDeg) {
                if (orientationDeg == OrientationEventListener.ORIENTATION_UNKNOWN) {
                    return;
                }

                int physicalOrientationCategory;
                int newSuggestedOrientation;

                if ((orientationDeg >= 315 || orientationDeg < 45) || (orientationDeg >= 135 && orientationDeg < 225)) {
                    physicalOrientationCategory = Configuration.ORIENTATION_PORTRAIT;
                    newSuggestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
                } else {
                    physicalOrientationCategory = Configuration.ORIENTATION_LANDSCAPE;
                    newSuggestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
                }

                int currentAppCategory = getResources().getConfiguration().orientation;

                if (physicalOrientationCategory != currentAppCategory) {
                    if (!isButtonVisible || suggestedOrientation != newSuggestedOrientation) {
                        suggestedOrientation = newSuggestedOrientation;
                        showRotateButton();
                    }
                } else {
                    if (isButtonVisible) {
                        hideRotateButton();
                    }
                }
            }
        };
    }

    @Override
    public void onStop() {
        super.onStop();
        releaseAssetManager();
        FileManager.clearCache();
    }

    @Override
    protected String[] getLibraries() {
        String[] parentLibs = super.getLibraries();
        if (parentLibs.length > 0 && parentLibs[0].equals("SDL3")) {
             return new String[]{
                "SDL3",
                "SDL3_mixer",
                "augustus"
            };
        } else {
            return new String[]{
                "SDL2",
                "SDL2_mixer",
                "augustus"
            };
        }
    }

    @SuppressWarnings("unused")
    public void showDirectorySelection(boolean again) {
        startActivityForResult(DirectorySelectionActivity.newIntent(this, again), GET_FOLDER_RESULT);
    }

    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == GET_FOLDER_RESULT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                FileManager.setBaseUri(data.getData());
            } else {
                FileManager.setBaseUri(Uri.EMPTY);
            }
            gotDirectory();
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    @SuppressWarnings("unused")
    public float getScreenDensity() {
        return getResources().getDisplayMetrics().density;
    }

    private native void gotDirectory();
    private native void releaseAssetManager();
}
