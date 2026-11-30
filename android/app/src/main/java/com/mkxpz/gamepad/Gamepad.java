package com.mkxpz.gamepad;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.animation.AlphaAnimation;
import android.widget.RelativeLayout;

import com.mkxpz.R;
import com.mkxpz.utils.ViewUtils;

public class Gamepad
{
    private GamepadConfig mGamepadConfig = null;
    private boolean mInvisible = false;

    private OnKeyDownListener mOnKeyDownListener = key -> {};
    private OnKeyUpListener mOnKeyUpListener = key -> {};

    public interface OnKeyDownListener
    {
        void onKeyDown(int key);
    }

    public interface OnKeyUpListener
    {
        void onKeyUp(int key);
    }

    public void setOnKeyDownListener(OnKeyDownListener onKeyDownListener)
    {
        mOnKeyDownListener = onKeyDownListener;
    }

    public void setOnKeyUpListener(OnKeyUpListener onKeyUpListener)
    {
        mOnKeyUpListener = onKeyUpListener;
    }

    private RelativeLayout mGamepadLayout;

    // Gamepad buttons
    private GamepadButton gpadBtnA;
    private GamepadButton gpadBtnB;
    private GamepadButton gpadBtnC;
    private GamepadButton gpadBtnX;
    private GamepadButton gpadBtnY;
    private GamepadButton gpadBtnZ;
    private GamepadButton gpadBtnL;
    private GamepadButton gpadBtnR;
    private GamepadButton gpadBtnL2;
    private GamepadButton gpadBtnR2;
    private GamepadButton gpadBtnCTRL;
    private GamepadButton gpadBtnALT;
    private GamepadButton gpadBtnSHIFT;
    private GamepadButton gpadBtnF9;
    private GamepadButton gpadBtnF10;
    private GamepadDPad gpadDPad;
    private boolean mJoystick = false;

    /** Shows the on-screen D-pad as an analog-style joystick. */
    public void setJoystick(boolean joystick)
    {
        mJoystick = joystick;
        if (gpadDPad != null)
            gpadDPad.setJoystick(joystick);
    }

    public void init(GamepadConfig gpadConfig, boolean invisible)
    {
        mGamepadConfig = gpadConfig;
        mInvisible = invisible;
    }

