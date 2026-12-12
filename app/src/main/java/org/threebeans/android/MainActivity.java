package org.threebeans.android;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.opengl.GLSurfaceView;
import android.opengl.GLES30;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public final class MainActivity extends Activity {
    static { System.loadLibrary("threebeans_core"); }
    private static final int PICK_BOOT11=1, PICK_BOOT9=2, PICK_NAND=3, PICK_SD=4, PICK_CART=5;
    private static native String nativeStart(String filesDir, String cartPath);
    private static native void nativeStop();
    private static native void nativeFrame(ByteBuffer pixels);
    private static native void nativeKey(int key, boolean down);
    private static native void nativeTouch(int x, int y, boolean down);

    private TextView status;
    private GameSurface surface;
    private String cartPath = "";
    private boolean started = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(14, 18, 14, 12);
        root.setBackgroundColor(0xFF10151D);

        TextView title = new TextView(this);
        title.setText("3Beans Android");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(23);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, 52));

        status = new TextView(this);
        status.setTextColor(0xFFB8C7D9);
        status.setTextSize(13);
        status.setText("اختر ملفات النظام الأصلية التي تملكها: Boot11 وBoot9 وNAND. ملف SD اختياري.");
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout files = new LinearLayout(this);
        files.setOrientation(LinearLayout.HORIZONTAL);
        addPicker(files, "Boot11", PICK_BOOT11);
        addPicker(files, "Boot9", PICK_BOOT9);
        addPicker(files, "NAND", PICK_NAND);
        root.addView(files);

        LinearLayout extras = new LinearLayout(this);
        extras.setOrientation(LinearLayout.HORIZONTAL);
        addPicker(extras, "SD image", PICK_SD);
        addPicker(extras, "Game .3ds", PICK_CART);
        root.addView(extras);

        Button start = new Button(this);
        start.setText("تشغيل النظام");
        start.setOnClickListener(v -> startCore());
        root.addView(start, new LinearLayout.LayoutParams(-1, -2));

        surface = new GameSurface();
        root.addView(surface, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView controls = new TextView(this);
        controls.setTextColor(0xFF9EADC0);
        controls.setTextSize(12);
        controls.setText("عرض الشاشتين عبر OpenGL ES 3.0 • اللمس على الشاشة السفلية مدعوم مبدئياً");
        root.addView(controls);
        setContentView(root);
    }

    private void addPicker(LinearLayout parent, String label, int code) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, code);
        });
        parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        String name;
        switch (requestCode) {
            case PICK_BOOT11: name="boot11.bin"; break;
            case PICK_BOOT9: name="boot9.bin"; break;
            case PICK_NAND: name="nand.bin"; break;
            case PICK_SD: name="sd.img"; break;
            case PICK_CART: name="game.3ds"; break;
            default: return;
        }
        try {
            copyUri(data.getData(), new File(getFilesDir(), name));
            if (requestCode == PICK_CART) cartPath = new File(getFilesDir(), name).getAbsolutePath();
            status.setText(name + " تم استيراده إلى مساحة التطبيق.");
        } catch (Exception e) {
            status.setText("فشل استيراد " + name + ": " + e.getMessage());
        }
    }

    private void copyUri(Uri uri, File destination) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(destination)) {
            if (in == null) throw new IllegalStateException("تعذر فتح الملف");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
    }


    private int mapKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return 0;
            case KeyEvent.KEYCODE_BUTTON_B: return 1;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return 2;
            case KeyEvent.KEYCODE_BUTTON_START: return 3;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 4;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 5;
            case KeyEvent.KEYCODE_DPAD_UP: return 6;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 7;
            case KeyEvent.KEYCODE_BUTTON_R1: return 8;
            case KeyEvent.KEYCODE_BUTTON_L1: return 9;
            case KeyEvent.KEYCODE_BUTTON_X: return 10;
            case KeyEvent.KEYCODE_BUTTON_Y: return 11;
            default: return -1;
        }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        int key = mapKey(keyCode);
        if (started && key >= 0) { nativeKey(key, true); return true; }
        return super.onKeyDown(keyCode, event);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        int key = mapKey(keyCode);
        if (started && key >= 0) { nativeKey(key, false); return true; }
        return super.onKeyUp(keyCode, event);
    }

    private void startCore() {
        if (started) nativeStop();
        File dir = getFilesDir();
        if (!new File(dir, "boot11.bin").isFile() ||
            !new File(dir, "boot9.bin").isFile() ||
            !new File(dir, "nand.bin").isFile()) {
            status.setText("ناقص ملف: يلزم Boot11 وBoot9 وNAND قبل التشغيل.");
            return;
        }
        String result = nativeStart(dir.getAbsolutePath(), cartPath);
        started = result.startsWith("READY");
        status.setText(result);
        if (started) surface.requestRender();
    }

    @Override protected void onPause() {
        if (surface != null) surface.onPause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (surface != null) surface.onResume();
    }

    @Override protected void onDestroy() {
        nativeStop();
        super.onDestroy();
    }

    private final class GameSurface extends GLSurfaceView {
        GameSurface() {
            super(MainActivity.this);
            setEGLContextClientVersion(3);
            setPreserveEGLContextOnPause(true);
            setRenderer(new ScreenRenderer());
            setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
            setOnTouchListener((v, event) -> {
                if (!started) return true;
                float nx = event.getX() / Math.max(1f, v.getWidth());
                float ny = event.getY() / Math.max(1f, v.getHeight());
                int x = Math.max(0, Math.min(319, (int)(nx * 400) - 40));
                int y = Math.max(0, Math.min(239, (int)(ny * 480) - 240));
                boolean down = event.getAction() != android.view.MotionEvent.ACTION_UP &&
                    event.getAction() != android.view.MotionEvent.ACTION_CANCEL;
                if (ny >= 0.5f) queueEvent(() -> nativeTouch(x, y, down));
                return true;
            });
        }
    }

    private final class ScreenRenderer implements GLSurfaceView.Renderer {
        private int program, texture, sampler, vertexBuffer;
        private final ByteBuffer pixels = ByteBuffer.allocateDirect(400 * 480 * 4);
        private final FloatBuffer vertices = ByteBuffer.allocateDirect(16 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();

        @Override public void onSurfaceCreated(javax.microedition.khronos.opengles.GL10 gl,
                javax.microedition.khronos.egl.EGLConfig config) {
            String vs = "#version 300 es\nlayout(location=0) in vec2 p; layout(location=1) in vec2 t; out vec2 uv; void main(){uv=t;gl_Position=vec4(p,0.0,1.0);}";
            String fs = "#version 300 es\nprecision mediump float; in vec2 uv; uniform sampler2D imageTex; out vec4 color; void main(){color=texture(imageTex,uv);}";
            int v = shader(GLES30.GL_VERTEX_SHADER, vs);
            int f = shader(GLES30.GL_FRAGMENT_SHADER, fs);
            program = GLES30.glCreateProgram();
            GLES30.glAttachShader(program, v); GLES30.glAttachShader(program, f);
            GLES30.glLinkProgram(program);
            int[] ok = new int[1]; GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) { status.post(() -> status.setText("GLES shader link failed.")); return; }
            texture = makeTexture();
            vertices.put(new float[] {
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            });
            vertices.position(0);
            int[] buffers = new int[1];
            GLES30.glGenBuffers(1, buffers, 0);
            vertexBuffer = buffers[0];
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vertexBuffer);
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 16 * 4, vertices, GLES30.GL_STATIC_DRAW);
            GLES30.glUseProgram(program);
            GLES30.glEnableVertexAttribArray(0);
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0);
            GLES30.glEnableVertexAttribArray(1);
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
            sampler = GLES30.glGetUniformLocation(program, "imageTex");
            GLES30.glUniform1i(sampler, 0);
            GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1f);
        }

        private int shader(int type, String source) {
            int s = GLES30.glCreateShader(type);
            GLES30.glShaderSource(s, source);
            GLES30.glCompileShader(s);
            int[] ok = new int[1]; GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) status.post(() -> status.setText("GLES shader compile failed."));
            return s;
        }

        private int makeTexture() {
            int[] ids = new int[1]; GLES30.glGenTextures(1, ids, 0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0]);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 400, 480, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
            return ids[0];
        }

        @Override public void onSurfaceChanged(javax.microedition.khronos.opengles.GL10 gl, int w, int h) {
            GLES30.glViewport(0, 0, w, h);
        }

        @Override public void onDrawFrame(javax.microedition.khronos.opengles.GL10 gl) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
            if (!started || program == 0) return;
            pixels.clear();
            nativeFrame(pixels);
            pixels.position(0);
            GLES30.glUseProgram(program);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture);
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1);
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 400, 480, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }
    }

}
