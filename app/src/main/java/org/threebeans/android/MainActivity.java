package org.threebeans.android;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public final class MainActivity extends Activity {
    static { System.loadLibrary("threebeans_core"); }
    private static native String nativeStatus();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView view = new TextView(this);
        view.setText("3Beans Android\n\n" + nativeStatus()
            + "\n\nAndroid ARM64 port — core integration in progress.");
        view.setTextSize(18);
        view.setPadding(32, 48, 32, 32);
        setContentView(view);
    }
}
