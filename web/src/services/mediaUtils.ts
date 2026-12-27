export type StoryTextStyle = 'CLASSIC' | 'PILL' | 'TRANSLUCENT' | 'NEON';

export interface StoryTextOverlay {
  id: string;
  text: string;
  color: string;
  style: StoryTextStyle;
  scale: number;
  xFraction: number;
  yFraction: number;
}

export interface StoryStickerOverlay {
  id: string;
  content: string;
  isBadge: boolean;
  badgeColor: string;
  scale: number;
  xFraction: number;
  yFraction: number;
}

export interface EncodedMedia {
  dataUri: string;
  mimeType: string;
  fileName: string;
  sizeBytes: number;
}

function loadImageElement(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error('Failed to load selected image.'));
    img.src = src;
  });
}

function readFileAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('Could not read selected file.'));
    reader.readAsDataURL(file);
  });
}

export async function compressImageToDataUri(
  file: File,
  maxDimension = 1440,
  maxCharLength = 500_000
): Promise<EncodedMedia> {
  const srcUrl = await readFileAsDataUrl(file);
  const img = await loadImageElement(srcUrl);

  let scale = Math.min(maxDimension / Math.max(1, img.width), maxDimension / Math.max(1, img.height), 1);
  let width = Math.max(1, Math.round(img.width * scale));
  let height = Math.max(1, Math.round(img.height * scale));

  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D unsupported');

  let quality = 0.92;
  let dataUri = '';

  for (let attempt = 0; attempt < 8; attempt++) {
    canvas.width = width;
    canvas.height = height;
    ctx.clearRect(0, 0, width, height);
    ctx.drawImage(img, 0, 0, width, height);
    dataUri = canvas.toDataURL('image/jpeg', quality);
    if (dataUri.length <= maxCharLength) break;
    if (quality > 0.64) {
      quality -= 0.08;
    } else {
      width = Math.max(480, Math.round(width * 0.85));
      height = Math.max(480, Math.round(height * 0.85));
    }
  }

  return {
    dataUri,
    mimeType: 'image/jpeg',
    fileName: file.name || 'photo.jpg',
    sizeBytes: Math.round((dataUri.length * 3) / 4)
  };
}

/**
 * Automatically center-crops and resizes any selected image into the exact
 * Connectro profile cover banner aspect ratio (1000x340) under Firestore's limit.
 */
export async function compressCoverPhotoToDataUri(
  file: File,
  targetWidth = 1000,
  targetHeight = 340,
  maxCharLength = 420_000
): Promise<EncodedMedia> {
  const srcUrl = await readFileAsDataUrl(file);
  const img = await loadImageElement(srcUrl);

  const srcW = Math.max(1, img.width);
  const srcH = Math.max(1, img.height);
  const targetRatio = targetWidth / targetHeight;
  const srcRatio = srcW / srcH;

  let sx = 0;
  let sy = 0;
  let sWidth = srcW;
  let sHeight = srcH;

  if (srcRatio > targetRatio) {
    // Source is wider than banner -> crop left/right evenly
    sWidth = srcH * targetRatio;
    sx = (srcW - sWidth) / 2;
  } else {
    // Source is taller than banner -> crop top/bottom slightly favoring upper-center
    sHeight = srcW / targetRatio;
    sy = (srcH - sHeight) * 0.42;
  }

  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D unsupported');

  let w = targetWidth;
  let h = targetHeight;
  let quality = 0.88;
  let dataUri = '';

  for (let attempt = 0; attempt < 8; attempt++) {
    canvas.width = w;
    canvas.height = h;
    ctx.clearRect(0, 0, w, h);
    ctx.drawImage(img, sx, sy, sWidth, sHeight, 0, 0, w, h);
    dataUri = canvas.toDataURL('image/jpeg', quality);
    if (dataUri.length <= maxCharLength) break;
    if (quality > 0.56) {
      quality -= 0.08;
    } else {
      w = Math.max(600, Math.round(w * 0.86));
      h = Math.max(204, Math.round(w / targetRatio));
    }
  }

  return {
    dataUri,
    mimeType: 'image/jpeg',
    fileName: file.name || 'cover.jpg',
    sizeBytes: Math.round((dataUri.length * 3) / 4)
  };
}

