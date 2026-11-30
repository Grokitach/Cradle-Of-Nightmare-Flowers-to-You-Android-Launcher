package com.mkxpz.gamepad;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Full-screen table of game actions and the controller button(s) bound to
 * each. Tap an action, then press one button, or two buttons together, on
 * the controller. While this screen is open, controller input does not reach
 * the game (A = select, B = close, D-pad = move between rows).
 */
public class ControllerBindingsDialog extends Dialog
{
    private final ControllerBindings mBindings;
    private final Button[] mRowButtons = new Button[ControllerBindings.ACTIONS.length];
    private TextView mStatus;
    private Button mUnbind;

    // Capture state
    private int mCapturing = -1;
    private final Set<Integer> mCapDown = new HashSet<>();
    private final List<Integer> mCapSet = new ArrayList<>();
    private final boolean[] mTrigAxis = new boolean[2];

    public ControllerBindingsDialog(Context context, ControllerBindings bindings)
    {
        super(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        mBindings = bindings;
        build(context);
    }

    private int dp(int v)
    {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
            getContext().getResources().getDisplayMetrics());
    }

    private void build(Context ctx)
    {
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.rgb(18, 18, 18)));
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(12));

        TextView title = new TextView(ctx);
        title.setText("Controller buttons");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        root.addView(title);

        mStatus = new TextView(ctx);
        mStatus.setTextColor(Color.rgb(190, 190, 190));
        mStatus.setTextSize(14);
        mStatus.setPadding(0, dp(4), 0, dp(8));
        root.addView(mStatus);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout table = new LinearLayout(ctx);
        table.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(table);
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        for (int i = 0; i < ControllerBindings.ACTIONS.length; i++) {
            final int action = i;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, dp(2));

            TextView label = new TextView(ctx);
            label.setText(ControllerBindings.ACTIONS[i].label);
            label.setTextColor(Color.WHITE);
            label.setTextSize(16);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));

            Button b = new Button(ctx);
            b.setAllCaps(false);
            b.setOnClickListener(v -> startCapture(action));
            mRowButtons[i] = b;
            row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            label.setOnClickListener(v -> startCapture(action));
            table.addView(row);
        }

        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, dp(8), 0, 0);

        mUnbind = new Button(ctx);
        mUnbind.setAllCaps(false);
        mUnbind.setText("Unbind");
        mUnbind.setOnClickListener(v -> {
            if (mCapturing >= 0) {
                int a = mCapturing;
                stopCapture();
                mBindings.setBinding(a, new int[0]);
                refresh();
            }
        });
        bottom.addView(mUnbind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button defaults = new Button(ctx);
        defaults.setAllCaps(false);
        defaults.setText("Reset to defaults");
        defaults.setOnClickListener(v -> {
            stopCapture();
            mBindings.resetDefaults();
            refresh();
            Toast.makeText(getContext(), "Default controller buttons restored", Toast.LENGTH_SHORT).show();
        });
        bottom.addView(defaults, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button done = new Button(ctx);
        done.setAllCaps(false);
        done.setText("Done");
        done.setOnClickListener(v -> dismiss());
        bottom.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(bottom);
        setContentView(root);
        refresh();
    }

    private void refresh()
    {
        for (int i = 0; i < mRowButtons.length; i++) {
            Button b = mRowButtons[i];
            if (i == mCapturing) {
                b.setText("Press a button…");
                GradientDrawable g = new GradientDrawable();
                g.setColor(Color.rgb(60, 60, 140));
                g.setCornerRadius(dp(4));
                b.setBackground(g);
                b.setTextColor(Color.WHITE);
            } else {
                b.setText(mBindings.describe(i));
                b.setBackground(null);
                b.setBackgroundResource(android.R.drawable.btn_default);
                b.setTextColor(Color.BLACK);
            }
        }
        mUnbind.setEnabled(mCapturing >= 0);
        if (mCapturing >= 0)
            mStatus.setText("\"" + ControllerBindings.ACTIONS[mCapturing].label + "\": press a button, "
                + "or two buttons together (held 1 s in game). Tap the action again to cancel.");
        else
            mStatus.setText("Tap an action, then press the controller button(s) for it. "
                + "Movement uses the D-pad / left stick (side menu → Controller movement).");
    }

    private void startCapture(int action)
    {
        if (mCapturing == action) {
            stopCapture();
            refresh();
            return;
        }
        mCapturing = action;
        mCapDown.clear();
        mCapSet.clear();
        refresh();
    }

    private void stopCapture()
    {
        mCapturing = -1;
        mCapDown.clear();
        mCapSet.clear();
    }

    private void captureButton(int button, boolean down)
    {
        if (down) {
            if (mCapDown.add(button) && !mCapSet.contains(button) && mCapSet.size() < 2)
                mCapSet.add(button);
            return;
        }
        mCapDown.remove(button);
        if (!mCapDown.isEmpty() || mCapSet.isEmpty())
            return;
        int action = mCapturing;
        int[] b = new int[mCapSet.size()];
        for (int i = 0; i < b.length; i++)
            b[i] = mCapSet.get(i);
        stopCapture();
        int cleared = mBindings.setBinding(action, b);
        refresh();
        if (cleared >= 0)
            Toast.makeText(getContext(), "Removed from \"" + ControllerBindings.ACTIONS[cleared].label + "\"",
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent evt)
    {
        int code = evt.getKeyCode();
        boolean down = evt.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = evt.getAction() == KeyEvent.ACTION_UP;
        if (mCapturing >= 0 && ControllerBindings.isBindable(code)) {
            if ((down && evt.getRepeatCount() == 0) || up)
                captureButton(code, down);
            return true;
        }
        if (ControllerBindings.isBindable(code)) {
            // Controller navigation of this screen.
            if (up && code == KeyEvent.KEYCODE_BUTTON_A) {
                View f = getCurrentFocus();
                if (f != null)
                    f.performClick();
            } else if (up && code == KeyEvent.KEYCODE_BUTTON_B) {
                dismiss();
            }
            return true;
        }
        return super.dispatchKeyEvent(evt);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent evt)
    {
        // Analog triggers count as L2 / R2 buttons.
        if (evt.getAction() == MotionEvent.ACTION_MOVE) {
            float lt = Math.max(evt.getAxisValue(MotionEvent.AXIS_LTRIGGER), evt.getAxisValue(MotionEvent.AXIS_BRAKE));
            float rt = Math.max(evt.getAxisValue(MotionEvent.AXIS_RTRIGGER), evt.getAxisValue(MotionEvent.AXIS_GAS));
            boolean l = mTrigAxis[0] ? lt > 0.3f : lt > 0.6f;
            boolean r = mTrigAxis[1] ? rt > 0.3f : rt > 0.6f;
            if (l != mTrigAxis[0]) {
                mTrigAxis[0] = l;
                if (mCapturing >= 0)
                    captureButton(KeyEvent.KEYCODE_BUTTON_L2, l);
            }
            if (r != mTrigAxis[1]) {
                mTrigAxis[1] = r;
                if (mCapturing >= 0)
                    captureButton(KeyEvent.KEYCODE_BUTTON_R2, r);
            }
        }
        return super.dispatchGenericMotionEvent(evt);
    }
}
