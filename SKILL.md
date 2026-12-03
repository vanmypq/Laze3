---
name: laze-ghi-chu-android
description: Mẫu app Android (Java, không thư viện ngoài) dùng AccessibilityService + TYPE_ACCESSIBILITY_OVERLAY để vẽ lớp phủ trên mọi ứng dụng: chấm laze giữ-để-hiện, bút/dạ quang/tẩy, build APK bằng GitHub Actions.
---
- Lớp phủ toàn màn hình thêm bằng WindowManager (TYPE_ACCESSIBILITY_OVERLAY, không cần quyền "hiển thị trên ứng dụng khác").
- Chế độ PASS = FLAG_NOT_TOUCHABLE; chế độ vẽ/laze bỏ cờ này.
- Laze: giữ >350ms hiện chấm; chạm/vuốt nhanh được phát lại bằng dispatchGesture (tạm NOT_TOUCHABLE ~40ms trước khi gửi).
- Android 10 (minSdk 29), build: gradle assembleDebug trên GitHub Actions (xem .github/workflows/build.yml).
- Giới hạn: không thể đọc tọa độ chạm của ứng dụng khác mà không chặn chạm → phải qua chế độ Laze.
- Thanh công cụ tự thu thành bong bóng mờ và bám cạnh hông gần nhất sau khi chọn công cụ (ValueAnimator trên LayoutParams.x, FLAG_LAYOUT_NO_LIMITS).
- Xoay màn hình: onConfigurationChanged → đặt lại bong bóng theo cạnh trái/phải đã nhớ (dockRight) và tỉ lệ vị trí dọc; kích thước màn hình lấy bằng getRealMetrics.
- Laze lật trang nhanh: vuốt nhanh (>0.35 px/ms) phát lại với đường kéo dài thêm 50% và thời gian ngắn (40–180ms); kéo chậm bám đường ngón tay (×0.7 thời gian); chờ chỉ 12ms trước dispatchGesture.
- Bong bóng núp cạnh: nửa nút (24dp) ló ra, alpha 0.2; panel dùng FLAG_LAYOUT_IN_SCREEN để tọa độ không lệch khi xoay ngang (thanh điều hướng/tai thỏ).
- Bút/Dạ quang: giữ yên 600ms tại điểm chạm → OverlayView gọi Host.onModeRequest(ERASER); nét mặc định cỡ S.

- Hiệu năng: nét đã vẽ lưu trong Bitmap cache (chỉ vẽ lại nét đang vẽ), invalidate theo vùng nhỏ, cờ FLAG_HARDWARE_ACCELERATED cho cả 2 cửa sổ overlay.
- Laze: thả tay là ẩn chấm ngay (không fade). Vuốt nhanh/chậm phát lại bằng dispatchGesture như mô tả ở trên.
- Giữ yên 600ms khi dùng bút/dạ quang → Host.onModeRequest(ERASER) (service setMode, đổi nút). Nét mặc định S.
- Xoay màn hình: OverlayView.onSizeChanged → Host.onViewSizeChanged (debounce 120ms) và onConfigurationChanged cùng gọi relayoutAfterRotation.
