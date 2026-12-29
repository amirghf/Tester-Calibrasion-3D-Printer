# نقاط لاگ عیب‌یابی اپلیکیشن MakerTune (Debug Log Points)

این سند فهرست تمامی نقاط لاگ ثبت‌شده با برچسب `MT_DBG` را در اپلیکیشن MakerTune ارائه می‌دهد.

---

## فهرست نقاط لاگ زیربند 1.1 - ظاهر صفحه اتصال

### 1. MT_DBG_01
- **شماره لاگ:** 01
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در تابع `ConnectionScreen` (بلاک `LaunchedEffect(Unit)`)
- **توضیح فارسی:** هنگام باز شدن صفحه اتصال و لود اولیه لایه UI فراخوانی شده و اسکن اولیه دستگاه‌های USB متصل را اجرا می‌کند.
- **مقدارهای ممکن و معنی:** `screen=connection` (نمایشگر ورود کاربر به صفحه اتصال)
- **نتیجه درست:** با باز شدن صفحه اتصال، خط لاگ `MT_DBG_01 screen=connection` در Logcat ثبت شود و لیست دستگاه‌های USB به‌روز گردد.

---

### 2. MT_DBG_02
- **شماره لاگ:** 02
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در تابع `ConnectionScreen` (رویداد کلیک روی ModeTabهای مد اتصال)
- **توضیح فارسی:** ثبت تغییر مد انتخاب‌شده توسط کاربر بین ارتباط کابل USB و وای‌فای.
- **مقدارهای ممکن و معنی:**
  - `mode=cable` (انتخاب مد کابل USB OTG)
  - `mode=wifi` (انتخاب مد وای‌فای)
- **نتیجه درست:** هنگام کلیک روی چیپ «کابل»، لاگ `MT_DBG_02 mode=cable` و هنگام کلیک روی «وای‌فای»، لاگ `MT_DBG_02 mode=wifi` ثبت گردد.

---

### 3. MT_DBG_03
- **شماره لاگ:** 03
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در گزینه‌های Dropdownمنوی نرخ باود
- **توضیح فارسی:** ثبت انتخاب سرعت ارتباط سریال (Baud Rate) جدید توسط کاربر از منوی افتادنی.
- **مقدارهای ممکن و معنی:** `baud=115200`، `baud=250000`، `baud=57600` و سایر مقادیر موجود در `MachineConfig.SUPPORTED_BAUD_RATES`
- **نتیجه درست:** با انتخاب هر سرعت، مقدار انتخابی ثبت شده (مثلاً `MT_DBG_03 baud=115200`) و در `uiState` ذخیره شود.

---

### 4. MT_DBG_04
- **شماره لاگ:** 04
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در تابع `SelectField` (رویداد کلیک روی دکمه Surface)
- **توضیح فارسی:** ثبت باز شدن منوی کشویی (DropdownMenu) سرعت ارتباط یا انتخاب فرمورک.
- **مقدارهای ممکن و معنی:**
  - `menu=baud_dropdown` (باز شدن منوی افتادنی نرخ باود)
  - `menu=firmware_dropdown` (باز شدن منوی افتادنی نام فرمورک)
- **نتیجه درست:** با کلیک روی هر دکمه منوی افتادنی، نام منوی مربوطه با کلید `menu=` لاگ شود.

---

### 5. MT_DBG_05
- **شماره لاگ:** 05
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در گزینه‌های Dropdownمنوی نام فرمورک
- **توضیح فارسی:** ثبت انتخاب پروفایل فرمورک فعال توسط کاربر.
- **مقدارهای ممکن و معنی:** `firmware=makercore`، `firmware=marlin`، `firmware=reprap` و غیره (شناسه profile.id)
- **نتیجه درست:** با انتخاب هر فرمورک از منو، شناسه آن (مثلاً `MT_DBG_05 firmware=makercore`) ثبت و منو بسته شود.

---

### 6. MT_DBG_06
- **شماره لاگ:** 06
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در رویداد onCheckedChange کلید Switch اتصال خودکار
- **توضیح فارسی:** ثبت تغییر وضعیت کلید سوئیچ اتصال خودکار با وصل کابل USB.
- **مقدارهای ممکن و معنی:**
  - `auto=true` (فعال‌سازی اتصال خودکار)
  - `auto=false` (غیرفعال‌سازی اتصال خودکار)
- **نتیجه درست:** با جابه‌جا کردن کلید سوئیچ، وضعیت جدید به صورت `MT_DBG_06 auto=true` یا `MT_DBG_06 auto=false` لاگ شود.

---

### 7. MT_DBG_07
- **شماره لاگ:** 07
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در کلید اتصال USB (Button)
- **توضیح فارسی:** ثبت کلیک کاربر روی دکمه «اتصال» جهت اسکن مجدد و شروع فرایند ارتباط سریال.
- **مقدارهای ممکن و معنی:** `connect`
- **نتیجه درست:** با زدن دکمه «اتصال»، لاگ `MT_DBG_07 connect` ثبت شده و توابع اسکن و اتصال USB اجرا گردند.

