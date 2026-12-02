// Planche contact : toutes les .jpg d un dossier en grille, nom de fichier en surimpression.
// swiftc -O tools/cinematic/contact_sheet.swift -o /tmp/contact_sheet
// /tmp/contact_sheet <dossier> <sortie.jpg> <colonnes>
import AppKit
let a = CommandLine.arguments
let files = try! FileManager.default.contentsOfDirectory(atPath: a[1]).filter{$0.hasSuffix(".jpg")}.sorted()
let cols = Int(a[3])!, w = 320.0, h = 180.0
let rows = (files.count + cols - 1) / cols
let img = NSImage(size: NSSize(width: Double(cols) * w, height: Double(rows) * h))
img.lockFocus()
for (i, f) in files.enumerated() {
  let im = NSImage(contentsOfFile: a[1] + "/" + f)!
  let x = Double(i % cols) * w, y = Double(rows - 1 - i / cols) * h
  im.draw(in: NSRect(x: x, y: y, width: w, height: h))
  (f as NSString).draw(at: NSPoint(x: x + 4, y: y + h - 18), withAttributes: [.foregroundColor: NSColor.red, .font: NSFont.boldSystemFont(ofSize: 14)])
}
img.unlockFocus()
let rep = NSBitmapImageRep(data: img.tiffRepresentation!)!
try! rep.representation(using: .jpeg, properties: [.compressionFactor: 0.75])!.write(to: URL(fileURLWithPath: a[2]))
