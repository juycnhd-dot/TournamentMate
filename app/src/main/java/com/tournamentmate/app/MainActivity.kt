package com.tournamentmate.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class Tournament(
    var name: String,
    val teams: MutableList<String>,
    var killPts: Int,
    var placePts: List<Int>,
    val matches: MutableList<List<IntArray>> = mutableListOf()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("name", name)
        o.put("teams", JSONArray(teams))
        o.put("killPts", killPts)
        o.put("placePts", JSONArray(placePts))
        val ms = JSONArray()
        for (m in matches) {
            val arr = JSONArray()
            for (r in m) arr.put(JSONArray(listOf(r[0], r[1])))
            ms.put(arr)
        }
        o.put("matches", ms)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): Tournament {
            val teams = mutableListOf<String>()
            val ta = o.getJSONArray("teams")
            for (i in 0 until ta.length()) teams.add(ta.getString(i))
            val pp = mutableListOf<Int>()
            val pa = o.getJSONArray("placePts")
            for (i in 0 until pa.length()) pp.add(pa.getInt(i))
            val t = Tournament(o.getString("name"), teams, o.getInt("killPts"), pp)
            val ms = o.getJSONArray("matches")
            for (i in 0 until ms.length()) {
                val arr = ms.getJSONArray(i)
                val m = mutableListOf<IntArray>()
                for (j in 0 until arr.length()) {
                    val r = arr.getJSONArray(j)
                    m.add(intArrayOf(r.getInt(0), r.getInt(1)))
                }
                t.matches.add(m)
            }
            return t
        }
    }
}

class Row(val team: String) {
    var matches = 0
    var kills = 0
    var wins = 0
    var points = 0
}

fun standings(t: Tournament): List<Row> {
    val rows = t.teams.map { Row(it) }
    for (m in t.matches) {
        for (i in m.indices) {
            val row = rows[i]
            val kills = m[i][0]
            val place = m[i][1]
            row.matches++
            row.kills += kills
            if (place == 1) row.wins++
            row.points += kills * t.killPts + t.placePts.getOrElse(place - 1) { 0 }
        }
    }
    return rows.sortedWith(
        compareByDescending<Row> { it.points }
            .thenByDescending { it.wins }
            .thenByDescending { it.kills }
            .thenBy { it.team }
    )
}

class MainActivity : Activity() {

    private val bg = Color.parseColor("#0E0F13")
    private val card = Color.parseColor("#1A1C23")
    private val accent = Color.parseColor("#FF5A36")
    private val gray = Color.parseColor("#9AA0AE")

