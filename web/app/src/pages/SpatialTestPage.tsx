import { Play, Speaker, Volume2 } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { PageHeader } from '@/components/PageHeader';
import { createCrossBrowserAudioContext } from '@/playback/spatialAudio';
import { settingsUi } from './settingsStyles';

interface ChannelSpec {
  index: number;
  code: string;
  name: string;
  freqHz: number;
}

const CHANNELS_71: readonly ChannelSpec[] = [
  { index: 0, code: 'L', name: 'Front Left', freqHz: 440 },
  { index: 1, code: 'R', name: 'Front Right', freqHz: 494 },
  { index: 2, code: 'C', name: 'Center', freqHz: 523 },
  { index: 3, code: 'LFE', name: 'Subwoofer (LFE)', freqHz: 85 },
  { index: 4, code: 'SL', name: 'Side Left', freqHz: 587 },
  { index: 5, code: 'SR', name: 'Side Right', freqHz: 659 },
  { index: 6, code: 'BL', name: 'Back Left', freqHz: 392 },
  { index: 7, code: 'BR', name: 'Back Right', freqHz: 349 },
];

export default function SpatialTestPage() {
  const ctxRef = useRef<AudioContext | null>(null);
  const [maxChannels, setMaxChannels] = useState<number>(() => {
    try {
      const tmp = createCrossBrowserAudioContext();
      const max = tmp.destination.maxChannelCount || 2;
      void tmp.close().catch(() => {});
      return max;
    } catch {
      return 2;
    }
  });
  const [activeChannel, setActiveChannel] = useState<number | null>(null);
  const [runningAll, setRunningAll] = useState(false);
  const stopAllRef = useRef(false);

  useEffect(() => {
    return () => {
      stopAllRef.current = true;
      void ctxRef.current?.close().catch(() => {});
      ctxRef.current = null;
    };
  }, []);

  function ensureTestContext(): AudioContext {
    let ctx = ctxRef.current;
    if (!ctx) {
      ctx = createCrossBrowserAudioContext();
      ctxRef.current = ctx;
      setMaxChannels(ctx.destination.maxChannelCount || 2);
    }
    if (ctx.state === 'suspended') {
      void ctx.resume();
    }
    if (ctx.destination.maxChannelCount >= 8) {
      ctx.destination.channelCount = 8;
      ctx.destination.channelCountMode = 'explicit';
      ctx.destination.channelInterpretation = 'discrete';
    }
    return ctx;
  }

  function playChannelTone(ch: ChannelSpec, durationMs = 700): Promise<void> {
    const ctx = ensureTestContext();
    const outChannels = ctx.destination.maxChannelCount >= 8 ? 8 : 2;
    const targetChannel = ch.index < outChannels ? ch.index : ch.index % 2;

    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    const merger = ctx.createChannelMerger(outChannels);

    osc.type = ch.index === 3 ? 'sine' : 'triangle';
    osc.frequency.value = ch.freqHz;

    const now = ctx.currentTime;
    const durSec = durationMs / 1000;
    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.linearRampToValueAtTime(0.28, now + 0.03);
    gain.gain.setValueAtTime(0.28, now + durSec - 0.08);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + durSec);

    osc.connect(gain);
    gain.connect(merger, 0, targetChannel);
    merger.connect(ctx.destination);

    setActiveChannel(ch.index);
    osc.start(now);
    osc.stop(now + durSec + 0.02);

    return new Promise((resolve) => {
      osc.onended = () => {
        setActiveChannel((cur) => (cur === ch.index ? null : cur));
        merger.disconnect();
        resolve();
      };
    });
  }

  async function runSequence() {
    if (runningAll) {
      stopAllRef.current = true;
      setRunningAll(false);
      return;
    }
    stopAllRef.current = false;
    setRunningAll(true);
    for (const ch of CHANNELS_71) {
      if (stopAllRef.current) break;
      await playChannelTone(ch, 650);
      if (stopAllRef.current) break;
      await new Promise((r) => setTimeout(r, 150));
    }
    setRunningAll(false);
  }

  return (
    <div className={settingsUi.centered}>
      <PageHeader title="Speaker Setup Test (7.1)" />
      <div className={settingsUi.body}>
        <section className={settingsUi.group}>
          <div className={settingsUi.integrationPlain}>
            <span className={settingsUi.integrationIcon} style={{ backgroundColor: '#0a84ff' }}>
              <Speaker size={15} />
            </span>
            <span className={settingsUi.integrationName}>Detected Output Channels</span>
            <span className={settingsUi.value}>
              {maxChannels} {maxChannels >= 8 ? '(7.1 Discrete Ready)' : '(Stereo / Headphones)'}
            </span>
          </div>
          <div className={settingsUi.integrationPlain}>
            <span className={settingsUi.integrationName}>Sequential Test</span>
            <button
              type="button"
              onClick={() => void runSequence()}
              className="inline-flex cursor-pointer items-center gap-1.5 rounded-pill bg-key px-3.5 py-1.5 type-[600_13px/18px] text-white transition-opacity hover:opacity-90"
            >
              <Play size={13} fill="currentColor" />
              {runningAll ? 'Stop Test' : 'Test All 8 Channels'}
            </button>
          </div>
        </section>

        <h2 className={settingsUi.sectionHeader}>Individual Channels</h2>
        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
          {CHANNELS_71.map((ch) => {
            const active = activeChannel === ch.index;
            return (
              <button
                key={ch.index}
                type="button"
                onClick={() => void playChannelTone(ch)}
                className={`flex cursor-pointer flex-col items-start gap-1 rounded-[10px] border p-3 text-left transition-colors ${
                  active
                    ? 'border-key bg-key/15 text-primary'
                    : 'border-divider bg-surface-raised text-primary hover:bg-quinary'
                }`}
              >
                <div className="flex w-full items-center justify-between">
                  <span className="type-[700_14px/18px]">{ch.code}</span>
                  <Volume2 size={14} className={active ? 'text-key' : 'text-tertiary'} />
                </div>
                <span className="type-[500_12px/16px] text-secondary">{ch.name}</span>
                <span className="type-[400_11px/14px] text-tertiary">
                  Ch {ch.index + 1} · {ch.freqHz} Hz
                </span>
              </button>
            );
          })}
        </div>
        <p className={settingsUi.footer}>
          Plays a short tone on each discrete channel in standard 7.1 order (L, R, C, LFE, SL, SR, BL, BR). If your
          browser reports fewer than 8 channels, channels fold back to stereo.
        </p>
      </div>
    </div>
  );
}
