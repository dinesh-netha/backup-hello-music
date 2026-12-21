import CarPlay
import SwiftUI
import UniformTypeIdentifiers
import Combine

@main final class AppDelegate: UIResponder, UIApplicationDelegate {}

final class PhoneScene: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIHostingController(rootView: PhoneLibrary())
        self.window = window
        window.makeKeyAndVisible()
    }
}

struct PhoneLibrary: View {
    @ObservedObject var playback = Playback.shared
    @State private var importing = false
    @State private var message = ""
    var body: some View {
        NavigationStack {
            List {
                Button("Import audio") { importing = true }
                if !message.isEmpty { Text(message) }
                ForEach(playback.songs, id: \.self) { url in
                    Button(url.deletingPathExtension().lastPathComponent) {
                        do { try playback.select(url) } catch { message = error.localizedDescription }
                    }
                }
                if playback.current != nil {
                    Button(playback.playing ? "Pause" : "Play") { _ = playback.playing ? playback.pause() : playback.play() }
                }
                #if DEBUG
                NavigationLink("Developer car preview") { DeveloperPreview() }
                #endif
            }.navigationTitle("Hello Music")
        }.fileImporter(isPresented: $importing, allowedContentTypes: [.audio]) { result in
            do { try playback.add(result.get()); message = "" } catch { message = error.localizedDescription }
        }
    }
}

#if DEBUG
struct DeveloperPreview: View {
    private enum TrackList: String, Identifiable {
        case library = "Library"
        case queue = "Playing Next"
        var id: Self { self }
    }

    @ObservedObject var playback = Playback.shared
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @State private var dark = true
    @State private var resolution = 0
    @State private var trackList: TrackList?
    @State private var playbackError: String?

    private let sizes = [
        CGSize(width: 800, height: 480), CGSize(width: 960, height: 540),
        CGSize(width: 1280, height: 720), CGSize(width: 1920, height: 720),
        CGSize(width: 480, height: 800)
    ]

