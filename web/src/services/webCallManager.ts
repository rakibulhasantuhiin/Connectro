import {
  collection,
  doc,
  enableNetwork,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Unsubscribe
} from 'firebase/firestore';
import { auth, db } from './firebase';
import { logCallToInbox } from './connectroService';
import { invalidateIceCache, resolveIceServers } from './rtcIceServers';
import { type CallStatus, type UserProfile, type VoiceCall, tsToMillis } from '../types/models';

export type NetworkQualityLevel = 'EXCELLENT' | 'GOOD' | 'FAIR' | 'POOR';

export interface NetworkQualityStats {
  level: NetworkQualityLevel;
  rttMs: number | null;
  packetLossPct: number | null;
  usingRelay: boolean;
}

export interface WebCallState {
  callId: string;
  chatId: string;
  peerUid: string;
  peerName: string;
  peerUsername: string;
  peerAvatar: string;
  peerVerified: boolean;
  isIncoming: boolean;
  isVideo: boolean;
  isVideoOn: boolean;
  hasLocalVideo: boolean;
  hasRemoteVideo: boolean;
  streamRevision: number;
  facingMode: 'user' | 'environment';
  status: CallStatus;
  offerSdp: string;
  startedAtMs: number;
  connectedAtMs: number | null;
  isMuted: boolean;
  isSpeakerMuted: boolean;
  isMinimized: boolean;
  networkQuality: NetworkQualityStats | null;
  errorMessage: string | null;
}

export class WebCallController {
  private pc: RTCPeerConnection | null = null;
  private localStream: MediaStream | null = null;
  private remoteStream: MediaStream | null = null;
  private remoteAudio: HTMLAudioElement | null = null;
  private facingMode: 'user' | 'environment' = 'user';
  private callDocUnsub: Unsubscribe | null = null;
  private candidatesUnsub: Unsubscribe | null = null;
  private incomingUnsub: Unsubscribe | null = null;
  private seenCandidates = new Set<string>();
  private handledCalls = new Set<string>();
  private cancelledCalls = new Set<string>();
  private notifiedCallIds = new Set<string>();
  private ringIntervalId: number | null = null;
  private ringTimeoutId: number | null = null;
  private checkingTimerId: number | null = null;
  private disconnectRestartTimerId: number | null = null;
  private ringCtx: AudioContext | null = null;
  private state: WebCallState | null = null;
  private onStateChange: (s: WebCallState | null) => void;
  private pendingRemoteCandidates: RTCIceCandidateInit[] = [];
  private remoteDescriptionReady = false;
  private rtcConfig: RTCConfiguration | null = null;
  private hasTurnRelay = false;
  private iceRestartAttempts = 0;
  private lastIceRestartMs = 0;
  private lastAppliedOfferSdp = '';
  private lastAppliedAnswerSdp = '';
  private networkWatchCleanup: (() => void) | null = null;
  private statsIntervalId: number | null = null;
  private statsInitialTimeoutId: number | null = null;
  private prevInboundLost = 0;
  private prevInboundReceived = 0;
  private callDocCreatedOnServer = false;
  private pendingOutgoingCandidates: RTCIceCandidateInit[] = [];
  private lastHandledRestartNonce = '';

  constructor(onStateChange: (s: WebCallState | null) => void) {
    this.onStateChange = onStateChange;
  }

  private emit(next: WebCallState | null) {
    this.state = next;
    this.onStateChange(next);
  }

  /**
   * Unlock an HTMLAudioElement synchronously inside the user click gesture so
   * Chrome/Safari/iOS never block remote call audio autoplay when ontrack fires later.
   */
  private unlockRemoteAudioElement(): void {
    try {
      if (!this.remoteAudio) {
        this.remoteAudio = new Audio();
        this.remoteAudio.autoplay = true;
        this.remoteAudio.setAttribute('playsinline', 'true');
      }
      this.remoteAudio.muted = Boolean(this.state?.isSpeakerMuted);
      this.remoteAudio.play().catch(() => {});
    } catch {}
  }

