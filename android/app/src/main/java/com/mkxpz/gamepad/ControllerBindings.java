package com.mkxpz.gamepad;

import android.content.SharedPreferences;
import android.os.Handler;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Physical controller buttons -> game actions, editable by the player.
 *
 * Each action is bound to one button, to a combination of two buttons held
 * together for HOLD_MS, or to nothing. Directions are not part of this: the
 * D-pad / left stick keep following the "Controller movement" setting.
 *
 * A single button that is also part of a combination reaches the game
 * COMBO_MS after it is pressed, so pressing the combination does not trigger
 * the single-button action first.
 */
public class ControllerBindings
{
    public interface KeySink
    {
        void keyDown(int keycode);
        void keyUp(int keycode);
    }

    public static final int HOLD_MS = 1000;
    private static final int COMBO_MS = 120;
    private static final int TAP_MS = 150;
    private static final String PREF = "pad_bind_";

    public static final class Action
    {
        public final String id;
        public final String label;
        /** Keyboard key sent to the engine (see the game keys in quickskills.rb etc.). */
        public final int keycode;
        /** Fires only after HOLD_MS even when bound to a single button. */
        public final boolean holdOnly;
        /** Sent as a short press when fired (instead of following the button). */
        public final boolean tap;
        final int[] defaults;

        Action(String id, String label, int keycode, boolean holdOnly, boolean tap, int... defaults)
        {
            this.id = id;
            this.label = label;
            this.keycode = keycode;
            this.holdOnly = holdOnly;
            this.tap = tap;
            this.defaults = defaults;
        }
    }

    // Defaults = the behaviour before custom bindings existed.
    public static final Action[] ACTIONS = {
        new Action("confirm", "Confirm", KeyEvent.KEYCODE_Z, false, false, KeyEvent.KEYCODE_BUTTON_A),
        new Action("cancel", "Cancel / Menu", KeyEvent.KEYCODE_X, false, false, KeyEvent.KEYCODE_BUTTON_B),
        new Action("dash", "Dash (Shift)", KeyEvent.KEYCODE_SHIFT_LEFT, false, false, KeyEvent.KEYCODE_BUTTON_X),
        new Action("ctrl", "Skip text / battle speed (Ctrl)", KeyEvent.KEYCODE_CTRL_LEFT, false, false, KeyEvent.KEYCODE_BUTTON_Y),
        new Action("pageup", "Page up / Q", KeyEvent.KEYCODE_Q, false, false, KeyEvent.KEYCODE_BUTTON_L1),
        new Action("pagedown", "Page down / W", KeyEvent.KEYCODE_W, false, false, KeyEvent.KEYCODE_BUTTON_R1),
        new Action("skill1", "Quick skill 1 (L2)", KeyEvent.KEYCODE_F7, false, false, KeyEvent.KEYCODE_BUTTON_L2),
        new Action("skill2", "Quick skill 2 (R2)", KeyEvent.KEYCODE_F8, false, false, KeyEvent.KEYCODE_BUTTON_R2),
        new Action("reset", "Soft reset (title screen)", KeyEvent.KEYCODE_F9, true, true,
                   KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1),
        new Action("quicksave", "Quick save (Memory 1)", KeyEvent.KEYCODE_F10, false, true,
                   KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2),
    };

    private final SharedPreferences mPrefs;
    private final Handler mHandler;
    private final KeySink mSink;
    private final int[][] mBinding = new int[ACTIONS.length][];

    public ControllerBindings(SharedPreferences prefs, Handler handler, KeySink sink)
    {
        mPrefs = prefs;
        mHandler = handler;
        mSink = sink;
        load();
    }

    // ------------------------------------------------------------------
    // Bindings
    // ------------------------------------------------------------------

    private void load()
    {
        for (int i = 0; i < ACTIONS.length; i++) {
            String s = mPrefs.getString(PREF + ACTIONS[i].id, null);
            mBinding[i] = s == null ? ACTIONS[i].defaults.clone() : parse(s);
        }
    }

