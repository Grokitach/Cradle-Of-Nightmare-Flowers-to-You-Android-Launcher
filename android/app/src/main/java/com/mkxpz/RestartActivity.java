package com.mkxpz;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;

/**
 * Restarts the game process. The Ruby VM cannot be re-initialised in-process,
 * and scheduling a relaunch with AlarmManager is blocked on recent Android
 * versions (background activity start restrictions). This transient activity
 * runs in its own process (":restart"), kills the game process, starts a
 * fresh MainActivity while it is itself in the foreground, then exits.
 */
public class RestartActivity extends Activity
{
    static final String EXTRA_MAIN_PID = "main_pid";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        int pid = getIntent().getIntExtra(EXTRA_MAIN_PID, -1);
        if (pid > 0)
            Process.killProcess(pid);

        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);

        finish();
        Runtime.getRuntime().exit(0);
    }
}
