import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  inject,
  output,
  signal,
  viewChild,
} from '@angular/core';

const PREFERRED_FORMATS = ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'code_128'];

interface DetectedBarcode {
  rawValue: string;
}

interface BarcodeDetectorLike {
  detect(source: CanvasImageSource): Promise<DetectedBarcode[]>;
}

interface BarcodeDetectorConstructor {
  new (options?: { formats?: string[] }): BarcodeDetectorLike;
  getSupportedFormats?: () => Promise<string[]>;
}

interface WindowWithBarcodeDetector extends Window {
  BarcodeDetector?: BarcodeDetectorConstructor;
}

interface ZxingControls {
  stop: () => void;
}

@Component({
  selector: 'app-barcode-scanner',
  templateUrl: './barcode-scanner.html',
  styleUrl: './barcode-scanner.scss',
})
export class BarcodeScanner {
  private readonly destroyRef = inject(DestroyRef);
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');

  private stream: MediaStream | null = null;
  private videoElement: HTMLVideoElement | null = null;
  private detectTimer: ReturnType<typeof setTimeout> | null = null;
  private zxingControls: ZxingControls | null = null;
  private stopped = false;
  private cleanedUp = false;

  readonly status = signal('Iniciando cámara...');
  readonly error = signal<string | null>(null);
  readonly detected = output<string>();
  readonly closed = output<void>();

  constructor() {
    this.destroyRef.onDestroy(() => this.cleanup());
    afterNextRender(() => {
      void this.start();
    });
  }

  cancel(): void {
    this.cleanup();
    this.closed.emit();
  }

  private async start(): Promise<void> {
    if (
      typeof navigator === 'undefined' ||
      !navigator.mediaDevices ||
      typeof navigator.mediaDevices.getUserMedia !== 'function'
    ) {
      this.fail(
        'La cámara no está disponible en este navegador o contexto. Verificá que la página use HTTPS.',
      );
      return;
    }

    let stream: MediaStream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' } },
        audio: false,
      });
    } catch (error: unknown) {
      if (!this.stopped) {
        this.fail(this.cameraErrorMessage(error));
      }
      return;
    }

    if (this.stopped) {
      this.stopTracks(stream);
      return;
    }

    this.stream = stream;
    const videoElement = this.video().nativeElement;
    this.videoElement = videoElement;
    videoElement.srcObject = stream;
    try {
      await videoElement.play();
    } catch {
      // The autoplay, muted and playsinline attributes may still start playback.
    }

    if (this.stopped) {
      return;
    }

    const Detector = this.getNativeDetector();
    if (Detector !== null) {
      const formats = await this.resolveNativeFormats(Detector);
      if (this.stopped) {
        return;
      }
      if (formats !== null && this.startNativeDetection(Detector, formats, videoElement)) {
        return;
      }
    }

    await this.startZxingDetection(videoElement);
  }

  private getNativeDetector(): BarcodeDetectorConstructor | null {
    if (typeof window === 'undefined' || !('BarcodeDetector' in window)) {
      return null;
    }

    const Detector = (window as WindowWithBarcodeDetector).BarcodeDetector;
    return typeof Detector === 'function' ? Detector : null;
  }

  private async resolveNativeFormats(
    Detector: BarcodeDetectorConstructor,
  ): Promise<string[] | null> {
    if (typeof Detector.getSupportedFormats !== 'function') {
      return [...PREFERRED_FORMATS];
    }

    try {
      const supported = await Detector.getSupportedFormats();
      const formats = PREFERRED_FORMATS.filter((format) => supported.includes(format));
      return formats.length > 0 ? formats : null;
    } catch {
      return [...PREFERRED_FORMATS];
    }
  }

  private startNativeDetection(
    Detector: BarcodeDetectorConstructor,
    formats: string[],
    videoElement: HTMLVideoElement,
  ): boolean {
    let detector: BarcodeDetectorLike;
    try {
      detector = new Detector({ formats });
    } catch {
      return false;
    }

    this.status.set('Apuntá el código de barras a la cámara.');

    const loop = async (): Promise<void> => {
      if (this.stopped) {
        return;
      }

      try {
        const codes = await detector.detect(videoElement);
        if (this.stopped) {
          return;
        }
        const rawValue = (codes[0]?.rawValue ?? '').trim();
        if (rawValue !== '') {
          this.handleDetection(rawValue);
          return;
        }
      } catch {
        // Ignore transient decode errors while the camera warms up.
      }

      if (!this.stopped) {
        this.detectTimer = setTimeout(() => {
          void loop();
        }, 150);
      }
    };

    void loop();
    return true;
  }

  private async startZxingDetection(videoElement: HTMLVideoElement): Promise<void> {
    this.status.set('Cargando lector de códigos de barras...');

    try {
      const { BarcodeFormat, BrowserMultiFormatReader } = await import('@zxing/browser');
      if (this.stopped) {
        return;
      }

      const reader = new BrowserMultiFormatReader();
      reader.possibleFormats = [
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128,
      ];

      const controls = await reader.decodeFromVideoElement(videoElement, (result) => {
        if (this.stopped || result === undefined) {
          return;
        }
        const rawValue = result.getText().trim();
        if (rawValue !== '') {
          this.handleDetection(rawValue);
        }
      });

      if (this.stopped) {
        controls.stop();
        return;
      }

      this.zxingControls = controls;
      this.status.set('Apuntá el código de barras a la cámara.');
    } catch {
      if (!this.stopped) {
        this.fail('Este navegador no soporta el escaneo de códigos de barras.');
      }
    }
  }

  private handleDetection(rawValue: string): void {
    if (this.stopped) {
      return;
    }

    this.cleanup();
    this.detected.emit(rawValue);
  }

  private fail(message: string): void {
    this.error.set(message);
    this.status.set('');
    this.cleanup();
  }

  private cameraErrorMessage(error: unknown): string {
    const name = (error as { name?: unknown } | null)?.name;
    switch (name) {
      case 'NotAllowedError':
      case 'PermissionDeniedError':
        return 'Permiso de cámara denegado. Habilitá el acceso a la cámara e intentá de nuevo.';
      case 'NotFoundError':
      case 'DevicesNotFoundError':
        return 'No se encontró ninguna cámara disponible.';
      case 'NotReadableError':
      case 'TrackStartError':
        return 'La cámara está en uso por otra aplicación.';
      case 'OverconstrainedError':
        return 'No se encontró una cámara compatible con este dispositivo.';
      case 'SecurityError':
        return 'La cámara no está disponible en este contexto. Usá una conexión segura (HTTPS).';
      default:
        return 'No se pudo acceder a la cámara.';
    }
  }

  private cleanup(): void {
    if (this.cleanedUp) {
      return;
    }

    this.cleanedUp = true;
    this.stopped = true;

    if (this.detectTimer !== null) {
      clearTimeout(this.detectTimer);
      this.detectTimer = null;
    }

    this.zxingControls?.stop();
    this.zxingControls = null;

    if (this.stream !== null) {
      this.stopTracks(this.stream);
      this.stream = null;
    }

    if (this.videoElement !== null) {
      this.videoElement.srcObject = null;
      this.videoElement = null;
    }
  }

  private stopTracks(stream: MediaStream): void {
    for (const track of stream.getTracks()) {
      track.stop();
    }
  }
}
