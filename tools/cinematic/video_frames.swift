// Extrait des images d une video (macOS, AVFoundation, sans ffmpeg).
// swiftc -O tools/cinematic/video_frames.swift -o /tmp/video_frames
// /tmp/video_frames <video.mp4> <dossier> <pas_en_secondes> [debut] [fin]
import AVFoundation
import AppKit
let args = CommandLine.arguments
let asset = AVURLAsset(url: URL(fileURLWithPath: args[1]))
let out = args[2]
let step = Double(args[3])!
let dur = CMTimeGetSeconds(asset.duration)
print("duration", dur)
let gen = AVAssetImageGenerator(asset: asset)
gen.appliesPreferredTrackTransform = true
gen.maximumSize = CGSize(width: 480, height: 270)
gen.requestedTimeToleranceBefore = .zero; gen.requestedTimeToleranceAfter = .zero
var t = Double(args.count > 4 ? args[4] : "0")!
let end = args.count > 5 ? Double(args[5])! : dur
while t < end {
  if let img = try? gen.copyCGImage(at: CMTime(seconds: t, preferredTimescale: 600), actualTime: nil) {
    let rep = NSBitmapImageRep(cgImage: img)
    let data = rep.representation(using: .jpeg, properties: [.compressionFactor: 0.7])!
    try! data.write(to: URL(fileURLWithPath: String(format: "%@/f_%06.1f.jpg", out, t)))
  }
  t += step
}