export async function renderFullHdStoryWithOverlays(
  file: File,
  textOverlays: StoryTextOverlay[],
  stickerOverlays: StoryStickerOverlay[]
): Promise<string> {
  const srcUrl = await readFileAsDataUrl(file);
  const img = await loadImageElement(srcUrl);

  const maxDim = 1920;
  let scale = Math.min(maxDim / Math.max(1, img.width), maxDim / Math.max(1, img.height), 1);
  let width = Math.max(1, Math.round(img.width * scale));
  let height = Math.max(1, Math.round(img.height * scale));

  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas unavailable');

  const drawScene = (w: number, h: number) => {
    canvas.width = w;
    canvas.height = h;
    ctx.clearRect(0, 0, w, h);
    ctx.drawImage(img, 0, 0, w, h);

    for (const sticker of stickerOverlays) {
      const cx = Math.min(0.95, Math.max(0.05, sticker.xFraction)) * w;
      const cy = Math.min(0.95, Math.max(0.05, sticker.yFraction)) * h;
      if (sticker.isBadge) {
        const fontSize = Math.min(w * 0.14, Math.max(22, w * 0.048 * sticker.scale));
        ctx.save();
        ctx.font = `700 ${fontSize}px Inter, system-ui, sans-serif`;
        const metrics = ctx.measureText(sticker.content);
        const padX = fontSize * 0.65;
        const padY = fontSize * 0.35;
        const boxW = metrics.width + padX * 2;
        const boxH = fontSize + padY * 2;
        ctx.shadowColor = 'rgba(0,0,0,0.42)';
        ctx.shadowBlur = 12;
        ctx.shadowOffsetY = 4;
        ctx.fillStyle = sticker.badgeColor;
        ctx.beginPath();
        ctx.roundRect(cx - boxW / 2, cy - boxH / 2, boxW, boxH, boxH / 2);
        ctx.fill();
        ctx.shadowColor = 'transparent';
        ctx.fillStyle = '#ffffff';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(sticker.content, cx, cy + 1);
        ctx.restore();
      } else {
        const baseSize = Math.min(w * 0.45, Math.max(32, w * 0.14 * sticker.scale));
        ctx.save();
        ctx.font = `${baseSize}px "Apple Color Emoji", "Segoe UI Emoji", "Noto Color Emoji", sans-serif`;
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.shadowColor = 'rgba(0,0,0,0.45)';
        ctx.shadowBlur = 10;
        ctx.fillText(sticker.content, cx, cy);
        ctx.restore();
      }
    }

    for (const overlay of textOverlays) {
      if (!overlay.text.trim()) continue;
      const cx = Math.min(0.94, Math.max(0.06, overlay.xFraction)) * w;
      const cy = Math.min(0.94, Math.max(0.06, overlay.yFraction)) * h;
      const fontSize = Math.min(w * 0.16, Math.max(24, w * 0.056 * overlay.scale));

      ctx.save();
      ctx.font = `700 ${fontSize}px Inter, system-ui, sans-serif`;
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';

      const lines = overlay.text.split('\n');
      const lineHeight = fontSize * 1.24;
      const maxLineW = Math.max(...lines.map((l) => ctx.measureText(l).width), fontSize);
      const blockH = lines.length * lineHeight;

      if (overlay.style === 'PILL' || overlay.style === 'TRANSLUCENT') {
        const padX = fontSize * 0.55;
        const padY = fontSize * 0.28;
        const isLight = overlay.color.toLowerCase() === '#ffffff' || overlay.color.toLowerCase() === '#38bdf8' || overlay.color.toLowerCase() === '#f59e0b';
        ctx.fillStyle =
          overlay.style === 'PILL'
            ? isLight
              ? 'rgba(18, 22, 34, 0.92)'
              : 'rgba(255, 255, 255, 0.95)'
            : 'rgba(10, 14, 24, 0.62)';
        ctx.shadowColor = 'rgba(0,0,0,0.35)';
        ctx.shadowBlur = 12;
        ctx.beginPath();
        ctx.roundRect(
          cx - maxLineW / 2 - padX,
          cy - blockH / 2 - padY,
          maxLineW + padX * 2,
          blockH + padY * 2,
          fontSize * 0.45
        );
        ctx.fill();
        ctx.shadowColor = 'transparent';
      } else if (overlay.style === 'CLASSIC') {
        ctx.shadowColor = 'rgba(0,0,0,0.78)';
        ctx.shadowBlur = 10;
        ctx.shadowOffsetY = 3;
      } else if (overlay.style === 'NEON') {
        ctx.shadowColor = overlay.color;
        ctx.shadowBlur = 24;
      }

      ctx.fillStyle = overlay.color;
      lines.forEach((line, idx) => {
        const yPos = cy - blockH / 2 + lineHeight * (idx + 0.5);
        ctx.fillText(line, cx, yPos);
      });
      ctx.restore();
    }
  };

  let quality = 0.93;
  let dataUri = '';
  for (let i = 0; i < 8; i++) {
    drawScene(width, height);
    dataUri = canvas.toDataURL('image/jpeg', quality);
    if (dataUri.length <= 800_000) break;
    if (quality > 0.65) {
      quality -= 0.08;
    } else {
      width = Math.max(720, Math.round(width * 0.85));
      height = Math.max(720, Math.round(height * 0.85));
    }
  }
  return dataUri;
}