    var body: some View {
        let size = sizes[resolution]
        VStack {
            HStack {
                Picker("Display", selection: $resolution) {
                    ForEach(sizes.indices, id: \.self) { index in
                        Text("\(Int(sizes[index].width)) × \(Int(sizes[index].height))").tag(index)
                    }
                }
                Toggle("Dark appearance", isOn: $dark)
            }

            GeometryReader { geometry in
                // Render on a consistent logical canvas and scale to fit the phone.
                let height = max(320, 640 * size.height / size.width)
                let canvas = CGSize(width: height * size.width / size.height, height: height)
                let scale = min(geometry.size.width / canvas.width, geometry.size.height / canvas.height)
                display(portrait: size.height > size.width)
                    .frame(width: canvas.width, height: canvas.height)
                    .clipShape(RoundedRectangle(cornerRadius: 18))
                    .scaleEffect(scale)
                    .position(x: geometry.size.width / 2, y: geometry.size.height / 2)
            }
        }
        .padding()
        .preferredColorScheme(dark ? .dark : .light)
        .navigationTitle("Developer car preview")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $trackList) { selection in
            NavigationStack {
                List {
                    let tracks = selection == .library ? playback.songs : Array(playback.upcoming)
                    if tracks.isEmpty {
                        Text(selection == .library ? "Import audio from the phone library to get started." : "No upcoming songs.")
                            .foregroundStyle(.secondary)
                    }
                    ForEach(tracks, id: \.self) { track in
                        Button(track.deletingPathExtension().lastPathComponent) {
                            do {
                                try playback.select(track)
                                trackList = nil
                            } catch {
                                playbackError = error.localizedDescription
                            }
                        }
                    }
                }
                .navigationTitle(selection.rawValue)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { trackList = nil }
                    }
                }
                .alert("Unable to play track", isPresented: Binding(
                    get: { playbackError != nil },
                    set: { if !$0 { playbackError = nil } }
                )) {
                    Button("OK") { playbackError = nil }
                } message: {
                    Text(playbackError ?? "")
                }
            }
        }
    }

    private func display(portrait: Bool) -> some View {
        let layout = portrait ? AnyLayout(VStackLayout(spacing: 24)) : AnyLayout(HStackLayout(spacing: 24))
        return HStack(spacing: 0) {
            VStack(spacing: 18) {
                TimelineView(.everyMinute) { context in
                    Text(context.date, style: .time)
                        .font(.system(size: 10, weight: .medium, design: .monospaced))
                        .lineLimit(1)
                        .minimumScaleFactor(0.65)
                }
                Spacer()
                Image(systemName: "music.note")
                    .font(.system(size: 17, weight: .semibold))
                    .frame(width: 44, height: 38)
                    .background(Color.accentColor.opacity(0.32), in: RoundedRectangle(cornerRadius: 10))
                    .accessibilityLabel("Now Playing")
                control("list.bullet", label: "Playing Next") { trackList = .queue }
                Spacer()
                control("square.grid.2x2", label: "Library") { trackList = .library }
            }
            .padding(.vertical, 16)
            .frame(width: 60)
            .background(dark ? Color.white.opacity(0.10) : Color.white.opacity(0.42))

            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("Hello Music").font(.subheadline.weight(.semibold))
                    Spacer()
                    Button("Playing Next") { trackList = .queue }
                        .font(.subheadline.weight(.medium))
                }
                layout {
                    VStack(alignment: .leading, spacing: 12) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(playback.title).font(.system(size: 32, weight: .bold))
                                .lineLimit(2)
                            if let artist = playback.artist { Text(artist).font(.title3).lineLimit(1) }
                            if let album = playback.album {
                                Text(album).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                            }
                        }
                        progress
                        HStack {
                            control("backward.end.fill", label: "Previous") { _ = playback.previous() }
                            Spacer()
                            control(playback.playing ? "pause.fill" : "play.fill",
                                    label: playback.playing ? "Pause" : "Play", selected: true) {
                                _ = playback.playing ? playback.pause() : playback.play()
                            }
                            Spacer()
                            control("forward.end.fill", label: "Next") { _ = playback.next() }
                        }
                        HStack {
                            control("shuffle", label: playback.shuffled ? "Turn shuffle off" : "Turn shuffle on",
                                    selected: playback.shuffled) { playback.toggleShuffle() }
                            Spacer()
                            control(playback.repeatMode == .one ? "repeat.1" : "repeat", label: repeatLabel,
                                    selected: playback.repeatMode != .off) { playback.cycleRepeat() }
                            Spacer()
                            control(playback.isFavorite ? "heart.fill" : "heart",
                                    label: playback.isFavorite ? "Remove favorite" : "Add favorite",
                                    selected: playback.isFavorite) { playback.toggleFavorite() }
                        }
                    }
                    .disabled(playback.current == nil)
                    .frame(maxWidth: .infinity, alignment: .leading)

                    RoundedRectangle(cornerRadius: 14)
                        .fill(.primary.opacity(0.09))
                        .aspectRatio(1, contentMode: .fit)
                        .overlay {
                            if let artwork = playback.artwork {
                                Image(uiImage: artwork)
                                    .resizable()
                                    .scaledToFit()
                            } else {
                                Image(systemName: "music.note")
                                    .font(.largeTitle)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                        .frame(maxWidth: portrait ? 360 : 220)
                        .accessibilityHidden(true)
                }
                .frame(maxHeight: .infinity)
            }
            .padding(16)
        }
        .buttonStyle(.plain)
        .tint(dark ? .cyan : .blue)
        .background {
            if let artwork = playback.artwork {
                ArtworkBackdrop(
                    artwork: artwork,
                    animating: playback.playing && !reduceMotion && scenePhase == .active,
                    dark: dark
                )
            } else {
                dark ? Color(red: 0.07, green: 0.10, blue: 0.15) : Color(red: 0.90, green: 0.93, blue: 0.97)
            }
        }
    }

    private var repeatLabel: String {
        switch playback.repeatMode {
        case .all: return "Repeat all. Switch to repeat one"
        case .one: return "Repeat one. Turn repeat off"
        default: return "Repeat off. Switch to repeat all"
        }
    }

    private var progress: some View {
        TimelineView(.periodic(from: .now, by: 0.5)) { _ in
            let elapsed = min(max(0, playback.elapsed), playback.duration)
            VStack(spacing: 4) {
                ProgressView(value: elapsed, total: max(1, playback.duration))
                    .accessibilityLabel("Playback progress")
                HStack {
                    Text(formatTime(elapsed))
                    Spacer()
                    Text("−" + formatTime(playback.duration - elapsed))
                }
                .font(.caption.monospacedDigit())
                .foregroundStyle(.secondary)
            }
        }
    }

    private func control(_ symbol: String, label: String, selected: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol)
                .font(.system(size: 17, weight: .semibold))
                .frame(width: 44, height: 38)
                .background(selected ? Color.accentColor.opacity(0.32) : Color.primary.opacity(0.09),
                            in: RoundedRectangle(cornerRadius: 10))
        }
        .accessibilityLabel(label)
    }

    private func formatTime(_ seconds: TimeInterval) -> String {
        let total = Int(max(0, seconds))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}


