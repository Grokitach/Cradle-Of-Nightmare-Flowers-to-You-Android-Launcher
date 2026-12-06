package com.mkxpz.launcher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.mkxpz.R;

/**
 * A right-to-left slide-out menu drawn on top of the SDL surface.
 *
 * <p>The menu is kept as a set of sibling views added to the activity's
 * content {@link RelativeLayout}, so it does not require restructuring the
 * SDL bootstrap. When closed it only occupies a thin grab handle at the right
 * screen edge; the panel itself is translated off-screen and the scrim is
 * removed, letting touches pass through to the game below.</p>
 */
public class SideMenu
{
    public interface OnLoadArchiveListener
    {
        void onLoadArchive();
    }

    public interface OnImportSavesListener
    {
        void onImportSaves();
    }

    public interface OnExportSavesListener
    {
        void onExportSaves();
    }

    public interface OnFpsOverlayToggleListener
    {
        void onFpsOverlayToggle(boolean enabled);
    }

    public interface OnTouchControlsToggleListener
    {
        void onTouchControlsToggle(boolean enabled);
    }

    public interface OnMoveInputChangeListener
    {
        /** 0 = D-pad + left stick, 1 = D-pad only, 2 = left stick only */
        void onMoveInputChange(int mode);
    }

    private static final int[] MOVE_INPUT_LABELS = {
        R.string.move_both, R.string.move_dpad, R.string.move_stick
    };
    private Button mMoveInputButton;
    private int mMoveInput = 0;
    private OnMoveInputChangeListener mOnMoveInputChangeListener = mode -> {};

    public interface OnCrtShaderChangeListener
    {
        /** 0 = none, 1 = NES Mini, 2 = Potato warm, 3 = Hyllian, 4 = Royale xm29plus */
        void onCrtShaderChange(int mode);
    }

    private static final String[] CRT_LABELS = {
        "None", "NES Mini", "Potato warm", "Hyllian", "Royale xm29plus"
    };
    private TextView mCrtLabel;
    private android.widget.SeekBar mCrtSeek;
    private int mCrtShader = 0;
    private OnCrtShaderChangeListener mOnCrtShaderChangeListener = mode -> {};

    public void setOnCrtShaderChangeListener(OnCrtShaderChangeListener listener)
    {
        mOnCrtShaderChangeListener = listener;
    }

    public void setCrtShader(int mode)
    {
        mCrtShader = (mode >= 0 && mode < CRT_LABELS.length) ? mode : 0;
        if (mCrtSeek != null && mCrtSeek.getProgress() != mCrtShader)
            mCrtSeek.setProgress(mCrtShader);
        updateCrtLabel();
    }

    private void updateCrtLabel()
    {
        if (mCrtLabel != null)
            mCrtLabel.setText("CRT filter: " + CRT_LABELS[mCrtShader]);
    }

    public interface OnTextScaleChangeListener
    {
        void onTextScaleChange(int percent);
    }

    private static final int[] TEXT_SCALES = { 100, 110, 120 };
    private TextView mTextLabel;
    private android.widget.SeekBar mTextSeek;
    private int mTextScale = 100;
    private OnTextScaleChangeListener mOnTextScaleChangeListener = percent -> {};

    public void setOnTextScaleChangeListener(OnTextScaleChangeListener listener)
    {
        mOnTextScaleChangeListener = listener;
    }

    public void setTextScale(int percent)
    {
        int idx = 0;
        for (int i = 0; i < TEXT_SCALES.length; i++)
            if (TEXT_SCALES[i] == percent)
                idx = i;
        mTextScale = TEXT_SCALES[idx];
        if (mTextSeek != null && mTextSeek.getProgress() != idx)
            mTextSeek.setProgress(idx);
        updateTextLabel();
    }

    private void updateTextLabel()
    {
        if (mTextLabel != null)
            mTextLabel.setText("Text size: " + mTextScale + " %");
    }

    // Atmosphere mods: darkness outside the light / fog (port/atmosphere.rb).
    public interface OnAtmosphereChangeListener
    {
        void onAtmosphereChange(int dark, int fog);
    }

