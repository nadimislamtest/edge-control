package com.shimul.edgeglass

import android.Manifest
import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("edgeglass", MODE_PRIVATE) }
    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(::backup) }
    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::restore) }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var enabled by remember { mutableStateOf(prefs.getBoolean("active", false)) }
            var theme by remember { mutableStateOf(prefs.getString("theme", "Liquid Glass") ?: "Liquid Glass") }
            var edge by remember { mutableFloatStateOf(prefs.getInt("edge", 22).toFloat()) }
            var opacity by remember { mutableFloatStateOf(prefs.getInt("alpha", 84).toFloat()) }
            var length by remember { mutableFloatStateOf(prefs.getInt("length", 32).toFloat()) }
            var position by remember { mutableFloatStateOf(prefs.getInt("position", 50).toFloat()) }
            var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
            var leftBrightness by remember { mutableStateOf(prefs.getBoolean("leftBrightness", true)) }
            var rightVolume by remember { mutableStateOf(prefs.getBoolean("rightVolume", true)) }
            var dynamicIsland by remember { mutableStateOf(prefs.getBoolean("dynamicIsland", true)) }
            var musicHud by remember { mutableStateOf(prefs.getBoolean("musicHud", true)) }
            var quickPanel by remember { mutableStateOf(prefs.getBoolean("quickPanel", true)) }
            var flashlight by remember { mutableStateOf(prefs.getBoolean("flashlight", true)) }
            var quickInternet by remember { mutableStateOf(prefs.getBoolean("quick_internet", true)) }
            var quickBluetooth by remember { mutableStateOf(prefs.getBoolean("quick_bluetooth", true)) }
            var quickRotation by remember { mutableStateOf(prefs.getBoolean("quick_rotation", true)) }
            var quickTorch by remember { mutableStateOf(prefs.getBoolean("quick_flashlight", true)) }
            var quickOpenPanel by remember { mutableStateOf(prefs.getBoolean("quick_quickpanel", false)) }
            var quickSettings by remember { mutableStateOf(prefs.getBoolean("quick_settings", false)) }
            var quickMedia by remember { mutableStateOf(prefs.getBoolean("quick_media", false)) }
            var quickShare by remember { mutableStateOf(prefs.getBoolean("quick_share", true)) }
            var quickScreenshot by remember { mutableStateOf(prefs.getBoolean("quick_screenshot", false)) }
            var quickAirplane by remember { mutableStateOf(prefs.getBoolean("quick_airplane", false)) }
            var quickLocation by remember { mutableStateOf(prefs.getBoolean("quick_location", false)) }
            var quickSound by remember { mutableStateOf(prefs.getBoolean("quick_sound", false)) }
            var quickBattery by remember { mutableStateOf(prefs.getBoolean("quick_battery", false)) }
            var quickHotspot by remember { mutableStateOf(prefs.getBoolean("quick_hotspot", false)) }
            var quickNfc by remember { mutableStateOf(prefs.getBoolean("quick_nfc", false)) }
            var leftSingle by remember { mutableStateOf(prefs.getString("leftSingleAction", "notifications") ?: "notifications") }
            var leftDouble by remember { mutableStateOf(prefs.getString("leftDoubleAction", "quick_settings") ?: "quick_settings") }
            var rightSingle by remember { mutableStateOf(prefs.getString("rightSingleAction", "notifications") ?: "notifications") }
            var rightDouble by remember { mutableStateOf(prefs.getString("rightDoubleAction", "quick_settings") ?: "quick_settings") }
            val dark = darkColorScheme(primary=Color(0xFFB7A7FF), secondary=Color(0xFF78E7E8), background=Color(0xFF080B14), surface=Color(0xFF171F31))
            MaterialTheme(colorScheme=dark) {
                LazyColumn(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF101A30),Color(0xFF080B14),Color(0xFF211932)))).padding(horizontal=18.dp),
                    verticalArrangement=Arrangement.spacedBy(13.dp)
                ) {
                    item {
                        Spacer(Modifier.height(28.dp))
                        Text("EDGEGLASS  /  STUDIO", color=Color(0xFFB7A7FF), fontSize=11.sp, letterSpacing=3.sp, fontWeight=FontWeight.Bold)
                        Text("Your screen.\nYour flow.", color=Color.White, fontSize=34.sp, lineHeight=38.sp, fontWeight=FontWeight.SemiBold)
                        Text("Liquid Glass controls for Android", color=Color(0xFFADB8CD), fontSize=14.sp)
                        Spacer(Modifier.height(8.dp))
                    }
                    item {
                        Panel("EdgeGlass service", if(enabled) "Your edge controls are running" else "Enable to use the floating controls") {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("Enable edge controls",color=Color.White,fontWeight=FontWeight.Medium); Text("Runs only when you turn it on",color=Color.LightGray,fontSize=11.sp) }
                                Switch(enabled,{ value ->
                                    if(value && !Settings.canDrawOverlays(this@MainActivity)) {
                                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                    } else if(value) {
                                        ContextCompatStart.start(this@MainActivity)
                                    } else stopService(Intent(this@MainActivity,EdgeService::class.java))
                                    enabled=value; prefs.edit().putBoolean("active",value).apply()
                                })
                            }
                        }
                    }
                    item { Section("GESTURES & CONTROLS") }
                    item { Panel("Edge gestures","Choose what each side controls") {
                        SettingSwitch("Left edge • Brightness",leftBrightness) { leftBrightness=it; save("leftBrightness",it) }
                        SettingSwitch("Right edge • Volume",rightVolume) { rightVolume=it; save("rightVolume",it) }
                        SettingSwitch("Haptic feedback",haptics) { haptics=it; save("haptics",it) }
                        
                        SettingSwitch("Flashlight shortcut",flashlight) { flashlight=it; save("flashlight",it) }
                    } }
                    item { Panel("Left edge icon shortcuts","Choose your own shortcuts. Brightness and shortcuts appear as two separate edge panels.") {
                        SettingSwitch("Internet",quickInternet) { quickInternet=it; save("quick_internet",it) }
                        SettingSwitch("Bluetooth",quickBluetooth) { quickBluetooth=it; save("quick_bluetooth",it) }
                        SettingSwitch("Auto-rotate",quickRotation) { quickRotation=it; save("quick_rotation",it) }
                        SettingSwitch("Flashlight",quickTorch) { quickTorch=it; save("quick_flashlight",it) }
                        SettingSwitch("Open Quick Settings",quickOpenPanel) { quickOpenPanel=it; save("quick_quickpanel",it) }
                        SettingSwitch("System Settings",quickSettings) { quickSettings=it; save("quick_settings",it) }
                        SettingSwitch("Media play / pause",quickMedia) { quickMedia=it; save("quick_media",it) }
                        SettingSwitch("Quick Share",quickShare) { quickShare=it; save("quick_share",it) }
                        SettingSwitch("Screenshot",quickScreenshot) { quickScreenshot=it; save("quick_screenshot",it) }
                        SettingSwitch("Airplane mode settings",quickAirplane) { quickAirplane=it; save("quick_airplane",it) }
                        SettingSwitch("Location settings",quickLocation) { quickLocation=it; save("quick_location",it) }
                        SettingSwitch("Sound settings",quickSound) { quickSound=it; save("quick_sound",it) }
                        SettingSwitch("Battery saver settings",quickBattery) { quickBattery=it; save("quick_battery",it) }
                        SettingSwitch("Hotspot",quickHotspot) { quickHotspot=it; save("quick_hotspot",it) }
                        SettingSwitch("NFC settings",quickNfc) { quickNfc=it; save("quick_nfc",it) }
                    } }
                    item { Panel("Tap actions","Customize one tap and double tap independently for each edge") {
                        Text("LEFT EDGE",color=Color(0xFF78E7E8),fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
                        ActionSelector("One tap",leftSingle) { leftSingle=it; save("leftSingleAction",it) }
                        ActionSelector("Double tap",leftDouble) { leftDouble=it; save("leftDoubleAction",it) }
                        Divider(color=Color(0x335E6C88))
                        Text("RIGHT EDGE",color=Color(0xFF78E7E8),fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
                        ActionSelector("One tap",rightSingle) { rightSingle=it; save("rightSingleAction",it) }
                        ActionSelector("Double tap",rightDouble) { rightDouble=it; save("rightDoubleAction",it) }
                    } }
                    item { Section("SMART HUD") }
                    item { Panel("Floating island & media","Compact top HUD for control feedback") {
                        SettingSwitch("Dynamic Island style HUD",dynamicIsland) { dynamicIsland=it; save("dynamicIsland",it) }
                        SettingSwitch("Music notification HUD",musicHud) { musicHud=it; save("musicHud",it) }
                        OutlinedButton(onClick={startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))},modifier=Modifier.fillMaxWidth()) { Text("Enable music notification access") }
                    } }
                    item { Section("APPEARANCE") }
                    item { Panel("Glass theme","Choose your preferred interface") {
                        listOf("Liquid Glass","One UI","AMOLED","Minimal","Neon").forEach { name ->
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                RadioButton(theme==name,{theme=name;save("theme",name)})
                                Text(name,color=Color.White)
                            }
                        }
                        Text("Edge thickness  •  ${edge.toInt()} dp",color=Color.White)
                        Slider(edge,{edge=it;save("edge",it.toInt())},valueRange=8f..48f)
                        Text("Edge length  •  ${length.toInt()}% of screen",color=Color.White)
                        Slider(length,{length=it;save("length",it.toInt())},valueRange=10f..100f,steps=8)
                        Text("Vertical position  •  ${position.toInt()}% from top",color=Color.White)
                        Slider(position,{position=it;save("position",it.toInt())},valueRange=0f..100f,steps=19)
                        Text("Both left and right edges stay aligned at the same height.",color=Color(0xFFB8C4D8),fontSize=11.sp)
                        Text("Transparency  •  ${(100-opacity).toInt()}% transparent",color=Color.White)
                        Slider(opacity,{opacity=it;save("alpha",it.toInt())},valueRange=0f..100f,steps=9)
                        Text("0% opacity = fully transparent but still touch-sensitive",color=Color(0xFFB8C4D8),fontSize=11.sp)
                        OutlinedButton(onClick={ if(enabled) { stopService(Intent(this@MainActivity,EdgeService::class.java)); ContextCompatStart.start(this@MainActivity) } },modifier=Modifier.fillMaxWidth(),enabled=enabled) { Text("Apply edge size, position & transparency") }
                    } }
                    item { Section("PERMISSIONS") }
                    item { Panel("Required access","Android asks you to approve these permissions") {
                        PermissionButton("Display over other apps") { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) }
                        PermissionButton("Adjust system brightness") { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:$packageName"))) }
                        PermissionButton("Camera / flashlight") { cameraPermission.launch(Manifest.permission.CAMERA) }
                        PermissionButton("Music HUD notification access") { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
                        PermissionButton("Enable one-tap / double-tap gestures") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        PermissionButton("Battery optimization settings") { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    } }
                    item { Section("BACKUP & RESTORE") }
                    item { Panel("Keep your setup safe","Export or restore all EdgeGlass preferences") {
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Button(onClick={exporter.launch("EdgeGlass-full-backup.json")},modifier=Modifier.weight(1f)) { Icon(Icons.Default.Backup,null); Spacer(Modifier.width(6.dp)); Text("Backup") }
                            OutlinedButton(onClick={importer.launch(arrayOf("application/json"))},modifier=Modifier.weight(1f)) { Icon(Icons.Default.Restore,null); Spacer(Modifier.width(6.dp)); Text("Restore") }
                        }
                    } }
                    item {
                        Text("Each edge has independent one-tap and double-tap actions.",color=Color(0xFFB7A7FF),fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
                        Text("Designed for Android 17 • Compatible from Android 8.0+",color=Color(0xFF8D9AB2),fontSize=11.sp,modifier=Modifier.padding(vertical=16.dp))
                    }
                }
            }
        }
    }
    private fun save(key:String,value:Any) { prefs.edit().apply { when(value) { is Boolean -> putBoolean(key,value); is Int -> putInt(key,value); is String -> putString(key,value) } }.apply() }
    private fun backup(uri:Uri) {
        val all=JSONObject()
        prefs.all.forEach { (k,v) -> when(v) { is Boolean -> all.put(k,v); is Int -> all.put(k,v); is Long -> all.put(k,v); is Float -> all.put(k,v.toDouble()); is String -> all.put(k,v) } }
        contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(JSONObject().put("app","EdgeGlass").put("version",2).put("settings",all).toString(2)) }
    }
    private fun restore(uri:Uri) { runCatching {
        val root=JSONObject(contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()} ?: return)
        val j=root.optJSONObject("settings") ?: root
        val e=prefs.edit()
        j.keys().forEach { k -> when(val v=j.get(k)) { is Boolean -> e.putBoolean(k,v); is Int -> e.putInt(k,v); is Long -> e.putLong(k,v); is Double -> e.putFloat(k,v.toFloat()); is String -> e.putString(k,v) } }
        e.apply(); recreate()
    } }
}

