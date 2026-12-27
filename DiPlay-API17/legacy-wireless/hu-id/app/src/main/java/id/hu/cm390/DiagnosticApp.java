package id.hu.cm390;

import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class DiagnosticApp extends Application {
    private static final String CRASH_FILE = "cm390-last-crash.txt";
    private static final String TAG = "CM390";
    private volatile String stage = "Application.onCreate";

    @Override public void onCreate() {
        super.onCreate();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                recordFailure(error);
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                }
            }
        });
    }

    void stage(String value) {
        stage = value;
        Log.i(TAG, value);
    }

    void recordFailure(Throwable error) {
        Log.e(TAG, stage, error);
        String report = "DiPlay Wireless ID | " + Build.MODEL + " | Android "
                + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Tahap: " + stage + "\n" + Log.getStackTraceString(error);
        try (FileOutputStream out = openFileOutput(CRASH_FILE, Context.MODE_PRIVATE)) {
            out.write(report.getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException writeError) {
            Log.e(TAG, "Gagal menyimpan laporan", writeError);
        }
    }

    String lastFailure() {
        File file = new File(getFilesDir(), CRASH_FILE);
        if (!file.isFile()) return "";
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[2048];
            int count;
            while (out.size() < 16384 && (count = in.read(chunk)) != -1) {
                out.write(chunk, 0, count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            Log.e(TAG, "Gagal membaca laporan sebelumnya", error);
            return "";
        }
    }
}
