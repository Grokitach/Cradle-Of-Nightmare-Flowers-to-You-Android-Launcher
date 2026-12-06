package com.mkxpz;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup.LayoutParams;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.storage.StorageManager;
import android.os.storage.OnObbStateChangeListener;
import android.net.Uri;
import android.util.Log;
import android.util.TypedValue;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.libsdl.app.SDLActivity;
import com.mkxpz.gamepad.Gamepad;
import com.mkxpz.gamepad.GamepadConfig;
import com.mkxpz.gamepad.ControllerBindings;
import com.mkxpz.gamepad.ControllerBindingsDialog;
import com.mkxpz.launcher.SideMenu;
import com.mkxpz.launcher.ArchiveExtractor;
import com.mkxpz.launcher.GameImporter;
import com.mkxpz.launcher.SaveTransfer;

public class MainActivity extends SDLActivity
{
    // This activity inherits from SDLActivity activity.
    // Put your Java-side stuff here.

    private static final String TAG = "mkxp-z[Activity]";
    // Game files live in the app's own external files directory (e.g.
    // /storage/emulated/0/Android/data/com.mkxpz/files/mkxp-z), which needs no
    // storage permissions and is cleaned up on uninstall. Shared external
    // storage is deliberately not used for game assets.
    private static String GAME_PATH_DEFAULT;
    private static String GAME_PATH;
    private static String OBB_MAIN_FILENAME;
    private static boolean DEBUG = false;

    private static final String PREFS_NAME = "mkxpz_prefs";
    private static final String PREFS_GAME_PATH = "game_path";
    private static final String PREFS_FPS_OVERLAY = "fps_overlay_enabled";
    private static final int REQUEST_LOAD_ARCHIVE = 200;
    private static final int REQUEST_IMPORT_SAVES = 201;
    private static final int REQUEST_EXPORT_SAVES = 202;

    protected boolean mStarted = false;

    protected static Handler mMainHandler;
    protected static StorageManager mStorageManager;
    protected static Vibrator mVibrator;

    protected static TextView tvFps;

    // FPS overlay toggle, read from native code (eventthread.cpp) to decide
    // whether to stream FPS updates into the Java overlay. Set on the UI
    // thread when the user flips the menu switch; read on the native thread.
    // Marked volatile for cross-thread visibility.
    protected static volatile boolean fpsOverlayEnabled = false;

    // In-screen gamepad
    private final Gamepad mGamepad = new Gamepad();
    private boolean mGamepadInvisible = false;
    // User setting: false = on-screen controls fully disabled (e.g. AYN Thor,
    // or any device used with physical controls).
    private boolean mTouchControlsEnabled = true;
    private static final String PREFS_TOUCH_CONTROLS = "touch_controls_enabled";

    // Slide-out launcher menu
    private SideMenu mSideMenu;
    private boolean mEdgeTracking = false;
    private float mEdgeStartRawX = 0f;

    private void runSDLThread()
    {
        if (!mStarted) {
            Log.i(TAG, "Game path: " + GAME_PATH);
        }

        mStarted = true;

        // Run (resume) native SDL thread
        if (mHasMultiWindow) {
            resumeNativeThread();
        }
    }

