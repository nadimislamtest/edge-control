package com.shimul.edgecontrol

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import kotlin.math.*

class EdgeService : Service() {
    private lateinit var wm:WindowManager
    private val overlays=mutableListOf<View>()
    private val handler=Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("edge_control",MODE_PRIVATE) }
    private var wheel:WheelView?=null
    private var holdTask:Runnable?=null
    private var activeSide="left"
    private var startX=0f
    private var startY=0f
    private var opened=false
    override fun onCreate() {
        super.onCreate()
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("edge_control","Edge Control",NotificationManager.IMPORTANCE_LOW))
        startForeground(31,NotificationCompat.Builder(this,"edge_control").setSmallIcon(R.drawable.ic_edge_control).setContentTitle("Edge Control active").setContentText("Invisible edge gestures are listening").setOngoing(true).build())
        wm=getSystemService(WINDOW_SERVICE) as WindowManager
        installEdge(true); installEdge(false)
    }
    private fun installEdge(left:Boolean) {
        val side=if(left) "left" else "right"
        val defaultMode=if(left) "Quick System Shortcuts" else "Volume & Brightness"
        if(prefs.getString("${side}_mode",defaultMode)=="None") return
        val trigger=FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT); alpha=0.01f }
        trigger.setOnTouchListener { v,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activeSide=side; startX=e.rawX; startY=e.rawY; opened=false
                    holdTask=Runnable { if(!opened) { opened=true; if(prefs.getBoolean("haptics",true)) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); showWheel(side) } }
                    handler.postDelayed(holdTask!!,prefs.getInt("hold_ms",420).toLong())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val inward=if(left) e.rawX-startX else startX-e.rawX
                    if(inward>resources.displayMetrics.density*26 && !opened) {
                        // Require a deliberate hold; a fast system-back swipe is not converted into a wheel.
                    }
                    if(opened) wheel?.onGesture(e.rawX,e.rawY)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holdTask?.let(handler::removeCallbacks); holdTask=null
                    if(opened) closeWheel()
                    true
                }
                else -> true
            }
        }
        val d=resources.displayMetrics.density
        val width=(prefs.getInt("zone_dp",16)*d).toInt()
        val display=resources.displayMetrics
        val h=(display.heightPixels*prefs.getInt("height",52)/100).coerceAtLeast((180*d).toInt())
        val p=WindowManager.LayoutParams(width,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT)
        p.gravity=(if(left) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
        runCatching { wm.addView(trigger,p); overlays.add(trigger) }
    }
    private fun showWheel(side:String) {
        closeWheel()
        val defaultMode=if(side=="left") "Quick System Shortcuts" else "Volume & Brightness"
        val mode=prefs.getString("${side}_mode",defaultMode) ?: defaultMode
        val w=WheelView(this,side,mode) { action -> execute(action) }
        wheel=w
        val p=WindowManager.LayoutParams((300*resources.displayMetrics.density).toInt(),(300*resources.displayMetrics.density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
        p.gravity=if(side=="left") Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.RIGHT or Gravity.CENTER_VERTICAL
        p.x=(10*resources.displayMetrics.density).toInt()
        runCatching { wm.addView(w,p) }
    }
    private fun closeWheel() { runCatching { wheel?.let(wm::removeView) }; wheel=null; opened=false }
    private fun execute(action:String) {
        when(action) {
            "volume_up" -> changeVolume(1)
            "volume_down" -> changeVolume(-1)
            "brightness_up" -> changeBrightness(12)
            "brightness_down" -> changeBrightness(-12)
            "mute" -> { val a=getSystemService(AUDIO_SERVICE) as AudioManager; a.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_TOGGLE_MUTE,0) }
            "notifications" -> EdgeAccessibilityService.notifications(this)
            "quick_settings" -> EdgeAccessibilityService.quickSettings(this)
            "flashlight" -> sendBroadcast(Intent("com.shimul.edgecontrol.TORCH"))
            "wifi" -> openSettings(Settings.Panel.ACTION_WIFI)
            "bluetooth" -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            "rotate" -> openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            "media" -> { val a=getSystemService(AUDIO_SERVICE) as AudioManager; a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) }
            "settings" -> openSettings(Settings.ACTION_SETTINGS)
            "power" -> EdgeAccessibilityService.global(this,android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            "recent" -> EdgeAccessibilityService.global(this,android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
        }
    }
    private fun openSettings(action:String) { runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    private fun changeVolume(step:Int) { runCatching { val a=getSystemService(AUDIO_SERVICE) as AudioManager; a.adjustStreamVolume(AudioManager.STREAM_MUSIC,if(step>0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,0) } }
    private fun changeBrightness(step:Int) { if(!Settings.System.canWrite(this)) { openSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS); return }; runCatching { val n=Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128);Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,(n+step).coerceIn(1,255)) } }
    override fun onDestroy() { holdTask?.let(handler::removeCallbacks); closeWheel(); overlays.forEach { runCatching{wm.removeView(it)} }; overlays.clear(); super.onDestroy() }
    override fun onBind(intent:Intent?):IBinder?=null
}

