package app.netwidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.net.URL

class LoginActivity : Activity() {

    private var schoolId = -1
    private lateinit var store: Store
    private lateinit var etUrl: EditText
    private lateinit var etUser: EditText
    private lateinit var etPass: EditText
    private lateinit var btnSchool: Button
    private lateinit var btnLogin: Button
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        store = Store(this)

        etUrl = findViewById(R.id.et_url)
        etUser = findViewById(R.id.et_user)
        etPass = findViewById(R.id.et_pass)
        btnSchool = findViewById(R.id.btn_school)
        btnLogin = findViewById(R.id.btn_login)
        tvStatus = findViewById(R.id.tv_status)

        store.credentials?.let {
            etUrl.setText(it.url)
            etUser.setText(it.user)
            schoolId = it.schoolId
            btnSchool.text = store.schoolName.ifEmpty { "Школа выбрана" }
            tvStatus.text = "Ты уже вошёл. Можно добавить виджет на экран."
        }

        btnSchool.setOnClickListener { chooseSchool() }
        btnLogin.setOnClickListener { doLogin() }
        findViewById<Button>(R.id.btn_pin).setOnClickListener { pinWidget() }
        findViewById<Button>(R.id.btn_logout).setOnClickListener {
            store.wipe()
            SyncWorker.cancelPeriodic(this)
            NetSchoolWidget.refreshAll(this)
            schoolId = -1
            etUser.setText("")
            etPass.setText("")
            btnSchool.text = "Выбрать школу"
            tvStatus.text = "Данные стёрты."
        }
    }

    private fun normalizedUrl(): String? {
        var s = etUrl.text.toString().trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return try {
            val u = URL(s)
            u.protocol + "://" + u.authority
        } catch (e: Exception) {
            null
        }
    }

    private fun chooseSchool() {
        val url = normalizedUrl()
        if (url == null) {
            tvStatus.text = "Сначала введи адрес сайта дневника."
            return
        }
        tvStatus.text = "Загружаю список школ…"
        Thread {
            try {
                val schools = NetSchoolClient.fetchSchools(url)
                runOnUiThread {
                    tvStatus.text = ""
                    showSchools(schools)
                }
            } catch (e: Exception) {
                runOnUiThread { tvStatus.text = describeError(e) }
            }
        }.start()
    }

    private fun showSchools(all: List<School>) {
        val filter = EditText(this).apply {
            hint = "Начни вводить название школы"
            setSingleLine()
        }
        val listView = ListView(this)
        var shown: List<School> = all
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList(shown.map { it.title }))
        listView.adapter = adapter

        val height = (320 * resources.displayMetrics.density).toInt()
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(filter)
            addView(listView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Выбери школу")
            .setView(box)
            .setNegativeButton("Отмена", null)
            .create()

        filter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                shown = if (q.isEmpty()) all else all.filter { it.title.lowercase().contains(q) }
                adapter.clear()
                adapter.addAll(shown.map { it.title })
            }
        })
        listView.setOnItemClickListener { _, _, pos, _ ->
            val s = shown[pos]
            schoolId = s.id
            store.schoolName = s.title
            btnSchool.text = s.title
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun doLogin() {
        val url = normalizedUrl()
        val user = etUser.text.toString().trim()
        val pass = etPass.text.toString()
        when {
            url == null -> tvStatus.text = "Введи адрес сайта дневника."
            schoolId < 0 -> tvStatus.text = "Выбери школу."
            user.isEmpty() || pass.isEmpty() -> tvStatus.text = "Введи логин и пароль."
            else -> {
                btnLogin.isEnabled = false
                tvStatus.text = "Входим…"
                Thread {
                    var message: String
                    try {
                        NetSchoolClient(url).login(user, pass, schoolId)
                        store.credentials = Credentials(url, schoolId, user, pass)
                        message = Syncer.sync(applicationContext) ?: "Готово! Нажми «Добавить виджет на экран»."
                        SyncWorker.schedulePeriodic(applicationContext)
                        NetSchoolWidget.refreshAll(applicationContext)
                    } catch (e: Exception) {
                        message = describeError(e)
                    }
                    runOnUiThread {
                        tvStatus.text = message
                        btnLogin.isEnabled = true
                    }
                }.start()
            }
        }
    }

    private fun pinWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, NetSchoolWidget::class.java), null, null)
        } else {
            tvStatus.text = "Зажми пустое место на рабочем столе → Виджеты → Школьный виджет."
        }
    }
}
