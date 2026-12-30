# SMP Forge Hardcore v1.2.0 — Fabric 1.20.1

Minigame rèn đúc kiểu **Jacksmith** bản **SIÊU HARDCORE (5 khâu, UI tương phản cao)** dành cho nghề **Thợ rèn** (`smp_blacksmith`), nay đã hỗ trợ đầy đủ **39 công thức Thợ rèn của mod Paladins & Priests (RPG Series)** và tương thích trực tiếp với datapack `smp_economy_jobs-v14`.

## Điểm mới ở bản v1.2.0
1. **Tích hợp 39 công thức Thợ rèn Paladins (tổng `124 công thức` = Miễn `7` | B1 `31` | B2 `30` | B3 `31` | B4 `25`):**
   - **Bậc 1 (3):** `wooden_great_hammer`, `stone_claymore`, `stone_great_hammer`
   - **Bậc 2 (16):** `iron_claymore`, `iron_great_hammer`, `iron_mace`, `iron_kite_shield`, `golden_claymore`, `golden_great_hammer`, `golden_mace`, `golden_kite_shield`, bộ `paladin_armor_*` (4), bộ `crusader_armor_*` (4)
   - **Bậc 3 (4):** `diamond_claymore`, `diamond_great_hammer`, `diamond_mace`, `diamond_kite_shield`
   - **Bậc 4 (16):** `netherite_claymore_smithing`, `netherite_great_hammer_smithing`, `netherite_mace_smithing`, `netherite_kite_shield_smithing`, bộ `netherite_crusader_armor_*_smithing` (4), `ruby_*_smithing` (4, cần mod phụ), `aeternium_*` (4, cần mod phụ)
2. **Khớp chuẩn công thức đổi ID từ `smp_economy_jobs-v14`:**
   - `ForgeConfigManager.normalizeKey` & `findByRecipeOrItem` / `findByRecipeId` tự khớp cả `paladins:<tên>` lẫn `smp_jobs:pal_<tên>`.
3. **Tự nâng cấp config v2 -> v3 không mất tùy chỉnh cũ:**
   - Sao lưu file v2 cũ sang `config/smp_forge_hardcore.v2.bak.json`, tự chèn thêm các rule Paladins còn thiếu vào file hiện tại mà vẫn giữ nguyên các thông số độ khó/tỉ lệ đã chỉnh.
4. **Nhận diện đúng Bậc, Hình dáng phôi và Phù phép Huyền thoại cấp X cho đồ Paladins:**
   - `detectEquipmentTier`: bổ sung `ruby`, `aeternium` (Bậc 4) và `paladin_armor`, `crusader_armor`, `golden_claymore`/`great_hammer`/`mace` (Bậc 2).
   - `inferShapeFromItem`: bổ sung `claymore` -> `sword`, `great_hammer`/`mace` -> `axe`, `_head`/`_chest`/`_legs`/`_feet` -> `helmet`/`chestplate`/`leggings`/`boots`.
   - Phù phép Huyền thoại cấp X: vũ khí Paladins (`SpellWeaponItem`/`SpellSwordItem` kế thừa `SwordItem`) nhận **Sắc bén X**, khiên diều (`CustomShieldItem` kế thừa `ShieldItem`) nhận **Chậm hỏng X**, giáp Paladins/Crusader (`ArmorItem`) nhận **Bảo vệ X**.
5. **Kiểm tra an toàn trong `/smpforge testitem`:**
   - Báo lỗi rõ ràng nếu test vật phẩm của mod phụ chưa cài (`ruby_*`, `aeternium_*`) thay vì mở minigame với item rỗng.

## Các tính năng giữ nguyên từ v1.1.0
- **5 khâu rèn đúc tương phản cao (`ForgePackets` v2):** Bơm bễ (`1A`), Rót khuôn (`1B`), Đập phôi 2 mặt (`2`), Tôi nước đa lần (`3A`), Tán đinh chốt cán (`3B`).
- **Tỉ lệ phẩm chất (Huyền thoại tối đa `1.00%`):** `< 86đ`: `0.00%` | `86đ`: `0.05%` | `90đ`: `0.23%` | `95đ`: `0.57%` | `100đ`: `1.00%`.
- **Cơ chế Phế phẩm (50% độ bền & công dụng)** khi điểm thấp hơn mức Đạt nhưng trên sàn Phế phẩm.

---

## Cách 1: Build tự động trên GitHub Actions (KHÔNG cần cài JDK/Gradle — khuyên dùng)
1. Giải nén file `.zip` này.
2. Tạo repo GitHub mới (Public hoặc Private).
3. Push hoặc upload **toàn bộ nội dung BÊN TRONG thư mục `smp-forge-hardcore-fabric-1.20.1/`** lên gốc repo (phải có `.github/workflows/build.yml`, `build.gradle`, `settings.gradle`, `gradle.properties`, `src/` ngay ở cấp gốc).
4. Mở tab **Actions** -> chờ workflow **Build Fabric Mod (.jar)** chạy xong (~1–2 phút, hiện dấu tích xanh).
5. Bấm vào lượt chạy -> kéo xuống **Artifacts** -> tải **`smp-forge-hardcore-1.20.1-jar`**, giải nén lấy file `smp-forge-hardcore-1.2.0.jar`.

> Nếu muốn đổi phiên bản Fabric Loader: vào **Actions** -> **Build Fabric Mod (.jar)** -> **Run workflow** -> điền ô `loader_version` (mặc định là `0.16.10`).

## Cách 2: Build trực tiếp trên máy
- Yêu cầu: **Java JDK 17** + **Gradle 8.8** (hoặc mở thư mục bằng **IntelliJ IDEA** để tự tải Gradle).
- **Windows:** mở thư mục dự án, chạy `build_mod.bat` (hoặc gõ `gradle build --no-daemon`).
- **Linux / macOS:** chạy `chmod +x build_mod.sh && ./build_mod.sh`.
- File kết quả nằm ở `build/libs/smp-forge-hardcore-1.2.0.jar` *(chỉ lấy file chính, bỏ qua `-sources.jar` và `-dev.jar` nếu có)*.

---

## Cài đặt & Lệnh kiểm tra trong game
Thả `smp-forge-hardcore-1.2.0.jar` vào thư mục `mods/` của **cả Server và Client** (cần Fabric Loader `>=0.14.21`, Fabric API cho 1.20.1).

- `/smpforge list` — kiểm tra nạp đủ `124 công thức: Miễn=7 | B1=31 | B2=30 | B3=31 | B4=25`
- `/smpforge odds` — xem bảng tỉ lệ phẩm chất (HT tối đa `1.00%`) và danh sách phù phép cấp X
- `/smpforge test 1` .. `/smpforge test 4` — rèn thử theo bậc (không mất đồ)
- `/smpforge testitem <recipe_id>` — rèn thử từng công thức cụ thể (vd: `iron_claymore`, `pal_netherite_crusader_armor_chest_smithing`)
- `/smpforge stats` — xem thống kê rèn cá nhân
- `/smpforge reload` *(cần OP)* — nạp lại `config/smp_forge_hardcore.json` không cần khởi động lại server
