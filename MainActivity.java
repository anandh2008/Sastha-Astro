package com.sastha.horoscope;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.content.SharedPreferences;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.getcapacitor.BridgeActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WebView webView = getBridge().getWebView();
        webView.addJavascriptInterface(new PrintBridge(webView), "AndroidPrint");
        webView.addJavascriptInterface(new ShareBridge(), "AndroidShare");
    }

    /* ---------- Backup folder (user picks a folder in internal storage; kept across app restarts) ---------- */
    private static final int REQ_BK_FOLDER = 7711;

    private String folderLabel(String uriStr) {
        try {
            Uri t = Uri.parse(uriStr);
            String id = DocumentsContract.getTreeDocumentId(t);
            int c = id.indexOf(':');
            String path = c >= 0 ? id.substring(c + 1) : id;
            boolean prim = id.startsWith("primary");
            return (prim ? "Internal storage/" : "SD card/") + path;
        } catch (Exception e) {
            return "Folder";
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_BK_FOLDER || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri tree = data.getData();
            getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getSharedPreferences("sastha", MODE_PRIVATE).edit().putString("bkTree", tree.toString()).apply();
            final String label = folderLabel(tree.toString()).replace("\\", "\\\\").replace("'", "\\'");
            getBridge().getWebView().post(new Runnable() {
                @Override
                public void run() {
                    getBridge().getWebView().evaluateJavascript("window.onBkFolder&&window.onBkFolder('" + label + "')", null);
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Folder தேர்வு பிழை: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /* ---------- PDF print (window.print) : unchanged behaviour ---------- */
    public class PrintBridge {
        private final WebView view;

        PrintBridge(WebView v) {
            this.view = v;
        }

        @JavascriptInterface
        public void print(final String title) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                    String name = (title == null || title.trim().isEmpty()) ? "Sastha Astro" : title.trim();
                    PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(name);
                    pm.print(name, adapter, new PrintAttributes.Builder().build());
                }
            });
        }
    }

    /* ---------- Share / Save (WhatsApp, Instagram Story, Gallery, Downloads) ---------- */
    public class ShareBridge {

        private void toast(final String msg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            });
        }

        private Uri cacheUri(String b64, String name) throws Exception {
            byte[] data = Base64.decode(b64, Base64.DEFAULT);
            File dir = new File(getCacheDir(), "share");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, name);
            FileOutputStream os = new FileOutputStream(f);
            os.write(data);
            os.close();
            return FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", f);
        }

        private boolean trySend(Intent i) {
            try {
                startActivity(i);
                return true;
            } catch (ActivityNotFoundException e) {
                return false;
            } catch (Exception e) {
                return false;
            }
        }

        private Intent sendIntent(Uri uri, String mime, String text, String pkg) {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            if (text != null && text.length() > 0) i.putExtra(Intent.EXTRA_TEXT, text);
            i.setClipData(ClipData.newRawUri("", uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (pkg != null) i.setPackage(pkg);
            return i;
        }

        /** target: whatsapp | instagram_story | any */
        @JavascriptInterface
        public void shareFile(final String b64, final String name, final String mime, final String text, final String target) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Uri uri = cacheUri(b64, name);
                        boolean done = false;
                        if ("whatsapp".equals(target)) {
                            done = trySend(sendIntent(uri, mime, text, "com.whatsapp"))
                                    || trySend(sendIntent(uri, mime, text, "com.whatsapp.w4b"));
                            if (!done) toast("WhatsApp இல்லை; வேறு app தேர்ந்தெடுங்க");
                        } else if ("instagram_story".equals(target)) {
                            Intent st = new Intent("com.instagram.share.ADD_TO_STORY");
                            st.setDataAndType(uri, "image/png");
                            st.putExtra("source_application", getPackageName());
                            st.setPackage("com.instagram.android");
                            st.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                            try {
                                grantUriPermission("com.instagram.android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            } catch (Exception ignore) { }
                            done = trySend(st) || trySend(sendIntent(uri, mime, text, "com.instagram.android"));
                            if (!done) toast("Instagram இல்லை; வேறு app தேர்ந்தெடுங்க");
                        }
                        if (!done) {
                            Intent ch = Intent.createChooser(sendIntent(uri, mime, text, null), "Share");
                            ch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(ch);
                        }
                    } catch (Exception e) {
                        toast("Share செய்ய முடியவில்லை: " + e.getMessage());
                    }
                }
            });
        }

        /** Opens the system folder picker (Internal storage). Result comes back via window.onBkFolder(name). */
        @JavascriptInterface
        public void pickFolder() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                        startActivityForResult(i, REQ_BK_FOLDER);
                    } catch (Exception e) {
                        toast("Folder picker திறக்கவில்லை: " + e.getMessage());
                    }
                }
            });
        }

        /** Name of the chosen backup folder, or "" if none / permission lost. */
        @JavascriptInterface
        public String getFolder() {
            String u = getSharedPreferences("sastha", MODE_PRIVATE).getString("bkTree", "");
            if (u == null || u.length() == 0) return "";
            try {
                boolean ok = false;
                for (android.content.UriPermission up : getContentResolver().getPersistedUriPermissions()) {
                    if (up.getUri().toString().equals(u) && up.isWritePermission()) ok = true;
                }
                return ok ? folderLabel(u) : "";
            } catch (Exception e) {
                return "";
            }
        }

        /** Writes a file into the chosen folder. Returns "ok:<name>", "nofolder" or "err:<msg>". */
        @JavascriptInterface
        public String saveToFolder(final String b64, final String name, final String mime) {
            try {
                String u = getSharedPreferences("sastha", MODE_PRIVATE).getString("bkTree", "");
                if (u == null || u.length() == 0 || getFolder().length() == 0) return "nofolder";
                Uri tree = Uri.parse(u);
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                Uri doc = DocumentsContract.createDocument(getContentResolver(), parent, mime, name);
                if (doc == null) return "err:create failed";
                OutputStream os = getContentResolver().openOutputStream(doc);
                os.write(Base64.decode(b64, Base64.DEFAULT));
                os.close();
                return "ok:" + name;
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        /** Saves PNG to Pictures/Sastha Astro, PDF to Downloads/Sastha Astro. */
        @JavascriptInterface
        public String saveFile(final String b64, final String name, final String mime) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                boolean pdf = mime != null && mime.contains("pdf");
                String where;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentResolver cr = getContentResolver();
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    Uri col;
                    if (pdf) {
                        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sastha Astro");
                        col = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                        where = "Downloads/Sastha Astro";
                    } else {
                        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Sastha Astro");
                        col = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                        where = "Gallery (Pictures/Sastha Astro)";
                    }
                    Uri u = cr.insert(col, v);
                    if (u == null) throw new Exception("insert failed");
                    OutputStream os = cr.openOutputStream(u);
                    os.write(data);
                    os.close();
                } else {
                    File dir = getExternalFilesDir(null);
                    if (dir == null) dir = getFilesDir();
                    File f = new File(dir, name);
                    FileOutputStream os = new FileOutputStream(f);
                    os.write(data);
                    os.close();
                    where = f.getAbsolutePath();
                }
                toast("சேமிக்கப்பட்டது: " + where);
                return "ok:" + where;
            } catch (Exception e) {
                toast("சேமிக்க முடியவில்லை: " + e.getMessage());
                return "err:" + e.getMessage();
            }
        }
    }
}
