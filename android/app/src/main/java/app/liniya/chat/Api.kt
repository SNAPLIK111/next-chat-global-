package app.liniya.chat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec


class ApiError(val status:Int,message:String):Exception(message)
fun j(vararg kv:Pair<String,Any?>)=JSONObject().apply { kv.forEach{put(it.first,it.second)} }
fun JSONArray.items()=(0 until length()).map{getJSONObject(it)}
object API {
 fun raw(path:String,token:String="",body:JSONObject?=null):String {
  val c=URL(BuildConfig.API_URL+path).openConnection() as HttpURLConnection
  try {
   c.connectTimeout=35000;c.readTimeout=35000;c.instanceFollowRedirects=false
   c.setRequestProperty("Accept","application/json")
   if(token.isNotEmpty()) c.setRequestProperty("Authorization","Bearer "+token)
   if(body!=null){c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
   val status=c.responseCode
   val data=(if(status in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}?:""
   if(status !in 200..299)throw ApiError(status,runCatching{JSONObject(data).optString("detail","Ошибка сервера $status")}.getOrDefault("Ошибка сервера $status"))
   return data
  }finally{c.disconnect()}
 }
 fun obj(path:String,t:String="",body:JSONObject?=null)=JSONObject(raw(path,t,body))
 fun list(path:String,t:String)=JSONArray(raw(path,t)).items()
}
class SessionStorage(context:Context) {
    private val prefs=context.getSharedPreferences("secure_session",Context.MODE_PRIVATE)
    private val alias="LiniyaSession"
    private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(token:String) {
        val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key())
        prefs.edit().putString("iv",Base64.encodeToString(c.iv,Base64.NO_WRAP)).putString("cipher",Base64.encodeToString(c.doFinal(token.toByteArray(Charsets.UTF_8)),Base64.NO_WRAP)).apply()
    }
    fun read():String?=runCatching {
        val iv=prefs.getString("iv",null)?:return null
        val data=prefs.getString("cipher",null)?:return null
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)))
        c.doFinal(Base64.decode(data,Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }.getOrNull()
    fun clear(){prefs.edit().clear().apply()}
}
