import SwiftUI
import AVFoundation
import WebRTC

enum MediaPermissions {
 static func allowed(video:Bool)async->Bool {
  let mic=await withCheckedContinuation{(c:CheckedContinuation<Bool,Never>) in AVAudioSession.sharedInstance().requestRecordPermission{c.resume(returning:$0)}}
  if !mic{return false};if !video{return true}
  return await AVCaptureDevice.requestAccess(for:.video)
 }
}
struct ICEConfig:Decodable{let servers:[ICEServer]}
struct ICEServer:Decodable{let urls:[String];let username:String?;let credential:String?}
struct Signal:Decodable{
 let id:Int;let kind:String;let payload:Payload
 struct Payload:Decodable{let sdp:String?;let mid:String?;let index:Int32?;let candidate:String?}
}
final class CallEngine:NSObject,ObservableObject,RTCPeerConnectionDelegate{
 @Published var status="Подключение…";@Published var finished=false;@Published var muted=false;@Published var cameraEnabled=true
 let info:CallInfo;let token:String;let caller:Bool;let local=RTCMTLVideoView(frame:.zero);let remote=RTCMTLVideoView(frame:.zero)
 var factory:RTCPeerConnectionFactory?;var pc:RTCPeerConnection?;var capturer:RTCCameraVideoCapturer?;var videoTrack:RTCVideoTrack?;var audioTrack:RTCAudioTrack?;var remoteTrack:RTCVideoTrack?;var started=false;var stopped=false;var cursor=0;var remoteSet=false;var candidates:[RTCIceCandidate]=[];var loop:Task<Void,Never>?
 var routeSpeaker=false
 var video:Bool{info.video==1}
 var path:String{"/calls/\(info.id)"}
 init(info:CallInfo,token:String,caller:Bool){self.info=info;self.token=token;self.caller=caller;super.init();status=caller ? "Вызов…":"Соединение…";local.videoContentMode = .scaleAspectFill;remote.videoContentMode = .scaleAspectFit}
 @MainActor func start(){guard loop==nil else{return};loop=Task{while !Task.isCancelled && !stopped{do{let state:CallInfo=try await API.get(path,token:token);if state.status=="ended"{close();break};if state.status=="accepted"{if !started{let ice:ICEConfig=try await API.get("/ice",token:token);try setup(ice)};let signals:[Signal]=try await API.get(path+"/signals?after=\(cursor)",token:token);for item in signals{cursor=item.id;receive(item)};_ = try await API.request(path+"/heartbeat",token:token,body:[:])}}catch{if !stopped{status="Восстановление связи…"}};try? await Task.sleep(nanoseconds:800_000_000)}}}
 @MainActor func setup(_ ice:ICEConfig)throws{
  started=true;status="Соединение…";RTCInitializeSSL()
  let session=AVAudioSession.sharedInstance();routeSpeaker=video;try session.setCategory(.playAndRecord,mode:.voiceChat,options:video ? [.defaultToSpeaker,.allowBluetooth]:[.allowBluetooth]);try session.setActive(true)
  let f=RTCPeerConnectionFactory(encoderFactory:RTCDefaultVideoEncoderFactory(),decoderFactory:RTCDefaultVideoDecoderFactory());factory=f
  let config=RTCConfiguration();config.sdpSemantics = .unifiedPlan;config.iceServers=ice.servers.map{RTCIceServer(urlStrings:$0.urls,username:$0.username ?? "",credential:$0.credential ?? "")}
  let constraints=RTCMediaConstraints(mandatoryConstraints:nil,optionalConstraints:["DtlsSrtpKeyAgreement":"true"])
  guard let p=f.peerConnection(with:config,constraints:constraints,delegate:self) else {throw APIError(text:"Ошибка WebRTC",status:0)};pc=p
  let a=f.audioTrack(with:f.audioSource(with:RTCMediaConstraints(mandatoryConstraints:nil,optionalConstraints:nil)),trackId:"audio");audioTrack=a;_ = p.add(a,streamIds:["liniya"])
  if video{
   let source=f.videoSource();let cap=RTCCameraVideoCapturer(delegate:source);capturer=cap;let track=f.videoTrack(with:source,trackId:"video");videoTrack=track;track.add(local);_ = p.add(track,streamIds:["liniya"])
   guard let device=RTCCameraVideoCapturer.captureDevices().first(where:{$0.position == .front}) ?? RTCCameraVideoCapturer.captureDevices().first else{throw APIError(text:"Камера не найдена",status:0)}
   let formats=RTCCameraVideoCapturer.supportedFormats(for:device);guard let format=formats.min(by:{abs(Int(CMVideoFormatDescriptionGetDimensions($0.formatDescription).width)-640)<abs(Int(CMVideoFormatDescriptionGetDimensions($1.formatDescription).width)-640)})else{throw APIError(text:"Формат камеры недоступен",status:0)}
   let fps=min(24,Int(format.videoSupportedFrameRateRanges.map{$0.maxFrameRate}.max() ?? 24));cap.startCapture(with:device,format:format,fps:fps)
  }
  if caller{offer()}
 }
 func offer(){pc?.offer(for:RTCMediaConstraints(mandatoryConstraints:nil,optionalConstraints:nil)){[weak self] s,e in if let s{self?.setAndSignal(s,"offer")}}}
 func answer(){pc?.answer(for:RTCMediaConstraints(mandatoryConstraints:nil,optionalConstraints:nil)){[weak self] s,e in if let s{self?.setAndSignal(s,"answer")}}}
 func setAndSignal(_ s:RTCSessionDescription,_ kind:String){pc?.setLocalDescription(s){[weak self] error in if error==nil{self?.send(kind,["sdp":s.sdp])}}}
 func send(_ kind:String,_ payload:[String:Any]){Task{[weak self] in guard let self,!self.stopped else{return};do{_ = try await API.request(self.path+"/signals",token:self.token,body:["kind":kind,"payload":payload])}catch{await MainActor.run{self.status="Ошибка сигнала"}}}}
 @MainActor func receive(_ s:Signal){
  if s.kind=="ice",let value=s.payload.candidate{let c=RTCIceCandidate(sdp:value,sdpMLineIndex:s.payload.index ?? 0,sdpMid:s.payload.mid);if remoteSet{pc?.add(c,completionHandler:{_ in})}else{candidates.append(c)};return}
  guard let desc=s.payload.sdp,s.kind=="offer" || s.kind=="answer" else{return}
  pc?.setRemoteDescription(RTCSessionDescription(type:s.kind=="offer" ? .offer:.answer,sdp:desc)){[weak self] e in
   Task{@MainActor in guard let self,e==nil else{return};self.remoteSet=true;for c in self.candidates{self.pc?.add(c,completionHandler:{_ in})};self.candidates.removeAll();if s.kind=="offer"{self.answer()}}
  }
 }
 func toggleMic(){muted.toggle();audioTrack?.isEnabled = !muted}
 func toggleCamera(){cameraEnabled.toggle();videoTrack?.isEnabled=cameraEnabled}
 func toggleSpeaker(){routeSpeaker.toggle();try? AVAudioSession.sharedInstance().overrideOutputAudioPort(routeSpeaker ? .speaker:.none)}
 @MainActor func end(){if stopped{return};let p=path,t=token;Task{_ = try? await API.request(p+"/end",token:t,body:[:])};close()}
 @MainActor func close(){if stopped{return};stopped=true;loop?.cancel();capturer?.stopCapture();pc?.close();pc=nil;videoTrack?.remove(local);remoteTrack?.remove(remote);try? AVAudioSession.sharedInstance().setActive(false,options:.notifyOthersOnDeactivation);finished=true}
 func peerConnection(_ peerConnection:RTCPeerConnection,didChange stateChanged:RTCSignalingState){}
 func peerConnection(_ peerConnection:RTCPeerConnection,didAdd stream:RTCMediaStream){if let track=stream.videoTracks.first{attach(track)}}
 func peerConnection(_ peerConnection:RTCPeerConnection,didRemove stream:RTCMediaStream){}
 func peerConnectionShouldNegotiate(_ peerConnection:RTCPeerConnection){}
 func peerConnection(_ peerConnection:RTCPeerConnection,didChange newState:RTCIceConnectionState){DispatchQueue.main.async{[weak self] in switch newState{case .connected,.completed:self?.status="На связи";case .failed:self?.status="Не удалось соединиться (проверьте TURN)";case .disconnected:self?.status="Связь прервана";default:self?.status="Соединение…"}}}
 func peerConnection(_ peerConnection:RTCPeerConnection,didChange newState:RTCIceGatheringState){}
 func peerConnection(_ peerConnection:RTCPeerConnection,didGenerate candidate:RTCIceCandidate){send("ice",["candidate":candidate.sdp,"mid":candidate.sdpMid ?? "","index":candidate.sdpMLineIndex])}
 func peerConnection(_ peerConnection:RTCPeerConnection,didRemove candidates:[RTCIceCandidate]){}
 func peerConnection(_ peerConnection:RTCPeerConnection,didOpen dataChannel:RTCDataChannel){}
 func peerConnection(_ peerConnection:RTCPeerConnection,didAdd rtpReceiver:RTCRtpReceiver,streams:[RTCMediaStream]){if let t=rtpReceiver.track as? RTCVideoTrack{attach(t)}}
 func attach(_ track:RTCVideoTrack){DispatchQueue.main.async{[weak self] in guard let self,!self.stopped else{return};if self.remoteTrack===track{return};self.remoteTrack?.remove(self.remote);self.remoteTrack=track;track.add(self.remote)}}
}
struct RTCView:UIViewRepresentable{let view:RTCMTLVideoView;func makeUIView(context:Context)->RTCMTLVideoView{view};func updateUIView(_ uiView:RTCMTLVideoView,context:Context){}}
struct CallScreen:View{
 @StateObject private var engine:CallEngine;let onClose:()->Void
 init(info:CallInfo,token:String,caller:Bool,onClose:@escaping()->Void){_engine=StateObject(wrappedValue:CallEngine(info:info,token:token,caller:caller));self.onClose=onClose}
 var body:some View{VStack(spacing:16){Text(engine.caller ? engine.info.callee_name:engine.info.caller_name).font(.largeTitle.bold());Text(engine.status).foregroundStyle(.white.opacity(0.7));if engine.video{ZStack(alignment:.topTrailing){RTCView(view:engine.remote).clipShape(RoundedRectangle(cornerRadius:20));RTCView(view:engine.local).frame(width:110,height:150).clipShape(RoundedRectangle(cornerRadius:12)).padding(8)}}else{Spacer();Image(systemName:"phone.circle.fill").font(.system(size:110)).foregroundStyle(Color(red:0.72,green:0.75,blue:1));Spacer()};HStack{Button{engine.toggleMic()}label:{Label(engine.muted ? "Включить":"Микрофон",systemImage:engine.muted ? "mic.slash.fill":"mic.fill")}.padding(10);if engine.video{Button{engine.toggleCamera()}label:{Label("Камера",systemImage:engine.cameraEnabled ? "video.fill":"video.slash.fill")}.padding(10)}else{Button{engine.toggleSpeaker()}label:{Label("Динамик",systemImage:"speaker.wave.2.fill")}.padding(10)}};Button{engine.end()}label:{Label("Завершить",systemImage:"phone.down.fill").font(.headline).frame(maxWidth:.infinity).padding().background(.red,in:RoundedRectangle(cornerRadius:18))}}.padding(22).foregroundStyle(.white).background(Color(red:0.09,green:0.11,blue:0.21).ignoresSafeArea()).interactiveDismissDisabled().task{engine.start()}.onChange(of:engine.finished){done in if done{onClose()}}.onDisappear{if !engine.stopped{engine.end()}}}
}
