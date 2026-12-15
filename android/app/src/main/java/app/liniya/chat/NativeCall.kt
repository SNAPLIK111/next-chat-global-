package app.liniya.chat
import android.content.Context
import android.graphics.Color
import android.media.AudioManager
import android.os.*
import android.view.*
import android.widget.*
import org.json.JSONObject
import org.webrtc.*
import java.util.concurrent.Executors

class NativeCall(val activity:MainActivity,val token:String,val info:JSONObject,val caller:Boolean,val onClosed:()->Unit) {
 val view=activity.col().apply{setBackgroundColor(activity.bg);gravity=Gravity.CENTER;setPadding(activity.dp(12),activity.dp(15),activity.dp(12),activity.dp(12))}
 val video=info.optInt("video")==1
 val id=info.getInt("id");val path="/calls/$id";val handler=Handler(Looper.getMainLooper());val io=Executors.newSingleThreadExecutor()
 val status=activity.label(if(caller)"Вызов…" else "Подключение…",16f,activity.muted);val local=SurfaceViewRenderer(activity);val remote=SurfaceViewRenderer(activity)
 var egl:EglBase?=null;var factory:PeerConnectionFactory?=null;var remoteVideo:VideoTrack?=null;var pc:PeerConnection?=null;var audio:AudioTrack?=null;var audioSource:AudioSource?=null;var source:VideoSource?=null;var videoTrack:VideoTrack?=null;var capturer:CameraVideoCapturer?=null;var texture:SurfaceTextureHelper?=null
 var stopped=false;var started=false;var remoteSet=false;var offerStarted=false;var cursor=0;var busy=false;var muted=false;var cameraOn=true;val queued=mutableListOf<IceCandidate>()
 val manager=activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager;val oldMode=manager.mode;val oldSpeaker=manager.isSpeakerphoneOn
 init{
  val name=if(caller)info.optString("callee_name") else info.optString("caller_name")
  activity.space(view,24);activity.add(view,activity.centerText(if(video)"Видеозвонок" else "Аудиозвонок",13f,activity.accent,true));activity.space(view,20)
  activity.add(view,activity.centerText(name,28f,activity.ink,true));status.gravity=Gravity.CENTER;activity.add(view,status);activity.space(view,20)
  val frame=FrameLayout(activity).apply{background=activity.rounded(activity.panel,24)}
  if(video){
   frame.addView(remote,FrameLayout.LayoutParams(-1,-1));frame.addView(local,FrameLayout.LayoutParams(activity.dp(108),activity.dp(150),Gravity.END or Gravity.TOP).apply{topMargin=activity.dp(12);rightMargin=activity.dp(12)});local.setZOrderMediaOverlay(true)
  }else{
   val av=activity.avatar(name,"",140);frame.addView(av,FrameLayout.LayoutParams(activity.dp(140),activity.dp(140),Gravity.CENTER))
  }
  view.addView(frame,LinearLayout.LayoutParams(-1,0,1f));activity.space(view,18)
  val controls=activity.row().apply{gravity=Gravity.CENTER}
  val micBox=activity.col().apply{gravity=Gravity.CENTER}
  val mic=activity.icon("mic","Включить или выключить микрофон",false,58){muted=!muted;audio?.setEnabled(!muted);status.text=if(muted)"Микрофон выключен" else "Микрофон включён"}
  micBox.addView(mic);micBox.addView(activity.centerText("Микрофон",12f,activity.muted));activity.add(controls,micBox,1f)
  val other=activity.col().apply{gravity=Gravity.CENTER}
  if(video){other.addView(activity.icon("video","Камера",false,58){cameraOn=!cameraOn;videoTrack?.setEnabled(cameraOn);status.text=if(cameraOn)"Камера включена" else "Камера выключена"});other.addView(activity.centerText("Камера",12f,activity.muted))}
  else{other.addView(activity.icon("phone","Динамик",false,58){manager.isSpeakerphoneOn=!manager.isSpeakerphoneOn;status.text=if(manager.isSpeakerphoneOn)"Громкая связь" else "Обычный режим"});other.addView(activity.centerText("Динамик",12f,activity.muted))}
  activity.add(controls,other,1f)
  val endBox=activity.col().apply{gravity=Gravity.CENTER}
  val endButton=activity.icon("end","Завершить звонок",false,58){end()}.apply{tone=Color.WHITE;background=activity.ripple(activity.danger,22)}
  endBox.addView(endButton);endBox.addView(activity.centerText("Завершить",12f,activity.muted));activity.add(controls,endBox,1f)
  activity.add(view,controls);activity.space(view,22)
 }