---

### 8. MT_DBG_08
- **شماره لاگ:** 08
- **زیربند:** 1.1 - ظاهر صفحه اتصال
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/connection/ConnectionScreen.kt` در کلید قطع اتصال USB (Button)
- **توضیح فارسی:** ثبت کلیک کاربر روی دکمه «قطع اتصال» جهت بستن درگاه سریال.
- **مقدارهای ممکن و معنی:** `disconnect`
- **نتیجه درست:** با زدن دکمه «قطع اتصال»، لاگ `MT_DBG_08 disconnect` ثبت شده و اتصال سریال قطع شود.

### 9. MT_DBG_09
- زیربند: 1.1
- فایل و تابع: ConnectionScreen.kt، تابع ConnectionScreen
- توضیح: تایپ آدرس IP یا پورت در بخش وای‌فای
- مقدارها: ip=متن واردشده، port=عدد حداکثر 5 رقمی
- نتیجه درست: با هر تغییر متن، یک خط لاگ ثبت شود

### 10. MT_DBG_10
- زیربند: 1.1
- فایل و تابع: ConnectionScreen.kt، تابع ConnectionScreen
- توضیح: سوئیچ اتصال خودکار وای‌فای (فعلاً فقط ظاهر)
- مقدارها: wifiAuto=true روشن، wifiAuto=false خاموش
- نتیجه درست: با هر لمس، مقدار برعکس شود

---

## فهرست نقاط لاگ زیربند 2.1 - ظاهر صفحه حرکت

### 11. MT_DBG_11
- **شماره لاگ:** 11
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** باز شدن صفحه حرکت
- **مقدارهای ممکن و معنی:** `screen=motion`
- **نتیجه درست:** با باز شدن صفحه حرکت، این خط لاگ ثبت شود.

---

### 12. MT_DBG_12
- **شماره لاگ:** 12
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** انتخاب گام حرکت
- **مقدارهای ممکن و معنی:** `step=1.0` تا `step=200.0`
- **نتیجه درست:** با کلیک روی هر گام، مقدار آن لاگ شود.

---

### 13. MT_DBG_13
- **شماره لاگ:** 13
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** کلیک روی دکمه حرکت محورها
- **مقدارهای ممکن و معنی:** `jog=X+`، `jog=X-`، `jog=Y+`، `jog=Y-`، `jog=Z+`، `jog=Z-`
- **نتیجه درست:** با کلیک روی هر دکمه، سمت حرکت لاگ شود.

---

### 14. MT_DBG_14
- **شماره لاگ:** 14
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** کلیک روی دکمه هوم محورها
- **مقدارهای ممکن و معنی:** `home=all`، `home=X`، `home=Y`، `home=Z`
- **نتیجه درست:** با کلیک روی هر دکمه، محور لاگ شود.

---

### 15. MT_DBG_15
- **شماره لاگ:** 15
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** کلیک روی دکمه خاموش کردن موتورها
- **مقدارهای ممکن و معنی:** `motors_off`
- **نتیجه درست:** با کلیک روی دکمه، لاگ ثبت شود.

---

### 16. MT_DBG_16
- **شماره لاگ:** 16
- **زیربند:** 2.1 - ظاهر صفحه حرکت
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/motion/MotionScreen.kt` در تابع `MotionScreen`
- **توضیح فارسی:** به‌روزرسانی موقعیت محورها
- **مقدارهای ممکن و معنی:** `refresh`
- **نتیجه درست:** با کلیک روی آیکون به‌روزرسانی، لاگ ثبت شود.

---

## فهرست نقاط لاگ زیربند 2.1 - ظاهر صفحه سنسورها

### 17. MT_DBG_17
- **شماره لاگ:** 17
- **زیربند:** 2.1 - ظاهر صفحه سنسورها
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/sensors/SensorsScreen.kt` در تابع `SensorsScreen`
- **توضیح فارسی:** باز شدن صفحه سنسورها
- **مقدارهای ممکن و معنی:** `screen=sensors`
- **نتیجه درست:** با باز شدن تب سنسورها یک خط لاگ ثبت شود.

---

### 18. MT_DBG_18
- **شماره لاگ:** 18
- **زیربند:** 2.1 - ظاهر صفحه سنسورها
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/sensors/SensorsScreen.kt` در تابع `Action`
- **توضیح فارسی:** لمس دکمه‌های BLTouch
- **مقدارهای ممکن و معنی:** `bltouch=deploy` (پایین)، `stow` (بالا)، `selftest` (تست خودکار)، `reset_alarm` (رفع هشدار)
- **نتیجه درست:** با هر لمس دکمه یک خط لاگ ثبت شود.

---

## فهرست نقاط لاگ زیربند 8.1 - ظاهر تست اکسترودر

