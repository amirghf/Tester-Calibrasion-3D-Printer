package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HelpCard(body: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp)) {
        Text(if (open) "▲ بستن آموزش" else "▼ آموزش و توضیح", color = MaterialTheme.colorScheme.primary)
        if (open) Text(body, style = MaterialTheme.typography.bodySmall)
    }
}

object HelpTexts {
    private const val AXIS = "۱) «شروع» را بزن تا دستگاه هوم شود و به نقطه شروع برود.\n۲) روی قسمت متحرک نشانه بزن و خط‌کش را صفرِ همان نشانه بگذار.\n۳) «حرکت» را بزن و فاصله واقعی را با دقت اندازه بگیر.\n۴) اگر دقیق بود «دقیقاً درست» را بزن، وگرنه عدد را بنویس.\n۵) حداقل ۵ تست با اندازه‌های متفاوت انجام می‌شود. بعد میانگین Steps/mm را ذخیره کن.\nاگر اختلاف تست‌ها زیاد بود، تسمه، پولی و روش اندازه‌گیری را بررسی کن."
    fun cal(axis: Char): String = when (axis) {
        'E' -> "۱) نازل گرم می‌شود.\n۲) روی فیلامنت در ۱۲۰ میلی‌متریِ ورودی اکسترودر نشانه بزن.\n۳) اکسترودر ۱۰۰ میلی‌متر می‌کشد.\n۴) فاصله باقی‌مانده تا ورودی را اندازه بگیر. مقدار درست ۲۰ است."
        'N' -> "۱) نازل را تمیز کن و «شروع» را بزن.\n۲) یک کاغذ زیر نازل بگذار.\n۳) با دکمه‌ها آرام پایین برو تا کاغذ کمی گیر کند.\n۴) ذخیره کن. این عدد افست Z سنسور است."
        else -> AXIS
    }
    val tune = listOf(
        "حداکثر سرعت محور X (mm/s). زیاد: لرزش و جا انداختن استپ. شروع خوب: ۱۵۰.",
        "حداکثر سرعت محور Y. صفحه سنگین است، کمتر از X بگذار.",
        "حداکثر سرعت محور Z. پیچ Z کند است. شروع خوب: ۵ تا ۱۰.",
        "شتاب هنگام چاپ. کمتر: گوشه تمیزتر و چاپ کندتر. شروع: ۵۰۰ تا ۸۰۰.",
        "شتاب حرکت بدون چاپ. اگر صدای ضربه داری کم کن.",
        "Junction Deviation: سرعت عبور از گوشه. بیشتر: سریع‌تر و پرلرزش‌تر. شروع: 0.02.",
        "فرکانس Input Shaper محور X. سایه تکراری بعد از گوشه را حذف می‌کند. 0 یعنی خاموش.",
        "فرکانس Input Shaper محور Y. 0 یعنی خاموش.",
        "میرایی محور X: سرعت خاموش شدن لرزش. معمولاً 0.05 تا 0.2.",
        "میرایی محور Y. معمولاً 0.05 تا 0.2.",
        "سقف شتاب محور X. موتور بیشتر از این شتاب نمی‌گیرد.",
        "سقف شتاب محور Y. برای صفحه سنگین کمتر بگذار.",
        "سقف شتاب محور Z. شروع خوب: ۱۰۰."
    )
    const val SCURVE = "S-Curve شروع و پایان حرکت را نرم می‌کند و ضربه و صدا را کم می‌کند."
}