    private static final String[] DARK_LABELS = { "Off (original)", "Light", "Dark", "Very dark" };
    private static final String[] FOG_LABELS = { "Off (original)", "Light", "Thick", "Very thick" };
    private TextView mDarkLabel;
    private TextView mFogLabel;
    private android.widget.SeekBar mDarkSeek;
    private android.widget.SeekBar mFogSeek;
    private int mAtmoDark = 0;
    private int mAtmoFog = 0;
    private OnAtmosphereChangeListener mOnAtmosphereChangeListener = (dark, fog) -> {};

    public void setOnAtmosphereChangeListener(OnAtmosphereChangeListener listener)
    {
        mOnAtmosphereChangeListener = listener;
    }

    public void setAtmosphere(int dark, int fog)
    {
        mAtmoDark = (dark >= 0 && dark < DARK_LABELS.length) ? dark : 0;
        mAtmoFog = (fog >= 0 && fog < FOG_LABELS.length) ? fog : 0;
        if (mDarkSeek != null && mDarkSeek.getProgress() != mAtmoDark)
            mDarkSeek.setProgress(mAtmoDark);
        if (mFogSeek != null && mFogSeek.getProgress() != mAtmoFog)
            mFogSeek.setProgress(mAtmoFog);
        updateAtmosphereLabels();
    }

    private void updateAtmosphereLabels()
    {
        if (mDarkLabel != null)
            mDarkLabel.setText("Darkness outside the light: " + DARK_LABELS[mAtmoDark]);
        if (mFogLabel != null)
            mFogLabel.setText("Fog: " + FOG_LABELS[mAtmoFog]);
    }

