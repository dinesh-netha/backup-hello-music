import { languageResolver, resolvePlayingSong } from './languageResolver';
import { moodCatalog } from './moodCatalog';
import { profiles } from './profileStore';
import { taste } from './taste';
import type { UpNextDeps } from './upNext';

/** The live wiring: real stores, real network sources. Tests build their own. */
export const upNextDeps: UpNextDeps = {
  store: profiles,
  taste,
  resolve: (tracks, opts) => languageResolver.resolve(tracks, opts),
  resolveSeed: (track) => resolvePlayingSong(track),
  moodSource: (mood, languages) => moodCatalog.moodSource(mood, languages),
  searchSource: (queries) => moodCatalog.searchSource(queries),
};
