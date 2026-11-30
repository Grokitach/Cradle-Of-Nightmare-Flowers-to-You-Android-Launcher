package com.mkxpz.gamepad;

import android.view.KeyEvent;

public class GamepadConfig
{
    /** In-screen gamepad settings **/

    // Opacity of view elements in percentage (default: 30)
    public Integer opacity = 30;

    // View elements scale in percentage (default: 100)
    public Integer scale = 100;

    // Whether use diagonal (8-way) movement on D-Pad (default: false)
    public Boolean diagonalMovement = false;

    /** Key bindings for each RGSS input **/
    public final Integer keycodeA = KeyEvent.KEYCODE_Z;
    public final Integer keycodeB = KeyEvent.KEYCODE_X;
    public final Integer keycodeC = KeyEvent.KEYCODE_C;
    public final Integer keycodeX = KeyEvent.KEYCODE_A;
    public final Integer keycodeY = KeyEvent.KEYCODE_S;
    public final Integer keycodeZ = KeyEvent.KEYCODE_D;
    public final Integer keycodeL = KeyEvent.KEYCODE_Q;
    public final Integer keycodeR = KeyEvent.KEYCODE_W;
    // Quick-skill triggers: the game never uses F7/F8 (see quickskills.rb)
    public final Integer keycodeL2 = KeyEvent.KEYCODE_F7;
    public final Integer keycodeR2 = KeyEvent.KEYCODE_F8;
    public final Integer keycodeCTRL = KeyEvent.KEYCODE_CTRL_LEFT;
    public final Integer keycodeALT = KeyEvent.KEYCODE_ALT_LEFT;
    public final Integer keycodeSHIFT = KeyEvent.KEYCODE_SHIFT_LEFT;
    // Soft reset: the game returns to the title on F9 (sent after a 1 s hold)
    public final Integer keycodeF9 = KeyEvent.KEYCODE_F9;
    // Quick save to slot 1 (assets/port/quicksave.rb)
    public final Integer keycodeF10 = KeyEvent.KEYCODE_F10;
}