    private android.widget.SeekBar addLevelSlider(TextView label, int max, boolean dark)
    {
        label.setTextColor(Color.WHITE);
        label.setTextSize(14f);
        label.setPadding(0, dp(16), 0, 0);
        mContent.addView(label);
        android.widget.SeekBar seek = new android.widget.SeekBar(mContext);
        seek.setMax(max);
        seek.setPadding(dp(8), dp(12), dp(8), dp(12));
        seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser)
            {
                if (dark)
                    mAtmoDark = progress;
                else
                    mAtmoFog = progress;
                updateAtmosphereLabels();
                if (fromUser)
                    mOnAtmosphereChangeListener.onAtmosphereChange(mAtmoDark, mAtmoFog);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        mContent.addView(seek, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return seek;
    }

    private Runnable mOnEditLayoutListener = () -> {};

    public void setOnEditLayoutListener(Runnable listener)
    {
        mOnEditLayoutListener = listener;
    }

    private Runnable mOnControllerBindingsListener = () -> {};

    public void setOnControllerBindingsListener(Runnable listener)
    {
        mOnControllerBindingsListener = listener;
    }

    public interface OnPerformanceModeListener
    {
        void onPerformanceModeToggle(boolean enabled);
    }

    private Switch mPerfToggle;
    private TextView mPerfInfo;
    private boolean mSettingPerf = false;
    private OnPerformanceModeListener mOnPerformanceModeListener = enabled -> {};

    public void setOnPerformanceModeListener(OnPerformanceModeListener listener)
    {
        mOnPerformanceModeListener = listener;
    }

    /** Sets the switch without notifying the listener. */
    public void setPerformanceMode(boolean enabled, String info)
    {
        mSettingPerf = true;
        mPerfToggle.setChecked(enabled);
        mSettingPerf = false;
        mPerfInfo.setText(info);
    }

    private Button mAboutButton;
    private Runnable mOnAboutListener = () -> {};

    /** Shows the "About & licenses" button (public build only). */
    public void setOnAboutListener(Runnable listener)
    {
        mOnAboutListener = listener;
        if (mAboutButton != null)
            mAboutButton.setVisibility(View.VISIBLE);
    }

    public void setOnMoveInputChangeListener(OnMoveInputChangeListener listener)
    {
        mOnMoveInputChangeListener = listener;
    }

    public void setMoveInput(int mode)
    {
        mMoveInput = (mode >= 0 && mode < MOVE_INPUT_LABELS.length) ? mode : 0;
        if (mMoveInputButton != null)
            mMoveInputButton.setText(mContext.getString(R.string.move_label,
                mContext.getString(MOVE_INPUT_LABELS[mMoveInput])));
    }

    private final Context mContext;
    private final ViewGroup mRoot;

    private View mScrim;
    private LinearLayout mPanel;
    private LinearLayout mContent;
    private View mHandle;
    private TextView mGamePathView;
    private Switch mFpsToggle;
    private Switch mTouchControlsToggle;

    private final int mPanelWidth;
    private final int mHandleWidth;
    private final int mTouchSlop;

    private OnLoadArchiveListener mOnLoadArchiveListener = () -> {};

    private OnImportSavesListener mOnImportSavesListener = () -> {};
    private OnExportSavesListener mOnExportSavesListener = () -> {};
    private OnFpsOverlayToggleListener mOnFpsOverlayToggleListener = enabled -> {};
    private OnTouchControlsToggleListener mOnTouchControlsToggleListener = enabled -> {};

    private boolean mOpen = false;
    private boolean mDidDrag = false;
    private float mDragStartRawX = 0f;
    private float mDragStartOffset = 0f;
    private float mOffset = 0f; // 0 == open, panelWidth == closed (off the right edge)

    private static final int HANDLE_REVEAL_DURATION_MS = 1500;
    private final Runnable mHideHandleRunnable = this::hideHandle;

    public SideMenu(Context context, ViewGroup root)
    {
        mContext = context;
        mRoot = root;

        float density = context.getResources().getDisplayMetrics().density;
        mPanelWidth = (int) (300f * density);
        mHandleWidth = (int) (14f * density);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        build();
        setOffset(mPanelWidth);
    }

    public void setOnLoadArchiveListener(OnLoadArchiveListener listener)
    {
        mOnLoadArchiveListener = listener;
    }

    public void setOnImportSavesListener(OnImportSavesListener listener)
    {
        mOnImportSavesListener = listener;
    }

    public void setOnExportSavesListener(OnExportSavesListener listener)
    {
        mOnExportSavesListener = listener;
    }

    public void setOnFpsOverlayToggleListener(OnFpsOverlayToggleListener listener)
    {
        mOnFpsOverlayToggleListener = listener;
    }

    public void setOnTouchControlsToggleListener(OnTouchControlsToggleListener listener)
    {
        mOnTouchControlsToggleListener = listener;
    }

    public void setTouchControlsEnabled(boolean enabled)
    {
        if (mTouchControlsToggle != null)
            mTouchControlsToggle.setChecked(enabled);
    }

    public void setFpsOverlayEnabled(boolean enabled)
    {
        if (mFpsToggle != null)
            mFpsToggle.setChecked(enabled);
    }

    public void setGamePath(String path)
    {
        if (mGamePathView != null)
            mGamePathView.setText("Game folder:\n" + path);
    }

    public boolean isOpen()
    {
        return mOpen;
    }

    private void build()
    {
        // Full-screen scrim that catches taps outside the panel while open.
        mScrim = new View(mContext);
        mScrim.setBackgroundColor(0x99000000);
        mScrim.setClickable(true);
        mScrim.setVisibility(View.GONE);
        mScrim.setOnClickListener(v -> close());
        mRoot.addView(mScrim, new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // The panel itself.
        mPanel = new LinearLayout(mContext);
        mPanel.setOrientation(LinearLayout.VERTICAL);
        mPanel.setBackgroundColor(Color.rgb(22, 22, 22));

        RelativeLayout.LayoutParams panelLp = new RelativeLayout.LayoutParams(
            mPanelWidth, ViewGroup.LayoutParams.MATCH_PARENT);
        panelLp.addRule(RelativeLayout.ALIGN_PARENT_END);
        mRoot.addView(mPanel, panelLp);

        // Items live in a scrollable column so they fit short landscape screens.
        android.widget.ScrollView scroll = new android.widget.ScrollView(mContext);
        scroll.setFillViewport(true);
        mPanel.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mContent = new LinearLayout(mContext);
        mContent.setOrientation(LinearLayout.VERTICAL);
        mContent.setPadding(dp(20), dp(24), dp(20), dp(24));
        scroll.addView(mContent, new android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(mContext);
        title.setText(R.string.app_name);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22f);
        title.setTypeface(null, Typeface.BOLD);
        mContent.addView(title);

        mGamePathView = new TextView(mContext);
        mGamePathView.setTextColor(0xB0FFFFFF);
        mGamePathView.setTextSize(12f);
        mGamePathView.setPadding(0, dp(12), 0, 0);
        mContent.addView(mGamePathView);
        // Fixed bundled game: the path is not useful and costs vertical space.
        mGamePathView.setVisibility(View.GONE);

        Button loadArchive = new Button(mContext);
        loadArchive.setText(R.string.load_archive);
        loadArchive.setAllCaps(true);
        LinearLayout.LayoutParams loadLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loadLp.setMargins(0, dp(24), 0, 0);
        loadArchive.setLayoutParams(loadLp);
        loadArchive.setOnClickListener(v -> {
            close();
            mOnLoadArchiveListener.onLoadArchive();
        });
        mContent.addView(loadArchive);
        // Personal build ships the game inside the APK: nothing to load.
        // Public build: this button re-imports the game folder.
        if (com.mkxpz.BuildConfig.BUNDLED_GAME)
            loadArchive.setVisibility(View.GONE);

        mAboutButton = new Button(mContext);
        mAboutButton.setText(R.string.about_licenses);
        mAboutButton.setAllCaps(true);
        LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aboutLp.setMargins(0, dp(12), 0, 0);
        mAboutButton.setLayoutParams(aboutLp);
        mAboutButton.setOnClickListener(v -> {
            close();
            mOnAboutListener.run();
        });
        mContent.addView(mAboutButton);
        mAboutButton.setVisibility(View.GONE);

        Button importSaves = new Button(mContext);
        importSaves.setText(R.string.import_saves);
        importSaves.setAllCaps(true);
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        importLp.setMargins(0, dp(12), 0, 0);
        importSaves.setLayoutParams(importLp);
        importSaves.setOnClickListener(v -> {
            close();
            mOnImportSavesListener.onImportSaves();
        });
        mContent.addView(importSaves);

        Button exportSaves = new Button(mContext);
        exportSaves.setText(R.string.export_saves);
        exportSaves.setAllCaps(true);
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exportLp.setMargins(0, dp(12), 0, 0);
        exportSaves.setLayoutParams(exportLp);
        exportSaves.setOnClickListener(v -> {
            close();
            mOnExportSavesListener.onExportSaves();
        });
        mContent.addView(exportSaves);

        // Controller movement source: tap to cycle through the three modes.
        mMoveInputButton = new Button(mContext);
        mMoveInputButton.setAllCaps(false);
        LinearLayout.LayoutParams moveLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        moveLp.setMargins(0, dp(24), 0, 0);
        mMoveInputButton.setLayoutParams(moveLp);
        mMoveInputButton.setOnClickListener(v -> {
            setMoveInput((mMoveInput + 1) % MOVE_INPUT_LABELS.length);
            mOnMoveInputChangeListener.onMoveInputChange(mMoveInput);
        });
        mContent.addView(mMoveInputButton);
        setMoveInput(mMoveInput);

        // CRT filter: 5-position slider (None ... Royale xm29plus).
        mCrtLabel = new TextView(mContext);
        mCrtLabel.setTextColor(Color.WHITE);
        mCrtLabel.setTextSize(14f);
        mCrtLabel.setPadding(0, dp(24), 0, 0);
        mContent.addView(mCrtLabel);
        mCrtSeek = new android.widget.SeekBar(mContext);
        mCrtSeek.setMax(CRT_LABELS.length - 1);
        mCrtSeek.setPadding(dp(8), dp(12), dp(8), dp(12));
        mCrtSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser)
            {
                mCrtShader = progress;
                updateCrtLabel();
                if (fromUser)
                    mOnCrtShaderChangeListener.onCrtShaderChange(progress);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        mContent.addView(mCrtSeek, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setCrtShader(mCrtShader);

        // Text size: 100 / 110 / 120 % (public build, see port/textscale.rb).
        mTextLabel = new TextView(mContext);
        mTextLabel.setTextColor(Color.WHITE);
        mTextLabel.setTextSize(14f);
        mTextLabel.setPadding(0, dp(16), 0, 0);
        mContent.addView(mTextLabel);
        mTextSeek = new android.widget.SeekBar(mContext);
        mTextSeek.setMax(TEXT_SCALES.length - 1);
        mTextSeek.setPadding(dp(8), dp(12), dp(8), dp(12));
        mTextSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser)
            {
                mTextScale = TEXT_SCALES[progress];
                updateTextLabel();
                if (fromUser)
                    mOnTextScaleChangeListener.onTextScaleChange(mTextScale);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        mContent.addView(mTextSeek, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (com.mkxpz.BuildConfig.BUNDLED_GAME) {
            mTextLabel.setVisibility(View.GONE);
            mTextSeek.setVisibility(View.GONE);
        }
        setTextScale(mTextScale);

        // Darkness outside the light / fog: 4-position sliders (public build).
        mDarkLabel = new TextView(mContext);
        mDarkSeek = addLevelSlider(mDarkLabel, DARK_LABELS.length - 1, true);
        mFogLabel = new TextView(mContext);
        mFogSeek = addLevelSlider(mFogLabel, FOG_LABELS.length - 1, false);
        if (com.mkxpz.BuildConfig.BUNDLED_GAME) {
            mDarkLabel.setVisibility(View.GONE);
            mDarkSeek.setVisibility(View.GONE);
            mFogLabel.setVisibility(View.GONE);
            mFogSeek.setVisibility(View.GONE);
        }
        setAtmosphere(mAtmoDark, mAtmoFog);

        mTouchControlsToggle = new Switch(mContext);
        mTouchControlsToggle.setText(R.string.show_touch_controls);
        mTouchControlsToggle.setTextColor(Color.WHITE);
        mTouchControlsToggle.setChecked(true);
        LinearLayout.LayoutParams touchLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        touchLp.setMargins(0, dp(24), 0, 0);
        mTouchControlsToggle.setLayoutParams(touchLp);
        mTouchControlsToggle.setOnCheckedChangeListener((buttonView, isChecked) ->
            mOnTouchControlsToggleListener.onTouchControlsToggle(isChecked));
        mContent.addView(mTouchControlsToggle);

        // Move the on-screen buttons around (saved with the pad's SAVE button).
        Button editLayout = new Button(mContext);
        editLayout.setText("Edit on-screen layout");
        editLayout.setAllCaps(false);
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editLp.setMargins(0, dp(12), 0, 0);
        editLayout.setLayoutParams(editLp);
        editLayout.setOnClickListener(v -> {
            close();
            mOnEditLayoutListener.run();
        });
        mContent.addView(editLayout);

        // Physical controller: which button does what (gamepad/ControllerBindings).
        Button padButtons = new Button(mContext);
        padButtons.setText("Controller buttons");
        padButtons.setAllCaps(false);
        LinearLayout.LayoutParams padLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        padLp.setMargins(0, dp(12), 0, 0);
        padButtons.setLayoutParams(padLp);
        padButtons.setOnClickListener(v -> {
            close();
            mOnControllerBindingsListener.run();
        });
        mContent.addView(padButtons);

        // Performance mode: lighter engine settings for slower GPUs (Mali).
        mPerfToggle = new Switch(mContext);
        mPerfToggle.setText("Performance mode");
        mPerfToggle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams perfLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        perfLp.setMargins(0, dp(24), 0, 0);
        mPerfToggle.setLayoutParams(perfLp);
        mPerfToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!mSettingPerf)
                mOnPerformanceModeListener.onPerformanceModeToggle(isChecked);
        });
        mContent.addView(mPerfToggle);
        mPerfInfo = new TextView(mContext);
        mPerfInfo.setTextColor(0xB0FFFFFF);
        mPerfInfo.setTextSize(12f);
        mPerfInfo.setPadding(0, dp(4), 0, 0);
        mContent.addView(mPerfInfo);
        if (com.mkxpz.BuildConfig.BUNDLED_GAME) {
            mPerfToggle.setVisibility(View.GONE);
            mPerfInfo.setVisibility(View.GONE);
        }

        mFpsToggle = new Switch(mContext);
        mFpsToggle.setText(R.string.show_fps);
        mFpsToggle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams fpsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fpsLp.setMargins(0, dp(24), 0, 0);
        mFpsToggle.setLayoutParams(fpsLp);
        mFpsToggle.setOnCheckedChangeListener((buttonView, isChecked) ->
            mOnFpsOverlayToggleListener.onFpsOverlayToggle(isChecked));
        mContent.addView(mFpsToggle);

        // Grab handle: a thin strip at the right edge. Kept mostly transparent
        // and only revealed transiently so it doesn't intrude on the game.
        mHandle = new View(mContext);
        mHandle.setBackground(makeHandleDrawable());
        mHandle.setClickable(true);
        RelativeLayout.LayoutParams handleLp = new RelativeLayout.LayoutParams(
            mHandleWidth, dp(96));
        handleLp.addRule(RelativeLayout.ALIGN_PARENT_END);
        handleLp.addRule(RelativeLayout.CENTER_VERTICAL);
        mRoot.addView(mHandle, handleLp);
        mHandle.setOnTouchListener(this::onHandleTouch);
        mHandle.setVisibility(View.INVISIBLE);
        mHandle.setAlpha(0f);
    }

    private GradientDrawable makeHandleDrawable()
    {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x33202020);
        d.setCornerRadius(dp(7));
        return d;
    }

