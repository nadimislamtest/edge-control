package com.shimul.edgeglass

import android.app.*
import android.content.*
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class EdgeService : Service() {
    private lateinit var wm:WindowManager
    private val handles=mutableListOf<View>()
    private var panel:View?=null
    private var island:TextView?=null
    private var torchOn=false
    private var cameraId:String?=null
    private val prefs by lazy { getSharedPreferences("edgeglass",MODE_PRIVATE) }
    private val handler=Handler(Looper.getMainLooper())
    private data class TapState(var pending:Runnable?=null)
    private val leftTapState=TapState()
    private val rightTapState=TapState()

    private val mediaReceiver=object:BroadcastReceiver() {
        override fun onReceive(c:Context?,i:Intent?) {
            val title=i?.getStringExtra("title").orEmpty()
            if(title.isNotBlank() && prefs.getBoolean("musicHud",true)) showIsland("♫  $title")
        }
    }
    override fun onCreate() {
        super.onCreate()
        val channel="edgeglass_active"
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel,"EdgeGlass controls",NotificationManager.IMPORTANCE_LOW))
        val notification=NotificationCompat.Builder(this,channel).setSmallIcon(R.drawable.ic_stat_edgeglass).setContentTitle("EdgeGlass is active").setContentText("Tap once for notifications • twice for Quick Settings").setOngoing(true).build()
        startForeground(17,notification)
        wm=getSystemService(WINDOW_SERVICE) as WindowManager
        runCatching { registerReceiver(mediaReceiver,IntentFilter("com.shimul.edgeglass.MEDIA"),Context.RECEIVER_NOT_EXPORTED) }
        if(Settings.canDrawOverlays(this)) {
            if(prefs.getBoolean("leftBrightness",true)) addHandle(Gravity.START or Gravity.CENTER_VERTICAL,true)
            if(prefs.getBoolean("rightVolume",true)) addHandle(Gravity.END or Gravity.CENTER_VERTICAL,false)
        }
    }
    private fun addHandle(gravity:Int,isLeft:Boolean) {
        val density=resources.displayMetrics.density
        val view=FrameLayout(this)
        val color=when(prefs.getString("theme","Liquid Glass")) {
            "Neon"->0xDD42E8F5.toInt(); "AMOLED"->0xFF303030.toInt()
            "One UI"->0xDD6F8EFF.toInt(); else->0xCC9B8CFF.toInt()
        }
        view.background=GradientDrawable().apply { setColor(color); cornerRadius=22*density }
        view.alpha=(prefs.getInt("alpha",84)/100f).coerceIn(0f,1f)
        val touchSlop=ViewConfiguration.get(this).scaledTouchSlop
        val holdDelay=ViewConfiguration.getLongPressTimeout().toLong()
        var downX=0f
        var downY=0f
        var holdTask:Runnable?=null
        view.setOnTouchListener { v,e ->
            when(e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX=e.rawX; downY=e.rawY
                    holdTask=Runnable {
                        if(prefs.getBoolean("haptics",true)) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showSidePanel(isLeft)
                    }.also { handler.postDelayed(it,holdDelay) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if(abs(e.rawX-downX)>touchSlop || abs(e.rawY-downY)>touchSlop) {
                        holdTask?.let(handler::removeCallbacks)
                        holdTask=null
                    }
                    // Swiping on the edge never changes volume or brightness.
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holdTask?.let(handler::removeCallbacks); holdTask=null
                    true
                }
                else -> true
            }
        }
        val screenHeight=resources.displayMetrics.heightPixels
        val length=prefs.getInt("length",32).coerceIn(10,100)
        val height=(screenHeight*length/100).coerceAtLeast((24*density).toInt())
        val p=WindowManager.LayoutParams((prefs.getInt("edge",22)*density).toInt(),height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        p.gravity=gravity
        runCatching { wm.addView(view,p);handles.add(view) }
    }

    private val hidePanelTask=Runnable { closePanel() }
    private fun schedulePanelHide() {
        handler.removeCallbacks(hidePanelTask)
        handler.postDelayed(hidePanelTask,2700L)
    }
    private fun showSidePanel(isLeft:Boolean) {
        closePanel()
        val d=resources.displayMetrics.density
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER_HORIZONTAL
            setPadding((7*d).toInt(),(12*d).toInt(),(7*d).toInt(),(12*d).toInt())
            background=GradientDrawable().apply {
                setColor(0xCC18243D.toInt()); cornerRadius=30*d
                setStroke((1*d).toInt(),0x668FAEFF)
            }
        }
        fun icon(symbol:String, description:String, action:()->Unit) {
            val item=TextView(this).apply {
                text=symbol; textSize=23f; gravity=Gravity.CENTER
                setTextColor(0xFFF3F7FF.toInt())
                contentDescription=description
                background=GradientDrawable().apply { setColor(0x334F75B8); cornerRadius=24*d }
                setOnClickListener { action(); schedulePanelHide() }
            }
            root.addView(item,LinearLayout.LayoutParams((44*d).toInt(),(42*d).toInt()).apply {
                topMargin=(3*d).toInt(); bottomMargin=(3*d).toInt()
            })
        }
        fun addVerticalSlider(initial:Int,maxValue:Int,onValue:(Int)->Unit) {
            val slider=VerticalLevel(this,initial,maxValue) { value -> onValue(value); schedulePanelHide() }
            root.addView(slider,LinearLayout.LayoutParams((42*d).toInt(),(150*d).toInt()).apply {
                topMargin=(5*d).toInt(); bottomMargin=(7*d).toInt()
            })
        }
        if(isLeft) {
            icon("☼","Brightness") {}
            val brightness=runCatching { Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128) }.getOrDefault(128)
            addVerticalSlider(brightness,255) { value ->
                if(Settings.System.canWrite(this)) Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,value)
                else showIsland("Allow brightness access in EdgeGlass")
            }
            root.addView(View(this),LinearLayout.LayoutParams((30*d).toInt(),(1*d).toInt()).apply { topMargin=(4*d).toInt();bottomMargin=(4*d).toInt() }.also {
                // subtle separator
            })
            val controls=listOf(
                Triple("◉","Internet") { openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) },
                Triple("ᛒ","Bluetooth") { openBluetoothSettings() },
                Triple("↻","Auto-rotate") { toggleRotation() },
                Triple("▣","Flashlight") { toggleTorch() },
                Triple("⌘","Quick panel") { EdgeAccessibilityService.performQuickSettings(this) },
                Triple("⚙","Settings") { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                Triple("♫","Media play/pause") { sendMediaKey() }
            )
            controls.forEachIndexed { index, control ->
                val key=listOf("internet","bluetooth","rotation","flashlight","quickpanel","settings","media")[index]
                if(prefs.getBoolean("quick_$key", index<4)) icon(control.first,control.second) { control.third() }
            }
        } else {
            icon("◖","Media volume") {}
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            addVerticalSlider(audio.getStreamVolume(AudioManager.STREAM_MUSIC),max) { value ->
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0)
            }
        }
        val p=WindowManager.LayoutParams((if(isLeft) 62*d else 62*d).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        p.gravity=(if(isLeft) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
        p.x=(3*d).toInt()
        panel=root
        runCatching { wm.addView(root,p); schedulePanelHide() }.onFailure { panel=null }
    }

    private class VerticalLevel(
        context:Context, initial:Int, private val maxValue:Int, private val changed:(Int)->Unit
    ):View(context) {
        private val density=resources.displayMetrics.density
        private val track=android.graphics.Paint( android.graphics.Paint.ANTI_ALIAS_FLAG ).apply {
            color=0x667D91B5; strokeWidth=7*density; strokeCap=android.graphics.Paint.Cap.ROUND
        }
        private val fill=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color=0xFF8CCBFF.toInt(); strokeWidth=7*density; strokeCap=android.graphics.Paint.Cap.ROUND
        }
        private val thumb=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=0xFFF4FAFF.toInt() }
        private var level=initial.coerceIn(0,maxValue)
        private fun update(y:Float) {
            val top=12*density; val bottom=height-12*density
            val fraction=(1f-((y-top)/(bottom-top)).coerceIn(0f,1f))
            val next=(fraction*maxValue).toInt().coerceIn(0,maxValue)
            if(next!=level) { level=next; changed(level); invalidate() }
        }
        override fun onDraw(canvas:android.graphics.Canvas) {
            super.onDraw(canvas)
            val x=width/2f; val top=12*density; val bottom=height-12*density
            val y=bottom-(bottom-top)*(level.toFloat()/maxValue.coerceAtLeast(1))
            canvas.drawLine(x,top,x,bottom,track)
            canvas.drawLine(x,y,x,bottom,fill)
            canvas.drawCircle(x,y,10*density,thumb)
        }
        override fun onTouchEvent(event:MotionEvent):Boolean {
            when(event.action) {
                MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE -> { parent?.requestDisallowInterceptTouchEvent(true);update(event.y);return true }
                MotionEvent.ACTION_UP -> { update(event.y);performClick();return true }
            }
            return true
        }
        override fun performClick():Boolean { super.performClick(); return true }
    }
    private fun toggleRotation() {
        if(!Settings.System.canWrite(this)) { showIsland("Allow system settings access for Auto-rotate");return }
        runCatching {
            val enabled=Settings.System.getInt(contentResolver,Settings.System.ACCELEROMETER_ROTATION,0)==1
            Settings.System.putInt(contentResolver,Settings.System.ACCELEROMETER_ROTATION,if(enabled) 0 else 1)
            showIsland(if(enabled) "Auto-rotate off" else "Auto-rotate on")
        }.onFailure { showIsland("Could not change Auto-rotate") }
    }
    private fun openBluetoothSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    private fun openSystemPanel(action:String) {
        runCatching {
            if(Build.VERSION.SDK_INT>=29) startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    private fun toggleTorch() {
        if(!prefs.getBoolean("flashlight",true)) { showIsland("Flashlight shortcut is disabled");return }
        runCatching {
            val manager=getSystemService(CAMERA_SERVICE) as CameraManager
            if(cameraId==null) cameraId=manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true
            }
            cameraId?.let { torchOn=!torchOn;manager.setTorchMode(it,torchOn);showIsland(if(torchOn) "Flashlight on" else "Flashlight off") }
                ?: showIsland("No flashlight found")
        }.onFailure { showIsland("Allow camera permission for flashlight") }
    }
    private fun sendMediaKey() {
        runCatching {
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            showIsland("Media play / pause")
        }.onFailure { showIsland("Open your music app to control playback") }
    }
    private fun showIsland(message:String) {
        if(!prefs.getBoolean("dynamicIsland",true)) return
        runCatching { island?.let(wm::removeView) }
        val d=resources.displayMetrics.density
        val pill=TextView(this).apply { text="  $message  ";textSize=13f;setTextColor(-1);setPadding((16*d).toInt(),(12*d).toInt(),(16*d).toInt(),(12*d).toInt());background=GradientDrawable().apply{setColor(0xF0181D2A.toInt());cornerRadius=40*d;setStroke((1*d).toInt(),0x668C82FF)} }
        val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
        p.gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;p.y=(28*d).toInt()
        island=pill
        runCatching { wm.addView(pill,p);pill.postDelayed({runCatching{wm.removeView(pill)}},2300) }
    }
    private fun closePanel() { handler.removeCallbacks(hidePanelTask); runCatching { panel?.let(wm::removeView) };panel=null }
    override fun onDestroy() {
        leftTapState.pending?.let(handler::removeCallbacks)
        rightTapState.pending?.let(handler::removeCallbacks)
        runCatching { unregisterReceiver(mediaReceiver) }
        handles.forEach { runCatching{wm.removeView(it)} };handles.clear();closePanel()
        runCatching { island?.let(wm::removeView) }
        if(torchOn) runCatching { cameraId?.let{(getSystemService(CAMERA_SERVICE) as CameraManager).setTorchMode(it,false)} }
        super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
}