    @SuppressLint("ClickableViewAccessibility")
    public void attachTo(Context context, ViewGroup viewGroup)
    {
        // Setup layout of in-screen gamepad
        LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        ViewGroup layout = (ViewGroup) inflater.inflate(R.layout.gamepad_layout, viewGroup);
        mGamepadLayout = layout.findViewById(R.id.gamepad_layout);

        if (mInvisible) {
            mGamepadLayout.setAlpha(0);
        }

        // Setup D-Pad and buttons
        gpadDPad = layout.findViewById(R.id.dpad);
        gpadDPad.setJoystick(mJoystick);
        gpadBtnA = layout.findViewById(R.id.button_A);
        gpadBtnB = layout.findViewById(R.id.button_B);
        gpadBtnC = layout.findViewById(R.id.button_C);
        gpadBtnX = layout.findViewById(R.id.button_X);
        gpadBtnY = layout.findViewById(R.id.button_Y);
        gpadBtnZ = layout.findViewById(R.id.button_Z);
        gpadBtnL = layout.findViewById(R.id.button_L);
        gpadBtnR = layout.findViewById(R.id.button_R);
        gpadBtnL2 = layout.findViewById(R.id.button_L2);
        gpadBtnR2 = layout.findViewById(R.id.button_R2);
        gpadBtnCTRL = layout.findViewById(R.id.button_CTRL);
        gpadBtnALT = layout.findViewById(R.id.button_ALT);
        gpadBtnSHIFT = layout.findViewById(R.id.button_SHIFT);
        gpadBtnF9 = layout.findViewById(R.id.button_F9);
        gpadBtnF10 = layout.findViewById(R.id.button_F10);

        // Setup in-screen gamepad listeners
        mGamepadLayout.setOnTouchListener((view, motionEvent) -> false);
        gpadDPad.setOnKeyDownListener(key -> mOnKeyDownListener.onKeyDown(key));
        gpadDPad.setOnKeyUpListener(key -> mOnKeyUpListener.onKeyUp(key));

        // Configure gamepad
        gpadDPad.isDiagonal = mGamepadConfig.diagonalMovement;

        // Setup buttons for gamepad
        initGamepadButtons();

        // Apply scale and opacity from gamepad config
        ViewUtils.resize(mGamepadLayout, mGamepadConfig.scale);
        ViewUtils.changeOpacity(mGamepadLayout, mGamepadConfig.opacity);

        // Once laid out, give every control its own position (see flatten()).
        mGamepadLayout.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l <= 0 || b - t <= 0)
                return;
            if (!mFlattened)
                v.post(this::flatten);
            else if (r - l != or - ol || b - t != ob - ot)
                v.post(this::applyPositions);
        });
    }

    private void setGamepadButtonKey(GamepadButton gpadBtn, Integer keycode)
    {
        // Prepare label for gamepad button
        String btnLabel = KeyEvent.keyCodeToString(keycode)
            .replace("KEYCODE_", "")
            .replace("_LEFT", "")
            .replace("_RIGHT", "");

        // Set gamepad button
        gpadBtn.setForegroundText(btnLabel);
        gpadBtn.setKey(keycode);
        gpadBtn.setOnKeyDownListener(key -> mOnKeyDownListener.onKeyDown(key));
        gpadBtn.setOnKeyUpListener(key -> mOnKeyUpListener.onKeyUp(key));
    }

    /**
     * Fully enables or disables the on-screen controls. When disabled the
     * overlay is removed from layout, so it is neither drawn nor touchable
     * (physical gamepad buttons keep working through processGamepadEvent).
     */
    public void setEnabled(boolean enabled)
    {
        if (mGamepadLayout != null) {
            mGamepadLayout.clearAnimation();
            mGamepadLayout.setAlpha(1);
            mGamepadLayout.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
    }

    public void showView()
    {
        if (mGamepadLayout != null) {
            if (mGamepadLayout.getAlpha() == 0)
                mGamepadLayout.setAlpha(1);

            AlphaAnimation anim = new AlphaAnimation(0.0f, 1.0f);
            anim.setDuration(250);
            anim.setFillAfter(true);
            mGamepadLayout.startAnimation(anim);
        }
    }

    public void hideView()
    {
        if (mGamepadLayout != null) {
            AlphaAnimation anim = new AlphaAnimation(1.0f, 0.0f);
            anim.setDuration(500);
            anim.setFillAfter(true);
            mGamepadLayout.startAnimation(anim);
        }
    }

    private void initGamepadButtons()
    {
        setGamepadButtonKey(gpadBtnA, mGamepadConfig.keycodeA);
        setGamepadButtonKey(gpadBtnB, mGamepadConfig.keycodeB);
        setGamepadButtonKey(gpadBtnC, mGamepadConfig.keycodeC);
        setGamepadButtonKey(gpadBtnX, mGamepadConfig.keycodeX);
        setGamepadButtonKey(gpadBtnY, mGamepadConfig.keycodeY);
        setGamepadButtonKey(gpadBtnZ, mGamepadConfig.keycodeZ);
        setGamepadButtonKey(gpadBtnL, mGamepadConfig.keycodeL);
        setGamepadButtonKey(gpadBtnR, mGamepadConfig.keycodeR);
        setGamepadButtonKey(gpadBtnL2, mGamepadConfig.keycodeL2);
        setGamepadButtonKey(gpadBtnR2, mGamepadConfig.keycodeR2);
        // Quick-skill buttons: show the trigger name rather than "F7"/"F8".
        gpadBtnL2.setForegroundText("L2");
        gpadBtnR2.setForegroundText("R2");
        setGamepadButtonKey(gpadBtnCTRL, mGamepadConfig.keycodeCTRL);
        setGamepadButtonKey(gpadBtnALT, mGamepadConfig.keycodeALT);
        setGamepadButtonKey(gpadBtnSHIFT, mGamepadConfig.keycodeSHIFT);
        setGamepadButtonKey(gpadBtnF9, mGamepadConfig.keycodeF9);
        gpadBtnF9.setForegroundText("RESET");
        setGamepadButtonKey(gpadBtnF10, mGamepadConfig.keycodeF10);
        gpadBtnF10.setForegroundText("SAVE");
    }

    /**
     * Returns true when {@code keycode} is one of Android's gamepad button
     * keycodes (face, shoulder, thumb-stick or start/select buttons), as
     * opposed to DPAD or other keys.
     */
    private boolean isGamepadButtonKeycode(int keycode)
    {
        return (keycode >= KeyEvent.KEYCODE_BUTTON_A && keycode <= KeyEvent.KEYCODE_BUTTON_MODE)
            || (keycode >= KeyEvent.KEYCODE_BUTTON_1 && keycode <= KeyEvent.KEYCODE_BUTTON_16);
    }

    public boolean processGamepadEvent(KeyEvent evt)
    {
        InputDevice device = evt.getDevice();

        if (device == null)
            return false;

        int sources = device.getSources();

        if (
            ((sources & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD) &&
            ((sources & InputDevice.SOURCE_DPAD) != InputDevice.SOURCE_DPAD)
        )
            return false;

        int keycode = evt.getKeyCode();

        // Physical gamepad buttons are handled natively by SDL, which turns
        // them into SDL_CONTROLLERBUTTON* events that mkxp-z's input system
        // already understands. Forwarding them here as raw keyboard keycodes
        // would only produce SDL_SCANCODE_UNKNOWN and swallow the press.
        if (isGamepadButtonKeycode(keycode))
            return false;

        switch (evt.getAction())
        {
            case MotionEvent.ACTION_DOWN:
                mOnKeyDownListener.onKeyDown(keycode);
                break;

            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                mOnKeyUpListener.onKeyUp(keycode);
                break;
        }

        return true;
    }

    public boolean processDPadEvent(MotionEvent evt)
    {
        InputDevice device = evt.getDevice();

        if (device == null)
            return false;

        int sources = device.getSources();

        if (((sources & InputDevice.SOURCE_DPAD) != InputDevice.SOURCE_DPAD))
            return false;

        float xAxis = evt.getAxisValue(MotionEvent.AXIS_HAT_X);
        float yAxis = evt.getAxisValue(MotionEvent.AXIS_HAT_Y);

        Integer keycode = null;

        if (Float.compare(yAxis, -1.0f) == 0)
            keycode = KeyEvent.KEYCODE_DPAD_UP;
        else if (Float.compare(yAxis, 1.0f) == 0)
            keycode = KeyEvent.KEYCODE_DPAD_DOWN;
        else if (Float.compare(xAxis, -1.0f) == 0)
            keycode = KeyEvent.KEYCODE_DPAD_LEFT;
        else if (Float.compare(xAxis, 1.0f) == 0)
            keycode = KeyEvent.KEYCODE_DPAD_RIGHT;

        if (keycode == null)
            return false;

        switch (evt.getAction())
        {
            case MotionEvent.ACTION_DOWN:
                mOnKeyDownListener.onKeyDown(keycode);
                break;

            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                mOnKeyUpListener.onKeyUp(keycode);
                break;
        }

        return true;
    }

    // ---------------------------------------------------------------------
    // Custom layout. After the first layout pass every visible control is
    // moved out of its row into the top-level layout, so it can be placed
    // anywhere. Positions are stored as the control's centre, in fractions
    // of the screen size, so they survive resolution changes.
    // ---------------------------------------------------------------------

    private static final String PREF_POS = "pad_pos_";
    private android.content.SharedPreferences mPrefs;
    private boolean mFlattened = false;
    private final java.util.LinkedHashMap<String, View> mControls = new java.util.LinkedHashMap<>();
    private final java.util.HashMap<String, float[]> mDefaults = new java.util.HashMap<>();
    private final java.util.HashMap<View, float[]> mDrag = new java.util.HashMap<>();
    private boolean mEditing = false;
    private android.widget.LinearLayout mEditPanel;
    private Runnable mOnEditDone = () -> {};

    public void setPreferences(android.content.SharedPreferences prefs)
    {
        mPrefs = prefs;
        if (mFlattened)
            applyPositions();
    }

    public boolean isEditingLayout()
    {
        return mEditing;
    }

    private void flatten()
    {
        if (mFlattened || mGamepadLayout.getWidth() <= 0)
            return;
        mFlattened = true;

        float W = mGamepadLayout.getWidth(), H = mGamepadLayout.getHeight();
        Object[][] all = {
            { "dpad", gpadDPad }, { "A", gpadBtnA }, { "B", gpadBtnB }, { "C", gpadBtnC },
            { "X", gpadBtnX }, { "Y", gpadBtnY }, { "Z", gpadBtnZ },
            { "L", gpadBtnL }, { "R", gpadBtnR }, { "L2", gpadBtnL2 }, { "R2", gpadBtnR2 },
            { "CTRL", gpadBtnCTRL }, { "ALT", gpadBtnALT }, { "SHIFT", gpadBtnSHIFT },
            { "F9", gpadBtnF9 }, { "F10", gpadBtnF10 },
        };
        int[] origin = new int[2];
        int[] loc = new int[2];
        mGamepadLayout.getLocationInWindow(origin);
        for (Object[] entry : all) {
            View v = (View) entry[1];
            if (v == null || v.getVisibility() == View.GONE || v.getWidth() <= 0)
                continue;
            int w = v.getWidth(), h = v.getHeight();
            v.getLocationInWindow(loc);
            mDefaults.put((String) entry[0], new float[] {
                (loc[0] - origin[0] + w / 2f) / W, (loc[1] - origin[1] + h / 2f) / H });
            ((ViewGroup) v.getParent()).removeView(v);
            mGamepadLayout.addView(v, new RelativeLayout.LayoutParams(w, h));
            mControls.put((String) entry[0], v);
        }
        applyPositions();
        if (mEditing)
            beginEditing();
    }

    private void applyPositions()
    {
        float W = mGamepadLayout.getWidth(), H = mGamepadLayout.getHeight();
        if (W <= 0 || H <= 0)
            return;
        for (java.util.Map.Entry<String, View> e : mControls.entrySet()) {
            float[] pos = mDefaults.get(e.getKey());
            if (mPrefs != null && mPrefs.contains(PREF_POS + e.getKey() + "_x"))
                pos = new float[] {
                    mPrefs.getFloat(PREF_POS + e.getKey() + "_x", pos[0]),
                    mPrefs.getFloat(PREF_POS + e.getKey() + "_y", pos[1]) };
            else if (e.getKey().equals("F10") && mPrefs != null
                     && mPrefs.contains(PREF_POS + "F9_x") && mDefaults.get("F9") != null) {
                // Layout saved before the SAVE button existed: keep it next to
                // RESET, where it sits in the default layout.
                float[] d9 = mDefaults.get("F9");
                pos = new float[] {
                    mPrefs.getFloat(PREF_POS + "F9_x", d9[0]) + pos[0] - d9[0],
                    mPrefs.getFloat(PREF_POS + "F9_y", d9[1]) + pos[1] - d9[1] };
            }
            placeCentre(e.getValue(), pos[0] * W, pos[1] * H);
        }
    }

    /** Positions a (flattened) control by its centre, kept fully on screen. */
    private void placeCentre(View v, float cx, float cy)
    {
        float W = mGamepadLayout.getWidth(), H = mGamepadLayout.getHeight();
        int w = v.getLayoutParams().width, h = v.getLayoutParams().height;
        v.setTranslationX(Math.max(0, Math.min(W - w, cx - w / 2f)));
        v.setTranslationY(Math.max(0, Math.min(H - h, cy - h / 2f)));
    }

    /**
     * Layout edit mode: the controls can be dragged around and no longer
     * send input; the SAVE button stores the placement and leaves the mode.
     */
    public void startLayoutEdit(Runnable onDone)
    {
        if (mGamepadLayout == null || mEditing)
            return;
        mEditing = true;
        mOnEditDone = onDone != null ? onDone : () -> {};
        mGamepadLayout.clearAnimation();
        mGamepadLayout.setAlpha(1);
        mGamepadLayout.setVisibility(View.VISIBLE);
        if (mFlattened)
            beginEditing();
        // otherwise flatten() starts it after the next layout pass
    }

    @SuppressLint("ClickableViewAccessibility")
    private void beginEditing()
    {
        mGamepadLayout.setBackgroundColor(0x88000000);
        for (View v : mControls.values())
            v.setOnTouchListener(this::onEditTouch);

        Context ctx = mGamepadLayout.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        mEditPanel = new android.widget.LinearLayout(ctx);
        mEditPanel.setOrientation(android.widget.LinearLayout.VERTICAL);
        mEditPanel.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        int pad = (int) (12 * density);
        mEditPanel.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xE0161616);
        bg.setCornerRadius(10 * density);
        mEditPanel.setBackground(bg);

        android.widget.TextView hint = new android.widget.TextView(ctx);
        hint.setText("Drag the controls to move them.\nTap SAVE when done.");
        hint.setTextColor(0xFFFFFFFF);
        hint.setGravity(android.view.Gravity.CENTER);
        mEditPanel.addView(hint);

        android.widget.LinearLayout row = new android.widget.LinearLayout(ctx);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setPadding(0, (int) (8 * density), 0, 0);
        android.widget.Button reset = new android.widget.Button(ctx);
        reset.setText("Default");
        reset.setOnClickListener(v -> resetPositions());
        android.widget.Button save = new android.widget.Button(ctx);
        save.setText("SAVE");
        save.setOnClickListener(v -> saveLayout());
        row.addView(reset);
        row.addView(save);
        mEditPanel.addView(row);

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.CENTER_IN_PARENT);
        mGamepadLayout.addView(mEditPanel, lp);
    }

    private boolean onEditTouch(View v, MotionEvent e)
    {
        switch (e.getActionMasked())
        {
            case MotionEvent.ACTION_DOWN:
                mDrag.put(v, new float[] { v.getTranslationX() - e.getRawX(), v.getTranslationY() - e.getRawY() });
                v.setAlpha(0.6f);
                break;

            case MotionEvent.ACTION_MOVE: {
                float[] d = mDrag.get(v);
                if (d != null)
                    placeCentre(v, e.getRawX() + d[0] + v.getLayoutParams().width / 2f,
                                   e.getRawY() + d[1] + v.getLayoutParams().height / 2f);
                break;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mDrag.remove(v);
                v.setAlpha(1f);
                break;
        }
        return true;
    }

    private void resetPositions()
    {
        float W = mGamepadLayout.getWidth(), H = mGamepadLayout.getHeight();
        for (java.util.Map.Entry<String, View> e : mControls.entrySet()) {
            float[] pos = mDefaults.get(e.getKey());
            placeCentre(e.getValue(), pos[0] * W, pos[1] * H);
        }
    }

    private void saveLayout()
    {
        float W = mGamepadLayout.getWidth(), H = mGamepadLayout.getHeight();
        if (mPrefs != null && W > 0 && H > 0) {
            android.content.SharedPreferences.Editor ed = mPrefs.edit();
            for (java.util.Map.Entry<String, View> e : mControls.entrySet()) {
                View v = e.getValue();
                ed.putFloat(PREF_POS + e.getKey() + "_x", (v.getTranslationX() + v.getLayoutParams().width / 2f) / W);
                ed.putFloat(PREF_POS + e.getKey() + "_y", (v.getTranslationY() + v.getLayoutParams().height / 2f) / H);
            }
            ed.apply();
        }
        endEditing();
    }

    private void endEditing()
    {
        mEditing = false;
        for (View v : mControls.values()) {
            v.setOnTouchListener(null);
            v.setAlpha(1f);
        }
        mDrag.clear();
        mGamepadLayout.setBackground(null);
        if (mEditPanel != null) {
            mGamepadLayout.removeView(mEditPanel);
            mEditPanel = null;
        }
        mOnEditDone.run();
    }
}