 fun start(){handler.post(poll)}
 val poll=object:Runnable{override fun run(){if(stopped)return;if(!busy){busy=true;io.execute{try{val state=API.obj(path,token);val accepted=state.optString("status")=="accepted";val ended=state.optString("status")=="ended";val ice=if(accepted&&!started)API.obj("/ice",token).getJSONArray("servers") else null;val signals=if(accepted&&started)API.list("$path/signals?after=$cursor",token)else emptyList();if(accepted)API.obj("$path/heartbeat",token,j());handler.post{if(stopped)return@post;if(ended){finish();return@post};try{if(accepted&&!started&&ice!=null)setup(ice);signals.forEach{cursor=it.getInt("id");receive(it)}}catch(e:Exception){status.text="Ошибка медиа: "+e.message;end()}}}catch(e:Exception){handler.post{if(!stopped)status.text="Восстановление связи…"}}finally{handler.post{busy=false}}}};handler.postDelayed(this,800)}}
 fun setup(ice:org.json.JSONArray){
  started=true;status.text="Соединение…";manager.mode=AudioManager.MODE_IN_COMMUNICATION;manager.isSpeakerphoneOn=video
  PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(activity).createInitializationOptions())
  val e=EglBase.create();egl=e
  if(video){local.init(e.eglBaseContext,null);remote.init(e.eglBaseContext,null);local.setMirror(true);remote.setEnableHardwareScaler(true)}
  val f=PeerConnectionFactory.builder().setVideoEncoderFactory(DefaultVideoEncoderFactory(e.eglBaseContext,true,true)).setVideoDecoderFactory(DefaultVideoDecoderFactory(e.eglBaseContext)).createPeerConnectionFactory();factory=f
  val servers=ice.items().map{val urls=it.optJSONArray("urls");val list=if(urls!=null)(0 until urls.length()).map{idx->urls.getString(idx)}else listOf(it.getString("urls"));PeerConnection.IceServer.builder(list).setUsername(it.optString("username")).setPassword(it.optString("credential")).createIceServer()}
  val cfg=PeerConnection.RTCConfiguration(servers).apply{sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN}
  val p=f.createPeerConnection(cfg,object:PeerConnection.Observer{
   override fun onSignalingChange(s:PeerConnection.SignalingState){}
   override fun onIceConnectionChange(s:PeerConnection.IceConnectionState){handler.post{if(!stopped)status.text=when(s){PeerConnection.IceConnectionState.CONNECTED,PeerConnection.IceConnectionState.COMPLETED->"На связи";PeerConnection.IceConnectionState.FAILED->"Не удалось соединиться (проверьте TURN)";PeerConnection.IceConnectionState.DISCONNECTED->"Связь прервана";else->"Соединение…"}}}
   override fun onIceConnectionReceivingChange(b:Boolean){}
   override fun onIceGatheringChange(s:PeerConnection.IceGatheringState){}
   override fun onIceCandidate(c:IceCandidate){signal("ice",j("mid" to c.sdpMid,"index" to c.sdpMLineIndex,"candidate" to c.sdp))}
   override fun onIceCandidatesRemoved(c:Array<out IceCandidate>){}
   override fun onAddStream(s:MediaStream){s.videoTracks.firstOrNull()?.let{attach(it)}}
   override fun onRemoveStream(s:MediaStream){}
   override fun onDataChannel(c:DataChannel){}
   override fun onRenegotiationNeeded(){}
   override fun onAddTrack(r:RtpReceiver,streams:Array<out MediaStream>){(r.track() as? VideoTrack)?.let{attach(it)}}
   override fun onTrack(t:RtpTransceiver){(t.receiver.track() as? VideoTrack)?.let{attach(it)}}
  })?:throw Exception("Не удалось создать WebRTC");pc=p
  val aSource=f.createAudioSource(MediaConstraints());audioSource=aSource;audio=f.createAudioTrack("audio",aSource);p.addTrack(audio!!,listOf("liniya"))
  if(video){val enumerator=Camera2Enumerator(activity);val name=enumerator.deviceNames.firstOrNull{enumerator.isFrontFacing(it)}?:enumerator.deviceNames.firstOrNull()?:throw Exception("Камера не найдена");val cap=enumerator.createCapturer(name,null)?:throw Exception("Камера недоступна");capturer=cap;val src=f.createVideoSource(false);source=src;val helper=SurfaceTextureHelper.create("LiniyaCamera",e.eglBaseContext);texture=helper;cap.initialize(helper,activity,src.capturerObserver);cap.startCapture(640,480,24);val track=f.createVideoTrack("video",src);videoTrack=track;track.addSink(local);p.addTrack(track,listOf("liniya"))}
  if(caller&&!offerStarted){offerStarted=true;p.createOffer(sdpObserver(created={desc->setLocal(desc,"offer")}),MediaConstraints())}
 }
 fun attach(track:VideoTrack){handler.post{if(!stopped&&video&&remoteVideo!==track){remoteVideo?.removeSink(remote);remoteVideo=track;track.addSink(remote)}}}
 fun sdpObserver(created:((SessionDescription)->Unit)?=null,done:(()->Unit)?=null):SdpObserver=object:SdpObserver{
  override fun onCreateSuccess(d:SessionDescription){created?.invoke(d)}
  override fun onSetSuccess(){done?.invoke()}
  override fun onCreateFailure(e:String){handler.post{status.text=e}}
  override fun onSetFailure(e:String){handler.post{status.text=e}}
 }
 fun setLocal(d:SessionDescription,kind:String){pc?.setLocalDescription(sdpObserver(done={signal(kind,j("sdp" to d.description))}),d)}
 fun receive(obj:JSONObject){val payload=obj.getJSONObject("payload");when(obj.getString("kind")){
  "ice"->{val c=IceCandidate(payload.optString("mid"),payload.optInt("index"),payload.getString("candidate"));if(remoteSet)pc?.addIceCandidate(c)else queued.add(c)}
  "offer","answer"->{val offer=obj.getString("kind")=="offer";pc?.setRemoteDescription(sdpObserver(done={handler.post{remoteSet=true;queued.forEach{pc?.addIceCandidate(it)};queued.clear();if(offer)pc?.createAnswer(sdpObserver(created={d->setLocal(d,"answer")}),MediaConstraints())}}),SessionDescription(if(offer)SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER,payload.getString("sdp")))}
 }}
 fun signal(kind:String,payload:JSONObject){if(stopped)return;io.execute{try{API.obj("$path/signals",token,j("kind" to kind,"payload" to payload))}catch(_:Exception){handler.post{if(!stopped)status.text="Ошибка сигнала"}}}}
 fun end(){if(stopped)return;io.execute{runCatching{API.obj("$path/end",token,j())}};finish()}
 fun finish(){dispose();onClosed()}
 fun dispose(){if(stopped)return;stopped=true;handler.removeCallbacks(poll);runCatching{capturer?.stopCapture()};capturer?.dispose();remoteVideo?.removeSink(remote);videoTrack?.removeSink(local);pc?.close();pc?.dispose();audio?.dispose();audioSource?.dispose();videoTrack?.dispose();source?.dispose();texture?.dispose();if(video&&egl!=null){local.release();remote.release()};factory?.dispose();egl?.release();manager.mode=oldMode;manager.isSpeakerphoneOn=oldSpeaker;io.shutdown()}
}
