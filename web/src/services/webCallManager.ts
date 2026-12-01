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
  { urls: 'stun:stun1.l.google.com:19302' }
];

export class WebCallController {
  private pc: RTCPeerConnection | null = null;
  private localStream: MediaStream | null = null;
  private remoteAudio: HTMLAudioElement | null = null;
  private callDocUnsub: Unsubscribe | null = null;
  private candidatesUnsub: Unsubscribe | null = null;
  private incomingUnsub: Unsubscribe | null = null;
  private seenCandidates = new Set<string>();
  private handledCalls = new Set<string>();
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

  observeIncomingCalls(myUid: string): void {
    this.incomingUnsub?.();
    const q = query(collection(db, 'calls'), where('memberUids', 'array-contains', myUid));
    this.incomingUnsub = onSnapshot(q, (snap) => {
      for (const d of snap.docs) {
        const call = { id: d.id, ...(d.data() || {}) } as VoiceCall;
        if (call.calleeUid !== myUid || call.status !== 'RINGING') continue;
        const createdMs = tsToMillis(call.createdAt) || Date.now();
        if (Date.now() - createdMs > 55_000) continue;
        if (this.handledCalls.has(call.callId)) continue;
        if (this.state && (this.state.status === 'RINGING' || this.state.status === 'ACCEPTED')) continue;

        this.handledCalls.add(call.callId);
        this.emit({
          callId: call.callId,
          chatId: call.chatId || '',
          peerUid: call.callerUid,
          peerName: call.callerName || 'Connectro User',
          peerUsername: call.callerUsername || '',
          peerAvatar: call.callerAvatar || '',
          peerVerified: Boolean(call.callerVerified),
          isIncoming: true,
          status: 'RINGING',
          offerSdp: call.offerSdp || '',
          connectedAtMs: null,
          isMuted: false,
          isSpeakerMuted: false,
          isMinimized: true, // Top floating banner in web browser!
          errorMessage: null
        });
        this.startRingtone();
        this.attachSignaling(call.callId, myUid, true);
        this.startRingTimeout(call.callId, false);
        this.showBrowserCallNotification(call);
        break;
      }
    });
  }

  stopObservingIncoming(): void {
    this.incomingUnsub?.();
    this.incomingUnsub = null;
    this.cleanup();
  }

