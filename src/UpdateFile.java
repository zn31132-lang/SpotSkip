package local.spotskip;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Shares only the checked update with the Android installer via a temporary read grant. */
public final class UpdateFile extends ContentProvider {
  static final Uri URI = Uri.parse("content://local.spotskip.update/SpotSkip-arm64.apk");
  static final String TYPE = "application/vnd.android.package-archive";

  static File file(Context c) {
    return new File(c.getCacheDir(), "verified.apk");
  }

  public boolean onCreate() {
    return true;
  }

  public String getType(Uri uri) {
    return URI.equals(uri) ? TYPE : null;
  }

  public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    Context c = getContext();
    if (!URI.equals(uri) || !"r".equals(mode) || !Updates.ready(c, Updates.available(c)))
      throw new FileNotFoundException();
    return ParcelFileDescriptor.open(file(c), ParcelFileDescriptor.MODE_READ_ONLY);
  }

  public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
    if (!URI.equals(uri)) return null;
    String[] names =
        columns == null
            ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
            : columns;
    MatrixCursor result = new MatrixCursor(names);
    MatrixCursor.RowBuilder row = result.newRow();
    for (String column : names) {
      if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(Release.APK);
      else if (OpenableColumns.SIZE.equals(column)) row.add(file(getContext()).length());
      else row.add(null);
    }
    return result;
  }

  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  public int update(Uri u, ContentValues v, String s, String[] a) {
    throw new UnsupportedOperationException();
  }

  public int delete(Uri u, String s, String[] a) {
    throw new UnsupportedOperationException();
  }
}
