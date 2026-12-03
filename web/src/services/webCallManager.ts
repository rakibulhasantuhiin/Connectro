import {
  collection,
  doc,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Unsubscribe
} from 'firebase/firestore';
import { auth, db } from './firebase';
import { type CallStatus, type UserProfile, type VoiceCall, tsToMillis } from '../types/models';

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
  connectedAtMs: number | null;
  isMuted: boolean;
  isSpeakerMuted: boolean;
  isMinimized: boolean;
  errorMessage: string | null;
}

const ICE_SERVERS: RTCIceServer[] = [
  { urls: 'stun:stun.l.google.com:19302' },
  { urls: 'stun:stun1.l.google.com:19302' },
  { urls: 'stun:stun2.l.google.com:19302' },
  { urls: 'stun:stun.cloudflare.com:3478' },
  { urls: 'stun:openrelay.metered.ca:80' },
  {
    urls: [
      'turn:openrelay.metered.ca:80',
      'turn:openrelay.metered.ca:80?transport=tcp',
      'turn:openrelay.metered.ca:443',
      'turn:openrelay.metered.ca:443?transport=tcp',
      'turns:openrelay.metered.ca:443?transport=tcp'
    ],
    username: 'openrelayproject',
    credential: 'openrelayproject'
  }
];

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
  private ringCtx: AudioContext | null = null;
  private state: WebCallState | null = null;
  private onStateChange: (s: WebCallState | null) => void;
  private pendingRemoteCandidates: RTCIceCandidateInit[] = [];
  private remoteDescriptionReady = false;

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
        const createdMs = tsToMillis(call.createdAt) || Date.now();
        if (Date.now() - createdMs > 55_000) continue;
        if (this.handledCalls.has(call.callId) || this.cancelledCalls.has(call.callId)) continue;
        if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) continue;

        this.handledCalls.add(call.callId);
        const isVideo = /\bm=video\b/i.test(call.offerSdp || '');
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
          connectedAtMs: null,
          isMuted: false,
          isSpeakerMuted: false,
          isMinimized: true,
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
      connectedAtMs: null,
      isMuted: false,
      isSpeakerMuted: false,
      isMinimized: false,
      errorMessage: null
    });

    this.unlockRemoteAudioElement();

    try {
      await this.initPeerConnection(callId, currentUser.uid, isVideo);
      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        this.cleanup();
        return;
      }
      const offer = await this.pc!.createOffer({
        offerToReceiveAudio: true,
        offerToReceiveVideo: isVideo
      });
      await this.pc!.setLocalDescription(offer);

      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        this.cleanup();
        return;
      }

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
        status: 'RINGING',
        offerSdp: (offer.sdp || '').slice(0, 29_500),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (currentUser.avatarData) payload.callerAvatar = currentUser.avatarData.slice(0, 160_000);
      if (targetUser.avatarData) payload.calleeAvatar = targetUser.avatarData.slice(0, 160_000);

      await setDoc(doc(db, 'calls', callId), payload);
      if (this.cancelledCalls.has(callId) || this.state?.callId !== callId) {
        updateDoc(doc(db, 'calls', callId), {
          status: 'ENDED',
          updatedAt: serverTimestamp()
        }).catch(() => {});
        this.cleanup();
        return;
      }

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
    this.emit({ ...s, status: 'ACCEPTED', isMinimized: false, errorMessage: null });

    try {
      await this.initPeerConnection(s.callId, myUid, s.isVideo);
      if (this.cancelledCalls.has(s.callId) || this.state?.callId !== s.callId || !this.pc) {
        this.cleanup();
        return;
      }
      await this.pc.setRemoteDescription({ type: 'offer', sdp: s.offerSdp });
      this.remoteDescriptionReady = true;
      await this.flushPendingCandidates();

      const answer = await this.pc.createAnswer();
      await this.pc.setLocalDescription(answer);

      if (this.cancelledCalls.has(s.callId) || this.state?.callId !== s.callId) {
        this.cleanup();
        return;
      }

      await updateDoc(doc(db, 'calls', s.callId), {
        status: 'ACCEPTED',
        answerSdp: (answer.sdp || '').slice(0, 29_500),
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
    this.cancelledCalls.add(s.callId);
    this.cleanup();
    this.pushTerminalStatus(s.callId, 'DECLINED');
  }

  endCall(): void {
    const s = this.state;
    if (!s) return;
    const nextStatus = s.status === 'RINGING' && s.isIncoming ? 'DECLINED' : 'ENDED';
    this.cancelledCalls.add(s.callId);
    // Synchronously close UI, PeerConnection, camera & mic immediately so hanging up never hangs
    this.cleanup();
    this.pushTerminalStatus(s.callId, nextStatus);
  }

  private pushTerminalStatus(callId: string, nextStatus: 'DECLINED' | 'ENDED'): void {
    const ref = doc(db, 'calls', callId);
    const payload = { status: nextStatus, updatedAt: serverTimestamp() };
    updateDoc(ref, payload).catch(() => {
      window.setTimeout(() => {
        updateDoc(ref, { status: nextStatus, updatedAt: serverTimestamp() }).catch(() => {});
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
      const camStream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: { ideal: nextFacing },
          width: { ideal: 1920, min: 640 },
          height: { ideal: 1080, min: 360 },
          frameRate: { ideal: 30, min: 15 }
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

    // Try Full HD 1080p -> HD 720p -> standard video -> audio-only receive-only fallback
    const videoProfiles: MediaTrackConstraints[] = [
      {
        facingMode: { ideal: 'user' },
        width: { ideal: 1920, min: 640 },
        height: { ideal: 1080, min: 360 },
        frameRate: { ideal: 30, min: 15 }
      },
      {
        facingMode: { ideal: 'user' },
        width: { ideal: 1280 },
        height: { ideal: 720 },
        frameRate: { ideal: 30 }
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

  private async tuneVideoSender(sender: RTCRtpSender): Promise<void> {
    try {
      const params = sender.getParameters();
      if (!params.encodings || params.encodings.length === 0) {
        params.encodings = [{}];
      }
      params.degradationPreference = 'balanced';
      params.encodings.forEach((enc) => {
        enc.maxBitrate = 2_500_000;
        enc.maxFramerate = 30;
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

    const { stream, needsRecvOnlyVideoTransceiver } = await this.acquireLocalMedia(isVideo);
    this.localStream = stream;

    const pc = new RTCPeerConnection({
      iceServers: ICE_SERVERS,
      bundlePolicy: 'max-bundle',
      rtcpMuxPolicy: 'require',
      iceCandidatePoolSize: 8
    });
    this.pc = pc;

    this.localStream.getTracks().forEach((track) => {
      const sender = pc.addTrack(track, this.localStream!);
      if (track.kind === 'video') {
        this.tuneVideoSender(sender);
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
      const candId = `ice_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
      setDoc(doc(db, 'calls', callId, 'candidates', candId), {
        senderUid: myUid,
        sdpMid: (event.candidate.sdpMid || '0').slice(0, 64),
        sdpMLineIndex: Math.min(32, Math.max(0, event.candidate.sdpMLineIndex ?? 0)),
        candidate: event.candidate.candidate.slice(0, 2000),
        createdAt: serverTimestamp()
      }).catch(() => {});
    };

    pc.oniceconnectionstatechange = () => {
      if (!this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;
      if (pc.iceConnectionState === 'connected' || pc.iceConnectionState === 'completed') {
        this.markConnected();
      } else if (pc.iceConnectionState === 'disconnected') {
        this.emit({ ...this.state, errorMessage: 'Network unstable, reconnecting...' });
        try {
          pc.restartIce?.();
        } catch {}
      } else if (pc.iceConnectionState === 'failed') {
        this.emit({ ...this.state, errorMessage: 'Switching to relay network...' });
        try {
          pc.restartIce?.();
        } catch {}
      } else if (pc.iceConnectionState === 'closed') {
        this.endCall();
      }
    };

    pc.onconnectionstatechange = () => {
      if (!this.state || this.state.callId !== callId || this.cancelledCalls.has(callId)) return;
      if (pc.connectionState === 'connected') {
        this.markConnected();
      } else if (pc.connectionState === 'closed') {
        this.endCall();
      }
    };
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
        if (!isIncoming && call.answerSdp && this.pc && !this.remoteDescriptionReady) {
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
          } catch {}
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
    }
  }

  private startRingTimeout(callId: string, isCaller: boolean): void {
    if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);
    this.ringTimeoutId = window.setTimeout(() => {
      if (this.state?.callId === callId && this.state.status === 'RINGING') {
        if (isCaller) {
          updateDoc(doc(db, 'calls', callId), {
            status: 'MISSED',
            updatedAt: serverTimestamp()
          }).catch(() => {});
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
