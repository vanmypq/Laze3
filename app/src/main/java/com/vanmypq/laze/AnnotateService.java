package com.vanmypq.laze;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.accessibilityservice.GestureDescription;
import android.content.res.Configuration;
import android.graphics.Color;
import android.util.DisplayMetrics;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

public class AnnotateService extends AccessibilityService implements OverlayView.Host {

    private static final int[] COLORS = {0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFF000000, 0xFFFFC107};
    private static final float[] SIZES_DP = {3, 6, 12};
    private static final String[] SIZE_LABELS = {"S", "M", "L"};

    private WindowManager wm;
    private OverlayView overlay;
    private WindowManager.LayoutParams ovLp;
    private FrameLayout panel;
    private WindowManager.LayoutParams pLp;
    private LinearLayout full;
    private TextView bubble;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final TextView[] modeBtns = new TextView[5];
    private final TextView[] colorBtns = new TextView[COLORS.length];
    private TextView sizeBtn, eyeBtn;
    private int sizeIdx = 0; // mặc định nét S
    private boolean drawingHidden = false;
    private float density;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (overlay != null) return; // đã tạo
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        density = getResources().getDisplayMetrics().density;

        // --- Lớp phủ toàn màn hình ---
        overlay = new OverlayView(this);
        overlay.host = this;
        ovLp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        ovLp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        wm.addView(overlay, ovLp);

        // --- Thanh công cụ nổi ---
        buildPanel();
        pLp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        pLp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        pLp.gravity = Gravity.TOP | Gravity.START;
        pLp.x = dp(8);
        pLp.y = dp(120);
        wm.addView(panel, pLp);

