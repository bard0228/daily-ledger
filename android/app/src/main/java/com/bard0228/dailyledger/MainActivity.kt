package com.bard0228.dailyledger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    private lateinit var etWebAppUrl: EditText
    private lateinit var etApiToken: EditText
    private lateinit var swPersistentNotif: MaterialSwitch

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            swPersistentNotif.isChecked = false
            Toast.makeText(this, "未授權通知權限，無法顯示常駐通知入口", Toast.LENGTH_SHORT).show()
        } else {
            saveAndSync()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        val mainScroll = findViewById<ScrollView>(R.id.mainScroll)
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (20 * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(mainScroll) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(padH, sysBars.top + padV, padH, maxOf(sysBars.bottom, ime.bottom) + padV)
            insets
        }

        etWebAppUrl = findViewById(R.id.etWebAppUrl)
        etApiToken = findViewById(R.id.etApiToken)
        swPersistentNotif = findViewById(R.id.swPersistentNotif)

        etWebAppUrl.setText(LedgerPrefs.getWebAppUrl(this))
        etApiToken.setText(LedgerPrefs.getApiToken(this))
        swPersistentNotif.isChecked = LedgerPrefs.isPersistentNotificationEnabled(this)

        val btnSave = findViewById<MaterialButton>(R.id.btnSave)
        val btnOpenQuickEntry = findViewById<MaterialButton>(R.id.btnOpenQuickEntry)
        val btnOpenWeb = findViewById<MaterialButton>(R.id.btnOpenWeb)

        DropletPressHelper.attach(btnSave)
        DropletPressHelper.attach(btnOpenQuickEntry)
        DropletPressHelper.attach(btnOpenWeb)

        btnSave.setOnClickListener {
            if (swPersistentNotif.isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@setOnClickListener
                }
            }
            saveAndSync()
        }

        btnOpenQuickEntry.setOnClickListener {
            startActivity(Intent(this, QuickEntryActivity::class.java))
        }

        btnOpenWeb.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://bard0228.github.io/daily-ledger/"))
            startActivity(intent)
        }
    }

    private fun saveAndSync() {
        val url = etWebAppUrl.text.toString().trim()
        val token = etApiToken.text.toString().trim()
        if (url.isNotEmpty() && !url.startsWith("https://")) {
            Toast.makeText(this, "Web App 網址需以 https:// 開頭", Toast.LENGTH_SHORT).show()
            return
        }
        LedgerPrefs.saveConfig(this, url, token, swPersistentNotif.isChecked)
        PersistentNotificationHelper.sync(this)
        Toast.makeText(this, "設定已儲存", Toast.LENGTH_SHORT).show()
    }
}
