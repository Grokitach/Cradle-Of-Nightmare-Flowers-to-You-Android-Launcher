package com.mkxpz.gamepad;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.util.AttributeSet;

import com.mkxpz.utils.DirectionUtils;
import com.mkxpz.utils.DirectionUtils.Direction;

public class GamepadDPad extends GamepadButton
{
    private Direction angle = Direction.UNKNOWN;
    public Boolean isDiagonal = false;

    // Joystick look: round base + knob following the finger, 8 directions
    // with a dead zone (used when the movement setting includes the stick).
    // The D-pad bitmap set by GamepadButton is simply not drawn in this mode.
    private boolean mJoystick = false;
    private float mKnobX = 0, mKnobY = 0;
    private final Paint mBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mKnobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    {
        mBasePaint.setColor(0x66202020);
        mRingPaint.setColor(0x55FFFFFF);
        mRingPaint.setStyle(Paint.Style.STROKE);
        mKnobPaint.setColor(0xB0505050);
    }

    public void setJoystick(boolean joystick)
    {
        if (mJoystick == joystick)
            return;
        releaseAll();
        mJoystick = joystick;
        mKnobX = mKnobY = 0;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas)
    {
        if (!mJoystick) {
            super.onDraw(canvas);
            return;
        }
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy);
        mRingPaint.setStrokeWidth(r * 0.04f);
        canvas.drawCircle(cx, cy, r * 0.94f, mBasePaint);
        canvas.drawCircle(cx, cy, r * 0.94f, mRingPaint);
        canvas.drawCircle(cx + mKnobX, cy + mKnobY, r * 0.40f, mKnobPaint);
        canvas.drawCircle(cx + mKnobX, cy + mKnobY, r * 0.40f, mRingPaint);
    }

    private void releaseAll()
    {
        sendDir(angle, false);
        angle = Direction.UNKNOWN;
    }

    private void sendDir(Direction d, boolean down)
    {
        int[] keys;
        switch (d) {
            case UP: keys = new int[]{KeyEvent.KEYCODE_DPAD_UP}; break;
            case UP_RIGHT: keys = new int[]{KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT}; break;
            case UP_LEFT: keys = new int[]{KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT}; break;
            case DOWN: keys = new int[]{KeyEvent.KEYCODE_DPAD_DOWN}; break;
            case DOWN_RIGHT: keys = new int[]{KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT}; break;
            case DOWN_LEFT: keys = new int[]{KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT}; break;
            case RIGHT: keys = new int[]{KeyEvent.KEYCODE_DPAD_RIGHT}; break;
            case LEFT: keys = new int[]{KeyEvent.KEYCODE_DPAD_LEFT}; break;
            default: return;
        }
        for (int k : keys) {
            if (down)
                mOnKeyDownListener.onKeyDown(k);
            else
                mOnKeyUpListener.onKeyUp(k);
        }
    }

    private boolean onJoystickTouch(MotionEvent evt)
    {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy);
        switch (evt.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float dx = evt.getX() - cx, dy = evt.getY() - cy;
                float dist = (float) Math.hypot(dx, dy);
                float max = r * 0.54f;
                if (dist > max) {
                    mKnobX = dx * max / dist;
                    mKnobY = dy * max / dist;
                } else {
                    mKnobX = dx;
                    mKnobY = dy;
                }
                Direction nAngle = dist < r * 0.22f ? Direction.UNKNOWN
                    : DirectionUtils.getAngle(cx, evt.getX(), cy, evt.getY(), true);
                if (nAngle != angle) {
                    sendDir(angle, false);
                    angle = nAngle;
                    sendDir(angle, true);
                }
                invalidate();
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_OUTSIDE:
                releaseAll();
                mKnobX = mKnobY = 0;
                invalidate();
                break;
        }
        return true;
    }

    private OnKeyDownListener mOnKeyDownListener = key -> {};
    private OnKeyUpListener mOnKeyUpListener = key -> {};

    public void setOnKeyDownListener(OnKeyDownListener onKeyDownListener)
    {
        mOnKeyDownListener = onKeyDownListener;
    }

    public void setOnKeyUpListener(OnKeyUpListener onKeyUpListener)
    {
        mOnKeyUpListener = onKeyUpListener;
    }

    public GamepadDPad(Context context)
    {
        super(context);
    }

    public GamepadDPad(Context context, AttributeSet attrs)
    {
        super(context, attrs);
    }

    public GamepadDPad(Context context, AttributeSet attrs, int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
    }

    public GamepadDPad(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes)
    {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent evt)
    {
        if (mJoystick)
            return onJoystickTouch(evt);

        float initX = this.getWidth() / 2f;
        float initY = this.getHeight() / 2f;
        float posX;
        float posY;

        switch (evt.getAction())
        {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_POINTER_DOWN:
                posX = evt.getX();
                posY = evt.getY();

                Direction nAngle = DirectionUtils.getAngle(initX, posX, initY, posY, isDiagonal);

                if (angle == nAngle) {
                    return false;
                } else {
                    switch (angle)
                    {
                        case UP:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                            break;

                        case UP_RIGHT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case UP_LEFT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;

                        case DOWN:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                            break;

                        case DOWN_RIGHT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case DOWN_LEFT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;

                        case RIGHT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case LEFT:
                            mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;
                    }

                    angle = nAngle;

                    switch (angle)
                    {
                        case UP:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_UP);
                            break;

                        case UP_RIGHT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_UP);
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case UP_LEFT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_UP);
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;

                        case DOWN:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN);
                            break;

                        case DOWN_RIGHT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN);
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case DOWN_LEFT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN);
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;

                        case RIGHT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT);
                            break;

                        case LEFT:
                            mOnKeyDownListener.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT);
                            break;
                    }
                }

                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_OUTSIDE:
                switch (angle)
                {
                    case UP:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                        break;

                    case UP_RIGHT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                        break;

                    case UP_LEFT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                        break;

                    case DOWN:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                        break;

                    case DOWN_RIGHT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                        break;

                    case DOWN_LEFT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                        break;

                    case RIGHT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
                        break;

                    case LEFT:
                        mOnKeyUpListener.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
                        break;
                }

                angle = Direction.UNKNOWN;

                break;
        }

        return true;
    }
}