import { ArrowLeft, AudioLines, Disc3, House, Infinity as AutoplayIcon, Library, ListMusic, SkipBack, SkipForward, Pause, Play, Repeat, Repeat1, Shuffle } from 'lucide-react';
import { memo, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { DynamicAlbumBackground } from '@/components/DynamicAlbumBackground';
import { AlbumArtwork } from '@/components/music/AlbumArtwork';
import { FavoriteButton } from '@/components/music/FavoriteButton';
import { party, useParty } from '@/party/listenTogether';
import { clock } from '@/shell/useScrubber';
import { getAudio, getPlayhead, usePlayer } from '@/state/player';
import './carMode.css';

type Motion = 'static' | 'subtle' | 'cinematic';
const Background = memo(DynamicAlbumBackground);

function Progress() {
  const track = usePlayer((state) => state.nowPlaying);
  const deck = usePlayer((state) => state.deck);
  const [sample, setSample] = useState({ elapsed: 0, duration: 0 });

  useEffect(() => {
    function update() {
      const audio = getAudio();
      const duration = audio && Number.isFinite(audio.duration) ? audio.duration : 0;
      const elapsed = Math.min(duration, Math.max(0, getPlayhead()?.sec ?? audio?.currentTime ?? 0));
      setSample((previous) => previous.elapsed === elapsed && previous.duration === duration
        ? previous : { elapsed, duration });
    }
    function watch() {
      window.clearInterval(timer);
      if (document.hidden) return;
      update();
      timer = window.setInterval(update, 250);
    }
    let timer: number | undefined;
    watch();
    document.addEventListener('visibilitychange', watch);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', watch);
    };
  }, [deck, track?.videoId]);

  return (
    <div className="car-progress" aria-label="Playback time">
      <progress aria-label="Playback progress" value={sample.elapsed} max={sample.duration || 1} />
      <div><span>{clock(sample.elapsed)}</span><span>{clock(sample.duration)}</span></div>
    </div>
  );
}

function Queue({ close }: { close: () => void }) {
  const queue = usePlayer((state) => state.queue);
  const current = usePlayer((state) => state.index);
  const upcoming = queue.slice(current + 1);
  return (
    <section className="car-queue" aria-label="Playing Next">
      <h1>Playing Next</h1>
      {upcoming.length === 0 && <p>No upcoming tracks</p>}
      {upcoming.map(({ entryId, track }, offset) => (
        <button key={entryId} onClick={() => { usePlayer.getState().jumpTo(current + 1 + offset); close(); }}>
          <strong>{track.title}</strong>
          <span>{track.artists.map((artist) => artist.name).join(', ')}</span>
        </button>
      ))}
    </section>
  );
}