    private val tournaments = mutableListOf<Tournament>()
    private var back: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
        showHome()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val b = back
        if (b != null) b() else super.onBackPressed()
    }

    private fun prefs() = getSharedPreferences("tm", Context.MODE_PRIVATE)

    private fun load() {
        tournaments.clear()
        val s = prefs().getString("data", null) ?: return
        try {
            val a = JSONArray(s)
            for (i in 0 until a.length()) tournaments.add(Tournament.fromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
            // ignore broken data
        }
    }

    private fun save() {
        val a = JSONArray()
        for (t in tournaments) a.put(t.toJson())
        prefs().edit().putString("data", a.toString()).apply()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun confirm(msg: String, onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setPositiveButton("হ্যাঁ") { _, _ -> onYes() }
            .setNegativeButton("না", null)
            .show()
    }

    // ---------- UI helpers ----------

    private fun screen(bottomPad: Int = 32, content: LinearLayout.() -> Unit) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(bottomPad))
        col.content()
        val sv = ScrollView(this)
        sv.setBackgroundColor(bg)
        sv.setPadding(0, dp(40), 0, 0)
        sv.clipToPadding = false
        sv.addView(col)
        setContentView(sv)
    }

    private fun LinearLayout.label(
        text: String, size: Float = 14f, color: Int = Color.WHITE,
        bold: Boolean = false, top: Int = 0
    ): TextView {
        val tv = TextView(this@MainActivity)
        tv.text = text
        tv.textSize = size
        tv.setTextColor(color)
        if (bold) tv.typeface = Typeface.DEFAULT_BOLD
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(top)
        addView(tv, lp)
        return tv
    }

    private fun LinearLayout.button(
        text: String, filled: Boolean = true, top: Int = 12, onClick: () -> Unit
    ): TextView {
        val tv = TextView(this@MainActivity)
        tv.text = text
        tv.textSize = 15f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(if (filled) Color.WHITE else accent)
        tv.setPadding(dp(16), dp(14), dp(16), dp(14))
        val bgd = GradientDrawable()
        bgd.cornerRadius = dp(12).toFloat()
        if (filled) {
            bgd.setColor(accent)
        } else {
            bgd.setColor(card)
            bgd.setStroke(dp(1), accent)
        }
        tv.background = bgd
        tv.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(top)
        addView(tv, lp)
        return tv
    }

    private fun styledEdit(hint: String, text: String, inputType: Int): EditText {
        val et = EditText(this)
        et.hint = hint
        et.setText(text)
        et.setTextColor(Color.WHITE)
        et.setHintTextColor(Color.parseColor("#7A7F8C"))
        et.textSize = 15f
        et.inputType = inputType
        et.setPadding(dp(12), dp(10), dp(12), dp(10))
        val g = GradientDrawable()
        g.cornerRadius = dp(10).toFloat()
        g.setColor(card)
        g.setStroke(dp(1), Color.parseColor("#2C2F3A"))
        et.background = g
        return et
    }

    private fun LinearLayout.input(
        hint: String, text: String = "", multi: Boolean = false, top: Int = 8
    ): EditText {
        val type = if (multi) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        else InputType.TYPE_CLASS_TEXT
        val et = styledEdit(hint, text, type)
        if (multi) {
            et.minLines = 5
            et.gravity = Gravity.TOP
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(top)
        addView(et, lp)
        return et
    }

    private fun LinearLayout.tableRow(cols: List<String>, header: Boolean, rank: Int = 0) {
        val row = LinearLayout(this@MainActivity)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(10), dp(10), dp(10), dp(10))
        if (!header) {
            val g = GradientDrawable()
            g.cornerRadius = dp(8).toFloat()
            g.setColor(card)
            row.background = g
        }
        val weights = listOf(0.7f, 3f, 1.1f, 1.1f, 1.4f)
        for (i in cols.indices) {
            val tv = TextView(this@MainActivity)
            tv.text = cols[i]
            tv.textSize = if (header) 12f else 14f
            tv.setTextColor(
                if (header) gray else if (i == 0 && rank in 1..3) accent else Color.WHITE
            )
            if (!header && i == 4) tv.typeface = Typeface.DEFAULT_BOLD
            tv.gravity = if (i == 1) Gravity.START else Gravity.CENTER
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weights[i]))
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(if (header) 8 else 6)
        addView(row, lp)
    }

    // ---------- Screens ----------

    private fun showHome() {
        back = null
        screen {
            label("টুর্নামেন্ট মেট", 26f, bold = true)
            label("কিল আর প্লেসমেন্ট দিন, বাকি হিসাব অ্যাপ করবে", 13f, gray, top = 2)
            button("+ নতুন টুর্নামেন্ট", true, 16) { showCreate() }
            if (tournaments.isEmpty()) {
                label("এখনও কোনো টুর্নামেন্ট নেই। উপরের বাটনে ট্যাপ করে শুরু করুন।", 14f, gray, top = 24)
            }
            for (i in tournaments.indices) {
                val t = tournaments[i]
                button("${t.name}\n${t.teams.size} টিম • ${t.matches.size} ম্যাচ", false, 10) {
                    showTournament(i)
                }
            }
        }
    }

    private fun showCreate() {
        back = { showHome() }
        screen(bottomPad = 320) {
            button("← পেছনে", false, 0) { showHome() }
            label("নতুন টুর্নামেন্ট", 22f, bold = true, top = 12)
            val nameEt = input("টুর্নামেন্টের নাম", top = 12)
            label("টিমের নাম (প্রতি লাইনে একটা)", 13f, gray, top = 16)
            val teamsEt = input("টিম আলফা\nটিম ব্রাভো\nটিম চার্লি", multi = true, top = 6)
            label("কিলপ্রতি পয়েন্ট", 13f, gray, top = 16)
            val killEt = input("1", "1", top = 6)
            label("প্লেসমেন্ট পয়েন্ট (১ম স্থান থেকে, কমা দিয়ে)", 13f, gray, top = 16)
            val placeEt = input("12,9,8,7,6,5,4,3,2,1", "12,9,8,7,6,5,4,3,2,1", top = 6)
            label("তালিকার পরের স্থানগুলো ০ পয়েন্ট পাবে।", 11f, gray, top = 4)
            button("টুর্নামেন্ট তৈরি করুন", true, 20) {
                val name = nameEt.text.toString().trim()
                val teams = teamsEt.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
                val kp = killEt.text.toString().trim().toIntOrNull()
                val pp = placeEt.text.toString().split(",").map { it.trim().toIntOrNull() }
                if (name.isEmpty()) { toast("টুর্নামেন্টের নাম দিন"); return@button }
                if (teams.size < 2) { toast("কমপক্ষে ২টা টিম দিন"); return@button }
                if (teams.toSet().size != teams.size) { toast("দুইটা টিমের নাম একই হয়েছে"); return@button }
                if (kp == null || kp < 0) { toast("কিলের পয়েন্ট ঠিক করে লিখুন"); return@button }
                if (pp.isEmpty() || pp.any { it == null || it < 0 }) {
                    toast("প্লেসমেন্ট পয়েন্ট ঠিক করে লিখুন"); return@button
                }
                tournaments.add(Tournament(name, teams.toMutableList(), kp, pp.map { it!! }))
                save()
                showTournament(tournaments.size - 1)
            }
        }
    }

    private fun showTournament(idx: Int) {
        val t = tournaments[idx]
        back = { showHome() }
        screen {
            button("← সব টুর্নামেন্ট", false, 0) { showHome() }
            label(t.name, 24f, bold = true, top = 12)
            label("${t.teams.size} টিম • ${t.matches.size} ম্যাচ • কিলপ্রতি ${t.killPts} পয়েন্ট", 13f, gray, top = 4)
            button("+ নতুন ম্যাচের রেজাল্ট", true, 16) { showMatch(idx) }
            if (t.matches.isNotEmpty()) {
                button("ছবি বানিয়ে শেয়ার করুন", false, 8) { shareImage(t) }
            }
            label("পয়েন্ট টেবিল", 16f, bold = true, top = 20)
            tableRow(listOf("#", "টিম", "ম্যাচ", "কিল", "পয়েন্ট"), true)
            val rows = standings(t)
            for (i in rows.indices) {
                val r = rows[i]
                tableRow(listOf("${i + 1}", r.team, "${r.matches}", "${r.kills}", "${r.points}"), false, i + 1)
            }
            label("পয়েন্ট সমান হলে আগে বেশি জয়, তারপর বেশি কিল।", 11f, gray, top = 8)
            if (t.matches.isNotEmpty()) {
                button("শেষ ম্যাচ মুছুন", false, 24) {
                    confirm("শেষ ম্যাচের রেজাল্ট মুছে ফেলবেন?") {
                        t.matches.removeAt(t.matches.size - 1)
                        save()
                        showTournament(idx)
                    }
                }
            }
            button("টুর্নামেন্ট মুছুন", false, 8) {
                confirm("\"${t.name}\" পুরোটা মুছে ফেলবেন?") {
                    tournaments.removeAt(idx)
                    save()
                    showHome()
                }
            }
        }
    }

    private fun showMatch(idx: Int) {
        val t = tournaments[idx]
        back = { showTournament(idx) }
        screen(bottomPad = 320) {
            button("← পেছনে", false, 0) { showTournament(idx) }
            label("ম্যাচ ${t.matches.size + 1}", 22f, bold = true, top = 12)
            label("প্রতিটা টিমের কিল আর প্লেসমেন্ট (১ থেকে ${t.teams.size}) লিখুন", 13f, gray, top = 4)
            val kills = mutableListOf<EditText>()
            val places = mutableListOf<EditText>()
            for (name in t.teams) {
                val row = LinearLayout(this@MainActivity)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                val tv = TextView(this@MainActivity)
                tv.text = name
                tv.textSize = 15f
                tv.setTextColor(Color.WHITE)
                row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
                val k = styledEdit("কিল", "", InputType.TYPE_CLASS_NUMBER)
                val p = styledEdit("র‍্যাংক", "", InputType.TYPE_CLASS_NUMBER)
                val lk = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                lk.leftMargin = dp(8)
                row.addView(k, lk)
                val lpp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                lpp.leftMargin = dp(8)
                row.addView(p, lpp)
                kills.add(k)
                places.add(p)
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.topMargin = dp(10)
                addView(row, lp)
            }
            button("সেভ করুন", true, 20) {
                val result = mutableListOf<IntArray>()
                val used = HashSet<Int>()
                for (i in t.teams.indices) {
                    val p = places[i].text.toString().trim().toIntOrNull()
                    if (p == null || p < 1 || p > t.teams.size) {
                        toast("${t.teams[i]}: প্লেসমেন্ট ১ থেকে ${t.teams.size}-এর মধ্যে দিন")
                        return@button
                    }
                    if (!used.add(p)) {
                        toast("প্লেসমেন্ট $p দুইবার দেওয়া হয়েছে")
                        return@button
                    }
                    val ks = kills[i].text.toString().trim()
                    val k = if (ks.isEmpty()) 0 else ks.toIntOrNull()
                    if (k == null || k < 0) {
                        toast("${t.teams[i]}: কিল ঠিক করে লিখুন")
                        return@button
                    }
                    result.add(intArrayOf(k, p))
                }
                t.matches.add(result)
                save()
                showTournament(idx)
            }
        }
    }

    // ---------- Share image ----------

    private fun buildImage(t: Tournament): Bitmap {
        val rows = standings(t)
        val w = 1080
        val rowH = 96
        val top = 260
        val h = top + rows.size * rowH + 120
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.color = accent
        p.textSize = 64f
        p.typeface = Typeface.DEFAULT_BOLD
        val n = p.breakText(t.name, true, 984f, null)
        c.drawText(t.name.substring(0, n), 48f, 110f, p)

        p.color = gray
        p.textSize = 34f
        p.typeface = Typeface.DEFAULT
        c.drawText("পয়েন্ট টেবিল • ${t.matches.size} ম্যাচের পর", 48f, 170f, p)

        p.textSize = 30f
        p.textAlign = Paint.Align.LEFT
        c.drawText("#", 48f, 236f, p)
        c.drawText("টিম", 140f, 236f, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText("ম্যাচ", 720f, 236f, p)
        c.drawText("কিল", 860f, 236f, p)
        c.drawText("পয়েন্ট", 1032f, 236f, p)

        for (i in rows.indices) {
            val r = rows[i]
            val y = top + i * rowH
            p.color = card
            p.style = Paint.Style.FILL
            c.drawRoundRect(32f, y.toFloat(), (w - 32).toFloat(), (y + rowH - 10).toFloat(), 16f, 16f, p)
            val base = (y + 62).toFloat()

            p.textSize = 40f
            p.textAlign = Paint.Align.LEFT
            p.color = if (i < 3) accent else Color.WHITE
            p.typeface = Typeface.DEFAULT_BOLD
            c.drawText("${i + 1}", 56f, base, p)

            p.color = Color.WHITE
            p.typeface = Typeface.DEFAULT
            val cnt = p.breakText(r.team, true, 500f, null)
            c.drawText(r.team.substring(0, cnt), 140f, base, p)

            p.textAlign = Paint.Align.RIGHT
            c.drawText("${r.matches}", 720f, base, p)
            c.drawText("${r.kills}", 860f, base, p)
            p.typeface = Typeface.DEFAULT_BOLD
            c.drawText("${r.points}", 1032f, base, p)
        }

        p.typeface = Typeface.DEFAULT
        p.color = gray
        p.textSize = 28f
        p.textAlign = Paint.Align.CENTER
        c.drawText("টুর্নামেন্ট মেট", w / 2f, (h - 44).toFloat(), p)
        return bmp
    }

    private fun shareImage(t: Tournament) {
        try {
            val bmp = buildImage(t)
            val values = ContentValues()
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "result_${System.currentTimeMillis()}.png")
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/TournamentMate")
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                toast("ছবি সেভ করা যায়নি")
                return
            }
            contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val send = Intent(Intent.ACTION_SEND)
            send.type = "image/png"
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "রেজাল্ট শেয়ার করুন"))
        } catch (e: Exception) {
            toast("ছবি বানাতে সমস্যা হয়েছে")
        }
    }
}
