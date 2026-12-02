package com.example.fingermouse

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 48, 56, 48)
        }
        scrollView.addView(layout)

        val title = TextView(this).apply {
            text = "FingerMouse & Otomatik Kaydirma"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }

        val infoText = TextView(this).apply {
            text = "Sabit Kaydirma Modu:\n" +
                "• 1 parmak (isaret): Sabit miktar yukari kaydir\n" +
                "• 2 parmak (isaret + orta): Sabit miktar asagi kaydir\n\n" +
                "Tam Fare Modu:\n" +
                "• 1 parmak: Imlec hareketi | Pinch: Sol tik\n" +
                "• Basparmak + Orta: Geri | 2 parmak: Kaydir"
            textSize = 14f
            setPadding(0, 0, 0, 32)
        }

        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, 0, 0, 24)
        }
        val rbScroll = RadioButton(this).apply {
            id = 1001
            text = "Sabit Otomatik Kaydirma Modu (Onerilen)"
            textSize = 16f
        }
        val rbMouse = RadioButton(this).apply {
            id = 1002
            text = "Tam FingerMouse Modu (Imlec + Tiklama)"
            textSize = 16f
        }
        modeGroup.addView(rbScroll)
        modeGroup.addView(rbMouse)

        if (Prefs.getMode(this) == Prefs.MODE_MOUSE) {
            modeGroup.check(rbMouse.id)
        } else {
            modeGroup.check(rbScroll.id)
        }

        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val selected = if (checkedId == rbMouse.id) Prefs.MODE_MOUSE else Prefs.MODE_SCROLL
            Prefs.setMode(this, selected)
        }

        // Kaydirma miktari (200 - 1400 px)
        val currentDist = Prefs.getScrollDistance(this)
        val distLabel = TextView(this).apply {
            text = "Kaydirma Miktari: $currentDist px"
            textSize = 15f
            setPadding(0, 16, 0, 8)
        }
        val distSeek = SeekBar(this).apply {
            max = 1200
            progress = (currentDist - 200).coerceIn(0, 1200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val value = p + 200
                    distLabel.text = "Kaydirma Miktari: $value px"
                    Prefs.setScrollDistance(this@MainActivity, value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        // Bekleme suresi (300 - 2500 ms)
        val currentCd = Prefs.getCooldownMs(this)
        val cdLabel = TextView(this).apply {
            text = "Tetikleme Bekleme Suresi: $currentCd ms"
            textSize = 15f
            setPadding(0, 24, 0, 8)
        }
        val cdSeek = SeekBar(this).apply {
            max = 2200
            progress = (currentCd - 300).coerceIn(0, 2200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val value = p + 300
                    cdLabel.text = "Tetikleme Bekleme Suresi: $value ms"
                    Prefs.setCooldownMs(this@MainActivity, value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val btnCamera = Button(this).apply {
            text = "1. Kamera Izni Ver"
            setOnClickListener {
                ActivityCompat.requestPermissions(
                    this@MainActivity,
                    arrayOf(Manifest.permission.CAMERA),
                    100
                )
            }
        }

        val btnAccessibility = Button(this).apply {
            text = "2. Erisilebilirlik Ayarlarini Ac"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(title)
        layout.addView(infoText)
        layout.addView(modeGroup)
        layout.addView(distLabel)
        layout.addView(distSeek)
        layout.addView(cdLabel)
        layout.addView(cdSeek)
        layout.addView(btnCamera)
        layout.addView(btnAccessibility)
        setContentView(scrollView)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }
    }
}
