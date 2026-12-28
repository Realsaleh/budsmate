package com.pixelspark.freebuds;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves the debug log txt from cacheDir for ACTION_SEND sharing.
 *
 * Hardened: exactly one allowlisted file name, read-only mode only,
 * and a canonical-path check so no symlink/traversal can escape the
 * cache directory. The provider itself is not exported; access is
 * granted per-URI to the share target only.
 */
public class LogFileProvider extends ContentProvider {
    static final String LOG_FILE_NAME = "freebuds-log.txt";

    @Override public boolean onCreate() { return true; }

    private File allowedFile(Uri uri) throws FileNotFoundException {
        if (uri == null || !LOG_FILE_NAME.equals(uri.getLastPathSegment())
                || !("/" + LOG_FILE_NAME).equals(uri.getPath())) {
            throw new FileNotFoundException("not allowed");
        }
        try {
            File cacheDir = getContext().getCacheDir().getCanonicalFile();
            File f = new File(cacheDir, LOG_FILE_NAME).getCanonicalFile();
            if (!cacheDir.equals(f.getParentFile())
                    || !LOG_FILE_NAME.equals(f.getName())) {
                throw new FileNotFoundException("not allowed");
            }
            return f;
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException("not allowed");
        }
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new FileNotFoundException("read-only");
        }
        return ParcelFileDescriptor.open(allowedFile(uri),
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return uri != null && LOG_FILE_NAME.equals(uri.getLastPathSegment())
                ? "text/plain" : null;
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