    /**
     * Briefly reveals the grab handle (a hint at the right edge), then fades it
     * out again after {@link #HANDLE_REVEAL_DURATION_MS}.
     */
    public void revealHandle()
    {
        if (mHandle == null)
            return;

        mHandle.removeCallbacks(mHideHandleRunnable);
        mHandle.animate().cancel();
        mHandle.setVisibility(View.VISIBLE);
        mHandle.setAlpha(1f);
        mHandle.postDelayed(mHideHandleRunnable, HANDLE_REVEAL_DURATION_MS);
    }

    private void hideHandle()
    {
        if (mHandle == null)
            return;

        mHandle.animate()
            .alpha(0f)
            .setDuration(300)
            .withEndAction(() -> mHandle.setVisibility(View.INVISIBLE))
            .start();
    }

    private boolean onHandleTouch(View v, MotionEvent ev)
    {
        switch (ev.getActionMasked())
        {
            case MotionEvent.ACTION_DOWN:
                mDidDrag = false;
                mPanel.animate().cancel();
                mDragStartRawX = ev.getRawX();
                mDragStartOffset = mOffset;
                mPanel.setVisibility(View.VISIBLE);
                mScrim.setVisibility(View.VISIBLE);
                return true;

            case MotionEvent.ACTION_MOVE:
            {
                float dx = ev.getRawX() - mDragStartRawX;
                if (!mDidDrag && Math.abs(dx) > mTouchSlop)
                    mDidDrag = true;

                if (mDidDrag)
                    setOffset(clamp(mDragStartOffset + dx, 0f, mPanelWidth));
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!mDidDrag) {
                    // A plain tap toggles the menu.
                    toggle();
                } else if (mOffset < mPanelWidth / 2f) {
                    open();
                } else {
                    close();
                }
                return true;
        }
        return false;
    }

