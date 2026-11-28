package com.mkxpz.launcher;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Copies a player's own copy of the game from a folder picked with the
 * Storage Access Framework (ACTION_OPEN_DOCUMENT_TREE) into the app's storage,
 * where the engine can read it with plain file paths.
 *
 * <p>The player may pick either the language folder itself (the one holding
 * Game.ini, e.g. "en_us") or its parent ("CRADLE OF NIGHTMARE"); in the
 * latter case "en_us" is preferred and a sibling "Save" folder is imported
 * too.</p>
 */
public final class GameImporter
{
    public interface Progress
    {
        void onProgress(long copiedBytes, long totalBytes);
    }

    /** Result of locating the game inside the picked tree. */
    public static final class Located
    {
        public String gameDocId;   // folder holding Game.ini
        public String saveDocId;   // sibling "Save" folder, or null
    }

    private static final class Entry
    {
        String docId;
        String name;
        boolean dir;
        long size;
    }

    private GameImporter() { }

    private static List<Entry> children(ContentResolver cr, Uri tree, String docId)
    {
        List<Entry> out = new ArrayList<>();
        Uri uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        };
        try (Cursor c = cr.query(uri, cols, null, null, null)) {
            if (c == null)
                return out;
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.docId = c.getString(0);
                e.name = c.getString(1);
                e.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2));
                e.size = c.isNull(3) ? 0 : c.getLong(3);
                out.add(e);
            }
        }
        return out;
    }

    private static Entry child(List<Entry> list, String name, boolean dir)
    {
        for (Entry e : list)
            if (e.dir == dir && e.name != null && e.name.equalsIgnoreCase(name))
                return e;
        return null;
    }

    private static boolean isGameDir(ContentResolver cr, Uri tree, String docId)
    {
        List<Entry> kids = children(cr, tree, docId);
        Entry data = child(kids, "Data", true);
        return child(kids, "Game.ini", false) != null && data != null
            && child(children(cr, tree, data.docId), "Scripts.rvdata2", false) != null;
    }

    /** Finds the game folder in the picked tree, or returns null. */
    public static Located locate(ContentResolver cr, Uri tree)
    {
        String root = DocumentsContract.getTreeDocumentId(tree);
        Located loc = new Located();

        if (isGameDir(cr, tree, root)) {
            loc.gameDocId = root;
            return loc;
        }

        List<Entry> kids = children(cr, tree, root);
        Entry en = child(kids, "en_us", true);
        if (en != null && isGameDir(cr, tree, en.docId)) {
            loc.gameDocId = en.docId;
        } else {
            for (Entry e : kids) {
                if (e.dir && isGameDir(cr, tree, e.docId)) {
                    loc.gameDocId = e.docId;
                    break;
                }
            }
        }
        if (loc.gameDocId == null)
            return null;

        Entry save = child(kids, "Save", true);
        loc.saveDocId = save != null ? save.docId : null;
        return loc;
    }

    /** Windows-only files that are useless on Android. */
    private static boolean skip(Entry e)
    {
        String n = e.name.toLowerCase(Locale.ROOT);
        if (e.dir)
            return n.equals("steam");
        return n.endsWith(".exe") || n.endsWith(".dll") || n.startsWith("unins")
            || n.endsWith(".backup");
    }

    public static long totalSize(ContentResolver cr, Uri tree, String docId)
    {
        long sum = 0;
        for (Entry e : children(cr, tree, docId)) {
            if (skip(e))
                continue;
            sum += e.dir ? totalSize(cr, tree, e.docId) : e.size;
        }
        return sum;
    }

    /**
     * Recursively copies {@code docId} into {@code dest}.
     *
     * @param overwrite when false, existing files are left untouched (saves).
     */
    public static void copyTree(ContentResolver cr, Uri tree, String docId, File dest,
                                boolean overwrite, long[] copied, long total, Progress progress)
        throws IOException
    {
        if (!dest.isDirectory() && !dest.mkdirs())
            throw new IOException("Cannot create " + dest);

        byte[] buf = new byte[256 * 1024];
        for (Entry e : children(cr, tree, docId)) {
            if (skip(e) || e.name.contains("/") || e.name.equals("..") || e.name.equals("."))
                continue;
            File out = new File(dest, e.name);
            if (e.dir) {
                copyTree(cr, tree, e.docId, out, overwrite, copied, total, progress);
                continue;
            }
            if (!overwrite && out.exists()) {
                copied[0] += e.size;
                continue;
            }
            Uri src = DocumentsContract.buildDocumentUriUsingTree(tree, e.docId);
            try (InputStream in = cr.openInputStream(src);
                 OutputStream os = new FileOutputStream(out)) {
                if (in == null)
                    throw new IOException("Cannot read " + e.name);
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    copied[0] += n;
                    if (progress != null)
                        progress.onProgress(copied[0], total);
                }
            }
        }
    }

    public static void deleteRecursively(File f)
    {
        File[] kids = f.listFiles();
        if (kids != null)
            for (File k : kids)
                deleteRecursively(k);
        f.delete();
    }
}
