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
    private fun addHandle(gravity:Int,isBrightness:Boolean) {
        val density=resources.displayMetrics.density
        val view=FrameLayout(this)
        val color=when(prefs.getString("theme","Liquid Glass")) { "Neon"->0xDD42E8F5.toInt(); "AMOLED"->0xFF303030.toInt(); "One UI"->0xDD6F8EFF.toInt(); else->0xCC9B8CFF.toInt() }
        view.background=GradientDrawable().apply { setColor(color); cornerRadius=22*density }
        view.alpha=(prefs.getInt("alpha",84)/100f).coerceIn(0f,1f)
        var lastY=0f
        var moved=false
        view.setOnTouchListener { v,e ->
            when(e.action) {
                MotionEvent.ACTION_DOWN->{lastY=e.rawY;moved=false;true}
                MotionEvent.ACTION_MOVE->{
                    val delta=e.rawY-lastY
                    if(abs(delta)>3) {
                        moved=true
                        if(isBrightness) changeBrightness(if(delta<0) 5 else -5) else changeVolume(if(delta<0) 1 else -1)
                        lastY=e.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP->{
                    if(moved) {
                        if(prefs.getBoolean("haptics",true)) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    } else handleTap(isBrightness)
                    true
                }
                else->true
            }
        }
        val screenHeight=resources.displayMetrics.heightPixels
        val length=prefs.getInt("length",32).coerceIn(10,100)
        val height=(screenHeight*length/100).coerceAtLeast((24*density).toInt())
        val p=WindowManager.LayoutParams((prefs.getInt("edge",22)*density).toInt(),height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
        p.gravity=gravity
        runCatching { wm.addView(view,p);handles.add(view) }
    }
    private fun handleTap(isLeft:Boolean) {
        val state=if(isLeft) leftTapState else rightTapState
        val side=if(isLeft) "left" else "right"
        val doubleTimeout=ViewConfiguration.getDoubleTapTimeout().toLong()
        val existing=state.pending
        if(existing!=null) {
            handler.removeCallbacks(existing)
            state.pending=null
            performGestureAction(prefs.getString("${side}DoubleAction","quick_settings") ?: "quick_settings")
        } else {
            state.pending=Runnable {
                state.pending=null
                performGestureAction(prefs.getString("${side}SingleAction","notifications") ?: "notifications")
            }.also { handler.postDelayed(it,doubleTimeout) }
        }
    }
    private fun performGestureAction(action:String) {
        when(action) {
            "notifications" -> EdgeAccessibilityService.performNotifications(this)
            "quick_settings" -> EdgeAccessibilityService.performQuickSettings(this)
            "control_center" -> showControlPanel()
            "none" -> Unit
        }
    }
    private fun changeVolume(step:Int) {
        runCatching {
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            val current=audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,(current+step).coerceIn(0,max),0)
            showIsland("Volume  ${(audio.getStreamVolume(AudioManager.STREAM_MUSIC)*100/max)}%")
        }.onFailure { showIsland("Use device volume controls") }
    }
    private fun changeBrightness(step:Int) {
        if(!Settings.System.canWrite(this)) { showIsland("Allow brightness access in EdgeGlass");return }
        runCatching {
            val now=Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128)
            Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,(now+step*2.55f).toInt().coerceIn(1,255))
            showIsland("Brightness  ${((now+step*2.55f).toInt().coerceIn(1,255)*100/255)}%")
        }
    }
    private fun showControlPanel() {
        runCatching { panel?.let(wm::removeView) }
        val d=resources.displayMetrics.density
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding((18*d).toInt(),(16*d).toInt(),(18*d).toInt(),(14*d).toInt())
            background=GradientDrawable().apply { setColor(0xF01A2235.toInt());cornerRadius=28*d;setStroke((1*d).toInt(),0x667F8CFF) }
        }
        root.addView(TextView(this).apply { text="EDGEGLASS  •  CONTROL CENTER";textSize=12f;setTextColor(0xFFB7A7FF.toInt()) })
        addSlider(root,"Brightness",0,255,runCatching{Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128)}.getOrDefault(128)) { value ->
            if(Settings.System.canWrite(this)) Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,value) else showIsland("Grant brightness permission")
        }
        val audio=getSystemService(AUDIO_SERVICE) as AudioManager
        addSlider(root,"Media volume",0,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),audio.getStreamVolume(AudioManager.STREAM_MUSIC)) { audio.setStreamVolume(AudioManager.STREAM_MUSIC,it,0) }
        val buttons=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        addAction(buttons,"Flashlight") { toggleTorch() }
        addAction(buttons,"Wi-Fi") { openSystemPanel(Settings.Panel.ACTION_WIFI) }
        addAction(buttons,"Bluetooth") { openBluetoothSettings() }
        addAction(buttons,"Media") { sendMediaKey() }
        addAction(buttons,"Settings") { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        addAction(buttons,"Close") { closePanel() }
        root.addView(buttons)
        val p=WindowManager.LayoutParams((resources.displayMetrics.widthPixels*.88f).toInt(),WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
        p.gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;p.y=(80*d).toInt()
        panel=root
        runCatching { wm.addView(root,p) }
    }
    private fun addSlider(root:LinearLayout,label:String,min:Int,max:Int,value:Int,onChange:(Int)->Unit) {
        root.addView(TextView(this).apply { text=label;setTextColor(-1);textSize=13f })
        root.addView(SeekBar(this).apply { this.max=max-min;progress=(value-min).coerceIn(0,this.max);setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s:SeekBar?,p:Int,user:Boolean) { if(user) onChange(p+min) }
            override fun onStartTrackingTouch(s:SeekBar?) {}
            override fun onStopTrackingTouch(s:SeekBar?) {}
        }) })
    }
    private fun addAction(row:LinearLayout,label:String,action:()->Unit) {
        row.addView(Button(this).apply { text=label;isAllCaps=false;setOnClickListener{action()} },LinearLayout.LayoutParams(0,(-2),1f))
    }
    private fun openBluetoothSettings() { runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    private fun openSystemPanel(action:String) {
        runCatching { if(Build.VERSION.SDK_INT>=29) startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    private fun sendMediaKey() {
        runCatching {
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            showIsland("Media play / pause")
        }.onFailure { showIsland("Open your music app to control playback") }
    }
    private fun toggleTorch() {
        if(!prefs.getBoolean("flashlight",true)) { showIsland("Flashlight shortcut is disabled");return }
        runCatching {
            val manager=getSystemService(CAMERA_SERVICE) as CameraManager
            if(cameraId==null) cameraId=manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true }
            cameraId?.let { torchOn=!torchOn;manager.setTorchMode(it,torchOn);showIsland(if(torchOn) "Flashlight on" else "Flashlight off") } ?: showIsland("No flashlight found")
        }.onFailure { showIsland("Allow camera permission for flashlight") }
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
    private fun closePanel() { runCatching { panel?.let(wm::removeView) };panel=null }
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