  async startOutgoingCall(currentUser: UserProfile, targetUser: UserProfile, chatId = ''): Promise<void> {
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
      status: 'RINGING',
      offerSdp: '',
      connectedAtMs: null,
      isMuted: false,
      isSpeakerMuted: false,
      isMinimized: false,
      errorMessage: null
    });

    try {
      await this.initPeerConnection(callId, currentUser.uid);
      const offer = await this.pc!.createOffer({ offerToReceiveAudio: true, offerToReceiveVideo: false });
      await this.pc!.setLocalDescription(offer);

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
        offerSdp: (offer.sdp || '').slice(0, 28_000),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (currentUser.avatarData) payload.callerAvatar = currentUser.avatarData.slice(0, 160_000);
      if (targetUser.avatarData) payload.calleeAvatar = targetUser.avatarData.slice(0, 160_000);

      await setDoc(doc(db, 'calls', callId), payload);
      this.attachSignaling(callId, currentUser.uid, false);
      this.startRingTimeout(callId, true);
      this.startOutgoingTone('ringing');
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Microphone or call setup failed';
      if (this.state) this.emit({ ...this.state, errorMessage: msg });
      setTimeout(() => this.cleanup(), 1800);
    }
  }

  async acceptIncomingCall(): Promise<void> {
    const s = this.state;
    const myUid = auth.currentUser?.uid;
    if (!s || !myUid || !s.isIncoming || s.status !== 'RINGING') return;
    this.stopRingtone();
    if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);

    this.emit({ ...s, status: 'ACCEPTED', isMinimized: false, errorMessage: null });

    try {
      await this.initPeerConnection(s.callId, myUid);
      await this.pc!.setRemoteDescription({ type: 'offer', sdp: s.offerSdp });
      this.remoteDescriptionReady = true;
      await this.flushPendingCandidates();

      const answer = await this.pc!.createAnswer();
      await this.pc!.setLocalDescription(answer);

      await updateDoc(doc(db, 'calls', s.callId), {
        status: 'ACCEPTED',
        answerSdp: (answer.sdp || '').slice(0, 28_000),
        updatedAt: serverTimestamp()
      });
      this.markConnected();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Failed to answer call';
      if (this.state) this.emit({ ...this.state, errorMessage: msg });
    }
  }

  async declineIncomingCall(): Promise<void> {
    const s = this.state;
    this.stopRingtone();
    if (s) {
      await updateDoc(doc(db, 'calls', s.callId), {
        status: 'DECLINED',
        updatedAt: serverTimestamp()
      }).catch(() => {});
    }
    this.cleanup();
  }

  async endCall(): Promise<void> {
    const s = this.state;
    this.stopRingtone();
    if (s) {
      const nextStatus = s.status === 'RINGING' && s.isIncoming ? 'DECLINED' : 'ENDED';
      await updateDoc(doc(db, 'calls', s.callId), {
        status: nextStatus,
        updatedAt: serverTimestamp()
      }).catch(() => {});
    }
    this.cleanup();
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
    if (this.remoteAudio && this.remoteAudio.srcObject instanceof MediaStream) {
      return this.remoteAudio.srcObject;
    }
    return null;
  }

  toggleVideo(enabled: boolean): void {
    if (this.localStream) {
      this.localStream.getVideoTracks().forEach((t) => {
        t.enabled = enabled;
      });
    }
  }

  setMinimized(minimized: boolean): void {
    if (!this.state) return;
    this.emit({ ...this.state, isMinimized: minimized });
  }

  private async initPeerConnection(callId: string, myUid: string): Promise<void> {
    this.remoteDescriptionReady = false;
    this.pendingRemoteCandidates = [];
    this.localStream = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      video: false
    });

    const pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
    this.pc = pc;

    this.localStream.getTracks().forEach((track) => pc.addTrack(track, this.localStream!));

    pc.ontrack = (event) => {
      const [remoteStream] = event.streams;
      if (!this.remoteAudio) {
        this.remoteAudio = new Audio();
        this.remoteAudio.autoplay = true;
      }
      this.remoteAudio.srcObject = remoteStream;
      this.remoteAudio.play().catch(() => {});
    };

    pc.onicecandidate = (event) => {
      if (!event.candidate) return;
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
      if (pc.iceConnectionState === 'connected' || pc.iceConnectionState === 'completed') {
        this.markConnected();
      } else if (pc.iceConnectionState === 'failed' || pc.iceConnectionState === 'closed') {
        this.endCall();
      }
    };
  }

  private attachSignaling(callId: string, myUid: string, isIncoming: boolean): void {
    this.callDocUnsub?.();
    this.callDocUnsub = onSnapshot(doc(db, 'calls', callId), async (snap) => {
      if (!snap.exists()) return;
      const call = snap.data() as VoiceCall;
      if (call.status === 'ACCEPTED') {
        if (!isIncoming && call.answerSdp && this.pc && !this.remoteDescriptionReady) {
          this.stopRingtone();
          if (this.ringTimeoutId) clearTimeout(this.ringTimeoutId);
          try {
            await this.pc.setRemoteDescription({ type: 'answer', sdp: call.answerSdp });
            this.remoteDescriptionReady = true;
            await this.flushPendingCandidates();
            this.markConnected();
          } catch {}
        }
      } else if (call.status === 'DECLINED' || call.status === 'ENDED' || call.status === 'MISSED') {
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
    for (const c of this.pendingRemoteCandidates) {
      await this.pc.addIceCandidate(c).catch(() => {});
    }
    this.pendingRemoteCandidates = [];
  }

  private markConnected(): void {
    if (this.state && !this.state.connectedAtMs) {
      this.stopOutgoingTone();
      this.emit({ ...this.state, status: 'ACCEPTED', connectedAtMs: Date.now() });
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
        const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
        if (!this.ringCtx) this.ringCtx = new AudioCtx();
        const ctx = this.ringCtx;
        const now = ctx.currentTime;
        const osc1 = ctx.createOscillator();
        const osc2 = ctx.createOscillator();
        const gain = ctx.createGain();
        osc1.type = 'sine';
        osc2.type = 'sine';
        osc1.frequency.setValueAtTime(440, now);
        osc2.frequency.setValueAtTime(554.37, now);
        gain.gain.setValueAtTime(0.001, now);
        gain.gain.exponentialRampToValueAtTime(0.08, now + 0.08);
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
        const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
        if (!this.outgoingCtx) this.outgoingCtx = new AudioCtx();
        const ctx = this.outgoingCtx;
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
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.4);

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
    this.outgoingIntervalId = window.setInterval(playTone, 3500);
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

  private showBrowserCallNotification(call: VoiceCall): void {
    if (typeof Notification !== 'undefined' && Notification.permission === 'granted' && document.hidden) {
      try {
        new Notification(`Incoming Connectro Voice Call`, {
          body: `${call.callerName} is calling you...`,
          icon: '/assets/img_connectro_icon_fg.jpg',
          tag: `call_${call.callId}`
        });
      } catch {}
    }
  }

  private cleanup(): void {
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

    try {
      this.localStream?.getTracks().forEach((t) => t.stop());
    } catch {}
    this.localStream = null;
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