        applySize();
        selectColor(0, false);
        setMode(OverlayView.PASS);
        collapse();
        Toast.makeText(this, "Laze Ghi Chú đã bật: chạm nút ✎ để mở", Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ UI

    private int dp(float v) { return Math.round(v * density); }

    private GradientDrawable bg(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView btn(String text, int sizeDp, float textSp, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(textSp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(bg(0xCC222222, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        t.setLayoutParams(lp);
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    private void buildPanel() {
        panel = new FrameLayout(this);

        // Bong bóng thu gọn
        bubble = new TextView(this);
        bubble.setText("✎");
        bubble.setTextSize(22);
        bubble.setTextColor(Color.WHITE);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackground(bg(0xDDFF7043, 30));
        bubble.setLayoutParams(new FrameLayout.LayoutParams(dp(48), dp(48)));
        bubble.setOnTouchListener(new Drag(new Runnable() {
            @Override public void run() { expand(); }
        }, true));
        panel.addView(bubble);

        // Thanh công cụ đầy đủ (2 hàng)
        full = new LinearLayout(this);
        full.setOrientation(LinearLayout.VERTICAL);
        full.setPadding(dp(4), dp(4), dp(4), dp(4));
        full.setBackground(bg(0xB3000000, 12));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);

        TextView handle = btn("⠿", 36, 18, null);
        handle.setOnTouchListener(new Drag(null, false));
        r1.addView(handle);

        String[] labels = {"👆", "🔴", "✏️", "🖍", "🧽"};
        for (int i = 0; i < 5; i++) {
            final int m = i;
            modeBtns[i] = btn(labels[i], 36, 16, new View.OnClickListener() {
                @Override public void onClick(View v) { setMode(m); collapse(); }
            });
            r1.addView(modeBtns[i]);
        }
        r1.addView(btn("✕", 36, 16, new View.OnClickListener() {
            @Override public void onClick(View v) { setMode(OverlayView.PASS); collapse(); }
        }));

        for (int i = 0; i < COLORS.length; i++) {
            final int ci = i;
            TextView c = btn("●", 34, 20, new View.OnClickListener() {
                @Override public void onClick(View v) { selectColor(ci, true); collapse(); }
            });
            c.setTextColor(COLORS[i]);
            if (COLORS[i] == 0xFF000000) c.setTextColor(0xFF000000);
            c.setBackground(bg(0xFFEEEEEE, 8));
            colorBtns[i] = c;
            r2.addView(c);
        }
        sizeBtn = btn("M", 34, 14, new View.OnClickListener() {
            @Override public void onClick(View v) {
                sizeIdx = (sizeIdx + 1) % SIZES_DP.length;
                applySize();
                collapse();
            }
        });
        r2.addView(sizeBtn);
        r2.addView(btn("↩", 34, 18, new View.OnClickListener() {
            @Override public void onClick(View v) { overlay.undo(); }
        }));
        r2.addView(btn("🗑", 34, 16, new View.OnClickListener() {
            @Override public void onClick(View v) { overlay.clearAll(); }
        }));
        eyeBtn = btn("👁", 34, 16, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDrawingVisible(); }
        });
        r2.addView(eyeBtn);

        full.addView(r1);
        full.addView(r2);
        panel.addView(full);
    }

    private class Drag implements View.OnTouchListener {
        private float sx, sy;
        private int ox, oy;
        private boolean moved;
        private final Runnable click;
        private final boolean snap;

        Drag(Runnable click, boolean snap) { this.click = click; this.snap = snap; }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX();
                    sy = e.getRawY();
                    ox = pLp.x;
                    oy = pLp.y;
                    moved = false;
                    if (snap) {
                        if (dockAnim != null) dockAnim.cancel();
                        bubble.setAlpha(1f);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                    if (!moved && Math.hypot(dx, dy) > dp(6)) moved = true;
                    if (moved) {
                        pLp.x = ox + (int) dx;
                        pLp.y = oy + (int) dy;
                        wm.updateViewLayout(panel, pLp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved && click != null) click.run();
                    else if (moved && snap) dockToEdge();
                    else if (!moved && snap) dockToEdge();
                    return true;
            }
            return true;
        }
    }

    private static final float DOCK_ALPHA = 0.2f; // mờ gần như ẩn
    private ValueAnimator dockAnim;

    private boolean dockRight = false;
    private float dockYFrac = 0.3f;

    @SuppressWarnings("deprecation")
    private DisplayMetrics realMetrics() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm); // luôn theo hướng xoay hiện tại
        return dm;
    }
    private int screenW() { return realMetrics().widthPixels; }
    private int screenH() { return realMetrics().heightPixels; }

    /** Mở thanh công cụ (giữ nguyên chế độ đang chọn). */
    private void expand() {
        if (dockAnim != null) dockAnim.cancel();
        bubble.setAlpha(1f);
        bubble.setVisibility(View.GONE);
        full.setVisibility(View.VISIBLE);
        full.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = full.getMeasuredWidth();
        int maxX = Math.max(0, screenW() - w - dp(4));
        pLp.x = Math.max(dp(4), Math.min(pLp.x, maxX));
        pLp.y = Math.max(0, Math.min(pLp.y, screenH() - dp(120)));
        wm.updateViewLayout(panel, pLp);
        if (drawingHidden) toggleDrawingVisible();
    }

    /** Thu gọn: nút mờ đi và ẩn vào cạnh hông gần nhất; chế độ công cụ vẫn giữ. */
    private void collapse() {
        if (full.getVisibility() == View.VISIBLE) {
            int w = panel.getWidth();
            if (w > 0 && pLp.x + w / 2 > screenW() / 2) {
                pLp.x = pLp.x + w - dp(48); // thanh đang ở nửa phải → nút thu về phía phải
            }
        }
        full.setVisibility(View.GONE);
        bubble.setVisibility(View.VISIBLE);
        bubble.setAlpha(DOCK_ALPHA);
        dockToEdge();
    }

    private void dockToEdge() {
        if (dockAnim != null) dockAnim.cancel();
        int sw = screenW();
        int center = pLp.x + dp(24);
        dockRight = center >= sw / 2;
        final int target = dockRight ? sw - dp(24) : -dp(24);
        pLp.y = Math.max(0, Math.min(pLp.y, screenH() - dp(120)));
        dockYFrac = pLp.y / (float) Math.max(1, screenH());
        final int from = pLp.x;
        bubble.setAlpha(DOCK_ALPHA);
        dockAnim = ValueAnimator.ofInt(from, target);
        dockAnim.setDuration(200);
        dockAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                if (panel == null) return;
                pLp.x = (Integer) a.getAnimatedValue();
                try { wm.updateViewLayout(panel, pLp); } catch (Exception ignored) { }
            }
        });
        dockAnim.start();
    }

    private void setTouchable(boolean t) {
        if (t) ovLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else ovLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wm.updateViewLayout(overlay, ovLp);
    }

    private void setMode(int m) {
        overlay.setMode(m);
        setTouchable(m != OverlayView.PASS);
        for (int i = 0; i < modeBtns.length; i++) {
            modeBtns[i].setBackground(bg(i == m ? 0xFFFF7043 : 0xCC222222, 8));
        }
    }

    private void selectColor(int idx, boolean switchToPen) {
        overlay.color = COLORS[idx];
        for (int i = 0; i < colorBtns.length; i++) {
            colorBtns[i].setBackground(bg(i == idx ? 0xFFFFAB91 : 0xFFEEEEEE, 8));
        }
        int m = overlay.getMode();
        if (switchToPen && (m == OverlayView.PASS || m == OverlayView.LASER || m == OverlayView.ERASER)) {
            setMode(OverlayView.PEN);
        }
    }

    private void applySize() {
        overlay.width = SIZES_DP[sizeIdx] * density;
        sizeBtn.setText(SIZE_LABELS[sizeIdx]);
    }

    private void toggleDrawingVisible() {
        drawingHidden = !drawingHidden;
        overlay.setVisibility(drawingHidden ? View.INVISIBLE : View.VISIBLE);
        eyeBtn.setBackground(bg(drawingHidden ? 0xFFFF7043 : 0xCC222222, 8));
        if (drawingHidden) setMode(OverlayView.PASS);
    }

    @Override
    public void onModeRequest(int mode) {
        setMode(mode);
    }

    private final Runnable relayoutRunnable = new Runnable() {
        @Override public void run() { relayoutAfterRotation(); }
    };

    /** Lớp phủ đổi kích thước (xoay màn hình): đặt lại bong bóng, đề phòng onConfigurationChanged không được gọi. */
    @Override
    public void onViewSizeChanged() {
        h.removeCallbacks(relayoutRunnable);
        h.postDelayed(relayoutRunnable, 120);
    }

    // ------------------------------------------------- Phát lại thao tác (chế độ Laze)

    @Override
    public void onReplay(ArrayList<float[]> pts, long durationMs) {
        if (pts == null || pts.isEmpty()) return;
        final Path p = new Path();
        float[] first = pts.get(0);
        float[] last = pts.get(pts.size() - 1);
        p.moveTo(first[0], first[1]);
        float dx = last[0] - first[0], dy = last[1] - first[1];
        double dist = Math.hypot(dx, dy);
        long dur;
        if (dist < dp(12)) {
            dur = 40; // chạm
        } else {
            double speed = dist / Math.max(1, durationMs); // px/ms
            if (speed > 0.35) {
                // Vuốt nhanh (lật trang/cuộn): kéo dài thêm 50% và phát lại nhanh để cuộn mạnh, mượt
                int sw = screenW(), sh = screenH();
                float ex = (float) (last[0] + dx * 0.5);
                float ey = (float) (last[1] + dy * 0.5);
                ex = Math.max(dp(4), Math.min(sw - dp(4), ex));
                ey = Math.max(dp(4), Math.min(sh - dp(4), ey));
                p.lineTo(ex, ey);
                dur = Math.max(40, Math.min(180, Math.round(durationMs * 0.55)));
            } else {
                // Kéo chậm: bám theo đường ngón tay, rút ngắn thời gian
                int step = Math.max(1, pts.size() / 30);
                for (int i = step; i < pts.size(); i += step) {
                    float[] q = pts.get(i);
                    p.lineTo(q[0], q[1]);
                }
                p.lineTo(last[0], last[1]);
                dur = Math.max(50, Math.min(4000, Math.round(durationMs * 0.7)));
            }
        }
        final long fdur = dur;
        final boolean[] done = {false};

        // Tạm cho cảnh chạm xuyên qua lớp phủ rồi mới gửi cử chỉ
        setTouchable(false);
        h.postDelayed(new Runnable() {
            @Override public void run() {
                final Runnable restore = new Runnable() {
                    @Override public void run() {
                        if (done[0]) return;
                        done[0] = true;
                        if (overlay != null && overlay.getMode() != OverlayView.PASS) setTouchable(true);
                    }
                };
                boolean ok;
                try {
                    GestureDescription.StrokeDescription sd =
                            new GestureDescription.StrokeDescription(p, 0, fdur);
                    ok = dispatchGesture(new GestureDescription.Builder().addStroke(sd).build(),
                            new GestureResultCallback() {
                                @Override public void onCompleted(GestureDescription g) { restore.run(); }
                                @Override public void onCancelled(GestureDescription g) { restore.run(); }
                            }, null);
                } catch (Exception ex) {
                    ok = false;
                }
                if (!ok) restore.run();
                else h.postDelayed(restore, fdur + 400); // dự phòng
            }
        }, 12);
    }

    // ------------------------------------------------------------ vòng đời

    /** Xoay màn hình: nút vẫn bám đúng cạnh hông mới (trái/phải giữ nguyên, vị trí dọc theo tỉ lệ). */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        h.postDelayed(new Runnable() {
            @Override public void run() { relayoutAfterRotation(); }
        }, 150);
    }

    private void relayoutAfterRotation() {
        if (panel == null || wm == null) return;
        if (dockAnim != null) dockAnim.cancel();
        int sw = screenW(), sh = screenH();
        if (bubble.getVisibility() == View.VISIBLE) {
            pLp.x = dockRight ? sw - dp(24) : -dp(24);
            pLp.y = Math.max(0, Math.min(Math.round(dockYFrac * sh), sh - dp(120)));
            bubble.setAlpha(DOCK_ALPHA);
        } else {
            full.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            pLp.x = Math.max(dp(4), Math.min(pLp.x, Math.max(0, sw - full.getMeasuredWidth() - dp(4))));
            pLp.y = Math.max(0, Math.min(pLp.y, sh - dp(120)));
        }
        try { wm.updateViewLayout(panel, pLp); } catch (Exception ignored) { }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        removeViews();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        removeViews();
        super.onDestroy();
    }

    private void removeViews() {
        try { if (overlay != null) wm.removeView(overlay); } catch (Exception ignored) { }
        try { if (panel != null) wm.removeView(panel); } catch (Exception ignored) { }
        overlay = null;
        panel = null;
    }
}