private struct ArtworkBackdrop: View {
    let artwork: UIImage
    let animating: Bool
    let dark: Bool

    var body: some View {
        GeometryReader { geometry in
            TimelineView(.animation(minimumInterval: 1.0 / 30, paused: !animating)) { timeline in
                let phase = timeline.date.timeIntervalSinceReferenceDate * (2 * Double.pi / 18)
                Image(uiImage: artwork)
                    .resizable()
                    .scaledToFill()
                    .frame(width: geometry.size.width, height: geometry.size.height)
                    .clipped()
                    .scaleEffect(1.4)
                    .offset(
                        x: geometry.size.width * 0.08 * CGFloat(sin(phase)),
                        y: geometry.size.height * 0.06 * CGFloat(cos(phase))
                    )
                    .blur(radius: 35, opaque: true)
                    .overlay(dark ? Color.black.opacity(0.67) : Color.white.opacity(0.72))
            }
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }
}
#endif

final class CarScene: UIResponder, CPTemplateApplicationSceneDelegate, CPNowPlayingTemplateObserver {
    private var controller: CPInterfaceController?
    private var subscription: AnyCancellable?
    func templateApplicationScene(_ scene: CPTemplateApplicationScene, didConnect interfaceController: CPInterfaceController) {
        controller = interfaceController
        let list = CPListTemplate(title: "Songs", sections: [])
        interfaceController.setRootTemplate(list, animated: false, completion: nil)
        subscription = Playback.shared.$songs.receive(on: DispatchQueue.main).sink { [weak self, weak list] songs in
            list?.updateSections([CPListSection(items: self?.rows(songs) ?? [])])
        }
        CPNowPlayingTemplate.shared.isUpNextButtonEnabled = true
        CPNowPlayingTemplate.shared.updateNowPlayingButtons([
            CPNowPlayingShuffleButton { _ in Playback.shared.toggleShuffle() },
            CPNowPlayingRepeatButton { _ in Playback.shared.cycleRepeat() },
            CPNowPlayingImageButton(image: UIImage(systemName: "heart")!) { _ in Playback.shared.toggleFavorite() }
        ])
        CPNowPlayingTemplate.shared.add(self)
    }
    private func rows(_ songs: [URL]) -> [CPListItem] {
        songs.prefix(CPListTemplate.maximumItemCount).map { url in
            let item = CPListItem(text: url.deletingPathExtension().lastPathComponent, detailText: nil)
            item.handler = { [weak self, weak item] _, done in
                defer { done() }
                do {
                    try Playback.shared.select(url)
                    self?.controller?.pushTemplate(CPNowPlayingTemplate.shared, animated: true, completion: nil)
                } catch {
                    item?.setDetailText(error.localizedDescription)
                }
            }
            return item
        }
    }
    func nowPlayingTemplateUpNextButtonTapped(_ nowPlayingTemplate: CPNowPlayingTemplate) {
        let player = Playback.shared
        let queue = CPListTemplate(title: "Playing Next", sections: [CPListSection(items: rows(Array(player.upcoming)))])
        controller?.pushTemplate(queue, animated: true, completion: nil)
    }
    func templateApplicationScene(_ scene: CPTemplateApplicationScene, didDisconnectInterfaceController interfaceController: CPInterfaceController) {
        CPNowPlayingTemplate.shared.remove(self)
        subscription = nil
        controller = nil
    }
}
