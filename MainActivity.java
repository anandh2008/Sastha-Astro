package com.sastha.horoscope;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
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
import android.provider.MediaStore;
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

    /* ---------- Auto backup folder: <Internal storage>/Sastha Astro PDF (needs "All files access" once) ---------- */
    private static final int REQ_STORAGE = 7712;

    private File bkDir() {
        return new File(Environment.getExternalStorageDirectory(), "Sastha Astro PDF");
    }

    private boolean hasAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static String jsq(String t) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 32) sb.append(' ');
            else sb.append(c);
        }
        return sb.append('"').toString();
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

        /** "ok" if the app may write to Internal storage; otherwise asks the user (Settings page / permission dialog) and returns "ask". */
        @JavascriptInterface
        public String ensureAccess() {
            try {
                if (hasAllFiles()) return "ok";
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (Build.VERSION.SDK_INT >= 30) {
                                Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:" + getPackageName()));
                                startActivity(i);
                            } else {
                                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                        android.Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_STORAGE);
                            }
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                            } catch (Exception e2) {
                                toast("Settings திறக்கவில்லை: " + e2.getMessage());
                            }
                        }
                    }
                });
                return "ask";
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        /** Writes <Internal storage>/Sastha Astro PDF/<name> (same name = overwritten). Returns "ok:<path>", "noperm" or "err:..". */
        @JavascriptInterface
        public String saveBackupPdf(final String b64, final String name) {
            try {
                if (!hasAllFiles()) return "noperm";
                File dir = bkDir();
                if (!dir.exists() && !dir.mkdirs()) return "err:folder create failed";
                File f = new File(dir, name.replace("/", "_"));
                FileOutputStream os = new FileOutputStream(f);
                os.write(Base64.decode(b64, Base64.DEFAULT));
                os.close();
                return "ok:" + f.getAbsolutePath();
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        /** Scans every PDF of the backup folder and returns a JSON array [{"n":file,"d":embedded base64 data or ""}]. */
        @JavascriptInterface
        public String scanBackup() {
            try {
                if (!hasAllFiles()) return "noperm";
                File dir = bkDir();
                File[] fs = dir.listFiles();
                StringBuilder sb = new StringBuilder("[");
                boolean first = true;
                if (fs != null) {
                    java.util.Arrays.sort(fs);
                    byte[] key = "/SastaData (".getBytes("ISO-8859-1");
                    for (File f : fs) {
                        if (!f.isFile() || !f.getName().toLowerCase().endsWith(".pdf")) continue;
                        String data = "";
                        try {
                            java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
                            byte[] all = new byte[(int) raf.length()];
                            raf.readFully(all);
                            raf.close();
                            int at = -1;
                            for (int i = all.length - key.length; i >= 0 && at < 0; i--) {
                                int j = 0;
                                while (j < key.length && all[i + j] == key[j]) j++;
                                if (j == key.length) at = i + key.length;
                            }
                            if (at > 0) {
                                int end = at;
                                while (end < all.length && all[end] != ')') end++;
                                data = new String(all, at, end - at, "ISO-8859-1");
                            }
                        } catch (Exception ignore) { }
                        if (!first) sb.append(',');
                        first = false;
                        sb.append("{\"n\":").append(jsq(f.getName())).append(",\"d\":").append(jsq(data)).append('}');
                    }
                }
                return sb.append(']').toString();
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        @JavascriptInterface
        public boolean notifEnabled() {
            try {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                return nm == null || nm.areNotificationsEnabled();
            } catch (Exception e) { return true; }
        }

        @JavascriptInterface
        public boolean batteryOk() {
            try {
                if (Build.VERSION.SDK_INT < 23) return true;
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
                return pm.isIgnoringBatteryOptimizations(getPackageName());
            } catch (Exception e) { return true; }
        }

        /** Opens the system dialog "allow app to run in background"; falls back to the app's settings page. */
        @JavascriptInterface
        public String askBattery() {
            try {
                Intent bi = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName()));
                bi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(bi);
                return "ok";
            } catch (Exception e) {
                try {
                    Intent ai = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()));
                    ai.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(ai);
                    return "ok";
                } catch (Exception e2) { return "err:" + e2.getMessage(); }
            }
        }

        @JavascriptInterface
        public String openAppSettings() {
            try {
                Intent ai = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()));
                ai.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(ai);
                return "ok";
            } catch (Exception e) { return "err:" + e.getMessage(); }
        }

        /** Android 13+: asks for the notification permission. Returns "ok" or "ask". */
        @JavascriptInterface
        public String notifPermission() {
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) return "ok";
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7713);
                        }
                    });
                    return "ask";
                }
                return "ok";
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        /** json = [{"id":..,"t":epochMs,"title":..,"body":..}]; replaces all previously scheduled notifications. */
        @JavascriptInterface
        public String scheduleNotifs(final String json) {
            try {
                NotifReceiver.schedule(MainActivity.this, json);
                return "ok";
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        @JavascriptInterface
        public String cancelNotifs() {
            try {
                NotifReceiver.cancelAll(MainActivity.this);
                return "ok";
            } catch (Exception e) {
                return "err:" + e.getMessage();
            }
        }

        /** Shows a notification right now (to check that notifications work). */
        @JavascriptInterface
        public String testNotif(final String title, final String body) {
            try {
                NotifReceiver.show(MainActivity.this, 9999, title, body);
                return "ok";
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

    public static class NotifReceiver extends BroadcastReceiver {
        static final String CH = "sastha_panchang_hi";

        @Override
        public void onReceive(Context ctx, Intent in) {
            try {
                String ac = in.getAction();
                if (Intent.ACTION_BOOT_COMPLETED.equals(ac) || "android.intent.action.MY_PACKAGE_REPLACED".equals(ac) || "android.intent.action.QUICKBOOT_POWERON".equals(ac)) {
                    String j = ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE).getString("notifJson", "");
                    if (j != null && j.length() > 2) schedule(ctx, j);
                    return;
                }
                show(ctx, in.getIntExtra("id", 1), in.getStringExtra("title"), in.getStringExtra("body"));
            } catch (Exception ignore) { }
        }

        static void show(Context ctx, int id, String title, String body) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                NotificationChannel c = new NotificationChannel(CH, "பஞ்சாங்கம் / விசேஷ நாட்கள்", NotificationManager.IMPORTANCE_HIGH);
                c.enableVibration(true);
                nm.createNotificationChannel(c);
            }
            Intent open = new Intent(ctx, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, fl);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CH) : new Notification.Builder(ctx);
            int si = ctx.getResources().getIdentifier("ic_stat_sastha", "drawable", ctx.getPackageName());
            try {
                android.graphics.drawable.Drawable dr = ctx.getPackageManager().getApplicationIcon(ctx.getPackageName());
                int sz = 192;
                android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas cv = new android.graphics.Canvas(bm);
                dr.setBounds(0, 0, sz, sz);
                dr.draw(cv);
                b.setLargeIcon(bm);
            } catch (Throwable ignoreIc) { }
            b.setSmallIcon(si != 0 ? si : android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(title == null ? "Sastha Astro" : title)
                    .setContentText(body == null ? "" : body)
                    .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify(id, b.build());
        }

        /** json = [{"id":int,"t":epochMs,"title":"..","body":".."}, ...] ; replaces every previously scheduled alarm. */
        static void schedule(Context ctx, String json) throws Exception {
            SharedPreferences sp = ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            String old = sp.getString("notifIds", "");
            if (old != null && old.length() > 0) {
                for (String s : old.split(",")) {
                    try {
                        int id = Integer.parseInt(s.trim());
                        PendingIntent p = PendingIntent.getBroadcast(ctx, id, new Intent(ctx, NotifReceiver.class), fl);
                        am.cancel(p);
                    } catch (Exception ignore) { }
                }
            }
            JSONArray a = new JSONArray(json);
            StringBuilder ids = new StringBuilder();
            long now = System.currentTimeMillis();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long t = o.getLong("t");
                if (t <= now + 2000) continue;
                int id = o.getInt("id");
                Intent in = new Intent(ctx, NotifReceiver.class);
                in.putExtra("id", id);
                in.putExtra("title", o.optString("title", "Sastha Astro"));
                in.putExtra("body", o.optString("body", ""));
                PendingIntent p = PendingIntent.getBroadcast(ctx, id, in, fl);
                try {
                    Intent so = new Intent(ctx, MainActivity.class);
                    so.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    PendingIntent sp2 = PendingIntent.getActivity(ctx, 5000, so, fl);
                    am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, sp2), p);
                } catch (Exception ex) {
                    if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
                    else am.set(AlarmManager.RTC_WAKEUP, t, p);
                }
                if (ids.length() > 0) ids.append(',');
                ids.append(id);
            }
            sp.edit().putString("notifIds", ids.toString()).putString("notifJson", json).apply();
        }

        static void cancelAll(Context ctx) throws Exception {
            schedule(ctx, "[]");
            ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE).edit().putString("notifJson", "").apply();
        }
    }
}