### 19. MT_DBG_19
- **شماره لاگ:** 19
- **زیربند:** 8.1 - ظاهر تست اکسترودر
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/thermal/ExtruderTestScreen.kt` در تابع `ExtruderTestScreen`
- **توضیح فارسی:** باز شدن صفحه تست اکسترودر
- **مقدارهای ممکن و معنی:** `screen=extruder`
- **نتیجه درست:** با باز شدن تب اکسترودر، این خط لاگ ثبت شود.

---

### 20. MT_DBG_20
- **شماره لاگ:** 20
- **زیربند:** 8.1 - ظاهر تست اکسترودر
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/thermal/ExtruderTestScreen.kt`
- **توضیح فارسی:** لمس دکمه‌های تست اکسترودر
- **مقدارهای ممکن و معنی:** `action=heater200`، `action=step_مقدار`، `action=retract`، `action=extrude`، `action=cold_rule_true/false`
- **نتیجه درست:** با هر لمس دکمه، اکشن مربوطه لاگ شود.

---

## فهرست نقاط لاگ زیربند 9.1 - ظاهر تست صفحه داغ

### 21. MT_DBG_21
- **شماره لاگ:** 21
- **زیربند:** 9.1 - ظاهر تست صفحه داغ
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/thermal/BedTestScreen.kt` در تابع `BedTestScreen`
- **توضیح فارسی:** باز شدن صفحه تست صفحه داغ
- **مقدارهای ممکن و معنی:** `screen=bed`
- **نتیجه درست:** با باز شدن تب صفحه داغ، این خط لاگ ثبت شود.

---

### 22. MT_DBG_22
- **شماره لاگ:** 22
- **زیربند:** 9.1 - ظاهر تست صفحه داغ
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/thermal/BedTestScreen.kt`
- **توضیح فارسی:** لمس دکمه هیتر صفحه داغ
- **مقدارهای ممکن و معنی:** `action=heater60`
- **نتیجه درست:** با کلیک روی دکمه هیتر، این لاگ ثبت شود.

---

## فهرست نقاط لاگ زیربند 10.1 - ظاهر لاگ

### 23. MT_DBG_23
- **شماره لاگ:** 23
- **زیربند:** 10.1 - ظاهر لاگ
- **فایل و تابع:** `app/src/main/java/com/example/ui/screens/log/LogScreen.kt` در تابع `LogScreen`
- **توضیح فارسی:** باز شدن صفحه لاگ
- **مقدارهای ممکن و معنی:** `screen=log`
- **نتیجه درست:** با باز شدن تب لاگ، این خط لاگ ثبت شود.

---

- MT_DBG_24 | زیربند 1.1 | Theme.kt، MakerTuneTheme | رنگ آیکون‌های نوار گوشی | lightBars=true در روشن، false در تیره | مطابق حالت فعلی
- MT_DBG_25 | حذف شده
- MT_DBG_26 | حذف شده
- MT_DBG_27 | حذف شده
- MT_DBG_28 | 3.2 تا 6.2 | CalibrationEngine.kt، cmd و launchTask | دستور فرستاده‌شده یا خطا | cmd=... یا error=... | فقط cmd، بدون error
- MT_DBG_29 | 3.2 تا 6.2 | CalibrationEngine.kt، setPhase | مرحله ویزارد | axis=X,Y,Z,E,N و phase=READY,MOVED,DONE,IDLE | ترتیب READY، MOVED، DONE
- MT_DBG_30: ToolsEngine، cmd و task. دستور یا خطا.
- MT_DBG_31: ToolsEngine، poll. تغییر وضعیت ورودی‌ها.
- MT_DBG_32: VibrationEngine.test؛ مرحله لرزش؛ شماره تست، عنوان و مقدار rms. درست: عدد صفر یا مثبت.
- MT_DBG_33 | 2.2 | PrinterViewModel.motionBlocked | حرکت دستی هنگام عملیات دیگر رد شد | motionBlocked | فقط هنگام عملیات نیمه‌کاره
- MT_DBG_34 | 1.2 | PrinterViewModel.closeTransportInternal | پاک شدن وضعیت ارتباط | linkStateReset | با هر اتصال تازه یا قطع
- MT_DBG_35: VibrationEngine.start و ladder؛ مرحله لرزش؛ error=متن خطا، یا accepted=مقدار قبول‌شده و stop=دلیل توقف (firmware، vibration، distance، rejected، steps). درست: بدون error. (توجه: شماره 35 قبلاً برای AppNavigation.AboutMeDialog نیز استفاده شده بود)
- MT_DBG_36 | 1.2 | PrinterViewModel.connectWifi | wifi=connected یا failed
- MT_DBG_37 | 1.2 | PrinterViewModel.scanWifi | found=آدرس یا null
- MT_DBG_38 | 3.2، 4.2، 5.2 | CalibrationEngine.answerNo | محور، مقدار فرمان، اندازه، Steps