    private static int[] parse(String s)
    {
        if (s.isEmpty())
            return new int[0];
        try {
            String[] parts = s.split("\\+");
            int[] r = new int[Math.min(parts.length, 2)];
            for (int i = 0; i < r.length; i++)
                r[i] = Integer.parseInt(parts[i]);
            return r;
        } catch (NumberFormatException e) {
            return new int[0];
        }
    }

    private void store(int i)
    {
        StringBuilder sb = new StringBuilder();
        for (int k : mBinding[i]) {
            if (sb.length() > 0)
                sb.append('+');
            sb.append(k);
        }
        mPrefs.edit().putString(PREF + ACTIONS[i].id, sb.toString()).apply();
    }

    public int[] getBinding(int action)
    {
        return mBinding[action].clone();
    }

    /**
     * Binds an action. Any other action that had exactly the same button(s)
     * is unbound; its index is returned (or -1).
     */
    public int setBinding(int action, int[] buttons)
    {
        releaseAll();
        int[] b = normalize(buttons);
        int cleared = -1;
        if (b.length > 0) {
            for (int i = 0; i < ACTIONS.length; i++) {
                if (i != action && Arrays.equals(normalize(mBinding[i]), b)) {
                    mBinding[i] = new int[0];
                    store(i);
                    cleared = i;
                }
            }
        }
        mBinding[action] = b;
        store(action);
        return cleared;
    }

    public void resetDefaults()
    {
        releaseAll();
        SharedPreferences.Editor e = mPrefs.edit();
        for (int i = 0; i < ACTIONS.length; i++) {
            mBinding[i] = ACTIONS[i].defaults.clone();
            e.remove(PREF + ACTIONS[i].id);
        }
        e.apply();
    }

    private static int[] normalize(int[] b)
    {
        int[] r = b.clone();
        Arrays.sort(r);
        return r;
    }

    public String describe(int action)
    {
        int[] b = mBinding[action];
        if (b.length == 0)
            return "—";
        if (b.length == 1)
            return buttonName(b[0]) + (ACTIONS[action].holdOnly ? " (hold 1 s)" : "");
        return buttonName(b[0]) + " + " + buttonName(b[1]) + " (hold 1 s)";
    }

    public static String buttonName(int keycode)
    {
        switch (keycode) {
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "L3";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "R3";
            case KeyEvent.KEYCODE_BUTTON_START: return "Start";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Select";
            case KeyEvent.KEYCODE_BUTTON_MODE: return "Mode";
        }
        String s = KeyEvent.keyCodeToString(keycode);
        if (s.startsWith("KEYCODE_BUTTON_"))
            s = s.substring("KEYCODE_BUTTON_".length());
        else if (s.startsWith("KEYCODE_"))
            s = s.substring("KEYCODE_".length());
        if (s.matches("\\d+"))
            return "Button " + s;
        return s;
    }

    /** Buttons that can be bound (directions excluded). */
    public static boolean isBindable(int keycode)
    {
        return KeyEvent.isGamepadButton(keycode);
    }

    // ------------------------------------------------------------------
    // Routing
    // ------------------------------------------------------------------

    private final Set<Integer> mHeld = new HashSet<>();
    // Buttons waiting COMBO_MS before their single action is sent.
    private final Map<Integer, Runnable> mWaiting = new HashMap<>();
    // Button -> action whose key is currently held down in the engine.
    private final Map<Integer, Integer> mSent = new HashMap<>();
    // Buttons used by an active combination: ignored until released.
    private final Set<Integer> mConsumed = new HashSet<>();
    // Hold timers: action -> buttons that must stay held.
    private final Map<Integer, int[]> mHolding = new HashMap<>();
    private final Map<Integer, Runnable> mHoldFire = new HashMap<>();

    private int singleAction(int button)
    {
        for (int i = 0; i < ACTIONS.length; i++)
            if (mBinding[i].length == 1 && mBinding[i][0] == button)
                return i;
        return -1;
    }

