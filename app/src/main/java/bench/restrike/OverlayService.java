package bench.restrike;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;

public class OverlayService extends Service {
    private WindowManager wm;
    private DrawView view;
    private Handler h = new Handler(Looper.getMainLooper());
    private volatile boolean run = true;

    // ==== адреса из сканов ====
    static final long VIEW_MATRIX = 0x77e0305190L;
    static final long PLAYER_Z    = 0x786fe735a8L;
    // регионы, где нашли позиции врагов
    static final long[] ENEMY_REGIONS = {
            0x77e0200000L, 0x77e0300000L, 0x77e0400000L, 0x77e0500000L
    };
    static final long REGION_SIZE = 0x40000L;

    static final float FOV = 70f;          // подстрой под игру
    static final float MAX_DIST = 150f;
    static final float MIN_DIST = 2f;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!run) return;
            try {
                BenchClient c = BenchClient.get();
                float[] m = c.readFloats(VIEW_MATRIX, 16);
                float camX = m[12], camY = m[13], camZ = m[14];
                float playerZ = c.readFloat(PLAYER_Z);

                List<float[]> boxes = new ArrayList<>();
                for (long reg : ENEMY_REGIONS) {
                    byte[] buf = c.read(reg, (int) REGION_SIZE);
                    if (buf == null) continue;
                    java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(buf)
                            .order(java.nio.ByteOrder.LITTLE_ENDIAN);
                    int n = buf.length / 4;
                    for (int i = 0; i < n - 3; i++) {
                        float x = bb.getFloat(i * 4);
                        float y = bb.getFloat(i * 4 + 4);
                        float z = bb.getFloat(i * 4 + 8);
                        if (y < 150 || y > 300) continue;
                        float dx = x - camX, dy = y - camY, dz = z - camZ;
                        float dist = (float) Math.sqrt(dx*dx + dy*dy + dz*dz);
                        if (dist < MIN_DIST || dist > MAX_DIST) continue;
                        if (Math.abs(dx) < 0.5f && Math.abs(dz) < 0.5f) continue;

                        // world -> camera
                        float cx = dx*m[0] + dy*m[4] + dz*m[8];
                        float cy = dx*m[1] + dy*m[5] + dz*m[9];
                        float cz = dx*m[2] + dy*m[6] + dz*m[10];
                        if (cz <= 0.1f) continue;

                        float scale = (view.getHeight() * 0.5f)
                                / (float) Math.tan(Math.toRadians(FOV * 0.5));
                        float sx = view.getWidth() * 0.5f + (cx / cz) * scale;
                        float sy = view.getHeight() * 0.5f - (cy / cz) * scale;
                        float boxH = (1.8f / cz) * scale;
                        float boxW = boxH * 0.45f;
                        if (sx < -boxW || sx > view.getWidth() + boxW) continue;
                        if (sy < -boxH || sy > view.getHeight() + boxH) continue;
                        boxes.add(new float[]{sx, sy, boxW, boxH, dist});
                    }
                }
                view.setBoxes(boxes);
                view.invalidate();
            } catch (Exception ignored) {}
            h.postDelayed(this, 80);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = new DrawView(this);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                2038,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        wm.addView(view, lp);

        NotificationChannel ch = new NotificationChannel("b", "bench",
                NotificationManager.IMPORTANCE_LOW);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                .createNotificationChannel(ch);
        startForeground(1, new Notification.Builder(this, "b")
                .setContentTitle("bench").setContentText("WH active")
                .setSmallIcon(android.R.drawable.ic_menu_view).build());

        h.post(tick);
    }

    @Override public void onDestroy() {
        run = false;
        h.removeCallbacksAndMessages(null);
        if (view != null) wm.removeView(view);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    static class DrawView extends View {
        private List<float[]> boxes = Collections.emptyList();
        private final Paint pBox = new Paint();
        private final Paint pText = new Paint();

        DrawView(android.content.Context c) {
            super(c);
            pBox.setColor(0xFF00FF00);
            pBox.setStrokeWidth(4);
            pBox.setStyle(Paint.Style.STROKE);
            pText.setColor(0xFFFFFF00);
            pText.setTextSize(26);
        }

        void setBoxes(List<float[]> b) { boxes = b; }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            for (float[] b : boxes) {
                float sx = b[0], sy = b[1], bw = b[2], bh = b[3], d = b[4];
                c.drawRect(sx - bw, sy - bh, sx + bw, sy, pBox);
                c.drawText(String.format(Locale.US, "%.0fm", d),
                        sx - bw, sy - bh - 6, pText);
            }
        }
    }
}
