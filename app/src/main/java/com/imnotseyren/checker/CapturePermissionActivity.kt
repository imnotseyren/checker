package com.imnotseyren.checker
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
class CapturePermissionActivity:Activity(){
 private val code=4102
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);val m=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;startActivityForResult(m.createScreenCaptureIntent(),code)}
 @Deprecated("Android requires the system consent flow")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==code&&resultCode==RESULT_OK&&data!=null){val i=Intent(this,ScreenCaptureService::class.java).apply{putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,resultCode);putExtra(ScreenCaptureService.EXTRA_RESULT_DATA,data)};startForegroundService(i)};finish()}
}
