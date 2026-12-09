package com.shimul.edgecontrol

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val modes = listOf(
    "Volume & Brightness", "Notifications & Quick Settings", "Quick System Shortcuts",
    "Media Controls", "Power & System", "None"
)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("edge_control", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var active by remember { mutableStateOf(prefs.getBoolean("active", false)) }
            var left by remember { mutableStateOf(prefs.getString("left_mode", "Quick System Shortcuts") ?: "Quick System Shortcuts") }
            var right by remember { mutableStateOf(prefs.getString("right_mode", "Volume & Brightness") ?: "Volume & Brightness") }
            var hold by remember { mutableFloatStateOf(prefs.getInt("hold_ms", 420).toFloat()) }
            var zone by remember { mutableFloatStateOf(prefs.getInt("zone_dp", 16).toFloat()) }
            var height by remember { mutableFloatStateOf(prefs.getInt("height", 52).toFloat()) }
            var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
            var theme by remember { mutableStateOf(prefs.getString("theme", "Classic iOS Glass") ?: "Classic iOS Glass") }
            MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFF9A8CFF), secondary=Color(0xFF61E7E0), background=Color(0xFF080D19), surface=Color(0xFF182238))) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF172440),Color(0xFF080D19),Color(0xFF17152C)))).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Default.Radar, null, tint=Color(0xFF9A8CFF), modifier=Modifier.size(34.dp))
                        Spacer(Modifier.width(12.dp))
                        Column { Text("EDGE CONTROL", color=Color(0xFFB9AEFF), fontSize=11.sp, letterSpacing=3.sp, fontWeight=FontWeight.Bold); Text("Your edges. Reimagined.", color=Color.White, fontSize=26.sp, fontWeight=FontWeight.Bold) }
                    }
                    CardBlock("EDGE ENGINE", "Invisible triggers. No permanent handles.") {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(if(active) "Edge engine is active" else "Edge engine is disabled", color=Color.White); Text("Runs only after you enable it", color=Color.LightGray, fontSize=12.sp) }
                            Switch(active, { v ->
                                if (v && !Settings.canDrawOverlays(this@MainActivity)) {
                                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                } else if (v) startService(Intent(this@MainActivity, EdgeService::class.java))
                                else stopService(Intent(this@MainActivity, EdgeService::class.java))
                                active=v; prefs.edit().putBoolean("active",v).apply()
                            })
                        }
                    }
                    CardBlock("LEFT EDGE", "Independent actions for the left side") {
                        ModePicker("Left wheel mode", left) { left=it; prefs.edit().putString("left_mode",it).apply(); restartIfActive(active) }
                        Text("Left side opens its own radial wheel.", color=Color(0xFFB8C5DC), fontSize=12.sp)
                    }
                    CardBlock("RIGHT EDGE", "Independent actions for the right side") {
                        ModePicker("Right wheel mode", right) { right=it; prefs.edit().putString("right_mode",it).apply(); restartIfActive(active) }
                        Text("Default: volume and brightness controls.", color=Color(0xFFB8C5DC), fontSize=12.sp)
                    }
                    CardBlock("TRIGGER ZONES", "Tune the invisible touch areas") {
                        Text("Hold delay  •  ${hold.toInt()} ms", color=Color.White)
                        Slider(hold,{ hold=it; prefs.edit().putInt("hold_ms",it.toInt()).apply() }, valueRange=300f..700f)
                        Text("Trigger width  •  ${zone.toInt()} dp", color=Color.White)
                        Slider(zone,{ zone=it; prefs.edit().putInt("zone_dp",it.toInt()).apply() }, valueRange=8f..36f)
                        Text("Trigger height  •  ${height.toInt()}% screen", color=Color.White)
                        Slider(height,{ height=it; prefs.edit().putInt("height",it.toInt()).apply() }, valueRange=20f..100f)
                    }
                    CardBlock("FEEL & APPEARANCE", "Glass finish and touch feedback") {
                        listOf("Classic iOS Glass","Dark Obsidian","Aurora Neon","Cyber Night").forEach { name ->
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                RadioButton(theme==name,{ theme=name; prefs.edit().putString("theme",name).apply(); restartIfActive(active) })
                                Text(name,color=Color.White)
                            }
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Micro haptic feedback", color=Color.White, modifier=Modifier.weight(1f))
                            Switch(haptics,{ haptics=it; prefs.edit().putBoolean("haptics",it).apply() })
                        }
                    }
                    CardBlock("ANDROID ACCESS", "Some system panels require Android accessibility permission.") {
                        OutlinedButton(onClick={startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}, modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.AccessibilityNew,null); Spacer(Modifier.width(8.dp)); Text("Enable accessibility service") }
                        OutlinedButton(onClick={startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:$packageName")))}, modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Brightness6,null); Spacer(Modifier.width(8.dp)); Text("Allow brightness adjustment") }
                    }
                    CardBlock("ABOUT", "Edge Control • Fresh Android build") {
                        Text("Designed for Android 8.0 and newer. Android system restrictions may limit power, lock-screen, screenshot and some quick-toggle actions.", color=Color(0xFFB8C5DC), fontSize=12.sp)
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }
        }
    }
    private fun restartIfActive(active:Boolean) {
        if(active) { stopService(Intent(this,EdgeService::class.java)); startService(Intent(this,EdgeService::class.java)) }
    }
}

@Composable private fun ModePicker(label:String, value:String, onPick:(String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(label,color=Color(0xFFB8C5DC),fontSize=12.sp)
        Box {
            OutlinedButton(onClick={expanded=true}, modifier=Modifier.fillMaxWidth()) {
                Text(value,modifier=Modifier.weight(1f)); Icon(Icons.Default.ExpandMore,null)
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                modes.forEach { mode -> DropdownMenuItem(text={Text(mode)},onClick={expanded=false;onPick(mode)}) }
            }
        }
    }
}

@Composable private fun CardBlock(title:String, subtitle:String, content:@Composable ColumnScope.()->Unit) {
    Surface(color=Color(0xD91A263D), shape=RoundedCornerShape(24.dp), modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(title,color=Color(0xFF78E8E1),fontSize=10.sp,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
            Text(subtitle,color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            content()
        }
    }
}