private class WheelView(context:Context, private val side:String, mode:String, private val onSelect:(String)->Unit):View(context) {
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val items=when(mode) {
        "Volume & Brightness" -> listOf("volume_up","volume_down","brightness_up","brightness_down","mute","media")
        "Notifications & Quick Settings" -> listOf("notifications","quick_settings","settings","recent")
        "Media Controls" -> listOf("media","volume_up","volume_down","mute")
        "Power & System" -> listOf("power","recent","settings","quick_settings")
        "None" -> listOf("settings")
        else -> listOf("notifications","quick_settings","flashlight","wifi","bluetooth","power","recent","settings")
    }
    private val labels=mapOf("volume_up" to "VOL +","volume_down" to "VOL −","brightness_up" to "BRIGHT +","brightness_down" to "BRIGHT −","mute" to "MUTE","media" to "MEDIA","notifications" to "NOTIFY","quick_settings" to "QUICK","flashlight" to "TORCH","wifi" to "WI-FI","bluetooth" to "BT","power" to "POWER","recent" to "RECENTS","settings" to "SETTINGS")
    private var downX=0f
    private var downY=0f
    private var chosen=0
    private val density=resources.displayMetrics.density
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val cx=width/2f; val cy=height/2f; val r=min(cx,cy)*.92f
        p.style=Paint.Style.FILL; p.color=0xE91A2338.toInt(); c.drawCircle(cx,cy,r,p)
        p.style=Paint.Style.STROKE;p.strokeWidth=2*density;p.color=0xAA9B8CFF.toInt();c.drawCircle(cx,cy,r-2*density,p)
        val sweep=360f/items.size
        items.forEachIndexed { i,item ->
            p.style=Paint.Style.STROKE;p.strokeWidth=if(i==chosen) 23*density else 16*density
            p.strokeCap=Paint.Cap.ROUND;p.color=if(i==chosen) 0xFF67E7E1.toInt() else 0x667F8FFF
            c.drawArc(cx-r*.77f,cy-r*.77f,cx+r*.77f,cy+r*.77f,-90f+i*sweep+5,sweep-10,false,p)
            val a=Math.toRadians((-90+i*sweep+sweep/2).toDouble())
            p.style=Paint.Style.FILL;p.color=Color.WHITE;p.textAlign=Paint.Align.CENTER;p.textSize=10*density;p.typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
            c.drawText(labels[item] ?: item,cx+cos(a).toFloat()*r*.53f,cy+sin(a).toFloat()*r*.53f+4*density,p)
        }
        p.color=0xFFBEB5FF.toInt();p.textSize=11*density;c.drawText("EDGE CONTROL",cx,cy-4*density,p)
        p.color=Color.WHITE;p.textSize=13*density;c.drawText(if(side=="left") "LEFT WHEEL" else "RIGHT WHEEL",cx,cy+17*density,p)
    }
    fun onGesture(x:Float,y:Float) { val a=atan2(y-(top+height/2f),x-(left+width/2f)); chosen=((Math.toDegrees(a.toDouble())+450).toInt()/ (360/items.size)).coerceIn(0,items.lastIndex); invalidate() }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        when(e.action) {
            MotionEvent.ACTION_DOWN -> { downX=e.x;downY=e.y;return true }
            MotionEvent.ACTION_MOVE -> { onGesture(e.rawX,e.rawY);return true }
            MotionEvent.ACTION_UP -> { onSelect(items[chosen]);return true }
        };return true
    }
}
