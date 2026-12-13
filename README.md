# iPod Launcher
Push lên GitHub -> Actions -> Build APK -> tải artifact.

Chữ ký: `app/debug.keystore` được commit cố định nên mọi bản build sau này đều CÀI ĐÈ được lên nhau
(trước đây mỗi lần build runner tạo keystore mới nên báo "ứng dụng chưa được cài đặt").
Chỉ lần chuyển sang keystore này cần gỡ bản cũ một lần; sau đó dùng Cài đặt > Sao lưu để giữ cài đặt.
