import { Check, Copy, Download, ExternalLink, X } from 'lucide-react';
import { useState } from 'react';
import { FaChrome } from 'react-icons/fa';
import { PrefetchLink } from '@/components/PrefetchLink';
import { config } from '@/config';
import { isTauriDesktop, openBundledExtensionFolder, openChromeExtensionsPage } from '@/desktop/tauriClient';
import { useExtension } from './useExtension';
import { downloadUrl, usePublishedExtension } from './useExtensionUpdate';

const CHROME_STEPS = [
  'Download the Chrome extension .zip below and extract it to a folder you will keep.',
  'Open a new tab in Google Chrome and go to chrome://extensions.',
  'Turn on Developer mode using the toggle in the top-right corner.',
  'Click "Load unpacked" and select the extracted hellomusic-extension-chrome folder.',
];

/**
 * Friendly frosted-glass reminder shown when the Hello Music browser extension
 * is missing, including the step-by-step guide to load it into Chrome.
 */
export function ExtensionReminderModal() {
  const extension = useExtension();
  const published = usePublishedExtension();
  const [dismissed, setDismissed] = useState(false);
  const [copied, setCopied] = useState(false);

  const browserExtensionMissing =
    extension.state === 'missing' ||
    (extension.state === 'present' && extension.extension.bridge.transport === 'local');
  if (dismissed || !browserExtensionMissing) return null;

  const chromeHref = published ? downloadUrl(published.files.chrome) : config.extensionChromeUrl;
  const desktop = isTauriDesktop();

  const handleCopyUrl = () => {
    void navigator.clipboard?.writeText('chrome://extensions').then(
      () => {
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
      },
      () => undefined,
    );
    if (desktop) {
      void openChromeExtensionsPage().catch(() => undefined);
    }
  };

  return (
    <div
      className="fixed inset-0 z-(--z-modal) flex items-center justify-center bg-black/55 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-labelledby="ext-reminder-title"
    >
      <div className="glass-pill relative w-full max-w-[480px] rounded-[20px] p-6 text-white/90">
        <button
          type="button"
          className="absolute top-4 right-4 grid size-8 place-items-center rounded-[8px] text-white/65 transition-colors hover:bg-white/10 hover:text-white"
          aria-label="Dismiss extension reminder"
          onClick={() => setDismissed(true)}
        >
          <X size={18} />
        </button>

        <div className="flex items-center gap-3 pr-8">
          <span className="grid size-10 flex-none place-items-center rounded-[12px] bg-white/12 text-white">
            <FaChrome size={22} />
          </span>
          <div>
            <h2 id="ext-reminder-title" className="type-title-3-emphasized text-white">
              Hello Music Extension Not Installed
            </h2>
            <p className="type-callout text-white/70">
              Install the Chrome extension to enable music playback, YouTube Music sign-in, Spotify, and Discord.
            </p>
          </div>
        </div>

        <div className="mt-4 rounded-[14px] border border-white/10 bg-black/25 p-4">
          <div className="mb-2.5 flex items-center justify-between gap-2">
            <span className="type-callout-emphasized text-white">How to add it to Chrome</span>
            <button
              type="button"
              className="inline-flex items-center gap-1.5 rounded-[8px] bg-white/12 px-2.5 py-1 type-caption-2 text-white/90 transition-colors hover:bg-white/20"
              onClick={handleCopyUrl}
            >
              {copied ? <Check size={12} /> : <Copy size={12} />}
              <span>{copied ? 'Copied chrome://extensions' : desktop ? 'Open chrome://extensions' : 'Copy chrome://extensions'}</span>
            </button>
          </div>
          <ol className="list-decimal space-y-1.5 pl-4 type-callout text-white/80">
            {CHROME_STEPS.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        </div>

        <div className="mt-5 flex flex-wrap items-center gap-2.5">
          {desktop ? (
            <button
              type="button"
              className="inline-flex items-center gap-2 rounded-[8px] bg-key px-4 py-2 type-callout-emphasized text-white transition-opacity hover:opacity-90"
              onClick={() => void openBundledExtensionFolder().catch(() => undefined)}
            >
              <ExternalLink size={15} />
              <span>Open Extension Folder</span>
            </button>
          ) : (
            <a
              className="inline-flex items-center gap-2 rounded-[8px] bg-key px-4 py-2 type-callout-emphasized text-white transition-opacity hover:opacity-90"
              href={chromeHref}
              download
            >
              <Download size={15} />
              <span>Download for Chrome</span>
            </a>
          )}
          <PrefetchLink
            to="/extension"
            className="inline-flex items-center gap-1.5 rounded-[8px] bg-white/12 px-4 py-2 type-callout-emphasized text-white transition-colors hover:bg-white/20"
            onClick={() => setDismissed(true)}
          >
            <span>Extension Guide</span>
          </PrefetchLink>
          <button
            type="button"
            className="ml-auto rounded-[8px] px-3 py-2 type-callout text-white/70 transition-colors hover:bg-white/10 hover:text-white"
            onClick={() => setDismissed(true)}
          >
            Later
          </button>
        </div>
      </div>
    </div>
  );
}
