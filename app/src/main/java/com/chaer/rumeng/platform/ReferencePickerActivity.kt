package com.chaer.rumeng.platform

import android.app.Activity
import android.os.Bundle
import android.content.Intent

/** System document picker bridge; no storage-wide permission or network upload. */
class ReferencePickerActivity:Activity(){
 override fun onCreate(state:Bundle?){super.onCreate(state)
  if(state==null)try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
   type="image/*";addCategory(Intent.CATEGORY_OPENABLE)
   addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
  },42)}catch(_:Exception){getSharedPreferences("rumeng-workshop",MODE_PRIVATE).edit().putString("pickerError","此系统暂不支持文件选择，请在支持文件选择的设备上添加参考图。").apply();finish()}
 }
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data)
  if(requestCode==42&&resultCode==RESULT_OK)data?.data?.let{uri->
   val p=getSharedPreferences("rumeng-workshop",MODE_PRIVATE)
   try{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
    p.edit().putString("pickedReference",uri.toString()).remove("pickerError").apply()
   }catch(_:Exception){p.edit().putString("pickerError","无法保留图片访问权限，请重新选择。").apply()}
  }
  finish()
 }
}
