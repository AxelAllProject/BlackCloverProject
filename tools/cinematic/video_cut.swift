// Decoupe des extraits d une video (macOS, AVFoundation, sans ffmpeg).
// swiftc -O tools/cinematic/video_cut.swift -o /tmp/video_cut
// /tmp/video_cut <video.mp4> <sortie.mp4> <debut_s> <fin_s>
// Reencode en H.264 pour couper a l image pres (le mode passthrough coupe sur les images cles).
import AVFoundation
let a = CommandLine.arguments
let asset = AVURLAsset(url: URL(fileURLWithPath: a[1]))
let out = URL(fileURLWithPath: a[2])
let start = Double(a[3])!, end = min(Double(a[4])!, CMTimeGetSeconds(asset.duration))
try? FileManager.default.removeItem(at: out)
guard let session = AVAssetExportSession(asset: asset, presetName: AVAssetExportPresetHighestQuality) else {
  fputs("export impossible\n", stderr); exit(1)
}
session.outputURL = out
session.outputFileType = .mp4
session.timeRange = CMTimeRange(start: CMTime(seconds: start, preferredTimescale: 600),
                                end: CMTime(seconds: end, preferredTimescale: 600))
let done = DispatchSemaphore(value: 0)
session.exportAsynchronously { done.signal() }
done.wait()
if session.status != .completed {
  fputs("echec : \(session.error?.localizedDescription ?? "inconnu")\n", stderr); exit(1)
}
print(String(format: "%@  %.1f-%.1f s", out.lastPathComponent, start, end))
