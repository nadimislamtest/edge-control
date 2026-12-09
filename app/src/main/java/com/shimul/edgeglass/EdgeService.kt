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

    private fun showSidePanel(isLeft:Boolean) {
        closePanel()
        val d=resources.displayMetrics.density
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding((16*d).toInt(),(14*d).toInt(),(16*d).toInt(),(14*d).toInt())
            background=GradientDrawable().apply { setColor(0xF01A2235.toInt());cornerRadius=26*d;setStroke((1*d).toInt(),0x667F8CFF) }
        }
        fun heading(title:String,subtitle:String) {
            root.addView(TextView(this).apply { text=title;textSize=15f;setTextColor(-1) })
            root.addView(TextView(this).apply { text=subtitle;textSize=10f;setTextColor(0xFFB8C4D8.toInt()) })
        }
        fun actionRow(vararg actions:Pair<String,()->Unit>) {
            val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
            actions.forEach { item ->
                row.addView(Button(this).apply {
                    text=item.first;isAllCaps=false;textSize=11f
                    setOnClickListener { item.second() }
                },LinearLayout.LayoutParams(0,(-2),1f))
            }
            root.addView(row)
        }
        if(isLeft) {
            heading("QUICK SETTINGS","Left edge controls")
            actionRow(
                "Internet" to { openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) },
                "Bluetooth" to { openBluetoothSettings() }
            )
            actionRow(
                "Auto-rotate" to { toggleRotation() },
                "Flashlight" to { toggleTorch(); closePanel() }
            )
            actionRow(
                "Quick panel" to { EdgeAccessibilityService.performQuickSettings(this); closePanel() },
                "Settings" to { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; closePanel() }
            )
            root.addView(TextView(this).apply { text="Brightness";textSize=12f;setTextColor(-1) })
            val brightness=runCatching { Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128) }.getOrDefault(128)
            root.addView(SeekBar(this).apply {
                max=255;progress=brightness
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s:SeekBar?,value:Int,user:Boolean) {
                        if(user) {
                            if(Settings.System.canWrite(this@EdgeService)) Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,value)
                            else showIsland("Allow brightness access in EdgeGlass")
                        }
                    }
                    override fun onStartTrackingTouch(s:SeekBar?) {}
                    override fun onStopTrackingTouch(s:SeekBar?) {}
                })
            })
        } else {
            heading("VOLUME","Right edge control")
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current=audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            root.addView(TextView(this).apply { text="Media volume: "+(current*100/max)+"%";textSize=12f;setTextColor(-1) })
            root.addView(SeekBar(this).apply {
                this.max=max;progress=current
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s:SeekBar?,value:Int,user:Boolean) { if(user) audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0) }
                    override fun onStartTrackingTouch(s:SeekBar?) {}
                    override fun onStopTrackingTouch(s:SeekBar?) {}
                })
            })
            actionRow(
                "Volume −" to { audio.setStreamVolume(AudioManager.STREAM_MUSIC,(audio.getStreamVolume(AudioManager.STREAM_MUSIC)-1).coerceAtLeast(0),0);showSidePanel(false) },
                "Volume +" to { audio.setStreamVolume(AudioManager.STREAM_MUSIC,(audio.getStreamVolume(AudioManager.STREAM_MUSIC)+1).coerceAtMost(max),0);showSidePanel(false) }
            )
        }
        root.addView(Button(this).apply { text="Close";isAllCaps=false;setOnClickListener { closePanel() } })
        val p=WindowManager.LayoutParams((if(isLeft) 248*d else 220*d).toInt(),WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        p.gravity=(if(isLeft) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
        p.x=(8*d).toInt()
        panel=root
        runCatching { wm.addView(root,p) }.onFailure { panel=null }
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