import { SlidersHorizontal, X } from 'lucide-react';
import { useState } from 'react';
import {
  resetVisualEngineConfig,
  updateVisualEngineConfig,
  useVisualEngineConfig,
  useVisualEngineTelemetry,
  type DebugRenderPass,
  type GpuQualityTier,
} from '@/lib/visualEngineConfig';

const PASSES: readonly DebugRenderPass[] = ['final', 'layers', 'warp', 'blur'];
const TIERS: readonly GpuQualityTier[] = ['low', 'standard', 'high'];

export function VisualEngineDebugPanel() {
  if (!import.meta.env.DEV) return null;

  const [open, setOpen] = useState(false);
  const cfg = useVisualEngineConfig();
  const stats = useVisualEngineTelemetry();

  return (
    <div
      className="fixed right-5 bottom-5 z-50 flex flex-col items-end gap-2 text-white"
      data-visual-debug-panel
      onPointerDown={(e) => e.stopPropagation()}
    >
      {open && (
        <aside
          aria-label="Visual Engine Debug Panel"
          className="w-[290px] rounded-[14px] border border-white/15 bg-black/75 p-3.5 text-[12px] backdrop-blur-xl"
        >
          <div className="mb-2.5 flex items-center justify-between">
            <span className="font-semibold tracking-wide text-white/90 uppercase">Visual Engine Debug</span>
            <button
              type="button"
              onClick={() => setOpen(false)}
              className="grid size-6 cursor-pointer place-items-center rounded-[6px] text-white/65 hover:bg-white/10 hover:text-white"
              aria-label="Close debug panel"
            >
              <X size={14} />
            </button>
          </div>

          <div className="mb-3 grid grid-cols-2 gap-x-2 gap-y-1 rounded-[8px] bg-white/6 p-2 font-mono text-[11px] text-white/80">
            <span>Backend: {stats.backend}</span>
            <span>Shader: {stats.shaderStatus}</span>
            <span>FPS: {stats.fps}</span>
            <span>Frame: {stats.frameTimeMs}ms</span>
            <span>
              Buf: {stats.internalWidth}×{stats.internalHeight}
            </span>
            <span>VRAM: ~{stats.estimatedGpuMemoryKb}KB</span>
            <span>Req: {stats.requestedArtworkPx}px</span>
            <span>
              Got: {stats.receivedArtworkWidth}×{stats.receivedArtworkHeight}
            </span>
            <span>Art: {stats.artworkStatus}</span>
            <span>Mood: {stats.artworkCategory}</span>
            <span className="col-span-2">Gamut: {stats.colorSpace}</span>
          </div>

          <div className="space-y-2">
            <Slider
              label="Speed"
              value={cfg.speed}
              min={0}
              max={2}
              step={0.05}
              onChange={(speed) => updateVisualEngineConfig({ speed })}
            />
            <Slider
              label="Twist"
              value={cfg.twistStrength}
              min={-10}
              max={10}
              step={0.1}
              onChange={(twistStrength) => updateVisualEngineConfig({ twistStrength })}
            />
            <Slider
              label="Warp (fBM)"
              value={cfg.warpAmplitude}
              min={0}
              max={0.4}
              step={0.01}
              onChange={(warpAmplitude) => updateVisualEngineConfig({ warpAmplitude })}
            />
            <Slider
              label="Blur"
              value={cfg.blurRadius}
              min={0}
              max={2.5}
              step={0.05}
              onChange={(blurRadius) => updateVisualEngineConfig({ blurRadius })}
            />
            <Slider
              label="Saturation"
              value={cfg.chromaMultiplier}
              min={1}
              max={6}
              step={0.1}
              onChange={(chromaMultiplier) => updateVisualEngineConfig({ chromaMultiplier })}
            />
            <Slider
              label="Brightness"
              value={cfg.brightness}
              min={0.3}
              max={1.2}
              step={0.02}
              onChange={(brightness) => updateVisualEngineConfig({ brightness })}
            />
          </div>

          <div className="mt-3">
            <div className="mb-1 text-[11px] text-white/65">Quality Tier</div>
            <div className="grid grid-cols-3 gap-1">
              {TIERS.map((tier) => (
                <button
                  key={tier}
                  type="button"
                  onClick={() => updateVisualEngineConfig({ qualityTier: tier })}
                  className={`cursor-pointer rounded-[6px] py-1 text-[11px] font-medium capitalize ${
                    cfg.qualityTier === tier ? 'bg-white text-black' : 'bg-white/10 text-white/80 hover:bg-white/20'
                  }`}
                >
                  {tier}
                </button>
              ))}
            </div>
          </div>

          <div className="mt-2.5">
            <div className="mb-1 text-[11px] text-white/65">Inspect Pass</div>
            <div className="grid grid-cols-4 gap-1">
              {PASSES.map((pass) => (
                <button
                  key={pass}
                  type="button"
                  onClick={() => updateVisualEngineConfig({ debugPass: pass })}
                  className={`cursor-pointer rounded-[6px] py-1 text-[11px] font-medium capitalize ${
                    cfg.debugPass === pass ? 'bg-white text-black' : 'bg-white/10 text-white/80 hover:bg-white/20'
                  }`}
                >
                  {pass}
                </button>
              ))}
            </div>
          </div>

          <button
            type="button"
            onClick={resetVisualEngineConfig}
            className="mt-3 w-full cursor-pointer rounded-[6px] bg-white/12 py-1.5 text-[11px] font-semibold text-white/90 hover:bg-white/20"
          >
            Reset Defaults
          </button>
        </aside>
      )}

      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        aria-label="Toggle Visual Engine Debug Panel"
        className="inline-flex h-8 cursor-pointer items-center gap-1.5 rounded-[8px] bg-black/55 px-2.5 text-[12px] font-medium text-white/80 backdrop-blur-md transition-colors hover:bg-black/75 hover:text-white"
      >
        <SlidersHorizontal size={13} />
        <span>Shader</span>
      </button>
    </div>
  );
}

function Slider({
  label,
  value,
  min,
  max,
  step,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  step: number;
  onChange: (value: number) => void;
}) {
  return (
    <label className="block">
      <div className="mb-0.5 flex justify-between text-[11px]">
        <span className="text-white/75">{label}</span>
        <span className="font-mono text-white/90">{value.toFixed(2)}</span>
      </div>
      <input
        type="range"
        min={min}
        max={max}
        step={step}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        className="h-1 w-full cursor-pointer accent-white"
      />
    </label>
  );
}
