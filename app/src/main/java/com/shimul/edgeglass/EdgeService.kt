package com.shimul.edgeglass

import android.app.*
import android.content.*
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class EdgeService:Service() {
 private lateinit var wm:WindowManager
 private val handles= mutableListOf<View>()
 override fun onCreate() {
  super.onCreate()
  val id="edgeglass_active"
  if(Build.VERSION.SDK_INT>=26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id,"EdgeGlass service",NotificationManager.IMPORTANCE_LOW))
  startForeground(9,NotificationCompat.Builder(this,id).setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle("EdgeGlass active").setContentText("Floating edge controls are ready").setOngoing(true).build())
  wm=getSystemService(WINDOW_SERVICE) as WindowManager
  if(Settings.canDrawOverlays(this)) { addHandle(Gravity.START or Gravity.CENTER_VERTICAL); addHandle(Gravity.END or Gravity.CENTER_VERTICAL) }
 }
 private fun addHandle(gravity:Int) {
  val density=resources.displayMetrics.density
  val view=FrameLayout(this)
  view.background=GradientDrawable().apply{setColor(0xCC9B8CFF.toInt());cornerRadius=24*density}
  view.alpha=.8f
  view.setOnTouchListener(object:View.OnTouchListener {
   var y=0f
   override fun onTouch(v:View,e:MotionEvent):Boolean {
    val audio=getSystemService(AUDIO_SERVICE) as AudioManager
    when(e.action) {
     MotionEvent.ACTION_DOWN->{y=e.rawY;return true}
     MotionEvent.ACTION_MOVE->{
      val delta=e.rawY-y
      if(kotlin.math.abs(delta)>5) {
       val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
       val current=audio.getStreamVolume(AudioManager.STREAM_MUSIC)
       audio.setStreamVolume(AudioManager.STREAM_MUSIC,(current+if(delta<0)-1 else 1).coerceIn(0,max),0)
       y=e.rawY
      };return true
     }
     MotionEvent.ACTION_UP->{showHud();return true}
    };return true
   }
  })
  val p=WindowManager.LayoutParams((24*density).toInt(),(112*density).toInt(),if(Build.VERSION.SDK_INT>=26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
  p.gravity=gravity
  wm.addView(view,p);handles.add(view)
 }
 private fun showHud() {
  val d=resources.displayMetrics.density
  val hud=TextView(this).apply { text="  EDGEGLASS  •  Volume  ";textSize=14f;setTextColor(-1);setPadding(22,16,22,16);background=GradientDrawable().apply{setColor(0xEE20283B.toInt());cornerRadius=40*d} }
  val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
  p.gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;p.y=(48*d).toInt()
  runCatching { wm.addView(hud,p);hud.postDelayed({runCatching{wm.removeView(hud)}},1600) }
 }
 override fun onDestroy(){handles.forEach{runCatching{wm.removeView(it)}};handles.clear();super.onDestroy()}
 override fun onBind(intent:Intent?):IBinder?=null
}