private object ContextCompatStart {
    fun start(activity:ComponentActivity) {
        val intent=Intent(activity,EdgeService::class.java)
        if(Build.VERSION.SDK_INT>=26) activity.startForegroundService(intent) else activity.startService(intent)
    }
}

@Composable private fun ActionSelector(label:String,value:String,onChange:(String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        "notifications" to "Notification Panel",
        "quick_settings" to "Quick Settings",
        "control_center" to "EdgeGlass Control Center",
        "none" to "None • Do nothing"
    )
    val selected = options.firstOrNull { it.first==value }?.second ?: "Notification Panel"
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(label,color=Color(0xFFB8C4D8),fontSize=12.sp)
        Box {
            OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()) {
                Text(selected,modifier=Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown,null)
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                options.forEach { (key,title) ->
                    DropdownMenuItem(text={Text(title)},onClick={ expanded=false; onChange(key) })
                }
            }
        }
    }
}

@Composable private fun Panel(title:String,subtitle:String,content:@Composable ColumnScope.()->Unit) {
    Surface(color=Color(0xD91B263B),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text(title,color=Color.White,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Text(subtitle,color=Color(0xFFB8C4D8),fontSize=12.sp)
            content()
        }
    }
}
@Composable private fun Section(label:String) { Text(label,color=Color(0xFF9EAAC1),fontSize=10.sp,letterSpacing=2.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=4.dp,top=6.dp)) }
@Composable private fun SettingSwitch(label:String,checked:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { Text(label,color=Color.White,modifier=Modifier.weight(1f),fontSize=14.sp); Switch(checked,onChange) }
}
@Composable private fun PermissionButton(label:String,onClick:()->Unit) {
    OutlinedButton(onClick=onClick,modifier=Modifier.fillMaxWidth()) { Text(label) }
}