export default function CarModePage() {
  const navigate = useNavigate();
  const track = usePlayer((state) => state.nowPlaying);
  const album = usePlayer((state) => {
    const entry = state.queue[state.index]?.track;
    return entry?.videoId === state.nowPlaying?.videoId ? entry?.album?.name : undefined;
  });
  const playing = usePlayer((state) => state.status === 'playing' || state.status === 'buffering');
  const shuffle = usePlayer((state) => state.shuffle);
  const repeat = usePlayer((state) => state.repeat);
  const localAutoplay = usePlayer((state) => state.autoplay);
  const inParty = useParty((state) => !!state.code);
  const partyAutoplay = useParty((state) => state.playback.autoplayEnabled);
  const autoplay = inParty ? partyAutoplay : localAutoplay;
  const [showQueue, setShowQueue] = useState(false);
  const [parked, setParked] = useState(false);
  const [motion, setMotion] = useState<Motion>('static');
  const [reduced, setReduced] = useState(() => window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  const limited = (navigator.hardwareConcurrency || 0) <= 4
    || ((navigator as Navigator & { deviceMemory?: number }).deviceMemory ?? 8) <= 4;
  const effectiveMotion = !parked || reduced ? 'static' : limited && motion === 'cinematic' ? 'subtle' : motion;
  const controls = usePlayer.getState();

  useEffect(() => {
    const media = window.matchMedia('(prefers-reduced-motion: reduce)');
    const update = () => setReduced(media.matches);
    function onVisibility() {
      if (document.hidden) setParked(false);
    }
    media.addEventListener('change', update);
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      media.removeEventListener('change', update);
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, []);

  return (
    <main className="car-mode" aria-label="Hello Music Car Mode" data-full-screen>
      <Background artworkUrl={track?.artworkUrl} motion={effectiveMotion} paused={!playing} />
      <nav className="car-dock" aria-label="Car Mode navigation">
        <button aria-label="Exit Car Mode" onClick={() => {
          if (window.history.state?.idx > 0) navigate(-1);
          else navigate('/home', { replace: true });
        }}><ArrowLeft /></button>
        <Link to="/home" aria-label="Home"><House /></Link>
        <Link to="/library/songs" aria-label="Music Library"><Disc3 /></Link>
        <button aria-label="Now Playing" aria-pressed={!showQueue} onClick={() => setShowQueue(false)}><AudioLines /></button>
        <button aria-label="Playing Next" aria-pressed={showQueue} onClick={() => setShowQueue(true)}><ListMusic /></button>
        <Link to="/library/playlists" aria-label="Playlists"><Library /></Link>
      </nav>
      <div className="car-body">
        <header className="car-header">
          <span>Hello Music</span>
          <label><input type="checkbox" checked={parked} onChange={(event) => setParked(event.target.checked)} /> Parked</label>
          <label>
            Background
            <select value={effectiveMotion} disabled={!parked || reduced} onChange={(event) => setMotion(event.target.value as Motion)}>
              <option value="static">Static</option>
              <option value="subtle">Subtle</option>
              <option value="cinematic" disabled={limited}>Cinematic</option>
            </select>
          </label>
          <button aria-pressed={showQueue} onClick={() => setShowQueue(!showQueue)}>{showQueue ? 'Now Playing' : 'Playing Next'}</button>
        </header>
        {showQueue ? <Queue close={() => setShowQueue(false)} /> : (
          <section className="car-now-playing" aria-label="Now Playing">
            <div className="car-track">
              <div>
                <h1>{track?.title ?? 'Nothing playing'}</h1>
                {track?.artist && <p>{track.artist}</p>}
                {album && <p>{album}</p>}
              </div>
              <Progress />
              <div className="car-controls" aria-label="Playback controls">
                <button aria-label="Previous" disabled={!track} onClick={controls.previous}><SkipBack /></button>
                <button aria-label={playing ? 'Pause' : 'Play'} disabled={!track} onClick={controls.togglePlay}>{playing ? <Pause /> : <Play />}</button>
                <button aria-label="Next" disabled={!track} onClick={controls.next}><SkipForward /></button>
              </div>
              <div className="car-controls" aria-label="Playback options">
                <button aria-label="Shuffle" aria-pressed={shuffle} onClick={controls.toggleShuffle}><Shuffle /></button>
                <button aria-label={repeat === 'off' ? 'Repeat' : `Repeat ${repeat}`} aria-pressed={repeat !== 'off'} onClick={controls.cycleRepeat}>{repeat === 'one' ? <Repeat1 /> : <Repeat />}</button>
                <button aria-label="Autoplay" aria-pressed={autoplay} onClick={() => inParty ? party.setAutoplay(!autoplay) : controls.setAutoplay(!autoplay)}><AutoplayIcon /></button>
                <FavoriteButton videoId={track?.videoId ?? null} size={24} />
              </div>
            </div>
            <div className="car-cover">
              {track?.artworkUrl ? <AlbumArtwork videoId={track.videoId} artworkUrl={track.artworkUrl} className="size-full" /> : <Disc3 size={56} aria-hidden />}
            </div>
          </section>
        )}
      </div>
    </main>
  );
}