    private float clamp(float value, float min, float max)
    {
        return Math.max(min, Math.min(max, value));
    }

    private void setOffset(float offset)
    {
        mOffset = offset;
        mPanel.setTranslationX(offset);
        mScrim.setAlpha(openFraction());
    }

    private float openFraction()
    {
        // 0 when fully closed, 1 when fully open.
        return 1f - (mOffset / (float) mPanelWidth);
    }

    public void open()
    {
        mOpen = true;
        hideHandle();
        mPanel.setVisibility(View.VISIBLE);
        mScrim.setVisibility(View.VISIBLE);
        animateTo(0f);
    }

    public void close()
    {
        mOpen = false;
        animateTo(mPanelWidth);
        // Briefly re-afford the handle after the menu slides away.
        revealHandle();
    }

    public void toggle()
    {
        if (mOpen)
            close();
        else
            open();
    }

    private void animateTo(float target)
    {
        mPanel.animate()
              .translationX(target)
              .setDuration(220)
              .setInterpolator(new DecelerateInterpolator())
              .setUpdateListener(animation -> {
                  mOffset = mPanel.getTranslationX();
                  mScrim.setAlpha(openFraction());
              })
              .withEndAction(() -> {
                  if (!mOpen)
                      mScrim.setVisibility(View.GONE);
              })
              .start();
    }

    private int dp(int value)
    {
        return (int) (value * mContext.getResources().getDisplayMetrics().density);
    }
}
