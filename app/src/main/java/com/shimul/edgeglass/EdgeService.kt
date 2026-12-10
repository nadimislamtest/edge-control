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
    private data class EdgeShortcut(val glyph:String,val label:String,val key:String,val action:()->Unit)
    private lateinit var wm:WindowManager
    private val handles=mutableListOf<View>()
    private val panels=mutableListOf<View>()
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
        var longPressed=false
        var moved=false
        val tapState=if(isLeft) leftTapState else rightTapState
        view.setOnTouchListener { v,e ->
            when(e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX=e.rawX; downY=e.rawY; longPressed=false; moved=false
                    holdTask=Runnable {
                        longPressed=true
                        tapState.pending?.let(handler::removeCallbacks); tapState.pending=null
                        if(prefs.getBoolean("haptics",true)) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showSidePanel(isLeft)
                    }.also { handler.postDelayed(it,holdDelay) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if(abs(e.rawX-downX)>touchSlop || abs(e.rawY-downY)>touchSlop) {
                        moved=true; holdTask?.let(handler::removeCallbacks); holdTask=null
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    holdTask?.let(handler::removeCallbacks); holdTask=null
                    if(!longPressed && !moved) {
                        if(tapState.pending!=null) {
                            tapState.pending?.let(handler::removeCallbacks); tapState.pending=null
                            performEdgeAction(isLeft,prefs.getString(if(isLeft) "leftDoubleAction" else "rightDoubleAction","quick_settings") ?: "quick_settings")
                        } else {
                            val task=Runnable {
                                tapState.pending=null
                                performEdgeAction(isLeft,prefs.getString(if(isLeft) "leftSingleAction" else "rightSingleAction","notifications") ?: "notifications")
                            }
                            tapState.pending=task
                            handler.postDelayed(task,260L)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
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
        p.gravity=(if(isLeft) Gravity.START else Gravity.END) or Gravity.TOP
        val position=prefs.getInt("position",50).coerceIn(0,100)
        p.y=((screenHeight-height).coerceAtLeast(0)*position/100)
        runCatching { wm.addView(view,p);handles.add(view) }
    }

    private val hidePanelTask=Runnable { closePanel() }
    private fun schedulePanelHide() {
        handler.removeCallbacks(hidePanelTask)
        handler.postDelayed(hidePanelTask,2700L)
    }
    private fun addGlassPanel(view:View,isLeft:Boolean,offsetDp:Int=0,widthDp:Int=58) {
        val d=resources.displayMetrics.density
        val p=WindowManager.LayoutParams((widthDp*d).toInt(),WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        p.gravity=(if(isLeft) Gravity.START else Gravity.END) or Gravity.TOP
        val screenHeight=resources.displayMetrics.heightPixels
        val position=prefs.getInt("position",50).coerceIn(0,100)
        p.y=(screenHeight*position/100 - (100*d).toInt()).coerceIn(0,(screenHeight-(200*d).toInt()).coerceAtLeast(0))
        p.x=(offsetDp*d).toInt()
        runCatching { wm.addView(view,p);panels.add(view) }
    }
    private fun glassColumn():LinearLayout {
        val d=resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER
            setPadding((5*d).toInt(),(10*d).toInt(),(5*d).toInt(),(10*d).toInt())
            background=GradientDrawable().apply {
                setColor(0xD916223A.toInt()); cornerRadius=28*d
                setStroke((1*d).toInt(),0x668FAEFF)
            }
        }
    }
    private fun addIcon(root:LinearLayout,key:String,label:String,action:()->Unit) {
        val d=resources.displayMetrics.density
        val item=FrameLayout(this).apply {
            background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xCC397FC0.toInt(),0xAA173B70.toInt(),0xCC102744.toInt())).apply {
                shape=GradientDrawable.OVAL
                setStroke((1.2f*d).toInt(),0xAA82C9FF.toInt())
            }
            elevation=5*d
            contentDescription=label
            isClickable=true
            isFocusable=true
            setOnClickListener { action(); schedulePanelHide() }
        }
        val glyph=ImageView(this).apply {
            setImageResource(systemIcon(key))
            setColorFilter(0xFFF4F8FF.toInt())
            scaleType=ImageView.ScaleType.FIT_CENTER
            contentDescription=label
        }
        item.addView(glyph,FrameLayout.LayoutParams((25*d).toInt(),(25*d).toInt(),Gravity.CENTER))
        root.addView(item,LinearLayout.LayoutParams((46*d).toInt(),(46*d).toInt()).apply {
            gravity=Gravity.CENTER
            topMargin=(4*d).toInt(); bottomMargin=(4*d).toInt()
            marginStart=(3*d).toInt(); marginEnd=(3*d).toInt()
        })
    }
    private fun addVerticalSlider(root:LinearLayout,initial:Int,maxValue:Int,onValue:(Int)->Unit) {
        val d=resources.displayMetrics.density
        val slider=VerticalLevel(this,initial,maxValue) { value -> onValue(value); schedulePanelHide() }
        root.addView(slider,LinearLayout.LayoutParams((42*d).toInt(),(156*d).toInt()).apply {
            topMargin=(5*d).toInt(); bottomMargin=(7*d).toInt()
        })
    }
    private fun showSidePanel(isLeft:Boolean) {
        closePanel()
        if(isLeft) {
            // Separate edge strips: brightness first, configurable quick controls beside it.
            val brightnessPanel=glassColumn()
            addIcon(brightnessPanel,"brightness","Brightness") {}
            val brightness=runCatching { Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,128) }.getOrDefault(128)
            addVerticalSlider(brightnessPanel,brightness,255) { value ->
                if(Settings.System.canWrite(this)) Settings.System.putInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS,value)
                else showIsland("Allow modify system settings for brightness")
            }
            addGlassPanel(brightnessPanel,true,2)

            val shortcuts=glassColumn()
            val controls=listOf(
                EdgeShortcut("◉","Internet","internet") { openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) },
                EdgeShortcut("ᛒ","Bluetooth","bluetooth") { openBluetoothSettings() },
                EdgeShortcut("↻","Auto-rotate","rotation") { toggleRotation() },
                EdgeShortcut("▣","Flashlight","flashlight") { toggleTorch() },
                EdgeShortcut("⌘","Quick Settings","quickpanel") { EdgeAccessibilityService.performQuickSettings(this) },
                EdgeShortcut("⚙","System Settings","settings") { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                EdgeShortcut("♫","Media play/pause","media") { sendMediaKey() },
                EdgeShortcut("↗","Quick Share","share") { quickShare() },
                EdgeShortcut("▧","Screenshot","screenshot") { EdgeAccessibilityService.performScreenshot(this) },
                EdgeShortcut("✈","Airplane mode","airplane") { startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                EdgeShortcut("⌖","Location","location") { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                EdgeShortcut("◐","Sound","sound") { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                EdgeShortcut("ϟ","Battery Saver","battery") { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                EdgeShortcut("▤","Hotspot","hotspot") { openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) },
                EdgeShortcut("N","NFC","nfc") { startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            ).filter { (_,_,key,_) ->
                prefs.getBoolean("quick_$key",key in listOf("internet","bluetooth","rotation","flashlight","share"))
            }
            if(controls.size<=4) {
                controls.forEach { (_,label,key,action) -> addIcon(shortcuts,key,label,action) }
            } else {
                controls.chunked(2).forEach { pair ->
                    val line=LinearLayout(this).apply {
                        orientation=LinearLayout.HORIZONTAL
                        gravity=Gravity.CENTER
                    }
                    pair.forEach { (_,label,key,action) -> addIcon(line,key,label,action) }
                    shortcuts.addView(line,LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT))
                }
            }
            addGlassPanel(shortcuts,true,64,if(controls.size<=4) 58 else 112)
        } else {
            val volumePanel=glassColumn()
            addIcon(volumePanel,"volume","Media volume") {}
            val audio=getSystemService(AUDIO_SERVICE) as AudioManager
            val max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            addVerticalSlider(volumePanel,audio.getStreamVolume(AudioManager.STREAM_MUSIC),max) { value ->
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0)
            }
            addGlassPanel(volumePanel,false,2)
        }
        schedulePanelHide()
    }
    private fun performEdgeAction(isLeft:Boolean,action:String) {
        when(action) {
            "notifications" -> EdgeAccessibilityService.performNotifications(this)
            "quick_settings" -> EdgeAccessibilityService.performQuickSettings(this)
            "control_center" -> showSidePanel(isLeft)
            else -> Unit
        }
    }
    private fun quickShare() {
        val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"Shared from EdgeGlass")
        runCatching { startActivity(Intent.createChooser(send,"Quick Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }


    private fun systemIcon(key:String):Int = when(key) {
        "brightness" -> android.R.drawable.ic_menu_day
        "volume" -> android.R.drawable.ic_lock_silent_mode_off
        "internet" -> android.R.drawable.ic_menu_view
        "bluetooth" -> android.R.drawable.ic_menu_manage
        "rotation" -> android.R.drawable.ic_menu_rotate
        "flashlight" -> android.R.drawable.ic_menu_camera
        "quickpanel" -> android.R.drawable.ic_menu_sort_by_size
        "hotspot" -> android.R.drawable.ic_menu_share
        "settings" -> android.R.drawable.ic_menu_preferences
        "media" -> android.R.drawable.ic_media_play
        "share" -> android.R.drawable.ic_menu_share
        "screenshot" -> android.R.drawable.ic_menu_camera
        "airplane" -> android.R.drawable.ic_lock_power_off
        "location" -> android.R.drawable.ic_menu_mylocation
        "sound" -> android.R.drawable.ic_lock_silent_mode
        "battery" -> android.R.drawable.ic_lock_idle_low_battery
        "nfc" -> android.R.drawable.ic_menu_info_details
        else -> android.R.drawable.ic_menu_help
    }
    private class VerticalLevel(
        context:Context, initial:Int, private val maxValue:Int, private val changed:(Int)->Unit
    ):View(context) {
        private val density=resources.displayMetrics.density
        private val track=android.graphics.Paint( android.graphics.Paint.ANTI_ALIAS_FLAG ).apply {
            color=0x668FCBFF; strokeWidth=11*density; strokeCap=android.graphics.Paint.Cap.ROUND
        }
        private val fill=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color=0xFF69BFFF.toInt(); strokeWidth=11*density; strokeCap=android.graphics.Paint.Cap.ROUND
        }
        private val thumbGlow=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=0x667BCBFF }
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
            canvas.drawCircle(x,y,13*density,thumbGlow)
            canvas.drawCircle(x,y,8*density,thumb)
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
    private fun closePanel() { handler.removeCallbacks(hidePanelTask); panels.toList().forEach { runCatching { wm.removeView(it) } }; panels.clear() }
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