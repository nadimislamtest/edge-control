package com.shimul.edgeglass

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import org.json.JSONObject

class MainActivity : ComponentActivity() {
 private val prefs by lazy { getSharedPreferences("edgeglass", MODE_PRIVATE) }
 private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> u?.let { backup(it) } }
 private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { restore(it) } }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  setContent {
   var active by remember { mutableStateOf(prefs.getBoolean("active", false)) }
   var theme by remember { mutableStateOf(prefs.getString("theme", "Liquid Glass") ?: "Liquid Glass") }
   var edge by remember { mutableFloatStateOf(prefs.getInt("edge", 24).toFloat()) }
   var alpha by remember { mutableFloatStateOf(prefs.getInt("alpha", 82).toFloat()) }
   MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFB5A7FF), secondary=Color(0xFF74E4E9), surface=Color(0xFF1B2235))) {
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151C31),Color(0xFF070A12),Color(0xFF211A36)))).padding(20.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
     item {
      Spacer(Modifier.height(20.dp))
      Text("EDGEGLASS", color=Color(0xFFB5A7FF), fontSize=12.sp, letterSpacing=4.sp)
      Text("Your screen. Your flow.", color=Color.White, fontSize=28.sp)
      Text("Premium edge experience", color=Color.LightGray)
     }
     item { CardBlock("Edge controls", if(active) "Controls are active" else "Turn on your floating controls") {
      Row(verticalAlignment=Alignment.CenterVertically) { Text("Enable EdgeGlass", Modifier.weight(1f), color=Color.White); Switch(active,{ value ->
       if(value && !Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
       else if(value) startForegroundService(Intent(this@MainActivity,EdgeService::class.java)) else stopService(Intent(this@MainActivity,EdgeService::class.java))
       active=value; prefs.edit().putBoolean("active",value).apply()
      }) }
      Text("Brightness • Volume • Floating glass HUD", color=Color(0xFFB8C1D5), fontSize=12.sp)
     } }
     item { Text("PERSONALIZATION",color=Color(0xFF9BA8C2),fontSize=11.sp,letterSpacing=2.sp) }
     item { CardBlock("Visual style","Choose your glass finish") {
      listOf("Liquid Glass","One UI","AMOLED","Minimal","Neon").forEach { name ->
       Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(theme==name,{theme=name;prefs.edit().putString("theme",name).apply()}); Text(name,color=Color.White) }
      }
     } }
     item { CardBlock("Edge thickness","${edge.toInt()} dp") { Slider(edge,{edge=it;prefs.edit().putInt("edge",it.toInt()).apply()},valueRange=8f..48f) } }
     item { CardBlock("Glass opacity","${alpha.toInt()}%") { Slider(alpha,{alpha=it;prefs.edit().putInt("alpha",it.toInt()).apply()},valueRange=20f..100f) } }
     item { CardBlock("Permissions","Allow EdgeGlass to appear over other apps") { Button(onClick={startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))},modifier=Modifier.fillMaxWidth()){Text("Grant overlay permission")} } }
     item { CardBlock("Backup & restore","Export or recover your EdgeGlass setup") {
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
       Button(onClick={exporter.launch("EdgeGlass-backup.json")},modifier=Modifier.weight(1f)){Text("Backup")}
       OutlinedButton(onClick={importer.launch(arrayOf("application/json"))},modifier=Modifier.weight(1f)){Text("Restore")}
      }
     } }
     item { Text("EdgeGlass • Modern Android edge tools",color=Color(0xFF8792A9),fontSize=11.sp,modifier=Modifier.padding(10.dp)) }
    }
   }
  }
 }
 private fun backup(uri:Uri) {
  val j=JSONObject().put("active",prefs.getBoolean("active",false)).put("theme",prefs.getString("theme","Liquid Glass")).put("edge",prefs.getInt("edge",24)).put("alpha",prefs.getInt("alpha",82))
  contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(j.toString(2))}
 }
 private fun restore(uri:Uri) { runCatching {
  val j=JSONObject(contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()} ?: return)
  prefs.edit().putBoolean("active",j.optBoolean("active")).putString("theme",j.optString("theme","Liquid Glass")).putInt("edge",j.optInt("edge",24)).putInt("alpha",j.optInt("alpha",82)).apply()
  recreate()
 } }
}
@Composable private fun CardBlock(title:String, subtitle:String, content:@Composable ColumnScope.()->Unit) {
 Surface(color=Color(0xBB1C263B),shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth()) {
  Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
   Text(title,color=Color.White,fontSize=17.sp); Text(subtitle,color=Color(0xFFB7C0D2),fontSize=12.sp); content()
  }
 }
}