export async function encodeAttachmentFile(file: File, maxRawBytes = 560_000): Promise<EncodedMedia> {
  if (file.size > maxRawBytes) {
    throw new Error(`File exceeds ${Math.round(maxRawBytes / 1024)} KB inline sync limit.`);
  }
  const dataUri = await readFileAsDataUrl(file);
  return {
    dataUri,
    mimeType: file.type || 'application/octet-stream',
    fileName: file.name || 'attachment',
    sizeBytes: file.size
  };
}

export class WebVoiceRecorder {
  private mediaRecorder: MediaRecorder | null = null;
  private stream: MediaStream | null = null;
  private audioCtx: AudioContext | null = null;
  private analyser: AnalyserNode | null = null;
  private chunks: BlobPart[] = [];
  private rafId = 0;
  private timerId = 0;
  private startedAt = 0;
  private amplitudes: number[] = [];
  private mimeType = 'audio/webm';

  async start(
    onTick: (durationMs: number, bars: number[], level: number) => void,
    onAutoLimitReached?: () => void
  ): Promise<void> {
    this.cancel();
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    this.stream = stream;

    const preferredTypes = [
      'audio/mp4',
      'audio/webm;codecs=opus',
      'audio/webm',
      'audio/ogg;codecs=opus'
    ];
    this.mimeType = preferredTypes.find((t) => typeof MediaRecorder !== 'undefined' && MediaRecorder.isTypeSupported(t)) || '';

    const recorder = this.mimeType
      ? new MediaRecorder(stream, { mimeType: this.mimeType, audioBitsPerSecond: 24_000 })
      : new MediaRecorder(stream);
    this.mimeType = recorder.mimeType || this.mimeType || 'audio/webm';
    this.mediaRecorder = recorder;
    this.chunks = [];
    this.amplitudes = [];
    this.startedAt = Date.now();

    recorder.ondataavailable = (e) => {
      if (e.data && e.data.size > 0) this.chunks.push(e.data);
    };

    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      this.audioCtx = ctx;
      const source = ctx.createMediaStreamSource(stream);
      const analyser = ctx.createAnalyser();
      analyser.fftSize = 256;
      source.connect(analyser);
      this.analyser = analyser;
    } catch {
      this.analyser = null;
    }

    recorder.start(120);

