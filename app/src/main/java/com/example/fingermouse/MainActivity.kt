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
import android.widget.Switch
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
            text = "FingerMouse & S Pen Kontrolu"
            textSize = 22f
            setPadding(0, 0, 0, 16)
        }

        val toggleSwitch = Switch(this).apply {
            text = "Kontrol Sistemi Aktif (Ac / Kapa)"
            textSize = 16f
            isChecked = Prefs.isEnabled(this@MainActivity)
            setPadding(0, 12, 0, 24)
            setOnCheckedChangeListener { _, isChecked ->
                Prefs.setEnabled(this@MainActivity, isChecked)
            }
        }

        val infoText = TextView(this).apply {
            text = "• Ekranda Kalem Alani (0 Pil): Sag kenardaki kutuya kalemle yukari/asagi cizgi ciz -> sabit kaydirir.\n" +
                "• Havada Kalem/El Sallama: Elinde kalem varken elini havada yukari/asagi salla -> sabit kaydirir.\n" +
                "• 1/2 Parmak Kaydirma: 1 parmak yukari, 2 parmak asagi kaydirir.\n" +
                "• Ekrandaki 'ACIK/KAPALI' butonuna basarak istedigin an durdurabilirsin."
            textSize = 13.5f
            setPadding(0, 0, 0, 24)
        }

        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, 0, 0, 20)
        }
        val rbPenPad = RadioButton(this).apply {
            id = 1000
            text = "Ekranda Kalem Cizim Alani (Kamerasiz, 0 Pil)"
            textSize = 15.5f
        }
        val rbAirSwipe = RadioButton(this).apply {
            id = 1003
            text = "Havada Kalem/El Sallama (Kamera ile Yukari/Asagi)"
            textSize = 15.5f
        }
        val rbScroll = RadioButton(this).apply {
            id = 1001
            text = "1/2 Parmak Sabit Kaydirma Modu (Kamera)"
            textSize = 15.5f
        }
        val rbMouse = RadioButton(this).apply {
            id = 1002
            text = "Tam FingerMouse Modu (Imlec + Tiklama)"
            textSize = 15.5f
        }
        modeGroup.addView(rbPenPad)
        modeGroup.addView(rbAirSwipe)
        modeGroup.addView(rbScroll)
        modeGroup.addView(rbMouse)

        when (Prefs.getMode(this)) {
            Prefs.MODE_AIR_SWIPE -> modeGroup.check(rbAirSwipe.id)
            Prefs.MODE_SCROLL -> modeGroup.check(rbScroll.id)
            Prefs.MODE_MOUSE -> modeGroup.check(rbMouse.id)
            else -> modeGroup.check(rbPenPad.id)
        }

        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val selected = when (checkedId) {
                rbAirSwipe.id -> Prefs.MODE_AIR_SWIPE
                rbScroll.id -> Prefs.MODE_SCROLL
                rbMouse.id -> Prefs.MODE_MOUSE
                else -> Prefs.MODE_PEN_PAD
            }
            Prefs.setMode(this, selected)
        }

        val currentDist = Prefs.getScrollDistance(this)
        val distLabel = TextView(this).apply {
            text = "Kaydirma Miktari: $currentDist px"
            textSize = 15f
            setPadding(0, 12, 0, 8)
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

        val currentCd = Prefs.getCooldownMs(this)
        val cdLabel = TextView(this).apply {
            text = "Tetikleme Bekleme Suresi: $currentCd ms"
            textSize = 15f
            setPadding(0, 20, 0, 8)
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
        layout.addView(toggleSwitch)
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
