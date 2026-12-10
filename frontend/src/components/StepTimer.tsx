import { BellRing, Pause, Play, RotateCcw } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';

function playCompletionChime() {
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const now = ctx.currentTime;

    [523.25, 659.25, 783.99].forEach((freq, idx) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, now + idx * 0.14);
      gain.gain.setValueAtTime(0.12, now + idx * 0.14);
      gain.gain.exponentialRampToValueAtTime(0.001, now + idx * 0.14 + 0.35);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + idx * 0.14);
      osc.stop(now + idx * 0.14 + 0.36);
    });
  } catch {
    // Audio playback may be blocked by browser autoplay policy
  }
}

function formatClock(totalSeconds: number): string {
  const safe = Math.max(0, totalSeconds);
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

interface StepTimerProps {
  stepNumber: number;
  stepTitle: string;
  durationMin: number;
  onFinished?: (message: string) => void;
}

export function StepTimer({ stepNumber, stepTitle, durationMin, onFinished }: StepTimerProps) {
  const initialSeconds = Math.max(1, durationMin) * 60;
  const [remaining, setRemaining] = useState(initialSeconds);
  const [running, setRunning] = useState(false);
  const [finished, setFinished] = useState(false);
  const onFinishedRef = useRef(onFinished);
  onFinishedRef.current = onFinished;

  useEffect(() => {
    setRemaining(initialSeconds);
    setRunning(false);
    setFinished(false);
  }, [initialSeconds]);

  useEffect(() => {
    if (!running) return;
    const id = window.setInterval(() => {
      setRemaining((prev) => {
        if (prev <= 1) {
          setRunning(false);
          setFinished(true);
          playCompletionChime();
          onFinishedRef.current?.(`Lejárt az idő: #${stepNumber}. ${stepTitle}!`);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [running, stepNumber, stepTitle]);

  const toggle = () => {
    if (remaining === 0) {
      setRemaining(initialSeconds);
      setFinished(false);
      setRunning(true);
      return;
    }
    setRunning((v) => !v);
  };

  const reset = () => {
    setRunning(false);
    setFinished(false);
    setRemaining(initialSeconds);
  };

  return (
    <div
      className={`step-timer ${running ? 'running' : ''} ${finished ? 'finished' : ''}`}
      onClick={(e) => e.stopPropagation()}
    >
      {finished && <BellRing size={13} />}
      <span className="timer-clock">{formatClock(remaining)}</span>
      <button
        type="button"
        className="timer-btn"
        onClick={toggle}
        title={running ? 'Szünet' : 'Időzítő indítása'}
        aria-label={running ? 'Időzítő szüneteltetése' : 'Időzítő indítása'}
      >
        {running ? <Pause size={12} /> : <Play size={12} />}
      </button>
      {(running || remaining !== initialSeconds) && (
        <button
          type="button"
          className="timer-btn"
          onClick={reset}
          title="Időzítő alaphelyzetbe"
          aria-label="Időzítő alaphelyzetbe"
        >
          <RotateCcw size={12} />
        </button>
      )}
    </div>
  );
}