    const dataArray = new Uint8Array(this.analyser ? this.analyser.frequencyBinCount : 32);
    let lastBarPush = 0;

    const loop = () => {
      if (!this.mediaRecorder || this.mediaRecorder.state !== 'recording') return;
      const elapsed = Date.now() - this.startedAt;
      let level = 0.2;
      if (this.analyser) {
        this.analyser.getByteTimeDomainData(dataArray);
        let peak = 0;
        for (let i = 0; i < dataArray.length; i++) {
          const v = Math.abs(dataArray[i] - 128) / 128;
          if (v > peak) peak = v;
        }
        level = Math.min(1, peak * 1.9);
      }
      if (Date.now() - lastBarPush >= 85) {
        lastBarPush = Date.now();
        const barVal = Math.min(100, Math.max(10, Math.round(12 + level * 88)));
        this.amplitudes.push(barVal);
        if (this.amplitudes.length > 80) this.amplitudes.shift();
      }
      const padded =
        this.amplitudes.length >= 28
          ? this.amplitudes.slice(-28)
          : [...Array(28 - this.amplitudes.length).fill(12), ...this.amplitudes];
      onTick(elapsed, padded, level);

      if (elapsed >= 175_000) {
        onAutoLimitReached?.();
        return;
      }
      this.rafId = requestAnimationFrame(loop);
    };

    this.rafId = requestAnimationFrame(loop);
    this.timerId = window.setInterval(() => {
      const elapsed = Date.now() - this.startedAt;
      const padded =
        this.amplitudes.length >= 28
          ? this.amplitudes.slice(-28)
          : [...Array(28 - this.amplitudes.length).fill(12), ...this.amplitudes];
      onTick(elapsed, padded, 0.2);
    }, 500);
  }

  async stop(): Promise<{ dataUri: string; mimeType: string; durationMs: number; waveform: number[]; sizeBytes: number }> {
    cancelAnimationFrame(this.rafId);
    clearInterval(this.timerId);
    const recorder = this.mediaRecorder;
    const durationMs = Math.max(400, Date.now() - this.startedAt);
    const wave =
      this.amplitudes.length > 0
        ? this.amplitudes.slice(-28)
        : [22, 38, 52, 40, 68, 46, 30, 58, 72, 44, 34, 62, 48, 36];

    if (!recorder || recorder.state === 'inactive') {
      this.releaseStream();
      throw new Error('Recording was not active.');
    }

    const blob: Blob = await new Promise((resolve) => {
      recorder.onstop = () => {
        resolve(new Blob(this.chunks, { type: this.mimeType || 'audio/webm' }));
      };
      recorder.stop();
    });

    this.releaseStream();
    if (durationMs < 550 || blob.size < 300) {
      throw new Error('Hold or record slightly longer to send a voice message.');
    }
    if (blob.size > 580_000) {
      throw new Error('Voice clip is too long for instant sync. Keep clips under 2.5 minutes.');
    }

    const dataUri: string = await new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result || ''));
      reader.onerror = () => reject(new Error('Failed to process voice audio.'));
      reader.readAsDataURL(blob);
    });

    return {
      dataUri,
      mimeType: this.mimeType || 'audio/webm',
      durationMs,
      waveform: wave,
      sizeBytes: blob.size
    };
  }

  cancel(): void {
    cancelAnimationFrame(this.rafId);
    clearInterval(this.timerId);
    try {
      if (this.mediaRecorder && this.mediaRecorder.state !== 'inactive') {
        this.mediaRecorder.onstop = null;
        this.mediaRecorder.stop();
      }
    } catch {}
    this.releaseStream();
    this.chunks = [];
    this.amplitudes = [];
  }

  private releaseStream(): void {
    try {
      this.stream?.getTracks().forEach((t) => t.stop());
    } catch {}
    try {
      this.audioCtx?.close();
    } catch {}
    this.stream = null;
    this.audioCtx = null;
    this.analyser = null;
    this.mediaRecorder = null;
  }
}
