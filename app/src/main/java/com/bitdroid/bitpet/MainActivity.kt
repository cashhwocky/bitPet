package com.bitdroid.bitpet

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var scroll: ScrollView
    private lateinit var root: LinearLayout
    private var s = PetState()
    private var frame = 0

    // care-screen views we update in place
    private var petImage: ImageView? = null
    private var feelingText: TextView? = null
    private var needsText: TextView? = null
    private var eventText: TextView? = null
    private var scene: FrameLayout? = null
    private var lightsBtn: TextView? = null
    private var heartsText: TextView? = null
    private val bars = mutableMapOf<String, Pair<ProgressBar, TextView>>()

    // adoption picks
    private var pickSpecies = Species.CAT
    private var pickCoat = Coat.ORANGE

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun col(light: Int, night: Int) = getColor(if (dark) night else light)
    private val cBg get() = col(android.R.color.system_accent2_50, android.R.color.system_neutral1_900)
    private val cCard get() = col(android.R.color.system_accent2_100, android.R.color.system_neutral1_800)
    private val cText get() = col(android.R.color.system_neutral1_900, android.R.color.system_neutral1_50)
    private val cSub get() = col(android.R.color.system_neutral2_600, android.R.color.system_neutral2_300)
    private val cAccent get() = col(android.R.color.system_accent1_600, android.R.color.system_accent1_200)
    private val cOnAccent get() = col(android.R.color.system_accent1_0, android.R.color.system_accent1_900)
    private val cTonal get() = col(android.R.color.system_accent1_100, android.R.color.system_accent1_700)
    private val cOnTonal get() = col(android.R.color.system_accent1_900, android.R.color.system_accent1_50)
    private val fxColor get() = if (dark) 0xFFEDE7F6.toInt() else 0xFF3A2E55.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.setBackgroundColor(cBg)
        scroll = ScrollView(this).apply { isFillViewport = true }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }
        scroll.addView(root)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        setContentView(scroll)
        Nagger.channel(this)
        Ticker.schedule(this)
        s = PetStore.fresh(this)
        build()
        maybeAutoUpdate()
    }

    override fun onResume() {
        super.onResume()
        s = PetStore.fresh(this)
        build()
        ui.removeCallbacksAndMessages(null)
        ui.post(animLoop)
        ui.postDelayed(simLoop, 30_000L)
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacksAndMessages(null)
        PetStore.save(this, s)
        PetWidget.refreshAll(this, s)
    }

    private val animLoop = object : Runnable {
        override fun run() {
            frame++
            drawPet()
            ui.postDelayed(this, 700L)
        }
    }

    private val simLoop = object : Runnable {
        override fun run() {
            val wasGone = s.ranAway
            Sim.catchUp(s, System.currentTimeMillis())
            PetStore.save(this@MainActivity, s)
            if (s.ranAway != wasGone) build() else refreshCare()
            ui.postDelayed(this, 30_000L)
        }
    }

    // ---------------- screens ----------------

    private fun build() {
        root.removeAllViews()
        petImage = null; feelingText = null; needsText = null; eventText = null; scene = null; lightsBtn = null; heartsText = null
        bars.clear()
        when {
            !s.adopted -> buildAdopt()
            s.ranAway -> buildGone()
            else -> buildCare()
        }
        buildFooter()
    }

    private fun buildAdopt() {
        root.addView(title("Adopt a pet"))
        root.addView(sub("Your pet lives in real time. They get hungry, thirsty, bored and dirty even when the app is closed."))
        root.addView(hardToggle(), lpTop(10))

        val grid = GridLayout(this).apply { columnCount = 3; useDefaultMargins = false }
        val cards = mutableListOf<Pair<Species, View>>()
        val coatRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val coatWrap = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(coatRow) }
        val blurb = sub(pickSpecies.blurb)

        fun refreshPicks() {
            for ((sp, v) in cards) v.background = rounded(if (sp == pickSpecies) cTonal else cCard, 22, if (sp == pickSpecies) cAccent else 0)
            coatWrap.visibility = if (pickSpecies == Species.CAT) View.VISIBLE else View.GONE
            blurb.text = pickSpecies.blurb
            for (i in 0 until coatRow.childCount) {
                val chip = coatRow.getChildAt(i) as TextView
                val on = chip.tag == pickCoat
                chip.background = rounded(if (on) cAccent else cCard, 50)
                chip.setTextColor(if (on) cOnAccent else cText)
            }
            // re-render cat thumbnail in chosen coat
            for ((sp, v) in cards) if (sp == Species.CAT) {
                ((v as LinearLayout).getChildAt(0) as ImageView)
                    .setImageBitmap(PetRenderer.render(Species.CAT, pickCoat, Mood.HAPPY, dp(84), fx = fxColor))
            }
        }

        for (sp in Species.entries) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp(8), dp(6), dp(10))
                val img = ImageView(context).apply {
                    setImageBitmap(PetRenderer.render(sp, if (sp == Species.CAT) pickCoat else Coat.ORANGE, Mood.HAPPY, dp(84), fx = fxColor))
                }
                addView(img, LinearLayout.LayoutParams(dp(84), dp(84)))
                addView(TextView(context).apply {
                    text = sp.label; setTextColor(cText); textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                })
                setOnClickListener { pickSpecies = sp; refreshPicks() }
            }
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0; setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(card, lp)
            cards += sp to card
        }
        root.addView(grid, lpTop(12))
        root.addView(blurb, lpTop(8))

        for (coat in Coat.entries) {
            coatRow.addView(TextView(this).apply {
                tag = coat; text = coat.label; textSize = 14f
                setPadding(dp(16), dp(9), dp(16), dp(9))
                setOnClickListener { pickCoat = coat; refreshPicks() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        root.addView(coatWrap, lpTop(12))

        val name = EditText(this).apply {
            hint = "Name your pet"; setText(""); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setTextColor(cText); setHintTextColor(cSub); textSize = 17f
            background = rounded(cCard, 18); setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        root.addView(name, lpTop(14))

        root.addView(primary("Adopt") {
            PetStore.adopt(this, pickSpecies, if (pickSpecies == Species.CAT) pickCoat else Coat.ORANGE, name.text.toString())
            s = PetStore.fresh(this)
            askNotifications()
            PetWidget.refreshAll(this, s)
            build()
            scroll.scrollTo(0, 0)
        }, lpTop(14))
        refreshPicks()
    }

    private fun buildGone() {
        root.addView(title("${s.name} ran away"))
        root.addView(sub("They left ${hoursSince(s.lastEventAt)} after going too long without care. They lived with you for ${s.ageDays} day${if (s.ageDays == 1) "" else "s"}."))
        val img = ImageView(this).apply {
            setImageBitmap(PetRenderer.render(s.species, s.coat, Mood.GONE, dp(220), fx = fxColor))
        }
        val card = FrameLayout(this).apply { background = rounded(cCard, 28); addView(img, FrameLayout.LayoutParams(dp(220), dp(220), Gravity.CENTER)) }
        root.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)).apply { topMargin = dp(16) })
        root.addView(primary("Adopt a new pet") {
            getSharedPreferences("pet", Context.MODE_PRIVATE).edit().clear().apply()
            s = PetState(); build()
        }, lpTop(16))
    }

    private fun buildCare() {
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        names.addView(title(s.name))
        names.addView(sub("${s.species.label}${if (s.species == Species.CAT) " · ${s.coat.label}" else ""} · Day ${s.ageDays + 1}"))
        header.addView(names, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heartsText = TextView(this).apply {
            textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(cOnTonal)
            background = rounded(cTonal, 50); setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        header.addView(heartsText)
        root.addView(header)

        // scene
        val img = ImageView(this).apply {
            setOnClickListener {
                act(Sim.cuddle(s))
                animate().scaleX(1.08f).scaleY(0.92f).setDuration(110).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                }.start()
            }
        }
        petImage = img
        scene = FrameLayout(this).apply { addView(img, FrameLayout.LayoutParams(dp(230), dp(230), Gravity.CENTER)) }
        root.addView(scene, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(270)).apply { topMargin = dp(14) })

        feelingText = TextView(this).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(cText); gravity = Gravity.CENTER }
        root.addView(feelingText, lpTop(12))
        needsText = TextView(this).apply { textSize = 15f; setTextColor(cAccent); gravity = Gravity.CENTER }
        root.addView(needsText, lpTop(2))
        eventText = TextView(this).apply {
            textSize = 14f; setTextColor(cSub); gravity = Gravity.CENTER
            background = rounded(cCard, 16); setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        root.addView(eventText, lpTop(10))

        // stats
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(cCard, 24); setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        for ((key, label, color) in listOf(
            Triple("food", "🍖 Food", 0xFFE8894A), Triple("water", "💧 Water", 0xFF3FA9F5),
            Triple("fun", "🎾 Fun", 0xFFE85FA4), Triple("energy", "⚡ Energy", 0xFFF2C94C),
            Triple("clean", "🫧 Clean", 0xFF3FC7A6), Triple("health", "❤️ Health", 0xFFEF5350),
        )) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)) }
            row.addView(TextView(this).apply { text = label; textSize = 14f; setTextColor(cText) }, LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT))
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progressTintList = ColorStateList.valueOf(color.toInt())
                progressBackgroundTintList = ColorStateList.valueOf(col(android.R.color.system_accent2_200, android.R.color.system_neutral2_700))
            }
            row.addView(bar, LinearLayout.LayoutParams(0, dp(10), 1f))
            val num = TextView(this).apply { textSize = 13f; setTextColor(cSub); gravity = Gravity.END }
            row.addView(num, LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT))
            stats.addView(row)
            bars[key] = bar to num
        }
        root.addView(stats, lpTop(14))

        // actions
        val grid = GridLayout(this).apply { columnCount = 3 }
        val actions = listOf<Triple<String, String, () -> String>>(
            Triple("🍖", "Feed") { Sim.feed(s) },
            Triple("💧", "Water") { Sim.water(s) },
            Triple("🍪", "Treat") { Sim.treat(s) },
            Triple("🎾", "Play") { Sim.play(s) },
            Triple("🤗", "Cuddle") { Sim.cuddle(s) },
            Triple("🧹", "Clean up") { Sim.cleanPoop(s) },
            Triple("🛁", "Bath") { Sim.bath(s) },
            Triple("💡", "Lights") { Sim.lights(s) },
            Triple("💊", "Medicine") { Sim.medicine(s) },
        )
        for ((emoji, label, fn) in actions) {
            val b = TextView(this).apply {
                text = "$emoji\n$label"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(cOnTonal)
                background = rounded(cTonal, 22); setPadding(0, dp(14), 0, dp(14))
                setOnClickListener { act(fn()) }
            }
            if (label == "Lights") lightsBtn = b
            grid.addView(b, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0; setMargins(dp(4), dp(4), dp(4), dp(4))
            })
        }
        root.addView(grid, lpTop(12))

        refreshCare()
    }

    private fun buildFooter() {
        root.addView(section("Widget & settings"), lpTop(24))
        root.addView(tonal("Add widget to home screen") {
            val mgr = getSystemService(AppWidgetManager::class.java)
            if (mgr != null && mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(this, PetWidget::class.java), null, null)
            else toast("Long-press your home screen → Widgets → bitPet")
        }, lpTop(8))

        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (s.adopted && !s.ranAway) root.addView(hardToggle(), lpTop(8))
        root.addView(toggle("Notify me when my pet needs something", prefs.getBoolean("notify", true)) {
            prefs.edit().putBoolean("notify", it).apply(); if (it) askNotifications()
        }, lpTop(8))
        root.addView(toggle("Check for updates automatically", prefs.getBoolean("autoUpdate", true)) {
            prefs.edit().putBoolean("autoUpdate", it).apply()
        }, lpTop(4))
        root.addView(tonal("Check for updates · v${BuildConfig.VERSION_NAME}") { checkUpdate(manual = true) }, lpTop(8))

        if (s.adopted && !s.ranAway) {
            root.addView(TextView(this).apply {
                text = "Give ${s.name} up for adoption"; textSize = 14f; setTextColor(0xFFE5484D.toInt()); gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(6))
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Give up ${s.name}?")
                        .setMessage("${s.name} will be gone for good. This can't be undone.")
                        .setPositiveButton("Give up") { _, _ ->
                            getSharedPreferences("pet", Context.MODE_PRIVATE).edit().clear().apply()
                            s = PetState(); build(); PetWidget.refreshAll(this@MainActivity, s)
                        }
                        .setNegativeButton("Keep", null)
                        .show()
                }
            }, lpTop(8))
        }
        root.addView(TextView(this).apply {
            text = "bitPet · part of bitDroid\nMade by Alex Desrosier"; textSize = 12f; setTextColor(cSub); gravity = Gravity.CENTER
        }, lpTop(18))
    }

    // ---------------- care updates ----------------

    private fun act(msg: String) {
        s.lastEvent = msg; s.lastEventAt = System.currentTimeMillis()
        PetStore.save(this, s)
        if (s.ranAway || !s.adopted) { build(); return }
        refreshCare()
        PetWidget.refreshAll(this, s)
    }

    private fun refreshCare() {
        if (feelingText == null) return
        feelingText?.text = Sim.feeling(s)
        val needs = Sim.needs(s)
        needsText?.text = if (needs.isEmpty()) (if (s.asleep) "Shh… let them rest" else "Nothing needed right now")
        else needs.joinToString("  ·  ") { (n, u) -> if (u) "⚠ $n" else n }
        eventText?.text = s.lastEvent.ifEmpty { "Tap ${s.name} to cuddle." }
        heartsText?.text = "♥ ${s.affection}"
        lightsBtn?.text = if (s.lightsOff) "🌙\nLights on" else "💡\nLights off"
        val sceneColor = if (s.lightsOff) 0xFF1B1733.toInt() else cCard
        scene?.background = rounded(sceneColor, 28)
        fun set(k: String, v: Float) { bars[k]?.let { (b, t) -> b.progress = v.toInt(); t.text = "${v.toInt()}" } }
        set("food", s.food); set("water", s.water); set("fun", s.fun)
        set("energy", s.energy); set("clean", s.clean); set("health", s.health)
        drawPet()
    }

    private fun drawPet() {
        val img = petImage ?: return
        val fx = if (s.lightsOff) 0xFFEDE7F6.toInt() else fxColor
        img.setImageBitmap(PetRenderer.render(s.species, s.coat, Sim.mood(s), dp(230), frame, s.poops, s.clean < 30f, fx))
        img.alpha = if (s.lightsOff) 0.85f else 1f
    }

    // ---------------- updates ----------------

    private fun maybeAutoUpdate() {
        val p = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!p.getBoolean("autoUpdate", true)) return
        val last = p.getLong("lastUpdateCheck", 0L)
        if (System.currentTimeMillis() - last < 6 * 3_600_000L) return
        p.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply()
        checkUpdate(manual = false)
    }

    private fun checkUpdate(manual: Boolean) {
        if (manual) toast("Checking…")
        Thread {
            try {
                val conn = (URL("https://api.github.com/repos/cashhwocky/bitPet/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val j = JSONObject(body)
                val tag = j.optString("tag_name").removePrefix("v")
                var apk: String? = null
                val assets = j.optJSONArray("assets")
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) { apk = a.optString("browser_download_url"); break }
                }
                val url = apk ?: j.optString("html_url")
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    if (newer(tag, BuildConfig.VERSION_NAME)) {
                        AlertDialog.Builder(this)
                            .setTitle("bitPet $tag is out")
                            .setMessage("You're on ${BuildConfig.VERSION_NAME}. Download the update?")
                            .setPositiveButton("Download") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            .setNegativeButton("Later", null)
                            .show()
                    } else if (manual) toast("You're up to date")
                }
            } catch (e: Exception) {
                if (manual) runOnUiThread { toast("Couldn't check: ${e.javaClass.simpleName}") }
            }
        }.start()
    }

    private fun newer(remote: String, local: String): Boolean {
        val r = remote.split('.').map { it.toIntOrNull() ?: 0 }
        val l = local.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    // ---------------- small helpers ----------------

    private fun askNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 3)
        }
    }

    private fun hoursSince(t: Long): String {
        val h = ((System.currentTimeMillis() - t) / 3_600_000L).coerceAtLeast(0)
        return when { h < 1 -> "just now"; h < 48 -> "${h}h ago"; else -> "${h / 24} days ago" }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lpTop(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != 0) setStroke(dp(2), strokeColor)
    }

    private fun title(t: String) = TextView(this).apply { text = t; textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setTextColor(cText) }
    private fun section(t: String) = TextView(this).apply { text = t; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(cText) }
    private fun sub(t: String) = TextView(this).apply { text = t; textSize = 14f; setTextColor(cSub); setLineSpacing(0f, 1.15f) }

    private fun primary(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setTextColor(cOnAccent); background = rounded(cAccent, 50); setPadding(0, dp(16), 0, dp(16))
        setOnClickListener { onClick() }
    }

    private fun tonal(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 15f; gravity = Gravity.CENTER
        setTextColor(cOnTonal); background = rounded(cTonal, 50); setPadding(0, dp(14), 0, dp(14))
        setOnClickListener { onClick() }
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun toggle(label: String, on: Boolean, changed: (Boolean) -> Unit) = Switch(this).apply {
        text = label; isChecked = on; textSize = 14f; setTextColor(cText)
        setPadding(dp(4), dp(8), dp(4), dp(8))
        setOnCheckedChangeListener { _, c -> changed(c) }
    }

    private fun hardToggle(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(cCard, 20); setPadding(dp(14), dp(6), dp(14), dp(12))
        }
        val info = sub("")
        fun setInfo(on: Boolean) {
            info.text = if (on) "Hard: needs drain fast, overfeeding and treats make them sick, medicine can fail, and if you neglect them they run away for good."
            else "Easy: needs drain slowly, sickness is rare, and your pet never runs away."
        }
        box.addView(toggle("Hard realistic care", s.hard) { on ->
            if (on && s.adopted && !s.ranAway) {
                AlertDialog.Builder(this)
                    .setTitle("Turn on hard mode?")
                    .setMessage("${s.name} will need real care. If you neglect them, they'll run away for good.")
                    .setPositiveButton("Turn on") { _, _ -> setHard(true); setInfo(true) }
                    .setNegativeButton("Cancel") { _, _ -> build() }
                    .setOnCancelListener { build() }
                    .show()
            } else { setHard(on); setInfo(on) }
        })
        setInfo(s.hard)
        box.addView(info)
        return box
    }

    private fun setHard(on: Boolean) {
        // catch up under the old rules first so the switch isn't retroactive
        Sim.catchUp(s, System.currentTimeMillis())
        s.hard = on
        PetStore.save(this, s)
        PetWidget.refreshAll(this, s)
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