    private boolean inCombination(int button)
    {
        for (int[] b : mBinding)
            if (b.length == 2 && (b[0] == button || b[1] == button))
                return true;
        return false;
    }

    /** @return true if the button is bindable (the event is consumed). */
    public boolean onButton(int button, boolean down)
    {
        if (!isBindable(button))
            return false;
        if (down)
            press(button);
        else
            release(button);
        return true;
    }

    private void press(int button)
    {
        if (!mHeld.add(button))
            return;

        // Completes a combination?
        for (int i = 0; i < ACTIONS.length; i++) {
            int[] b = mBinding[i];
            if (b.length != 2 || (b[0] != button && b[1] != button))
                continue;
            int other = b[0] == button ? b[1] : b[0];
            if (!mHeld.contains(other))
                continue;
            for (int k : b) {
                Runnable w = mWaiting.remove(k);
                if (w != null)
                    mHandler.removeCallbacks(w);
                mConsumed.add(k);
            }
            startHold(i, b);
            return;
        }

        if (singleAction(button) < 0)
            return;
        if (inCombination(button)) {
            Runnable w = () -> {
                mWaiting.remove(button);
                if (mHeld.contains(button) && !mConsumed.contains(button))
                    sendSingle(button);
            };
            mWaiting.put(button, w);
            mHandler.postDelayed(w, COMBO_MS);
        } else {
            sendSingle(button);
        }
    }

    private void release(int button)
    {
        if (!mHeld.remove(button))
            return;
        Runnable w = mWaiting.remove(button);
        if (w != null) {
            // Released before it was sent: still a normal short press.
            mHandler.removeCallbacks(w);
            int a = singleAction(button);
            if (a >= 0 && !ACTIONS[a].holdOnly && !mConsumed.contains(button)) {
                mSink.keyDown(ACTIONS[a].keycode);
                final int key = ACTIONS[a].keycode;
                mHandler.postDelayed(() -> mSink.keyUp(key), 100);
            }
        }
        Integer a = mSent.remove(button);
        if (a != null)
            mSink.keyUp(ACTIONS[a].keycode);
        mConsumed.remove(button);
        // Cancel hold timers that needed this button.
        for (Integer act : new ArrayList<>(mHolding.keySet())) {
            for (int k : mHolding.get(act)) {
                if (k == button) {
                    cancelHold(act);
                    break;
                }
            }
        }
    }

    private void sendSingle(int button)
    {
        int a = singleAction(button);
        if (a < 0)
            return;
        Action act = ACTIONS[a];
        if (act.holdOnly) {
            startHold(a, new int[] { button });
        } else if (act.tap) {
            fireTap(act.keycode);
        } else {
            mSink.keyDown(act.keycode);
            mSent.put(button, a);
        }
    }

    private void startHold(int action, int[] buttons)
    {
        if (mHolding.containsKey(action))
            return;
        Runnable fire = () -> {
            mHolding.remove(action);
            mHoldFire.remove(action);
            fireTap(ACTIONS[action].keycode);
        };
        mHolding.put(action, buttons);
        mHoldFire.put(action, fire);
        mHandler.postDelayed(fire, HOLD_MS);
    }

    private void cancelHold(int action)
    {
        mHolding.remove(action);
        Runnable r = mHoldFire.remove(action);
        if (r != null)
            mHandler.removeCallbacks(r);
    }

    private void fireTap(int keycode)
    {
        mSink.keyDown(keycode);
        mHandler.postDelayed(() -> mSink.keyUp(keycode), TAP_MS);
    }

    /** Lets go of everything (app paused, bindings edited). */
    public void releaseAll()
    {
        for (Integer b : new ArrayList<>(mHeld))
            release(b);
        for (Runnable r : mWaiting.values())
            mHandler.removeCallbacks(r);
        mWaiting.clear();
        for (Integer a : new ArrayList<>(mHolding.keySet()))
            cancelHold(a);
        mConsumed.clear();
    }
}