  private unloadHandler = () => {
    if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) {
      this.endCall();
    }
  };

  observeIncomingCalls(myUid: string): void {
    this.incomingUnsub?.();
    if (typeof window !== 'undefined') {
      window.addEventListener('pagehide', this.unloadHandler);
      window.addEventListener('beforeunload', this.unloadHandler);
    }
    const q = query(collection(db, 'calls'), where('memberUids', 'array-contains', myUid));
    this.incomingUnsub = onSnapshot(q, (snap) => {
      for (const d of snap.docs) {
        const call = { id: d.id, ...(d.data() || {}) } as VoiceCall;
        if (this.state && this.state.callId === call.callId) {
          if (call.status === 'DECLINED' || call.status === 'ENDED' || call.status === 'MISSED') {
            this.cancelledCalls.add(call.callId);
            this.cleanup();
            return;
          }
          if (
            this.state.isIncoming &&
            this.state.status === 'RINGING' &&
            call.status === 'ACCEPTED' &&
            !this.pc &&
            call.calleeUid === myUid
          ) {
            this.cleanup();
            return;
          }
        }
        if (call.calleeUid !== myUid || call.status !== 'RINGING') continue;
        const createdMs = tsToMillis(call.createdAt) || tsToMillis(call.updatedAt) || Date.now();
        if (Date.now() - createdMs > 75_000) continue;
        if (this.handledCalls.has(call.callId) || this.cancelledCalls.has(call.callId)) continue;
        if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) continue;

        this.handledCalls.add(call.callId);
        const isVideo =
          typeof call.isVideo === 'boolean' ? call.isVideo : /\bm=video\b/i.test(call.offerSdp || '');
        this.emit({
          callId: call.callId,
          chatId: call.chatId || '',
          peerUid: call.callerUid,
          peerName: call.callerName || 'Connectro User',
          peerUsername: call.callerUsername || '',
          peerAvatar: call.callerAvatar || '',
          peerVerified: Boolean(call.callerVerified),
          isIncoming: true,
          isVideo,
          isVideoOn: isVideo,
          hasLocalVideo: false,
          hasRemoteVideo: false,
          streamRevision: 0,
          facingMode: 'user',
          status: 'RINGING',
          offerSdp: call.offerSdp || '',
          startedAtMs: Date.now(),
          connectedAtMs: null,
          isMuted: false,
          isSpeakerMuted: false,
          isMinimized: true,
          networkQuality: null,
          errorMessage: null
        });
        this.startRingtone();
        this.attachSignaling(call.callId, myUid, true);
        this.startRingTimeout(call.callId, false);
        this.showBrowserCallNotification(call, isVideo);
        break;
      }
    });
  }

  stopObservingIncoming(): void {
    if (typeof window !== 'undefined') {
      window.removeEventListener('pagehide', this.unloadHandler);
      window.removeEventListener('beforeunload', this.unloadHandler);
    }
    this.incomingUnsub?.();
    this.incomingUnsub = null;
    if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) {
      this.endCall();
    } else {
      this.cleanup();
    }
  }

  async startOutgoingCall(
    currentUser: UserProfile,
    targetUser: UserProfile,
    chatId = '',
    isVideo = false
  ): Promise<void> {
    if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) {
      this.emit({ ...this.state, isMinimized: false });
      return;
    }
    this.cleanup();
    const resolvedChatId =
      chatId ||
      (() => {
        const s = [currentUser.uid, targetUser.uid].sort();
        return `dm_${s[0].slice(0, 40)}_${s[1].slice(0, 40)}`;
      })();
    const callId = `call_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
    this.handledCalls.add(callId);

    this.emit({
      callId,
      chatId: resolvedChatId,
      peerUid: targetUser.uid,
      peerName: targetUser.displayName || 'Connectro User',
      peerUsername: targetUser.username || '',
      peerAvatar: targetUser.avatarData || '',
      peerVerified: targetUser.verified,
      isIncoming: false,
      isVideo,
      isVideoOn: isVideo,
      hasLocalVideo: false,
      hasRemoteVideo: false,
      streamRevision: 0,
      facingMode: 'user',
      status: 'RINGING',
      offerSdp: '',
      startedAtMs: Date.now(),
      connectedAtMs: null,
      isMuted: false,
      isSpeakerMuted: false,
      isMinimized: false,
      networkQuality: null,
      errorMessage: null
    });

    this.unlockRemoteAudioElement();

    try {
      enableNetwork(db).catch(() => {});
      await this.initPeerConnection(callId, currentUser.uid, isVideo);
      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        this.cleanup();
        return;
      }
      const offer = await this.pc!.createOffer({
        offerToReceiveAudio: true,
        offerToReceiveVideo: isVideo
      });
      const tunedOfferSdp = this.tuneAudioSdp(offer.sdp || '');
      await this.pc!.setLocalDescription({ type: 'offer', sdp: tunedOfferSdp });

      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        this.cleanup();
        return;
      }

      const trimmedOffer = tunedOfferSdp.slice(0, 29_500);
      this.lastAppliedOfferSdp = trimmedOffer;
      const payload: Record<string, unknown> = {
        callId,
        chatId: resolvedChatId,
        callerUid: currentUser.uid,
        callerName: (currentUser.displayName || 'Connectro User').slice(0, 80),
        callerUsername: (currentUser.username || '').slice(0, 30),
        callerVerified: currentUser.verified,
        calleeUid: targetUser.uid,
        calleeName: (targetUser.displayName || 'Connectro User').slice(0, 80),
        calleeUsername: (targetUser.username || '').slice(0, 30),
        calleeVerified: targetUser.verified,
        memberUids: [currentUser.uid, targetUser.uid],
        isVideo,
        status: 'RINGING',
        offerSdp: trimmedOffer,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (currentUser.avatarData) payload.callerAvatar = currentUser.avatarData.slice(0, 160_000);
      if (targetUser.avatarData) payload.calleeAvatar = targetUser.avatarData.slice(0, 160_000);

      await setDoc(doc(db, 'calls', callId), payload);
      this.flushPendingOutgoingCandidates(callId, currentUser.uid);
      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        updateDoc(doc(db, 'calls', callId), {
          status: 'ENDED',
          durationSec: 0,
          updatedAt: serverTimestamp()
        }).catch(() => {});
        this.cleanup();
        return;
      }

      this.registerNetworkWatcher(callId);
      this.attachSignaling(callId, currentUser.uid, false);
      this.startRingTimeout(callId, true);
      this.startOutgoingTone('ringing');
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Microphone or camera setup failed';
      if (this.state) this.emit({ ...this.state, errorMessage: msg });
      setTimeout(() => {
        if (this.state?.callId === callId) this.cleanup();
      }, 1800);
    }
  }

  async acceptIncomingCall(): Promise<void> {
    const s = this.state;
    const myUid = auth.currentUser?.uid;
    if (!s || !myUid || !s.isIncoming || s.status !== 'RINGING') return;
    this.stopRingtone();
    this.closeCallNotification(s.callId);
    if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);

    this.unlockRemoteAudioElement();
    this.callDocCreatedOnServer = true;
    this.pendingOutgoingCandidates = [];
    this.emit({ ...s, status: 'ACCEPTED', isMinimized: false, errorMessage: null });

    try {
      enableNetwork(db).catch(() => {});
      await this.initPeerConnection(s.callId, myUid, s.isVideo);
      if (this.cancelledCalls.has(s.callId) || this.state?.callId !== s.callId || !this.pc) {
        this.cleanup();
        return;
      }
      this.lastAppliedOfferSdp = s.offerSdp;
      await this.pc.setRemoteDescription({ type: 'offer', sdp: s.offerSdp });
      this.remoteDescriptionReady = true;
      await this.flushPendingCandidates();

      const answer = await this.pc.createAnswer();
      const tunedAnswerSdp = this.tuneAudioSdp(answer.sdp || '');
      await this.pc.setLocalDescription({ type: 'answer', sdp: tunedAnswerSdp });

      if (this.cancelledCalls.has(s.callId) || this.state?.callId !== s.callId) {
        this.cleanup();
        return;
      }

      const trimmedAnswer = tunedAnswerSdp.slice(0, 29_500);
      this.lastAppliedAnswerSdp = trimmedAnswer;
      this.registerNetworkWatcher(s.callId);
      await updateDoc(doc(db, 'calls', s.callId), {
        status: 'ACCEPTED',
        answerSdp: trimmedAnswer,
        updatedAt: serverTimestamp()
      });
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Failed to answer call';
      if (this.state) this.emit({ ...this.state, errorMessage: msg });
    }
  }

  declineIncomingCall(): void {
    const s = this.state;
    if (!s) return;
    const ringSec = Math.min(3600, Math.max(0, Math.round((Date.now() - s.startedAtMs) / 1000)));
    this.cancelledCalls.add(s.callId);
    this.cleanup();
    this.pushTerminalStatus(s.callId, 'DECLINED', 0);
    void logCallToInbox({
      callId: s.callId,
      chatId: s.chatId,
      peerUid: s.peerUid,
      isVideo: s.isVideo,
      status: 'DECLINED',
      durationSec: 0,
      ringDurationSec: ringSec
    });
  }

  endCall(): void {
    const s = this.state;
    if (!s) return;
    const nextStatus = s.status === 'RINGING' && s.isIncoming ? 'DECLINED' : 'ENDED';
    const now = Date.now();
    const durationSec = s.connectedAtMs
      ? Math.min(86_400, Math.max(0, Math.round((now - s.connectedAtMs) / 1000)))
      : 0;
    const ringSec = s.connectedAtMs
      ? 0
      : Math.min(3600, Math.max(0, Math.round((now - s.startedAtMs) / 1000)));
    this.cancelledCalls.add(s.callId);
    // Synchronously close UI, PeerConnection, camera & mic immediately so hanging up never hangs
    this.cleanup();
    this.pushTerminalStatus(s.callId, nextStatus, durationSec);
    if (!s.isIncoming || s.connectedAtMs || nextStatus === 'DECLINED') {
      void logCallToInbox({
        callId: s.callId,
        chatId: s.chatId,
        peerUid: s.peerUid,
        isVideo: s.isVideo,
        status: nextStatus,
        durationSec,
        ringDurationSec: ringSec
      });
    }
  }

  private pushTerminalStatus(callId: string, nextStatus: 'DECLINED' | 'ENDED', durationSec: number): void {
    const ref = doc(db, 'calls', callId);
    const payload = { status: nextStatus, durationSec, updatedAt: serverTimestamp() };
    updateDoc(ref, payload).catch(() => {
      window.setTimeout(() => {
        updateDoc(ref, { status: nextStatus, durationSec, updatedAt: serverTimestamp() }).catch(() => {});
      }, 450);
    });
  }

  toggleMute(): void {
    if (!this.state) return;
    const muted = !this.state.isMuted;
    this.localStream?.getAudioTracks().forEach((t) => {
      t.enabled = !muted;
    });
    this.emit({ ...this.state, isMuted: muted });
  }

  toggleSpeakerMute(): void {
    if (!this.state) return;
    const spMuted = !this.state.isSpeakerMuted;
    if (this.remoteAudio) this.remoteAudio.muted = spMuted;
    this.emit({ ...this.state, isSpeakerMuted: spMuted });
  }

  getLocalStream(): MediaStream | null {
    return this.localStream;
  }

  getRemoteStream(): MediaStream | null {
    return this.remoteStream;
  }

  toggleVideo(enabled?: boolean): void {
    if (!this.state || !this.state.isVideo) return;
    const next = typeof enabled === 'boolean' ? enabled : !this.state.isVideoOn;
    if (this.localStream) {
      this.localStream.getVideoTracks().forEach((t) => {
        t.enabled = next;
      });
    }
    this.emit({
      ...this.state,
      isVideoOn: next,
      streamRevision: this.state.streamRevision + 1
    });
  }

  async switchCamera(): Promise<void> {
    if (!this.state || !this.state.isVideo || !this.pc) return;
    const nextFacing: 'user' | 'environment' =
      this.facingMode === 'user' ? 'environment' : 'user';
    try {
      const lowData = this.isLowDataNetwork();
      const camStream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: { ideal: nextFacing },
          width: { ideal: lowData ? 854 : 1280, min: 480 },
          height: { ideal: lowData ? 480 : 720, min: 360 },
          frameRate: { ideal: lowData ? 24 : 30, min: 15 }
        },
        audio: false
      });
      const newTrack = camStream.getVideoTracks()[0];
      if (!newTrack) return;
      newTrack.enabled = this.state.isVideoOn;

      const sender = this.pc.getSenders().find((s) => s.track?.kind === 'video');
      if (sender) {
        await sender.replaceTrack(newTrack);
        await this.tuneVideoSender(sender);
      } else if (this.localStream) {
        const added = this.pc.addTrack(newTrack, this.localStream);
        await this.tuneVideoSender(added);
      }

      const oldAudioTracks = this.localStream ? this.localStream.getAudioTracks() : [];
      if (this.localStream) {
        this.localStream.getVideoTracks().forEach((oldTrack) => {
          try {
            oldTrack.stop();
          } catch {}
        });
      }
      this.localStream = new MediaStream([...oldAudioTracks, newTrack]);

      this.facingMode = nextFacing;
      if (this.state) {
        this.emit({
          ...this.state,
          facingMode: nextFacing,
          hasLocalVideo: true,
          streamRevision: this.state.streamRevision + 1
        });
      }
    } catch {}
  }

  setMinimized(minimized: boolean): void {
    if (!this.state) return;
    this.emit({ ...this.state, isMinimized: minimized });
  }

  private isLowDataNetwork(): boolean {
    if (typeof navigator === 'undefined') return false;
    const conn = (navigator as unknown as {
      connection?: { saveData?: boolean; effectiveType?: string };
    }).connection;
    if (!conn) return false;
    return Boolean(
      conn.saveData ||
      conn.effectiveType === 'slow-2g' ||
      conn.effectiveType === '2g' ||
      conn.effectiveType === '3g'
    );
  }

  private tuneAudioSdp(sdp: string): string {
    if (!sdp) return sdp;
    try {
      const lines = sdp.split('\r\n');
      let opusPayload = '';
      for (const line of lines) {
        if (line.startsWith('a=rtpmap:') && /opus\/48000/i.test(line)) {
          opusPayload = line.slice('a=rtpmap:'.length).split(' ')[0].trim();
          break;
        }
      }
      if (!opusPayload) return sdp;
      const fmtpPrefix = `a=fmtp:${opusPayload} `;
      let updated = false;
      for (let i = 0; i < lines.length; i++) {
        if (lines[i].startsWith(fmtpPrefix)) {
          let params = lines[i].slice(fmtpPrefix.length);
          if (!params.includes('useinbandfec')) params += ';useinbandfec=1';
          if (!params.includes('usedtx')) params += ';usedtx=0';
          if (!params.includes('maxaveragebitrate')) params += ';maxaveragebitrate=48000';
          lines[i] = `${fmtpPrefix}${params}`;
          updated = true;
          break;
        }
      }
      if (!updated) {
        const idx = lines.findIndex((l) => l.startsWith(`a=rtpmap:${opusPayload} `));
        if (idx >= 0) {
          lines.splice(
            idx + 1,
            0,
            `a=fmtp:${opusPayload} minptime=10;useinbandfec=1;usedtx=0;maxaveragebitrate=48000`
          );
        }
      }
      return lines.join('\r\n');
    } catch {
      return sdp;
    }
  }

  private async acquireLocalMedia(isVideo: boolean): Promise<{
    stream: MediaStream;
    needsRecvOnlyVideoTransceiver: boolean;
  }> {
    const audioConstraints: MediaTrackConstraints = {
      echoCancellation: true,
      noiseSuppression: true,
      autoGainControl: true
    };
    if (!isVideo) {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: audioConstraints,
        video: false
      });
      return { stream, needsRecvOnlyVideoTransceiver: false };
    }

    const lowData = this.isLowDataNetwork();
    // Cap WiFi to 720p and mobile/low-data to 480p so keyframes never stall across LTE CGNAT/TURN
    const videoProfiles: MediaTrackConstraints[] = lowData
      ? [
          {
            facingMode: { ideal: 'user' },
            width: { ideal: 854, min: 480 },
            height: { ideal: 480, min: 360 },
            frameRate: { ideal: 24, min: 15 }
          }
        ]
      : [
          {
            facingMode: { ideal: 'user' },
            width: { ideal: 1280, min: 640 },
            height: { ideal: 720, min: 360 },
            frameRate: { ideal: 30, min: 15 }
          },
          {
            facingMode: { ideal: 'user' },
            width: { ideal: 854 },
            height: { ideal: 480 },
            frameRate: { ideal: 24 }
          }
        ];

    for (const profile of videoProfiles) {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          audio: audioConstraints,
          video: profile
        });
        return { stream, needsRecvOnlyVideoTransceiver: false };
      } catch {}
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: audioConstraints,
        video: true
      });
      return { stream, needsRecvOnlyVideoTransceiver: false };
    } catch {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: audioConstraints,
        video: false
      });
      return { stream, needsRecvOnlyVideoTransceiver: true };
    }
  }

  private async tuneAudioSender(sender: RTCRtpSender): Promise<void> {
    try {
      const params = sender.getParameters();
      if (!params.encodings || params.encodings.length === 0) {
        params.encodings = [{}];
      }
      params.encodings.forEach((enc) => {
        enc.maxBitrate = 48_000;
      });
      await sender.setParameters(params);
    } catch {}
  }

  private async tuneVideoSender(sender: RTCRtpSender): Promise<void> {
    try {
      const lowData = this.isLowDataNetwork();
      const params = sender.getParameters();
      if (!params.encodings || params.encodings.length === 0) {
        params.encodings = [{}];
      }
      params.degradationPreference = lowData ? 'maintain-framerate' : 'balanced';
      params.encodings.forEach((enc) => {
        enc.maxBitrate = lowData ? 550_000 : 1_250_000;
        enc.maxFramerate = lowData ? 24 : 30;
      });
      await sender.setParameters(params);
    } catch {}
  }

  private async initPeerConnection(callId: string, myUid: string, isVideo: boolean): Promise<void> {
    // IMPORTANT: Do NOT wipe this.pendingRemoteCandidates here!
    // Early ICE candidates from caller can arrive while callee is still ringing before acceptIncomingCall() runs.
    this.remoteDescriptionReady = false;
    this.facingMode = 'user';
    this.remoteStream = new MediaStream();

    const [{ stream, needsRecvOnlyVideoTransceiver }, iceConfig] = await Promise.all([
      this.acquireLocalMedia(isVideo),
      resolveIceServers()
    ]);
    this.localStream = stream;
    this.hasTurnRelay = iceConfig.hasTurnRelay;

    const rtcConfig: RTCConfiguration = {
      iceServers: iceConfig.iceServers,
      iceTransportPolicy: iceConfig.forceRelay ? 'relay' : 'all',
      bundlePolicy: 'max-bundle',
      rtcpMuxPolicy: 'require',
      iceCandidatePoolSize: 10
    };
    this.rtcConfig = rtcConfig;
    const pc = new RTCPeerConnection(rtcConfig);
    this.pc = pc;

    this.localStream.getTracks().forEach((track) => {
      const sender = pc.addTrack(track, this.localStream!);
      if (track.kind === 'video') {
        this.tuneVideoSender(sender);
      } else if (track.kind === 'audio') {
        this.tuneAudioSender(sender);
      }
    });
    if (needsRecvOnlyVideoTransceiver && !this.state?.isIncoming) {
      pc.addTransceiver('video', { direction: 'recvonly' });
    }

    if (this.state) {
      const videoTracks = this.localStream.getVideoTracks();
      this.emit({
        ...this.state,
        hasLocalVideo: videoTracks.length > 0,
        isVideoOn: videoTracks.length > 0 && videoTracks.some((t) => t.enabled),
        streamRevision: this.state.streamRevision + 1
      });
    }

    pc.ontrack = (event) => {
      const existingTracks = this.remoteStream ? [...this.remoteStream.getTracks()] : [];
      const incomingTracks =
        event.streams && event.streams[0]
          ? event.streams[0].getTracks()
          : event.track
          ? [event.track]
          : [];

      for (const track of incomingTracks) {
        if (!existingTracks.some((t) => t.id === track.id)) {
          existingTracks.push(track);
          track.onunmute = () => {
            if (this.state) {
              this.emit({
                ...this.state,
                hasRemoteVideo: existingTracks.some((t) => t.kind === 'video' && t.readyState === 'live'),
                streamRevision: this.state.streamRevision + 1
              });
            }
          };
          track.onended = () => {
            if (this.state) {
              this.emit({
                ...this.state,
                hasRemoteVideo: existingTracks.some((t) => t.kind === 'video' && t.readyState === 'live'),
                streamRevision: this.state.streamRevision + 1
              });
            }
          };
        }
      }

      // Create a fresh MediaStream instance so <video>.srcObject always picks up newly added tracks!
      const freshRemote = new MediaStream(existingTracks);
      this.remoteStream = freshRemote;

      if (!this.remoteAudio) {
        this.remoteAudio = new Audio();
        this.remoteAudio.autoplay = true;
        this.remoteAudio.setAttribute('playsinline', 'true');
      }
      this.remoteAudio.srcObject = freshRemote;
      this.remoteAudio.muted = Boolean(this.state?.isSpeakerMuted);
      this.remoteAudio.play().catch(() => {});

      if (this.state) {
        this.emit({
          ...this.state,
          hasRemoteVideo: freshRemote.getVideoTracks().length > 0,
          streamRevision: this.state.streamRevision + 1
        });
      }
    };

    pc.onicecandidate = (event) => {
      if (!event.candidate || this.cancelledCalls.has(callId)) return;
      const init: RTCIceCandidateInit = {
        sdpMid: (event.candidate.sdpMid || '0').slice(0, 64),
        sdpMLineIndex: Math.min(32, Math.max(0, event.candidate.sdpMLineIndex ?? 0)),
        candidate: event.candidate.candidate.slice(0, 2000)
      };
      if (!this.callDocCreatedOnServer && !this.state?.isIncoming) {
        this.pendingOutgoingCandidates.push(init);
        return;
      }
      this.writeOutgoingCandidate(callId, myUid, init);
    };

    pc.oniceconnectionstatechange = () => {
      if (!this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;
      if (pc.iceConnectionState === 'new' || pc.iceConnectionState === 'checking') {
        this.scheduleCheckingRestart(callId);
      } else if (pc.iceConnectionState === 'connected' || pc.iceConnectionState === 'completed') {
        this.clearCheckingTimer();
        this.clearDisconnectRestartTimer();
        this.iceRestartAttempts = 0;
        this.markConnected();
      } else if (pc.iceConnectionState === 'disconnected') {
        this.clearCheckingTimer();
        this.emit({
          ...this.state,
          networkQuality: this.state.networkQuality
            ? { ...this.state.networkQuality, level: 'POOR' }
            : { level: 'POOR', rttMs: null, packetLossPct: null, usingRelay: false },
          errorMessage: 'Network unstable, reconnecting...'
        });
        this.scheduleDisconnectRestart(callId);
      } else if (pc.iceConnectionState === 'failed') {
        this.clearCheckingTimer();
        this.clearDisconnectRestartTimer();
        const poorQuality: NetworkQualityStats = this.state.networkQuality
          ? { ...this.state.networkQuality, level: 'POOR' }
          : { level: 'POOR', rttMs: null, packetLossPct: null, usingRelay: false };
        if (this.iceRestartAttempts < 5) {
          this.iceRestartAttempts += 1;
          if (this.iceRestartAttempts >= 2 && this.hasTurnRelay && this.rtcConfig) {
            try {
              this.rtcConfig = { ...this.rtcConfig, iceTransportPolicy: 'relay' };
              pc.setConfiguration(this.rtcConfig);
            } catch {}
          }
          this.emit({
            ...this.state,
            networkQuality: poorQuality,
            errorMessage: this.hasTurnRelay
              ? 'Switching to relay network...'
              : 'Retrying cross-network route...'
          });
          void this.triggerIceRestart(callId);
        } else {
          this.emit({
            ...this.state,
            networkQuality: poorQuality,
            errorMessage: this.hasTurnRelay
              ? 'Network unreachable. Check internet connection.'
              : 'Blocked by carrier NAT. Configure TURN relay in Admin Dashboard.'
          });
        }
      } else if (pc.iceConnectionState === 'closed') {
        this.clearCheckingTimer();
        this.clearDisconnectRestartTimer();
        this.endCall();
      }
    };

    pc.onconnectionstatechange = () => {
      if (!this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;
      if (pc.connectionState === 'connected') {
        this.clearCheckingTimer();
        this.clearDisconnectRestartTimer();
        this.iceRestartAttempts = 0;
        this.markConnected();
      } else if (pc.connectionState === 'failed') {
        this.clearCheckingTimer();
        if (this.iceRestartAttempts < 5) {
          this.iceRestartAttempts += 1;
          void this.triggerIceRestart(callId);
        }
      } else if (pc.connectionState === 'closed') {
        this.clearCheckingTimer();
        this.clearDisconnectRestartTimer();
        this.endCall();
      }
    };
  }

  private clearCheckingTimer(): void {
    if (this.checkingTimerId !== null) {
      window.clearTimeout(this.checkingTimerId);
      this.checkingTimerId = null;
    }
  }

  private scheduleCheckingRestart(callId: string): void {
    this.clearCheckingTimer();
    this.checkingTimerId = window.setTimeout(() => {
      if (!this.pc || !this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) {
        return;
      }
      if (this.pc.iceConnectionState === 'new' || this.pc.iceConnectionState === 'checking') {
        if (this.iceRestartAttempts < 5) {
          this.iceRestartAttempts += 1;
          if (this.iceRestartAttempts >= 2 && this.hasTurnRelay && this.rtcConfig) {
            try {
              this.rtcConfig = { ...this.rtcConfig, iceTransportPolicy: 'relay' };
              this.pc.setConfiguration(this.rtcConfig);
            } catch {}
          }
          this.emit({
            ...this.state,
            errorMessage: this.hasTurnRelay
              ? 'Cross-network route slow, switching relay...'
              : 'Retrying cross-network route...'
          });
          void this.triggerIceRestart(callId);
        }
      }
    }, 6_500);
  }

  private clearDisconnectRestartTimer(): void {
    if (this.disconnectRestartTimerId !== null) {
      window.clearTimeout(this.disconnectRestartTimerId);
      this.disconnectRestartTimerId = null;
    }
  }

  private scheduleDisconnectRestart(callId: string): void {
    this.clearDisconnectRestartTimer();
    this.disconnectRestartTimerId = window.setTimeout(() => {
      if (!this.pc || !this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) {
        return;
      }
      if (this.pc.iceConnectionState === 'disconnected' || this.pc.iceConnectionState === 'failed') {
        if (this.iceRestartAttempts < 5) {
          this.iceRestartAttempts += 1;
          void this.triggerIceRestart(callId);
        }
      }
    }, 3_200);
  }

  private writeOutgoingCandidate(callId: string, myUid: string, init: RTCIceCandidateInit): void {
    const candId = `ice_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    setDoc(doc(db, 'calls', callId, 'candidates', candId), {
      senderUid: myUid,
      sdpMid: String(init.sdpMid || '0').slice(0, 64),
      sdpMLineIndex: Math.min(32, Math.max(0, Number(init.sdpMLineIndex ?? 0))),
      candidate: String(init.candidate || '').slice(0, 2000),
      createdAt: serverTimestamp()
    }).catch(() => {});
  }

  private flushPendingOutgoingCandidates(callId: string, myUid: string): void {
    this.callDocCreatedOnServer = true;
    const queued = [...this.pendingOutgoingCandidates];
    this.pendingOutgoingCandidates = [];
    for (const c of queued) {
      this.writeOutgoingCandidate(callId, myUid, c);
    }
  }

  private registerNetworkWatcher(callId: string): void {
    this.networkWatchCleanup?.();
    if (typeof window === 'undefined') return;
    const onNetEvent = () => {
      enableNetwork(db).catch(() => {});
      window.setTimeout(() => {
        if (
          this.state &&
          this.state.callId === callId &&
          this.state.status === 'ACCEPTED' &&
          !this.cancelledCalls.has(callId)
        ) {
          this.emit({ ...this.state, errorMessage: 'Network switched, reconnecting...' });
          void this.triggerIceRestart(callId);
        }
      }, 700);
    };
    window.addEventListener('online', onNetEvent);
    const conn = (navigator as unknown as {
      connection?: {
        addEventListener?: (t: string, cb: () => void) => void;
        removeEventListener?: (t: string, cb: () => void) => void;
      };
    }).connection;
    conn?.addEventListener?.('change', onNetEvent);
    this.networkWatchCleanup = () => {
      window.removeEventListener('online', onNetEvent);
      conn?.removeEventListener?.('change', onNetEvent);
    };
  }

  private async triggerIceRestart(callId: string): Promise<void> {
    if (
      !this.pc ||
      !this.state ||
      this.state.callId !== callId ||
      this.state.status !== 'ACCEPTED' ||
      this.cancelledCalls.has(callId)
    ) {
      return;
    }
    const now = Date.now();
    if (now - this.lastIceRestartMs < 4_000) return;
    this.lastIceRestartMs = now;

    enableNetwork(db).catch(() => {});
    if (!this.hasTurnRelay) {
      invalidateIceCache();
    }

    if (this.state.isIncoming) {
      try {
        await updateDoc(doc(db, 'calls', callId), {
          iceRestartNonce: `req_${Date.now()}`,
          updatedAt: serverTimestamp()
        });
      } catch {}
      return;
    }

    try {
      const offer = await this.pc.createOffer({
        iceRestart: true,
        offerToReceiveAudio: true,
        offerToReceiveVideo: this.state.isVideo
      });
      const tunedSdp = this.tuneAudioSdp(offer.sdp || '');
      await this.pc.setLocalDescription({ type: 'offer', sdp: tunedSdp });
      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) return;
      const trimmed = tunedSdp.slice(0, 29_500);
      this.lastAppliedOfferSdp = trimmed;
      await updateDoc(doc(db, 'calls', callId), {
        offerSdp: trimmed,
        updatedAt: serverTimestamp()
      });
    } catch {}
  }

  private attachSignaling(callId: string, myUid: string, isIncoming: boolean): void {
    this.callDocUnsub?.();
    let sawDoc = false;
    this.callDocUnsub = onSnapshot(doc(db, 'calls', callId), async (snap) => {
      if (!snap.exists()) {
        if (sawDoc) {
          this.cancelledCalls.add(callId);
          this.cleanup();
        }
        return;
      }
      sawDoc = true;
      const call = snap.data() as VoiceCall;
      if (call.status === 'ACCEPTED') {
        if (isIncoming && this.state?.status === 'RINGING' && !this.pc) {
          this.cleanup();
          return;
        }
        if (!isIncoming && call.answerSdp && call.answerSdp !== this.lastAppliedAnswerSdp && this.pc) {
          this.lastAppliedAnswerSdp = call.answerSdp;
          this.stopRingtone();
          this.stopOutgoingTone();
          if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);
          if (this.state && this.state.status === 'RINGING') {
            this.emit({ ...this.state, status: 'ACCEPTED', errorMessage: null });
          }
          try {
            await this.pc.setRemoteDescription({ type: 'answer', sdp: call.answerSdp });
            this.remoteDescriptionReady = true;
            await this.flushPendingCandidates();
          } catch {
            this.lastAppliedAnswerSdp = '';
          }
        } else if (!isIncoming && call.iceRestartNonce && call.iceRestartNonce !== this.lastHandledRestartNonce && this.pc) {
          this.lastHandledRestartNonce = call.iceRestartNonce;
          void this.triggerIceRestart(callId);
        } else if (isIncoming && call.offerSdp && call.offerSdp !== this.lastAppliedOfferSdp && this.pc) {
          // Caller initiated ICE restart renegotiation -> update remote offer and publish new answer
          this.lastAppliedOfferSdp = call.offerSdp;
          try {
            await this.pc.setRemoteDescription({ type: 'offer', sdp: call.offerSdp });
            this.remoteDescriptionReady = true;
            await this.flushPendingCandidates();
            const ans = await this.pc.createAnswer();
            const tuned = this.tuneAudioSdp(ans.sdp || '');
            await this.pc.setLocalDescription({ type: 'answer', sdp: tuned });
            const trimmed = tuned.slice(0, 29_500);
            this.lastAppliedAnswerSdp = trimmed;
            await updateDoc(doc(db, 'calls', callId), {
              answerSdp: trimmed,
              updatedAt: serverTimestamp()
            });
          } catch {
            this.lastAppliedOfferSdp = '';
          }
        }
      } else if (call.status === 'DECLINED' || call.status === 'ENDED' || call.status === 'MISSED') {
        this.cancelledCalls.add(callId);
        this.cleanup();
      }
    });

    this.candidatesUnsub?.();
    this.candidatesUnsub = onSnapshot(collection(db, 'calls', callId, 'candidates'), async (snap) => {
      for (const d of snap.docs) {
        if (this.seenCandidates.has(d.id)) continue;
        this.seenCandidates.add(d.id);
        const c = d.data();
        if (!c.senderUid || c.senderUid === myUid || !c.candidate) continue;
        const init: RTCIceCandidateInit = {
          sdpMid: String(c.sdpMid || '0'),
          sdpMLineIndex: Number(c.sdpMLineIndex ?? 0),
          candidate: String(c.candidate)
        };
        if (this.pc && this.remoteDescriptionReady) {
          await this.pc.addIceCandidate(init).catch(() => {});
        } else {
          this.pendingRemoteCandidates.push(init);
        }
      }
    });
  }

  private async flushPendingCandidates(): Promise<void> {
    if (!this.pc) return;
    const queued = [...this.pendingRemoteCandidates];
    this.pendingRemoteCandidates = [];
    for (const c of queued) {
      await this.pc.addIceCandidate(c).catch(() => {});
    }
  }

  private markConnected(): void {
    if (this.state) {
      this.stopOutgoingTone();
      if (!this.state.connectedAtMs || this.state.errorMessage) {
        this.emit({
          ...this.state,
          status: 'ACCEPTED',
          connectedAtMs: this.state.connectedAtMs ?? Date.now(),
          errorMessage: null
        });
      }
      if (this.statsIntervalId === null) {
        this.startStatsPolling(this.state.callId);
      }
    }
  }

  private startStatsPolling(callId: string): void {
    this.stopStatsPolling();
    if (typeof window === 'undefined') return;
    this.statsInitialTimeoutId = window.setTimeout(() => {
      void this.sampleNetworkStats(callId);
    }, 600);
    this.statsIntervalId = window.setInterval(() => {
      void this.sampleNetworkStats(callId);
    }, 2000);
  }

  private stopStatsPolling(): void {
    if (this.statsInitialTimeoutId !== null) {
      window.clearTimeout(this.statsInitialTimeoutId);
      this.statsInitialTimeoutId = null;
    }
    if (this.statsIntervalId !== null) {
      window.clearInterval(this.statsIntervalId);
      this.statsIntervalId = null;
    }
    this.prevInboundLost = 0;
    this.prevInboundReceived = 0;
  }

  private async sampleNetworkStats(callId: string): Promise<void> {
    const pc = this.pc;
    if (!pc || !this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;
    try {
      const stats = await pc.getStats();
      if (!this.pc || !this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;

      const allReports: Array<Record<string, unknown>> = [];
      stats.forEach((raw) => {
        allReports.push(raw as unknown as Record<string, unknown>);
      });

      const localCandidates = new Map<string, { candidateType?: string }>();
      let nominatedPair: {
        currentRoundTripTime?: number;
        localCandidateId?: string;
        state?: string;
        nominated?: boolean;
      } | null = null;
      let fallbackSucceededPair: {
        currentRoundTripTime?: number;
        localCandidateId?: string;
      } | null = null;
      const remoteInboundRtts: number[] = [];
      const remoteInboundLossPcts: number[] = [];
      let totalInboundLost = 0;
      let totalInboundReceived = 0;
      let sawInbound = false;

      for (const report of allReports) {
        const type = report.type;
        if (type === 'local-candidate' && typeof report.id === 'string') {
          localCandidates.set(report.id, {
            candidateType: typeof report.candidateType === 'string' ? report.candidateType : undefined
          });
        } else if (type === 'candidate-pair') {
          const nominated = report.nominated === true;
          const state = typeof report.state === 'string' ? report.state : '';
          const rtt = typeof report.currentRoundTripTime === 'number' ? report.currentRoundTripTime : undefined;
          const localId = typeof report.localCandidateId === 'string' ? report.localCandidateId : undefined;
          if (nominated && (state === 'succeeded' || state === 'in-progress' || rtt !== undefined)) {
            nominatedPair = { currentRoundTripTime: rtt, localCandidateId: localId, state, nominated };
          } else if (state === 'succeeded' && !fallbackSucceededPair) {
            fallbackSucceededPair = { currentRoundTripTime: rtt, localCandidateId: localId };
          }
        } else if (type === 'inbound-rtp') {
          const kind = report.kind ?? report.mediaType;
          if (kind === 'audio' || kind === 'video') {
            sawInbound = true;
            const lost = typeof report.packetsLost === 'number' ? Math.max(0, report.packetsLost) : 0;
            const received = typeof report.packetsReceived === 'number' ? Math.max(0, report.packetsReceived) : 0;
            totalInboundLost += lost;
            totalInboundReceived += received;
          }
        } else if (type === 'remote-inbound-rtp') {
          if (typeof report.roundTripTime === 'number' && Number.isFinite(report.roundTripTime)) {
            remoteInboundRtts.push(report.roundTripTime);
          }
          if (typeof report.fractionLost === 'number' && Number.isFinite(report.fractionLost)) {
            remoteInboundLossPcts.push(report.fractionLost * 100);
          }
        }
      }

      const activePair = nominatedPair ?? fallbackSucceededPair;
      let rttMs: number | null = null;
      if (activePair?.currentRoundTripTime !== undefined && Number.isFinite(activePair.currentRoundTripTime)) {
        rttMs = Math.max(1, Math.round(activePair.currentRoundTripTime * 1000));
      } else if (remoteInboundRtts.length > 0) {
        const avgRttSec = remoteInboundRtts.reduce((a, b) => a + b, 0) / remoteInboundRtts.length;
        rttMs = Math.max(1, Math.round(avgRttSec * 1000));
      }

      const usingRelay = Boolean(
        activePair?.localCandidateId &&
          localCandidates.get(activePair.localCandidateId)?.candidateType === 'relay'
      );

      let packetLossPct: number | null = null;
      if (sawInbound) {
        const deltaLost = Math.max(0, totalInboundLost - this.prevInboundLost);
        const deltaReceived = Math.max(0, totalInboundReceived - this.prevInboundReceived);
        this.prevInboundLost = totalInboundLost;
        this.prevInboundReceived = totalInboundReceived;
        if (deltaLost + deltaReceived > 0) {
          packetLossPct = Math.min(100, Math.round((deltaLost / (deltaLost + deltaReceived)) * 1000) / 10);
        } else if (this.state.networkQuality?.packetLossPct !== undefined) {
          packetLossPct = this.state.networkQuality.packetLossPct;
        }
      } else if (remoteInboundLossPcts.length > 0) {
        const avgLoss = remoteInboundLossPcts.reduce((a, b) => a + b, 0) / remoteInboundLossPcts.length;
        packetLossPct = Math.min(100, Math.max(0, Math.round(avgLoss * 10) / 10));
      }

      const iceState = pc.iceConnectionState;
      if (
        rttMs === null &&
        packetLossPct === null &&
        !this.state.connectedAtMs &&
        iceState !== 'disconnected' &&
        iceState !== 'failed'
      ) {
        return;
      }

      let level: NetworkQualityLevel;
      if (
        iceState === 'disconnected' ||
        iceState === 'failed' ||
        (rttMs !== null && rttMs >= 350) ||
        (packetLossPct !== null && packetLossPct >= 5)
      ) {
        level = 'POOR';
      } else if ((rttMs !== null && rttMs >= 180) || (packetLossPct !== null && packetLossPct >= 2)) {
        level = 'FAIR';
      } else if ((rttMs !== null && rttMs >= 90) || (packetLossPct !== null && packetLossPct >= 0.5)) {
        level = 'GOOD';
      } else {
        level = 'EXCELLENT';
      }

      const nextQuality: NetworkQualityStats = { level, rttMs, packetLossPct, usingRelay };
      const prev = this.state.networkQuality;
      if (
        prev &&
        prev.level === nextQuality.level &&
        prev.rttMs === nextQuality.rttMs &&
        prev.packetLossPct === nextQuality.packetLossPct &&
        prev.usingRelay === nextQuality.usingRelay
      ) {
        return;
      }
      this.emit({ ...this.state, networkQuality: nextQuality });
    } catch {}
  }

  private startRingTimeout(callId: string, isCaller: boolean): void {
    if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);
    this.ringTimeoutId = window.setTimeout(() => {
      if (this.state?.callId === callId && this.state.status === 'RINGING') {
        const snapshot = this.state;
        if (isCaller) {
          updateDoc(doc(db, 'calls', callId), {
            status: 'MISSED',
            durationSec: 0,
            updatedAt: serverTimestamp()
          }).catch(() => {});
          void logCallToInbox({
            callId,
            chatId: snapshot.chatId,
            peerUid: snapshot.peerUid,
            isVideo: snapshot.isVideo,
            status: 'MISSED',
            durationSec: 0,
            ringDurationSec: 45
          });
        }
        this.cleanup();
      }
    }, 45_000);
  }

  private startRingtone(): void {
    this.stopRingtone();
    const playChime = () => {
      try {
        const AudioCtx =
          window.AudioContext ||
          (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
        if (!this.ringCtx) this.ringCtx = new AudioCtx();
        const ctx = this.ringCtx;
        if (ctx.state === 'suspended') ctx.resume().catch(() => {});
        const now = ctx.currentTime;
        const osc1 = ctx.createOscillator();
        const osc2 = ctx.createOscillator();
        const gain = ctx.createGain();
        osc1.type = 'sine';
        osc2.type = 'sine';
        osc1.frequency.setValueAtTime(523.25, now);
        osc2.frequency.setValueAtTime(659.25, now);
        gain.gain.setValueAtTime(0.001, now);
        gain.gain.exponentialRampToValueAtTime(0.09, now + 0.08);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.65);
        osc1.connect(gain);
        osc2.connect(gain);
        gain.connect(ctx.destination);
        osc1.start(now);
        osc2.start(now);
        osc1.stop(now + 0.68);
        osc2.stop(now + 0.68);
      } catch {}
    };
    playChime();
    this.ringIntervalId = window.setInterval(playChime, 1600);
  }

  private stopRingtone(): void {
    if (this.ringIntervalId) {
      clearInterval(this.ringIntervalId);
      this.ringIntervalId = null;
    }
    try {
      this.ringCtx?.close();
    } catch {}
    this.ringCtx = null;
  }

  private outgoingIntervalId: number | null = null;
  private outgoingCtx: AudioContext | null = null;

  private startOutgoingTone(type: 'ringing' | 'calling' = 'ringing') {
    this.stopOutgoingTone();
    const playTone = () => {
      try {
        const AudioCtx =
          window.AudioContext ||
          (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
        if (!this.outgoingCtx) this.outgoingCtx = new AudioCtx();
        const ctx = this.outgoingCtx;
        if (ctx.state === 'suspended') ctx.resume().catch(() => {});
        const now = ctx.currentTime;
        const osc1 = ctx.createOscillator();
        const osc2 = ctx.createOscillator();
        const gain = ctx.createGain();
        osc1.type = 'sine';
        osc2.type = 'sine';
        if (type === 'ringing') {
          osc1.frequency.setValueAtTime(440, now);
          osc2.frequency.setValueAtTime(480, now);
        } else {
          osc1.frequency.setValueAtTime(350, now);
          osc2.frequency.setValueAtTime(440, now);
        }
        gain.gain.setValueAtTime(0.001, now);
        gain.gain.exponentialRampToValueAtTime(0.06, now + 0.05);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.42);

        osc1.connect(gain);
        osc2.connect(gain);
        gain.connect(ctx.destination);
        osc1.start(now);
        osc2.start(now);
        osc1.stop(now + 0.45);
        osc2.stop(now + 0.45);
      } catch {}
    };
    playTone();
    this.outgoingIntervalId = window.setInterval(playTone, 3200);
  }

  private stopOutgoingTone() {
    if (this.outgoingIntervalId) {
      clearInterval(this.outgoingIntervalId);
      this.outgoingIntervalId = null;
    }
    try {
      this.outgoingCtx?.close();
    } catch {}
    this.outgoingCtx = null;
  }

  private showBrowserCallNotification(call: VoiceCall, isVideo: boolean): void {
    if (this.notifiedCallIds.has(call.callId)) return;
    if (typeof Notification !== 'undefined' && Notification.permission === 'granted' && document.hidden) {
      this.notifiedCallIds.add(call.callId);
      const title = isVideo ? 'Incoming Connectro Video Call' : 'Incoming Connectro Voice Call';
      const opts: NotificationOptions & { renotify?: boolean } = {
        body: `${call.callerName} is ${isVideo ? 'video ' : ''}calling you...`,
        icon: '/assets/img_connectro_icon_fg.jpg',
        tag: `call_${call.callId}`,
        renotify: false,
        requireInteraction: true,
        data: { callId: call.callId, chatId: call.chatId || '', isCall: true }
      };
      if (navigator.serviceWorker?.ready) {
        navigator.serviceWorker.ready
          .then((reg) => reg.showNotification(title, opts))
          .catch(() => {
            try {
              new Notification(title, opts);
            } catch {}
          });
      } else {
        try {
          new Notification(title, opts);
        } catch {}
      }
    }
  }

  private closeCallNotification(callId: string): void {
    if (!callId || typeof navigator === 'undefined') return;
    navigator.serviceWorker?.ready
      ?.then((reg) => reg.getNotifications({ tag: `call_${callId}` }))
      .then((list) => list.forEach((n) => n.close()))
      .catch(() => {});
  }

  private cleanup(): void {
    const closingCallId = this.state?.callId;
    if (closingCallId) {
      this.closeCallNotification(closingCallId);
    }
    this.networkWatchCleanup?.();
    this.networkWatchCleanup = null;
    this.stopStatsPolling();
    this.clearCheckingTimer();
    this.clearDisconnectRestartTimer();
    this.iceRestartAttempts = 0;
    this.lastIceRestartMs = 0;
    this.lastAppliedOfferSdp = '';
    this.lastAppliedAnswerSdp = '';
    this.lastHandledRestartNonce = '';
    this.callDocCreatedOnServer = false;
    this.pendingOutgoingCandidates = [];
    this.rtcConfig = null;
    this.hasTurnRelay = false;
    this.stopRingtone();
    this.stopOutgoingTone();
    if (this.ringTimeoutId) {
      clearTimeout(this.ringTimeoutId);
      this.ringTimeoutId = null;
    }
    this.callDocUnsub?.();
    this.callDocUnsub = null;
    this.candidatesUnsub?.();
    this.candidatesUnsub = null;
    this.seenCandidates.clear();
    this.pendingRemoteCandidates = [];
    this.remoteDescriptionReady = false;
    this.facingMode = 'user';

    try {
      this.localStream?.getTracks().forEach((t) => t.stop());
    } catch {}
    this.localStream = null;
    this.remoteStream = null;
    try {
      this.pc?.close();
    } catch {}
    this.pc = null;
    if (this.remoteAudio) {
      this.remoteAudio.pause();
      this.remoteAudio.srcObject = null;
      this.remoteAudio = null;
    }
    this.emit(null);
  }
}
