package com.shimul.edgeglass

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class EdgeAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance=this }
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if(instance===this) instance=null; super.onDestroy() }
    companion object {
        @Volatile private var instance:EdgeAccessibilityService?=null
        fun performNotifications(context:Context) {
            val service=instance
            if(service!=null) service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            else {
                Toast.makeText(context,"Enable EdgeGlass accessibility access first",Toast.LENGTH_SHORT).show()
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        fun performQuickSettings(context:Context) {
            val service=instance
            if(service!=null) service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            else {
                Toast.makeText(context,"Enable EdgeGlass accessibility access first",Toast.LENGTH_SHORT).show()
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        fun performScreenshot(context:Context) {
            val service=instance
            if(service!=null && android.os.Build.VERSION.SDK_INT>=28) service.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            else Toast.makeText(context,"Screenshot needs Android 9+ and EdgeGlass accessibility access",Toast.LENGTH_SHORT).show()
        }
    }
}