package com.weartak.plugin.iridiumgo

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padding, padding, padding, padding)
        }
        val message = TextView(this).apply {
            setText(R.string.status)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        val wifiStatus = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
        }
        val checkWifi = Button(this).apply {
            setText(R.string.check_wifi)
            setOnClickListener {
                val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                wifiStatus.text = when (val result = WifiGateway.inspect(manager)) {
                    WifiGateway.Result.NoWifi -> getString(R.string.wifi_none)
                    WifiGateway.Result.MultipleWifi -> getString(R.string.wifi_multiple)
                    WifiGateway.Result.NoGateway -> getString(R.string.wifi_no_gateway)
                    is WifiGateway.Result.Available -> getString(R.string.wifi_gateway, result.address)
                }
            }
        }
        column.addView(message)
        column.addView(checkWifi)
        column.addView(wifiStatus)
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