    OnObbStateChangeListener obbListener = new OnObbStateChangeListener()
    {
        @Override
        public void onObbStateChange(String path, int state)
        {
            super.onObbStateChange(path, state);

            Log.v(TAG, "OBB state of " + path + " changed to " + state);

            switch (state)
            {
                case OnObbStateChangeListener.MOUNTED:
                    String obbPath = mStorageManager.getMountedObbPath(path);
                    Log.v(TAG, "OBB " + path + " is mounted to " + obbPath);
                    GAME_PATH = obbPath;
                    break;

                case OnObbStateChangeListener.UNMOUNTED:
                    Log.v(TAG, "OBB " + path + " is unmounted");
                    GAME_PATH = GAME_PATH_DEFAULT;
                    break;

                default:
                    Log.e(TAG, "Failed to mount OBB " + path + ": Got state " + state);
                    break;
            }

            runSDLThread();
        }
    };

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        if (requestCode == REQUEST_LOAD_ARCHIVE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                loadGameArchive(data.getData());
            }
        } else if (requestCode == REQUEST_IMPORT_SAVES) {
            if (resultCode == RESULT_OK && data != null) {
                importSaves(data);
            }
        } else if (requestCode == REQUEST_EXPORT_SAVES) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                exportSaves(data.getData());
            }
        } else if (requestCode == REQUEST_PICK_GAME_DIR) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                importGameFolder(data.getData());
            } else if (!mStarted) {
                mImportPromptShown = false; // picker cancelled: ask again
            }
        }
    }

    // ---------------------------------------------------------------------
    // Public (redistributable) build: the player imports their own game copy
    // ---------------------------------------------------------------------

    private static final int REQUEST_PICK_GAME_DIR = 203;
    private static final String PORT_DIR = "port";
    // MIDI soundbank: GeneralUser GS by S. Christian Collins
    // (https://schristiancollins.com/generaluser.php), GeneralUser GS License v2.0.
    private static final String SOUNDFONT = "GeneralUser-GS.sf2";
    // Performance mode: TimGM6mb by Tim Brechbill (GPL-2.0), a small single-layer
    // General MIDI bank that needs fewer synth voices than GeneralUser GS.
    private static final String SOUNDFONT_LIGHT = "TimGM6mb.sf2";
    private boolean mImporting = false;
    private boolean mImportPromptShown = false;

    @Override
    protected String[] getLibraries()
    {
        if (BuildConfig.BUNDLED_GAME)
            return super.getLibraries();
        // Load FluidSynth first (soname libfluidsynth.so.3) so the engine's
        // runtime dlopen("libfluidsynth.so.3") for MIDI finds it.
        String[] base = super.getLibraries();
        String[] libs = new String[base.length + 1];
        libs[0] = "fluidsynth";
        System.arraycopy(base, 0, libs, 1, base.length);
        return libs;
    }

    private File portDir()
    {
        return new File(GAME_PATH_DEFAULT, PORT_DIR);
    }

    private void startPublic()
    {
        if (mImporting || mImportPromptShown)
            return;

        try {
            installPortFiles();
        } catch (IOException e) {
            Toast.makeText(this, "Could not install port files: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }

        File game = new File(GAME_PATH_DEFAULT, BUNDLED_GAME_DIR);
        if (!hasGame(game)) {
            // Also accept a copy made over USB anywhere under the app folder.
            File found = findGameFolder(new File(GAME_PATH_DEFAULT));
            if (found != null)
                game = found;
        }

        if (hasGame(game)) {
            GAME_PATH = game.getAbsolutePath();
            try {
                writeMkxpConfig(game);
            } catch (Exception e) {
                Log.e(TAG, "Could not write mkxp.json: " + e);
            }
            mSideMenu.setGamePath(GAME_PATH);
            runSDLThread();
        } else {
            showImportPrompt();
        }
    }

    /** Copies assets/port/** (scripts, soundfont, licenses) once per app version. */
    private void installPortFiles() throws IOException
    {
        File dir = portDir();
        File marker = new File(dir, ".version");
        String version = String.valueOf(BuildConfig.VERSION_CODE);
        if (marker.isFile()) {
            try (FileInputStream in = new FileInputStream(marker)) {
                byte[] b = new byte[32];
                int n = in.read(b);
                if (n > 0 && new String(b, 0, n, StandardCharsets.UTF_8).trim().equals(version))
                    return;
            }
        }
        // Start clean so files dropped from a newer version don't linger.
        GameImporter.deleteRecursively(dir);
        copyAssetDir("port", dir);
        // Shown on the title screen by port/titlever.rb.
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new File(dir, "VERSION_NAME"))) {
            out.write(BuildConfig.VERSION_NAME.getBytes(StandardCharsets.UTF_8));
        }
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(marker)) {
            out.write(version.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void copyAssetDir(String assetPath, File dest) throws IOException
    {
        String[] names = getAssets().list(assetPath);
        if (names == null)
            return;
        if (!dest.isDirectory() && !dest.mkdirs())
            throw new IOException("Cannot create " + dest);
        for (String name : names) {
            String sub = assetPath + "/" + name;
            String[] grand = getAssets().list(sub);
            if (grand != null && grand.length > 0) {
                copyAssetDir(sub, new File(dest, name));
                continue;
            }
            try (InputStream in = getAssets().open(sub);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(new File(dest, name))) {
                byte[] buf = new byte[256 * 1024];
                int n;
                while ((n = in.read(buf)) > 0)
                    out.write(buf, 0, n);
            }
        }
    }

    private File soundFontFile()
    {
        File light = new File(portDir(), SOUNDFONT_LIGHT);
        if (performanceMode() && light.isFile())
            return light;
        return new File(portDir(), SOUNDFONT);
    }

    /** Engine settings for the imported game; regenerated on every launch. */
    private void writeMkxpConfig(File gameDir) throws Exception
    {
        org.json.JSONObject c = new org.json.JSONObject();
        c.put("rgssVersion", 3);
        c.put("windowTitle", "Cradle of Nightmare");
        c.put("defScreenW", 667);
        c.put("defScreenH", 487);
        c.put("fullscreen", true);
        c.put("fixedAspectRatio", true);
        c.put("vsync", true);
        c.put("enableReset", false);
        c.put("pathCache", true);
        // Adreno drivers lose a glClear() before glTexSubImage2D (text overlap).
        c.put("subImageFix", true);
        // Sharper picture: 2x rendering + integer scaling (performance mode:
        // native 1x rendering, much less GPU fill rate and memory).
        boolean perf = performanceMode();
        double hires = perf ? 1.0 : 2.0;
        c.put("enableHires", !perf);
        c.put("textureScalingFactor", hires);
        c.put("framebufferScalingFactor", hires);
        c.put("atlasScalingFactor", hires);
        c.put("frameSkip", false);
        c.put("integerScalingActive", true);
        c.put("integerScalingLastMile", true);
        c.put("smoothScaling", 1);
        // Compatibility fixes, applied around the game's unmodified scripts.
        c.put("preloadScript", new org.json.JSONArray().put(new File(portDir(), "preload.rb").getAbsolutePath()));
        c.put("postloadScript", new org.json.JSONArray()
            .put(new File(portDir(), "postload.rb").getAbsolutePath())
            .put(new File(portDir(), "quickskills.rb").getAbsolutePath())
            .put(new File(portDir(), "textscale.rb").getAbsolutePath())
            .put(new File(portDir(), "perf.rb").getAbsolutePath())
            .put(new File(portDir(), "titlever.rb").getAbsolutePath())
            .put(new File(portDir(), "mapedge.rb").getAbsolutePath())
            .put(new File(portDir(), "quicksave.rb").getAbsolutePath())
            .put(new File(portDir(), "atmosphere.rb").getAbsolutePath()));
        // Live MIDI playback through FluidSynth.
        c.put("midiSoundFont", soundFontFile().getAbsolutePath());
        c.put("midiChorus", true);
        c.put("midiReverb", true);

        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new File(gameDir, "mkxp.json"))) {
            out.write(c.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    private void showImportPrompt()
    {
        mImportPromptShown = true;
        String usbPath = "Android/data/" + getPackageName() + "/files/mkxp-z/" + BUNDLED_GAME_DIR;
        new android.app.AlertDialog.Builder(this)
            .setTitle(R.string.app_name)
            .setMessage(
                "This app plays Cradle of Nightmare: Flowers to You with the open-source " +
                "mkxp-z engine. It does not include the game: you need your own copy " +
                "(PC version, English).\n\n" +
                "Tap \"Select folder\" and choose the game's \"en_us\" folder, or the " +
                "\"CRADLE OF NIGHTMARE\" folder that contains it. The files are copied " +
                "into this app (about 1.8 GB free space needed). PC saves in a \"Save\" " +
                "folder next to it are imported too.\n\n" +
                "Alternatively, copy the \"en_us\" folder from a PC over USB to:\n" + usbPath +
                "\nthen restart the app.")
            .setCancelable(false)
            .setPositiveButton("Select folder", (d, w) -> pickGameFolder())
            .setNegativeButton("Quit", (d, w) -> finish())
            .show();
    }

    private void pickGameFolder()
    {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_PICK_GAME_DIR);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "No folder picker available on this device", Toast.LENGTH_LONG).show();
            mImportPromptShown = false;
        }
    }

    private void importGameFolder(Uri tree)
    {
        mImporting = true;
        final ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle(R.string.app_name);
        dialog.setMessage("Importing game files\u2026");
        dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(100);
        dialog.setCancelable(false);
        dialog.show();

        new Thread(() -> {
            String error = null;
            File dest = new File(GAME_PATH_DEFAULT, BUNDLED_GAME_DIR);
            try {
                android.content.ContentResolver cr = getContentResolver();
                GameImporter.Located loc = GameImporter.locate(cr, tree);
                if (loc == null)
                    throw new IOException("No game found in that folder. Pick the folder " +
                        "that contains Game.ini and Data (\"en_us\"), or its parent.");

                long total = GameImporter.totalSize(cr, tree, loc.gameDocId);
                final long[] copied = { 0 };
                final int[] lastPct = { -1 };
                GameImporter.deleteRecursively(dest);
                GameImporter.copyTree(cr, tree, loc.gameDocId, dest, true, copied, total,
                    (done, all) -> {
                        int pct = all > 0 ? (int) Math.min(100, done * 100 / all) : 0;
                        if (pct != lastPct[0]) {
                            lastPct[0] = pct;
                            runOnUiThread(() -> dialog.setProgress(pct));
                        }
                    });
                // PC saves: never overwrite saves already on the device.
                if (loc.saveDocId != null)
                    GameImporter.copyTree(cr, tree, loc.saveDocId,
                        new File(GAME_PATH_DEFAULT, "Save"), false, new long[] { 0 }, 0, null);
                if (!hasGame(dest))
                    throw new IOException("The copied folder is incomplete.");
            } catch (Exception e) {
                error = e.getMessage();
            }

            final String err = error;
            runOnUiThread(() -> {
                dialog.dismiss();
                mImporting = false;
                if (err != null) {
                    new android.app.AlertDialog.Builder(this)
                        .setTitle(R.string.app_name)
                        .setMessage("Import failed:\n" + err)
                        .setCancelable(false)
                        .setPositiveButton("Try again", (d, w) -> pickGameFolder())
                        .setNegativeButton("Quit", (d, w) -> finish())
                        .show();
                    return;
                }
                if (mStarted) {
                    // The Ruby VM cannot be restarted in-process.
                    restartApp();
                } else {
                    mImportPromptShown = false;
                    startPublic();
                }
            });
        }).start();
    }

    /** About text followed by every bundled license (assets/port/licenses). */
    private void showAbout()
    {
        StringBuilder sb = new StringBuilder();
        try {
            sb.append(readAsset("port/ABOUT.txt"));
            String[] lic = getAssets().list("port/licenses");
            if (lic != null) {
                java.util.Arrays.sort(lic);
                for (String name : lic) {
                    sb.append("\n\n==================== ").append(name)
                      .append(" ====================\n\n");
                    sb.append(readAsset("port/licenses/" + name));
                }
            }
        } catch (IOException e) {
            sb.append("Could not read license files: ").append(e.getMessage());
        }

        TextView tv = new TextView(this);
        tv.setText(sb.toString());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextIsSelectable(true);
        tv.setPadding(dpPx(16), dpPx(8), dpPx(16), dpPx(8));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(tv);

        new android.app.AlertDialog.Builder(this)
            .setTitle(R.string.about_licenses)
            .setView(sv)
            .setPositiveButton(android.R.string.ok, null)
            .show();
    }

    private String readAsset(String path) throws IOException
    {
        try (InputStream in = getAssets().open(path)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0)
                out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        // If SDL failed to initialize (for example a native library could not
        // be loaded), the SDL bootstrap already shows its own error dialog and
        // leaves the SDL context/surface unset. Don't build the overlay UI on
        // top of that, or we'd crash dereferencing a null context.
        if (mBrokenLibraries) {
            return;
        }

        // Game files live in the app's own external files directory.
        File gameRootBase = getExternalFilesDir(null);
        if (gameRootBase == null)
            gameRootBase = getFilesDir();
        GAME_PATH_DEFAULT = new File(gameRootBase, "mkxp-z").getAbsolutePath();
        GAME_PATH = GAME_PATH_DEFAULT;

        mMainHandler = new Handler(getMainLooper());
        mControllerBindings = new ControllerBindings(
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE), mMainHandler,
            new ControllerBindings.KeySink() {
                public void keyDown(int k) { SDLActivity.onNativeKeyDown(k); }
                public void keyUp(int k) { SDLActivity.onNativeKeyUp(k); }
            });

        mStorageManager = (StorageManager) getSystemService(STORAGE_SERVICE);
        mVibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        // Get main OBB filepath
        final String obbPrefix = "main"; // "main", "patch"
        final int obbVersion = 1;
        OBB_MAIN_FILENAME = getObbDir() + "/" + obbPrefix + "." + obbVersion + "." + getPackageName() + ".obb";

        // Get Debug flag
        try {
            ActivityInfo actInfo = getPackageManager().getActivityInfo(this.getComponentName(), PackageManager.GET_META_DATA);
            DEBUG = actInfo.metaData.getBoolean("mkxp_debug");
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Failed to set debug flag: " + e);
            e.printStackTrace();
        }

        // Setup in-screen gamepad
        mGamepadInvisible = (isAndroidTV() || isChromebook());
        GamepadConfig gpadConfig = new GamepadConfig();
        mGamepad.init(gpadConfig, mGamepadInvisible);
        // The on-screen RESET button (F9) only fires after being held, see applyResetHold.
        mGamepad.setOnKeyDownListener(key -> {
            if (key == KeyEvent.KEYCODE_F9) { mResetPad = true; applyResetHold(); }
            else SDLActivity.onNativeKeyDown(key);
        });
        mGamepad.setOnKeyUpListener(key -> {
            if (key == KeyEvent.KEYCODE_F9) { mResetPad = false; applyResetHold(); }
            else SDLActivity.onNativeKeyUp(key);
        });
        mGamepad.setPreferences(getSharedPreferences(PREFS_NAME, MODE_PRIVATE));

        if (mLayout != null) {
            mGamepad.attachTo(this, mLayout);
        }
        mTouchControlsEnabled = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getBoolean(PREFS_TOUCH_CONTROLS, true);
        mGamepad.setEnabled(mTouchControlsEnabled);
        mMoveInput = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getInt(PREFS_MOVE_INPUT, MOVE_BOTH);
        // On-screen movement control follows the controller setting:
        // D-pad only -> D-pad, otherwise (stick or both) -> joystick.
        mGamepad.setJoystick(mMoveInput != MOVE_DPAD);
        mCrtShader = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getInt(PREFS_CRT_SHADER, 0);
        applyCrtShader();

        // Setup FPS textview (a high-visibility overlay in the top-left corner).
        tvFps = new TextView(this);
        tvFps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvFps.setTextColor(Color.WHITE);
        tvFps.setTypeface(Typeface.DEFAULT_BOLD);
        tvFps.setShadowLayer(2f, 0f, 1f, Color.BLACK);

        GradientDrawable fpsBg = new GradientDrawable();
        fpsBg.setColor(0xCC000000);
        fpsBg.setCornerRadius(dpPx(6));
        tvFps.setBackground(fpsBg);
        tvFps.setPadding(dpPx(10), dpPx(4), dpPx(10), dpPx(4));
        tvFps.setVisibility(View.GONE);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.setMargins(16, 16, 0, 0);
        tvFps.setLayoutParams(params);

        mLayout.addView(tvFps);

        // The game is bundled in the APK (assets/game.zip) and extracted to a
        // fixed folder, so the path never comes from user preferences.
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        GAME_PATH = new File(GAME_PATH_DEFAULT, BUNDLED_GAME_DIR).getAbsolutePath();

        // Restore the FPS overlay toggle.
        fpsOverlayEnabled = prefs.getBoolean(PREFS_FPS_OVERLAY, false);

        // Setup the slide-out game launcher menu (on top of the SDL surface).
        mSideMenu = new SideMenu(this, mLayout);
        mSideMenu.setGamePath(GAME_PATH);
        mSideMenu.setFpsOverlayEnabled(fpsOverlayEnabled);
        mSideMenu.setOnFpsOverlayToggleListener(this::setFpsOverlayEnabled);
        mSideMenu.setTouchControlsEnabled(mTouchControlsEnabled);
        mSideMenu.setOnTouchControlsToggleListener(this::setTouchControlsEnabled);
        mSideMenu.setOnEditLayoutListener(this::editPadLayout);
        mSideMenu.setOnControllerBindingsListener(this::showControllerBindings);
        if (!BuildConfig.BUNDLED_GAME) {
            mSideMenu.setPerformanceMode(performanceMode(), performanceInfo());
            mSideMenu.setOnPerformanceModeListener(this::setPerformanceMode);
        }
        mSideMenu.setMoveInput(mMoveInput);
        mSideMenu.setOnMoveInputChangeListener(this::setMoveInput);
        mSideMenu.setCrtShader(mCrtShader);
        mSideMenu.setOnCrtShaderChangeListener(this::setCrtShader);
        mTextScale = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getInt(PREFS_TEXT_SCALE, 100);
        writeTextScale();
        mSideMenu.setTextScale(mTextScale);
        mSideMenu.setOnTextScaleChangeListener(this::setTextScale);
        mAtmoDark = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREFS_ATMO_DARK, 0);
        mAtmoFog = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREFS_ATMO_FOG, 0);
        writeAtmosphere();
        mSideMenu.setAtmosphere(mAtmoDark, mAtmoFog);
        mSideMenu.setOnAtmosphereChangeListener(this::setAtmosphere);
        if (!BuildConfig.BUNDLED_GAME) {
            mSideMenu.setOnLoadArchiveListener(this::pickGameFolder);
            mSideMenu.setOnAboutListener(this::showAbout);
        }
        mSideMenu.setOnImportSavesListener(this::pickImportSaves);
        mSideMenu.setOnExportSavesListener(this::pickExportSaves);

        // Briefly hint at the grab handle on first launch.
        mSideMenu.revealHandle();
    }

    // ---------------------------------------------------------------------
    // Bundled game (assets/game.zip -> <external files>/mkxp-z/CradleOfNightmare)
    // ---------------------------------------------------------------------

    private static final String BUNDLED_GAME_ASSET = "game.zip";
    private static final String BUNDLED_GAME_DIR = "CradleOfNightmare";
    private static final String BUNDLED_MARKER = ".installed_version";

    private boolean mInstalling = false;

    private File bundledMarker()
    {
        return new File(GAME_PATH_DEFAULT, BUNDLED_MARKER);
    }

    private boolean isBundledGameInstalled()
    {
        File marker = bundledMarker();
        if (!marker.isFile() || !hasGame(new File(GAME_PATH)))
            return false;
        try (FileInputStream in = new FileInputStream(marker)) {
            byte[] buf = new byte[64];
            int n = in.read(buf);
            String v = n > 0 ? new String(buf, 0, n, StandardCharsets.UTF_8).trim() : "";
            return v.equals(String.valueOf(BuildConfig.VERSION_CODE));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Extracts the bundled game on first launch (or after an app update),
     * then starts the engine. Existing files are overwritten in place, so the
     * player's Save/ folder inside the game directory is preserved.
     */
    private void installBundledGameThenRun()
    {
        if (mInstalling)
            return;
        mInstalling = true;

        final long total = assetLength(BUNDLED_GAME_ASSET);

        final ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle(getString(R.string.app_name));
        dialog.setMessage("Installing game data (first launch only)…");
        dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(100);
        dialog.setCancelable(false);
        dialog.show();

        new Thread(() -> {
            boolean ok = false;
            String error = null;
            File root = new File(GAME_PATH_DEFAULT);
            bundledMarker().delete();

            try (InputStream raw = getAssets().open(BUNDLED_GAME_ASSET);
                 CountingInputStream in = new CountingInputStream(raw)) {
                final long[] lastPct = { -1 };
                ok = ArchiveExtractor.extract(in, root, new ArchiveExtractor.ProgressListener()
                {
                    @Override
                    public void onProgress(String entryName)
                    {
                        if (total <= 0)
                            return;
                        long pct = Math.min(100, in.count * 100 / total);
                        if (pct != lastPct[0]) {
                            lastPct[0] = pct;
                            runOnUiThread(() -> dialog.setProgress((int) pct));
                        }
                    }

                    @Override
                    public void onError(String message)
                    {
                        Log.e(TAG, "Extract: " + message);
                    }
                });
            } catch (IOException e) {
                error = e.getMessage();
            }

            if (ok && hasGame(new File(GAME_PATH))) {
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(bundledMarker())) {
                    out.write(String.valueOf(BuildConfig.VERSION_CODE).getBytes(StandardCharsets.UTF_8));
                } catch (IOException e) {
                    Log.w(TAG, "Could not write install marker: " + e);
                }
            } else {
                ok = false;
            }

            final boolean success = ok;
            final String err = error;
            runOnUiThread(() -> {
                dialog.dismiss();
                mInstalling = false;
                if (!success) {
                    new android.app.AlertDialog.Builder(this)
                        .setTitle(R.string.app_name)
                        .setMessage("Could not install the game data" +
                            (err != null ? ":\n" + err : ".") +
                            "\n\nMake sure about 2 GB of storage is free, then try again.")
                        .setCancelable(false)
                        .setPositiveButton("Retry", (d, w) -> installBundledGameThenRun())
                        .setNegativeButton("Quit", (d, w) -> finish())
                        .show();
                    return;
                }
                mSideMenu.setGamePath(GAME_PATH);
                runSDLThread();
            });
        }).start();
    }

    private long assetLength(String name)
    {
        try (android.content.res.AssetFileDescriptor fd = getAssets().openFd(name)) {
            return fd.getLength();
        } catch (IOException e) {
            return -1; // compressed asset: no progress percentage
        }
    }

    private static final class CountingInputStream extends java.io.FilterInputStream
    {
        volatile long count = 0;

        CountingInputStream(InputStream in) { super(in); }

        @Override
        public int read() throws IOException
        {
            int b = super.read();
            if (b >= 0) count++;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException
        {
            int n = super.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }

        @Override
        public long skip(long n) throws IOException
        {
            long s = super.skip(n);
            if (s > 0) count += s;
            return s;
        }
    }

    @Override
    protected void onStart()
    {
        super.onStart();

        if (!mStarted && !BuildConfig.BUNDLED_GAME) {
            startPublic();
        } else if (!mStarted) {
            if (isBundledGameInstalled()) {
                Log.v(TAG, "Game found in " + GAME_PATH + ", starting");
                runSDLThread();
            } else {
                Log.v(TAG, "Installing bundled game into " + GAME_PATH);
                installBundledGameThenRun();
            }
        } else {
            // onStart: Resume SDL thread
            runSDLThread();
        }
    }

    @Override
    protected void onDestroy()
    {
        super.onDestroy();

        // HACK: Exiting the JVM (process) since Ruby does not like when we
        // try to re-initialize the Ruby VM in mkxp-z (JNI native library)
        // that leads to segmentation fault, even after cleaning up the VM.
        System.exit(0);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent evt)
    {
        if (
            evt.getKeyCode() != KeyEvent.KEYCODE_BACK &&
            evt.getKeyCode() != KeyEvent.KEYCODE_VOLUME_UP &&
            evt.getKeyCode() != KeyEvent.KEYCODE_VOLUME_DOWN &&
            evt.getKeyCode() != KeyEvent.KEYCODE_VOLUME_MUTE &&
            evt.getKeyCode() != KeyEvent.KEYCODE_HEADSETHOOK
        ) {
            // Hide gamepad view on key events when visible
            if (mTouchControlsEnabled && !mGamepadInvisible && !mGamepad.isEditingLayout()) {
                mGamepad.hideView();
                mGamepadInvisible = true;
            }
        }

        // Physical controller D-pad buttons go through the movement setting.
        boolean controllerKey = isFromController(evt.getDevice())
            || (evt.getSource() & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD;
        // Controller buttons (not directions) -> game actions, as set up in
        // side menu -> Controller buttons (gamepad/ControllerBindings.java).
        if (controllerKey && ControllerBindings.isBindable(evt.getKeyCode())) {
            int code = evt.getKeyCode();
            boolean down = evt.getAction() == KeyEvent.ACTION_DOWN;
            if (code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2) {
                // Triggers can also arrive as axes; both are merged in applyTriggers.
                mTrigKey[code == KeyEvent.KEYCODE_BUTTON_L2 ? 0 : 1] = down;
                applyTriggers();
            } else if (down && evt.getRepeatCount() == 0) {
                mControllerBindings.onButton(code, true);
            } else if (evt.getAction() == KeyEvent.ACTION_UP) {
                mControllerBindings.onButton(code, false);
            }
            return true;
        }

        if (controllerKey && dirIndex(evt.getKeyCode()) >= 0) {
            int dir = dirIndex(evt.getKeyCode());
            if (evt.getAction() == KeyEvent.ACTION_DOWN)
                mKeyDir[dir] = mMoveInput != MOVE_STICK;
            else if (evt.getAction() == KeyEvent.ACTION_UP)
                mKeyDir[dir] = false;
            applyDirections();
            return true;
        }

        if (mGamepad.processGamepadEvent(evt))
            return true;

        return super.dispatchKeyEvent(evt);
    }

    // ---------------------------------------------------------------------
    // Movement from physical controllers (D-pad and/or left stick)
    // ---------------------------------------------------------------------

    // CRT filter (engine post-process, see shader/crt.frag in the engine)
    private static final String PREFS_CRT_SHADER = "crt_shader";
    private int mCrtShader = 0;
    private static native void nativeSetCrtShader(int mode);

    private void applyCrtShader()
    {
        try {
            nativeSetCrtShader(mCrtShader);
        } catch (UnsatisfiedLinkError e) {
            Log.w("mkxp-z", "CRT filter unavailable: " + e);
        }
    }

    // Text size (public build, read live by assets/port/textscale.rb)
    private static final String PREFS_TEXT_SCALE = "text_scale";
    private int mTextScale = 100;

    private void writeTextScale()
    {
        try {
            File f = new File(new File(GAME_PATH).getParentFile(), "text_scale.txt");
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            out.write(String.valueOf(mTextScale).getBytes());
            out.close();
        } catch (Exception e) {
            Log.w("mkxp-z", "Could not write text scale: " + e);
        }
    }

    private void setTextScale(int percent)
    {
        mTextScale = percent;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putInt(PREFS_TEXT_SCALE, percent)
            .apply();
        writeTextScale();
    }

    // Darkness / fog mods (public build, read live by assets/port/atmosphere.rb)
    private static final String PREFS_ATMO_DARK = "atmo_dark";
    private static final String PREFS_ATMO_FOG = "atmo_fog";
    private int mAtmoDark = 0;
    private int mAtmoFog = 0;

    private void writeAtmosphere()
    {
        try {
            File f = new File(new File(GAME_PATH).getParentFile(), "atmosphere.txt");
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            out.write(("dark=" + mAtmoDark + "\nfog=" + mAtmoFog + "\n").getBytes());
            out.close();
        } catch (Exception e) {
            Log.w("mkxp-z", "Could not write atmosphere settings: " + e);
        }
    }

    private void setAtmosphere(int dark, int fog)
    {
        mAtmoDark = dark;
        mAtmoFog = fog;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putInt(PREFS_ATMO_DARK, dark)
            .putInt(PREFS_ATMO_FOG, fog)
            .apply();
        writeAtmosphere();
    }

    private void setCrtShader(int mode)
    {
        mCrtShader = mode;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putInt(PREFS_CRT_SHADER, mode)
            .apply();
        applyCrtShader();
    }

    static final int MOVE_BOTH = 0;   // D-pad + left stick (default)
    static final int MOVE_DPAD = 1;   // D-pad only
    static final int MOVE_STICK = 2;  // left stick only
    private static final String PREFS_MOVE_INPUT = "move_input";
    private static final float STICK_DEADZONE = 0.5f;
    private static final int[] DIR_KEYS = {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
    };

    private int mMoveInput = MOVE_BOTH;
    private final boolean[] mHatDir = new boolean[4];   // D-pad reported as hat axes
    private final boolean[] mKeyDir = new boolean[4];   // D-pad reported as keys
    private final boolean[] mStickDir = new boolean[4]; // left analog stick
    private final boolean[] mDirDown = new boolean[4];  // what the engine currently sees

    private static int dirIndex(int keycode)
    {
        for (int i = 0; i < DIR_KEYS.length; i++)
            if (DIR_KEYS[i] == keycode)
                return i;
        return -1;
    }

    private static boolean isFromController(android.view.InputDevice dev)
    {
        if (dev == null)
            return false;
        int s = dev.getSources();
        return (s & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD
            || (s & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK;
    }

    private static void setDirs(boolean[] out, float x, float y, float threshold)
    {
        out[0] = y < -threshold;
        out[1] = y > threshold;
        out[2] = x < -threshold;
        out[3] = x > threshold;
    }

    /** Sends arrow key presses/releases so the engine sees the combined state. */
    private void applyDirections()
    {
        for (int i = 0; i < 4; i++) {
            boolean want = mHatDir[i] || mKeyDir[i] || mStickDir[i];
            if (want != mDirDown[i]) {
                mDirDown[i] = want;
                if (want)
                    SDLActivity.onNativeKeyDown(DIR_KEYS[i]);
                else
                    SDLActivity.onNativeKeyUp(DIR_KEYS[i]);
            }
        }
    }

    private ControllerBindings mControllerBindings;

    private void showControllerBindings()
    {
        mControllerBindings.releaseAll();
        new ControllerBindingsDialog(this, mControllerBindings).show();
    }

    // Triggers reported as buttons and/or as analog axes, merged into one
    // L2 / R2 button for the controller bindings.
    private static final int[] TRIGGER_BUTTONS = { KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 };
    private final boolean[] mTrigKey = new boolean[2];   // triggers reported as buttons
    private final boolean[] mTrigAxis = new boolean[2];  // triggers reported as axes
    private final boolean[] mTrigPhys = new boolean[2];  // merged state given to the bindings

    private void applyTriggers()
    {
        for (int i = 0; i < 2; i++) {
            boolean phys = mTrigKey[i] || mTrigAxis[i];
            if (phys != mTrigPhys[i]) {
                mTrigPhys[i] = phys;
                mControllerBindings.onButton(TRIGGER_BUTTONS[i], phys);
            }
        }
    }

    private void releaseDirections()
    {
        java.util.Arrays.fill(mTrigKey, false);
        java.util.Arrays.fill(mTrigAxis, false);
        applyTriggers();
        mControllerBindings.releaseAll();
        java.util.Arrays.fill(mHatDir, false);
        java.util.Arrays.fill(mKeyDir, false);
        java.util.Arrays.fill(mStickDir, false);
        applyDirections();
    }

    private void setMoveInput(int mode)
    {
        mMoveInput = mode;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putInt(PREFS_MOVE_INPUT, mode)
            .apply();
        mGamepad.setJoystick(mode != MOVE_DPAD);
        releaseDirections();
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent evt)
    {
        // Controller sticks/hats: translate to arrow keys ourselves (instead of
        // SDL's controller mapping) so the D-pad / left stick choice applies.
        // RPG Maker only uses directions here; triggers and the right stick
        // are not bound to anything in this game.
        boolean controllerMotion = isFromController(evt.getDevice())
            || (evt.getSource() & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK;
        if (evt.getAction() == MotionEvent.ACTION_MOVE && controllerMotion) {
            if (mMoveInput != MOVE_STICK)
                setDirs(mHatDir, evt.getAxisValue(MotionEvent.AXIS_HAT_X),
                    evt.getAxisValue(MotionEvent.AXIS_HAT_Y), 0.5f);
            else
                java.util.Arrays.fill(mHatDir, false);

            if (mMoveInput != MOVE_DPAD)
                setDirs(mStickDir, evt.getAxisValue(MotionEvent.AXIS_X),
                    evt.getAxisValue(MotionEvent.AXIS_Y), STICK_DEADZONE);
            else
                java.util.Arrays.fill(mStickDir, false);

            applyDirections();

            // Analog triggers (with hysteresis) -> quick-skill keys F7/F8.
            float lt = Math.max(evt.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                                evt.getAxisValue(MotionEvent.AXIS_BRAKE));
            float rt = Math.max(evt.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                                evt.getAxisValue(MotionEvent.AXIS_GAS));
            mTrigAxis[0] = mTrigAxis[0] ? lt > 0.3f : lt > 0.6f;
            mTrigAxis[1] = mTrigAxis[1] ? rt > 0.3f : rt > 0.6f;
            applyTriggers();
            return true;
        }
        return super.dispatchGenericMotionEvent(evt);
    }

    @Override
    protected void onPause()
    {
        // Never leave a direction stuck down while the app is in background.
        releaseDirections();
        super.onPause();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent evt)
    {
        // Slide-out menu: a swipe left from the right screen edge opens it.
        handleEdgeSwipe(evt);

        // Show gamepad view on touch when hidden (but not while the menu is open).
        if (mTouchControlsEnabled && (mSideMenu == null || !mSideMenu.isOpen()) && mGamepadInvisible) {
            mGamepad.showView();
            mGamepadInvisible = false;
        }

        return super.dispatchTouchEvent(evt);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent evt)
    {
        if (mGamepad.processDPadEvent(evt))
            return true;

        return super.onGenericMotionEvent(evt);
    }

    /**
     * This method is for arguments for launching native mkxp-z.
     *
     * @return arguments for the mkxp-z
     */
    @Override
    protected String[] getArguments()
    {
        String[] args;

        if (DEBUG) {
            // Arguments in Debug mode
            args = new String[] { "debug" };
        } else {
            // Arguments in normal mode
            args = new String[] {};
        }

        return args;
    }

    /**
     * This static method is used in native mkxp-z. (see eventthread.cpp)
     * This method updates text with given FPS count to FPS TextView in Activity.
     */
    @SuppressLint("SetTextI18n")
    @SuppressWarnings("unused")
    private static void updateFPSText(int num)
    {
        if (!fpsOverlayEnabled)
            return;

        mMainHandler.post(() -> {
            tvFps.setText(num + " FPS");
            tvFps.setVisibility(View.VISIBLE);
        });
    }

    /**
     * Applies the FPS overlay toggle (from the slide-out menu) and persists it;
     * the native side (eventthread.cpp) reads {@link #fpsOverlayEnabled} to
     * know whether to stream updates. The overlay becomes visible once the
     * first FPS value arrives (see {@link #updateFPSText}).
     */
    private void setFpsOverlayEnabled(boolean enabled)
    {
        fpsOverlayEnabled = enabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(PREFS_FPS_OVERLAY, enabled)
            .apply();

        if (!enabled)
            tvFps.setVisibility(View.GONE);
    }

    /** Side menu "Edit on-screen layout": turns the pad on if needed. */
    private void editPadLayout()
    {
        if (!mTouchControlsEnabled) {
            setTouchControlsEnabled(true);
            mSideMenu.setTouchControlsEnabled(true);
        }
        mGamepadInvisible = false;
        mGamepad.startLayoutEdit(() ->
            Toast.makeText(this, "On-screen layout saved", Toast.LENGTH_SHORT).show());
    }

    // ---------------------------------------------------------------------
    // Soft reset: the game itself returns to the title screen on F9. Holding
    // the on-screen RESET button for a second sends a short F9 press, so a stray
    // tap does not lose unsaved progress (controller: see ControllerBindings).
    // ---------------------------------------------------------------------

    private static final int RESET_HOLD_MS = 1000;
    private boolean mResetPad = false;
    private boolean mResetPending = false;
    private final Runnable mResetFire = () -> {
        mResetPending = false;
        SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_F9);
        mMainHandler.postDelayed(() -> SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_F9), 150);
    };

    private void applyResetHold()
    {
        boolean want = mResetPad;
        if (want && !mResetPending) {
            mResetPending = true;
            mMainHandler.postDelayed(mResetFire, RESET_HOLD_MS);
        } else if (!want && mResetPending) {
            mResetPending = false;
            mMainHandler.removeCallbacks(mResetFire);
        }
    }

    // ---------------------------------------------------------------------
    // Performance mode (public build): 1x rendering instead of 2x hi-res and
    // the lighter TimGM6mb MIDI soundbank. Off by default; suggested on Mali GPUs.
    // Applied through mkxp.json, so it takes effect after a restart.
    // ---------------------------------------------------------------------

    private static final String PREFS_PERF_MODE = "performance_mode";
    private static final String PREFS_GPU = "gpu_renderer";

    /** GL_RENDERER of this device, queried once with a throwaway context. */
    private String gpuRenderer()
    {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String cached = prefs.getString(PREFS_GPU, null);
        if (cached != null)
            return cached;
        String renderer = "";
        android.opengl.EGLDisplay dpy = android.opengl.EGL14.eglGetDisplay(android.opengl.EGL14.EGL_DEFAULT_DISPLAY);
        try {
            int[] ver = new int[2];
            if (android.opengl.EGL14.eglInitialize(dpy, ver, 0, ver, 1)) {
                int[] attrs = {
                    android.opengl.EGL14.EGL_RENDERABLE_TYPE, android.opengl.EGL14.EGL_OPENGL_ES2_BIT,
                    android.opengl.EGL14.EGL_SURFACE_TYPE, android.opengl.EGL14.EGL_PBUFFER_BIT,
                    android.opengl.EGL14.EGL_NONE };
                android.opengl.EGLConfig[] cfg = new android.opengl.EGLConfig[1];
                int[] n = new int[1];
                if (android.opengl.EGL14.eglChooseConfig(dpy, attrs, 0, cfg, 0, 1, n, 0) && n[0] > 0) {
                    android.opengl.EGLContext ctx = android.opengl.EGL14.eglCreateContext(dpy, cfg[0],
                        android.opengl.EGL14.EGL_NO_CONTEXT,
                        new int[] { android.opengl.EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, android.opengl.EGL14.EGL_NONE }, 0);
                    android.opengl.EGLSurface surf = android.opengl.EGL14.eglCreatePbufferSurface(dpy, cfg[0],
                        new int[] { android.opengl.EGL14.EGL_WIDTH, 1, android.opengl.EGL14.EGL_HEIGHT, 1,
                                    android.opengl.EGL14.EGL_NONE }, 0);
                    if (android.opengl.EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) {
                        String r = android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_RENDERER);
                        renderer = r != null ? r : "";
                    }
                    // The display stays initialized: SDL uses the same one.
                    android.opengl.EGL14.eglMakeCurrent(dpy, android.opengl.EGL14.EGL_NO_SURFACE,
                        android.opengl.EGL14.EGL_NO_SURFACE, android.opengl.EGL14.EGL_NO_CONTEXT);
                    android.opengl.EGL14.eglDestroySurface(dpy, surf);
                    android.opengl.EGL14.eglDestroyContext(dpy, ctx);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "GPU query failed: " + e);
        }
        prefs.edit().putString(PREFS_GPU, renderer).apply();
        return renderer;
    }

    private boolean isMaliGpu()
    {
        return gpuRenderer().toLowerCase(Locale.ROOT).contains("mali");
    }

    private boolean performanceMode()
    {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getBoolean(PREFS_PERF_MODE, false);
    }

    private String performanceInfo()
    {
        String gpu = gpuRenderer();
        return "GPU: " + (gpu.isEmpty() ? "unknown" : gpu) +
            (isMaliGpu() ? " (Mali: performance mode recommended)" : "") +
            "\nLower resolution and lighter music effects. Applies after a restart.";
    }

    private void setPerformanceMode(boolean enabled)
    {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(PREFS_PERF_MODE, enabled)
            .commit();
        new android.app.AlertDialog.Builder(this)
            .setTitle("Performance mode " + (enabled ? "on" : "off"))
            .setMessage("The change applies when the game restarts.\n" +
                "Restart now? Progress since your last save will be lost.")
            .setPositiveButton("Restart now", (d, w) -> restartApp())
            .setNegativeButton("Later", null)
            .show();
    }

    private void setTouchControlsEnabled(boolean enabled)
    {
        mTouchControlsEnabled = enabled;
        mGamepadInvisible = false;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(PREFS_TOUCH_CONTROLS, enabled)
            .apply();
        mGamepad.setEnabled(enabled);
    }

    /**
     * This static method is used in native mkxp-z. (see systemImpl.cpp)
     * This method returns a string of current device locale tag. (e.g. "en_US")
     *
     * @return string of locale tag
     */
    @SuppressWarnings("unused")
    private static String getSystemLanguage()
    {
        return Locale.getDefault().toString();
    }

    /**
     * This static method is used in native mkxp-z. (see android-binding.cpp)
     * This method returns a boolean indicating that the device has a vibrator or not.
     *
     * @return boolean
     */
    @SuppressWarnings("unused")
    private static boolean hasVibrator()
    {
        return mVibrator.hasVibrator();
    }

    /**
     * This static method is used in native mkxp-z. (see android-binding.cpp)
     * This method makes the device vibrate for the given number of milliseconds.
     *
     * @param duration milliseconds duration of vibration
     */
    @SuppressWarnings("unused")
    private static void vibrate(int duration)
    {
        if (duration >= 10000) {
            duration = 10000;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mVibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.EFFECT_HEAVY_CLICK));
        } else {
            mVibrator.vibrate(duration);
        }
    }

    /**
     * This static method is used in native mkxp-z. (see android-binding.cpp)
     * This method turns off the current device vibration.
     */
    @SuppressWarnings("unused")
    private static void vibrateStop()
    {
        mVibrator.cancel();
    }

    /**
     * This static method is used in native mkxp-z. (see android-binding.cpp)
     * This method returns a boolean indicating the app is in multi window mode or not.
     * (Multi-window mode is supported from Android 7.0 Nougat (API 24) and higher.)
     *
     * @param activity current MainActivity instance
     * @return boolean
     */
    @SuppressWarnings("unused")
    private static boolean inMultiWindow(Activity activity)
    {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInMultiWindowMode();
    }

    /**
     * Launches the system file picker so the user can select a game archive.
     */
    private void pickGameArchive()
    {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        // .obb files have no standard MIME type, so also allow octet-stream.
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
            "application/zip",
            "application/x-zip-compressed",
            "application/octet-stream"
        });
        startActivityForResult(intent, REQUEST_LOAD_ARCHIVE);
    }

    /**
     * Launches the system file picker (multi-select) so the user can choose
     * save files to import into the game folder.
     */
    private void pickImportSaves()
    {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        // .rxdata/.rvdata files have no standard MIME type.
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
            "application/octet-stream",
            "application/x-rpgmaker"
        });
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, REQUEST_IMPORT_SAVES);
    }

    /**
     * Launches the system folder picker so the user can choose where to export
     * the game's save files.
     */
    private void pickExportSaves()
    {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(intent, REQUEST_EXPORT_SAVES);
    }

    /**
     * The directories where the game may keep its save files. RPG Maker's
     * {@code save_data} writes into the game folder, but games that use
     * mkxp's {@code System.data_directory} store saves in the app's private
     * data directory instead, so both are covered.
     */
    private File[] saveRoots()
    {
        // Cradle of Nightmare keeps its saves in <game>/Save (Save001.rvdata2,
        // ...). Only that folder is used, so Data/*.rvdata2 is never exported.
        // The public build runs the game's own scripts, which save to "../Save".
        File saveDir = BuildConfig.BUNDLED_GAME
            ? new File(GAME_PATH, "Save")
            : new File(new File(GAME_PATH).getParentFile(), "Save");
        saveDir.mkdirs();
        return new File[] { saveDir };
    }

    /**
     * Copies the user-selected save documents into the game folder.
     */
    private void importSaves(Intent data)
    {
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null)
                    uris.add(uri);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }

        if (uris.isEmpty())
            return;

        final ProgressDialog dialog = new ProgressDialog(this);
        dialog.setMessage("Importing save data\u2026");
        dialog.setCancelable(false);
        dialog.show();

        final File[] roots = saveRoots();

        new Thread(() -> {
            final int imported = SaveTransfer.importSaves(MainActivity.this, uris, roots);

            runOnUiThread(() -> {
                dialog.dismiss();

                if (imported == 0) {
                    Toast.makeText(MainActivity.this,
                        "No save files were imported", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(MainActivity.this,
                        "Imported " + imported + " save file" + (imported == 1 ? "" : "s"),
                        Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /**
     * Copies the game's save files into the user-selected folder.
     */
    private void exportSaves(Uri treeUri)
    {
        // Keep access to the chosen folder so the exported files stay readable.
        try {
            getContentResolver().takePersistableUriPermission(treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            Log.w(TAG, "Could not persist access to " + treeUri, e);
        }

        final ProgressDialog dialog = new ProgressDialog(this);
        dialog.setMessage("Exporting save data\u2026");
        dialog.setCancelable(false);
        dialog.show();

        final File[] roots = saveRoots();

        new Thread(() -> {
            final int total = SaveTransfer.findSaveFiles(roots).size();
            final int exported = SaveTransfer.exportSaves(MainActivity.this, treeUri, roots);

            runOnUiThread(() -> {
                dialog.dismiss();

                if (total == 0) {
                    Toast.makeText(MainActivity.this,
                        "No save data found to export", Toast.LENGTH_LONG).show();
                } else if (exported < total) {
                    Toast.makeText(MainActivity.this,
                        "Exported " + exported + " of " + total + " save files",
                        Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(MainActivity.this,
                        "Exported " + exported + " save file" + (exported == 1 ? "" : "s"),
                        Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /**
     * Extracts the selected archive into the game folder, then starts (or
     * restarts) the native game.
     */
    private void loadGameArchive(Uri uri)
    {
        final ProgressDialog dialog = new ProgressDialog(this);
        dialog.setMessage("Extracting game archive\u2026");
        dialog.setCancelable(false);
        dialog.show();

        new Thread(() -> {
            boolean success = false;
            String error = null;

            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null)
                    throw new IOException("Could not open the selected file");

                File destRoot = new File(GAME_PATH_DEFAULT);
                success = ArchiveExtractor.extract(in, destRoot, new ArchiveExtractor.ProgressListener()
                {
                    @Override
                    public void onProgress(String entryName) { }

                    @Override
                    public void onError(String message)
                    {
                        runOnUiThread(() ->
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                });
            } catch (IOException e) {
                error = e.getMessage();
            }

            final boolean ok = success;
            final String err = error;

            runOnUiThread(() -> {
                dialog.dismiss();

                if (!ok) {
                    Toast.makeText(MainActivity.this, "Failed to extract archive" +
                        (err != null ? ": " + err : ""), Toast.LENGTH_LONG).show();
                    return;
                }

                File gameFolder = findGameFolder(new File(GAME_PATH_DEFAULT));
                if (gameFolder == null) {
                    Toast.makeText(MainActivity.this,
                        "No game found in archive (missing Game.ini / game .ini)", Toast.LENGTH_LONG).show();
                    return;
                }

                GAME_PATH = gameFolder.getAbsolutePath();
                persistGamePath(GAME_PATH);
                mSideMenu.setGamePath(GAME_PATH);

                if (!mStarted) {
                    mSideMenu.close();
                    runSDLThread();
                } else {
                    // Ruby can't be re-initialized in-process, so relaunch.
                    Toast.makeText(MainActivity.this, "Game loaded, restarting\u2026",
                        Toast.LENGTH_SHORT).show();
                    restartApp();
                }
            });
        }).start();
    }

    /**
     * Searches for the directory that actually contains a game, starting from
     * {@code root} and descending into its subdirectories.
     *
     * @return the game folder, or {@code null} if none was found.
     */
    private static File findGameFolder(File root)
    {
        if (findGameIni(root) != null)
            return root;

        File[] children = root.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    File found = findGameFolder(child);
                    if (found != null)
                        return found;
                }
            }
        }
        return null;
    }

    /**
     * @return true when {@code dir} looks like a game folder.
     */
    private static boolean hasGame(File dir)
    {
        return findGameIni(dir) != null;
    }

    /**
     * Locates the game's INI file inside {@code dir}.
     *
     * <p>By default mkxp-z reads {@code Game.ini}, but a game may rename its
     * executable (and therefore its {@code .ini} and {@code .rgssad} files) and
     * declare the new name via the {@code execName} option in its
     * {@code mkxp.json} (e.g. {@code "execName": "Uranium"} makes mkxp-z look
     * for {@code Uranium.ini}).</p>
     *
     * @return the game INI file, or {@code null} if {@code dir} has none.
     */
    private static File findGameIni(File dir)
    {
        if (dir == null || !dir.isDirectory())
            return null;

        File gameIni = new File(dir, "Game.ini");
        if (gameIni.isFile())
            return gameIni;

        String execName = readExecName(new File(dir, "mkxp.json"));
        if (execName != null && !execName.isEmpty()) {
            File ini = new File(dir, execName + ".ini");
            if (ini.isFile())
                return ini;
        }

        return null;
    }

    /**
     * Extracts the {@code execName} value from a game's {@code mkxp.json}.
     *
     * <p>mkxp-z's config file is JSON with {@code //} comments, so rather than
     * parsing it fully we just look for the {@code "execName": "..."} pair.</p>
     *
     * @return the configured executable name, or {@code null} if unset/unreadable.
     */
    private static String readExecName(File mkxpJson)
    {
        if (mkxpJson == null || !mkxpJson.isFile())
            return null;

        StringBuilder sb = new StringBuilder();
        try (FileInputStream in = new FileInputStream(mkxpJson)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            return null;
        }

        Matcher m = Pattern.compile("\"execName\"\\s*:\\s*\"([^\"]+)\"").matcher(sb.toString());
        return m.find() ? m.group(1) : null;
    }

    private void persistGamePath(String path)
    {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(PREFS_GAME_PATH, path)
            .apply();
    }

    private int dpPx(int value)
    {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    /**
     * Exits the process after scheduling a fresh launch, so a newly loaded
     * game can be booted cleanly (the Ruby VM cannot be re-initialized in the
     * running process).
     */
    private void restartApp()
    {
        // RestartActivity (separate process) kills this process and launches a
        // fresh MainActivity from the foreground (allowed on all versions).
        try {
            Intent intent = new Intent(this, RestartActivity.class);
            intent.putExtra(RestartActivity.EXTRA_MAIN_PID, android.os.Process.myPid());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to restart", e);
            System.exit(0);
        }
    }

    private void handleEdgeSwipe(MotionEvent evt)
    {
        if (mSideMenu == null)
            return;

        int action = evt.getActionMasked();
        float density = getResources().getDisplayMetrics().density;
        float edgeWidth = 40f * density;
        float slop = 24f * density;

        if (action == MotionEvent.ACTION_DOWN) {
            if (!mSideMenu.isOpen() && !mGamepad.isEditingLayout()
                    && evt.getX() > mLayout.getWidth() - edgeWidth) {
                mEdgeTracking = true;
                mEdgeStartRawX = evt.getRawX();
                mSideMenu.revealHandle();
            } else {
                mEdgeTracking = false;
            }
        } else if (mEdgeTracking) {
            if (action == MotionEvent.ACTION_MOVE) {
                if (mEdgeStartRawX - evt.getRawX() > slop) {
                    mEdgeTracking = false;
                    mSideMenu.open();
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mEdgeTracking = false;
            }
        }
    }
}
