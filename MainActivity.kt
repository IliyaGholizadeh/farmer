package com.iliya.gatherbot

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var cbBlack: CheckBox
    private lateinit var cbDataOff: CheckBox

    private val numFields = LinkedHashMap<String, EditText>()
    private val numDefaults = mapOf(
        "interval" to 180,
        "repeats" to 5,
        "load" to 30,
        "step" to 3,
        "march" to 10
    )
    private val px = ArrayList<EditText>()
    private val py = ArrayList<EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(dp(16), dp(40), dp(16), dp(24))
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "بات جمع‌آوری نبرد امپراتوری"
            textSize = 20f
        })
        status = TextView(this)
        status.setPadding(0, dp(8), 0, dp(8))
        root.addView(status)

        root.addView(btn("۱) روشن کردن سرویس دسترسی‌پذیری") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(btn("۲) تنظیمات اپ (Allow restricted settings، پاپ‌آپ، شروع خودکار)") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        })
        root.addView(btn("۳) باتری: بدون محدودیت") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        })
        root.addView(btn("۴) انتخاب بازی") { pickGame() })

        root.addView(title("تنظیمات"))
        addNum(root, "interval", "فاصله بین دورها (دقیقه)")
        addNum(root, "repeats", "تعداد تکرار در هر دور")
        addNum(root, "load", "صبر برای لود شدن بازی (ثانیه)")
        addNum(root, "step", "صبر بین مراحل (ثانیه)")
        addNum(root, "march", "صبر بعد از اعزام (ثانیه)")

        cbBlack = CheckBox(this)
        cbBlack.text = "صفحه سیاه و کم‌نور موقع اجرا"
        cbBlack.isChecked = Prefs.getBool(this, "black", true)
        root.addView(cbBlack)

        cbDataOff = CheckBox(this)
        cbDataOff.text = "اگه اپ داده موبایل رو روشن کرد، آخر دور خاموشش کنه"
        cbDataOff.isChecked = Prefs.getBool(this, "dataoff", true)
        root.addView(cbDataOff)

        root.addView(title("مختصات کلیک‌ها (درصد از عرض و ارتفاع صفحه)"))
        for (i in Prefs.pointNames.indices) {
            root.addView(TextView(this).apply {
                text = Prefs.pointNames[i]
                setPadding(0, dp(8), 0, 0)
            })
            val (x, y) = Prefs.getPoint(this, i)
            val ex = decField(x, "X٪")
            val ey = decField(y, "Y٪")
            px.add(ex)
            py.add(ey)
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.addView(ex)
            row.addView(ey)
            row.addView(btn("تست") { testPoint(i) })
            root.addView(row)
        }

        root.addView(title("اجرا"))
        root.addView(btn("ذخیره") {
            save()
            toast("ذخیره شد")
        })
        root.addView(btn("شروع زمان‌بندی") {
            save()
            Scheduler.schedule(this)
            toast("زمان‌بندی روشن شد")
            refresh()
        })
        root.addView(btn("توقف زمان‌بندی") {
            Scheduler.cancel(this)
            toast("زمان‌بندی خاموش شد")
            refresh()
        })
        root.addView(btn("اجرای فوری (تست)") {
            save()
            val s = ClickerService.instance
            if (s == null) {
                toast("اول سرویس دسترسی‌پذیری رو روشن کن")
            } else if (s.startRound(true)) {
                toast("دور شروع شد")
            } else {
                toast("یه دور در حال اجراست")
            }
        })

        root.addView(title("گزارش"))
        logView = TextView(this)
        logView.textSize = 12f
        root.addView(logView)
        root.addView(btn("بروزرسانی گزارش") { refresh() })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    // ------------------------------------------------------------------ actions

    private fun save() {
        numFields.forEach { (k, e) ->
            var v = e.text.toString().toIntOrNull() ?: numDefaults.getValue(k)
            if (k == "interval" || k == "repeats") v = v.coerceAtLeast(1)
            Prefs.setInt(this, k, v)
        }
        for (i in px.indices) {
            val x = px[i].text.toString().toFloatOrNull()
            val y = py[i].text.toString().toFloatOrNull()
            if (x != null && y != null) {
                Prefs.setPoint(this, i, x.coerceIn(0f, 100f), y.coerceIn(0f, 100f))
            }
        }
        Prefs.setBool(this, "black", cbBlack.isChecked)
        Prefs.setBool(this, "dataoff", cbDataOff.isChecked)
    }

    private fun testPoint(i: Int) {
        save()
        val s = ClickerService.instance
        if (s == null) {
            toast("اول سرویس دسترسی‌پذیری رو روشن کن")
            return
        }
        if (i == 0) {
            toast("این تست وضعیت داده موبایل رو عوض می‌کنه. چند ثانیه صبر کن...")
            s.testDataTile()
            return
        }
        toast("۵ ثانیه وقت داری بری تو بازی و صفحه‌ی همین مرحله رو باز کنی")
        val (x, y) = Prefs.getPoint(this, i)
        Thread {
            Thread.sleep(5000)
            s.tapPercent(x, y)
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun pickGame() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
        val labels = apps.map { it.first }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("بازی رو انتخاب کن")
            .setItems(labels) { _, which ->
                Prefs.setStr(this, "game", apps[which].second)
                refresh()
            }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun refresh() {
        val pkg = Prefs.getStr(this, "game")
        val name = if (pkg.isEmpty()) {
            "انتخاب نشده"
        } else {
            try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        }
        val svc = if (ClickerService.instance != null) "روشن ✅" else "خاموش ❌"
        val next = Prefs.getLong(this, "next", 0L)
        val sch = if (Prefs.getBool(this, "enabled", false) && next > 0L) {
            "روشن، دور بعدی: " + SimpleDateFormat("HH:mm", Locale.US).format(Date(next))
        } else {
            "خاموش"
        }
        status.text = "سرویس دسترسی‌پذیری: $svc\nبازی: $name\nزمان‌بندی: $sch"
        logView.text = Prefs.getStr(this, "log").ifEmpty { "—" }
    }

    // ------------------------------------------------------------------ ui helpers

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    }

    private fun btn(t: String, f: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.setOnClickListener { f() }
        return b
    }

    private fun title(t: String): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = 17f
        v.setPadding(0, dp(20), 0, dp(4))
        return v
    }

    private fun addNum(root: LinearLayout, key: String, label: String) {
        val l = TextView(this)
        l.text = label
        l.setPadding(0, dp(8), 0, 0)
        root.addView(l)
        val e = EditText(this)
        e.inputType = InputType.TYPE_CLASS_NUMBER
        e.setText(Prefs.getInt(this, key, numDefaults.getValue(key)).toString())
        numFields[key] = e
        root.addView(e)
    }

    private fun decField(v: Float, hintText: String): EditText {
        val e = EditText(this)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        e.hint = hintText
        e.setText(v.toString())
        e.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        return e
    }
}
